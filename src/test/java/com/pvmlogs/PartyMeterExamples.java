package com.pvmlogs;

import java.util.Arrays;
import java.util.HashSet;

/** T-318: two parties for the screen's party lines, live. Names are made up; figures are illustrative. */
final class PartyMeterExamples
{
	private PartyMeterExamples()
	{
	}

	/** T-333: a meter on a canvas this high, dragged to a spot of its own; or, {@code own} false, in RuneLite's corner. */
	static PartyOverlay at(int x, int y, int canvas, boolean own)
	{
		final PvmPerformancePlugin plugin = new PvmPerformancePlugin();
		plugin.client = proxy(net.runelite.api.Client.class, "getRealDimensions", () -> new java.awt.Dimension(800, canvas));
		final PartyOverlay o = new PartyOverlay(plugin);
		o.setPreferredLocation(own ? new java.awt.Point(x, y) : null);
		// As OverlayRenderer does before it draws.
		o.getBounds().setLocation(x, y);
		return o;
	}

	/** One of the game's interfaces, answering one question. */
	static <T> T proxy(Class<T> type, String method, java.util.function.Supplier<Object> answer)
	{
		return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
			(p, m, args) -> m.getName().equals(method) ? answer.get() : null));
	}

	/** The table's row by its name; null for none. */
	static PanelSnapshot.PartyRow row(PanelSnapshot.PartyTab t, String name)
	{
		return t.rows.stream().filter(r -> r.name.equals(name)).findFirst().orElse(null);
	}

	private static double[] part(int damage, int other, double expected, int ticks)
	{
		return new double[]{damage, other, expected, ticks, ticks, luck(damage, expected), 0};
	}

	/** Luck's percentile with a spread of 8% of the expected, about a boss kill's. */
	private static double luck(double damage, double expected)
	{
		return DamageMoments.percentile(damage, expected, Math.pow(0.08 * expected, 2));
	}

	private static SidePanelParty.Member member(long id, String name, int slot, String room, double[] boss, double[] adds,
		boolean split)
	{
		final double[] all = new double[7];
		for (int i = 0; i < 5; i++)
		{
			all[i] = boss[i] + adds[i];
		}
		all[5] = luck(all[0], all[2]);
		final LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(all);
		u.r = room;
		u.b = split ? boss : null;
		u.ad = split ? adds : null;
		final SidePanelParty.Member m = new SidePanelParty.Member(id, name, id == SidePanelParty.YOU_ID, u);
		m.slot = slot;
		return m;
	}

	private static SidePanelParty.Input input(String room, int size, int bossTicks, int addTicks, int bossOthers,
		int addOthers)
	{
		final SidePanelParty.Input in = new SidePanelParty.Input();
		in.scope = room;
		in.seconds = (bossTicks + addTicks) * 0.6;
		in.othersDamage = bossOthers + addOthers;
		in.split = new double[]{bossOthers, bossTicks * 0.6, addOthers, addTicks * 0.6};
		return in;
	}

	/** A duo at Yama, both sharing: you are unlucky, Brindle is lucky. */
	static SidePanelParty.Input yamaDuo()
	{
		final SidePanelParty.Input in = input("Yama", 2, 240, 30, 1430, 150);
		in.members.add(member(SidePanelParty.YOU_ID, SidePanelParty.YOU_NAME, 0, "Yama", part(1120, 96, 1262, 240),
			part(170, 0, 158, 30), true));
		in.members.add(member(11, "Brindle", 0, "Yama", part(1430, 0, 1204, 240), part(150, 0, 166, 30), true));
		in.members.get(0).avatar = SidePanelPartyExamples.picture(1, 'Y');
		in.members.get(1).avatar = SidePanelPartyExamples.picture(6, 'B');
		return in;
	}

	/** You alone at Yama. */
	static SidePanelParty.Input yamaAlone()
	{
		final SidePanelParty.Input in = yamaDuo();
		in.members.remove(1);
		in.othersDamage = 0;
		in.split[0] = 0;
		in.split[2] = 0;
		return in;
	}

	/** T-334: well short of expected, 5.8 DPS of 8.2: you alone, or Brindle beside you a little ahead. */
	static SidePanelParty.Input wellShort(boolean alone)
	{
		final SidePanelParty.Input in = alone ? yamaAlone() : yamaDuo();
		in.split = null;
		return rated(in, alone ? new double[][]{{5.8, 8.2}} : new double[][]{{9.9, 9.4}, {5.8, 8.2}});
	}

	/** T-337: a duo with one row well over expected, 9.4 DPS of 7.6, and the other short of it, 6.2 of 8.2. */
	static SidePanelParty.Input overAndShort(boolean youOver)
	{
		final double[] over = {9.4, 7.6};
		final double[] under = {6.2, 8.2};
		final SidePanelParty.Input in = yamaDuo();
		in.split = null;
		return rated(in, youOver ? new double[][]{over, under} : new double[][]{under, over});
	}

	/** The members' DPS and expected DPS, in order, over their own time. */
	private static SidePanelParty.Input rated(SidePanelParty.Input in, double[][] figures)
	{
		for (int i = 0; i < figures.length; i++)
		{
			final LuckVsSkillUpdate u = in.members.get(i).figures;
			u.o = 0;
			u.d = (int) Math.round(figures[i][0] * u.ct * 0.6);
			u.e = figures[i][1] * u.ct * 0.6;
			u.b = null;
			u.ad = null;
		}
		in.othersDamage = figures.length < 2 ? 0 : in.members.get(1).figures.d;
		return in;
	}

	/** The duo, and Wren, seen there and not sharing. */
	static SidePanelParty.Input yamaWithWren()
	{
		final SidePanelParty.Input in = yamaDuo();
		in.unshared.add(new SidePanelParty.Unshared(13, "Wren", SidePanelPartyExamples.picture(2, 'W')));
		in.othersDamage += 1_020;
		in.split[0] += 1_020;
		return in;
	}

	/** Five at the Maiden: Moss Pike on a version from before the split (his whole-room figures, "~"), Wren not sharing. */
	static SidePanelParty.Input maidenFive()
	{
		final String room = "The Maiden of Sugadinti";
		final SidePanelParty.Input in = input(room, 5, 130, 25, 1010 + 890 + 742 + 655, 120 + 95 + 140 + 60);
		in.members.add(member(SidePanelParty.YOU_ID, SidePanelParty.YOU_NAME, 0, room, part(948, 0, 871, 130),
			part(110, 0, 121, 25), true));
		in.members.add(member(11, "Brindle", 0, room, part(1010, 0, 1034, 130), part(120, 0, 112, 25), true));
		in.members.add(member(12, "Moss Pike", 1, room, part(890, 0, 902, 130), part(95, 0, 88, 25), false));
		in.members.add(member(14, "Corvane Ashe", 2, room, part(742, 0, 881, 130), part(140, 0, 126, 25), true));
		in.unshared.add(new SidePanelParty.Unshared(13, "Wren", SidePanelPartyExamples.picture(2, 'W')));
		// Corvane Ashe has none, so is drawn by colour.
		in.members.get(0).avatar = SidePanelPartyExamples.picture(1, 'Y');
		in.members.get(1).avatar = SidePanelPartyExamples.picture(6, 'B');
		in.members.get(2).avatar = SidePanelPartyExamples.picture(4, 'M');
		in.inFight = new HashSet<>(Arrays.asList(11L, 12L, 13L, 14L));
		return in;
	}
}
