package com.pvmlogs;

import com.pvmlogs.PanelSnapshot.FightTab;
import com.pvmlogs.PanelSnapshot.Text;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

/**
 * The Fight tab (T-033; spec 3.1 and section 6). {@link #apply} is the only
 * way in: it rebuilds the components when the snapshot's
 * {@link FightTab#frame()} changes (a state change, a section appearing) and
 * otherwise only copies texts and colours onto the components it has, so a
 * tick never costs a {@code removeAll()} (spec 5.1). T-218: the sections whose
 * rows change in a fight (Damage, Skill, Damage taken, Targets, Rooms, Defence)
 * are slots, each rebuilt on its own when its key changes; a row more in
 * Damage, Skill or Damage taken is added in place. Swing's thread only.
 */
final class SidePanelFightTab extends JPanel implements Scrollable
{
	/** T-046: the tab paints in software and reaches the screen as one image; see {@link SidePanelBuffer}. */
	private final SidePanelBuffer buffer = new SidePanelBuffer();

	/** For tests: the tab's cached image. */
	SidePanelBuffer buffer()
	{
		return buffer;
	}

	/** Its children's repaints come through {@link #paint}, so they're buffered too. */
	@Override
	public boolean isPaintingOrigin()
	{
		return isOpaque();
	}

	/** T-218: the tab's own repaints asked for, for tests (a child's, the kill-end moment's, aren't counted). */
	private int tabRepaints;

	int tabRepaints()
	{
		return tabRepaints;
	}

	@Override
	public void repaint(long tm, int x, int y, int width, int height)
	{
		tabRepaints++;
		super.repaint(tm, x, y, width, height);
	}

	@Override
	public void paint(java.awt.Graphics g)
	{
		buffer.paint(this, g, super::paint);
	}

	/** What the tab's buttons do; the panel passes them on to the plugin. */
	interface Actions
	{
		void saveDebugLog();

		/** The room/raid switch, true for Whole raid. */
		void wholeRaid(boolean whole);

		/** A room picked in the whole raid's Rooms list: This room, on it. */
		void showRaidRoom(int index);
	}

	/** Every action a no-op, for tests and renders. */
	static final Actions NO_ACTIONS = new Actions()
	{
		public void saveDebugLog()
		{
		}

		public void wholeRaid(boolean whole)
		{
		}

		public void showRaidRoom(int index)
		{
		}
	};

	private final Actions actions;
	/** Where the Damage rows' icons come from (T-036). */
	private final SidePanelIcons icons;
	/**
	 * T-099: the Damage card's switch, Boss, Adds or All ({@link FightTab#byTarget}), for the session: in memory, as
	 * the room/raid switch is, and the same in the live tab and a kill opened from History.
	 */
	private static volatile int target = SidePanelModel.DEFAULT_TARGET;
	/** T-099: the last snapshot, shown again with the other view when the switch is clicked. */
	private FightTab last;
	private final SidePanelSection.Folds folds;
	// T-218: not final: a slot's build collects its updaters in a list of its own while this field points at it.
	private List<Consumer<FightTab>> updaters = new ArrayList<>();
	private String structure;
	private int builds;
	/** Whether this build's values have reserved their widest digits (T-046). */
	private boolean reserved;

	/**
	 * T-176: the party, on the live Fight tab only: its block after the title, and a selected member's panels in place of
	 * yours. Null on every other Fight tab (History's saved kill, a member's panels).
	 */
	private SidePanelPartySection party;

	/** T-176: the party's blocks, placed by this tab; it rebuilds when they come, go, or a member's panels take yours'. */
	void setParty(SidePanelPartySection p)
	{
		party = p;
		structure = null;
	}

	/** T-176: the party's block may have come or gone: the last snapshot again, which rebuilds only if it did. */
	void partyChanged()
	{
		if (last != null)
		{
			apply(last);
		}
	}

	/** The status line under the empty state's tools ("Exported 12 fights"), kept across rebuilds. */
	private String status = "";
	private SidePanelText statusLine;

	SidePanelFightTab(Actions actions, SidePanelSection.Folds folds)
	{
		this(actions, folds, false);
	}

	/**
	 * {@code nested}: inside another tab (the History tab's saved kill view,
	 * T-034), which has its own border, so this one has none.
	 */
	SidePanelFightTab(Actions actions, SidePanelSection.Folds folds, boolean nested)
	{
		this(actions, folds, nested, SidePanelIcons.NONE);
	}

