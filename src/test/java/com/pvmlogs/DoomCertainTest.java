package com.pvmlogs;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemStats;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-282 (Eric, 2026-12-19: "Delve char phase doesnt realize I have 100% accuracy"). His log of 2026-12-16
 * ({@code pvm-debug-20261216-114609.log}, master {@code 9f65c14}, 44 Doom kills, read in place), each attack paired with
 * its hitsplat: thrown at her shield (14708) with a demonbane weapon, 260 of 260 landed; thrown at her burrowed form
 * (14709), 241 of 241, and 15 of 15 that landed after she turned back. Both editions scored them at the ordinary roll,
 * 0.76 to 0.79. The OSRS Wiki's Doom of Mokhaiotl/Strategies says the same: demonbane weapons on the shield "have 100%
 * accuracy", and while she burrows "all attacks made whilst charging are 100% accurate". Certain to land, the damage
 * roll as before (the landed hits average 22.2 and 24.1 there, against 25.3 on 14707). Judged on the form at the throw:
 * of 34 thrown at 14707 that landed on 14708, 31 landed, as 14707's roll expects.
 */
public class DoomCertainTest
{
	private static final Gson GSON = new Gson();

	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Integer, Item[]> containers = new HashMap<>();
	private final Map<Integer, ItemStats> itemStats = new HashMap<>();
	private final Map<Integer, String> itemNames = new HashMap<>();
	private final int magicLevel = 99;
	private int form = NpcID.DOM_BOSS;

	@Test
	public void herBurrowedFormIsCertainWithTheSameRoll() throws Exception
	{
		final CombatCalc calc = wielding(ItemID.SCORCHING_BOW, "Scorching bow");
		form = NpcID.DOM_BOSS;
		final double chance = calc.hitChance(form);
		final int max = calc.maxHit(form);
		assertTrue("chance " + chance, chance > 0.5 && chance < 1);
		assertTrue(max > 0);
		for (int certain : new int[]{NpcID.DOM_BOSS_BURROWED, NpcID.DOM_BOSS_SHIELDED})
		{
			form = certain;
			assertEquals(1.0, calc.hitChance(certain), 0);
			assertEquals(max, calc.maxHit(certain));
			// Each roll from 0 to the max at chance 1, a landed 0 pushed up to 1: the ordinary roll's mean over the chance.
			final DamageMoments ordinary = CombatCalc.ordinaryMoments(max, 1.0, 1, 10_000, true);
			assertEquals(ordinary.mean, calc.averageHit(certain), 1e-9);
			assertEquals(1.0, calc.shownLandChance(calc.hitChance(certain), certain), 0);
		}
		// 14707 as it was.
		form = NpcID.DOM_BOSS;
		assertEquals(chance, calc.hitChance(form), 0);
	}

	@Test
	public void herShieldStillTakesNothingFromAWeaponThatIsntDemonbane() throws Exception
	{
		final CombatCalc calc = wielding(ItemID.TWISTED_BOW, "Twisted bow");
		form = NpcID.DOM_BOSS_SHIELDED;
		assertEquals(0, calc.averageHit(form), 0);
		assertTrue(calc.hitChance(form) < 1);
		// Burrowed, any weapon is certain.
		form = NpcID.DOM_BOSS_BURROWED;
		assertEquals(1.0, calc.hitChance(form), 0);
		assertTrue(calc.averageHit(form) > 0);
	}

	@Test
	public void theRulesReachSpecialsAndSpellsAsTheWikiSays()
	{
		final BossRules rules = BossRules.load(GSON, null);
		final List<BossRules.ModifierRule> shield = on(rules, NpcID.DOM_BOSS_SHIELDED);
		// The Blazing blowpipe's special on the shield dealt 0 twice: the shield resists a special too.
		final List<BossRules.ModifierRule> pipe = ModifierTracker.forSpecials(
			ModifierTracker.forPlayer(shield, ItemID.TOXIC_BLOWPIPE, "THROWN", "RANGED", null));
		assertEquals(1, pipe.size());
		assertEquals("the shield resists", pipe.get(0).name);
		// A demonbane weapon's special on the shield is certain; a spell isn't judged there.
		final List<BossRules.ModifierRule> bow = ModifierTracker.forPlayer(shield, ItemID.SCORCHING_BOW, "BOW", "RANGED",
			null);
		assertEquals(1.0, ModifierTracker.accuracy(ModifierTracker.forSpecials(bow), 0.3), 0);
		assertTrue(ModifierTracker.forPlayer(shield, ItemID.SCORCHING_BOW, "POWERED_STAFF", "MAGIC", null).isEmpty());
		// Burrowed: every attack, a special and a spell included.
		final List<BossRules.ModifierRule> burrowed = on(rules, NpcID.DOM_BOSS_BURROWED);
		for (String[] attack : new String[][]{{"BOW", "RANGED"}, {"POWERED_STAFF", "MAGIC"}, {"SLASH_SWORD", "SLASH"}})
		{
			final List<BossRules.ModifierRule> mods = ModifierTracker.forPlayer(burrowed, ItemID.TWISTED_BOW, attack[0],
				attack[1], null);
			assertEquals(1.0, ModifierTracker.accuracy(mods, 0.3), 0);
			assertEquals(1.0, ModifierTracker.accuracy(ModifierTracker.forSpecials(mods), 0.3), 0);
		}
	}

