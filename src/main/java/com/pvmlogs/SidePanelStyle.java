package com.pvmlogs;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Transparency;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The side panel's colours, type and sizes, from {@code claude/specs/side-panel-design.md}
 * section 2 (T-031). Every label and value uses one of these; nothing in the
 * panel picks a colour of its own.
 */
final class SidePanelStyle
{
	/** T-253: the panel's longer words, from {@code words.properties}: the same text, read once. */
	static final Properties WORDS = new Properties();

	static
	{
		try (Reader r = new InputStreamReader(SidePanelStyle.class.getResourceAsStream("words.properties"),
			StandardCharsets.UTF_8))
		{
			WORDS.load(r);
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e);
		}
	}

	/** T-201: what the RuneScape fonts can't draw, and what's drawn instead, in pairs, in order. */
	static final String[] GLYPHS = w("glyphs").split("\\|", -1);

	/** A word from {@code words.properties}, its {@code %s} filled in. */
	static String w(String key, Object... args)
	{
		String s = WORDS.getProperty(key);
		return args.length == 0 ? s : String.format(Locale.ENGLISH, s, args);
	}

	SidePanelStyle()
	{
	}

	// ---- text colours (spec section 2, "Colour") ----
	static final Color VALUE = Color.WHITE;
	static final Color BODY = ColorScheme.TEXT_COLOR;
	static final Color SECONDARY = ColorScheme.LIGHT_GRAY_COLOR;
	/** New (spec): the least important hints. Not on selected rows: use Secondary there. */
	static final Color MUTED = new Color(0x909090);
	static final Color WARNING = new Color(LedgerRows.Colour.WARNING.rgb);
	static final Color DEAD = new Color(LedgerRows.Colour.DEAD.rgb);

	// ---- fills ----
	static final Color PANEL = ColorScheme.DARK_GRAY_COLOR;
	static final Color CARD = ColorScheme.DARKER_GRAY_COLOR;
	static final Color TRACK = new Color(0x3A3A3A);
	static final Color UNSCORED = ColorScheme.MEDIUM_GRAY_COLOR;
	static final Color NOTE_CARD = new Color(0x232A30);
	static final Color WARNING_FILL = new Color(0x33330F);
	static final Color WARNING_EDGE = new Color(0x66661E);

	// ---- damage sources: what dealt it, never good or bad ----
	static final Color MELEE = new Color(0xE06C75);
	static final Color RANGED = new Color(0x8BD45A);
	static final Color MAGIC = new Color(0x6E9BFF);
	/** T-188: luck's own colour on the kill card and in its words, always: violet, apart from skill's. */
	static final Color LUCK = new Color(0xB48CFF);
	/**
	 * T-194 (Eric, 2026-11-09: "ok lets do your idea"): luck's violet in three strengths by roll, so a lucky or unlucky
	 * roll shows at a glance in a column, never in skill's colours (gold and green are S and A, orange is ticks lost).
	 * They differ in lightness, not only hue. Text alone, on the card's #1E1E1E and the tiles' #282828: dim 5.6 and 5.0,
	 * {@link #LUCK} 6.5 and 5.7, bright 10.9 and 9.7.
	 */
	static final Color LUCK_DIM = new Color(0x9A92AE);
	static final Color LUCK_BRIGHT = new Color(0xDCC8FF);
	/** T-196: the card's 1 to 100 track, its three stretches in luck's three strengths, lighter at each step. */
	static final Color LUCK_TRACK_DIM = new Color(0x3D3550);
	static final Color LUCK_TRACK_NORMAL = new Color(0x6C58A0);
	static final Color LUCK_TRACK_BRIGHT = LUCK;
	/**
	 * T-207 (Eric: "It's not clear that you can click dmg luck skill to change the graphs"): a segmented control's track,
	 * its chosen pill, and a pill under the mouse.
	 */
	static final Color SEGMENT_TRACK = new Color(0x2A2A2A);
	static final Color SEGMENT_ON = new Color(0x4C4C4C);
	static final Color SEGMENT_HOVER = new Color(0x3A3A3A);
	/** T-196: the card's rule between its blocks, on the card's ground. */
	static final Color DIVIDER_ON_CARD = new Color(0x3C3C3C);

	// ---- sizes (spec section 2, "Layout") ----
	/** The sidebar's 242 px less a 6 px border each side and the 17 px scrollbar. */
	static final int CONTENT_WIDTH = 213;
	static final int SIDE_BORDER = 6;
	static final int BLOCK_GAP = 6;
	static final int ROW_GAP = 2;
	static final int CARD_PAD_V = 6;
	static final int CARD_PAD_H = 7;
	static final int TILE_EDGE = 2;

	/** T-346: the colour of what dealt damage beside the weapons, from {@code words.properties}: pink for a kind without one. */
	static Color dealt(String kind)
	{
		return Color.decode(WORDS.getProperty("dealt." + kind, "#E6A0D4"));
	}

	/** A colour mixed {@code share} of the way toward white: a special's colour from its style's (spec section 2). */
	static Color towardWhite(Color c, double share)
	{
		return new Color((int) Math.round(c.getRed() + (255 - c.getRed()) * share),
			(int) Math.round(c.getGreen() + (255 - c.getGreen()) * share),
			(int) Math.round(c.getBlue() + (255 - c.getBlue()) * share));
	}

	/**
	 * Which of the four type roles a text is in (spec section 2, "Type"). T-325: one look, a new install's since T-231:
	 * the clock in RuneScape Bold, the rest in the system's font (T-053). Made once.
	 */
	enum Type
	{
		/** RuneScape Bold at 32, a whole multiple of the font's own size, so it stays crisp: the fight's clock. */
		CLOCK(FontManager.getRunescapeBoldFont().deriveFont(32f)),
		/** Names, section titles, tile values, totals. */
		TITLE(new Font(FAMILY, Font.BOLD, 14)),
		/** Row names. */
		BODY(new Font(FAMILY, Font.PLAIN, 14)),
		/** Sub-rows, hints, legends, dates. */
		SMALL(new Font(FAMILY, Font.PLAIN, 12));

		final Font font;
		/** With fractional advances, the same at every scale: rounded ones cut a value laid out at 100% when drawn at 150%. */
		final FontMetrics metrics;
		final int lineHeight;

		Type(Font font)
		{
			this.font = font;
			Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
			g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			metrics = g.getFontMetrics(font);
			g.dispose();
			// The clock's digits stand closer than its font's own line.
			lineHeight = font.getSize() == 32 ? 26 : metrics.getAscent() + metrics.getDescent();
		}
	}

	/** Segoe UI where Windows has it, else Java's sans serif (T-053). */
	static final String FAMILY = family(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(
		Locale.ENGLISH));

	static String family(String[] installed)
	{
		return Arrays.asList(installed).contains("Segoe UI") ? "Segoe UI" : Font.SANS_SERIF;
	}

	/** The desktop's own text hints (ClearType on Windows), or null where it gives none; tests set their own. */
	static Object desktopHints = Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");

	/**
	 * Before drawing text (T-053): the desktop's own text hints where it gives them, else subpixel smoothing; on a surface
	 * with alpha, where subpixel text draws coloured fringes, plain greyscale smoothing.
	 */
	static void textHints(Graphics2D g)
	{
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
		if (desktopHints instanceof Map)
		{
			g.addRenderingHints((Map<?, ?>) desktopHints);
		}
		if (g.getDeviceConfiguration().getColorModel().getTransparency() != Transparency.OPAQUE)
		{
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		}
		// Drawn with the fractional advances it was measured with.
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
	}

	/** T-198: a tooltip's line length, in characters, before it breaks. */
	static final int TIP_LINE = 56;

	/**
	 * T-201 (Eric: "The tooltip here is massive long and has a &lt;br&gt; in it with no actual working line breaks"): the
	 * panel's one way to make a tooltip, which every {@code setToolTipText}, {@code setTip} and {@code setTooltip} in the
	 * panel goes through. Its lines (split at {@code <br>} or a newline; an {@code <html>} around it is taken off) are
	 * made {@link #drawable}, escaped ({@code &}, {@code <}, {@code >}), broken at spaces into lines of at most
	 * {@link #TIP_LINE} characters, and wrapped in {@code <html>}. The width is fixed in characters: RuneLite draws a
	 * tooltip in its look and feel's default font (the RuneScape font, {@code RuneLiteLAF}'s {@code defaultFont}),
	 * so 56 characters is at most about 330 px. The same tip
	 * again gives the same text (it's idempotent), and null or blank gives null.
	 */
	static String tip(String tip)
	{
		if (tip == null)
		{
			return null;
		}
		String body = tip.trim();
		if (body.startsWith("<html>"))
		{
			body = body.substring(6);
		}
		body = body.replace("</html>", "").replace("\n", "<br>");
		StringBuilder out = new StringBuilder("<html>");
		int lines = 0;
		for (String paragraph : body.split("<br>", -1))
		{
			String text = drawable(unescape(paragraph)).trim();
			if (text.isEmpty() || "null".equals(text))
			{
				continue;
			}
			if (lines > 0)
			{
				out.append("<br>");
			}
			int line = 0;
			for (String word : text.split(" "))
			{
				if (word.isEmpty())
				{
					continue;
				}
				int len = word.length();
				if (line > 0 && line + 1 + len > TIP_LINE)
				{
					out.append("<br>");
					line = 0;
				}
				else if (line > 0)
				{
					out.append(' ');
					line++;
				}
				out.append(escape(word));
				line += len;
			}
			lines++;
		}
		return lines == 0 ? null : out.append("</html>").toString();
	}

	static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	static String unescape(String s)
	{
		return s.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
	}

	/**
	 * T-201 (Eric: "an empty yellow box beside Fastest with average luck"): a text as the panel's fonts can draw it. The
	 * RuneScape fonts have only a few characters past Latin-1; Swing draws the rest from a fallback font, or as a box
	 * on a client with none (the Orchestrator's measure on RuneLite 1.13.6). So the minus sign and the dash become the
	 * hyphen, an arrow becomes "to", and so on. The panel's own literals use these already; this catches any that
	 * come from elsewhere ({@code LedgerRows}' rows). The gold star ({@code SidePanelText.STAR}) is painted, never
	 * drawn, so it's kept for the text that paints it.
	 */
	static String drawable(String s)
	{
		if (s == null)
		{
			return null;
		}
		boolean plain = true;
		for (int i = 0; i < s.length() && plain; i++)
		{
			plain = s.charAt(i) < '\u2010';
		}
		if (plain)
		{
			return s;
		}
		for (int i = 0; i < GLYPHS.length; i += 2)
		{
			s = s.replace(GLYPHS[i], GLYPHS[i + 1]);
		}
		return s;
	}
}
