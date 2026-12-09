package com.pvmlogs;

import com.pvmlogs.PanelSnapshot.KillCard;
import com.pvmlogs.PanelSnapshot.Text;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;

/**
 * T-188 (Eric, 2026-11-09: "let's choose A for all of them"): the kill card in place of the Fight tab's title and four
 * tiles, drawn as the design canvas has it. Painted, not laid out: its height is fixed by its state and rows
 * ({@link KillCard#structure()}), so a value changing repaints it and never asks for layout (T-046). The boss icon
 * arrives later and repaints its box. Swing's thread only.
 */
final class SidePanelKillCard extends JComponent
{
	// The bands, px at 1×, from the canvas (225 px wide, RuneScape's fonts).
	static final int EDGE = SidePanelStyle.TILE_EDGE;
	static final int PAD_TOP = 6;
	static final int PAD_X = 7;
	static final int PAD_BOTTOM = 7;
	static final int ICON = 22;
	static final int GAP = 8;
	static final int TILE_GAP = 4;
	static final int TILE_PAD_TOP = 4;
	static final int TILE_PAD_BOTTOM = 5;

	/** Measures a tip's width before the card has a graphics of its own: the RuneScape fonts' metrics are fixed. */
	private static final Graphics2D MEASURE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();

	private KillCard card;
	private final SidePanelIcons icons;
	/** T-196: where the blocks and the speed track were drawn, for their tooltips. */
	private final Rectangle speedBox = new Rectangle();
	private final Rectangle playBox = new Rectangle();
	private final Rectangle luckBox = new Rectangle();
	/** T-199: the DPS line's box. */
	private final Rectangle dpsBox = new Rectangle();
	/** T-199: the luck track's marker as painted last, for its test; -1 for none. */
	int markerX = -1;
	/** T-207: where Luck's track and Skill's live cells are painted (their bars' top, in the card), for tests; -1 if not. */
	int trackY = -1;

	/** T-207: the Luck and Skill tiles' boxes, for tests. */
	Rectangle luckBox()
	{
		return new Rectangle(luckBox);
	}

	Rectangle playBox()
	{
		return new Rectangle(playBox);
	}

	int cellsY = -1;
	/** T-214: the live cells as last painted, oldest first, null for an empty outline; empty for none. */
	List<Color> cells = java.util.Collections.emptyList();
	/** T-207: the bars' left edge and width, the same in both tiles, for tests. */
	int trackX = -1;
	int cellsX = -1;
	/** The height last measured, and for which card and text mode: measuring lays the card out without painting it. */
	private KillCard measured;
	private int measuredFor = Integer.MIN_VALUE;
	private int measuredHeight;
	private int paints;

	SidePanelKillCard(KillCard card, SidePanelIcons icons)
	{
		this.icons = icons == null ? SidePanelIcons.NONE : icons;
		setOpaque(false);
		// Registers the card for tooltips; the text is per tile (getToolTipText(MouseEvent)).
		setToolTipText("");
		set(card);
	}

	/**
	 * The next snapshot's card, same structure: repainted in place, never laid out. The one exception is a tip that
	 * takes another line, which only a kill's own snapshot changes.
	 */
	void set(KillCard c)
	{
		final int before = card == null ? -1 : height();
		card = c;
		if (before >= 0 && before != height())
		{
			revalidate();
		}
		if (c.icon != SidePanelBossIcons.NONE)
		{
			SidePanelBossIcons.load(c.icon, this::repaint);
		}
		repaint();
	}

	KillCard card()
	{
		return card;
	}

	/** Paints so far, for tests. */
	int paints()
	{
		return paints;
	}

	// ---- the height, from the state and the type's line heights ----

	private static int small()
	{
		return SidePanelStyle.Type.SMALL.lineHeight();
	}

	private static int title()
	{
		return SidePanelStyle.Type.TITLE.lineHeight();
	}

	/** The big figure's line: the clock's font, its line cut to the digits' height as the canvas has it. */
	private static int big()
	{
		return SidePanelStyle.Type.CLOCK.lineHeight() - 4;
	}

