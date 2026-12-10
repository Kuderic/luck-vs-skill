package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.Skill;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-258: with the XP check out (T-255) a thrall's splats count as the player's damage, so while his thrall is out its
 * attacks are expected too: a roll of 0 to its tier's max that never misses, once for each of its projectiles at the
 * fight's target, at most one in four ticks. And the Void Flare cast of Eric's log of 2026-12-09 20:46, which a
 * thrall's splat took the award of.
 */
public class ThrallExpectedTest
{
	private static final int NONE = Integer.MIN_VALUE;
	private static final double EXACT = 1e-9;

	/** A fight with one attack booked and scored (so its spread is known), then the thrall's {@code attacks}. */
	private static Fight fought(DamageMoments roll, int attacks)
	{
		final Fight f = new Fight("Yama", NpcID.VARDORVIS, 1, 2500, 0L, null, 0);
		f.recordAttackMade();
		f.recordExpected(58, 0.7, 20.0, 400.0);
		for (int i = 0; i < 39; i++)
		{
			f.recordTickSpent();
		}
		for (int i = 0; i < attacks; i++)
		{
			f.thrallAttack(roll);
		}
		return f;
	}

	@Test
	public void eachAttackOfTheThrallsAddsItsRoll()
	{
		// A greater thrall: 0 to 3, each as likely. Mean 1.5; variance (0 + 1 + 4 + 9) / 4 - 1.5² = 1.25.
		final DamageMoments greater = DamageMoments.capped(3, 3);
		assertEquals(1.5, greater.mean, EXACT);
		assertEquals(1.25, greater.variance(), EXACT);
		final Fight none = fought(greater, 0);
		final Fight with = fought(greater, 10);
		assertEquals(20.0, none.getSumExpectedAverageHit(), 0);
		assertEquals(400.0, none.damageVariance(), 0);
		assertEquals(20.0 + 10 * 1.5, with.getSumExpectedAverageHit(), EXACT);
		assertEquals(400.0 + 10 * 1.25, with.damageVariance(), EXACT);
	}

	@Test
	public void itIsNoAttackOfThePlayers()
	{
		final Fight none = fought(DamageMoments.capped(3, 3), 0);
		final Fight with = fought(DamageMoments.capped(3, 3), 10);
		// No attempt, no tick, no expected sample, nothing STATS CHECK counts landings against: only the damage expected.
		assertEquals(none.getAttempts(), with.getAttempts());
		assertEquals(none.getCombatTicks(), with.getCombatTicks());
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
		final Fight f = fought(last, 2);
		assertEquals(20.0 + 2 * 0.75, f.getSumExpectedAverageHit(), EXACT);
		assertEquals(400.0 + 2 * 0.1875, f.damageVariance(), EXACT);
		// Nothing left, and no thrall in view (max 0): nothing expected.
		assertEquals(0.0, DamageMoments.capped(3, 0).mean, 0);
		assertEquals(0.0, DamageMoments.capped(0, 0).mean, 0);
		assertEquals(0.0, DamageMoments.capped(0, 0).variance(), 0);
	}

	@Test
	public void oneGoesOutWithItsProjectileAtMostOnceInFourTicks()
	{
		// A projectile of a thrall's at the fight's target, four ticks or more after the last one counted.
		assertTrue(PvmPerformancePlugin.thrallGoesOut(4, true, false));
		assertTrue(PvmPerformancePlugin.thrallGoesOut(9, true, false));
		// A second thrall's (a party member's) inside the same four ticks is not another attack of the player's.
		assertFalse(PvmPerformancePlugin.thrallGoesOut(1, true, false));
		assertFalse(PvmPerformancePlugin.thrallGoesOut(3, true, false));
		// No projectile at the target: a thrall that fires them is not attacking, however long since.
		assertFalse(PvmPerformancePlugin.thrallGoesOut(40, false, false));
		// A zombie fires none, so the clock stands in: every fourth tick.
		assertTrue(PvmPerformancePlugin.thrallGoesOut(4, false, true));
		assertFalse(PvmPerformancePlugin.thrallGoesOut(3, false, true));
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
			assertEquals("npc " + id, ThrallsOld.firesProjectile(id), Thralls.FIRE.contains(id));
		}
		assertTrue(Thralls.FIRE.contains(NpcID.ARCEUUS_THRALL_GHOST_GREATER));
		assertFalse(Thralls.FIRE.contains(NpcID.ARCEUUS_THRALL_ZOMBIE_GREATER));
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
