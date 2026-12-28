package com.pvmlogs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.imageio.ImageIO;
import org.junit.Test;
import static org.junit.Assert.assertTrue;

/**
 * T-231, T-325: the side panel's one look at 100% and 125% scaling: the kill card (live, after the kill, with every badge,
 * a PB) and a raid room in a party.
 * <ul>
 * <li>Every view keeps inside the sidebar's width.</li>
 * <li>The tab cuts no figure (a text with a digit: a clock, damage, a percentage, a KC). Names may cut: a source row fits
 * a long weapon name by cutting it, and how much room it has depends on the machine's font.</li>
 * </ul>
 * It draws in Segoe UI where it's installed and in Java's sans serif elsewhere, so these renders are the wider case. Set
 * the environment variable {@code T231_OUT} to a folder to keep them as PNGs. T-248: the cuts are read from what the tab
 * draws ({@link SidePanelProbe#drawn}).
 */
public class DefaultTextFitTest
{
	private static final double[] SCALES = {1, 1.25};

	@Test
	public void thePanelFitsTheSidebar() throws IOException
	{
		final Map<String, PanelSnapshot> views = new LinkedHashMap<>();
		views.put("card-live", fight(SidePanelKillCardExamples.araxxorLive()));
		views.put("card-after", fight(SidePanelKillCardExamples.araxxorKill()));
		views.put("card-badges", fight(SidePanelKillCardExamples.allBadges()));
		views.put("card-pb", fight(SidePanelKillCardExamples.pbKill()));
		views.put("raid-room", new PanelSnapshot(SidePanelPartyExamples.toaYourPanels()));

		final List<String> problems = new ArrayList<>();
		for (Map.Entry<String, PanelSnapshot> v : views.entrySet())
		{
			for (double scale : SCALES)
			{
				final PvmPerformancePanel panel = SidePanelProbe.panel(v.getValue());
				final int width = panel.fightTab().getPreferredSize().width;
				if (width > SidePanelProbe.SIDEBAR - SidePanelProbe.SCROLLBAR)
				{
					problems.add(v.getKey() + " at " + scale + "x is " + width + " wide");
				}
				final Set<String> cut = cut(panel, scale, v.getKey() + "-" + scale + "x");
				cut.removeIf(t -> !t.matches(".*\\d.*"));
				if (!cut.isEmpty())
				{
					problems.add(v.getKey() + " at " + scale + "x cuts " + cut);
				}
			}
		}
		assertTrue(String.join("\n", problems), problems.isEmpty());
	}

	/** The texts this panel draws cut, after drawing it at {@code scale}; the render kept as {@code name} if asked. */
	private static Set<String> cut(PvmPerformancePanel panel, double scale, String name) throws IOException
	{
		// Drawn at this scale, every text recorded as drawn.
		final List<String> drawn = new ArrayList<>();
		SidePanelFold.drawn = drawn;
		final java.awt.image.BufferedImage img;
		try
		{
			img = SidePanelProbe.draw(panel.fightTab(), scale);
		}
		finally
		{
			SidePanelFold.drawn = null;
		}
		final String outDir = System.getenv("T231_OUT");
		if (name != null && outDir != null)
		{
			final Path out = Paths.get(outDir);
			Files.createDirectories(out);
			ImageIO.write(img, "png", out.resolve(name + ".png").toFile());
		}
		final Set<String> cut = new TreeSet<>();
		for (String t : drawn)
		{
			if (t.contains(LedgerRows.CUT))
			{
				cut.add(t);
			}
		}
		return cut;
	}

	private static PanelSnapshot fight(SidePanelModel.Input in)
	{
		return new PanelSnapshot(SidePanelModel.fight(in));
	}
}
