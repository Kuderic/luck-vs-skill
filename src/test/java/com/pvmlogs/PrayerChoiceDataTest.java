package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** T-236: PrayerChoice's rows moved to data/prayers.json; every prayer reads as the old enum ({@link PrayerChoiceOld}). */
public class PrayerChoiceDataTest
{
	@Test
	public void everyPrayerReadsAsTheOldTable()
	{
		assertEquals(PrayerChoiceOld.values().length, PrayerChoice.values().length);
		for (PrayerChoiceOld old : PrayerChoiceOld.values())
		{
			final PrayerChoice now = PrayerChoice.valueOf(old.name());
			assertEquals(old.name(), old.displayName, now.getDisplayName());
			assertEquals(old.name(), old.attackMultiplier, now.getAttackMultiplier(), 0);
			assertEquals(old.name(), old.strengthMultiplier, now.getStrengthMultiplier(), 0);
			assertEquals(old.name(), old.magicDamagePercent, now.getMagicDamagePercent(), 0);
			assertEquals(old.name(), old.toString(), now.toString());
		}
	}
}
