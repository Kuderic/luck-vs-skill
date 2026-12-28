package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * T-226: a hitsplat over a boss's cap is rolled again within it (OSRS Wiki, Maximum damage cap: Verzik's first phase
 * "will be re-rolled to 0-10 damage", "re-rolled to 0-3 damage"), and on the Hueycoatl's tail, measured on Eric's 815
 * hitsplats of 2026-11-29, a missed hitsplat shows as 1. Every figure here is checked against a brute-force walk of
 * the game's rolls.
 */
public class HitsplatRerollTest
{
	private static final BossRules RULES = BossRules.load(new Gson(), null);
	private static final double EPS = 1e-9;

	/**
	 * One hitsplat by brute force: the accuracy roll, then a roll from 0 to {@code max}, rolled again from 0 to
	 * {@code reroll} while over it, its 0 pushed to 1, held to {@code hpCap}; a miss shows {@code miss}. As {mean, E[X²]}.
	 */
	private static double[] bruteHitsplat(int max, int reroll, int hpCap, double accuracy, int miss)
	{
		double mean = 0;
		double second = 0;
		for (int r = 0; r <= max; r++)
		{
			final double p = 1.0 / (max + 1);
			if (r <= reroll)
			{
				final double v = Math.min(hpCap, r == 0 ? 1 : r);
				mean += p * v;
				second += p * v * v;
			}
			else
			{
				for (int again = 0; again <= reroll; again++)
				{
					final double q = p / (reroll + 1);
					final double v = Math.min(hpCap, again == 0 ? 1 : again);
					mean += q * v;
					second += q * v * v;
				}
			}
		}
		return new double[]{accuracy * mean + (1 - accuracy) * miss,
			accuracy * second + (1 - accuracy) * miss * miss};
	}

	private static void assertMoments(String what, double[] expected, DamageMoments actual)
	{
		assertEquals(what + " mean", expected[0], actual.mean, EPS);
		assertEquals(what + " second moment", expected[1], actual.second, EPS);
	}

	/** The tail's 9 and 4, and Verzik's 10 and 3, over maxima under, at and over each, with and without an hp cap. */
	@Test
	public void aRerolledHitsplatMatchesTheBruteForceWalk()
	{
		for (int reroll : new int[]{9, 4, 10, 3})
		{
			for (int max : new int[]{1, 2, reroll, reroll + 1, 23, 24, 47, 61})
			{
				for (int hp : new int[]{Integer.MAX_VALUE, 6, 2})
				{
					final double a = 0.869;
					final DamageMoments m = CombatCalc.shapeMoments(CombatCalc.OrdinaryShape.ONE, max, a, 1, hp, true, 0,
						reroll, 0);
					assertMoments("max " + max + " cap " + reroll + " hp " + hp, bruteHitsplat(max, reroll, hp, a, 0), m);
				}
			}
		}
	}

	/** Re-rolled is not held: a 47 max under the tail's 9 averages 4.6 a landed hitsplat, not 8.1 (min(r, 9)). */
	@Test
	public void rerolledIsNotHeldAtTheCap()
	{
		final DamageMoments rerolled = CombatCalc.shapeMoments(CombatCalc.OrdinaryShape.ONE, 47, 1.0, 1,
			Integer.MAX_VALUE, true, 0, 9, 0);
		assertEquals(4.6, rerolled.mean, EPS);
		final DamageMoments held = ShortForms.shapeMoments(CombatCalc.OrdinaryShape.ONE, 47, 1.0, 1, 9, true, 0);
		assertEquals((1 + 1 + 2 + 3 + 4 + 5 + 6 + 7 + 8 + 9.0 * 39) / 48, held.mean, EPS);
		assertTrue(held.mean > 8);
	}

	/** A roll with a floor, as {@link DamageMoments#rerolled} walks it: kept up to the cap, else 0 to the cap. */
	@Test
	public void aRollWithAFloorRerollsFromZero()
	{
		for (int[] c : new int[][]{{5, 20, 10}, {12, 30, 10}, {0, 61, 3}, {2, 3, 3}})
		{
			final int min = c[0];
			final int max = c[1];
			final int reroll = c[2];
			double mean = 0;
			double second = 0;
			final int n = max - min + 1;
			for (int r = min; r <= max; r++)
			{
				if (r <= reroll)
				{
					final double v = r == 0 ? 1 : r;
					mean += v / n;
					second += v * v / n;
				}
				else
				{
					for (int again = 0; again <= reroll; again++)
					{
						final double v = again == 0 ? 1 : again;
						mean += v / n / (reroll + 1);
						second += v * v / n / (reroll + 1);
					}
				}
			}
			assertMoments(min + "-" + max + " over " + reroll, new double[]{mean, second},
				DamageMoments.rerolled(min, max, reroll, Integer.MAX_VALUE, true, 0));
		}
	}

