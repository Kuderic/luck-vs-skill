package com.pvmlogs;

import static com.pvmlogs.LuckVsSkillUpdate.*;
import java.util.*;

/**
 * T-124: building the party update from a room, and the rules around sending
 * it. Pure: the plugin hands it the room and its fights' timelines.
 */
final class PartyShare
{
	PartyShare()
	{
	}

	/**
	 * While no hit of yours lands, a live update every this many ticks (T-046's rate; RuneLite asks plugins not to strain its
	 * party servers). T-353: a hit sends one on its tick ({@link #due(int, int, boolean)}).
	 */
	static final int INTERVAL_TICKS = 5;

	/**
	 * The hidden system property that turns on the dev loopback: your own
	 * update shown back as a member, so one client can test the round trip.
	 * Only {@code PvmPerformancePluginTest}'s launcher sets it.
	 */
	static final String ECHO_PROPERTY = "luckvsskill.partyEcho";
	/**
	 * T-209: the environment variable the dev launcher sets {@link #ECHO_PROPERTY} from: the loopback is off unless it's
	 * {@code true}, since in a real party it shows your own damage beside your own (Eric, 2026-11-10: 56% beside 56%).
	 */
	static final String ECHO_ENV = "LUCKVSSKILL_PARTY_ECHO";

	/** T-209: whether the environment asks for the dev loopback: {@link #ECHO_ENV} set to {@code true} (or 1). */
	static boolean echoAsked(String env)
	{
		String v = env == null ? "" : env.trim();
		return "true".equalsIgnoreCase(v) || "1".equals(v);
	}

	/** After this many updates sent with no echo back from the server, the loopback feeds a local copy instead. */
	static final int ECHO_WAIT = 3;

	/** Whether anything goes to the party: the setting on, and in a party. Off, nothing is sent; others' still show. */
	static boolean mayShare(boolean setting, boolean inParty)
	{
		return setting && inParty;
	}

	/** Whether a received update goes on the board: anyone's but your own echo, which only the loopback keeps. */
	static boolean keep(boolean own, boolean loopback)
	{
		return !own || loopback;
	}

	/** Whether a live update is due on {@code tick}, the last having gone on {@code lastSent}. */
	static boolean due(int tick, int lastSent)
	{
		return lastSent == Integer.MIN_VALUE || tick - lastSent >= INTERVAL_TICKS || tick < lastSent;
	}

	/** T-353: the same, or a hit counted since the last one ({@code hit}): on its tick, two ticks after the last at soonest. */
	static boolean due(int tick, int lastSent, boolean hit)
	{
		return due(tick, lastSent) || hit && tick - lastSent > 1;
	}

	/**
	 * Whether the dev loopback is on: the property set, and never on a build
	 * from the Plugin Hub ({@link BuildInfo}'s {@code release} line), whatever
	 * the property says.
	 */
	static boolean echoEnabled(String property, String build)
	{
		return "true".equalsIgnoreCase(property == null ? null : property.trim())
			&& (build == null || !build.startsWith("release "));
	}

	/**
	 * The update for a room: {@link LuckVsSkillUpdate#LIVE} while it runs, {@link
	 * LuckVsSkillUpdate#ROOM_END} as it ends. {@code attacks} are its fights'
	 * timeline attacks, empty with Charts off.
	 */
	static LuckVsSkillUpdate build(int kind, Encounter room, Iterable<FightTimeline.Attack> attacks, int raidNumber)
	{
		LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(figures(room));
		u.k = kind;
		u.r = room.getName();
		u.rs = room.getStartMillis();
		u.rn = room.getRaid() == null ? null : room.getRaid().getDisplayName();
		u.ri = room.getRaid() == null ? 0 : raidNumber;
		u.a = Math.max(0, room.getAttacksMade());
		u.kill = kind == ROOM_END && room.isKilled();
		// T-294: the boss's part and the adds', for the party's table.
		Encounter[] parts = SidePanelModel.parts(room);
		if (parts != null)
		{
			u.b = figures(parts[0]);
			u.ad = figures(parts[1]);
		}
		// T-239: Execution, uptime, idle ticks, the setup's costs and shares and the damage taken are no longer worked
		// out: left as the update's unknowns (-1, or 0 for the counts).
		u.w = rows(attacks);
		return u;
	}

	/**
	 * A room's or part's {@code d, o, e, st, ct, p, ls}: the weapon's damage, T-134 the other damage (so the party's table
	 * shows all of it), the expected, the scored and whole clocks, luck's percentile and seconds.
	 */
	static double[] figures(Encounter room)
	{
		LedgerRows.Scope s = LedgerRows.of(room);
		LedgerRows.Numbers n = new LedgerRows.Numbers(s);
		double p = wire(n.percentile);
		return new double[]{n.damage, n.other, wire(n.expected), Math.max(0, s.scoredCombatTicks()),
			Math.max(0, s.combatTicks()), p, p < 0 || Double.isNaN(n.luck) ? 0 : wire(n.luck)};
	}

	/**
	 * The attack rows, as the Damage card groups them: by weapon, spell and
	 * special; biggest damage first; at most {@link LuckVsSkillUpdate#MAX_ROWS},
	 * the rest summed into one with item and spell -1.
	 */
	static List<Row> rows(Iterable<FightTimeline.Attack> attacks)
	{
		Map<String, Row> byKey = new LinkedHashMap<>();
		if (attacks != null)
		{
			for (FightTimeline.Attack a : attacks)
			{
				int spell = a.spell == null ? 0 : a.spell.getVarbitValue();
				Row row = byKey.computeIfAbsent(a.itemId + "/" + spell + "/" + a.special, k ->
				{
					Row r = new Row();
					r.i = a.itemId;
					r.s = spell;
					r.x = a.special;
					return r;
				});
				add(row, a);
			}
		}
		List<Row> all = new ArrayList<>(byKey.values());
		all.sort(Comparator.comparingInt((Row r) -> r.d).reversed());
		List<Row> out = new ArrayList<>();
		Row rest = null;
		for (Row r : all)
		{
			if (out.size() < MAX_ROWS - 1 || all.size() <= MAX_ROWS)
			{
				out.add(r);
				continue;
			}
			if (rest == null)
			{
				rest = new Row();
				out.add(rest);
			}
			rest.a += r.a;
			rest.l += r.l;
			rest.d += r.d;
			rest.e += r.e;
		}
		for (Row r : out)
		{
			r.e = wire(r.e);
		}
		return out;
	}

	static void add(Row row, FightTimeline.Attack a)
	{
		row.a++;
		if (a.damage > 0)
		{
			row.l++;
		}
		row.d += a.damage;
		if (a.mean > 0)
		{
			row.e += a.mean;
		}
	}
}
