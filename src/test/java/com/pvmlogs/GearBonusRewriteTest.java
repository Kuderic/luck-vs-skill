package com.pvmlogs;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-243: GearBonusCalc was rewritten shorter. Against the copy of the code before it ({@link GearBonusCalcOld}), on
 * random gear, targets, styles, spells, buffs and client state, every figure it gives is the same.
 */
public class GearBonusRewriteTest
{
	private static final EquipmentInventorySlot[] SLOTS = {EquipmentInventorySlot.HEAD, EquipmentInventorySlot.CAPE,
		EquipmentInventorySlot.AMULET, EquipmentInventorySlot.WEAPON, EquipmentInventorySlot.BODY,
		EquipmentInventorySlot.SHIELD, EquipmentInventorySlot.LEGS, EquipmentInventorySlot.GLOVES,
		EquipmentInventorySlot.AMMO};
	private static final String[] NAMES = {"Salve amulet", "Salve amulet (e)", "Salve amulet(i)", "Salve amulet(ei)",
		"Black mask", "Black mask (i)", "Slayer helmet", "Slayer helmet (i)", "Void knight top", "Void knight robe",
		"Elite void top", "Elite void robe", "Void knight gloves", "Void melee helm", "Void ranger helm",
		"Void mage helm", "Dharok's helm", "Dharok's platebody", "Dharok's platelegs", "Dharok's greataxe",
		"Amulet of avarice", "Amulet of the damned", "Ahrim's staff", "Ahrim's hood", "Ahrim's robetop",
		"Ahrim's robeskirt", "Thammaron's sceptre", "Accursed sceptre", "Craw's bow", "Webweaver bow",
		"Viggora's chainmace", "Ursine chainmace", "Leaf-bladed battleaxe", "Leaf-bladed sword", "Blisterwood flail",
		"Blisterwood sickle", "Ivandis flail", "Red chinchompa", "Black chinchompa", "Chinchompa", "Rune crossbow",
		"Magic shortbow", "Broad bolts", "Amethyst broad bolts", "Broad arrows", "Dragon arrow", "Abyssal whip"};
	private static final String[] ATTRIBUTES = {"undead", "dragon", "demon", "kalphite", "leafy", "vampyre1",
		"vampyre2", "vampyre3", "golem"};
	private static final String[] NPC_NAMES = {"Revenant dragon", "Duke Sucellus", "Abyssal Sire", "Vorkath", "Boss",
		"Ice demon"};
	private static final String[] MESSAGES = {"You have placed a Mark of Darkness upon yourself.",
		"Your Mark of Darkness is about to run out.", "Your Mark of Darkness has faded away.",
		"You feel charged with magic power.", "Your magical charge fades away.",
		"Your tome of fire is now using searing pages.", "Your tome of fire is now using burnt pages."};

	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Integer, Item[]> containers = new HashMap<>();
	private final int[] skills = new int[3];
	private Player player;

