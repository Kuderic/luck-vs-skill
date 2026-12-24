package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-308: a Soul Rend that landed is booked from its energy on the tick after its throw, as one that missed already
 * was (T-145), and no longer by its splat five ticks later. That splat lands on the tick the next cast is thrown; when
 * that cast was a spell that splashed, booked there from its experience, the Soul Rend's booking was overwritten: one
 * attack is booked a tick. 25 of the 334 that landed in Eric's logs of 2026-10-29 to 12-22 (24 at Yama, one at the
 * Maggot King), each before a Purging staff cast; about 18 expected damage each.
 *
 * <p>The booking itself needs the whole engine and isn't run here: the plugin's line is read. What is tested is the
 * rule that keeps the splat from booking it a second time, with the ticks of one of the 25 (the full edition's log,
 * build {@code 9f65c14}: thrown [160854], its 14 landing on [160859] as the next cast splashed).
 */
public class SoulRendBookedAtItsThrowTest
{
	private static final int NEVER = Integer.MIN_VALUE;
	private static final int THROWN = 160854;
	private static final int LANDS = THROWN + 5;

	@Test
	public void bookedAtItsThrowItsSplatBooksNothingMore()
	{
		// Experience on the throw's tick (332 of the 334): the throw booked is that tick, the weapon due five ticks on.
		assertEquals(NEVER, PvmPerformancePlugin.shotThrownOn(LANDS, THROWN, LANDS, THROWN));
	}

	@Test
	public void theThrowBookedIsTheTickItsExperienceWasPaid()
	{
		// Were the experience a tick after the energy (never in those logs), it is booked as thrown on that tick ...
		assertEquals(NEVER, PvmPerformancePlugin.shotThrownOn(LANDS + 1, THROWN + 1, LANDS + 1, THROWN + 1));
		// ... because booked on the energy's tick, its splat would have booked it again.
		assertEquals(THROWN + 1, PvmPerformancePlugin.shotThrownOn(LANDS + 1, THROWN + 1, LANDS, THROWN));
	}

	@Test
	public void theNextCastIsStillBookedByItsOwnExperience()
	{
		// Thrown on the landing tick and landing three ticks later: a new attack, paid after the Soul Rend's throw.
		assertEquals(LANDS, PvmPerformancePlugin.shotThrownOn(LANDS + 3, LANDS, LANDS, THROWN));
	}

	@Test
	public void oneThatLandedIsToldFromOneThatMissedByItsExperience()
	{
		assertFalse(PvmPerformancePlugin.splashedSpecial(THROWN, THROWN));
		assertFalse(PvmPerformancePlugin.splashedSpecial(THROWN, THROWN + 1));
		assertTrue(PvmPerformancePlugin.splashedSpecial(THROWN, THROWN - 5));
		assertTrue(PvmPerformancePlugin.splashedSpecial(THROWN, NEVER));
	}
}