	static int headerHeight()
	{
		return Math.max(ICON, title() + 2 + small());
	}

	/** T-196: the card's height: its layout run without painting, at the panel's content width. */
	static int height(KillCard c)
	{
		final Graphics2D g = (Graphics2D) MEASURE.create();
		try
		{
			// Nothing drawn: an empty clip.
			g.setClip(0, 0, 0, 0);
			return new SidePanelKillCard.Layout(g, c, SidePanelStyle.CONTENT_WIDTH, false, null).run();
		}
		finally
		{
			g.dispose();
		}
	}

	/** T-198: the card's blocks by their names, top to bottom, for tests. */
	static List<String> blocks(KillCard c)
	{
		final Graphics2D g = (Graphics2D) MEASURE.create();
		try
		{
			g.setClip(0, 0, 0, 0);
			final Layout layout = new Layout(g, c, SidePanelStyle.CONTENT_WIDTH, false, null);
			layout.labels = new ArrayList<>(4);
			layout.run();
			return layout.labels;
		}
		finally
		{
			g.dispose();
		}
	}

	/** T-201: every text this card draws, settled (no die rolling), for the font test. */
	static List<String> drawnTexts(KillCard c)
	{
		final Graphics2D g = (Graphics2D) MEASURE.create();
		try
		{
			g.setClip(0, 0, 0, 0);
			final Layout layout = new Layout(g, c, SidePanelStyle.CONTENT_WIDTH, false, null);
			layout.drawn = new ArrayList<>();
			layout.run();
			return layout.drawn;
		}
		finally
		{
			g.dispose();
		}
	}

	/** This card's height, measured once per card and text mode. */
	private int height()
	{
		final int mode = SidePanelStyle.Type.SMALL.lineHeight() * 1000 + SidePanelStyle.Type.CLOCK.lineHeight();
		if (measured != card || measuredFor != mode)
		{
			measured = card;
			measuredFor = mode;
			measuredHeight = height(card);
		}
		return measuredHeight;
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(SidePanelStyle.CONTENT_WIDTH, height());
	}

	@Override
	public Dimension getMinimumSize()
	{
		return new Dimension(0, height());
	}

	@Override
	public Dimension getMaximumSize()
	{
		return new Dimension(Integer.MAX_VALUE, height());
	}

	// ---- tooltips ----

	@Override
	public String getToolTipText(MouseEvent e)
	{
		final KillCard c = card;
		if (speedBox.contains(e.getPoint()))
		{
			return c.live ? SidePanelStyle.wrapTip("Fight time so far.") : null;
		}
		if (playBox.contains(e.getPoint()))
		{
			return SidePanelStyle.wrapTip(c.skillTip);
		}
		if (luckBox.contains(e.getPoint()))
		{
			return SidePanelStyle.wrapTip(c.luckTip);
		}
		if (dpsBox.contains(e.getPoint()))
		{
			return SidePanelStyle.wrapTip(c.dpsTip);
		}
		return null;
	}

	// ---- painting ----

	@Override
	protected void paintComponent(Graphics g0)
	{
		final Graphics2D g = (Graphics2D) g0.create();
		SidePanelStyle.textHints(g);
		try
		{
			markerX = -1;
			trackY = -1;
			cellsY = -1;
			trackX = -1;
			cellsX = -1;
			cells = java.util.Collections.emptyList();
			paintCard(g);
		}
		finally
		{
			g.dispose();
		}
		paints++;
	}

	private void paintCard(Graphics2D g)
	{
		new Layout(g, card, getWidth(), true, this).run();
	}

	// ---- T-189: the kill-end moment ----

	// ---- T-196: the blocks, laid out once to measure and again to paint ----

