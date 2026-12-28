package com.pvmlogs;

import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * T-198 (Eric played T-196's card, 2026-11-09 23:34): the card's tooltips wrap at every text size, and a folded section
 * looks clickable: a chevron, a hover state, the hand cursor, a tooltip.
 */
public class SidePanelCardFixesTest
{
	@After
	public void plainText()
	{
		SidePanelStyle.setText(false, false);
	}

	@Test
	public void aTooltipWrapsIntoShortLines()
	{
		final String tip = SidePanelStyle.tip("Your hits, from your play only (never luck), against your own last kills"
			+ " of this boss, written out at length so it must wrap.<br>And a second paragraph.");
		assertTrue(tip, tip.startsWith("<html>") && tip.endsWith("</html>"));
		for (String line : tip.substring(6, tip.length() - 7).split("<br>"))
		{
			assertTrue(line, line.length() <= SidePanelStyle.TIP_LINE);
		}
		assertTrue(tip, tip.contains("never luck"));
		assertEquals("<html>short</html>", SidePanelStyle.tip("short"));
	}

	@Test
	public void theCardsTooltipsWrapAtEveryTextSize()
	{
		for (int mode = 0; mode < 3; mode++)
		{
			SidePanelStyle.setText(mode == 1, mode == 2);
			// Every tip on the tab, the card's (luck, DPS, the clock) with Damage's.
			final SidePanelFight tab = SidePanelProbe.panel(SidePanelKillCardExamples.allBadges()).fightTab();
			int tips = 0;
			for (String tip : SidePanelProbe.tips(tab))
			{
				tips++;
				assertTrue(tip, tip.startsWith("<html>"));
				for (String line : tip.replaceAll("</?html>", "").split("<br>"))
				{
					assertTrue(mode + ": " + line, line.replaceAll("<[^>]*>", "").length() <= SidePanelStyle.TIP_LINE);
				}
			}
			assertTrue(tips >= 3);
		}
	}

	@Test
	public void aFoldedHeaderShowsTheChevronHandCursorHoverAndTooltip()
	{
		for (boolean celebrations : new boolean[]{true, false})
		{
			final SidePanelModel.Input in = celebrations ? SidePanelKillCardExamples.araxxorKill()
				: SidePanelKillCardExamples.off();
			final SidePanelFold damage = SidePanelProbe.panel(in).fightTab().damage();
			if (!damage.isFolded())
			{
				damage.toggle();
			}
			// T-238: Damage's header keeps its own tooltip first; the fold's words end it (the chevron points right).
			assertTrue(damage.headerTip(), Tips.plain(damage.headerTip()).endsWith(SidePanelFold.OPEN_TIP));
			// Hover over the title strip: the hand cursor and a lighter ground, repainted, never laid out.
			final int layouts = SidePanelProbe.layouts(() ->
			{
				for (MouseMotionListener l : damage.getMouseMotionListeners())
				{
					l.mouseMoved(new MouseEvent(damage, MouseEvent.MOUSE_MOVED, 0, 0, 5, 5, 0, false));
				}
				assertTrue(damage.hovered());
				assertEquals(Cursor.HAND_CURSOR, damage.getCursor().getType());
				for (MouseListener l : damage.getMouseListeners())
				{
					l.mouseExited(new MouseEvent(damage, MouseEvent.MOUSE_EXITED, 0, 0, -5, -5, 0, false));
				}
				assertFalse(damage.hovered());
				assertEquals(Cursor.DEFAULT_CURSOR, damage.getCursor().getType());
			});
			assertEquals(0, layouts);
			// Opened, the tooltip says it folds.
			damage.toggle();
			assertFalse(damage.isFolded());
			assertTrue(damage.headerTip(), Tips.plain(damage.headerTip()).endsWith(SidePanelFold.FOLD_TIP));
		}
	}
}
