package com.pvmlogs;

import java.awt.Color;
import java.awt.Component;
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

/**
 * A section of the Fight tab (T-206: one card, folded or open): its title strip (chevron, title, a hint or a switch on
 * the right), then its body; folded, a one-line summary under the strip. A click on the strip folds it, remembered under
 * its id (spec section 7); under the mouse the strip lights. T-248: painted, with the panel's small parts beside it.
 */
class SidePanelFold extends JPanel
{
	static final String OPEN_TIP = "Click to open";
	static final String FOLD_TIP = "Click to fold";
	static final int STRIP_TOP = 5;
	static final int SUMMARY_PAD_BOTTOM = 6;
	/** T-207: a summary's bar, full width, its words under it. */
	static final int BAR = 6;
	static final int BAR_TOP = 2;

	/** Where folds are kept: the settings, or memory in tests. */
	interface Folds
	{
		boolean isFolded(String id);

		void setFolded(String id, boolean folded);
	}

	static final class MemoryFolds implements Folds
	{
		private final java.util.Set<String> folded = new java.util.HashSet<>();

		@Override
		public boolean isFolded(String id)
		{
			return folded.contains(id);
		}

		@Override
		public void setFolded(String id, boolean f)
		{
			if (f)
			{
				folded.add(id);
			}
			else
			{
				folded.remove(id);
			}
		}
	}

	private final String id;
	private final String title;
	private final Folds folds;
	private final JComponent body;
	private JComponent hintComponent;
	private String hint = "";
	private String tip;
	private boolean hover;
	/** Folded: the summary's words and its bar's shares and colours (null for none). */
	private String summary = "";
	private double[] shares;
	private Color[] colours;

	SidePanelFold(String id, String title, JComponent body, Folds folds)
	{
		this.id = id;
		this.title = title;
		this.body = body;
		this.folds = folds;
		setLayout(null);
		setBackground(SidePanelStyle.CARD);
		add(body);
		body.setVisible(!folds.isFolded(id));
		final MouseAdapter mouse = new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (inHead(e))
				{
					toggle();
				}
			}

			@Override
			public void mouseMoved(MouseEvent e)
			{
				setHover(inHead(e));
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				setHover(false);
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
		setToolTipText("");
	}

	String id()
	{
		return id;
	}

	String title()
	{
		return title;
	}

	boolean isFolded()
	{
		return !body.isVisible();
	}

	boolean hovered()
	{
		return hover;
	}

	JComponent body()
	{
		return body;
	}

	void toggle()
	{
		final boolean fold = body.isVisible();
		folds.setFolded(id, fold);
		body.setVisible(!fold);
		if (hintComponent != null)
		{
			// T-105: the switch hides while folded; the chevron says it opens.
			hintComponent.setVisible(!fold);
		}
		revalidate();
		repaint();
	}

	/** The header's text on the right; a repaint. */
	void setHint(String h)
	{
		hint = h == null ? "" : h;
		repaint();
	}

	/** T-105: a control in the hint's place (Damage's boss · adds · all, the party's metric); its clicks are its own. */
	void setHintComponent(JComponent c)
	{
		hintComponent = c;
		add(c);
		c.setVisible(!isFolded());
	}

	/** T-126: the header's own tooltip, before "Click to fold" or "Click to open"; null for that alone. */
	void setTooltip(String t)
	{
		tip = t;
	}

	/** T-188, T-207: the folded line, its bar of shares above the words (null for none); a repaint unless it comes or goes. */
	void setSummary(String text, double[] barShares, Color[] barColours)
	{
		final boolean had = !summary.isEmpty();
		summary = text == null ? "" : text;
		shares = barShares;
		colours = barColours;
		if (had != !summary.isEmpty() && isFolded())
		{
			revalidate();
		}
		repaint();
	}

	String summary()
	{
		return isFolded() ? summary : "";
	}

	/** The header's tooltip as shown, for tests. */
	String headerTip()
	{
		return SidePanelStyle.tip(tip == null ? (isFolded() ? OPEN_TIP : FOLD_TIP) : tip + "<br>" + (isFolded() ? OPEN_TIP
			: FOLD_TIP));
	}

