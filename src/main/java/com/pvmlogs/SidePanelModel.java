package com.pvmlogs;

import com.pvmlogs.PanelSnapshot.Text;
import java.awt.Color;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Fight tab's figures and words (spec section 3.1). T-248 (edition D): the kill card, Damage's rows with their
 * boss · adds · all switch, a raid's title and the empty state. {@link Input} is read from the plugin's objects on the
 * client thread; {@link #fight} writes it as a {@link PanelSnapshot.FightTab}, no client and no Swing.
 */
final class SidePanelModel
{
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH);
	static final String DOT = " · ";
	static final String EMPTY_TEXT = "Kill a boss to see your luck and expected damage.";
	static final String WARNING_BODY = "Its stats are placeholders or its version is unclear, so luck and expected "
		+ "damage are hidden until it's fixed.";
	static final String BOSS = "Boss";
	static final String ADDS = "Adds";
	static final String ALL = "All";
	/** T-099: the switch's default, the boss: what players compare weapons by. */
	static final int DEFAULT_TARGET = 0;
	static final String WHOLE_KILL = "Luck and skill cover the whole kill.";
	/** T-132: the card's label in a RuneLite party. */
	static final String PARTY = "party";
	/** T-199: the sign rule, said on the hovers of every signed time. */
	static final String SIGN_RULE = "+ is time gained, - time lost.";

	private SidePanelModel()
	{
	}

	enum Kind
	{
		EMPTY, PRE_ATTACK, ROOM, RAID
	}

	/** What a weapon row adds up while its attacks are grouped ({@link SidePanelWeaponRows}). */
	static final class WeaponRow
	{
		String name;
		boolean special;
		int attacks;
		int damage;
		double expected;
		boolean expectedKnown;
		/** T-085: the ticks spent on its attacks, those that landed, their summed chances to, the max hit and the biggest. */
		int ticks;
		int landed;
		double landedExpected;
		int landedKnown;
		int maxHit = -1;
		int biggest;
		int itemId = -1;
		Spell spell;
		FightTimeline.Style style = FightTimeline.Style.UNKNOWN;
	}

	/** Everything the Fight tab needs, read on the client thread. */
	static final class Input
	{
		Kind kind = Kind.EMPTY;
		/** T-099: Damage's switch: the room's boss parts and its adds, each as an input of its own; null for none. */
		Input bossOnly;
		Input addsOnly;
		/** In {@link #bossOnly} and {@link #addsOnly}: the fights they stand for, and whether none was scored. */
		Encounter part;
		boolean noneScored;
		/** The room's name, the target's before the first attack, or the raid's. */
		String name;
		/** {@code boss} or {@code adds} on a side of the switch, else the room's name: Damage's {@code on the ...}. */
		String scoredName;
		RaidType raidType;
		boolean ended;
		boolean killed;
		/** {@code getStatsWarning(fight)}, or null. */
		String warning;
		LedgerRows.Scope scope;
		int maxHp;
		/** Null when unknown (no fights yet). */
		Boolean solo;
		boolean inParty;
		long startMillis;
		long endMillis;
		int roomCount;
		/** T-020: the room has fights that aren't scored (the Sire's respiratory systems). */
		boolean unscored;
		/** The player's other damage on the scored fights: thrall, cannon (T-204), DoT by kind (T-063), recoil. */
		int scoredThrall;
		int scoredCannon;
		int scoredDot;
		Map<String, Integer> scoredDotByKind = Collections.emptyMap();
		int scoredReflect;
		/** The room/raid switch: null outside a raid. */
		Boolean wholeRaid;
		/** T-188: the game's kill count, 0 when unknown. */
		int kc;
		ZoneId zone = ZoneId.systemDefault();
		/** The boss version's name from the boss rules ({@code Post-quest}); null where they don't say. */
		String version;
		/** The scope's timeline (T-036): the Damage rows' attacks and the rates' cooldowns; null with none. */
		FightTimeline.View view;
		/** T-046: the Damage rows the panel kept for {@link #view}; null to add up the view's attacks here. */
		List<WeaponRow> weaponRows;
		/** T-200: {@link SidePanelWeaponRows#rateTicks} of {@link #view}, read by {@link #ready} before the view goes. */
		int rateTicks;
	}

	/**
	 * T-218, T-248: the input made safe to build from on Swing's thread, on the client thread after the read: the scope's
	 * figures read once, the timeline's weapon rows and rate read now and the view dropped, the live sub-rooms let go.
	 */
	static Input ready(Input in)
	{
		for (Input i : new Input[]{in, in.bossOnly == in ? null : in.bossOnly, in.addsOnly == in ? null : in.addsOnly})
		{
			if (i != null)
			{
				i.scope = LedgerRows.frozen(i.scope);
				if (i.weaponRows == null)
				{
					i.weaponRows = SidePanelWeaponRows.rows(i.view);
				}
				i.rateTicks = SidePanelWeaponRows.rateTicks(i.view, i.ended);
				i.view = null;
				i.part = null;
			}
		}
		return in;
	}

	// ---- reading the plugin's objects (client thread) ----

	/** The room's scope and everything about it that the scope doesn't carry. */
	static void fillRoom(Input in, Encounter room)
	{
		in.scope = LedgerRows.of(room);
		in.name = room.getName();
		in.scoredName = room.getName();
		in.raidType = room.getRaid();
		in.startMillis = room.getStartMillis();
		final List<Fight> fights = room.getFights();
		boolean solo = true;
		for (Fight f : fights)
		{
			in.maxHp = Math.max(in.maxHp, f.getMaxHp());
			solo &= f.getOthersDamage() <= 0;
			in.inParty |= f.isInParty();
			in.unscored |= !f.isScored();
		}
		in.solo = fights.isEmpty() ? null : solo;
		fillOther(in, fights);
		final Encounter[] parts = parts(room);
		in.bossOnly = parts == null ? null : part(parts[0], "boss");
		in.addsOnly = parts == null ? null : part(parts[1], "adds");
	}

	/** The whole raid's scope. */
	static void fillRaid(Input in, Raid raid)
	{
		in.scope = LedgerRows.of(raid);
		in.name = raid.getName();
		in.raidType = raid.getType();
		in.roomCount = raid.getEncounters().size();
		in.startMillis = raid.getStartMillis();
		final List<Fight> fights = new ArrayList<>();
		for (Encounter e : raid.getEncounters())
		{
			fights.addAll(e.getFights());
		}
		fillOther(in, fights);
	}

	private static void fillOther(Input in, List<Fight> fights)
	{
		final Map<String, Integer> dotByKind = new LinkedHashMap<>();
		for (Fight f : fights)
		{
			if (f.isScored())
			{
				in.scoredThrall += Math.max(0, f.getThrallDamage());
				in.scoredCannon += Math.max(0, f.getCannonDamage());
				in.scoredDot += Math.max(0, f.getDotDamage());
				DotKinds.addAll(dotByKind, f.getDotDamageByKind());
				in.scoredReflect += Math.max(0, f.getReflectDamage());
			}
		}
		in.scoredDotByKind = dotByKind;
	}

	/**
	 * T-099: a room's fights on its boss's parts and on its adds, as two rooms, or null when it has no switch: no adds,
	 * no boss part, or adds that took none of the player's damage. An add is what {@link EncounterGroup} doesn't take a
	 * drop from as the kill (the Sire's respiratory systems, Zulrah's snakelings, Araxxor's araxytes).
	 */
	static Encounter[] parts(Encounter room)
	{
		if (room == null)
		{
			return null;
		}
		final Encounter boss = new Encounter(room.getName(), room.getRaid(), room.getStartMillis());
		final Encounter adds = new Encounter(room.getName(), room.getRaid(), room.getStartMillis());
		int addDamage = 0;
		for (Fight f : room.getFights())
		{
			if (EncounterGroup.lootIsTheKill(f.getTargetId()))
			{
				boss.add(f);
			}
			else
			{
				adds.add(f);
				addDamage += Math.max(0, f.getDamageDealt());
			}
		}
		return boss.getFights().isEmpty() || addDamage <= 0 ? null : new Encounter[]{boss, adds};
	}

	/** One side of the switch: its scope, its other damage, and Damage's {@code on the boss}. */
	private static Input part(Encounter fights, String who)
	{
		final Input p = new Input();
		p.kind = Kind.ROOM;
		p.part = fights;
		p.scope = LedgerRows.of(fights);
		p.name = fights.getName();
		p.scoredName = who;
		p.unscored = true;
		p.noneScored = true;
		for (Fight f : fights.getFights())
		{
			p.noneScored &= !f.isScored();
		}
		fillOther(p, fights.getFights());
		return p;
	}

	// ---- the Fight tab ----

	static PanelSnapshot.FightTab fight(Input in)
	{
		final PanelSnapshot.FightTab t = new PanelSnapshot.FightTab();
		if (in.kind == Kind.EMPTY)
		{
			t.empty = EMPTY_TEXT;
			return t;
		}
		t.wholeRaid = in.wholeRaid;
		if (in.warning != null)
		{
			t.warning = WARNING_BODY;
			t.warningWhy = in.warning;
		}
		final int icon = SidePanelBossIcons.sprite(in.name, in.raidType);
		if (in.kind == Kind.PRE_ATTACK)
		{
			t.state = PanelSnapshot.State.PRE_ATTACK;
			t.header = new PanelSnapshot.Header(Text.title(in.name, SidePanelStyle.VALUE), Text.small(String.join(DOT,
				in.version != null ? Arrays.asList(in.version, "no attacks yet") : in.maxHp > 0 ? Arrays.asList(hp(in.maxHp),
				"no attacks yet") : Collections.singletonList("no attacks yet")), SidePanelStyle.SECONDARY),
				new Text(LedgerRows.clock(0), SidePanelStyle.UNSCORED, SidePanelStyle.Type.CLOCK), icon);
			return t;
		}
		final boolean raid = in.kind == Kind.RAID;
		t.state = !in.ended ? PanelSnapshot.State.LIVE : in.killed && !raid ? PanelSnapshot.State.DEAD
			: PanelSnapshot.State.ENDED;
		final LedgerRows.Numbers n = new LedgerRows.Numbers(in.scope);
		final boolean warning = in.warning != null;
		final String clock = LedgerRows.clock(in.scope.combatTicks());
		if (raid)
		{
			final List<String> sub = new ArrayList<>(2);
			sub.add(in.roomCount + (in.roomCount == 1 ? " room" : " rooms"));
			if (in.startMillis > 0)
			{
				sub.add(time(in.startMillis, in.zone));
			}
			t.header = new PanelSnapshot.Header(Text.title(in.name, SidePanelStyle.VALUE), Text.small(String.join(DOT, sub),
				SidePanelStyle.SECONDARY), new Text(clock, SidePanelStyle.VALUE, SidePanelStyle.Type.CLOCK), icon);
		}
		else
		{
			t.card = card(in, n, icon, clock, warning);
			if (in.unscored)
			{
				t.unscoredNote = "Luck, DPS and skill count the " + in.scoredName + "'s fights only ("
					+ LedgerRows.duration(n.scoredClock) + "). The clock is the whole room.";
			}
		}
		t.damage = damage(n, in, warning);
		if (in.bossOnly != null && in.addsOnly != null && !raid)
		{
			t.byTarget = Arrays.asList(side(BOSS, in.bossOnly, warning), side(ADDS, in.addsOnly, warning),
				new PanelSnapshot.TargetView(ALL, t.damage, LedgerRows.number(whole(n, in)) + " on the boss and adds over "
				+ clock + ". " + WHOLE_KILL, null));
		}
		final int healed = in.scope.healed();
		t.healed = in.ended && healed > 0 ? LedgerRows.number(healed) : null;
		return t;
	}

	/** T-105: one side of the switch, its note on hover; a side with nothing scored says so. */
	private static PanelSnapshot.TargetView side(String label, Input p, boolean warning)
	{
		final String time = LedgerRows.clock(p.scope.combatTicks());
		if (p.noneScored)
		{
			return new PanelSnapshot.TargetView(label, null, time + " on the " + p.scoredName + ", not scored. " + WHOLE_KILL,
				"Nothing scored on the " + p.scoredName + ": their time counts in the kill's.");
		}
		final LedgerRows.Numbers n = new LedgerRows.Numbers(p.scope);
		return new PanelSnapshot.TargetView(label, damage(n, p, warning), LedgerRows.number(whole(n, p)) + " on the "
			+ p.scoredName + " over " + time + ". " + WHOLE_KILL, null);
	}

	/** The Damage card's whole: weapon damage and the other damage it lists (thrall, DoT, recoil), scored fights only. */
	static int whole(LedgerRows.Numbers n, Input in)
	{
		return Math.max(0, n.damage) + in.scoredThrall + in.scoredCannon + in.scoredDot + in.scoredReflect;
	}

	// ---- T-188: the kill card ----

	/** T-201 (Eric's pick, "Top x% everywhere"): luck's one scale, {@link LedgerRows#band}. */
	static String luckText(double percentile)
	{
		return LedgerRows.band(percentile);
	}

	/** T-194, T-201: a roll's colour as text: dim under the bottom quarter, bright over the top; NaN reads as the middle. */
	static Color luckInk(double percentile)
	{
		return percentile < LedgerRows.LOW_QUARTILE ? SidePanelStyle.LUCK_DIM : percentile > LedgerRows.HIGH_QUARTILE
			? SidePanelStyle.LUCK_BRIGHT : SidePanelStyle.LUCK;
	}

	/** T-194: the card's word for a roll's strength. */
	static String strengthWord(double percentile)
	{
		return percentile < LedgerRows.LOW_QUARTILE ? "unlucky" : percentile > LedgerRows.HIGH_QUARTILE ? "lucky"
			: "average";
	}

	/** T-201: the band explained once: {@code Top 19%: of 100 fights with these attacks, 81 dealt less damage.} */
	static String luckSentence(double percentile)
	{
		final String band = luckText(percentile);
		return Character.toUpperCase(band.charAt(0)) + band.substring(1) + ": of 100 fights with these attacks, "
			+ Math.max(1, Math.min(99, Math.round(100 * percentile))) + " dealt less damage.";
	}

	/** T-194, T-201: luck's tooltip lines: the band explained, then {@code Dealt 112% of expected, 9 s faster.} */
	static String luckWords(double percentile, double damage, double expected, double luckSeconds)
	{
		final List<String> parts = new ArrayList<>(2);
		if (expected > 0)
		{
			parts.add("dealt " + Math.round(100 * damage / expected) + "% of expected");
		}
		if (!Double.isNaN(luckSeconds))
		{
			parts.add(LedgerRows.fasterOrSlower(luckSeconds));
		}
		final String rest = String.join(", ", parts);
		return tipLines(luckSentence(percentile), rest.isEmpty() ? null : Character.toUpperCase(rest.charAt(0))
			+ rest.substring(1) + ".");
	}

	/** T-199: a tooltip's lines joined by {@code <br>}, leaving out any that's null or empty. */
	static String tipLines(String... lines)
	{
		final StringBuilder out = new StringBuilder();
		for (String l : lines)
		{
			if (l != null && !l.trim().isEmpty() && !"null".equals(l))
			{
				out.append(out.length() > 0 ? "<br>" : "").append(l);
			}
		}
		return out.length() == 0 ? null : out.toString();
	}

	/** T-198: luck's time on the card: {@code +10 s} when it saved time, {@code -9 s} when it cost some. */
	static String luckTime(double luckSeconds)
	{
		final long r = LedgerRows.roundHalfAway(luckSeconds);
		return r == 0 ? "±0 s" : (r > 0 ? "+" : "-") + Math.abs(r) + " s";
	}

	/** T-188, T-196, T-238: the kill card, live and after the kill: the clock, Luck and the DPS line. */
	static PanelSnapshot.KillCard card(Input in, LedgerRows.Numbers n, int icon, String clock, boolean warning)
	{
		final boolean live = !in.ended;
		final List<String> sub = new ArrayList<>(3);
		if (in.version != null || in.maxHp > 0)
		{
			sub.add(in.version != null ? in.version : hp(in.maxHp));
		}
		// T-132: "party" in a RuneLite party, even with only the loopback echo.
		final int label = in.inParty || in.solo != null ? sub.size() : -1;
		if (label >= 0)
		{
			sub.add(in.inParty ? PARTY : in.solo ? "solo" : "group");
		}
		final boolean timed = in.ended && in.endMillis > 0;
		if (timed)
		{
			sub.add(time(in.endMillis, in.zone));
		}
		// T-132 review: where the line doesn't fit, the time of day goes first, then the label.
		final List<String> shorter = new ArrayList<>(2);
		if (label >= 0 && sub.size() > 2)
		{
			final List<String> s = new ArrayList<>(sub);
			if (timed)
			{
				s.remove(s.size() - 1);
				shorter.add(String.join(DOT, s));
			}
			if (s.size() > 1 || !timed)
			{
				s.remove(label);
				shorter.add(String.join(DOT, s));
			}
		}
		final int rgb = in.raidType != null ? BossColours.of(in.raidType) : BossColours.of(in.name);
		final PanelSnapshot.KillCard c = new PanelSnapshot.KillCard(live, in.name, new Color(rgb < 0 ? BossColours.ACCENT
			: rgb), icon, String.join(DOT, sub), shorter, live ? "live" : in.kc > 0 ? "kill " + LedgerRows.number(in.kc)
			: "", clock);
		// T-200: DPS over the time every landed attack's whole cooldown takes, so the first hits read the gear's rate.
		final double seconds = n.scoredClock + (n.scoredClock <= 0 ? 0 : (in.view == null ? in.rateTicks
			: SidePanelWeaponRows.rateTicks(in.view, in.ended))
			* LedgerRows.SECONDS_PER_TICK);
		final boolean none = n.scoredClock <= 0 || seconds <= 0;
		c.dps = none ? null : LedgerRows.oneDecimal((n.damage + n.other) / seconds);
		c.expDps = none || warning || n.expected <= 0 ? null : LedgerRows.oneDecimal((n.expected + n.other) / seconds);
		c.dpsTip = tipLines(c.dps == null ? "No DPS yet: it starts when your first attack lands." : null,
			none ? null : dpsParts(n, in, seconds), c.expDps == null ? null : "Exp " + c.expDps
			+ ": the expected DPS of the same attacks (luck taken out).", c.dps == null ? null
			: "Per second of the whole fight, eating and idle included." + (c.expDps == null ? "" : " While attacking: exp "
			+ c.expDps + ", the gear's rate (the infobox's)."), warning ? "Boss data unsure: expected is hidden." : null);
		if (warning)
		{
			c.luckWord = Text.small("unsure", SidePanelStyle.MUTED);
			c.luckTip = "Boss data unsure: luck is hidden.";
			return c;
		}
		final boolean spread = !Double.isNaN(n.percentile);
		c.luckP = n.percentile;
		if (!spread)
		{
			c.luckWord = Text.small(n.expected <= 0 ? "no data" : "no spread", SidePanelStyle.MUTED);
		}
		if (live)
		{
			// T-198: luck so far, one word in its strength and the marker where it sits; its number comes at the end.
			if (spread)
			{
				c.luckWord = Text.title(strengthWord(n.percentile), luckInk(n.percentile));
			}
			c.luckTip = (n.expected > 0 ? "You've dealt " + LedgerRows.number(n.damage) + ". Expected: "
				+ LedgerRows.number(Math.round(n.expected)) + ".<br>" : "") + "Luck rolls with every hit; its number comes"
				+ " when the fight ends.";
			return c;
		}
		final List<String> tip = new ArrayList<>(4);
		if (spread)
		{
			c.luckWords = luckWords(n.percentile, n.damage, n.expected, n.luck);
			tip.add(c.luckWords);
		}
		if (n.expected > 0 && !Double.isNaN(n.luck))
		{
			c.luckTime = luckTime(n.luck);
			final long pct = Math.round(100 * (n.damage / n.expected - 1));
			tip.add((pct == 0 ? "Your hits did as much damage as expected: " : "Your hits did " + Math.abs(pct) + "% "
				+ (pct > 0 ? "more" : "less") + " damage than expected: ") + LedgerRows.fasterOrSlower(n.luck) + ".");
			tip.add(SIGN_RULE);
		}
		tip.add("Luck, not skill.");
		c.luckTip = String.join("<br>", tip);
		return c;
	}

	/**
	 * T-134: the DPS line's parts, each over the same seconds: {@code 22.9 DPS over 2:05 of scored fighting:} then
	 * {@code weapon 21.1, thrall 1.2, recoil/veng 0.3, venom 0.3.} Null without other damage.
	 */
	static String dpsParts(LedgerRows.Numbers n, Input in, double over)
	{
		if (n.other <= 0)
		{
			return null;
		}
		final List<String> parts = new ArrayList<>();
		parts.add("weapon " + LedgerRows.oneDecimal(n.damage / over));
		if (in.scoredThrall > 0)
		{
			parts.add("thrall " + LedgerRows.oneDecimal(in.scoredThrall / over));
		}
		if (in.scoredReflect > 0)
		{
			parts.add("recoil/veng " + LedgerRows.oneDecimal(in.scoredReflect / over));
		}
		for (Map.Entry<String, Integer> e : DotKinds.split(in.scoredDotByKind, in.scoredDot, DotKinds.REMAINDER).entrySet())
		{
			parts.add(e.getKey() + " " + LedgerRows.oneDecimal(e.getValue() / over));
		}
		final int named = in.scoredThrall + in.scoredReflect + in.scoredDot;
		if (n.other > named)
		{
			parts.add((named == 0 ? "thrall, recoil and DoT " : "other ") + LedgerRows.oneDecimal((n.other - named) / over));
		}
		return LedgerRows.oneDecimal((n.damage + n.other) / over) + " DPS over " + LedgerRows.duration(over)
			+ " of scored fighting:<br>" + String.join(", ", parts) + ".";
	}

	/** T-188: a source's short name on the share bar: {@code tentacle} for "Abyssal tentacle (or)", {@code thrall}. */
	static String shortName(String name)
	{
		final String plain = name.replaceAll("\\s*\\(.*\\)\\s*$", "").trim();
		return plain.substring(plain.lastIndexOf(' ') + 1).toLowerCase(Locale.ROOT);
	}

	// ---- Damage ----

	/**
	 * The Damage section (spec 3.1): a row per attack from {@link FightTimeline}'s attacks (T-036), weapons and spells,
	 * specials apart, then thrall, cannon, each kind of damage over time (T-063) and recoil/vengeance. Shares are of all
	 * of them, scored fights only, so they add to 100%. Weapon damage no attack holds gets a row of its own, so the rows
	 * always add up to the scope's totals. T-199: the header against expected, {@code 952 · exp 803}.
	 */
	static PanelSnapshot.Sources damage(LedgerRows.Numbers n, Input in, boolean warning)
	{
		final List<WeaponRow> weapons = in.weaponRows != null ? in.weaponRows : SidePanelWeaponRows.rows(in.view);
		final int whole = whole(n, in);
		final List<PanelSnapshot.Source> rows = new ArrayList<>(weapons.size() + 4);
		if (!weapons.isEmpty())
		{
			weapons.sort((a, b) -> Integer.compare(b.damage, a.damage));
			int held = 0;
			double heldExpected = 0;
			for (WeaponRow w : weapons)
			{
				held += w.damage;
				heldExpected += w.expected;
				rows.add(weapon(w, whole <= 0 ? 0 : (double) Math.max(0, w.damage) / whole, warning));
			}
			// What no attack holds: damage waiting for its attack's booking, or from a fight the timeline didn't record.
			// T-076: measured against the scope's expected as thrown, so the specials' luck isn't an unmatched row.
			final int unmatched = Math.max(0, n.damage) - held;
			final double spec = in.scope.specLuckDamage();
			final double unmatchedExpected = Math.max(0, n.expected + (Double.isNaN(spec) ? 0 : spec)) - heldExpected;
			if (unmatched != 0 || Math.abs(unmatchedExpected) >= 0.5)
			{
				final String expected = LedgerRows.number(Math.round(unmatchedExpected));
				rows.add(new PanelSnapshot.Source("Not matched to an attack", warning ? "weapon damage"
					: "weapon damage (average " + expected + ")", warning ? null : Collections.singletonList("weapon damage"),
					LedgerRows.number(unmatched), whole <= 0 ? 0
					: (double) Math.max(0, unmatched) / whole, SidePanelStyle.UNSCORED, -1, -1, null, null, null));
			}
		}
		source(rows, "Thrall", in.scoredThrall, whole, SidePanelStyle.THRALL, -1, SidePanelIcons.THRALL_SPRITE);
		source(rows, "Cannon", in.scoredCannon, whole, SidePanelStyle.CANNON, SidePanelIcons.CANNON_ITEM, -1);
		for (Map.Entry<String, Integer> e : DotKinds.split(in.scoredDotByKind, in.scoredDot, DotKinds.REMAINDER).entrySet())
		{
			final String kind = e.getKey();
			source(rows, DotKinds.REMAINDER.equals(kind) ? "Damage over time" : kind.isEmpty() ? kind
				: Character.toUpperCase(kind.charAt(0)) + kind.substring(1), e.getValue(), whole, SidePanelStyle.DOT, -1, -1);
		}
		source(rows, "Recoil and vengeance", in.scoredReflect, whole, SidePanelStyle.REFLECT, SidePanelIcons.RECOIL_ITEM,
			-1);
		if (rows.isEmpty())
		{
			return null;
		}
		final String all = LedgerRows.number(whole) + (in.unscored && in.kind == Kind.ROOM ? " on the " + in.scoredName
			: " yours");
		if (warning || n.expected <= 0)
		{
			return new PanelSnapshot.Sources(Text.small(all, SidePanelStyle.SECONDARY), rows, null);
		}
		final String damage = LedgerRows.number(n.damage);
		final String expected = LedgerRows.number(Math.round(n.expected));
		final String other = otherDamage(in);
		return new PanelSnapshot.Sources(Text.small(damage + DOT + "exp " + expected, SidePanelStyle.SECONDARY), rows,
			tipLines("Your weapons dealt " + damage + "; expected from the same attacks: " + expected + ".", other.isEmpty()
			? null : "Not in either: " + other + ".", "All your damage: " + all.split(" ")[0] + "."));
	}

	/**
	 * T-085, T-196: a weapon or spell row: its DPS over the time spent attacking with it ({@link SidePanelWeaponRows#ticks})
	 * beside its expected DPS, {@code 10.8 dps · exp 9.3}. A special has none (spent by energy, not time): its count and
	 * its damage against average rolls, {@code 2 specs (average 88)}; one that drains on landing (a warhammer) what landed
	 * against its chance, {@code 1 spec (landed, chance 70%)} (T-112 item 6).
	 */
	private static PanelSnapshot.Source weapon(WeaponRow w, double share, boolean warning)
	{
		final String count = w.attacks + (w.special ? (w.attacks == 1 ? " spec" : " specs") : (w.attacks == 1 ? " attack"
			: " attacks"));
		final double seconds = w.ticks * LedgerRows.SECONDS_PER_TICK;
		final String dps = !w.special && w.ticks > 0 ? LedgerRows.oneDecimal(Math.max(0, w.damage) / seconds) : null;
		final String exp = dps != null && w.expectedKnown && !warning ? LedgerRows.oneDecimal(w.expected / seconds) : null;
		final List<String> forms;
		if (dps != null)
		{
			forms = exp == null ? Collections.singletonList(dps + " dps") : Arrays.asList(dps + " dps" + DOT + "exp " + exp,
				dps + " dps");
		}
		else if (w.special && DrainRule.drainsOnLanding(specialWeapon(w.itemId)))
		{
			final String what = w.attacks == 1 ? (w.landed > 0 ? "landed" : "missed")
				: Math.round(100.0 * w.landed / Math.max(1, w.attacks)) + "% landed";
			final long chance = Math.round(100.0 * w.landedExpected / Math.max(1, w.landedKnown));
			forms = warning || w.landedKnown <= 0 ? Arrays.asList(count + " (" + what + ")", count)
				: Arrays.asList(count + " (" + what + ", chance " + chance + "%)", count + " (" + what + ", chance " + chance
				+ "%)", what + " (chance " + chance + "%)", count + " (" + what + ")", count);
		}
		else
		{
			final String average = count + " (average " + LedgerRows.number(Math.round(w.expected)) + ")";
			forms = warning || !w.expectedKnown ? Collections.singletonList(count) : Arrays.asList(average, average, count);
		}
		final int sprite = SidePanelIcons.spellSprite(w.spell);
		return new PanelSnapshot.Source(w.name, forms.get(0), forms.subList(1, forms.size()), LedgerRows.number(w.damage),
			share, styleColour(w.style, w.special), sprite >= 0 ? -1 : w.itemId, sprite, weaponTooltip(w, Math.round(100
			* share) + "%", dps, exp, warning), dps, exp);
	}

	/** T-112 item 6: RuneLite's special weapon with this item id, or null. */
	static net.runelite.client.plugins.specialcounter.SpecialWeapon specialWeapon(int itemId)
	{
		for (net.runelite.client.plugins.specialcounter.SpecialWeapon w
			: net.runelite.client.plugins.specialcounter.SpecialWeapon.values())
		{
			for (int id : w.getItemID())
			{
				if (id == itemId && itemId >= 0)
				{
					return w;
				}
			}
		}
		return null;
	}

	/**
	 * T-085: a weapon row's details on hover: attacks and those that landed against their chance; the average and
	 * biggest hit against the max; the damage and expected; the time spent attacking and the DPS. HTML.
	 */
	static String weaponTooltip(WeaponRow w, String share, String dps, String exp, boolean warning)
	{
		final StringBuilder s = new StringBuilder("<html><b>").append(w.name.replace("&", "&amp;").replace("<", "&lt;")
			.replace(">", "&gt;")).append("</b><br>").append(w.attacks).append(w.special ? (w.attacks == 1 ? " special"
			: " specials") : (w.attacks == 1 ? " attack" : " attacks")).append(", ").append(w.landed).append(" landed");
		if (w.attacks > 0)
		{
			s.append(" (").append(Math.round(100.0 * w.landed / w.attacks)).append("%");
			if (w.landedKnown > 0 && !warning)
			{
				s.append(", expected ").append(Math.round(100.0 * w.landedExpected / w.landedKnown)).append("%");
			}
			s.append(")");
		}
		if (w.landed > 0)
		{
			s.append("<br>average hit ").append(LedgerRows.oneDecimal((double) Math.max(0, w.damage) / w.landed));
		}
		if (w.biggest > 0)
		{
			s.append("<br>biggest hit ").append(w.biggest).append(w.maxHit > 0 && !warning ? " of max " + w.maxHit : "");
		}
		s.append("<br>damage ").append(LedgerRows.number(w.damage));
		if (w.expectedKnown && !warning)
		{
			s.append(", expected ").append(LedgerRows.number(Math.round(w.expected)));
		}
		s.append(" (").append(share).append(" of your damage)");
		if (dps != null)
		{
			s.append("<br>").append(dps).append(" DPS").append(exp != null ? " (expected " + exp + ")" : "").append(" over ")
				.append(LedgerRows.duration(w.ticks * LedgerRows.SECONDS_PER_TICK)).append(" attacking, ").append(w.ticks)
				.append(w.ticks == 1 ? " tick" : " ticks");
		}
		else if (w.special)
		{
			s.append("<br>no DPS: a special is spent by energy, not time");
		}
		return s.append("</html>").toString();
	}

	/** A style's colour (spec section 2); a special's is its style's mixed 70% toward white. */
	static Color styleColour(FightTimeline.Style style, boolean special)
	{
		final Color base = style == FightTimeline.Style.RANGED ? SidePanelStyle.RANGED : style == FightTimeline.Style.MAGIC
			? SidePanelStyle.MAGIC : style == FightTimeline.Style.MELEE ? SidePanelStyle.MELEE : SidePanelStyle.SECONDARY;
		return special ? SidePanelStyle.towardWhite(base, 0.7) : base;
	}

	private static void source(List<PanelSnapshot.Source> rows, String name, int damage, int whole, Color colour,
		int itemId, int spriteId)
	{
		if (damage > 0)
		{
			rows.add(new PanelSnapshot.Source(name, "no luck either way", null, LedgerRows.number(damage), whole <= 0 ? 0
				: (double) damage / whole, colour, itemId, spriteId, null, null, null));
		}
	}

	/** {@code 80 thrall}, {@code 80 thrall, 8 burn}: the player's other damage on the scored fights, kind by kind. */
	static String otherDamage(Input in)
	{
		final List<String> parts = new ArrayList<>(3);
		if (in.scoredThrall > 0)
		{
			parts.add(LedgerRows.number(in.scoredThrall) + " thrall");
		}
		if (in.scoredDot > 0)
		{
			// T-063: by the kind it was; "40 DoT" for several kinds or none.
			final Map<String, Integer> lines = DotKinds.split(in.scoredDotByKind, in.scoredDot, DotKinds.REMAINDER);
			final Map.Entry<String, Integer> only = lines.size() == 1 ? lines.entrySet().iterator().next() : null;
			parts.add(only != null ? LedgerRows.number(only.getValue()) + " " + only.getKey()
				: LedgerRows.number(in.scoredDot) + " " + DotKinds.REMAINDER);
		}
		if (in.scoredReflect > 0)
		{
			parts.add(LedgerRows.number(in.scoredReflect) + " recoil");
		}
		return String.join(", ", parts);
	}

	// ---- formats ----

	static String hp(int maxHp)
	{
		return LedgerRows.number(maxHp) + " HP";
	}

	/** T-072: {@code 3:31 pm}, {@code 12:05 am}: lower case, no leading zero. */
	static String time(long millis, ZoneId zone)
	{
		final java.time.ZonedDateTime at = Instant.ofEpochMilli(millis).atZone(zone);
		return TIME.format(at) + (at.getHour() < 12 ? " am" : " pm");
	}

	/**
	 * The boss version's name for a room whose full HP is {@code maxHp}: the boss rule's variant with that HP, from any
	 * of the room's targets ({@code Post-quest} for Vardorvis at 700). Null where the rules don't say.
	 */
	static String versionName(BossRules rules, List<Fight> fights, int maxHp)
	{
		if (rules == null || fights == null || maxHp <= 0)
		{
			return null;
		}
		for (Fight f : fights)
		{
			final BossRules.Boss boss = rules.forNpc(f.getTargetId());
			for (BossRules.Variant v : boss == null || boss.variants == null ? Collections.<BossRules.Variant>emptyList()
				: boss.variants)
			{
				if (v.maxHp == maxHp && v.version != null)
				{
					return v.version;
				}
			}
		}
		return null;
	}
}
