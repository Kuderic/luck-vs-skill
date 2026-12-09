package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/** T-046: the side panel must never lag the game. */
public class SidePanelNoLagTest
{
	// ---- A live fight, fed a tick at a time the way the plugin feeds it ----

	/** A fight recorded tick by tick in one store: an attack every four ticks, a spec now and then, idle and eating spans. */
	private static final class Live
	{
		final int[] clock = {0};
		final FightTimeline.Store store = new FightTimeline.Store();
		final Fight fight = new Fight("Vardorvis", NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		final Encounter room = new Encounter("Vardorvis", null, 0L);
		final FightTimeline line;
		private int cooldown;
		private int attacks;
		int tick;

		Live()
		{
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
					fight.recordDamageDealt(special ? 41 : 27, 0L, true);
					line.attributeSplat(Integer.MIN_VALUE);
				}
				cooldown = 3;
			}
		}

		FightTimeline.View view()
		{
			return FightTimeline.room(room, store);
		}

		SidePanelModel.Input input(SidePanelWeaponRows rows, int chartFrom)
		{
			final SidePanelModel.Input in = new SidePanelModel.Input();
			in.zone = SidePanelExamples.ZONE;
			in.kind = SidePanelModel.Kind.ROOM;
			SidePanelModel.fillRoom(in, room);
			in.view = view();
			in.weaponRows = rows == null ? null : rows.rows(room, in.view);
			return in;
		}
	}

	// ---- 1. At most every 5 ticks ----

	@Test
	public void aRunningFightUpdatesEveryFiveTicks()
	{
		assertEquals(5, PvmPerformancePanel.UPDATE_TICKS);
		// The same fight running, live updates on: every 5 ticks, not between.
		for (int since = 0; since < 5; since++)
		{
			assertFalse(PvmPerformancePanel.due(false, true, true, true, since));
		}
		assertTrue(PvmPerformancePanel.due(false, true, true, true, 5));
		// Live updates off: nothing until the fight ends, however long.
		assertFalse(PvmPerformancePanel.due(false, true, true, false, 1000));
		// At once: forced (opening the panel, a fold, a tab switch), something on show changed (the fight ending), or no
		// fight running.
		assertTrue(PvmPerformancePanel.due(true, true, true, true, 0));
		assertTrue(PvmPerformancePanel.due(true, true, true, false, 0));
		assertTrue(PvmPerformancePanel.due(false, true, false, true, 0));
		assertTrue(PvmPerformancePanel.due(false, true, false, false, 0));
		assertTrue(PvmPerformancePanel.due(false, false, true, true, 0));
	}

	// ---- 2. No layout between structure changes ----

	@Test
	public void noLayoutWhileAFightRuns()
	{
		final Live live = new Live();
		live.run(130);
		final SidePanelWeaponRows rows = new SidePanelWeaponRows();
		final PvmPerformancePanel panel = SidePanelProbe.panel(live.input(rows, 0));
		final SidePanelFight tab = panel.fightTab();
		final int builds = tab.builds();
		int updates = 0;
		int layouts = 0;
		// Ten minutes of a fight, a snapshot every 5 ticks.
		while (live.tick < 1000)
		{
			live.run(PvmPerformancePanel.UPDATE_TICKS);
			final PanelSnapshot next = new PanelSnapshot(SidePanelModel.fight(live.input(rows, 0)));
			final int asked = SidePanelProbe.layouts(() -> panel.apply(next));
			updates++;
			assertEquals("no rebuild while the structure holds", builds, tab.builds());
			if (asked > 0)
			{
				// T-248: the card and the rows are painted at fixed heights; only a row coming lays out (Damage alone).
				layouts++;
				SidePanelProbe.layout(tab);
			}
		}
		assertTrue(updates >= 170);
		System.out.println("T-046: " + updates + " updates, " + layouts + " layouts");
		// A weapon row arriving: a handful in ten minutes, against every update before T-046.
		assertTrue("layouts " + layouts, layouts <= 2);
	}

	// ---- 3. Cheap painting ----

	@Test
	public void theTabPaintsTheSameThroughItsBuffer()
	{
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelExamples.live(), SidePanelExamples.dead()})
		{
			final SidePanelFight tab = SidePanelProbe.panel(in).fightTab();
			for (int scale = 1; scale <= 2; scale++)
			{
				// Printed: painted straight, as the renders paint it. Painted: through the buffer, as the screen gets it.
				final BufferedImage printed = image(tab.getWidth(), tab.getHeight(), scale);
				final Graphics2D pg = graphics(printed, scale);
				tab.printAll(pg);
				pg.dispose();
				final BufferedImage painted = image(tab.getWidth(), tab.getHeight(), scale);
				final Graphics2D g = graphics(painted, scale);
				tab.paint(g);
				g.dispose();
				assertSame(printed, painted);
			}
		}
	}

	// ---- 4. The Damage rows' sums ----

	@Test
	public void keptRowsMatchAddingUpEveryAttack()
	{
		final Live live = new Live();
		final SidePanelWeaponRows kept = new SidePanelWeaponRows();
		int maxAdded = 0;
		while (live.tick < 1500)
		{
			live.run(PvmPerformancePanel.UPDATE_TICKS);
			final FightTimeline.View view = live.view();
			final List<SidePanelModel.WeaponRow> rows = kept.rows(live.room, view);
			final List<SidePanelModel.WeaponRow> all = SidePanelWeaponRows.rows(view);
			assertEquals(all.size(), rows.size());
			for (int i = 0; i < all.size(); i++)
			{
				final SidePanelModel.WeaponRow a = all.get(i);
				final SidePanelModel.WeaponRow b = rows.get(i);
				assertEquals(a.name, b.name);
				assertEquals(a.special, b.special);
				assertEquals(a.attacks, b.attacks);
				assertEquals(a.damage, b.damage);
				assertEquals(a.expected, b.expected, 1e-9);
				assertEquals(a.expectedKnown, b.expectedKnown);
				assertEquals(a.itemId, b.itemId);
				assertEquals(a.style, b.style);
			}
			if (live.tick > 300)
			{
				maxAdded = Math.max(maxAdded, kept.added());
			}
		}
		// Each build adds the last minute's attacks (an attack every 4 ticks: about 25) and the few that settle: the same at
		// 15 minutes as at 2.
		assertTrue("added " + maxAdded, maxAdded <= SidePanelWeaponRows.SETTLE_TICKS / 4 + 5);
		// Another scope starts over.
		final Live other = new Live();
		other.run(50);
		assertEquals(SidePanelWeaponRows.rows(other.view()).get(0).attacks, kept.rows(other.room, other.view()).get(0).attacks);
	}

	// ---- helpers ----

	private static BufferedImage image(int w, int h, int scale)
	{
		return new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_RGB);
	}

	private static Graphics2D graphics(BufferedImage img, int scale)
	{
		final Graphics2D g = img.createGraphics();
		g.scale(scale, scale);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		return g;
	}

	private static void assertSame(BufferedImage expected, BufferedImage actual)
	{
		assertEquals(expected.getWidth(), actual.getWidth());
		assertEquals(expected.getHeight(), actual.getHeight());
		int differ = 0;
		for (int y = 0; y < expected.getHeight(); y++)
		{
			for (int x = 0; x < expected.getWidth(); x++)
			{
				if (expected.getRGB(x, y) != actual.getRGB(x, y))
				{
					differ++;
				}
			}
		}
		assertEquals("pixels that differ", 0, differ);
	}
}
