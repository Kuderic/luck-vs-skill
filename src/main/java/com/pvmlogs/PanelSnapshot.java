package com.pvmlogs;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Everything the side panel shows for one tick, already worked out and
 * formatted (T-033; spec section 5.1). Built on the client thread at the end of
 * {@code onGameTick}, then handed to Swing's thread, which only copies the
 * texts and colours onto components that already exist. Immutable: nothing in
 * here points back at the scope classes the client thread keeps writing.
 * <p>
 * Every list is unmodifiable and every text carries its own colour and type,
 * so the view makes no decisions of its own.
 */
final class PanelSnapshot
{
	final FightTab fight;

	PanelSnapshot(FightTab fight)
	{
		this(fight, null, null);
	}

	/** T-125: the party, on the Fight tab since T-176; null when it wasn't read. */
	final PartyTab party;

	/** T-238: the middle place was the Trip tab's, always null now, so callers' calls stand as they were. */
	PanelSnapshot(FightTab fight, Void noTrip, PartyTab party)
	{
		this.fight = fight;
		this.party = party;
	}

	// ---- T-125: the party (on the Fight tab since T-176) ----
	/**
	 * The party's block (T-125; on the Fight tab since T-176): the meter's rows, or the party's line with the members
	 * listed by name before anyone shares (T-129, T-167). T-247: no chart, no click-in.
	 */
	static final class PartyTab
	{
		final boolean sharing;
		final String empty;
		/** The room or raid: {@code Zebak}; its clock is {@link #clock}. */
		final String where;
		/** {@code party 79.1 dps}. */
		final String partyDps;
		/** The room/raid switch: null outside a raid. */
		final Boolean wholeRaid;
		/** After the room: damage, not DPS, in the first column. */
		final boolean after;
		final List<PartyRow> rows;
		/** The scope's clock. */
		final String clock;
		/** T-130: the party it's for (RuneLite's party id, 0 out of one). */
		long partyKey;
		/** T-209: the party members in the scope's fight, by id; null where that isn't known. */
		java.util.Set<Long> inFight;
		/** T-208: the members not seen in the fight ({@code not in this fight: 1}) and their names; null for none. */
		String away;
		String awayTip;

		PartyTab away(String line, String tip)
		{
			this.away = line;
			this.awayTip = tip;
			return this;
		}

		PartyTab party(long key)
		{
			this.partyKey = key;
			return this;
		}

		PartyTab inFight(java.util.Set<Long> ids)
		{
			this.inFight = ids;
			return this;
		}

		PartyTab(String where, String partyDps, Boolean wholeRaid, boolean after, List<PartyRow> rows, String clock)
		{
			this.sharing = true;
			this.empty = null;
			this.where = where;
			this.partyDps = partyDps;
			this.wholeRaid = wholeRaid;
			this.after = after;
			this.rows = list(rows);
			this.clock = clock;
		}

		private PartyTab(String empty, List<PartyRow> listed)
		{
			this.sharing = false;
			this.empty = empty;
			this.where = "";
			this.partyDps = "";
			this.wholeRaid = null;
			this.after = false;
			this.rows = list(listed);
			this.clock = "";
		}

		static PartyTab empty(String why)
		{
			return new PartyTab(why, null);
		}

		/** T-167: empty, with the members who haven't shared listed by name. */
		static PartyTab empty(String why, List<PartyRow> listed)
		{
			return new PartyTab(why, listed);
		}

		/** What decides the block's components: rows are painted, so only their number, the switches and the away line. */
		String structure()
		{
			return !sharing ? "empty|" + empty + (rows.isEmpty() ? "" : "|listed" + rows.size()) : "rows" + rows.size()
				+ (wholeRaid == null ? "" : wholeRaid ? "|raid" : "|room") + (after ? "|after" : "") + (away == null ? ""
				: "|away");
		}

		/** A member's row by id; null for none (others and listed rows aren't members). */
		PartyRow row(long id)
		{
			for (PartyRow r : rows)
			{
				if (r.id == id && !r.others)
				{
					return r;
				}
			}
			return null;
		}
	}

