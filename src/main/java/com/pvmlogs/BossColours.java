package com.pvmlogs;

import com.google.gson.JsonElement;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The colour a boss's name is drawn in at the head of the fight overlay
 * (Eric, 2026-10-28: "color the boss name so that it stands out ... a boss
 * themed color that's easy to see"). Each is themed on the boss (Vardorvis's
 * blood, Zulrah's venom, Duke Sucellus's frost) and light enough to read on
 * RuneLite's overlay background. None is a colour the overlay gives meaning to:
 * Better's blue, Cost's orange, the warning's yellow, Dead's red. A raid's
 * rooms take the raid's colour. A boss with no colour of its own takes
 * {@link #ACCENT}; anything that isn't a boss stays white.
 * <p>
 * Names are matched as the hiscores and the plugin's rooms spell them, without
 * case or apostrophes. Eric picked the first twenty from a mockup on
 * 2026-10-28; the rest follow them.
 */
final class BossColours
{
	/** A boss with no themed colour: a soft parchment gold, apart from the warning's yellow. */
	static final int ACCENT = 0xE6D6A8;

	private static final Map<String, Integer> COLOURS = build();

	private BossColours()
	{
	}

	/**
	 * The colour for a boss's or a raid's name, {@link #ACCENT} for a boss with
	 * none of its own, or -1 for anything else (drawn white, as before).
	 */
	static int of(String name)
	{
		final Integer themed = COLOURS.get(key(name));
		if (themed != null)
		{
			return themed;
		}
		return PvmPerformancePlugin.isBossName(name) ? ACCENT : -1;
	}

	/** A raid's colour, for its rooms; -1 outside a raid. */
	static int of(RaidType raid)
	{
		return raid == null ? -1 : of(raid.getDisplayName());
	}

	private static String key(String name)
	{
		return name == null ? "" : name.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "").trim();
	}

	private static Map<String, Integer> build()
	{
		// T-236: the table is data/boss-colours.json.
		final Map<String, Integer> m = new HashMap<>();
		for (JsonElement e : GameData.array("boss-colours.json", "colours"))
		{
			final int rgb = Integer.parseInt(GameData.str(e.getAsJsonObject(), "rgb"), 16);
			GameData.array(e.getAsJsonObject(), "names").forEach(n -> m.put(key(n.getAsString()), rgb));
		}
		return Collections.unmodifiableMap(m);
	}

}
