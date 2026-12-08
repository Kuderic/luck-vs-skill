package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import org.junit.Test;

/** T-236: the game data loader: every bundled file reads, and a missing or bad one reads as empty rather than throwing. */
public class GameDataTest
{
	private static final String[] FILES = {"animations.json", "boosts.json", "boss-colours.json", "boss-icons.json",
		"casts.json", "darts.json", "encounter-groups.json", "food.json", "gear-sets.json", "npc-aliases.json",
		"prayers.json", "raid-scaling.json", "slayer-tasks.json", "specials.json", "spells.json", "thralls.json",
		"weapon-categories.json", "weapons.json"};

	@Test
	public void everyBundledFileReads()
	{
		for (String name : FILES)
		{
			final JsonObject o = GameData.file(name);
			assertTrue(name, o.size() > 1);
			assertTrue(name, o.has("about") || o.has("license"));
		}
	}

	@Test
	public void aMissingOrBadFileIsEmptyNotAnError()
	{
		assertEquals(0, GameData.file("no-such-table.json").size());
		assertEquals(0, GameData.file("broken-for-test.json").size());
		assertEquals(0, GameData.ids(GameData.file("no-such-table.json"), "anything").length);
		assertEquals(0, GameData.idSet("broken-for-test.json", "oops").size());
		assertEquals(-1, GameData.id(new JsonObject(), "npc"));
		// Read twice, logged once: the empty object is kept.
		assertTrue(GameData.file("broken-for-test.json") == GameData.file("broken-for-test.json"));
	}

	@Test
	public void idsReadBothForms()
	{
		final JsonObject o = new com.google.gson.JsonParser().parse(
			"{\"a\": [{\"id\": 8615, \"name\": \"HYDRA\"}, 12], \"b\": {\"id\": 3, \"name\": \"X\"}}").getAsJsonObject();
		assertEquals(8615, GameData.ids(o, "a")[0]);
		assertEquals(12, GameData.ids(o, "a")[1]);
		assertEquals(3, GameData.id(o, "b"));
	}
}
