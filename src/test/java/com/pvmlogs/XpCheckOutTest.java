package com.pvmlogs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-255: the XP check (thrall, recoil, vengeance) is out of this edition, so their splats count as the player's.
 * What attack booking keeps so they aren't taken for attacks.
 */
public class XpCheckOutTest
{
	private static final int NONE = Integer.MIN_VALUE;

	@Test
	public void aBlowThrownWhileTheWeaponIsOnCooldownIsNoBlow()
	{
		// A 4-tick weapon's blow thrown on 197 is due again on 201. A thrall's splat on 200 or 201 would book a blow thrown
		// on 199 or 200.
		assertTrue(PvmPerformancePlugin.thrownInCooldown(199, 201, false));
		assertTrue(PvmPerformancePlugin.thrownInCooldown(200, 201, false));
		// On time, and late: the player's.
		assertFalse(PvmPerformancePlugin.thrownInCooldown(201, 201, false));
		assertFalse(PvmPerformancePlugin.thrownInCooldown(206, 201, false));
		// After an attack booked from a projectile, whose tick is known a tick less exactly, a tick's slack.
		assertFalse(PvmPerformancePlugin.thrownInCooldown(200, 201, true));
		assertTrue(PvmPerformancePlugin.thrownInCooldown(199, 201, true));
		// No attack booked yet: nothing to be on cooldown from.
		assertFalse(PvmPerformancePlugin.thrownInCooldown(5, NONE, false));
	}

	@Test
	public void aThrallIsStillKnownSoItIsNoAddAndItsProjectileNoShot()
	{
		assertTrue(Thralls.isThrall(NpcID.ARCEUUS_THRALL_GHOST_GREATER));
		assertTrue(Thralls.isThrall(NpcID.ARCEUUS_THRALL_ZOMBIE_LESSER));
		assertFalse(Thralls.isThrall(NpcID.VARDORVIS));
		assertFalse(Thralls.PROJECTILES.isEmpty());
		// A greater thrall's is the most any deals.
		assertTrue(PvmPerformancePlugin.THRALL_MAX_HIT == 3);
	}
}
