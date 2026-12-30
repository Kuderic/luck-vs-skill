package com.pvmlogs;

import static com.pvmlogs.SidePanelBossIcons.*;
import static com.pvmlogs.SidePanelModel.*;
import static com.pvmlogs.SidePanelFold.*;
import static com.pvmlogs.PanelSnapshot.*;
import static com.pvmlogs.SidePanelStyle.*;
import com.pvmlogs.PanelSnapshot.FightTab;
import com.pvmlogs.PanelSnapshot.KillCard;
import com.pvmlogs.PanelSnapshot.Source;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import net.runelite.client.util.LinkBrowser;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JToolTip;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

/**
 * The Fight tab (spec section 3.1; T-248, edition D): the kill card (or a raid's title), the boss data warning, Damage with its rows, and before the first kill one line and Tools. Its parts are built
 * when the tab's shape changes (a fight starting or ending, a row more); otherwise an update sets their figures and
 * repaints, laying nothing out (T-046). Swing's thread only.
 */
final class SidePanelFight extends JPanel implements Scrollable
{
	/** The buttons' actions, passed on to the plugin. */
	interface Actions
	{
		void saveDebugLog();
	}

	static final String SAVE_TIP = w("saveTip");

	final Actions actions;
	final SidePanelIcons icons;
	/** T-099: Damage's switch, boss, adds or all, for the session. */
	static volatile int target = DEFAULT_TARGET;
	FightTab last;
	String shape;
	int builds;
	Head head;
	Rows rows;
	SidePanelFold damage;
	Switch targets;

	SidePanelFight(Actions actions, SidePanelIcons icons)
	{
		super(new SidePanelStack(BLOCK_GAP));
		this.actions = actions;
		this.icons = icons == null ? SidePanelIcons.NONE : icons;
		setBackground(PANEL);
		setBorder(new EmptyBorder(BLOCK_GAP, SIDE_BORDER, 10, SIDE_BORDER));
	}

	/** T-347 (Eric: "Lets' do B"): each card's border and the shadow under it, in the gaps, so no card's size changes. */
	@Override
	protected void paintComponent(Graphics g)
	{
		super.paintComponent(g);
		for (Component c : getComponents())
		{
			// The line before a fight's first attack isn't a card.
			if (c != head || last.card != null)
			{
				Rectangle r = c.getBounds();
				// The shadow's steps, each a pixel wider and lower and a shade lighter, and the border last, over them. Solid
				// colours: see-through ones made a paint five times as slow (T-218's budget).
				for (int i = 6; i > 0; i--)
				{
					g.setColor(i > 1 ? new Color(0x10101 * (11 + 4 * i)) : TRACK);
					g.fillRect(r.x - i, r.y - 1, r.width + 2 * i, r.height + 1 + i);
				}
			}
		}
	}

	/** Shows the snapshot: its parts built again only when its shape changed. */
	void apply(FightTab t)
	{
		last = t;
		Sources d = t.damage(target);
		String s = t.state + "|" + (t.card != null) + (t.header != null) + (t.warning != null)
			+ (t.unscoredNote != null) + (t.byTarget == null ? -1 : target) + (d == null) + others(t);
		if (!s.equals(shape))
		{
			shape = s;
			build(t);
		}
		if (head != null)
		{
			head.set(t);
		}
		if (damage != null)
		{
			rows.set(d == null ? Collections.emptyList() : d.rows, t.byTarget == null ? null
				: t.byTarget.get(target).empty, t.healed);
			if (targets != null)
			{
				targets.set(target, t.byTarget.get(target).note);
			}
			if (d != null)
			{
				damage.setHint(d.hint.text);
			}
		}
		// One paint pass for the whole update (T-046): with the tab dirty, every part's repaint joins it.
		repaint();
	}

	/** T-329: the party's rows besides yours; with none there's no table, as the card has your figures. */
	static int others(FightTab t)
	{
		return t.party == null ? 0 : t.party.view(target).rows.size() - 1;
	}

	/** The rows with a share, in their order: the share bar's. */
	static List<Source> shares(List<Source> rows)
	{
		List<Source> shown = new ArrayList<>();
		for (Source r : rows)
		{
			if (r.shareFraction > 0)
			{
				shown.add(r);
			}
		}
		return shown;
	}

