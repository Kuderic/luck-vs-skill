package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * The ledger as attack booking reads it. T-255 took its judging of splats out (coverage, trust: the thrall, recoil and
 * vengeance check), and their tests with it; what each of those pinned about which attack pays a splat is asked of
 * {@link XpLedger#attackTickFor} here.
 */
public class XpLedgerTest
{
	private static final int NPC = 1234;
	private static final int NONE = Integer.MIN_VALUE;

	/** One ranged attack on {@code tick} that dealt {@code damage} at this multiplier. */
	private static void rangedAttack(XpLedger ledger, int tick, int damage, double m)
	{
		ledger.add(Skill.RANGED, (int) Math.floor(4 * damage * m));
		ledger.add(Skill.HITPOINTS, (int) Math.floor(4.0 / 3.0 * damage * m));
		ledger.close(tick, NPC, 1.0, null);
	}

	@Test
	public void aSplatIsPaidByTheAttackStillLanding()
	{
		final XpLedger ledger = new XpLedger();
		rangedAttack(ledger, 10, 40, 1.0);
		assertEquals(10, ledger.attackTickFor(40, 12));
		assertTrue(ledger.paidAsShot(40, 12));
		// A two could be part of a multi-hit attack still landing.
		assertEquals(10, ledger.attackTickFor(2, 12));
	}

	@Test
	public void nothingLandsOnTheTickItIsThrown()
	{
		final XpLedger ledger = new XpLedger();
		rangedAttack(ledger, 10, 40, 1.0);
		assertEquals(NONE, ledger.attackTickFor(2, 10));
	}

	@Test
	public void onceTheAttackHasLandedNothingPaysASmallSplat()
	{
		final XpLedger ledger = new XpLedger();
		rangedAttack(ledger, 10, 40, 1.0);
		ShortForms.spend(ledger, 40, 12, true);
		assertEquals(NONE, ledger.attackTickFor(2, 13));
		assertFalse(ledger.paidAsShot(2, 13));
	}

	@Test
	public void withNoAttackPaidForNothingPaysASplat()
	{
		assertEquals(NONE, new XpLedger().attackTickFor(3, 50));
	}

	@Test
	public void aZeroIsPaidByNothing()
	{
		final XpLedger ledger = new XpLedger();
		rangedAttack(ledger, 10, 40, 1.0);
		assertEquals(NONE, ledger.attackTickFor(0, 12));
	}

	@Test
	public void aScythesThirdHitFinishesItsAttack()
	{
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.STRENGTH, 4 * 47);
		ledger.add(Skill.HITPOINTS, 62);
		ledger.close(10, NPC, 1.0, null);
		ShortForms.spend(ledger, 30, 11, true);
		ShortForms.spend(ledger, 15, 11, true);
		assertEquals(10, ledger.attackTickFor(2, 11));
		assertFalse("a blow's, not a shot's", ledger.paidAsShot(2, 11));
		ShortForms.spend(ledger, 2, 11, true);
		assertEquals(NONE, ledger.attackTickFor(2, 11));
	}

	@Test
	public void aWrongStartingMultiplierIsCorrected()
	{
		final XpLedger ledger = new XpLedger();
		// Three claw specials on Vardorvis as logged: 29, 41 and 42 damage, paid at x1.55, read at x1.70.
		final int[][] specs = {{180, 60, 29}, {254, 84, 41}, {260, 87, 42}};
		int tick = 180;
		for (int[] spec : specs)
		{
			ledger.add(Skill.STRENGTH, spec[0]);
			ledger.add(Skill.HITPOINTS, spec[1]);
			assertFalse("undecodable at the wrong multiplier", ledger.close(tick, NPC, 1.70, null).decoded());
			ShortForms.spend(ledger, spec[2], tick + 1, true);
			tick += 4;
		}
		ledger.expire(tick + XpLedger.WINDOW_TICKS);
		assertEquals(1.55, ledger.multiplierFor(NPC, 1.70), 1e-9);
	}

	@Test
	public void aRightStartingMultiplierIsConfirmedNotChanged()
	{
		final XpLedger ledger = new XpLedger();
		final int[][] specs = {{180, 60, 29}, {254, 84, 41}};
		int tick = 180;
		for (int[] spec : specs)
		{
			ledger.add(Skill.STRENGTH, spec[0]);
			ledger.add(Skill.HITPOINTS, spec[1]);
			assertTrue(ledger.close(tick, NPC, 1.55, null).decoded());
			ShortForms.spend(ledger, spec[2], tick + 1, true);
			tick += 4;
		}
		ledger.expire(tick + XpLedger.WINDOW_TICKS);
		assertEquals(1.55, ledger.multiplierFor(NPC, 1.0), 1e-9);
	}

	@Test
	public void splatsThatCouldBeAThrallsTeachItNothing()
	{
		// True bonus +20%, formula says none; every attack has a splat a thrall could have dealt beside it.
		final XpLedger ledger = new XpLedger();
		int tick = 10;
		for (int i = 0; i < 4; i++)
		{
			rangedAttack(ledger, tick, 50, 1.2);
			ShortForms.spend(ledger, 48, tick + 2, true);
			ShortForms.spend(ledger, 2, tick + 2, false);
			tick += 5;
		}
		ledger.expire(tick + 20);
		assertEquals(1.0, ledger.multiplierFor(NPC, 1.0), 1e-9);
	}

	@Test
	public void itLearnsAMultiplierTheFormulaGotWrong()
	{
		final XpLedger ledger = new XpLedger();
		// True bonus +20%, formula says none.
		int tick = 10;
		for (int i = 0; i < 4; i++)
		{
			rangedAttack(ledger, tick, 50, 1.2);
			ShortForms.spend(ledger, 50, tick + 2, true);
			tick += 5;
		}
		ledger.expire(tick + 20);
		assertEquals(1.2, ledger.multiplierFor(NPC, 1.0), 1e-9);
	}

	@Test
	public void expiredAwardsPayNothing()
	{
		final XpLedger ledger = new XpLedger();
		rangedAttack(ledger, 10, 40, 1.0);
		ledger.expire(10 + XpLedger.WINDOW_TICKS + 1);
		assertEquals(NONE, ledger.attackTickFor(2, 10 + XpLedger.WINDOW_TICKS + 1));
	}
}
