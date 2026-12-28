package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/**
 * T-219 (Eric, 2026-11-12: "a lot of damage in wardens got attributed to the other party member but actually weren't"):
 * his duo Tombs of 2026-11-11 ({@code pvm-debug-20261111-231111.log}, build {@code 14c2164}, read in place).
 * <ul>
 * <li>P2: all of "others 5245" was 25 splats on the exposed Warden (11755), multiples of 5, only while her core was out:
 * the partner's core hits passed on five times over, against Eric's own counted at face value (T-172).</li>
 * <li>P3: four 200s, each the tick after she started 9680 coming back from 11764: the skull mechanic's (T-304: or on
 * 9680's own tick, read after the splat).</li>
 * <li>P3: "enraged on" logged at each of those returns, the state shut until [8001].</li>
 * </ul>
 */
public class WardensDamageTest
{
	private static final BossRules RULES = BossRules.load(new Gson(), null);
	private static final int EXPOSED = 11755;
	private static final int P3_WARDEN = 11762;
	private static final int P3_AWAY = 11764;
	private static final int SKULL_ANIM = 9680;

	/** P2's others' splats on 11755 in Eric's raid, in order. */
	private static final int[] PARTNER_CORE = {210, 210, 210, 210, 210, 210, 210, 210, 220, 165, 200, 200, 200, 200, 210,
		210, 210, 210, 0, 220, 220, 220, 220, 220, 220, 220};

	private static Fight fight(String name, int npcId)
	{
		return new Fight(name, npcId, 35106, 340, 0L, null, 0);
	}

	@Test
	public void othersCoreDamageCountsAtAFifthWithItsOwnReconcileTerm()
	{
		final Fight p2 = fight("Elidinis' Warden", 11753);
		int tick = 7373;
		int passed = 0;
		for (int amount : PARTNER_CORE)
		{
			// The plugin's test for the passed-on, the same as for the player's own (T-153): on her exposed form, a multiple
			// of 5, at least 5.
			if (PvmPerformancePlugin.coreDamagePassedOn(EXPOSED, amount))
			{
				p2.recordOthersCore(amount, tick++);
				passed += amount;
			}
		}
		assertEquals(5245, passed);
		assertEquals(5245, p2.getOthersPassedOn());
		// On the board: the partner's core hits at face value, 1,049, the units Eric's 1,259 count in.
		assertEquals(1049, p2.getOthersDamage());
		assertEquals(1049, p2.getOthersOnTheCore());
		// The party chart's line has them as they came.
		final int[][] series = p2.getOthersSeries();
		assertEquals(25, series[0].length);
		assertEquals(1049, series[1][24]);
		// And the board's "others" figure is what's left after members' own figures: all of it here.
		assertEquals(1049, SidePanelParty.others(p2.getOthersDamage(), Collections.emptyList()));
	}

	@Test
	public void aSplatNotAMultipleOfFiveOrOffTheExposedFormIsntTheCores()
	{
		// A body hit, a thrall's 1-3, or a 0: as before, another player's at face value.
		assertFalse(PvmPerformancePlugin.coreDamagePassedOn(EXPOSED, 47));
		assertFalse(PvmPerformancePlugin.coreDamagePassedOn(EXPOSED, 2));
		assertFalse(PvmPerformancePlugin.coreDamagePassedOn(EXPOSED, 0));
		// Her poise forms (core in) and every other room: never.
		assertFalse(PvmPerformancePlugin.coreDamagePassedOn(11753, 210));
		assertFalse(PvmPerformancePlugin.coreDamagePassedOn(P3_WARDEN, 200));
		assertFalse(PvmPerformancePlugin.coreDamagePassedOn(11751, 200));
	}

	private static BossRules.RoomDamageRule mechanic(int npcId, int amount, int left, String... open)
	{
		final BossRules.Boss boss = RULES.forNpc(npcId);
		final java.util.List<String> states = java.util.Arrays.asList(open);
		return boss == null ? null : RoomDamage.mechanicFor(boss.roomDamage, amount, left, states::contains,
			anim -> -1);
	}

	private static final int INDEX = 40401;
	private static final BossRules.DamageModifierRules P3 = RULES.forNpc(P3_WARDEN).damageModifiers;
	private static final String NAME = "The Wardens, phase 3";

	/** The rule as the plugin asks it: the states her form and her animations have opened by this tick. */
	private static BossRules.RoomDamageRule judged(ModifierTracker tracker, int amount, int left, int tick)
	{
		return RoomDamage.mechanicFor(RULES.forNpc(P3_WARDEN).roomDamage, amount, left,
			state -> tracker.isOpen(INDEX, state, tick), anim -> -1);
	}

