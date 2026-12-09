package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.ui.FontManager;
import org.junit.Test;

/**
 * T-201 (Eric, 2026-11-10 07:35 to 07:47, on {@code eef42ce}): luck reads "top 19%" everywhere, every tooltip is wrapped
 * HTML, and the panel draws only what its fonts have. T-248: over every state as the new panel draws it.
 */
public class SidePanelLuckBandTest
{
	// ---- the words ----

	@Test
	public void noRollInWhatThePlayerReads() throws IOException
	{
		final Pattern roll = Pattern.compile("(?i)\\brolled\\b|\\d+ of 100\\b|\\bof 100\\b(?! fights)");
		for (String s : literals(panelSources()))
		{
			assertFalse(s, roll.matcher(s).find());
		}
		for (String s : everything())
		{
			assertFalse(s, roll.matcher(Tips.plain(s)).find());
		}
	}

	@Test
	public void luckIsItsBandOnTheCardAndTheParty()
	{
		final PvmPerformancePanel kill = SidePanelProbe.panel(SidePanelKillCardExamples.araxxorKill());
		assertTrue(SidePanelProbe.drawn(kill.fightTab()).contains("top 19%"));
		// Live: one word and the marker, no band.
		final PvmPerformancePanel live = SidePanelProbe.panel(SidePanelKillCardExamples.araxxorLive());
		for (String s : SidePanelProbe.drawn(live.fightTab()))
		{
			assertFalse(s, s.matches("(top|bottom) \\d+%"));
		}
		final PanelSnapshot.KillCard card = live.shown().fight.card;
		assertTrue(card.luckWord.text, card.luckWord.text.matches("lucky|average|unlucky"));
		// T-247: the band reads in the party row's luck words.
		final PanelSnapshot.PartyTab party = SidePanelParty.party(SidePanelPartyExamples.toa());
		assertTrue(party.rows.get(0).luckWords, party.rows.get(0).luckWords.startsWith("top 12% ("));
	}

	@Test
	public void oneCutOffRuleAtEveryEdge()
	{
		for (int i = 0; i <= 10_000; i++)
		{
			final double p = i / 10_000.0;
			final String band = SidePanelModel.luckText(p);
			assertEquals(p + " " + band, SidePanelModel.luckInk(p) == SidePanelStyle.LUCK_DIM, band.startsWith("bottom "));
			assertEquals(p + " " + band, SidePanelModel.luckInk(p) == SidePanelStyle.LUCK_BRIGHT, band.startsWith("top "));
			assertFalse(band, band.endsWith(" 0%"));
		}
	}

	// ---- tooltips ----

	@Test
	public void everyTooltipIsWrappedHtml()
	{
		final List<String> tips = new ArrayList<>();
		for (PanelSnapshot s : SidePanelProbe.states().values())
		{
			tips.addAll(SidePanelProbe.tips(SidePanelProbe.panel(s, false, false).fightTab()));
		}
		assertTrue(tips.size() > 20);
		for (String t : tips)
		{
			assertTrue(t, t.startsWith("<html>") && t.endsWith("</html>"));
			final String body = t.substring(6, t.length() - 7);
			assertFalse(t, body.contains("<html>") || body.contains("&lt;br"));
			assertFalse(t, Tips.plain(t).matches("(?s).*\\bnull\\b.*"));
			for (String line : body.split("<br>", -1))
			{
				final String plain = Tips.plain(line);
				assertFalse(t, plain.trim().isEmpty());
				assertTrue(plain.length() + ": " + t, plain.length() <= SidePanelStyle.TIP_LINE || !plain.contains(" "));
			}
		}
	}

	@Test
	public void theHelperEscapesWrapsAndIsIdempotent()
	{
		final String t = SidePanelStyle.tip("a < b & c<br>" + "word ".repeat(30).trim());
		assertTrue(t, t.startsWith("<html>a &lt; b &amp; c<br>word"));
		assertEquals(t, SidePanelStyle.tip(t));
		assertEquals(null, SidePanelStyle.tip(" "));
		assertEquals("<html>1 to 2<br>-3 s</html>", SidePanelStyle.tip("1 → 2\n−3 s"));
	}

