package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/**
 * T-037: specials whose extra damage is the player's own splat (OSRS Wiki,
 * read 2026-10-27). Blood Sacrifice (ancient godsword): 25 eight ticks after a
 * landed hit. Saradomin's Lightning (Saradomin sword): 1-16 Magic damage when
 * the melee hit lands. Both in the special's expected damage and variance, and
 * the godsword's delayed splat taken as its special's.
 */
public class SpecialExtraSplatTest
{
	private static final int NONE = Integer.MAX_VALUE;

	private static double[] roll(int min, int max, int cap)
	{
		final double[] p = new double[Math.min(max, cap) + 1];
		for (int r = min; r <= max; r++)
		{
			p[Math.min(r, cap)] += 1.0 / (max - min + 1);
		}
		return p;
	}

	// T-156: the special's melee hit, a player's successful roll: its 0 pushed up to 1.
	private static double[] successful(int max, int cap)
	{
		final double[] p = roll(0, max, cap);
		p[1] += p[0];
		p[0] = 0;
		return p;
	}

	private static double[] fixed(int value)
	{
		final double[] p = new double[value + 1];
		p[value] = 1;
		return p;
	}

	private static double[] convolve(double[] a, double[] b)
	{
		final double[] c = new double[a.length + b.length - 1];
		for (int i = 0; i < a.length; i++)
		{
			for (int j = 0; j < b.length; j++)
			{
				c[i + j] += a[i] * b[j];
			}
		}
		return c;
	}

	private static double[] landing(double[] landed, double p)
	{
		final double[] out = new double[landed.length];
		for (int d = 0; d < landed.length; d++)
		{
			out[d] = p * landed[d];
		}
		out[0] += 1 - p;
		return out;
	}

	private static void assertMatches(String what, double[] pmf, DamageMoments m)
	{
		double mean = 0;
		for (int d = 0; d < pmf.length; d++)
		{
			mean += d * pmf[d];
		}
		double variance = 0;
		for (int d = 0; d < pmf.length; d++)
		{
			variance += (d - mean) * (d - mean) * pmf[d];
		}
		assertEquals(what + " mean", mean, m.mean, 1e-9);
		assertEquals(what + " variance", variance, m.variance(), 1e-7);
	}

	@Test
	public void bloodSacrificeAddsTwentyFiveToALandedHit()
	{
		final double p = 0.85;
		// A godsword's special max: 52 x 1.1 = 57.
		final DamageMoments m = ShortForms.withExtraSplat(57, p, NONE, SpecialAttack.ANCIENT_GODSWORD);
		assertMatches("AGS", landing(convolve(successful(57, NONE), fixed(25)), p), m);
		assertEquals(p * (57 / 2.0 + 1.0 / 58 + 25), m.mean, 1e-12);
		// Under Verzik's per-hitsplat cap of 10, the 25 is held to 10 like the hit.
		assertMatches("AGS capped", landing(convolve(successful(57, 10), fixed(10)), p),
			ShortForms.withExtraSplat(57, p, 10, SpecialAttack.ANCIENT_GODSWORD));
	}

	@Test
	public void saradominsLightningAddsOneToSixteenToALandedHit()
	{
		final double p = 0.7;
		final DamageMoments m = ShortForms.withExtraSplat(48, p, NONE, SpecialAttack.SARADOMIN_SWORD);
		// The lightning's 1 to 16 has no 0 to push.
		assertMatches("SS", landing(convolve(successful(48, NONE), roll(1, 16, NONE)), p), m);
		assertEquals(p * (24 + 1.0 / 49 + 8.5), m.mean, 1e-12);
		assertMatches("SS capped", landing(convolve(successful(48, 10), roll(1, 16, 10)), p),
			ShortForms.withExtraSplat(48, p, 10, SpecialAttack.SARADOMIN_SWORD));
	}

	@Test
	public void theSplatCounts()
	{
		// The lightning is the special's second splat on the same attack: already counted.
		assertEquals(2, ShortForms.of(ItemID.SARADOMIN_SWORD, true, 1, null).count);
		assertEquals(AttackSplats.BLOOD_SACRIFICE_TICKS, AttackSplats.delayedSplatTicks(SpecialAttack.ANCIENT_GODSWORD));
		assertEquals(-1, AttackSplats.delayedSplatTicks(SpecialAttack.SARADOMIN_SWORD));
		assertEquals(-1, AttackSplats.delayedSplatTicks(null));
	}

	@Test
	public void aDelayedSplatIsClaimedOnceInItsWindow()
	{
		final AttackSplats.Delayed delayed = new AttackSplats.Delayed();
		delayed.expect(7, 109, 25, 100);
		// Not another npc, not another amount, not outside a tick either side.
		assertEquals(Integer.MIN_VALUE, delayed.claim(8, 109, 25));
		assertEquals(Integer.MIN_VALUE, delayed.claim(7, 109, 24));
		assertEquals(Integer.MIN_VALUE, delayed.claim(7, 107, 25));
		assertEquals(100, delayed.claim(7, 110, 25));
		assertEquals(Integer.MIN_VALUE, delayed.claim(7, 110, 25));
		delayed.expect(7, 120, 25, 111);
		delayed.prune(121);
		assertEquals(1, ShortForms.size(delayed));
		delayed.prune(122);
		assertEquals(0, ShortForms.size(delayed));
	}
}
