package com.pvmlogs;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import net.runelite.client.game.ItemVariationMapping;

// Weapons whose special attack changes the max hit, and by how much.
//
// The second constructor argument after the name is the ATTACK ROLL multiplier, not a hit chance: the wiki's "attack
// roll modifier" of 100% doubles the roll, which is worth much less than double the accuracy once the roll is already
// well clear of the target's defence. CombatCalc feeds it through attackRoll() for that reason rather than scaling the
// finished chance.
enum SpecialAttack
{
	// Melee
	DRAGON_DAGGER,
	// Each claw hit is half the one before, with the last two equal. The claws carry no attack roll modifier but roll
	// accuracy up to four times, which specAverageHit models rather than this table
	// - see cascadingAccuracy.
	DRAGON_CLAWS,
	// Burning claws, whose gameval name is BONE_CLAWS - matched on the id (29577), which is why this was missing for so
	// long. Burning barrage is three hits with a cascade of its own: the maxima below are the first outcome's 25-25-50
	// split of a total reaching 175% of the max hit. Unlike the dragon claws each outcome has its own damage RANGE rather
	// than just a ceiling, so CombatCalc models it separately again.
	BURNING_CLAWS,
	DRAGON_WARHAMMER,
	ARMADYL_GODSWORD,
	BANDOS_GODSWORD,
	SARADOMIN_GODSWORD,
	ZAMORAK_GODSWORD,
	ABYSSAL_DAGGER,
	BARRELCHEST_ANCHOR,
	// The second halberd hit only lands on targets big enough to be hit twice.
	DRAGON_HALBERD,
	CRYSTAL_HALBERD,
	// Disrupt is a guaranteed hit rolling between 50% and 150% of the normal max, so it expects a FULL max hit rather than
	// half of the 1.5 below.
	VOIDWAKER,
	// Wrath of Amascut: doubles accuracy and adds 25% damage, raid only.
	KERIS_CORRUPTION,
	BLESSED_SWORD,
	// Eviscerate carries no damage multiplier: it lifts the fang's own narrowed roll back to the true max rather than
	// raising the max, so it is a multiple of the figure before the passive rather than after it, and CombatCalc has it.
	// Its other half is the 50% attack roll modifier, which is here.
	OSMUMTENS_FANG,

	// Ranged Dark bow figures are for dragon arrows; other arrows spec for 1.3x.
	DARK_BOW,
	MAGIC_SHORTBOW,
	WEBWEAVER_BOW,

	// Magic These three carry no damage multipliers: their spec damage is not a multiple of the normal max hit, so
	// CombatCalc computes it. The bludgeon scales with missing prayer points and the volatile staff off the magic level.
	ABYSSAL_BLUDGEON,
	VOLATILE_STAFF,
	// The Dawnbringer, whose gameval name is the room it belongs to rather than the staff - matched on the id, not the
	// name. Pulsate is a flat 75-150 that cannot miss: wiki, "magic damage gear bonuses, prayer and base magic
	// level/boosts do not affect the damage", and Mod Ash confirms there is no accuracy roll either. It is also the one
	// hit Verzik's first phase does not cap, which is why ignoresDamageCap exists.
	DAWNBRINGER,

	// ---------------------------------------------------------------------
	// Added 2026-08-26, after an audit against the wiki's Special attacks page found the table held 21 of the 73 specials
	// that modify a roll. Every id below was resolved from the wiki's item id and looked up by NUMBER in the gameval dump:
	// a good half of these names are not what they look like
	// - the dragon sword is DRAGON_SHORTSWORD, the armadyl crossbow is ACB, the dogsword is
	// ECHO_GODSWORD, the sunlight spear is WEAPON_OF_SOL, Seercull is DAGANOTH_CAVE_MAGIC_SHORTBOW and the blue moon spear
	// is FROSTMOON_SPEAR.
	// ---------------------------------------------------------------------

