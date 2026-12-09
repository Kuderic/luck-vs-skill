package com.pvmlogs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.pvmlogs.MonsterStatsProvider.MonsterStats;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import static com.pvmlogs.GearBonus.NONE;
import static com.pvmlogs.GearBonus.of;
import static com.pvmlogs.GearBonus.symmetric;
import static net.runelite.api.EquipmentInventorySlot.AMULET;
import static net.runelite.api.EquipmentInventorySlot.BODY;
import static net.runelite.api.EquipmentInventorySlot.CAPE;
import static net.runelite.api.EquipmentInventorySlot.GLOVES;
import static net.runelite.api.EquipmentInventorySlot.HEAD;
import static net.runelite.api.EquipmentInventorySlot.LEGS;
import static net.runelite.api.EquipmentInventorySlot.SHIELD;
import static net.runelite.api.EquipmentInventorySlot.WEAPON;

// Resolves the gear effects that multiply the attack roll and the max hit. Multipliers and stacking rules follow the
// LlemonDuck dps-calculator (BSD-2), (c) Paul Norton, with the newer weapons and the raid-specific rules taken from the
// wiki.
@Singleton
class GearBonusCalc
{
	private static final GearBonus SALVE_16 = symmetric(7.0 / 6.0);
	private static final GearBonus SALVE_15 = symmetric(1.15);
	private static final GearBonus SALVE_20 = symmetric(6.0 / 5.0);
	private static final GearBonus BLACK_MASK_MELEE = symmetric(7.0 / 6.0);
	private static final GearBonus BLACK_MASK_RANGED_MAGIC = symmetric(1.15);

	/**
	 * Demonbane effectiveness, in percent, for the demons that are not at 100%:
	 * the wiki's Demon (attribute) page, "List of monsters" (read 2026-10-27, the
	 * whole table). It scales the bonus of demonbane weapons and of Mark of
	 * Darkness alike: Emberlight's 70% is 49% on Duke Sucellus. Keyed by npc id
	 * and by the monster data's name, so a form the ids miss still matches.
	 *
	 * <p>Dreadnoth's jellies are not on the wiki's list; the DPS calculator gives
	 * them Dreadnoth's 25% (weirdgloop/osrs-dps-calc, BaseCalc, as data).
	 */
	// T-236: the sets are data/gear-sets.json.
	private static final String SETS = "gear-sets.json";
	private static final Set<Integer> KERIS = GameData.idSet(SETS, "keris");
	private static final Set<Integer> DRAGON_HUNTER_CROSSBOWS = GameData.idSet(SETS, "dragonHunterCrossbows");
	private static final Set<Integer> OBSIDIAN_WEAPONS = GameData.idSet(SETS, "obsidianWeapons");
	private static final Map<Integer, GearBonus> DEMONBANE_MELEE = demonbaneMelee();
	private static final Map<Integer, Integer> EFFECTIVENESS_BY_ID = new HashMap<>();
	private static final Map<String, Integer> EFFECTIVENESS_BY_NAME = new HashMap<>();

	static
	{
		for (JsonElement e : GameData.array(SETS, "demonbaneEffectiveness"))
		{
			final JsonObject row = e.getAsJsonObject();
			effectiveness(GameData.num(row, "percent", 100), GameData.str(row, "name"), GameData.ids(row, "npcs"));
		}
	}

	private static void effectiveness(int percent, String name, int... npcIds)
	{
		EFFECTIVENESS_BY_NAME.put(name.toLowerCase(Locale.ROOT), percent);
		for (int id : npcIds)
		{
			EFFECTIVENESS_BY_ID.put(id, percent);
		}
	}

	/** A demon's demonbane effectiveness in percent: by id, then by name, else 100. */
	static int demonbaneEffectiveness(int npcId, String name)
	{
		final Integer byId = EFFECTIVENESS_BY_ID.get(npcId);
		if (byId != null)
		{
			return byId;
		}
		final Integer byName = name == null ? null : EFFECTIVENESS_BY_NAME.get(name.trim().toLowerCase(Locale.ROOT));
		return byName == null ? 100 : byName;
	}

	private final Client client;
	// Mark of Darkness and Charge, from their chat messages and their durations. No varbit carries either: the ones
	// named for them only say whether the buff bar shows them (T-026).
	private final TimedBuff mark = new TimedBuff("MARK");
	private final TimedBuff charge = new TimedBuff("CHARGE");
	// Whether the tome of fire holds searing pages, from its Check message; null until one is seen.
	private Boolean tomeSearing;

	@Inject
	GearBonusCalc(Client client)
	{
		this.client = client;
	}

	/**
	 * The combined multipliers for this loadout against this target. A null
	 * target skips the effects that depend on what is being fought; the npc id
	 * is for the demonbane effectiveness table.
	 *
	 * <p>For magic, only the accuracy of salve, the slayer helm, the amulet of
	 * avarice, demonbane, void, the tomes, the smoke and twinflame staves and
	 * Ahrim's is in here: their damage has its own place in the magic formula,
	 * and {@link #fillMagic} puts it there (T-026). What is left in the damage
	 * figure for magic is what that formula does not place - the dragon hunter
	 * wand, the revenant sceptres, leafy targets.
	 */
	GearBonus compute(Loadout gear, AttackStyle style, MonsterStats npc, int npcId, Spell spell, boolean onSlayerTask)
	{
		if (gear == null)
		{
			return NONE;
		}
		final AttackType type = style.getAttackType();
		final int weapon = gear.id(WEAPON);
		final GearBonus salve = salveBonus(type, npc, gear);
		final GearBonus blackMask = salve.isNone() ? blackMaskBonus(type, gear, onSlayerTask) : NONE;
		final GearBonus dragonHunter = dragonHunterBonus(type, npc, weapon);
		final GearBonus demonbane = demonbaneBonus(type, npc, npcId, spell, weapon);
		final GearBonus avarice = avarice(npc, gear) ? symmetric(1.2) : NONE;
		if (type == AttackType.MAGIC)
		{
			// Only the accuracy of the salve, the black mask, demonbane, avarice and the staves: their damage is in the
			// magic formula (fillMagic). Elite void's +5% is there too, and the tomes' damage but for water's accuracy.
			final boolean standard = spell != null && spell.getSpellbook() == Spellbook.STANDARD;
			return all(accuracyOnly(salve), accuracyOnly(blackMask), dragonHunter, accuracyOnly(demonbane),
				accuracyOnly(avarice), tomePercent(spell, gear.id(SHIELD)) > 0 && "water".equals(spell.element())
					? of(1.1, 1.0) : NONE, standard && SMOKE_STAVES.contains(weapon) ? of(1.1, 1.0) : NONE,
				standard && weapon == ItemID.TWINFLAME_STAFF ? of(1.1, 1.0) : NONE, revenantBonus(type, gear),
				leafyBonus(type, npc, spell, gear));
		}
		// The dragon hunter crossbow and the scorching bow add their damage to the black mask's rather than multiply.
		final boolean additive = !blackMask.isNone() && (DRAGON_HUNTER_CROSSBOWS.contains(weapon)
			|| weapon == ItemID.SCORCHING_BOW);
		return all(salve, additive ? addDamage(blackMask, dragonHunter.combine(demonbane)) : blackMask,
			additive ? NONE : dragonHunter, additive ? NONE : demonbane, golembaneAccuracy(type, npc, weapon),
			crystalBonus(gear), inquisitorsBonus(type, gear), obsidianBonus(type, gear), dharoksBonus(type, gear), avarice,
			kerisBonus(type, npc, weapon), twistedBowBonus(type, npc, weapon), revenantBonus(type, gear),
			leafyBonus(type, npc, spell, gear), vampyreBaneBonus(type, npc, gear), chinchompaBonus(style, gear));
	}

