package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * T-327: a party member on the same boss somewhere else is not in your fight. Eric, 2026-12-28, on his own Doom of
 * Mokhaiotl kills with a partner on theirs: the partner's row and damage beside his, "party" on his card.
 *
 * <p>The cause was in {@link PartySeen}: a sharing member's update for a room of the same name counted as proof they
 * were in it, and a room's name is its boss's. Now a member has a row only when their player was seen at the fight.
 *
 * <p>Run here: the real panel's party input ({@code readParty}, its Fight-tab line) reading a real board through a
 * plugin whose own {@link PartySeen} says who was seen. The scan that fills it ({@code scanPartyInFight}) needs a
 * client and isn't run; nor is a second client.
 */
public class PartyElsewhereTest
{
	private static final long BRINDLE = 11;
	private static final long MOSS = 12;

	/** A plugin with a board of its own; who was seen at a room is its own {@code partySeen}, as in the client. */
	private static final class Stub extends PvmPerformancePlugin
	{
		final PartyBoard board = new PartyBoard();

		@Override
		PartyBoard getPartyBoard()
		{
			return board;
		}
	}

	private static Encounter room(String boss, int npcId, long start)
	{
		final Fight fight = new Fight(boss, npcId, 1, 525, start, null, 0);
		for (int i = 0; i < 3; i++)
		{
			fight.recordAttackMade(false);
			fight.recordExpected(50, 0.5, 25, 200);
			fight.recordDamageDealt(20, 0L, true);
			fight.recordTickSpent();
		}
		final Encounter room = new Encounter(boss, null, start);
		room.add(fight);
		return room;
	}

