package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * One throw is one attack however many it catches, and the accuracy divides by
 * what it reached rather than by what was thrown. Chinchompas into a pile of
 * adds is the case: five npcs, one throw, and three of them take damage is
 * three of five - not three of one, and not three attacks.
 */
public class AoeAttributionTest
{
	private static Fight fight()
	{
		return new Fight("target", NpcIds.GOBLIN, 1, 100, 0L, null, 0);
	}

	/** One throw at {@code caught} npcs, of which {@code landed} take damage. */
	private static Fight throwAt(int caught, int landed)
	{
		final Fight f = fight();
		f.recordAttackMade();
		f.recordDamageDealt(landed > 0 ? 10 : 0, 0L, landed > 0);
		for (int extra = 1; extra < caught; extra++)
		{
			final boolean hit = extra < landed;
			f.recordExtraTarget(hit ? 10 : 0, 0L, hit);
		}
		return f;
	}

	@Test
	public void oneThrowIsOneAttackHoweverManyItCatches()
	{
		final Fight f = throwAt(5, 3);
		assertEquals("one throw", 1, f.getAttacksMade());
		assertEquals("one attempt", 1, f.getAttempts());
		assertEquals("three of them took damage", 3, f.getHits());
	}

	@Test
	public void everythingItCaughtLendsItsDamageToTheSameAttack()
	{
		final Fight f = throwAt(5, 3);
		assertEquals(30, f.getDamageDealt());
	}

	@Test
	public void singleTargetCombatIsUnchanged()
	{
		final Fight f = fight();
		f.recordAttackMade();
		f.recordDamageDealt(10, 0L, true);
		f.recordAttackMade();
		f.recordDamageDealt(0, 0L, false);
		assertEquals(2, f.getAttempts());
		assertEquals(1, f.getHits());
	}

	@Test
	public void aBurstOnOneNpcIsOneTarget()
	{
		// A scythe lands three splats on the same enemy and they are one blow, so the second and third bring damage and
		// nothing else - the same rule that already makes them one landed attack.
		final Fight f = fight();
		f.recordAttackMade();
		f.recordDamageDealt(10, 0L, true);
		f.recordExtraTarget(6, 0L, true);
		f.recordExtraTarget(3, 0L, false);
		f.recordExtraTarget(1, 0L, false);
		assertEquals(2, f.getHits());
		assertEquals(20, f.getDamageDealt());
	}
}