	SidePanelFightTab(Actions actions, SidePanelSection.Folds folds, boolean nested, SidePanelIcons icons)
	{
		super(new SidePanelStack(SidePanelStyle.BLOCK_GAP));
		this.actions = actions;
		this.folds = folds;
		this.icons = icons == null ? SidePanelIcons.NONE : icons;
		setBackground(SidePanelStyle.PANEL);
		setBorder(nested ? new EmptyBorder(0, 0, 0, 0)
			: new EmptyBorder(SidePanelStyle.BLOCK_GAP, SidePanelStyle.SIDE_BORDER, 10, SidePanelStyle.SIDE_BORDER));
		setOpaque(!nested);
	}

	/** Shows the snapshot: new components only when its structure differs from the last one's. */
	void apply(FightTab snapshot)
	{
		last = snapshot;
		// T-099: the Damage card and chart of the view the switch is on; the switch's choice is in the structure.
		final FightTab tab = snapshot.showing(target);
		// T-176: where the party's block goes is part of the structure: it comes or goes.
		// T-218: the frame only; a section's own rows rebuild that section in place (its slot), never the tab.
		final String s = tab.frame() + (party == null ? "" : party.placement());
		if (!s.equals(structure))
		{
			structure = s;
			rebuild(tab);
			reserved = false;
		}
		else if (!reserved && tab.state == PanelSnapshot.State.LIVE && getWidth() > 0)
		{
			// The first update of a running fight after a build (T-046): every value takes room for its widest digits now,
			// in one layout pass, so none asks again until it gains a digit.
			reserved = true;
			reserveDigits(this);
		}
		for (Consumer<FightTab> u : updaters)
		{
			u.accept(tab);
		}
		// One paint pass for the whole update (T-046 follow-up): Swing paints each dirty component with no dirty ancestor
		// in a pass of its own, each ending in its own copy to the window, about 17 an update. With the tab dirty, every
		// child's repaint joins its pass.
		repaint();
	}

	private static void reserveDigits(java.awt.Container c)
	{
		for (java.awt.Component k : c.getComponents())
		{
			if (k instanceof SidePanelText)
			{
				((SidePanelText) k).reserveDigits();
			}
			else if (k instanceof SidePanelParts.Chip)
			{
				((SidePanelParts.Chip) k).reserveDigits();
			}
			else if (k instanceof java.awt.Container)
			{
				reserveDigits((java.awt.Container) k);
			}
		}
	}

	/**
	 * The text settings changed (T-053): the cached image goes, and the last snapshot is built again, once, in the new
	 * fonts and line heights. Nothing is rebuilt before a snapshot has come.
	 */
	void restyle(FightTab last)
	{
		buffer.drop();
		structure = null;
		if (last != null)
		{
			apply(last);
		}
	}

	/** How many times the components were built, for tests: once per structure, never per tick. */
	int builds()
	{
		return builds;
	}

	void setStatus(String text)
	{
		status = text == null ? "" : text;
		if (statusLine != null)
		{
			statusLine.set(Text.small(status, SidePanelStyle.SECONDARY));
		}
	}

	private void rebuild(FightTab tab)
	{
		builds++;
		removeAll();
		updaters.clear();
		statusLine = null;
		final boolean partyOn = party != null && !party.placement().isEmpty();
		switch (tab.state)
		{
			case EMPTY:
				// T-176: in a party, the party's line and the members listed, above the empty state's tools.
				if (partyOn)
				{
					add(party.top());
				}
				empty(tab);
				break;
			case PRE_ATTACK:
				raidSwitch(tab);
				header(tab);
				if (partyOn)
				{
					add(party.top());
				}
				banner(tab);
				break;
			default:
				// One order live and after (spec 3.1): a section that only exists after the fight just isn't there live.
				raidSwitch(tab);
				// T-188: a room's kill card in the title's place (T-202: whatever Celebrations is).
				if (tab.card != null)
				{
					killCard(tab);
				}
				else
				{
					header(tab);
				}
				// T-176: in a party, the party between the title and the tiles.
				if (partyOn)
				{
					add(party.top());
				}
				banner(tab);
				unscored(tab);
				// T-202: a run of monsters keeps its four tiles (kills, kills an hour, DPS, damage); every other view has
				// the card or its title, and the sections under it.
				tiles(tab);
				// T-218 (Eric's Hydra kill: three whole rebuilds in a fight, 12 to 15 ms each, from a weapon switch, the
				// first hit taken and a missed switch): the sections whose rows can change in a fight are each a slot,
				// rebuilt on their own when their rows do.
				slot(FightTab::damageKey, this::damage, tab);
				slot(FightTab::targetsKey, t -> listSection(t, "targets", "Targets", t.targets, x -> x.targets, false), tab);
				slot(FightTab::roomsKey, t -> listSection(t, "rooms", "Rooms", t.rooms, x -> x.rooms, true), tab);
				summaries(tab);
				break;
		}
		revalidate();
		repaint();
	}

