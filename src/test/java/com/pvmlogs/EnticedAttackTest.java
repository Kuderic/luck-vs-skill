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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Player;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-317: an attack enticed by the Soulflame horn always lands. Eric, 2026-12-27: "Partners EV reads low when I use
 * horn on them and they use dragon warhammer". This is the horn's user's own half (part 1) and the watch that looks
 * for the signal the partner's half needs (part 2, {@link EnticeWatch}).
 *
 * <p>The rule is the OSRS Wiki's (Soulflame horn, the revision of 2026-12-19): Entice reaches up to three other
 * players within three tiles and its user as well, and an enticed player's next melee attack within 10 ticks is
 * always a successful hit, melee specials included.
 *
 * <p>What Eric's logs say (master's, 2026-12-09 to 12-26, read on his PC, none copied here): 272 Entices; after 92 of
 * them he threw a melee attack within 10 ticks (2 to 9 ticks after), and 92 of 92 landed where their chances summed to
 * 57.6. The second melee attack inside the 10 ticks landed 63 of 76 times against 55.3: once, then. 50 of the 92 were
 * ordinary one-roll attacks (the Keris partisans mostly), whose splats summed to 1,376 against 749.7 expected before
 * and 1,232.7 by this rule; 4 were Emberlight's special and 38 the Burning claws'.
 *
 * <p>The scoring itself ({@code sampleExpected}) isn't run here: it needs the whole engine. Its three parts are: the
 * Entice kept by the real {@code noteSpecialEnergy}, {@link PvmPerformancePlugin#enticedAttack} and
 * {@link CombatCalc#certainToLand(double, double, double)}, T-149's.
 */
public class EnticedAttackTest
{
	private static final int TICK = 91326;
	private static final int NONE = Integer.MIN_VALUE;

	private int energy = 750;

	private final Player me = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
		(proxy, method, args) -> method.getReturnType() == int.class ? (Object) (-1) : null);

	private final Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
		(proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "getVarpValue":
					return (int) args[0] == VarPlayerID.SA_ENERGY ? energy : 0;
				case "getTickCount":
					return TICK;
				case "getLocalPlayer":
					return me;
				default:
					return method.getReturnType() == int.class ? (Object) 0 : null;
			}
		});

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

	/** The plugin with this weapon in hand, full energy read, and no Entice yet. */
	private PvmPerformancePlugin plugin(int weapon) throws Exception
	{
		final CombatCalc calc = bare(CombatCalc.class);
		set(calc, "client", client);
		set(calc, "memoTick", TICK);
		set(calc, "memoLoadout", Loadout.worn(null, null).with(EquipmentInventorySlot.WEAPON, weapon));
		final PvmPerformancePlugin plugin = bare(PvmPerformancePlugin.class);
		set(plugin, "client", client);
		set(plugin, "combatCalc", calc);
		set(plugin, "debug", new DebugLog(client, null));
		set(plugin, "specEnergy", 1000);
		set(plugin, "enticedTick", NONE);
		set(plugin, "weaponByTick", new HashMap<Integer, Integer>());
		set(plugin, "specWeaponByDrop", new HashMap<Integer, Integer>());
		set(plugin, "unspentSpecDrops", new ArrayDeque<Integer>());
		set(plugin, "recentSpecDrops", new ArrayDeque<Integer>());
		return plugin;
	}

	private static void energyRead(PvmPerformancePlugin plugin) throws Exception
	{
		final Method m = PvmPerformancePlugin.class.getDeclaredMethod("noteSpecialEnergy");
		m.setAccessible(true);
		m.invoke(plugin);
	}

	@SuppressWarnings("unchecked")
	private static List<String> logged(PvmPerformancePlugin plugin) throws Exception
	{
		return new ArrayList<>((Collection<String>) get(get(plugin, "debug"), "recent"));
	}

	// ---- part 1: the Entice is kept --------------------------------------------------------------------------------

	/** [91326] of Eric's log of 2026-12-26 03:09: the horn in hand, energy 100 to 75. */
	@Test
	public void theHornsEnticeIsKeptForTheAttackThatFollows() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin(ItemID.SOULFLAME_HORN);
		energyRead(plugin);
		assertEquals(TICK, get(plugin, "enticedTick"));
		// The Keris thrown on [91328] is it; the one on [91332] would be too, had the first not used it up.
		assertTrue(PvmPerformancePlugin.enticedAttack(91328, (int) get(plugin, "enticedTick"), true));
		// Nothing is booked for the Entice itself, as since T-170.
		assertTrue(((ArrayDeque<?>) get(plugin, "unspentSpecDrops")).isEmpty());
	}

	@Test
	public void anotherWeaponsSpecialIsNoEntice() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin(ItemID.DRAGON_WARHAMMER);
		try
		{
			energyRead(plugin);
		}
		catch (java.lang.reflect.InvocationTargetException e)
		{
			// The warhammer's special goes on into the bare plugin's booking, which this test doesn't build: by then the
			// Entice's branch has been passed.
		}
		assertEquals(NONE, get(plugin, "enticedTick"));
		assertNull(get(plugin, "enticeWatch"));
	}

	// ---- part 1: which attack ----------------------------------------------------------------------------------------

	@Test
	public void aMeleeAttackWithinTenTicksIsCertainAndTheOneAfterItIsItsOwn()
	{
		// The log's two Keris blows after the Entice on [91326]: thrown on [91328] and [91332], each scored
		// "max 163, chances 0.66, avg 18.37, var 354.1"; the first hit 54. (0.656 is the row's accuracy.)
		int enticed = TICK;
		final double[] first = scored(91328, enticed, true, 0.656, 18.37, 354.1);
		enticed = PvmPerformancePlugin.enticedAttack(91328, enticed, true) ? NONE : enticed;
		final double[] second = scored(91332, enticed, true, 0.656, 18.37, 354.1);

		assertEquals(1.0, first[0], 0);
		// The brief's "about 28.0".
		assertEquals(28.0, first[1], 0.01);
		// A landing's spread: its second moment over the chance, less the new mean squared.
		assertEquals((354.1 + 18.37 * 18.37) / 0.656 - first[1] * first[1], first[2], 1e-9);
		assertTrue("a landing is surer than an attack that can miss", first[2] > 0 && first[2] < 354.1 / 0.656);

		assertEquals(NONE, enticed);
		assertArrayEquals(new double[]{0.656, 18.37, 354.1}, second);
	}

	@Test
	public void theWindowIsTheEnticesTickAndTheTenAfterIt()
	{
		for (int after = 0; after <= PvmPerformancePlugin.ENTICE_TICKS; after++)
		{
			assertTrue("thrown " + after + " after", PvmPerformancePlugin.enticedAttack(TICK + after, TICK, true));
		}
		assertEquals(10, PvmPerformancePlugin.ENTICE_TICKS);
		assertFalse("thrown on T+11", PvmPerformancePlugin.enticedAttack(TICK + 11, TICK, true));
		assertArrayEquals(new double[]{0.656, 18.37, 354.1}, scored(TICK + 11, TICK, true, 0.656, 18.37, 354.1));
		// A blow thrown the tick before the horn was blown is booked after the energy fell: not it.
		assertFalse(PvmPerformancePlugin.enticedAttack(TICK - 1, TICK, true));
	}

	/**
	 * The Wiki says "next melee attack" and doesn't say a shot or a cast ends the effect, so it is left for the melee
	 * attack that follows. Eric's logs hold one such case (2026-12-19: Entice [72574], a shot thrown [72579], the blow
	 * thrown [72583] landed), which a blow that lands two times in three anyway doesn't prove: the Wiki's wording, not
	 * a measurement.
	 */
	@Test
	public void aShotOrACastInBetweenDoesNotUseItUp()
	{
		int enticed = 72574;
		assertFalse(PvmPerformancePlugin.enticedAttack(72579, enticed, false));
		enticed = PvmPerformancePlugin.enticedAttack(72579, enticed, false) ? NONE : enticed;
		assertEquals(72574, enticed);
		assertTrue(PvmPerformancePlugin.enticedAttack(72583, enticed, true));
	}

	/** With no Entice nothing is touched, on any tick: a fight without one is scored, and its LUCK line reads, as before. */
	@Test
	public void withNoEnticeEveryAttackIsScoredAsBefore()
	{
		for (int tick : new int[]{0, 5, 10, TICK, Integer.MAX_VALUE})
		{
			assertFalse(PvmPerformancePlugin.enticedAttack(tick, NONE, true));
			assertArrayEquals(new double[]{0.656, 18.37, 354.1}, scored(tick, NONE, true, 0.656, 18.37, 354.1));
		}
	}

	@Test
	public void figuresThatAreNotKnownOrAlreadyCertainStayAsTheyAre()
	{
		assertArrayEquals(new double[]{-1, -1, -1}, scored(TICK + 2, TICK, true, -1, -1, -1));
		assertArrayEquals(new double[]{1, 30, 80}, scored(TICK + 2, TICK, true, 1, 30, 80));
		assertArrayEquals(new double[]{0, 0, 0}, scored(TICK + 2, TICK, true, 0, 0, 0));
	}

	// ---- part 1: an attack of several rolls ------------------------------------------------------------------------

	/**
	 * The Burning claws' special, 38 of Eric's 92. The Wiki: the claws' first check is made as usual and the second is
	 * the one the Entice makes certain. His logs agree: by their splats 12 of the 38 were the first check's (25-25-50,
	 * the third about double the first) and 26 the second's (50-50, then the 2), none the third's and none a miss; the
	 * first check at the chances logged would connect 12.1 times of 38.
	 *
	 * <p>So an enticed Burning barrage is worth p x the first outcome + (1 - p) x the second. The plugin has only the
	 * row's figures, and scores it as those given that it lands. At his chances (a check at 0.26 to 0.44) that is
	 * within 1% of the Wiki's figure: at 0.283 and a max of 35 ([141099] of his log of 2026-12-26, "avg 23.08") 36.55
	 * against 36.41. Below a check of 0.2 it reads high, 4.4% at 0.15: three misses still deal 0 to 2, which the row
	 * counts in its mean and not in its chance.
	 */
	@Test
	public void theBurningClawsSpecialIsScoredWithinAPercentOfTheWikisRuleAtHisChances()
	{
		final int max = 35;
		final int uncapped = 10_000;
		final double firstOutcome = CombatCalc.burningClawsMoments(max, 1.0, uncapped).mean;
		// mean(a) = a m1 + (1-a) a m2 + (1-a)^2 a m3 + (1-a)^3 x 1.2, so g(a) = m2 + (1-a) m3 is linear in 1-a.
		final double secondOutcome = 2 * burningCascadeRest(max, 0.75, firstOutcome)
			- burningCascadeRest(max, 0.5, firstOutcome);
		// Each hitsplat's share is rounded down, so a little under the whole figures.
		assertEquals("75% to 175% of the max", 1.25 * max, firstOutcome, 1.5);
		assertEquals("50% to 150% of the max", 1.0 * max, secondOutcome, 1.5);
		assertEquals("the log's row", 23.08, CombatCalc.burningClawsMoments(max, 0.283, uncapped).mean, 0.005);
		for (double perRoll : new double[]{0.15, 0.20, 0.25, 0.283, 0.35, 0.42, 0.5, 0.6, 0.7})
		{
			final DamageMoments row = CombatCalc.burningClawsMoments(max, perRoll, uncapped);
			final double land = 1 - Math.pow(1 - perRoll, 3);
			final double[] scored = CombatCalc.certainToLand(land, row.mean, row.second - row.mean * row.mean);
			final double theWikis = perRoll * firstOutcome + (1 - perRoll) * secondOutcome;
			assertEquals(1.0, scored[0], 0);
			assertEquals("at " + perRoll, theWikis, scored[1], (perRoll < 0.25 ? 0.05 : 0.012) * theWikis);
			assertTrue("more than unenticed", scored[1] > row.mean);
		}
		assertEquals(36.55, CombatCalc.certainToLand(1 - Math.pow(1 - 0.283, 3), 23.08, 382.3)[1], 0.05);
	}

	private static double burningCascadeRest(int max, double accuracy, double firstOutcome)
	{
		final double mean = CombatCalc.burningClawsMoments(max, accuracy, 10_000).mean;
		return (mean - accuracy * firstOutcome - Math.pow(1 - accuracy, 3) * 1.2) / (accuracy * (1 - accuracy));
	}

	/**
	 * The dual macuahuitl's, the scythe's and the dragon dagger's special: the Wiki makes the first accuracy roll
	 * certain and leaves the others. Two equal hits of mean {@code m} a landing, each landing at {@code p}: enticed,
	 * {@code m (1 + p)}; as the plugin scores it (the figures given that either lands), {@code 2 m / (2 - p)}: lower
	 * for every p, never higher. None of Eric's 92 was one of these.
	 */
	@Test
	public void twoRollsWithTheFirstCertainAreScoredLowNotHigh()
	{
		final double m = 15;
		for (double p = 0.05; p < 1; p += 0.05)
		{
			final double mean = 2 * p * m;
			final double land = 1 - (1 - p) * (1 - p);
			final double scored = CombatCalc.certainToLand(land, mean, 100)[1];
			assertEquals(2 * m / (2 - p), scored, 1e-9);
			assertTrue(scored <= m * (1 + p) + 1e-9);
			assertTrue(scored > mean);
		}
	}

	/** The plugin's step in sampleExpected, on one attack's figures: {chances, mean, variance}. */
	private static double[] scored(int thrownTick, int enticedTick, boolean meleeInHand, double chances, double mean,
		double variance)
	{
		return PvmPerformancePlugin.enticedAttack(thrownTick, enticedTick, meleeInHand)
			? CombatCalc.certainToLand(chances, mean, variance) : new double[]{chances, mean, variance};
	}

	private static void assertArrayEquals(double[] expected, double[] actual)
	{
		org.junit.Assert.assertArrayEquals(Arrays.toString(actual), expected, actual, 1e-9);
	}

	// ---- part 2: the watch --------------------------------------------------------------------------------------------

	@Test
	public void theEnticeOpensTheWatchWithWhatThePlayerShows() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin(ItemID.SOULFLAME_HORN);
		// Two changes of this tick that came before the energy's: a varbit and the energy's own varp.
		set(plugin, "varChanges", new int[]{9999, 1234, 1, -1, VarPlayerID.SA_ENERGY, 750});
		set(plugin, "varChangesTick", TICK);
		set(plugin, "varChangesSeen", 2);
		energyRead(plugin);

		final EnticeWatch watch = (EnticeWatch) get(plugin, "enticeWatch");
		assertNotNull(watch);
		assertEquals(TICK, watch.tick);
		final List<String> lines = logged(plugin);
		final String first = lines.get(lines.size() - 1);
		assertTrue(first, first.contains("ENTICE WATCH +0: the Entice, tick " + TICK + ". On me: graphics none, animation -1. "
			+ "Changed so far this tick: varbit 9999 -> 1, varp " + VarPlayerID.SA_ENERGY + " -> 750. "
			+ "Messages so far this tick: none. Players within 3 tiles: none"));
		assertTrue(lines.get(lines.size() - 2), lines.get(lines.size() - 2).contains("SPECIAL Entice (Soulflame horn) on tick "
			+ TICK + ": energy 100 -> 75; no attack, nothing booked"));
	}

	@Test
	public void theWatchIsOpenForTheEffectsTenTicksAndTwoMore()
	{
		final EnticeWatch watch = new EnticeWatch(TICK);
		assertFalse(watch.open(TICK - 1));
		assertTrue(watch.open(TICK));
		assertTrue(watch.open(TICK + 12));
		assertFalse(watch.open(TICK + 13));
		assertEquals(PvmPerformancePlugin.ENTICE_TICKS + 2, EnticeWatch.TICKS);
		assertEquals("ENTICE WATCH +3: varbit 9999 -> 0", watch.line(TICK + 3, EnticeWatch.change(9999, 1234, 0)));
		assertEquals("a varp's event has no varbit", "varp 300 -> 750", EnticeWatch.change(-1, 300, 750));
	}

	@Test
	public void aTicksChangesAreWrittenOnlyForAnEntice()
	{
		assertEquals("nothing", EnticeWatch.changes(null, 0));
		assertEquals("nothing", EnticeWatch.changes(new int[6], 0));
		assertEquals("varbit 5 -> 1, varp 300 -> 750", EnticeWatch.changes(new int[]{5, 77, 1, -1, 300, 750}, 2));
		// More than were kept (a login's tick): the first of them, and how many more.
		assertEquals("varbit 5 -> 1, varp 300 -> 750 and 40 more", EnticeWatch.changes(new int[]{5, 77, 1, -1, 300, 750}, 42));
	}

	@Test
	public void aMessageNamesNoPlayer()
	{
		final List<String> inView = Arrays.asList("Some Player", null, "", "Other");
		assertEquals("<a player> blows their horn, enticing <a player>.",
			EnticeWatch.withoutNames("Some Player blows their horn, enticing Other.", inView));
		assertEquals("<a player> is enticed", EnticeWatch.withoutNames("Some\u00a0Player is enticed", inView));
		assertEquals("You feel enticed.", EnticeWatch.withoutNames("You feel enticed.", inView));
		assertEquals("", EnticeWatch.withoutNames(null, Collections.emptyList()));
		assertEquals("none", EnticeWatch.graphics(null));
	}
}
