package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.awt.Component;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;
import org.junit.Test;

/**
 * T-206 (Eric, 2026-11-10 22:12: "it should all be contained in one colored section so the user knows what goes with
 * what"): every section is one card, its title inside, its body on the same ground under it. T-248: the fold paints its own card and strip, so the checks read its
 * pixels and the body's bounds.
 */
public class SidePanelOneCardTest
{
	/** The Fight tab, with one card and with the switch on it. */
	private static Map<String, SidePanelFight> tabs()
	{
		final Map<String, SidePanelFight> out = new LinkedHashMap<>();
		out.put("Fight", SidePanelProbe.panel(SidePanelKillCardExamples.araxxorKill()).fightTab);
		out.put("Switch", SidePanelProbe.panel(SidePanelTargetExamples.input(SidePanelTargetExamples.araxxor())).fightTab);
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
				final BufferedImage img = SidePanelProbe.draw(t.getValue(), 1);
				final String at = t.getKey() + " " + s.title;
				checked++;
				// The body straight under the title strip, to the card's foot.
				assertTrue(at, s.getComponent(0).getY() > 0);
				assertEquals(at, s.getHeight(), s.getComponent(0).getY() + s.getComponent(0).getHeight());
				// One ground from the title to the last row: the card's at its top and its foot (right of the rows' share fills).
				assertEquals(at, SidePanelStyle.CARD, at(img, t.getValue(), s, 1, 1));
				assertEquals(at, SidePanelStyle.CARD, at(img, t.getValue(), s, s.getWidth() - 2, s.getHeight() - 1));
				// The body's own card ground is given up to the section's.
				assertFalse(at, cardGround(s.getComponent(0)));
				for (Component k : ((java.awt.Container) s.getComponent(0)).getComponents())
				{
					assertFalse(at + " " + k.getClass().getSimpleName(), cardGround(k));
				}
			}
		}
		// Damage on each (T-349: Tools is no card any more).
		assertTrue(String.valueOf(checked), checked == 2);
	}

	@Test
	public void sectionsStackAsCardsUnderTheKillCard()
	{
		final SidePanelFight fight = tabs().get("Fight");
		assertTrue(fight.getComponent(0) == fight.head);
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
