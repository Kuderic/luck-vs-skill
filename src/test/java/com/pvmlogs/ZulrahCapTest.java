package com.pvmlogs;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.StringReader;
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
 * T-363: no hitsplat on Zulrah is over 50 (OSRS Wiki, Zulrah, read 2027-01-02), and one that rolls over it deals 45 to
 * 50, taken as alike. The Orchestrator's reading of Eric's kills of 2027-01-01: hitsplats of 45 to 50 and none over, where
 * the experience shows rolls of 53 to 92. Figures made up.
 */
public class ZulrahCapTest
{
	private static final Gson GSON = new Gson();
	private static final int[] FORMS = {NpcID.SNAKEBOSS_BOSS_RANGED, NpcID.SNAKEBOSS_BOSS_MELEE,
		NpcID.SNAKEBOSS_BOSS_MAGIC};
	private static final int CROSSBOW = 5;
	private static final int BOW = 3;

	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Integer, Item[]> containers = new HashMap<>();
	private final Map<Integer, ItemStats> itemStats = new HashMap<>();
	private final Map<Integer, String> itemNames = new HashMap<>();
	private final int magicLevel = 99;
	private int form = FORMS[0];

	/** A landed hit from 0 to {@code max}, each value alike, its 0 a 1, one over 50 dealing each of 45 to 50 alike. */
	private static double[] landed(int max)
	{
		double mean = 0;
		double second = 0;
		for (int roll = 0; roll <= max; roll++)
		{
			for (int again = 45; again <= 50; again++)
			{
				final double dealt = roll > 50 ? again : Math.max(1, roll);
				mean += dealt / 6 / (max + 1);
				second += dealt * dealt / 6 / (max + 1);
			}
		}
		return new double[]{mean, second};
	}

	@Test
	public void aHitOfMaxSixtyThreeIsExpectedAtTheRulesFigure()
	{
		final DamageMoments m = CombatCalc.shapeMoments(CombatCalc.OrdinaryShape.ONE, 63, 0.74, 1, Integer.MAX_VALUE, true,
			0, 50, 45, 0);
		final double[] hit = landed(63);
		// The brief's 29.57 and the 0 pushed up to 1.
		assertEquals(29.57 + 1.0 / 64, hit[0], 0.005);
		assertEquals(0.74 * hit[0], m.mean, 1e-9);
		assertEquals(0.74 * hit[1], m.second, 1e-9);
		// At or under the cap nothing changes.
		for (int max : new int[]{1, 44, 50})
		{
			assertEquals(ShortForms.ordinaryMoments(max, 0.74, 1, Integer.MAX_VALUE, true).mean,
				CombatCalc.shapeMoments(CombatCalc.OrdinaryShape.ONE, max, 0.74, 1, Integer.MAX_VALUE, true, 0, 50, 45, 0).mean,
				1e-9);
		}
		// What she has left still holds it.
		assertTrue(CombatCalc.shapeMoments(CombatCalc.OrdinaryShape.ONE, 63, 1, 1, 10, true, 0, 50, 45, 0).mean < 10);
	}

	@Test
	public void theEngineReadsItOnEachForm() throws Exception
	{
		final CombatCalc calc = wielding(ItemID.TWISTED_BOW, "Twisted bow", BOW, null);
		for (int id : FORMS)
		{
			form = id;
			assertEquals("npc " + id, 50, calc.maxHit(id));
			assertEquals(50, calc.largestHitsplatMax(id));
			final int uncapped = uncappedMax(calc, id);
			assertTrue("made-up gear over the cap: " + uncapped, uncapped > 50);
			assertEquals(calc.hitChance(id) * landed(uncapped)[0], calc.averageHit(id), 1e-9);
		}
	}

	@Test
	public void aBoltsProcIsCappedToo() throws Exception
	{
		for (String bolts : new String[]{"Ruby dragon bolts (e)", "Diamond dragon bolts (e)"})
		{
			final CombatCalc calc = wielding(ItemID.ACB, "Armadyl crossbow", CROSSBOW, bolts);
			final int id = form;
			assertEquals(bolts, 50, calc.maxHit(id));
			assertEquals(1, calc.procs(id).size());
			assertEquals(bolts, 50, calc.procs(id).get(0).hit);
			final double chance = calc.procs(id).get(0).chance;
			final double ordinary = calc.hitChance(id) * landed(uncappedMax(calc, id))[0];
			final double proc = (calc.averageHit(id) - (1 - chance) * ordinary) / chance;
			if (bolts.startsWith("Ruby"))
			{
				// A fifth of her 500 is 100: always over.
				assertEquals(47.5, proc, 1e-6);
			}
			else
			{
				assertTrue("a diamond proc: " + proc, proc > 20 && proc < 47.5);
			}
		}
	}

