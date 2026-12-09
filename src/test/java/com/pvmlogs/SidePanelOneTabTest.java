package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;

/**
 * T-202 (Eric, 2026-11-10 07:41: "Why does the celebrations setting move damage over time out from damage? and timeline
 * is missing."): one Fight tab. Celebrations is the kill-end moment alone (the die roll and flash), and every view, a
 * room, a whole raid, a run of monsters, History's kill and a party member's fight, has T-196's merged sections: the
 * Timeline inside Damage, the attack rhythm inside Skill, and no "Damage over time", "Ticks" or "Details".
 */
public class SidePanelOneTabTest
{
	private static final List<String> OLD_IDS = Arrays.asList("chart", "ticks", "details");
	private static final List<String> OLD_TITLES = Arrays.asList("Damage over time", "Ticks", "Details");

	// ---- the views ----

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

	/** History's picked kill, with its timeline. */
	static SidePanelModel.Input historysKill()
	{
		final SidePanelTimelineExamples.Built kill = SidePanelTimelineExamples.kill();
		kill.fight.end(true, SidePanelExamples.at(15, 31));
		final List<Fight> history = java.util.Collections.singletonList(kill.fight);
		return SidePanelHistory.savedKill(history, SidePanelHistory.allRooms(history).get(0), -1,
			SidePanelHistoryExamples.NOW, SidePanelExamples.ZONE, null, kill.view());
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
		out.put("run of monsters", SidePanelRunExamples.saved());
		out.put("run of monsters, live", SidePanelRunExamples.live());
		out.put("History's kill", historysKill());
		out.put("before the first attack", SidePanelExamples.preAttack());
		return out;
	}

	private static PvmPerformancePanel panel(SidePanelModel.Input in)
	{
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelModel.fight(in)));
		SidePanelPictures.openAll(p.fightTab());
		return p;
	}

	// ---- one set of sections ----

	@Test
	public void noDamageOverTimeTicksOrDetailsInAnyView()
	{
		final Map<String, Container> tabs = new LinkedHashMap<>();
		for (Map.Entry<String, SidePanelModel.Input> v : views().entrySet())
		{
			tabs.put(v.getKey(), panel(v.getValue()).fightTab());
			final String structure = SidePanelModel.fight(v.getValue()).structure();
			assertFalse(v.getKey() + ": " + structure, structure.contains("|D"));
		}
		for (Map.Entry<String, Container> t : tabs.entrySet())
		{
			for (SidePanelSection s : all(t.getValue(), SidePanelSection.class))
			{
				assertFalse(t.getKey() + ": " + s.id(), OLD_IDS.contains(s.id()));
				assertFalse(t.getKey() + ": " + s.title(), OLD_TITLES.contains(s.title()));
			}
		}
	}

	@Test
	public void theSameSectionsInEveryViewLessWhatItHasNoDataFor()
	{
		// T-238 (edition D): Damage alone, plus Rooms in a raid; live and after the same.
		assertEquals(Arrays.asList("damage"), ids(panel(SidePanelExamples.dead()).fightTab()));
		assertEquals(Arrays.asList("damage", "rooms"), ids(panel(toaRaid(true)).fightTab()));
		assertEquals(Arrays.asList("damage"), ids(panel(SidePanelExamples.live()).fightTab()));
		// A run has no luck or skill (T-095): Damage under its four tiles.
		assertEquals(Arrays.asList("damage"), ids(panel(SidePanelRunExamples.saved()).fightTab()));
	}

	@Test
	public void theCardOnlyForARoom()
	{
		for (Map.Entry<String, SidePanelModel.Input> v : views().entrySet())
		{
			final SidePanelModel.Input in = v.getValue();
			final PanelSnapshot.FightTab tab = SidePanelModel.fight(in);
			final boolean room = in.kind == SidePanelModel.Kind.ROOM && !in.run;
			assertEquals(v.getKey(), room, tab.card != null);
			assertEquals(v.getKey(), room, all(panel(in).fightTab(), SidePanelKillCard.class).size() == 1);
			// No tiles in place of the card: only a run's four (kills, kills an hour, DPS, damage).
			assertEquals(v.getKey(), in.run, tab.tiles != null);
		}
	}

	// ---- Celebrations: the moment only ----

	@Test
	public void theSettingSaysItIsTheMoment() throws Exception
	{
		final Method m = PvmPerformanceConfig.class.getMethod("panelCelebrations");
		final ConfigItem item = m.getAnnotation(ConfigItem.class);
		assertEquals("panelCelebrations", item.keyName());
		assertEquals("Celebrations", item.name());
		assertTrue(item.description(), item.description().startsWith("The die roll and flash on the kill card when a kill"
			+ " ends."));
		assertFalse(item.description(), item.description().toLowerCase().contains("tiles"));
		// Default on.
		final PvmPerformanceConfig config = (PvmPerformanceConfig) java.lang.reflect.Proxy.newProxyInstance(
			PvmPerformanceConfig.class.getClassLoader(), new Class<?>[]{PvmPerformanceConfig.class},
			(proxy, method, args) -> java.lang.invoke.MethodHandles.privateLookupIn(PvmPerformanceConfig.class,
				java.lang.invoke.MethodHandles.lookup()).unreflectSpecial(method, PvmPerformanceConfig.class)
				.bindTo(proxy).invokeWithArguments(args == null ? new Object[0] : args));
		assertTrue(config.panelCelebrations());
	}

	// ---- helpers ----

	private static List<String> ids(Container tab)
	{
		final List<String> out = new ArrayList<>();
		for (Component k : tab.getComponents())
		{
			if (k instanceof SidePanelSection)
			{
				out.add(((SidePanelSection) k).id());
			}
		}
		return out;
	}

	private static <T> List<T> all(Container c, Class<T> type)
	{
		final List<T> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (type.isInstance(k))
			{
				out.add(type.cast(k));
			}
			if (k instanceof Container)
			{
				out.addAll(all((Container) k, type));
			}
		}
		return out;
	}
}
