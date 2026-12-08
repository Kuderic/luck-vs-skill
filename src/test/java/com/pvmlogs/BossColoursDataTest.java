package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** T-236: BossColours' table moved to data/boss-colours.json; every name's colour is the old table's ({@link BossColoursOld}). */
public class BossColoursDataTest
{
	@Test
	public void everyNameHasItsOldColour()
	{
		GameData.array("boss-colours.json", "colours").forEach(e -> GameData.array(e.getAsJsonObject(), "names")
			.forEach(n -> assertEquals(n.getAsString(), BossColoursOld.of(n.getAsString()), BossColours.of(n.getAsString()))));
		for (String name : BossColoursOld.COLOURS.keySet())
		{
			assertEquals(name, BossColoursOld.of(name), BossColours.of(name));
		}
		for (String name : new String[]{"Vet'ion", "Phosani’s Nightmare", "Goblin", "Zulrah ", null, "TzKal-Zuk"})
		{
			assertEquals(String.valueOf(name), BossColoursOld.of(name), BossColours.of(name));
		}
		for (RaidType raid : RaidType.values())
		{
			assertEquals(raid.name(), BossColoursOld.of(raid), BossColours.of(raid));
		}
	}
}