	private static GearBonus all(GearBonus... parts)
	{
		GearBonus total = NONE;
		for (GearBonus part : parts)
		{
			total = total.combine(part);
		}
		return total;
	}

	private static GearBonus accuracyOnly(GearBonus bonus)
	{
		return bonus.getAccuracy() == 1.0 ? NONE : of(bonus.getAccuracy(), 1.0);
	}

	private static GearBonus salveBonus(AttackType type, MonsterStats npc, Loadout gear)
	{
		final String amulet = gear.name(AMULET);
		// The dragon hunter wand's bonus replaces the salve's on an undead dragon.
		if (amulet == null || !amulet.startsWith("Salve amulet") || npc == null || !npc.hasAttribute("undead")
			|| type == AttackType.MAGIC && npc.hasAttribute("dragon") && gear.id(WEAPON) == ItemID.DRAGONHUNTER_WAND)
		{
			return NONE;
		}
		final boolean enhanced = amulet.contains("(e");
		if (type.isMelee())
		{
			return enhanced ? SALVE_20 : SALVE_16;
		}
		return !amulet.contains("i)") ? NONE : enhanced ? SALVE_20 : type == AttackType.MAGIC ? SALVE_15 : SALVE_16;
	}

	private static GearBonus blackMaskBonus(AttackType type, Loadout gear, boolean onSlayerTask)
	{
		final String head = onSlayerTask ? gear.name(HEAD) : null;
		if (head == null || !(head.startsWith("Black mask") || head.toLowerCase().contains("slayer helmet")))
		{
			return NONE;
		}
		return type.isMelee() ? BLACK_MASK_MELEE : head.endsWith("(i)") ? BLACK_MASK_RANGED_MAGIC : NONE;
	}

	/** No void set for this style. */
	static final int VOID_NONE = 0;
	/** Void knight top and robe, with the helm the style asks for. */
	static final int VOID_REGULAR = 1;
	/** The elite top and robe, which are worth more on ranged and on magic damage. */
	static final int VOID_ELITE = 2;

	/**
	 * Which void set is worn for this style, or {@link #VOID_NONE}.
	 *
	 * <p>The multipliers themselves are NOT here, and that is the point. Void
	 * scales the EFFECTIVE LEVEL - trunc(level * 11 / 10), and 9/8 for elite
	 * ranged damage - before the roll and the max hit are worked out from it.
	 * Applied to the finished figure instead, as it was, the arithmetic lands a
	 * point either side: a blowpipe read 33 where the game gives 34. See
	 * {@code CombatCalc.voidScaled}, which is where it is applied now.
	 */
	static int voidTier(AttackType type, Loadout gear)
	{
		final String body = gear.name(BODY);
		final String legs = gear.name(LEGS);
		final String gloves = gear.name(GLOVES);
		final String head = gear.name(HEAD);
		if (body == null || legs == null || gloves == null || head == null || !gloves.startsWith("Void knight gloves"))
		{
			return VOID_NONE;
		}
		final boolean elite = body.startsWith("Elite void top") && legs.startsWith("Elite void robe");
		if (!elite && !(body.startsWith("Void knight top") && legs.startsWith("Void knight robe")))
		{
			return VOID_NONE;
		}
		// Each style has its own helm.
		return !head.startsWith(type == AttackType.MAGIC ? "Void mage helm" : type == AttackType.RANGED
			? "Void ranger helm" : "Void melee helm") ? VOID_NONE : elite ? VOID_ELITE : VOID_REGULAR;
	}


	/**
	 * The bows crystal armour works with (T-056): the crystal bow and every active
	 * bow of faerdhinen, by item id, so the colours count too. A name test missed
	 * them: "Bow of faerdhinen (c)" matched, the recoloured armour did not. Not
	 * the inactive bows, which cannot attack, nor the historical and imbued crystal
	 * bows (4212-4223, 11748-11758), which the wiki and the DPS calculator leave
	 * out. The Deadman and BR copies are in: they are the same bow, and Eric's
	 * Deadman-coloured armour is worn outside Deadman.
	 */
	static final Set<Integer> CRYSTAL_BOWS = GameData.idSet(SETS, "crystalBows");

	/** Every active crystal helm: the plain one, the seven elf-clan colours, Deadman and BR. Never the inactive. */
	static final Set<Integer> CRYSTAL_HELMS = GameData.idSet(SETS, "crystalHelms");

	/** Every active crystal body. */
	static final Set<Integer> CRYSTAL_BODIES = GameData.idSet(SETS, "crystalBodies");

	/** Every active pair of crystal legs. */
	static final Set<Integer> CRYSTAL_LEGS = GameData.idSet(SETS, "crystalLegs");

	/**
	 * Crystal armour only does anything alongside a crystal bow or bow of
	 * faerdhinen: 5% accuracy for the helm, 15% for the body, 10% for the legs,
	 * and half of each in damage (wiki, Crystal armour). Recolouring "only
	 * changes appearance".
	 */
	static GearBonus crystalBonus(Loadout gear)
	{
		final double accuracy = !CRYSTAL_BOWS.contains(gear.id(WEAPON)) ? 0
			: (CRYSTAL_HELMS.contains(gear.id(HEAD)) ? 0.05 : 0) + (CRYSTAL_BODIES.contains(gear.id(BODY)) ? 0.15 : 0)
			+ (CRYSTAL_LEGS.contains(gear.id(LEGS)) ? 0.10 : 0);
		// Half the accuracy bonus to damage.
		return accuracy == 0.0 ? NONE : of(1.0 + accuracy, 1.0 + accuracy / 2.0);
	}

