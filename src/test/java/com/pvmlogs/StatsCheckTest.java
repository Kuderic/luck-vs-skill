package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.Random;
import org.junit.Test;

// The fallback for a boss the model gets wrong: a fight whose hits are too far from expected to be luck says so, and an
// ordinary run of good or bad luck never does.
public class StatsCheckTest
{
	private static Fight fight(int attacks, int landed, double accuracy, int maxHit)
	{
		final Fight f = new Fight("Vardorvis", 12223, 1, 700, 0L, null, 0);
		for (int i = 0; i < attacks; i++)
		{
			ShortForms.recordExpected(f, maxHit, accuracy, accuracy * maxHit / 2.0);
			f.recordDamageDealt(i < landed ? 20 : 0, i, i < landed);
		}
		return f;
	}

	/**
	 * The first Vardorvis kill: 42 attacks at an expected 97.7% (his defence read as
	 * 0), 26 landed. More than ten standard deviations short.
	 */
	@Test
	public void theVardorvisKillTrips()
	{
		final Fight f = fight(42, 26, 0.977, 40);
		// T-274: judged by the exact binomial tail (it was z < -10): far under one in a billion.
		final double tail = StatsCheck.tail(f.getHits(), f.getSumExpectedLanded(), f.getExpectedTargetSamples());
		assertTrue("tail " + tail, tail < 1e-9);
		final String verdict = StatsCheck.accuracyVerdict(f);
		assertNotNull(verdict);
		assertTrue(verdict, verdict.contains("landed 26 of 42"));
	}

	/** Every kill in Eric's first Vardorvis trip trips it, from history.json's own counts. */
	@Test
	public void everyKillOfThatTripTrips()
	{
		final int[][] attacksAndHits = {{42, 26}, {42, 26}, {55, 43}, {37, 25}, {28, 22}, {31, 24}, {44, 32}};
		for (int[] k : attacksAndHits)
		{
			assertNotNull(k[0] + "/" + k[1], StatsCheck.accuracyVerdict(fight(k[0], k[1], 0.977, 45)));
		}
	}

	/** With his defence right (54% at full hitpoints, 68% at none), the same counts are luck. */
	@Test
	public void theSameKillWithHisRealDefenceIsLuck()
	{
		assertNull(StatsCheck.accuracyVerdict(fight(42, 26, 0.61, 40)));
	}

	@Test
	public void tooFewAttacksCannotTell()
	{
		final Fight f = fight(StatsCheck.MIN_ATTACKS - 1, 0, 0.99, 40);
		// T-274: zScore is gone; too few attacks still give no verdict, whatever the count.
		assertNull(StatsCheck.accuracyVerdict(f));
	}

	/** A successful roll deals 0 to max, so one in (max + 1) of them is a zero that reads as a miss. */
	@Test
	public void aSuccessfulZeroIsPushedToOne()
	{
		// T-151: OSRS Wiki, Successful hit: "If the roll is from a player, then 0s are pushed up to 1" (since 2024-05-29),
		// so every successful roll lands a splat.
		assertEquals(0.8, Fight.landedChance(0.8, 3), 1e-12);
		assertEquals(0.8, Fight.landedChance(0.8, 0), 1e-12);
		assertEquals(1.0, Fight.landedChance(1.3, 40), 1e-12);
	}

	/**
	 * A weak weapon over a long fight: max hit 3, 80% accurate, 400 attacks. A successful roll of 0 deals 1, so about
	 * 320 land, the accuracy. Taking the zeros off as misses, as before T-151, expected 240: a z near +9.
	 */
	@Test
	public void aWeakWeaponLandsItsAccuracy()
	{
		final Random random = new Random(7);
		final Fight f = new Fight("Goblin", NpcIds.GOBLIN, 1, 5, 0L, null, 0);
		for (int i = 0; i < 400; i++)
		{
			ShortForms.recordExpected(f, 3, 0.8, 1.2);
			final int damage = random.nextDouble() < 0.8 ? Math.max(1, random.nextInt(4)) : 0;
			f.recordDamageDealt(damage, i, damage > 0);
		}
		assertNull(StatsCheck.accuracyVerdict(f));
		final double oldRule = 400 * 0.8 * 3 / 4.0;
		final double naive = (f.getHits() - oldRule) / Math.sqrt(oldRule * (1 - oldRule / 400));
		assertTrue("the old rule would have read z = " + naive, naive > 4);
	}

	/** Many fights of honest luck, of every length, accuracy and max hit: at four standard deviations, none trip. */
	@Test
	public void honestLuckDoesNotTrip()
	{
		// T-151: SplittableRandom, whose draws in sequence are independent. java.util.Random's aren't quite, and with every
		// success now landing (a 0 pushed to 1) its stream tripped three honest fights in this seed's 3,000.
		final java.util.SplittableRandom random = new java.util.SplittableRandom(20261026);
		int tripped = 0;
		for (int trial = 0; trial < 3000; trial++)
		{
			final int attacks = StatsCheck.MIN_ATTACKS + random.nextInt(400);
			final double accuracy = 0.2 + random.nextDouble() * 0.79;
			final int maxHit = 1 + random.nextInt(70);
			final Fight f = new Fight("x", NpcIds.GOBLIN, 1, 5, 0L, null, 0);
			for (int i = 0; i < attacks; i++)
			{
				ShortForms.recordExpected(f, maxHit, accuracy, accuracy * maxHit / 2.0);
				final int damage = random.nextDouble() < accuracy ? Math.max(1, random.nextInt(maxHit + 1)) : 0;
				f.recordDamageDealt(damage, i, damage > 0);
			}
			if (StatsCheck.accuracyVerdict(f) != null)
			{
				tripped++;
			}
		}
		// One in about 15,000 by luck alone; 3,000 fights should see none, and two would mean the test is miscalibrated.
		assertTrue("tripped " + tripped, tripped <= 1);
	}

