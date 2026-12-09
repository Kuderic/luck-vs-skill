package com.pvmlogs;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.Prayer;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** T-243: active-prayers.json against the if-chains CombatCalc had before it (each prayer checked in this order). */
public class ActivePrayersDataTest
{
	@Test
	public void tablesMatchTheOldChains()
	{
		pin("meleeAccuracy", "RP_INTENSIFY=1.5", "RP_DECIMATE=1.3", "RP_ANCIENT_STRENGTH=1.2", "RP_TRINITAS=1.15", "ZEAL=1.25", "PIETY=1.2", "CHIVALRY=1.15", "INCREDIBLE_REFLEXES=1.15", "IMPROVED_REFLEXES=1.1", "CLARITY_OF_THOUGHT=1.05");
		pin("meleeStrength", "RP_DECIMATE=1.27", "RP_ANCIENT_STRENGTH=1.2", "RP_TRINITAS=1.15", "ZEAL=1.28", "PIETY=1.23", "CHIVALRY=1.18", "ULTIMATE_STRENGTH=1.15", "SUPERHUMAN_STRENGTH=1.1", "BURST_OF_STRENGTH=1.05");
		pin("magicAccuracy", "RP_INTENSIFY=1.5", "RP_VAPORISE=1.3", "RP_ANCIENT_WILL=1.2", "RP_TRINITAS=1.15", "AUGURY=1.25", "MYSTIC_VIGOUR=1.18", "MYSTIC_MIGHT=1.15", "MYSTIC_LORE=1.1", "MYSTIC_WILL=1.05");
		pin("magicDamagePercent", "AUGURY=4", "RP_VAPORISE=4", "RP_ANCIENT_WILL=3", "RP_TRINITAS=2", "MYSTIC_VIGOUR=3", "MYSTIC_MIGHT=2", "MYSTIC_LORE=1");
		pin("rangedAccuracy", "RP_INTENSIFY=1.5", "RP_ANNIHILATE=1.3", "RP_ANCIENT_SIGHT=1.2", "RP_TRINITAS=1.15", "RIGOUR=1.2", "DEADEYE=1.18", "EAGLE_EYE=1.15", "HAWK_EYE=1.1", "SHARP_EYE=1.05");
		pin("rangedStrength", "RP_ANNIHILATE=1.27", "RP_ANCIENT_SIGHT=1.2", "RP_TRINITAS=1.15", "RIGOUR=1.23", "DEADEYE=1.18", "EAGLE_EYE=1.15", "HAWK_EYE=1.1", "SHARP_EYE=1.05");
	}

	/** T-256: the prayers the expected vs line names, in the order of the arrays CombatCalc had before. */
	@Test
	public void offensiveListsMatchTheOldArrays()
	{
		names("meleeOffensive", "RP_INTENSIFY", "RP_DECIMATE", "RP_ANCIENT_STRENGTH", "RP_TRINITAS", "ZEAL", "PIETY", "CHIVALRY", "INCREDIBLE_REFLEXES", "IMPROVED_REFLEXES", "CLARITY_OF_THOUGHT", "ULTIMATE_STRENGTH", "SUPERHUMAN_STRENGTH", "BURST_OF_STRENGTH");
		names("rangedOffensive", "RP_INTENSIFY", "RP_ANNIHILATE", "RP_ANCIENT_SIGHT", "RP_TRINITAS", "RIGOUR", "DEADEYE", "EAGLE_EYE", "HAWK_EYE", "SHARP_EYE");
		names("magicOffensive", "RP_INTENSIFY", "RP_VAPORISE", "RP_ANCIENT_WILL", "RP_TRINITAS", "AUGURY", "MYSTIC_VIGOUR", "MYSTIC_MIGHT", "MYSTIC_LORE", "MYSTIC_WILL");
	}

	private static void names(String table, String... old)
	{
		final List<String> rows = new ArrayList<>();
		for (JsonElement row : GameData.array("active-prayers.json", table))
		{
			rows.add(Prayer.valueOf(row.getAsString()).name());
		}
		assertEquals(table, Arrays.asList(old), rows);
	}

	private static void pin(String table, String... old)
	{
		final List<String> rows = new ArrayList<>();
		for (JsonElement row : GameData.array("active-prayers.json", table))
		{
			final String prayer = row.getAsJsonArray().get(0).getAsString();
			Prayer.valueOf(prayer);
			rows.add(prayer + "=" + new java.text.DecimalFormat("0.###").format(row.getAsJsonArray().get(1).getAsDouble()));
		}
		assertEquals(table, Arrays.asList(old), rows);
	}
}
