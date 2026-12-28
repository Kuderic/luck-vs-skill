package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import org.junit.Test;

/**
 * T-040: the settings panel as approved; T-242: the slim edition's three
 * sections. Every setting in one, the kept keys kept, the removed ones no
 * longer read, and the defaults.
 */
public class SettingsLayoutTest
{
	/** Every setting's key, in the panel's order (section, then position). */
	static List<String> keys()
	{
		final Map<String, Integer> sections = sections().entrySet().stream()
			.collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().position()));
		return items().stream()
			.sorted(Comparator.comparingInt((ConfigItem i) -> sections.get(i.section())).thenComparingInt(ConfigItem::position))
			.map(ConfigItem::keyName)
			.collect(Collectors.toList());
	}

	private static List<ConfigItem> items()
	{
		final List<ConfigItem> items = new ArrayList<>();
		for (Method m : PvmPerformanceConfig.class.getDeclaredMethods())
		{
			final ConfigItem item = m.getAnnotation(ConfigItem.class);
			if (item != null)
			{
				items.add(item);
			}
		}
		return items;
	}

	/** The sections by their key (the constant's value). */
	private static Map<String, ConfigSection> sections()
	{
		final Map<String, ConfigSection> sections = new LinkedHashMap<>();
		for (Field f : PvmPerformanceConfig.class.getDeclaredFields())
		{
			final ConfigSection section = f.getAnnotation(ConfigSection.class);
			if (section != null)
			{
				try
				{
					sections.put((String) f.get(null), section);
				}
				catch (IllegalAccessException e)
				{
					throw new AssertionError(e);
				}
			}
		}
		return sections;
	}

	@Test
	public void threeSectionsInOrderAndOnlyDataClosed()
	{
		final List<ConfigSection> sorted = new ArrayList<>(sections().values());
		sorted.sort(Comparator.comparingInt(ConfigSection::position));
		assertEquals(Arrays.asList("DPS overlay", "Side panel", "Data & debugging"),
			sorted.stream().map(ConfigSection::name).collect(Collectors.toList()));
		assertEquals(Arrays.asList(false, false, true),
			sorted.stream().map(ConfigSection::closedByDefault).collect(Collectors.toList()));
	}

	@Test
	public void everySettingSitsInASection()
	{
		final Map<String, ConfigSection> sections = sections();
		for (ConfigItem item : items())
		{
			assertTrue(item.keyName(), sections.containsKey(item.section()));
		}
	}

	@Test
	public void theSettingsInTheirOrder()
	{
		// Every kept setting keeps its key, so users keep their values (T-040 proposal, section 5).
		assertEquals(Arrays.asList(
			"overlayShowLoadout", "overlayAlwaysDps", "overlayDpsIdleSeconds", "overlayBossesOnly", "overlayParty",
			"panelLive", "panelLargerText", "panelSmoothFont", "shareWithParty",
			"debugLogging"), keys());
	}

	/** T-125: sharing sits with the Party tab it feeds, in an open section, not in Data & debugging. */
	@Test
	public void sharingIsInTheSidePanelSection()
	{
		final ConfigItem share = items().stream().filter(i -> i.keyName().equals("shareWithParty")).findFirst().get();
		assertEquals(PvmPerformanceConfig.SIDE_PANEL_SECTION, share.section());
		assertFalse(sections().get(share.section()).closedByDefault());
	}

	@Test
	public void noTwoSettingsShareASlot()
	{
		final List<String> slots = items().stream().map(i -> i.section() + "/" + i.position()).collect(Collectors.toList());
		assertEquals(slots.size(), slots.stream().distinct().count());
	}

	@Test
	public void theNamesAsProposed()
	{
		final Map<String, String> names = items().stream().collect(Collectors.toMap(ConfigItem::keyName, ConfigItem::name));
		// T-073: the loadout overlay is the DPS overlay; its key stays.
		assertEquals("Show DPS overlay", names.get("overlayShowLoadout"));
		assertEquals("Always show DPS overlay", names.get("overlayAlwaysDps"));
		// T-284 (Eric, 2026-12-19): one timer for both modes, the key of the default mode's.
		assertEquals("DPS overlay idle after (s)", names.get("overlayDpsIdleSeconds"));
		assertEquals("Bosses only", names.get("overlayBossesOnly"));
		assertEquals("Update during fights", names.get("panelLive"));
		// T-053.
		assertEquals("Larger text", names.get("panelLargerText"));
		assertEquals("Smooth font", names.get("panelSmoothFont"));
		assertEquals("Debug logging", names.get("debugLogging"));
		// T-124.
		assertEquals("Share with my RuneLite party", names.get("shareWithParty"));
		// Eric's standing rule: no "exp" in a label.
		for (String name : names.values())
		{
			assertFalse(name, name.toLowerCase().matches(".*\\bexp\\b.*"));
		}
	}

	@Test
	public void theDefaults()
	{
		final PvmPerformanceConfig d = new PvmPerformanceConfig()
		{
		};
		assertTrue(d.overlayShowLoadout());
		// Off for new installs (T-266, Eric 2026-12-11).
		assertFalse(d.overlayBossesOnly());
		// T-231 (Eric, 2026-12-07): on for new installs.
		assertTrue(d.overlayAlwaysDps());
		assertEquals(60, d.overlayDpsIdleSeconds());
		assertTrue(d.panelLive());
		// T-231 (Eric, 2026-12-07): both on for new installs (T-053 had them off).
		assertTrue(d.panelLargerText());
		assertTrue(d.panelSmoothFont());
		assertFalse(d.debugLogging());
		// T-124: on, as RuneLite's DPS Counter shares when it's on (flagged for Eric).
		assertTrue(d.shareWithParty());
	}

	/**
	 * T-284: RuneLite's settings panel shows a description as one HTML tooltip, {@code "<html>" + name + ":<br>" +
	 * description + "</html>"} (ConfigPanel, runelite e3037668), so a long one runs across the screen. Each is at most
	 * three short lines, broken with {@code <br>}, and carries no other tag.
	 */
	@Test
	public void everyDescriptionIsThreeShortLines()
	{
		final List<String> descriptions = new ArrayList<>();
		items().forEach(i -> descriptions.add(i.description()));
		sections().values().forEach(s -> descriptions.add(s.description()));
		for (String d : descriptions)
		{
			final String[] lines = d.split("<br>");
			assertTrue(d, lines.length <= 3);
			for (String line : lines)
			{
				assertTrue(line, line.length() <= 66 && !line.isEmpty() && !line.contains("<") && !line.contains("&"));
			}
		}
	}

	@Test
	public void theRemovedKeysAreNoLongerRead() throws IOException
	{
		// Removed settings (T-022, T-040): nothing reads their keys. SettingsMigrations moved them until T-060 gave the
		// plugin its own settings group, where they were never saved. T-242: the slim edition's removed six.
		final List<String> removed = Arrays.asList("fightTimeoutTicks", "overlaySessionTotals", "raidScope",
			"overlayExpectedOnly", "showOverlay", "overlayLuck", "overlayParts", "overlayDetails", "panelCharts",
			"panelCelebrations",
			// T-253 (Eric, 2026-12-09): the panel shows the fight only; the room/raid switch went with it.
			"overlayCovers",
			// T-284 (Eric, 2026-12-19): "Keep last fight up (s)" is "DPS overlay idle after (s)" now.
			"overlayHoldSeconds");
		for (String key : removed)
		{
			assertFalse(key, keys().contains(key));
			for (Method m : PvmPerformanceConfig.class.getDeclaredMethods())
			{
				assertFalse(key, m.getName().equals(key));
			}
		}
		final List<String> offenders = new ArrayList<>();
		try (Stream<Path> files = Files.walk(Paths.get("src/main/java")))
		{
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList()))
			{
				if (file.getFileName().toString().equals("SettingsMigrations.java"))
				{
					continue;
				}
				final String source = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
				for (String key : removed)
				{
					if (source.contains("\"" + key + "\"") || source.contains("." + key + "()"))
					{
						offenders.add(file.getFileName() + ": " + key);
					}
				}
			}
		}
		assertEquals(new ArrayList<String>(), offenders);
	}
}
