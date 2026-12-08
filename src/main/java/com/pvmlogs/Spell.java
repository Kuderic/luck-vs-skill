package com.pvmlogs;

import com.google.gson.JsonArray;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;

// Combat spells and their base max hits, keyed by the value of VarbitID.AUTOCAST_SPELL while the spell is set to
// autocast. Ported from the LlemonDuck dps-calculator (BSD-2), (c) Paul Norton.
@Getter
enum Spell
{
	// ancient spells
	ICE_BARRAGE,
	BLOOD_BARRAGE,
	SHADOW_BARRAGE,
	SMOKE_BARRAGE,
	ICE_BLITZ,
	BLOOD_BLITZ,
	SHADOW_BLITZ,
	SMOKE_BLITZ,
	ICE_BURST,
	BLOOD_BURST,
	SHADOW_BURST,
	SMOKE_BURST,
	ICE_RUSH,
	BLOOD_RUSH,
	SHADOW_RUSH,
	SMOKE_RUSH,

	// standard spells
	FIRE_SURGE,
	EARTH_SURGE,
	WATER_SURGE,
	WIND_SURGE,
	FIRE_WAVE,
	EARTH_WAVE,
	WATER_WAVE,
	WIND_WAVE,
	FIRE_BLAST,
	EARTH_BLAST,
	WATER_BLAST,
	WIND_BLAST,
	FIRE_BOLT,
	EARTH_BOLT,
	WATER_BOLT,
	WIND_BOLT,
	FIRE_STRIKE,
	EARTH_STRIKE,
	WATER_STRIKE,
	WIND_STRIKE,

	// standard, but need a specific staff to autocast
	FLAMES_OF_ZAMORAK,
	CLAWS_OF_GUTHIX,
	SARADOMIN_STRIKE,
	CRUMBLE_UNDEAD,
	IBAN_BLAST,
	MAGIC_DART,

	// arceuus
	INFERIOR_DEMONBANE,
	SUPERIOR_DEMONBANE,
	DARK_DEMONBANE,
	GHOSTLY_GRASP,
	SKELETAL_GRASP,
	UNDEAD_GRASP;

	// Elemental spells rose to the strongest of their tier the caster has unlocked, in the May 2024 rework: a wind strike
	// at magic 13 hits for 8, not
	// 2. The ladders are the four unlock levels against the max hit they carry.
	private static final int[] STRIKE_LEVELS = {1, 5, 9, 13};
	private static final int[] STRIKE_HITS = {2, 4, 6, 8};
	private static final int[] BOLT_LEVELS = {17, 23, 29, 35};
	private static final int[] BOLT_HITS = {9, 10, 11, 12};
	private static final int[] BLAST_LEVELS = {41, 47, 53, 59};
	private static final int[] BLAST_HITS = {13, 14, 15, 16};
	private static final int[] WAVE_LEVELS = {62, 65, 70, 75};
	private static final int[] WAVE_HITS = {17, 18, 19, 20};
	private static final int[] SURGE_LEVELS = {81, 85, 90, 95};
	private static final int[] SURGE_HITS = {21, 22, 23, 24};

	/**
	 * Whether this is an elemental spell of the given element, which is what
	 * elemental weakness turns on. Only the standard spellbook's ladders count -
	 * strike, bolt, blast, wave, surge - and the name carries both halves, so no
	 * second table is needed. The ancient spells share none of these endings,
	 * which is what keeps a barrage out of it.
	 */
	boolean isElement(String element)
	{
		if (element == null)
		{
			return false;
		}
		final String name = displayName.toLowerCase(Locale.ROOT);
		return name.startsWith(element.toLowerCase(Locale.ROOT) + " ")
			&& (name.endsWith(" strike") || name.endsWith(" bolt") || name.endsWith(" blast")
			|| name.endsWith(" wave") || name.endsWith(" surge"));
	}

	/**
	 * The max hit at this magic level. The elemental spells move with the level,
	 * and so does Magic Dart: {@code floor(Magic / 10) + 10} (wiki, Magic Dart),
	 * where this used to read a flat 10.
	 */
	int maxHitAt(int magicLevel)
	{
		if (this == MAGIC_DART)
		{
			return magicLevel / 10 + 10;
		}
		final int[] levels;
		final int[] hits;
		final String name = displayName;
		if (name.endsWith("Strike") && isElemental(name))
		{
			levels = STRIKE_LEVELS;
			hits = STRIKE_HITS;
		}
		else if (name.endsWith("Bolt") && isElemental(name))
		{
			levels = BOLT_LEVELS;
			hits = BOLT_HITS;
		}
		else if (name.endsWith("Blast") && isElemental(name))
		{
			levels = BLAST_LEVELS;
			hits = BLAST_HITS;
		}
		else if (name.endsWith("Wave") && isElemental(name))
		{
			levels = WAVE_LEVELS;
			hits = WAVE_HITS;
		}
		else if (name.endsWith("Surge") && isElemental(name))
		{
			levels = SURGE_LEVELS;
			hits = SURGE_HITS;
		}
		else
		{
			return baseMaxHit;
		}
		int best = baseMaxHit;
		for (int i = 0; i < levels.length; i++)
		{
			if (magicLevel >= levels[i])
			{
				best = Math.max(best, hits[i]);
			}
		}
		return best;
	}