	/**
	 * T-304: Eric's duo of 2026-12-22 (master 1f7cdf1, pvm-debug-20261222-043433, read in place, nothing copied), phase 3
	 * from [88734]: her four returns from 11764, each 200 judged where the plugin judged it. At [88832] and [89051] the
	 * splat came before her 9680 on its own tick (two of them were filed as the partner's); at [88899] and [88984] 9680
	 * was read the tick before. Her first 11764 tick is when the log first names it.
	 */
	@Test
	public void herFourReturnsOfTheTwentySecondAreTheRooms()
	{
		final ModifierTracker tracker = new ModifierTracker(line -> { });
		tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, 88734);
		// {away from, the 200's tick, 9680's tick, hp left}
		final int[][] returns = {{88818, 88832, 88832, 3187}, {88884, 88899, 88898, 2368}, {88966, 88984, 88983, 1600},
			{89031, 89051, 89051, 800}};
		for (int[] r : returns)
		{
			tracker.onNpcId(INDEX, NAME, P3, P3_AWAY, r[0]);
			if (r[2] < r[1])
			{
				tracker.onBossAnim(INDEX, NAME, P3, SKULL_ANIM, r[2]);
				tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, r[2]);
			}
			// The splat comes first on its tick.
			assertEquals("[" + r[1] + "]", "the skull mechanic", judged(tracker, 200, r[3], r[1]).name);
			if (r[2] == r[1])
			{
				tracker.onBossAnim(INDEX, NAME, P3, SKULL_ANIM, r[2]);
				tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, r[2]);
			}
			// A partner's hit as she comes back, and the next 200 a tick later: theirs.
			assertNull(judged(tracker, 45, r[3] - 200, r[1]));
			assertNull(judged(tracker, 200, r[3] - 200, r[1] + 2));
			// Their killing blow later on: theirs.
			assertNull(judged(tracker, 30, 30, r[1] + 10));
		}
	}

	/**
	 * T-323: the hit goes by her full hitpoints. Eric's duo of 2026-12-26 at 3,780 (master a98e549,
	 * pvm-debug-20261226-030930, read in place, nothing copied), phase 3 from [137139]: four 180s, two before her 9680 was
	 * read and two the tick after it, all filed as the partner's.
	 */
	@Test
	public void herFourReturnsAtFewerHitpointsAreTheRooms()
	{
		final ModifierTracker tracker = new ModifierTracker(line -> { });
		tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, 137139);
		// {away from, the 180's tick, 9680's tick, hp left}
		final int[][] returns = {{137230, 137237, 137237, 2968}, {137296, 137305, 137304, 2238},
			{137367, 137377, 137376, 1475}, {137440, 137447, 137447, 733}};
		for (int[] r : returns)
		{
			// Before she goes away, a partner's 180 is theirs.
			assertNull(judged(tracker, 180, r[3] + 180, r[0] - 1));
			tracker.onNpcId(INDEX, NAME, P3, P3_AWAY, r[0]);
			if (r[2] < r[1])
			{
				tracker.onBossAnim(INDEX, NAME, P3, SKULL_ANIM, r[2]);
				tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, r[2]);
			}
			assertEquals("[" + r[1] + "]", "the skull mechanic", judged(tracker, 180, r[3], r[1]).name);
			// The largest of the partner's hits seen beside one, and one between two of the amounts: theirs.
			assertNull(judged(tracker, 86, r[3], r[1]));
			assertNull(judged(tracker, 190, r[3], r[1]));
			if (r[2] == r[1])
			{
				tracker.onBossAnim(INDEX, NAME, P3, SKULL_ANIM, r[2]);
				tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, r[2]);
			}
			// And once she is back.
			assertNull(judged(tracker, 180, r[3] - 180, r[1] + 2));
		}
	}

	/** T-323: every amount in Eric's logs, in each state and in neither: 142 hits, her full hitpoints beside them. */
	@Test
	public void theSkullsHitAtEachScaleSeen()
	{
		// {full hitpoints, the hit}: a party of 2 and of 3.
		final int[][] seen = {{3780, 180}, {3910, 200}, {4010, 200}, {4050, 200}, {4080, 200}, {5620, 280}, {5770, 280}};
		for (int[] s : seen)
		{
			// The fit the rules' source gives: 5% of her full hitpoints, to the nearest 20.
			assertEquals(s[1], 20 * Math.round(s[0] * 0.05 / 20));
			for (String state : new String[]{"away", "back"})
			{
				assertEquals("the skull mechanic", mechanic(P3_WARDEN, s[1], 1500, state).name);
			}
			assertNull(mechanic(P3_WARDEN, s[1], 1500));
		}
		// Alone (2,020 to 2,080) it is the room's without a rule: the rule names it, and takes no partner's 100.
		assertEquals("the skull mechanic", RoomDamage.ruleFor(RULES.forNpc(P3_WARDEN).roomDamage, 100, 1500,
			"back"::equals).name);
		assertNull(mechanic(P3_WARDEN, 100, 1500, "away", "back"));
	}

	@Test
	public void theEleventhsFourStillAre()
	{
		// [7726], [7792], [7876], [7961] of 11-11 at 3094, 2376, 1526 and 725 left, each the tick after 9680.
		final ModifierTracker tracker = new ModifierTracker(line -> { });
		tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, 7617);
		final int[][] returns = {{7726, 3094}, {7792, 2376}, {7876, 1526}, {7961, 725}};
		for (int[] r : returns)
		{
			tracker.onNpcId(INDEX, NAME, P3, P3_AWAY, r[0] - 17);
			tracker.onBossAnim(INDEX, NAME, P3, SKULL_ANIM, r[0] - 1);
			tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, r[0] - 1);
			final BossRules.RoomDamageRule rule = judged(tracker, 200, r[1], r[0]);
			assertEquals("the skull mechanic", rule.name);
			assertEquals("skull mechanic", rule.label);
			assertTrue(rule.evenWithOthers);
		}
		// Killing her below 200 with what was left as she comes back: still the mechanic's.
		assertEquals("the skull mechanic", mechanic(P3_WARDEN, 150, 150, "back").name);
		// No state open, not 200: a player's, as before.
		assertNull(mechanic(P3_WARDEN, 200, 3094));
		assertNull(mechanic(P3_WARDEN, 199, 3094, "back"));
		assertNull(mechanic(P3_WARDEN, 45, 3094, "away"));
	}

	@Test
	public void awayClosesOnItsOwnIfNinetySixEightyIsMissed()
	{
		final ModifierTracker tracker = new ModifierTracker(line -> { });
		tracker.onNpcId(INDEX, NAME, P3, P3_WARDEN, 100);
		tracker.onNpcId(INDEX, NAME, P3, P3_AWAY, 200);
		assertTrue(tracker.isOpen(INDEX, "away", 239));
		assertFalse(tracker.isOpen(INDEX, "away", 240));
		assertNull(judged(tracker, 200, 3000, 241));
	}

	@Test
	public void theObeliskAndTheOtherRoomsAreUnchanged()
	{
		// P1's obelisk and P2 have no mechanic rule; Araxxor's and the Judge's room damage still only name a splat.
		assertNull(mechanic(11751, 200, 600, "away", "back"));
		assertNull(mechanic(EXPOSED, 200, 5000, "away", "back"));
		assertNull(mechanic(13668, 80, 1000, "away", "back", "enraged"));
		assertNull(mechanic(14180, 15, 1000, "away", "back"));
		final BossRules.RulesFile file = new Gson().fromJson(new java.io.InputStreamReader(
			BossRules.class.getResourceAsStream("boss-rules.json"), java.nio.charset.StandardCharsets.UTF_8),
			BossRules.RulesFile.class);
		for (BossRules.Boss b : file.bosses)
		{
			if (b.roomDamage == null)
			{
				continue;
			}
			for (BossRules.RoomDamageRule r : b.roomDamage)
			{
				// T-323: but the 100, seen only alone in the raid.
				assertEquals(b.name + ": " + r.name, "The Wardens, phase 3".equals(b.name) && r.amounts[0] != 100,
					r.evenWithOthers);
			}
		}
		// The rule names the splat for a solo raid too, where it was already the room's.
		assertEquals("the skull mechanic", RoomDamage.ruleFor(RULES.forNpc(P3_WARDEN).roomDamage, 200, 3094,
			"back"::equals).name);
	}

	@Test
	public void enragedStaysShutOnAReturnFromHerUntargetableForm()
	{
		final List<String> lines = new ArrayList<>();
		final ModifierTracker tracker = new ModifierTracker(lines::add);
		final BossRules.DamageModifierRules rules = RULES.forNpc(P3_WARDEN).damageModifiers;
		final String name = "The Wardens, phase 3";
		tracker.onNpcId(42537, name, rules, P3_WARDEN, 7617);
		tracker.onHitpoints(42537, name, rules, 3935, 4010, 7618);
		// Away and back, four times, her hitpoints never at 5% nor healed: no "enraged on".
		int t = 7708;
		for (int i = 0; i < 4; i++)
		{
			tracker.onNpcId(42537, name, rules, P3_AWAY, t);
			tracker.onNpcId(42537, name, rules, P3_WARDEN, t + 17);
			t += 70;
		}
		for (String l : lines)
		{
			assertFalse(l, l.contains("enraged on") || l.contains("enraged off"));
		}
		assertFalse(tracker.isOpen(42537, "enraged", t));
		// The heal at [8001] opens it, and from then a return logs it on.
		tracker.onHitpoints(42537, name, rules, 205, 4010, 8000);
		tracker.onHitpoints(42537, name, rules, 984, 4010, 8001);
		assertTrue(lines.toString(), lines.get(lines.size() - 1).startsWith(
			"MOD The Wardens, phase 3: enraged on at tick 8001 (healed 19% to 984 of 4010 hitpoints"));
		assertTrue(tracker.isOpen(42537, "enraged", 8002));
		tracker.onNpcId(42537, name, rules, P3_AWAY, 8050);
		tracker.onNpcId(42537, name, rules, P3_WARDEN, 8067);
		assertEquals("MOD The Wardens, phase 3: enraged on at tick 8067 (npc 11762)", lines.get(lines.size() - 1));
	}
}