	// ---- T-188: the kill card, and the sections under it ----

	/** T-188: the kill card in place of the title and the four tiles; values repaint it, never lay it out. */
	private void killCard(FightTab tab)
	{
		final SidePanelKillCard view = new SidePanelKillCard(tab.card, icons);
		add(view);
		updaters.add(t ->
		{
			if (t.card != null)
			{
				view.set(t.card);
			}
		});
	}

	/**
	 * T-188 (T-186: a folded section's hidden body asked for layout on every value change): a section's body is updated
	 * only while it's open. Opened, it catches up with the last snapshot at once.
	 */
	private void body(SidePanelSection section, Consumer<FightTab> update)
	{
		updaters.add(t ->
		{
			if (!section.isFolded())
			{
				update.accept(t);
			}
		});
		section.onOpen(() ->
		{
			if (last != null)
			{
				update.accept(last.showing(target));
			}
		});
	}

	/** T-188: each section's one line while folded (T-202: in every view, whatever Celebrations is). */
	private void summaries(FightTab tab)
	{
		if (tab.summaries.isEmpty())
		{
			return;
		}
		summarise(tab);
		// T-218: the sections on show as each update finds them, so a section rebuilt in its slot gets its line too.
		updaters.add(this::summarise);
	}

	private void summarise(FightTab t)
	{
		for (Component c : getComponents())
		{
			if (c instanceof SidePanelSection)
			{
				final SidePanelSection section = (SidePanelSection) c;
				final String id = section.id();
				section.setSummary(t.summaries.get(id), mark(t, id));
			}
		}
	}

	// ---- T-218: sections rebuilt on their own ----

	/** Where a slot's components go while it builds: at this index, counting up; -1 appends. */
	private int insertAt = -1;
	/** For tests: the slots rebuilt on their own so far. */
	private int slotBuilds;

	int slotBuilds()
	{
		return slotBuilds;
	}

	@Override
	protected void addImpl(Component comp, Object constraints, int index)
	{
		if (insertAt >= 0 && index == -1)
		{
			super.addImpl(comp, constraints, insertAt++);
			return;
		}
		super.addImpl(comp, constraints, index);
	}

	/**
	 * T-218: a part of the tab built by {@code build} and kept apart: its own updaters, and an invisible mark before its
	 * components, so when {@code key} changes (a row more) only it is built again, where it was, and the tab's other
	 * components and updaters stay. One layout pass for its new height.
	 */
	private void slot(java.util.function.Function<FightTab, String> key, Consumer<FightTab> build, FightTab tab)
	{
		final Slot slot = new Slot(key, build);
		final JComponent mark = new JComponent()
		{
		};
		mark.setVisible(false);
		add(mark);
		slot.mark = mark;
		slot.build(tab);
		updaters.add(slot::update);
	}

	private final class Slot
	{
		final java.util.function.Function<FightTab, String> key;
		final Consumer<FightTab> build;
		JComponent mark;
		String built;
		final List<Component> parts = new ArrayList<>();
		final List<Consumer<FightTab>> own = new ArrayList<>();

		Slot(java.util.function.Function<FightTab, String> key, Consumer<FightTab> build)
		{
			this.key = key;
			this.build = build;
		}

		/** Builds its components after its mark, and keeps the updaters they registered as its own. */
		void build(FightTab t)
		{
			final List<Consumer<FightTab>> outer = updaters;
			final List<Consumer<FightTab>> mine = new ArrayList<>();
			updaters = mine;
			final int at = indexOf(mark) + 1;
			final int before = getComponentCount();
			insertAt = at;
			try
			{
				build.accept(t);
			}
			finally
			{
				insertAt = -1;
				updaters = outer;
			}
			final int added = getComponentCount() - before;
			parts.clear();
			for (int i = 0; i < added; i++)
			{
				parts.add(getComponent(at + i));
			}
			own.clear();
			own.addAll(mine);
			built = key.apply(t);
		}

