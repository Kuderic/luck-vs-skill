package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import net.runelite.api.Actor;
import net.runelite.api.ActorSpotAnim;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.IterableHashTable;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-317, part 2: a player enticed by someone else's Soulflame horn ({@link Enticed}).
 *
 * <p>The signal is from Eric's duo Tombs raid of 2026-12-27 on master {@code 85686fe}
 * ({@code pvm-debug-20261227-225314.log}, read on his PC, nothing copied): at each of his five Entices ([955], [1405],
 * [2655], [2993], [3407]) he shows animation 12158 and graphic 3282; his partner (slot 67 below) shows graphic 3283 on
 * that tick in four, and at [2655], where the partner threw a dragon warhammer's special on the same tick, its graphic
 * 1292 alone. All of that is the horn's side. No log yet has the enticed side: these rules were written from what the
 * other client showed of it.
 *
 * <p>The plugin's own parts are run here on a bare plugin with stand-in players: the graphic noted, the horn noted,
 * the messages kept, and the tick's end settling them. The three one-line hooks in the event handlers and the scoring
 * step ({@code sampleExpected}, T-317's, unchanged) are read, not run.
 */
public class EnticedByAnotherTest
{
	private static final int NONE = Integer.MIN_VALUE;
	private static final int PARTNER = 67;
	private static final int WARHAMMER_SPECIAL = 1292;

	private int tick = 2655;
	private int energy = 1000;
	private final List<Player> inView = new ArrayList<>();

	/** A stand-in player: its slot, where it stands, its animation and its graphics as {id, start cycle} pairs. */
	private static final class Shown
	{
		int slot;
		String name;
		WorldPoint at;
		int animation = -1;
		int[][] graphics = {};
	}

	private Player player(Shown shown)
	{
		return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "equals":
						return proxy == args[0];
					case "hashCode":
						return System.identityHashCode(proxy);
					case "toString":
						return "player slot " + shown.slot;
					case "getId":
						return shown.slot;
					case "getName":
						return shown.name;
					case "getWorldLocation":
						return shown.at;
					case "getAnimation":
						return shown.animation;
					case "getSpotAnims":
						return spotAnims(shown.graphics);
					default:
						return method.getReturnType() == int.class ? (Object) 0
							: method.getReturnType() == boolean.class ? (Object) false : null;
				}
			});
	}

	private static IterableHashTable<?> spotAnims(int[][] graphics)
	{
		final List<ActorSpotAnim> list = new ArrayList<>();
		for (int[] graphic : graphics)
		{
			list.add((ActorSpotAnim) Proxy.newProxyInstance(ActorSpotAnim.class.getClassLoader(),
				new Class<?>[]{ActorSpotAnim.class}, (proxy, method, args) ->
					"getId".equals(method.getName()) ? (Object) graphic[0]
						: "getStartCycle".equals(method.getName()) ? (Object) graphic[1]
						: method.getReturnType() == int.class ? (Object) 0 : null));
		}
		return (IterableHashTable<?>) Proxy.newProxyInstance(IterableHashTable.class.getClassLoader(),
			new Class<?>[]{IterableHashTable.class}, (proxy, method, args) ->
				"iterator".equals(method.getName()) ? list.iterator() : null);
	}

	private final Shown mine = new Shown();
	private final Player me;

	private final WorldView view = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(),
		new Class<?>[]{WorldView.class}, (proxy, method, args) ->
			"players".equals(method.getName())
				? Proxy.newProxyInstance(IndexedObjectSet.class.getClassLoader(), new Class<?>[]{IndexedObjectSet.class},
					(p, m, a) -> "iterator".equals(m.getName()) ? inView.iterator() : null)
				: method.getReturnType() == int.class ? (Object) 0
					: method.getReturnType() == boolean.class ? (Object) false : null);

	private final Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
		(proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "getVarpValue":
					return (int) args[0] == VarPlayerID.SA_ENERGY ? energy : 0;
				case "getTickCount":
					return tick;
				case "getLocalPlayer":
					return localPlayer();
				case "getTopLevelWorldView":
					return view;
				default:
					return method.getReturnType() == int.class ? (Object) 0
						: method.getReturnType() == boolean.class ? (Object) false : null;
			}
		});

	public EnticedByAnotherTest()
	{
		mine.slot = 12;
		mine.name = "Mine Own";
		mine.at = new WorldPoint(3300, 5200, 0);
		me = player(mine);
		inView.add(me);
	}

	private Player localPlayer()
	{
		return me;
	}

	/** Another player, this many tiles east of the local one. */
	private Shown other(int slot, int tilesAway)
	{
		final Shown shown = new Shown();
		shown.slot = slot;
		shown.name = "Other " + slot;
		shown.at = new WorldPoint(3300 + tilesAway, 5200, 0);
		inView.add(player(shown));
		return shown;
	}

	private Player playerOf(Shown shown)
	{
		for (Player p : inView)
		{
			if (p.getId() == shown.slot)
			{
				return p;
			}
		}
		throw new AssertionError("not in view: " + shown.slot);
	}

	private static <T> T bare(Class<T> type) throws Exception
	{
		final Field f = Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		return type.cast(((Unsafe) f.get(null)).allocateInstance(type));
	}

	private static void set(Object o, String name, Object value) throws Exception
	{
		final Field f = o.getClass().getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

	private static Object get(Object o, String name) throws Exception
	{
		final Field f = o.getClass().getDeclaredField(name);
		f.setAccessible(true);
		return f.get(o);
	}

	private PvmPerformancePlugin plugin() throws Exception
	{
		final PvmPerformancePlugin plugin = bare(PvmPerformancePlugin.class);
		set(plugin, "client", client);
		set(plugin, "debug", new DebugLog(client, null));
		for (String never : new String[]{"enticedTick", "ownEnticeTick", "enticedGraphicTick", "hornsBlownTick",
			"tickMessagesTick", "varChangesTick"})
		{
			set(plugin, never, NONE);
		}
		return plugin;
	}

	private static void call(PvmPerformancePlugin plugin, String method, Class<?> type, Object argument) throws Exception
	{
		final Method m = type == null ? PvmPerformancePlugin.class.getDeclaredMethod(method)
			: PvmPerformancePlugin.class.getDeclaredMethod(method, type);
		m.setAccessible(true);
		if (type == null)
		{
			m.invoke(plugin);
		}
		else
		{
			m.invoke(plugin, argument);
		}
	}

	/** What the event handlers' hooks do with a tick's events, then the tick's end. */
	private void tickEnds(PvmPerformancePlugin plugin) throws Exception
	{
		for (Player p : inView)
		{
			if (p.getAnimation() == Enticed.HORN_ANIMATION)
			{
				call(plugin, "noteHornBlown", Player.class, p);
			}
		}
		call(plugin, "noteEnticedGraphic", Actor.class, me);
		call(plugin, "resolveEntices", null, null);
	}

	@SuppressWarnings("unchecked")
	private static List<String> logged(PvmPerformancePlugin plugin) throws Exception
	{
		return new ArrayList<>((Collection<String>) get(get(plugin, "debug"), "recent"));
	}

	private static String lineWith(PvmPerformancePlugin plugin, String part) throws Exception
	{
		for (String line : logged(plugin))
		{
			if (line.contains(part))
			{
				return line;
			}
		}
		return null;
	}

	private void hornBlownBy(Shown shown)
	{
		shown.animation = Enticed.HORN_ANIMATION;
		shown.graphics = new int[][]{{Enticed.HORN_GRAPHIC, 90_000 + tick}};
	}

	// ---- the rule ----------------------------------------------------------------------------------------------------

	@Test
	public void theGraphicAloneSaysEnticedAndAHornOnlyWhenItReachesEveryoneInReach()
	{
		assertEquals(Enticed.By.GRAPHIC, Enticed.by(true, Integer.MAX_VALUE, 0));
		assertEquals(Enticed.By.GRAPHIC, Enticed.by(true, 2, 7));
		assertEquals(Enticed.By.HORN, Enticed.by(false, 0, 1));
		assertEquals(Enticed.By.HORN, Enticed.by(false, 3, 3));
		assertEquals("out of its reach", Enticed.By.NOBODY, Enticed.by(false, 4, 1));
		assertEquals("four in reach of a horn that reaches three", Enticed.By.NOBODY, Enticed.by(false, 2, 4));
		assertEquals("no horn", Enticed.By.NOBODY, Enticed.by(false, Integer.MAX_VALUE, 0));
		assertEquals(12158, Enticed.HORN_ANIMATION);
		assertEquals(3282, Enticed.HORN_GRAPHIC);
		assertEquals(3283, Enticed.ENTICED_GRAPHIC);
	}

	@Test
	public void aHornIsItsAnimationWithItsGraphic()
	{
		final Shown partner = other(PARTNER, 2);
		assertFalse(Enticed.hornBlown(playerOf(partner)));
		partner.animation = Enticed.HORN_ANIMATION;
		assertFalse("the animation alone", Enticed.hornBlown(playerOf(partner)));
		partner.graphics = new int[][]{{1873, 1}, {Enticed.HORN_GRAPHIC, 2}};
		assertTrue(Enticed.hornBlown(playerOf(partner)));
		partner.animation = 381;
		assertFalse("the graphic alone", Enticed.hornBlown(playerOf(partner)));
		assertFalse(Enticed.hornBlown(null));
		assertNull(Enticed.graphic(null, Enticed.ENTICED_GRAPHIC));
	}

	// ---- the graphic on me -----------------------------------------------------------------------------------------

	/** What the partner showed at [955], [1405], [2993] and [3407], put on the local player. */
	@Test
	public void theEnticedGraphicOnMeSetsTheEnticedTick() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		final Shown partner = other(PARTNER, 2);
		tick = 955;
		hornBlownBy(partner);
		mine.graphics = new int[][]{{Enticed.ENTICED_GRAPHIC, 47_750}};
		tickEnds(plugin);

		assertEquals(955, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "ENTICED BY ANOTHER: graphic 3283 on me on tick 955 (a horn blown by player slot 67, "
			+ "2 tile(s) away, 1 player(s) in its reach)"));
		assertNotNull(lineWith(plugin, "ENTICE WATCH +0: enticed by another (the graphic on me), tick 955. On me: graphics 3283"));
		// The attack thrown four ticks on, as his partner's was, is the enticed one; a shot is not.
		assertTrue(PvmPerformancePlugin.enticedAttack(959, (int) get(plugin, "enticedTick"), true));
		assertFalse(PvmPerformancePlugin.enticedAttack(959, (int) get(plugin, "enticedTick"), false));
		assertFalse(PvmPerformancePlugin.enticedAttack(966, (int) get(plugin, "enticedTick"), true));
	}

	/** With no horn seen (its user out of view, or its animation missed) the graphic is enough. */
	@Test
	public void theGraphicIsEnoughWithNoHornSeen() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		mine.graphics = new int[][]{{1873, 100}, {Enticed.ENTICED_GRAPHIC, 132_750}};
		tickEnds(plugin);
		assertEquals(tick, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "ENTICED BY ANOTHER: graphic 3283 on me on tick " + tick
			+ " (no horn seen blown this tick)"));
	}

	/**
	 * A graphic stays in the list for a few ticks: at [957] the partner's read "1873, 3283", the 3283 of [955] with a
	 * thrall's beside it. That is the same Entice, and once its attack has been scored it mustn't be handed out again.
	 */
	@Test
	public void theSameGraphicStillShowingIsNotASecondEntice() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		tick = 955;
		mine.graphics = new int[][]{{Enticed.ENTICED_GRAPHIC, 47_750}};
		tickEnds(plugin);
		assertEquals(955, get(plugin, "enticedTick"));

		// The enticed attack is scored on 956 and the Entice cleared (sampleExpected); then another graphic goes up.
		set(plugin, "enticedTick", NONE);
		tick = 957;
		mine.graphics = new int[][]{{1873, 47_850}, {Enticed.ENTICED_GRAPHIC, 47_750}};
		tickEnds(plugin);
		assertEquals(NONE, get(plugin, "enticedTick"));

		// The horn's cooldown is four ticks: a second Entice on 959 has a graphic of its own.
		tick = 959;
		mine.graphics = new int[][]{{Enticed.ENTICED_GRAPHIC, 47_950}};
		tickEnds(plugin);
		assertEquals(959, get(plugin, "enticedTick"));
	}

	// ---- the graphic not shown ----------------------------------------------------------------------------------------

	/**
	 * [2655], from the other side: the horn blown two tiles away, and on the same tick the enticed player throws a
	 * dragon warhammer's special, whose graphic stands where the Entice's would. The horn's user was charged for one
	 * player, so the Entice did reach them. The special thrown on that tick is the enticed attack.
	 */
	@Test
	public void myOwnSpecialsGraphicOnTheEnticesTick() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		final Shown partner = other(PARTNER, 2);
		hornBlownBy(partner);
		mine.graphics = new int[][]{{WARHAMMER_SPECIAL, 132_750}};
		mine.animation = 1378;
		tickEnds(plugin);

		assertEquals(2655, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "ENTICED BY ANOTHER: a horn within 2 tile(s) on tick 2655 (graphic 3283 not on me, "
			+ "my graphics 1292; a horn blown by player slot 67, 2 tile(s) away, 1 player(s) in its reach)"));
		assertNotNull(lineWith(plugin, "ENTICE WATCH +0: enticed by another (a horn in reach), tick 2655. On me: graphics 1292, "
			+ "animation 1378."));
		assertTrue("the special thrown on the Entice's own tick",
			PvmPerformancePlugin.enticedAttack(2655, (int) get(plugin, "enticedTick"), true));
	}

	@Test
	public void aHornOutOfReachEnticesNobodyHere() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		hornBlownBy(other(PARTNER, 4));
		tickEnds(plugin);
		assertEquals(NONE, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "HORN not taken on tick 2655: graphic 3283 not on me, and a horn blown by player slot 67, "
			+ "4 tile(s) away, 0 player(s) in its reach: out of its reach"));
		// The watch opens all the same: what this client shows around a horn that didn't reach it is worth a line.
		assertNotNull(lineWith(plugin, "ENTICE WATCH +0: a horn not taken as enticing me, tick 2655."));
	}

	/**
	 * A group of more than four: the horn reaches three of the four others in its reach, and nothing here says which.
	 * Without the graphic it isn't taken (a miss scored as certain is the worse mistake); with the graphic it is.
	 */
	@Test
	public void inAGroupOverFourOnlyTheGraphicCounts() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		hornBlownBy(other(PARTNER, 1));
		other(68, 2);
		other(69, 3);
		other(70, 2);
		tickEnds(plugin);
		assertEquals(NONE, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "HORN not taken on tick 2655: graphic 3283 not on me, and a horn blown by player slot 67, "
			+ "1 tile(s) away, 4 player(s) in its reach: more than the 3 it reaches"));

		tick = 2659;
		mine.graphics = new int[][]{{Enticed.ENTICED_GRAPHIC, 132_950}};
		tickEnds(plugin);
		assertEquals(2659, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "ENTICED BY ANOTHER: graphic 3283 on me on tick 2659"));
	}

	/** Four players, the horn's user and three in its reach: it reaches them all, so the horn is enough. */
	@Test
	public void inAGroupOfFourTheHornReachesEveryone() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		hornBlownBy(other(PARTNER, 1));
		other(68, 2);
		other(69, 3);
		other(71, 9);
		tickEnds(plugin);
		assertEquals(2655, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "ENTICED BY ANOTHER: a horn within 1 tile(s) on tick 2655"));
		assertNotNull(lineWith(plugin, "3 player(s) in its reach"));
	}

	/** A horn's animation still playing on later ticks is one Entice: only the tick it starts on counts. */
	@Test
	public void aHornStillPlayingIsNotBlownAgain() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		final Shown partner = other(PARTNER, 2);
		hornBlownBy(partner);
		tickEnds(plugin);
		set(plugin, "enticedTick", NONE);
		// 2656: the animation and graphic are still up, but no animation event comes, so nothing is noted.
		tick = 2656;
		call(plugin, "noteEnticedGraphic", Actor.class, me);
		call(plugin, "resolveEntices", null, null);
		assertEquals(NONE, get(plugin, "enticedTick"));
	}

	// ---- what the enticed side is told --------------------------------------------------------------------------------

	@Test
	public void theWatchOnAnothersEnticeHasTheTicksMessagesWithNoNames() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		final Shown partner = other(PARTNER, 2);
		final ChatMessage told = new ChatMessage();
		told.setType(ChatMessageType.GAMEMESSAGE);
		told.setName("");
		told.setMessage("<col=0000ff>Other 67 blows their horn and Mine Own feels it.</col>");
		call(plugin, "noteGameMessage", ChatMessage.class, told);
		final ChatMessage said = new ChatMessage();
		said.setType(ChatMessageType.PUBLICCHAT);
		said.setName("Other 67");
		said.setMessage("gz");
		call(plugin, "noteGameMessage", ChatMessage.class, said);

		hornBlownBy(partner);
		mine.graphics = new int[][]{{Enticed.ENTICED_GRAPHIC, 132_750}};
		tickEnds(plugin);
		final String first = lineWith(plugin, "ENTICE WATCH +0: enticed by another");
		assertNotNull(first);
		assertTrue(first, first.contains("Messages so far this tick: (GAMEMESSAGE) \"<a player> blows their horn and "
			+ "<a player> feels it.\". Players within 3 tiles: slot 67 at 2 tile(s), graphics 3282, animation 12158"));
		assertFalse("what a player said isn't kept", first.contains("gz"));

		// A message on a later tick of the watch is written as it comes.
		tick = 2657;
		final ChatMessage later = new ChatMessage();
		later.setType(ChatMessageType.GAMEMESSAGE);
		later.setMessage("Your next melee attack is empowered.");
		call(plugin, "noteGameMessage", ChatMessage.class, later);
		assertNotNull(lineWith(plugin, "ENTICE WATCH +2: message (GAMEMESSAGE) \"Your next melee attack is empowered.\""));
	}

	// ---- the player's own Entice: still by its energy -----------------------------------------------------------------

	private PvmPerformancePlugin pluginHolding(int weapon) throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		final CombatCalc calc = bare(CombatCalc.class);
		set(calc, "client", client);
		set(calc, "memoTick", tick);
		set(calc, "memoLoadout", Loadout.worn(null, null).with(EquipmentInventorySlot.WEAPON, weapon));
		set(plugin, "combatCalc", calc);
		set(plugin, "specEnergy", 1000);
		set(plugin, "weaponByTick", new HashMap<Integer, Integer>());
		set(plugin, "specWeaponByDrop", new HashMap<Integer, Integer>());
		set(plugin, "unspentSpecDrops", new ArrayDeque<Integer>());
		set(plugin, "recentSpecDrops", new ArrayDeque<Integer>());
		return plugin;
	}

	/**
	 * [2993]: the Entice under a liquid adrenaline, 100 to 87. Its line said "0 other player(s) enticed" by the energy;
	 * the partner showed the graphic. The count is the graphic's now.
	 */
	@Test
	public void myOwnEnticeCountsThePlayersWhoShowTheGraphic() throws Exception
	{
		tick = 2993;
		final PvmPerformancePlugin plugin = pluginHolding(ItemID.SOULFLAME_HORN);
		final Shown partner = other(PARTNER, 3);
		energy = 875;
		call(plugin, "noteSpecialEnergy", null, null);
		assertEquals(2993, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "SPECIAL Entice (Soulflame horn) on tick 2993: energy 100 -> 87; no attack, nothing booked"));

		hornBlownBy(mine);
		partner.graphics = new int[][]{{Enticed.ENTICED_GRAPHIC, 149_650}};
		tickEnds(plugin);
		final String end = lineWith(plugin, "ENTICE WATCH +0: at the tick's end");
		assertEquals("ENTICE WATCH +0: at the tick's end: 1 player(s) show graphic 3283 (slot 67 at 3 tile(s)); "
			+ "on me graphics 3282, animation 12158", end.substring(end.indexOf("ENTICE WATCH")));
		// His own horn doesn't entice him a second time as "another's".
		assertNull(lineWith(plugin, "ENTICED BY ANOTHER"));
		assertNull(lineWith(plugin, "HORN "));
	}

	/** Should an Entice ever cost energy and not show the horn, the log says so: the case that would favour the energy. */
	@Test
	public void anEnticeByItsEnergyWithNoHornShownIsSaid() throws Exception
	{
		final PvmPerformancePlugin plugin = pluginHolding(ItemID.SOULFLAME_HORN);
		energy = 750;
		call(plugin, "noteSpecialEnergy", null, null);
		tickEnds(plugin);
		assertEquals(tick, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "at the tick's end: 0 player(s) show graphic 3283; on me graphics none, animation -1: "
			+ "THE HORN NOT SHOWN on me (animation 12158 with graphic 3282), though its energy was spent"));
	}

	/**
	 * The horn shown with no energy spent: the horn "is only usable when in range of at least one other player" (OSRS
	 * Wiki), so this would be a horn blown at nobody, which entices nobody. Not seen in a log; if it ever is, the line
	 * and the watch's messages say what happened.
	 */
	@Test
	public void myHornShownWithNoEnergySpentIsNotAnEntice() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		hornBlownBy(mine);
		tickEnds(plugin);
		assertEquals(NONE, get(plugin, "enticedTick"));
		assertNotNull(lineWith(plugin, "HORN blown by me on tick 2655 with no energy spent: not taken as an Entice"));
		assertNotNull(lineWith(plugin, "ENTICE WATCH +0: my horn blown with no energy spent, tick 2655."));
	}

	/** Nothing shown, nothing done: a tick with no horn and no graphic writes nothing and sets nothing. */
	@Test
	public void aTickWithNoHornAndNoGraphicIsLeftAlone() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin();
		other(PARTNER, 1).graphics = new int[][]{{WARHAMMER_SPECIAL, 5}};
		mine.graphics = new int[][]{{1873, 7}, {2814, 9}};
		tickEnds(plugin);
		assertEquals(NONE, get(plugin, "enticedTick"));
		assertNull(get(plugin, "enticeWatch"));
		assertEquals(Arrays.asList(), logged(plugin));
	}
}
