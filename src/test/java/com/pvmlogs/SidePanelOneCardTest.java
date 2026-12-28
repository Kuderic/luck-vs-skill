package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.awt.Component;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;
import org.junit.Test;

/**
 * T-206 (Eric, 2026-11-10 22:12: "it should all be contained in one colored section so the user knows what goes with
 * what"): every section is one card, folded or open, its title inside; an open body sits on the same ground under its
 * title; the hover lights the title strip alone. T-248: the fold paints its own card and strip, so the checks read its
 * pixels and the body's bounds.
 */
public class SidePanelOneCardTest
{
	/** The Fight tab, solo and with the party under the card. */
	private static Map<String, SidePanelFight> tabs()
	{
		final Map<String, SidePanelFight> out = new LinkedHashMap<>();
		out.put("Fight", SidePanelProbe.panel(SidePanelKillCardExamples.araxxorKill()).fightTab());
		final SidePanelParty.Input in = SidePanelPartyExamples.toaYouAndBrindle();
		out.put("Party", SidePanelProbe.panel(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null,
			SidePanelParty.party(in)), false, false).fightTab());
		return out;
	}

	private static List<SidePanelFold> folds(SidePanelFight tab)
	{
		final List<SidePanelFold> out = new ArrayList<>();
		for (Component k : SidePanelProbe.components(tab))
		{
			if (k instanceof SidePanelFold)
			{
				out.add((SidePanelFold) k);
			}
		}
		return out;
	}

	/** The colour the tab paints at the fold's point. */
	private static Color at(BufferedImage img, SidePanelFight tab, SidePanelFold s, int x, int y)
	{
		final Point p = SwingUtilities.convertPoint(s, x, y, tab);
		return new Color(img.getRGB(p.x, p.y));
	}

	private static boolean cardGround(Component k)
	{
		return k.isOpaque() && SidePanelStyle.CARD.equals(k.getBackground());
	}

	@Test
	public void anOpenSectionIsOneCardWithItsTitleInside()
	{
		int checked = 0;
		for (Map.Entry<String, SidePanelFight> t : tabs().entrySet())
		{
			for (SidePanelFold s : folds(t.getValue()))
			{
				if (s.isFolded())
				{
					s.toggle();
				}
				final BufferedImage img = SidePanelProbe.draw(t.getValue(), 1);
				final String at = t.getKey() + " " + s.id();
				checked++;
				// The body straight under the title strip, to the card's foot.
				assertTrue(at, s.body().getY() > 0);
				assertEquals(at, s.getHeight(), s.body().getY() + s.body().getHeight());
				// One ground from the title to the last row: the card's at its top and its foot (right of the rows' share fills).
				assertEquals(at, SidePanelStyle.CARD, at(img, t.getValue(), s, 1, 1));
				assertEquals(at, SidePanelStyle.CARD, at(img, t.getValue(), s, s.getWidth() - 2, s.getHeight() - 1));
				// The body's own card ground is given up to the section's.
				assertFalse(at, cardGround(s.body()));
				for (Component k : s.body().getComponents())
				{
					assertFalse(at + " " + k.getClass().getSimpleName(), cardGround(k));
				}
			}
		}
		// T-238: Damage, and the party's sections.
		assertTrue(String.valueOf(checked), checked >= 3);
	}

	@Test
	public void aFoldedSectionIsOnACardWithOrWithoutItsLine()
	{
		int lined = 0;
		for (Map.Entry<String, SidePanelFight> t : tabs().entrySet())
		{
			for (SidePanelFold s : folds(t.getValue()))
			{
				if (!s.isFolded())
				{
					s.toggle();
				}
				final BufferedImage img = SidePanelProbe.draw(t.getValue(), 1);
				final String at = t.getKey() + " " + s.id();
				assertEquals(at, SidePanelStyle.CARD, at(img, t.getValue(), s, s.getWidth() - 2, s.getHeight() - 1));
				if (s.summary().isEmpty())
				{
					// The title alone on the card: the strip is the whole card.
					assertEquals(at, s.body().getY(), s.getHeight());
				}
				else
				{
					// The line under the title, on the same card.
					assertTrue(at, s.getHeight() > s.body().getY());
					lined++;
				}
			}
		}
		assertTrue("folded with a line: " + lined, lined >= 1);
	}

	@Test
	public void theHoverLightsOnlyTheTitleStrip()
	{
		for (boolean open : new boolean[]{false, true})
		{
			final SidePanelFight fight = tabs().get("Fight");
			final SidePanelFold damage = fight.damage();
			if (damage.isFolded() == open)
			{
				damage.toggle();
			}
			final int layouts = SidePanelProbe.layouts(() ->
			{
				for (MouseMotionListener l : damage.getMouseMotionListeners())
				{
					l.mouseMoved(new MouseEvent(damage, MouseEvent.MOUSE_MOVED, 0, 0, 5, 5, 0, false));
				}
			});
			assertTrue(damage.hovered());
			final BufferedImage img = SidePanelProbe.draw(fight, 1);
			// The strip lights; under it, the card's ground as before.
			assertEquals(SidePanelStyle.CARD_HOVER, at(img, fight, damage, 1, 1));
			assertEquals(SidePanelStyle.CARD_HOVER, at(img, fight, damage, 1, damage.body().getY() - 1));
			assertEquals(SidePanelStyle.CARD, at(img, fight, damage, damage.getWidth() - 2, damage.getHeight() - 1));
			// A repaint, never a layout (T-198).
			assertEquals(0, layouts);
		}
	}

	@Test
	public void sectionsStackAsCardsUnderTheKillCard()
	{
		final SidePanelFight fight = tabs().get("Fight");
		assertTrue(fight.getComponent(0) == fight.head());
		Component above = null;
		for (Component k : fight.getComponents())
		{
			if (!k.isVisible())
			{
				continue;
			}
			if (above != null && k instanceof SidePanelFold)
			{
				// Each a card of its own, the panel's gap between.
				assertEquals(above.getY() + above.getHeight() + SidePanelStyle.BLOCK_GAP, k.getY());
			}
			above = k;
		}
	}
}
