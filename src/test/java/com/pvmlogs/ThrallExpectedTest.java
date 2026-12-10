package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.Skill;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-258: with the XP check out (T-255) a thrall's splats count as the player's damage, so while his thrall is out its
 * attacks are expected too: one every fourth tick of the fight, a roll of 0 to its tier's max that never misses. And
 * the Void Flare cast of Eric's log of 2026-12-09 20:46, which a thrall's splat took the award of.
 */
public class ThrallExpectedTest
{
	private static final int NONE = Integer.MIN_VALUE;
	private static final double EXACT = 1e-9;

	/** A fight with one attack booked and scored (so its spread is known), then {@code ticks - 1} ticks on cooldown. */
	private static Fight fought(DamageMoments thrall, int ticks)
	{
		final Fight f = new Fight("Yama", NpcID.VARDORVIS, 1, 2500, 0L, null, 0);
		f.thrall = thrall;
		f.recordAttackMade();
		f.recordExpected(58, 0.7, 20.0, 400.0);
		for (int i = 1; i < ticks; i++)
		{
			f.recordTickSpent();
		}
		return f;
	}

	@Test
	public void aThrallOutAddsAnAttackOfItsEveryFourthTick()
	{
		// A greater thrall: 0 to 3, each as likely. Mean 1.5; variance (0 + 1 + 4 + 9) / 4 - 1.5² = 1.25.
		final DamageMoments greater = DamageMoments.capped(3, 3);
		assertEquals(1.5, greater.mean, EXACT);
		assertEquals(1.25, greater.variance(), EXACT);
		final Fight none = fought(DamageMoments.ZERO, 40);
		final Fight with = fought(greater, 40);
		assertEquals(40, with.getCombatTicks());
		// Forty ticks: ten attacks of the thrall's.
		assertEquals(none.getSumExpectedAverageHit() + 10 * 1.5, with.getSumExpectedAverageHit(), EXACT);
		assertEquals(none.damageVariance() + 10 * 1.25, with.damageVariance(), EXACT);
		// Thirty-nine: nine. The count is the fight's own ticks, so a short fight expects none.
		assertEquals(20.0 + 9 * 1.5, fought(greater, 39).getSumExpectedAverageHit(), EXACT);
		assertEquals(20.0, fought(greater, 3).getSumExpectedAverageHit(), EXACT);
	}

	@Test
	public void noThrallChangesNothing()
	{
		final Fight f = fought(DamageMoments.ZERO, 40);
		assertEquals(20.0, f.getSumExpectedAverageHit(), 0);
		assertEquals(400.0, f.damageVariance(), 0);
		// A fight the plugin has not yet set a roll on (it sets one each tick) expects none.
		final Fight fresh = new Fight("Yama", NpcID.VARDORVIS, 1, 2500, 0L, null, 0);
		for (int i = 0; i < 8; i++)
		{
			fresh.recordAttackMade();
		}
		assertEquals(0.0, fresh.getSumExpectedAverageHit(), 0);
	}

	@Test
	public void itIsNoAttackOfThePlayers()
	{
		final Fight none = fought(DamageMoments.ZERO, 40);
		final Fight with = fought(DamageMoments.capped(3, 3), 40);
		// No attempt, no expected sample, nothing STATS CHECK counts landings against: only the damage expected.
		assertEquals(none.getAttempts(), with.getAttempts());
		assertEquals(none.getExpectedTargetSamples(), with.getExpectedTargetSamples());
		assertEquals(none.expectedMaxHit(), with.expectedMaxHit(), 0);
		assertEquals(none.expectedAccuracy(), with.expectedAccuracy(), 0);
		assertEquals(none.getDamageDealt(), with.getDamageDealt());
	}