	/**
	 * T-196: the card top to bottom. Run without painting (an empty clip, no owner) it measures the height; run on the
	 * card it paints and notes where the blocks are for their tooltips. One routine, so the two can't disagree.
	 */
	static final class Layout
	{
		static final int RULE_ABOVE = 7;
		static final int RULE_BELOW = 6;
		static final int LINE = 3;
		/** T-207: Luck's track and Skill's live cells, the same height at the same y in their tiles. */
		static final int TRACK_H = 6;
		static final int STRIP_H = TRACK_H;
		/** T-207: the bars' row in a tile: the bar, and the marker standing 2 px above and below it. */
		static final int BAR_ROW = TRACK_H + 4;

		private final Graphics2D g;
		private final KillCard c;
		private final int w;
		private final boolean paint;
		private final SidePanelKillCard owner;
		private final int left;
		private final int right;
		private int y;
		/** The blocks' names as they're laid out, for tests; null otherwise. */
		List<String> labels;
		/** T-201: the texts drawn, for {@link #drawnTexts}; null otherwise. */
		List<String> drawn;

		Layout(Graphics2D g, KillCard c, int w, boolean paint, SidePanelKillCard owner)
		{
			this.g = g;
			this.c = c;
			this.w = w;
			this.paint = paint;
			this.owner = owner;
			left = PAD_X;
			right = w - PAD_X;
		}

		private int room()
		{
			return right - left;
		}

		int run()
		{
			y = EDGE + PAD_TOP;
			if (paint)
			{
				g.setColor(SidePanelStyle.CARD);
				g.fillRect(0, 0, w, 10_000);
				g.setColor(c.tint);
				g.fillRect(0, 0, w, EDGE);
			}
			header();
			rule();
			tiles();
			return y + PAD_BOTTOM;
		}

		private void rule()
		{
			y += RULE_ABOVE;
			if (paint)
			{
				g.setColor(SidePanelStyle.DIVIDER_ON_CARD);
				g.fillRect(left, y, room(), 1);
			}
			y += 1 + RULE_BELOW;
		}

		private int text(Text t, int x, int top, int room)
		{
			if (drawn != null && !t.text.isEmpty())
			{
				// T-207: as drawn, cut with "…" where it doesn't fit, so a test sees what the card shows.
				final FontMetrics fm = g.getFontMetrics(t.type.font());
				drawn.add(room <= 0 ? "" : LedgerRows.cut(t.text, fm::stringWidth, room));
			}
			return paint ? draw(g, t, x, top, room) : Math.min(room, width(g, t.type, t.text));
		}

		private int textRight(Text t, int r, int top, int room)
		{
			final int tw = Math.min(room, width(g, t.type, t.text));
			text(t, r - tw, top, tw);
			return tw;
		}

		// ---- the header ----

		private void header()
		{
			final int nameX = left + ICON + 6;
			if (paint && c.icon != SidePanelBossIcons.NONE)
			{
				SidePanelBossIcons.draw(g, c.icon, left, y + (headerHeight() - ICON) / 2, ICON);
			}
			int cornerW = 0;
			if (c.live)
			{
				final int tw = width(g, SidePanelStyle.Type.SMALL, c.corner);
				textRight(Text.small(c.corner, SidePanelStyle.SECONDARY), right, y, w);
				if (paint)
				{
					g.setColor(SidePanelStyle.DEAD);
					g.fillRect(right - tw - 9, y + small() / 2 - 2, 5, 5);
				}
				cornerW = tw + 10;
			}
			else if (!c.corner.isEmpty())
			{
				cornerW = width(g, SidePanelStyle.Type.SMALL, c.corner) + 6;
				textRight(Text.small(c.corner, SidePanelStyle.SECONDARY), right, y, w);
			}
			text(Text.title(c.boss, c.tint), nameX, y, right - cornerW - nameX);
			text(Text.small(fitted(g, c.sub, c.subShort, right - nameX), SidePanelStyle.SECONDARY), nameX, y + title() + 2,
				right - nameX);
			y += headerHeight();
		}

		// ---- T-198: three tiles, glance first, words on hover ----

		static final int TILE_GAP_X = 4;
		static final int TILE_PAD = 5;

		/** The tiles' value line: the clock's figure, and room around a chip. */
		static int valueLine()
		{
			return big() + 4;
		}

