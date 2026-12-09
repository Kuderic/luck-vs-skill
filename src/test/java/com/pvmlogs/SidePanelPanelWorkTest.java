package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-218 (Eric, 2026-11-11 21:52: "Game freezes after a boss dies and side panel is recalculating / drawing"): one
 * rebuild at the kill, and no whole rebuild in a fight for a row more; the build off the client thread. T-248: the client
 * thread reads and copies ({@link SidePanelModel#ready}), Swing's thread builds, in place of T-218's build thread.
 */
public class SidePanelPanelWorkTest
{
	@Test
	public void theKillIsOneApplyAndOneRebuild()
	{
		final SidePanelHydraLagTest.Hydra h = new SidePanelHydraLagTest.Hydra();
		final SidePanelWeaponRows rows = new SidePanelWeaponRows();
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		h.run(212);
		p.apply(SidePanelHydraLagTest.snapshot(h.input(rows, 0, false)));
		final int builds = p.fightTab().builds();
		h.kill();
		p.apply(SidePanelHydraLagTest.snapshot(h.input(rows, 0, true)));
		assertEquals(builds + 1, p.fightTab().builds());
		// The record's refresh, when it comes after, finds nothing new: no rebuild.
		p.apply(SidePanelHydraLagTest.snapshot(h.input(rows, 0, true)));
		assertEquals(builds + 1, p.fightTab().builds());
	}

	@Test
	public void aRowMoreInAFightRebuildsNothingWhole()
	{
		final SidePanelHydraLagTest.Hydra h = new SidePanelHydraLagTest.Hydra();
		final SidePanelWeaponRows rows = new SidePanelWeaponRows();
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		h.run(6);
		p.apply(SidePanelHydraLagTest.snapshot(h.input(rows, 0, false)));
		final SidePanelFight tab = p.fightTab();
		final int builds = tab.builds();
		final int first = tab.rows().rows().size();
		while (h.tick < 212)
		{
			h.run(PvmPerformancePanel.UPDATE_TICKS);
			p.apply(SidePanelHydraLagTest.snapshot(h.input(rows, 0, false)));
		}
		// Eric's three: the first hit taken (no Damage taken section in edition D), the weapon switched and the missed
		// switch: a row more, painted in place.
		assertEquals("no whole rebuild in the fight", builds, tab.builds());
		assertEquals(first + 1, tab.rows().rows().size());
	}

	@Test
	public void theCopyHoldsTheFiguresAsTheyWereAndTheBuildReadsNothingLive()
	{
		final SidePanelHydraLagTest.Hydra h = new SidePanelHydraLagTest.Hydra();
		h.run(120);
		final SidePanelModel.Input in = SidePanelModel.ready(h.input(new SidePanelWeaponRows(), 0, false));
		final PanelSnapshot.FightTab before = SidePanelModel.fight(in);
		final int damage = in.scope.damage();
		assertNull(in.view);
		// The fight goes on on the client thread: the copy doesn't move.
		h.run(60);
		assertEquals(damage, in.scope.damage());
		assertTrue(h.room.getDamageDealt() > damage);
		final PanelSnapshot.FightTab again = SidePanelModel.fight(in);
		assertEquals(before.card.clock, again.card.clock);
		assertEquals(before.card.dps, again.card.dps);
		assertEquals(before.damage.rows.get(0).damage, again.damage.rows.get(0).damage);
		// The same as a build straight from the live room at the time of the copy.
		final SidePanelHydraLagTest.Hydra live = new SidePanelHydraLagTest.Hydra();
		live.run(120);
		final PanelSnapshot.FightTab fresh = SidePanelModel.fight(live.input(new SidePanelWeaponRows(), 0, false));
		assertEquals(fresh.card.clock, before.card.clock);
		assertEquals(fresh.card.dps, before.card.dps);
		assertEquals(fresh.card.luckTip, before.card.luckTip);
		assertEquals(fresh.damage.rows.get(0).damage, before.damage.rows.get(0).damage);
		assertEquals(fresh.damage.rows.get(0).sub, before.damage.rows.get(0).sub);
	}

	@Test
	public void everyExampleBuildsTheSameFromItsCopy()
	{
		for (java.util.function.Supplier<SidePanelModel.Input> make : java.util.Arrays.<java.util.function.Supplier<
			SidePanelModel.Input>>asList(SidePanelKillCardExamples::araxxorKill, SidePanelKillCardExamples::araxxorLive,
			SidePanelKillCardExamples::vardorvisKill, SidePanelExamples::dead, SidePanelExamples::live,
			SidePanelExamples::unscoredAdds, SidePanelExamples::raid, SidePanelExamples::sireWeapons))
		{
			final PanelSnapshot.FightTab live = SidePanelModel.fight(make.get());
			final PanelSnapshot.FightTab copy = SidePanelModel.fight(SidePanelModel.ready(make.get()));
			assertEquals(String.valueOf(live.card == null), String.valueOf(copy.card == null));
			if (live.card != null)
			{
				assertEquals(live.card.clock, copy.card.clock);
				assertEquals(live.card.dps, copy.card.dps);
				assertEquals(live.card.luckTime, copy.card.luckTime);
				assertEquals(live.card.dpsTip, copy.card.dpsTip);
			}
			assertEquals(live.damage == null, copy.damage == null);
			if (live.damage != null)
			{
				assertEquals(live.damage.hint.text, copy.damage.hint.text);
				assertEquals(live.damage.rows.size(), copy.damage.rows.size());
				for (int i = 0; i < live.damage.rows.size(); i++)
				{
					assertEquals(live.damage.rows.get(i).damage, copy.damage.rows.get(i).damage);
					assertEquals(live.damage.rows.get(i).sub, copy.damage.rows.get(i).sub);
				}
			}
			assertEquals(live.byTarget == null, copy.byTarget == null);
		}
	}
}
