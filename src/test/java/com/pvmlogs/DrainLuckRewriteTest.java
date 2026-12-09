package com.pvmlogs;

import java.util.Random;
import net.runelite.client.plugins.specialcounter.SpecialWeapon;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * T-244 part 2b: what {@link DrainLuck} and {@link SpecOutcomes} keep after the Defence card and spec luck's display
 * went - the outcome shift on a kill's expected and its variance (T-050), which {@code Fight.getSumExpectedAverageHit()}
 * and {@code damageVariance()} read - is pinned against the code before ({@link DrainLuckOld}, {@link SpecOutcomesOld})
 * over random fights: the draining specials landed and missed, party drains, ordinary attacks, resets and regeneration,
 * at many Defence levels, floors and caps. Exact equality.
 */
public class DrainLuckRewriteTest
{
	private static final int INDEX = 5;
	private static final int NPC = NpcIds.GOBLIN;
	private static final SpecialWeapon[] DRAINING = {SpecialWeapon.DRAGON_WARHAMMER, SpecialWeapon.ELDER_MAUL,
		SpecialWeapon.BANDOS_GODSWORD, SpecialWeapon.ARCLIGHT, SpecialWeapon.DARKLIGHT, SpecialWeapon.EMBERLIGHT,
		SpecialWeapon.BARRELCHEST_ANCHOR, SpecialWeapon.BONE_DAGGER, SpecialWeapon.DORGESHUUN_CROSSBOW,
		SpecialWeapon.ACCURSED_SCEPTRE, SpecialWeapon.TONALZTICS_OF_RALOS, SpecialWeapon.SEERCULL,
		SpecialWeapon.EYE_OF_AYAK};

	@Test
	public void theExpectedAndItsVarianceAreTheOldOnes()
	{
		final Random random = new Random(2442);
		int compared = 0;
		int shifted = 0;
		for (int fightNo = 0; fightNo < 600; fightNo++)
		{
			final int defence = 20 + random.nextInt(380);
			final int magic = 1 + random.nextInt(300);
			final DrainRule.Target target = new DrainRule.Target(defence, magic, random.nextInt(120) - 20, 100 + random.nextInt(200),
				100 + random.nextInt(200), 100 + random.nextInt(200), random.nextInt(3) == 0 ? random.nextInt(defence) : 0,
				random.nextInt(4) == 0 ? random.nextInt(magic) : 0, false, random.nextBoolean(), random.nextInt(6) == 0,
				random.nextInt(8) == 0, random.nextInt(3) == 0 ? 10 + random.nextInt(100) : 0);
			final int max = 30 + random.nextInt(70);
			final int cap = random.nextInt(4) == 0 ? 20 + random.nextInt(40) : Integer.MAX_VALUE;
			final double scale = 0.5 + random.nextDouble();
			final DrainLuck.Evaluator figures = (npcId, base, s) -> figuresAt(s, max, cap, scale);
			final DrainTracker tracker = new DrainTracker(null);
			final double[] shiftNow = new double[2];
			final double[] shiftOld = new double[2];
			final DrainLuck now = new DrainLuck(tracker::tracked, figures, (e, v) ->
			{
				shiftNow[0] += e;
				shiftNow[1] += v;
			});
			final DrainLuckOld old = new DrainLuckOld(tracker::tracked, (npcId, base, s) -> figuresAt(s, max, cap, scale),
				(e, v) ->
				{
					shiftOld[0] += e;
					shiftOld[1] += v;
				});
			final Fight fNow = new Fight("Boss", NPC, INDEX, 1000, 0L, null, 0);
			final Fight fOld = new Fight("Boss", NPC, INDEX, 1000, 0L, null, 0);
			final DrainTracker.Tracked tracked = tracker.track(INDEX, NPC, "Boss", target);
			now.start(fNow, tracked);
			old.start(fOld, tracked);
			int tick = 10;
			for (int step = 0; step < 40; step++)
			{
				final String at = "fight " + fightNo + " step " + step;
				final int what = random.nextInt(10);
				final DrainTracker.Tracked t = tracker.tracked(INDEX);
				final DrainRule.State real = t == null ? DrainRule.State.of(target) : t.state;
				if (what < 4)
				{
					final double[] f = figuresAt(real, max, cap, scale);
					for (Object luck : new Object[]{old, now})
					{
						final Fight fight = luck == old ? fOld : fNow;
						snapshot(luck, fight, tick);
						fight.recordExpected(max, f[CombatCalc.AT_SPEC_LAND], f[CombatCalc.AT_MEAN], f[CombatCalc.AT_VARIANCE]);
						booked(luck, fight, tick, tick + 1, false, null, f[CombatCalc.AT_MEAN], f[CombatCalc.AT_VARIANCE],
							false);
					}
				}
				else if (what < 7)
				{
					final SpecialWeapon weapon = DRAINING[random.nextInt(DRAINING.length)];
					final boolean certain = random.nextInt(8) == 0;
					final int hit = random.nextInt(3) == 0 ? 0 : 1 + random.nextInt(max);
					final double[] f = figuresAt(real, max, cap, scale);
					tracker.ownThrow(tick, weapon, INDEX, NPC, "Boss", tick + 1, target, hit > 0);
					for (Object luck : new Object[]{old, now})
					{
						final Fight fight = luck == old ? fOld : fNow;
						snapshot(luck, fight, tick);
						fight.recordExpected(max, f[CombatCalc.AT_SPEC_LAND], f[CombatCalc.AT_SPEC_MEAN],
							f[CombatCalc.AT_SPEC_VARIANCE]);
						booked(luck, fight, tick, tick + 1, true, weapon, f[CombatCalc.AT_SPEC_MEAN],
							f[CombatCalc.AT_SPEC_VARIANCE], certain);
					}
					tracker.ownSplat(INDEX, tick + 1, hit);
				}
				else if (what == 7)
				{
					tracker.partyDrain(tick, DRAINING[random.nextInt(DRAINING.length)], random.nextInt(max), INDEX, NPC,
						"Boss", target);
				}
				else if (what == 8 && random.nextInt(4) == 0)
				{
					tracker.reset(INDEX, tick, "test reset");
				}
				tick += 1 + random.nextInt(6);
				tracker.tick(tick);
				old.tick(tick);
				now.tick(tick);
				assertEquals(at + " trip expected", shiftOld[0], shiftNow[0], 0);
				assertEquals(at + " trip variance", shiftOld[1], shiftNow[1], 0);
				assertEquals(at + " expected", fOld.getSumExpectedAverageHit(), fNow.getSumExpectedAverageHit(), 0);
				assertEquals(at + " variance", fOld.damageVariance(), fNow.damageVariance(), 0);
				final SpecOutcomesOld o = old.outcomes(fOld);
				final SpecOutcomes n = now.outcomes(fNow);
				assertEquals(at, o == null, n == null);
				if (o != null)
				{
					assertEquals(at + " shift", o.expectedShift(), n.expectedShift(), 0);
					assertEquals(at + " shift variance", o.varianceShift(), n.varianceShift(), 0);
					shifted += o.expectedShift() != 0 ? 1 : 0;
				}
				compared++;
			}
		}
		System.out.println("DrainLuckRewriteTest: " + compared + " steps compared, " + shifted + " with a shift");
	}

