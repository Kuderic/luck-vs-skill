package com.pvmlogs;

import static com.pvmlogs.LedgerRows.Colour.BETTER;
import static com.pvmlogs.LedgerRows.Colour.COST;
import static com.pvmlogs.LedgerRows.Colour.DEAD;
import static com.pvmlogs.LedgerRows.Colour.NEUTRAL;
import static com.pvmlogs.LedgerRows.Colour.WARNING;
import static com.pvmlogs.LedgerRows.FontRole.BODY;
import static com.pvmlogs.LedgerRows.FontRole.DETAIL;
import static com.pvmlogs.LedgerRows.FontRole.EMPHASIS;
import static com.pvmlogs.LedgerRows.FontRole.VALUE;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.pvmlogs.LedgerExamples.FakeScope;
import com.pvmlogs.LedgerRows.Colour;
import com.pvmlogs.LedgerRows.Row;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * The DPS box's rows, the figures behind them and the side panel
 * ({@link LedgerRows.Numbers}, {@link LedgerRows.Scope}), and the formatting
 * they share, from the spec's worked examples. T-241: the fight overlay's rows
 * for every state, and their tests, are gone.
 */
public class LedgerRowsTest
{
	private static Row r(String left, String right, LedgerRows.FontRole lf, LedgerRows.FontRole rf, Colour lc, Colour rc)
	{
		return new Row(left, right, lf, rf, lc, rc, null, ticksShort(right));
	}

	/**
	 * T-117: the short form a row with ticks or a setup part's damage in it carries for a box saved too narrow: {@code 86% (-25t)},
	 * {@code 97% (-45)}, {@code 7t}; null for anything else.
	 */
	static String ticksShort(String right)
	{
		final java.util.regex.Matcher cost = java.util.regex.Pattern.compile("(.*) \\(-([\\d,]+) ticks?\\)").matcher(right);
		if (cost.matches())
		{
			return cost.group(1) + " (-" + cost.group(2) + "t)";
		}
		// T-117: a setup part's damage, "97% (-45)".
		final java.util.regex.Matcher dmg = java.util.regex.Pattern.compile("(.*) \\(-([\\d,]+) dmg\\)").matcher(right);
		if (dmg.matches())
		{
			return dmg.group(1) + " (-" + dmg.group(2) + ")";
		}
		final java.util.regex.Matcher bare = java.util.regex.Pattern.compile("([\\d,]+) ticks?").matcher(right);
		return bare.matches() ? bare.group(1) + "t" : null;
	}

	private static Row b(String left, String right)
	{
		return r(left, right, BODY, BODY, NEUTRAL, NEUTRAL);
	}

	private static Row d(String left, String right, Colour rc)
	{
		return r(left, right, DETAIL, DETAIL, NEUTRAL, rc);
	}

	private static Row d(String left, String right)
	{
		return d(left, right, NEUTRAL);
	}

	/** Execution, the Summary's head and the DPS overlay's DPS: bold label, regular value (T-073). */
	private static Row main(String left, String right)
	{
		return r(left, right, EMPHASIS, VALUE, NEUTRAL, NEUTRAL);
	}

	/** The DPS overlay's attack row: the attack's name alone (T-073), its DPS on the row under it. */
	private static final Row TENTACLE = attack("Abyssal tentacle", "", "Abyssal tentacle");
	private static final Row TENTACLE_DPS = r("DPS", "5.5", EMPHASIS, VALUE, NEUTRAL, NEUTRAL);

	/** "Damage/expected", which falls back to "Damage" on a panel too narrow for it. */
	private static Row damage(String figures, Colour rc)
	{
		return new Row("Damage/expected", figures, EMPHASIS, VALUE, NEUTRAL, rc, "Damage");
	}

	/** The DPS overlay's attack row: the attack's name, and the short form the overlay may cut it to. */
	private static Row attack(String name, String right, String shortName)
	{
		return new Row(name, right, EMPHASIS, VALUE, NEUTRAL, NEUTRAL, shortName);
	}

	private static void assertRows(List<Row> expected, List<Row> actual)
	{
		assertEquals(String.join("\n", lines(expected)), String.join("\n", lines(actual)));
	}

	private static String[] lines(List<Row> rows)
	{
		return rows.stream().map(Row::toString).toArray(String[]::new);
	}

	// ---- every state ----

