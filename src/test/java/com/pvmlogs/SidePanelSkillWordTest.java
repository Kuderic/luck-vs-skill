package com.pvmlogs;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * T-199 (Eric, 2026-11-10, on {@code cab94cb}): one word for skill, every summary number labelled with one sign rule,
 * Damage open once, the live luck bar, no "null" in a tooltip, and expected DPS back on the card and the weapon rows.
 */
public class SidePanelSkillWordTest
{
	/** The files whose string literals the player reads: the panel, the overlay's rows and the settings' text. */
	private static final List<String> USER_FACING = Arrays.asList("LedgerRows.java", "PvmPerformanceConfig.java",
		"PanelSnapshot.java");

	/** Literals that are code names (fold keys, section ids), never shown. */
	private static final List<String> CODE_NAMES = Arrays.asList("execution", "tripExecution");

	@Test
	public void noExecutionOrYourPlayInWhatThePlayerReads() throws IOException
	{
		final Pattern literal = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
		final List<String> found = new ArrayList<>();
		try (java.util.stream.Stream<Path> walk = Files.list(Paths.get("src/main/java/com/pvmlogs")))
		{
			for (Path f : (Iterable<Path>) walk::iterator)
			{
				final String name = f.getFileName().toString();
				if (!name.startsWith("SidePanel") && !name.equals("PvmPerformancePanel.java") && !USER_FACING.contains(name))
				{
					continue;
				}
				int n = 0;
				for (String line : Files.readAllLines(f, StandardCharsets.UTF_8))
				{
					n++;
					final String code = line.trim();
					// Comments and debug log lines aren't read by the player.
					if (code.startsWith("//") || code.startsWith("*") || code.startsWith("/*") || code.contains("log.")
						|| code.contains("debug.log("))
					{
						continue;
					}
					final Matcher m = literal.matcher(line);
					while (m.find())
					{
						final String s = m.group(1);
						if (CODE_NAMES.contains(s))
						{
							continue;
						}
						final String low = s.toLowerCase(java.util.Locale.ROOT);
						if (low.contains("execution") || low.contains("your play") || low.contains("luck removed")
							|| low.contains("luck-removed"))
						{
							found.add(name + ":" + n + " \"" + s + "\"");
						}
					}
				}
			}
		}
		assertTrue(String.join("\n", found), found.isEmpty());
	}

	@Test
	public void theRenderedPanelSaysSkillNotExecution()
	{
		final List<String> seen = new ArrayList<>();
		for (SidePanelModel.Input in : inputs())
		{
			seen.addAll(strings(in));
		}
		seen.addAll(strings(SidePanelKillCardExamples.off()));
		for (String s : seen)
		{
			final String low = s.toLowerCase(java.util.Locale.ROOT);
			assertFalse(s, low.contains("execution") || low.contains("your play"));
		}
	}

