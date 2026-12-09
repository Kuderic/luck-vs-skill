package com.pvmlogs;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * T-198 (Eric played T-196's card, 2026-11-09 23:34): the card's tooltips wrap, the grade chips sit inside their boxes
 * at every text size, and a folded section looks clickable: a chevron, a hover state, the hand cursor, a tooltip.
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
		final String tip = SidePanelStyle.wrapTip("Your grade, from your play only (never luck), against your own last kills"
			+ " of this boss.<br>" + SidePanelModel.TICK_NOTE);
		assertTrue(tip, tip.startsWith("<html>") && tip.endsWith("</html>"));
		for (String line : tip.substring(6, tip.length() - 7).split("<br>"))
		{
			assertTrue(line, line.length() <= SidePanelStyle.TIP_LINE);
		}
		assertTrue(tip, tip.contains("never luck"));
		assertEquals("<html>short</html>", SidePanelStyle.wrapTip("short"));
	}

	@Test
	public void theCardsTooltipsWrapAtEveryTextSize()
	{
		for (int mode = 0; mode < 3; mode++)
		{
			SidePanelStyle.setText(mode == 1, mode == 2);
			final SidePanelKillCard card = new SidePanelKillCard(SidePanelModel.fight(
				SidePanelKillCardExamples.allBadges()).card, SidePanelIcons.NONE);
			card.setSize(SidePanelStyle.CONTENT_WIDTH, card.getPreferredSize().height);
			paint(card);
			int tips = 0;
			for (int y = 0; y < card.getHeight(); y += 3)
			{
				final String tip = card.getToolTipText(new MouseEvent(card, MouseEvent.MOUSE_MOVED, 0, 0, 40, y, 0, false));
				if (tip == null)
				{
					continue;
				}
				tips++;
				assertTrue(tip, tip.startsWith("<html>"));
				for (String line : tip.replaceAll("</?html>", "").split("<br>"))
				{
					assertTrue(mode + ": " + line, line.replaceAll("<[^>]*>", "").length() <= SidePanelStyle.TIP_LINE);
				}
			}
			assertTrue(tips > 0);
		}
	}

	private static BufferedImage paint(SidePanelKillCard card)
	{
		final BufferedImage img = new BufferedImage(card.getWidth(), card.getHeight(), BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		card.paint(g);
		g.dispose();
		return img;
	}

	@Test
	public void aFoldedHeaderShowsTheChevronHandCursorHoverAndTooltip()
	{
		for (boolean celebrations : new boolean[]{true, false})
		{
			final SidePanelModel.Input in = celebrations ? SidePanelKillCardExamples.araxxorKill()
				: SidePanelKillCardExamples.off();
			final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
			p.apply(new PanelSnapshot(SidePanelModel.fight(in), null, SidePanelParty.party(new SidePanelParty.Input())));
			final SidePanelSection luck = SidePanelPictures.sectionOf(p.fightTab(), "damage");
			assertNotNull(luck);
			if (!luck.isFolded())
			{
				luck.toggle();
			}
			assertFalse("the chevron points right while folded", luck.chevronOpen());
			// T-238: Damage's header keeps its own tooltip first; the fold's words end it.
			assertTrue(luck.headerTip(), Tips.plain(luck.headerTip()).endsWith(SidePanelSection.OPEN_TIP));
			// The hand cursor over the whole header.
			final java.awt.Component head = luck.getComponent(0);
			assertEquals(Cursor.HAND_CURSOR, head.getCursor().getType());
			// Hover: a lighter ground, repainted, never laid out.
			final int before = SidePanelParts.relayouts;
			head.dispatchEvent(new MouseEvent(head, MouseEvent.MOUSE_ENTERED, 0, 0, 5, 5, 0, false));
			assertTrue(luck.hovered());
			// T-202: the same folded card with Celebrations off; T-206: the title strip alone lights.
			assertTrue(luck.strip().isOpaque());
			assertEquals(SidePanelStyle.CARD_HOVER, luck.strip().getBackground());
			head.dispatchEvent(new MouseEvent(head, MouseEvent.MOUSE_EXITED, 0, 0, -5, -5, 0, false));
			assertFalse(luck.hovered());
			assertEquals(before, SidePanelParts.relayouts);
			// Opened, the chevron points down and the tooltip says it folds; the fold key is kept.
			luck.toggle();
			assertTrue(luck.chevronOpen());
			assertTrue(luck.headerTip(), Tips.plain(luck.headerTip()).endsWith(SidePanelSection.FOLD_TIP));
		}
	}
}
