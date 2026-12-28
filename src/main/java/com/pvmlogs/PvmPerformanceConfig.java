package com.pvmlogs;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

/**
 * The settings, by module (T-040): the DPS overlay, the side panel, and a
 * closed Data &amp; debugging section (T-242: the slim edition's).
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

	// ---- The DPS overlay ----

	// The section's key stays "overlays" (T-242).
	@ConfigSection(
		name = "DPS overlay",
		description = "The box over the game with your attack's DPS, max hit and accuracy",
		position = 0
	)
	String OVERLAYS_SECTION = "overlays";

	// T-073: the loadout overlay became the DPS overlay. The key stays, so a saved choice carries over.
	@ConfigItem(
		keyName = "overlayShowLoadout",
		name = "Show DPS overlay",
		description = "A box with your attack's DPS, max hit, accuracy and spec<br>against the monster it names. "
			+ "Drag it anywhere.",
		position = 1,
		section = OVERLAYS_SECTION
	)
	default boolean overlayShowLoadout()
	{
		return true;
	}

	// T-073 (Eric, 2026-10-28).
	@ConfigItem(
		keyName = "overlayAlwaysDps",
		name = "Always show DPS overlay",
		description = "Keep the DPS overlay up outside fights too,<br>against the last monster you fought.",
		position = 2,
		section = OVERLAYS_SECTION
	)
	default boolean overlayAlwaysDps()
	{
		return true;
	}

	// T-073 (Eric, 2026-10-28 22:58): with "Always show" on, the figures that need a monster go once you stop attacking.
	// T-284 (Eric, 2026-12-19): also "Keep last fight up (s)"'s job with "Always show" off, the box hiding this long after
	// the fight ends. One setting; the key stays, so most saved values carry over.
	@Range(min = 0, max = MAX_HOLD_SECONDS)
	@ConfigItem(
		keyName = "overlayDpsIdleSeconds",
		name = "DPS overlay idle after (s)",
		description = "This long after a fight the overlay drops the monster: it shows<br>only your attack, max hit "
			+ "and spec, or hides if Always show<br>DPS overlay is off. 0: never.",
		position = 3,
		section = OVERLAYS_SECTION
	)
	default int overlayDpsIdleSeconds()
	{
		return 60;
	}

	// Off for new installs (T-266, Eric 2026-12-11: the DPS box against any monster is worth having; it was on since
	// T-040). Nothing is released yet, so no one's saved choice changes.
	@ConfigItem(
		keyName = "overlayBossesOnly",
		name = "Bosses only",
		description = "Show the DPS overlay only while fighting a boss,<br>or anything in a boss's room.",
		position = 4,
		section = OVERLAYS_SECTION
	)
	default boolean overlayBossesOnly()
	{
		return false;
	}

	// T-318.
	@ConfigItem(
		keyName = "overlayParty",
		name = "Show party DPS",
		description = "Each sharing party member's DPS and expected DPS,<br>during a fight and just after.",
		position = 5,
		section = OVERLAYS_SECTION
	)
	default boolean overlayParty()
	{
		return true;
	}

	// ---- Side panel (side-panel-design.md §7, T-033) ----

	// Folded sections are remembered under hidden "panelFold.<id>" keys in this group, which the settings panel doesn't
	// list.
	@ConfigSection(
		name = "Side panel",
		description = "The kill card, the party and your damage",
		position = 1
	)
	String SIDE_PANEL_SECTION = "sidePanel";

	@ConfigItem(
		keyName = "panelLive",
		name = "Update during fights",
		description = "Update the side panel every tick while you fight.<br>Off: it fills in when the fight ends, "
			+ "for slower PCs.",
		position = 1,
		section = SIDE_PANEL_SECTION
	)
	default boolean panelLive()
	{
		return true;
	}

	// T-053 (side panel chat): the side panel's text. Read when the panel opens.
	@ConfigItem(
		keyName = "panelLargerText",
		name = "Larger text",
		description = "Bigger text in the side panel.<br>Sharp at 100% and 200% scaling.",
		position = 3,
		section = SIDE_PANEL_SECTION
	)
	default boolean panelLargerText()
	{
		return true;
	}

	@ConfigItem(
		keyName = "panelSmoothFont",
		name = "Smooth font",
		description = "Draws the side panel in your system's font,<br>so it stays sharp at 125% or 150% scaling.",
		position = 4,
		section = SIDE_PANEL_SECTION
	)
	default boolean panelSmoothFont()
	{
		return true;
	}

	/**
	 * T-124: send the player's own figures to their RuneLite party, for the
	 * party on the side panel's Fight tab (T-176). On by default, as RuneLite's DPS Counter shares
	 * when it's on. Off, nothing is sent; others' figures are still shown.
	 * T-125 (Orchestrator, 2026-10-31): in the Side panel section, beside the
	 * tab it feeds, rather than in Data &amp; debugging, which is closed by
	 * default. The key stays.
	 */
	@ConfigItem(
		keyName = "shareWithParty",
		name = "Share with my RuneLite party",
		description = "In a RuneLite party, send your damage, expected damage, luck<br>and weapons to members with "
			+ "this plugin. Never your name,<br>armour or location. Off: nothing is sent.",
		position = 5,
		section = SIDE_PANEL_SECTION
	)
	default boolean shareWithParty()
	{
		return true;
	}

	// ---- Data & debugging ----

	@ConfigSection(
		name = "Data & debugging",
		description = "Files for chasing a problem",
		position = 2,
		closedByDefault = true
	)
	String DATA_SECTION = "data";

	@ConfigItem(
		keyName = "debugLogging",
		name = "Debug logging",
		description = "Write everything the plugin sees to a file in its folder<br>while this is on, for chasing a "
			+ "bug. For most reports the<br>side panel's Save debug log button is enough.",
		position = 1,
		section = DATA_SECTION
	)
	default boolean debugLogging()
	{
		return false;
	}
}
