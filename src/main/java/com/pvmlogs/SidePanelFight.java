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
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import net.runelite.client.util.LinkBrowser;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

/**
 * The Fight tab (spec section 3.1; T-248, edition D): the kill card (or a raid's title), the boss data warning, Damage with its rows, and before the first kill one line; under them "Looks wrong?". Its parts are built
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
	/** T-357: the party member whose rows Damage shows, while they're in the table; null for yours. */
	String member;
	/** T-353: "Looks wrong?" and its buttons, after the last card in every state; no card itself. */
	final JPanel feedback = new JPanel(new SidePanelStack(BLOCK_GAP));

	SidePanelFight(Actions actions, SidePanelIcons icons)
	{
		super(new SidePanelStack(BLOCK_GAP));
		this.actions = actions;
		this.icons = icons == null ? SidePanelIcons.NONE : icons;
		setBackground(PANEL);
		setBorder(new EmptyBorder(BLOCK_GAP, SIDE_BORDER, 10, SIDE_BORDER));
		JPanel buttons = new JPanel(new GridLayout(1, 0, BLOCK_GAP, 0));
		buttons.setOpaque(false);
		buttons.add(button("Save log", SAVE_TIP, actions::saveDebugLog));
		buttons.add(button("GitHub", w("issues"), () -> LinkBrowser.browse(w("issues"))));
		feedback.setOpaque(false);
		feedback.add(new Words(w("feedback"), MUTED));
		feedback.add(buttons);
	}

	/** T-347 (Eric: "Lets' do B"): each card's border and the shadow under it, in the gaps, so no card's size changes. */
	@Override
	protected void paintComponent(Graphics g)
	{
		super.paintComponent(g);
		for (Component c : getComponents())
		{
			// The line before a fight's first attack isn't a card, nor is the last one.
			if (c != feedback && (c != head || last.card != null))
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
		String whose = member;
		member = null;
		for (PartyRow r : party(t))
		{
			if (r.sources != null && r.name.equals(whose))
			{
				member = whose;
				d = r.sources;
			}
		}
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
			damage.title = member == null ? "Damage" : member;
			rows.set(d == null ? Collections.emptyList() : d.rows, t.byTarget == null ? null
				: member == null ? t.byTarget.get(target).empty : target < 2 ? w("theirs") : null, t.healed);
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

	/** The party's rows on this side of the switch, in the table's order; none before a fight. */
	static List<PartyRow> party(FightTab t)
	{
		return t.party == null ? Collections.emptyList() : t.party.view(target).rows;
	}

	/** T-329: the party's rows besides yours; with none there's no table, as the card has your figures. */
	static int others(FightTab t)
	{
		return party(t).size() - 1;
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
			// T-329: the DPS meter's table, painted as the screen's is, with no title.
			int h = Type.SMALL.metrics.getHeight() + 4;
			Clickable party = new Clickable()
			{
				/** T-357: the member's row under the mouse, if they sent any; yours while one of theirs is on show. */
				@Override
				int at(MouseEvent e)
				{
					int i = e.getY() / h - 1;
					List<PartyRow> all = party(last);
					return i < 0 || i >= all.size() || (all.get(i).you ? member : all.get(i).sources) == null ? -1 : i;
				}

				@Override
				protected void paintComponent(Graphics g0)
				{
					Graphics2D g = (Graphics2D) g0.create();
					textHints(g);
					g.setFont(Type.SMALL.font);
					g.translate(-PartyOverlay.EDGE, -PartyOverlay.EDGE);
					PartyOverlay.paint(g, last.party.view(target), null, 0, new Dimension(getWidth() + 2 * PartyOverlay.EDGE, 0), CARD, 3, 99);
					if (hover >= 0)
					{
						// g0, as the table's paint has disposed of g.
						g0.setColor(new Color(0x20FFFFFF, true));
						g0.fillRect(0, (hover + 1) * h, getWidth(), h - 1);
					}
				}
			};
			party.onPick = i ->
			{
				// Again, or your own row: none, which is yours.
				String name = party(last).get(i).name;
				member = name.equals(member) ? null : name;
				apply(last);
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
		add(feedback);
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
				int room = right - left - clockW;
				Text word = c.luckWord;
				textRight(word.text, word.type, word.colour, right, y + lineH - small() - word.type.lineHeight, room);
				textRight(c.luckTime == null ? "luck" : "luck · " + c.luckTime, Type.SMALL, LUCK, right,
					y + lineH - small(), room);
				// T-277, T-309: the bar is always there; its marker once there's luck.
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
	 * one form, the longest that fits them all (T-085). T-353: a weapon's row opens on a click, its figures under it.
	 */
	static class Rows extends Clickable
	{
		static final int ICON_W = 36;
		static final int ICON_H = 32;
		final SidePanelIcons icons;
		List<Source> list = Collections.emptyList();
		String empty;
		String healed;
		final Map<Integer, BufferedImage> images = new HashMap<>();
		/** T-353: the rows opened by a click, by name, until clicked again: any number, through kills, for the session. */
		static final Set<String> open = new HashSet<>();

		Rows(SidePanelIcons icons)
		{
			this.icons = icons;
			onPick = i ->
			{
				String name = list.get(i).name;
				if (!open.remove(name))
				{
					open.add(name);
				}
				revalidate();
				repaint();
			};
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
				int key = key(s);
				if (key != Integer.MIN_VALUE && !images.containsKey(key))
				{
					images.put(key, null);
					java.util.function.Consumer<BufferedImage> done = img ->
					{
						images.put(key, img);
						repaint();
					};
					if (s.spriteId < 0)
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

		/** Its icon's place in {@link #images}: an item's, a sprite's, or that of none. */
		static int key(Source s)
		{
			return s.spriteId >= 0 ? -2 - s.spriteId : s.itemId >= 0 ? s.itemId : Integer.MIN_VALUE;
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

		/** Whether its figures are out: never a party member's, whose weapon may have your open one's name (T-357). */
		static boolean open(Source s)
		{
			return s.detail != null && open.contains(s.name);
		}

		/** Where row {@code i} starts, the open rows' figures above it included. */
		int top(int i)
		{
			int y = barHeight() + ROW_GAP;
			for (Source s : list.subList(0, i))
			{
				y += rowHeight() + ROW_GAP + (open(s) ? s.detail.split("\n").length * (small() + 2) + 4 : 0);
			}
			return y;
		}

		/** The row under the mouse, a weapon's or a special's; the others don't open. */
		@Override
		int at(MouseEvent e)
		{
			for (int i = 0; i < list.size(); i++)
			{
				if (e.getY() >= top(i) && e.getY() < top(i + 1) && list.get(i).detail != null)
				{
					return i;
				}
			}
			return -1;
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
				if (i == hover)
				{
					g.setColor(SEGMENT_TRACK);
					g.fillRect(0, top(i), w, top(i + 1) - top(i) - ROW_GAP);
				}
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
			BufferedImage img = images.get(key(s));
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
			if (open(s))
			{
				// T-353: its figures, a line each: what it is, actual, expected; the head has no name, luck no actual.
				y += h;
				for (String line : s.detail.split("\n"))
				{
					String[] f = line.split("\t", 3);
					text(g, f[0], Type.SMALL, SECONDARY, x, y, r - x, false);
					text(g, f[1], Type.SMALL, f[0].isEmpty() ? SECONDARY : VALUE, r - 44, y, r - x, true);
					text(g, f[2], Type.SMALL, f[1].isEmpty() ? VALUE : SECONDARY, r, y, r - x, true);
					y += small() + 2;
				}
			}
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