		/**
		 * T-207 (Eric: "the bar that shows up in the skill card at the top doesn't line up vertically with luck"): the two
		 * tiles mirror line for line, the same height live and after the kill: the name; the value line; a small line
		 * (luck's seconds / the time Skill lost); the bars' row (Luck's track / Skill's live cells, T-214).
		 */
		static int tileHeight()
		{
			return TILE_PAD_TOP + small() + 2 + valueLine() + 2 + small() + 3 + BAR_ROW + TILE_PAD_BOTTOM;
		}

		/** T-207: a tile's rows below its name, from the value line's top. */
		static int secondsTop(int valueTop)
		{
			return valueTop + valueLine() + 2;
		}

		static int barRowTop(int valueTop)
		{
			return secondsTop(valueTop) + small() + 3;
		}

		/**
		 * Time across the card (the clock wants the room), then Skill and Luck side by side: each a word, a number with
		 * its scale and one short line.
		 */
		private void tiles()
		{
			timeRow();
			y += 6;
			final int tileW = (room() - TILE_GAP_X) / 2;
			final int h = tileHeight();
			// T-201 (Eric: "Re-order it to be luck and then skill"): Luck on the left, Skill on the right, as the name reads.
			final Rectangle luck = new Rectangle(left, y, tileW, h);
			final Rectangle skill = new Rectangle(left + tileW + TILE_GAP_X, y, right - left - tileW - TILE_GAP_X, h);
			if (owner != null)
			{
				owner.playBox.setBounds(skill);
				owner.luckBox.setBounds(luck);
			}
			luckTile(luck);
			skillTile(skill);
			y += h;
			dpsLine();
		}

		/**
		 * T-199: the old DPS tile as one line under the tiles, {@code DPS 5.9 · exp 5.3}: labels muted, numbers bright;
		 * always there, so the card's height never changes as the figures arrive.
		 */
		private void dpsLine()
		{
			y += 4;
			final int top = y;
			if (labels != null)
			{
				labels.add("DPS");
			}
			int x = left + TILE_PAD;
			final int end = right;
			x += text(Text.small("DPS ", SidePanelStyle.SECONDARY), x, y, end - x);
			x += text(Text.small(c.dps == null ? LedgerRows.UNKNOWN : c.dps, SidePanelStyle.VALUE), x, y, end - x);
			if (c.expDps != null)
			{
				x += text(Text.small(" \u00b7 exp ", SidePanelStyle.SECONDARY), x, y, end - x);
				text(Text.small(c.expDps, SidePanelStyle.BODY), x, y, end - x);
			}
			y += small();
			if (owner != null)
			{
				owner.dpsBox.setBounds(0, top - 2, w, y - top + 4);
			}
		}

		/** Time: the clock, large (T-238: no usual, no PB chip). */
		private void timeRow()
		{
			final int top = y;
			text(new Text(c.clock, SidePanelStyle.VALUE, SidePanelStyle.Type.CLOCK), left - 1, y - 2, room());
			y += big();
			if (owner != null)
			{
				owner.speedBox.setBounds(0, top, w, y - top);
			}
		}

		/** A tile's ground and its one-word name; returns the value line's top. */
		private int tile(Rectangle r, String name)
		{
			if (paint)
			{
				g.setColor(SidePanelStyle.PANEL);
				g.fillRect(r.x, r.y, r.width, r.height);
			}
			if (labels != null)
			{
				labels.add(name);
			}
			text(Text.small(name, SidePanelStyle.SECONDARY), r.x + TILE_PAD, r.y + TILE_PAD_TOP, r.width - 2 * TILE_PAD);
			return r.y + TILE_PAD_TOP + small() + 2;
		}

