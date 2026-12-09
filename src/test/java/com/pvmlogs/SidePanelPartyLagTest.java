package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JComponent;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/**
 * T-130 review, T-176: the party must cost what the Fight tab does alone. Since T-176 it's on the Fight tab: the meter
 * and the party's chart above your panels, which are the Fight tab's own (one copy, its chart sent incrementally). The
 * same fight on the Fight tab solo and in a party of four, a snapshot every 5 ticks.
 */
public class SidePanelPartyLagTest
{
	/** A fight fed a tick at a time, as SidePanelNoLagTest's: an attack every 4 ticks, a spec now and then, idle spans. */
	static final class Live
	{
		final int[] clock = {0};
		final FightTimeline.Store store = new FightTimeline.Store();
		final Fight fight;
		final Encounter room;
		final FightTimeline line;
		final int hit;
		private int cooldown;
		private int attacks;
		int tick;

		Live(int hit)
		{
			this.hit = hit;
			fight = new Fight("Verzik Vitur", NpcIds.GOBLIN, 1, 700, 1_000L, null, 0);
			room = new Encounter("Verzik Vitur", null, 1_000L);
			store.setClock(() -> clock[0]);
			store.attach(fight);
			line = store.of(fight);
			room.add(fight);
		}

		void run(int ticks)
		{
			for (int end = tick + ticks; tick < end; tick++)
			{
				clock[0] = tick;
				if (tick % 97 >= 90)
				{
					fight.recordTickLost(tick % 97 >= 95);
					cooldown = 0;
					continue;
				}
				if (cooldown > 0)
				{
					fight.recordTickSpent();
					cooldown--;
					continue;
				}
				attacks++;
				final boolean special = attacks % 23 == 0;
				fight.recordAttackMade(false, 1.0, false);
				line.describeLatest(special ? "Burning claws" : "Abyssal tentacle", special ? ItemID.BONE_CLAWS
					: ItemID.ABYSSAL_TENTACLE, null, FightTimeline.Style.MELEE, tick);
				if (special)
				{
					line.markLatestSpecial();
				}
				fight.recordExpected(49, 0.55, special ? 30 : 13.5, 233);
				if (attacks % 2 == 1)
				{
					fight.recordDamageDealt(special ? hit + 14 : hit, 0L, true);
					line.attributeSplat(Integer.MIN_VALUE);
				}
				cooldown = 3;
			}
		}

		FightTimeline.View view()
		{
			return FightTimeline.room(room, store);
		}

		/** The Fight tab's input, its chart sent from {@code chartFrom}. */
		SidePanelModel.Input input(SidePanelWeaponRows rows, int chartFrom)
		{
			final SidePanelModel.Input in = new SidePanelModel.Input();
			in.zone = SidePanelExamples.ZONE;
			in.kind = SidePanelModel.Kind.ROOM;
			SidePanelModel.fillRoom(in, room);
			in.view = view();
			in.weaponRows = rows.rows(room, in.view);
			return in;
		}

		/** What they send mid-fight, as the board holds it. */
		LuckVsSkillUpdate update()
		{
			return PartyShare.build(LuckVsSkillUpdate.LIVE, room, view().attacks, 0);
		}
	}

	/** The party mid-fight: you, and three members each with their own fight; their panels attached as the panel does. */
	static final class Party
	{
		final Live you = new Live(27);
		final Live[] them = {new Live(31), new Live(22), new Live(25)};
		final String[] names = {"Quillon", "Vey", "Old Tam"};
		final SidePanelWeaponRows rows = new SidePanelWeaponRows();

		void run(int ticks)
		{
			you.run(ticks);
			for (Live l : them)
			{
				l.run(ticks);
			}
		}

		Object key()
		{
			return Arrays.asList(you.room, you.view().startTick);
		}

		PanelSnapshot fightSnapshot()
		{
			return new PanelSnapshot(SidePanelModel.fight(you.input(rows, 0)));
		}

		/** T-176: what the panel builds on the Fight tab in a party: your Fight tab and the party, together. */
		PanelSnapshot snapshot()
		{
			return new PanelSnapshot(fightSnapshot().fight, null, partySnapshot().party);
		}

		/** The party alone: your row as you send it, every member's panels attached as the panel attaches them. */
		PanelSnapshot partySnapshot()
		{
			final SidePanelParty.Input in = new SidePanelParty.Input();
			in.inParty = true;
			in.scope = "Verzik Vitur";
			in.live = true;
			in.seconds = you.tick * LedgerRows.SECONDS_PER_TICK;
			in.partySize = 4;
			in.partyKey = 5;
			in.shared = them.length;
			in.members.add(member(SidePanelParty.YOU_ID, SidePanelParty.YOU_NAME, true, you, 0));
			for (int i = 0; i < them.length; i++)
			{
				final SidePanelParty.Member m = member(60 + i, names[i], false, them[i], i);
				in.members.add(m);
			}
			return new PanelSnapshot(null, null, SidePanelParty.party(in));
		}

