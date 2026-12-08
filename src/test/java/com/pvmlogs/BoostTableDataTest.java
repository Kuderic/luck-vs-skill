package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/** T-236: BoostTable's table moved to data/boosts.json; every item answers as the old Java table ({@link BoostTableOld}). */
public class BoostTableDataTest
{
	@Test
	public void everyItemBoostsAsTheOldTable()
	{
		assertEquals(BoostTableOld.size(), BoostTable.size());
		for (int id : GameIds.all(ItemID.class))
		{
			final BoostTableOld.Boost old = BoostTableOld.get(id);
			final BoostTable.Boost now = BoostTable.get(id);
			if (old == null)
			{
				assertNull("item " + id, now);
				continue;
			}
			assertEquals("item " + id, old.divine, now.divine);
			assertEquals("item " + id, old.heart, now.heart);
			assertEquals("item " + id, old.moonlight, now.moonlight);
			for (Skill skill : Skill.values())
			{
				for (int base = 1; base <= 99; base += 7)
				{
					for (int herblore : new int[]{1, 45, 55, 99})
					{
						assertEquals("item " + id + " " + skill + " " + base, old.boost(skill, base, herblore),
							now.boost(skill, base, herblore));
					}
				}
			}
		}
	}
}