	// ---- glyphs ----

	@Test
	public void everythingDrawnIsInTheRuneScapeFonts()
	{
		final Font[] fonts = {FontManager.getRunescapeFont(), FontManager.getRunescapeSmallFont(),
			FontManager.getRunescapeBoldFont()};
		final Set<String> missing = new LinkedHashSet<>();
		for (String s : everything())
		{
			final String text = Tips.plain(s);
			for (int i = 0; i < text.length(); i++)
			{
				for (Font f : fonts)
				{
					if (!inFont(f, text.charAt(i)))
					{
						missing.add(String.format("U+%04X in \"%s\" (%s)", (int) text.charAt(i), text, f.getFontName()));
					}
				}
			}
		}
		assertTrue(String.join("\n", missing), missing.isEmpty());
	}

	@Test
	public void theSmoothFontHasThemToo()
	{
		SidePanelStyle.setText(false, true);
		try
		{
			final Font f = SidePanelStyle.Type.SMALL.font();
			for (String s : everything())
			{
				assertEquals(f.getFontName() + ": " + s, -1, f.canDisplayUpTo(Tips.plain(s)));
			}
		}
		finally
		{
			SidePanelStyle.setText(false, false);
		}
	}

	@Test
	public void noPanelLiteralTheFontsLack() throws IOException
	{
		final Font font = FontManager.getRunescapeSmallFont();
		final List<String> found = new ArrayList<>();
		for (String s : literals(panelSources()))
		{
			for (int i = 0; i < s.length(); i++)
			{
				if (!inFont(font, s.charAt(i)))
				{
					found.add(s + String.format(" U+%04X", (int) s.charAt(i)));
				}
			}
		}
		assertTrue(String.join("\n", found), found.isEmpty());
	}

	// ---- helpers ----

	/** A character the font itself has: not one Swing draws from a fallback font (a glyph code past the first slot). */
	static boolean inFont(Font f, char c)
	{
		if (c < 0x20)
		{
			return true;
		}
		final FontRenderContext frc = new FontRenderContext(null, false, false);
		final int code = f.createGlyphVector(frc, String.valueOf(c)).getGlyphCode(0);
		return code >>> 24 == 0 && code != f.getMissingGlyphCode();
	}

	/** Every text the panel draws in every state, and every tooltip. */
	private static List<String> everything()
	{
		final List<String> out = new ArrayList<>();
		for (PanelSnapshot s : SidePanelProbe.states().values())
		{
			final PvmPerformancePanel p = SidePanelProbe.panel(s, false, false);
			out.addAll(SidePanelProbe.drawn(p.fightTab()));
			out.addAll(SidePanelProbe.tips(p.fightTab()));
		}
		out.removeIf(s -> s == null);
		return out;
	}

	/** The string literals in code lines (comments and the drawable map's own replacements left out). */
	private static List<String> literals(List<Path> files) throws IOException
	{
		final Pattern literal = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
		final List<String> out = new ArrayList<>();
		for (Path f : files)
		{
			for (String line : Files.readAllLines(f, StandardCharsets.UTF_8))
			{
				final String code = line.trim();
				if (code.startsWith("//") || code.startsWith("*") || code.startsWith("/*") || code.contains(".replace(\""))
				{
					continue;
				}
				final Matcher m = literal.matcher(line);
				while (m.find())
				{
					out.add(m.group(1).replace("\\\"", "\"").replace("\\\\", "\\"));
				}
			}
		}
		return out;
	}

	private static List<Path> panelSources() throws IOException
	{
		final List<Path> out = new ArrayList<>();
		try (java.util.stream.Stream<Path> walk = Files.list(Paths.get("src/main/java/com/pvmlogs")))
		{
			for (Path f : (Iterable<Path>) walk::iterator)
			{
				final String name = f.getFileName().toString();
				if (name.startsWith("SidePanel") || name.equals("PvmPerformancePanel.java")
					|| name.equals("PanelSnapshot.java"))
				{
					out.add(f);
				}
			}
		}
		return out;
	}
}
