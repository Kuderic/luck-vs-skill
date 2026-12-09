package com.pvmlogs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Skill;

/**
 * Every item that boosts a combat stat the player attacks with - Attack,
 * Strength, Ranged or Magic - with the boost it gives (T-015). The ideal boost
 * is the strongest of these on hand, so the player no longer picks a potion in
 * the settings.
 *
 * <p>Boosts are {@code floor(base * percent / 100) + flat}, from the base
 * (unboosted) level. The figures are RuneLite's item-stats table
 * (runelite-client {@code plugins/itemstats/ItemStatChanges}, BSD-2,
 * Copyright (c) 2016-2018 RuneLite contributors) checked against the OSRS
 * Wiki's temporary skill boost tables (2026-10-26). Left out on purpose: beers,
 * kebabs and other foods with a level or two and a drawback, spicy stew (random),
 * and the smouldering heart (the wiki gives no formula).
 */
final class BoostTable
{
	/** One item's boosts. A stat it leaves alone has percent and flat of zero. */
	static final class Boost
	{
		private final int[] percent = new int[4];
		private final int[] flat = new int[4];
		// Divine potions hold the boost for five minutes, so between two equal boosts the divine one is the better to have.
		final boolean divine;
		// The hearts share one cooldown (IMBUED_HEART_TIMER) and count only when it is off.
		final boolean heart;
		// The moonlight potion's boost depends on the Herblore level.
		final boolean moonlight;

		private Boost(boolean divine, boolean heart, boolean moonlight)
		{
			this.divine = divine;
			this.heart = heart;
			this.moonlight = moonlight;
		}

		private Boost set(Skill skill, int pct, int add)
		{
			percent[slot(skill)] = pct;
			flat[slot(skill)] = add;
			return this;
		}

		/** The boost to this stat from its base level, or 0 if the item does nothing for it. */
		int boost(Skill skill, int base, int herblore)
		{
			final int i = slot(skill);
			if (i < 0)
			{
				return 0;
			}
			if (moonlight && (skill == Skill.ATTACK || skill == Skill.STRENGTH))
			{
				// Wiki: 5 + 15% from Herblore 45 (Attack) or 55 (Strength), else 3 + 10%.
				final boolean strong = herblore >= (skill == Skill.ATTACK ? 45 : 55);
				return strong ? base * 15 / 100 + 5 : base * 10 / 100 + 3;
			}
			return percent[i] == 0 && flat[i] == 0 ? 0 : base * percent[i] / 100 + flat[i];
		}
	}

	private static int slot(Skill skill)
	{
		switch (skill)
		{
			case ATTACK:
				return 0;
			case STRENGTH:
				return 1;
			case RANGED:
				return 2;
			case MAGIC:
				return 3;
			default:
				return -1;
		}
	}

	// T-236: the table is data/boosts.json; its sources and reasons are kept with the old table in the tests.
	private static final Map<Integer, Boost> TABLE;

	static
	{
		final Map<Integer, Boost> t = new HashMap<>();
		for (JsonElement e : GameData.array("boosts.json", "boosts"))
		{
			final JsonObject row = e.getAsJsonObject();
			final Boost boost = new Boost(flag(row, "divine"), flag(row, "heart"),
				flag(row, "moonlight"));
			for (Map.Entry<String, JsonElement> stat : GameData.object(row, "boost").entrySet())
			{
				boost.set(Skill.valueOf(stat.getKey()), stat.getValue().getAsJsonArray().get(0).getAsInt(),
					stat.getValue().getAsJsonArray().get(1).getAsInt());
			}
			for (int id : GameData.ids(row, "items"))
			{
				t.put(id, boost);
			}
		}
		TABLE = Collections.unmodifiableMap(t);
	}

	private BoostTable()
	{
	}

	/** The item's boosts, or null if it boosts no combat stat. */
	static Boost get(int itemId)
	{
		return TABLE.get(itemId);
	}

	/** How many items the table knows, for the tests. */
	static int size()
	{
		return TABLE.size();
	}

	// T-244: GameData.flag as it was; only this copy reads a flag now.
	private static boolean flag(com.google.gson.JsonObject o, String key)
	{
		com.google.gson.JsonElement e = o.get(key);
		return e != null && !e.isJsonNull() && e.getAsBoolean();
	}
}
