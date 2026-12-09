package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/**
 * T-132 (Eric, 2026-10-31 11:11), on the Fight tab since T-176: a member's heading is their picture and name only; their
 * part is tinted toward their colour; the room's title is the Fight tab's own, above the party, and a member's panels
 * start at the tiles; a member's Damage card has the boss · adds · all switch from their room message; the label reads
 * "party" in a RuneLite party.
 */
public class SidePanelPartyTitleTest
{
	@After
	public void reset()
	{
		SidePanelFightTab.resetTarget();
	}

	private static PvmPerformancePanel panel(SidePanelParty.Input in)
	{
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
		return p;
	}

	// ---- 1. The heading ----

	// ---- 2. The tint ----

	// ---- 3. The title on top ----

	@Test
	public void theRoomsTitleIsOnTopAndAMembersPanelsStartAtTheirSections()
	{
		final PvmPerformancePanel p = panel(SidePanelPartyExamples.toaYouAndBrindle());
		final SidePanelPartySection tab = p.partySection();
		final SidePanelFightTab fight = p.fightTab();
		// T-176: the title is the Fight tab's own, above the party.
		final Component title = titleOf(fight);
		assertNotNull(title);
		assertTrue(SidePanelPartyMemberViewTest.place(fight, title) < SidePanelPartyMemberViewTest.place(fight,
			tab.top()));
		assertTrue(title instanceof SidePanelKillCard);
		// The meter's header: the party's DPS, the room's name and clock left to the title.
		assertTrue(texts(SidePanelPictures.sectionOf(tab.top(), "party")).contains("party 79.1 dps"));
	}

	/** The Fight tab's first child that holds the room's name: its title block, a room's kill card (T-202). */
	private static Component titleOf(SidePanelFightTab fight)
	{
		for (Component c : fight.getComponents())
		{
			if (c instanceof SidePanelKillCard && ((SidePanelKillCard) c).card().boss.startsWith("Zebak")
				|| c instanceof Container && texts((Container) c).stream().anyMatch(x -> x.startsWith("Zebak")))
			{
				return c;
			}
		}
		return null;
	}

	/** T-176: the party on the Fight tab through ten minutes of snapshots: neither the tab nor the party's block rebuilds. */
	@Test
	public void nothingRebuildsWhileTheShapeHolds()
	{
		final SidePanelPartyLagTest.Party party = new SidePanelPartyLagTest.Party();
		party.run(130);
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(party.snapshot());
		final int builds = p.fightTab().builds();
		final int top = p.partySection().rebuilds();
		for (int i = 0; i < 100; i++)
		{
			party.run(PvmPerformancePanel.UPDATE_TICKS);
			p.apply(party.snapshot());
		}
		assertEquals(builds, p.fightTab().builds());
		assertEquals(top, p.partySection().rebuilds());
	}

	// ---- 4. A member's Damage switch ----

