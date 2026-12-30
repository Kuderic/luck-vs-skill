package com.pvmlogs;

import static com.pvmlogs.SidePanelStyle.*;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.IntConsumer;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import java.util.List;

/**
 * A section of the Fight tab: one card, its title and a figure on the right, then its body. T-325: always open. T-248:
 * painted, with the panel's small parts beside it.
 */
class SidePanelFold extends JPanel
{
	static final int STRIP_TOP = 5;
	/** T-207: the share bar's height. */
	static final int BAR = 6;

	final String title;
	String hint = "";

	SidePanelFold(String title, JComponent body)
	{
		super(new SidePanelStack(0));
		this.title = title;
		setBackground(CARD);
		setBorder(new EmptyBorder(STRIP_TOP + Type.TITLE.lineHeight + 2, 0, 0, 0));
		add(body);
	}

	/** The header's text on the right; a repaint. */
	void setHint(String h)
	{
		hint = h;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g0)
	{
		super.paintComponent(g0);
		Graphics2D g = (Graphics2D) g0.create();
		textHints(g);
		int right = getWidth() - CARD_PAD_H;
		right -= text(g, hint, Type.SMALL, SECONDARY, right, STRIP_TOP + Type.TITLE.lineHeight
			- Type.SMALL.lineHeight, getWidth() / 2, true) + 6;
		text(g, title, Type.TITLE, VALUE, CARD_PAD_H, STRIP_TOP, right - CARD_PAD_H, false);
		g.dispose();
	}

	// ---- the panel's small shapes and texts, shared by its painted parts ----

	/** For tests: every text {@link #text} draws while this is set, as drawn (cut where it's cut). */
	static List<String> drawn;

	/**
	 * Shares across a bar, in their colours, the last running to its end. {@code gap}: 1 for a pixel of the card between
	 * them (T-319), 0 for none, on the track. A last share with no colour is the track left empty.
	 */
	static void bar(Graphics2D g, int x, int y, int w, int h, int gap, double[] shares, Color... colours)
	{
		// T-347: a dark line round it.
		g.setColor(new Color(0x111111));
		g.fillRect(x - 1, y - 1, w + 2, h + 2);
		g.setColor(gap > 0 ? CARD : TRACK);
		g.fillRect(x, y, w, h);
		double total = 0;
		for (double f : shares)
		{
			total += f;
		}
		double acc = 0;
		int at = x;
		for (int i = 0; i < shares.length; i++)
		{
			acc += shares[i];
			int end = i == shares.length - 1 ? x + w : x + (int) Math.round(acc / Math.max(1e-9, total) * w);
			int part = Math.max(gap, end - at - (end < x + w ? gap : 0));
			if (colours[i] != null)
			{
				g.setColor(colours[i]);
				g.fillRect(at, y, part, h);
				// T-347: its top line lighter, its bottom one darker.
				g.setColor(towardWhite(colours[i], 0.3));
				g.fillRect(at, y, part, 1);
				g.setColor(colours[i].darker());
				g.fillRect(at, y + h - 1, part, 1);
			}
			at = end;
		}
	}

	/**
	 * Draws {@code s} with its line's top at {@code top}, cut with "…" to {@code room}; {@code fromRight}: {@code x} is
	 * its right edge. Returns the width drawn.
	 */
	static int text(Graphics2D g, String s, Type type, Color colour, int x, int top, int room,
		boolean fromRight)
	{
		if (s == null || s.isEmpty() || room <= 0)
		{
			return 0;
		}
		FontMetrics fm = type.metrics;
		String shown = LedgerRows.cut(drawable(s), fm::stringWidth, room);
		if (drawn != null)
		{
			drawn.add(shown);
		}
		int w = fm.stringWidth(shown);
		g.setFont(type.font);
		g.setColor(colour);
		g.drawString(shown, fromRight ? x - w : x, top + type.lineHeight - fm.getDescent() + (type == Type.CLOCK ? 2
			: 0));
		return w;
	}

	/** The width {@code s} takes in {@code type}, as {@link #text} measures it. */
	static int width(Type type, String s)
	{
		return type.metrics.stringWidth(drawable(s));
	}

	/** A card: the card's ground, 6 px top and bottom, 7 px left and right, its parts stacked {@code gap} apart. */
	static JPanel card(int gap)
	{
		JPanel p = new JPanel(new SidePanelStack(gap));
		p.setBackground(CARD);
		p.setBorder(new EmptyBorder(CARD_PAD_V, CARD_PAD_H, CARD_PAD_V,
			CARD_PAD_H));
		return p;
	}

	/** Words in one colour and size, wrapped at spaces to the width: a note, a line, the empty state. */
	static final class Words extends JComponent
	{
		String text;
		Color colour;
		final Type type;

		Words(String text, Color colour)
		{
			this(text, colour, Type.SMALL);
		}

		Words(String text, Color colour, Type type)
		{
			this.type = type;
			setOpaque(false);
			set(text, colour);
		}

		void set(String t, Color c)
		{
			boolean relayout = text != null && lines(widthNow()).size() != lines(widthNow(), t).size();
			text = t == null ? "" : t;
			colour = c;
			if (relayout)
			{
				revalidate();
			}
			repaint();
		}

