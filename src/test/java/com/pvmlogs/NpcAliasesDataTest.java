package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/** T-236: MonsterStatsProvider's aliases moved to data/npc-aliases.json; every npc's alias is the old table's. */
public class NpcAliasesDataTest
{
	@Test
	public void everyNpcHasItsOldAlias()
	{
		for (int id : GameIds.all(NpcID.class))
		{
			final Integer old = NpcAliasesOld.ALIASES.get(id);
			assertEquals("npc " + id, old == null ? -1 : old, MonsterStatsProvider.aliasFor(id));
		}
	}
}
