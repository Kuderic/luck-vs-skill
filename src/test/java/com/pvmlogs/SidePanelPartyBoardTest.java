package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/**
 * T-216 (Eric, 2026-11-11 17:27: "1 member should show the member's discord picture still when they're the only member in
 * party"; "The three numbers for dmg, luck, skill during the fight have no header"; "Post fight clicking them shouldn't
 * just change the sort, it should change what's displayed in the graphs"; "Do you think dps makes more sense than dmg
 * during a live fight?"; 17:28: "Party dps timeline should display the other 1 member even if they don't have luck vs
 * skill"). Invented names and pictures.
 */
public class SidePanelPartyBoardTest
{
	static final long ASH = 77;
	static final long OLD_TAM = 23;

	@After
	public void plainText()
	{
		SidePanelStyle.setText(false, false);
	}

	// ---- examples ----

	/**
	 * The other players' damage as the client sees it: the sharing members' and {@code own} more by the members not
	 * running the plugin. T-247: the total alone (the splats tick by tick drew the chart, which is gone).
	 */
	static void splats(SidePanelParty.Input in, int ticks, int own, long seed)
	{
		long members = 0;
		for (SidePanelParty.Member m : in.members)
		{
			members += m.you ? 0 : m.figures.all();
		}
		in.othersDamage = (int) (members + own);
	}

