package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import com.google.gson.Gson;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.PlayerComposition;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.plugins.specialcounter.SpecialWeapon;
import org.junit.Test;

/**
 * T-264: a warhammer or godsword special by another player, seen from their animation with the weapon in hand and
 * decided by other players' splats on its due tick (master's T-147, smaller: no log lines). T-291: a RuneLite party
 * member's too, with master's grace of 3 ticks for their counter's message. The figures pinned below are master's own
 * {@code SeenSpecialsTest}'s for the same inputs.
 */
public class SeenSpecialsTest
{
	private static final int CLAW = 7;
	private static final int CLAW_ID = 7555;

	private final DrainTracker tracker = new DrainTracker();

	/** Olm's left claw as a party of 3 leaves it: Defence 178, no floor (master's test). */
	private static DrainRule.Target claw()
	{
		return ShortForms.target(178, 178, 200, 250, 250, 250, 0, 0, false, false, false, false);
	}

	/** Tekton (209 for a party of 3): a missed warhammer still takes 5% (master's test). */
	private static DrainRule.Target tekton()
	{
		return ShortForms.target(209, 209, 0, 1, 1, 1, 0, 0, false, false, true, false);
	}

	private void ticks(int from, int to)
	{
		for (int t = from; t <= to; t++)
		{
			tracker.tick(t);
		}
	}

	private int defence(int index)
	{
		return tracker.tracked(index).state.defence;
	}

	@Test
	public void aHammerThatLandsAndOneThatMisses()
	{
		tracker.seenThrow(100, SpecialWeapon.DRAGON_WARHAMMER, CLAW, CLAW_ID, "Great Olm (Left claw)", 101, claw(), false);
		tracker.othersSplat(CLAW, 101, 40);
		ticks(100, 101);
		assertEquals(125, defence(CLAW));
		tracker.seenThrow(200, SpecialWeapon.DRAGON_WARHAMMER, 9, 7541, "Tekton", 201, tekton(), false);
		tracker.othersSplat(9, 201, 0);
		ticks(200, 202);
		assertEquals(199, defence(9));
		tracker.seenThrow(300, SpecialWeapon.DRAGON_WARHAMMER, 3, CLAW_ID, "Great Olm (Left claw)", 301, claw(), false);
		tracker.othersSplat(3, 301, 0);
		ticks(300, 302);
		assertEquals(178, defence(3));
	}

	@Test
	public void aGodswordByItsDamageAndOneThatMisses()
	{
		tracker.seenThrow(100, SpecialWeapon.BANDOS_GODSWORD, CLAW, CLAW_ID, "Great Olm (Left claw)", 101, claw(), false);
		tracker.othersSplat(CLAW, 101, 30);
		ticks(100, 101);
		assertEquals(148, defence(CLAW));
		tracker.seenThrow(200, SpecialWeapon.BANDOS_GODSWORD, CLAW, CLAW_ID, "Great Olm (Left claw)", 201, claw(), false);
		tracker.othersSplat(CLAW, 201, 0);
		ticks(200, 202);
		assertEquals(148, defence(CLAW));
	}

	@Test
	public void severalOthersSplatsOnItsTick()
	{
		// Both hit: a warhammer's drain is set by its landing alone, so it landed whichever was its (master: 125).
		tracker.seenThrow(100, SpecialWeapon.DRAGON_WARHAMMER, CLAW, CLAW_ID, "Great Olm (Left claw)", 101, claw(), false);
		tracker.othersSplat(CLAW, 101, 30);
		tracker.othersSplat(CLAW, 101, 45);
		ticks(100, 102);
		assertEquals(125, defence(CLAW));
		// One hit and one missed: which was the hammer's can't be told, so nothing.
		tracker.seenThrow(200, SpecialWeapon.DRAGON_WARHAMMER, CLAW, CLAW_ID, "Great Olm (Left claw)", 201, claw(), false);
		tracker.othersSplat(CLAW, 201, 0);
		tracker.othersSplat(CLAW, 201, 45);
		ticks(200, 202);
		assertEquals(125, defence(CLAW));
		// A godsword drains by its damage, so two hits don't say how much: nothing.
		tracker.seenThrow(300, SpecialWeapon.BANDOS_GODSWORD, CLAW, CLAW_ID, "Great Olm (Left claw)", 301, claw(), false);
		tracker.othersSplat(CLAW, 301, 30);
		tracker.othersSplat(CLAW, 301, 45);
		ticks(300, 302);
		assertEquals(125, defence(CLAW));
	}

