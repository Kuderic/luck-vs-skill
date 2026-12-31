package com.pvmlogs;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.runelite.client.config.ConfigItem;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * What a player gets on a fresh RuneLite profile (T-067): the plugin installed from the hub with nothing saved. RuneLite
 * then writes every setting's default into the profile before {@code startUp}, so the defaults are what they get.
 *
 * <p>{@link SettingsLayoutTest#theDefaults()} checks each default by name. This pins the whole set by key, so a setting
 * added later fails here until its default for new installs is decided and written down.
 */
public class FreshInstallTest
{
	/** The defaults decided for new installs, by key, as RuneLite saves them (enums by name). */
	private static Map<String, String> decided()
	{
		final Map<String, String> d = new TreeMap<>();
		// DPS overlay. T-242 removed the fight overlay's settings (showOverlay, overlayLuck, overlayParts, overlayDetails),
		// panelCharts and panelCelebrations: nothing in the slim edition reads them.
		// "Show DPS overlay" (the key is the old loadout overlay's, T-073).
		d.put("overlayShowLoadout", "true");
		// T-073: "Always show DPS overlay"; "DPS overlay idle after (s)" 60 (T-284: also the old "Keep last fight up").
		d.put("overlayAlwaysDps", "true"); // T-231 (Eric, 2026-12-07): on for new installs
		d.put("overlayDpsIdleSeconds", "60");
		// Bosses only: off for new installs (T-266, Eric 2026-12-11; on since T-040).
		d.put("overlayBossesOnly", "false");
		d.put("overlayShowSpec", "true"); // T-348
		d.put("overlayParty", "true"); // T-318
		d.put("overlayPartyAlways", "false"); // T-331: no table on the screen all day unasked
		d.put("overlayPartyTitle", "true"); // T-354
		d.put("overlayPartyRows", "0"); // T-356: everyone
		// T-124: on by default, as RuneLite's DPS Counter shares when enabled (Eric, T-197: stays on).
		d.put("shareWithParty", "true");
		// Data & debugging: no debug file is written until the player turns it on.
		d.put("debugLogging", "false");
		return d;
	}

	/** Every setting's default, by key, as a fresh profile gets it. */
	private static Map<String, String> defaults() throws Exception
	{
		final PvmPerformanceConfig fresh = new PvmPerformanceConfig()
		{
		};
		final Map<String, String> out = new TreeMap<>();
		for (Method m : PvmPerformanceConfig.class.getDeclaredMethods())
		{
			final ConfigItem item = m.getAnnotation(ConfigItem.class);
			if (item != null)
			{
				final Object value = m.invoke(fresh);
				out.put(item.keyName(), value instanceof Enum ? ((Enum<?>) value).name() : String.valueOf(value));
			}
		}
		return out;
	}

	@Test
	public void everySettingHasADefault()
	{
		final List<String> missing = new ArrayList<>();
		for (Method m : PvmPerformanceConfig.class.getDeclaredMethods())
		{
			if (m.getAnnotation(ConfigItem.class) != null && !m.isDefault())
			{
				missing.add(m.getName());
			}
		}
		assertEquals("settings without a default leave a fresh profile with nothing saved", new ArrayList<String>(),
			missing);
	}

	@Test
	public void aFreshProfileGetsTheDecidedDefaults() throws Exception
	{
		assertEquals(decided(), defaults());
	}

	/** Nothing saved, so nothing to move: the migrations leave a fresh profile exactly as RuneLite wrote it. */
	@Test
	public void aFreshProfileNeedsNoMigration() throws Exception
	{
		final Map<String, String> saved = new LinkedHashMap<>(defaults());
		final List<String> writes = new ArrayList<>();
		SettingsMigrations.run(new SettingsMigrations.Settings()
		{
			public String get(String key)
			{
				return saved.get(key);
			}

			public void set(String key, String value)
			{
				writes.add("set " + key);
			}

			public void unset(String key)
			{
				writes.add("unset " + key);
			}
		});
		assertTrue("a fresh profile was changed: " + writes, writes.isEmpty());
	}
}