	/**
	 * A meter row: a sharing member (you among them), or others: the damage no sharing member accounts for, taken as the
	 * members' not running Luck vs Skill (T-167, T-216), or a party member listed without figures. T-247: each member's
	 * damage and expected damage (DPS and expected DPS live) and luck.
	 */
	static final class PartyRow
	{
		static final long OTHERS_ID = -1;
		final long id;
		final String name;
		final boolean you;
		final boolean left;
		final boolean others;
		final Color colour;
		/** The bar: this row's damage against the top's, 0 to 1. */
		final double fill;
		/** Damage, DPS and share, as written. */
		final String[] dmg;
		/** T-167: muted after the name, its shorter forms after it, longest first; null for none. */
		final String hint;
		final List<String> hintShort;
		/** T-167: the row's tooltip for others and listed members; null for a member's. */
		final String tip;
		/** T-167: a party member listed without figures: no values. */
		final boolean listed;
		/** T-169: the dev loopback's echo of your own figures: shown, never counted. */
		boolean echo;
		/** T-208: luck's percentile for the mini track (NaN for none) and its words for the tooltip. */
		double luckP = Double.NaN;
		String luckWords = "";
		/** Whether the fight is still on: the first columns are DPS and expected DPS. */
		boolean live;
		/** T-216: the row's DPS, as a number for the live sort and as written; 0 and empty for none. */
		double rate;
		String rateText = "";
		/**
		 * T-247 (Eric, 12-08: "Expected value is important for knowing which player in the party did the most damage
		 * without luck as a factor"): expected damage and expected DPS, as numbers for the sort and as written; NaN and
		 * empty for none (others, a sender with no expectation).
		 */
		double expected = Double.NaN;
		double expRate = Double.NaN;
		String expText = "";
		String expRateText = "";
		/** T-216: the members not running Luck vs Skill: estimated from other players' splats, said so on hover. */
		boolean estimate;
		/** T-128: their Discord picture; null for none, when the colour swatch stands in. */
		java.awt.image.BufferedImage avatar;

		PartyRow(long id, String name, boolean you, boolean left, Color colour, double fill, String[] dmg)
		{
			this(id, name, you, left, false, colour, fill, dmg, null, null, null, false);
		}

		private PartyRow(long id, String name, boolean you, boolean left, boolean others, Color colour, double fill,
			String[] dmg, String hint, List<String> hintShort, String tip, boolean listed)
		{
			this.id = id;
			this.name = name;
			this.you = you;
			this.left = left;
			this.others = others;
			this.colour = colour;
			this.fill = fill;
			this.dmg = dmg;
			this.hint = hint;
			this.hintShort = list(hintShort);
			this.tip = tip;
			this.listed = listed;
		}

		/** T-208: this row with its luck. */
		PartyRow luck(double luckP, String luckWords, boolean live)
		{
			this.luckP = luckP;
			this.luckWords = luckWords;
			this.live = live;
			return this;
		}

		PartyRow echo(boolean echo)
		{
			this.echo = echo;
			return this;
		}

		/** T-216: this row with its DPS. */
		PartyRow rate(double rate, String text)
		{
			this.rate = rate;
			this.rateText = text == null ? "" : text;
			return this;
		}

		/** T-247: this row with its expected damage and expected DPS. */
		PartyRow expected(double expected, String text, double rate, String rateText)
		{
			this.expected = expected;
			this.expText = text;
			this.expRate = rate;
			this.expRateText = rateText;
			return this;
		}

		/** T-128: this row with its picture. */
		PartyRow with(java.awt.image.BufferedImage avatar)
		{
			this.avatar = avatar;
			return this;
		}

		/** T-216: the first column: DPS live, damage after. */
		String first()
		{
			return live && !rateText.isEmpty() ? rateText : dmg[0];
		}

		/** T-247: the expected column: expected DPS live, expected damage after. */
		String exp()
		{
			return live ? expRateText : expText;
		}

		static PartyRow others(double fill, String[] dmg, Color colour)
		{
			return new PartyRow(OTHERS_ID, "others", false, false, true, colour, fill, dmg, null, null,
				SidePanelParty.OTHERS_NOTE, false);
		}

