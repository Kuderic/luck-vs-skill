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
import java.util.List;
import javax.inject.Inject;
import net.runelite.client.ui.ClientUI;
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
	/** Either side of a figure (Eric, 2026-12-28: more room); half of it over and under the text. */
	static final int PAD = 6;
	/** RuneLite's edge, two lines: nothing drawn touches it. */
	static final int EDGE = 2;
	/** The boss's health bar, under the title's text. */
	static final int STRIP = 4;

	final PvmPerformancePlugin plugin;
	final LoadoutOverlay.OncePerKey<BufferedImage> picture = new LoadoutOverlay.OncePerKey<>();

	@Inject
	PartyOverlay(PvmPerformancePlugin plugin)
	{
		this.plugin = plugin;
		setPosition(OverlayPosition.TOP_LEFT);
		// Until RuneLite hands over the player's.
		setPreferredColor(ComponentConstants.STANDARD_BACKGROUND_COLOR);
	}

	/**
	 * T-342: what RuneLite saves the meter's place, size and corner under. Never changed: that would lose every player's.
	 * The class's own name, the default, is also Customizable XP Drops', whose overlay can't move, so RuneLite deleted it.
	 */
	@Override
	public String getName()
	{
		return "LuckVsSkillMeter";
	}

	/**
	 * T-356: which edge Alt is dragging, as RuneLite's own {@code OverlayRenderer} tells it, by the cursor: 10 and 11 the
	 * left and the right, 4 to 9 the others.
	 */
	int cursor()
	{
		ClientUI ui = PvmPerformancePanel.instance(plugin, ClientUI.class);
		return ui == null ? 0 : ui.getCurrentCursor().getType();
	}

	/** The height it was dragged to; 190 for none. */
	int height()
	{
		return getPreferredSize() == null ? 190 : getPreferredSize().height;
	}

	/** RuneLite has one for both directions: the width's, unless the height is being dragged. */
	@Override
	public int getMinimumSize()
	{
		return cursor() > 9 ? 190 : 40;
	}

	/**
	 * T-356: Alt and drag an edge, as every OverlayPanel. The names' column takes the width; the height limits the rows. A
	 * drag of the left or right edge leaves the height as it was.
	 */
	@Override
	public void setPreferredSize(Dimension size)
	{
		if (size != null && cursor() > 0)
		{
			// From 190 a pixel more, so never the 190 of before.
			size.setSize(Math.max(190, size.width), cursor() < 10 ? size.height + size.height / 190 : height());
		}
		super.setPreferredSize(size);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		// Read once: the plugin's stop clears it on another thread.
		PvmPerformancePanel panel = plugin.panel;
		// T-361: a member's update since the table was read is on it now, not at the end of the next tick.
		if (panel != null && plugin.getPartyBoard().revision() != panel.revision)
		{
			panel.meter();
		}
		return panel == null ? null : draw(graphics, panel.table, panel.config.overlayPartyTitle() ? panel.hitpoints : null,
			panel.left, panel.config.overlayPartyRows());
	}

	Dimension draw(Graphics2D graphics, PartyTab tab, String hitpoints, double left, int most)
	{
		if (tab == null)
		{
			return null;
		}
		int line = graphics.getFontMetrics(LoadoutOverlay.FontRoles.of(graphics.getFont()).detail).getHeight() + PAD;
		// With one row.
		int least = 3 * EDGE + 2 * line + (hitpoints == null ? 0 : graphics.getFontMetrics().getHeight() + PAD + STRIP);
		// T-356: the lower of the setting's limit (0 for none) and the rows that fit a height dragged to under 190, to the
		// nearest; that or more fits all.
		int shown = Math.min(most > 0 ? most : 99, height() >= 190 ? 99 : Math.max(1, (height() - least + line * 3 / 2) / line));
		BufferedImage image = picture.get(Arrays.asList(tab, hitpoints, left, graphics.getFont(), getPreferredSize(),
			getPreferredColor(), shown), () -> paint(graphics, tab, hitpoints, left, getPreferredSize(), getPreferredColor(), PAD,
			shown));
		// T-333 (Eric, 2026-12-28: "I would like it to expand upwards"): dragged to a spot of its own low on the screen, its
		// box is the lowest row's with the title's room, whose corner RuneLite saves, and the rest stands above the box. T-356:
		// with a height of its own the box is that high, the rows at its bottom, so its edges are where they're dragged. 190 is
		// what every drag before that saved, which had no height.
		int box = getPreferredLocation() != null && getBounds().y > plugin.client.getRealDimensions().height / 2
			? height() == 190 ? least : height() : image.getHeight();
		graphics.drawImage(image, 0, box - image.getHeight(), null);
		return new Dimension(image.getWidth(), box);
	}

	/** A row's cells: name, damage, DPS, expected DPS, and DPS over expected: empty with no luck to measure. */
	static String[] cells(PartyRow r)
	{
		return new String[]{r.name, r.damage, r.rateText, r.expRateText,
			r.luckP >= 0 ? String.format("%+d%%", Math.round(100 * r.rate / r.expRate - 100)) : ""};
	}

	/** The table, on a picture of its own; T-329: with less than {@link #PAD} round a figure, straight on the side panel. */
	static BufferedImage paint(Graphics2D screen, PartyTab tab, String hitpoints, double left, Dimension saved,
		Color ground, int pad, int most)
	{
		List<PartyRow> rows = new ArrayList<>(tab.rows);
		// T-356: the top so many; your own row takes the last place when it would be cut.
		for (int i = rows.size(); i-- > most;)
		{
			rows.remove(rows.get(i).you ? i - 1 : i);
		}
		List<String[]> lines = new ArrayList<>();
		lines.add(new String[]{rows.size() < 2 ? "" : "Player", pad < PAD ? "Dmg" : "Damage", "DPS", "Exp", "+/-"});
		rows.forEach(r -> lines.add(cells(r)));
		// The rows in the DPS box's detail font; the title in the player's own.
		FontMetrics big = screen.getFontMetrics();
		FontMetrics metrics = screen.getFontMetrics(LoadoutOverlay.FontRoles.of(screen.getFont()).detail);
		int gap = Math.max(4, pad);
		int height = metrics.getHeight() + gap;
		// T-354: none with Show boss title off, nor in the side panel.
		int title = hitpoints == null ? 0 : big.getHeight() + gap + STRIP;
		int[] columns = new int[5];
		// Alone with no picture (out of a party): no square, as there's nobody to tell you from.
		int icon = rows.size() < 2 && rows.get(0).avatar == null ? 0 : height;
		int width = icon;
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
		int names = saved != null ? Math.max((pad < PAD ? 0 : 40) - columns[0], saved.width - 2 * EDGE - width) : title == 0 ? 0
			: Math.max(0, big.stringWidth(tab.where + tab.side + clock.replaceAll("\\d", "0")) + 4 * pad - width);
		width += names;
		// As much again as the edge under the last row.
		Rectangle box = new Rectangle(-EDGE, -EDGE, width + 2 * EDGE, height * lines.size() + title + 3 * EDGE);
		BufferedImage image = new BufferedImage(box.width, box.height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = pad < PAD ? screen : image.createGraphics();
		g.setRenderingHints(screen.getRenderingHints());
		g.setFont(screen.getFont());
		g.translate(EDGE, EDGE);
		new BackgroundComponent(ground, box, true).render(g);
		// One scale for every row's bar and its mark at expected: the largest of them all is the full width. Expected with no
		// mark doesn't count, so in a fight that isn't random the longest bar is full (Eric, 2026-12-28).
		double scale = width / rows.stream().mapToDouble(r -> r.luckP < 0 ? r.rate : Math.max(r.rate, r.expRate)).max().getAsDouble();
		int y = big.getAscent() + gap / 2;
		if (title > 0)
		{
			// The title: the same colour, nearly opaque, at 0.55 of its brightness (Eric, 2026-12-28: "following the panel
			// color but a darkened shade").
			fill(g, ground.getRGB() | 0xE0000000, 0, width, title);
			fill(g, 0x73000000, 0, width, title);
			fill(g, 0xFF5A2226, title - STRIP, left > 0 ? width : 0, STRIP);
			fill(g, 0xFFF04848, title - STRIP, (int) Math.ceil(width * left), STRIP);
			String where = LedgerRows.cut(tab.where, big::stringWidth, width - 4 * pad - big.stringWidth(tab.side + clock));
			text(g, where, pad, y, tab.tint);
			text(g, tab.side, pad + big.stringWidth(where), y, -1);
			text(g, clock, width - pad - big.stringWidth(clock), y, -1);
		}
		g.setFont(metrics.getFont());
		y = metrics.getAscent() + gap / 2;
		for (int i = 0; i < lines.size(); i++)
		{
			int top = i * height + title;
			if (i > 0)
			{
				PartyRow row = rows.get(i - 1);
				int bar = (int) (scale * row.rate);
				int mark = row.luckP < 0 ? bar : (int) (scale * row.expRate);
				Color c = row.you ? row.colour : new Color(0x4A4A4A);
				// Eric, 2026-12-28: past expected a lighter shade; short of it, a hint of the row's colour up to the mark, too faint
				// to pass for damage dealt (T-334). Both quieter since T-337, after seeing them in a fight.
				fill(g, bar < mark ? c.getRGB() & 0x1FFFFFFF : SidePanelStyle.towardWhite(c, 0.1).getRGB(), top,
					Math.max(bar, mark), height - 1);
				fill(g, c.getRGB(), top, Math.min(bar, mark), height - 1);
				if (row.luckP >= 0)
				{
					// See-through, so a figure it stands behind still reads.
					g.setColor(new Color(0x90FFFFFF, true));
					g.fillRect(mark - 2, top, 2, height - 1);
				}
				// Their Discord picture; their colour where RuneLite has none.
				fill(g, row.colour.getRGB(), top, icon - 1, height - 1);
				g.drawImage(scale(row.avatar, height - 1), 0, top, null);
			}
			int right = icon + names - pad;
			for (int c = 0; c < 5; c++)
			{
				String cell = c > 0 ? lines.get(i)[c] : LedgerRows.cut(lines.get(i)[0], metrics::stringWidth, columns[0] + names
					- 2 * pad);
				right += columns[c];
				text(g, cell, c == 0 ? icon + pad - 1 : right - metrics.stringWidth(cell), top + y, i == 0 ? 0xC0C0C0 : c < 4
					? -1 : (cell.startsWith("-") ? LedgerRows.Colour.COST : LedgerRows.Colour.BETTER).rgb);
			}
		}
		g.dispose();
		return image;
	}

	/** A picture scaled to {@code px} square, smoothly; with none, nothing on it. */
	static BufferedImage scale(BufferedImage src, int px)
	{
		BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.drawImage(src, 0, 0, px, px, null);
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
