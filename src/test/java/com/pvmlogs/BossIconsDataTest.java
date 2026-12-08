package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import java.util.Map;
import org.junit.Test;

/** T-236: SidePanelBossIcons' other names moved to data/boss-icons.json; every name takes its old icon. */
public class BossIconsDataTest
{
	@Test
	public void everyOtherNameTakesItsOldIcon()
	{
		assertEquals(true, BossIconsOld.OTHER_NAMES.size() > 30);
		for (Map.Entry<String, ?> e : BossIconsOld.OTHER_NAMES.entrySet())
		{
			assertEquals(e.getKey(), e.getValue(), SidePanelBossIcons.skill(e.getKey(), null));
		}
	}
}