	@Test
	public void anOlderSendersRoomShowsNoSwitchAndARoomWithoutAddsSendsNothingMore()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.araxxor();
		final com.google.gson.Gson gson = new com.google.gson.Gson();
		final LuckVsSkillRoom with = SidePanelMemberFight.message(r.room, e -> FightTimeline.room(e, r.store), 0, null);
		assertNotNull(with.f.b);
		final int withBytes = gson.toJson(with).length();
		// A sender from before T-132: no parts.
		final LuckVsSkillRoom older = gson.fromJson(gson.toJson(with), LuckVsSkillRoom.class);
		older.f.b = null;
		older.f.a = null;
		final int olderBytes = gson.toJson(older).length();
		assertNull(SidePanelModel.fight(SidePanelMemberFight.decode(older.f)).byTarget);
		System.out.println("T-132: an Araxxor kill with araxytes, its room message " + olderBytes + " bytes, "
			+ withBytes + " with the boss-only and adds-only parts (+" + (withBytes - olderBytes) + ")");
		assertTrue(withBytes - olderBytes < 6_000);
		// A room without adds: nothing more than before.
		final SidePanelTimelineExamples.Built zebak = SidePanelPartyExamples.longRoom();
		final LuckVsSkillRoom plain = SidePanelMemberFight.message(zebak.room, e -> FightTimeline.room(e, zebak.store),
			0, null);
		assertNull(plain.f.b);
		assertNull(plain.f.a);
		assertFalse(gson.toJson(plain).contains("\"ns\":true"));
	}

	// ---- 5. "party" ----

	@Test
	public void theLabelReadsPartyInARuneLitePartyAndIsKeptWithTheKill()
	{
		final SidePanelTimelineExamples.Built b = SidePanelPartyExamples.longRoom();
		final SidePanelModel.Input solo = SidePanelMemberFight.input(b.room, b.view(), null, true);
		assertFalse(solo.inParty);
		assertTrue(SidePanelModel.fight(solo).header.sub.text.contains("solo"));
		b.fight.markInParty();
		final SidePanelModel.Input party = SidePanelMemberFight.input(b.room, b.view(), null, true);
		assertTrue(party.inParty);
		final String sub = SidePanelModel.fight(party).header.sub.text;
		assertTrue(sub, sub.contains("party"));
		assertFalse(sub, sub.contains("solo"));
		// Kept with the kill: through the history's JSON and back.
		final com.google.gson.Gson gson = new com.google.gson.Gson();
		final Fight loaded = gson.fromJson(gson.toJson(b.fight), Fight.class);
		assertTrue(loaded.isInParty());
		// A kill saved before reads false.
		final Fight older = gson.fromJson(gson.toJson(b.fight).replace("\"inParty\":true,", "")
			.replace(",\"inParty\":true", ""), Fight.class);
		assertFalse(older.isInParty());
		// "Kills like this" still pool by others' damage: a solo kill in a party is still solo.
		assertTrue(LedgerHistory.Like.of(b.room).solo);
	}

	/**
	 * T-132 review: where the title's line doesn't fit, the time of day goes first and the label stays: Eric's Araxxor
	 * at 1,020 HP, Normal text at 1×, reads "1,020 HP · party", not "1,020 HP · 2:06 pm".
	 */
	@Test
	public void theTimeOfDayGoesBeforeTheLabel()
	{
		final SidePanelModel.Input in = SidePanelExamples.dead();
		in.name = "Araxxor";
		in.maxHp = 1_020;
		in.inParty = true;
		in.endMillis = SidePanelExamples.at(14, 6);
		final PanelSnapshot.FightTab tab = SidePanelModel.fight(in);
		assertTrue(tab.header.sub.text, tab.header.sub.text.contains("1,020 HP · party · "));
		assertEquals(Arrays.asList("1,020 HP · party", "1,020 HP"), tab.header.subShort);
		for (boolean party : new boolean[]{true, false})
		{
			final SidePanelModel.Input k = SidePanelExamples.dead();
			k.name = "Araxxor";
			k.maxHp = 1_020;
			k.inParty = party;
			k.endMillis = SidePanelExamples.at(14, 6);
			// T-202: a room's header is its kill card, which draws the line itself.
			String shown = null;
			for (String x : SidePanelKillCard.drawnTexts(SidePanelModel.fight(k).card))
			{
				shown = x.startsWith("1,020 HP") ? x : shown;
			}
			assertNotNull(shown);
			assertTrue(shown, shown.contains(party ? "party" : "solo"));
			assertFalse(shown, shown.contains(LedgerRows.CUT));
		}
	}

	@Test
	public void outOfAPartySoloAndGroupAreAsBefore()
	{
		final SidePanelTimelineExamples.Built b = SidePanelPartyExamples.longRoom();
		b.fight.recordOthersDamage(40);
		final SidePanelModel.Input group = SidePanelMemberFight.input(b.room, b.view(), null, true);
		assertTrue(SidePanelModel.fight(group).header.sub.text.contains("group"));
		assertFalse(LedgerHistory.Like.of(b.room).solo);
	}

	// ---- helpers ----

	private static List<String> texts(Container c)
	{
		final List<String> out = new ArrayList<>();
		for (Component k : all(c))
		{
			if (k instanceof SidePanelText)
			{
				out.add(((SidePanelText) k).getText());
			}
		}
		return out;
	}

	private static List<Component> all(Container c)
	{
		final List<Component> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			out.add(k);
			if (k instanceof Container)
			{
				out.addAll(all((Container) k));
			}
		}
		return out;
	}

}
