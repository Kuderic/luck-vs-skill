package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * T-117 (Eric, 2026-10-30, with the 10:04 update): time spent not attacking
 * reads in whole ticks (uptime's cost, eating, mechanics), luck and comparisons
 * with a kill's time stay in seconds ({@code 14 s slower}), the setup parts read
 * the damage they cost ({@link SetupDamageTest}), and clocks stay clocks.
 * T-241: the fight overlay's rows, and their tests, are gone.
 */
public class TicksTest
{
	// ---- the helpers ----

	@Test
	public void secondsRoundToWholeTicksHalfAwayFromZero()
	{
		assertEquals(0, LedgerRows.ticks(0));
		assertEquals(0, LedgerRows.ticks(-0.0));
		assertEquals(0, LedgerRows.ticks(Double.NaN));
		// One tick, either way.
		assertEquals(1, LedgerRows.ticks(0.6));
		assertEquals(-1, LedgerRows.ticks(-0.6));
		// ±0.3 s is half a tick: away from zero, to one.
		assertEquals(1, LedgerRows.ticks(0.3));
		assertEquals(-1, LedgerRows.ticks(-0.3));
		assertEquals(0, LedgerRows.ticks(0.29));
		assertEquals(0, LedgerRows.ticks(-0.29));
		// Whole ticks of seconds stay whole, though 3.6 / 0.6 is 5.999… in doubles.
		assertEquals(6, LedgerRows.ticks(3.6));
		assertEquals(10, LedgerRows.ticks(10 * LedgerRows.SECONDS_PER_TICK));
		// Large: an hour's luck, a long trip's uptime.
		assertEquals(6000, LedgerRows.ticks(3600));
		assertEquals(-1500, LedgerRows.ticks(-900));
	}

	@Test
	public void luckStaysInSeconds()
	{
		// The 10:04 update: fasterOrSlower is master's, in seconds.
		assertEquals("even", LedgerRows.fasterOrSlower(0));
		assertEquals("even", LedgerRows.fasterOrSlower(0.49));
		assertEquals("1 s faster", LedgerRows.fasterOrSlower(0.6));
		assertEquals("1 s slower", LedgerRows.fasterOrSlower(-0.6));
		assertEquals("14 s slower", LedgerRows.fasterOrSlower(-13.8));
	}

	@Test
	public void aPartsCostSaysTicksFromOne()
	{
		assertEquals("86%", LedgerRows.withTicks("86%", 0));
		assertEquals("86%", LedgerRows.withTicks("86%", 0.29));
		assertEquals("86%", LedgerRows.withTicks("86%", Double.NaN));
		assertEquals("86% (-1 tick)", LedgerRows.withTicks("86%", 0.3));
		assertEquals("86% (-1 tick)", LedgerRows.withTicks("86%", 0.6));
		assertEquals("86% (-25 ticks)", LedgerRows.withTicks("86%", 15));
		assertEquals("96% (-1,500 ticks)", LedgerRows.withTicks("96%", 900));
		assertEquals("1 tick", LedgerRows.ticksWord(1));
		assertEquals("7 ticks", LedgerRows.ticksWord(7));
		assertEquals("1,500 ticks", LedgerRows.ticksWord(1500));
	}
}
