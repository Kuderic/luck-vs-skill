package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import com.pvmlogs.LedgerExamples.FakeScope;
import java.util.Arrays;
import org.junit.Test;

/**
 * T-080: the idle time a boss's mechanic forced (T-074), out of the setup's
 * time. T-241: the fight overlay's {@code  mechanics} line, and its tests, are gone.
 */
public class MechanicsLineTest
{

	/** Eric's kill's figures, at the Leviathan: 10 ticks held off by the stun and specials. */
	private static FakeScope leviathan()
	{
		final FakeScope s = LedgerExamples.kill();
		s.ticksMechanics = 10;
		return s;
	}

	@Test
	public void mechanicsTimeIsOutOfTheSetupCostAndNeverACost()
	{
		final LedgerRows.Numbers before = new LedgerRows.Numbers(LedgerExamples.kill());
		final LedgerRows.Numbers after = new LedgerRows.Numbers(leviathan());
		assertEquals(6.0, after.mechanicsCost, 1e-9);
		assertEquals(0, before.mechanicsCost, 0);
		// Charged at the setup's efficiency before; out of the setup's time now.
		assertEquals(before.setupCost - 6.0 * (1 - after.efficiency), after.setupCost, 1e-9);
		assertEquals(before.uptimeCost, after.uptimeCost, 0);
		assertEquals(before.eatingCost, after.eatingCost, 0);
	}

	@Test
	public void roomRaidAndTripCarryTheMechanicsTicks()
	{
		final Fight f = new Fight("The Leviathan", NpcIds.GOBLIN, 1, 1000, 0L, null, 0);
		f.recordAttackMade(false, 1.0);
		for (int i = 0; i < 5; i++)
		{
			f.recordTickMechanic(true);
		}
		final Encounter room = new Encounter("The Leviathan", null, 0L);
		room.add(f);
		final Raid raid = new Raid(RaidType.TOMBS_OF_AMASCUT, 1, 0L);
		raid.add(room);
		for (LedgerRows.Scope scope : Arrays.asList(LedgerRows.of(room), LedgerRows.of(raid)))
		{
			assertEquals(5, scope.ticksMechanics());
			assertEquals(3.0, new LedgerRows.Numbers(scope).mechanicsCost, 1e-9);
		}
	}
}
