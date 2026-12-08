package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** T-236: Spell's rows moved to data/spells.json; every spell reads as the old enum ({@link SpellOld}). */
public class SpellDataTest
{
	@Test
	public void everySpellReadsAsTheOldTable()
	{
		assertEquals(SpellOld.values().length, Spell.values().length);
		for (SpellOld old : SpellOld.values())
		{
			final Spell now = Spell.valueOf(old.name());
			assertEquals(old.name(), old.varbitValue, now.getVarbitValue());
			assertEquals(old.name(), old.displayName, now.getDisplayName());
			assertEquals(old.name(), old.baseMaxHit, now.getBaseMaxHit());
			assertEquals(old.name(), old.spellbook, now.getSpellbook());
			assertEquals(old.name(), now, Spell.forDisplayName(old.displayName));
			if (old.varbitValue >= 0)
			{
				assertEquals(old.name(), now, Spell.forVarbit(old.varbitValue));
			}
		}
	}
}
