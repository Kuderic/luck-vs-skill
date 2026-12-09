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

	/** How long a finished fight stays on the DPS overlay at most (T-040): 600 s. */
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
		description = "A box with your attack's expected DPS, max hit, accuracy and spec against the monster it "
			+ "names, before, during and after the fight. Drag it anywhere",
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
		description = "Keep the DPS overlay up outside fights too, against the last monster you fought, whatever "
			+ "Bosses only and Keep last fight up say",
		position = 2,
		section = OVERLAYS_SECTION
	)
	default boolean overlayAlwaysDps()
	{
		return true;
	}

	// T-073 (Eric, 2026-10-28 22:58): with "Always show" on, the figures that need a monster go once you stop attacking.
	@Range(min = 0, max = MAX_HOLD_SECONDS)
	@ConfigItem(
		keyName = "overlayDpsIdleSeconds",
		name = "DPS overlay simplifies after (s)",
		description = "With Always show DPS overlay on: this long after your last attack, the DPS overlay shows only "
			+ "your attack, max hit and spec, as nothing is being fought. Your next attack brings the rest back. 0 never "
			+ "simplifies",
		position = 3,
		section = OVERLAYS_SECTION
	)
	default int overlayDpsIdleSeconds()
	{
		return 60;
	}

	// On for new installs (Eric, 2026-10-27, T-040). Everyone who has run the plugin already has false saved, as RuneLite
	// writes the defaults on load, so they keep it.
	@ConfigItem(
		keyName = "overlayBossesOnly",
		name = "Bosses only",
		description = "Show the DPS overlay only while fighting a boss, or anything in a boss's room",
		position = 4,
		section = OVERLAYS_SECTION
	)
	default boolean overlayBossesOnly()
	{
		return true;
	}

	// The second job of the old "Fight timeout (ticks)" (T-040). Its first, ending a quiet fight, is the plugin's
	// FIGHT_TIMEOUT_TICKS now.
	@Range(min = 0, max = MAX_HOLD_SECONDS)
	@ConfigItem(
		keyName = "overlayHoldSeconds",
		name = "Keep last fight up (s)",
		description = "How long a finished fight stays on the DPS overlay. 0 keeps it up until your next fight",
		position = 5,
		section = OVERLAYS_SECTION
	)
	default int overlayHoldSeconds()
	{
		return 60;
	}

	// ---- Side panel (side-panel-design.md §7, T-033) ----

	// Folded sections are remembered under hidden "panelFold.<id>" keys in this group, which the settings panel doesn't
	// list.
	@ConfigSection(
		name = "Side panel",
		description = "The side panel's Fight tab",
		position = 1
	)
	String SIDE_PANEL_SECTION = "sidePanel";

	@ConfigItem(
		keyName = "panelLive",
		name = "Update during fights",
		description = "Update the side panel every tick while you fight. Off: the Fight tab fills in when the fight "
			+ "ends, for slower PCs",
		position = 1,
		section = SIDE_PANEL_SECTION
	)
	default boolean panelLive()
	{
		return true;
	}

	// Arodab's "Overlay: whole trip" and "Inside a raid, show" as one choice (T-040). Since T-242 only the side panel
	// reads it: which the Fight tab opens on in a raid. The key stays.
	@ConfigItem(
		keyName = "overlayCovers",
		name = "In a raid, show",
		description = "This room: the room you're in. Whole raid: the raid so far. The Fight tab's switch changes it for "
			+ "the raid on show",
		position = 2,
		section = SIDE_PANEL_SECTION
	)
	default OverlayCovers overlayCovers()
	{
		return OverlayCovers.FIGHT;
	}

	// T-053 (side panel chat): the side panel's text. Read when the panel opens.
	@ConfigItem(
		keyName = "panelLargerText",
		name = "Larger text",
		description = "Bigger text in the side panel. Sharp at 100% and 200% scaling.",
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
		description = "Draws the side panel in your system's font, so it stays sharp at 125% or 150% scaling.",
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
		description = "While you're in a RuneLite party, send your own damage, expected damage, luck and attacks "
			+ "to the party, so members with this plugin can compare. Only through RuneLite's party, never anywhere else, "
			+ "and never your name, armour, location or history. Off: nothing is sent; others' numbers are still shown",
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
		description = "Stream everything the tracker sees - fights, attacks, hitsplats, every tick and why it counted - "
			+ "to a file in the plugin's folder, for as long as it is on. You usually do not need this: the side panel's "
			+ "Save debug log button writes out the last few thousand lines whenever you ask, with no warning needed. "
			+ "Use this one for a session spent chasing something, or when the client is crashing",
		position = 1,
		section = DATA_SECTION
	)
	default boolean debugLogging()
	{
		return false;
	}
}
