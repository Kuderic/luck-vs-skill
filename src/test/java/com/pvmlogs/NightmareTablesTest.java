package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-341: The Nightmare's and Phosani's tables, from their first log (Eric's of 2026-12-28, build 0c98ab2, lines 316 to
 * 380). Each kill ends 9430 (weak), 9433 (dying), 378 (dead) on one index, and the loot comes on 378: RuneLite's
 * LootManager holds hers for ten ticks from the dying form. Neither id was hers, so the loot ended her fight, by its
 * index, and not her room.
 */
public class NightmareTablesTest
{
	private static final int INDEX = 58264;

	private static Fight fight(String name, int npcId, int index, int hp, long start)
	{
		final Fight f = new Fight(name, npcId, index, hp, start, null, 0);
		f.recordAttackMade(false);
		return f;
	}

	@Test
	public void herLootClosesHerRoomSoTheNextKillOpensItsOwn()
	{
		// Kill 1, [55659] to [56031]; kill 2 opened at [60445] on the same index and world.
		final Fight first = fight("The Nightmare", NpcID.NIGHTMARE_PHASE_01, INDEX, 2400, 1_000L);
		final Encounter room = new Encounter(first.encounterName(), null, 1_000L);
		room.add(first);
		room.noteAttack(1_000L);
		assertTrue(PvmPerformancePlugin.lootEndsFight(first, NpcID.NIGHTMARE_DEAD, INDEX));
		assertTrue(room.closesOnLootFrom(NpcID.NIGHTMARE_DEAD));
		first.end(true, 2_000L);
		room.end(2_000L);
		final Fight second = fight("The Nightmare", NpcID.NIGHTMARE_PHASE_01, INDEX, 2400, 3_000L);
		assertTrue(PvmPerformancePlugin.opensRoom(room, second));
	}

	@Test
	public void herDyingFormsAreHersAndTakeNoTime()
	{
		for (int id : new int[] {NpcID.NIGHTMARE_DYING, NpcID.NIGHTMARE_DEAD})
		{
			assertTrue(EncounterGroup.sameBoss(id, NpcID.NIGHTMARE_WEAK_PHASE_03));
			assertTrue(EncounterGroup.isUnattackable(id));
			assertEquals("The Nightmare", EncounterGroup.nightmareBossName(id));
		}
		assertTrue(EncounterGroup.sameBoss(NpcID.NIGHTMARE_CHALLENGE_DYING, NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_04));
		assertTrue(EncounterGroup.isUnattackable(NpcID.NIGHTMARE_CHALLENGE_DYING));
	}

	@Test
	public void aBlowAtAnAddLeavesHerFightOpen()
	{
		final int[] hers = {NpcID.NIGHTMARE_SLEEPWALKER_1, NpcID.NIGHTMARE_SLEEPWALKER_2, NpcID.NIGHTMARE_SLEEPWALKER_3,
			NpcID.NIGHTMARE_SLEEPWALKER_4, NpcID.NIGHTMARE_SLEEPWALKER_5, NpcID.NIGHTMARE_SLEEPWALKER_6,
			NpcID.NIGHTMARE_PARASITE, NpcID.NIGHTMARE_PARASITE_WEAK, NpcID.NIGHTMARE_HUSK_MAGIC,
			NpcID.NIGHTMARE_HUSK_RANGED};
		for (int id : hers)
		{
			addOf(id, NpcID.NIGHTMARE_PHASE_02);
		}
		// Phosani's were listed, but a parasite's 55 hitpoints are over the 40 swatted in passing: hitting one ended her fight.
		for (int id : new int[] {NpcID.NIGHTMARE_CHALLENGE_HUSK_MAGIC, NpcID.NIGHTMARE_CHALLENGE_HUSK_RANGED,
			NpcID.NIGHTMARE_CHALLENGE_PARASITE, NpcID.NIGHTMARE_CHALLENGE_PARASITE_WEAK,
			NpcID.NIGHTMARE_CHALLENGE_SLEEPWALKER})
		{
			addOf(id, NpcID.NIGHTMARE_CHALLENGE_PHASE_02);
		}
		// A totem is scored, so it isn't swatted: a fight of its own, once one can open (T-341's item 1).
		assertFalse(EncounterGroup.addKeepsBossFight(NpcID.NIGHTMARE_TOTEM_1_READY, NpcID.NIGHTMARE_CHALLENGE_PHASE_02));
	}

	private static void addOf(int add, int boss)
	{
		final String at = "npc " + add;
		assertNotNull(at, EncounterGroup.of(add));
		assertTrue(at, EncounterGroup.addKeepsBossFight(add, boss));
		assertTrue(at, EncounterGroup.isBossesAdd(add));
		assertFalse(at, EncounterGroup.isBossForm(add));
		assertFalse(at, EncounterGroup.lootIsTheKill(add));
	}
}