		/**
		 * T-216: the members not running Luck vs Skill in the fight: one by their picture and name ({@code id} theirs), or
		 * two or more as {@code N members} ({@link #OTHERS_ID}); "~" before the figures, what they are on hover.
		 */
		static PartyRow estimate(long id, String name, java.awt.image.BufferedImage avatar, String tip, double fill,
			String[] dmg, Color colour)
		{
			final PartyRow r = new PartyRow(id, name, false, false, true, colour, fill, dmg, null, null, tip, false);
			r.avatar = avatar;
			r.estimate = true;
			return r;
		}

		/** T-167: a party member without figures, by name and picture: no bar, no values. */
		static PartyRow listed(long id, String name, java.awt.image.BufferedImage avatar, String hint,
			List<String> hintShort, String tip)
		{
			final PartyRow r = new PartyRow(id, name, false, false, true, SidePanelParty.OTHERS, 0,
				new String[]{"", "", ""}, hint, hintShort, tip, true);
			r.avatar = avatar;
			return r;
		}

		/** T-167: a person's row (a member, or others taken as one), not the plain others: it keeps a picture's place. */
		boolean person()
		{
			return !others || id != OTHERS_ID;
		}
	}

	/** Which of the spec's Fight-tab states (section 6) this is. */
	enum State
	{
		/** 1: no fight this session. */
		EMPTY,
		/** 2: a fight is open and nothing has been thrown in its room yet. */
		PRE_ATTACK,
		/** 3: at least one attack, not ended. */
		LIVE,
		/** 4: ended and killed. */
		DEAD,
		/** 5: ended without a kill. */
		ENDED
	}

	/** One piece of text with its colour and type role. */
	static final class Text
	{
		static final Text NONE = new Text("", SidePanelStyle.VALUE, SidePanelStyle.Type.SMALL);

		final String text;
		final Color colour;
		final SidePanelStyle.Type type;

		Text(String text, Color colour, SidePanelStyle.Type type)
		{
			// T-201: only what the panel's fonts can draw (a minus sign as a hyphen, an arrow as "to").
			this.text = text == null ? "" : SidePanelStyle.drawable(text);
			this.colour = colour;
			this.type = type;
		}

		static Text small(String text, Color colour)
		{
			return new Text(text, colour, SidePanelStyle.Type.SMALL);
		}

		static Text title(String text, Color colour)
		{
			return new Text(text, colour, SidePanelStyle.Type.TITLE);
		}

		static Text body(String text, Color colour)
		{
			return new Text(text, colour, SidePanelStyle.Type.BODY);
		}

		boolean isEmpty()
		{
			return text.isEmpty();
		}

		@Override
		public boolean equals(Object o)
		{
			if (!(o instanceof Text))
			{
				return false;
			}
			final Text t = (Text) o;
			return text.equals(t.text) && Objects.equals(colour, t.colour) && type == t.type;
		}

		@Override
		public int hashCode()
		{
			return Objects.hash(text, colour, type);
		}

		@Override
		public String toString()
		{
			return text;
		}
	}

	/** A label on the left, a value on the right. */
	static final class Row
	{
		final Text left;
		/** A word after the label in its own colour (T-044's {@code avoidable}); empty for none. */
		final Text hint;
		final Text right;
		/** T-109: what the row is, on hover (the room's damage and its sources); null for none. */
		final String tooltip;
		/** T-112: a group's subheading in Details or Damage taken (muted, no value), not a fact. */
		final boolean heading;
		/** T-112: a row under a subheading, set in a little. */
		final boolean indent;
		/**
		 * T-119: the right text's short forms, longest first ({@code 5 of 8}), drawn only where the full one would cut the
		 * label; empty for none.
		 */
		final List<String> rightShort;

		Row(Text left, Text right)
		{
			this(left, Text.NONE, right);
		}

		Row(Text left, Text hint, Text right)
		{
			this(left, hint, right, null);
		}

		Row(Text left, Text hint, Text right, String tooltip)
		{
			this(left, hint, right, tooltip, false, false);
		}