	// Melee
	// Blood Sacrifice's delayed 25 is added by CombatCalc.withExtraSplat, and AttackSplats.Delayed takes its splat (T-037).
	ANCIENT_GODSWORD,
	ARKAN_BLADE,
	BRINE_SABRE,
	DRAGON_MACE,
	DRAGON_SWORD,
	DRAGON_LONGSWORD,
	DRAGON_SCIMITAR,
	ELDER_MAUL,
	ABYSSAL_WHIP,
	ABYSSAL_TENTACLE,
	// Blood Infusion (wiki, read 2026-10-27; T-032): +25% to each splat's accuracy and the max raised 25% before it is
	// split in two, the two rolling independently (the ordinary attack's second needs its first) - see splitsMaxInTwo.
	DUAL_MACUAHUITL,
	// Brand (wiki, read 2026-10-27; T-032): four hits in quick succession, +25% accuracy and max, the damage "split
	// across the hits that pass accuracy" - see splitsAcrossSuccesses. Was missing, so a Brand was scored as a swing.
	INFERNAL_TECPATL,
	// The melee hit; Saradomin's Lightning's 1-16 Magic damage on a landed hit is not a multiple of this max, so
	// CombatCalc.withExtraSplat adds it to the expected damage (T-037).
	SARADOMIN_SWORD,
	THE_DOGSWORD,
	// T-203: Hammer Blow, +50% accuracy and 5 more damage on every activation, a miss included (OSRS Wiki, Granite hammer,
	// read 2026-11-10: "guaranteeing 5 additional damage to that attack", "Even if the special attack misses, the target will
	// still take a minimum of 5 damage from it"; the DPS calc at c446f2e adds 5 to every hitsplat, missed ones too, after
	// the roll to the max). See flatAddition. It was "roll (up to max roll -5) + 5", an older reading of the page.
	GRANITE_HAMMER,
	// Quick Smash modifies neither roll; it is an instant attack. Here so that a spec still books as a spec rather than
	// falling through to the ordinary hit.
	GRANITE_MAUL,
	STATIUS_WARHAMMER,
	VESTAS_LONGSWORD,
	// Behead scales its attack roll 12-60% and its minimum hit 6-30% with the souls stacked on the axe. The stack is not
	// readable, so both are modelled at the BOTTOM of their range - understating a stacked axe rather than overstating an
	// empty one.
	SOULREAPER_AXE,
	SUNLIGHT_SPEAR,
	// Seeking Lunge also raises the attack roll 70%, but only while the target is below a health threshold, so only the
	// damage half is counted here.
	SUNSPEAR,
	// Virulence's floor is the damage the poison it cures would have dealt, which is not readable, so only the attack it
	// makes is counted.
	NOXIOUS_HALBERD,
	DINHS_BULWARK,
	// Four accuracy rolls, and unlike the claws the damage depends on how many SUCCEEDED rather than which was first - a
	// binomial, not a cascade.
	CRIMSON_KISTEN,
	// Break Shackles scales with the target's remaining bind ticks, which is not readable, so it is scored as an ordinary
	// attack that happens to be a spec.
	BLUE_MOON_SPEAR,
	// Bear Down's extra 20 damage arrives over six seconds as its own hitsplats, so it is left out for the same reason
	// burning claws' burn is.
	URSINE_CHAINMACE,
	KERIS_SUN,
	// Weaken (wiki, Darklight, Arclight and Emberlight, read 2026-10-28; T-050): an ordinary hit, no accuracy or damage
	// modifier, its accuracy rolled against the target's stab defence whatever the style (see rollsAgainst). The drain on
	// a landed hit is DrainRule's. Missing from the table, a Weaken was booked with no max beside the ordinary average.
	DARKLIGHT,
	ARCLIGHT,
	EMBERLIGHT,

