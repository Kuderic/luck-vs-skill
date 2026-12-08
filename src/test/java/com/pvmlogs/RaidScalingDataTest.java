package com.pvmlogs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

/** T-236: RaidScaling's tables moved to data/raid-scaling.json; each is the old table ({@link RaidScalingOld}). */
public class RaidScalingDataTest
{
	private static final String FILE = "raid-scaling.json";

	@Test
	public void theTablesAreTheOldOnes()
	{
		assertEquals(RaidScalingOld.TOMBS_PATH_SCALED, GameData.idSet(FILE, "tombsPathScaled"));
		assertEquals(RaidScalingOld.TOMBS_RAID_SCALED, GameData.idSet(FILE, "tombsRaidScaled"));
		assertEquals(RaidScalingOld.TOMBS_CORE_EJECTED, GameData.idSet(FILE, "tombsCoreEjected"));
		assertEquals(RaidScalingOld.TOMBS_DEFENCE_ROLL, GameData.idSet(FILE, "tombsDefenceRoll"));
		assertArrayEquals(RaidScalingOld.PARTY_SLOTS, GameData.ids(GameData.array(FILE, "tombsPartySlotVarbits")));
		final Set<String> magic = new HashSet<>();
		GameData.array(FILE, "chambersMagicScaled").forEach(e -> magic.add(e.getAsString()));
		assertEquals(RaidScalingOld.MAGIC_SCALED, magic);
		for (int id : RaidScalingOld.TOMBS_DEFENCE_ROLL)
		{
			assertEquals(true, RaidScaling.tombsScalesDefence(id));
		}
	}
}