	/** Her modifiers that name this form (the rules list them per boss; {@link DamageModifiers} picks by npc id). */
	private static List<BossRules.ModifierRule> on(BossRules rules, int npc)
	{
		final List<BossRules.ModifierRule> out = new ArrayList<>();
		for (BossRules.ModifierRule m : rules.forNpc(npc).damageModifiers.modifiers)
		{
			if (java.util.Arrays.stream(m.npcIds).anyMatch(id -> id == npc))
			{
				out.add(m);
			}
		}
		return out;
	}

	// ---- the world ----------------------------------------------------------------------------------------------------

	private CombatCalc wielding(int id, String name) throws Exception
	{
		itemNames.put(id, name);
		itemStats.put(id, new ItemStats(true, 1.0, 0, ItemEquipmentStats.builder()
			.slot(EquipmentInventorySlot.WEAPON.getSlotIdx()).isTwoHanded(true).arange(130).rstr(60).aspeed(4).build()));
		final Item[] worn = new Item[14];
		worn[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(id, 1);
		containers.put(InventoryID.WORN, worn);
		containers.put(InventoryID.INV, new Item[28]);
		varbits.put(VarbitID.COMBAT_WEAPON_CATEGORY, 3);
		final Client client = client();
		final BossRules rules = BossRules.load(GSON, null);
		final TargetHealth health = new TargetHealth();
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, GSON, null, client, health, null);
		try (InputStreamReader in = new InputStreamReader(
			SirePhaseStatsTest.class.getResourceAsStream("monsters-sample.json"), StandardCharsets.UTF_8))
		{
			monsters.publish(MonsterStatsProvider.parse(GSON, in, rules));
		}
		final PartyHitpoints party = new PartyHitpoints(client, null)
		{
			@Override
			int highest()
			{
				return 99;
			}
		};
		final DefenceDrain drain = new DefenceDrain(client, monsters, party, null);
		final CombatCalc calc = (CombatCalc) CombatCalc.class.getDeclaredConstructors()[0].newInstance(client, null,
			monsters, new GearBonusCalc(client), null, null, drain, party, health, new DamageModifiers(client, monsters,
				null));
		final Field stats = CombatCalc.class.getDeclaredField("itemStats");
		stats.setAccessible(true);
		stats.set(calc, (java.util.function.IntFunction<ItemStats>) itemStats::get);
		final Field names = CombatCalc.class.getDeclaredField("itemName");
		names.setAccessible(true);
		names.set(calc, (java.util.function.IntFunction<String>) itemNames::get);
		final java.lang.reflect.Method target = CombatCalc.class.getDeclaredMethod("setTarget", NPC.class);
		target.setAccessible(true);
		target.invoke(calc, doom());
		return calc;
	}

	private NPC doom()
	{
		return (NPC) Proxy.newProxyInstance(NPC.class.getClassLoader(), new Class<?>[]{NPC.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getId":
						return form;
					case "getIndex":
						return 7;
					case "getHealthRatio":
					case "getHealthScale":
						return 30;
					case "getName":
						return "Doom of Mokhaiotl";
					case "hashCode":
						return 7;
					case "equals":
						return proxy == args[0];
					default:
						return zero(method.getReturnType());
				}
			});
	}

	private Client client()
	{
		final Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) ->
				"getWorldLocation".equals(method.getName()) ? new WorldPoint(3200, 3200, 0) : zero(method.getReturnType()));
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getVarbitValue":
					case "getServerVarbitValue":
						return varbits.getOrDefault((Integer) args[0], 0);
					case "getVarpValue":
						return 0;
					case "getRealSkillLevel":
					case "getBoostedSkillLevel":
						return args[0] == Skill.MAGIC ? magicLevel : 99;
					case "getTickCount":
						return 1000;
					case "getLocalPlayer":
						return player;
					case "getItemContainer":
						final Item[] items = args[0] instanceof Integer ? containers.get((Integer) args[0]) : null;
						return items == null ? null : container(items);
					case "getDBRowsByValue":
						return new ArrayList<Integer>();
					default:
						return zero(method.getReturnType());
				}
			});
	}

	private static Object zero(Class<?> type)
	{
		return type == int.class ? (Object) 0 : type == boolean.class ? (Object) false : type == long.class ? (Object) 0L
			: type == double.class ? (Object) 0.0 : type == float.class ? (Object) 0f : null;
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
						return slot >= 0 && slot < items.length ? items[slot] : null;
					default:
						return zero(method.getReturnType());
				}
			});
	}
}