	// Ranged
	// Toxic Siphon (wiki, Toxic blowpipe, read 2026-11-02): 50% energy, accuracy +100% and damage +50%, heals half the
	// damage dealt. T-150: the Blazing blowpipe is the same blowpipe with the Trailblazer reloaded ornament kit, which
	// "gives no additional bonuses" (wiki, Blazing blowpipe), RuneLite's TOXIC_BLOWPIPE_ORNAMENT ids (28687 empty, 28688
	// charged). Missing from the table, its special was scored as an ordinary attack.
	TOXIC_BLOWPIPE,
	ZARYTE_CROSSBOW,
	ARMADYL_CROSSBOW,
	DRAGON_CROSSBOW,
	LIGHT_BALLISTA,
	DRAGON_THROWNAXE,
	RUNE_THROWNAXE,
	ECLIPSE_ATLATL,
	// Powershot and Soulshot cannot miss, but both roll damage IGNORING void and prayer, which this max hit already
	// includes. Scored at the ordinary max, so they read a little high wherever those are up.
	MAGIC_LONGBOW,
	SEERCULL,
	DRAGON_KNIFE,
	SCORCHING_BOW,
	MORRIGANS_THROWNAXE,
	MORRIGANS_JAVELIN,
	TONALZTICS_OF_RALOS,
	// Both roll their damage off the wielder's Defence rather than an attack style, and both are flat
	// - see fixedMax.
	DRAGONFIRE_SHIELD,
	ANCIENT_WYVERN_SHIELD,

	// Magic
	EYE_OF_AYAK,
	ACCURSED_SCEPTRE,
	PURGING_STAFF,
	// Invocate scales off the magic level like the volatile staff, and its own max is worked out in CombatCalc for the
	// same reason.
	ELDRITCH_STAFF;

	private static final Map<Integer, SpecialAttack> BY_ITEM = new HashMap<>();

	/**
	 * T-135: the special's own attack speed in ticks, where it has one; the weapon's otherwise. The Eye of Ayak's Soul
	 * Rend (OSRS Wiki, read 2026-10-31: Eye of Ayak: it "has an attack speed of five ticks, compared to the staff's
	 * standard attack speed of three ticks"). Eric's 14:02 log at Yama: his two Soul Rends thrown on [7608] and [7613],
	 * five ticks apart, each booked "speed 3". The booking doesn't read this yet: T-136's (tick accounting).
	 */
	int speedTicks(int weaponTicks)
	{
		return this == EYE_OF_AYAK ? 5 : weaponTicks;
	}

	/**
	 * T-145: a miss that leaves nothing to book it by: no experience (a powered staff's built-in spell pays only for
	 * damage dealt, OSRS Wiki: Powered staff; a splash pays no Hitpoints experience, Splashing), no splat, and no
	 * projectile the plugin takes as the player's. The Eye of Ayak's Soul Rend: 12 in Eric's logs of 2026-10-29 to 31
	 * went unbooked, their ticks lost. Its throw is booked from the energy falling instead. The others: a melee or
	 * ranged miss shows a 0 that books it; the Purging staff's demonbane spells pay their base experience on a splash
	 * (T-136's SPLASH); the Accursed sceptre's and the Eldritch staff's specials aren't in Eric's logs, so whether
	 * theirs show is not known.
	 */
	boolean missShowsNothing()
	{
		return this == EYE_OF_AYAK;
	}

	static
	{
		for (SpecialAttack spec : values())
		{
			for (int id : spec.itemIds)
			{
				BY_ITEM.put(id, spec);
			}
		}
	}

	private final int[] itemIds;
	@Getter
	private final String displayName;
	// The attack roll modifier as a RATIONAL rather than a double. The game's own arithmetic is integer, so the roll is
	// scaled as roll * n / d against the finished roll, which is exact where a double multiply can land a point either
	// side of it after truncation. Same lesson as fangMaxHit, which is written max - max * 15 / 100 for the same reason.
	private final int attackRollNumerator;
	private final int attackRollDenominator;
	private final double[] hitMultipliers;

