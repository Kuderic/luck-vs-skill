package com.pvmlogs;

import static com.pvmlogs.PanelSnapshot.*;
import static com.pvmlogs.LedgerRows.*;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.awt.image.BufferedImage;
import java.util.Set;

/**
 * T-125: the party's model, for the table on the screen (T-320). Every member of the RuneLite party who runs Luck vs Skill
 * as a row: their damage, DPS, expected DPS and luck; then the members not running it, estimated from {@code others}: the
 * damage on the room's targets that no sharing member accounts for.
 *
 * <p>Every member's figures are a {@link LuckVsSkillUpdate}: the party's from T-124's {@link PartyBoard}, the player's own
 * built by {@link PartyShare#build}, the same as what they send, so every row is read the same way.
 *
 * <p>Names are the party's display names, held in the snapshot only: never saved or exported.
 */
final class SidePanelParty
{
	SidePanelParty()
	{
	}

	/**
	 * One colour a member, in the order they joined the board, kept through the raid. Seven hues validated as a set on the
	 * panel's dark card (dataviz's validator: lightness band, chroma, adjacent pairs at ΔE 8.4 under colour-blindness and
	 * 19.3 with normal vision, 3:1 contrast), none of them the cost orange or the better cyan. The player has the row's blue, so eight
	 * in all; an eighth other member takes the first colour again, with their name beside it.
	 */
	static final Color[] COLOURS = {new Color(0x3987e5), new Color(0x199e70), new Color(0xc98500), new Color(0xd55181),
		new Color(0x008300), new Color(0x9085e9), new Color(0xe66767)};
	/** Your row's blue, so with no picture of you (out of a party) the row is plain. */
	static final Color YOU = new Color(0x2E6496);
	static final Color OTHERS = new Color(0x6A6A6A);

	/** T-167: before a figure that's estimated, or a whole room's on one side of the switch: {@code ~9,870}. */
	static final String APPROX = "~";

	static final String YOU_NAME = "you";
	/** The player's own row's id: never a party member's, which are positive. */
	static final long YOU_ID = -2;

	/** One member's figures for the scope on show, and their damage over it. */
	static final class Member
	{
		final long id;
		final String name;
		final boolean you;
		/** Their colour's slot, kept through the raid. */
		int slot;
		final LuckVsSkillUpdate figures;
		/** T-128: their Discord picture, from RuneLite's party (its Discord plugin sets it); null for none. */
		BufferedImage avatar;
		/**
		 * T-169: the dev loopback's member ({@link PartyBoard#ECHO_NAME}, {@link PartyBoard#LOCAL_NAME}): your own figures
		 * shown back, for testing. Shown, but never counted: not taken from others, not in the total, not ranked.
		 */
		boolean echo;
		/** T-357: their Damage rows, the whole room's; null when they sent none, and for you. */
		PanelSnapshot.Sources sources;
		/** T-294: a side of the switch shown from the whole room's figures: the member sends no split. */
		boolean whole;

		Member(long id, String name, boolean you, LuckVsSkillUpdate figures)
		{
			this.id = id;
			this.name = name;
			this.you = you;
			this.figures = figures;
		}

		Color colour()
		{
			return you ? YOU : COLOURS[Math.floorMod(slot, COLOURS.length)];
		}

		/** T-294: as one side of the switch shows it, 0 the boss, 1 the adds; its whole room's, marked, when not sent. */
		Member view(int v)
		{
			double[] f = v == 0 ? figures.b : figures.ad;
			Member m = new Member(id, name, you, f == null ? figures : figures.part(f));
			m.slot = slot;
			m.avatar = avatar;
			m.sources = sources;
			m.echo = echo;
			m.whole = f == null;
			return m;
		}
	}

	/**
	 * T-167: a party member who hasn't shared anything: in RuneLite's party, not on the board. Their name and picture as
	 * the party has them, held in the snapshot only.
	 */
	static final class Unshared
	{
		final long id;
		final String name;
		final BufferedImage avatar;