		int widthNow()
		{
			return getWidth() > 0 ? getWidth() : CONTENT_WIDTH - 2 * CARD_PAD_H;
		}

		List<String> lines(int w)
		{
			return lines(w, text);
		}

		List<String> lines(int w, String t)
		{
			FontMetrics fm = type.metrics;
			List<String> out = new java.util.ArrayList<>();
			String line = "";
			for (String word : drawable(t == null ? "" : t).split(" "))
			{
				String next = line.isEmpty() ? word : line + " " + word;
				if (!line.isEmpty() && fm.stringWidth(next) > w)
				{
					out.add(line);
					line = word;
				}
				else
				{
					line = next;
				}
			}
			out.add(line);
			return out;
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(widthNow(), lines(widthNow()).size() * (type.lineHeight + leading()) - leading());
		}

		/** Small text's lines stand 2 px apart. */
		int leading()
		{
			return type == Type.SMALL ? 2 : 0;
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			textHints(g);
			int y = 0;
			for (String l : lines(getWidth()))
			{
				SidePanelFold.text(g, l, type, colour, 0, y, getWidth(), false);
				y += type.lineHeight + leading();
			}
			g.dispose();
		}
	}

	/**
	 * T-207: a small segmented control, painted: a pill a choice, the chosen one filled with white text, the others in
	 * secondary text; under the mouse a lighter ground and the hand cursor, each choice its own tooltip. A hover or a
	 * pick is a repaint.
	 */
	static class Switch extends Clickable
	{
		static final int PAD_X = 4;
		final String[] words;
		final String[] tips;
		/** A note after the choice's own tooltip (Damage's: the damage and time on that view); null for none. */
		String note;

		Switch(String[] words, String[] tips, int picked, IntConsumer onPick)
		{
			this.words = words.clone();
			this.tips = tips.clone();
			this.picked = picked;
			this.onPick = onPick;
			setOpaque(false);
			setToolTipText("");
		}

		/** The pill {@code i}'s box. */
		Rectangle pill(int i)
		{
			int x = 1;
			for (int k = 0; k < i; k++)
			{
				x += width(Type.SMALL, words[k]) + 2 * PAD_X + 1;
			}
			return new Rectangle(x, 1, width(Type.SMALL, words[i]) + 2 * PAD_X, getHeight() - 2);
		}

		@Override
		int at(MouseEvent e)
		{
			int x = e.getX();
			for (int i = 0; i < words.length; i++)
			{
				Rectangle r = pill(i);
				if (x >= r.x && x < r.x + r.width)
				{
					return i;
				}
			}
			return -1;
		}

		@Override
		public Dimension getPreferredSize()
		{
			Rectangle last = pill(words.length - 1);
			return new Dimension(last.x + last.width + 1, Type.SMALL.lineHeight + 4);
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			textHints(g);
			g.setColor(SEGMENT_TRACK);
			g.fillRect(0, 0, getWidth(), getHeight());
			for (int i = 0; i < words.length; i++)
			{
				Rectangle r = pill(i);
				if (i == picked || i == hover)
				{
					g.setColor(i == picked ? SEGMENT_ON : SEGMENT_HOVER);
					g.fillRect(r.x, r.y, r.width, r.height);
				}
				text(g, words[i], Type.SMALL, i == picked ? VALUE : SECONDARY,
					r.x + PAD_X, r.y + (r.height - Type.SMALL.lineHeight) / 2, r.width, false);
			}
			g.dispose();
		}

		@Override
		public String getToolTipText(MouseEvent e)
		{
			int i = at(e);
			String own = i < 0 ? null : tips[i];
			return tip(own == null ? note : note == null ? own : own + "<br>" + note);
		}

		void set(int p, String n)
		{
			picked = p;
			note = n;
			repaint();
		}
	}

	/**
	 * T-207, T-353: a painted part with places to click, the switch's choices or Damage's rows: the hand over one, its
	 * paint saying so; a repaint only as the mouse reaches or leaves one.
	 */
	abstract static class Clickable extends JComponent
	{
		/** The place under the mouse, and the one a click wouldn't change; -1 for none. */
		int hover = -1;
		int picked = -1;
		IntConsumer onPick;

		Clickable()
		{
			MouseAdapter mouse = new MouseAdapter()
			{
				@Override
				public void mouseMoved(MouseEvent e)
				{
					hover(at(e));
				}

				@Override
				public void mouseExited(MouseEvent e)
				{
					hover(-1);
				}

				@Override
				public void mouseClicked(MouseEvent e)
				{
					int i = at(e);
					if (i >= 0 && i != picked)
					{
						onPick.accept(i);
						// A row closed under the mouse leaves it over another.
						hover(at(e));
					}
				}
			};
			addMouseListener(mouse);
			addMouseMotionListener(mouse);
		}

		/** The place at the mouse; -1 for none. */
		abstract int at(MouseEvent e);

		void hover(int i)
		{
			if (i != hover)
			{
				hover = i;
				setCursor(i >= 0 && i != picked ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
				repaint();
			}
		}
	}
}