	/**
	 * One special, every item that carries it. A weapon's poisoned, ornamented
	 * and recoloured variants are the same special with different ids, and
	 * listing them here rather than as constants of their own means a new
	 * variant is an edit to one line instead of an entry that can silently
	 * disagree with its siblings. Same shape as RuneLite's own SpecialWeapon.
	 */
	SpecialAttack()
	{
		// T-236: the row is data/specials.json's, by this constant's name.
		final JsonObject row = GameData.object(GameData.file("specials.json"), name());
		this.itemIds = GameData.ids(row, "items");
		this.displayName = GameData.str(row, "special");
		final int[] roll = GameData.ids(row, "roll");
		this.attackRollNumerator = roll.length == 2 ? roll[0] : 1;
		this.attackRollDenominator = roll.length == 2 ? roll[1] : 1;
		this.hitMultipliers = GameData.doubles(row, "hits");
	}

	/**
	 * This special's attack roll, scaled from the ordinary one with integer
	 * arithmetic. Applied to the FINISHED roll rather than folded in with the
	 * gear multiplier, because that is the order the game works in.
	 */
	int scaleAttackRoll(int attackRoll)
	{
		return attackRoll / attackRollDenominator * attackRollNumerator
			+ attackRoll % attackRollDenominator * attackRollNumerator / attackRollDenominator;
	}

	/** Every item carrying this special. Package-private for the table's tests. */
	int[] getItemIds()
	{
		return itemIds;
	}

	/**
	 * What the special multiplies the attack roll by, as a plain figure. For
	 * display and for the table's own invariants; {@link #scaleAttackRoll} is
	 * what the arithmetic uses.
	 */
	double getAttackRollMultiplier()
	{
		return (double) attackRollNumerator / attackRollDenominator;
	}

	/**
	 * Whether the special connects regardless of the accuracy roll, which makes
	 * the multiplier above moot.
	 *
	 * <p>Two of them: the Voidwaker's Disrupt is a true strike, and Mod Ash
	 * confirmed the Dawnbringer's Pulsate rolls no accuracy at all.
	 */
	boolean alwaysHits()
	{
		switch (this)
		{
			case VOIDWAKER:
			case DAWNBRINGER:
			case MAGIC_LONGBOW:
			case SEERCULL:
			case SUNLIGHT_SPEAR:
				return true;
			default:
				return false;
		}
	}

	/**
	 * The share of a hit's own max that its damage roll cannot fall below.
	 *
	 * <p>Nearly every special rolls from zero like an ordinary attack, so this
	 * is zero for all but the Voidwaker: Disrupt rolls between 50% and 150% of
	 * the normal max, which against the 1.5x max in the table above is a floor
	 * of a third of it. That floor is worth as much as the guaranteed hit -
	 * without it the spec expects three quarters of a max hit where it actually
	 * expects a whole one.
	 */
	double minFraction()
	{
		switch (this)
		{
			case VOIDWAKER:
				return 1.0 / 3.0;
			// Pulsate's 75 floor against its 150 ceiling.
			case DAWNBRINGER:
				return 0.5;
			// Behead's floor at an empty axe; it reaches 30% on a full stack, which is not readable.
			case SOULREAPER_AXE:
				return 0.06;
			// Hamstring and Feint both roll from below their normal max: -50% to +50% and -80% to +20% of it.
			case MORRIGANS_THROWNAXE:
				return 1.0 / 3.0;
			case VESTAS_LONGSWORD:
				return 1.0 / 6.0;
			default:
				return 0.0;
		}
	}

	/**
	 * A floor on the damage roll in hitpoints rather than as a share of the max.
	 *
	 * <p>None at present: Hammer Blow's five, which was one, is added rather than a floor (T-203; {@link #flatAddition}).
	 * Kept for a special whose page gives one.
	 */
	int flatMinimum()
	{
		return 0;
	}