	private static void snapshot(Object luck, Fight fight, int tick)
	{
		if (luck instanceof DrainLuck)
		{
			((DrainLuck) luck).snapshot(fight, NPC, tick);
		}
		else
		{
			((DrainLuckOld) luck).snapshot(fight, NPC, tick);
		}
	}

	private static void booked(Object luck, Fight fight, int made, int tick, boolean special, SpecialWeapon weapon,
		double mean, double variance, boolean certain)
	{
		if (luck instanceof DrainLuck)
		{
			((DrainLuck) luck).booked(fight, made, tick, special, weapon, mean, variance, certain);
		}
		else
		{
			((DrainLuckOld) luck).booked(fight, made, tick, special, weapon, mean, variance, certain);
		}
	}

	// A model of the engine's figures at a drained state: accuracy falls with Defence and magic defence, the special's
	// max and the cap are the fight's.
	private static double[] figuresAt(DrainRule.State s, int max, int cap, double scale)
	{
		final double p = Math.max(0.05, Math.min(0.97, 1.0 - (s.defence + Math.max(0, s.magicDefence)) / 600.0));
		final int top = Math.min(max, cap);
		final double mean = p * top / 2.0 * scale;
		final double second = p * top * (2.0 * top + 1) / 6.0 * scale * scale;
		final double[] f = new double[CombatCalc.AT_WIDTH];
		f[CombatCalc.AT_MEAN] = mean * 0.8;
		f[CombatCalc.AT_VARIANCE] = Math.max(0, second * 0.64 - f[CombatCalc.AT_MEAN] * f[CombatCalc.AT_MEAN]);
		f[CombatCalc.AT_SPEC_MEAN] = mean;
		f[CombatCalc.AT_SPEC_VARIANCE] = Math.max(0, second - mean * mean);
		f[CombatCalc.AT_SPEC_LAND] = p;
		f[CombatCalc.AT_SPEC_ACCURACY] = p;
		f[CombatCalc.AT_SPEC_MAX] = max;
		f[CombatCalc.AT_CAP] = cap;
		f[CombatCalc.AT_MAGIC_DEFENCE] = s.magicDefence;
		return f;
	}
}
