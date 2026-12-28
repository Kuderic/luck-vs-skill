package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * T-208 (Eric, 2026-11-10 22:28: "is there a way to show 3 numbers at the forefront ... dmg, luck, skill?"; "the 2
 * players in my party should be grouped as part of the '2 members' damage"; "Is there a way to tell which players are
 * in the fight with me?"): the party's rows show damage, luck and skill at a glance; members not running the plugin only
 * in the group row, among those in the fight; who wasn't there set apart. Invented names.
 */
public class SidePanelPartyRowsTest
{
	private static final long QUILLON = 51;

	private static SidePanelPartyMeter painted(PanelSnapshot.PartyTab t, String yourGrade)
	{
		final SidePanelPartyMeter m = new SidePanelPartyMeter(id -> { });
		m.set(t.rows);
		m.setSize(m.getPreferredSize());
		final BufferedImage img = new BufferedImage(m.getWidth(), m.getHeight(), BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		m.paint(g);
		g.dispose();
		return m;
	}

	private static List<String> names(PanelSnapshot.PartyTab t)
	{
		final List<String> out = new ArrayList<>();
		for (PanelSnapshot.PartyRow r : t.rows)
		{
			out.add(r.name);
		}
		return out;
	}

	/** Whether the member's row has luck's track painted on it, in its brightest strength at the right. */
	private static boolean track(SidePanelPartyMeter m, long id)
	{
		final java.awt.image.BufferedImage img = SidePanelProbe.draw(m, 1);
		int i = 0;
		while (m.shown().get(i).id != id)
		{
			i++;
		}
		final int top = SidePanelPartyMeter.headerHeight() + i * SidePanelPartyMeter.rowHeight();
		boolean found = false;
		for (int y = top; y < top + SidePanelPartyMeter.rowHeight(); y++)
		{
			for (int x = m.getWidth() - 3 - SidePanelPartyMeter.TRACK_W; x < m.getWidth() - 3; x++)
			{
				found |= img.getRGB(x, y) == SidePanelStyle.LUCK_TRACK_BRIGHT.getRGB();
			}
		}
		return found;
	}

	@Test
	public void afterTheFightEachSharingRowShowsDamageATrackAndTheGrade()
	{
		final PanelSnapshot.PartyTab t = SidePanelParty.party(SidePanelPartyExamples.yamaDuoWithAway(false));
		final SidePanelPartyMeter m = painted(t, "A");
		for (long id : new long[]{SidePanelParty.YOU_ID, QUILLON})
		{
			final PanelSnapshot.PartyRow r = t.row(id);
			assertFalse(r.dmg[0].isEmpty());
			assertTrue("a luck track on " + r.name, track(m, id));
			assertFalse(Double.isNaN(r.luckP));
		}
		// The share is the bar; DPS, share and luck's words on the hover.
		final String tip = Tips.plain(SidePanelPartyMeter.rowTip(t.row(SidePanelParty.YOU_ID), null));
		assertTrue(tip, tip.startsWith("You: 6,240 damage, "));
		assertTrue(tip, tip.contains(" dps."));
		assertTrue(tip, tip.contains("Luck: bottom 2% (29 s slower)."));
	}

	@Test
	public void liveTheMarkerAndTheSkillSoFar()
	{
		final PanelSnapshot.PartyTab t = SidePanelParty.party(SidePanelPartyExamples.yamaDuoWithAway(true));
		assertFalse(t.after);
		final SidePanelPartyMeter m = painted(t, "A");
		assertTrue(track(m, SidePanelParty.YOU_ID));
		assertTrue(t.row(SidePanelParty.YOU_ID).live);
		final String tip = Tips.plain(SidePanelPartyMeter.rowTip(t.row(QUILLON), null));
		assertTrue(tip, tip.contains("so far"));
	}

	@Test
	public void membersNotRunningThePluginAreOnlyInTheGroupRow()
	{
		final PanelSnapshot.PartyTab t = SidePanelParty.party(SidePanelPartyExamples.yamaDuoWithAway(false));
		// T-216: one member, by name and picture, as an estimate.
		assertEquals(Arrays.asList("you", "Quillon", "Ash Kettle"), names(t));
		final PanelSnapshot.PartyRow group = t.rows.get(2);
		assertTrue(group.others);
		assertTrue(group.estimate);
		assertEquals(77L, group.id);
		assertTrue(group.dmg[0].startsWith(SidePanelParty.APPROX));
		// Its tooltip names who is in it and says the damage is estimated; the paragraph under the meter is gone.
		assertTrue(group.tip, group.tip.contains("Ash Kettle"));
		assertTrue(group.tip, group.tip.contains("estimated"));
		// Two in the fight: "2 members", which can't be split.
		final SidePanelParty.Input both = SidePanelPartyExamples.yamaDuoWithAway(false);
		both.inFight.add(78L);
		final PanelSnapshot.PartyTab two = SidePanelParty.party(both);
		assertEquals(Arrays.asList("you", "Quillon", "2 members"), names(two));
		assertTrue(two.rows.get(2).tip.contains("Ash Kettle and Old Tam"));
		assertTrue(two.rows.get(2).tip.contains("can't be split"));
		// Before a fight of yours is on show, they're listed by name as before (T-167).
		final PanelSnapshot.PartyTab waiting = SidePanelParty.party(SidePanelPartyExamples.waitingWithMembers());
		assertEquals(Arrays.asList("Moss Pike", "Brindle"), names(waiting));
		assertTrue(waiting.rows.get(0).listed);
	}

	@Test
	public void aMemberNotInTheFightIsSetApart()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.yamaDuoWithAway(false);
		final PanelSnapshot.PartyTab t = SidePanelParty.party(in);
		// Old Tam wasn't seen: out of the group and its tooltip, one muted line under the meter.
		assertFalse(names(t).contains("Old Tam"));
		assertFalse(t.rows.get(2).tip.contains("Old Tam"));
		assertEquals("not in this fight: 1", t.away);
		assertTrue(t.awayTip.contains("Old Tam"));
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, t));
		final SidePanelFold.Words line = p.partySection().awayLine();
		assertNotNull(line);
		assertTrue(Tips.plain(line.getToolTipText()).contains("Old Tam"));
		// Everyone there: no line.
		in.inFight.add(78L);
		assertNull(SidePanelParty.party(in).away);
		// Not known: as before, every member who hasn't shared counts as there.
		in.inFight = null;
		assertNull(SidePanelParty.party(in).away);
		assertTrue(names(SidePanelParty.party(in)).contains("2 members"));
	}

	@Test
	public void theSwitchSortsAndNeverChangesTheFigures()
	{
		final PanelSnapshot.PartyTab t = SidePanelParty.party(SidePanelPartyExamples.yamaDuoWithAway(false));
		final SidePanelPartyMeter m = painted(t, "A");
		final List<String> before = new ArrayList<>();
		for (PanelSnapshot.PartyRow r : t.rows)
		{
			before.add(r.name + " " + Arrays.toString(r.dmg) + " " + r.luckP + " " + r.expText);
		}
		// By damage: you (6,240), Quillon, then the group.
		assertEquals(SidePanelParty.YOU_ID, m.shown().get(0).id);
		// By luck: Quillon's top 19% before your bottom 2%; the group last.
		m.setMetric(SidePanelParty.Metric.LUCK);
		assertEquals(QUILLON, m.shown().get(0).id);
		assertTrue(m.shown().get(2).others);
		// T-247: by expected damage (Skill's column is gone): your 6,960 before Quillon's 5,210.
		m.setMetric(SidePanelParty.Metric.EXP);
		assertEquals(SidePanelParty.YOU_ID, m.shown().get(0).id);
		// The figures are the same whatever is picked.
		final List<String> after = new ArrayList<>();
		for (PanelSnapshot.PartyRow r : t.rows)
		{
			after.add(r.name + " " + Arrays.toString(r.dmg) + " " + r.luckP + " " + r.expText);
		}
		assertEquals(before, after);
		// In the panel: picking luck sorts the meter.
		final SidePanelParty.Input in = SidePanelPartyExamples.yamaDuoWithAway(false);
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
		p.partySection().pick(SidePanelParty.Metric.LUCK);
		assertEquals(QUILLON, p.partySection().meter().shown().get(0).id);
		assertEquals(SidePanelParty.Metric.LUCK, p.partySection().meter().metric());
		assertTrue(SidePanelPartySection.MetricSwitch.TIPS[2].startsWith("Sort the rows by luck"));
	}

	/**
	 * T-247 (Eric, 12-08: "Expected value is important for knowing which player in the party did the most damage without
	 * luck as a factor"): each sharing row's expected damage beside its damage, expected DPS live; none on the group's.
	 */
	@Test
	public void eachMemberShowsExpectedBesideDamage()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			SidePanelStyle.setText(larger, false);
			final PanelSnapshot.PartyTab after = SidePanelParty.party(SidePanelPartyExamples.yamaDuoWithAway(false));
			final SidePanelPartyMeter m = painted(after, "A");
			// Their weapon's expected and the same other damage: 6,960 for you, 5,210 for Quillon (no thrall here).
			assertEquals("6,960", m.exp(after.row(SidePanelParty.YOU_ID)));
			assertEquals("5,210", m.exp(after.row(QUILLON)));
			assertNull(after.row(77L));
			assertEquals(0, m.cutNames);
			// Live: expected DPS over each member's own clock, as their DPS is.
			final SidePanelParty.Input in = SidePanelPartyExamples.yamaDuoWithAway(true);
			final PanelSnapshot.PartyTab live = SidePanelParty.party(in);
			final SidePanelPartyMeter lm = painted(live, "A");
			final LuckVsSkillUpdate q = in.members.get(1).figures;
			assertEquals(String.format(java.util.Locale.ENGLISH, "%.1f", (q.e + q.o) / (q.ct * 0.6)), lm.exp(live.row(QUILLON)));
			// Yours live is the card's expected DPS.
			lm.setYours("26.0", "29.4");
			assertEquals("29.4", lm.exp(live.row(SidePanelParty.YOU_ID)));
			// Both on the hover.
			assertTrue(Tips.plain(SidePanelPartyMeter.rowTip(after.row(QUILLON), null)).contains("Expected: 5,210 damage"));
		}
		SidePanelStyle.setText(false, false);
	}

	@Test
	public void aRepaintNotNewComponentsPerUpdate()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.yamaDuoWithAway(true);
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
		final int rebuilds = p.partySection().rebuilds();
		final SidePanelPartyMeter meter = p.partySection().meter();
		for (int i = 0; i < 10; i++)
		{
			final SidePanelParty.Input later = SidePanelPartyExamples.yamaDuoWithAway(true);
			later.members.get(0).figures.p = 0.3 + i * 0.02;
			p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(later), null, SidePanelParty.party(later)));
		}
		assertEquals(rebuilds, p.partySection().rebuilds());
		assertSame(meter, p.partySection().meter());
	}
}