	void build(FightTab t)
	{
		builds++;
		removeAll();
		head = null;
		rows = null;
		damage = null;
		targets = null;
		if (t.card != null || t.header != null)
		{
			head = new Head(icons);
			add(head);
		}
		if (others(t) > 0)
		{
			// T-329: the DPS meter's table, painted as the screen's is, its title out of sight over the top.
			int h = Type.SMALL.metrics.getHeight() + 4;
			JComponent party = new JComponent()
			{
				@Override
				protected void paintComponent(Graphics g0)
				{
					Graphics2D g = (Graphics2D) g0.create();
					textHints(g);
					g.setFont(Type.SMALL.font);
					g.translate(-PartyOverlay.EDGE, -h - PartyOverlay.STRIP - PartyOverlay.EDGE);
					PartyOverlay.paint(g, last.party.view(target), "", 0, new Dimension(getWidth() + 2 * PartyOverlay.EDGE, 0), CARD, 3);
				}
			};
			party.setPreferredSize(new Dimension(0, h * (others(t) + 2)));
			add(party);
		}
		if (t.warning != null)
		{
			banner(t);
		}
		if (t.unscoredNote != null)
		{
			JPanel note = card(0);
			note.setBackground(NOTE_CARD);
			note.add(new Words(t.unscoredNote, BODY));
			add(note);
		}
		if (t.damage != null || t.byTarget != null)
		{
			rows = new Rows(icons);
			damage = new SidePanelFold("Damage", rows);
			if (t.byTarget != null)
			{
				String[] words = new String[t.byTarget.size()];
				String[] tips = new String[words.length];
				for (int i = 0; i < words.length; i++)
				{
					words[i] = t.byTarget.get(i).label.toLowerCase(java.util.Locale.ENGLISH);
					tips[i] = w("show." + words[i]);
				}
				// T-294: on the card's clock line, since it governs the card, Damage and the party's table.
				targets = new Switch(words, tips, target, this::pick);
				head.add(targets);
			}
			add(damage);
		}
		if (t.empty != null)
		{
			JPanel first = card(6);
			first.add(new Words(t.empty, SECONDARY));
			add(first);
		}
		revalidate();
	}

