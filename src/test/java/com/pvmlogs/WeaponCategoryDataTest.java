package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** T-236: WeaponCategory's rows moved to data/weapon-categories.json; every category reads as the old enum. */
public class WeaponCategoryDataTest
{
	private static List<String> styles(List<AttackStyle> list)
	{
		final List<String> out = new ArrayList<>();
		for (AttackStyle s : list)
		{
			out.add(s.getVarpValue() + " " + s.getDisplayName() + " " + s.getAttackType() + " " + s.getCombatStyle());
		}
		return out;
	}

	@Test
	public void everyCategoryReadsAsTheOldTable()
	{
		assertEquals(WeaponCategoryOld.values().length, WeaponCategory.values().length);
		for (WeaponCategoryOld old : WeaponCategoryOld.values())
		{
			final WeaponCategory now = WeaponCategory.valueOf(old.name());
			assertEquals(old.name(), old.getVarbitValue(), now.getVarbitValue());
			assertEquals(old.name(), old.getGameName(), now.getGameName());
			assertEquals(old.name(), styles(old.getAttackStyles()), styles(now.getAttackStyles()));
			for (int varp = -1; varp <= 6; varp++)
			{
				final AttackStyle a = old.styleFor(varp);
				final AttackStyle b = now.styleFor(varp);
				assertEquals(old.name() + " " + varp, a == null ? null : a.getDisplayName(), b == null ? null : b.getDisplayName());
			}
			assertEquals(old.name(), now, WeaponCategory.forName("Category: " + old.getGameName()));
			assertEquals(old.name(), now, WeaponCategory.forVarbit(old.getVarbitValue()));
		}
	}
}
