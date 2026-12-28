package com.pvmlogs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/** T-236: SpecialAttack's rows moved to data/specials.json; every special reads as the old enum ({@link SpecialAttackOld}). */
public class SpecialAttackDataTest
{
	@Test
	public void everySpecialReadsAsTheOldTable()
	{
		assertEquals(SpecialAttackOld.values().length, SpecialAttack.values().length);
		for (SpecialAttackOld old : SpecialAttackOld.values())
		{
			final SpecialAttack now = SpecialAttack.valueOf(old.name());
			final String at = old.name();
			assertArrayEquals(at, old.getItemIds(), now.itemIds);
			assertEquals(at, old.getDisplayName(), now.getDisplayName());
			assertEquals(at, old.getAttackRollMultiplier(), ShortForms.getAttackRollMultiplier(now), 0);
			assertEquals(at, old.hits(), now.hits());
			assertEquals(at, old.hasDamageMultipliers(), now.hasDamageMultipliers());
			for (int roll = 0; roll < 50000; roll += 997)
			{
				assertEquals(at, old.scaleAttackRoll(roll), now.scaleAttackRoll(roll));
			}
			for (int max = 0; max <= 90; max += 3)
			{
				assertArrayEquals(at, old.hitMaxima(max), now.hitMaxima(max));
				assertEquals(at, old.maxTotal(max), now.maxTotal(max));
			}
		}
		for (int id : GameIds.all(ItemID.class))
		{
			final SpecialAttackOld old = SpecialAttackOld.forItem(id);
			final SpecialAttack now = SpecialAttack.forItem(id);
			assertEquals("item " + id, old == null ? null : old.name(), now == null ? null : now.name());
		}
	}
}