	/**
	 * The element of a standard spellbook elemental spell - "air", "water",
	 * "earth" or "fire" - or null for everything else. The tomes, sunfire runes
	 * and elemental weakness all turn on this, and on nothing wider: Iban Blast,
	 * Flames of Zamorak and the demonbane spells cost fire runes and are not fire
	 * spells (wiki, Tome of Fire).
	 */
	String element()
	{
		if (spellbook != Spellbook.STANDARD || !isElemental(displayName))
		{
			return null;
		}
		final String first = displayName.substring(0, displayName.indexOf(' ')).toLowerCase(Locale.ROOT);
		return "wind".equals(first) ? "air" : first;
	}

	/** A standard elemental bolt spell, which the chaos gauntlets add 3 to (wiki, Chaos gauntlets). */
	boolean isBolt()
	{
		return element() != null && displayName.endsWith(" Bolt");
	}

	/**
	 * Whether the twinflame staff fires this spell twice: the elemental bolts,
	 * blasts and waves, "excluding Strike and Surge" (wiki, Twinflame staff).
	 */
	boolean twinflameFiresTwice()
	{
		return element() != null
			&& (displayName.endsWith(" Bolt") || displayName.endsWith(" Blast") || displayName.endsWith(" Wave"));
	}

	/**
	 * Magic Dart from a slayer's staff (e) at the player's slayer task:
	 * {@code floor(Magic / 6) + 13} (wiki, Slayer's staff (e)). Off task the
	 * ordinary formula applies.
	 */
	static int enchantedSlayerStaffDart(int magicLevel)
	{
		return magicLevel / 6 + 13;
	}

	/** Inferior, Superior or Dark Demonbane. */
	boolean isDemonbane()
	{
		return this == INFERIOR_DEMONBANE || this == SUPERIOR_DEMONBANE || this == DARK_DEMONBANE;
	}

	/** The three Mage Arena god spells, which Charge empowers with the matching cape. */
	boolean isGodSpell()
	{
		return this == SARADOMIN_STRIKE || this == CLAWS_OF_GUTHIX || this == FLAMES_OF_ZAMORAK;
	}

	// Wind, Water, Earth and Fire only. Saradomin Strike and the god spells share the suffixes but not the mechanic.
	private static boolean isElemental(String name)
	{
		return name.startsWith("Wind ") || name.startsWith("Water ")
			|| name.startsWith("Earth ") || name.startsWith("Fire ");
	}

	private static final Map<Integer, Spell> BY_VARBIT = new HashMap<>();
	private static final Map<String, Spell> BY_DISPLAY_NAME = new HashMap<>();

	static
	{
		for (Spell spell : values())
		{
			if (spell.varbitValue >= 0)
			{
				BY_VARBIT.put(spell.varbitValue, spell);
			}
			BY_DISPLAY_NAME.put(spell.displayName.toLowerCase(Locale.ROOT), spell);
		}
	}

	/** Value of {@code VarbitID.AUTOCAST_SPELL}, or -1 when the spell can't be autocast. */
	private final int varbitValue;

	private final String displayName;

	/** Max hit before magic damage bonuses. */
	private final int baseMaxHit;

	private final Spellbook spellbook;

	Spell()
	{
		// T-236: the row is data/spells.json's, by this constant's name.
		final JsonArray row = GameData.array("spells.json", name());
		this.varbitValue = row.size() == 4 ? row.get(0).getAsInt() : -1;
		this.displayName = row.size() == 4 ? row.get(1).getAsString() : name();
		this.baseMaxHit = row.size() == 4 ? row.get(2).getAsInt() : 0;
		this.spellbook = row.size() == 4 ? Spellbook.valueOf(row.get(3).getAsString()) : Spellbook.STANDARD;
	}

	/**
	 * Whether this spell reaches its target without a projectile the client
	 * shows. The ancient area spells land on the tick they are cast and give
	 * none, so their attacks are taken from the hitsplat instead.
	 */
	boolean landsWithoutProjectile()
	{
		return displayName.endsWith("Burst") || displayName.endsWith("Barrage");
	}

	/** The autocast spell for a varbit value, or null when nothing is set to autocast. */
	static Spell forVarbit(int varbitValue)
	{
		return BY_VARBIT.get(varbitValue);
	}

	/**
	 * The spell with this name, or null if it is not a combat spell. Reads a
	 * manual cast off the widget clicked, which carries a name but no id.
	 */
	static Spell forDisplayName(String name)
	{
		if (name == null)
		{
			return null;
		}
		return BY_DISPLAY_NAME.get(name.toLowerCase(Locale.ROOT));
	}
}