	/**
	 * T-203: damage added to the special's hitsplat whether it lands or not: Hammer Blow's 5. On a landed hit it comes
	 * before the target's flat armour; a miss deals it alone (the DPS calc's order, c446f2e).
	 */
	int flatAddition()
	{
		return this == GRANITE_HAMMER ? 5 : 0;
	}

	/**
	 * The top of a flat damage roll that owes nothing to the player's max hit,
	 * or 0 when the special's damage is built from it.
	 *
	 * <p>Pulsate is 75-150 and the three dragonfire shields roll from zero, off
	 * the wielder's Defence rather than any attack style - which is why none of
	 * them takes a gear multiplier or an accuracy roll.
	 */
	int fixedMax()
	{
		switch (this)
		{
			case DAWNBRINGER:
				return 150;
			case DRAGONFIRE_SHIELD:
				return 25;
			case ANCIENT_WYVERN_SHIELD:
				return 15;
			default:
				return 0;
		}
	}

	/**
	 * Whether every hit rolls accuracy independently and the number that SUCCEED
	 * decides the damage, rather than the first to succeed deciding it.
	 *
	 * <p>Only the crimson kisten. Wiki: four rolls, and one success deals 70-110%
	 * of the max hit, two 90-130%, three 110-150% and four 130-170%. That is a
	 * binomial rather than the claws' cascade, so it needs its own arithmetic.
	 */
	boolean binomialAccuracy()
	{
		return this == CRIMSON_KISTEN;
	}

	/**
	 * Whether this special ignores a per-hitsplat damage cap.
	 *
	 * <p>Only Pulsate, and only one cap exists that it could meet: Verzik's
	 * first phase holds every other hitsplat to ten or three and lets this one
	 * through, which is the whole point of carrying the staff into the room.
	 */
	boolean ignoresDamageCap()
	{
		return this == DAWNBRINGER;
	}

	/**
	 * Whether the damage is fixed rather than built from the player's max hit,
	 * so no gear multiplier, mitigation or damage bonus touches it.
	 */
	boolean hasFixedDamage()
	{
		return fixedMax() > 0;
	}

	/**
	 * Whether accuracy is rolled once per hit until one connects, rather than
	 * once for the activation.
	 *
	 * <p>Only the claws. Wiki: they have no attack roll modifier but roll
	 * accuracy up to four times, and how many rolls it took decides the damage -
	 * the first roll spreads a doubled max over four hitsplats, the second three
	 * quarters of it over three, and so on down to a quarter on one. Four
	 * failures still deal 0 or 2. That is a different shape from every other
	 * special here, so {@code CombatCalc} models it rather than this table.
	 */
	boolean cascadingAccuracy()
	{
		return this == DRAGON_CLAWS || this == BURNING_CLAWS;
	}

	/**
	 * Whether the activation's hits share one accuracy roll rather than rolling
	 * separately.
	 *
	 * <p>Only the abyssal dagger. Wiki: "If the first roll is true or false, so
	 * is the second". That leaves the expected damage alone - both hits still
	 * land a quarter of the time each - but it does change the chance of landing
	 * anything at all, which is what the Hits line counts.
	 */
	boolean sharedAccuracyRoll()
	{
		return this == ABYSSAL_DAGGER;
	}

	/**
	 * The melee attack type this special rolls its accuracy as, whatever style
	 * is selected; null for the style's own. Weaken: "The accuracy roll for Weaken
	 * is made against an opponent's stab defence" (wiki). That it also uses the
	 * player's stab attack bonus is a reading, not stated.
	 */
	AttackType rollsAgainst()
	{
		switch (this)
		{
			case DARKLIGHT:
			case ARCLIGHT:
			case EMBERLIGHT:
				return AttackType.STAB;
			default:
				return null;
		}
	}

	/** What a saved special's key ends with ({@code FightTimeline.Attack.rowKey}). */
	static final String SPECIAL_SUFFIX = " (special)";