	@Test
	public void noOthersSplatAndTheirOwnSplatsDontMix()
	{
		tracker.seenThrow(100, SpecialWeapon.DRAGON_WARHAMMER, CLAW, CLAW_ID, "Great Olm (Left claw)", 101, claw(), false);
		// The player's own splat on that tick isn't the other player's special's.
		tracker.ownSplat(CLAW, 101, 40);
		ticks(100, 103);
		assertEquals(178, defence(CLAW));
		// Nor is another player's splat the player's own special's.
		tracker.ownThrow(200, SpecialWeapon.DRAGON_WARHAMMER, CLAW, CLAW_ID, "Great Olm (Left claw)", 201, claw(), false);
		tracker.othersSplat(CLAW, 201, 40);
		ticks(200, 203);
		assertEquals(178, defence(CLAW));
	}

	@Test
	public void theAnimationAndTheWeapon()
	{
		assertEquals(SpecialWeapon.DRAGON_WARHAMMER, DefenceDrain.seenSpecial(ItemID.DRAGON_WARHAMMER,
			AnimationID.DRAGON_WARHAMMER_SA_PLAYER));
		assertEquals(SpecialWeapon.BANDOS_GODSWORD, DefenceDrain.seenSpecial(ItemID.BGS, AnimationID.BGS_SPECIAL_PLAYER));
		assertEquals(SpecialWeapon.BANDOS_GODSWORD, DefenceDrain.seenSpecial(ItemID.BGS,
			AnimationID.BGS_SPECIAL_ORNATE_PLAYER));
		assertNull(DefenceDrain.seenSpecial(ItemID.BGS, AnimationID.DRAGON_WARHAMMER_SA_PLAYER));
		assertNull(DefenceDrain.seenSpecial(ItemID.ABYSSAL_WHIP, AnimationID.DRAGON_WARHAMMER_SA_PLAYER));
		assertNull(DefenceDrain.seenSpecial(ItemID.DRAGON_WARHAMMER, AnimationID.BGS_SPECIAL_PLAYER));
		// The elder maul's special has no animation RuneLite names, so it isn't seen.
		assertNull(DefenceDrain.seenSpecial(ItemID.ELDER_MAUL, AnimationID.HUMAN_ELDER_MAUL_ATTACK));
	}

	// ---- Through DefenceDrain, the way the plugin's hooks call it ----

	private int tick;
	private final Map<Integer, Integer> varbits = new HashMap<>();

