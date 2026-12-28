package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * T-327: a party member on the same boss somewhere else is not in your fight. Eric, 2026-12-28, on his own Doom of
 * Mokhaiotl kills with a partner on theirs: the partner's row and damage on his table, "party" on his card.
 *
 * <p>The cause was in {@link PartySeen}: a sharing member's update for a room of the same name counted as proof they
 * were in it, and a room's name is its boss's. Now a member has a row only when their player was seen at the fight.
 *
 * <p>Run here: the real panel reading a real board through a plugin whose own {@link PartySeen} says who was seen.
 * The scan that fills it ({@code scanPartyInFight}) needs a client and isn't run; nor is a second client.
 */
public class PartyElsewhereTest
{
	private static final long BRINDLE = 11;
	private static final long MOSS = 12;

	/** A plugin with one room on show; who was seen at it is its own {@code partySeen}, as in the client. */
	private static final class Stub extends PvmPerformancePlugin
	{
		final Encounter room;
		final PartyBoard board = new PartyBoard();

		Stub(Encounter room)
		{
			this.room = room;
			health = new TargetHealth();
			// Your name isn't known here, so a row of your own is "you" (T-331).
			client = PartyMeterExamples.proxy(net.runelite.api.Client.class, "getLocalPlayer", () -> null);
		}

		@Override
		Fight getDisplayFight()
		{
			return room.getFights().get(room.getFights().size() - 1);
		}

		@Override
		Encounter getDisplayEncounter()
		{
			return room;
		}

		@Override
		PartyBoard getPartyBoard()
		{
			return board;
		}

		@Override
		int tick()
		{
			return 100;
		}
	}

	private static Encounter room(String boss, int npcId, long start)
	{
		final Fight fight = new Fight(boss, npcId, 1, 525, start, null, 0);
		for (int i = 0; i < 3; i++)
		{
			fight.recordAttackMade();
			fight.recordExpected(50, 0.5, 25, 200);
			fight.recordDamageDealt(20, 0L, true);
			fight.recordTickSpent(false);
		}
		final Encounter room = new Encounter(boss, null, start);
		room.add(fight);
		return room;
	}

	private static PvmPerformancePanel panel(Stub plugin)
	{
		return new PvmPerformancePanel(plugin, new PvmPerformanceConfig()
		{
		}, null);
	}

	private static List<String> rows(Stub plugin)
	{
		final List<String> names = new ArrayList<>();
		for (SidePanelParty.Member m : panel(plugin).readParty(plugin.getDisplayFight(), plugin.room).members)
		{
			names.add(m.name);
		}
		return names;
	}

	private static PanelSnapshot.PartyTab table(Stub plugin)
	{
		final PvmPerformancePanel panel = panel(plugin);
		panel.onTick();
		return panel.table;
	}

	/** No table, or (once T-326 shows it alone too) a table with your row and nobody else's. */
	private static void assertOnlyYours(PanelSnapshot.PartyTab t)
	{
		if (t != null)
		{
			assertEquals(1, t.rows.size());
			assertTrue(t.rows.get(0).name, t.rows.get(0).you);
		}
	}

	/** What a member's client sends for the room it is fighting. */
	private static LuckVsSkillUpdate sends(Encounter theirs)
	{
		return PartyShare.build(LuckVsSkillUpdate.LIVE, theirs, null, 0);
	}

	/**
	 * Two members, each on their own Doom of Mokhaiotl. Each client has the other's updates for "Doom of Mokhaiotl",
	 * sent since its own room began, and each has looked at its own instance and found nobody.
	 */
	@Test
	public void twoMembersOnABossOfOneNameApartHaveNoRowOfEachOthers()
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		final Encounter theirs = room("Doom of Mokhaiotl", 14707, now + 3_000);

		final Stub me = new Stub(mine);
		me.board.accept(BRINDLE, sends(theirs), "Brindle", now + 5_000);
		me.partySeen.looked(mine);

		final Stub them = new Stub(theirs);
		them.board.accept(MOSS, sends(mine), "Moss Pike", now + 5_000);
		them.partySeen.looked(theirs);