	@Test
	public void everyFigureIsTheOldOne() throws Exception
	{
		final List<Integer> ids = new ArrayList<>();
		for (Field f : ItemID.class.getFields())
		{
			if (Arrays.asList("AMULET_OF_AIR", "AMULET_OF_EARTH", "AMULET_OF_FIRE", "AMULET_OF_WATER", "BARRONITE_MACE",
				"BARRONITE_MACE_TROUVER", "BR_INQUISITORS_BODY", "BR_INQUISITORS_HELM", "BR_INQUISITORS_SKIRT",
				"BR_PURGING_STAFF", "BR_TOME_OF_FIRE", "DEADMAN_BLIGHTED_TUMEKENS_SHADOW", "DEADMAN_BLIGHTED_TWISTED_BOW",
				"DRAGONHUNTER_LANCE", "DRAGONHUNTER_WAND", "ELEMENTAL_AMULET", "GAUNTLETS_OF_CHAOS", "GRANITE_HAMMER",
				"INQUISITORS_BODY", "INQUISITORS_HELM", "INQUISITORS_SKIRT", "JEWL_BESERKER_NECKLACE",
				"JEWL_BESERKER_NECKLACE_ORNAMENT", "KERIS_PARTISAN_AMASCUT", "KERIS_PARTISAN_BREACH", "OBSIDIAN_HELMET",
				"OBSIDIAN_PLATEBODY", "OBSIDIAN_PLATELEGS", "PURGING_STAFF", "SCORCHING_BOW", "SLAYER_STAFF_ENCHANTED",
				"TOME_OF_EARTH", "TOME_OF_FIRE", "TOME_OF_WATER", "TUMEKENS_SHADOW", "TWINFLAME_STAFF", "TWISTED_BOW",
				"VIRTUS_LEGS", "VIRTUS_LEGS_ORNAMENT", "VIRTUS_MASK", "VIRTUS_MASK_ORNAMENT", "VIRTUS_TOP",
				"VIRTUS_TOP_ORNAMENT").contains(f.getName()))
			{
				ids.add(f.getInt(null));
			}
		}
		for (String set : new String[]{"crystalBows", "crystalHelms", "crystalBodies", "crystalLegs", "saradominCapes",
			"guthixCapes", "zamorakCapes", "smokeStaves", "keris", "dragonHunterCrossbows", "obsidianWeapons"})
		{
			ids.addAll(GameData.idSet("gear-sets.json", set));
		}
		for (com.google.gson.JsonElement e : GameData.array("gear-sets.json", "demonbaneMelee"))
		{
			for (int id : GameData.ids(e.getAsJsonObject(), "items"))
			{
				ids.add(id);
			}
		}
		final List<Integer> npcIds = new ArrayList<>(Arrays.asList(1, 2, 3, 12191));
		for (com.google.gson.JsonElement e : GameData.array("gear-sets.json", "demonbaneEffectiveness"))
		{
			for (int id : GameData.ids(e.getAsJsonObject(), "npcs"))
			{
				npcIds.add(id);
			}
		}
		final Map<Integer, String> names = new HashMap<>();
		for (int i = 0; i < NAMES.length; i++)
		{
			names.put(2_000_000 + i, NAMES[i]);
			ids.add(2_000_000 + i);
		}
		final List<AttackStyle> styles = new ArrayList<>();
		for (AttackType type : AttackType.values())
		{
			for (CombatStyle stance : CombatStyle.values())
			{
				styles.add(new AttackStyle(0, "", type, stance));
			}
		}
		final List<Spell> spells = new ArrayList<>(Arrays.asList(Spell.values()));
		spells.add(null);

		final Client client = client();
		final GearBonusCalc now = new GearBonusCalc(client);
		final GearBonusCalcOld old = new GearBonusCalcOld(client);
		final Random random = new Random(243);
		for (int n = 0; n < 60_000; n++)
		{
			final String at = "case " + n;
			varbits.clear();
			varbits.put(VarbitID.INSIDE_WILDERNESS, random.nextInt(2));
			varbits.put(VarbitID.RAIDS_CLIENT_INDUNGEON, random.nextInt(2));
			varbits.put(VarbitID.TOA_CLIENT_PARTYSTATUS, random.nextInt(2));
			varbits.put(VarbitID.TOA_CLIENT_RAID_LEVEL, random.nextInt(600));
			skills[0] = 1 + random.nextInt(99);
			skills[1] = random.nextInt(skills[0] + 1);
			skills[2] = 1 + random.nextInt(99);
			player = random.nextInt(4) == 0 ? null : player(random.nextInt(4) == 0 ? -1 : random.nextInt(12));
			containers.clear();
			containers.put(InventoryID.INV, random.nextBoolean() ? new Item[]{new Item(ItemID.SUNFIRERUNE, 5)}
				: new Item[]{new Item(ItemID.DIVINE_RUNE_POUCH, 1), null});
			Loadout gear = Loadout.named(id -> names.getOrDefault(id, "Item " + id));
			final Item[] worn = new Item[14];
			for (EquipmentInventorySlot slot : SLOTS)
			{
				if (random.nextInt(3) != 0)
				{
					final int id = ids.get(random.nextInt(ids.size()));
					gear = gear.with(slot, id);
					worn[slot.getSlotIdx()] = new Item(id, 1);
				}
			}
			containers.put(InventoryID.WORN, worn);
			if (random.nextInt(3) == 0)
			{
				final String message = MESSAGES[random.nextInt(MESSAGES.length)];
				final int tick = n * 10;
				// T-256: the new code says whether a buff changed where the old said how, in a log line.
				assertEquals(at, old.onGameMessage(message, tick) != null, now.onGameMessage(message, tick));
				assertEquals(at, !old.tickBuffs(tick + 1).isEmpty(), now.tickBuffs(tick + 1));
			}
			final Set<String> attributes = new HashSet<>();
			for (String a : ATTRIBUTES)
			{
				if (random.nextInt(4) == 0)
				{
					attributes.add(a);
				}
			}
			final MonsterStatsProvider.MonsterStats npc = random.nextInt(8) == 0 ? null
				: new MonsterStatsProvider.MonsterStats(NPC_NAMES[random.nextInt(NPC_NAMES.length)], 3, 500, 200,
				random.nextInt(450), random.nextInt(450), 0, 0, 0, 0, 0, null, 0, attributes, 1.0);
			final int npcId = npcIds.get(random.nextInt(npcIds.size()));
			final AttackStyle style = styles.get(random.nextInt(styles.size()));
			final Spell spell = spells.get(random.nextInt(spells.size()));
			final boolean onTask = random.nextBoolean();

			final GearBonus a = old.compute(gear, style, npc, npcId, spell, onTask);
			final GearBonus b = now.compute(gear, style, npc, npcId, spell, onTask);
			assertEquals(at, a.getAccuracy(), b.getAccuracy(), 0);
			assertEquals(at, a.getDamage(), b.getDamage(), 0);
			assertEquals(at, a.getExpectedDamage(), b.getExpectedDamage(), 0);

			final MagicDamage ma = new MagicDamage();
			final MagicDamage mb = new MagicDamage();
			old.fillMagic(ma, gear, npc, npcId, spell, onTask);
			now.fillMagic(mb, gear, npc, npcId, spell, onTask);
			for (Field f : MagicDamage.class.getDeclaredFields())
			{
				if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()))
				{
					f.setAccessible(true);
					assertEquals(at + " " + f.getName(), f.get(ma), f.get(mb));
				}
			}
			assertEquals(at, old.virtusAncientDamagePercent(gear, spell), now.virtusAncientDamagePercent(gear, spell), 0);
			assertEquals(at, old.shadowMultiplier(gear), now.shadowMultiplier(gear));
			assertEquals(at, old.carriesSunfireRunes(), now.carriesSunfireRunes());
			assertEquals(at, old.wearsPurgingStaff(), now.wearsPurgingStaff());
			assertEquals(at, old.tombsRaidLevel(), now.tombsRaidLevel());
			// T-256: each buff's state and end, which the old code gave only in its SETUP text.
			final String[] buffs = old.describeBuffs().split("; charge ");
			assertEquals(at, buffs[0].startsWith("mark of darkness UP"), now.mark.isUp());
			assertEquals(at, buffs[1].startsWith("UP"), now.charge.isUp());
			assertTrue(at, !now.mark.isUp() || buffs[0].endsWith("ends tick " + ShortForms.endTick(now.mark) + ")"));
			assertTrue(at, !now.charge.isUp() || buffs[1].endsWith("ends tick " + ShortForms.endTick(now.charge) + ")"));
			assertEquals(at, GearBonusCalcOld.voidTier(style.getAttackType(), gear),
				GearBonusCalc.voidTier(style.getAttackType(), gear));
			assertEquals(at, Arrays.toString(GearBonusCalcOld.golembane(style.getAttackType(), npc,
				gear.id(EquipmentInventorySlot.WEAPON))), Arrays.toString(GearBonusCalc.golembane(style.getAttackType(),
				npc, gear.id(EquipmentInventorySlot.WEAPON))));
			final GearBonus wa = GearBonusCalcOld.demonbaneWeapon(style.getAttackType(), gear.id(EquipmentInventorySlot.WEAPON));
			final GearBonus wb = GearBonusCalc.demonbaneWeapon(style.getAttackType(), gear.id(EquipmentInventorySlot.WEAPON));
			assertEquals(at, wa.getAccuracy(), wb.getAccuracy(), 0);
			assertEquals(at, wa.getDamage(), wb.getDamage(), 0);
			assertEquals(at, GearBonusCalcOld.tomePercent(spell, gear.id(EquipmentInventorySlot.SHIELD)),
				GearBonusCalc.tomePercent(spell, gear.id(EquipmentInventorySlot.SHIELD)));
			assertEquals(at, GearBonusCalcOld.elementalAmuletFits(gear.id(EquipmentInventorySlot.AMULET),
				spell == null ? null : spell.element()), GearBonusCalc.elementalAmuletFits(
				gear.id(EquipmentInventorySlot.AMULET), spell == null ? null : spell.element()));
			final GearBonus ca = GearBonusCalcOld.crystalBonus(gear);
			final GearBonus cb = GearBonusCalc.crystalBonus(gear);
			assertEquals(at, ca.getAccuracy(), cb.getAccuracy(), 0);
			assertEquals(at, ca.getDamage(), cb.getDamage(), 0);
		}
	}

	private Player player(int distance)
	{
		final Actor target = distance < 0 ? null : (Actor) Proxy.newProxyInstance(Actor.class.getClassLoader(),
			new Class<?>[]{Actor.class}, (proxy, method, args) ->
				"getWorldLocation".equals(method.getName()) ? new WorldPoint(3200 + distance, 3200, 0) : null);
		return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getWorldLocation":
						return new WorldPoint(3200, 3200, 0);
					case "getInteracting":
						return target;
					default:
						return method.getReturnType() == int.class ? 0 : method.getReturnType() == boolean.class ? false
							: null;
				}
			});
	}

	private Client client()
	{
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getVarbitValue":
						return varbits.getOrDefault((Integer) args[0], 0);
					case "getRealSkillLevel":
						return args[0] == Skill.HITPOINTS ? skills[0] : args[0] == Skill.MAGIC ? skills[2] : 1;
					case "getBoostedSkillLevel":
						return args[0] == Skill.HITPOINTS ? skills[1] : args[0] == Skill.MAGIC ? skills[2] : 1;
					case "getLocalPlayer":
						return player;
					case "getItemContainer":
						final Item[] items = containers.get((Integer) args[0]);
						return items == null ? null : container(items);
					default:
						break;
				}
				final Class<?> type = method.getReturnType();
				return type == int.class ? 0 : type == boolean.class ? false : type == long.class ? 0L : null;
			});
	}

	private static ItemContainer container(Item[] items)
	{
		return (ItemContainer) Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),
			new Class<?>[]{ItemContainer.class}, (proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getItems":
						return items;
					case "getItem":
						final int slot = (Integer) args[0];
						return slot < items.length ? items[slot] : null;
					default:
						return method.getReturnType() == int.class ? 0 : method.getReturnType() == boolean.class ? false
							: null;
				}
			});
	}
}