	static GearBonus inquisitorsBonus(AttackType type, Loadout gear)
	{
		final double bonus = type != AttackType.CRUSH ? 0
			: (either(gear.id(HEAD), ItemID.INQUISITORS_HELM, ItemID.BR_INQUISITORS_HELM) ? 0.005 : 0)
			+ (either(gear.id(BODY), ItemID.INQUISITORS_BODY, ItemID.BR_INQUISITORS_BODY) ? 0.01 : 0)
			+ (either(gear.id(LEGS), ItemID.INQUISITORS_SKIRT, ItemID.BR_INQUISITORS_SKIRT) ? 0.01 : 0);
		return bonus == 0.0 ? NONE : symmetric(1.0 + bonus);
	}

	static GearBonus obsidianBonus(AttackType type, Loadout gear)
	{
		if (!type.isMelee() || !OBSIDIAN_WEAPONS.contains(gear.id(WEAPON)))
		{
			return NONE;
		}
		return all(gear.id(HEAD) == ItemID.OBSIDIAN_HELMET && gear.id(BODY) == ItemID.OBSIDIAN_PLATEBODY
				&& gear.id(LEGS) == ItemID.OBSIDIAN_PLATELEGS ? symmetric(1.1) : NONE,
			either(gear.id(AMULET), ItemID.JEWL_BESERKER_NECKLACE, ItemID.JEWL_BESERKER_NECKLACE_ORNAMENT)
				? of(1.0, 1.2) : NONE);
	}



	private static GearBonus dragonHunterBonus(AttackType type, MonsterStats npc, int weapon)
	{
		if (npc == null || !npc.hasAttribute("dragon"))
		{
			return NONE;
		}
		if (type.isMelee())
		{
			return weapon == ItemID.DRAGONHUNTER_LANCE ? symmetric(1.2) : NONE;
		}
		if (type == AttackType.RANGED)
		{
			return DRAGON_HUNTER_CROSSBOWS.contains(weapon) ? of(1.30, 1.25) : NONE;
		}
		// The wand's damage is applied as a multiplier on the magic max hit.
		return weapon == ItemID.DRAGONHUNTER_WAND ? of(1.75, 1.40) : NONE;
	}

	/**
	 * T-203: golembane, as {numerator, denominator}, or null: the granite hammer's 30% and the barronite mace's 15% against
	 * a monster with the data's {@code golem} attribute, for melee.
	 * <ul>
	 * <li>OSRS Wiki, read 2026-11-10: Granite hammer, "a 30% Golembane effect, dealing 30% extra damage and accuracy
	 * against all golem-type creatures", which "stacks multiplicatively with the slayer helmet's bonuses"; Barronite mace,
	 * "15% damage and accuracy bonus against golems", "the golembane effect stacks with the black mask or slayer helmet
	 * effect".</li>
	 * <li>The DPS calc (PlayerVsNPCCalc at c446f2e, facts only): the hammer's attack roll ×13/10 and both maxima (×13/10,
	 * ×23/20) after the slayer helmet's, each rounded down. It gives the mace no accuracy; the wiki does, and is followed
	 * here.</li>
	 * </ul>
	 */
	static int[] golembane(AttackType type, MonsterStats npc, int weapon)
	{
		if (type == null || !type.isMelee() || npc == null || !npc.hasAttribute("golem"))
		{
			return null;
		}
		return weapon == ItemID.GRANITE_HAMMER ? new int[]{13, 10}
			: either(weapon, ItemID.BARRONITE_MACE, ItemID.BARRONITE_MACE_TROUVER) ? new int[]{23, 20} : null;
	}

	private static GearBonus golembaneAccuracy(AttackType type, MonsterStats npc, int weapon)
	{
		final int[] bane = golembane(type, npc, weapon);
		return bane == null ? NONE : of((double) bane[0] / bane[1], 1.0);
	}

	// The Deadman copy is the same bow (T-056).
	static boolean isTwistedBow(int weapon)
	{
		return either(weapon, ItemID.TWISTED_BOW, ItemID.DEADMAN_BLIGHTED_TWISTED_BOW);
	}

	private static boolean isPurgingStaff(int weapon)
	{
		return either(weapon, ItemID.PURGING_STAFF, ItemID.BR_PURGING_STAFF);
	}



	/** Sums two damage bonuses rather than multiplying them; accuracy still multiplies. */
	private static GearBonus addDamage(GearBonus a, GearBonus b)
	{
		return b.isNone() ? a : of(a.getAccuracy() * b.getAccuracy(), 1.0 + (a.getDamage() - 1.0) + (b.getDamage() - 1.0));
	}

	/**
	 * Dharok's set effect: the lower the wearer's hitpoints the harder they hit.
	 * Needs the full set, greataxe included.
	 */
	private GearBonus dharoksBonus(AttackType type, Loadout gear)
	{
		if (!type.isMelee() || !startsWith(gear.name(HEAD), "Dharok's helm")
			|| !startsWith(gear.name(BODY), "Dharok's platebody") || !startsWith(gear.name(LEGS), "Dharok's platelegs")
			|| !startsWith(gear.name(WEAPON), "Dharok's greataxe"))
		{
			return NONE;
		}
		final int maxHp = client.getRealSkillLevel(Skill.HITPOINTS);
		final int missing = Math.max(0, maxHp - client.getBoostedSkillLevel(Skill.HITPOINTS));
		return of(1.0, 1.0 + (missing / 100.0) * (maxHp / 100.0));
	}

	/** Amulet of avarice: 20% against revenants, which carry no attribute tag. */
	private static boolean avarice(MonsterStats npc, Loadout gear)
	{
		return npc != null && npc.getName().startsWith("Revenant") && "Amulet of avarice".equals(gear.name(AMULET));
	}