		Row(Text left, Text hint, Text right, String tooltip, boolean heading, boolean indent)
		{
			this(left, hint, right, tooltip, heading, indent, java.util.Collections.<String>emptyList());
		}

		Row(Text left, Text hint, Text right, String tooltip, boolean heading, boolean indent, List<String> rightShort)
		{
			this.rightShort = list(rightShort);
			this.left = left;
			this.hint = hint == null ? Text.NONE : hint;
			this.right = right;
			this.tooltip = tooltip;
			this.heading = heading;
			this.indent = indent;
		}

		/** T-112: this row set in under a subheading. */
		Row indented()
		{
			return new Row(left, hint, right, tooltip, heading, true, rightShort);
		}

		/** T-119: this row with short forms for its right text, longest first, for where the full one would cut the label. */
		Row withRightShort(String... forms)
		{
			return new Row(left, hint, right, tooltip, heading, indent, java.util.Arrays.asList(forms));
		}

		/** T-112: a group's subheading. */
		static Row heading(String title)
		{
			return new Row(Text.small(title, SidePanelStyle.MUTED), Text.NONE, Text.NONE, null, true, false);
		}

		@Override
		public String toString()
		{
			return left + (hint.isEmpty() ? "" : " [" + hint.text.trim() + "]") + " | " + right;
		}
	}

	/** A two-line list row: a name and a value, a sub-line and a chip (targets, rooms, the last fight). */
	static final class ListRow
	{
		final Text name;
		/** {@code (dead)} or {@code (ended)} after the name; empty for none. */
		final Text suffix;
		final Text value;
		final Text sub;
		/** The chip's word and colour role, or null for none. */
		final Text chip;
		final Color chipFill;
		/** T-173: a part of the row above it (the Wardens' phase 2): set in under it, with its tooltip. */
		boolean part;
		String tip;

		/** T-173: shorter forms of the name and the sub-line, longest first, where the full one doesn't fit; empty for none. */
		List<String> nameShort = Collections.emptyList();
		List<String> subShort = Collections.emptyList();

		/** T-173: as a part of the row above, with {@code tip} on hover. */
		ListRow part(String tip)
		{
			this.part = true;
			this.tip = tip;
			return this;
		}

		/** T-194: the row's tooltip, its luck in words; null leaves it without. */
		ListRow tip(String t)
		{
			this.tip = t;
			return this;
		}

		/** T-173: the name's and the sub-line's shorter forms. */
		ListRow shorter(List<String> name, List<String> sub)
		{
			this.nameShort = name == null ? Collections.<String>emptyList() : name;
			this.subShort = sub == null ? Collections.<String>emptyList() : sub;
			return this;
		}

		ListRow(Text name, Text suffix, Text value, Text sub, Text chip, Color chipFill)
		{
			this.name = name;
			this.suffix = suffix == null ? Text.NONE : suffix;
			this.value = value;
			this.sub = sub;
			this.chip = chip;
			this.chipFill = chipFill;
		}
	}

	static final class Header
	{
		final Text name;
		final Text suffix;
		final Text sub;
		final Text clock;
		/** The boss's icon before its name, a hiscores sprite, or {@link SidePanelBossIcons#NONE} (T-054). */
		final int icon;
		/** T-052: the target's tracked Defence while the fight runs, once a drain has landed; empty before. */
		final Text defence;
		/** T-072: sub-lines drawn instead when {@link #sub} doesn't fit, longest first: the first that fits; empty for none. */
		final List<String> subShort;

		Header(Text name, Text suffix, Text sub, Text clock)
		{
			this(name, suffix, sub, clock, SidePanelBossIcons.NONE);
		}

		Header(Text name, Text suffix, Text sub, Text clock, int icon)
		{
			this(name, suffix, sub, clock, icon, Text.NONE);
		}

		Header(Text name, Text suffix, Text sub, Text clock, int icon, Text defence)
		{
			this(name, suffix, sub, clock, icon, defence, null);
		}