	/** A magic splat over 50 is each of 45 to 50 alike, one at or under it as it was. */
	@Test
	public void aMagicSplatOverTheCapDealsFortyFiveToFifty()
	{
		final MagicDamage m = new MagicDamage();
		m.base = 63;
		final DamageMoments now = m.onHit(1.0, 50, Integer.MAX_VALUE, 45);
		assertEquals(landed(63)[0], now.mean, 1e-9);
		assertEquals(landed(63)[1], now.second, 1e-9);
	}

	@Test
	public void theRuleIsOnHerThreeFormsAndTheOthersAreAsTheyWere()
	{
		final BossRules rules = BossRules.load(GSON, null);
		for (int id : FORMS)
		{
			final BossRules.HitsplatCap cap = BossRules.hitsplatCap(rules.forNpc(id), id);
			assertEquals(50, cap.capFor(true, false));
			assertEquals(50, cap.capFor(false, false));
			assertTrue(cap.reroll);
			assertEquals(45, cap.rerollFrom);
		}
		// Verzik's and the tail's roll again from 0, as before.
		for (int id : new int[]{8370, 14014})
		{
			final BossRules.HitsplatCap cap = BossRules.hitsplatCap(rules.forNpc(id), id);
			assertTrue(cap.reroll);
			assertEquals(0, cap.rerollFrom);
		}
	}

	private static int uncappedMax(CombatCalc calc, int npcId) throws Exception
	{
		final java.lang.reflect.Method m = CombatCalc.class.getDeclaredMethod("unmitigatedMaxHit", int.class);
		m.setAccessible(true);
		final java.lang.reflect.Field part = CombatCalc.class.getDeclaredField("maxPart");
		part.setAccessible(true);
		final Object was = part.get(calc);
		for (Object own : part.getType().getEnumConstants())
		{
			if ("OWN".equals(own.toString()))
			{
				part.set(calc, own);
			}
		}
		final int max = (Integer) m.invoke(calc, npcId);
		part.set(calc, was);
		return max;
	}

	// ---- the world ----------------------------------------------------------------------------------------------------

	private CombatCalc wielding(int id, String name, int category, String bolts) throws Exception
	{
		itemNames.put(id, name);
		itemStats.put(id, new ItemStats(true, 1.0, 0, ItemEquipmentStats.builder()
			.slot(EquipmentInventorySlot.WEAPON.getSlotIdx()).isTwoHanded(true).arange(130).rstr(200).aspeed(4).build()));
		final Item[] worn = new Item[14];
		worn[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(id, 1);
		if (bolts != null)
		{
			itemNames.put(3_000_000, bolts);
			worn[EquipmentInventorySlot.AMMO.getSlotIdx()] = new Item(3_000_000, 1);
		}
		containers.put(InventoryID.WORN, worn);
		containers.put(InventoryID.INV, new Item[28]);
		varbits.put(VarbitID.COMBAT_WEAPON_CATEGORY, category);
		final Client client = client();
		final BossRules rules = BossRules.load(GSON, null);
		final TargetHealth health = new TargetHealth();
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, GSON, null, client, health, null);
		try (InputStreamReader in = new InputStreamReader(
			SirePhaseStatsTest.class.getResourceAsStream("monsters-sample.json"), StandardCharsets.UTF_8))
		{
			// The sample has no Zulrah: three forms made up from its first monster.
			final JsonArray all = new JsonParser().parse(in).getAsJsonArray();
			for (int npc : FORMS)
			{
				final JsonObject made = new JsonParser().parse(all.get(0).toString()).getAsJsonObject();
				made.addProperty("id", npc);
				made.addProperty("name", "Zulrah");
				made.getAsJsonObject("skills").addProperty("hp", 500);
				made.add("attributes", new JsonArray());
				made.getAsJsonObject("defensive").addProperty("flat_armour", 0);
				all.add(made);
			}
			monsters.publish(MonsterStatsProvider.parse(GSON, new StringReader(all.toString()), rules));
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
		target.invoke(calc, zulrah());
		return calc;
	}

	private NPC zulrah()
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
						return "Zulrah";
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
