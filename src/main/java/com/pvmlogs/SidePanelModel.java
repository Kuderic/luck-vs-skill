package com.pvmlogs;

import static com.pvmlogs.PanelSnapshot.*;
import static com.pvmlogs.LedgerRows.*;
import static com.pvmlogs.SidePanelStyle.*;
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
import net.runelite.client.plugins.specialcounter.SpecialWeapon;

/**
 * The Fight tab's figures and words (spec section 3.1). T-248 (edition D): the kill card, Damage's rows with their
 * boss · adds · all switch, a raid's title and the empty state. {@link Input} is read from the plugin's objects on the
 * client thread; {@link #fight} writes it as a {@link PanelSnapshot.FightTab}, no client and no Swing.
 */
final class SidePanelModel
{
	static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH);
	static final String DOT = " · ";
	static final String EMPTY_TEXT = w("emptyText");
	static final String WARNING_BODY = w("warningBody");
	static final String BOSS = "Boss";
	static final String ADDS = "Adds";
	static final String ALL = "All";
	/** T-099: the switch's default, the boss: what players compare weapons by. */
	static final int DEFAULT_TARGET = 0;
	static final String WHOLE_KILL = w("wholeKill");
	/** T-132: the card's label in a RuneLite party. */
	static final String PARTY = "party";
	/** T-199: the sign rule, said on the hovers of every signed time. */
	static final String SIGN_RULE = w("signRule");
	/** T-276: a special's row name ends so. */
	static final String SPEC = " (spec)";

	SidePanelModel()
	{
	}

	enum Kind
	{
		EMPTY, PRE_ATTACK, ROOM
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
		Scope scope;
		int maxHp;
		/** Null when unknown (no fights yet). */
		Boolean solo;
		boolean inParty;
		long startMillis;
		long endMillis;
		/** T-020: the room has fights that aren't scored (the Sire's respiratory systems). */
		boolean unscored;
		/** The player's other damage on the scored fights: DoT by kind (T-063). */
		int scoredDot;
		Map<String, Integer> scoredDotByKind = Collections.emptyMap();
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
				i.ended = in.ended;
				i.scope = frozen(i.scope);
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
		in.scope = of(room);
		in.name = room.getName();
		in.scoredName = room.getName();
		in.raidType = room.getRaid();
		in.startMillis = room.getStartMillis();
		List<Fight> fights = room.getFights();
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
		Encounter[] parts = parts(room);
		in.bossOnly = parts == null ? null : part(parts[0], "boss");
		in.addsOnly = parts == null ? null : part(parts[1], "adds");
	}

	static void fillOther(Input in, List<Fight> fights)
	{
		Map<String, Integer> dotByKind = new LinkedHashMap<>();
		for (Fight f : fights)
		{
			if (f.isScored())
			{
				in.scoredDot += Math.max(0, f.getDotDamage());
				DotKinds.addAll(dotByKind, f.getDotDamageByKind());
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
		Encounter boss = new Encounter(room.getName(), room.getRaid(), room.getStartMillis());
		Encounter adds = new Encounter(room.getName(), room.getRaid(), room.getStartMillis());
		boss.dead = room.dead;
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
	static Input part(Encounter fights, String who)
	{
		Input p = new Input();
		p.kind = Kind.ROOM;
		p.part = fights;
		p.scope = of(fights);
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

	static FightTab fight(Input in)
	{
		FightTab t = new FightTab();
		if (in.kind == Kind.EMPTY)
		{
			t.empty = EMPTY_TEXT;
			return t;
		}
		if (in.warning != null)
		{
			t.warning = WARNING_BODY;
			t.warningWhy = in.warning;
		}
		int icon = SidePanelBossIcons.sprite(in.name, in.raidType);
		if (in.kind == Kind.PRE_ATTACK)
		{
			t.state = State.PRE_ATTACK;
			t.header = new Header(Text.title(in.name, VALUE), Text.small(String.join(DOT,
				in.version != null ? Arrays.asList(in.version, "no attacks yet") : in.maxHp > 0 ? Arrays.asList(hp(in.maxHp),
				"no attacks yet") : Collections.singletonList("no attacks yet")), SECONDARY),
				new Text(LedgerRows.clock(0), UNSCORED, Type.CLOCK), icon);
			return t;
		}
		t.state = !in.ended ? State.LIVE : in.killed ? State.DEAD : State.ENDED;
		Numbers n = new Numbers(in.scope);
		boolean warning = in.warning != null;
		String clock = LedgerRows.clock(in.scope.combatTicks());
		t.card = card(in, n, icon, clock, warning);
		if (in.unscored)
		{
			t.unscoredNote = w("unscored", in.scoredName, duration(n.scoredClock));
		}
		t.damage = damage(n, in, warning, t.card);
		if (in.bossOnly != null && in.addsOnly != null)
		{
			t.byTarget = Arrays.asList(side(BOSS, in.bossOnly, warning, t.card), side(ADDS, in.addsOnly, warning, t.card),
				new TargetView(ALL, t.damage, number(whole(n, in)) + " on the boss and adds over "
				+ clock + ". " + WHOLE_KILL, null));
			t.byTarget.get(2).card = t.card;
		}
		int healed = in.scope.healed();
		t.healed = in.ended && healed > 0 ? number(healed) : null;
		return t;
	}

	/**
	 * T-105: one side of the switch, its note on hover; a side with nothing scored says so. T-294: with the room's card
	 * as this side's fights give it, over the time on them.
	 */
	static TargetView side(String label, Input p, boolean warning, KillCard room)
	{
		String time = LedgerRows.clock(p.scope.combatTicks());
		Numbers n = new Numbers(p.scope);
		TargetView v = p.noneScored ? new TargetView(label, null, time + " on the " + p.scoredName + ", not scored. "
			+ WHOLE_KILL, w("noneScored", p.scoredName)) : new TargetView(label, damage(n, p, warning, null),
			number(whole(n, p)) + " on the " + p.scoredName + " over " + time + ". " + WHOLE_KILL, null);
		if (room != null)
		{
			v.card = figures(new KillCard(room.live, room.boss, room.tint, room.icon, room.sub, room.subShort, room.corner,
				room.clock), p, n, warning, "the time on the " + p.scoredName);
			v.card.what = label;
		}
		return v;
	}

	/** The Damage card's whole: weapon damage and the other damage it lists (DoT), scored fights only. */
	static int whole(Numbers n, Input in)
	{
		return Math.max(0, n.damage) + in.scoredDot;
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
		return percentile < LOW_QUARTILE ? LUCK_DIM : percentile > HIGH_QUARTILE
			? LUCK_BRIGHT : LUCK;
	}

	/** T-201: the band explained once: {@code Top 19%: of 100 fights with these attacks, 81 dealt less damage.} */
	static String luckSentence(double percentile)
	{
		String band = luckText(percentile);
		return w("luckSentence", Character.toUpperCase(band.charAt(0)) + band.substring(1), Math.max(1, Math.min(99,
			Math.round(100 * percentile))));
	}

	/** T-194, T-201: luck's tooltip lines: the band explained, then {@code Dealt 112% of expected, 9 s faster.} */
	static String luckWords(double percentile, double damage, double expected, double luckSeconds)
	{
		List<String> parts = new ArrayList<>(2);
		if (expected > 0)
		{
			parts.add("dealt " + Math.round(100 * damage / expected) + "% of expected");
		}
		if (!Double.isNaN(luckSeconds))
		{
			parts.add(fasterOrSlower(luckSeconds));
		}
		String rest = String.join(", ", parts);
		return tipLines(luckSentence(percentile), rest.isEmpty() ? null : Character.toUpperCase(rest.charAt(0))
			+ rest.substring(1) + ".");
	}

	/** T-199: a tooltip's lines joined by {@code <br>}, leaving out any that's null or empty. */
	static String tipLines(String... lines)
	{
		StringBuilder out = new StringBuilder();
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
		long r = roundHalfAway(luckSeconds);
		return r == 0 ? "±0 s" : (r > 0 ? "+" : "-") + Math.abs(r) + " s";
	}

	/** T-188, T-196, T-238: the kill card, live and after the kill: the clock, Luck and the DPS line. */
	static KillCard card(Input in, Numbers n, int icon, String clock, boolean warning)
	{
		boolean live = !in.ended;
		List<String> sub = new ArrayList<>(3);
		if (in.version != null || in.maxHp > 0)
		{
			sub.add(in.version != null ? in.version : hp(in.maxHp));
		}
		// T-132: "party" in a RuneLite party, even with only the loopback echo.
		int label = in.inParty || in.solo != null ? sub.size() : -1;
		if (label >= 0)
		{
			sub.add(in.inParty ? PARTY : in.solo ? "solo" : "group");
		}
		boolean timed = in.ended && in.endMillis > 0;
		if (timed)
		{
			sub.add(time(in.endMillis, in.zone));
		}
		// T-132 review: where the line doesn't fit, the time of day goes first, then the label.
		List<String> shorter = new ArrayList<>(2);
		if (label >= 0 && sub.size() > 2)
		{
			List<String> s = new ArrayList<>(sub);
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
		int rgb = in.raidType != null ? BossColours.of(in.raidType) : BossColours.of(in.name);
		return figures(new KillCard(live, in.name, new Color(rgb < 0 ? BossColours.ACCENT
			: rgb), icon, String.join(DOT, sub), shorter, live ? "live" : in.kc > 0 ? "kill " + number(in.kc)
			: "", clock), in, n, warning, null);
	}

	/**
	 * The card's figures: the DPS line and luck, for {@code in}'s fights. T-294: {@code over} names a side of the
	 * switch's fights ({@code the time on the boss}); null for the whole kill.
	 */
	static KillCard figures(KillCard c, Input in, Numbers n, boolean warning, String over)
	{
		boolean live = c.live;
		// T-200: DPS over the time every landed attack's whole cooldown takes, so the first hits read the gear's rate.
		double seconds = n.scoredClock + (n.scoredClock <= 0 ? 0 : (in.view == null ? in.rateTicks
			: SidePanelWeaponRows.rateTicks(in.view, in.ended))
			* LedgerRows.SECONDS_PER_TICK);
		boolean none = n.scoredClock <= 0 || seconds <= 0;
		c.dps = none ? null : oneDecimal((n.damage + n.other) / seconds);
		c.expDps = none || warning || n.expected <= 0 ? null : oneDecimal((n.expected + n.other) / seconds);
		// T-286: the expected line says how expected is worked out.
		c.dpsTip = tipLines(c.dps == null ? w("noDps") : null, none ? null : dpsParts(n, in, seconds), c.expDps == null
			? null : w("expDps", c.expDps) + "<br>" + w("expectedHow"), c.dps == null ? null : w("perSecond", over == null ? "the whole kill" : over), warning
			? w("unsureExpected") : null);
		if (warning)
		{
			c.luckWord = Text.small("unsure", MUTED);
			c.luckTip = w("unsureLuck");
			return c;
		}
		boolean spread = !Double.isNaN(n.percentile);
		c.luckP = n.percentile;
		if (!spread)
		{
			c.luckWord = Text.small(n.expected <= 0 ? "no data" : "no spread", MUTED);
		}
		if (live)
		{
			// T-198, T-276, T-277: luck so far as the finished card reads it, "top 5%", from the fifth attack; before it
			// (one hit swings it by tens of points) "calculating", the bar with no marker.
			boolean soon = in.scope.attacksMade() < 5;
			if (soon)
			{
				c.luckWord = Text.small("calculating", MUTED);
				c.luckP = Double.NaN;
			}
			else if (spread)
			{
				c.luckWord = Text.title(luckText(n.percentile), luckInk(n.percentile));
			}
			c.luckTip = (n.expected > 0 ? w("dealtSoFar", number(n.damage), number(Math.round(n.expected))) : "")
				+ (soon ? w("luckSoon") : covers(over));
			return c;
		}
		List<String> tip = new ArrayList<>(4);
		if (spread)
		{
			c.luckWords = luckWords(n.percentile, n.damage, n.expected, n.luck);
			tip.add(c.luckWords);
		}
		if (n.expected > 0 && !Double.isNaN(n.luck))
		{
			// T-276: the dealt-against-expected line above says it; four lines in all.
			c.luckTime = luckTime(n.luck);
			tip.add(SIGN_RULE);
		}
		// T-286: what it covers.
		tip.add(covers(over));
		c.luckTip = String.join("<br>", tip);
		return c;
	}

	/** T-286, T-294: what luck covers, the whole kill's boss and adds or one side's fights. */
	static String covers(String over)
	{
		return w("luckCovers", over == null ? "the whole kill: boss and adds" : over);
	}

	/**
	 * T-134: the DPS line's parts, each over the same seconds: {@code 22.9 DPS over 2:05 of scored fighting:} then
	 * {@code weapon 21.1, venom 0.3.} Null without other damage.
	 */
	static String dpsParts(Numbers n, Input in, double over)
	{
		if (n.other <= 0)
		{
			return null;
		}
		List<String> parts = new ArrayList<>();
		parts.add("weapon " + oneDecimal(n.damage / over));
		for (Map.Entry<String, Integer> e : DotKinds.split(in.scoredDotByKind, in.scoredDot, DotKinds.REMAINDER).entrySet())
		{
			parts.add(e.getKey() + " " + oneDecimal(e.getValue() / over));
		}
		return oneDecimal((n.damage + n.other) / over) + " DPS: " + String.join(", ", parts) + ".";
	}

	/** T-188: a source's short name on the share bar: {@code tentacle} for "Abyssal tentacle (or)". */
	static String shortName(String name)
	{
		if (name.endsWith(SPEC))
		{
			return "spec";
		}
		String plain = name.replaceAll("\\s*\\(.*\\)\\s*$", "").trim();
		return plain.substring(plain.lastIndexOf(' ') + 1).toLowerCase(Locale.ROOT);
	}

	// ---- Damage ----

	/**
	 * The Damage section (spec 3.1): a row per attack from {@link FightTimeline}'s attacks (T-036), weapons and spells,
	 * specials apart, then each kind of damage over time (T-063). Shares are of all
	 * of them, scored fights only, so they add to 100%. Weapon damage no attack holds gets a row of its own, so the rows
	 * always add up to the scope's totals. T-199: the header against expected, {@code 952 · exp 803}.
	 */
	static Sources damage(Numbers n, Input in, boolean warning, KillCard card)
	{
		List<WeaponRow> weapons = in.weaponRows != null ? in.weaponRows : SidePanelWeaponRows.rows(in.view);
		int whole = whole(n, in);
		List<Source> rows = new ArrayList<>(weapons.size() + 4);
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
			// T-076: measured against the scope's expected as thrown (T-254: which the scope's expected now is).
			int unmatched = Math.max(0, n.damage) - held;
			double unmatchedExpected = Math.max(0, n.expected) - heldExpected;
			if (unmatched != 0)
			{
				rows.add(new Source("Not matched to an attack", warning ? "weapon damage"
					: "weapon damage (average " + number(Math.round(unmatchedExpected)) + ")", warning ? null
					: Collections.singletonList("weapon damage"), number(unmatched), whole <= 0 ? 0
					: (double) Math.max(0, unmatched) / whole, UNSCORED, -1, -1, null));
			}
			// T-258: expected with no damage is the thrall's (its splats are in the weapons' rows): no row, a word.
			else if (card != null && unmatchedExpected >= 0.5)
			{
				card.dpsTip = tipLines(card.dpsTip, w("thrallExpected"));
			}
		}
		for (Map.Entry<String, Integer> e : DotKinds.split(in.scoredDotByKind, in.scoredDot, DotKinds.REMAINDER).entrySet())
		{
			String kind = e.getKey();
			int damage = e.getValue();
			if (damage > 0)
			{
				rows.add(new Source(DotKinds.REMAINDER.equals(kind) ? "Damage over time" : kind.isEmpty() ? kind
					: Character.toUpperCase(kind.charAt(0)) + kind.substring(1), "no luck either way", null, number(damage),
					whole <= 0 ? 0 : (double) damage / whole, SidePanelStyle.DOT, -1, -1, null));
			}
		}
		if (rows.isEmpty())
		{
			return null;
		}
		String all = number(whole) + (in.unscored && in.kind == Kind.ROOM ? " on the " + in.scoredName : "");
		if (warning || n.expected <= 0)
		{
			return new Sources(Text.small(all, SECONDARY), rows, null);
		}
		String damage = number(n.damage);
		String expected = number(Math.round(n.expected));
		String other = otherDamage(in);
		return new Sources(Text.small(damage + DOT + "exp " + expected, SECONDARY), rows,
			tipLines("Your weapons dealt " + damage + "; expected from the same attacks: " + expected + ".", other.isEmpty()
			? null : "Not in either: " + other + ".", "All your damage: " + all.split(" ")[0] + "."));
	}

	/**
	 * T-085, T-196, T-275: a weapon or spell row's totals, {@code exp 512 · 34 attacks}: the panel's one rate is the card's
	 * (a rate needs a clock, a total doesn't); its DPS while attacking is on hover. A special: {@code 2 specs · exp 21};
	 * one that drains on landing (a warhammer) what landed against its chance, {@code 1 spec (landed, chance 70%)} (T-112
	 * item 6).
	 */
	static Source weapon(WeaponRow w, double share, boolean warning)
	{
		String count = w.attacks + (w.special ? (w.attacks == 1 ? " spec" : " specs") : (w.attacks == 1 ? " attack"
			: " attacks"));
		double seconds = w.ticks * SECONDS_PER_TICK;
		String dps = !w.special && w.ticks > 0 ? oneDecimal(Math.max(0, w.damage) / seconds) : null;
		String exp = dps != null && w.expectedKnown && !warning ? oneDecimal(w.expected / seconds) : null;
		String total = "exp " + number(Math.round(w.expected));
		List<String> forms;
		if (w.special && DrainRule.drainsOnLanding(specialWeapon(w.itemId)))
		{
			String what = w.attacks == 1 ? (w.landed > 0 ? "landed" : "missed")
				: Math.round(100.0 * w.landed / Math.max(1, w.attacks)) + "% landed";
			long chance = Math.round(100.0 * w.landedExpected / Math.max(1, w.landedKnown));
			forms = warning || w.landedKnown <= 0 ? Arrays.asList(count + " (" + what + ")", count)
				: Arrays.asList(count + " (" + what + ", chance " + chance + "%)", count + " (" + what + ", chance " + chance
				+ "%)", what + " (chance " + chance + "%)", count + " (" + what + ")", count);
		}
		// T-277: a weapon's rate while attacking, the hover's; one form for every such row (Rows.form).
		else if (dps != null)
		{
			forms = exp == null ? Collections.singletonList(dps + " dps") : Arrays.asList(dps + " dps" + DOT + "exp " + exp, dps
				+ DOT + "exp " + exp, dps + " dps");
		}
		else
		{
			forms = warning || !w.expectedKnown ? Collections.singletonList(count) : Arrays.asList(total + DOT + count, count);
		}
		int sprite = SidePanelIcons.spellSprite(w.spell);
		// T-276: a special's row says so, "Blazing blowpipe (spec)".
		String name = w.special ? w.name + SPEC : w.name;
		Source s = new Source(name, forms.get(0), forms.subList(1, forms.size()), number(w.damage),
			share, styleColour(w.style, w.special), sprite >= 0 ? -1 : w.itemId, sprite, weaponTooltip(w, name, Math.round(100
			* share) + "%", dps, exp, warning));
		s.rate = dps != null;
		return s;
	}

	/** T-112 item 6: RuneLite's special weapon with this item id, or null. */
	static SpecialWeapon specialWeapon(int itemId)
	{
		for (SpecialWeapon w
			: SpecialWeapon.values())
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
	 * T-085, T-276: a weapon row's details on hover, the same lines on every row, plain text (SidePanelStyle.tip escapes
	 * any tag): the name; damage against expected and its share; hits against their chance; the average and biggest hit;
	 * the rate while attacking, or a special's word that it has none.
	 */
	static String weaponTooltip(WeaponRow w, String name, String share, String dps, String exp, boolean warning)
	{
		return name + "<br>Damage " + number(w.damage) + (w.expectedKnown && !warning ? DOT + "expected " + number(Math.round(
			w.expected)) : "") + " (" + share + " of yours)<br>Hit " + w.landed + " of " + w.attacks + (w.attacks > 0 ? " ("
			+ Math.round(100.0 * w.landed / w.attacks) + "%)" : "") + (w.landedKnown > 0 && !warning ? DOT + "expected "
			+ Math.round(100.0 * w.landedExpected / w.landedKnown) + "%" : "") + (w.landed > 0 ? "<br>Average hit "
			+ oneDecimal((double) Math.max(0, w.damage) / w.landed) + DOT + "biggest " + w.biggest + (w.maxHit > 0 && !warning
			? " of max " + w.maxHit : "") : "") + (dps != null ? "<br>While attacking: " + dps + " DPS" + (exp != null ? DOT
			+ "expected " + exp : "") + " (" + duration(w.ticks * SECONDS_PER_TICK) + ")<br>" + w("rowDps") : w.special ? "<br>"
			+ w("specialNoDps") : "");
	}

	/** A style's colour (spec section 2); a special's is its style's mixed 70% toward white. */
	static Color styleColour(FightTimeline.Style style, boolean special)
	{
		Color base = style == FightTimeline.Style.RANGED ? RANGED : style == FightTimeline.Style.MAGIC
			? MAGIC : style == FightTimeline.Style.MELEE ? MELEE : SECONDARY;
		return special ? towardWhite(base, 0.7) : base;
	}

	/** {@code 8 burn}: the player's other damage on the scored fights, kind by kind. */
	static String otherDamage(Input in)
	{
		if (in.scoredDot <= 0)
		{
			return "";
		}
		// T-063: by the kind it was; "40 DoT" for several kinds or none.
		Map<String, Integer> lines = DotKinds.split(in.scoredDotByKind, in.scoredDot, DotKinds.REMAINDER);
		Map.Entry<String, Integer> only = lines.size() == 1 ? lines.entrySet().iterator().next() : null;
		return only != null ? number(only.getValue()) + " " + only.getKey() : number(in.scoredDot) + " " + DotKinds.REMAINDER;
	}

	// ---- formats ----

	static String hp(int maxHp)
	{
		return number(maxHp) + " HP";
	}

	/** T-072: {@code 3:31 pm}, {@code 12:05 am}: lower case, no leading zero. */
	static String time(long millis, ZoneId zone)
	{
		java.time.ZonedDateTime at = Instant.ofEpochMilli(millis).atZone(zone);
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
			BossRules.Boss boss = rules.forNpc(f.getTargetId());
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
