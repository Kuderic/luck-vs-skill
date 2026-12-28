package com.pvmlogs;

import net.runelite.api.gameval.NpcID;

/**
 * T-172: the Wardens' phase 2 by npc id, never by her name, which warden is damaged varying by run. The poise: the player's
 * hits on the warden while her core is in (npc 11753, 11754, 11756, 11757; splat types 53 and 55), not her hitpoints. The
 * core: his hits on the core (npc 11771, 11770), scored at their own value (melee its max, ranged and magic rolled). The
 * core's damage passed on to her, five times over (OSRS Wiki, Core), is her hitpoints and isn't scored again, being the
 * core's hits once more.
 */
final class WardensPhase2
{
	/** Which part an npc's figures belong to: the poise, the core, or none of phase 2's. */
	enum Kind
	{
		POISE,
		CORE
	}

	// T-256: raid-scaling.json's wardensPhase2.
	private static final java.util.Set<Integer> POISE = GameData.idSet(GameData.array(
		GameData.object(GameData.file("raid-scaling.json"), "wardensPhase2"), "POISE"));
	private static final java.util.Set<Integer> CORE = GameData.idSet(GameData.array(
		GameData.object(GameData.file("raid-scaling.json"), "wardensPhase2"), "CORE"));

	/**
	 * The part an npc's figures go to: the warden with her core in is the poise; the core itself, and the warden while
	 * it's out (whom the attacks on the core are scored against), the core. Null for anything else.
	 */
	static Kind kindOf(int npcId)
	{
		return POISE.contains(npcId) ? Kind.POISE : CORE.contains(npcId) ? Kind.CORE : null;
	}

	/** T-303: whether an npc is one of her poise forms (the core in). */
	static boolean poise(int npcId)
	{
		return POISE.contains(npcId);
	}

	/** Whether an npc is the core itself (the one the player hits, named "Core" once its tags are stripped). */
	static boolean isCore(int npcId)
	{
		return npcId == NpcID.TOA_WARDEN_ELIDINIS_CORE || npcId == NpcID.TOA_WARDEN_TUMEKEN_CORE;
	}
}