		Unshared(long id, String name, BufferedImage avatar)
		{
			this.id = id;
			this.name = name == null || name.isEmpty() ? "Party member" : name;
			this.avatar = avatar;
		}
	}

	/**
	 * T-169: whether a board member is the dev loopback's: your own party id, or the name the loopback gives it (the
	 * local copy's id is -1 where the party had no local member yet).
	 */
	static boolean echo(long memberId, String name, long localId)
	{
		return memberId == localId || PartyBoard.ECHO_NAME.equals(name) || PartyBoard.LOCAL_NAME.equals(name);
	}

	/**
	 * T-167: the party's members who haven't shared: everyone in {@code party} but you ({@code localId}, also the dev
	 * loopback's echo) and those on the board ({@code onBoard}), in the party's order.
	 */
	static List<Unshared> unshared(List<Unshared> party, long localId, Set<Long> onBoard)
	{
		List<Unshared> out = new ArrayList<>();
		for (Unshared m : party)
		{
			if (m.id != localId && !onBoard.contains(m.id))
			{
				out.add(m);
			}
		}
		return out;
	}

	/** What the panel read: the scope on show, its members, and the damage no member accounts for. */
	static final class Input
	{
		/** The room on show, and its clock in seconds. */
		String scope;
		double seconds;
		/** Other players' hits on the scope's targets, as the client saw them (Fight's othersDamage). */
		int othersDamage;
		final List<Member> members = new ArrayList<>();
		/** T-167: the party's members who haven't shared anything, in the party's order. */
		final List<Unshared> unshared = new ArrayList<>();
		/**
		 * T-209: the party members in the scope's fight, by id (seen at it, or sharing for it); null where unknown, when
		 * every member who hasn't shared is taken as in it, as before.
		 */
		Set<Long> inFight;
		/** T-294: others' damage and the clock's seconds on the boss, then on the adds; null with no switch. */
		double[] split;
		/**
		 * T-320 (Eric, 2026-12-27: "Others keeps randomly popping up"): others' damage on the boss, on the adds and in all,
		 * as it was 10 ticks or more ago; null to take it as it is.
		 */
		int[] stood;
	}

	/** T-209: the members who haven't shared and were in the fight: all of them where that isn't known. */
	static List<Unshared> atFight(List<Unshared> unshared, Set<Long> inFight)
	{
		if (inFight == null)
		{
			return unshared;
		}
		List<Unshared> out = new ArrayList<>();
		for (Unshared u : unshared)
		{
			if (inFight.contains(u.id))
			{
				out.add(u);
			}
		}
		return out;
	}

	// ---- the model ----

	/** T-294: with the room's switch, a tab for each side of it too: boss, adds, then the whole room. */
	static PartyTab party(Input in)
	{
		PartyTab t = one(in, 2);
		if (in.split != null)
		{
			List<Member> all = new ArrayList<>(in.members);
			List<PartyTab> views = new ArrayList<>();
			for (int v = 0; v < 2; v++)
			{
				in.members.clear();
				for (Member m : all)
				{
					in.members.add(m.view(v));
				}
				in.othersDamage = (int) in.split[2 * v];
				in.seconds = in.split[2 * v + 1];
				PartyTab side = one(in, v);
				side.side = v == 0 ? " (boss)" : " (adds)";
				side.byView = views;
				views.add(side);
			}
			views.add(t);
			t.byView = views;
			t.side = " (all)";
		}
		return t;
	}