	private int stripHeight()
	{
		final boolean withSummary = isFolded() && !summary.isEmpty();
		return STRIP_TOP + line() + (!isFolded() ? 2 : withSummary ? 3 : 6);
	}

	/** The strip's line: the title's, or the switch's where it's taller (Larger text). */
	private int line()
	{
		return Math.max(SidePanelStyle.Type.TITLE.lineHeight(), hintComponent == null || !hintComponent.isVisible() ? 0
			: hintComponent.getPreferredSize().height);
	}

	private int summaryHeight()
	{
		return isFolded() && !summary.isEmpty() ? SidePanelStyle.Type.SMALL.lineHeight() + (shares == null ? 0 : BAR_TOP
			+ BAR + 4) + SUMMARY_PAD_BOTTOM : 0;
	}

	private boolean inHead(MouseEvent e)
	{
		return e.getY() < stripHeight() + summaryHeight();
	}

	private void setHover(boolean h)
	{
		if (h != hover)
		{
			hover = h;
			setCursor(h ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
			repaint(0, 0, getWidth(), stripHeight());
		}
	}

	@Override
	public String getToolTipText(MouseEvent e)
	{
		return inHead(e) ? headerTip() : null;
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(SidePanelStyle.CONTENT_WIDTH, stripHeight() + summaryHeight() + (isFolded() ? 0
			: body.getPreferredSize().height));
	}

	@Override
	public Dimension getMaximumSize()
	{
		return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
	}

	@Override
	public void doLayout()
	{
		final int strip = stripHeight();
		body.setBounds(0, strip, getWidth(), isFolded() ? 0 : body.getPreferredSize().height);
		if (hintComponent != null)
		{
			final Dimension d = hintComponent.getPreferredSize();
			hintComponent.setBounds(getWidth() - SidePanelStyle.CARD_PAD_H - d.width, STRIP_TOP + (line() - d.height) / 2,
				d.width, d.height);
		}
	}

	@Override
	protected void paintComponent(Graphics g0)
	{
		final Graphics2D g = (Graphics2D) g0.create();
		SidePanelStyle.textHints(g);
		final int w = getWidth();
		final int pad = SidePanelStyle.CARD_PAD_H;
		final int strip = stripHeight();
		g.setColor(SidePanelStyle.CARD);
		g.fillRect(0, 0, w, getHeight());
		if (hover)
		{
			g.setColor(SidePanelStyle.CARD_HOVER);
			g.fillRect(0, 0, w, strip);
		}
		final int line = SidePanelStyle.Type.TITLE.lineHeight();
		final int top = STRIP_TOP + line() - line;
		chevron(g, pad, STRIP_TOP, 7, line, isFolded());
		final int titleX = pad + 7 + 4;
		int right = w - pad;
		if (hintComponent == null && !hint.isEmpty())
		{
			right -= text(g, hint, SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, right, top + line
				- SidePanelStyle.Type.SMALL.lineHeight(), w / 2, true) + 6;
		}
		else if (hintComponent != null && hintComponent.isVisible())
		{
			right = hintComponent.getX() - 6;
		}
		text(g, title, SidePanelStyle.Type.TITLE, SidePanelStyle.VALUE, titleX, top, right - titleX, false);
		if (isFolded() && !summary.isEmpty())
		{
			int y = strip;
			if (shares != null)
			{
				bar(g, pad, y + BAR_TOP, w - 2 * pad, BAR, shares, colours);
				y += BAR_TOP + BAR + 4;
			}
			text(g, summary, SidePanelStyle.Type.SMALL, SidePanelStyle.BODY, pad, y, w - 2 * pad, false);
		}
		g.dispose();
	}

	// ---- the panel's small shapes and texts, shared by its painted parts ----

	/** For tests: every text {@link #text} draws while this is set, as drawn (cut where it's cut). */
	static java.util.List<String> drawn;

	/** T-198: the expand mark: a triangle pointing right while folded, down while open, centred on a line. */
	static void chevron(Graphics2D g, int x, int top, int size, int line, boolean folded)
	{
		g.setColor(SidePanelStyle.SECONDARY);
		final int half = (size + 1) / 2;
		final int y = top + line / 2 - half + 1;
		for (int i = 0; i < half; i++)
		{
			if (folded)
			{
				g.fillRect(x + 1 + i, y + i, 1, size - 2 * i);
			}
			else
			{
				g.fillRect(x + i, y + 1 + i, size - 2 * i, 1);
			}
		}
	}

	/** Shares across a bar, in their colours, the last running to its end; the track under any gap. */
	static void bar(Graphics2D g, int x, int y, int w, int h, double[] shares, Color[] colours)
	{
		g.setColor(SidePanelStyle.TRACK);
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
			final int end = i == shares.length - 1 ? x + w : x + (int) Math.round(acc / Math.max(1e-9, total) * w);
			g.setColor(colours[i]);
			g.fillRect(at, y, Math.max(0, end - at), h);
			at = end;
		}
	}

