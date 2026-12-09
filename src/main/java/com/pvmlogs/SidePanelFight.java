package com.pvmlogs;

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
import java.awt.event.MouseAdapter;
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

		void wholeRaid(boolean whole);
	}

	static final String SAVE_TIP = "Write the last few thousand lines of what the tracker saw to a file, with the loadout "
		+ "and settings that produced them. Press it when a figure looks wrong";

	private final Actions actions;
	private final SidePanelFold.Folds folds;
	private final SidePanelIcons icons;
	private final SidePanelPartySection party;
	/** T-099: Damage's switch, boss, adds or all, for the session. */
	private static volatile int target = SidePanelModel.DEFAULT_TARGET;
	private FightTab last;
	private String shape;
	private int builds;
	private Head head;
	private Rows rows;
	private SidePanelFold damage;
	private SidePanelFold.Switch targets;
	private Halves halves;

	SidePanelFight(Actions actions, SidePanelFold.Folds folds, SidePanelIcons icons, SidePanelPartySection party)
	{
		super(new SidePanelStack(SidePanelStyle.BLOCK_GAP));
		this.actions = actions;
		this.folds = folds;
		this.icons = icons == null ? SidePanelIcons.NONE : icons;
		this.party = party;
		setBackground(SidePanelStyle.PANEL);
		setBorder(new EmptyBorder(SidePanelStyle.BLOCK_GAP, SidePanelStyle.SIDE_BORDER, 10, SidePanelStyle.SIDE_BORDER));
	}

	/** Shows the snapshot: its parts built again only when its shape changed. */
	void apply(FightTab t)
	{
		last = t;
		final PanelSnapshot.Sources d = t.damage(target);
		final String s = t.state + "|" + (t.card != null) + (t.header != null) + (t.wholeRaid != null) + (t.warning != null)
			+ (t.unscoredNote != null) + (t.byTarget == null ? -1 : target) + (d == null) + party.placement();
		if (!s.equals(shape))
		{
			shape = s;
			build(t);
		}
		if (halves != null)
		{
			halves.whole = Boolean.TRUE.equals(t.wholeRaid);
		}
		if (head != null)
		{
			head.set(t);
		}
		if (damage != null)
		{
			rows.set(d == null ? Collections.<Source>emptyList() : d.rows, t.byTarget == null ? null
				: t.byTarget.get(target).empty, t.healed);
			if (targets != null)
			{
				targets.set(target, t.byTarget.get(target).note);
			}
			else if (d != null)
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
	private void summary(PanelSnapshot.Sources d)
	{
		final List<Source> shown = shares(d == null ? Collections.<Source>emptyList() : d.rows);
		final double[] f = new double[shown.size()];
		final Color[] c = new Color[shown.size()];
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
		final List<Source> shown = new ArrayList<>();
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

	private void build(FightTab t)
	{
		builds++;
		removeAll();
		head = null;
		rows = null;
		damage = null;
		targets = null;
		halves = null;
		if (t.wholeRaid != null)
		{
			halves = new Halves();
			add(halves);
		}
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
			final JPanel note = SidePanelFold.card(0);
			note.setBackground(SidePanelStyle.NOTE_CARD);
			note.add(new SidePanelFold.Words(t.unscoredNote, SidePanelStyle.BODY));
			add(note);
		}
		if (t.damage != null || t.byTarget != null)
		{
			rows = new Rows(icons);
			damage = new SidePanelFold("damage", "Damage", rows, folds);
			if (t.byTarget != null)
			{
				final String[] words = new String[t.byTarget.size()];
				final String[] tips = new String[words.length];
				for (int i = 0; i < words.length; i++)
				{
					words[i] = t.byTarget.get(i).label.toLowerCase(java.util.Locale.ENGLISH);
					tips[i] = words[i].equals("boss") ? "Show the boss only" : words[i].equals("adds") ? "Show the adds only"
						: "Show the boss and the adds together";
				}
				targets = new SidePanelFold.Switch(words, tips, target, this::pick);
				damage.setHintComponent(targets);
			}
			add(damage);
		}
		if (t.empty != null)
		{
			final JPanel first = SidePanelFold.card(6);
			first.add(new SidePanelFold.Words(t.empty, SidePanelStyle.SECONDARY));
			add(first);
			final JPanel tools = new JPanel(new SidePanelStack(4));
			tools.setOpaque(false);
			final JPanel buttons = new JPanel(new GridLayout(1, 1));
			buttons.setOpaque(false);
			buttons.add(button("Save log", SAVE_TIP));
			tools.add(buttons);
			tools.add(new SidePanelFold.Words("", SidePanelStyle.SECONDARY));
			add(new SidePanelFold("tools", "Tools", tools, folds));
		}
		revalidate();
	}

	private void banner(FightTab t)
	{
		final JPanel b = new JPanel(new SidePanelStack(5));
		b.setBackground(SidePanelStyle.WARNING_FILL);
		b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(SidePanelStyle.WARNING_EDGE),
			new EmptyBorder(5, 6, 5, 6)));
		b.setToolTipText(SidePanelStyle.tip(t.warningWhy));
		b.add(new SidePanelFold.Words(LedgerRows.WARNING_TEXT, SidePanelStyle.WARNING, SidePanelStyle.Type.TITLE));
		b.add(new SidePanelFold.Words(t.warning, SidePanelStyle.SECONDARY));
		b.add(button("Save debug log", SAVE_TIP));
		add(b);
	}

	private JButton button(String text, String tip)
	{
		final JButton b = new JButton(text);
		b.setFont(SidePanelStyle.Type.SMALL.font());
		b.setForeground(SidePanelStyle.VALUE);
		b.setFocusPainted(false);
		b.setMargin(new Insets(4, 4, 3, 4));
		b.setToolTipText(SidePanelStyle.tip(tip));
		b.addActionListener(e -> actions.saveDebugLog());
		return b;
	}

	/** T-099: the switch clicked: every update shows that view from now on, this one at once. */
	void pick(int view)
	{
		target = view;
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

	SidePanelFold.Switch targets()
	{
		return targets;
	}

	// ---- the room/raid switch ----

	/** The room/raid switch (spec 3.1): the side picked filled, white; the other bare, secondary. A click picks. */
	final class Halves extends JComponent
	{
		boolean whole;

		Halves()
		{
			addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					final boolean right = e.getX() >= getWidth() / 2;
					if (right != whole)
					{
						actions.wholeRaid(right);
					}
				}
			});
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(SidePanelStyle.CONTENT_WIDTH, 7 + SidePanelStyle.Type.SMALL.lineHeight());
		}

		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			final Graphics2D g = (Graphics2D) g0.create();
			SidePanelStyle.textHints(g);
			final int half = getWidth() / 2;
			g.setColor(SidePanelStyle.SELECTED);
			g.fillRect(whole ? half : 0, 0, whole ? getWidth() - half : half, getHeight());
			final String[] words = {"This room", "Whole raid"};
			for (int i = 0; i < 2; i++)
			{
				final int x = i * half;
				final int w = i == 0 ? half : getWidth() - half;
				final int tw = SidePanelFold.width(this, SidePanelStyle.Type.SMALL, words[i]);
				SidePanelFold.text(g, words[i], SidePanelStyle.Type.SMALL, (i == 1) == whole ? SidePanelStyle.VALUE
					: SidePanelStyle.SECONDARY, x + Math.max(4, (w - tw) / 2), 4, w - 8, false);
			}
			g.dispose();
		}
	}

	// ---- T-188: the kill card, or a raid's title ----

	/**
	 * The kill card (T-188, T-238): the boss's icon, name and line, the clock large, Luck across the card (its band, its
	 * seconds, the track) and the DPS line; or a raid's title, the clock on its right. Painted: its height is set by its
	 * kind and the text settings, so new figures repaint it and never lay it out. Each part's words on hover.
	 */
	static final class Head extends JComponent
	{
		static final int PAD_X = 7;
		static final int ICON = 22;
		static final int TILE_PAD = 5;
		static final int TRACK_H = 6;
		private static final Graphics2D MEASURE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		private final SidePanelIcons icons;
		private FightTab tab;
		private final Rectangle luckBox = new Rectangle();
		private final Rectangle dpsBox = new Rectangle();
		private final Rectangle clockBox = new Rectangle();
		/** Where the luck marker was painted, for tests; -1 for none. */
		int markerX = -1;

		Head(SidePanelIcons icons)
		{
			this.icons = icons;
			setToolTipText("");
		}

		void set(FightTab t)
		{
			final boolean resize = tab == null || height(tab) != height(t);
			tab = t;
			final int icon = t.card != null ? t.card.icon : t.header.icon;
			if (icon != SidePanelBossIcons.NONE)
			{
				SidePanelBossIcons.load(icon, this::repaint);
			}
			if (resize)
			{
				revalidate();
			}
			repaint();
		}

		static int height(FightTab t)
		{
			final Graphics2D g = (Graphics2D) MEASURE.create();
			g.setClip(0, 0, 0, 0);
			final int h = new Layout(g, t, SidePanelStyle.CONTENT_WIDTH, null).run();
			g.dispose();
			return h;
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(SidePanelStyle.CONTENT_WIDTH, tab == null ? 0 : height(tab));
		}

		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		@Override
		public String getToolTipText(MouseEvent e)
		{
			final KillCard c = tab == null ? null : tab.card;
			if (c == null)
			{
				return null;
			}
			return SidePanelStyle.tip(luckBox.contains(e.getPoint()) ? c.luckTip : dpsBox.contains(e.getPoint()) ? c.dpsTip
				: clockBox.contains(e.getPoint()) && c.live ? "Fight time so far." : null);
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			final Graphics2D g = (Graphics2D) g0.create();
			SidePanelStyle.textHints(g);
			markerX = -1;
			new Layout(g, tab, getWidth(), this).run();
			g.dispose();
		}

		/** One routine lays the card out and paints it: run with no owner and an empty clip, it measures. */
		private static final class Layout
		{
			private final Graphics2D g;
			private final FightTab t;
			private final int w;
			private final Head owner;
			private final int left;
			private final int right;
			private int y;

			Layout(Graphics2D g, FightTab t, int w, Head owner)
			{
				this.g = g;
				this.t = t;
				this.w = w;
				this.owner = owner;
				left = PAD_X;
				right = w - PAD_X;
			}

			private int small()
			{
				return SidePanelStyle.Type.SMALL.lineHeight();
			}

			private int title()
			{
				return SidePanelStyle.Type.TITLE.lineHeight();
			}

			private int big()
			{
				return SidePanelStyle.Type.CLOCK.lineHeight() - 4;
			}

			private int text(String s, SidePanelStyle.Type type, Color c, int x, int top, int room)
			{
				return owner == null ? Math.min(room, SidePanelFold.width(MEASURE_C, type, s))
					: SidePanelFold.text(g, s, type, c, x, top, room, false);
			}

			private int textRight(String s, SidePanelStyle.Type type, Color c, int r, int top, int room)
			{
				final int tw = Math.min(room, SidePanelFold.width(MEASURE_C, type, s));
				text(s, type, c, r - tw, top, tw);
				return tw;
			}

			int run()
			{
				return t.card != null ? card(t.card) : title(t.header);
			}

			/** A raid's title, or a fight's before its first attack: icon, name and line on the left, the clock right. */
			private int title(PanelSnapshot.Header h)
			{
				int x = 0;
				if (h.icon != SidePanelBossIcons.NONE)
				{
					if (owner != null)
					{
						SidePanelBossIcons.draw(g, h.icon, 0, 0, SidePanelBossIcons.HEADER_BOX);
					}
					x = SidePanelBossIcons.HEADER_BOX + 6;
				}
				final int clockW = textRight(h.clock.text, SidePanelStyle.Type.CLOCK, h.clock.colour, w, 0, w / 2);
				final int room = w - clockW - 6 - x;
				text(h.name.text, SidePanelStyle.Type.TITLE, h.name.colour, x, 0, room);
				text(h.sub.text, SidePanelStyle.Type.SMALL, h.sub.colour, x, title() + 4, room);
				return Math.max(title() + 4 + small(), big() + 2);
			}

			private int card(KillCard c)
			{
				if (owner != null)
				{
					g.setColor(SidePanelStyle.CARD);
					g.fillRect(0, 0, w, 10_000);
					g.setColor(c.tint);
					g.fillRect(0, 0, w, SidePanelStyle.TILE_EDGE);
				}
				y = SidePanelStyle.TILE_EDGE + 6;
				// The header: icon, name in the boss's colour, its line; "live" with its red mark, or the kill count.
				final int nameX = left + ICON + 6;
				final int headH = Math.max(ICON, title() + 2 + small());
				if (owner != null && c.icon != SidePanelBossIcons.NONE)
				{
					SidePanelBossIcons.draw(g, c.icon, left, y + (headH - ICON) / 2, ICON);
				}
				int cornerW = 0;
				if (!c.corner.isEmpty())
				{
					final int tw = textRight(c.corner, SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, right, y, w);
					cornerW = tw + (c.live ? 10 : 6);
					if (c.live && owner != null)
					{
						g.setColor(SidePanelStyle.DEAD);
						g.fillRect(right - tw - 9, y + small() / 2 - 2, 5, 5);
					}
				}
				text(c.boss, SidePanelStyle.Type.TITLE, c.tint, nameX, y, right - cornerW - nameX);
				text(fitted(c.sub, c.subShort, right - nameX), SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, nameX,
					y + title() + 2, right - nameX);
				y += headH + 7;
				if (owner != null)
				{
					g.setColor(SidePanelStyle.DIVIDER_ON_CARD);
					g.fillRect(left, y, right - left, 1);
				}
				y += 7;
				// The clock, large.
				final int clockTop = y;
				text(c.clock, SidePanelStyle.Type.CLOCK, SidePanelStyle.VALUE, left - 1, y - 2, right - left);
				y += big();
				box(owner == null ? null : owner.clockBox, 0, clockTop, w, y - clockTop);
				y += 6;
				luck(c);
				dps(c);
				return y + 7;
			}

			/**
			 * Luck across the card (T-201, T-238): its die and name; after the kill its band in its strength with luck's
			 * seconds on the right, the track under them with the kill marked; live its word and the marker where luck so
			 * far sits.
			 */
			private void luck(KillCard c)
			{
				final int valueLine = big() + 4;
				final int h = 4 + small() + 2 + valueLine + 3 + TRACK_H + 4 + 5;
				box(owner == null ? null : owner.luckBox, left, y, right - left, h);
				final int x = left + TILE_PAD;
				final int room = right - left - 2 * TILE_PAD;
				if (owner != null)
				{
					g.setColor(SidePanelStyle.PANEL);
					g.fillRect(left, y, right - left, h);
					die(g, right - TILE_PAD - 9, y + 4 + (small() - 11) / 2, 9, 11);
				}
				text("Luck", SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, x, y + 4, room);
				final int top = y + 4 + small() + 2;
				final int trackY = top + valueLine + 3 + 2;
				final boolean rolled = !c.live && !Double.isNaN(c.luckP);
				if (!rolled)
				{
					final PanelSnapshot.Text word = c.luckWord.text.isEmpty() ? PanelSnapshot.Text.small("rolling",
						SidePanelStyle.SECONDARY) : c.luckWord;
					text(word.text, word.type, word.colour, x, top + (valueLine - word.type.lineHeight()) / 2, room);
					if (c.live && !Double.isNaN(c.luckP))
					{
						track(x, trackY, room, c.luckP, SidePanelModel.luckInk(c.luckP));
					}
				}
				else
				{
					final int secondsW = c.luckTime == null ? 0 : textRight(c.luckTime, SidePanelStyle.Type.SMALL,
						SidePanelStyle.LUCK, x + room, top + (valueLine - small()) / 2, room / 2) + 6;
					text(SidePanelModel.luckText(c.luckP), SidePanelStyle.Type.TITLE, SidePanelModel.luckInk(c.luckP), x,
						top + (valueLine - title()) / 2, room - secondsW);
					track(x, trackY, room, c.luckP, SidePanelStyle.VALUE);
				}
				y += h;
			}

			/** T-199: {@code DPS 5.9 · exp 5.3}, labels muted, numbers bright; always there, so the height holds. */
			private void dps(KillCard c)
			{
				y += 4;
				int x = left + TILE_PAD;
				x += text("DPS ", SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, x, y, right - x);
				x += text(c.dps == null ? LedgerRows.UNKNOWN : c.dps, SidePanelStyle.Type.SMALL, SidePanelStyle.VALUE, x, y,
					right - x);
				if (c.expDps != null)
				{
					x += text(" · exp ", SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, x, y, right - x);
					text(c.expDps, SidePanelStyle.Type.SMALL, SidePanelStyle.BODY, x, y, right - x);
				}
				box(owner == null ? null : owner.dpsBox, 0, y - 2, w, small() + 4);
				y += small();
			}

			/** The track in luck's three strengths (the bottom quarter dim, the middle half, the top bright), {@code at} marked. */
			private void track(int x, int ty, int room, double at, Color marker)
			{
				if (owner == null || room <= 4)
				{
					return;
				}
				final int a = x + (int) Math.round(0.25 * room);
				final int b = x + (int) Math.round(0.75 * room);
				g.setColor(SidePanelStyle.LUCK_TRACK_DIM);
				g.fillRect(x, ty, a - x, TRACK_H);
				g.setColor(SidePanelStyle.LUCK_TRACK_NORMAL);
				g.fillRect(a, ty, b - a, TRACK_H);
				g.setColor(SidePanelStyle.LUCK_TRACK_BRIGHT);
				g.fillRect(b, ty, x + room - b, TRACK_H);
				final int mx = x + (int) Math.round(Math.max(0, Math.min(1, at)) * (room - 2));
				g.setColor(marker);
				g.fillRect(mx, ty - 2, 2, TRACK_H + 4);
				owner.markerX = mx;
			}

			private void box(Rectangle r, int x, int top, int bw, int bh)
			{
				if (r != null)
				{
					r.setBounds(x, top, bw, bh);
				}
			}

			private String fitted(String text, List<String> shorter, int room)
			{
				for (String s : shorter)
				{
					if (SidePanelFold.width(MEASURE_C, SidePanelStyle.Type.SMALL, text) <= room)
					{
						break;
					}
					text = s;
				}
				return text;
			}
		}

		/** A die, outlined in luck's colour: an eight-sided one. */
		static void die(Graphics2D g, int x, int y, int w, int h)
		{
			g.setColor(SidePanelStyle.LUCK);
			final int mx = x + w / 2;
			final int my = y + h * 7 / 18;
			g.drawPolygon(new int[]{mx, x + w - 1, mx, x}, new int[]{y, my, y + h - 1, my}, 4);
			final int cy = y + h * 10 / 18;
			g.drawLine(x, my, mx, cy);
			g.drawLine(mx, cy, x + w - 1, my);
			g.drawLine(mx, cy, mx, y + h - 1);
		}
	}

	/** Measures text before a part is shown: the panel's fonts have fixed metrics. */
	private static final JComponent MEASURE_C = new JComponent()
	{
	};

	// ---- Damage's rows ----

	/**
	 * Damage's body (spec 3.1, T-196): the share bar with the sources' short names, then a row per source, loa-logs
	 * style: its share painted behind it in its colour at 30%, a 36 × 32 icon (an item's image or a spell's sprite, a
	 * swatch of its colour until it comes), the name and damage, the sub-line and share. The weapon rows' sub-lines take
	 * one form, the longest that fits them all (T-085). Each row's details on hover, its ground lighter under the mouse.
	 */
	static final class Rows extends JComponent
	{
		static final int ICON_W = 36;
		static final int ICON_H = 32;
		private final SidePanelIcons icons;
		private List<Source> list = Collections.emptyList();
		private String empty;
		private String healed;
		private int hover = -1;
		private final Map<Integer, BufferedImage> images = new HashMap<>();

		Rows(SidePanelIcons icons)
		{
			this.icons = icons;
			setToolTipText("");
			final MouseAdapter mouse = new MouseAdapter()
			{
				@Override
				public void mouseMoved(MouseEvent e)
				{
					final int i = rowAt(e.getY());
					final int h = i >= 0 && list.get(i).tooltip != null ? i : -1;
					if (h != hover)
					{
						hover = h;
						repaint();
					}
				}

				@Override
				public void mouseExited(MouseEvent e)
				{
					hover = -1;
					repaint();
				}
			};
			addMouseListener(mouse);
			addMouseMotionListener(mouse);
		}

		void set(List<Source> rows, String empty, String healed)
		{
			final int before = getPreferredSize().height;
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
				final int key = s.itemId >= 0 ? s.itemId : s.spriteId >= 0 ? -2 - s.spriteId : Integer.MIN_VALUE;
				if (key != Integer.MIN_VALUE && !images.containsKey(key))
				{
					images.put(key, null);
					final java.util.function.Consumer<BufferedImage> done = img ->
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

		/** For tests: the row under the mouse (-1 for none), and the sub-lines the last paint drew, in its form. */
		int hovered()
		{
			return hover;
		}

		final List<String> subs = new ArrayList<>();

		private static int small()
		{
			return SidePanelStyle.Type.SMALL.lineHeight();
		}

		/** The share bar's card: its padding, the bar and the names under it. */
		private static int barHeight()
		{
			return 2 * SidePanelStyle.CARD_PAD_V + 8 + 3 + small();
		}

		static int rowHeight()
		{
			return 4 + Math.max(ICON_H, 4 + SidePanelStyle.Type.BODY.lineHeight() + 3 + small());
		}

		private static int noteHeight()
		{
			return 2 * SidePanelStyle.CARD_PAD_V + small();
		}

		private int top(int i)
		{
			return barHeight() + SidePanelStyle.ROW_GAP + i * (rowHeight() + SidePanelStyle.ROW_GAP);
		}

		int rowAt(int y)
		{
			for (int i = 0; i < list.size(); i++)
			{
				if (y >= top(i) && y < top(i) + rowHeight())
				{
					return i;
				}
			}
			return -1;
		}

		@Override
		public Dimension getPreferredSize()
		{
			final int notes = (empty == null ? 0 : 1) + (healed == null ? 0 : 1);
			return new Dimension(SidePanelStyle.CONTENT_WIDTH, top(list.size()) + notes * (noteHeight()
				+ SidePanelStyle.ROW_GAP) - SidePanelStyle.ROW_GAP);
		}

		@Override
		public String getToolTipText(MouseEvent e)
		{
			final int i = rowAt(e.getY());
			return i < 0 ? null : SidePanelStyle.tip(list.get(i).tooltip);
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			final Graphics2D g = (Graphics2D) g0.create();
			SidePanelStyle.textHints(g);
			final int w = getWidth();
			final int pad = SidePanelStyle.CARD_PAD_H;
			// The share bar, its largest source's name on the left and the rest's on the right.
			final List<Source> shown = shares(list);
			final double[] f = new double[shown.size()];
			final Color[] c = new Color[shown.size()];
			for (int i = 0; i < f.length; i++)
			{
				f[i] = shown.get(i).shareFraction;
				c[i] = shown.get(i).colour;
			}
			final int barTop = SidePanelStyle.CARD_PAD_V;
			SidePanelFold.bar(g, pad, barTop, w - 2 * pad, 8, f, c);
			if (!shown.isEmpty())
			{
				final List<String> rest = new ArrayList<>();
				for (int i = 1; i < shown.size(); i++)
				{
					rest.add(SidePanelModel.shortName(shown.get(i).name));
				}
				final int lw = SidePanelFold.text(g, SidePanelModel.shortName(shown.get(0).name), SidePanelStyle.Type.SMALL,
					SidePanelStyle.SECONDARY, pad, barTop + 11, (w - 2 * pad) / 2, false);
				SidePanelFold.text(g, String.join(" · ", rest), SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, w - pad,
					barTop + 11, w - 2 * pad - lw - 8, true);
			}
			g.setColor(SidePanelStyle.DIVIDER_ON_CARD);
			g.fillRect(pad, barHeight() + SidePanelStyle.ROW_GAP / 2, w - 2 * pad, 1);
			final int form = form(g, w);
			subs.clear();
			for (int i = 0; i < list.size(); i++)
			{
				row(g, list.get(i), top(i), w, i == hover, form);
			}
			int y = top(list.size());
			for (String note : new String[]{empty, healed})
			{
				if (note != null)
				{
					g.setColor(SidePanelStyle.DIVIDER_ON_CARD);
					g.fillRect(pad, y - SidePanelStyle.ROW_GAP / 2, w - 2 * pad, 1);
					if (note == healed)
					{
						SidePanelFold.text(g, healed, SidePanelStyle.Type.SMALL, SidePanelStyle.BODY, w - pad,
							y + SidePanelStyle.CARD_PAD_V, w / 2, true);
					}
					SidePanelFold.text(g, note == healed ? "Boss healed" : note, SidePanelStyle.Type.SMALL, note == healed
						? SidePanelStyle.BODY : SidePanelStyle.MUTED, pad, y + SidePanelStyle.CARD_PAD_V, w - 2 * pad, false);
					y += noteHeight() + SidePanelStyle.ROW_GAP;
				}
			}
			g.dispose();
		}

		/** The text's room in a row of width {@code w}, beside the right column's {@code rightW}. */
		private static int room(int w, int rightW)
		{
			return w - 2 - ICON_W - 6 - 6 - rightW - 6;
		}

		/** T-085: the weapon rows' one form: the first that fits every one of them. */
		private int form(Graphics2D g, int w)
		{
			final FontMetrics fm = SidePanelStyle.metrics(g, SidePanelStyle.Type.SMALL.font());
			for (int k = 0; k < 4; k++)
			{
				boolean fits = true;
				for (Source s : list)
				{
					if (s.dps != null && !s.subShort.isEmpty())
					{
						fits &= fm.stringWidth(sub(s, k)) <= room(w, fm.stringWidth(s.share));
					}
				}
				if (fits)
				{
					return k;
				}
			}
			return 3;
		}

		private static String sub(Source s, int k)
		{
			return k == 0 || s.subShort.isEmpty() ? s.sub : s.subShort.get(Math.min(k, s.subShort.size()) - 1);
		}

		private void row(Graphics2D g, Source s, int y, int w, boolean lit, int form)
		{
			final int h = rowHeight();
			g.setColor(lit ? SidePanelStyle.SELECTED : SidePanelStyle.CARD);
			g.fillRect(0, y, w, h);
			g.setColor(SidePanelStyle.alpha(s.colour, 0.30));
			g.fillRect(0, y, (int) Math.round(w * Math.max(0, Math.min(1, s.shareFraction))), h);
			final BufferedImage img = images.get(s.itemId >= 0 ? s.itemId : s.spriteId >= 0 ? -2 - s.spriteId
				: Integer.MIN_VALUE);
			final int iconX = 2;
			final int iconY = y + 2 + (h - 4 - ICON_H) / 2;
			if (img != null)
			{
				g.drawImage(img, iconX + (ICON_W - img.getWidth()) / 2, iconY + (ICON_H - img.getHeight()) / 2, null);
			}
			else
			{
				g.setColor(s.colour);
				g.fillRect(iconX + ICON_W / 2 - 4, iconY + ICON_H / 2 - 4, 8, 8);
			}
			final int x = iconX + ICON_W + 6;
			final int r = w - 6;
			final int top = y + 2 + 2;
			final int body = SidePanelStyle.Type.BODY.lineHeight();
			final int dw = SidePanelFold.text(g, s.damage, SidePanelStyle.Type.TITLE, SidePanelStyle.VALUE, r, top, w / 2,
				true);
			SidePanelFold.text(g, s.name, SidePanelStyle.Type.BODY, SidePanelStyle.VALUE, x, top, r - dw - 6 - x, false);
			final int sw = SidePanelFold.text(g, s.share, SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, r,
				top + body + 3, w / 2, true);
			final FontMetrics fm = SidePanelStyle.metrics(g, SidePanelStyle.Type.SMALL.font());
			String sub = s.dps != null ? sub(s, form) : s.sub;
			for (int k = 0; s.dps == null && k < s.subShort.size() && fm.stringWidth(sub) > r - sw - 6 - x; k++)
			{
				sub = s.subShort.get(k);
			}
			subs.add(sub);
			SidePanelFold.text(g, sub, SidePanelStyle.Type.SMALL, SidePanelStyle.SECONDARY, x, top + body + 3,
				r - sw - 6 - x, false);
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
