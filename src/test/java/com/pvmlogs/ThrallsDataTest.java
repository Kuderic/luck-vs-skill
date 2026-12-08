package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;
import org.junit.Test;

/** T-236: Thralls' tables moved to data/thralls.json; every npc and graphic answers as the old table ({@link ThrallsOld}). */
public class ThrallsDataTest
{
	@Test
	public void everyIdAnswersAsTheOldTable()
	{
		for (int id : GameIds.all(NpcID.class))
		{
			assertEquals("npc " + id, ThrallsOld.isThrall(id), Thralls.isThrall(id));
			assertEquals("npc " + id, ThrallsOld.maxHit(id), Thralls.maxHit(id));
			assertEquals("npc " + id, ThrallsOld.firesProjectile(id), Thralls.firesProjectile(id));
		}
		for (int id : GameIds.all(SpotanimID.class))
		{
			assertEquals("graphic " + id, ThrallsOld.PROJECTILES.contains(id), Thralls.PROJECTILES.contains(id));
		}
	}
}