	/**
	 * Demonbane weapons and spells, scaled by the target's demonbane
	 * effectiveness: Duke Sucellus resists at 70% while Yama and the ice demon
	 * take more than the full amount.
	 */
	private GearBonus demonbaneBonus(AttackType type, MonsterStats npc, int npcId, Spell spell, int weapon)
	{
		if (npc == null || !npc.hasAttribute("demon"))
		{
			return NONE;
		}
		final GearBonus raw = type != AttackType.MAGIC ? demonbaneWeapon(type, weapon) : spell != null
			&& spell.isDemonbane() ? demonbaneSpellAccuracy(mark.isUp(), isPurgingStaff(weapon)) : NONE;
		return scaleByDemonbaneEffectiveness(raw, demonbaneEffectiveness(npcId, npc.getName()));
	}

	/**
	 * A demonbane weapon's own bonus against a demon, before effectiveness. Wiki,
	 * Demon (attribute) and the weapons' pages (read 2026-10-27): Arclight and
	 * Emberlight +70% accuracy and damage, Arclight "only when charged" - spent, it
	 * becomes Arclight (inactive), which "functions identically to Darklight";
	 * Silverlight and Darklight +60% damage; the scorching bow +30%; burning claws
	 * +5%. By item id, so the charged and spent Arclight are told apart.
	 */
	static GearBonus demonbaneWeapon(AttackType type, int weapon)
	{
		if (type.isMelee())
		{
			return DEMONBANE_MELEE.getOrDefault(weapon, NONE);
		}
		return type == AttackType.RANGED && weapon == ItemID.SCORCHING_BOW ? symmetric(1.3) : NONE;
	}

	private static Map<Integer, GearBonus> demonbaneMelee()
	{
		final Map<Integer, GearBonus> m = new HashMap<>();
		for (JsonElement e : GameData.array(SETS, "demonbaneMelee"))
		{
			final JsonObject row = e.getAsJsonObject();
			for (int id : GameData.ids(row, "items"))
			{
				m.put(id, of(GameData.dbl(row, "accuracy", 1), GameData.dbl(row, "damage", 1)));
			}
		}
		return m;
	}

	/**
	 * A demonbane spell's accuracy against a demon, before effectiveness. Wiki,
	 * Demonbane spells and Purging staff (read 2026-10-27): 20% by default; the
	 * purging staff "doubles the base accuracy bonus of demonbane spells from 20%
	 * to 40%"; Mark of Darkness doubles it to 40%, and with the purging staff to
	 * 80%. Master gave the staff without the Mark 20%. The damage is the Mark's
	 * alone and is applied to the rolled hit: {@link #markDamagePercent}.
	 */
	static GearBonus demonbaneSpellAccuracy(boolean markUp, boolean purgingStaff)
	{
		final double bonus = (markUp ? 0.40 : 0.20) * (purgingStaff ? 2 : 1);
		return of(1.0 + bonus, 1.0);
	}

	/**
	 * What Mark of Darkness adds to a demonbane spell's rolled hit, in percent:
	 * 25, or 50 with a purging staff, and nothing without the Mark (wiki, Mark of
	 * Darkness; "calculated after the player's own magic damage bonuses").
	 */
	static int markDamagePercent(boolean markUp, boolean purgingStaff)
	{
		return !markUp ? 0 : purgingStaff ? 50 : 25;
	}

	/** Scales only the bonus part, so a 70% bonus at 70% effectiveness becomes 49%. */
	static GearBonus scaleByDemonbaneEffectiveness(GearBonus raw, int effectivenessPercent)
	{
		final double e = effectivenessPercent / 100.0;
		return raw.isNone() || effectivenessPercent == 100 ? raw
			: of(1.0 + (raw.getAccuracy() - 1.0) * e, 1.0 + (raw.getDamage() - 1.0) * e);
	}

	// The keris family deals 33% more to kalphites and scabarites, with a 1/51 chance of tripling it. The triple is
	// reachable, so it counts towards the max hit, but averages out to a few percent.
	private static GearBonus kerisBonus(AttackType type, MonsterStats npc, int weapon)
	{
		if (npc == null || !npc.hasAttribute("kalphite") || !type.isMelee() || !isKeris(weapon))
		{
			return NONE;
		}
		final double damage = weapon == ItemID.KERIS_PARTISAN_AMASCUT ? 1.15 : 1.33;
		// The max hit is the crit's, x3; the expected damage has the crit's 1 in 51 chance of the extra x2.
		return GearBonus.split(weapon == ItemID.KERIS_PARTISAN_BREACH ? 1.33 : 1.0, damage * 3.0,
			damage * (1.0 + 2.0 / 51.0));
	}

	static boolean isKeris(int weapon)
	{
		return KERIS.contains(weapon);
	}

	// Osmumten's fang has no entry here on purpose: both of its effects need arithmetic a multiplier cannot express, and
	// both live in CombatCalc.

	/**
	 * The twisted bow scales off the target's magic and turns into a penalty
	 * against low-magic targets. Magic is capped at 250, or 350 inside the
	 * Chambers; accuracy caps at 140% and damage at 250%.
	 */
	private GearBonus twistedBowBonus(AttackType type, MonsterStats npc, int weapon)
	{
		if (npc == null || type != AttackType.RANGED || !isTwistedBow(weapon))
		{
			return NONE;
		}
		final int magic = Math.min(inChambersOfXeric() ? 350 : 250, Math.max(npc.getMagicLevel(), npc.getOffensiveMagic()));
		return of(Math.min(1.40, twistedBowFactor(magic, true)), Math.min(2.50, twistedBowFactor(magic, false)));
	}

	/** Both curves have the same shape with different constants. */
	private static double twistedBowFactor(int magic, boolean accuracy)
	{
		final double base = accuracy ? 140.0 : 250.0;
		final double sub = accuracy ? 10.0 : 14.0;
		final double linear = (3.0 * magic - sub) / 100.0;
		final double quadratic = Math.pow((3.0 * magic) / 10.0 - (10.0 * sub), 2.0) / 100.0;
		return (base + linear - quadratic) / 100.0;
	}


	/** A charged tome's damage on this spell, in percent: 10 on its own element, else 0. */
	static int tomePercent(Spell spell, int offHand)
	{
		final String element = spell == null ? null : spell.element();
		return element != null && (offHand == ItemID.TOME_OF_FIRE || offHand == ItemID.BR_TOME_OF_FIRE ? "fire"
			: offHand == ItemID.TOME_OF_WATER ? "water" : offHand == ItemID.TOME_OF_EARTH ? "earth" : "").equals(element)
			? 10 : 0;
	}

	private static final Set<Integer> SMOKE_STAVES = GameData.idSet(SETS, "smokeStaves");



