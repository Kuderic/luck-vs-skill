package com.pvmlogs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * T-125: party boards for the Party tab's tests and renders, each member's figures a {@link LuckVsSkillUpdate} as T-124
 * sends them. Names are invented; figures are illustrative. Shared by {@link SidePanelPartyTest} and
 * {@link SidePanelPictures}.
 */
final class SidePanelPartyExamples
{
	private SidePanelPartyExamples()
	{
	}

	static final int TWISTED_BOW = net.runelite.api.gameval.ItemID.TWISTED_BOW;
	static final int ZARYTE_CROSSBOW = net.runelite.api.gameval.ItemID.ZARYTE_XBOW;
	static final int SCYTHE = net.runelite.api.gameval.ItemID.SCYTHE_OF_VITUR;
	static final int BOWFA = net.runelite.api.gameval.ItemID.BOW_OF_FAERDHINEN;

	/** A row of attacks: item, attacks, landed, damage, expected; a special with {@code special}. */
	static LuckVsSkillUpdate.Row attacks(int item, int a, int l, int d, double e, boolean special)
	{
		final LuckVsSkillUpdate.Row r = new LuckVsSkillUpdate.Row();
		r.i = item;
		r.a = a;
		r.l = l;
		r.d = d;
		r.e = e;
		r.x = special;
		return r;
	}

	/**
	 * One member's figures for a room: damage and expected, scored ticks; with {@code after}, Luck at percentile {@code p}
	 * and {@code ls} seconds, Execution {@code x}, uptime and idle ticks, the setup's shares and costs, damage taken.
	 */
	static LuckVsSkillUpdate figures(String room, boolean after, int d, double e, int st, double p, double ls, double x,
		int idle, LuckVsSkillUpdate.Row... rows)
	{
		final LuckVsSkillUpdate u = new LuckVsSkillUpdate();
		u.k = after ? LuckVsSkillUpdate.ROOM_END : LuckVsSkillUpdate.LIVE;
		u.r = room;
		u.rs = 1_000L;
		u.d = d;
		u.e = e;
		u.st = st;
		u.ct = st;
		u.a = st / 4;
		u.kill = after;
		u.p = after ? p : -1;
		u.ls = after ? ls : 0;
		u.x = x;
		u.u = Math.max(0, 1 - idle / (double) Math.max(1, st));
		u.il = idle;
		u.bs = 0.97;
		u.bd = e * 0.012;
		u.gs = 0.98;
		u.gd = e * 0.008;
		u.ps = 1;
		u.pd = 0;
		u.tk = st / 3;
		u.th = st / 30;
		u.w = Arrays.asList(rows);
		return u;
	}

	/** A member: their id, name and figures ({@code ticks} was their chart's length, before T-247). */
	static SidePanelParty.Member member(long id, String name, boolean you, int slot, LuckVsSkillUpdate f, int ticks)
	{
		final SidePanelParty.Member m = new SidePanelParty.Member(id, name, you, f);
		m.slot = slot;
		return m;
	}

	private static SidePanelParty.Input input(String scope, double seconds, boolean live, int others)
	{
		final SidePanelParty.Input in = new SidePanelParty.Input();
		in.scope = scope;
		in.seconds = seconds;
		in.othersDamage = others;
		return in;
	}

	/** A duo at Nex, both sharing, after the kill: nobody else hit the boss. */
	static SidePanelParty.Input duo()
	{
		final SidePanelParty.Input in = input("Nex", 252, false, 19_540);
		in.members.add(member(SidePanelParty.YOU_ID, "you", true, 0, figures("Nex", true, 21_880, 20_910, 420, 0.69, 9,
			0.93, 17, attacks(TWISTED_BOW, 168, 121, 18_670, 17_860, false), attacks(ZARYTE_CROSSBOW, 6, 5, 3_210, 3_050,
				true)), 420));
		in.members.add(member(11, "Ash Kettle", false, 0, figures("Nex", true, 19_540, 20_200, 420, 0.3, -11, 0.90, 29,
			attacks(TWISTED_BOW, 171, 113, 16_880, 17_390, false), attacks(ZARYTE_CROSSBOW, 5, 3, 2_660, 2_810, true)), 420));
		return in;
	}

