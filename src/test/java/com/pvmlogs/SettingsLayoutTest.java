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
 * T-040: the settings panel as approved; T-242: the slim edition's
 * sections; T-321: the switches above them; T-325: the side panel has none. The kept keys kept, the removed
 * ones no longer read, and the defaults.
 */
public class SettingsLayoutTest
{
	/** The six settings in no section, in their order. */
	private static final List<String> LOOSE = Arrays.asList("overlayShowLoadout", "overlayParty", "overlayPartyAlways",
		"overlayPartyTitle", "overlayPartyRows", "shareWithParty");

	/** Every setting's key, in the panel's order: RuneLite sorts sections and loose settings together, by position. */
	static List<String> keys()
	{
		final Map<String, ConfigSection> sections = sections();
		return items().stream()
			.sorted(Comparator.comparingInt((ConfigItem i) -> i.section().isEmpty() ? i.position()
				: sections.get(i.section()).position()).thenComparingInt(ConfigItem::position))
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
	public void twoSectionsInOrderAndOnlyDataClosed()
	{
		final List<ConfigSection> sorted = new ArrayList<>(sections().values());
		sorted.sort(Comparator.comparingInt(ConfigSection::position));
		assertEquals(Arrays.asList("DPS overlay", "Data & debugging"),
			sorted.stream().map(ConfigSection::name).collect(Collectors.toList()));
		assertEquals(Arrays.asList(false, true),
			sorted.stream().map(ConfigSection::closedByDefault).collect(Collectors.toList()));
	}

	/** T-321 (Eric, 2026-12-28: "Put the important visibility options at the top"). */
	@Test
	public void sixSettingsSitAboveTheSectionsAndEveryOtherSettingInOne()
	{
		final Map<String, ConfigSection> sections = sections();
		final int first = sections.values().stream().mapToInt(ConfigSection::position).min().getAsInt();
		final List<String> loose = new ArrayList<>();
		for (ConfigItem item : items())
		{
			if (item.section().isEmpty())
			{
				loose.add(item.keyName());
				// RuneLite's own order for the two together is by position, so a section at 0 would come between them.
				assertTrue(item.keyName(), item.position() < first);
			}
			else
			{
				assertTrue(item.keyName(), sections.containsKey(item.section()));
			}
		}
		loose.sort(Comparator.comparingInt(LOOSE::indexOf));
		assertEquals(LOOSE, loose);
		assertEquals(LOOSE, keys().subList(0, 6));
	}

	@Test
	public void theSettingsInTheirOrder()
	{
		// Every kept setting keeps its key, so users keep their values (T-040 proposal, section 5).
		assertEquals(Arrays.asList(
			"overlayShowLoadout", "overlayParty", "overlayPartyAlways", "overlayPartyTitle", "overlayPartyRows", "shareWithParty",
			"overlayAlwaysDps", "overlayDpsIdleSeconds", "overlayBossesOnly", "overlayShowSpec",
			"debugLogging"), keys());
	}

	/** T-125, T-321: sharing is above the sections, so never inside a closed one. */
	@Test
	public void sharingIsAboveTheSections()
	{
		assertEquals("", items().stream().filter(i -> i.keyName().equals("shareWithParty")).findFirst().get().section());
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
		assertEquals("Show DPS meter", names.get("overlayParty"));
		assertEquals("Show boss title", names.get("overlayPartyTitle"));
		assertEquals("Most rows", names.get("overlayPartyRows"));
		// T-321: the section names the overlay.
		assertEquals("Always show", names.get("overlayAlwaysDps"));
		// T-284 (Eric, 2026-12-19): one timer for both modes, the key of the default mode's.
		assertEquals("Idle after (s)", names.get("overlayDpsIdleSeconds"));
		assertEquals("Bosses only", names.get("overlayBossesOnly"));
		assertEquals("Show spec", names.get("overlayShowSpec"));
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
		// T-348: the Spec section stays until it's unticked.
		assertTrue(d.overlayShowSpec());
		// T-354: and the meter's title.
		assertTrue(d.overlayPartyTitle());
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
			"overlayHoldSeconds",
			// T-325 (Eric, 2026-12-28): the side panel has one look, a new install's, and is always live.
			"panelLargerText", "panelSmoothFont", "panelLive");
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
