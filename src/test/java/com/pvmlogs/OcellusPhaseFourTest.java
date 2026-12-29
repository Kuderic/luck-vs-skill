package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.List;
import org.junit.Test;

/**
 * T-338: Ocellus's phase 4, from a quarter of his hitpoints: his ranged defences drop from 250 to 100 and his magic
 * defence from 200 to 100 (the DPS calc's facts at 69eb3b4, and the wiki's). No log of him yet: the quarter is worked
 * out from the wiki's quadrants.
 */
public class OcellusPhaseFourTest
{
	private static final int OCELLUS = 16677;
	/** 5,250 hitpoints: a quarter is 1,312.5. */
	private static final double FULL = 5250;

	private static List<BossRules.ModifierRule> at(int hp, String style)
	{
		final BossRules rules = BossRules.load(new Gson(), null);
		return new ModifierTracker(null).applying(1, rules.forNpc(OCELLUS).damageModifiers, OCELLUS, style, 100, 102,
			false, (id, range) -> false, null, new ModifierTracker.Situation(hp < 0 ? -1 : hp / FULL, null));
	}

	@Test
	public void hisRangedDefenceDrops()
	{
		// At his full 250 Defence and at the 150 it drains to: the bonus alone, 250 to 100.
		for (int defence : new int[] {250, 150})
		{
			final int phaseThree = (defence + 9) * (250 + 64);
			final int phaseFour = (defence + 9) * (100 + 64);
			assertEquals(phaseThree, ModifierTracker.defenceRoll(at(1313, "RANGED"), "RANGED", phaseThree));
			assertEquals(phaseFour, ModifierTracker.defenceRoll(at(1312, "RANGED"), "RANGED", phaseThree));
		}
		// Melee's bonuses don't move, and hitpoints that aren't known change nothing.
		assertEquals(40_000, ModifierTracker.defenceRoll(at(1000, "MELEE"), "CRUSH", 40_000));
		assertTrue(at(-1, "RANGED").isEmpty());
	}

	@Test
	public void hisMagicDefenceDrops()
	{
		assertEquals(0, ModifierTracker.magicDefenceFlat(at(1313, "MAGIC")));
		assertEquals(-100, ModifierTracker.magicDefenceFlat(at(1312, "MAGIC")));
	}
}
