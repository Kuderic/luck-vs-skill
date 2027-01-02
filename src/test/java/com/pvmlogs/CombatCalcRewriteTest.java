package com.pvmlogs;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Prayer;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemStats;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * T-243 part 2: the harness the engine's rewrite is pinned by. {@link CombatCalcOld} is CombatCalc as it was before the
 * rewrite; both are built over the same fake client, items and monsters, put through the same random setups, and every
 * figure the DPS box, the scoring and the debug log read from them must be the same, to the last bit.
 */
public class CombatCalcRewriteTest
{
	private static final Gson GSON = new Gson();
	private static final int CASES = 6_000;
	private static final String[] WEAPON_NAMES = {"Scythe of vitur", "Holy scythe of vitur", "Toxic blowpipe",
		"Dragon dart", "Rune knife", "Rune thrownaxe", "Red chinchompa", "Toktz-xil-ul", "Rune crossbow",
		"Armadyl c'bow", "Magic shortbow", "Seercull", "Rune spear", "Crystal halberd", "Osmumten's fang",
		"Thunder khopesh", "Trident of the seas", "Trident of the swamp", "Uncharged trident", "Sanguinesti staff",
		"Tumeken's shadow", "Warped sceptre", "Eye of ayak", "Rune pickaxe", "Bronze pickaxe", "Gilded pickaxe",
		"Dragon pickaxe", "Abyssal whip", "Purging staff", "Twisted bow", "Dragon arrow", "Broad bolts",
		"Ruby dragon bolts (e)", "Diamond dragon bolts (e)", "Onyx dragon bolts (e)", "Dragonstone dragon bolts (e)",
		"Salve amulet(ei)", "Slayer helmet (i)", "Void knight top", "Void knight robe", "Void knight gloves",
		"Void melee helm", "Void ranger helm", "Void mage helm", "Elite void top", "Elite void robe"};
	private static final String[] ATTRIBUTES = {"undead", "dragon", "demon", "kalphite", "leafy", "fiery", "golem",
		"vampyre1", "vampyre3"};
	private static final Prayer[] PRAYERS = {Prayer.PIETY, Prayer.RIGOUR, Prayer.AUGURY, Prayer.CHIVALRY,
		Prayer.EAGLE_EYE, Prayer.MYSTIC_MIGHT, Prayer.ULTIMATE_STRENGTH, Prayer.INCREDIBLE_REFLEXES, Prayer.ZEAL,
		Prayer.DEADEYE, Prayer.MYSTIC_VIGOUR, Prayer.RP_TRINITAS, Prayer.RP_DECIMATE, Prayer.RP_ANNIHILATE,
		Prayer.RP_VAPORISE, Prayer.RP_INTENSIFY};
	private static final Skill[] SKILLS = {Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED, Skill.MAGIC,
		Skill.HITPOINTS, Skill.PRAYER, Skill.MINING};

	// The world both engines read; each case rewrites it.
	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Integer, Integer> varps = new HashMap<>();
	private final Map<Integer, Item[]> containers = new HashMap<>();
	private final Map<Skill, int[]> skills = new HashMap<>();
	private final Map<Integer, ItemStats> itemStats = new HashMap<>();
	private final Map<Integer, String> itemNames = new HashMap<>();
	private int tick;
	private Player player;