	/**
	 * Draws {@code s} with its line's top at {@code top}, cut with "…" to {@code room}; {@code fromRight}: {@code x} is
	 * its right edge. Returns the width drawn.
	 */
	static int text(Graphics2D g, String s, SidePanelStyle.Type type, Color colour, int x, int top, int room,
		boolean fromRight)
	{
		if (s == null || s.isEmpty() || room <= 0)
		{
			return 0;
		}
		final FontMetrics fm = SidePanelStyle.metrics(g, type.font());
		final String shown = LedgerRows.cut(SidePanelStyle.drawable(s), fm::stringWidth, room);
		if (drawn != null)
		{
			drawn.add(shown);
		}
		final int w = fm.stringWidth(shown);
		g.setFont(type.font());
		g.setColor(colour);
		final int line = type == SidePanelStyle.Type.CLOCK ? type.lineHeight() - 4 : type.lineHeight();
		g.drawString(shown, fromRight ? x - w : x, top + line - fm.getDescent() + (type == SidePanelStyle.Type.CLOCK ? 2
			: 0));
		return w;
	}

	/** The width {@code s} takes in {@code type}, as {@link #text} measures it. */
	static int width(Component c, SidePanelStyle.Type type, String s)
	{
		return SidePanelStyle.metrics(c, type.font()).stringWidth(SidePanelStyle.drawable(s));
	}

	/** A card: the card's ground, 6 px top and bottom, 7 px left and right, its parts stacked {@code gap} apart. */
	static JPanel card(int gap)
	{
		final JPanel p = new JPanel(new SidePanelStack(gap));
		p.setBackground(SidePanelStyle.CARD);
		p.setBorder(new EmptyBorder(SidePanelStyle.CARD_PAD_V, SidePanelStyle.CARD_PAD_H, SidePanelStyle.CARD_PAD_V,
			SidePanelStyle.CARD_PAD_H));
		return p;
	}

	/** Words in one colour and size, wrapped at spaces to the width: a note, a line, the empty state. */
	static final class Words extends JComponent
	{
		private String text;
		private Color colour;
		private final SidePanelStyle.Type type;

		Words(String text, Color colour)
		{
			this(text, colour, SidePanelStyle.Type.SMALL);
		}

		Words(String text, Color colour, SidePanelStyle.Type type)
		{
			this.type = type;
			setOpaque(false);
			set(text, colour);
		}

		void set(String t, Color c)
		{
			final boolean relayout = text != null && lines(widthNow()).size() != lines(widthNow(), t).size();
			text = t == null ? "" : t;
			colour = c;
			if (relayout)
			{
				revalidate();
			}
			repaint();
		}

		String text()
		{
			return text;
		}

		void tip(String t)
		{
			setToolTipText(SidePanelStyle.tip(t));
		}

		private int widthNow()
		{
			return getWidth() > 0 ? getWidth() : SidePanelStyle.CONTENT_WIDTH - 2 * SidePanelStyle.CARD_PAD_H;
		}

		private java.util.List<String> lines(int w)
		{
			return lines(w, text);
		}

