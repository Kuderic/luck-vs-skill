package com.pvmlogs;

import static com.pvmlogs.PanelSnapshot.*;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.BackgroundComponent;
import net.runelite.client.ui.overlay.components.ComponentConstants;

/**
 * T-320, T-326: the DPS meter on the screen, a table: you, alone or with each party member, most DPS first, with their Discord picture, damage, DPS,
 * expected DPS and how far ahead of or behind expected. The rows are the party's ({@link
 * PvmPerformancePanel#table}), on its switch's side. Painted once when those change; a frame only copies the picture.
 * T-328: an OverlayPanel for RuneLite's Overlay color, which OverlayManager hands to those alone; its panel isn't drawn.
 */
class PartyOverlay extends OverlayPanel
{
	static final int PAD = 5;
	/** The boss's health bar, under the title's text. */
	static final int STRIP = 4;

	final PvmPerformancePlugin plugin;
	final LoadoutOverlay.OncePerKey<BufferedImage> picture = new LoadoutOverlay.OncePerKey<>();

	@Inject
	PartyOverlay(PvmPerformancePlugin plugin)
	{
		this.plugin = plugin;
		setPosition(OverlayPosition.TOP_LEFT);
		// Alt and drag an edge, as every OverlayPanel. The names' column takes the width; the text keeps its size.
		setMinimumSize(190);
		// Until RuneLite hands over the player's.
		setPreferredColor(ComponentConstants.STANDARD_BACKGROUND_COLOR);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		// Read once: the plugin's stop clears it on another thread.
		PvmPerformancePanel panel = plugin.panel;
		return panel == null ? null : draw(graphics, panel.table, panel.hitpoints, panel.left);
	}

	Dimension draw(Graphics2D graphics, PartyTab tab, String hitpoints, double left)
	{
		if (tab == null)
		{
			return null;
		}
		BufferedImage image = picture.get(Arrays.asList(tab, hitpoints, left, graphics.getFont(), getPreferredSize(),
			getPreferredColor()), () -> paint(graphics, tab, hitpoints, left, getPreferredSize(), getPreferredColor(), PAD));
		graphics.drawImage(image, 0, 0, null);
		return new Dimension(image.getWidth(), image.getHeight());
	}

	/** A row's cells: name, damage, DPS, expected DPS, and DPS over expected: empty with no luck to measure. */
	static String[] cells(PartyRow r)
	{
		return new String[]{r.name, r.damage, r.rateText, r.expRateText,
			r.luckP >= 0 ? String.format("%+d%%", Math.round(100 * r.rate / r.expRate - 100)) : ""};
	}