		/** Skill: the share of a perfect fight (T-238: no grade chip); the time lost under it, orange. */
		private void skillTile(Rectangle r)
		{
			final int top = tile(r, "Skill");
			final int x0 = r.x + TILE_PAD;
			final int room = r.width - 2 * TILE_PAD;
			final int x = x0;
			if (c.skill != null)
			{
				// T-201: live and after the kill the same kind of number, the Skill score (live without avoidable eating).
				text(Text.title(c.skill, SidePanelStyle.VALUE), x, top + (valueLine() - title()) / 2, x0 + room - x);
			}
			// T-207: line 2, the time lost, level with luck's seconds.
			final Text bottom = c.lost != null ? Text.small(c.lost, SidePanelStyle.COST)
				: c.skill != null ? Text.small("±0 s", SidePanelStyle.MUTED) : Text.NONE;
			text(bottom, x0, secondsTop(top), room);
			// Line 3, live: your last 10 attacks, level with Luck's track; after the kill, nothing under Skill.
			if (c.live && c.attacks != null)
			{
				cells(x0, barRowTop(top) + 2, room);
			}
		}

		/**
		 * Luck: T-201 (Eric's pick, "Top x% everywhere"): its band ({@code top 19%}, {@code average}, {@code bottom 20%})
		 * in its strength, luck's time beside it, the track in its three strengths under it with the kill marked; live, one
		 * word and the marker where luck so far sits, no number.
		 */
		private void luckTile(Rectangle r)
		{
			final int top = tile(r, "Luck");
			final int x = r.x + TILE_PAD;
			final int room = r.width - 2 * TILE_PAD;
			if (paint)
			{
				die(g, r.x + r.width - TILE_PAD - 9, r.y + TILE_PAD_TOP + (small() - 11) / 2, 9, 11, SidePanelStyle.LUCK);
			}
			if (c.live || c.rolled <= 0)
			{
				// Live: the die still rolling, and its word so far; nothing on line 2 (Skill's time lost is beside it).
				final Text word = c.luckWord.text.isEmpty() ? Text.small("rolling", SidePanelStyle.SECONDARY) : c.luckWord;
				text(word, x, top + (valueLine() - lineHeight(word.type)) / 2, room);
				// T-199: the track, marked where luck so far sits, in its strength; no number. T-207: on line 3.
				if (c.live && !Double.isNaN(c.luckP))
				{
					track(x, barRowTop(top) + 2, room, c.luckP, SidePanelModel.luckInk(c.luckP));
				}
				return;
			}
			final double at = c.luckP;
			text(Text.title(LedgerRows.band(at), SidePanelModel.luckInk(c.luckP)), x, top + (valueLine() - title()) / 2, room);
			// T-207 (Eric: "the luck card at the top says -2…"): luck's seconds on a line of their own, level with Skill's
			// time lost, so the band and the seconds each have the tile's width.
			if (c.luckTime != null)
			{
				text(Text.small(c.luckTime, SidePanelStyle.LUCK), x, secondsTop(top), room);
			}
			track(x, barRowTop(top) + 2, room, at, SidePanelStyle.VALUE);
		}

		/**
		 * The track in luck's three strengths across the tile (the bottom quarter dim, the middle half, the top quarter
		 * bright, as the curve has them), {@code at} (a percentile) marked in {@code marker}. T-201: no "1" and "100"
		 * ends: they were the roll's scale.
		 */
		private void track(int x, int ty, int room, double at, Color marker)
		{
			final int tx = x;
			final int tw = room;
			if (paint && tw > 4)
			{
				final int a = tx + (int) Math.round(0.25 * tw);
				final int b = tx + (int) Math.round(0.75 * tw);
				g.setColor(SidePanelStyle.LUCK_TRACK_DIM);
				g.fillRect(tx, ty, a - tx, TRACK_H);
				g.setColor(SidePanelStyle.LUCK_TRACK_NORMAL);
				g.fillRect(a, ty, b - a, TRACK_H);
				g.setColor(SidePanelStyle.LUCK_TRACK_BRIGHT);
				g.fillRect(b, ty, tx + tw - b, TRACK_H);
				final int mx = tx + (int) Math.round(Math.max(0, Math.min(1, at)) * (tw - 2));
				g.setColor(marker);
				g.fillRect(mx, ty - 2, 2, TRACK_H + 4);
				if (owner != null)
				{
					owner.markerX = mx;
					owner.trackY = ty;
					owner.trackX = tx;
				}
			}
		}