	@Test
	public void theLoadoutOverlaysRows()
	{
		assertRows(Arrays.asList(
			TENTACLE,
			TENTACLE_DPS,
			d(" max hit", "49"),
			d(" accuracy", "54%"),
			main("Spec", ""),
			d(" max hit", "50"),
			d(" accuracy", "71%"),
			d(" expected", "17.8 dmg")),
			LedgerRows.loadout(LedgerExamples.loadout(), false));
	}

	@Test
	public void theLoadoutHidesUnknownsAndTheSpecRowWithoutASpecWeapon()
	{
		final LedgerRows.Loadout l = new LedgerRows.Loadout();
		l.maxHit = 41;
		assertRows(Arrays.asList(attack("Loadout", "", "Loadout"), d(" max hit", "41")), LedgerRows.loadout(l, false));
	}

	// ---- T-073: no DPS row; bold labels, regular figures ----

	// ---- gear (Eric, 2026-10-26) ----

	// ---- drained (T-016, Eric's option A) ----

	/** Ten attacks, six of them below base, each set up for 90% of what it could have been and all of that the boost. */
	private static Fight drainedFight()
	{
		final Fight f = new Fight("Vardorvis", NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		for (int i = 0; i < 10; i++)
		{
			f.recordAttackMade(false, 0.0, i < 6);
			f.recordAttackResolved(true, true, 9, 10, 1, 0);
			f.recordExpected(40, 0.5, 10);
		}
		f.recordDamageDealt(100, 1L, true);
		return f;
	}

	// ---- your average (Eric, 2026-10-26) ----

	// ---- the loadout ----

	@Test
	public void theExpectedDpsSitsBesideTheAttackWithTheSpecsExpectedDamageUnder()
	{
		final LedgerRows.Loadout l = new LedgerRows.Loadout();
		l.attack = "Fire Surge";
		l.dps = 6.1;
		assertEquals(Arrays.asList(attack("Fire Surge", "", "Fire Surge"), main("DPS", "6.1")),
			LedgerRows.loadout(l, false));
		final LedgerRows.Loadout claws = new LedgerRows.Loadout();
		claws.attack = "Burning claws";
		claws.maxHit = 41;
		claws.specMaxHit = 110;
		claws.specAccuracy = 0.62;
		claws.specAverage = 33.4;
		// T-077: the spec's own section.
		final List<Row> rows = LedgerRows.loadout(claws, false);
		assertEquals(Arrays.asList(main("Spec", ""), d(" max hit", "110"), d(" accuracy", "62%"), d(" expected", "33.4 dmg")),
			rows.subList(rows.size() - 4, rows.size()));
	}

	@Test
	public void theRaidAndTripAddUpDamageTaken()
	{
		final Fight f = new Fight("Zebak", NpcIds.GOBLIN, 1, 700, 0L, RaidType.TOMBS_OF_AMASCUT, 1);
		f.recordAttackMade(false, 1.0);
		f.recordDamageTaken(31, 1L);
		f.recordDamageTaken(12, 2L);
		final Encounter room = new Encounter("Zebak", RaidType.TOMBS_OF_AMASCUT, 0L);
		room.add(f);
		final Raid raid = new Raid(RaidType.TOMBS_OF_AMASCUT, 1, 0L);
		raid.add(room);
		assertEquals(43, LedgerRows.of(raid).damageTaken());
		final SessionTotals trip = new SessionTotals(0L);
		trip.recordDamageTaken(31);
		trip.recordDamageTaken(-5);
		trip.reset(1L);
		assertEquals(0, trip.getDamageTaken());
	}

	@Test
	public void aLoadoutWithNothingKnownShowsNothingNotEvenTheWarning()
	{
		assertTrue(LedgerRows.loadout(new LedgerRows.Loadout(), true).isEmpty());
	}

	@Test
	public void theWarningHeadsTheLoadoutOverlay()
	{
		// The accuracy is the figure bad boss data gets wrong (Vardorvis read 98% before T-001).
		assertRows(Arrays.asList(
			r("! Boss data unsure", "", BODY, BODY, WARNING, NEUTRAL),
			TENTACLE,
			TENTACLE_DPS,
			d(" max hit", "49"),
			d(" accuracy", "54%"),
			main("Spec", ""),
			d(" max hit", "50"),
			d(" accuracy", "71%"),
			d(" expected", "17.8 dmg")),
			LedgerRows.loadout(LedgerExamples.loadout(), true));
	}

	// ---- settings ----

	// ---- section 8's numbers ----

	@Test
	public void numbersMatchTheSpecsArithmetic()
	{
		final LedgerRows.Numbers kill = new LedgerRows.Numbers(LedgerExamples.kill());
		assertEquals(136.8, kill.clock, 1e-9);
		// 136.8 x (688 - 778) / (778 + 80)
		assertEquals(-14.35, kill.luck, 0.01);
		assertEquals(122.45, kill.expectedDuration, 0.01);
		// T-134: DPS is all your damage over the scored clock, (688 + 80) / 136.8; the weapon's alone, 688 / 136.8.
		assertEquals(5.61, kill.dps, 0.01);
		assertEquals(5.03, kill.weaponDps, 0.01);
		// Against the expected and the same thrall: (778 + 80) / 136.8.
		assertEquals(6.27, kill.expectedDps, 0.01);
		// T-038: uptime counts the 25 idle ticks, not the 7 eating. 89.0% x 0.98 = 87.3%, up from 84%.
		assertEquals((1 - 25.0 / 228) * 0.98, kill.execution, 1e-9);
		assertEquals(15.0, kill.uptimeCost, 1e-9);
		assertEquals(4.2, kill.eatingCost, 1e-9);
		// The setup's seconds don't move: it applies to the time spent attacking either way.
		assertEquals(2.352, kill.setupCost, 1e-9);

		assertEquals(-7.54, new LedgerRows.Numbers(LedgerExamples.midFight()).luck, 0.01);
		assertEquals(-15.0, new LedgerRows.Numbers(LedgerExamples.ended()).luck, 0.01);
		assertEquals(-13.53, new LedgerRows.Numbers(LedgerExamples.trip()).luck, 0.01);
		assertEquals(13.46, new LedgerRows.Numbers(LedgerExamples.raid()).luck, 0.01);
		assertTrue(Double.isNaN(new LedgerRows.Numbers(LedgerExamples.noData()).luck));
	}

	@Test
	public void setupSecondsSplitWithPrayerTakingTheRest()
	{
		final LedgerRows.Numbers raid = new LedgerRows.Numbers(LedgerExamples.raid());
		assertEquals(19.872, raid.setupCost, 1e-9);
		assertEquals(6, raid.boostCost, 1e-9);
		assertEquals(2, raid.gearCost, 1e-9);
		assertEquals(11.872, raid.prayerCost, 1e-9);
	}

	@Test
	public void boostAndGearCostsOverTheSetupLossAreScaledToFitAndPrayerGetsNothing()
	{
		final FakeScope s = LedgerExamples.kill();
		s.efficiency = 0.98;
		s.boostCostShare = 0.03;
		s.switchCostShare = 0.01;
		final LedgerRows.Numbers n = new LedgerRows.Numbers(s);
		assertEquals(n.setupCost * 0.75, n.boostCost, 1e-9);
		assertEquals(n.setupCost * 0.25, n.gearCost, 1e-9);
		assertEquals(0, n.prayerCost, 1e-9);
	}

	@Test
	public void luckIsUnknownWithoutAClockOrAnExpectedSide()
	{
		final FakeScope s = LedgerExamples.kill();
		s.combatTicks = 0;
		assertTrue(Double.isNaN(new LedgerRows.Numbers(s).luck));
		assertTrue(Double.isNaN(new LedgerRows.Numbers(s).dps));
		final FakeScope t = LedgerExamples.kill();
		t.expectedDamage = 0;
		assertTrue(Double.isNaN(new LedgerRows.Numbers(t).luck));
	}

	// ---- thresholds ----

	@Test
	public void luckColourNeedsASecondAndTwoPercentOfTheClock()
	{
		// Short fight: the second is the bar.
		assertEquals(NEUTRAL, LedgerRows.luckColour(0.99, 20));
		assertEquals(BETTER, LedgerRows.luckColour(1.0, 20));
		assertEquals(COST, LedgerRows.luckColour(-1.0, 20));
		// Long fight: 2% of 100 s is 2 s.
		assertEquals(NEUTRAL, LedgerRows.luckColour(1.99, 100));
		assertEquals(BETTER, LedgerRows.luckColour(2.0, 100));
		assertEquals(NEUTRAL, LedgerRows.luckColour(-1.99, 100));
		assertEquals(COST, LedgerRows.luckColour(-2.0, 100));
		assertEquals(NEUTRAL, LedgerRows.luckColour(Double.NaN, 100));
	}

	// ---- formats ----

	@Test
	public void luckAndTheAverageReadInWordsNotSigns()
	{
		// Eric, 2026-10-26: "+10 s" read as ten seconds added to the kill. Positive is time saved.
		assertEquals("14 s faster", LedgerRows.fasterOrSlower(14.4));
		assertEquals("14 s slower", LedgerRows.fasterOrSlower(-14.35));
		assertEquals("8 s slower", LedgerRows.fasterOrSlower(-7.54));
		assertEquals("13 s faster", LedgerRows.fasterOrSlower(13.46));
		// Half away from zero.
		assertEquals("3 s faster", LedgerRows.fasterOrSlower(2.5));
		assertEquals("3 s slower", LedgerRows.fasterOrSlower(-2.5));
		assertEquals("1 s faster", LedgerRows.fasterOrSlower(0.5));
		assertEquals("1 s slower", LedgerRows.fasterOrSlower(-0.5));
		assertEquals("even", LedgerRows.fasterOrSlower(0.49));
		assertEquals("even", LedgerRows.fasterOrSlower(-0.49));
		assertEquals("even", LedgerRows.fasterOrSlower(-0.0));
	}

	@Test
	public void clocks()
	{
		// Whole seconds, counted up, while fighting and once ended alike: no tenths.
		assertEquals("1:13", LedgerRows.clock(122));
		assertEquals("0:00", LedgerRows.clock(0));
		assertEquals("0:00", LedgerRows.clock(1));
		assertEquals("0:01", LedgerRows.clock(2));
		assertEquals("2:16", LedgerRows.clock(228));
		assertEquals("2:01", LedgerRows.clock(202));
		// m:ss, h:mm:ss past an hour.
		assertEquals("12:40", LedgerRows.clock(1267));
		assertEquals("59:59", LedgerRows.clock(5999));
		assertEquals("1:00:00", LedgerRows.clock(6000));
		assertEquals("1:05:03", LedgerRows.clock(6505));
		// Expected times: whole seconds, cut down like the clock.
		assertEquals("2:02", LedgerRows.duration(122.45));
		assertEquals("12:26", LedgerRows.duration(746.68));
		assertEquals("0:00", LedgerRows.duration(-3));
	}

	@Test
	public void unknownGlyphIsTheEmDash()
	{
		assertEquals("—", LedgerRows.UNKNOWN);
	}

	// ---- the attack's name (Eric, 2026-10-26: "Abyssal tentacle (or)" made the panel wrap) ----

	@Test
	public void theAttacksNameDropsTheItemsVariantTag()
	{
		assertEquals("Abyssal tentacle", LedgerRows.attackLabel("Abyssal tentacle (or)"));
		assertEquals("Bow of faerdhinen", LedgerRows.attackLabel("Bow of faerdhinen (c)"));
		assertEquals("Dragon dagger", LedgerRows.attackLabel("Dragon dagger (p++)"));
		assertEquals("Trident of the swamp", LedgerRows.attackLabel("Trident of the swamp (e)"));
		// T-071: a kill saved as weapon (Spell) shows the spell, variant tag and all.
		assertEquals("Fire Surge", LedgerRows.attackLabel("Purging staff (Fire Surge)"));
		assertEquals("Ice Barrage", LedgerRows.attackLabel("Kodai wand (or) (Ice Barrage)"));
		assertEquals("Twisted bow", LedgerRows.attackLabel("Twisted bow"));
		assertNull(LedgerRows.attackLabel(null));
		assertNull(LedgerRows.attackLabel(" (or)"));
	}

	@Test
	public void theLoadoutRowShowsTheCleanName()
	{
		final LedgerRows.Loadout l = new LedgerRows.Loadout();
		l.attack = "Abyssal tentacle (or)";
		l.dps = 5.5;
		assertEquals(Arrays.asList(TENTACLE, TENTACLE_DPS), LedgerRows.loadout(l, false));
	}

	@Test
	public void theAttacksNameHasNoShorterFormThanItself()
	{
		// T-071: the spell alone was the short form of staff (Spell); now it is the name, and a name is cut as it is.
		final LedgerRows.Loadout scythe = new LedgerRows.Loadout();
		scythe.attack = "Sanguine scythe of vitur";
		scythe.dps = 9.0;
		assertEquals("Sanguine scythe of vitur", LedgerRows.loadout(scythe, false).get(0).shortLeft);
	}

	@Test
	public void aNameIsCutWithAnEllipsisUntilItFits()
	{
		// 7 px a character, the ellipsis included.
		final java.util.function.ToIntFunction<String> width = t -> t.length() * 7;
		assertEquals("Sanguine scythe of vitur", LedgerRows.cut("Sanguine scythe of vitur", width, 168));
		assertEquals("Sanguine scythe\u2026", LedgerRows.cut("Sanguine scythe of vitur", width, 112));
		// No space left before the ellipsis.
		assertEquals("Sanguine\u2026", LedgerRows.cut("Sanguine scythe of vitur", width, 69));
		assertEquals("\u2026", LedgerRows.cut("Sanguine scythe of vitur", width, 7));
		assertEquals("", LedgerRows.cut("Sanguine scythe of vitur", width, 6));
	}

	// ---- Summary (Eric, 2026-10-26) ----

	// ---- the luck % (Eric, 2026-10-27: "add back in the luck %") ----

	// ---- damage taken, after the fight (T-019) ----

	@Test
	public void roomRaidAndTripScopesAllCarryTheDamageTakenBreakdown()
	{
		final Fight f = new Fight("Zebak", NpcIds.GOBLIN, 1, 700, 0L, RaidType.TOMBS_OF_AMASCUT, 1);
		f.recordAttackMade(false, 1.0);
		f.recordHitTaken(31, true, 1L);
		f.recordHitTaken(12, false, 2L);
		f.recordDotTaken(6, 3L);
		final Encounter room = new Encounter("Zebak", RaidType.TOMBS_OF_AMASCUT, 0L);
		room.add(f);
		final Raid raid = new Raid(RaidType.TOMBS_OF_AMASCUT, 1, 0L);
		raid.add(room);
		final SessionTotals trip = new SessionTotals(0L);
		trip.recordHitTaken(31, true);
		trip.recordHitTaken(12, false);
		trip.recordDotTaken(6);
		for (LedgerRows.Scope scope : Arrays.asList(LedgerRows.of(room), LedgerRows.of(raid)))
		{
			assertEquals(43, scope.damageTaken());
			assertEquals(6, scope.dotTaken());
			assertEquals(31, scope.biggestHitTaken());
			assertEquals(31, scope.damageTakenUnprotected());
		}
	}

	// ---- T-023: reflected damage in O, and rates over the scored fights ----

	@Test
	public void reflectedDamageIsLuckNeutralLikeThrallAndDot()
	{
		// Eric's kill: 688 dealt against 778 expected, thrall 80. With 20 of recoil the same gap is spread over more of the
		// boss's HP that wasn't the weapon's rolls, so it costs fewer seconds.
		final FakeScope kill = LedgerExamples.kill();
		final double without = new LedgerRows.Numbers(kill).luck;
		kill.reflectDamage = 20;
		final double with = new LedgerRows.Numbers(kill).luck;
		assertEquals(136.8 * (688 - 778) / (778 + 80 + 20.0), with, 1e-9);
		assertTrue(with > without);
	}

	@Test
	public void uptimeStillCountsEveryTickInTheRoom()
	{
		// Idle on a respiratory system is still idle: the lost ticks are over the whole room's.
		final FakeScope sire = LedgerExamples.kill();
		sire.combatTicks = 186;
		sire.scoredCombatTicks = 120;
		final LedgerRows.Numbers whole = new LedgerRows.Numbers(sire);
		sire.scoredCombatTicks = -1;
		assertEquals(new LedgerRows.Numbers(sire).uptime, whole.uptime, 1e-12);
		assertEquals(new LedgerRows.Numbers(sire).uptimeCost, whole.uptimeCost, 1e-12);
	}

	@Test
	public void aRealRoomScoresOverItsScoredFightsOnly()
	{
		final Encounter room = new Encounter("Hespori", null, 0L);
		final Fight scored = new Fight("Hespori", NpcIds.GOBLIN, 1, 425, 0L, null, 0);
		for (int i = 0; i < 10; i++)
		{
			scored.recordAttackMade(false, 1.0);
			scored.recordExpected(40, 0.5, 10);
		}
		scored.recordDamageDealt(80, 1L, true);
		// Any id on EncounterGroup's unscored list: here a Hespori flower.
		final Fight unscored = new Fight("Flower", net.runelite.api.gameval.NpcID.HESPORI_HEALER_ACTIVE, 2, 50, 0L, null, 0);
		assertFalse(unscored.isScored());
		unscored.recordAttackMade(false, 1.0);
		for (int i = 0; i < 4; i++)
		{
			unscored.recordTickSpent();
		}
		room.add(scored);
		room.add(unscored);
		final Raid raid = new Raid(RaidType.TOMBS_OF_AMASCUT, 1, 0L);
		raid.add(room);
		assertEquals(5, unscored.getCombatTicks());
		assertEquals(room.getCombatTicks() - 5, room.getScoredCombatTicks());
		assertEquals(scored.getCombatTicks(), LedgerRows.of(room).scoredCombatTicks());
		assertEquals(scored.getCombatTicks(), LedgerRows.of(raid).scoredCombatTicks());
		assertTrue(LedgerRows.of(room).combatTicks() > LedgerRows.of(room).scoredCombatTicks());
	}

	// ---- T-025: O on scored fights only; the trip timed on scored ticks ----

	// ---- T-030: the spec as two rows, with what it deals beyond its hits ----

	@Test
	public void burningClawsShowTheirBurnInTheSpecDamage()
	{
		final LedgerRows.Loadout claws = new LedgerRows.Loadout();
		claws.attack = "Burning claws";
		claws.maxHit = 41;
		claws.specMaxHit = 48;
		claws.specAccuracy = 0.71;
		claws.specAverage = 17.8;
		claws.specExtra = 8.2;
		claws.specExtraKind = "burn";
		final List<Row> rows = LedgerRows.loadout(claws, false);
		assertEquals(d(" accuracy", "71%"), rows.get(rows.size() - 2));
		// The total, burn and all, then the burn named; on a narrow box the total alone (T-077).
		assertEquals(new Row(" expected", "26.0 dmg (8.2 burn)", DETAIL, DETAIL, NEUTRAL, NEUTRAL, null, "26.0 dmg"),
			rows.get(rows.size() - 1));
	}

	@Test
	public void burningClawsExpectedBurnByHand()
	{
		// Wiki: each damaging hitsplat burns at 15% / 30% / 45% by which roll connected first; 10 a burn.
		// Damaging hitsplats: 3 when the first roll connects (25-25-50), 2 on the second (50-50-0), 1 on the third.
		// At a per-roll accuracy a = 0.6:
		//   first:  a              = 0.6    x 3 x 0.15 x 10 = 2.70
		//   second: (1 - a) a      = 0.24   x 2 x 0.30 x 10 = 1.44
		//   third:  (1 - a)^2 a    = 0.096  x 1 x 0.45 x 10 = 0.432
		//   all miss: no burn.                         total = 4.572
		assertEquals(4.572, CombatCalc.burningClawsBurnAverage(0.6), 1e-9);
		assertEquals(4.5, CombatCalc.burningClawsBurnAverage(1.0), 1e-9);
		assertEquals(0.0, CombatCalc.burningClawsBurnAverage(0.0), 1e-9);
	}

	// ---- T-029: Luck as top/bottom percent ----

	@Test
	public void eachBandAndItsColour()
	{
		assertEquals("bottom 20%", LedgerRows.band(0.20));
		assertEquals("average", LedgerRows.band(0.25));
		assertEquals("average", LedgerRows.band(0.5));
		assertEquals("average", LedgerRows.band(0.75));
		assertEquals("top 25%", LedgerRows.band(0.7501));
		assertEquals("top 10%", LedgerRows.band(0.9));
		assertEquals(COST, LedgerRows.percentileBand(0.20));
		assertEquals(NEUTRAL, LedgerRows.percentileBand(0.5));
		assertEquals(BETTER, LedgerRows.percentileBand(0.9));
	}

	@Test
	public void neverTopOrBottomZero()
	{
		assertEquals("bottom 1%", LedgerRows.band(0.003));
		assertEquals("bottom 1%", LedgerRows.band(0.0));
		assertEquals("top 1%", LedgerRows.band(0.999));
		assertEquals("top 1%", LedgerRows.band(1.0));
	}

	@Test
	public void roomRaidAndTripSumTheirVariance()
	{
		final Fight a = new Fight("Vardorvis", NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		a.recordExpected(40, 0.7, 14, 150);
		a.recordDamageDealt(10, 1L, true);
		final Fight b = new Fight("Vardorvis", NpcIds.GOBLIN, 2, 700, 0L, null, 0);
		b.recordExpected(40, 0.7, 14, 250);
		final Encounter room = new Encounter("Vardorvis", null, 0L);
		room.add(a);
		room.add(b);
		assertEquals(400, LedgerRows.of(room).damageVariance(), 1e-9);
		final Raid raid = new Raid(RaidType.TOMBS_OF_AMASCUT, 1, 0L);
		raid.add(room);
		assertEquals(400, LedgerRows.of(raid).damageVariance(), 1e-9);
		// 10 dealt against 28 expected over a spread of 400: z = -0.9.
		assertEquals(DamageMoments.phi(-0.9), new LedgerRows.Numbers(LedgerRows.of(room)).percentile, 1e-12);
	}

	// ---- T-038: Execution without eating; eating as its own line ----

	/** A fight of {@code attacks} attacks, {@code spent} cooldown ticks, then {@code idle} and {@code eating} lost ticks, fed to the trip too. */
	private static Fight ticks(int attacks, int spent, int idle, int eating, SessionTotals trip)
	{
		final Fight f = new Fight("Vardorvis", NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		for (int i = 0; i < attacks; i++)
		{
			f.recordAttackMade(false);
			trip.recordAttackMade(false);
		}
		for (int i = 0; i < spent; i++)
		{
			f.recordTickSpent();
			trip.recordTickSpent(true);
		}
		for (int i = 0; i < idle; i++)
		{
			f.recordTickLost(false);
			trip.recordTickLost(false, true);
		}
		for (int i = 0; i < eating; i++)
		{
			f.recordTickLost(true);
			trip.recordTickLost(true, true);
		}
		return f;
	}

	@Test
	public void aRoomARaidAndATripLeaveEatingOutOfUptime()
	{
		final SessionTotals trip = new SessionTotals(0L);
		final Encounter room = new Encounter("Vardorvis", null, 0L);
		// 10 + 4 + 3 + 2 = 19 ticks and 5 + 0 + 1 + 4 = 10: 29 ticks, 4 idle, 6 eating.
		room.add(ticks(10, 4, 3, 2, trip));
		room.add(ticks(5, 0, 1, 4, trip));
		final Raid raid = new Raid(RaidType.TOMBS_OF_AMASCUT, 1, 0L);
		raid.add(room);
		for (LedgerRows.Scope scope : Arrays.asList(LedgerRows.of(room), LedgerRows.of(raid)))
		{
			assertEquals(29, scope.combatTicks());
			final LedgerRows.Numbers n = new LedgerRows.Numbers(scope);
			assertEquals(1 - 4.0 / 29, n.uptime, 1e-12);
			assertEquals(4 * 0.6, n.uptimeCost, 1e-12);
			assertEquals(6 * 0.6, n.eatingCost, 1e-12);
		}
	}

	// ---- T-043: avoidable eating in Execution, after the fight only ----

	/** Damage taken after a ruled fight: its avoidable part, and the taken figure alone as the narrow form. */
	private static Row taken(String right, String shortRight)
	{
		return new Row(" damage taken", right, DETAIL, DETAIL, NEUTRAL, NEUTRAL, null, shortRight);
	}

	/** A fight of {@code ticks} combat ticks, {@code eating} of them eating, ended, with T-041's figures when ruled. */
	private static Fight ruled(int ticks, int eating, double avoidableTicks, int avoidableHp, boolean rules,
		SessionTotals trip)
	{
		final Fight f = new Fight("Vardorvis", NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		f.recordAttackMade(false);
		trip.recordAttackMade(false);
		for (int i = 1; i < ticks - eating; i++)
		{
			f.recordTickSpent();
			trip.recordTickSpent(true);
		}
		for (int i = 0; i < eating; i++)
		{
			f.recordTickLost(true);
			trip.recordTickLost(true, true);
		}
		f.recordDamageTaken(avoidableHp * 2, 1L);
		if (rules)
		{
			f.recordAvoidable(1, avoidableHp, java.util.Collections.singletonMap("axe", avoidableHp), avoidableTicks, 40,
				"default");
		}
		f.end(true, 1L);
		trip.recordFightEnded(true, f, 1L);
		return f;
	}

	@Test
	public void aRoomARaidAndATripSumTheirRuledFightsOnly()
	{
		final SessionTotals trip = new SessionTotals(0L);
		final Encounter room = new Encounter("Vardorvis", null, 0L);
		// Two ruled kills (10 and 6 avoidable eating ticks) and one unruled fight, which says nothing.
		room.add(ruled(100, 20, 10, 50, true, trip));
		room.add(ruled(100, 10, 6, 30, true, trip));
		room.add(ruled(50, 5, 0, 0, false, trip));
		final Raid raid = new Raid(RaidType.TOMBS_OF_AMASCUT, 1, 0L);
		raid.add(room);
		for (LedgerRows.Scope scope : Arrays.asList(LedgerRows.of(room), LedgerRows.of(raid)))
		{
			assertEquals(16, scope.avoidableEatingTicks(), 1e-9);
			assertEquals(80, scope.damageTakenAvoidable());
			final LedgerRows.Numbers n = new LedgerRows.Numbers(scope);
			assertEquals(16 * 0.6, n.avoidableEatingCost, 1e-9);
			assertEquals(1 - 16.0 / scope.combatTicks(), n.avoidableEatingShare, 1e-12);
		}
		// A room with no ruled fight has no figure.
		final Encounter unruled = new Encounter("Goblin", null, 0L);
		unruled.add(ruled(50, 5, 0, 0, false, new SessionTotals(0L)));
		assertTrue(Double.isNaN(new LedgerRows.Numbers(LedgerRows.of(unruled)).avoidableEatingCost));
	}

	// ---- T-051: tracked defence, live and after the kill ----

	/** A scored fight on Defence 215 that ended at {@code end}, worth {@code value} damage, {@code specLuck} of it luck. */
	private static Fight drainedFight(int end, double value, double specLuck, SessionTotals trip)
	{
		final Fight f = new Fight("Vardorvis", NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		f.recordAttackMade(false);
		trip.recordAttackMade(false);
		for (int i = 0; i < 99; i++)
		{
			f.recordTickSpent();
			trip.recordTickSpent(true);
		}
		f.recordExpected(40, 0.7, 14, 150);
		trip.recordExpected(0.7, 14, 150);
		final DrainRecord r = new DrainRecord();
		r.defenceBase = 215;
		r.defenceStart = 215;
		r.defenceEnd = end;
		r.magicBase = 150;
		r.magicStart = 150;
		r.magicEnd = 150;
		f.recordDrain(r);
		// No variance shift; spec luck is -expectedShift.
		f.recordSpecOutcomes(-specLuck, 0, value, value - specLuck);
		f.end(true, 1L);
		trip.recordFightEnded(true, f, 1L);
		return f;
	}

	@Test
	public void aRoomARaidAndATripSumTheDrainsAndTheSpecs()
	{
		final SessionTotals trip = new SessionTotals(0L);
		final Encounter room = new Encounter("Vardorvis", null, 0L);
		room.add(drainedFight(180, 100, 20, trip));
		room.add(drainedFight(145, 82, -5, trip));
		final Raid raid = new Raid(RaidType.TOMBS_OF_AMASCUT, 1, 0L);
		raid.add(room);
		for (LedgerRows.Scope scope : Arrays.asList(LedgerRows.of(room), LedgerRows.of(raid)))
		{
			assertEquals(182, scope.drainValueDamage(), 1e-9);
			assertEquals(15, scope.specLuckDamage(), 1e-9);
			// The seconds as luck turns damage into time: the scored clock over expected plus other damage.
			final LedgerRows.Numbers n = new LedgerRows.Numbers(scope);
			assertEquals(n.scoredClock * 182 / (n.expected + n.other), scope.luckSeconds(182), 1e-9);
		}
		// The room's path: the first fight's start to the last fight's end.
		assertEquals(215, LedgerRows.of(room).defenceStart());
		assertEquals(145, LedgerRows.of(room).defenceEnd());
		assertEquals(-1, LedgerRows.of(raid).defenceStart());
	}
}