	// The revenant weapons and their upgrades, which add 50% accuracy and damage against any NPC in the Wilderness and
	// nothing outside it.
	private GearBonus revenantBonus(AttackType type, Loadout gear)
	{
		final String w = gear.name(WEAPON);
		final boolean matches = w != null && (type == AttackType.MAGIC
			? w.startsWith("Thammaron's sceptre") || w.startsWith("Accursed sceptre") : type == AttackType.RANGED
			? w.startsWith("Craw's bow") || w.startsWith("Webweaver bow")
			: w.startsWith("Viggora's chainmace") || w.startsWith("Ursine chainmace"));
		return matches && inWilderness() ? symmetric(1.5) : NONE;
	}

	/**
	 * Leafy monsters are immune to everything but leaf-bladed weapons, broad
	 * ammo and magic dart, so anything else zeroes the damage. Only the
	 * leaf-bladed battleaxe carries a bonus on top.
	 */
	// T-182: the ammo a bow or crossbow fires, its own slot's or the quiver's; the ammo slot's for anything else.
	private static String firedAmmoName(Loadout gear)
	{
		final String weapon = gear.name(WEAPON);
		final String w = weapon == null ? "" : weapon.toLowerCase();
		return !w.contains("bow") ? gear.name(net.runelite.api.EquipmentInventorySlot.AMMO)
			: gear.firedAmmoName(w.contains("crossbow") ? WeaponCategory.CROSSBOW : WeaponCategory.BOW);
	}

	private static GearBonus leafyBonus(AttackType type, MonsterStats npc, Spell spell, Loadout gear)
	{
		if (npc == null || !npc.hasAttribute("leafy"))
		{
			return NONE;
		}
		final boolean hurts;
		if (type == AttackType.MAGIC)
		{
			hurts = spell == Spell.MAGIC_DART;
		}
		else if (type == AttackType.RANGED)
		{
			// Broad ammo only.
			final String ammo = firedAmmoName(gear);
			hurts = ammo != null && ammo.toLowerCase().contains("broad");
		}
		else
		{
			final String weapon = gear.name(WEAPON);
			hurts = weapon != null && weapon.startsWith("Leaf-bladed");
			// The battleaxe's +17.5% damage.
			if ("Leaf-bladed battleaxe".equals(weapon))
			{
				return of(1.0, 1.175);
			}
		}
		return hurts ? NONE : symmetric(0.0);
	}

	/**
	 * Vampyrebane weapons. The monster data tags vampyres by tier rather than
	 * with one "vampyre" tag, and the tier decides what can hurt them:
	 * blisterwood works on all three, the ivandis flail only up to tier 2.
	 */
	private static GearBonus vampyreBaneBonus(AttackType type, MonsterStats npc, Loadout gear)
	{
		final String weapon = gear.name(WEAPON);
		if (npc == null || !type.isMelee() || weapon == null)
		{
			return NONE;
		}
		final boolean tier3 = npc.hasAttribute("vampyre3");
		if (!tier3 && !npc.hasAttribute("vampyre1") && !npc.hasAttribute("vampyre2"))
		{
			return NONE;
		}
		return weapon.startsWith("Blisterwood flail") ? of(1.05, 1.25) : weapon.startsWith("Blisterwood sickle")
			? of(1.05, 1.15) : weapon.startsWith("Ivandis flail") && !tier3 ? of(1.0, 1.20) : NONE;
	}


	/**
	 * Chinchompa accuracy depends on distance: each fuse length is at its best
	 * in one band and worse in the others.
	 */
	private GearBonus chinchompaBonus(AttackStyle style, Loadout gear)
	{
		final String weapon = gear.name(WEAPON);
		final int distance = style.getAttackType() != AttackType.RANGED || weapon == null
			|| !weapon.toLowerCase().contains("chinchompa") ? -1 : targetDistance();
		if (distance < 0)
		{
			return NONE;
		}
		// Each fuse is accurate at its own range: short (accurate), medium (rapid), long (longrange).
		final int band = distance <= 3 ? 0 : distance <= 6 ? 1 : 2;
		final int fuse = style.getCombatStyle() == CombatStyle.ACCURATE ? 0
			: style.getCombatStyle() == CombatStyle.RAPID ? 1 : 2;
		return of(band == fuse ? 1.0 : Math.abs(band - fuse) == 1 ? 0.75 : 0.5, 1.0);
	}

	/** Tiles between the player and whatever they are attacking, or -1 if nothing. */
	private int targetDistance()
	{
		final Player player = client.getLocalPlayer();
		final Actor target = player == null ? null : player.getInteracting();
		return target == null ? -1 : player.getWorldLocation().distanceTo(target.getWorldLocation());
	}

	/**
	 * Extra magic damage from Virtus casting Ancient Magicks: 3% per piece on
	 * top of the 2% each carries as a plain stat, so a full set is 15% not 6%.
	 */
	double virtusAncientDamagePercent(Loadout gear, Spell spell)
	{
		if (spell == null || spell.getSpellbook() != Spellbook.ANCIENT || gear == null)
		{
			return 0.0;
		}
		return (either(gear.id(HEAD), ItemID.VIRTUS_MASK, ItemID.VIRTUS_MASK_ORNAMENT) ? 3.0 : 0)
			+ (either(gear.id(BODY), ItemID.VIRTUS_TOP, ItemID.VIRTUS_TOP_ORNAMENT) ? 3.0 : 0)
			+ (either(gear.id(LEGS), ItemID.VIRTUS_LEGS, ItemID.VIRTUS_LEGS_ORNAMENT) ? 3.0 : 0);
	}

	private static boolean either(int worn, int a, int b)
	{
		return worn == a || worn == b;
	}

	/**
	 * Tumeken's Shadow multiplies the magic accuracy and damage of the rest of
	 * the loadout, by 3 normally and 4 inside the Tombs. 1 when not equipped.
	 */
	int shadowMultiplier(Loadout gear)
	{
		return gear == null || !either(gear.id(WEAPON), ItemID.TUMEKENS_SHADOW, ItemID.DEADMAN_BLIGHTED_TUMEKENS_SHADOW) ? 1
			: inTombsOfAmascut() ? 4 : 3;
	}