		private java.util.List<String> lines(int w, String t)
		{
			final FontMetrics fm = SidePanelStyle.metrics(this, type.font());
			final java.util.List<String> out = new java.util.ArrayList<>();
			String line = "";
			for (String word : SidePanelStyle.drawable(t == null ? "" : t).split(" "))
			{
				final String next = line.isEmpty() ? word : line + " " + word;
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
			return new Dimension(widthNow(), lines(widthNow()).size() * (type.lineHeight() + leading()) - leading());
		}

		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		/** Small text's lines stand 2 px apart. */
		private int leading()
		{
			return type == SidePanelStyle.Type.SMALL ? 2 : 0;
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			final Graphics2D g = (Graphics2D) g0.create();
			SidePanelStyle.textHints(g);
			int y = 0;
			for (String l : lines(getWidth()))
			{
				SidePanelFold.text(g, l, type, colour, 0, y, getWidth(), false);
				y += type.lineHeight() + leading();
			}
			g.dispose();
		}
	}

	/**
	 * T-207: a small segmented control, painted: a pill a choice, the chosen one filled with white text, the others in
	 * secondary text; under the mouse a lighter ground and the hand cursor, each choice its own tooltip. A hover or a
	 * pick is a repaint.
	 */
	static class Switch extends JComponent
	{
		static final int PAD_X = 4;
		private final String[] words;
		private final String[] tips;
		private int picked;
		private int hover = -1;
		/** A note after the choice's own tooltip (Damage's: the damage and time on that view); null for none. */
		private String note;

		Switch(String[] words, String[] tips, int picked, IntConsumer onPick)
		{
			this.words = words.clone();
			this.tips = tips.clone();
			this.picked = picked;
			setOpaque(false);
			setToolTipText("");
			final MouseAdapter mouse = new MouseAdapter()
			{
				@Override
				public void mouseMoved(MouseEvent e)
				{
					hover(at(e.getX()));
				}

				@Override
				public void mouseExited(MouseEvent e)
				{
					hover(-1);
				}

				@Override
				public void mouseClicked(MouseEvent e)
				{
					final int i = at(e.getX());
					if (i >= 0 && i != Switch.this.picked)
					{
						onPick.accept(i);
					}
				}
			};
			addMouseListener(mouse);
			addMouseMotionListener(mouse);
		}

		/** The pill {@code i}'s box. */
		Rectangle pill(int i)
		{
			int x = 1;
			for (int k = 0; k < i; k++)
			{
				x += width(this, SidePanelStyle.Type.SMALL, words[k]) + 2 * PAD_X + 1;
			}
			return new Rectangle(x, 1, width(this, SidePanelStyle.Type.SMALL, words[i]) + 2 * PAD_X, getHeight() - 2);
		}

		int at(int x)
		{
			for (int i = 0; i < words.length; i++)
			{
				final Rectangle r = pill(i);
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
			final Rectangle last = pill(words.length - 1);
			return new Dimension(last.x + last.width + 1, SidePanelStyle.Type.SMALL.lineHeight() + 4);
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			final Graphics2D g = (Graphics2D) g0.create();
			SidePanelStyle.textHints(g);
			g.setColor(SidePanelStyle.SEGMENT_TRACK);
			g.fillRect(0, 0, getWidth(), getHeight());
			for (int i = 0; i < words.length; i++)
			{
				final Rectangle r = pill(i);
				if (i == picked || i == hover)
				{
					g.setColor(i == picked ? SidePanelStyle.SEGMENT_ON : SidePanelStyle.SEGMENT_HOVER);
					g.fillRect(r.x, r.y, r.width, r.height);
				}
				text(g, words[i], SidePanelStyle.Type.SMALL, i == picked ? SidePanelStyle.VALUE : SidePanelStyle.SECONDARY,
					r.x + PAD_X, r.y + (r.height - SidePanelStyle.Type.SMALL.lineHeight()) / 2, r.width, false);
			}
			g.dispose();
		}

		@Override
		public String getToolTipText(MouseEvent e)
		{
			final int i = at(e.getX());
			final String own = i < 0 ? null : tips[i];
			return SidePanelStyle.tip(own == null ? note : note == null ? own : own + "<br>" + note);
		}

		void set(int p, String n)
		{
			picked = p;
			note = n;
			repaint();
		}

		void hover(int i)
		{
			if (i != hover)
			{
				hover = i;
				setCursor(i >= 0 && i != picked ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
				repaint();
			}
		}

		java.util.List<String> words()
		{
			return java.util.Arrays.asList(words);
		}

		int picked()
		{
			return picked;
		}

		String tip(int i)
		{
			return tips[i];
		}
	}
}
