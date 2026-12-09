package com.pvmlogs;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import net.runelite.client.ui.laf.RuneLiteLAF;

/**
 * Not a test: draws the side panel with the real panel classes, RuneLite's own look and feel and fonts, for the PRs
 * (T-033 item 7). T-238 (edition D): one tab, so the renders are the Fight tab during a fight, after a kill, with a
 * party, and before the first kill, at 1× and 2×.
 * <pre>
 *   java -Djava.awt.headless=true -cp &lt;test classpath&gt; com.pvmlogs.SidePanelPictures &lt;out dir&gt;
 * </pre>
 * The sidebar is drawn 242 px wide: the tab's content in its 225 px, and RuneLite's 17 px scrollbar track beside it.
 */
public final class SidePanelPictures
{
	static final int SIDEBAR = 242;
	static final int SCROLLBAR = 17;

	private SidePanelPictures()
	{
	}

	public static void main(String[] args) throws IOException
	{
		final Path out = Paths.get(args.length > 0 ? args[0] : "build/side-panel-renders");
		Files.createDirectories(out);
		RuneLiteLAF.setup();
		SidePanelBossIcons.setSource(SidePanelIcons.NONE);
		if (args.length > 1 && "party".equals(args[1]))
		{
			// T-247: the meter with three in the fight (you, Quillon sharing, Ash Kettle without the plugin), live and
			// after, by damage and by expected, at Normal and Larger text.
			for (double scale : new double[]{1, 2})
			{
				for (boolean larger : new boolean[]{false, true})
				{
					final String t = larger ? "larger" : "normal";
					write(out, "party-live-" + t, scale, party(SidePanelPartyExamples.yamaDuoWithAway(true), null, larger,
						scale));
					write(out, "party-after-" + t, scale, party(SidePanelPartyExamples.yamaDuoWithAway(false), null, larger,
						scale));
					write(out, "party-after-by-exp-" + t, scale, party(SidePanelPartyExamples.yamaDuoWithAway(false),
						SidePanelParty.Metric.EXP, larger, scale));
				}
			}
			return;
		}
		for (double scale : new double[]{1, 2})
		{
			write(out, "a-during-a-fight", scale, render(SidePanelKillCardExamples.araxxorLive(), scale));
			write(out, "b-after-a-kill", scale, render(SidePanelKillCardExamples.araxxorKill(), scale));
			write(out, "c-with-a-party-live", scale, party(SidePanelPartyExamples.tobLive(), null, -1, null, scale));
			write(out, "d-with-a-party-after", scale, party(SidePanelPartyExamples.toaYouAndBrindle(), null, -1, null,
				scale));
			write(out, "e-before-the-first-kill", scale, render(SidePanelExamples.empty(), scale));
		}
	}

	private static void write(Path out, String name, double scale, BufferedImage img) throws IOException
	{
		final String x = scale == Math.rint(scale) ? String.valueOf((int) scale) : String.valueOf(scale);
		final Path file = out.resolve(name + "@" + x + "x.png");
		try (OutputStream o = Files.newOutputStream(file))
		{
			ImageIO.write(img, "png", o);
		}
		System.out.println(file + " " + img.getWidth() + "x" + img.getHeight());
	}

	/** The panel showing this input's snapshot, drawn at {@code scale}. */
	static BufferedImage render(SidePanelModel.Input in, double scale)
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(in)));
		panel.setText(false, false);
		return draw(noTabs(), panel.fightTab(), scale);
	}

	static void openAll(Container c)
	{
		for (Component k : c.getComponents())
		{
			if (k instanceof SidePanelSection && ((SidePanelSection) k).isFolded())
			{
				((SidePanelSection) k).toggle();
			}
			else if (k instanceof Container)
			{
				openAll((Container) k);
			}
		}
	}

	/**
	 * The Fight tab in a party on {@code in} (T-176), a metric picked. Your panels are the example's, else a kill of
	 * yours. T-238: {@code open} and {@code hover} are kept for the callers; there's no member to open or chart to hover.
	 */
	static BufferedImage party(SidePanelParty.Input in, Long open, int hover, SidePanelParty.Metric metric, double scale)
	{
		return party(in, metric, false, scale);
	}

	/** T-247: the party's Fight tab in Normal or Larger text, sorted by {@code metric} (null: damage). */
	static BufferedImage party(SidePanelParty.Input in, SidePanelParty.Metric metric, boolean larger, double scale)
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.setText(larger, false);
		panel.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
		if (metric != null)
		{
			panel.partySection().pick(metric);
		}
		return draw(noTabs(), panel.fightTab(), scale);
	}

	static SidePanelSection sectionOf(Container c, String id)
	{
		for (Component k : c.getComponents())
		{
			if (k instanceof SidePanelSection && id.equals(((SidePanelSection) k).id()))
			{
				return (SidePanelSection) k;
			}
			if (k instanceof Container)
			{
				final SidePanelSection s = sectionOf((Container) k, id);
				if (s != null)
				{
					return s;
				}
			}
		}
		return null;
	}

	/** T-238: one tab, no tab strip: what a draw puts above the content now, nothing. */
	static JComponent noTabs()
	{
		return new javax.swing.JPanel();
	}

	/** A tab's content, RuneLite's scrollbar beside it; {@code tabs} above it (nothing since T-238). */
	static BufferedImage draw(JComponent tabs, JComponent content, double scale)
	{
		tabs.setSize(SIDEBAR, 0);
		layout(tabs);
		final int contentWidth = SIDEBAR - SCROLLBAR;
		content.setSize(contentWidth, 10_000);
		layout(content);
		final int contentHeight = content.getPreferredSize().height;
		content.setSize(contentWidth, contentHeight);
		layout(content);

		final int w = SIDEBAR;
		final int h = tabs.getHeight() + contentHeight;
		final BufferedImage img = new BufferedImage((int) Math.ceil(w * scale), (int) Math.ceil(h * scale),
			BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		g.scale(scale, scale);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		g.setColor(SidePanelStyle.PANEL);
		g.fillRect(0, 0, w, h);
		tabs.printAll(g);
		final Graphics2D cg = (Graphics2D) g.create(0, tabs.getHeight(), contentWidth, contentHeight);
		content.printAll(cg);
		cg.dispose();
		// RuneLite's scrollbar: its track, and a thumb as long as one screen of a 900 px sidebar would be.
		g.setColor(new Color(0x191919));
		g.fillRect(contentWidth, tabs.getHeight(), SCROLLBAR, contentHeight);
		g.setColor(SidePanelStyle.SELECTED);
		g.fillRect(contentWidth + 3, tabs.getHeight() + 2, SCROLLBAR - 6,
			Math.max(40, Math.min(contentHeight - 4, 900 * contentHeight / Math.max(900, contentHeight) - 4)));
		g.dispose();
		return img;
	}

	/** Lays out a tree of components that isn't on screen. */
	static void layout(Component c)
	{
		if (c instanceof Container)
		{
			final Container k = (Container) c;
			k.doLayout();
			for (Component child : k.getComponents())
			{
				layout(child);
			}
		}
	}
}