	boolean inChambersOfXeric()
	{
		return client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON) == 1;
	}

	/**
	 * Whether the player is in a Tombs of Amascut raid, from the party status
	 * varbit rather than the raid level: the level is never cleared on leaving,
	 * so reading it scaled every NPC in the game once a raid had been done. This
	 * also reads set in the lobby, which is harmless.
	 */

	// ---- magic (T-026) ---------------------------------------------------------------------------------------------

	private static final Set<Integer> SARADOMIN_CAPES = GameData.idSet(SETS, "saradominCapes");
	private static final Set<Integer> GUTHIX_CAPES = GameData.idSet(SETS, "guthixCapes");
	private static final Set<Integer> ZAMORAK_CAPES = GameData.idSet(SETS, "zamorakCapes");

	/**
	 * Whether this cape lets Charge empower this god spell: "The respective god
	 * cape must be worn" (wiki, Charge) - the cape, its imbued version or the god
	 * max cape.
	 */
	static boolean chargeCapeFits(Spell spell, int cape)
	{
		return (spell == Spell.SARADOMIN_STRIKE ? SARADOMIN_CAPES : spell == Spell.CLAWS_OF_GUTHIX ? GUTHIX_CAPES
			: spell == Spell.FLAMES_OF_ZAMORAK ? ZAMORAK_CAPES : Collections.<Integer>emptySet()).contains(cape);
	}

	/**
	 * What the gear, the buffs and the target put into a magic attack's damage,
	 * each in its place in the wiki's formula ({@link MagicDamage}), with a reason
	 * for each one that applied, for the debug log. The caller has filled in the
	 * base, the worn magic damage, virtus, the prayer and elemental weakness.
	 *
	 * @param spell the spell being cast, or null for a powered staff's own attack
	 */
	List<String> fillMagic(MagicDamage m, Loadout gear, MonsterStats npc, int npcId, Spell spell, boolean onSlayerTask)
	{
		final List<String> why = new ArrayList<>();
		if (gear == null)
		{
			return why;
		}
		final int weapon = gear.id(WEAPON);
		final boolean standard = spell != null && spell.getSpellbook() == Spellbook.STANDARD;
		final String element = spell == null ? null : spell.element();
		if (spell != null && spell.isBolt() && gear.id(GLOVES) == ItemID.GAUNTLETS_OF_CHAOS)
		{
			m.flat += 3;
			why.add("chaos gauntlets +3 (bolt spell)");
		}
		// "added before magic damage and elemental weakness modifiers are applied" (wiki, Amulet of fire), as the chaos
		// gauntlets' +3 is (T-087: Eric's Maggot King kills, whose Twinflame first hits reached 48 against the 45 the
		// plugin had as their max).
		if (elementalAmuletFits(gear.id(AMULET), element))
		{
			m.flat += 2;
			why.add(gear.id(AMULET) == ItemID.ELEMENTAL_AMULET
				? "elemental amulet +2 (" + element + " spell)" : "amulet of " + element + " +2");
		}
		if (spell != null && spell.isGodSpell())
		{
			final boolean fits = charge.isUp() && chargeCapeFits(spell, gear.id(CAPE));
			m.flat += fits ? 10 : 0;
			why.add(!charge.isUp() ? "Charge down: god spell at its usual max"
				: fits ? "Charge +10 (up, matching god cape)" : "Charge up but no matching god cape: no bonus");
		}
		// The slayer helm only counts without salve or avarice against what they work on (wiki, Maximum magic hit).
		final GearBonus salve = salveBonus(AttackType.MAGIC, npc, gear);
		final int salvePercent = (int) Math.round((salve.getDamage() - 1.0) * 100);
		if (!salve.isNone())
		{
			m.percent += salvePercent;
			why.add("salve +" + salvePercent + "% (undead, added to magic damage)");
		}
		else if (avarice(npc, gear))
		{
			m.percent += 20;
			why.add("amulet of avarice +20% (revenant, added to magic damage; Forinthry surge not modelled)");
		}
		else if (!blackMaskBonus(AttackType.MAGIC, gear, onSlayerTask).isNone())
		{
			m.slayerPercent = 15;
			why.add("slayer helm (i) +15% (on task)");
		}
		if (voidTier(AttackType.MAGIC, gear) == VOID_ELITE)
		{
			m.percent += 5;
			why.add("elite void +5% (added to magic damage)");
		}
		if (standard && SMOKE_STAVES.contains(weapon))
		{
			m.percent += 10;
			why.add("smoke staff +10% (standard spellbook)");
		}
		if (standard && weapon == ItemID.TWINFLAME_STAFF)
		{
			m.percent += 10;
			why.add("twinflame staff +10% (standard spellbook)");
			m.twinflame = spell.twinflameFiresTwice();
			if (m.twinflame)
			{
				why.add("twinflame second hit, 40% of the first (bolt, blast or wave)");
			}
		}
		final int offHand = gear.id(SHIELD);
		m.tomePercent = tomePercent(spell, offHand);
		if (m.tomePercent > 0)
		{
			why.add("tome +" + m.tomePercent + "% (charged, " + element + " spell)");
		}
		final boolean searing = Boolean.TRUE.equals(tomeSearing)
			&& (offHand == ItemID.TOME_OF_FIRE || offHand == ItemID.BR_TOME_OF_FIRE);
		if ("fire".equals(element) && (carriesSunfireRunes() || searing))
		{
			m.tenthMinimum = true;
			why.add("min hit 10% of the max before the tome (" + (searing ? "searing pages" : "sunfire runes") + ")");
		}
		if (spell != null && spell.isDemonbane() && npc != null && npc.hasAttribute("demon"))
		{
			final boolean purging = isPurgingStaff(weapon);
			m.markPercent = markDamagePercent(mark.isUp(), purging);
			m.effectivenessPercent = demonbaneEffectiveness(npcId, npc.getName());
			final GearBonus accuracy = scaleByDemonbaneEffectiveness(demonbaneSpellAccuracy(mark.isUp(), purging),
				m.effectivenessPercent);
			why.add(String.format("demonbane: mark %s, %s, accuracy %+.0f%%, damage %+d%% on the roll%s",
				mark.isUp() ? "UP" : "down", purging ? "purging staff" : "no purging staff",
				(accuracy.getAccuracy() - 1.0) * 100, m.markPercent * m.effectivenessPercent / 100,
				m.effectivenessPercent == 100 ? "" : " (" + m.effectivenessPercent + "% effective)"));
		}
		if (spell == Spell.MAGIC_DART && weapon == ItemID.SLAYER_STAFF_ENCHANTED)
		{
			why.add(onSlayerTask ? "slayer's staff (e) on task: Magic Dart max floor(Magic / 6) + 13"
				: "slayer's staff (e) off task: the ordinary Magic Dart");
		}
		m.ahrims = startsWith(gear.name(AMULET), "Amulet of the damned") && startsWith(gear.name(WEAPON), "Ahrim's staff")
			&& startsWith(gear.name(HEAD), "Ahrim's hood") && startsWith(gear.name(BODY), "Ahrim's robetop")
			&& startsWith(gear.name(LEGS), "Ahrim's robeskirt");
		if (m.ahrims)
		{
			why.add("ahrim's + damned: 25% chance of +30%");
		}
		return why;
	}

	/**
	 * Whether this amulet adds +2 to a spell of this element (T-087; OSRS Wiki,
	 * Amulet of fire and Elemental amulet, read 2026-10-29: each of the four adds
	 * "+2 max hit" to its element's spells; the elemental amulet "combines the
	 * effects of all four").
	 */
	static boolean elementalAmuletFits(int amulet, String element)
	{
		return element != null && (amulet == ItemID.ELEMENTAL_AMULET || (amulet == ItemID.AMULET_OF_FIRE ? "fire"
			: amulet == ItemID.AMULET_OF_WATER ? "water" : amulet == ItemID.AMULET_OF_EARTH ? "earth"
			: amulet == ItemID.AMULET_OF_AIR ? "air" : "").equals(element));
	}

	/**
	 * Whether sunfire runes are on hand: in the inventory, or in a rune pouch
	 * carried there. "Any successful hit with offensive fire spells will deal a
	 * minimum of 10% of the player's max hit", and they are used even with an
	 * infinite fire source equipped (wiki, Sunfire rune). The pouch is read from
	 * its varbits, mapped to items by the game's own enum as RuneLite's rune pouch
	 * overlay does; that a pouched rune counts is an inference, as it is how the
	 * game pays for any spell.
	 */
	boolean carriesSunfireRunes()
	{
		final ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory == null)
		{
			return false;
		}
		boolean pouch = false;
		for (Item item : inventory.getItems())
		{
			final int id = item == null ? -1 : item.getId();
			if (id == ItemID.SUNFIRERUNE)
			{
				return true;
			}
			pouch |= id == ItemID.BH_RUNE_POUCH || id == ItemID.BH_RUNE_POUCH_TROUVER
				|| id == ItemID.DIVINE_RUNE_POUCH || id == ItemID.DIVINE_RUNE_POUCH_TROUVER;
		}
		if (!pouch)
		{
			return false;
		}
		final EnumComposition runes = client.getEnum(EnumID.RUNEPOUCH_RUNE);
		if (runes == null)
		{
			return false;
		}
		for (int[] slot : POUCH_SLOTS)
		{
			final int type = client.getVarbitValue(slot[0]);
			if (type > 0 && client.getVarbitValue(slot[1]) > 0 && runes.getIntValue(type) == ItemID.SUNFIRERUNE)
			{
				return true;
			}
		}
		return false;
	}

	private static final int[][] POUCH_SLOTS = {
		{VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_QUANTITY_1},
		{VarbitID.RUNE_POUCH_TYPE_2, VarbitID.RUNE_POUCH_QUANTITY_2},
		{VarbitID.RUNE_POUCH_TYPE_3, VarbitID.RUNE_POUCH_QUANTITY_3},
		{VarbitID.RUNE_POUCH_TYPE_4, VarbitID.RUNE_POUCH_QUANTITY_4},
		{VarbitID.RUNE_POUCH_TYPE_5, VarbitID.RUNE_POUCH_QUANTITY_5},
		{VarbitID.RUNE_POUCH_TYPE_6, VarbitID.RUNE_POUCH_QUANTITY_6},
	};

	// ---- Mark of Darkness and Charge, from their messages (T-026) -------------------------------------------------

	/** Charge lasts seven minutes (wiki, Charge). */
	static final int CHARGE_TICKS = 700;
	/** The Mark's warning comes this many ticks before it ends (wiki, Mark of Darkness). */
	static final int MARK_WARNING_TICKS = 10;

	/**
	 * How long Mark of Darkness lasts: {@code Y x 3} ticks for a base Magic level
	 * of Y, five times that when cast with a purging staff equipped (wiki: 2:58 at
	 * 99, 14:51 with the staff). Switching weapons afterwards keeps the duration.
	 */
	static int markDurationTicks(int baseMagic, boolean purgingStaff)
	{
		return baseMagic * 3 * (purgingStaff ? 5 : 1);
	}

	/**
	 * A game message, read for the Mark, Charge and the tome's pages. Returns the
	 * line to log, or null when it said nothing about them. The messages are the
	 * wiki's (Mark of Darkness, Charge); the tome's Check wording is not in it and
	 * is matched loosely (any message naming searing or burnt pages and a tome),
	 * which is a guess until a log shows the real text.
	 */
	String onGameMessage(String raw, int tick)
	{
		if (raw == null)
		{
			return null;
		}
		final String message = plainText(raw);
		if (message.contains("You have placed a Mark of Darkness upon yourself"))
		{
			markMessageTick = tick;
			final boolean purging = wearsPurgingStaff();
			final int baseMagic = client.getRealSkillLevel(Skill.MAGIC);
			return mark.cast(tick, markDurationTicks(baseMagic, purging),
				(purging ? "purging staff, x5" : "no purging staff") + ", base Magic " + baseMagic + "; from the message");
		}
		if (message.contains("Your Mark of Darkness is about to run out"))
		{
			return mark.warned(tick, MARK_WARNING_TICKS);
		}
		if (message.contains("Your Mark of Darkness has faded away"))
		{
			return mark.faded(tick);
		}
		if (message.contains("You feel charged with magic power"))
		{
			return charge.cast(tick, CHARGE_TICKS, "from the message");
		}
		if (message.contains("Your magical charge fades away"))
		{
			return charge.faded(tick);
		}
		final String lower = message.toLowerCase(Locale.ROOT);
		if (lower.contains("tome") && (lower.contains("searing page") || lower.contains("burnt page")))
		{
			tomeSearing = lower.contains("searing page");
			return "TOME pages: " + (tomeSearing ? "searing" : "burnt") + ", from \"" + message + "\"";
		}
		return null;
	}

	// T-140: the game's colour tokens, which aren't <tags>: the Mark's message came as "@mes_hl_pur@You have placed a Mark
	// of Darkness upon yourself.</col>" (Eric's 19:06 log, [118]), and Text.removeTags leaves the token in.
	private static final java.util.regex.Pattern COLOUR_TOKEN = java.util.regex.Pattern.compile("@[A-Za-z0-9_]+@");

	/**
	 * T-140: a chat message as its text: tags and the game's {@code @...@} colour tokens out. The messages are then matched
	 * wherever they sit in it, as RuneLite's Timers & Buffs does with {@code endsWith}.
	 */
	static String plainText(String message)
	{
		return COLOUR_TOKEN.matcher(message.replaceAll("<[^>]*>", "")).replaceAll("").trim();
	}

	/** Each tick: a buff whose fade was never shown is let go once its duration is well past. */
	List<String> tickBuffs(int tick)
	{
		final List<String> lines = new ArrayList<>(2);
		addIfNotNull(lines, mark.tick(tick));
		addIfNotNull(lines, charge.tick(tick));
		return lines;
	}

	/** A login, a hop or a restart: neither buff can be known, so both are assumed down until seen again. */
	List<String> resetBuffs(String why)
	{
		final List<String> lines = new ArrayList<>(2);
		addIfNotNull(lines, mark.reset(why));
		addIfNotNull(lines, charge.reset(why));
		return lines;
	}

	private static void addIfNotNull(List<String> lines, String line)
	{
		if (line != null)
		{
			lines.add(line);
		}
	}

	boolean hasMarkOfDarkness()
	{
		return mark.isUp();
	}

	// T-139: the tick the Mark's own message was last seen, so the fallback doesn't take the same cast again.
	private int markMessageTick = Integer.MIN_VALUE;

	/** T-139: whether a purging staff is worn now: kept with a cast on its tick, as the Mark's x5 is the cast's. */
	boolean wearsPurgingStaff()
	{
		final ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		final Item item = worn == null ? null : worn.getItem(WEAPON.getSlotIdx());
		return item != null && isPurgingStaff(item.getId());
	}

	// T-135, T-139: a cast tick whose Magic may hold the Mark's 70, waiting a tick for a thrall to spawn: its Magic,
	// whether a thrall spawned on it, and whether a purging staff was worn on it.
	private int markCastTick = Integer.MIN_VALUE;
	private int markCastMagic;
	private boolean markCastSpawn;
	private boolean markCastPurging;

	/**
	 * T-135, T-139: the Mark of Darkness from its cast's experience when no message said so, at each tick's close.
	 * A cast tick whose Magic may hold the Mark's 70 waits a tick. At T+1's close, a thrall spawned for it on T, or on
	 * T+1 with no thrall cast of its own (a guess: a thrall spawning a tick late), and {@link XpLedger#markBeside} says
	 * whether the 70 was the Mark: a lone 70 with no thrall; a 158 that raised one, a Greater thrall and the Mark.
	 *
	 * @param castMagic the Magic this tick's casts paid ({@link XpLedger#castMagic})
	 * @param castNote this tick's cast line ({@link XpLedger#castNote}), for its own thrall cast
	 * @param thrallSpawned whether a thrall spawned on this tick
	 * @return the MARK line, or null when nothing changed
	 */
	String markFromCasts(int tick, int castMagic, String castNote, boolean thrallSpawned)
	{
		String line = null;
		if (markCastTick == tick - 1)
		{
			final boolean ownThrall = castNote != null && castNote.contains("thrall");
			final String beside = XpLedger.markBeside(markCastMagic, markCastSpawn || thrallSpawned && !ownThrall);
			if (beside != null)
			{
				line = markFromCast(markCastTick, tick, markCastPurging, markCastMagic, beside);
			}
			markCastTick = Integer.MIN_VALUE;
		}
		if (castMagic > 0 && (XpLedger.markBeside(castMagic, false) != null
			|| XpLedger.markBeside(castMagic, true) != null))
		{
			markCastTick = tick;
			markCastMagic = castMagic;
			markCastSpawn = thrallSpawned;
			markCastPurging = wearsPurgingStaff();
		}
		return line;
	}

	/**
	 * T-135: the Mark of Darkness read from its cast's experience when no message said so (see the plugin's
	 * {@code inferMark} and {@link XpLedger#markBeside}). The message is the better signal (its duration starts on
	 * its tick); this is the fallback.
	 *
	 * <p>T-139: a recast while the Mark is up refreshes it, as the message's path does (Eric's 18:00 log: the +158 at
	 * [1799] kept it up past the [734] cast's end, his staff hitting up to 60 on Yama after it). Only a cast the
	 * message already took is left alone. The x5 is the purging staff's on the cast's tick, {@code purgingOnCast}:
	 * the wiki has the staff "equipped" as the Mark is cast, and switching afterwards keeps the duration (the 18:30
	 * log: the staff at [84], the Emberlight by [85], the Mark still up at [449]).
	 *
	 * @param magic the cast's Magic, for the line
	 * @param beside what else the tick cast ("" when the Mark alone), for the line
	 */
	String markFromCast(int castTick, int tick, boolean purgingOnCast, int magic, String beside)
	{
		if (markMessageTick >= castTick && markMessageTick <= tick)
		{
			return null;
		}
		final int baseMagic = client.getRealSkillLevel(Skill.MAGIC);
		final String from = beside == null || beside.isEmpty()
			? "from the +" + magic + " Magic cast on tick " + castTick + " with no thrall"
			: "from a +" + magic + " drop on tick " + castTick + ", " + beside + " + the Mark";
		final String line = mark.cast(castTick, markDurationTicks(baseMagic, purgingOnCast),
			(purgingOnCast ? "purging staff on the cast's tick, x5" : "no purging staff on the cast's tick")
				+ ", base Magic " + baseMagic + "; " + from + ": no message seen");
		mark.tick(tick);
		return line;
	}

	/** Mark of Darkness and Charge in a few words, for the SETUP line. */
	String describeBuffs()
	{
		return "mark of darkness " + mark.describe() + "; charge " + charge.describe();
	}


	boolean inTombsOfAmascut()
	{
		return client.getVarbitValue(VarbitID.TOA_CLIENT_PARTYSTATUS) > 0;
	}

	/** The raid level, or 0 when the Tombs are not actually being fought. */
	int tombsRaidLevel()
	{
		return inTombsOfAmascut() ? client.getVarbitValue(VarbitID.TOA_CLIENT_RAID_LEVEL) : 0;
	}

	private boolean inWilderness()
	{
		return client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) == 1;
	}

	private static boolean startsWith(String name, String prefix)
	{
		return name != null && name.startsWith(prefix);
	}
}