	/**
	 * T-166: a saved weapon key as it should read. Kills saved before T-166 keyed a special by the attack name of the row
	 * it was scored from, so where that row cast a spell the Eye of ayak's Soul Rend was "Dark Demonbane (special)". Where
	 * a saved special's key names a spell and the record's {@code specWeapons} has exactly one weapon, that weapon is the
	 * special's: "Eye of Ayak (special)". Anything else is kept as saved: with no weapon, or two, nothing says which.
	 */
	static String savedKey(String key, java.util.List<String> specWeapons)
	{
		if (key == null || !key.endsWith(SPECIAL_SUFFIX) || specWeapons == null || specWeapons.size() != 1)
		{
			return key;
		}
		final String name = key.substring(0, key.length() - SPECIAL_SUFFIX.length());
		final String weapon = specWeapons.get(0);
		if (Spell.forDisplayName(name) == null || weapon == null || weapon.isEmpty())
		{
			return key;
		}
		return weapon + SPECIAL_SUFFIX;
	}

	/**
	 * The spec for an equipped weapon, or null if it has none that changes the
	 * max hit. An id not in the table is looked up again as its base item, by
	 * RuneLite's own variant table: ornament kits, poisons and the Bounty Hunter
	 * and league copies share the base weapon's special. Without it the
	 * tentacle (or) had no spec at all (Eric, 2026-10-26), and the godswords,
	 * claws and warhammer with their (or) kits, and the poisoned abyssal
	 * daggers, were scored as if no special had been used.
	 */
	static SpecialAttack forItem(int itemId)
	{
		final SpecialAttack spec = BY_ITEM.get(itemId);
		return spec != null ? spec : BY_ITEM.get(ItemVariationMapping.map(itemId));
	}

	int hits()
	{
		if (splitsAcrossSuccesses())
		{
			return BRAND_ROLLS;
		}
		return splitsMaxInTwo() ? 2 : Math.max(1, hitMultipliers.length);
	}

	private static final int BRAND_ROLLS = 4;

	/**
	 * Whether the one max in the table is split over two hitsplats, ⌊max/2⌋ and
	 * the rest, each rolling its own accuracy and damage: Blood Infusion (T-032).
	 */
	boolean splitsMaxInTwo()
	{
		return this == DUAL_MACUAHUITL;
	}

	/**
	 * Whether several accuracy rolls are made and one damage roll, up to the
	 * table's max, is shared among those that pass: Brand's four (T-032). A
	 * reading of the wiki's "split across the hits that pass accuracy", which
	 * gives no split: one success or four deal the same roll.
	 */
	boolean splitsAcrossSuccesses()
	{
		return this == INFERNAL_TECPATL;
	}

	/**
	 * Whether this special's damage is a multiple of the normal max hit. False
	 * for the three whose damage is not - the fang, the bludgeon and the
	 * volatile staff - which CombatCalc works out on its own.
	 */
	boolean hasDamageMultipliers()
	{
		return hitMultipliers.length > 0;
	}

	/**
	 * The per-hitsplat maxima of one activation against a target with this
	 * normal max hit. A special with no damage multipliers of its own is one
	 * hit at the max the caller worked out, which is how the fang, the bludgeon
	 * and the volatile staff arrive here.
	 */
	int[] hitMaxima(int normalMaxHit)
	{
		if (hitMultipliers.length == 0)
		{
			return new int[]{normalMaxHit};
		}
		final int[] maxima = new int[hitMultipliers.length];
		for (int hit = 0; hit < hitMultipliers.length; hit++)
		{
			maxima[hit] = (int) (normalMaxHit * hitMultipliers[hit]);
		}
		return maxima;
	}

	/** The most the whole activation can deal against a target with this max hit. */
	int maxTotal(int normalMaxHit)
	{
		int total = 0;
		for (double multiplier : hitMultipliers)
		{
			total += (int) (normalMaxHit * multiplier);
		}
		return total;
	}
}
