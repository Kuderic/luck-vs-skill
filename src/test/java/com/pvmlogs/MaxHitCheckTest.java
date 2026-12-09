package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

/**
 * T-056: a hit above its attack's expected max is caught; specials and multi-hits are not checked. T-244: the MAX EXCEEDED
 * line and the per-fight count are gone, so these read what the check tells its listener (T-211's, the Hydra's shield).
 */
public class MaxHitCheckTest
{
	private final List<String> hits = new ArrayList<>();
	private final MaxHitCheck check = new MaxHitCheck(null);
	private final Fight fight = new Fight("The Leviathan", 12214, 61375, 900, 0L, null, 0);

	@Before
	public void listen()
	{
		check.setOnExceeded((npcIndex, hit, max) -> hits.add(npcIndex + ": " + hit + " > " + max));
	}

	private void scored(Fight f, int npcIndex, int tick, int max, boolean checkable)
	{
		check.scored(f, npcIndex, tick, max, checkable, () -> "bow", null);
	}

	/** The Leviathan's 41 at [1575] against a max of 39. */
	@Test
	public void aHitOverTheMaxIsCaught()
	{
		check.splat(61375, 1575, 41);
		scored(fight, 61375, 1575, 39, true);
		check.endTick(1575);
		assertEquals(Collections.singletonList("61375: 41 > 39"), hits);
	}

	/** A melee blow is scored before its splat counts here; a projectile's splat comes first. Either order pairs. */
	@Test
	public void eitherOrderPairs()
	{
		scored(fight, 61375, 10, 30, true);
		check.splat(61375, 10, 31);
		check.splat(61375, 11, 40);
		scored(fight, 61375, 11, 39, true);
		check.endTick(11);
		assertEquals(Arrays.asList("61375: 31 > 30", "61375: 40 > 39"), hits);
	}

	/**
	 * T-135: a shot booked from its drop (UNSEEN SHOT) is scored at the tick's end, after the hitsplats; settled before
	 * that, as the plugin did, its splat was gone. Eric's 14:02 log at Yama, [7591]: a 60 against max 39, never flagged,
	 * nor any of the 33 over 39. The plugin now settles last.
	 */
	@Test
	public void aShotScoredAtTheTicksEndMeetsItsSplat()
	{
		final Fight yama = new Fight("Yama", 14176, 60992, 2500, 0L, null, 0);
		// Before: the tick settled, then the shot scored.
		check.splat(60992, 7591, 60);
		check.endTick(7591);
		scored(yama, 60992, 7591, 39, true);
		check.splat(60992, 7596, 58);
		check.endTick(7596);
		assertTrue(hits.isEmpty());
		// Now: scored, then settled.
		check.splat(60992, 7601, 61);
		scored(yama, 60992, 7601, 39, true);
		check.endTick(7601);
		assertEquals(Collections.singletonList("60992: 61 > 39"), hits);
	}

	@Test
	public void atOrUnderTheMaxIsQuiet()
	{
		check.splat(61375, 5, 39);
		scored(fight, 61375, 5, 39, true);
		check.splat(61375, 6, 0);
		scored(fight, 61375, 6, 39, true);
		check.endTick(6);
		assertTrue(hits.isEmpty());
	}

	/** Specials and multi-hit weapons are left out: their max is not one splat's. */
	@Test
	public void specialsAndMultiHitsAreNotChecked()
	{
		check.splat(61375, 5, 70);
		scored(fight, 61375, 5, 39, false);
		check.endTick(5);
		assertTrue(hits.isEmpty());
	}

	/** Only the attack's own npc: a splat on something else that tick is not compared. */
	@Test
	public void anotherNpcsSplatIsNotCompared()
	{
		check.splat(7, 5, 80);
		scored(fight, 61375, 5, 39, true);
		check.endTick(5);
		assertTrue(hits.isEmpty());
	}

	/** A splat with no attack scored on its tick (a thrall, an add's AoE) is not compared with anything. */
	@Test
	public void aTickWithNoScoredAttackIsQuiet()
	{
		check.splat(61375, 5, 80);
		check.endTick(5);
		scored(fight, 61375, 6, 39, true);
		check.endTick(6);
		assertTrue(hits.isEmpty());
	}
}