		/** T-214: the gap between two cells. */
		static final int CELL_GAP = 2;

		/**
		 * T-214 (Eric's pick, A): live, your last {@link KillCard#CELLS} attacks as cells across Skill's tile ({@code x},
		 * {@code width}) at {@code y}, newest on the right, level with Luck's track and as tall: blue-grey on time, light
		 * orange a tick late, orange 2 or more, so a 1-tick slip is a whole cell. Fewer attacks so far: empty outlines
		 * for the rest, filling from the left.
		 */
		private void cells(int sx, int y, int sw)
		{
			final int n = KillCard.CELLS;
			final int[] a = c.attacks;
			final List<Color> painted = new ArrayList<>(n);
			for (int i = 0; i < n; i++)
			{
				final int x0 = sx + i * (sw + CELL_GAP) / n;
				final int x1 = sx + (i + 1) * (sw + CELL_GAP) / n - CELL_GAP;
				final Color fill = i < a.length ? cellColour(a[i]) : null;
				painted.add(fill);
				if (!paint)
				{
					continue;
				}
				if (fill == null)
				{
					g.setColor(SidePanelStyle.CELL_EMPTY);
					g.drawRect(x0, y, x1 - x0 - 1, STRIP_H - 1);
				}
				else
				{
					g.setColor(fill);
					g.fillRect(x0, y, x1 - x0, STRIP_H);
				}
			}
			if (owner != null)
			{
				owner.cellsY = y;
				owner.cellsX = sx;
				owner.cells = painted;
			}
		}

		/** T-214: a cell's colour by its attack's delay in ticks. */
		static Color cellColour(int ticksLate)
		{
			return ticksLate <= 0 ? SidePanelStyle.KEPT : ticksLate == 1 ? SidePanelStyle.LATE_ONE : SidePanelStyle.COST;
		}

	}

	// ---- shapes ----

	/** A die, outlined in its colour: an eight-sided one, as the canvas draws it. */
	static void die(Graphics2D g, int x, int y, int w, int h, Color colour)
	{
		g.setColor(colour);
		final int mx = x + w / 2;
		final int my = y + h * 7 / 18;
		final int[] px = {mx, x + w - 1, mx, x};
		final int[] py = {y, my, y + h - 1, my};
		g.drawPolygon(px, py, 4);
		final int cy = y + h * 10 / 18;
		g.drawLine(x, my, mx, cy);
		g.drawLine(mx, cy, x + w - 1, my);
		g.drawLine(mx, cy, mx, y + h - 1);
	}

	// ---- text ----

	private static int lineHeight(SidePanelStyle.Type t)
	{
		return t == SidePanelStyle.Type.CLOCK ? big() : t.lineHeight();
	}

	private static int width(Graphics2D g, SidePanelStyle.Type t, String s)
	{
		return g.getFontMetrics(t.font()).stringWidth(s);
	}

	/** Draws a text with its line's top at {@code top}, cut with "…" to {@code room}; returns the width drawn. */
	private static int draw(Graphics2D g, Text t, int x, int top, int room)
	{
		if (t == null || t.text.isEmpty() || room <= 0)
		{
			return 0;
		}
		final FontMetrics fm = g.getFontMetrics(t.type.font());
		final String shown = LedgerRows.cut(t.text, fm::stringWidth, room);
		g.setFont(t.type.font());
		g.setColor(t.colour);
		final int baseline = top + lineHeight(t.type) - fm.getDescent() + (t.type == SidePanelStyle.Type.CLOCK ? 2 : 0);
		g.drawString(shown, x, baseline);
		return fm.stringWidth(shown);
	}

	/** The first of a text and its shorter forms that fits. */
	private static String fitted(Graphics2D g, String text, List<String> shorter, int room)
	{
		if (width(g, SidePanelStyle.Type.SMALL, text) <= room)
		{
			return text;
		}
		for (String s : shorter)
		{
			if (width(g, SidePanelStyle.Type.SMALL, s) <= room)
			{
				return s;
			}
		}
		return text;
	}

}
