package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * Eric's tweaks of 2026-10-29: History's boss list says {@code 13 kills · 1:58}, the kill rows' dates are
 * right-aligned against the luck chip, and a damage source's icon has no box behind it, so its share bar shows through.
 */
public class SidePanelHistoryTweaksTest
{

	private static List<SidePanelText> texts(Container c)
	{
		final List<SidePanelText> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (k instanceof SidePanelText)
			{
				out.add((SidePanelText) k);
			}
			if (k instanceof Container)
			{
				out.addAll(texts((Container) k));
			}
		}
		return out;
	}

	private static int x(SidePanelText t, Container root)
	{
		return javax.swing.SwingUtilities.convertPoint(t.getParent(), t.getLocation(), root).x;
	}

	@Test
	public void aSourcesIconHasNoBoxBehindIt()
	{
		final PanelSnapshot.Source s = new PanelSnapshot.Source("Abyssal tentacle", "48 attacks", "612", "100%", 1.0,
			SidePanelStyle.MELEE);
		final SidePanelParts.SourceRowView view = new SidePanelParts.SourceRowView(s);
		view.setSize(SidePanelStyle.CONTENT_WIDTH, view.getPreferredSize().height);
		SidePanelPictures.layout(view);
		final BufferedImage img = new BufferedImage(view.getWidth(), view.getHeight(), BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		view.printAll(g);
		g.dispose();
		// A corner of the icon box (away from its swatch) shows the full share bar, the same as beside the icon.
		final Color inIcon = new Color(img.getRGB(4, 4));
		final Color bar = new Color(img.getRGB(view.getWidth() / 2, 1));
		assertEquals(bar, inIcon);
		assertNotEquals(new Color(0x2A2A2A), inIcon);
	}
}
