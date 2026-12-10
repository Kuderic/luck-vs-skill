package com.pvmlogs;

import com.google.gson.JsonElement;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * What a thrall is: its NPC ids and the projectiles it fires. Its hitsplats carry the same type as the summoner's
 * own, so isMine() cannot tell them apart (issue #1), and since T-255 nothing here does: a thrall's damage counts as
 * the player's. What is left keeps a thrall from being taken for an add or its projectile for the player's shot.
 * (master keeps the max hits and the check they fed.)
 *
 * <p>The imp ids are a cosmetic override from the Impish whistle (Leagues reward
 * shop, June 2026) and the Deadman ones another; both keep the thrall's stats.
 */
final class Thralls
{
	// T-236: the tables are data/thralls.json.
	private static final String FILE = "thralls.json";
	private static final Map<Integer, Integer> MAX_HITS = new HashMap<>();
	static
	{
		for (JsonElement e : GameData.array(FILE, "maxHits"))
		{
			for (int id : GameData.ids(e.getAsJsonObject(), "npcs"))
			{
				MAX_HITS.put(id, GameData.num(e.getAsJsonObject(), "maxHit", 0));
			}
		}
	}

	// The projectiles a thrall fires, for when one arrives without naming its source.
	static final Set<Integer> PROJECTILES = GameData.idSet(FILE, "projectiles");

	// T-258: the thralls that attack with a projectile: ghosts (magic) and skeletons (ranged), in every skin. Zombies
	// hit in melee and fire nothing.
	static final Set<Integer> FIRE = GameData.idSet(FILE, "firesProjectile");

	private Thralls()
	{
	}

	static boolean isThrall(int npcId)
	{
		return maxHit(npcId) > 0;
	}

	/** T-258: the most this thrall's tier can hit (1, 2 or 3; it rolls 0 to that and never misses), or 0 for no thrall. */
	static int maxHit(int npcId)
	{
		return MAX_HITS.getOrDefault(npcId, 0);
	}
}
