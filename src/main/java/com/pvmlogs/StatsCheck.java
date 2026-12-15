package com.pvmlogs;

/**
 * The fallback for a boss the plugin does not model correctly: notice from the
 * fight itself that the expected figures cannot be right.
 *
 * <p>Each attack lands a non-zero splat with the probability the model expected
 * (see {@link Fight#landedChance}), so the number landed over a fight has mean
 * {@code sum(p)} and variance {@code sum(p(1-p))}. Bad luck moves the count a couple
 * of standard deviations; wrong target stats move it a dozen. The Vardorvis kill
 * that showed this landed 26 of 42 attacks against about 40 expected, more than ten
 * standard deviations short, because his defence was read as 0.
 *
 * <p>When it trips, the fight keeps every number but carries a warning that its
 * expected side is suspect, which the overlay, the CSV and the log all show. It
 * says nothing about which stat is wrong; it says "do not believe the luck figure
 * for this boss until someone looks".
 */
final class StatsCheck
{
	/** Fewer attacks than this cannot tell a stats problem from a bad trip. */
	static final int MIN_ATTACKS = 15;
	/**
	 * T-274: the chance of a count this far out, on the side seen, under which the stats are called wrong: 1 in 25,000,
	 * near what four standard deviations of a normal count were meant to be (1 in 31,600), and loose enough to keep
	 * the first Vardorvis trip's 22 of 28 at 0.977 (1 in 27,700) a warning. Judged by the exact binomial tail, not a z:
	 * at high accuracy the count is skewed, and z = -4 came 1 kill in 2,000 (18 of 24 at 0.9375 is really 1 in 332).
	 */
	static final double TAIL_LIMIT = 4e-5;

	private StatsCheck()
	{
	}

	/** The verdict on a fight so far: its hits against the landed count its attacks were expected to make. */
	static String accuracyVerdict(Fight fight)
	{
		return accuracyVerdict(fight.getHits(), fight.getSumExpectedLanded(), fight.getSumExpectedLandedVariance(),
			fight.getExpectedTargetSamples());
	}

	/** A warning for a fight whose landed attacks are too far from expected to be luck, or null. */
	static String accuracyVerdict(int landed, double sumExpected, double sumVariance, int attacks)
	{
		if (attacks < MIN_ATTACKS || sumVariance <= 0 || tail(Math.min(landed, attacks), sumExpected, attacks) >= TAIL_LIMIT)
		{
			return null;
		}
		return String.format("landed %d of %d attacks against %.1f expected: this boss's stats look wrong, "
			+ "so its expected damage and luck are not reliable", landed, attacks, sumExpected);
	}

	/**
	 * T-274: the chance of landing {@code k} or fewer of {@code n} attacks (or {@code k} or more, above the {@code e}
	 * expected), each at the fight's mean land chance. Mixed chances (a sure hit beside a 50% one) spread the real count
	 * less than this, so the mean errs towards no warning. The chance is kept one attack's worth of doubt from certain, as
	 * the old variance floor was, so one miss of a sure hit is luck; summed in logs, so a long fight's terms don't
	 * underflow.
	 */
	static double tail(int k, double e, int n)
	{
		double p = Math.min(e / n, 1 - .25 / n), t = n * Math.log(1 - p), s = 0;
		for (int i = 0; i <= n; t += Math.log((n - i) * p / (i + 1) / (1 - p)), i++)
		{
			s += (k < e ? i <= k : i >= k) ? Math.exp(t) : 0;
		}
		return s;
	}
}