		Header(Text name, Text suffix, Text sub, Text clock, int icon, Text defence, List<String> subShort)
		{
			this.subShort = subShort == null ? java.util.Collections.<String>emptyList() : list(subShort);
			this.name = name;
			this.suffix = suffix;
			this.sub = sub;
			this.clock = clock;
			this.icon = icon;
			this.defence = defence == null ? Text.NONE : defence;
		}
	}

	/** {@code ! Boss data unsure} and why. */
	static final class Banner
	{
		final String text;
		/** The plugin's own reason, for the tooltip. */
		final String reason;

		Banner(String text, String reason)
		{
			this.text = text;
			this.reason = reason;
		}
	}

	static final class Tile
	{
		final Text label;
		final Text value;
		final Text sub;
		/** T-063: the sub-line shown instead when {@link #sub} doesn't fit the tile ({@code 38 DoT}); null for none. */
		final String subShort;
		/** The 2 px top edge: Track, or the value's colour when it's coloured. */
		final Color edge;
		/** T-134: the tile's tooltip (the DPS tile's parts); null for none, or the tab's own (Luck's, Execution's). */
		final String tooltip;

		Tile(Text label, Text value, Text sub, Color edge)
		{
			this(label, value, sub, null, edge);
		}

		Tile(Text label, Text value, Text sub, String subShort, Color edge)
		{
			this(label, value, sub, subShort, edge, null);
		}

		Tile(Text label, Text value, Text sub, String subShort, Color edge, String tooltip)
		{
			this.label = label;
			this.value = value;
			this.sub = sub;
			this.subShort = subShort;
			this.edge = edge;
			this.tooltip = tooltip;
		}
	}

	/** A damage source row (thrall, DoT, reflect now; weapons from T-036), with its share bar. */
	static final class Source
	{
		final String name;
		final String sub;
		final String damage;
		final String share;
		final double shareFraction;
		final Color colour;
		/** The row's icon: an item's image ({@code ItemManager}), else a sprite ({@code SpriteManager}); -1 for none. */
		final int itemId;
		final int spriteId;
		/**
		 * T-085: the sub-line's shorter forms, longest first; empty for none. A weapon row's has three, and the card draws
		 * every weapon row in the same form, the longest that fits them all.
		 */
		final List<String> subShort;
		/** T-085: the row's details on hover (attacks, accuracy, hits, expected), or null. */
		final String tooltip;
		/** T-085: the row's DPS and expected DPS ({@code 6.1}, {@code 7.1}), or null: for tests. */
		final String dps;
		final String expectedDps;

		Source(String name, String sub, String damage, String share, double shareFraction, Color colour)
		{
			this(name, sub, damage, share, shareFraction, colour, -1, -1);
		}

		Source(String name, String sub, String damage, String share, double shareFraction, Color colour, int itemId,
			int spriteId)
		{
			this(name, sub, null, damage, share, shareFraction, colour, itemId, spriteId, null, null, null);
		}

		Source(String name, String sub, List<String> subShort, String damage, String share, double shareFraction,
			Color colour, int itemId, int spriteId, String tooltip, String dps, String expectedDps)
		{
			this.name = name;
			this.sub = sub;
			this.subShort = subShort == null ? Collections.<String>emptyList() : subShort;
			this.damage = damage;
			this.share = share;
			this.shareFraction = shareFraction;
			this.colour = colour;
			this.itemId = itemId;
			this.spriteId = spriteId;
			this.tooltip = tooltip;
			this.dps = dps;
			this.expectedDps = expectedDps;
		}
	}

	/** The empty state's text and which tools can be used. */
	/** T-238: the empty state's one line. */
	static final class Empty
	{
		final String text;

		Empty(String text)
		{
			this.text = text;
		}
	}

	/** A titled section's header hint and its rows. */
	static final class Rows
	{
		final Text hint;
		final List<Row> rows;

		Rows(Text hint, List<Row> rows)
		{
			this.hint = hint == null ? Text.NONE : hint;
			this.rows = list(rows);
		}
	}

	/** A titled list of two-line rows. */
	static final class ListRows
	{
		final Text hint;
		final List<ListRow> rows;

		ListRows(Text hint, List<ListRow> rows)
		{
			this.hint = hint == null ? Text.NONE : hint;
			this.rows = list(rows);
		}
	}