	/**
	 * T-274: Eric's Crazy archaeologist kill of 2026-12-15, ending at [1166]: 18 of 24 landed against
	 * 22.5 expected (master's STATS CHECK line, variance 1.37). Bad luck, 1 kill in about 332, not stats that are wrong.
	 * The z of -3.84 sat just inside the old limit; the same kill seen as it went (live, on the panel) crossed it from
	 * [1134] to [1156], 10 of 15 landed at worst. None of it warns now.
	 */
	@Test
	public void erics18Of24IsLuck()
	{
		final double tail = StatsCheck.tail(18, 22.5, 24);
		assertEquals(1 / 332.0, tail, 1 / 332.0 * 0.03);
		assertNull(StatsCheck.accuracyVerdict(18, 22.5, 1.37, 24));
		assertNull(StatsCheck.accuracyVerdict(fight(24, 18, 0.9375, 32)));
		// The kill as it went, from its fifteenth attack (the old z crossed -4 on every one of these): attacks, landed.
		final int[][] live = {{15, 10}, {16, 10}, {16, 11}, {17, 11}, {18, 11}, {18, 12}, {19, 12}, {19, 13}, {20, 13},
			{20, 14}, {21, 14}, {21, 15}, {22, 15}, {22, 16}};
		for (int[] at : live)
		{
			assertNull(at[1] + " of " + at[0], StatsCheck.accuracyVerdict(fight(at[0], at[1], 0.9375, 32)));
		}
	}

	/** The kill before it, at [993]: 17 of 22 at 0.941. */
	@Test
	public void erics17Of22IsLuck()
	{
		assertNull(StatsCheck.accuracyVerdict(fight(22, 17, 0.941, 32)));
	}

	/** A boss really wrong still warns, either way. */
	@Test
	public void aWrongBossStillWarnsBothWays()
	{
		assertNotNull(StatsCheck.accuracyVerdict(fight(24, 5, 0.94, 32)));
		assertNotNull(StatsCheck.accuracyVerdict(fight(24, 24, 0.30, 32)));
	}

	/** The tail against the exact binomial sum, both sides, short fights and long (a long one's terms would underflow). */
	@Test
	public void theTailIsTheBinomials()
	{
		assertEquals(lower(18, 24, 0.9375), StatsCheck.tail(18, 22.5, 24), 1e-12);
		assertEquals(1 - lower(23, 24, 0.30), StatsCheck.tail(24, 7.2, 24), 1e-15);
		assertEquals(lower(330, 400, 0.85), StatsCheck.tail(330, 340, 400), 1e-12);
		assertEquals(1 - lower(359, 400, 0.85), StatsCheck.tail(360, 340, 400), 1e-12);
		// 950 attacks at 98%: (2%)^950 is far below a double's least, and the sum still comes out.
		assertEquals(lower(920, 950, 0.98), StatsCheck.tail(920, 931, 950), 1e-12);
		assertTrue(StatsCheck.tail(920, 931, 950) > 0);
	}

	/** A sure hit missed once is luck (the old variance floor's rule); twice in 20 still isn't proof. */
	@Test
	public void aSureHitMissedOnceIsLuck()
	{
		assertNull(StatsCheck.accuracyVerdict(fight(20, 19, 1.0, 32)));
		assertNull(StatsCheck.accuracyVerdict(fight(20, 18, 1.0, 32)));
	}

	/** The chance of {@code k} or fewer of {@code n} at {@code p}, summed in exact big numbers. */
	private static double lower(int k, int n, double p)
	{
		java.math.BigDecimal sum = java.math.BigDecimal.ZERO;
		final java.math.BigDecimal bp = new java.math.BigDecimal(p);
		final java.math.BigDecimal bq = java.math.BigDecimal.ONE.subtract(bp);
		java.math.BigInteger choose = java.math.BigInteger.ONE;
		for (int i = 0; i <= k; i++)
		{
			sum = sum.add(new java.math.BigDecimal(choose).multiply(bp.pow(i)).multiply(bq.pow(n - i)));
			choose = choose.multiply(java.math.BigInteger.valueOf(n - i)).divide(java.math.BigInteger.valueOf(i + 1));
		}
		return sum.doubleValue();
	}

	/**
	 * More landed than attacks is a count gone wrong (master's logs of Yama: 20 of 19 at 14.6 expected, and 18 of 17),
	 * not the boss's stats: it is judged as every attack landed. A boss far off still warns that way (53 of 41 at 27.7).
	 */
	@Test
	public void moreLandedThanAttacksIsJudgedAsAllLanded()
	{
		assertNull(StatsCheck.accuracyVerdict(20, 14.6, 3.0, 19));
		assertNull(StatsCheck.accuracyVerdict(18, 15.7, 1.9, 17));
		assertNotNull(StatsCheck.accuracyVerdict(53, 27.7, 8.98, 41));
	}
}
