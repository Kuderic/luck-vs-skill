package com.pvmlogs;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

/**
 * The settings (T-321): what shows and what's shared first, in no section; then the DPS overlay's, and a
 * closed Data &amp; debugging section. RuneLite sorts sections and loose settings together, by position.
 * <p>
 * Keys are users' saved values: a kept setting keeps its key whatever it is
 * now called. A setting whose meaning changed gets a new key, and
 * {@link SettingsMigrations} carries the old value over once. RuneLite writes
 * every setting's default into the saved config when the plugin loads, so a
 * changed default reaches new installs only.
 */
@ConfigGroup(PvmPerformanceConfig.GROUP)
public interface PvmPerformanceConfig extends Config
{
	/**
	 * The name a player sees: the plugin list, the side panel's tooltip, dialog titles, chat messages. Luck vs Skill
	 * since T-060, its own Plugin Hub entry. It began as a fork of Arodab's PvM Performance Tracker.
	 */
	String DISPLAY_NAME = "Luck vs Skill";
	/**
	 * Settings group (T-060). Not Arodab's {@code pvmperformance}: that would share settings with his plugin for
	 * anyone who has both. Users' saved settings live under it, so it never changes after release.
	 */
	String GROUP = "luckvsskill";
	/**
	 * The Plugin Hub entry's internal name (T-060). RuneLite names the plugin's data folder after it
	 * ({@code ~/.runelite/plugin-data/<this>/}), so it never changes after release either. There is no
	 * {@code legacyDataDirectory}: Arodab's folder stays his plugin's.
	 */
	String INTERNAL_NAME = "luck-vs-skill";

	/** The DPS overlay's idle timer at most (T-040, T-284): 600 s. */
	int MAX_HOLD_SECONDS = 600;

	// The key is the old loadout overlay's (T-073), so a saved choice carries over.
	@ConfigItem(
		keyName = "overlayShowLoadout",
		name = "Show DPS overlay",
		description = "A box with your attack's DPS, max hit, accuracy and spec<br>against the monster it names. "
			+ "Drag it anywhere.",
		position = 0
	)
	default boolean overlayShowLoadout()
	{
		return true;
	}

	// T-318; T-326: alone too, renamed from "Show party overlay". The key stays.
	@ConfigItem(
		keyName = "overlayParty",
		name = "Show DPS meter",
		description = "A table of your damage, DPS and expected DPS at a boss, with its<br>health, during a fight and just "
			+ "after. In a RuneLite party, a<br>row for each member in it.",
		position = 1
	)
	default boolean overlayParty()
	{
		return true;
	}

	// T-331 (Eric, 2026-12-28): off, so nobody has a table on the screen all day unasked.
	@ConfigItem(
		keyName = "overlayPartyAlways",
		name = "Keep DPS meter up",
		description = "Between fights the meter stays with the last fight's table,<br>so you can also drag it into place.",
		position = 2
	)
	default boolean overlayPartyAlways()
	{
		return false;
	}

	// T-354 (Eric, 2026-12-30: "can we have an option to hide the boss tilte").
	@ConfigItem(
		keyName = "overlayPartyTitle",
		name = "Show boss title",
		description = "The boss's name, hitpoints and clock above the DPS meter's rows.",
		position = 3
	)
	default boolean overlayPartyTitle()
	{
		return true;
	}

	// T-356 (Eric, 2026-12-31).
	@ConfigItem(
		keyName = "overlayPartyRows",
		name = "Most rows",
		description = "The most rows the DPS meter shows: the top by DPS, your own<br>always among them. 0 shows everyone.",
		position = 4
	)
	default int overlayPartyRows()
	{
		return 0;
	}

	/**
	 * T-124: send the player's own figures to their RuneLite party. On by default, as RuneLite's DPS Counter shares when
	 * it's on. Off, nothing is sent; others' figures are still shown.
	 */
	@ConfigItem(
		keyName = "shareWithParty",
		name = "Share with my RuneLite party",
		description = "In a RuneLite party, send your damage, expected damage, luck<br>and weapons to members with "
			+ "this plugin. Never your name,<br>armour or location. Off: nothing is sent.",
		position = 5
	)
	default boolean shareWithParty()
	{
		return true;
	}

	// The section's key stays "overlays" (T-242).
	@ConfigSection(
		name = "DPS overlay",
		description = "The box over the game with your attack's DPS",
		position = 6
	)
	String OVERLAYS_SECTION = "overlays";

	// T-073 (Eric, 2026-10-28).
	@ConfigItem(
		keyName = "overlayAlwaysDps",
		name = "Always show",
		description = "Keep it up outside fights too, against the last monster<br>you fought.",
		position = 0,
		section = OVERLAYS_SECTION
	)
	default boolean overlayAlwaysDps()
	{
		return true;
	}

	// T-073 (Eric, 2026-10-28 22:58): with "Always show" on, the figures that need a monster go once you stop attacking.
	// T-284 (Eric, 2026-12-19): off, the box hides this long after the fight ends. One setting; the key stays.
	@Range(min = 0, max = MAX_HOLD_SECONDS)
	@ConfigItem(
		keyName = "overlayDpsIdleSeconds",
		name = "Idle after (s)",
		description = "This long after a fight it shows only your attack, max hit<br>and spec, or hides if Always "
			+ "show is off. 0: never.",
		position = 1,
		section = OVERLAYS_SECTION
	)
	default int overlayDpsIdleSeconds()
	{
		return 60;
	}

	// Off for new installs (T-266, Eric 2026-12-11: the DPS box against any monster is worth having).
	@ConfigItem(
		keyName = "overlayBossesOnly",
		name = "Bosses only",
		description = "Show it only while fighting a boss, or anything in a boss's<br>room. Always show keeps it up "
			+ "either way.",
		position = 2,
		section = OVERLAYS_SECTION
	)
	default boolean overlayBossesOnly()
	{
		return false;
	}

	// T-348 (Eric, 2026-12-30: "Let's have a setting to hide spec in the dps box").
	@ConfigItem(
		keyName = "overlayShowSpec",
		name = "Show spec",
		description = "The rows for your weapon's special attack.",
		position = 3,
		section = OVERLAYS_SECTION
	)
	default boolean overlayShowSpec()
	{
		return true;
	}

	@ConfigSection(
		name = "Data & debugging",
		description = "Files for chasing a problem",
		position = 7,
		closedByDefault = true
	)
	String DATA_SECTION = "data";

	@ConfigItem(
		keyName = "debugLogging",
		name = "Debug logging",
		description = "Write everything the plugin sees to a file in its folder,<br>for chasing a bug. The side "
			+ "panel's Save log is usually enough.",
		position = 0,
		section = DATA_SECTION
	)
	default boolean debugLogging()
	{
		return false;
	}
}