	static final class Sources
	{
		final Text hint;
		final List<Source> rows;
		/** T-199: the header's hover (what's against expected, and the thrall and other damage outside it); null for none. */
		final String tooltip;

		Sources(Text hint, List<Source> rows)
		{
			this(hint, rows, null);
		}

		Sources(Text hint, List<Source> rows, String tooltip)
		{
			this.hint = hint;
			this.rows = list(rows);
			this.tooltip = tooltip;
		}

	}

	/** The Fight tab: every section, null where it isn't shown. */
	static final class FightTab
	{
		final State state;
		/** The room/raid switch's choice, or null outside a raid. */
		final Boolean wholeRaid;
		final Header header;
		final Banner banner;
		final String unscoredNote;
		final ListRows targets;
		final ListRows rooms;
		final List<Tile> tiles;
		final Sources damage;
		final Empty empty;
		/**
		 * T-099: the Damage card's Boss, Adds and All views, in that order, in a room with a boss and adds that took
		 * damage; null for no switch. {@link #damage} is All's until {@link #showing} picks one.
		 */
		final List<TargetView> byTarget;
		/** T-099: which of {@link #byTarget} {@link #damage} is; -1 before one is picked. */
		final int target;
		/**
		 * T-188: the kill card in place of the title, live and after the kill: a room's (T-202); null for a whole raid, a
		 * run of monsters and wherever the tab has no fight on show.
		 */
		final KillCard card;
		/** T-188: each section's one line while folded, by its id ({@code damage}); T-202: in every fighting view. */
		final java.util.Map<String, Text> summaries;
		/** T-196: the clarity pass's parts (T-202: every fighting view's). */
		final Clear clear;

		FightTab(Builder b)
		{
			state = b.state;
			wholeRaid = b.wholeRaid;
			header = b.header;
			banner = b.banner;
			unscoredNote = b.unscoredNote;
			targets = b.targets;
			rooms = b.rooms;
			tiles = b.tiles == null ? null : list(b.tiles);
			damage = b.damage;
			empty = b.empty;
			byTarget = b.byTarget == null ? null : list(b.byTarget);
			target = -1;
			card = b.card;
			summaries = b.summaries == null ? Collections.<String, Text>emptyMap()
				: Collections.unmodifiableMap(new java.util.LinkedHashMap<>(b.summaries));
			clear = b.clear;
		}

		/** T-099: this tab with the Damage card of {@code byTarget}'s view {@code i}. */
		private FightTab(FightTab t, int i)
		{
			state = t.state;
			wholeRaid = t.wholeRaid;
			header = t.header;
			banner = t.banner;
			unscoredNote = t.unscoredNote;
			targets = t.targets;
			rooms = t.rooms;
			tiles = t.tiles;
			damage = t.byTarget.get(i).damage;
			empty = t.empty;
			byTarget = t.byTarget;
			target = i;
			card = t.card;
			summaries = t.summaries;
			clear = t.clear;
		}

		/** T-099: the tab as it shows with view {@code i} of the switch picked; itself without a switch. */
		FightTab showing(int i)
		{
			return byTarget == null ? this : new FightTab(this, Math.max(0, Math.min(i, byTarget.size() - 1)));
		}

		/**
		 * What decides the tab's components: which sections there are and how
		 * many rows each has. Two snapshots with the same structure differ only in
		 * texts, colours and painted figures, so Swing's side updates the
		 * components it has rather than building new ones (spec section 5.1).
		 */
		String structure()
		{
			final StringBuilder s = new StringBuilder(frame());
			for (String k : new String[]{damageKey(), targetsKey(), roomsKey()})
			{
				s.append(k.isEmpty() ? "" : "|" + k);
			}
			return s.toString();
		}