	/** Eric's duo Yama, his partner without the plugin, live at 1:36 or after the kill: their picture and name. */
	static SidePanelParty.Input duo(boolean live)
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.yamaDuoNotSharing();
		final SidePanelParty.Member you = in.members.get(0);
		final int ticks = live ? 160 : 388;
		if (live)
		{
			in.live = true;
			in.seconds = 96;
			you.figures.k = LuckVsSkillUpdate.LIVE;
			you.figures.d = 4_610;
			you.figures.e = 4_520;
			you.figures.ct = ticks;
			you.figures.st = ticks;
			you.figures.p = 0.44;
			you.figures.x = 0.95;
			SidePanelPartyExamples.YOURS.remove(in);
		}
		splats(in, ticks, live ? 4_020 : 9_870, 6);
		return in;
	}

	/**
	 * A four-member ToA room (invented names): you, Moss Pike and Brindle sharing, Old Tam in it without the plugin,
	 * his picture on; live at 0:54 or after the room.
	 */
	static SidePanelParty.Input four(boolean live)
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toaOneNotSharing();
		in.unshared.set(0, new SidePanelParty.Unshared(OLD_TAM, "Old Tam", SidePanelPartyExamples.picture(9, 'O')));
		in.members.get(1).avatar = SidePanelPartyExamples.picture(4, 'M');
		final int ticks = live ? 90 : 215;
		final double[][] ends = {{0.5, 0.91}, {0.88, 0.96}, {0.09, 0.84}};
		for (int i = 0; i < in.members.size(); i++)
		{
			final SidePanelParty.Member m = in.members.get(i);
			if (live)
			{
				m.figures.k = LuckVsSkillUpdate.LIVE;
				m.figures.d = (int) Math.round(m.figures.d * 90 / 215.0);
				m.figures.e = m.figures.e * 90 / 215.0;
				m.figures.ct = ticks;
				m.figures.st = ticks;
				m.figures.p = ends[i][0] * 0.6 + 0.2;
			}
		}
		if (live)
		{
			in.live = true;
			in.seconds = 54;
		}
		splats(in, ticks, live ? 780 : 1_830, 11);
		return in;
	}

	private static SidePanelPartyMeter meter(PanelSnapshot.PartyTab t)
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

	// ---- 1. one member keeps their picture ----

	@Test
	public void aLoneMemberNotRunningThePluginKeepsTheirPictureAndName()
	{
		for (boolean live : new boolean[]{false, true})
		{
			final SidePanelParty.Input in = duo(live);
			final PanelSnapshot.PartyTab t = SidePanelParty.party(in);
			final PanelSnapshot.PartyRow ash = t.rows.get(1);
			assertEquals("Ash Kettle", ash.name);
			assertEquals(ASH, ash.id);
			assertNotNull(ash.avatar);
			assertTrue(ash.estimate);
			assertTrue(ash.person());
			// Their own colour, not the others' grey.
			assertFalse(SidePanelParty.OTHERS.equals(ash.colour));
			final SidePanelPartyMeter m = meter(t);
			assertEquals(0, m.cutNames);
			// "~" before the estimate: damage after, DPS live.
			assertTrue(m.first(ash), m.first(ash).startsWith(SidePanelParty.APPROX));
			// Its hover: both figures, that it's an estimate and why.
			assertTrue(ash.tip, ash.tip.contains(" damage, ~") && ash.tip.contains(" dps."));
			assertTrue(ash.tip, ash.tip.contains("estimated"));
			assertTrue(ash.tip, ash.tip.contains("No luck or skill"));
		}
		// Two or more stay "N members", the names on hover.
		final SidePanelParty.Input two = duo(false);
		two.unshared.add(new SidePanelParty.Unshared(79, "Fen Wright", null));
		final PanelSnapshot.PartyRow group = SidePanelParty.party(two).rows.get(1);
		assertEquals("2 members", group.name);
		assertNull(group.avatar);
		assertTrue(group.tip.contains("Ash Kettle and Fen Wright"));
	}

	// ---- 2 and 3. the header; DPS live, damage after ----

	@Test
	public void theHeaderReadsDpsLiveAndDmgAfter()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			SidePanelStyle.setText(larger, false);
			final SidePanelPartyMeter live = meter(SidePanelParty.party(four(true)));
			// T-247: expected between damage and luck.
			assertEquals("[dps, exp, luck]", Arrays.toString(live.headerWords()));
			final SidePanelPartyMeter after = meter(SidePanelParty.party(four(false)));
			assertEquals("[dmg, exp, luck]", Arrays.toString(after.headerWords()));
			// Each word over its column, left to right; the picked word (damage) the first.
			final List<java.awt.Rectangle> boxes = after.headerBoxes;
			assertEquals(3, boxes.size());
			assertTrue(boxes.get(0).x < boxes.get(1).x);
			assertTrue(boxes.get(1).x < boxes.get(2).x);
			assertTrue(boxes.get(2).x + boxes.get(2).width <= after.getWidth());
			// The rows start under it.
			assertEquals(SidePanelPartyMeter.headerHeight() + 4 * SidePanelPartyMeter.rowHeight(), after.getHeight());
		}
		// Members listed alone, out of a fight: no header.
		assertEquals(SidePanelPartyMeter.headerHeight() > 0, true);
		final SidePanelPartyMeter listed = new SidePanelPartyMeter(id -> { });
		listed.set(SidePanelParty.party(SidePanelPartyExamples.waitingWithMembers()).rows);
		assertEquals(2 * SidePanelPartyMeter.rowHeight(), listed.getPreferredSize().height);
	}

	/**
	 * T-286 (Eric, 2026-12-20: "dmg, exp, luck should not be highlighted again just above the table, it's uncertain which
	 * one should be clicked"): the column heads are plain muted labels, whatever the switch picks; no cell is lit and a
	 * click on them changes nothing. The switch in the Party header is the one control.
	 */
	@Test
	public void theColumnHeadsArePlainLabels()
	{
		for (SidePanelParty.Metric picked : SidePanelParty.Metric.values())
		{
			final SidePanelPartyMeter m = new SidePanelPartyMeter(id -> { });
			m.set(SidePanelParty.party(four(false)).rows);
			m.setMetric(picked);
			m.setSize(m.getPreferredSize());
			final BufferedImage img = new BufferedImage(m.getWidth(), m.getHeight(), BufferedImage.TYPE_INT_RGB);
			final Graphics2D g = img.createGraphics();
			m.paint(g);
			g.dispose();
			boolean lit = false;
			boolean muted = false;
			for (int y = 0; y < SidePanelPartyMeter.headerHeight(); y++)
			{
				for (int x = 0; x < img.getWidth(); x++)
				{
					lit |= img.getRGB(x, y) == SidePanelStyle.SEGMENT_ON.getRGB();
					muted |= img.getRGB(x, y) == SidePanelStyle.MUTED.getRGB();
				}
			}
			assertFalse(picked + ": no lit cell", lit);
			assertTrue(picked + ": muted words", muted);
			final java.awt.Rectangle box = m.headerBoxes.get(1);
			m.dispatchEvent(new java.awt.event.MouseEvent(m, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, box.x + 1, box.y
				+ 1, 1, false));
			assertEquals(picked, m.metric());
		}
	}

	/** T-286: another member's row says whose plugin its figures are; its expected says how it is worked out. */
	@Test
	public void aMembersHoverSaysWhereItsFiguresComeFrom()
	{
		final PanelSnapshot.PartyTab t = SidePanelParty.party(four(false));
		for (PanelSnapshot.PartyRow r : t.rows)
		{
			if (r.others)
			{
				continue;
			}
			final String tip = SidePanelPartyMeter.rowTip(r, null);
			assertEquals(r.name, !r.you, tip.endsWith("<br>Their figures come from their own plugin, via the party."));
			if (!r.expText.isEmpty())
			{
				assertTrue(tip, tip.contains("<br>Per attack, vs Defence after everyone's specs drain it."));
			}
			for (String line : SidePanelStyle.tip(tip).replace("<html>", "").replace("</html>", "").split("<br>"))
			{
				assertTrue(line, line.length() <= 56);
			}
		}
	}

	@Test
	public void liveTheFirstColumnIsDpsAndAfterItIsDamage()
	{
		final SidePanelParty.Input in = four(true);
		final PanelSnapshot.PartyTab live = SidePanelParty.party(in);
		final SidePanelPartyMeter m = meter(live);
		// A member's DPS: all their damage over their own clock, 90 ticks.
		final LuckVsSkillUpdate moss = in.members.get(1).figures;
		assertEquals(String.format(java.util.Locale.ENGLISH, "%.1f", moss.all() / (90 * 0.6)), m.first(live.row(21)));
		// Sorted by DPS live.
		for (int i = 1; i < 3; i++)
		{
			assertTrue(m.shown().get(i - 1).rate >= m.shown().get(i).rate);
		}
		// Old Tam's: his estimated damage over the fight so far, "~" before it.
		final int others = SidePanelParty.others(in.othersDamage, in.members);
		assertEquals("~" + String.format(java.util.Locale.ENGLISH, "%.1f", others / 54.0), m.first(m.shown().stream().filter(r -> r.id == OLD_TAM).findFirst().get()));
		// Yours is the card's T-200 rate.
		m.setYours("10.8", null);
		final PanelSnapshot.PartyRow you = live.row(SidePanelParty.YOU_ID);
		assertEquals("10.8", m.first(you));
		assertTrue(Tips.plain(SidePanelPartyMeter.rowTip(you, "10.8")).contains("10.8 dps so far"));
		// Both figures on hover, live and after.
		assertTrue(Tips.plain(SidePanelPartyMeter.rowTip(live.row(21), null)).contains(" damage, "));
		// After: damage; the share is the fill both times.
		final PanelSnapshot.PartyTab after = SidePanelParty.party(four(false));
		assertEquals("3,420", meter(after).first(after.row(21)));
		assertEquals(1.0, after.row(21).fill, 1e-9);
		assertEquals(1.0, live.row(21).fill, 1e-9);
	}

	private static void collect(java.awt.Container c, List<SidePanelPartySection.MetricSwitch> out)
	{
		for (java.awt.Component k : c.getComponents())
		{
			if (k instanceof SidePanelPartySection.MetricSwitch)
			{
				out.add((SidePanelPartySection.MetricSwitch) k);
			}
			if (k instanceof java.awt.Container)
			{
				collect((java.awt.Container) k, out);
			}
		}
	}

	@Test
	public void othersSplatsAddUp()
	{
		final Fight f = new Fight("Yama", NpcIds.GOBLIN, 1, 900, 0L, null, 0);
		f.recordOthersDamage(30);
		f.recordOthersDamage(12);
		f.recordOthersDamage(0);
		f.recordOthersDamage(25);
		assertEquals(67, f.getOthersDamage());
	}

	// ---- helpers ----

	private static List<String> lines(List<String[]> lines)
	{
		final List<String> out = new ArrayList<>();
		for (String[] l : lines)
		{
			out.add(l[0]);
		}
		return out;
	}
}
