package com.pvmlogs;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.gameval.NpcID;

/** T-236: MonsterStatsProvider's alias table as it was before it moved to data/npc-aliases.json, kept to pin the JSON. */
final class NpcAliasesOld
{
	static final Map<Integer, Integer> ALIASES = buildAliases();

	private NpcAliasesOld()
	{
	}

	private static Map<Integer, Integer> buildAliases()
	{
		final Map<Integer, Integer> aliases = new HashMap<>();

		// The Great Olm, listed only under the ids he wears while rising. The three parts are nothing alike - the head takes
		// 200s across stab, slash and crush where the melee claw takes 50s, and the mage claw's magic defence is 50 against
		// the melee claw's 200 - so the name fallback would be wrong about two targets in three.
		// T-227: Doom of Mokhaiotl shielded and burrowed are her (14707's nine versions, Deep Delve and Delve 1 to 8, differ
		// only in hitpoints): the data has neither id, so nothing was expected in those forms and the demonbane was lost
		// (Eric's log of 2026-12-03: MAX EXCEEDED 52 > 40 with the Scorching bow, 52 its max against 14707).
		aliases.put(NpcID.DOM_BOSS_SHIELDED, NpcID.DOM_BOSS);
		aliases.put(NpcID.DOM_BOSS_BURROWED, NpcID.DOM_BOSS);
		// T-290: the Moons' enraged forms, read as the Moons themselves.
		aliases.put(NpcID.PMOON_BLOOD_BOSS_INVIS, NpcID.PMOON_BOSS_BLOOD_MOON_VIS);
		aliases.put(NpcID.PMOON_BLUE_BOSS_INVIS, NpcID.PMOON_BOSS_BLUE_MOON_VIS);
		aliases.put(NpcID.PMOON_ECLIPSE_BOSS_INVIS, NpcID.PMOON_BOSS_ECLIPSE_MOON_VIS);
		// T-341: the Nightmares' totems: the data has only the first one's ids.
		aliases.put(NpcID.NIGHTMARE_TOTEM_2_READY, NpcID.NIGHTMARE_TOTEM_1_READY);
		aliases.put(NpcID.NIGHTMARE_TOTEM_3_READY, NpcID.NIGHTMARE_TOTEM_1_READY);
		aliases.put(NpcID.NIGHTMARE_TOTEM_4_READY, NpcID.NIGHTMARE_TOTEM_1_READY);
		aliases.put(NpcID.NIGHTMARE_TOTEM_2_CHARGED, NpcID.NIGHTMARE_TOTEM_1_CHARGED);
		aliases.put(NpcID.NIGHTMARE_TOTEM_3_CHARGED, NpcID.NIGHTMARE_TOTEM_1_CHARGED);
		aliases.put(NpcID.NIGHTMARE_TOTEM_4_CHARGED, NpcID.NIGHTMARE_TOTEM_1_CHARGED);
		aliases.put(NpcID.OLM_HAND_RIGHT, NpcID.OLM_HAND_RIGHT_SPAWNING);
		aliases.put(NpcID.OLM_HAND_RIGHT_DYING, NpcID.OLM_HAND_RIGHT_SPAWNING);
		aliases.put(NpcID.OLM_HAND_LEFT, NpcID.OLM_HAND_LEFT_SPAWNING);
		aliases.put(NpcID.OLM_HAND_LEFT_DYING, NpcID.OLM_HAND_LEFT_SPAWNING);
		aliases.put(NpcID.OLM_HEAD, NpcID.OLM_HEAD_SPAWNING);

		// The Chambers guardians. Only the left one is listed, as "Guardian (Chambers of Xeric)" - which is not what the
		// game calls it, so the name fallback cannot reach it either and the right guardian had no stats at all.
		aliases.put(NpcID.RAIDS_STONEGUARDIANS_RIGHT, NpcID.RAIDS_STONEGUARDIANS_LEFT);
		aliases.put(NpcID.RAIDS_STONEGUARDIANS_LEFT_DEAD, NpcID.RAIDS_STONEGUARDIANS_LEFT);
		aliases.put(NpcID.RAIDS_STONEGUARDIANS_RIGHT_DEAD, NpcID.RAIDS_STONEGUARDIANS_LEFT);

		// Verzik's first phase. The data's "Phase 1" is the form she sits in before the fight; the one she is fought in is
		// the next id along. Her phases are the widest disagreement in the whole dataset - defence 20, 200 and 150, and
		// sizes 5, 3 and 7 - so answering P1 with P2's figures is not a rounding error.
		aliases.put(NpcID.VERZIK_PHASE1, NpcID.VERZIK_INITIAL);
		aliases.put(NpcID.VERZIK_PHASE1_HARD, NpcID.VERZIK_INITIAL_HARD);
		aliases.put(NpcID.VERZIK_PHASE1_STORY, NpcID.VERZIK_INITIAL_STORY);

		// Xarpus is listed once per mode, under the id of his final phase. The first two phases - lying still, and feeding
		// on the exhumeds - are their own ids and are fought.
		aliases.put(NpcID.TOB_XARPUS_STATIC, NpcID.TOB_XARPUS_COMBAT);
		aliases.put(NpcID.TOB_XARPUS_FEEDING, NpcID.TOB_XARPUS_COMBAT);
		aliases.put(NpcID.TOB_XARPUS_STATIC_HARD, NpcID.TOB_XARPUS_COMBAT_HARD);
		aliases.put(NpcID.TOB_XARPUS_FEEDING_HARD, NpcID.TOB_XARPUS_COMBAT_HARD);
		aliases.put(NpcID.TOB_XARPUS_STATIC_STORY, NpcID.TOB_XARPUS_COMBAT_STORY);
		aliases.put(NpcID.TOB_XARPUS_FEEDING_STORY, NpcID.TOB_XARPUS_COMBAT_STORY);

		// Tekton, listed under the form he waits in and the one he walks back in when enraged. Enraged is a different
		// monster to hit: 280, 290 and 180 against the standard 155, 165 and 105.
		aliases.put(NpcID.RAIDS_TEKTON_WALKING_STANDARD, NpcID.RAIDS_TEKTON_WAITING);
		aliases.put(NpcID.RAIDS_TEKTON_FIGHTING_STANDARD, NpcID.RAIDS_TEKTON_WAITING);
		aliases.put(NpcID.RAIDS_TEKTON_FIGHTING_ENRAGED, NpcID.RAIDS_TEKTON_WALKING_ENRAGED);

		// A second-phase warden alternates between a mage and a ranged form; only the mage one is listed, and they are the
		// same monster.
		aliases.put(NpcID.TOA_WARDEN_ELIDINIS_PHASE2_RANGE, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE);
		aliases.put(NpcID.TOA_WARDEN_TUMEKEN_PHASE2_RANGE, NpcID.TOA_WARDEN_TUMEKEN_PHASE2_MAGE);

		// The Nylocas, listed under the form each walks in and never the one it settles into to fight - which is the form
		// most of them are killed in. Big and small differ in defence, twenty against one, and in SIZE, which is what says
		// whether a scythe hits twice or once.
		aliases.put(NpcID.TOB_NYLOCAS_FIGHTING_MELEE, NpcID.TOB_NYLOCAS_INCOMING_MELEE);
		aliases.put(NpcID.TOB_NYLOCAS_FIGHTING_RANGED, NpcID.TOB_NYLOCAS_INCOMING_RANGED);
		aliases.put(NpcID.TOB_NYLOCAS_FIGHTING_MAGIC, NpcID.TOB_NYLOCAS_INCOMING_MAGIC);
		aliases.put(NpcID.TOB_NYLOCAS_BIG_FIGHTING_MELEE, NpcID.TOB_NYLOCAS_BIG_INCOMING_MELEE);
		aliases.put(NpcID.TOB_NYLOCAS_BIG_FIGHTING_RANGED, NpcID.TOB_NYLOCAS_BIG_INCOMING_RANGED);
		aliases.put(NpcID.TOB_NYLOCAS_BIG_FIGHTING_MAGIC, NpcID.TOB_NYLOCAS_BIG_INCOMING_MAGIC);
		aliases.put(NpcID.TOB_NYLOCAS_FIGHTING_MELEE_STORY, NpcID.TOB_NYLOCAS_INCOMING_MELEE_STORY);
		aliases.put(NpcID.TOB_NYLOCAS_FIGHTING_RANGED_STORY, NpcID.TOB_NYLOCAS_INCOMING_RANGED_STORY);
		aliases.put(NpcID.TOB_NYLOCAS_FIGHTING_MAGIC_STORY, NpcID.TOB_NYLOCAS_INCOMING_MAGIC_STORY);
		aliases.put(NpcID.TOB_NYLOCAS_BIG_FIGHTING_MELEE_STORY, NpcID.TOB_NYLOCAS_BIG_INCOMING_MELEE_STORY);
		aliases.put(NpcID.TOB_NYLOCAS_BIG_FIGHTING_RANGED_STORY, NpcID.TOB_NYLOCAS_BIG_INCOMING_RANGED_STORY);
		aliases.put(NpcID.TOB_NYLOCAS_BIG_FIGHTING_MAGIC_STORY, NpcID.TOB_NYLOCAS_BIG_INCOMING_MAGIC_STORY);

		// The Maiden wears an id per health threshold, and outside normal mode none of them is listed. Entry mode is a
		// different monster - 80 defence against 200 - so the mode has to be kept even though the thresholds do not matter.
		aliases.put(NpcID.TOB_MAIDEN_70_HARD, NpcID.TOB_MAIDEN_100_HARD);
		aliases.put(NpcID.TOB_MAIDEN_50_HARD, NpcID.TOB_MAIDEN_100_HARD);
		aliases.put(NpcID.TOB_MAIDEN_30_HARD, NpcID.TOB_MAIDEN_100_HARD);
		aliases.put(NpcID.TOB_MAIDEN_70_STORY, NpcID.TOB_MAIDEN_100_STORY);
		aliases.put(NpcID.TOB_MAIDEN_50_STORY, NpcID.TOB_MAIDEN_100_STORY);
		aliases.put(NpcID.TOB_MAIDEN_30_STORY, NpcID.TOB_MAIDEN_100_STORY);

		// The Chambers rooms that hold several copies of one monster list only the FIRST copy. The shamans matter most: the
		// data calls the listed one "Lizardman shaman (Chambers of Xeric)", which is not what the game calls it, so the two
		// unlisted shamans fell through to the plain "Lizardman shaman" of the open world - 140 defence in place of 210.
		aliases.put(NpcID.RAIDS_LIZARDSHAMAN_B, NpcID.RAIDS_LIZARDSHAMAN_A);
		aliases.put(NpcID.RAIDS_LIZARDSHAMAN_BLOCKER, NpcID.RAIDS_LIZARDSHAMAN_A);

		// The large muttadile out of the water. The wiki's own page gives the large one as "7561,7563" and lists it under
		// the first, so the fought id is unlisted and the fallback could answer it with the small one's 138 defence - and
		// with size 3 in place of 5, which is a scythe hit.
		aliases.put(NpcID.RAIDS_DOGODILE, NpcID.RAIDS_DOGODILE_SUBMERGED);

		// The Nylocas boss is listed under the form it spawns in, never the three it fights in.
		aliases.put(NpcID.NYLOCAS_BOSS_MELEE, NpcID.NYLOCAS_BOSS_SPAWNING);
		aliases.put(NpcID.NYLOCAS_BOSS_RANGED, NpcID.NYLOCAS_BOSS_SPAWNING);
		aliases.put(NpcID.NYLOCAS_BOSS_MAGIC, NpcID.NYLOCAS_BOSS_SPAWNING);
		aliases.put(NpcID.NYLOCAS_BOSS_MELEE_HARD, NpcID.NYLOCAS_BOSS_SPAWNING_HARD);
		aliases.put(NpcID.NYLOCAS_BOSS_RANGED_HARD, NpcID.NYLOCAS_BOSS_SPAWNING_HARD);
		aliases.put(NpcID.NYLOCAS_BOSS_MAGIC_HARD, NpcID.NYLOCAS_BOSS_SPAWNING_HARD);
		aliases.put(NpcID.NYLOCAS_BOSS_MELEE_STORY, NpcID.NYLOCAS_BOSS_SPAWNING_STORY);
		aliases.put(NpcID.NYLOCAS_BOSS_RANGED_STORY, NpcID.NYLOCAS_BOSS_SPAWNING_STORY);
		aliases.put(NpcID.NYLOCAS_BOSS_MAGIC_STORY, NpcID.NYLOCAS_BOSS_SPAWNING_STORY);

		return Collections.unmodifiableMap(aliases);
	}
}