		/**
		 * T-218: what decides the tab's frame: its state and which sections there are, without the rows inside the
		 * sections that rebuild on their own ({@link #damageKey} and the rest). A row more in a fight (a new weapon, a
		 * missed switch) rebuilds that section in place, never the tab.
		 */
		String frame()
		{
			final StringBuilder s = new StringBuilder(state.name());
			s.append(wholeRaid == null ? "" : wholeRaid ? "|raid" : "|room");
			s.append(header == null ? "" : "|h");
			// T-188: the card, and the rows that change its height.
			s.append(clear == null ? "" : "|C" + clear.structure());
			s.append(card == null ? "" : "|K" + card.structure());
			// Whether the header has an icon's box (T-054); which icon is a value, set in place.
			s.append(header == null || header.icon == SidePanelBossIcons.NONE ? "" : "i");
			// T-052: the live defence line, from the first drain that lands.
			s.append(header == null || header.defence.isEmpty() ? "" : "d");
			s.append(banner == null ? "" : "|w");
			s.append(unscoredNote == null ? "" : "|u");
			s.append(tiles == null ? "" : "|T");
			// T-099: the switch, and which view it shows: a click on it is a structure change, nothing else is.
			s.append(byTarget == null ? "" : "|sw" + target);
			s.append(empty == null ? "" : "|E");
			return s.toString();
		}

		/** T-218: the Damage section's parts; rebuilt in its slot when they change. A source more is a row added in place. */
		String damageKey()
		{
			return (damage == null ? "" : "d") + (byTarget == null ? "" : "s"
				+ (byTarget.get(target).empty == null ? "" : "e"));
		}

		String targetsKey()
		{
			return targets == null ? "" : "t" + targets.rows.size();
		}

		String roomsKey()
		{
			return rooms == null ? "" : "r" + rooms.rows.size();
		}
	}

	/**
	 * T-099: one view of the Damage card's switch: its label, its rows (null with nothing scored in it, as the
	 * Zulrah's snakelings), its chart (null likewise, or with charts off). T-105: {@code note}, the switch's tooltip:
	 * the damage and time on that target set, and that Luck and Execution cover the whole kill; {@code empty}, the
	 * card's one line when it has no rows, else null.
	 */
	static final class TargetView
	{
		final String label;
		final Sources damage;
		final String note;
		final String empty;

		TargetView(String label, Sources damage, String note)
		{
			this(label, damage, note, null);
		}

		TargetView(String label, Sources damage, String note, String empty)
		{
			this.label = label;
			this.damage = damage;
			this.note = note;
			this.empty = empty;
		}

		/** T-196: this view with its damage rows reworded. */
		TargetView withDamage(Sources d)
		{
			return new TargetView(label, d, note, empty);
		}
	}

	/**
	 * T-196: the clarity pass's sections under the card (Eric approved the canvas's top row): Damage with its second by
	 * second chart and the boss's healing, Luck with its hits, Your play (was Execution) with its attack rhythm, and a
	 * small picture before each folded section's line. Details, Damage over time and Ticks are merged into these.
	 */
	static final class Clear
	{
		/** In Damage, only when the boss healed: {@code Boss healed  12}; null for none. */
		final Row healed;
		/** A folded section's picture before its line, by its id. */
		final java.util.Map<String, Mark> marks;

		Clear(Row healed, java.util.Map<String, Mark> marks)
		{
			this.healed = healed;
			this.marks = marks == null ? Collections.<String, Mark>emptyMap()
				: Collections.unmodifiableMap(new java.util.LinkedHashMap<>(marks));
		}

		String structure()
		{
			return (healed == null ? "" : "h") + marks.keySet();
		}
	}

	/** T-196: a folded section's small picture: Damage's share bar. */
	static final class Mark
	{
		/** T-238: Damage's share bar is the one picture left (luck's track, the time bar and the grade went). */
		enum Kind
		{
			SHARES
		}

		final Kind kind = Kind.SHARES;
		/** SHARES (T-198): Damage's share bar in small, each source's share and colour, biggest first. */
		final double[] shares;
		final Color[] colours;

		private Mark(double[] shares, Color[] colours)
		{
			this.shares = shares;
			this.colours = colours;
		}

