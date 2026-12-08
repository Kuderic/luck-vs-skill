package com.pvmlogs;

import com.google.gson.JsonElement;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * What a thrall is: its NPC ids and how hard each can hit. Every thrall attacks
 * on a four tick cycle, ignores accuracy and rolls 0 to its tier's max, and its
 * hitsplats carry the same type as the summoner's own, so isMine() cannot tell
 * them apart - see issue #1.
 *
 * <p>The imp ids are a cosmetic override from the Impish whistle (Leagues reward
 * shop, June 2026) and the Deadman ones another; both keep the thrall's stats.
 */
final class Thralls
{
	// T-236: the tables are data/thralls.json.
	private static final String FILE = "thralls.json";
	private static final Map<Integer, Integer> MAX_HIT_BY_ID;
	static
	{
		final Map<Integer, Integer> m = new HashMap<>();
		for (JsonElement e : GameData.array(FILE, "maxHits"))
		{
			for (int id : GameData.ids(e.getAsJsonObject(), "npcs"))
			{
				m.put(id, GameData.num(e.getAsJsonObject(), "maxHit", 0));
			}
		}
		MAX_HIT_BY_ID = Collections.unmodifiableMap(m);
	}

	// The projectiles a thrall fires, for when one arrives without naming its source.
	static final Set<Integer> PROJECTILES = GameData.idSet(FILE, "projectiles");

	private Thralls()
	{
	}

	// The thralls that attack with a projectile: ghosts (magic) and skeletons (ranged), in every skin. Zombies hit in
	// melee and fire nothing.
	private static final Set<Integer> FIRES_PROJECTILE = GameData.idSet(FILE, "firesProjectile");

	/** Whether every attack this thrall makes is a projectile, so a splat with none is not its own. */
	static boolean firesProjectile(int npcId)
	{
		return FIRES_PROJECTILE.contains(npcId);
	}

	static boolean isThrall(int npcId)
	{
		return MAX_HIT_BY_ID.containsKey(npcId);
	}

	/** The most one of its hitsplats can carry, or -1 if this is not a thrall. */
	static int maxHit(int npcId)
	{
		return MAX_HIT_BY_ID.getOrDefault(npcId, -1);
	}
}
