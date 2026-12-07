package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-228, from Eric's logs of 2026-11-26 (the Royal Titans) and 2026-12-01 (Vorkath, the Moons).
 */
public class VorkathTitansZeroRollTest
{
	// ---- Vorkath: a form change carries what was taken off, not the level left ----

	private static DrainRule.Target vorkath(int defence)
	{
		// Defence, Magic, magic defence bonus, Attack, Strength, Ranged.
		return new DrainRule.Target(defence, 150, 240, 560, 308, 308, 0, 0, false, false, false, false);
	}

	@Test
	public void vorkathWakesUndrainedAtHisOwnDefence()
	{
		// He wakes through npc 8058, whose table entry is the quest's (Defence 164), into his own 214.
		final DrainRule.Target quest = vorkath(164);
		final DrainRule.State undrained = DrainRule.State.of(quest);
		assertEquals(214, DrainTracker.within(undrained, quest, vorkath(214)).defence);
		// Before, the 164 carried as the level: read as 50 drained, his shots scored at a chance of 0.84 for 0.80.
		final int attackRoll = 49489;
		assertEquals(0.843, CombatCalc.hitChanceFrom(attackRoll, (164 + 9) * (26 + 64)), 0.001);
		assertEquals(0.797, CombatCalc.hitChanceFrom(attackRoll, (214 + 9) * (26 + 64)), 0.001);
	}

	@Test
	public void aDrainCarriesAsTheLevelsTakenOff()
	{
		final DrainRule.Target quest = vorkath(164);
		final DrainRule.State hammered = new DrainRule.State(134, 150, 240, 560, 308, 308);
		// 30 off 164 is 30 off 214.
		assertEquals(184, DrainTracker.within(hammered, quest, vorkath(214)).defence);
		// No lower than 0 and no higher than the new base.
		final DrainRule.State flat = new DrainRule.State(0, 150, 240, 560, 308, 308);
		assertEquals(50, DrainTracker.within(flat, quest, vorkath(214)).defence);
		assertEquals(100, DrainTracker.within(DrainRule.State.of(vorkath(214)), vorkath(214), vorkath(100)).defence);
	}

	// ---- The Royal Titans: engaged in melee ends the boost ----

	@Test
	public void aTitanMovingBackTowardsThePlayersIsEngaged()
	{
		// Its footprint moved and the nearest player is nearer.
		assertTrue(DamageModifiers.approaching(10, 10, 4, 11, 10, 3));
		// The player walking up to a titan standing still isn't it.
		assertFalse(DamageModifiers.approaching(10, 10, 4, 10, 10, 3));
		// Moving away, or along.
		assertFalse(DamageModifiers.approaching(10, 10, 3, 9, 10, 4));
		assertFalse(DamageModifiers.approaching(10, 10, 3, 10, 11, 3));
	}

	@Test
	public void anyoneInItsMeleeDistanceEngagesIt()
	{
		assertFalse(new DamageModifiers.Engaged(false, 0, false).any());
		assertTrue(new DamageModifiers.Engaged(true, 0, false).any());
		// Another player cardinally next to it, the player 5 tiles off: no x6.
		assertTrue(new DamageModifiers.Engaged(false, 1, false).any());
		assertTrue(new DamageModifiers.Engaged(false, 0, true).any());
		// The gap: 0 next to it or under it, then the tiles between.
		assertEquals(0, DamageModifiers.gapOf(DamageModifiers.IN_MELEE));
		assertEquals(0, DamageModifiers.gapOf(DamageModifiers.DIAGONAL));
		assertEquals(0, DamageModifiers.gapOf(0));
		assertEquals(4, DamageModifiers.gapOf(5));
	}

	// ---- STATS CHECK: a successful roll that shows 0 isn't a miss ----

	@Test
	public void flatArmourMakesASuccessfulRollShowNought()
	{
		// The Eclipse Moon's +4 (shift -4): rolls 0 to 4 show 0 (the 0 pushed to 1, then 1 - 4), 5 of 25.
		assertEquals(5 / 25.0, CombatCalc.zeroShare(24, -4, true), 1e-9);
		// The Blood Moon's -2 adds 2: a successful roll always shows (at least 3).
		assertEquals(0, CombatCalc.zeroShare(24, 2, true), 1e-9);
		// Pushed and no armour: never 0. Not pushed: 1 in max + 1.
		assertEquals(0, CombatCalc.zeroShare(63, 0, true), 1e-9);
		assertEquals(1 / 64.0, CombatCalc.zeroShare(63, 0, false), 1e-9);
	}

	@Test
	public void eachShapeShowsBySplat()
	{
		final double a = 0.94;
		// One hit.
		assertEquals(a * 0.8, CombatCalc.shownChance(CombatCalc.OrdinaryShape.ONE, a, new int[]{24}, -4, true), 1e-9);
		// The dual macuahuitl at the Eclipse Moon: a first that rolled 0 can be shown by its second.
		final double z0 = 5 / 25.0;
		final double second = a * (1 - z0);
		assertEquals(a * (1 - z0 * (1 - second)),
			CombatCalc.shownChance(CombatCalc.OrdinaryShape.MACUAHUITL, a, new int[]{24, 24}, -4, true), 1e-9);
		// Two independent hits.
		assertEquals(1 - Math.pow(1 - a * 0.8, 2),
			CombatCalc.shownChance(CombatCalc.OrdinaryShape.SPLIT, a, new int[]{24, 24}, -4, true), 1e-9);
		// Nothing shows 0: the accuracy.
		assertEquals(a, CombatCalc.shownChance(CombatCalc.OrdinaryShape.MACUAHUITL, a, new int[]{24, 24}, 2, true), 1e-9);
	}

	@Test
	public void statsCheckHoldsTheLandedCountAgainstWhatShows()
	{
		final Fight f = new Fight("Eclipse Moon", 13012, 1, 500, 0, null, 0);
		f.recordExpected(48, 0.94, 20.0, 100.0, 0.80);
		f.recordExpected(48, 0.94, 20.0, 100.0);
		// The first holds 0.80 (what shows), the second the accuracy as before.
		assertEquals(0.80 + 0.94, f.getSumExpectedLanded(), 1e-9);
	}
}