	/** The names on the rows the panel would draw for the room, from its own {@code readParty}. */
	private static List<String> rows(Stub plugin, Encounter room) throws Exception
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, new PvmPerformanceConfig()
		{
		}, null, null);
		final Method read = PvmPerformancePanel.class.getDeclaredMethod("readParty", Fight.class, Encounter.class,
			Encounter.class, Raid.class, boolean.class, boolean.class, boolean.class);
		read.setAccessible(true);
		final SidePanelParty.Input in = (SidePanelParty.Input) read.invoke(panel, room.getFights().get(0), room, room,
			null, false, false, true);
		final List<String> names = new ArrayList<>();
		for (SidePanelParty.Member m : in.members)
		{
			names.add(m.name);
		}
		return names;
	}

	/** What a member's client sends for the room it is fighting. */
	private static LuckVsSkillUpdate sends(Encounter theirs)
	{
		return PartyShare.build(LuckVsSkillUpdate.LIVE, theirs, java.util.Collections.<FightTimeline.Attack>emptyList(), 0);
	}

	/**
	 * Two members, each on their own Doom of Mokhaiotl. Each client has the other's updates for "Doom of Mokhaiotl",
	 * sent since its own room began, and each has looked at its own instance and found nobody.
	 */
	@Test
	public void twoMembersOnABossOfOneNameApartHaveNoRowOfEachOthers() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		final Encounter theirs = room("Doom of Mokhaiotl", 14707, now + 3_000);

		final Stub me = new Stub();
		me.board.accept(BRINDLE, sends(theirs), "Brindle", now + 5_000);
		me.partySeen.looked(mine);
		me.partySeen.shared(BRINDLE, "Doom of Mokhaiotl", now + 5_000);
		me.partySeen.matchShared(mine, now + 5_000);

		final Stub them = new Stub();
		them.board.accept(MOSS, sends(mine), "Moss Pike", now + 5_000);
		them.partySeen.looked(theirs);

		assertEquals(Arrays.asList(SidePanelParty.YOU_NAME), rows(me, mine));
		assertEquals(Arrays.asList(SidePanelParty.YOU_NAME), rows(them, theirs));
		// The card: no member at the fight, so the fight isn't marked as the party's. An unmarked fight's card reads
		// "solo" (SidePanelPartyTitleTest).
		assertFalse(PvmPerformancePlugin.partyWith(false, me.partyInFight(mine)));
		assertFalse(PvmPerformancePlugin.partyWith(false, them.partyInFight(theirs)));
		// The log's line counts the one elsewhere.
		assertEquals("PARTY SEEN Doom of Mokhaiotl: 0 of 1 members seen at the fight; 1 more shared for a room of this name "
			+ "and were not seen: not in it", PartySeen.line(mine.getName(), me.partyInFight(mine).size(), 1,
			me.partySeen.elsewhere(mine)));
	}

	/** Before the room's first look (its first tick in the fight) nobody has a row either: not looked at isn't "here". */
	@Test
	public void beforeTheFirstLookNobodyHasARow() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		final Stub me = new Stub();
		me.board.accept(BRINDLE, sends(room("Doom of Mokhaiotl", 14707, now)), "Brindle", now + 5_000);
		assertNull(me.partyInFight(mine));
		assertEquals(Arrays.asList(SidePanelParty.YOU_NAME), rows(me, mine));
	}

	/** The same two on one Doom: each sees the other's player at the fight, and has their row. */
	@Test
	public void theSameTwoTogetherHaveEachOthersRow() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		final Encounter theirs = room("Doom of Mokhaiotl", 14707, now);

		final Stub me = new Stub();
		me.board.accept(BRINDLE, sends(theirs), "Brindle", now + 5_000);
		me.partySeen.seen(mine, BRINDLE);

		final Stub them = new Stub();
		them.board.accept(MOSS, sends(mine), "Moss Pike", now + 5_000);
		them.partySeen.seen(theirs, MOSS);

		assertEquals(Arrays.asList(SidePanelParty.YOU_NAME, "Brindle"), rows(me, mine));
		assertEquals(Arrays.asList(SidePanelParty.YOU_NAME, "Moss Pike"), rows(them, theirs));
		assertTrue(PvmPerformancePlugin.partyWith(false, me.partyInFight(mine)));
	}

	/** A raid room, the partner in it: as before. */
	@Test
	public void aRaidRoomIsAsBefore() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Wardens: phase 2", 11755, now);
		final Stub me = new Stub();
		me.board.accept(BRINDLE, sends(room("Wardens: phase 2", 11755, now)), "Brindle", now + 5_000);
		me.partySeen.seen(mine, BRINDLE);
		assertEquals(Arrays.asList(SidePanelParty.YOU_NAME, "Brindle"), rows(me, mine));
	}

	/**
	 * A member who shares and stands in view but fights nothing: they have sent nothing for this room, so they have no
	 * row; they run the plugin, so they get no estimate from the splats either. The card reads "party": a member is at
	 * the fight.
	 */
	@Test
	public void aSharingMemberInViewWhoFightsNothingHasNoRow() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		final Stub me = new Stub();
		// Their last update is an earlier kill's, of another boss.
		me.board.accept(BRINDLE, sends(room("Vardorvis", 12223, now - 600_000)), "Brindle", now - 500_000);
		me.partySeen.seen(mine, BRINDLE);
		assertEquals(Arrays.asList(SidePanelParty.YOU_NAME), rows(me, mine));
		assertTrue(PvmPerformancePlugin.partyWith(false, me.partyInFight(mine)));
	}

	/** The dev loopback: the echo of your own figures has no player in the scene, and keeps its row. */
	@Test
	public void theDevLoopbacksEchoKeepsItsRow() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Encounter mine = room("Doom of Mokhaiotl", 14707, now);
		for (String name : new String[]{PartyBoard.ECHO_NAME, PartyBoard.LOCAL_NAME})
		{
			final Stub me = new Stub();
			me.board.accept(7, sends(mine), name, now + 5_000);
			me.partySeen.looked(mine);
			assertEquals(Arrays.asList(SidePanelParty.YOU_NAME, name), rows(me, mine));
			assertTrue("the card stays \"party\" with the loopback on",
				PvmPerformancePlugin.partyWith(true, me.partyInFight(mine)));
		}
	}

	/** A room of yours fought later doesn't inherit who was at the earlier one of the same name. */
	@Test
	public void seenAtOneRoomIsNotSeenAtTheNextOfItsName() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Encounter first = room("Doom of Mokhaiotl", 14707, now - 400_000);
		final Encounter second = room("Doom of Mokhaiotl", 14707, now);
		final Stub me = new Stub();
		me.partySeen.seen(first, BRINDLE);
		me.partySeen.looked(second);
		me.board.accept(BRINDLE, sends(room("Doom of Mokhaiotl", 14707, now)), "Brindle", now + 5_000);
		assertEquals(Arrays.asList(SidePanelParty.YOU_NAME), rows(me, second));
	}
}