	void banner(FightTab t)
	{
		JPanel b = new JPanel(new SidePanelStack(5));
		b.setBackground(WARNING_FILL);
		b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(WARNING_EDGE),
			new EmptyBorder(5, 6, 5, 6)));
		b.setToolTipText(tip(t.warningWhy));
		b.add(new Words(LedgerRows.WARNING_TEXT, WARNING, Type.TITLE));
		b.add(new Words(t.warning, SECONDARY));
		b.add(button("Save debug log", SAVE_TIP, actions::saveDebugLog));
		add(b);
	}

	/** T-349: under the scrolling cards, whatever they show (T-238): a line, Save log and where to report what's wrong. */
	JPanel footer()
	{
		JPanel buttons = new JPanel(new GridLayout(1, 0, BLOCK_GAP, 0));
		buttons.setOpaque(false);
		buttons.add(button("Save log", SAVE_TIP, actions::saveDebugLog));
		buttons.add(button("GitHub", w("issues"), () -> LinkBrowser.browse(w("issues"))));
		JPanel f = new JPanel(new SidePanelStack(BLOCK_GAP));
		f.setBackground(PANEL);
		f.setBorder(new EmptyBorder(BLOCK_GAP, SIDE_BORDER, BLOCK_GAP, SIDE_BORDER));
		f.add(new Words(w("feedback"), MUTED));
		f.add(buttons);
		return f;
	}

	JButton button(String text, String tip, Runnable action)
	{
		JButton b = new JButton(text);
		b.setFont(Type.SMALL.font);
		b.setForeground(VALUE);
		b.setFocusPainted(false);
		// T-347: a raised edge: the cards' border on top, a light line inside it, and a dark line under it.
		b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createBevelBorder(0, TRACK, SEGMENT_TRACK, new Color(0x111111),
			TRACK), new EmptyBorder(3, 4, 2, 4)));
		b.setToolTipText(tip(tip));
		b.addActionListener(e -> action.run());
		return b;
	}

	/** T-099: the switch clicked: every update shows that view from now on, this one at once; T-294 the party's table too, at the next tick. */
	void pick(int view)
	{
		target = view;
		if (last != null)
		{
			apply(last);
		}
	}

	// ---- the room/raid switch ----

	/**
	 * The kill card (T-188, T-238): the boss's icon, name and line, the clock large with luck's band and seconds on
	 * its right, luck's track across the card and the DPS line (T-319); or a raid's title, the clock on its right. Painted: its height is set by its
	 * kind and the text settings, so new figures repaint it and never lay it out. Each part's words on hover.
	 */
	static final class Head extends JComponent
	{
		static final int PAD_X = 7;
		static final int ICON = 22;
		static final int TRACK_H = 6;
		static final Graphics2D MEASURE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		final SidePanelIcons icons;
		FightTab tab;
		final Rectangle clockBox = new Rectangle();
		/** Where the luck marker was painted, for tests; -1 for none. */
		int markerX = -1;

		Head(SidePanelIcons icons)
		{
			this.icons = icons;
			setToolTipText("");
		}

		void set(FightTab t)
		{
			boolean resize = tab == null || height(tab) != height(t);
			tab = t;
			int icon = t.card != null ? t.card.icon : t.header.icon;
			if (icon != NONE)
			{
				load(icon, this::repaint);
			}
			if (resize)
			{
				revalidate();
			}
			repaint();
		}

		static int height(FightTab t)
		{
			Graphics2D g = (Graphics2D) MEASURE.create();
			g.setClip(0, 0, 0, 0);
			int h = new Layout(g, t, CONTENT_WIDTH, null).run();
			g.dispose();
			return h;
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(CONTENT_WIDTH, tab == null ? 0 : height(tab));
		}

		static int headH()
		{
			return Math.max(ICON, Type.TITLE.lineHeight + 2 + Type.SMALL.lineHeight);
		}

		/** T-294: the switch over the figures it picks; T-319: on a line of its own, since luck is on the clock's. */
		@Override
		public void doLayout()
		{
			for (Component s : getComponents())
			{
				Dimension d = s.getPreferredSize();
				s.setBounds(PAD_X, TILE_EDGE + 16 + headH(), d.width, d.height);
			}
		}

		@Override
		public String getToolTipText(MouseEvent e)
		{
			KillCard c = tab == null ? null : tab.card(target);
			if (c == null)
			{
				return null;
			}
			return c.live && clockBox.contains(e.getPoint()) ? tip("Fight time so far.") : null;
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			textHints(g);
			markerX = -1;
			new Layout(g, tab, getWidth(), this).run();
			g.dispose();
		}

		/** One routine lays the card out and paints it: run with no owner and an empty clip, it measures. */
		static final class Layout
		{
			final Graphics2D g;
			final FightTab t;
			final int w;
			final Head owner;
			final int left;
			final int right;
			int y;

			Layout(Graphics2D g, FightTab t, int w, Head owner)
			{
				this.g = g;
				this.t = t;
				this.w = w;
				this.owner = owner;
				left = PAD_X;
				right = w - PAD_X;
			}

			int small()
			{
				return Type.SMALL.lineHeight;
			}

			int title()
			{
				return Type.TITLE.lineHeight;
			}

			int big()
			{
				return Type.CLOCK.lineHeight;
			}

			int text(String s, Type type, Color c, int x, int top, int room)
			{
				return owner == null ? Math.min(room, width(type, s))
					: SidePanelFold.text(g, s, type, c, x, top, room, false);
			}

			int textRight(String s, Type type, Color c, int r, int top, int room)
			{
				int tw = Math.min(room, width(type, s));
				text(s, type, c, r - tw, top, tw);
				return tw;
			}

			int run()
			{
				return t.card != null ? card(t.card(target)) : title(t.header);
			}

			/** A raid's title, or a fight's before its first attack: icon, name and line on the left, the clock right. */
			int title(Header h)
			{
				int x = 0;
				if (h.icon != NONE)
				{
					if (owner != null)
					{
						draw(g, h.icon, 0, 0, HEADER_BOX);
					}
					x = HEADER_BOX + 6;
				}
				int clockW = textRight(h.clock.text, Type.CLOCK, h.clock.colour, w, 0, w / 2);
				int room = w - clockW - 6 - x;
				text(h.name.text, Type.TITLE, h.name.colour, x, 0, room);
				text(h.sub.text, Type.SMALL, h.sub.colour, x, title() + 4, room);
				return Math.max(title() + 4 + small(), big() + 2);
			}

			int card(KillCard c)
			{
				if (owner != null)
				{
					g.setColor(CARD);
					g.fillRect(0, 0, w, 10_000);
					g.setColor(c.tint);
					g.fillRect(0, 0, w, TILE_EDGE);
				}
				y = TILE_EDGE + 7;
				// The header: icon, name in the boss's colour, its line; "live" with its red mark, or the kill count.
				int nameX = left + ICON + 6;
				int headH = headH();
				if (owner != null && c.icon != NONE)
				{
					draw(g, c.icon, left, y + (headH - ICON) / 2, ICON);
				}
				int cornerW = 0;
				if (!c.corner.isEmpty())
				{
					int tw = textRight(c.corner, Type.SMALL, SECONDARY, right, y, w);
					cornerW = tw + (c.live ? 10 : 6);
					if (c.live && owner != null)
					{
						g.setColor(DEAD);
						g.fillRect(right - tw - 9, y + small() / 2 - 2, 5, 5);
					}
				}
				text(c.boss, Type.TITLE, c.tint, nameX, y, right - cornerW - nameX);
				text(fitted(c.sub, c.subShort, right - nameX), Type.SMALL, SECONDARY, nameX,
					y + title() + 2, right - nameX);
				y += headH + 9 + (t.byTarget == null ? 0 : small() + 13);
				// The clock, large; T-319: luck on its right, its band (live, its word) over its seconds, both down to the line's end.
				int lineH = Math.max(big(), title() + small());
				int clockW = text(c.clock, Type.CLOCK, VALUE, left - 1, y + lineH - big() - 2, right - left) + 6;
				if (owner != null)
				{
					owner.clockBox.setBounds(0, y, left + clockW, lineH);
				}
				boolean rolled = !c.live && !Double.isNaN(c.luckP);
				Text word = rolled ? Text.title(luckText(c.luckP), luckInk(c.luckP)) : c.luckWord.text.isEmpty()
					? Text.small("rolling", SECONDARY) : c.luckWord;
				int room = right - left - clockW;
				textRight(word.text, word.type, word.colour, right, y + lineH - small() - word.type.lineHeight, room);
				textRight(c.luckTime == null ? "luck" : "luck · " + c.luckTime, Type.SMALL, LUCK, right,
					y + lineH - small(), room);
				// T-277, T-309: the bar is always there; its marker, live, from the fifth attack.
				track(left, y + lineH + 9, right - left, c.luckP, rolled ? VALUE : luckInk(c.luckP));
				y += lineH + 9 + TRACK_H + 9;
				// T-199, T-275, T-319: the DPS line as Damage's header, its label left and its figures right; always there, so the
				// height holds.
				text(c.what + " DPS", Type.SMALL, SECONDARY, left, y, right - left);
				int r = right;
				if (c.expDps != null)
				{
					r -= textRight(c.expDps, Type.SMALL, BODY, r, y, r - left);
					r -= textRight(" · exp ", Type.SMALL, SECONDARY, r, y, r - left);
				}
				textRight(c.dps == null ? LedgerRows.UNKNOWN : c.dps, Type.SMALL, VALUE, r, y, r - left);
				return y + small() + 9;
			}

			/** The track in luck's three strengths (the bottom quarter dim, the middle half, the top bright), {@code at} marked. */
			void track(int x, int ty, int room, double at, Color marker)
			{
				if (owner == null || room <= 4)
				{
					return;
				}
				bar(g, x, ty, room, TRACK_H, 0, new double[]{1, 2, 1}, LUCK_TRACK_DIM, LUCK_TRACK_NORMAL, LUCK_TRACK_BRIGHT);
				if (Double.isNaN(at))
				{
					return;
				}
				int mx = x + (int) Math.round(Math.max(0, Math.min(1, at)) * (room - 2));
				g.setColor(marker);
				g.fillRect(mx, ty - 2, 2, TRACK_H + 4);
				owner.markerX = mx;
			}

			String fitted(String text, List<String> shorter, int room)
			{
				for (String s : shorter)
				{
					if (width(Type.SMALL, text) <= room)
					{
						break;
					}
					text = s;
				}
				return text;
			}
		}
	}

	// ---- Damage's rows ----

	/**
	 * Damage's body (spec 3.1, T-196): the share bar, then a row per source: a 36 × 32 icon (an item's image or a spell's sprite, a
	 * swatch of its colour until it comes), the name and damage, the sub-line and share, and its share
	 * as a bar under them (T-319). The weapon rows' sub-lines take
	 * one form, the longest that fits them all (T-085). T-294: no hover (its details went to pay for the one switch).
	 */
	static final class Rows extends JComponent
	{
		static final int ICON_W = 36;
		static final int ICON_H = 32;
		final SidePanelIcons icons;
		List<Source> list = Collections.emptyList();
		String empty;
		String healed;
		final Map<Integer, BufferedImage> images = new HashMap<>();

		Rows(SidePanelIcons icons)
		{
			this.icons = icons;
			setToolTipText("");
		}

		void set(List<Source> rows, String empty, String healed)
		{
			int before = getPreferredSize().height;
			list = rows;
			this.empty = empty;
			this.healed = healed;
			if (getPreferredSize().height != before)
			{
				// T-218: a source more or fewer (a weapon switched to, a burn) lays out Damage alone, never the tab.
				revalidate();
			}
			for (Source s : rows)
			{
				int key = s.itemId >= 0 ? s.itemId : s.spriteId >= 0 ? -2 - s.spriteId : Integer.MIN_VALUE;
				if (key != Integer.MIN_VALUE && !images.containsKey(key))
				{
					images.put(key, null);
					java.util.function.Consumer<BufferedImage> done = img ->
					{
						images.put(key, img);
						repaint();
					};
					if (s.itemId >= 0)
					{
						icons.item(s.itemId, done);
					}
					else
					{
						icons.sprite(s.spriteId, done);
					}
				}
			}
			repaint();
		}

		/** For tests: the sub-lines the last paint drew, in its form. */
		final List<String> subs = new ArrayList<>();

		static int small()
		{
			return Type.SMALL.lineHeight;
		}

		/** The share bar and its padding. */
		static int barHeight()
		{
			return 2 * CARD_PAD_V + BAR;
		}

		static int rowHeight()
		{
			return 19 + Type.BODY.lineHeight + small();
		}

		static int noteHeight()
		{
			return 2 * CARD_PAD_V + small();
		}

		/** T-350: the box of the weapon row under the mouse; none over the share bar, nor on a row that isn't a weapon's. */
		@Override
		public String getToolTipText(MouseEvent e)
		{
			int i = Math.floorDiv(e.getY() - top(0), top(1) - top(0));
			return i < 0 || i >= list.size() ? null : list.get(i).detail.get();
		}

		/** The box's own look, its words' colours in its HTML, not the client's. */
		@Override
		public JToolTip createToolTip()
		{
			JToolTip t = super.createToolTip();
			t.setFont(Type.SMALL.font);
			t.setBackground(new Color(0x141414));
			t.setBorder(BorderFactory.createLineBorder(SEGMENT_ON));
			// Smooth, as the panel's own text (textHints); the client's setting leaves a small font rough.
			t.putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			return t;
		}

		int top(int i)
		{
			return barHeight() + ROW_GAP + i * (rowHeight() + ROW_GAP);
		}

		/** Eric, 2026-12-27: 12 px clear under the last row's bar, or under the last note's words. */
		@Override
		public Dimension getPreferredSize()
		{
			int notes = (empty == null ? 0 : 1) + (healed == null ? 0 : 1);
			return new Dimension(CONTENT_WIDTH, top(list.size()) + notes * (noteHeight()
				+ ROW_GAP) + 6);
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			textHints(g);
			int w = getWidth();
			int pad = CARD_PAD_H;
			List<Source> shown = shares(list);
			double[] f = new double[shown.size()];
			Color[] c = new Color[shown.size()];
			for (int i = 0; i < f.length; i++)
			{
				f[i] = shown.get(i).shareFraction;
				c[i] = shown.get(i).colour;
			}
			bar(g, pad, CARD_PAD_V, w - 2 * pad, BAR, Math.min(1, f.length), f, c);
			subs.clear();
			// T-277: the rate rows' one form, the first that fits all of them (each form shorter than the last).
			FontMetrics fm = Type.SMALL.metrics;
			form = 0;
			for (Source s : list)
			{
				while (s.rate && form < s.subShort.size() && fm.stringWidth(form == 0 ? s.sub : s.subShort.get(form - 1))
					> w - ICON_W - 20 - fm.stringWidth(s.share))
				{
					form++;
				}
			}
			for (int i = 0; i < list.size(); i++)
			{
				row(g, list.get(i), top(i), w);
			}
			// 10 px from the last row's bar to the line over a note (Eric, 2026-12-28), about what's under the line.
			int y = top(list.size()) + 5;
			for (String note : new String[]{empty, healed})
			{
				if (note != null)
				{
					g.setColor(DIVIDER_ON_CARD);
					g.fillRect(pad, y - ROW_GAP / 2, w - 2 * pad, 1);
					if (note == healed)
					{
						text(g, healed, Type.SMALL, BODY, w - pad,
							y + CARD_PAD_V, w / 2, true);
					}
					text(g, note == healed ? "Boss healed" : note, Type.SMALL, note == healed
						? BODY : MUTED, pad, y + CARD_PAD_V, w - 2 * pad, false);
					y += noteHeight() + ROW_GAP;
				}
			}
			g.dispose();
		}

		int form;

		void row(Graphics2D g, Source s, int y, int w)
		{
			int h = rowHeight();
			BufferedImage img = images.get(s.itemId >= 0 ? s.itemId : s.spriteId >= 0 ? -2 - s.spriteId
				: Integer.MIN_VALUE);
			int iconX = 2;
			int iconY = y + 2 + (h - 4 - ICON_H) / 2;
			if (img != null)
			{
				g.drawImage(img, iconX + (ICON_W - img.getWidth()) / 2, iconY + (ICON_H - img.getHeight()) / 2, null);
			}
			else
			{
				g.setColor(s.colour);
				g.fillRect(iconX + ICON_W / 2 - 4, iconY + ICON_H / 2 - 4, 8, 8);
			}
			int x = iconX + ICON_W + 5;
			int r = w - CARD_PAD_H;
			int top = y + 2 + 2;
			int body = Type.BODY.lineHeight;
			int dw = text(g, s.damage, Type.TITLE, VALUE, r, top, w / 2,
				true);
			// T-276: a special's "(spec)" stays whole; the weapon's name gives way.
			String tail = s.name.endsWith(SPEC) ? SPEC : "";
			int room = r - dw - 6 - x;
			int tw = Type.BODY.metrics.stringWidth(tail);
			text(g, tail, Type.BODY, VALUE, x + text(g, s.name.substring(0, s.name.length()
				- tail.length()), Type.BODY, VALUE, x, top, room - tw, false), top, tw, false);
			int sw = text(g, s.share, Type.SMALL, SECONDARY, r,
				top + body + 3, w / 2, true);
			FontMetrics fm = Type.SMALL.metrics;
			String sub = s.rate && form > 0 ? s.subShort.get(Math.min(form, s.subShort.size()) - 1) : s.sub;
			for (int k = 0; k < s.subShort.size() && fm.stringWidth(sub) > r - sw - 6 - x; k++)
			{
				sub = s.subShort.get(k);
			}
			subs.add(sub);
			text(g, sub, Type.SMALL, SECONDARY, x, top + body + 3,
				r - sw - 6 - x, false);
			bar(g, x, y + h - 8, r - x, 4, 0, new double[]{s.shareFraction, Math.max(0, 1 - s.shareFraction)}, s.colour, null);
		}
	}

	// ---- Scrollable: the tab is as wide as the scroll pane's view, never wider ----

	@Override
	public Dimension getPreferredScrollableViewportSize()
	{
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction)
	{
		return 16;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction)
	{
		return orientation == SwingConstants.VERTICAL ? visibleRect.height - 16 : visibleRect.width;
	}

	@Override
	public boolean getScrollableTracksViewportWidth()
	{
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight()
	{
		return false;
	}
}