	@SuppressWarnings("unchecked")
	private static <T> T proxy(Class<T> type, Map<String, Object> answers)
	{
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) ->
		{
			if (answers.containsKey(m.getName()))
			{
				return answers.get(m.getName());
			}
			Class<?> r = m.getReturnType();
			return r == int.class ? 0 : r == boolean.class ? false : r == long.class ? 0L : null;
		});
	}

	private Client client()
	{
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class}, (p, m, a) ->
		{
			switch (m.getName())
			{
				case "getTickCount":
					return tick;
				case "getVarbitValue":
					return varbits.getOrDefault((Integer) a[0], 0);
				default:
					Class<?> r = m.getReturnType();
					return r == int.class ? 0 : r == boolean.class ? false : r == long.class ? 0L : null;
			}
		});
	}

	private static Player player(String name, int weapon, int animation)
	{
		return player(name, weapon, animation, null);
	}

	private static Player player(String name, int weapon, int animation, NPC aimedAt)
	{
		Map<String, Object> composition = new HashMap<>();
		composition.put("getEquipmentId", weapon);
		Map<String, Object> answers = new HashMap<>();
		answers.put("getPlayerComposition", proxy(PlayerComposition.class, composition));
		answers.put("getAnimation", animation);
		answers.put("getName", name);
		answers.put("getWorldLocation", new WorldPoint(3200, 3200, 0));
		answers.put("getInteracting", aimedAt);
		return proxy(Player.class, answers);
	}

	private static NPC npc(int index, int id, String name)
	{
		Map<String, Object> answers = new HashMap<>();
		answers.put("getIndex", index);
		answers.put("getId", id);
		answers.put("getName", name);
		answers.put("getWorldArea", new WorldArea(3201, 3200, 5, 5, 0));
		return proxy(NPC.class, answers);
	}

	/** A party with one logged-in member of this name: PartyService has a private constructor, so it's built bare. */
	private static PartyService partyWith(String name) throws Exception
	{
		Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
		unsafeField.setAccessible(true);
		Object unsafe = unsafeField.get(null);
		PartyService party = (PartyService) unsafe.getClass().getMethod("allocateInstance", Class.class)
			.invoke(unsafe, PartyService.class);
		java.lang.reflect.Constructor<PartyMember> c = PartyMember.class.getDeclaredConstructor(long.class);
		c.setAccessible(true);
		PartyMember member = c.newInstance(1L);
		for (String[] f : new String[][]{{"displayName", name}, {"loggedIn", "true"}})
		{
			Field field = PartyMember.class.getDeclaredField(f[0]);
			field.setAccessible(true);
			field.set(member, f[0].equals("loggedIn") ? (Object) Boolean.TRUE : f[1]);
		}
		Field members = PartyService.class.getDeclaredField("members");
		members.setAccessible(true);
		List<PartyMember> list = new ArrayList<>();
		list.add(member);
		members.set(party, list);
		return party;
	}

	/** Zebak as the 12-10 duo raid's log read him: Defence 70, ranged defence 110 (the cached monster data). */
	private DefenceDrain drain(Client client, PartyService party)
	{
		MonsterStatsProvider monsters = new MonsterStatsProvider(null, new Gson(), null, client, new TargetHealth(), null);
		MonsterStatsProvider.MonsterStats zebak = new MonsterStatsProvider.MonsterStats("Zebak", 5, 580, 70, 100, 0, 160,
			160, 260, 200, 110, null, 0, Collections.emptySet(), 1.0);
		Map<Integer, List<MonsterStatsProvider.MonsterStats>> byId = new HashMap<>();
		byId.put(NpcID.TOA_ZEBAK, Collections.singletonList(zebak));
		byId.put(NpcID.TOA_BABA, Collections.singletonList(new MonsterStatsProvider.MonsterStats("Ba-Ba", 5, 380, 80, 100,
			0, 80, 160, 240, 280, 200, null, 0, Collections.emptySet(), 1.0)));
		monsters.publish(new MonsterStatsProvider.Parsed(byId, new HashMap<>(), BossRules.load(new Gson(), null)));
		PartyHitpoints hitpoints = new PartyHitpoints(client, null)
		{
			@Override
			int highest()
			{
				return 99;
			}
		};
		return new DefenceDrain(client, monsters, hitpoints, party);
	}

	/**
	 * Eric's duo Tombs of 2026-12-10, raid level 350 (master 63d68ab's log, read in place, nothing copied): his partner,
	 * not in his RuneLite party, threw a warhammer special at Zebak on 27324; one other player's splat, 7, on 27325;
	 * master took him from 70 to his floor of 50 ("defence 70 -> 50 of 70 (floor 50)") and gave back a level at 27425
	 * and 27525, so 52 at the [27581] `expected vs` that read accuracy 0.777 (slim 0.711, at 70).
	 */
	@Test
	public void ericsZebakReplayed()
	{
		Client client = client();
		DefenceDrain drain = drain(client, null);
		NPC zebak = npc(52536, NpcID.TOA_ZEBAK, "Zebak");
		RaidScaling.setTombsRaidLevel(350);
		try
		{
			tick = 27324;
			drain.onOtherPlayerAnimation(player("Partner", ItemID.DRAGON_WARHAMMER, AnimationID.DRAGON_WARHAMMER_SA_PLAYER),
				zebak);
			drain.onGameTick();
			tick = 27325;
			drain.onOthersHitsplat(zebak, 7);
			drain.onGameTick();
			assertEquals(50, ShortForms.tracked(drain, 52536).state.defence);
			for (tick = 27326; tick <= 27581; tick++)
			{
				drain.onGameTick();
			}
			assertEquals(52, ShortForms.tracked(drain, 52536).state.defence);
		}
		finally
		{
			RaidScaling.setTombsRaidLevel(0);
		}
	}

	/**
	 * T-291: a RuneLite party member's special whose counter sends nothing (Eric's partner all of 2026-12-19, "0 of them
	 * by their own updates") is seen from their animation, as anyone's, and waits 3 ticks past its splat for the counter.
	 */
	@Test
	public void aMembersHammerWithNoMessageDrainsOnce()
	{
		tracker.seenThrow(100, SpecialWeapon.DRAGON_WARHAMMER, CLAW, CLAW_ID, "Great Olm (Left claw)", 101, claw(), true);
		tracker.othersSplat(CLAW, 101, 40);
		ticks(100, 103);
		assertNull(tracker.tracked(CLAW));
		ticks(104, 120);
		// 178 less 30% once (125), not twice (88).
		assertEquals(125, defence(CLAW));
	}

	/** If the member's counter does send it, a tick before its splat, on it or a tick after, the message takes it. */
	@Test
	public void aMembersHammerWithItsMessageDrainsOnce()
	{
		for (int late = -1; late <= 1; late++)
		{
			DrainTracker t = new DrainTracker();
			t.seenThrow(100, SpecialWeapon.DRAGON_WARHAMMER, CLAW, CLAW_ID, "Great Olm (Left claw)", 102, claw(), true);
			for (int now = 100; now <= 120; now++)
			{
				if (now == 102)
				{
					t.othersSplat(CLAW, now, 40);
				}
				if (now == 102 + late)
				{
					t.partyDrain(now, SpecialWeapon.DRAGON_WARHAMMER, 40, CLAW, CLAW_ID, "Great Olm (Left claw)", claw());
				}
				t.tick(now);
			}
			assertEquals("message " + late + " tick(s) from the splat", 125, t.tracked(CLAW).state.defence);
		}
	}

	/** An elder maul's special isn't seen (no animation RuneLite names): a member's comes by the message alone, as before. */
	@Test
	public void aMembersElderMaulByTheMessageAlone()
	{
		tracker.partyDrain(100, SpecialWeapon.ELDER_MAUL, 40, CLAW, CLAW_ID, "Great Olm (Left claw)", claw());
		ticks(100, 110);
		// 178 less 35%.
		assertEquals(116, defence(CLAW));
	}

	/** The player's own special drains on its splat, with no wait for a counter. */
	@Test
	public void ownSpecialAtOnce()
	{
		tracker.ownThrow(100, SpecialWeapon.DRAGON_WARHAMMER, CLAW, CLAW_ID, "Great Olm (Left claw)", 101, claw(), false);
		tracker.ownSplat(CLAW, 101, 40);
		ticks(100, 101);
		assertEquals(125, defence(CLAW));
	}

	/**
	 * Eric's duo Tombs of 2026-12-19, raid level 350 (master 5d88b60's log pvm-debug-20261219-124338, read in place, nothing
	 * copied): his partner, in his RuneLite party but with no counter messages all day, threw a warhammer special at Ba-Ba
	 * on [70432]; their splat 37 on [70433]; master, which sees party members too, took her from 80 to her floor of 60 at
	 * [70436]. Slim skipped party members where they're seen, so it lost it.
	 */
	@Test
	public void ericsBaBaReplayed() throws Exception
	{
		Client client = client();
		DefenceDrain drain = drain(client, partyWith("Partner"));
		NPC baba = npc(48797, NpcID.TOA_BABA, "Ba-Ba");
		tick = 70432;
		drain.onOtherPlayerAnimation(player("Partner", ItemID.DRAGON_WARHAMMER, AnimationID.DRAGON_WARHAMMER_SA_PLAYER),
			baba);
		drain.onGameTick();
		tick = 70433;
		drain.onOthersHitsplat(baba, 37);
		drain.onGameTick();
		for (tick = 70434; tick <= 70436; tick++)
		{
			drain.onGameTick();
		}
		assertEquals(60, ShortForms.tracked(drain, 48797).state.defence);
	}

	// ---- T-298: through the plugin's own animation hook, with no fight open ----

	/** The plugin as its AnimationChanged hook needs it, and nothing more: no fight open ({@code current} null). */
	private static PvmPerformancePlugin pluginWith(Client client, DefenceDrain drain) throws Exception
	{
		Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
		unsafeField.setAccessible(true);
		Object unsafe = unsafeField.get(null);
		PvmPerformancePlugin plugin = (PvmPerformancePlugin) unsafe.getClass().getMethod("allocateInstance", Class.class)
			.invoke(unsafe, PvmPerformancePlugin.class);
		for (Object[] f : new Object[][]{{"client", client}, {"drain", drain}})
		{
			Field field = PvmPerformancePlugin.class.getDeclaredField((String) f[0]);
			field.setAccessible(true);
			field.set(plugin, f[1]);
		}
		return plugin;
	}

	private static void animation(PvmPerformancePlugin plugin, Player player) throws Exception
	{
		net.runelite.api.events.AnimationChanged event = new net.runelite.api.events.AnimationChanged();
		event.setActor(player);
		java.lang.reflect.Method hook = PvmPerformancePlugin.class.getDeclaredMethod("handleAnimationChanged",
			net.runelite.api.events.AnimationChanged.class);
		hook.setAccessible(true);
		hook.invoke(plugin, event);
	}

	/**
	 * Eric's duo Tombs of 2026-12-22, attempt 1 (master 2a52cbe's log pvm-debug-20261221-220446, read in place, nothing
	 * copied): his horn's Entice at [26269], his partner's warhammer before his own fight opened at [26273], Zebak's bar
	 * 2990 to 2959 by [26274]. Thrown three ticks before the fight, landing 31: 70 to her floor of 50 when it opens, which
	 * is what the fight's figures read ({@code CombatCalc} takes {@code drainedFrom} by her index).
	 */
	@Test
	public void anOpenerBeforeTheFightDrainsForIt() throws Exception
	{
		Client client = client();
		DefenceDrain drain = drain(client, null);
		PvmPerformancePlugin plugin = pluginWith(client, drain);
		NPC zebak = npc(52536, NpcID.TOA_ZEBAK, "Zebak");
		RaidScaling.setTombsRaidLevel(350);
		try
		{
			tick = 26270;
			animation(plugin, player("Partner", ItemID.DRAGON_WARHAMMER, AnimationID.DRAGON_WARHAMMER_SA_PLAYER, zebak));
			drain.onGameTick();
			tick = 26271;
			drain.onOthersHitsplat(zebak, 31);
			drain.onGameTick();
			for (tick = 26272; tick <= 26273; tick++)
			{
				drain.onGameTick();
			}
			assertEquals(50, ShortForms.tracked(drain, 52536).state.defence);
			assertEquals(20, drain.drainedFrom(52536));
		}
		finally
		{
			RaidScaling.setTombsRaidLevel(0);
		}
	}

	/** Attempt 2: thrown on the tick the fight opens ([26788]), its 43 the next tick. And one that misses drains nothing. */
	@Test
	public void anOpenerOnTheFightsTickAndOneThatMisses() throws Exception
	{
		Client client = client();
		DefenceDrain drain = drain(client, null);
		PvmPerformancePlugin plugin = pluginWith(client, drain);
		NPC zebak = npc(52536, NpcID.TOA_ZEBAK, "Zebak");
		NPC other = npc(52600, NpcID.TOA_ZEBAK, "Zebak");
		tick = 26788;
		animation(plugin, player("Partner", ItemID.DRAGON_WARHAMMER, AnimationID.DRAGON_WARHAMMER_SA_PLAYER, zebak));
		animation(plugin, player("Stranger", ItemID.DRAGON_WARHAMMER, AnimationID.DRAGON_WARHAMMER_SA_PLAYER, other));
		drain.onGameTick();
		tick = 26789;
		drain.onOthersHitsplat(zebak, 43);
		drain.onOthersHitsplat(other, 0);
		drain.onGameTick();
		assertEquals(50, ShortForms.tracked(drain, 52536).state.defence);
		assertEquals(70, ShortForms.tracked(drain, 52600).state.defence);
		// Someone aimed at nothing, or not specialling: nothing waits.
		animation(plugin, player("Partner", ItemID.DRAGON_WARHAMMER, AnimationID.DRAGON_WARHAMMER_SA_PLAYER, null));
		animation(plugin, player("Partner", ItemID.DRAGON_WARHAMMER, AnimationID.HUMAN_ELDER_MAUL_ATTACK, zebak));
		Field tracker = DefenceDrain.class.getDeclaredField("tracker");
		tracker.setAccessible(true);
		assertEquals(0, ((DrainTracker) tracker.get(drain)).pending.size());
	}

	/** A member's opener whose counter does send it: once (T-291), with no fight open. */
	@Test
	public void aMembersOpenerWithItsMessageOnce() throws Exception
	{
		Client client = client();
		DefenceDrain drain = drain(client, partyWith("Partner"));
		PvmPerformancePlugin plugin = pluginWith(client, drain);
		NPC zebak = npc(52536, NpcID.TOA_ZEBAK, "Zebak");
		Field field = DefenceDrain.class.getDeclaredField("tracker");
		field.setAccessible(true);
		DrainTracker tracker = (DrainTracker) field.get(drain);
		tick = 26270;
		animation(plugin, player("Partner", ItemID.DRAGON_WARHAMMER, AnimationID.DRAGON_WARHAMMER_SA_PLAYER, zebak));
		drain.onGameTick();
		tick = 26271;
		drain.onOthersHitsplat(zebak, 31);
		drain.onGameTick();
		tick = 26272;
		DrainRule.Target zebakTarget = ShortForms.target(70, 100, 0, 1, 1, 1, 50, 0, false, false, false, false);
		assertEquals(1, tracker.pending.size());
		tracker.partyDrain(tick, SpecialWeapon.DRAGON_WARHAMMER, 31, 52536, NpcID.TOA_ZEBAK, "Zebak", zebakTarget);
		// The seen throw was still waiting out its grace (due 26271 + 3): the message took it, so it can't drain again.
		assertEquals(0, tracker.pending.size());
		for (; tick <= 26280; tick++)
		{
			drain.onGameTick();
		}
		assertEquals(50, ShortForms.tracked(drain, 52536).state.defence);
	}

	/** At an npc nobody then fights: its despawn leaves nothing, a throw still waiting included. */
	@Test
	public void nothingLeftOnceItDespawns() throws Exception
	{
		Client client = client();
		DefenceDrain drain = drain(client, null);
		PvmPerformancePlugin plugin = pluginWith(client, drain);
		NPC zebak = npc(52536, NpcID.TOA_ZEBAK, "Zebak");
		tick = 100;
		animation(plugin, player("Stranger", ItemID.DRAGON_WARHAMMER, AnimationID.DRAGON_WARHAMMER_SA_PLAYER, zebak));
		drain.forget(zebak);
		for (tick = 100; tick <= 110; tick++)
		{
			drain.onOthersHitsplat(zebak, 31);
			drain.onGameTick();
		}
		assertNull(ShortForms.tracked(drain, 52536));
	}
}