	/** A 4-man ToA room, Zebak, after the room; one member not sharing, whose damage is in others. */
	static SidePanelParty.Input toa()
	{
		final SidePanelParty.Input in = input("Zebak", 129, false, 3_420 + 1_990 + 1_830);
		in.members.add(member(SidePanelParty.YOU_ID, "you", true, 0, figures("Zebak", true, 2_960, 2_880, 215, 0.5, -1,
			0.91, 6, attacks(TWISTED_BOW, 52, 41, 2_410, 2_290, false), attacks(ZARYTE_CROSSBOW, 4, 3, 550, 590, true)),
			215));
		in.members.add(member(21, "Moss Pike", false, 0, figures("Zebak", true, 3_420, 3_150, 215, 0.88, 8, 0.96, 2,
			attacks(TWISTED_BOW, 54, 45, 3_420, 3_150, false)), 215));
		in.members.add(member(22, "Brindle", false, 1, figures("Zebak", true, 1_990, 2_310, 215, 0.09, -12, 0.84, 13,
			attacks(BOWFA, 61, 44, 1_990, 2_310, false)), 215));
		return in;
	}

	/** An 8-man CoX after Olm: six sharing, two not. */
	static SidePanelParty.Input cox()
	{
		final String[] names = {"you", "Quillon", "Vey", "Old Tam", "Corvane", "Ash Kettle"};
		final int[] dmg = {4_120, 4_880, 3_310, 3_905, 2_740, 4_210};
		final double[] p = {0.65, 0.9, 0.18, 0.5, 0.06, 0.56};
		int othersSeen = 6_350;
		for (int i = 1; i < dmg.length; i++)
		{
			othersSeen += dmg[i];
		}
		final SidePanelParty.Input in = input("Great Olm", 301, false, othersSeen);
		for (int i = 0; i < names.length; i++)
		{
			in.members.add(member(i == 0 ? SidePanelParty.YOU_ID : 50 + i, names[i], i == 0, i - 1, figures("Great Olm",
				true, dmg[i], dmg[i] * 0.98, 502, p[i], (p[i] - 0.5) * 30, 0.93 - 0.02 * i, 21, attacks(TWISTED_BOW, 70, 52,
					dmg[i], dmg[i] * 0.98, false)), 502));
		}
		return in;
	}

