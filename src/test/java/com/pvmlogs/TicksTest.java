package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * T-117 (Eric, 2026-10-30, with the 10:04 update): luck and comparisons with a kill's time read in seconds
 * ({@code 14 s slower}).
 */
public class TicksTest
{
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
}