	/**
	 * The tail with the dual macuahuitl, by brute force: the first hitsplat's accuracy roll, its 23 rolled again within 9;
	 * only after a first that landed, the second's own roll and its 24. A first that missed shows 1 and 1 (Eric's XP of 2);
	 * a second that missed after a first that landed shows 1.
	 */
	@Test
	public void theTailWithTheDualMacuahuitl()
	{
		final double a = 0.869;
		final double[] one = bruteHitsplat(23, 9, Integer.MAX_VALUE, 1.0, 0);
		final double[] two = bruteHitsplat(24, 9, Integer.MAX_VALUE, 1.0, 0);
		// The whole attack's distribution: P(first lands) (Y1 + Z2) + P(misses) 2, Z2 = a Y2 + (1 - a) 1.
		final double z2Mean = a * two[0] + (1 - a);
		final double z2Second = a * two[1] + (1 - a);
		final double landedMean = one[0] + z2Mean;
		final double landedSecond = one[1] + 2 * one[0] * z2Mean + z2Second;
		final double mean = a * landedMean + (1 - a) * 2;
		final double second = a * landedSecond + (1 - a) * 4;
		final DamageMoments m = CombatCalc.shapeMoments(CombatCalc.OrdinaryShape.MACUAHUITL, 47, a, 1, Integer.MAX_VALUE,
			true, 0, 9, 1);
		assertMoments("dual macuahuitl on the tail", new double[]{mean, second}, m);
		// About 7.85 an attack, where Eric's 346 clean attacks averaged 7.50 and the cap held at 9 expected 11.7 (the log's 11.72).
		assertEquals(7.85, m.mean, 0.01);
		// Without the miss rule and the re-roll, the figure the plugin scored before.
		final DamageMoments before = ShortForms.shapeMoments(CombatCalc.OrdinaryShape.MACUAHUITL, 47, a, 1, 9, true, 0);
		assertEquals(11.7, before.mean, 0.05);
	}

	/** The rules as boss-rules.json gives them: the tail's 4 and 9 with a miss of 1, Verzik's first phase's 10 and 3. */
	@Test
	public void theCapsComeFromTheRules()
	{
		for (int tail : new int[]{14014, 14015})
		{
			final BossRules.HitsplatCap cap = BossRules.hitsplatCap(RULES.forNpc(tail), tail);
			assertNotNull("tail " + tail, cap);
			assertTrue(cap.reroll);
			assertEquals(1, cap.missDeals);
			assertEquals(9, cap.capFor(true, true));
			assertEquals(4, cap.capFor(true, false));
			assertEquals(4, cap.capFor(false, false));
		}
		assertTrue(ShortForms.sources("hitsplatCaps").get("The Hueycoatl").get(0).contains("MEASURED"));
		for (int head : new int[]{14009, 14011, 14013, 14017, 14018})
		{
			assertNull("npc " + head, BossRules.hitsplatCap(RULES.forNpc(head), head));
		}
		for (int verzik : new int[]{8369, 8370, 10830, 10831, 10847, 10848, 14795, 14796, 14797, 14798})
		{
			final BossRules.HitsplatCap cap = BossRules.hitsplatCap(RULES.forNpc(verzik), verzik);
			assertNotNull("Verzik " + verzik, cap);
			assertTrue(cap.reroll);
			assertEquals(0, cap.missDeals);
			assertEquals(10, cap.capFor(true, false));
			assertEquals(10, cap.capFor(true, true));
			assertEquals(3, cap.capFor(false, false));
		}
		// Her later phases have none.
		assertNull(BossRules.hitsplatCap(RULES.forNpc(8372), 8372));
	}

	/** A magic splat over Verzik's 3 is rolled again from 0 to 3, its 0 pushed to 1: 2.0 a landed cast at most, not 3. */
	@Test
	public void aMagicSplatRerollsToo()
	{
		final MagicDamage m = new MagicDamage();
		m.base = 30;
		final DamageMoments rerolled = m.onHit(1.0, 3, Integer.MAX_VALUE, true);
		// Rolls 0..30: 0 pushed to 1; 1, 2, 3 kept; 4..30 rolled again to 1, 1, 2, 3 (mean 7/4, square 15/4).
		final double mean = (1 + 1 + 2 + 3 + 27 * 7.0 / 4) / 31;
		final double second = (1 + 1 + 4 + 9 + 27 * 15.0 / 4) / 31;
		assertEquals(mean, rerolled.mean, EPS);
		assertEquals(second, rerolled.second, EPS);
		final DamageMoments held = ShortForms.onHit(m, 1.0, 3, Integer.MAX_VALUE);
		assertEquals((1 + 1 + 2 + 3 * 28.0) / 31, held.mean, EPS);
	}

	/** A miss that shows: with chance a the roll, else the value. */
	@Test
	public void landingOrIsAMixture()
	{
		final DamageMoments roll = DamageMoments.successful(0, 9, Integer.MAX_VALUE);
		final DamageMoments m = roll.landingOr(0.8, 1);
		assertEquals(0.8 * roll.mean + 0.2, m.mean, EPS);
		assertEquals(0.8 * roll.second + 0.2, m.second, EPS);
		assertEquals(roll.landing(0.8).mean, roll.landingOr(0.8, 0).mean, EPS);
		assertFalse(Double.isNaN(m.variance()));
	}

	/** The old forms are the new ones with no re-roll and no miss value. */
	@Test
	public void withoutACapNothingChanges()
	{
		final List<double[]> seen = new ArrayList<>();
		for (CombatCalc.OrdinaryShape shape : CombatCalc.OrdinaryShape.values())
		{
			final DamageMoments old = ShortForms.shapeMoments(shape, 47.4, 0.8, 3, 30, true, 0);
			final DamageMoments now = CombatCalc.shapeMoments(shape, 47.4, 0.8, 3, 30, true, 0, Integer.MAX_VALUE, 0);
			assertEquals(shape + " mean", old.mean, now.mean, EPS);
			assertEquals(shape + " second", old.second, now.second, EPS);
			seen.add(new double[]{now.mean});
		}
		assertFalse(seen.isEmpty());
	}
}
