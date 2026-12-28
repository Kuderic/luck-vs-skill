package com.pvmlogs;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * T-318, trial C: the party on the screen as a table of its own: you and each member, most DPS first, with damage, DPS,
 * expected DPS and how far ahead of or behind expected, each with their Discord picture. The rows are the side panel's party ({@link
 * PvmPerformancePanel#meter}), on its switch's side. Painted once when those change; a frame only copies the picture.
 */
class PartyOverlay extends Overlay
{
	static final int PAD = 5;

	final PvmPerformancePlugin plugin;
	final LoadoutOverlay.OncePerKey<BufferedImage> table = new LoadoutOverlay.OncePerKey<>();

	@Inject
	PartyOverlay(PvmPerformancePlugin plugin)
	{
		this.plugin = plugin;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		return draw(graphics, plugin.panel == null ? null : plugin.panel.meter());
	}

	Dimension draw(Graphics2D graphics, PanelSnapshot.PartyTab tab)
	{
		if (tab == null || !tab.sharing || tab.rows.stream().filter(r -> !r.others).count() < 2)
		{
			return null;
		}
		BufferedImage image = table.get(Arrays.asList(tab, graphics.getFont()), () -> paint(graphics, tab));
		graphics.drawImage(image, 0, 0, null);
		return new Dimension(image.getWidth(), image.getHeight());
	}

	/** A row's cells: name, damage, DPS, expected DPS, and DPS over expected; the last two empty where not known. */
	static String[] cells(PanelSnapshot.PartyRow r)
	{
		return new String[]{r.name, r.dmg[0], r.rateText, r.expRateText,
			r.expRate > 0 ? String.format("%+d%%", Math.round(100 * r.rate / r.expRate - 100)) : ""};
	}

	static BufferedImage paint(Graphics2D screen, PanelSnapshot.PartyTab tab)
	{
		List<PanelSnapshot.PartyRow> rows = new ArrayList<>(tab.rows);
		rows.sort(Comparator.comparingDouble(r -> -r.rate));
		List<String[]> lines = new ArrayList<>();
		lines.add(new String[]{"Player", "Damage", "DPS", "Exp", "+/-"});
		rows.forEach(r -> lines.add(cells(r)));
		FontMetrics metrics = screen.getFontMetrics();
		int height = metrics.getHeight() + 4;
		// Each column's right edge; the names' is as wide as the title needs.
		int[] edge = new int[5];
		for (int c = 0; c < 5; c++)
		{
			for (String[] line : lines)
			{
				edge[c] = Math.max(edge[c], metrics.stringWidth(line[c]));
			}
			edge[c] += c == 0 ? PAD + height : edge[c - 1] + 2 * PAD;
		}
		String title = tab.where + tab.side;
		int more = metrics.stringWidth(title + tab.clock) + 4 * PAD - edge[4];
		for (int c = 0; c < 5 && more > 0; c++)
		{
			edge[c] += more;
		}
		int width = edge[4] + PAD;
		BufferedImage image = new BufferedImage(width, height * (lines.size() + 1), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHints(screen.getRenderingHints());
		g.setFont(screen.getFont());
		g.setColor(new Color(0xE0181818, true));
		g.fillRect(0, 0, width, image.getHeight());
		g.setColor(new Color(0x3C4654));
		g.fillRect(0, 0, width, height);
		int y = metrics.getAscent() + 2;
		text(g, title, PAD, y, Color.WHITE);
		text(g, tab.clock, width - PAD - metrics.stringWidth(tab.clock), y, Color.WHITE);
		for (int i = 0; i < lines.size(); i++)
		{
			y += height;
			PanelSnapshot.PartyRow row = i == 0 ? null : rows.get(i - 1);
			if (row != null)
			{
				g.setColor(new Color(row.you ? 0x2E6496 : 0x4A4A4A));
				g.fillRect(0, (i + 1) * height, (int) (width * row.rate / rows.get(0).rate), height - 1);
				// Their Discord picture, as the side panel has it; their colour there where RuneLite has none.
				g.setColor(row.colour);
				g.fillRect(0, (i + 1) * height, height - 1, height - 1);
				if (row.avatar != null)
				{
					g.drawImage(SidePanelPartyMeter.scale(row.avatar, height - 1), 0, (i + 1) * height, null);
				}
			}
			for (int c = 0; c < 5; c++)
			{
				String cell = lines.get(i)[c];
				text(g, cell, c == 0 ? height + PAD - 1 : edge[c] - metrics.stringWidth(cell), y, row == null ? Color.LIGHT_GRAY : c < 4
					? Color.WHITE : new Color((cell.startsWith("-") ? LedgerRows.Colour.COST : LedgerRows.Colour.BETTER).rgb));
			}
		}
		g.dispose();
		return image;
	}

	static void text(Graphics2D g, String text, int x, int y, Color colour)
	{
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, y + 1);
		g.setColor(colour);
		g.drawString(text, x, y);
	}
}
