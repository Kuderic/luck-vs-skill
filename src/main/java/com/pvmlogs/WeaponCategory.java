package com.pvmlogs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;

// The combat options each weapon category offers, keyed by VarbitID.COMBAT_WEAPON_CATEGORY. With the COM_MODE varplayer
// this identifies exactly which option is selected rather than guessing from the bonuses. Ported from the LlemonDuck
// dps-calculator (BSD-2), (c) Paul Norton, with entries corrected against RuneLite's own attack styles plugin (BSD-2).
enum WeaponCategory
{
	UNARMED,
	AXE,
	BLUNT,
	BOW,
	CLAW,
	CROSSBOW,
	SALAMANDER,
	CHINCHOMPAS,
	SLASH_SWORD,
	TWO_HANDED_SWORD,
	PICKAXE,
	POLEARM,
	POLESTAFF,
	SCYTHE,
	SPEAR,
	SPIKED,
	STAB_SWORD,
	STAFF,
	THROWN,
	WHIP,
	BLADED_STAFF,
	POWERED_STAFF,
	BANNER,
	BLUDGEON,
	BULWARK,
	PARTISAN;

	private static final Map<Integer, WeaponCategory> BY_VARBIT = new HashMap<>();
	private static final Map<String, WeaponCategory> BY_NAME = new HashMap<>();

	static
	{
		for (WeaponCategory category : values())
		{
			BY_VARBIT.put(category.varbitValue, category);
			BY_NAME.put(category.gameName.toLowerCase(), category);
		}
	}

	@Getter
	private final int varbitValue;

	/** What the combat tab calls this category. */
	@Getter
	private final String gameName;

	@Getter
	private final List<AttackStyle> attackStyles;

	private final AttackStyle[] styleByVarp = new AttackStyle[6];

	WeaponCategory()
	{
		// T-236: the row is data/weapon-categories.json's, by this constant's name.
		final JsonObject row = GameData.object(GameData.file("weapon-categories.json"), name());
		this.varbitValue = GameData.num(row, "varbit", -1);
		this.gameName = GameData.str(row, "name");
		List<AttackStyle> styles = new ArrayList<>();
		for (JsonElement e : GameData.array(row, "styles"))
		{
			JsonArray a = e.getAsJsonArray();
			AttackStyle style = new AttackStyle(a.get(0).getAsInt(), a.get(1).getAsString(),
				AttackType.valueOf(a.get(2).getAsString()), CombatStyle.valueOf(a.get(3).getAsString()));
			styles.add(style);
			styleByVarp[style.getVarpValue()] = style;
		}
		this.attackStyles = Collections.unmodifiableList(styles);
	}

	/** The category for a COMBAT_WEAPON_CATEGORY varbit value, or null if unmapped. */
	static WeaponCategory forVarbit(int varbitValue)
	{
		return BY_VARBIT.get(varbitValue);
	}

	/**
	 * The category the combat tab names, or null. The preferred way in: the name
	 * comes from the game and cannot drift, whereas the varbit ids have already
	 * been renumbered once under this table - powered staff moved from 23 to 24,
	 * which made every trident resolve as a banner.
	 */
	static WeaponCategory forName(String gameName)
	{
		if (gameName == null)
		{
			return null;
		}
		// The tab shows it as "Category: Whip".
		final int colon = gameName.indexOf(':');
		String trimmed = (colon < 0 ? gameName : gameName.substring(colon + 1)).trim();
		return BY_NAME.get(trimmed.toLowerCase());
	}

	/** The option selected by a COM_MODE varplayer value, or null if it isn't one of ours. */
	AttackStyle styleFor(int varpValue)
	{
		if (varpValue < 0 || varpValue >= styleByVarp.length)
		{
			return null;
		}
		return styleByVarp[varpValue];
	}

	/** T-256: a ranged weapon's category by a word in its name (weapon-categories.json), or null. */
	static WeaponCategory byWeaponName(String weaponName)
	{
		String lower = weaponName == null ? null : weaponName.toLowerCase(Locale.ROOT);
		for (JsonElement e : GameData.array("weapon-categories.json", "byWeaponName"))
		{
			for (JsonElement word : e.getAsJsonArray().get(1).getAsJsonArray())
			{
				if (lower != null && lower.contains(word.getAsString()))
				{
					return valueOf(e.getAsJsonArray().get(0).getAsString());
				}
			}
		}
		return null;
	}
}
