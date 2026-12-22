package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Cursor;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/**
 * T-105: the Damage card's Boss · Adds · All switch is its header's hint, {@code boss · adds · all} (Eric, 2026-10-29
 * 23:10: "Sidebar design for bosses adds and all is ugly"; his pick, A, at 23:14). T-248: the switch is the fold's
 * painted {@link SidePanelFold.Switch}.
 */
public class SidePanelDamageSwitchTest
{
	/** T-295: the switch opens on all, so each pill's tooltip ends with the all view's note. */
	private static final String NOTE = "1,888 on the boss and adds over 3:06. Luck and Kill DPS cover the whole kill.";

	@After
	public void reset()
	{
		SidePanelFight.useTarget(SidePanelModel.DEFAULT_TARGET);
		SidePanelStyle.setText(false, false);
	}

	@Test
	public void theHeaderReadsBossAddsAllWithThePickBright()
	{
		final SidePanelFight view = tab(SidePanelTargetExamples.araxxor());
		final SidePanelFold.Switch s = view.targets();
		// T-207: a segmented control; T-295: the all pill picked.
		assertEquals("[boss, adds, all]", s.words().toString());
		assertEquals(2, s.picked());
		// In the header, beside its title: the switch is the section's hint.
		assertTrue(s.getParent() == view.damage());
	}

	@Test
	public void theNoteIsInEachPillsTooltip()
	{
		final SidePanelFold.Switch s = tab(SidePanelTargetExamples.araxxor()).targets();
		// T-207: each choice's own words first, then the view's facts.
		// T-295: the boss pill says the card and Party still count the adds.
		assertEquals("Show the boss only The card and Party still count the adds. " + NOTE, Tips.plain(tipAt(s, 0)));
		assertEquals("Show the adds only", s.tip(1));
		assertEquals("Show the boss and the adds together", s.tip(2));
		for (int i = 0; i < 3; i++)
		{
			assertTrue(Tips.plain(tipAt(s, i)), Tips.plain(tipAt(s, i)).endsWith(NOTE));
		}
	}

	@Test
	public void aClickPicksThatViewOnceAndThePickedWordDoesNothing()
	{
		final SidePanelFight view = tab(SidePanelTargetExamples.araxxor());
		final int built = view.builds();
		// T-295: all is the picked pill.
		click(view.targets(), 2);
		assertEquals(built, view.builds());
		click(view.targets(), 1);
		assertEquals(built + 1, view.builds());
		assertEquals(1, SidePanelFight.target());
		final SidePanelFold.Switch s = view.targets();
		assertEquals(1, s.picked());
		assertTrue(Tips.plain(tipAt(s, 1)), Tips.plain(tipAt(s, 1)).startsWith("Show the adds only 384 on the adds over "));
	}

	@Test
	public void aHoverShowsTheHandCursorAndLaysNothingOut()
	{
		final SidePanelFight view = tab(SidePanelTargetExamples.araxxor());
		final SidePanelFold.Switch s = view.targets();
		final int built = view.builds();
		final int width = s.getPreferredSize().width;
		final int layouts = SidePanelProbe.layouts(() ->
		{
			move(s, 0);
			assertEquals(Cursor.HAND_CURSOR, s.getCursor().getType());
			exit(s);
			assertEquals(Cursor.DEFAULT_CURSOR, s.getCursor().getType());
			// Over the picked pill (T-295: all): no hand, it does nothing.
			move(s, 2);
			assertEquals(Cursor.DEFAULT_CURSOR, s.getCursor().getType());
		});
		// No rebuild and no new width, so no layout.
		assertEquals(0, layouts);
		assertEquals(built, view.builds());
		assertEquals(width, s.getPreferredSize().width);
	}

	@Test
	public void noSwitchKeepsTodaysHint()
	{
		final SidePanelFight view = SidePanelProbe.panel(SidePanelTargetExamples.ungrouped()).fightTab();
		assertNull(view.targets());
		final List<String> drawn = SidePanelProbe.drawn(view);
		// T-199: against expected, as every view's Damage has it.
		assertTrue(drawn.toString(), drawn.contains("Damage"));
		assertTrue(drawn.toString(), drawn.contains("2,145 · exp 2,152"));
	}