		void update(FightTab t)
		{
			if (!key.apply(t).equals(built))
			{
				for (Component c : parts)
				{
					remove(c);
				}
				build(t);
				slotBuilds++;
				if (t.state == PanelSnapshot.State.LIVE && getWidth() > 0)
				{
					for (Component c : parts)
					{
						if (c instanceof java.awt.Container)
						{
							reserveDigits((java.awt.Container) c);
						}
					}
				}
				SidePanelParts.relayout(SidePanelFightTab.this);
				return;
			}
			for (Consumer<FightTab> u : own)
			{
				u.accept(t);
			}
		}
	}

	/** T-218: where {@code c} is among {@code parent}'s children; their count when it isn't one. */
	private static int indexIn(java.awt.Container parent, Component c)
	{
		final Component[] all = parent.getComponents();
		for (int i = 0; i < all.length; i++)
		{
			if (all[i] == c)
			{
				return i;
			}
		}
		return all.length;
	}

	private int indexOf(Component c)
	{
		final Component[] all = getComponents();
		for (int i = 0; i < all.length; i++)
		{
			if (all[i] == c)
			{
				return i;
			}
		}
		return all.length;
	}

	/** T-196: a folded section's small picture, or null. */
	private static PanelSnapshot.Mark mark(FightTab t, String id)
	{
		return t.clear == null ? null : t.clear.marks.get(id);
	}

	// ---- sections ----

	private void raidSwitch(FightTab tab)
	{
		if (tab.wholeRaid == null)
		{
			return;
		}
		final JPanel row = new JPanel(new GridLayout(1, 2, 0, 0));
		row.setOpaque(false);
		final Segment room = new Segment("This room", () -> actions.wholeRaid(false));
		final Segment raid = new Segment("Whole raid", () -> actions.wholeRaid(true));
		row.add(room);
		row.add(raid);
		add(row);
		updaters.add(t ->
		{
			final boolean whole = Boolean.TRUE.equals(t.wholeRaid);
			raid.select(whole);
			room.select(!whole);
		});
	}

	/**
	 * One side of the room/raid switch (spec 3.1): selected is {@code #3C3C3C}
	 * with white text, the other no fill and Secondary. Drawn by the panel rather
	 * than a look-and-feel toggle, whose own fills would win.
	 */
	static final class Segment extends JPanel
	{
		private final SidePanelText label;
		private boolean selected;

