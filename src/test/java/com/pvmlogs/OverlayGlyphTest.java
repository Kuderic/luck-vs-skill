package com.pvmlogs;

import static org.junit.Assert.assertTrue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.ui.FontManager;
import org.junit.Test;

/**
 * T-202 item 3b: the DPS box draws in the same RuneScape fonts as the side panel (T-201), so it draws no character the
 * fonts lack either: no box. Checked over every string literal in LoadoutOverlay and LedgerRows. T-241: the fight
 * overlay's rows, and the checks over them, are gone.
 */
public class OverlayGlyphTest
{
	@Test
	public void noOverlayLiteralTheFontsLack() throws IOException
	{
		final Pattern literal = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
		final List<String> found = new ArrayList<>();
		int literals = 0;
		for (String name : new String[]{"LoadoutOverlay.java", "LedgerRows.java"})
		{
			final Path f = Paths.get("src/main/java/com/pvmlogs", name);
			int n = 0;
			for (String line : Files.readAllLines(f, StandardCharsets.UTF_8))
			{
				n++;
				final String code = line.trim();
				if (code.startsWith("//") || code.startsWith("*") || code.startsWith("/*"))
				{
					continue;
				}
				final Matcher m = literal.matcher(line);
				while (m.find())
				{
					literals++;
					final String s = unescape(m.group(1));
					for (int i = 0; i < s.length(); i++)
					{
						if (!SidePanelLuckBandTest.inFont(FontManager.getRunescapeSmallFont(), s.charAt(i)))
						{
							found.add(name + ":" + n + String.format(" U+%04X", (int) s.charAt(i)));
						}
					}
				}
			}
		}
		assertTrue(String.join("\n", found), found.isEmpty());
		// T-241: 59 literals once the fight overlay's rows went (was over 100); the floor only proves the files were read.
		assertTrue(String.valueOf(literals), literals > 40);
	}

	// ---- helpers ----

	private static String unescape(String s)
	{
		final StringBuilder out = new StringBuilder();
		for (int i = 0; i < s.length(); i++)
		{
			final char c = s.charAt(i);
			if (c == '\\' && i + 5 < s.length() && s.charAt(i + 1) == 'u')
			{
				out.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
				i += 5;
			}
			else if (c == '\\' && i + 1 < s.length())
			{
				out.append(s.charAt(++i));
			}
			else
			{
				out.append(c);
			}
		}
		return out.toString();
	}
}