	@Test
	public void everyFigureIsTheOldOne() throws Exception
	{
		final Random random = new Random(2431);
		final List<Integer> items = new ArrayList<>();
		final Set<Integer> npcIds = new LinkedHashSet<>();
		collectIds(items, npcIds);
		for (int i = 0; i < WEAPON_NAMES.length; i++)
		{
			items.add(3_000_000 + i);
			itemNames.put(3_000_000 + i, WEAPON_NAMES[i]);
		}
		for (int id : items)
		{
			itemNames.putIfAbsent(id, "Item " + id);
			itemStats.put(id, random.nextInt(12) == 0 ? null : new ItemStats(true, 1.0, 0, ItemEquipmentStats.builder()
				.slot(random.nextInt(14)).isTwoHanded(random.nextInt(3) == 0)
				.astab(random.nextInt(170) - 20).aslash(random.nextInt(170) - 20).acrush(random.nextInt(170) - 20)
				.amagic(random.nextInt(60) - 20).arange(random.nextInt(170) - 20).str(random.nextInt(130))
				.rstr(random.nextInt(110)).mdmg(random.nextInt(4) == 0 ? 0f : random.nextInt(30) / 2f)
				.aspeed(2 + random.nextInt(6)).build()));
		}
		final List<Integer> npcs = new ArrayList<>(npcIds);
		final MonsterStatsProvider.Parsed parsed = monsters(npcs, random);
		final BossRules rules = parsed.rules;
		// T-363's cap (one over 50 deals 45 to 50, a bolt's proc too) is newer than the old engine: ZulrahCapTest has it.
		rules.forNpc(NpcID.SNAKEBOSS_BOSS_RANGED).hitsplatCaps = null;

		final Client client = client();
		final CombatCalc now = engine(client, parsed, rules, CombatCalc.class);
		final CombatCalcOld old = engine(client, parsed, rules, CombatCalcOld.class);
		final List<Spell> spells = new ArrayList<>(Arrays.asList(Spell.values()));
		final List<Method> figures = figures(CombatCalc.class);
		int compared = 0;
		for (int n = 0; n < CASES; n++)
		{
			tick = 1000 + n * 7;
			setUp(random, items);
			final int npcId = npcs.get(random.nextInt(npcs.size()));
			final NPC target = random.nextInt(3) == 0 ? null : npc(npcId, random);
			// The same calls on both, in the same order: the engines keep state across calls.
			for (Object calc : new Object[]{old, now})
			{
				call(calc, "onVarpChanged", new Class<?>[]{int.class}, VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO);
				call(calc, "setTarget", new Class<?>[]{NPC.class}, target);
				call(calc, "invalidateGear", new Class<?>[0]);
			}
			final long seed = random.nextLong();
			for (Object calc : new Object[]{old, now})
			{
				final Random same = new Random(seed);
				if (same.nextInt(4) == 0)
				{
					call(calc, "recordManualCast", new Class<?>[]{Spell.class}, spells.get(same.nextInt(spells.size())));
				}
				call(calc, "noteAttackKind", new Class<?>[]{boolean.class}, same.nextBoolean());
				if (same.nextInt(5) == 0)
				{
					call(calc, "setBlowpipeDart", new Class<?>[]{BlowpipeDart.class, String.class},
						BlowpipeDart.values()[same.nextInt(BlowpipeDart.values().length)], "test");
				}
				if (same.nextInt(6) == 0)
				{
					call(calc, "noteMagicResolved", new Class<?>[]{int.class, boolean.class}, same.nextInt(3) - 1,
						same.nextBoolean());
				}
				call(calc, "noteTargetDamageTaken", new Class<?>[]{int.class}, same.nextInt(400));
			}
			final double accuracy = random.nextDouble();
			for (Method m : figures)
			{
				final Object[] args = args(m, npcId, accuracy);
				final String at = "case " + n + " npc " + npcId + " " + m.getName();
				assertEquals(at, invoke(old, m, args), invoke(now, m, args));
				compared++;
			}
		}
		System.out.println("CombatCalcRewriteTest: " + compared + " figures compared over " + CASES + " setups");
	}

	/**
	 * The seam as the constructor leaves it reads the item manager: with none, a NullPointerException. (#265's first
	 * head set itemName from itself, a StackOverflowError on every name lookup in the client, which the test above can't
	 * see: it replaces both functions.)
	 */
	@Test
	public void theConstructorsSeamReadsTheItemManager() throws Exception
	{
		final Client client = client();
		for (Class<?> type : new Class<?>[]{CombatCalc.class, CombatCalcOld.class})
		{
			final Object calc = type.getDeclaredConstructors()[0].newInstance(client, null, null, null, null, null, null,
				null, null, null);
			for (String seam : new String[]{"itemStats", "itemName"})
			{
				final Field f = type.getDeclaredField(seam);
				f.setAccessible(true);
				try
				{
					((java.util.function.IntFunction<?>) f.get(calc)).apply(1);
					throw new AssertionError(type.getSimpleName() + "." + seam + " answered without an item manager");
				}
				catch (NullPointerException expected)
				{
					// it asked the item manager
				}
			}
		}
	}

