package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/**
 * T-202 (Eric, 2026-11-10 07:41): one Fight tab, every view with the same sections and no "Damage over time", "Ticks"
 * or "Details". T-238 (edition D): Damage alone, in a room and a whole raid, live and after; the card for a room only.
 */
public class SidePanelOneTabTest
{
	private static final List<String> OLD_IDS = Arrays.asList("chart", "ticks", "details", "rooms", "targets");

	/** A whole ToA raid with its timeline: the three rooms' 920 ticks as one view, as the panel's raid view has it. */
	static SidePanelModel.Input toaRaid(boolean ended)
	{
		final SidePanelModel.Input in = SidePanelExamples.raid();
		in.ended = ended;
		final SidePanelTimelineExamples.Built b = SidePanelTimelineExamples.fight("Tombs of Amascut", "Burning claws",
			ItemID.BONE_CLAWS, 920, new int[]{5, 60, 140}, new int[]{150, 12, 360, 20, 700, 23}, new int[]{400, 8, 820, 6},
			7_600, 7_450, 400, 350, 160);
		in.view = b.view();
		return in;
	}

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
		out.put("whole raid", SidePanelExamples.raid());
		out.put("whole raid with its timeline", toaRaid(true));
		out.put("whole raid with its timeline, live", toaRaid(false));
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
				out.add(((SidePanelFold) k).id());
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
		assertEquals(Arrays.asList("damage"), ids(SidePanelExamples.dead()));
		assertEquals(Arrays.asList("damage"), ids(toaRaid(true)));
		assertEquals(Arrays.asList("damage"), ids(SidePanelExamples.live()));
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
