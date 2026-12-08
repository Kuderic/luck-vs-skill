package com.pvmlogs;

import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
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
import javax.swing.JComponent;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.assertTrue;

/**
 * T-231 (Eric, 2026-12-07): a new install starts with Larger text and Smooth font both on. This draws the side panel in
 * that look at 100% and 125% scaling: the Fight tab's kill card (live, after the kill, with every badge, a PB), the
 * party section, and History's top.
 * <ul>
 * <li>Every view keeps inside the sidebar's width.</li>
 * <li>The Fight tab cuts no figure (a text with a digit: a clock, damage, a percentage, a KC) that the old default look
 * (RuneScape font, usual size) drew whole. Names may cut: a source row fits a long weapon name by cutting it in any
 * look, and how much room it has depends on the machine's font (CI cuts "Dragon warhammer" where this container
 * doesn't).</li>
 * <li>History is drawn and its width checked, but its cuts aren't asserted: in Java's sans serif (a wide Linux fallback,
 * here and on CI) its progress header cuts the boss's name and "Fastest with average luck", a finding for the side
 * panel (T-231's PR).</li>
 * </ul>
 * Smooth draws in Segoe UI where it's installed and in Java's sans serif elsewhere, so these renders are the wider case.
 * Set the environment variable {@code T231_OUT} to a folder to keep them as PNGs.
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
		views.put("history", DefaultTextFitTest::history);

		final List<String> problems = new ArrayList<>();
		for (Map.Entry<String, Function<boolean[], PvmPerformancePanel>> v : views.entrySet())
		{
			final boolean history = v.getKey().equals("history");
			// What the old look cuts at either scale.
			final Set<String> before = new TreeSet<>();
			for (double scale : SCALES)
			{
				before.addAll(cut(v.getValue().apply(new boolean[]{false, false}), history, scale, null));
			}
			for (double scale : SCALES)
			{
				final PvmPerformancePanel panel = v.getValue().apply(new boolean[]{true, true});
				final int width = content(panel, history).getPreferredSize().width;
				if (width > SidePanelPictures.SIDEBAR - SidePanelPictures.SCROLLBAR)
				{
					problems.add(v.getKey() + " at " + scale + "x is " + width + " wide");
				}
				final Set<String> now = cut(panel, history, scale, v.getKey() + "-" + scale + "x");
				now.removeAll(before);
				now.removeIf(t -> !t.matches(".*\\d.*"));
				if (!history && !now.isEmpty())
				{
					problems.add(v.getKey() + " at " + scale + "x cuts " + now);
				}
			}
		}
		assertTrue(String.join("\n", problems), problems.isEmpty());
	}

	/** The texts this panel draws cut, after drawing it at {@code scale}; the render kept as {@code name} if asked. */
	private static Set<String> cut(PvmPerformancePanel panel, boolean history, double scale, String name) throws IOException
	{
		final JComponent content = content(panel, history);
		// Twice: a row that found a shorter form asks the others to draw again (as SidePanelWeaponDpsTest).
		SidePanelPictures.draw(panel.tabs(), content, scale);
		final BufferedImage img = SidePanelPictures.draw(panel.tabs(), content, scale);
		final String outDir = System.getenv("T231_OUT");
		if (name != null && outDir != null)
		{
			final Path out = Paths.get(outDir);
			Files.createDirectories(out);
			ImageIO.write(img, "png", out.resolve(name + ".png").toFile());
		}
		final Set<String> cut = new TreeSet<>();
		for (SidePanelText t : texts(content))
		{
			if (t.lastShown() != null && t.lastShown().contains(LedgerRows.CUT) && !t.getText().contains(LedgerRows.CUT))
			{
				cut.add(t.getText());
			}
		}
		return cut;
	}

	private static JComponent content(PvmPerformancePanel panel, boolean history)
	{
		return history ? panel.historyTab() : panel.fightTab();
	}

	private static PvmPerformancePanel fight(SidePanelModel.Input in, boolean[] text)
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.setText(text[0], text[1]);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(in)));
		return panel;
	}

	private static PvmPerformancePanel party(SidePanelParty.Input in, boolean[] text)
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.setText(text[0], text[1]);
		panel.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
		return panel;
	}

	private static PvmPerformancePanel history(boolean[] text)
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null, SidePanelProgressExamples.source(
			SidePanelHistoryExamples.history(), SidePanelProgressExamples.vardorvis()));
		panel.setText(text[0], text[1]);
		panel.tabs().select(panel.tabs().getTab(1));
		panel.historyTab().refresh();
		return panel;
	}

	private static List<SidePanelText> texts(Container c)
	{
		final List<SidePanelText> out = new ArrayList<>();
		for (Component child : c.getComponents())
		{
			if (child instanceof SidePanelText)
			{
				out.add((SidePanelText) child);
			}
			if (child instanceof Container)
			{
				out.addAll(texts((Container) child));
			}
		}
		return out;
	}
}
