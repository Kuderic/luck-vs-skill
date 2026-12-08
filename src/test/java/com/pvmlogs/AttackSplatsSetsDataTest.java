package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** T-236: AttackSplats's sets moved to data/weapons.json; each is the old set ({@link AttackSplatsSetsOld}). */
public class AttackSplatsSetsDataTest
{
	@Test
	public void eachSetIsTheOldOne()
	{
		assertEquals("scythes", AttackSplatsSetsOld.SCYTHES, GameData.idSet("weapons.json", "scythes"));
		assertEquals("macuahuitls", AttackSplatsSetsOld.MACUAHUITLS, GameData.idSet("weapons.json", "macuahuitls"));
		assertEquals("twoHitsOnOneTick", AttackSplatsSetsOld.TWO_ON_ONE_TICK, GameData.idSet("weapons.json", "twoHitsOnOneTick"));
	}
}