		private static SidePanelParty.Member member(long id, String name, boolean you, Live l, int slot)
		{
			final SidePanelParty.Member m = new SidePanelParty.Member(id, name, you, l.update());
			m.slot = slot;
			return m;
		}
	}

	/**
	 * T-130 review, T-176: the same fight, ten minutes of snapshots, on the Fight tab solo and in a party of four (the
	 * meter above your panels), and with Party folded: the build, apply and paint printed side by side, no rebuild while
	 * the shape holds, and the layout asks held near solo's. T-248: counted at Swing's repaint manager.
	 */
	@Test
	public void theFightTabInAPartyCostsWhatItDoesSolo()
	{
		final Party party = new Party();
		party.run(130);
		final PvmPerformancePanel solo = new PvmPerformancePanel(null, null, null, null);
		final PvmPerformancePanel inParty = new PvmPerformancePanel(null, null, null, null);
		final PvmPerformancePanel folded = new PvmPerformancePanel(null, null, null, null);
		solo.apply(party.fightSnapshot());
		inParty.apply(party.snapshot());
		folded.apply(party.snapshot());
		assertFalse(SidePanelProbe.find(inParty.partySection().top(), SidePanelFold.class).isFolded());
		SidePanelProbe.find(folded.partySection().top(), SidePanelFold.class).toggle();
		for (PvmPerformancePanel p : new PvmPerformancePanel[]{solo, inParty, folded})
		{
			SidePanelProbe.layout(p.fightTab());
		}
		final List<Long> soloApply = new ArrayList<>();
		final List<Long> partyApply = new ArrayList<>();
		final List<Long> soloPaint = new ArrayList<>();
		final List<Long> partyPaint = new ArrayList<>();
		final List<Long> foldedPaint = new ArrayList<>();
		int soloLayouts = 0;
		int partyLayouts = 0;
		int updates = 0;
		final int builds = inParty.fightTab().builds();
		while (party.you.tick < 1000)
		{
			party.run(PvmPerformancePanel.UPDATE_TICKS);
			final PanelSnapshot f = party.fightSnapshot();
			final PanelSnapshot q = new PanelSnapshot(f.fight, null, party.partySnapshot().party);
			updates++;
			final long[] t = new long[2];
			soloLayouts += SidePanelProbe.layouts(() ->
			{
				t[0] = System.nanoTime();
				solo.apply(f);
				t[1] = System.nanoTime();
			});
			soloApply.add(t[1] - t[0]);
			partyLayouts += SidePanelProbe.layouts(() ->
			{
				t[0] = System.nanoTime();
				inParty.apply(q);
				t[1] = System.nanoTime();
			});
			partyApply.add(t[1] - t[0]);
			folded.apply(q);
			soloPaint.add(paint(solo.fightTab()));
			partyPaint.add(paint(inParty.fightTab()));
			foldedPaint.add(paint(folded.fightTab()));
		}
		System.out.println(String.format("T-248, %d updates over ten minutes, on the same fight:%n"
				+ "  Fight tab solo:       apply p50 %.2f p99 %.2f ms, paint p50 %.2f p99 %.2f ms, layout asked %d times%n"
				+ "  Fight tab in a party: apply p50 %.2f p99 %.2f ms, paint p50 %.2f p99 %.2f ms, layout asked %d times%n"
				+ "  ... Party folded:                                paint p50 %.2f p99 %.2f ms",
			updates, ms(soloApply, 0.5), ms(soloApply, 0.99), ms(soloPaint, 0.5), ms(soloPaint, 0.99), soloLayouts,
			ms(partyApply, 0.5), ms(partyApply, 0.99), ms(partyPaint, 0.5), ms(partyPaint, 0.99), partyLayouts,
			ms(foldedPaint, 0.5), ms(foldedPaint, 0.99)));
		assertTrue(updates >= 170);
		assertEquals(builds, inParty.fightTab().builds());
		assertTrue("party layouts " + partyLayouts + " against solo's " + soloLayouts, partyLayouts <= soloLayouts + 12);
	}


	/** A whole paint of the tab, through its buffer as on screen; nanoseconds. */
	private static long paint(JComponent tab)
	{
		SidePanelProbe.layout(tab);
		final BufferedImage img = new BufferedImage(Math.max(1, tab.getWidth()), Math.max(1, tab.getHeight()),
			BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		final long t0 = System.nanoTime();
		tab.paint(g);
		final long took = System.nanoTime() - t0;
		g.dispose();
		return took;
	}

	private static double ms(List<Long> ns, double q)
	{
		final List<Long> s = new ArrayList<>(ns);
		java.util.Collections.sort(s);
		return s.get(Math.min(s.size() - 1, (int) Math.floor(q * s.size()))) / 1e6;
	}
}
