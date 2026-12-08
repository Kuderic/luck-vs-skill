package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import net.runelite.api.gameval.SpotanimID;
import org.junit.Test;

/** T-236: BlowpipeDart's darts moved to data/darts.json; every dart and graphic reads as the old enum. */
public class BlowpipeDartDataTest
{
	@Test
	public void everyDartReadsAsTheOldTable()
	{
		assertEquals(BlowpipeDartOld.values().length, BlowpipeDart.values().length);
		for (BlowpipeDartOld old : BlowpipeDartOld.values())
		{
			final BlowpipeDart now = BlowpipeDart.valueOf(old.name());
			assertEquals(old.name(), old.displayName, now.getDisplayName());
			assertEquals(old.name(), old.itemId, now.getItemId());
			assertEquals(old.name(), old.toString(), now.toString());
		}
		for (int id : GameIds.all(SpotanimID.class))
		{
			final BlowpipeDartOld old = BlowpipeDartOld.fromProjectile(id);
			final BlowpipeDart now = BlowpipeDart.fromProjectile(id);
			assertEquals("graphic " + id, old == null ? null : old.name(), now == null ? null : now.name());
		}
		assertEquals(null, BlowpipeDart.fromProjectile(-1));
	}
}