	@Test
	public void everySummaryNumberHasItsLabel()
	{
		final Pattern signed = Pattern.compile("[+−±-]\\d");
		for (SidePanelModel.Input in : inputs())
		{
			// T-248: the folded line left is Damage's.
			final SidePanelFold damage = SidePanelProbe.panel(in).fightTab().damage();
			for (String part : damage.summary().split(" · "))
			{
				if (signed.matcher(part).find())
				{
					assertTrue(part, part.matches("[a-z]+ [-+±].*"));
				}
			}
		}
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).card;
		assertTrue(c.luckTip, c.luckTip.contains(SidePanelModel.SIGN_RULE));
	}

	@Test
	public void damageOpensOnceAfterAProfileThatSavedItFolded()
	{
		// A profile from before T-188 (or with Celebrations off) saved panelFold.damage=true.
		final SidePanelFold.Folds stored = new SidePanelFold.MemoryFolds();
		stored.setFolded("damage", true);
		PvmPerformancePanel.reopenOnce(stored);
		assertFalse(stored.isFolded("damage"));
		// After that, the player's own fold is remembered.
		stored.setFolded("damage", true);
		PvmPerformancePanel.reopenOnce(stored);
		assertTrue(stored.isFolded("damage"));
		// A new profile: open.
		final SidePanelFold.Folds fresh = new SidePanelFold.MemoryFolds();
		PvmPerformancePanel.reopenOnce(fresh);
		assertFalse(fresh.isFolded("damage"));
		assertFalse(SidePanelProbe.panel(SidePanelKillCardExamples.araxxorKill()).fightTab().damage().isFolded());
	}

	@Test
	public void theLuckBarShowsLiveWithNoNumber()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelKillCardExamples.araxxorLive());
		final PanelSnapshot.KillCard c = t.card;
		assertTrue(c.live);
		assertFalse(Double.isNaN(c.luckP));
		assertNull(c.luckTime);
		assertFalse(c.luckWord.text.isEmpty());
		final SidePanelFight.Head head = SidePanelProbe.panel(new PanelSnapshot(t), false, false).fightTab().head();
		final BufferedImage img = SidePanelProbe.draw(head, 1);
		assertTrue("marker painted", head.markerX >= 0);
		// The marker in its strength's ink, somewhere down its column.
		final Color ink = SidePanelModel.luckInk(c.luckP);
		boolean inked = false;
		for (int y = 0; y < img.getHeight(); y++)
		{
			inked |= img.getRGB(head.markerX, y) == ink.getRGB();
		}
		assertTrue("marker in " + ink, inked);
		// No number live: the band's percentage and seconds wait for the kill.
		for (String d : SidePanelProbe.drawn(head))
		{
			assertFalse(d, d.matches(".*\\d+%.*|.*\\d s"));
		}
		// No luck yet: no marker.
		final PanelSnapshot.FightTab none = SidePanelModel.fight(SidePanelKillCardExamples.araxxorLive());
		none.card.luckP = Double.NaN;
		final SidePanelFight.Head empty = SidePanelProbe.panel(new PanelSnapshot(none), false, false).fightTab().head();
		SidePanelProbe.draw(empty, 1);
		assertEquals(-1, empty.markerX);
	}

	@Test
	public void noTooltipSaysNull()
	{
		for (SidePanelModel.Input in : inputs())
		{
			final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
			final PanelSnapshot.KillCard c = t.card;
			for (String tip : new String[]{c.luckTip, c.dpsTip, t.damage == null ? null : t.damage.tooltip})
			{
				clean(in.name + " " + (c.live ? "live" : "kill"), tip);
			}
			final SidePanelFight tab = SidePanelProbe.panel(in).fightTab();
			for (String tip : SidePanelProbe.tips(tab))
			{
				clean(in.name, tip);
			}
			clean("damage", tab.damage().headerTip());
		}
	}

	@Test
	public void dpsAgainstExpectedOnTheCardTheRowsAndTheHeader()
	{
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelKillCardExamples.araxxorKill(),
			SidePanelKillCardExamples.araxxorLive()})
		{
			final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
			assertNotNull(t.card.dps);
			assertNotNull(t.card.expDps);
			assertTrue(t.card.dps, t.card.dps.matches("\\d+\\.\\d"));
			assertTrue(t.card.expDps, t.card.expDps.matches("\\d+\\.\\d"));
			assertTrue(t.card.dpsTip, t.card.dpsTip.contains("Exp " + t.card.expDps));
		}
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelExamples.burn(SidePanelKillCardExamples.araxxorKill(), 51));
		final PanelSnapshot.Source tentacle = t.damage.rows.get(0);
		assertEquals("10.8 dps · exp 9.3", tentacle.sub);
		assertEquals(Arrays.asList("10.8 · exp 9.3", "10.8 dps"), tentacle.subShort);
		assertEquals("10.8", SidePanelWeaponDpsTest.dps(tentacle, 1));
		assertEquals("9.3", SidePanelWeaponDpsTest.dps(tentacle, 2));
		assertEquals("901 · exp 804", t.damage.hint.text);
		assertTrue(t.damage.tooltip, t.damage.tooltip.contains("51 burn"));
		assertTrue(t.damage.tooltip, t.damage.tooltip.contains("All your damage: 952."));
		// Under the warning: no expected anywhere.
		final SidePanelModel.Input unsure = SidePanelKillCardExamples.araxxorKill();
		unsure.warning = "unsure";
		final PanelSnapshot.KillCard w = SidePanelModel.fight(unsure).card;
		assertNull(w.expDps);
	}

	// ---- helpers ----

	private static SidePanelModel.Input[] inputs()
	{
		return new SidePanelModel.Input[]{SidePanelKillCardExamples.araxxorKill(), SidePanelKillCardExamples.araxxorLive(),
			SidePanelKillCardExamples.pbKill(), SidePanelKillCardExamples.unrecorded(),
			SidePanelKillCardExamples.vardorvisKill(), SidePanelKillCardExamples.vardorvisLive(),
			SidePanelKillCardExamples.allBadges()};
	}

	private static void clean(String where, String tip)
	{
		if (tip == null)
		{
			return;
		}
		final String low = tip.toLowerCase(java.util.Locale.ROOT);
		assertFalse(where + ": " + tip, low.matches(".*\\bnull\\b.*"));
		assertFalse(where + ": " + tip, low.contains("<br><br>") || low.contains("<br></html>")
			|| low.contains("<html><br>") || low.startsWith("<br>") || low.endsWith("<br>"));
		assertFalse(where + ": " + tip, low.contains("<br> <br>"));
	}

	/** Every word the tab shows for this fight: drawn, Damage's folded line, and every tooltip. */
	private static List<String> strings(SidePanelModel.Input in)
	{
		final SidePanelFight tab = SidePanelProbe.panel(in).fightTab();
		final List<String> out = new ArrayList<>(SidePanelProbe.drawn(tab));
		out.addAll(SidePanelProbe.tips(tab));
		out.add(tab.damage().summary());
		return out;
	}
}
