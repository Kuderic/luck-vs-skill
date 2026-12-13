package com.pvmlogs;

import com.google.gson.Gson;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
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
 * T-269: the Gauntlet's crystal and corrupted staves hit a fixed max by tier, whatever the Magic level: basic 23, attuned
 * 31, perfected 39 (the OSRS Wiki DPS calculator, src/lib/PlayerVsNPCCalc.ts at 69eb3b4; facts only). Before, they had
 * no max at all (max 0, dps -1 in both editions' logs of Eric's Corrupted Hunllef kill of 2026-12-13), so their attacks
 * were expected at nothing. The magic damage bonus and prayers apply to them as to every powered staff (the same path).
 */
public class GauntletStavesTest
{
	private static final Gson GSON = new Gson();
	// The staves' magic attack bonus by tier (the DPS calc's equipment.json at 69eb3b4); speed 4, no magic damage.
	private static final int[] MAGIC_ATTACK = {84, 128, 184};

	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Integer, Item[]> containers = new HashMap<>();
	private final Map<Integer, ItemStats> itemStats = new HashMap<>();
	private final Map<Integer, String> itemNames = new HashMap<>();
	private int magicLevel = 99;

	@Test
	public void eachStaffHasItsTiersMaxWhateverTheMagicLevel() throws Exception
	{
		final int[][] staves = {
			{ItemID.GAUNTLET_MAGIC_T1, ItemID.GAUNTLET_MAGIC_T2, ItemID.GAUNTLET_MAGIC_T3},
			{ItemID.GAUNTLET_MAGIC_T1_HM, ItemID.GAUNTLET_MAGIC_T2_HM, ItemID.GAUNTLET_MAGIC_T3_HM}};
		final String[][] names = {
			{"Crystal staff (basic)", "Crystal staff (attuned)", "Crystal staff (perfected)"},
			{"Corrupted staff (basic)", "Corrupted staff (attuned)", "Corrupted staff (perfected)"}};
		final int[] max = {23, 31, 39};
		for (int line = 0; line < 2; line++)
		{
			for (int tier = 0; tier < 3; tier++)
			{
				for (int level : new int[]{60, 99, 112})
				{
					magicLevel = level;
					final CombatCalc calc = wielding(staves[line][tier], names[line][tier], MAGIC_ATTACK[tier], 0f,
						WeaponCategory.POWERED_STAFF, CombatCalc.class);
					final String at = names[line][tier] + " at Magic " + level;
					assertEquals(at, max[tier], calc.maxHit(NpcID.CRYSTAL_HUNLLEF_MAGIC_HM));
					assertEquals(at, max[tier], calc.ownMaxHit(NpcID.CRYSTAL_HUNLLEF_MAGIC_HM));
					assertEquals(at, 4, calc.attackSpeedTicks());
					assertTrue(at, calc.hitChance(NpcID.CRYSTAL_HUNLLEF_MAGIC_HM) > 0);
				}
			}
		}
	}

	/** The id each name is checked with is the item the test names: RuneLite's gamevals, not a guess. */
	@Test
	public void theIdsAreTheStaves()
	{
		assertEquals(23898, ItemID.GAUNTLET_MAGIC_T1);
		assertEquals(23899, ItemID.GAUNTLET_MAGIC_T2);
		assertEquals(23900, ItemID.GAUNTLET_MAGIC_T3);
		assertEquals(23852, ItemID.GAUNTLET_MAGIC_T1_HM);
		assertEquals(23853, ItemID.GAUNTLET_MAGIC_T2_HM);
		assertEquals(23854, ItemID.GAUNTLET_MAGIC_T3_HM);
	}

	/**
	 * The attuned staff at the Corrupted Hunllef: a roll from 0 to 31 that lands at the hit chance, a landed 0 pushed up
	 * to 1, so the average hit is the chance times (1 + 2 + ... + 31 + 1) / 32. At Eric's logged accuracy (0.697) that is
	 * 10.82 an attack, where the kill expected 0.
	 */
	@Test
	public void theAttunedStaffsExpectedAtTheHunllef() throws Exception
	{
		final CombatCalc calc = wielding(ItemID.GAUNTLET_MAGIC_T2_HM, "Corrupted staff (attuned)", 128, 0f,
			WeaponCategory.POWERED_STAFF, CombatCalc.class);
		final double chance = calc.hitChance(NpcID.CRYSTAL_HUNLLEF_MAGIC_HM);
		assertEquals(chance * 497 / 32, calc.averageHit(NpcID.CRYSTAL_HUNLLEF_MAGIC_HM), 1e-9);
		assertEquals(chance * 497 / 32 / 2.4, calc.expectedDps(NpcID.CRYSTAL_HUNLLEF_MAGIC_HM), 1e-9);
		final DamageMoments m = CombatCalc.ordinaryMoments(31, 0.697, 1, 1000, true);
		assertEquals(10.825, m.mean, 0.001);
		assertEquals(109.7, m.variance(), 0.1);
	}

	/** The magic damage bonus raises the staff's max as it does a trident's: 31 with +10% is 34. */
	@Test
	public void magicDamageApplies() throws Exception
	{
		final CombatCalc calc = wielding(ItemID.GAUNTLET_MAGIC_T2_HM, "Corrupted staff (attuned)", 128, 10f,
			WeaponCategory.POWERED_STAFF, CombatCalc.class);
		assertEquals(34, calc.maxHit(NpcID.CRYSTAL_HUNLLEF_MAGIC_HM));
	}

