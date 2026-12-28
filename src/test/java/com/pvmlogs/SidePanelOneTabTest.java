package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/**
 * T-202 (Eric, 2026-11-10 07:41): one Fight tab, every view with the same sections and no "Damage over time", "Ticks"
 * or "Details". T-238 (edition D): Damage alone, live and after; the card for a room only (T-253: no whole-raid view).
 */
public class SidePanelOneTabTest
{
	private static final List<String> OLD_IDS = Arrays.asList("chart", "ticks", "details", "rooms", "targets");

	/** Every view of the Fight tab, by name. */
	private static Map<String, SidePanelModel.Input> views()
	{
		final Map<String, SidePanelModel.Input> out = new LinkedHashMap<>();
		out.put("room, live", SidePanelExamples.live());
		out.put("room, killed", SidePanelExamples.dead());
		out.put("room with its timeline, live", SidePanelTimelineExamples.input(SidePanelTimelineExamples.kill(), false));
		out.put("room with its timeline, killed", SidePanelTimelineExamples.input(SidePanelTimelineExamples.kill(), true));
		out.put("Araxxor, Celebrations on", SidePanelKillCardExamples.araxxorKill());
		out.put("Araxxor, Celebrations off", SidePanelKillCardExamples.off());
		out.put("Sire with weapons", SidePanelExamples.sireWeapons());
		out.put("before the first attack", SidePanelExamples.preAttack());
		return out;
	}

	private static List<String> ids(SidePanelModel.Input in)
	{
		final List<String> out = new ArrayList<>();
		for (Component k : SidePanelProbe.panel(in).fightTab().getComponents())
		{
			if (k instanceof SidePanelFold)
			{
				out.add(((SidePanelFold) k).title.toLowerCase());
			}
		}
		return out;
	}

	@Test
	public void noOldSectionInAnyView()
	{
		for (Map.Entry<String, SidePanelModel.Input> v : views().entrySet())
		{
			for (String id : ids(v.getValue()))
			{
				assertFalse(v.getKey() + ": " + id, OLD_IDS.contains(id));
			}
		}
	}

	@Test
	public void damageAloneInEveryViewWithDamage()
	{
		// Tools under it in every view (#295: Save log after a kill).
		assertEquals(Arrays.asList("damage", "tools"), ids(SidePanelExamples.dead()));
		assertEquals(Arrays.asList("damage", "tools"), ids(SidePanelExamples.live()));
	}

	@Test
	public void theCardOnlyForARoom()
	{
		for (Map.Entry<String, SidePanelModel.Input> v : views().entrySet())
		{
			final SidePanelModel.Input in = v.getValue();
			final boolean room = in.kind == SidePanelModel.Kind.ROOM;
			assertEquals(v.getKey(), room, SidePanelModel.fight(in).card != null);
		}
	}
}