		/** A stand-in for a Discord picture: a 128 px square in two tones with a letter (the real ones come from RuneLite). */
	static java.awt.image.BufferedImage picture(int seed, char letter)
	{
		final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(128, 128,
			java.awt.image.BufferedImage.TYPE_INT_RGB);
		final java.awt.Graphics2D g = img.createGraphics();
		final java.awt.Color a = java.awt.Color.getHSBColor((seed * 0.17f) % 1f, 0.45f, 0.75f);
		final java.awt.Color b = java.awt.Color.getHSBColor((seed * 0.17f + 0.08f) % 1f, 0.55f, 0.45f);
		g.setPaint(new java.awt.GradientPaint(0, 0, a, 128, 128, b));
		g.fillRect(0, 0, 128, 128);
		g.setColor(java.awt.Color.WHITE);
		g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 72));
		final java.awt.FontMetrics f = g.getFontMetrics();
		g.drawString(String.valueOf(letter), (128 - f.charWidth(letter)) / 2, (128 + f.getAscent() - f.getDescent()) / 2);
		g.dispose();
		return img;
	}

	/** A trio where only you share: two members listed, one combined row for what they did between them. */
	static SidePanelParty.Input trioTwoNotSharing()
	{
		final SidePanelParty.Input in = input("Nex", 252, false, 27_400);
		in.members.add(member(SidePanelParty.YOU_ID, "you", true, 0, figures("Nex", true, 15_310, 14_890, 420, 0.55, 2,
			0.91, 20, attacks(TWISTED_BOW, 168, 121, 15_310, 14_890, false)), 420));
		in.unshared.add(new SidePanelParty.Unshared(81, "Moss Pike", picture(4, 'M')));
		in.unshared.add(new SidePanelParty.Unshared(82, "Brindle", null));
		return in;
	}

	/** The ToA room with a fourth member who doesn't run the plugin: others becomes about theirs. */
	static SidePanelParty.Input toaOneNotSharing()
	{
		final SidePanelParty.Input in = toa();
		in.unshared.add(new SidePanelParty.Unshared(23, "Old Tam", null));
		return in;
	}

	/** A 4-minute fight played through the plugin's calls, as a member's room message brings it (T-128). */
	static SidePanelTimelineExamples.Built longRoom()
	{
		return SidePanelTimelineExamples.fight("Zebak", "Burning claws", ItemID_BONE_CLAWS, 215, new int[]{5, 20},
			new int[]{60, 4, 150, 6}, new int[]{100, 3}, 2_100, 2_050, 300, 280, 140);
	}

	private static final int ItemID_BONE_CLAWS = net.runelite.api.gameval.ItemID.BONE_CLAWS;

	// ---- T-130 review: each row's panels from the same played fight as its meter row ----

	/**
	 * A member's fight played through the plugin's own calls ({@link SidePanelTimelineExamples#plan}): {@code attacks}
	 * with {@code item} every {@code speed} ticks, about three in four landing, dealing {@code damage} against
	 * {@code expected}, then {@code specs} specials with {@code specItem} dealing {@code specDamage}, and {@code idle}
	 * idle ticks spread through it. Everything a row shows of them (the meter's figures, the chart's line, the Fight
	 * panels) is worked out from it, so they agree.
	 */
	static SidePanelTimelineExamples.Built played(String boss, long seed, int item, String name, int speed, int attacks,
		int damage, double expected, int maxHit, int specItem, String specName, int specs, int specDamage, int idle)
	{
		final Random r = new Random(seed);
		final int[] hits = spread(r, attacks, damage, 0.75);
		for (int h : hits)
		{
			maxHit = Math.max(maxHit, h);
		}
		final List<SidePanelTimelineExamples.Stretch> plan = new ArrayList<>();
		// The idle ticks in three gaps: after a third, two thirds and all of the main weapon's attacks.
		final int third = attacks / 3;
		final int[][] parts = {Arrays.copyOfRange(hits, 0, third), Arrays.copyOfRange(hits, third, 2 * third),
			Arrays.copyOfRange(hits, 2 * third, attacks)};
		for (int i = 0; i < parts.length; i++)
		{
			plan.add(new SidePanelTimelineExamples.Stretch(name, item, FightTimeline.Style.RANGED, false, speed, parts[i],
				expected / attacks, maxHit, 0.75, idle / 3 + (i == 2 ? idle % 3 : 0)));
		}
		if (specs > 0)
		{
			plan.add(new SidePanelTimelineExamples.Stretch(specName, specItem, FightTimeline.Style.RANGED, true, 5,
				spread(r, specs, specDamage, 0.9), specDamage * 0.95 / specs, specDamage / specs * 2, 0.9, 0));
		}
		return SidePanelTimelineExamples.plan(boss, 1_000L, plan.toArray(new SidePanelTimelineExamples.Stretch[0]));
	}

	/** {@code n} hits adding to {@code total}, about {@code landing} of them landing. */
	private static int[] spread(Random r, int n, int total, double landing)
	{
		final double[] w = new double[n];
		double sum = 0;
		for (int i = 0; i < n; i++)
		{
			w[i] = r.nextDouble() < landing ? 0.3 + r.nextDouble() : 0;
			sum += w[i];
		}
		final int[] out = new int[n];
		int left = total;
		for (int i = 0; i < n; i++)
		{
			out[i] = i == n - 1 ? Math.max(0, left) : (int) Math.round(w[i] / Math.max(1e-9, sum) * total);
			left -= out[i];
		}
		return out;
	}

	/** The row for a played fight: the figures as {@link PartyShare#build} sends them, and its line on the chart. */
	static SidePanelParty.Member row(long id, String name, boolean you, int slot, SidePanelTimelineExamples.Built b,
		boolean live)
	{
		return row(id, name, you, slot, b.room, b.view(), live);
	}

	static SidePanelParty.Member row(long id, String name, boolean you, int slot, Encounter room, FightTimeline.View v,
		boolean live)
	{
		final LuckVsSkillUpdate u = PartyShare.build(live ? LuckVsSkillUpdate.LIVE : LuckVsSkillUpdate.ROOM_END, room,
			v.attacks, 0);
		final SidePanelParty.Member m = new SidePanelParty.Member(id, name, you, u);
		m.slot = slot;
		return m;
	}

	/** Your own Fight panels for a played fight: the Fight tab's model on it, as the panel builds them. */
	static PanelSnapshot.FightTab yourPanels(SidePanelTimelineExamples.Built b, boolean ended)
	{
		final SidePanelModel.Input in = new SidePanelModel.Input();
		in.zone = SidePanelExamples.ZONE;
		in.kind = SidePanelModel.Kind.ROOM;
		SidePanelModel.fillRoom(in, b.room);
		in.view = b.view();
		in.weaponRows = new SidePanelWeaponRows().rows(b.room, in.view);
		in.ended = ended;
		in.killed = ended;
		// In a party: the label reads "party" (T-132).
		in.inParty = true;
		return SidePanelModel.fight(in);
	}

	/**
	 * The ToA room at Zebak: you, Moss Pike and Brindle, each played over the same 215 ticks (2:09) and killed; one more
	 * member not sharing, in others.
	 */
	private static SidePanelTimelineExamples.Built[] zebak()
	{
		final SidePanelTimelineExamples.Built[] b = {
			played("Zebak", 1, TWISTED_BOW, "Twisted bow", 5, 38, 2_410, 2_290, 81, ZARYTE_CROSSBOW, "Zaryte crossbow", 4,
				550, 5),
			played("Zebak", 2, TWISTED_BOW, "Twisted bow", 5, 42, 3_420, 3_150, 81, 0, null, 0, 0, 5),
			played("Zebak", 3, BOWFA, "Bow of faerdhinen", 4, 49, 1_990, 2_310, 52, 0, null, 0, 0, 19)};
		for (SidePanelTimelineExamples.Built x : b)
		{
			x.fight.end(true, 1_000L + 129_000L);
		}
		return b;
	}

	/** Your Fight panels in that room, as the panel builds them while you're selected. */
	static PanelSnapshot.FightTab toaYourPanels()
	{
		return yourPanels(zebak()[0], true);
	}

	/** T-169: the dev loopback's member: your own figures, under the echo's name, marked as the panel marks it. */
	static SidePanelParty.Member echoOf(SidePanelParty.Member you, long partyId)
	{
		final SidePanelParty.Member echo = new SidePanelParty.Member(partyId, PartyBoard.ECHO_NAME, false, you.figures);
		echo.echo = true;
		return echo;
	}

	/** T-169: Eric's duo Tombs with the dev echo on: his partner doesn't run the plugin, and he out-damages them. */
	static SidePanelParty.Input zebakDuoWithEcho()
	{
		final SidePanelParty.Input in = input("Zebak", 96, false, 1_381);
		final SidePanelParty.Member you = member(SidePanelParty.YOU_ID, "you", true, 0, figures("Zebak", true, 1_634,
			1_590, 160, 0.55, 1, 0.92, 4, attacks(TWISTED_BOW, 30, 22, 1_634, 1_590, false)), 160);
		in.members.add(you);
		in.members.add(echoOf(you, 31));
		in.unshared.add(new SidePanelParty.Unshared(77, "Ash Kettle", picture(6, 'A')));
		return in;
	}
}
