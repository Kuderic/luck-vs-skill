package com.pvmlogs;

import static com.pvmlogs.SidePanelStyle.*;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.awt.image.BufferedImage;

/**
 * Everything the side panel shows for one update, worked out and written (T-033). T-248: built by
 * {@link SidePanelModel#fight} on the client thread from figures it reads there, then painted on Swing's thread by
 * {@link SidePanelFight}; nothing here points back at the plugin's objects.
 */
final class PanelSnapshot
{
	final FightTab fight;
	/** T-125: the party, on the Fight tab since T-176; null when it wasn't read. */
	final PartyTab party;

	PanelSnapshot(FightTab fight)
	{
		this(fight, null, null);
	}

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
		/** After the room: damage, not DPS, in the first column. */
		final boolean after;
		final List<PartyRow> rows;
		/** The scope's clock. */
		final String clock;
		/** T-130: the party it's for (RuneLite's party id, 0 out of one). */
		long partyKey;
		/** T-209: the party members in the scope's fight, by id; null where that isn't known. */
		Set<Long> inFight;
		/** T-208: the members not seen in the fight ({@code not in this fight: 1}) and their names; null for none. */
		String away;
		String awayTip;

		PartyTab away(String line, String tip)
		{
			this.away = line;
			this.awayTip = tip;
			return this;
		}

		/** T-294: the tabs for the switch's sides, boss, adds and all; null with no switch. */
		List<PartyTab> byView;

		PartyTab view(int v)
		{
			return byView == null ? this : byView.get(Math.min(v, 2));
		}

		PartyTab party(long key)
		{
			this.partyKey = key;
			return this;
		}

		PartyTab inFight(Set<Long> ids)
		{
			this.inFight = ids;
			return this;
		}

		PartyTab(String where, String partyDps, boolean after, List<PartyRow> rows, String clock)
		{
			this.sharing = true;
			this.empty = null;
			this.where = where;
			this.partyDps = partyDps;
			this.after = after;
			this.rows = list(rows);
			this.clock = clock;
		}

		PartyTab(String empty, List<PartyRow> listed)
		{
			this.sharing = false;
			this.empty = empty;
			this.where = "";
			this.partyDps = "";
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
				+ (after ? "|after" : "") + (away == null ? ""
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
		BufferedImage avatar;

		PartyRow(long id, String name, boolean you, boolean left, Color colour, double fill, String[] dmg)
		{
			this(id, name, you, left, false, colour, fill, dmg, null, null, null, false);
		}

		PartyRow(long id, String name, boolean you, boolean left, boolean others, Color colour, double fill,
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

		/** T-294: a member's whole-room figures standing in for a side of the switch. */
		boolean whole;

		PartyRow whole(boolean w)
		{
			whole = w;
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
		PartyRow with(BufferedImage avatar)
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
		static PartyRow estimate(long id, String name, BufferedImage avatar, String tip, double fill,
			String[] dmg, Color colour)
		{
			PartyRow r = new PartyRow(id, name, false, false, true, colour, fill, dmg, null, null, tip, false);
			r.avatar = avatar;
			r.estimate = true;
			return r;
		}

		/** T-167: a party member without figures, by name and picture: no bar, no values. */
		static PartyRow listed(long id, String name, BufferedImage avatar, String hint,
			List<String> hintShort, String tip)
		{
			PartyRow r = new PartyRow(id, name, false, false, true, SidePanelParty.OTHERS, 0,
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
		String dpsTip;
		/** After the kill: the band's percentile and luck's seconds; live: its word, and where the marker sits. */
		double luckP = Double.NaN;
		String luckTime;
		Text luckWord = Text.NONE;
		String luckTip;
		String luckWords;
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

	/** A Damage row: name, damage, its sub-line and share, the share painted behind it, its details on hover. */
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
		final String tooltip;
		/** T-277: the line is a weapon's rate, which every such row shows in one form. */
		boolean rate;

		Source(String name, String sub, List<String> subShort, String damage, double shareFraction, Color colour,
			int itemId, int spriteId, String tooltip)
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
			this.tooltip = tooltip;
		}
	}

	/** The Damage section's rows, its header's figure and what that figure is, on hover. */
	static final class Sources
	{
		final Text hint;
		final List<Source> rows;
		final String tooltip;

		Sources(Text hint, List<Source> rows, String tooltip)
		{
			this.hint = hint;
			this.rows = list(rows);
			this.tooltip = tooltip;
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