	/** The Gauntlet's bows and halberds read as they did: the old engine and the new agree on every figure. */
	@Test
	public void theBowAndHalberdAreUnchanged() throws Exception
	{
		final Object[][] weapons = {
			{ItemID.GAUNTLET_RANGED_T3_HM, "Corrupted bow (perfected)", WeaponCategory.BOW},
			{ItemID.GAUNTLET_RANGED_T3, "Crystal bow (perfected)", WeaponCategory.BOW},
			{ItemID.GAUNTLET_MELEE_T3_HM, "Corrupted halberd (perfected)", WeaponCategory.POLEARM},
			{ItemID.GAUNTLET_MELEE_T2, "Crystal halberd (attuned)", WeaponCategory.POLEARM}};
		for (Object[] w : weapons)
		{
			final int id = (Integer) w[0];
			final CombatCalc now = wielding(id, (String) w[1], 0, 0f, (WeaponCategory) w[2], CombatCalc.class);
			final CombatCalcOld old = wielding(id, (String) w[1], 0, 0f, (WeaponCategory) w[2], CombatCalcOld.class);
			final int npc = NpcID.CRYSTAL_HUNLLEF_MAGIC_HM;
			assertTrue((String) w[1], now.maxHit(npc) > 0);
			assertEquals((String) w[1], old.maxHit(npc), now.maxHit(npc));
			assertEquals((String) w[1], old.averageHit(npc), now.averageHit(npc), 0);
			assertEquals((String) w[1], old.hitChance(npc), now.hitChance(npc), 0);
			assertEquals((String) w[1], old.expectedDps(npc), now.expectedDps(npc), 0);
		}
	}

	// ---- the world ----------------------------------------------------------------------------------------------------

	private <T> T wielding(int id, String name, int magicAttack, float magicDamage, WeaponCategory category,
		Class<T> type) throws Exception
	{
		itemNames.put(id, name);
		itemStats.put(id, new ItemStats(true, 1.0, 0, ItemEquipmentStats.builder()
			.slot(EquipmentInventorySlot.WEAPON.getSlotIdx()).isTwoHanded(true).amagic(magicAttack)
			.astab(80).aslash(80).acrush(80).arange(category == WeaponCategory.BOW ? 172 : 0).str(category ==
				WeaponCategory.POLEARM ? 138 : 0).mdmg(magicDamage).aspeed(4).build()));
		final Item[] worn = new Item[14];
		worn[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(id, 1);
		containers.put(InventoryID.WORN, worn);
		containers.put(InventoryID.INV, new Item[28]);
		varbits.put(VarbitID.COMBAT_WEAPON_CATEGORY, category == WeaponCategory.BOW ? 3 : category == WeaponCategory.POLEARM ? 12 : 24);
		final Client client = client();
		final T calc = engine(client, type);
		final java.lang.reflect.Method target = type.getDeclaredMethod("setTarget", NPC.class);
		target.setAccessible(true);
		target.invoke(calc, hunllef());
		return calc;
	}

	@SuppressWarnings("unchecked")
	private <T> T engine(Client client, Class<T> type) throws Exception
	{
		final BossRules rules = BossRules.load(GSON, null);
		// The Corrupted Hunllef as the DPS calc's monsters.json has him (69eb3b4): Defence and Magic 240, +20 all round.
		final MonsterStatsProvider.MonsterStats hunllef = new MonsterStatsProvider.MonsterStats("Corrupted Hunllef", 5,
			1000, 240, 240, 90, 20, 20, 20, 20, 20, null, 0, Collections.emptySet(), 1.0);
		final Map<Integer, List<MonsterStatsProvider.MonsterStats>> byId = new HashMap<>();
		byId.put(NpcID.CRYSTAL_HUNLLEF_MAGIC_HM, new ArrayList<>(Collections.singletonList(hunllef)));
		final TargetHealth health = new TargetHealth();
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, GSON, null, client, health, null);
		monsters.publish(new MonsterStatsProvider.Parsed(byId, new HashMap<>(), rules));
		final PartyHitpoints party = new PartyHitpoints(client, null)
		{
			@Override
			int highest()
			{
				return 99;
			}
		};
		final DefenceDrain drain = new DefenceDrain(client, monsters, party, null);
		final T calc = (T) type.getDeclaredConstructors()[0].newInstance(client, null, monsters,
			new GearBonusCalc(client), null, null, drain, party, health, new DamageModifiers(client, monsters, null));
		final Field stats = type.getDeclaredField("itemStats");
		stats.setAccessible(true);
		stats.set(calc, (java.util.function.IntFunction<ItemStats>) itemStats::get);
		final Field names = type.getDeclaredField("itemName");
		names.setAccessible(true);
		names.set(calc, (java.util.function.IntFunction<String>) itemNames::get);
		return calc;
	}

	private static NPC hunllef()
	{
		return (NPC) Proxy.newProxyInstance(NPC.class.getClassLoader(), new Class<?>[]{NPC.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getId":
						return NpcID.CRYSTAL_HUNLLEF_MAGIC_HM;
					case "getIndex":
						return 7;
					case "getHealthRatio":
					case "getHealthScale":
						return 30;
					case "getName":
						return "Corrupted Hunllef";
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
