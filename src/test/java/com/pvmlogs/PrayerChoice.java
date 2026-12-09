package com.pvmlogs;

import com.google.gson.JsonArray;

// The offensive prayers and what each multiplies: the table the ideal prayer was picked from (PrayerIdeal, T-015). T-244:
// in the tests only, for CombatCalcOld.
public enum PrayerChoice
{
	NONE,

	// Melee
	BURST_OF_STRENGTH,
	CLARITY_OF_THOUGHT,
	SUPERHUMAN_STRENGTH,
	IMPROVED_REFLEXES,
	ULTIMATE_STRENGTH,
	INCREDIBLE_REFLEXES,
	CHIVALRY,
	PIETY,
	// Released 2026-10-20 (The Fractured Archive's Horn of Bran); replaces Piety once unlocked.
	ZEAL,

	// Ranged
	SHARP_EYE,
	HAWK_EYE,
	EAGLE_EYE,
	DEADEYE,
	RIGOUR,

	// Magic
	MYSTIC_WILL,
	MYSTIC_LORE,
	MYSTIC_MIGHT,
	MYSTIC_VIGOUR,
	// Augury gained a 4% magic damage boost in May 2024. Without it the prayer changes only accuracy, and against a target
	// already near 100% it looked like Augury did nothing at all.
	AUGURY,

	// Ruinous Powers
	ANCIENT_STRENGTH,
	ANCIENT_SIGHT,
	ANCIENT_WILL,
	TRINITAS,
	DECIMATE,
	ANNIHILATE,
	VAPORISE,
	INTENSIFY;

	private final String displayName;
	private final double attackMultiplier;
	private final double strengthMultiplier;
	// Magic damage, as a percentage added to the worn total rather than a multiplier. Only a few prayers give any; for the
	// rest this is zero.
	private final double magicDamagePercent;

	PrayerChoice()
	{
		// T-236: the row is data/prayers.json's, by this constant's name.
		final JsonArray row = GameData.array("prayers.json", name());
		final boolean ok = row.size() == 4;
		this.displayName = ok ? row.get(0).getAsString() : name();
		this.attackMultiplier = ok ? row.get(1).getAsDouble() : 1.0;
		this.strengthMultiplier = ok ? row.get(2).getAsDouble() : 1.0;
		this.magicDamagePercent = ok ? row.get(3).getAsDouble() : 0.0;
	}

	// T-244: moved into the tests for CombatCalcOld, where Lombok isn't run, so the getters are written out.
	String getDisplayName()
	{
		return displayName;
	}

	double getAttackMultiplier()
	{
		return attackMultiplier;
	}

	double getStrengthMultiplier()
	{
		return strengthMultiplier;
	}

	double getMagicDamagePercent()
	{
		return magicDamagePercent;
	}

	@Override
	public String toString()
	{
		return displayName;
	}
}
