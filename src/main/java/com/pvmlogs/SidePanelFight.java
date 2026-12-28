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
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

/**
 * The Fight tab (spec section 3.1; T-248, edition D): a raid's room/raid switch, the kill card (or a raid's title), the
 * party, the boss data warning, Damage with its rows, and before the first kill one line and Tools. Its parts are built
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
	final Folds folds;
	final SidePanelIcons icons;
	final SidePanelPartySection party;
	/** T-099: Damage's switch, boss, adds or all, for the session. */
	static volatile int target = DEFAULT_TARGET;
	FightTab last;
	String shape;
	int builds;
	Head head;
	Rows rows;
	SidePanelFold damage;
	Switch targets;
	/** T-294: the party's side shown again on a pick, before this tab's; null for none. */
	Runnable repick;

	SidePanelFight(Actions actions, Folds folds, SidePanelIcons icons, SidePanelPartySection party)
	{
		super(new SidePanelStack(BLOCK_GAP));
		this.actions = actions;
		this.folds = folds;
		this.icons = icons == null ? SidePanelIcons.NONE : icons;
		this.party = party;
		setBackground(PANEL);
		setBorder(new EmptyBorder(BLOCK_GAP, SIDE_BORDER, 10, SIDE_BORDER));
	}

	/** Shows the snapshot: its parts built again only when its shape changed. */
	void apply(FightTab t)
	{
		last = t;
		Sources d = t.damage(target);
		String s = t.state + "|" + (t.card != null) + (t.header != null) + (t.warning != null)
			+ (t.unscoredNote != null) + (t.byTarget == null ? -1 : target) + (d == null) + party.placement();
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
				damage.setTooltip(d.tooltip);
			}
			summary(d);
		}
		// One paint pass for the whole update (T-046): with the tab dirty, every part's repaint joins it.
		repaint();
	}

	/** The folded Damage's line: its share bar, and the header's figure. */
	void summary(Sources d)
	{
		List<Source> shown = shares(d == null ? Collections.emptyList() : d.rows);
		double[] f = new double[shown.size()];
		Color[] c = new Color[shown.size()];
		for (int i = 0; i < f.length; i++)
		{
			f[i] = shown.get(i).shareFraction;
			c[i] = shown.get(i).colour;
		}
		damage.setSummary(d == null ? "" : d.hint.text, f.length == 0 ? null : f, c);
	}

	/** The rows with a share, largest first: the share bar's order. */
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
		shown.sort((a, b) -> Double.compare(b.shareFraction, a.shareFraction));
		return shown;
	}

	/** The text settings changed (T-053): everything built again, once, in the new fonts. */
	void restyle()
	{
		shape = null;
		if (last != null)
		{
			apply(last);
		}
	}

	int builds()
	{
		return builds;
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
		if (!party.placement().isEmpty())
		{
			add(party.top());
		}
		if (t.warning != null)
		{
			banner(t);
		}
		if (t.unscoredNote != null)
		{
			JPanel note = SidePanelFold.card(0);
			note.setBackground(NOTE_CARD);
			note.add(new Words(t.unscoredNote, BODY));
			add(note);
		}
		if (t.damage != null || t.byTarget != null)
		{
			rows = new Rows(icons);
			damage = new SidePanelFold("damage", "Damage", rows, folds);
			if (t.byTarget != null)
			{
				String[] words = new String[t.byTarget.size()];
				String[] tips = new String[words.length];
				for (int i = 0; i < words.length; i++)
				{
					words[i] = t.byTarget.get(i).label.toLowerCase(java.util.Locale.ENGLISH);
					tips[i] = w("show." + words[i]);
				}
				// T-294: on the card's clock line, since it governs the card, Party and Damage.
				targets = new Switch(words, tips, target, this::pick);
				head.add(targets);
			}
			add(damage);
		}
		if (t.empty != null)
		{
			JPanel first = SidePanelFold.card(6);
			first.add(new Words(t.empty, SECONDARY));
			add(first);
		}
		// T-238: Tools in every state, under the rest, so a debug log can be saved after a kill too.
		JPanel tools = new JPanel(new SidePanelStack(4));
		tools.setOpaque(false);
		JPanel buttons = new JPanel(new GridLayout(1, 1));
		buttons.setOpaque(false);
		buttons.add(button("Save log", SAVE_TIP));
		tools.add(buttons);
		tools.add(new Words("", SECONDARY));
		add(new SidePanelFold("tools", "Tools", tools, folds));
		revalidate();
	}

	void banner(FightTab t)
	{
		JPanel b = new JPanel(new SidePanelStack(5));
		b.setBackground(WARNING_FILL);
		b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(WARNING_EDGE),
			new EmptyBorder(5, 6, 5, 6)));
		b.setToolTipText(SidePanelStyle.tip(t.warningWhy));
		b.add(new Words(LedgerRows.WARNING_TEXT, WARNING, Type.TITLE));
		b.add(new Words(t.warning, SECONDARY));
		b.add(button("Save debug log", SAVE_TIP));
		add(b);
	}

	JButton button(String text, String tip)
	{
		JButton b = new JButton(text);
		b.setFont(Type.SMALL.font());
		b.setForeground(VALUE);
		b.setFocusPainted(false);
		b.setMargin(new Insets(4, 4, 3, 4));
		b.setToolTipText(SidePanelStyle.tip(tip));
		b.addActionListener(e -> actions.saveDebugLog());
		return b;
	}

	/** T-099: the switch clicked: every update shows that view from now on, this one at once; T-294 the party's too. */
	void pick(int view)
	{
		target = view;
		if (repick != null)
		{
			repick.run();
		}
		if (last != null)
		{
			apply(last);
		}
	}

	static int target()
	{
		return target;
	}

	/** T-099: the switch's view before any tab is shown, for tests and renders. */
	static void useTarget(int view)
	{
		target = view;
	}

	Head head()
	{
		return head;
	}

	Rows rows()
	{
		return rows;
	}

	SidePanelFold damage()
	{
		return damage;
	}

	Switch targets()
	{
		return targets;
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
		final Rectangle luckBox = new Rectangle();
		final Rectangle dpsBox = new Rectangle();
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

		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		static int headH()
		{
			return Math.max(ICON, Type.TITLE.lineHeight() + 2 + Type.SMALL.lineHeight());
		}

		/** T-294: the switch over the figures it picks; T-319: on a line of its own, since luck is on the clock's. */
		@Override
		public void doLayout()
		{
			for (java.awt.Component s : getComponents())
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
			return SidePanelStyle.tip(clockBox.contains(e.getPoint()) ? c.live ? "Fight time so far." : null
				: luckBox.contains(e.getPoint()) ? c.luckTip : dpsBox.contains(e.getPoint()) ? c.dpsTip : null);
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
				return Type.SMALL.lineHeight();
			}

			int title()
			{
				return Type.TITLE.lineHeight();
			}

			int big()
			{
				return Type.CLOCK.lineHeight() - 4;
			}

			int text(String s, Type type, Color c, int x, int top, int room)
			{
				return owner == null ? Math.min(room, width(MEASURE_C, type, s))
					: SidePanelFold.text(g, s, type, c, x, top, room, false);
			}

			int textRight(String s, Type type, Color c, int r, int top, int room)
			{
				int tw = Math.min(room, width(MEASURE_C, type, s));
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
				box(owner == null ? null : owner.clockBox, 0, y, left + clockW, lineH);
				boolean rolled = !c.live && !Double.isNaN(c.luckP);
				Text word = rolled ? Text.title(luckText(c.luckP), luckInk(c.luckP)) : c.luckWord.text.isEmpty()
					? Text.small("rolling", SECONDARY) : c.luckWord;
				int room = right - left - clockW;
				textRight(word.text, word.type, word.colour, right, y + lineH - small() - word.type.lineHeight(), room);
				textRight(c.luckTime == null ? "luck" : "luck · " + c.luckTime, Type.SMALL, LUCK, right,
					y + lineH - small(), room);
				// T-277, T-309: the bar is always there; its marker, live, from the fifth attack.
				track(left, y + lineH + 9, right - left, c.luckP, rolled ? VALUE : luckInk(c.luckP));
				box(owner == null ? null : owner.luckBox, 0, y, w, lineH + 9 + TRACK_H + 4);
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
				box(owner == null ? null : owner.dpsBox, 0, y - 2, w, small() + 4);
				return y + small() + 9;
			}

			/** The track in luck's three strengths (the bottom quarter dim, the middle half, the top bright), {@code at} marked. */
			void track(int x, int ty, int room, double at, Color marker)
			{
				if (owner == null || room <= 4)
				{
					return;
				}
				int a = x + (int) Math.round(0.25 * room);
				int b = x + (int) Math.round(0.75 * room);
				g.setColor(LUCK_TRACK_DIM);
				g.fillRect(x, ty, a - x, TRACK_H);
				g.setColor(LUCK_TRACK_NORMAL);
				g.fillRect(a, ty, b - a, TRACK_H);
				g.setColor(LUCK_TRACK_BRIGHT);
				g.fillRect(b, ty, x + room - b, TRACK_H);
				if (Double.isNaN(at))
				{
					return;
				}
				int mx = x + (int) Math.round(Math.max(0, Math.min(1, at)) * (room - 2));
				g.setColor(marker);
				g.fillRect(mx, ty - 2, 2, TRACK_H + 4);
				owner.markerX = mx;
			}

			void box(Rectangle r, int x, int top, int bw, int bh)
			{
				if (r != null)
				{
					r.setBounds(x, top, bw, bh);
				}
			}

			String fitted(String text, List<String> shorter, int room)
			{
				for (String s : shorter)
				{
					if (width(MEASURE_C, Type.SMALL, text) <= room)
					{
						break;
					}
					text = s;
				}
				return text;
			}
		}
	}

	/** Measures text before a part is shown: the panel's fonts have fixed metrics. */
	static final JComponent MEASURE_C = new JComponent()
	{
	};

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

		List<Source> rows()
		{
			return list;
		}

		/** For tests: the sub-lines the last paint drew, in its form. */
		final List<String> subs = new ArrayList<>();

		static int small()
		{
			return Type.SMALL.lineHeight();
		}

		/** The share bar and its padding. */
		static int barHeight()
		{
			return 2 * CARD_PAD_V + BAR;
		}

		static int rowHeight()
		{
			return 17 + Type.BODY.lineHeight() + small();
		}

		static int noteHeight()
		{
			return 2 * CARD_PAD_V + small();
		}

		int top(int i)
		{
			return barHeight() + ROW_GAP + i * (rowHeight() + ROW_GAP);
		}

		/** Eric, 2026-12-27: 12 px clear under the last row's bar, or under the last note's words, as Party has. */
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
			bar(g, pad, CARD_PAD_V, w - 2 * pad, BAR, f, c);
			subs.clear();
			// T-277: the rate rows' one form, the first that fits all of them (each form shorter than the last).
			FontMetrics fm = metrics(g, Type.SMALL.font());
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
						SidePanelFold.text(g, healed, Type.SMALL, BODY, w - pad,
							y + CARD_PAD_V, w / 2, true);
					}
					SidePanelFold.text(g, note == healed ? "Boss healed" : note, Type.SMALL, note == healed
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
			int body = Type.BODY.lineHeight();
			int dw = SidePanelFold.text(g, s.damage, Type.TITLE, VALUE, r, top, w / 2,
				true);
			// T-276: a special's "(spec)" stays whole; the weapon's name gives way.
			String tail = s.name.endsWith(SPEC) ? SPEC : "";
			int room = r - dw - 6 - x;
			int tw = metrics(g, Type.BODY.font()).stringWidth(tail);
			SidePanelFold.text(g, tail, Type.BODY, VALUE, x + SidePanelFold.text(g, s.name.substring(0, s.name.length()
				- tail.length()), Type.BODY, VALUE, x, top, room - tw, false), top, tw, false);
			int sw = SidePanelFold.text(g, s.share, Type.SMALL, SECONDARY, r,
				top + body + 3, w / 2, true);
			FontMetrics fm = metrics(g, Type.SMALL.font());
			String sub = s.rate && form > 0 ? s.subShort.get(Math.min(form, s.subShort.size()) - 1) : s.sub;
			for (int k = 0; k < s.subShort.size() && fm.stringWidth(sub) > r - sw - 6 - x; k++)
			{
				sub = s.subShort.get(k);
			}
			subs.add(sub);
			SidePanelFold.text(g, sub, Type.SMALL, SECONDARY, x, top + body + 3,
				r - sw - 6 - x, false);
			g.setColor(TRACK);
			g.fillRect(x, y + h - 6, r - x, 2);
			g.setColor(s.colour);
			g.fillRect(x, y + h - 6, (int) Math.round((r - x) * Math.min(1, s.shareFraction)), 2);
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
