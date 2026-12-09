package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * T-245 (T-239's review note 1): a cast seen from its animation, with no projectile to book it, at a monster the boss's
 * open fight takes as an unlisted add is booked as an attack at that add, as a shot or a blow at it is. Before, T-239's
 * bosses-only rule dropped it: its splat was already kept out of the fight as the add's, but the cast booked nothing.
 */
public class CastAtTest
{
	private static PvmPerformancePlugin.CastAt at(boolean attackable, boolean monster, boolean add,
		PvmPerformancePlugin.Swat swat)
	{
		return PvmPerformancePlugin.castAt(attackable, monster, () -> add, () -> swat);
	}

	@Test
	public void aCastAtABosssUnlistedAddIsAnAttackAtTheAdd()
	{
		assertEquals(PvmPerformancePlugin.CastAt.ADD, at(true, true, true, PvmPerformancePlugin.Swat.NONE));
	}

	@Test
	public void aCastAtAnyOtherMonsterBooksNothing()
	{
		// No boss's fight open, or the add released: bosses only (T-239).
		assertEquals(PvmPerformancePlugin.CastAt.NOTHING, at(true, true, false, PvmPerformancePlugin.Swat.NONE));
		assertEquals(PvmPerformancePlugin.CastAt.NOTHING, at(false, true, true, PvmPerformancePlugin.Swat.NONE));
	}

	@Test
	public void aCastAtABossOrAGroupsNpcIsAsBefore()
	{
		// A fight of its own, or none at a weak add (T-180), and the add check never asked.
		final java.util.function.BooleanSupplier never = () ->
		{
			throw new AssertionError("asked");
		};
		assertEquals(PvmPerformancePlugin.CastAt.FIGHT,
			PvmPerformancePlugin.castAt(true, false, never, () -> PvmPerformancePlugin.Swat.NONE));
		assertEquals(PvmPerformancePlugin.CastAt.NOTHING,
			PvmPerformancePlugin.castAt(true, false, never, () -> PvmPerformancePlugin.Swat.IN_FIGHT));
		assertEquals(PvmPerformancePlugin.CastAt.NOTHING,
			PvmPerformancePlugin.castAt(true, false, never, () -> PvmPerformancePlugin.Swat.NO_FIGHT));
		assertEquals(PvmPerformancePlugin.CastAt.NOTHING,
			PvmPerformancePlugin.castAt(false, false, never, () -> PvmPerformancePlugin.Swat.NONE));
	}
}
