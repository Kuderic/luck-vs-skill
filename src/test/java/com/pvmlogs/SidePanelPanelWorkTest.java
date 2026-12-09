package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * T-218 (Eric, 2026-11-11 21:52: "Game freezes after a boss dies and side panel is recalculating / drawing"): one
 * rebuild at the kill, and no whole rebuild in a fight for a row more. T-248: the snapshot is built on the client thread
 * where the fight is read (its cost is SidePanelHydraLagTest's), so the build thread and the copy are gone.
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
}
