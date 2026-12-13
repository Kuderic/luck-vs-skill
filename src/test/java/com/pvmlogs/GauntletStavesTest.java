package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * T-269: the Gauntlet's crystal and corrupted staves hit a fixed max by tier, whatever the Magic level: basic 23, attuned
 * 31, perfected 39 (the OSRS Wiki DPS calculator, src/lib/PlayerVsNPCCalc.ts at 69eb3b4; facts only). Before, they had
 * no max at all (max 0, dps -1 in both editions' logs of Eric's Corrupted Hunllef kill of 2026-12-13), so their attacks
 * were expected at nothing. The magic damage bonus and prayers apply to them as to every powered staff (the same path).
 * `slim`'s twin of this test builds the engine and checks the figures it hands the DPS box; `master`'s engine reads item
 * names from RuneLite's item manager, which a test can't build, so here the rule itself is pinned.
 */
public class GauntletStavesTest
{
	@Test
	public void eachStaffHasItsTiersMax()
	{
		final String[] tiers = {"basic", "attuned", "perfected"};
		final int[] max = {23, 31, 39};
		for (int tier = 0; tier < 3; tier++)
		{
			assertEquals(max[tier], CombatCalc.gauntletStaffMaxHit("crystal staff (" + tiers[tier] + ")"));
			assertEquals(max[tier], CombatCalc.gauntletStaffMaxHit("corrupted staff (" + tiers[tier] + ")"));
		}
	}

	/** The Gauntlet's bows and halberds, and other staves, aren't these staves. */
	@Test
	public void otherWeaponsArentGauntletStaves()
	{
		for (String name : new String[]{"crystal bow (perfected)", "corrupted bow (attuned)", "crystal halberd (basic)",
			"corrupted halberd (perfected)", "corrupted sceptre", "crystal sceptre", "staff of the dead",
			"trident of the seas", "crystal bow"})
		{
			assertEquals(name, 0, CombatCalc.gauntletStaffMaxHit(name));
		}
	}

	/**
	 * The attuned staff at the Corrupted Hunllef: a roll from 0 to 31 that lands at the hit chance, a landed 0 pushed up
	 * to 1. At Eric's logged accuracy (0.697) that is 10.82 an attack, where the kill expected 0.
	 */
	@Test
	public void theAttunedStaffsExpectedAtTheHunllef()
	{
		final DamageMoments m = CombatCalc.ordinaryMoments(31, 0.697, 1, 1000, true);
		assertEquals(0.697 * 497 / 32, m.mean, 1e-9);
		assertEquals(109.7, m.variance(), 0.1);
	}
}
