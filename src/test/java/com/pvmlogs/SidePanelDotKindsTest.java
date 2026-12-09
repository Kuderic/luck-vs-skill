package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * T-063: burn, poison, venom and bleed each on their own line in the side panel,
 * from T-062's figures: the details, the Damage taken card, the Trip's other
 * damage, a Damage row a kind, and the Trip's tile naming the kind (T-202: the
 * Fight tab has no tiles). What has no kind (an old kill's) is one {@code DoT} line.
 */
public class SidePanelDotKindsTest
{
	private static List<String> sources(PanelSnapshot.Sources s)
	{
		final List<String> out = new ArrayList<>();
		for (PanelSnapshot.Source r : s.rows)
		{
			out.add(r.name + " " + r.damage + " " + r.share);
		}
		return out;
	}

	@Test
	public void otherKindsByNameAndTheirRowNames()
	{
		final SidePanelModel.Input in = SidePanelExamples.live();
		in.scoredDot = 12 + 7 + 3;
		in.scoredDotByKind = SidePanelExamples.kinds("bleed", 12, "disease", 7);
		final List<String> names = new ArrayList<>();
		for (PanelSnapshot.Source r : SidePanelModel.fight(in).damage.rows)
		{
			names.add(r.name);
		}
		assertTrue(names.toString(), names.containsAll(java.util.Arrays.asList("Bleed", "Disease", "Damage over time")));
		in.scoredDot = 12;
		in.scoredDotByKind = SidePanelExamples.kinds("bleed", 12);
		assertTrue(SidePanelModel.otherDamage(in), SidePanelModel.otherDamage(in).endsWith("12 bleed"));
	}

	@Test
	public void aNewKindMidFightIsOneStructureChange()
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		final SidePanelModel.Input venom = SidePanelExamples.live();
		venom.scoredDot = 20;
		venom.scoredDotByKind = SidePanelExamples.kinds("venom", 20);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(venom)));
		final SidePanelFight tab = panel.fightTab();
		final int builds = tab.builds();
		// More venom: values in place.
		final SidePanelModel.Input more = SidePanelExamples.live();
		more.scoredDot = 34;
		more.scoredDotByKind = SidePanelExamples.kinds("venom", 34);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(more)));
		assertEquals(builds, tab.builds());
		// A burn too: T-218, a row added in place in Damage, never a rebuild of the tab.
		final int rowsBefore = SidePanelModel.fight(more).damage.rows.size();
		final SidePanelModel.Input burn = SidePanelExamples.live();
		burn.scoredDot = 40;
		burn.scoredDotByKind = SidePanelExamples.kinds("burn", 6, "venom", 34);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(burn)));
		assertEquals(builds, tab.builds());
		assertEquals(rowsBefore + 1, SidePanelModel.fight(burn).damage.rows.size());
		assertEquals(rowsBefore + 1, sourceRows(tab));
		panel.apply(new PanelSnapshot(SidePanelModel.fight(burn)));
		assertEquals(builds, tab.builds());
	}

	@Test
	public void aRoomsKindsAreSummedOverItsScoredFights()
	{
		final Encounter room = new Encounter("Zulrah", null, 0L);
		final Fight a = new Fight("Zulrah", NpcIds.GOBLIN, 1, 500, 1000, null, 0);
		final Fight b = new Fight("Zulrah", NpcIds.GOBLIN, 1, 500, 60_000, null, 0);
		a.recordDotDamage(12, net.runelite.api.HitsplatID.VENOM);
		b.recordDotDamage(18, net.runelite.api.HitsplatID.VENOM);
		b.recordDotDamage(4, net.runelite.api.HitsplatID.BURN);
		room.add(a);
		room.add(b);
		final SidePanelModel.Input in = new SidePanelModel.Input();
		SidePanelModel.fillRoom(in, room);
		assertEquals(34, in.scoredDot);
		assertEquals(SidePanelExamples.kinds("venom", 30, "burn", 4), in.scoredDotByKind);
		assertEquals("34 DoT", SidePanelModel.otherDamage(in));
	}

	private static int sourceRows(SidePanelFight tab)
	{
		return tab.rows().rows().size();
	}
}
