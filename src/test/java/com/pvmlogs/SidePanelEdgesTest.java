package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.awt.Component;
import java.awt.image.BufferedImage;
import org.junit.Test;

/**
 * T-347 (Eric, 2026-12-30: "Should we design the side panel to have slight borders around bars and panels, and slight shadows
 * or different shading at the edges of colors and panels?", then "Lets' do B"): the cards' borders and shadows, and the bars'
 * outlines and shading.
 */
public class SidePanelEdgesTest
{
	private static final int OUTLINE = 0xFF111111;

	private static PvmPerformancePanel burn()
	{
		return SidePanelProbe.panel(SidePanelTargetExamples.input(SidePanelTargetExamples.meleeAndBurn()));
	}

	/** Outline, light line, the colour itself, dark line, outline: {@code h} pixels of bar from {@code y} down. */
	private static void shaded(BufferedImage img, int x, int y, int h, Color c)
	{
		assertEquals(OUTLINE, img.getRGB(x, y - 1));
		assertEquals(SidePanelStyle.towardWhite(c, 0.3).getRGB(), img.getRGB(x, y));
		for (int i = 1; i < h - 1; i++)
		{
			assertEquals(c.getRGB(), img.getRGB(x, y + i));
		}
		assertEquals(c.darker().getRGB(), img.getRGB(x, y + h - 1));
		assertEquals(OUTLINE, img.getRGB(x, y + h));
	}

	@Test
	public void eachBarHasAnOutlineAndEachPartALightTopAndADarkBottom()
	{
		final SidePanelFight tab = burn().fightTab;
		final BufferedImage img = SidePanelProbe.draw(tab, 1);
		final int x = tab.damage.getX();
		final int y = tab.damage.getY() + tab.rows.getY();
		final int left = x + SidePanelStyle.CARD_PAD_H;
		final int right = x + tab.damage.getWidth() - SidePanelStyle.CARD_PAD_H;
		final Color first = tab.rows.list.get(0).colour;
		// The share bar: its first part and its last, and its two ends.
		final int share = y + SidePanelStyle.CARD_PAD_V;
		shaded(img, left, share, SidePanelFold.BAR, first);
		shaded(img, right - 1, share, SidePanelFold.BAR, tab.rows.list.get(3).colour);
		assertEquals(OUTLINE, img.getRGB(left - 1, share + 2));
		assertEquals(OUTLINE, img.getRGB(right, share + 2));
		// A row's bar is 4 px, its bottom 4 px over the row's end as before; its track isn't shaded.
		final int row = y + tab.rows.top(0) + SidePanelFight.Rows.rowHeight() - 8;
		shaded(img, x + 2 + SidePanelFight.Rows.ICON_W + 5, row, 4, first);
		for (int i = 0; i < 4; i++)
		{
			assertEquals(SidePanelStyle.TRACK.getRGB(), img.getRGB(right - 1, row + i));
		}
		assertEquals(OUTLINE, img.getRGB(right - 1, row - 1));
		assertEquals(OUTLINE, img.getRGB(right - 1, row + 4));
		// The luck bar: its bright quarter, and nothing between the stretches.
		int luck = tab.head.getY();
		while (img.getRGB(right - 1, luck) != OUTLINE)
		{
			luck++;
		}
		shaded(img, right - 1, luck + 1, SidePanelFight.Head.TRACK_H, SidePanelStyle.LUCK_TRACK_BRIGHT);
		int bright = left;
		while (img.getRGB(bright, luck + 3) != SidePanelStyle.LUCK_TRACK_BRIGHT.getRGB())
		{
			bright++;
		}
		assertEquals(SidePanelStyle.LUCK_TRACK_NORMAL.getRGB(), img.getRGB(bright - 1, luck + 3));
	}

	/** The luck marker stands over the bar's edges, not under them. */
	@Test
	public void theLuckMarkerIsOnTop()
	{
		final SidePanelFight tab = burn().fightTab;
		final BufferedImage img = SidePanelProbe.draw(tab, 1);
		final int x = tab.head.getX() + tab.head.markerX;
		int run = 0;
		for (int y = tab.head.getY() + tab.head.clockBox.y + tab.head.clockBox.height; run < 10; y++)
		{
			run = img.getRGB(x, y) == Color.WHITE.getRGB() ? run + 1 : 0;
			assertTrue(y < tab.damage.getY());
		}
	}

	@Test
	public void everyCardHasABorderAndAShadowInTheGaps()
	{
		final SidePanelFight tab = burn().fightTab;
		final BufferedImage img = SidePanelProbe.draw(tab, 1);
		// The card, Damage, and "Looks wrong?", which is no card (T-353, SidePanelFeedbackTest).
		assertEquals(3, tab.getComponentCount());
		for (Component c : new Component[]{tab.head, tab.damage})
		{
			final int below = c.getY() + c.getHeight();
			for (int[] p : new int[][]{{c.getX() + 50, c.getY() - 1}, {c.getX() - 1, c.getY() + 9},
				{c.getX() + c.getWidth(), c.getY() + 9}, {c.getX() + 50, below}})
			{
				assertEquals(SidePanelStyle.TRACK.getRGB(), img.getRGB(p[0], p[1]));
			}
			// Under the border, darker than the panel and lighter with each pixel down.
			int last = 0;
			for (int y = below + 1; y < below + 5; y++)
			{
				final int grey = img.getRGB(c.getX() + 50, y) & 0xFF;
				assertTrue(grey > last && grey < SidePanelStyle.PANEL.getBlue());
				last = grey;
			}
		}
		// The kill card keeps its boss's colour on top.
		assertEquals(tab.last.card.tint.getRGB(), img.getRGB(tab.head.getX() + 50, tab.head.getY()));
	}

	/** Before a fight's first attack the boss's line has no card, so it has no border either. */
	@Test
	public void theLineBeforeTheFirstAttackHasNone()
	{
		final SidePanelFight tab = SidePanelProbe.panel(SidePanelExamples.preAttack()).fightTab;
		final BufferedImage img = SidePanelProbe.draw(tab, 1);
		assertEquals(SidePanelStyle.PANEL.getRGB(), img.getRGB(tab.head.getX() - 1, tab.head.getY() + 9));
		assertEquals(SidePanelStyle.PANEL.getRGB(), img.getRGB(tab.head.getX() + 50, tab.head.getY() - 1));
	}

	@Test
	public void thePanelIsAsWideAsItWas()
	{
		final SidePanelFight tab = burn().fightTab;
		assertEquals(225, tab.getPreferredSize().width);
		for (Component c : tab.getComponents())
		{
			assertEquals(SidePanelStyle.SIDE_BORDER, c.getX());
			assertEquals(SidePanelStyle.CONTENT_WIDTH, c.getWidth());
		}
	}
}
