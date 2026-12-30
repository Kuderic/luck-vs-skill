package com.pvmlogs;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.AbstractButton;
import javax.swing.JComponent;

/**
 * T-248: the side panel as its tests and renders see it: built from a snapshot, laid out off screen, drawn into an
 * image; what it draws (every text, as drawn) and what it says on hover.
 */
final class SidePanelProbe
{
	/** RuneLite's sidebar, and its scrollbar. */
	static final int SIDEBAR = 242;
	static final int SCROLLBAR = 17;

	private SidePanelProbe()
	{
	}

	/** A panel showing this snapshot, laid out at the sidebar's width. */
	static PvmPerformancePanel panel(PanelSnapshot s)
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null);
		panel.apply(s);
		layout(panel.fightTab);
		return panel;
	}

	static PvmPerformancePanel panel(SidePanelModel.Input in)
	{
		return panel(new PanelSnapshot(SidePanelModel.fight(in)));
	}

	/** Lays the tab out at the sidebar's content width and its own height. */
	static void layout(JComponent tab)
	{
		tab.setSize(SIDEBAR - SCROLLBAR, 10_000);
		layoutTree(tab);
		tab.setSize(SIDEBAR - SCROLLBAR, tab.getPreferredSize().height);
		layoutTree(tab);
	}

	static void layoutTree(Component c)
	{
		if (c instanceof Container)
		{
			((Container) c).doLayout();
			for (Component k : ((Container) c).getComponents())
			{
				layoutTree(k);
			}
		}
	}

	/** The tab drawn at {@code scale}, RuneLite's scrollbar beside it. */
	static BufferedImage draw(JComponent tab, double scale)
	{
		layout(tab);
		final int cw = SIDEBAR - SCROLLBAR;
		final int h = tab.getHeight();
		final BufferedImage img = new BufferedImage((int) Math.ceil(SIDEBAR * scale), (int) Math.ceil(h * scale),
			BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		g.scale(scale, scale);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		g.setColor(SidePanelStyle.PANEL);
		g.fillRect(0, 0, SIDEBAR, h);
		final Graphics2D cg = (Graphics2D) g.create(0, 0, cw, h);
		tab.printAll(cg);
		cg.dispose();
		g.setColor(new Color(0x191919));
		g.fillRect(cw, 0, SCROLLBAR, h);
		g.setColor(net.runelite.client.ui.ColorScheme.DARKER_GRAY_HOVER_COLOR);
		g.fillRect(cw + 3, 2, SCROLLBAR - 6, Math.max(40, Math.min(h - 4, 900 * h / Math.max(900, h) - 4)));
		g.dispose();
		return img;
	}

	/** T-349: the whole panel in a sidebar this high, its cards scrolling over the footer, as RuneLite lays it out. */
	static BufferedImage whole(PvmPerformancePanel p, int height, double scale)
	{
		for (int i = 0; i < 2; i++)
		{
			p.setSize(SIDEBAR, height);
			layoutTree(p);
		}
		final BufferedImage img = new BufferedImage((int) (SIDEBAR * scale), (int) (height * scale), BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		g.scale(scale, scale);
		p.printAll(g);
		g.dispose();
		return img;
	}

	/** Every text the tab draws, as drawn, and its buttons' words. */
	static List<String> drawn(JComponent tab)
	{
		final List<String> out = new ArrayList<>();
		SidePanelFold.drawn = out;
		try
		{
			draw(tab, 1);
		}
		finally
		{
			SidePanelFold.drawn = null;
		}
		for (Component k : components(tab))
		{
			if (k instanceof AbstractButton)
			{
				out.add(((AbstractButton) k).getText());
			}
			if (k instanceof SidePanelFold.Words)
			{
				out.add(((SidePanelFold.Words) k).text);
			}
		}
		return out;
	}

	/** Every tooltip on the tab: each part's own, and those a part answers point by point. */
	static List<String> tips(JComponent tab)
	{
		draw(tab, 1);
		final Set<String> out = new LinkedHashSet<>();
		for (Component k : components(tab))
		{
			if (!(k instanceof JComponent) || !k.isShowing() && k.getWidth() == 0)
			{
				continue;
			}
			final JComponent j = (JComponent) k;
			add(out, j.getToolTipText());
			for (int y = 1; y < k.getHeight(); y += 3)
			{
				for (int x = 1; x < k.getWidth(); x += 6)
				{
					add(out, j.getToolTipText(new MouseEvent(j, MouseEvent.MOUSE_MOVED, 0, 0, x, y, 0, false)));
				}
			}
		}
		return new ArrayList<>(out);
	}

	/**
	 * How many times {@code r} asks Swing for layout (a revalidate on Swing's thread reaches the repaint manager's
	 * {@code addInvalidComponent}): run on Swing's thread with a counting manager.
	 */
	static int layouts(Runnable r)
	{
		final int[] n = {0};
		try
		{
			javax.swing.SwingUtilities.invokeAndWait(() ->
			{
				final javax.swing.RepaintManager was = javax.swing.RepaintManager.currentManager((JComponent) null);
				javax.swing.RepaintManager.setCurrentManager(new javax.swing.RepaintManager()
				{
					@Override
					public synchronized void addInvalidComponent(JComponent c)
					{
						n[0]++;
					}
				});
				try
				{
					r.run();
				}
				finally
				{
					javax.swing.RepaintManager.setCurrentManager(was);
				}
			});
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
		return n[0];
	}

	private static void add(Set<String> seen, String tip)
	{
		if (tip != null && !tip.isEmpty())
		{
			seen.add(tip);
		}
	}

	static List<Component> components(Container c)
	{
		final List<Component> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			out.add(k);
			if (k instanceof Container)
			{
				out.addAll(components((Container) k));
			}
		}
		return out;
	}

	/** The first part of this type in the tab, depth first; null for none. */
	static <T> T find(Container c, Class<T> type)
	{
		for (Component k : components(c))
		{
			if (type.isInstance(k))
			{
				return type.cast(k);
			}
		}
		return null;
	}

	/** Every state the Fight tab has: the spec's eight, the kill card's, the switch's, and a raid room's in a party. */
	static Map<String, PanelSnapshot> states()
	{
		final Map<String, PanelSnapshot> m = new LinkedHashMap<>();
		for (Map.Entry<String, SidePanelModel.Input> e : SidePanelExamples.states().entrySet())
		{
			m.put(e.getKey(), new PanelSnapshot(SidePanelModel.fight(e.getValue())));
		}
		m.put("card-live", new PanelSnapshot(SidePanelModel.fight(SidePanelKillCardExamples.araxxorLive())));
		m.put("card-kill", new PanelSnapshot(SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill())));
		m.put("weapons", new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.sireWeapons())));
		m.put("switch", new PanelSnapshot(SidePanelModel.fight(SidePanelTargetExamples.input(
			SidePanelTargetExamples.araxxor()))));
		m.put("party", new PanelSnapshot(SidePanelPartyExamples.toaYourPanels()));
		return m;
	}
}
