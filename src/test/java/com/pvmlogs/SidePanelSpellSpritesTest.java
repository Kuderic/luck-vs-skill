package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.SpriteID;
import org.junit.Test;

/**
 * T-256: the spell sprites moved from {@code SidePanelIcons}' switch to {@code words.properties}. Each spell the switch
 * named reads RuneLite's {@code SpriteID.SPELL_<name>}, as the switch returned; every other spell, and none, reads -1.
 */
public class SidePanelSpellSpritesTest
{
	/** The 48 spells the switch had a case for. */
	private static final List<String> NAMED = Arrays.asList(
		"ICE_BARRAGE",
		"BLOOD_BARRAGE",
		"SHADOW_BARRAGE",
		"SMOKE_BARRAGE",
		"ICE_BLITZ",
		"BLOOD_BLITZ",
		"SHADOW_BLITZ",
		"SMOKE_BLITZ",
		"ICE_BURST",
		"BLOOD_BURST",
		"SHADOW_BURST",
		"SMOKE_BURST",
		"ICE_RUSH",
		"BLOOD_RUSH",
		"SHADOW_RUSH",
		"SMOKE_RUSH",
		"FIRE_SURGE",
		"EARTH_SURGE",
		"WATER_SURGE",
		"WIND_SURGE",
		"FIRE_WAVE",
		"EARTH_WAVE",
		"WATER_WAVE",
		"WIND_WAVE",
		"FIRE_BLAST",
		"EARTH_BLAST",
		"WATER_BLAST",
		"WIND_BLAST",
		"FIRE_BOLT",
		"EARTH_BOLT",
		"WATER_BOLT",
		"WIND_BOLT",
		"FIRE_STRIKE",
		"EARTH_STRIKE",
		"WATER_STRIKE",
		"WIND_STRIKE",
		"FLAMES_OF_ZAMORAK",
		"CLAWS_OF_GUTHIX",
		"SARADOMIN_STRIKE",
		"CRUMBLE_UNDEAD",
		"IBAN_BLAST",
		"MAGIC_DART",
		"INFERIOR_DEMONBANE",
		"SUPERIOR_DEMONBANE",
		"DARK_DEMONBANE",
		"GHOSTLY_GRASP",
		"SKELETAL_GRASP",
		"UNDEAD_GRASP");

	@Test
	public void eachSpellReadsTheSpriteTheSwitchGave() throws ReflectiveOperationException
	{
		for (Spell spell : Spell.values())
		{
			final int expected = NAMED.contains(spell.name())
				? SpriteID.class.getField("SPELL_" + spell.name()).getInt(null) : -1;
			assertEquals(spell.name(), expected, SidePanelIcons.spellSprite(spell));
		}
		assertEquals(-1, SidePanelIcons.spellSprite(null));
		for (String name : NAMED)
		{
			Spell.valueOf(name);
		}
	}
}
