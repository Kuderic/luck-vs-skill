package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;
import org.junit.Test;

/**
 * Each boss's own colour (Eric, 2026-10-28): themed per boss, the accent for a
 * boss with none, white for anything else. The DPS box's {@code vs} line and
 * the side panel use it.
 */
public class BossColoursTest
{

	@Test
	public void eachBossHasItsColourAndOthersStayWhite()
	{
		assertEquals(0xFF66B2, BossColours.of("Vardorvis"));
		assertEquals(0x7CFC5A, BossColours.of("zulrah"));
		// Apostrophes and case don't matter: the hiscores spell some names differently from the game.
		assertEquals(BossColours.of("Kree'Arra"), BossColours.of("Kreearra"));
		assertEquals(BossColours.of("Phosani's Nightmare"), BossColours.of("The Nightmare"));
		// A boss with no colour of its own takes the accent; anything that isn't a boss, none.
		assertEquals(BossColours.ACCENT, BossColours.of("Mimic"));
		assertEquals(-1, BossColours.of("Goblin"));
		assertEquals(-1, BossColours.of((String) null));
		assertEquals(BossColours.of("Tombs of Amascut"), BossColours.of(RaidType.TOMBS_OF_AMASCUT));
		assertEquals(-1, BossColours.of((RaidType) null));
	}

	@Test
	public void everyHiscoresBossHasAColourAndNoneIsAColourTheOverlayGivesMeaningTo()
	{
		for (HiscoreSkill skill : HiscoreSkill.values())
		{
			if (skill.getType() != HiscoreSkillType.BOSS)
			{
				continue;
			}
			final int rgb = BossColours.of(skill.getName());
			assertTrue(skill.getName(), rgb >= 0);
			for (LedgerRows.Colour meaning : new LedgerRows.Colour[]{LedgerRows.Colour.NEUTRAL, LedgerRows.Colour.BETTER,
				LedgerRows.Colour.COST, LedgerRows.Colour.WARNING, LedgerRows.Colour.DEAD})
			{
				assertNotEquals(skill.getName() + " vs " + meaning, meaning.rgb, rgb);
			}
		}
	}
}