		/** T-198: Damage's sources, biggest first. */
		static Mark shares(List<Source> rows)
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
			final double[] f = new double[shown.size()];
			final Color[] c = new Color[shown.size()];
			for (int i = 0; i < f.length; i++)
			{
				f[i] = shown.get(i).shareFraction;
				c[i] = shown.get(i).colour;
			}
			return new Mark(f, c);
		}
	}

	/**
	 * T-188 (Eric, 2026-11-09: "let's choose A for all of them"), redrawn by T-196's clarity pass (Eric approved,
	 * 21:5x) and T-198 (after Eric played it: "too wordy"): the kill card, in place of the Fight tab's title and four
	 * tiles. Glance first, words on hover: three tiles, Time, Skill and Luck, each a number with its scale and one short
	 * line, every explanation in its tooltip; the badges as icon chips. Live: the clock, skill so far with your
	 * last 10 attacks (T-214), luck's word so far. Ticks are written as seconds throughout. Painted at the height its blocks need ({@code SidePanelKillCard}); which blocks it has is
	 * {@link #structure()}.
	 *
	 * <p>The header is fixed at construction; the blocks are set once by {@code SidePanelModel.card} on the client
	 * thread, before the snapshot is handed to Swing's, and never after.
	 */
	static final class KillCard
	{
		final boolean live;
		final String boss;
		/** The boss's colour ({@link BossColours}): the top edge and the name. */
		final Color tint;
		/** The boss's hiscores sprite, or {@link SidePanelBossIcons#NONE}. */
		final int icon;
		/** {@code 1,020 HP · solo · 3:41 pm}, and its shorter forms. */
		final String sub;
		final List<String> subShort;
		/** Top right: {@code kill 555} after a kill, {@code live} while it runs. */
		final String corner;
		final String clock;

		// T-198 (Eric, 23:53: "too wordy"): glance first, words on hover. T-238: the clock, Luck and the DPS line; every
		// explanation is a tooltip.

		// ---- T-199: DPS ----
		/**
		 * T-199 (Eric: "Why did we remove expected dps?"): the old DPS tile as a line, live and after the kill: your DPS
		 * ({@code 5.9}, all your damage over the scored clock) and the expected ({@code 5.3}); each null when unknown or
		 * hidden. The parts on hover.
		 */
		String dps;
		String expDps;
		String dpsTip;

		// ---- Luck ----
		/** After: rolled 1 to 100; -1 live and when unknown. */
		int rolled = -1;
		/** After: luck's time, {@code +10 s} or {@code −9 s}, in violet; null without. */
		String luckTime;
		/** Live: one word, its strength so far ({@code average}) in violet; or a muted note ({@code no spread}). */
		Text luckWord = Text.NONE;
		/**
		 * T-199 (Eric: "Luck bar should be drawn as well during the live fight"): live, where luck so far sits on the 1 to
		 * 100 track, marked with no number (the roll is the kill's); 0 for none.
		 */
		int luckAt;
		/**
		 * T-201: luck's percentile, 0 to 1: after the kill the kill's, live luck so far; NaN when unknown. The card writes
		 * it as its band ({@code top 19%}) and marks it on the track.
		 */
		double luckP = Double.NaN;
		String luckTip;
		/** T-194: the roll's words; null for none. */
		String luckWords;

		KillCard(boolean live, String boss, Color tint, int icon, String sub, List<String> subShort, String corner,
			String clock)
		{
			this.live = live;
			this.boss = boss;
			this.tint = tint;
			this.icon = icon;
			this.sub = sub;
			this.subShort = list(subShort);
			this.corner = corner;
			this.clock = clock;
		}

		/** Live or after; every line is always there. */
		String structure()
		{
			return live ? "l" : "k";
		}
	}

	static final class Builder
	{
		State state = State.EMPTY;
		Boolean wholeRaid;
		Header header;
		Banner banner;
		String unscoredNote;
		ListRows targets;
		ListRows rooms;
		List<Tile> tiles;
		Sources damage;
		Empty empty;
		List<TargetView> byTarget;
		KillCard card;
		java.util.Map<String, Text> summaries;
		Clear clear;

		FightTab build()
		{
			return new FightTab(this);
		}
	}

	private static <T> List<T> list(List<T> items)
	{
		return items == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(items));
	}
}
