package com.pvmlogs;

import static com.pvmlogs.SidePanelStyle.*;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.awt.image.BufferedImage;

/**
 * Everything the side panel shows for one update, worked out and written (T-033). T-248: built by
 * {@link SidePanelModel#fight} on the client thread from figures it reads there, then painted on Swing's thread by
 * {@link SidePanelFight}; nothing here points back at the plugin's objects.
 */
final class PanelSnapshot
{
	final FightTab fight;

	PanelSnapshot(FightTab fight)
	{
		this.fight = fight;
	}

	/** T-320: the party's table on the screen: its rows, and the title's boss, side and clock. */
	static final class PartyTab
	{
		/** The room: {@code Zebak}, and its clock. */
		final String where;
		final String clock;
		final List<PartyRow> rows;
		/** T-294: the tabs for the switch's sides, boss, adds and all, on each of them; null with no switch. */
		List<PartyTab> byView;
		/** T-318: the switch's side this is, for the heading; empty with no switch. */
		String side = "";
		/** T-320: the boss's colour as the DPS box names it, for the heading; -1 for white. */
		int tint = -1;

		PartyTab(String where, String clock, List<PartyRow> rows)
		{
			this.where = where;
			this.clock = clock;
			this.rows = rows;
		}

		PartyTab view(int v)
		{
			return byView == null ? this : byView.get(v);
		}
	}

	/**
	 * A row of the table: a sharing member (you among them), or the damage no sharing member accounts for, as the members'
	 * not running Luck vs Skill (T-167, T-216) or plain others.
	 */
	static final class PartyRow
	{
		String name;
		final Color colour;
		/** T-128: their Discord picture; null for none, when their colour stands in. */
		final BufferedImage avatar;
		/** Damage and DPS as written, with "~" where estimated or a whole room's. */
		final String damage;
		final double rate;
		final String rateText;
		boolean you;
		/** T-357: a member's Damage rows, shown by a click on theirs; null for a row that has none. */
		Sources sources;
		/** T-247: expected DPS; 0 and empty where not known. */
		double expRate;
		String expRateText = "";
		/** Luck's percentile, 0 to 1; -1 with no luck to measure. */
		double luckP = -1;

		PartyRow(String name, Color colour, BufferedImage avatar, String damage, double rate, String rateText)
		{
			this.name = name;
			this.colour = colour;
			this.avatar = avatar;
			this.damage = damage;
			this.rate = rate;
			this.rateText = rateText;
		}
	}

	/** Which of the spec's Fight-tab states (section 6) this is. */
	enum State
	{
		EMPTY, PRE_ATTACK, LIVE, DEAD, ENDED
	}

	/** One piece of text with its colour and type role. */
	static final class Text
	{
		static final Text NONE = new Text("", VALUE, Type.SMALL);

		final String text;
		final Color colour;
		final Type type;

		Text(String text, Color colour, Type type)
		{
			// T-201: only what the panel's fonts can draw (a minus sign as a hyphen, an arrow as "to").
			this.text = text == null ? "" : drawable(text);
			this.colour = colour;
			this.type = type;
		}

		static Text small(String text, Color colour)
		{
			return new Text(text, colour, Type.SMALL);
		}

		static Text title(String text, Color colour)
		{
			return new Text(text, colour, Type.TITLE);
		}

		@Override
		public String toString()
		{
			return text;
		}
	}

	/** The title for a raid, or a fight before its first attack: the name, its line, the clock on the right. */
	static final class Header
	{
		final Text name;
		final Text sub;
		final Text clock;
		final int icon;

		Header(Text name, Text sub, Text clock, int icon)
		{
			this.name = name;
			this.sub = sub;
			this.clock = clock;
			this.icon = icon;
		}
	}

	/** T-188: a room's kill card, live and after the kill (T-238: the clock, Luck and the DPS line). */
	static final class KillCard
	{
		final boolean live;
		final String boss;
		final Color tint;
		final int icon;
		/** {@code 1,020 HP · solo · 8:41 pm}, and its shorter forms where it doesn't fit, longest first. */
		final String sub;
		final List<String> subShort;
		/** {@code live} or {@code kill 555}; empty for none. */
		final String corner;
		final String clock;
		/** T-199: {@code DPS 5.9 · exp 5.3}; null for none yet or hidden. */
		String dps;
		String expDps;
		/** After the kill: the band's percentile and luck's seconds; live: its word, and where the marker sits. */
		double luckP = Double.NaN;
		String luckTime;
		Text luckWord = Text.NONE;
		/** T-294: the DPS line's label, the view's: {@code Kill}, {@code Boss} or {@code Adds}. */
		String what = "Kill";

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
	}

	/** A Damage row: name, damage, its sub-line and share, its share under them as a bar (T-319). */
	static final class Source
	{
		final String name;
		final String sub;
		/** The sub-line's shorter forms, longest first, drawn where the full one doesn't fit; empty for none. */
		final List<String> subShort;
		final String damage;
		final String share;
		final double shareFraction;
		final Color colour;
		final int itemId;
		final int spriteId;
		/** T-277: the line is a weapon's rate, which every such row shows in one form. */
		boolean rate;
		/** T-353: a weapon row's figures, shown under it when it's open (SidePanelModel.detail); null for a row that doesn't. */
		String detail;

		Source(String name, String sub, List<String> subShort, String damage, double shareFraction, Color colour,
			int itemId, int spriteId)
		{
			this.name = name;
			this.sub = sub;
			this.subShort = list(subShort);
			this.damage = damage;
			this.share = Math.round(100 * shareFraction) + "%";
			this.shareFraction = shareFraction;
			this.colour = colour;
			this.itemId = itemId;
			this.spriteId = spriteId;
		}
	}

	/** The Damage section's rows and its header's figure. */
	static final class Sources
	{
		final Text hint;
		final List<Source> rows;

		Sources(Text hint, List<Source> rows)
		{
			this.hint = hint;
			this.rows = list(rows);
		}
	}

	/** T-099: one choice of Damage's switch (boss, adds, all): its rows, its note on hover, or why it has none. */
	static final class TargetView
	{
		final String label;
		final Sources damage;
		final String note;
		final String empty;
		/** T-294: the kill card as this view shows it. */
		KillCard card;

		TargetView(String label, Sources damage, String note, String empty)
		{
			this.label = label;
			this.damage = damage;
			this.note = note;
			this.empty = empty;
		}
	}

	/** The Fight tab. */
	static final class FightTab
	{
		State state = State.EMPTY;
		/** The room/raid switch: null outside a raid. */
		/** A raid's title, or a fight's before its first attack; null under a card. */
		Header header;
		KillCard card;
		/** The boss data warning's words and why, on hover; null for none. */
		String warning;
		String warningWhy;
		/** T-020: what the figures count when some of the room's fights aren't scored; null for none. */
		String unscoredNote;
		Sources damage;
		/** T-099: Damage's switch, boss · adds · all; null for none. */
		List<TargetView> byTarget;
		/** T-196: the boss's healing after the fight, written; null when none. */
		String healed;
		/** The empty state's line; null otherwise. */
		String empty;
		/** T-329: the party's table for the card's fight. */
		PartyTab party;

		/** Damage as the switch shows it. */
		Sources damage(int target)
		{
			return byTarget == null ? damage : byTarget.get(Math.min(target, byTarget.size() - 1)).damage;
		}

		/** T-294: the card as the switch shows it. */
		KillCard card(int target)
		{
			return byTarget == null ? card : byTarget.get(Math.min(target, byTarget.size() - 1)).card;
		}
	}

	static <T> List<T> list(List<T> items)
	{
		return items == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(items));
	}
}
