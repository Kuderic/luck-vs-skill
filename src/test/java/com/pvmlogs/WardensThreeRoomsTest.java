package com.pvmlogs;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.gameval.NpcID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-270: the Wardens are three rooms, one after the other (Eric, 2026-12-13 22:17: "wardens should be split up into
 * obelisk, then warden p2, then warden p3, tracked as 3 separate fights"). Each room is its own card, luck, Damage rows
 * and party figures, as Zebak's or Ba-Ba's are. The fights below are Eric's raid of that night on slim {@code b803ed7}
 * (its log's {@code fight START}/{@code END} lines): the Obelisk [64876 to 65004], Elidinis' Warden [65004 to 65299],
 * Tumeken's Warden [65302 to 65947]. Before, all three were {@code group=Wardens room=Wardens}, one room summed.
 */
public class WardensThreeRoomsTest
{
	private final List<Encounter> rooms = new ArrayList<>();
	private Encounter room;

	@Test
	public void theThreeRoomsOpenAndCloseInOrder()
	{
		final Fight obelisk = fight("Obelisk", NpcID.TOA_WARDENS_P1_OBELISK_NPC, 35522, 630, 64876, 27, 627, 553.9);
		// [65004]: the player turns to Elidinis' Warden. Another room: the Obelisk's fight ends as a switch, not within its
		// room, and nothing it counted is carried over (it lies dead in its phase 2 form).
		assertFalse(PvmPerformancePlugin.switchesWithinRoom(room, obelisk, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE));
		assertFalse(PvmPerformancePlugin.keepsCountsOnSwitch(room, obelisk, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE));
		final Fight p2 = fight("Elidinis' Warden", NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE, 35521, 340, 65004, 74, 2250,
			2281.0);
		// [65299]: phase 3 loads, and the other Warden, in her phase 3 inactive form all phase 2, despawns: the fight on
		// this one ends as a kill, "another part of the same boss died", as it did in one room.
		assertTrue(EncounterGroup.otherFallEndsFight(NpcID.TOA_WARDEN_TUMEKEN_PHASE3_INACTIVE, p2.getTargetId()));
		final Fight p3 = fight("Tumeken's Warden", NpcID.TOA_WARDEN_TUMEKEN_PHASE3, 44241, 2130, 65302, 138, 2556,
			2617.4);

		assertEquals(3, rooms.size());
		assertEquals("Wardens: Obelisk", rooms.get(0).getName());
		assertEquals("Wardens: phase 2", rooms.get(1).getName());
		assertEquals("Wardens: phase 3", rooms.get(2).getName());
		// Each room is its fight's, and nothing of the others.
		final Fight[] fights = {obelisk, p2, p3};
		for (int i = 0; i < 3; i++)
		{
			final Encounter r = rooms.get(i);
			assertEquals(r.getName(), 1, r.getFights().size());
			assertSame(fights[i], r.getFights().get(0));
			assertEquals(r.getName(), fights[i].getDamageDealt(), r.getDamageDealt());
			assertEquals(r.getName(), fights[i].getAttempts(), r.getAttempts());
			assertEquals(r.getName(), fights[i].getSumExpectedAverageHit(), r.sumExpectedAverageHit(), 1e-9);
		}
		assertEquals(627, rooms.get(0).getDamageDealt());
		assertEquals(2250, rooms.get(1).getDamageDealt());
		assertEquals(2556, rooms.get(2).getDamageDealt());
		assertTrue(rooms.get(0).isEnded());
		assertTrue(rooms.get(1).isEnded());
	}

	/** What one room did across the phases, kept within each phase. */
	@Test
	public void eachPhaseKeepsWhatItDidInOneRoom()
	{
		// The Obelisk dies into its phase 2 form, still the fight's target until the player turns: the same room.
		assertTrue(EncounterGroup.sameGroup(NpcID.TOA_WARDENS_P1_OBELISK_NPC, NpcID.TOA_WARDENS_P2_OBELISK_NPC));
		// The phase 1 Wardens can't be attacked, and open no fight.
		assertTrue(EncounterGroup.isUnattackable(NpcID.TOA_WARDEN_ELIDINIS_PHASE1_INACTIVE));
		assertTrue(EncounterGroup.isUnattackable(NpcID.TOA_WARDEN_TUMEKEN_PHASE1_INACTIVE));
		// Phase 2: the core and its Warden one fight (T-153, T-219); either Warden's forms one boss.
		for (int core : new int[]{NpcID.TOA_WARDEN_ELIDINIS_CORE, NpcID.TOA_WARDEN_TUMEKEN_CORE})
		{
			assertTrue(EncounterGroup.sameGroup(core, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED));
			assertTrue(EncounterGroup.sameGroup(core, NpcID.TOA_WARDEN_TUMEKEN_PHASE2_EXPOSED));
		}
		assertTrue(EncounterGroup.sameBoss(NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_RANGE));
		assertTrue(EncounterGroup.sameBoss(NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED));
		// Phase 3: the Warden and her charging form one boss; the energy siphons swatted in passing, unscored.
		assertTrue(EncounterGroup.sameBoss(NpcID.TOA_WARDEN_TUMEKEN_PHASE3, NpcID.TOA_WARDEN_TUMEKEN_PHASE3_CHARGING));
		for (int orb : new int[]{NpcID.WARDENS_P3_ORB_BLUE, NpcID.WARDENS_P3_ORB_RED})
		{
			assertTrue(EncounterGroup.addKeepsBossFight(orb, NpcID.TOA_WARDEN_TUMEKEN_PHASE3));
			assertTrue(EncounterGroup.isUnscored(orb));
		}
		// The phases don't reach into each other: the inactive Warden in phase 3 isn't the boss being fought, and a phase 2
		// Warden falling ends no fight on the phase 3 one.
		assertFalse(EncounterGroup.otherFallEndsFight(NpcID.TOA_WARDEN_ELIDINIS_PHASE3_INACTIVE,
			NpcID.TOA_WARDEN_TUMEKEN_PHASE3));
		assertFalse(EncounterGroup.otherFallEndsFight(NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED,
			NpcID.TOA_WARDEN_TUMEKEN_PHASE3));
		assertFalse(EncounterGroup.sameGroup(NpcID.TOA_WARDENS_P1_OBELISK_NPC, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE));
		// Every one of the old group's ids is in one of the three, and no other id joined them.
		int ids = 0;
		for (int id = 11746; id <= 11773; id++)
		{
			final String group = EncounterGroup.of(id);
			if (group != null && group.startsWith("Wardens"))
			{
				ids++;
			}
		}
		assertEquals(23, ids);
	}

	/** The boss icon of each room is the Tombs'. */
	@Test
	public void eachRoomShowsTheTombsIcon()
	{
		for (String name : new String[]{"Wardens: Obelisk", "Wardens: phase 2", "Wardens: phase 3"})
		{
			assertEquals(name, SidePanelBossIcons.otherNames().get(SidePanelBossIcons.key("Wardens")),
				SidePanelBossIcons.otherNames().get(SidePanelBossIcons.key(name)));
		}
	}

	/** A fight opened at {@code tick}, filed as the plugin files it ({@link PvmPerformancePlugin#opensRoom}), then played. */
	private Fight fight(String name, int npcId, int index, int hp, long tick, int attacks, int damage, double expected)
	{
		final long now = tick * 600L;
		final Fight fight = new Fight(name, npcId, index, hp, now, RaidType.TOMBS_OF_AMASCUT, 1);
		if (PvmPerformancePlugin.opensRoom(room, fight))
		{
			if (room != null)
			{
				room.end(now);
			}
			room = new Encounter(fight.encounterName(), RaidType.TOMBS_OF_AMASCUT, now);
			rooms.add(room);
		}
		else
		{
			assertNotSame(null, room);
		}
		room.add(fight);
		for (int i = 0; i < attacks; i++)
		{
			fight.recordAttackMade();
			fight.recordExpected(40, 0.8, expected / attacks);
		}
		fight.recordDamageDealt(damage, now, true);
		return fight;
	}
}