	@Test
	public void itsRollIsCappedAtWhatTheTargetHasLeft()
	{
		// One hitpoint left: a 1, 2 or 3 all deal 1. Mean 3/4; variance 3/4 - 9/16.
		final DamageMoments last = DamageMoments.capped(3, 1);
		assertEquals(0.75, last.mean, EXACT);
		assertEquals(0.1875, last.variance(), EXACT);
		final Fight f = fought(last, 8);
		assertEquals(20.0 + 2 * 0.75, f.getSumExpectedAverageHit(), EXACT);
		assertEquals(400.0 + 2 * 0.1875, f.damageVariance(), EXACT);
		// Nothing left, and no thrall in view (max 0): nothing expected.
		assertEquals(0.0, DamageMoments.capped(3, 0).mean, 0);
		assertEquals(0.0, DamageMoments.capped(0, 0).mean, 0);
		assertEquals(0.0, DamageMoments.capped(0, 0).variance(), 0);
	}

	@Test
	public void theTierIsTheThrallsNpc()
	{
		assertEquals(1, Thralls.maxHit(NpcID.ARCEUUS_THRALL_GHOST_LESSER));
		assertEquals(2, Thralls.maxHit(NpcID.ARCEUUS_THRALL_SKELETON_SUPERIOR));
		assertEquals(3, Thralls.maxHit(NpcID.ARCEUUS_THRALL_ZOMBIE_GREATER));
		assertEquals(0, Thralls.maxHit(NpcID.VARDORVIS));
		for (int id = 0; id < 20000; id++)
		{
			assertEquals("npc " + id, Math.max(0, ThrallsOld.maxHit(id)), Thralls.maxHit(id));
		}
	}

	/** A Purging staff cast for 77 at a Void Flare, as [3223] of Eric's log of 2026-11-29 paid it. */
	private static XpLedger castPaid(int tick)
	{
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.DEFENCE, 77);
		ledger.add(Skill.HITPOINTS, 103);
		ledger.add(Skill.MAGIC, 146);
		ledger.close(tick, NpcID.YAMA_VOIDFLARE, 1.0, null);
		return ledger;
	}

	@Test
	public void aThrallsSplatTookTheCastsAward()
	{
		// What happened at [472] of the 20:46 log (build 64d6f7b). The cast pays on 470 and lands on 472; the staff's cast
		// shows no projectile, so its award is all that books it. The thrall's 2 on Yama on 471 asks first, and the award
		// answers it as it answers any splat it paid at least that much for: the cast was booked there, in Yama's fight.
		final XpLedger ledger = castPaid(470);
		assertEquals(470, ledger.attackTickFor(2, 471));
		assertTrue(ledger.paidAsShot(2, 471));
		assertEquals(470, PvmPerformancePlugin.shotThrownOn(471, 470, 469, 465));
		// And its own splat, a tick later on the flare, found that throw already booked: attempts=0, damage=73.
		assertEquals(NONE, PvmPerformancePlugin.shotThrownOn(472, 470, 475, 470));
	}

	@Test
	public void aThrallSizedSplatTakesOnlyAnAwardThatPaidJustThatMuch()
	{
		final XpLedger ledger = castPaid(470);
		// The thrall's 2: the award paid 77, not 2. The plugin then neither asks the award's tick nor spends it...
		assertFalse(ledger.paidExactly(2, 471));
		// ...so the cast's own splat finds it whole, thrown on 470, a new attack after the blow booked on 465.
		assertTrue(ledger.paidExactly(77, 472));
		assertEquals(470, ledger.attackTickFor(77, 472));
		assertEquals(470, PvmPerformancePlugin.shotThrownOn(472, ledger.attackTickFor(77, 472), 469, 465));
		// A hit of the player's own that small is still his: its award paid just that.
		final XpLedger small = new XpLedger();
		small.add(Skill.RANGED, 8);
		small.add(Skill.HITPOINTS, 2);
		small.close(100, NpcID.VARDORVIS, 1.0, null);
		assertTrue(small.paidExactly(2, 102));
		assertFalse(small.paidExactly(3, 102));
	}
}