	static PartyTab one(Input in, int view)
	{
		// T-209: others is split only between the members who haven't shared and were in the fight.
		List<Unshared> fighting = atFight(in.unshared, in.inFight);
		// T-320: a sharing member's hit is seen at once and in their figures up to 5 ticks and the trip later. So with nobody
		// unshared to put it on, others counts only once what was seen 10 ticks ago is more than the members now account for.
		int others = in.stood != null && fighting.isEmpty() && others(in.stood[view], in.members) == 0 ? 0
			: others(in.othersDamage, in.members);
		double seconds = Math.max(0.6, in.seconds);
		List<PartyRow> rows = new ArrayList<>();
		for (Member m : in.members)
		{
			rows.add(row(m, seconds));
		}
		double rate = others / seconds;
		if (!fighting.isEmpty())
		{
			// T-216: one member not running Luck vs Skill is drawn as themselves, their picture and name, in a colour of their
			// own. T-208: two or more are one row, "N members", which can't be split.
			Unshared u = fighting.get(0);
			boolean alone = fighting.size() == 1;
			rows.add(new PartyRow(alone ? u.name : fighting.size() + " members", alone ? COLOURS[freeSlot(in.members)
				% COLOURS.length] : OTHERS, alone ? u.avatar : null, APPROX + compact(others), rate, APPROX + dps(rate)));
		}
		else if (others > 0)
		{
			rows.add(new PartyRow("others", OTHERS, null, compact(others), rate, dps(rate)));
		}
		return new PartyTab(in.scope, duration(seconds), rows);
	}

	/** T-216: the first colour no sharing member has: the lone member not running Luck vs Skill's. */
	static int freeSlot(List<Member> members)
	{
		Set<Integer> used = new java.util.HashSet<>();
		for (Member m : members)
		{
			if (!m.you && !m.echo)
			{
				used.add(Math.floorMod(m.slot, COLOURS.length));
			}
		}
		for (int i = 0; i < COLOURS.length; i++)
		{
			if (!used.contains(i))
			{
				return i;
			}
		}
		return used.size();
	}

	/** T-216: damage over the member's own clock ({@link LuckVsSkillUpdate#ct}), the scope's where they didn't send it. */
	static double rate(double damage, LuckVsSkillUpdate f, double seconds)
	{
		double own = f.ct > 0 ? f.ct * SECONDS_PER_TICK : seconds;
		return own <= 0 ? 0 : damage / Math.max(0.6, own);
	}

	static PartyRow row(Member m, double seconds)
	{
		LuckVsSkillUpdate f = m.figures;
		// T-134: all their damage: the weapon's and their thrall, recoil and damage over time.
		double rate = rate(f.all(), f, seconds);
		String a = m.whole ? APPROX : "";
		PartyRow r = new PartyRow(m.name, m.colour(), m.avatar, a + compact(f.all()), rate, a + dps(rate));
		r.you = m.you;
		r.sources = m.sources;
		r.luckP = f.p;
		if (f.e > 0)
		{
			// T-247: against all of it: the weapon's expected and the same other damage, luck-neutral, as the card has it.
			r.expRate = rate(f.e + Math.max(0, f.o), f, seconds);
			r.expRateText = a + dps(r.expRate);
		}
		return r;
	}

	/**
	 * The damage no sharing member accounts for: other players' hits less the members' own, all of it (T-134: their
	 * thrall's splats reach you as another player's too). Never negative. T-169: never less the dev loopback's echo,
	 * whose figures are your own and never among other players' hits (Eric, 2026-11-05: a duo partner read 0).
	 */
	static int others(int othersDamage, List<Member> members)
	{
		long members_ = 0;
		for (Member m : members)
		{
			if (!m.you && !m.echo)
			{
				members_ += m.figures.all();
			}
		}
		return (int) Math.max(0, othersDamage - members_);
	}

	// ---- formatting ----

	static String compact(int n)
	{
		return n >= 100_000 ? Math.round(n / 1000.0) + "k" : n >= 10_000 ? String.format(Locale.ENGLISH, "%.1fk",
			n / 1000.0) : number(n);
	}

	static String dps(double rate)
	{
		return String.format(Locale.ENGLISH, "%.1f", rate);
	}
}
