package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.awt.Cursor;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/**
 * T-207 (Eric, 2026-11-10 22:28, after his Yama kill): the card's live track level with the kill's; luck's seconds
 * never cut off; the two switches drawn as segmented controls, each with the hand and a tooltip per choice.
 */
public class SidePanelAlignmentTest
{
	@After
	public void plainText()
	{
		SidePanelStyle.setText(false, false);
	}

	private static SidePanelFight.Head head(SidePanelModel.Input in)
	{
		final SidePanelFight.Head h = SidePanelProbe.panel(in).fightTab().head();
		SidePanelProbe.draw(h, 1);
		return h;
	}

	@Test
	public void theLiveTrackIsWhereTheKillsIs()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			SidePanelStyle.setText(larger, false);
			final SidePanelFight.Head live = head(SidePanelKillCardExamples.araxxorLive());
			assertTrue("track painted", live.markerX >= 0);
			// After the kill, the card is as tall: nothing jumps at the kill.
			final SidePanelFight.Head kill = head(SidePanelKillCardExamples.araxxorKill());
			assertTrue("track painted", kill.markerX >= 0);
			assertEquals(live.getPreferredSize().height, kill.getPreferredSize().height);
		}
	}

	@Test
	public void luckSecondsNeverCutOffAtLarger()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			SidePanelStyle.setText(larger, false);
			// The widest band and the widest seconds the card writes (luckTime is whole seconds, "-105 s").
			final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill());
			t.card.luckP = 0.245;
			t.card.luckTime = "-999 s";
			assertEquals("bottom 25%", LedgerRows.band(t.card.luckP));
			final List<String> drawn = SidePanelProbe.drawn(SidePanelProbe.panel(new PanelSnapshot(t), larger, false)
				.fightTab().head());
			assertTrue(drawn.toString(), drawn.contains("luck · -999 s"));
			for (String s : drawn)
			{
				assertFalse(larger + " " + s, s.contains(LedgerRows.CUT));
			}
		}
	}

	/** T-319: luck is on the clock's line: its widest band, word and seconds are whole beside a two-hour clock. */
	@Test
	public void luckIsWholeBesideTheLongestClock()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			for (boolean smooth : new boolean[]{false, true})
			{
				SidePanelStyle.setText(larger, smooth);
				final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill());
				final PanelSnapshot.KillCard c = new PanelSnapshot.KillCard(false, "Araxxor", t.card.tint, t.card.icon, "", null,
					"", "2:00:00");
				t.card = c;
				c.luckTime = "-999 s";
				for (double p : new double[]{0.20, 0.245, Double.NaN})
				{
					c.luckP = p;
					c.luckWord = PanelSnapshot.Text.small("not random", SidePanelStyle.MUTED);
					final List<String> drawn = SidePanelProbe.drawn(SidePanelProbe.panel(new PanelSnapshot(t), larger, smooth)
						.fightTab().head());
					final String at = "larger " + larger + " smooth " + smooth + " " + drawn;
					assertTrue(at, drawn.contains("2:00:00") && drawn.contains("luck · -999 s"));
					assertTrue(at, drawn.contains(Double.isNaN(p) ? "not random" : LedgerRows.band(p)));
				}
			}
		}
	}

	/** T-319: the clock keeps its own hover; the rest of its line and the track under both are luck's; then the DPS line. */
	@Test
	public void eachPartOfTheCardAnswersItsOwnHover()
	{
		for (boolean live : new boolean[]{false, true})
		{
			SidePanelStyle.setText(false, false);
			final SidePanelFight.Head h = head(live ? SidePanelKillCardExamples.araxxorLive()
				: SidePanelKillCardExamples.araxxorKill());
			final PanelSnapshot.KillCard c = h.tab.card(SidePanelFight.target());
			final int y = h.clockBox.y + h.clockBox.height / 2;
			assertEquals(live ? "Fight time so far." : null, Tips.plain(tip(h, h.clockBox.width / 2, y)));
			assertEquals(SidePanelStyle.tip(c.luckTip), tip(h, h.getWidth() - 20, y));
			// The track runs under the clock too, and its marker is in luck's box.
			assertEquals(SidePanelStyle.tip(c.luckTip), tip(h, 20, h.luckBox.y + h.luckBox.height - 6));
			assertTrue(h.luckBox.contains(h.markerX, h.luckBox.y + h.luckBox.height - 6));
			assertEquals(SidePanelStyle.tip(c.dpsTip), tip(h, 20, (int) h.dpsBox.getCenterY()));
			assertFalse(h.luckBox.intersects(h.dpsBox));
		}
	}

	private static String tip(SidePanelFight.Head h, int x, int y)
	{
		return h.getToolTipText(new MouseEvent(h, MouseEvent.MOUSE_MOVED, 0L, 0, x, y, 0, false));
	}

	private static void hoverAndCheck(SidePanelFold.Switch s, String[] tips)
	{
		s.setSize(s.getPreferredSize());
		final int layouts = SidePanelProbe.layouts(() ->
		{
			for (int i = 0; i < s.words().size(); i++)
			{
				final Rectangle r = s.pill(i);
				final MouseEvent at = new MouseEvent(s, MouseEvent.MOUSE_MOVED, 0L, 0, r.x + r.width / 2, r.y + r.height / 2,
					0, false);
				for (java.awt.event.MouseMotionListener l : s.getMouseMotionListeners())
				{
					l.mouseMoved(at);
				}
				assertEquals(i == s.picked() ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR, s.getCursor().getType());
				assertTrue(Tips.plain(s.getToolTipText(at)), Tips.plain(s.getToolTipText(at)).startsWith(tips[i]));
			}
		});
		// A hover is a repaint.
		assertEquals(0, layouts);
	}

	private static PvmPerformancePanel party(boolean larger)
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toa();
		return SidePanelProbe.panel(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null,
			SidePanelParty.party(in)), larger, false);
	}

	@Test
	public void bothSwitchesShowTheHandAndATooltipPerChoice()
	{
		final SidePanelFight tab = SidePanelProbe.panel(SidePanelTargetExamples.input(SidePanelTargetExamples.araxxor()))
			.fightTab();
		hoverAndCheck(tab.targets(), new String[]{"Show the boss only", "Show the adds only",
			"Show the boss and the adds together"});
		final PvmPerformancePanel party = party(false);
		final SidePanelPartySection.MetricSwitch metric = SidePanelProbe.find(party.partySection().top(),
			SidePanelPartySection.MetricSwitch.class);
		// T-247: expected between damage and luck.
		assertEquals("[dmg, exp, luck]", metric.words().toString());
		hoverAndCheck(metric, SidePanelPartySection.MetricSwitch.TIPS);
		// A click picks it.
		final Rectangle r = metric.pill(2);
		for (java.awt.event.MouseListener l : metric.getMouseListeners())
		{
			l.mouseClicked(new MouseEvent(metric, MouseEvent.MOUSE_CLICKED, 0L, 0, r.x + 2, r.y + 2, 1, false));
		}
		assertEquals(SidePanelParty.Metric.LUCK, party.partySection().metric());
		assertEquals(2, metric.picked());
	}

	@Test
	public void bothSwitchesFitTheHeaderAtLarger()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			SidePanelStyle.setText(larger, false);
			final SidePanelPartySection.MetricSwitch metric = SidePanelProbe.find(party(larger).partySection().top(),
				SidePanelPartySection.MetricSwitch.class);
			final Rectangle at = metric.getBounds();
			assertEquals(larger + "", metric.getPreferredSize().width, at.width);
			assertTrue(larger + " " + at, at.x + at.width <= metric.getParent().getWidth() - SidePanelStyle.CARD_PAD_H);
		}
	}

	/** Eric, 2026-12-27: "Could use some padding at the bottom of damage and party": 12 px clear, whatever each ends on. */
	@Test
	public void partyAndDamageEndTwelvePixelsUnderTheirLastRow()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		for (int view = 0; view < 3; view++)
		{
			SidePanelFight.useTarget(view);
			// With one member away, Party ends on their line; with all there, on a row.
			for (boolean away : new boolean[]{false, true})
			{
				final SidePanelParty.Input in = SidePanelOneSwitchTest.mixedParty(r);
				if (away)
				{
					in.inFight.remove(13L);
				}
				final SidePanelFight tab = SidePanelProbe.panel(new PanelSnapshot(SidePanelModel.fight(
					SidePanelTargetExamples.input(r)), null, SidePanelParty.party(in)), true, true).fightTab();
				under(view + " party, away " + away, SidePanelProbe.find(tab.party.top(), SidePanelFold.class));
				under(view + " damage", tab.damage());
			}
		}
		SidePanelFight.useTarget(SidePanelModel.DEFAULT_TARGET);
		// Damage ending on "Boss healed", then on a row.
		under("healed", SidePanelProbe.panel(SidePanelKillCardExamples.vardorvisKill()).fightTab().damage());
		under("a row", SidePanelProbe.panel(SidePanelKillCardExamples.araxxorKill()).fightTab().damage());
	}

	/** Eric, 2026-12-28: "a bit more padding between the last weapon row and boss healed": 10 px from the bar to the line. */
	@Test
	public void theLineOverBossHealedIsClearOfTheLastRow()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			SidePanelStyle.setText(larger, larger);
			final SidePanelFight.Rows rows = SidePanelProbe.panel(new PanelSnapshot(SidePanelModel.fight(
				SidePanelKillCardExamples.vardorvisKill())), larger, larger).fightTab().rows;
			final java.awt.image.BufferedImage img = SidePanelProbe.draw(rows, 1);
			final int bar = rows.top(rows.rows().size() - 1) + SidePanelFight.Rows.rowHeight() - 4;
			int line = bar;
			while (img.getRGB(60, line) != SidePanelStyle.DIVIDER_ON_CARD.getRGB())
			{
				line++;
			}
			assertEquals(10, line - bar);
		}
	}

	private static void under(String what, SidePanelFold section)
	{
		final java.awt.image.BufferedImage img = SidePanelProbe.draw(section, 1);
		int y = section.getHeight() - 1;
		while (blank(img, y))
		{
			y--;
		}
		// A letter's tail or none moves it by a pixel or two.
		assertEquals(what, 12, section.getHeight() - 1 - y, 2);
	}

	private static boolean blank(java.awt.image.BufferedImage img, int y)
	{
		for (int x = SidePanelStyle.CARD_PAD_H + 1; x < 200; x++)
		{
			if (img.getRGB(x, y) != SidePanelStyle.CARD.getRGB())
			{
				return false;
			}
		}
		return true;
	}
}
