package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-260: "Boss data unsure" at Yama with a thrall out (Eric, 2026-12-10, build 0663470). Since T-255 a thrall's splats
 * are the player's, and each one that landed apart from an attack of his counted as an attack landed: hits=20 on
 * attempts=15 at [18609] of his 21:49 log, which STATS CHECK reads as accuracy far above the boss's stats. A thrall's
 * splat lands no attack now, so the check counts the player's attacks again, and still catches stats that are wrong.
 */
public class ThrallLandingTest
{
	/**
	 * A fight as the plugin books it: each attack expected at {@code accuracy}, {@code landed} of them hitting, and a
	 * thrall's splats landing between them. {@code thrallsKnown} is whether the plugin tells them for a thrall's (it
	 * does since this task); false plays the fight as it was counted before.
	 */
	private static Fight fought(int attacks, double accuracy, int landed, int thrallSplats, boolean thrallsKnown)
	{
		final Fight f = new Fight("Yama", NpcID.VARDORVIS, 1, 2500, 0L, null, 0);
		for (int i = 0; i < attacks; i++)
		{
			f.recordAttackMade();
			f.recordExpected(61, accuracy, accuracy * 30.5, 300.0);
			// The attack's own splat opens its burst: a hit of 30, or a 0.
			final int amount = i < landed ? 30 : 0;
			f.recordDamageDealt(amount, 0L, counts(f, amount, false, false));
			if (i < thrallSplats)
			{
				// The thrall's 2, two ticks on: a burst of its own before this task, since nothing swings that fast.
				f.recordDamageDealt(2, 0L, counts(f, 2, false, thrallsKnown));
			}
		}
		return f;
	}

	private static boolean counts(Fight f, int amount, boolean alreadyLanded, boolean thralls)
	{
		return PvmPerformancePlugin.countsLanding(PvmPerformancePlugin.lands(amount, alreadyLanded, thralls), f.isScored());
	}

	@Test
	public void aThrallsSplatsWereReadAsAccuracyTooHigh()
	{
		// Eric's shape: 15 casts at 0.70, 11 of them landing, and 9 thrall splats apart from them. Counted as before: 20.
		final Fight before = fought(15, 0.70, 11, 9, false);
		assertEquals(15, before.getAttempts());
		assertEquals(20, before.getHits());
		// T-274: more landed than attacks is a count gone wrong, not the boss's stats (it read z > 5 and warned). Judged
		// as every attack landed, 0.7^15, 1 kill in 210, it is no warning: master's logs had two Yama kills like it.
		assertNull(StatsCheck.accuracyVerdict(before));
	}

	@Test
	public void withAThrallOutTwentySplatsOnFifteenAttacksAreElevenLanded()
	{
		final Fight f = fought(15, 0.70, 11, 9, true);
		assertEquals(15, f.getAttempts());
		// All twenty splats' damage is still the player's (T-255); only the landings are his attacks'.
		assertEquals(11 * 30 + 9 * 2, f.getDamageDealt());
		assertEquals(11, f.getHits());
		assertNull(StatsCheck.accuracyVerdict(f));
	}

	@Test
	public void statsThatReallyAreTooLowStillWarn()
	{
		// The boss's stats say 0.30 and 14 of 15 land: wrong, thrall or no thrall.
		assertNotNull(StatsCheck.accuracyVerdict(fought(15, 0.30, 14, 0, true)));
		assertNotNull(StatsCheck.accuracyVerdict(fought(15, 0.30, 14, 9, true)));
	}

	@Test
	public void statsThatReallyAreTooHighStillWarnAndAThrallNoLongerHidesIt()
	{
		// The stats say 0.95 and 8 of 15 land.
		assertNotNull(StatsCheck.accuracyVerdict(fought(15, 0.95, 8, 0, true)));
		final Fight withThrall = fought(15, 0.95, 8, 9, true);
		assertEquals(8, withThrall.getHits());
		assertNotNull(StatsCheck.accuracyVerdict(withThrall));
		// Counted as before, the thrall's nine splats made it 17 of 15: no warning for stats that were wrong.
		assertNull(StatsCheck.accuracyVerdict(fought(15, 0.95, 8, 9, false)));
	}

	@Test
	public void aThrallsSplatLandsNothingAndTakesNoAttacksLanding()
	{
		// The first splat of a burst to deal anything lands its attack.
		assertTrue(PvmPerformancePlugin.lands(30, false, false));
		assertFalse(PvmPerformancePlugin.lands(0, false, false));
		assertFalse(PvmPerformancePlugin.lands(30, true, false));
		// A thrall's lands none, so the player's splat beside it is still the first: his attack lands once.
		assertFalse(PvmPerformancePlugin.lands(2, false, true));
		assertTrue(PvmPerformancePlugin.lands(30, false, false));
		// A 2 of the player's own is his: T-258's test calls a splat a thrall's only when no XP award paid just that much.
		assertTrue(PvmPerformancePlugin.lands(2, false, false));
	}

	@Test
	public void aMultiSplatAttackStillLandsOnce()
	{
		// A claw special: 0, 18, 9, 9 over two ticks is one burst and one landing, before and after.
		final Fight f = new Fight("Yama", NpcID.VARDORVIS, 1, 2500, 0L, null, 0);
		f.recordAttackMade();
		boolean landed = false;
		for (int amount : new int[]{0, 18, 9, 9})
		{
			final boolean lands = PvmPerformancePlugin.lands(amount, landed, false);
			f.recordDamageDealt(amount, 0L, PvmPerformancePlugin.countsLanding(lands, f.isScored()));
			landed |= lands;
		}
		assertEquals(1, f.getHits());
		assertEquals(36, f.getDamageDealt());
	}
}