		for (Stub each : new Stub[]{me, them})
		{
			assertEquals(1, rows(each).size());
			assertEquals(SidePanelParty.YOU_NAME, rows(each).get(0));
			// Nothing of theirs on the table or in a total.
			assertOnlyYours(table(each));
			// The card: no member at the fight, so the fight isn't marked as the party's. An unmarked fight's card reads
			// "solo" (SidePanelPartyTitleTest).
			assertFalse(PvmPerformancePlugin.partyWith(false, each.partyInFight(each.room)));
			assertFalse(each.getDisplayFight().isInParty());
		}
	}

	/** Before the room's first look (its first tick in the fight) nobody has a row either: not looked at isn't "here". */
	@Test
	public void beforeTheFirstLookNobodyHasARow() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		final Stub me = new Stub(mine);
		me.board.accept(BRINDLE, sends(room("Doom of Mokhaiotl", 14707, now)), "Brindle", now + 5_000);
		assertNull(me.partyInFight(mine));
		assertEquals(1, rows(me).size());
	}

	/** The same two on one Doom: each sees the other's player at the fight, and has their row. */
	@Test
	public void theSameTwoTogetherHaveEachOthersRow()
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		final Encounter theirs = room("Doom of Mokhaiotl", 14707, now);

		final Stub me = new Stub(mine);
		me.board.accept(BRINDLE, sends(theirs), "Brindle", now + 5_000);
		me.partySeen.seen(mine, BRINDLE);

		final Stub them = new Stub(theirs);
		them.board.accept(MOSS, sends(mine), "Moss Pike", now + 5_000);
		them.partySeen.seen(theirs, MOSS);

		assertEquals(java.util.Arrays.asList(SidePanelParty.YOU_NAME, "Brindle"), rows(me));
		assertEquals(java.util.Arrays.asList(SidePanelParty.YOU_NAME, "Moss Pike"), rows(them));
		final PanelSnapshot.PartyTab t = table(me);
		assertNotNull(t);
		assertEquals(2, t.rows.size());
		assertTrue(PvmPerformancePlugin.partyWith(false, me.partyInFight(mine)));
	}

	/** A raid room, the partner in it: as before. */
	@Test
	public void aRaidRoomIsAsBefore()
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Wardens: phase 2", 11755, now);
		final Stub me = new Stub(mine);
		me.board.accept(BRINDLE, sends(room("Wardens: phase 2", 11755, now)), "Brindle", now + 5_000);
		me.partySeen.seen(mine, BRINDLE);
		assertEquals(java.util.Arrays.asList(SidePanelParty.YOU_NAME, "Brindle"), rows(me));
		assertEquals(2, table(me).rows.size());
	}

	/**
	 * A member who shares and stands in view but fights nothing: they have sent nothing for this room, so they have no
	 * row; they run the plugin, so they get no estimate from the splats either. The card reads "party": a member is at
	 * the fight.
	 */
	@Test
	public void aSharingMemberInViewWhoFightsNothingHasNoRow()
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		final Stub me = new Stub(mine);
		// Their last update is an earlier kill's, of another boss.
		me.board.accept(BRINDLE, sends(room("Vardorvis", 12223, now - 600_000)), "Brindle", now - 500_000);
		me.partySeen.seen(mine, BRINDLE);
		assertEquals(1, rows(me).size());
		assertOnlyYours(table(me));
		assertTrue(PvmPerformancePlugin.partyWith(false, me.partyInFight(mine)));
	}

	/** The dev loopback: the echo of your own figures has no player in the scene, and keeps its row. */
	@Test
	public void theDevLoopbacksEchoKeepsItsRow()
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		for (String name : new String[]{PartyBoard.ECHO_NAME, PartyBoard.LOCAL_NAME})
		{
			final Stub me = new Stub(mine);
			me.board.accept(7, sends(mine), name, now + 5_000);
			me.partySeen.looked(mine);
			assertEquals(java.util.Arrays.asList(SidePanelParty.YOU_NAME, name), rows(me));
			assertEquals(2, table(me).rows.size());
			assertTrue("the card stays \"party\" with the loopback on", PvmPerformancePlugin.partyWith(true, me.partyInFight(mine)));
		}
	}

	/** A room of yours fought later doesn't inherit who was at the earlier one of the same name. */
	@Test
	public void seenAtOneRoomIsNotSeenAtTheNextOfItsName()
	{
		final long now = System.currentTimeMillis();
		final Encounter first = room("Doom of Mokhaiotl", 14707, now - 400_000);
		final Encounter second = room("Doom of Mokhaiotl", 14707, now);
		final Stub me = new Stub(second);
		me.partySeen.seen(first, BRINDLE);
		me.partySeen.looked(second);
		me.board.accept(BRINDLE, sends(room("Doom of Mokhaiotl", 14707, now)), "Brindle", now + 5_000);
		assertEquals(1, rows(me).size());
	}
}
