package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * T-267: the DPS box against a monster that isn't a boss. Since T-239 such a monster opens no fight, and the box read
 * the fight on show: no {@code vs} line with no boss fought yet, and the last boss's figures after one (Eric,
 * 2026-12-11). The box takes the monster last hit as a target of its own: its name and its figures, nothing else.
 * <p>
 * What a test can reach: which target the box is on ({@link PvmPerformancePlugin#boxOnMonster}), and what the box
 * makes of the monster's stand-in fight ({@link PvmPerformancePlugin#boxOn}). The hitsplat handler that sets it and
 * the tick's figures ({@code refreshExpected}, by the stand-in's npc id) need a client.
 */
public class DpsBoxMonsterTest
{
	private static final int NEVER = Integer.MIN_VALUE;
	private static final long NOW = 1_000_000L;
	// Any id that isn't a boss's or in a group: the rules here don't read the monster data.
	private static final int DEMON = 415;

	private static Fight demon()
	{
		return PvmPerformancePlugin.boxOn("Abyssal demon", DEMON, 4321, NOW);
	}

	@Test
	public void aHitOnAMonsterWithNoFightOpenGivesTheBoxThatMonster()
	{
		// No boss fought yet: hit on tick 100, no attack in any fight, none open.
		assertTrue(PvmPerformancePlugin.boxOnMonster(100, NEVER, false, false));
		// After a boss: its last attack went out on tick 60.
		assertTrue(PvmPerformancePlugin.boxOnMonster(100, 60, false, false));

		final Fight box = demon();
		// Its name on the vs line, in white as anything that isn't a boss is.
		assertEquals("Abyssal demon", LoadoutOverlay.versus(box));
		assertEquals(-1, LoadoutOverlay.versusColour(box));
		// Its figures: refreshExpected works them out against the target's id and index.
		assertEquals(DEMON, box.getTargetId());
		assertEquals(4321, box.getTargetIndex());
		// Up without "Always show", with "Bosses only" off, as a fight just ended is.
		assertFalse(LoadoutOverlay.isBossFight(box));
		assertTrue(LoadoutOverlay.onShow(box, 10, false, false, NOW + 2_000));
	}

	@Test
	public void itIsNoFight()
	{
		final Fight box = demon();
		// Ended on the hit, with nothing in it: no attack, no damage, no expected, no room.
		assertTrue(box.isEnded());
		assertEquals(NOW, box.getEndMillis());
		assertEquals(0, box.getAttempts());
		assertEquals(0, box.getDamageDealt());
		assertNull(box.getRaidName());
		assertNull(box.getStatsWarning());
	}

	@Test
	public void itHoldsAsAFinishedFightDoesThenGoesIdle()
	{
		final Fight box = demon();
		// "DPS overlay idle after (s)" (T-284; was "Keep last fight up (s)"): 10 s from the last hit, and until the next at 0.
		assertTrue(LoadoutOverlay.onShow(box, 10, false, false, NOW + 10_000));
		assertFalse(LoadoutOverlay.onShow(box, 10, false, false, NOW + 10_001));
		assertTrue(LoadoutOverlay.onShow(box, 0, false, false, NOW + 600_000));
		// "Always show": its figures until 60 s (100 ticks) after its last hit, on tick 100; then the idle rows.
		assertFalse(LoadoutOverlay.idleView(box, true, 199, 100, 60));
		assertTrue(LoadoutOverlay.idleView(box, true, 200, 100, 60));
	}

	@Test
	public void aBossFightOpenedAfterwardsTakesTheBoxBack()
	{
		// Opened by targeting the boss, before any attack at it.
		assertFalse(PvmPerformancePlugin.boxOnMonster(100, 60, true, false));
		// Attacked on tick 104, and still the box's once its fight is over: the newest thing attacked.
		assertFalse(PvmPerformancePlugin.boxOnMonster(100, 104, true, false));
		assertFalse(PvmPerformancePlugin.boxOnMonster(100, 104, false, false));
		// An attack and a hit on one tick: the fight's.
		assertFalse(PvmPerformancePlugin.boxOnMonster(104, 104, false, false));
		// Until a monster is hit again.
		assertTrue(PvmPerformancePlugin.boxOnMonster(130, 104, false, false));
	}

	@Test
	public void aMonsterHitInPassingDuringABossFightLeavesTheBoxOnTheBoss()
	{
		assertFalse(PvmPerformancePlugin.boxOnMonster(110, 104, true, false));
		// And after the fight, once the boss has been attacked again since.
		assertFalse(PvmPerformancePlugin.boxOnMonster(110, 113, false, false));
	}

	@Test
	public void withBossesOnlyOnTheBoxIsNeverOnAMonster()
	{
		assertFalse(PvmPerformancePlugin.boxOnMonster(100, NEVER, false, true));
		assertFalse(PvmPerformancePlugin.boxOnMonster(100, 60, false, true));
		// And were it asked, the box's own rule hides a fight that isn't a boss's.
		assertFalse(LoadoutOverlay.onShow(demon(), 10, true, false, NOW));
	}

	@Test
	public void withNoMonsterHitTheBoxIsAsItWas()
	{
		assertFalse(PvmPerformancePlugin.boxOnMonster(NEVER, NEVER, false, false));
		assertFalse(PvmPerformancePlugin.boxOnMonster(NEVER, 60, false, false));
	}
}