		Segment(String text, Runnable onClick)
		{
			super(new java.awt.GridBagLayout());
			setBorder(new EmptyBorder(4, 4, 3, 4));
			label = new SidePanelText(Text.small(text, SidePanelStyle.SECONDARY), false);
			add(label);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					if (!selected)
					{
						onClick.run();
					}
				}
			});
			select(false);
		}

		void select(boolean on)
		{
			selected = on;
			setOpaque(on);
			setBackground(on ? SidePanelStyle.SELECTED : SidePanelStyle.PANEL);
			label.set(Text.small(label.getText(), on ? SidePanelStyle.VALUE : SidePanelStyle.SECONDARY));
			repaint();
		}

		boolean isSelected()
		{
			return selected;
		}
	}

	private void header(FightTab tab)
	{
		final JPanel header = new JPanel(new BorderLayout(6, 0));
		header.setOpaque(false);
		final JPanel left = SidePanelParts.stack(4);
		final SidePanelText name = new SidePanelText(tab.header.name, false);
		final SidePanelText sub = new SidePanelText(tab.header.sub, false);
		sub.setShort(tab.header.subShort);
		left.add(name);
		left.add(sub);
		// T-052: the target's tracked Defence while the fight runs, from the first drain; the structure says whether.
		final SidePanelText defence = tab.header.defence.isEmpty() ? null : new SidePanelText(tab.header.defence, false);
		if (defence != null)
		{
			left.add(defence);
		}
		final SidePanelText clock = new SidePanelText(tab.header.clock, true);
		// The boss's game icon before its name (T-054), only when it has one; the structure says whether.
		final SidePanelBossIcons.View icon = tab.header.icon == SidePanelBossIcons.NONE ? null
			: new SidePanelBossIcons.View(tab.header.icon, SidePanelBossIcons.HEADER_BOX);
		if (icon != null)
		{
			header.add(icon, BorderLayout.WEST);
		}
		header.add(left, BorderLayout.CENTER);
		header.add(clock, BorderLayout.EAST);
		add(header);
		updaters.add(t ->
		{
			name.set(t.header.name, t.header.suffix);
			sub.set(t.header.sub);
			sub.setShort(t.header.subShort);
			clock.set(t.header.clock);
			if (icon != null)
			{
				icon.set(t.header.icon);
			}
			if (defence != null)
			{
				defence.set(t.header.defence);
			}
		});
	}

	private void banner(FightTab tab)
	{
		if (tab.banner == null)
		{
			return;
		}
		final JPanel b = SidePanelParts.banner();
		b.add(new SidePanelText(Text.title(LedgerRows.WARNING_TEXT, SidePanelStyle.WARNING), false));
		final SidePanelParts.Paragraph text = new SidePanelParts.Paragraph(tab.banner.text, SidePanelStyle.SECONDARY,
			SidePanelStyle.Type.SMALL, SidePanelStyle.CONTENT_WIDTH - 14);
		b.add(text);
		final JButton save = button("Save debug log", SidePanelStyle.VALUE);
		save.setToolTipText(SidePanelStyle.tip("Write the last few thousand lines of what the tracker saw to a file, with the loadout and "
			+ "settings that produced them"));
		save.addActionListener(e -> actions.saveDebugLog());
		b.add(save);
		add(b);
		updaters.add(t ->
		{
			text.set(t.banner.text, SidePanelStyle.SECONDARY);
			b.setToolTipText(SidePanelStyle.tip(t.banner.reason));
		});
	}

	private void unscored(FightTab tab)
	{
		if (tab.unscoredNote == null)
		{
			return;
		}
		final JPanel card = SidePanelParts.card(0);
		card.setBackground(SidePanelStyle.NOTE_CARD);
		final SidePanelParts.Paragraph text = new SidePanelParts.Paragraph(tab.unscoredNote, SidePanelStyle.BODY,
			SidePanelStyle.Type.SMALL, SidePanelStyle.CONTENT_WIDTH - 14);
		card.add(text);
		add(card);
		updaters.add(t -> text.set(t.unscoredNote, SidePanelStyle.BODY));
	}

	private void listSection(FightTab tab, String id, String title, PanelSnapshot.ListRows rows,
		java.util.function.Function<FightTab, PanelSnapshot.ListRows> get, boolean clickable)
	{
		if (rows == null)
		{
			return;
		}
		final JPanel list = SidePanelParts.stack(SidePanelStyle.ROW_GAP);
		final List<SidePanelParts.ListRowView> views = new ArrayList<>();
		for (int i = 0; i < rows.rows.size(); i++)
		{
			final SidePanelParts.ListRowView v = new SidePanelParts.ListRowView(rows.rows.get(i));
			if (clickable)
			{
				final int index = i;
				selectable(v, () -> actions.showRaidRoom(index));
			}
			views.add(v);
			list.add(v);
		}
		final SidePanelSection section = new SidePanelSection(id, title, rows.hint, list, folds);
		add(section);
		updaters.add(t -> section.setHint(get.apply(t).hint));
		body(section, t ->
		{
			final PanelSnapshot.ListRows now = get.apply(t);
			for (int i = 0; i < views.size(); i++)
			{
				views.get(i).set(now.rows.get(i));
			}
		});
	}

	private void tiles(FightTab tab)
	{
		if (tab.tiles == null)
		{
			return;
		}
		final JPanel grid = new JPanel(new GridLayout(2, 2, SidePanelStyle.TILE_GAP, SidePanelStyle.TILE_GAP));
		grid.setOpaque(false);
		final List<SidePanelStatTile> views = new ArrayList<>();
		for (PanelSnapshot.Tile t : tab.tiles)
		{
			final SidePanelStatTile v = new SidePanelStatTile(t);
			// T-118: Luck's and Execution's time is in ticks; say what a tick is. T-126: Execution's adds its sum.
			if ("Luck".equals(t.label.text))
			{
				// T-194: with the roll's words first.
				v.setToolTipText(SidePanelStyle.tip(t.tooltip != null ? t.tooltip : SidePanelModel.TICK_NOTE));
			}
			else if (t.tooltip != null)
			{
				// T-134: the DPS tile's parts.
				v.setToolTipText(SidePanelStyle.tip(t.tooltip));
			}
			views.add(v);
			grid.add(v);
		}
		add(grid);
		updaters.add(t ->
		{
			for (int i = 0; i < views.size(); i++)
			{
				views.get(i).set(t.tiles.get(i));
				// T-126: a tile's tooltip moves with its figures; text only, set when it changes.
				final String tip = t.tiles.get(i).tooltip;
				if (tip != null && !SidePanelStyle.tip(tip).equals(views.get(i).getToolTipText()))
				{
					views.get(i).setToolTipText(SidePanelStyle.tip(tip));
				}
			}
		});
	}

	private void damage(FightTab tab)
	{
		if (tab.damage == null && tab.byTarget == null)
		{
			return;
		}
		final JPanel list = SidePanelParts.stack(SidePanelStyle.ROW_GAP);
		// T-196: under the card, the share bar first: each source's share of your damage as a picture.
		final SidePanelShareBar shares = tab.damage != null ? new SidePanelShareBar(tab.damage.rows) : null;
		if (shares != null)
		{
			final JPanel box = SidePanelParts.card(0);
			box.add(shares);
			list.add(box);
		}
		final List<SidePanelParts.SourceRowView> rows = new ArrayList<>();
		// T-085: the weapon rows' sub-lines in one form, the longest that fits them all.
		final SidePanelText.FormGroup forms = new SidePanelText.FormGroup();
		for (PanelSnapshot.Source s : tab.damage == null ? java.util.Collections.<PanelSnapshot.Source>emptyList()
			: tab.damage.rows)
		{
			final SidePanelParts.SourceRowView v = new SidePanelParts.SourceRowView(s, icons, forms);
			rows.add(v);
			list.add(v);
		}
		final String empty = tab.byTarget == null ? null : tab.byTarget.get(tab.target).empty;
		if (empty != null)
		{
			// T-105: a side with nothing scored (the Sire's respiratory systems, Zulrah's snakelings) says so.
			final JPanel card = SidePanelParts.card(0);
			card.add(new SidePanelParts.Paragraph(empty, SidePanelStyle.MUTED, SidePanelStyle.Type.SMALL,
				SidePanelStyle.CONTENT_WIDTH - 14));
			list.add(card);
		}
		// T-196: the boss's healing, only when it isn't 0 (was in Details).
		final SidePanelParts.Line healed = tab.clear != null && tab.clear.healed != null
			? new SidePanelParts.Line(tab.clear.healed) : null;
		if (healed != null)
		{
			final JPanel box = SidePanelParts.card(0);
			box.add(healed);
			list.add(box);
		}
		// With the switch the text hint is empty from the start, so it reserves no width beside it.
		final SidePanelSection section = new SidePanelSection("damage", "Damage", tab.damage == null
			|| tab.byTarget != null ? Text.NONE : tab.damage.hint, list, folds);
		// T-105: the switch is the header's hint, boss · adds · all; its tooltip holds the damage, time and the note.
		final TargetSwitch words = tab.byTarget == null ? null : new TargetSwitch(tab, this::pick);
		if (words != null)
		{
			section.setHintComponent(words);
		}
		add(section);
		if (words == null && tab.damage != null && tab.damage.tooltip != null)
		{
			// T-199: what's against expected, and the thrall's damage outside it.
			section.setTooltip(tab.damage.tooltip);
		}
		updaters.add(t ->
		{
			if (words != null)
			{
				words.set(t.target, t.byTarget.get(t.target).note);
			}
			else
			{
				section.setHint(t.damage.hint);
				if (t.damage.tooltip != null)
				{
					section.setTooltip(t.damage.tooltip);
				}
			}
		});
		body(section, t ->
		{
			// T-218: a source more or fewer (a weapon switched to, a burn) is a row added or taken away in place.
			final int want = t.damage == null ? 0 : t.damage.rows.size();
			if (want != rows.size())
			{
				while (rows.size() > want)
				{
					list.remove(rows.remove(rows.size() - 1));
				}
				// After the last row, or the share bar's box when there's none.
				int at = rows.isEmpty() ? (shares != null ? 1 : 0) : indexIn(list, rows.get(rows.size() - 1)) + 1;
				while (rows.size() < want)
				{
					final SidePanelParts.SourceRowView v = new SidePanelParts.SourceRowView(t.damage.rows.get(rows.size()),
						icons, forms);
					list.add(v, Math.min(at++, list.getComponentCount()));
					rows.add(v);
				}
				SidePanelParts.relayout(list);
			}
			for (int i = 0; i < rows.size(); i++)
			{
				rows.get(i).set(t.damage.rows.get(i));
			}
			if (shares != null)
			{
				shares.set(t.damage.rows);
			}
			if (healed != null && t.clear != null && t.clear.healed != null)
			{
				healed.set(t.clear.healed);
			}
		});
	}

	/**
	 * T-207 (Eric: "It's not clear that you can click dmg luck skill to change the graphs. Same with boss and adds in
	 * damage"): a small segmented control, painted: a track with a pill a choice, the chosen one filled with white text,
	 * the others in secondary text. Under the mouse a pill gets a lighter ground and the hand cursor; each has its own
	 * tooltip. Its clicks are its own, so a click on it never folds the header. A hover or a pick is a repaint; it lays
	 * nothing out (its width is its words', set once).
	 */
	static class Segmented extends javax.swing.JComponent
	{
		static final int PAD_X = 4;
		static final int GAP = 1;
		static final int INSET = 1;
		private final String[] words;
		private final String[] tips;
		private final java.util.function.IntConsumer onPick;
		private int picked;
		private int hover = -1;
		/** A note after the choice's own tooltip (Damage's: the damage and time on that view); null for none. */
		private String note;

		Segmented(String[] words, String[] tips, int picked, java.util.function.IntConsumer onPick)
		{
			this.words = words.clone();
			this.tips = tips.clone();
			this.picked = picked;
			this.onPick = onPick;
			setOpaque(false);
			// Registers it with the tooltip manager; the text is per pill (getToolTipText(MouseEvent)).
			setToolTipText("");
			final MouseAdapter mouse = new MouseAdapter()
			{
				@Override
				public void mouseMoved(MouseEvent e)
				{
					hover(at(e.getX()));
				}

				@Override
				public void mouseEntered(MouseEvent e)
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
					if (i >= 0 && i != Segmented.this.picked)
					{
						Segmented.this.onPick.accept(i);
					}
				}
			};
			addMouseListener(mouse);
			addMouseMotionListener(mouse);
		}

		private java.awt.FontMetrics metrics()
		{
			return SidePanelStyle.metrics(this, SidePanelStyle.Type.SMALL.font());
		}

		private int pillWidth(int i)
		{
			return metrics().stringWidth(words[i]) + 2 * PAD_X;
		}

		/** The pill {@code i}'s box, in this component. */
		java.awt.Rectangle pill(int i)
		{
			int x = INSET;
			for (int k = 0; k < i; k++)
			{
				x += pillWidth(k) + GAP;
			}
			return new java.awt.Rectangle(x, INSET, pillWidth(i), getHeight() - 2 * INSET);
		}

		/** The pill under {@code x}; -1 for none. */
		int at(int x)
		{
			for (int i = 0; i < words.length; i++)
			{
				final java.awt.Rectangle r = pill(i);
				if (x >= r.x && x < r.x + r.width)
				{
					return i;
				}
			}
			return -1;
		}

		@Override
		public java.awt.Dimension getPreferredSize()
		{
			int w = 2 * INSET + (words.length - 1) * GAP;
			for (int i = 0; i < words.length; i++)
			{
				w += pillWidth(i);
			}
			return new java.awt.Dimension(w, SidePanelStyle.Type.SMALL.lineHeight() + 2 + 2 * INSET);
		}

		@Override
		public java.awt.Dimension getMaximumSize()
		{
			return getPreferredSize();
		}

		@Override
		protected void paintComponent(java.awt.Graphics g0)
		{
			final java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
			SidePanelStyle.textHints(g);
			g.setColor(SidePanelStyle.SEGMENT_TRACK);
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setFont(SidePanelStyle.Type.SMALL.font());
			final java.awt.FontMetrics fm = SidePanelStyle.metrics(g, SidePanelStyle.Type.SMALL.font());
			for (int i = 0; i < words.length; i++)
			{
				final java.awt.Rectangle r = pill(i);
				if (i == picked || i == hover)
				{
					g.setColor(i == picked ? SidePanelStyle.SEGMENT_ON : SidePanelStyle.SEGMENT_HOVER);
					g.fillRect(r.x, r.y, r.width, r.height);
				}
				g.setColor(i == picked ? SidePanelStyle.VALUE : SidePanelStyle.SECONDARY);
				g.drawString(words[i], r.x + PAD_X, r.y + (r.height - fm.getHeight()) / 2 + fm.getAscent());
			}
			g.dispose();
		}

		@Override
		public String getToolTipText(MouseEvent e)
		{
			final int i = at(e.getX());
			final String own = i < 0 ? null : tips[i];
			final String text = own == null ? note : note == null ? own : own + "<br>" + note;
			return text == null ? null : SidePanelStyle.tip(text);
		}

		/** The choice picked and the note after each tooltip; a repaint. */
		void set(int picked, String note)
		{
			this.picked = picked;
			this.note = note;
			repaint();
		}

		/** The pill under the mouse, -1 for none: the hand cursor over a choice not picked. A repaint. */
		void hover(int i)
		{
			if (i == hover)
			{
				return;
			}
			hover = i;
			setCursor(i >= 0 && i != picked ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
			repaint();
		}

		/** For tests: the words, the one picked, the one hovered, and a choice's own tooltip. */
		List<String> words()
		{
			return java.util.Arrays.asList(words);
		}

		int picked()
		{
			return picked;
		}

		int hovered()
		{
			return hover;
		}

		String tip(int i)
		{
			return tips[i];
		}
	}

	/**
	 * T-105: the Damage card's switch in its header, {@code boss · adds · all}; a click on a choice picks that view.
	 * T-207: drawn as a segmented control (see {@link Segmented}); the view's note (its damage, time and what isn't
	 * scored) follows each choice's tooltip.
	 */
	static final class TargetSwitch extends Segmented
	{
		TargetSwitch(FightTab tab, java.util.function.IntConsumer onPick)
		{
			super(labels(tab), tips(tab), tab.target, onPick);
			set(tab.target, tab.byTarget.get(tab.target).note);
		}

		private static String[] labels(FightTab tab)
		{
			final String[] out = new String[tab.byTarget.size()];
			for (int i = 0; i < out.length; i++)
			{
				out[i] = tab.byTarget.get(i).label.toLowerCase(java.util.Locale.ENGLISH);
			}
			return out;
		}

		/** Each choice in plain words. */
		static String[] tips(FightTab tab)
		{
			final String[] out = new String[tab.byTarget.size()];
			for (int i = 0; i < out.length; i++)
			{
				final String w = tab.byTarget.get(i).label.toLowerCase(java.util.Locale.ENGLISH);
				out[i] = w.equals("boss") ? "Show the boss only" : w.equals("adds") ? "Show the adds only"
					: w.equals("all") ? "Show the boss and the adds together" : "Show " + w;
			}
			return out;
		}
	}

	/** T-099: the switch clicked: every tab shows that view from now on, this one at once. */
	void pick(int view)
	{
		target = view;
		if (last != null)
		{
			apply(last);
		}
	}

	/** T-099: the switch's view, for tests: {@link SidePanelModel#DEFAULT_TARGET} until one is clicked. */
	static int target()
	{
		return target;
	}

	/** T-099: back to the default, for tests. */
	static void resetTarget()
	{
		useTarget(SidePanelModel.DEFAULT_TARGET);
	}

	/** T-099: the switch on this view before any tab is shown, for the renders. */
	static void useTarget(int view)
	{
		target = view;
	}

	/** T-238: one plain line, then Tools with the Save debug log button and its status line. */
	private void empty(FightTab tab)
	{
		final JPanel first = SidePanelParts.card(6);
		first.add(new SidePanelParts.Paragraph(tab.empty.text, SidePanelStyle.SECONDARY, SidePanelStyle.Type.SMALL,
			SidePanelStyle.CONTENT_WIDTH - 14));
		add(first);

		final JPanel tools = SidePanelParts.stack(4);
		tools.add(new ToolButtons(actions));
		statusLine = new SidePanelText(Text.small(status, SidePanelStyle.SECONDARY), false);
		tools.add(statusLine);
		add(new SidePanelSection("tools", "Tools", Text.NONE, tools, folds));
	}

	/** The Tools row (spec 3.2). T-238: Save debug log alone. */
	static final class ToolButtons extends JPanel
	{
		ToolButtons(Actions actions)
		{
			super(new GridLayout(1, 1, SidePanelStyle.TILE_GAP, SidePanelStyle.TILE_GAP));
			setOpaque(false);
			final JButton log = button("Save log", SidePanelStyle.VALUE);
			log.setToolTipText(SidePanelStyle.tip("Write the last few thousand lines of what the tracker saw to a file, with the loadout and "
				+ "settings that produced them. Press it when a figure looks wrong"));
			log.addActionListener(e -> actions.saveDebugLog());
			add(log);
		}
	}

	static JButton button(String text, Color colour)
	{
		final JButton b = new JButton(text);
		b.setFont(SidePanelStyle.Type.SMALL.font());
		b.setForeground(colour);
		b.setFocusPainted(false);
		b.setMargin(new Insets(4, 4, 3, 4));
		return b;
	}

	/** Hover and click on a list row; the row's own fill is the card's. */
	private static void selectable(JPanel row, Runnable onClick)
	{
		row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		row.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				row.setBackground(SidePanelStyle.SELECTED);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				row.setBackground(SidePanelStyle.CARD);
			}

			@Override
			public void mouseClicked(MouseEvent e)
			{
				onClick.run();
			}
		});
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