	// ---- the figures --------------------------------------------------------------------------------------------------

	// Every query the plugin and the overlay make of the engine: no setters, and none that log, count or remember.
	private static final Set<String> NOT_FIGURES = new HashSet<>(Arrays.asList("onSlayerCountChanged",
		"onNpcDiedForSlayer", "onSlayerTick", "invalidateGear", "invalidateInventory", "onVarpChanged", "setLiveFigures",
		"checkVersions", "noteTargetDamageTaken", "setTarget", "noteMagicResolved", "forgetConflictionCharge",
		"recordManualCast", "dropManualCast", "noteAttackKind", "noteAttackThrown", "setBlowpipeDart", "startFight",
		"noteBoosts", "wornNow", "figuresAt", "splatsPerAttack", "describeLoadout",
		// T-244: the saved log's SETUP line, which loses Skill's boost and prayer goals.
		"describeWorkedOut"));

	private static List<Method> figures(Class<?> type)
	{
		final List<Method> out = new ArrayList<>();
		for (Method m : type.getDeclaredMethods())
		{
			if (Modifier.isPrivate(m.getModifiers()) || Modifier.isStatic(m.getModifiers()) || m.isSynthetic()
				|| m.getReturnType() == void.class || NOT_FIGURES.contains(m.getName()))
			{
				continue;
			}
			boolean known = true;
			for (Class<?> p : m.getParameterTypes())
			{
				known &= p == int.class || p == double.class || p == boolean.class || p == SpecialAttack.class
					|| p == Skill.class || p == PrayerIdeal.Style.class;
			}
			if (known)
			{
				out.add(m);
			}
		}
		out.sort((a, b) -> (a.getName() + Arrays.toString(a.getParameterTypes()))
			.compareTo(b.getName() + Arrays.toString(b.getParameterTypes())));
		return out;
	}

	private static Object[] args(Method m, int npcId, double accuracy)
	{
		final Class<?>[] types = m.getParameterTypes();
		final Object[] args = new Object[types.length];
		for (int i = 0; i < types.length; i++)
		{
			final Class<?> p = types[i];
			args[i] = p == int.class ? (Object) (i == 0 ? npcId : 50) : p == double.class ? (Object) accuracy
				: p == boolean.class ? (Object) (npcId % 2 == 0) : p == SpecialAttack.class
				? SpecialAttack.values()[Math.abs(npcId) % SpecialAttack.values().length]
				: p == Skill.class ? SKILLS[Math.abs(npcId) % SKILLS.length]
				: PrayerIdeal.Style.values()[Math.abs(npcId) % PrayerIdeal.Style.values().length];
		}
		return args;
	}

	private static String invoke(Object calc, Method like, Object[] args)
	{
		try
		{
			final Method m = calc.getClass().getDeclaredMethod(like.getName(), like.getParameterTypes());
			m.setAccessible(true);
			return show(m.invoke(calc, args), 0);
		}
		catch (InvocationTargetException e)
		{
			return "threw " + e.getCause().getClass().getSimpleName();
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(like.getName() + " is gone from " + calc.getClass().getSimpleName(), e);
		}
	}

	private static void call(Object calc, String name, Class<?>[] types, Object... args)
	{
		try
		{
			final Method m = calc.getClass().getDeclaredMethod(name, types);
			m.setAccessible(true);
			m.invoke(calc, args);
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(name, e);
		}
	}