	/** The table, on a picture of its own; T-329: with less than {@link #PAD} round a figure, straight on the side panel. */
	static BufferedImage paint(Graphics2D screen, PartyTab tab, String hitpoints, double left, Dimension saved,
		Color ground, int pad)
	{
		List<PartyRow> rows = new ArrayList<>(tab.rows);
		rows.sort(Comparator.comparingDouble(r -> -r.rate));
		List<String[]> lines = new ArrayList<>();
		lines.add(new String[]{"Player", pad < PAD ? "Dmg" : "Damage", "DPS", "Exp", "+/-"});
		rows.forEach(r -> lines.add(cells(r)));
		FontMetrics metrics = screen.getFontMetrics();
		int height = metrics.getHeight() + 4;
		int[] columns = new int[5];
		int width = height;
		for (int c = 0; c < 5; c++)
		{
			for (String[] line : lines)
			{
				columns[c] = Math.max(columns[c], metrics.stringWidth(line[c]) + 2 * pad);
			}
			width += columns[c];
		}
		// The names' column takes what a long title needs, its digits all as wide as a 0 so the table doesn't twitch.
		String clock = hitpoints + tab.clock;
		int names = saved != null ? Math.max((pad < PAD ? 0 : 40) - columns[0], saved.width - width) : Math.max(0,
			metrics.stringWidth(tab.where + tab.side + clock.replaceAll("\\d", "0")) + 4 * pad - width);
		width += names;
		BufferedImage image = new BufferedImage(width, height * (lines.size() + 1) + STRIP, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = pad < PAD ? screen : image.createGraphics();
		g.setRenderingHints(screen.getRenderingHints());
		g.setFont(screen.getFont());
		fill(g, ground.getRGB(), 0, width, image.getHeight());
		// The title: the same colour, nearly opaque, at 0.55 of its brightness (Eric, 2026-12-28: "following the panel color
		// but a darkened shade").
		fill(g, ground.getRGB() | 0xE0000000, 0, width, height + STRIP);
		fill(g, 0x73000000, 0, width, height + STRIP);
		fill(g, 0xFF5A2226, height, left > 0 ? width : 0, STRIP);
		fill(g, 0xFFF04848, height, (int) Math.ceil(width * left), STRIP);
		// One scale for every row's bar and its mark at expected: the largest of them all is the full width. Expected with no
		// mark doesn't count, so in a fight that isn't random the longest bar is full (Eric, 2026-12-28).
		double scale = (width - 2) / rows.stream().mapToDouble(r -> r.luckP < 0 ? r.rate : Math.max(r.rate, r.expRate)).max().getAsDouble();
		int y = metrics.getAscent() + 2;
		String where = LedgerRows.cut(tab.where, metrics::stringWidth, width - 4 * pad - metrics.stringWidth(tab.side + clock));
		text(g, where, pad, y, tab.tint);
		text(g, tab.side, pad + metrics.stringWidth(where), y, -1);
		text(g, clock, width - pad - metrics.stringWidth(clock), y, -1);
		for (int i = 0; i < lines.size(); i++)
		{
			int top = (i + 1) * height + STRIP;
			if (i > 0)
			{
				PartyRow row = rows.get(i - 1);
				fill(g, row.you ? row.colour.getRGB() : 0xFF4A4A4A, top, (int) (scale * row.rate), height - 1);
				if (row.luckP >= 0)
				{
					// See-through, so a figure it stands behind still reads.
					g.setColor(new Color(0x90FFFFFF, true));
					g.fillRect((int) (scale * row.expRate) - 2, top, 2, height - 1);
				}
				// Their Discord picture; their colour where RuneLite has none.
				fill(g, row.colour.getRGB(), top, height - 1, height - 1);
				if (row.avatar != null)
				{
					g.drawImage(scale(row.avatar, height - 1), 0, top, null);
				}
			}
			int right = height + names - pad;
			for (int c = 0; c < 5; c++)
			{
				String cell = c > 0 ? lines.get(i)[c] : LedgerRows.cut(lines.get(i)[0], metrics::stringWidth, columns[0] + names
					- 2 * pad);
				right += columns[c];
				text(g, cell, c == 0 ? height + pad - 1 : right - metrics.stringWidth(cell), top + y, i == 0 ? 0xC0C0C0 : c < 4
					? -1 : (cell.startsWith("-") ? LedgerRows.Colour.COST : LedgerRows.Colour.BETTER).rgb);
			}
		}
		new BackgroundComponent(ground, new Rectangle(width, image.getHeight()), false).render(g);
		g.dispose();
		return image;
	}

	/** A picture scaled to {@code px} square, smoothly. */
	static BufferedImage scale(BufferedImage src, int px)
	{
		BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(src, 0, 0, px, px, null);
		g.dispose();
		return out;
	}

	static void fill(Graphics2D g, int argb, int y, int width, int height)
	{
		g.setColor(new Color(argb, true));
		g.fillRect(0, y, width, height);
	}

	/** Text with the game's shadow, none in the side panel's own font; -1 is white. */
	static void text(Graphics2D g, String text, int x, int y, int rgb)
	{
		if (g.getFont() != SidePanelStyle.Type.SMALL.font)
		{
			g.setColor(Color.BLACK);
			g.drawString(text, x + 1, y + 1);
		}
		g.setColor(new Color(rgb));
		g.drawString(text, x, y);
	}
}