	@Test
	public void aSideWithNothingScoredSaysSoInTheCard()
	{
		SidePanelFight.useTarget(1);
		final SidePanelFight view = tab(SidePanelTargetExamples.zulrah());
		final List<String> drawn = SidePanelProbe.drawn(view);
		// The note, cut to the card's width as drawn; whole in the model.
		assertTrue(drawn.toString(), String.join(" ", drawn).contains("Nothing scored on the adds: their time"));
		assertEquals("Nothing scored on the adds: their time counts in the kill's.",
			SidePanelModel.fight(SidePanelTargetExamples.input(SidePanelTargetExamples.zulrah())).byTarget.get(1).empty);
		final String tip = Tips.plain(tipAt(view.targets(), 1));
		assertTrue(tip, tip.startsWith("Show the adds only 0:03 on the adds, not scored."));
	}

	@Test
	public void itFitsOnOneLineAtEverySize()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			for (boolean smooth : new boolean[]{false, true})
			{
				SidePanelStyle.setText(larger, smooth);
				final SidePanelFight view = tab(SidePanelTargetExamples.araxxor());
				final SidePanelFold damage = view.damage();
				final SidePanelFold.Switch s = view.targets();
				final String at = "larger " + larger + " smooth " + smooth;
				// T-206: the chevron, the title and the card's padding beside the switch, on the panel's width.
				final int title = SidePanelFold.width(damage, SidePanelStyle.Type.TITLE, "Damage");
				assertTrue(at, title + 6 + s.getWidth() + 11 + 2 * SidePanelStyle.CARD_PAD_H
					<= SidePanelStyle.CONTENT_WIDTH);
				// At the right edge, inside the card's padding, on the title's line.
				final Rectangle r = s.getBounds();
				assertEquals(at, damage.getWidth() - SidePanelStyle.CARD_PAD_H, r.x + r.width);
				assertTrue(at, r.y + r.height <= SidePanelFold.STRIP_TOP + SidePanelStyle.Type.TITLE.lineHeight() + 8);
			}
		}
	}

	@Test
	public void foldedTheSummaryAloneShows()
	{
		final SidePanelFight view = tab(SidePanelTargetExamples.araxxor());
		final SidePanelFold damage = view.damage();
		damage.toggle();
		assertFalse(view.targets().isVisible());
		assertTrue(damage.isFolded());
		// T-198: the chevron says it opens, no "+".
		assertEquals(SidePanelFold.OPEN_TIP, Tips.plain(damage.headerTip()));
		assertNotNull(damage.summary());
		damage.toggle();
		assertTrue(view.targets().isVisible());
	}

	private static SidePanelFight tab(SidePanelTargetExamples.Room r)
	{
		return SidePanelProbe.panel(SidePanelTargetExamples.input(r)).fightTab();
	}

	/** T-207: the pill {@code i}'s centre. */
	private static MouseEvent at(SidePanelFold.Switch s, int id, int i, int clicks)
	{
		if (s.getHeight() == 0)
		{
			s.setSize(s.getPreferredSize());
		}
		final Rectangle r = s.pill(i);
		return new MouseEvent(s, id, 0L, 0, r.x + r.width / 2, r.y + r.height / 2, clicks, false);
	}

	private static String tipAt(SidePanelFold.Switch s, int i)
	{
		return s.getToolTipText(at(s, MouseEvent.MOUSE_MOVED, i, 0));
	}

	private static void click(SidePanelFold.Switch s, int i)
	{
		for (MouseListener l : s.getMouseListeners())
		{
			l.mouseClicked(at(s, MouseEvent.MOUSE_CLICKED, i, 1));
		}
	}

	private static void move(SidePanelFold.Switch s, int i)
	{
		for (MouseMotionListener l : s.getMouseMotionListeners())
		{
			l.mouseMoved(at(s, MouseEvent.MOUSE_MOVED, i, 0));
		}
	}

	private static void exit(SidePanelFold.Switch s)
	{
		for (MouseListener l : s.getMouseListeners())
		{
			l.mouseExited(new MouseEvent(s, MouseEvent.MOUSE_EXITED, 0L, 0, 2, 2, 0, false));
		}
	}
}