	// A figure as text: numbers exactly (Double.toString), objects by their fields, the old and new engines' own nested
	// types by their names.
	private static String show(Object o, int depth)
	{
		if (o == null || o instanceof Number || o instanceof Boolean || o instanceof String || o instanceof Character)
		{
			return String.valueOf(o);
		}
		if (o instanceof Enum)
		{
			return ((Enum<?>) o).name();
		}
		if (o.getClass().isArray())
		{
			final StringBuilder b = new StringBuilder("[");
			for (int i = 0; i < java.lang.reflect.Array.getLength(o); i++)
			{
				b.append(i == 0 ? "" : ", ").append(show(java.lang.reflect.Array.get(o, i), depth + 1));
			}
			return b.append(']').toString();
		}
		if (o instanceof Collection)
		{
			final StringBuilder b = new StringBuilder("[");
			for (Object e : (Collection<?>) o)
			{
				b.append(b.length() == 1 ? "" : ", ").append(show(e, depth + 1));
			}
			return b.append(']').toString();
		}
		if (depth > 3 || o.getClass().getName().startsWith("java."))
		{
			return o.toString();
		}
		final StringBuilder b = new StringBuilder("{");
		for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass())
		{
			for (Field f : c.getDeclaredFields())
			{
				if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic())
				{
					continue;
				}
				f.setAccessible(true);
				try
				{
					b.append(f.getName()).append('=').append(show(f.get(o), depth + 1)).append(' ');
				}
				catch (IllegalAccessException e)
				{
					throw new AssertionError(e);
				}
			}
		}
		return b.append('}').toString();
	}

	// ---- the world ----------------------------------------------------------------------------------------------------

	private void setUp(Random random, List<Integer> items)
	{
		varbits.clear();
		varps.clear();
		varbits.put(VarbitID.COMBAT_WEAPON_CATEGORY, random.nextInt(32));
		varbits.put(VarbitID.AUTOCAST_SPELL, random.nextInt(3) == 0 ? 0 : random.nextInt(60));
		varbits.put(VarbitID.KANDARIN_DIARY_HARD_COMPLETE, random.nextInt(2));
		varbits.put(VarbitID.INSIDE_WILDERNESS, random.nextInt(6) == 0 ? 1 : 0);
		varbits.put(VarbitID.RAIDS_CLIENT_INDUNGEON, random.nextInt(6) == 0 ? 1 : 0);
		final boolean toa = random.nextInt(6) == 0;
		varbits.put(VarbitID.TOA_CLIENT_PARTYSTATUS, toa ? 1 : 0);
		varbits.put(VarbitID.TOA_CLIENT_RAID_LEVEL, toa ? random.nextInt(600) : 0);
		varbits.put(VarbitID.TOB_CLIENT_PARTYSTATUS, random.nextInt(8) == 0 ? 1 : 0);
		varps.put(VarPlayerID.COM_MODE, random.nextInt(4));
		if (random.nextInt(5) == 0)
		{
			varps.put(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO, items.get(random.nextInt(items.size())));
			varps.put(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO_AMOUNT, 1 + random.nextInt(500));
		}
		for (Prayer p : PRAYERS)
		{
			if (random.nextInt(8) == 0)
			{
				varbits.put(p.getVarbit(), 1);
			}
		}
		for (Skill s : SKILLS)
		{
			final int real = 1 + random.nextInt(99);
			skills.put(s, new int[]{real, Math.max(0, real + random.nextInt(30) - 10)});
		}
		final Item[] worn = new Item[14];
		for (EquipmentInventorySlot slot : EquipmentInventorySlot.values())
		{
			if (slot.getSlotIdx() < 14 && random.nextInt(slot == EquipmentInventorySlot.WEAPON ? 8 : 3) != 0)
			{
				worn[slot.getSlotIdx()] = new Item(items.get(random.nextInt(items.size())), 1);
			}
		}
		// Often a crossbow's bolts, so the bolt procs come up.
		if (random.nextBoolean())
		{
			worn[EquipmentInventorySlot.AMMO.getSlotIdx()] = new Item(3_000_000 + 32 + random.nextInt(4), 1);
		}
		if (random.nextInt(4) == 0)
		{
			worn[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(3_000_000 + 8, 1);
		}
		containers.put(InventoryID.WORN, worn);
		final Item[] inventory = new Item[28];
		for (int i = 0; i < 28; i++)
		{
			inventory[i] = random.nextInt(4) == 0 ? new Item(items.get(random.nextInt(items.size())), 1) : null;
		}
		containers.put(InventoryID.INV, inventory);
		player = random.nextInt(4) == 0 ? null : player(random.nextInt(12));
	}

	private void collectIds(List<Integer> items, Set<Integer> npcs) throws Exception
	{
		final Set<String> itemNames = new HashSet<>();
		for (Field f : ItemID.class.getFields())
		{
			itemNames.add(f.getName());
		}
		final Set<String> npcNames = new HashSet<>();
		for (Field f : NpcID.class.getFields())
		{
			npcNames.add(f.getName());
		}
		final Set<Integer> seen = new HashSet<>();
		for (String file : new String[]{"specials.json", "gear-sets.json", "weapons.json", "darts.json",
			"weapon-categories.json", "raid-scaling.json", "encounter-groups.json", "npc-aliases.json"})
		{
			walk(GameData.file(file), itemNames, npcNames, items, npcs, seen);
		}
		// The items CombatCalc named by id in its own code before the rewrite (the oracle's source, which doesn't change).
		final java.util.regex.Matcher named = java.util.regex.Pattern.compile("ItemID\\.([A-Z0-9_]+)").matcher(
			new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
				"src/test/java/com/pvmlogs/CombatCalcOld.java")), StandardCharsets.UTF_8));
		while (named.find())
		{
			final int id = ItemID.class.getField(named.group(1)).getInt(null);
			if (seen.add(id))
			{
				items.add(id);
			}
		}
		try (InputStreamReader in = new InputStreamReader(
			CombatCalcRewriteTest.class.getResourceAsStream("/com/pvmlogs/boss-rules.json"), StandardCharsets.UTF_8))
		{
			walkRules(new JsonParser().parse(in), npcs);
		}
		npcs.addAll(Arrays.asList(NpcID.CORP_BEAST, 7851, 7852, 7888, 12191, 5886, 3029));
		for (int i = 0; i < 20; i++)
		{
			npcs.add(90_000 + i);
		}
	}

	private static void walk(JsonElement e, Set<String> itemNames, Set<String> npcNames, List<Integer> items,
		Set<Integer> npcs, Set<Integer> seen)
	{
		if (e == null || e.isJsonNull() || e.isJsonPrimitive())
		{
			return;
		}
		if (e.isJsonArray())
		{
			for (JsonElement x : e.getAsJsonArray())
			{
				walk(x, itemNames, npcNames, items, npcs, seen);
			}
			return;
		}
		final JsonObject o = e.getAsJsonObject();
		if (o.has("id") && o.has("name") && o.get("id").isJsonPrimitive() && o.get("name").isJsonPrimitive())
		{
			final int id = o.get("id").getAsInt();
			final String name = o.get("name").getAsString();
			if (itemNames.contains(name) && seen.add(id))
			{
				items.add(id);
			}
			else if (npcNames.contains(name) && npcs.size() < 400)
			{
				npcs.add(id);
			}
		}
		for (Map.Entry<String, JsonElement> x : o.entrySet())
		{
			walk(x.getValue(), itemNames, npcNames, items, npcs, seen);
		}
	}

	private static void walkRules(JsonElement e, Set<Integer> npcs)
	{
		if (e == null || e.isJsonNull() || e.isJsonPrimitive())
		{
			return;
		}
		if (e.isJsonArray())
		{
			for (JsonElement x : e.getAsJsonArray())
			{
				walkRules(x, npcs);
			}
			return;
		}
		for (Map.Entry<String, JsonElement> x : e.getAsJsonObject().entrySet())
		{
			if (x.getKey().equals("npcIds") && x.getValue().isJsonArray())
			{
				for (JsonElement id : x.getValue().getAsJsonArray())
				{
					npcs.add(id.getAsInt());
				}
			}
			walkRules(x.getValue(), npcs);
		}
	}

	private static MonsterStatsProvider.Parsed monsters(List<Integer> npcs, Random random)
	{
		final BossRules rules = BossRules.load(GSON, null);
		final Map<Integer, List<MonsterStatsProvider.MonsterStats>> byId = new HashMap<>();
		final Map<String, List<MonsterStatsProvider.MonsterStats>> byName = new HashMap<>();
		for (int id : npcs)
		{
			if (random.nextInt(10) == 0)
			{
				continue;
			}
			final List<MonsterStatsProvider.MonsterStats> versions = new ArrayList<>();
			final String name = "Monster " + (id % 7);
			for (int v = random.nextInt(4) == 0 ? 2 : 1; v > 0; v--)
			{
				final Set<String> attributes = new HashSet<>();
				for (String a : ATTRIBUTES)
				{
					if (random.nextInt(6) == 0)
					{
						attributes.add(a);
					}
				}
				final String[] weakness = {null, "fire", "water", "earth", "air"};
				final MonsterStatsProvider.MonsterStats s = new MonsterStatsProvider.MonsterStats(name,
					1 + random.nextInt(5), 1 + random.nextInt(2000), random.nextInt(400), random.nextInt(400),
					random.nextInt(300), random.nextInt(400) - 50, random.nextInt(400) - 50, random.nextInt(400) - 50,
					random.nextInt(400) - 50, random.nextInt(400) - 50, weakness[random.nextInt(weakness.length)],
					random.nextInt(60), attributes, 1.0, v == 1 ? "" : "Phase " + v, random.nextInt(8) == 0, null)
					.withDrainFacts(random.nextInt(400), random.nextInt(400), random.nextInt(400), random.nextInt(10) == 0)
					.withFlatArmour(random.nextInt(6) == 0 ? random.nextInt(6) - 2 : 0);
				versions.add(s);
				byName.computeIfAbsent(name.toLowerCase(), k -> new ArrayList<>()).add(s);
			}
			byId.put(id, versions);
		}
		return new MonsterStatsProvider.Parsed(byId, byName, rules);
	}

	@SuppressWarnings("unchecked")
	private <T> T engine(Client client, MonsterStatsProvider.Parsed parsed, BossRules rules, Class<T> type)
		throws Exception
	{
		final TargetHealth health = new TargetHealth();
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, GSON, null, client, health, null);
		monsters.publish(new MonsterStatsProvider.Parsed(parsed.versionsById, parsed.byName, rules));
		final PartyHitpoints party = new PartyHitpoints(client, null)
		{
			@Override
			int highest()
			{
				return client.getRealSkillLevel(Skill.HITPOINTS);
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

	private NPC npc(int id, Random random)
	{
		final int index = random.nextInt(50);
		final int ratio = random.nextInt(31);
		return (NPC) Proxy.newProxyInstance(NPC.class.getClassLoader(), new Class<?>[]{NPC.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getId":
						return id;
					case "getIndex":
						return index;
					case "getHealthRatio":
						return ratio;
					case "getHealthScale":
						return 30;
					case "hashCode":
						return id * 31 + index;
					case "equals":
						return proxy == args[0];
					default:
						return zero(method.getReturnType());
				}
			});
	}

	private Player player(int distance)
	{
		return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) ->
				"getWorldLocation".equals(method.getName()) ? new WorldPoint(3200 + distance, 3200, 0)
					: zero(method.getReturnType()));
	}

	private Client client()
	{
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getVarbitValue":
					case "getServerVarbitValue":
						return varbits.getOrDefault((Integer) args[0], 0);
					case "getVarpValue":
						return varps.getOrDefault((Integer) args[0], 0);
					case "getRealSkillLevel":
						return skills.getOrDefault((Skill) args[0], new int[]{1, 1})[0];
					case "getBoostedSkillLevel":
						return skills.getOrDefault((Skill) args[0], new int[]{1, 1})[1];
					case "getTickCount":
						return tick;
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
