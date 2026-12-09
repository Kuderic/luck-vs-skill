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
import java.util.function.Function;
import javax.imageio.ImageIO;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.assertTrue;

/**
 * T-231 (Eric, 2026-12-07): a new install starts with Larger text and Smooth font both on. This draws the side panel in
 * that look at 100% and 125% scaling: the Fight tab's kill card (live, after the kill, with every badge, a PB) and the
 * party section.
 * <ul>
 * <li>Every view keeps inside the sidebar's width.</li>
 * <li>The Fight tab cuts no figure (a text with a digit: a clock, damage, a percentage, a KC) that the old default look
 * (RuneScape font, usual size) drew whole. Names may cut: a source row fits a long weapon name by cutting it in any
 * look, and how much room it has depends on the machine's font.</li>
 * </ul>
 * Smooth draws in Segoe UI where it's installed and in Java's sans serif elsewhere, so these renders are the wider case.
 * Set the environment variable {@code T231_OUT} to a folder to keep them as PNGs. T-248: the cuts are read from what the
 * tab draws ({@link SidePanelProbe#drawn}).
 */
public class DefaultTextFitTest
{
	private static final double[] SCALES = {1, 1.25};

	@After
	public void backToTheTestsDefault()
	{
		SidePanelStyle.setText(false, false);
	}

	@Test
	public void theNewDefaultLookFitsTheSidebar() throws IOException
	{
		final Map<String, Function<boolean[], PvmPerformancePanel>> views = new LinkedHashMap<>();
		views.put("card-live", t -> fight(SidePanelKillCardExamples.araxxorLive(), t));
		views.put("card-after", t -> fight(SidePanelKillCardExamples.araxxorKill(), t));
		views.put("card-badges", t -> fight(SidePanelKillCardExamples.allBadges(), t));
		views.put("card-pb", t -> fight(SidePanelKillCardExamples.pbKill(), t));
		views.put("party", t -> party(SidePanelPartyExamples.toaYouAndBrindle(), t));

		final List<String> problems = new ArrayList<>();
		for (Map.Entry<String, Function<boolean[], PvmPerformancePanel>> v : views.entrySet())
		{
			// What the old look cuts at either scale: the start of each cut figure.
			final Set<String> before = new TreeSet<>();
			for (double scale : SCALES)
			{
				for (String t : cut(v.getValue().apply(new boolean[]{false, false}), scale, null))
				{
					before.add(start(t));
				}
			}
			for (double scale : SCALES)
			{
				final PvmPerformancePanel panel = v.getValue().apply(new boolean[]{true, true});
				final int width = panel.fightTab().getPreferredSize().width;
				if (width > SidePanelProbe.SIDEBAR - SidePanelProbe.SCROLLBAR)
				{
					problems.add(v.getKey() + " at " + scale + "x is " + width + " wide");
				}
				final Set<String> now = cut(panel, scale, v.getKey() + "-" + scale + "x");
				now.removeIf(t -> !t.matches(".*\\d.*") || before.contains(start(t)));
				if (!now.isEmpty())
				{
					problems.add(v.getKey() + " at " + scale + "x cuts " + now);
				}
			}
		}
		assertTrue(String.join("\n", problems), problems.isEmpty());
	}

	private static String start(String cut)
	{
		final String s = cut.replace(LedgerRows.CUT, "");
		return s.substring(0, Math.min(4, s.length()));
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

	private static PvmPerformancePanel fight(SidePanelModel.Input in, boolean[] text)
	{
		return SidePanelProbe.panel(new PanelSnapshot(SidePanelModel.fight(in)), text[0], text[1]);
	}

	private static PvmPerformancePanel party(SidePanelParty.Input in, boolean[] text)
	{
		return SidePanelProbe.panel(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null,
			SidePanelParty.party(in)), text[0], text[1]);
	}
}
