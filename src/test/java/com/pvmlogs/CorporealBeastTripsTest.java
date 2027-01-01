package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-360: the Corporeal Beast's fight stays one through trips out of her cave. Eric, 2027-01-01: "Make sure corp fight
 * stays open for the straategy where you contsantly leave and come back and spec twice and repeat 20 timems".
 *
 * <p>His log ({@code pvm-debug-20261231-191416.log}, build {@code 68b6664}, read on his PC, nothing copied): one kill,
 * [32515] to [35138], was nine fights. The first, with nothing dealt, ended idle. Five ended as "a fresh one on
 * return", her bar full where the count had her part-way down. One ended as her death at [35066], 72 ticks before she
 * died: the count had run out, her healing never counted. 4,853 was dealt to her 2,000 hitpoints.
 *
 * <p>The game (OSRS Wiki, Corporeal Beast/Strategies, read 2027-01-01): with no players in the cave she heals 75
 * hitpoints every 7 ticks and 10 more each time; her drained stats come back one level every 20 ticks whether or not
 * anyone is in the room.
 *
 * <p>Run here, with made-up figures: the plugin's own {@code canHold}, {@code resumeFight} and {@code barOnReturn} on a
 * bare plugin with the real rules and a real count of her hitpoints. The events that call them (her despawn, her
 * spawn, the hitsplat) need a client and aren't run.
 */
public class CorporealBeastTripsTest
{
	private static final Gson GSON = new Gson();
	private static final BossRules RULES = BossRules.load(GSON, null);
	private static final int CORP = 319;
	private static final int VENENATIS = 6610;
	private static final int INDEX = 22835;
	private static final int WORLD = 477;
	/** Her overhead bar's steps here. Made up: what the client gives for her isn't in any log. */
	private static final int SCALE = 40;

	private int tick = 32515;

	private final Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
		(p, m, a) -> "getTickCount".equals(m.getName()) ? (Object) tick : "getWorld".equals(m.getName()) ? (Object) WORLD
			: m.getReturnType() == int.class ? (Object) 0 : m.getReturnType() == boolean.class ? (Object) false : null);

	/** The boss as the client shows her: her id and index, and her overhead bar at {@code ratio} of {@link #SCALE}. */
	private static NPC npc(int id, int ratio)
	{
		return (NPC) Proxy.newProxyInstance(NPC.class.getClassLoader(), new Class<?>[]{NPC.class},
			(p, m, a) ->
			{
				switch (m.getName())
				{
					case "getId":
						return id;
					case "getIndex":
						return INDEX;
					case "getHealthRatio":
						return ratio;
					case "getHealthScale":
						return SCALE;
					case "equals":
						return p == a[0];
					case "hashCode":
						return System.identityHashCode(p);
					default:
						return m.getReturnType() == int.class ? (Object) 0
							: m.getReturnType() == boolean.class ? (Object) false : null;
				}
			});
	}

	private static MonsterStatsProvider provider()
	{
		final Client none = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(p, m, a) -> m.getReturnType() == int.class ? (Object) 0 : m.getReturnType() == boolean.class ? (Object) false
				: null);
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, GSON, null, none, new TargetHealth(), null);
		monsters.publish(MonsterStatsProvider.parse(GSON, new StringReader("[]"), RULES));
		return monsters;
	}

	private static void set(Object o, String name, Object value) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

	private static Object get(Object o, String name) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(o);
	}

	private static Object call(PvmPerformancePlugin plugin, String name, Class<?>[] types, Object... args) throws Exception
	{
		final Method m = PvmPerformancePlugin.class.getDeclaredMethod(name, types);
		m.setAccessible(true);
		return m.invoke(plugin, args);
	}

	/** The drains the plugin was told to forget. */
	private final List<NPC> forgotten = new ArrayList<>();

	/** A plugin fighting this boss (2,000 or 850 hitpoints), with its real rules and a real count. */
	private PvmPerformancePlugin fighting(int npcId, int full) throws Exception
	{
		final Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		final PvmPerformancePlugin plugin = (PvmPerformancePlugin) ((Unsafe) unsafe.get(null))
			.allocateInstance(PvmPerformancePlugin.class);
		set(plugin, "client", client);
		set(plugin, "monsterStats", provider());
		final TargetHealth health = new TargetHealth();
		health.setRules(RULES);
		health.setTableMaxHp(INDEX, npcId, full, tick, false, false);
		set(plugin, "health", health);
		set(plugin, "damageByIndex", new java.util.HashMap<Integer, Integer>());
		set(plugin, "combatCalc", ((Unsafe) unsafe.get(null)).allocateInstance(CombatCalc.class));
		set(plugin, "drain", new DefenceDrain(client, null, null, null)
		{
			@Override
			void forget(NPC npc)
			{
				forgotten.add(npc);
			}
		});
		set(plugin, "current", new Fight(npcId == CORP ? "Corporeal Beast" : "Venenatis", npcId, INDEX, full,
			tick * 600L, null, 0));
		return plugin;
	}

	private static Fight fight(PvmPerformancePlugin plugin) throws Exception
	{
		return (Fight) get(plugin, "current");
	}

	private static TargetHealth health(PvmPerformancePlugin plugin) throws Exception
	{
		return (TargetHealth) get(plugin, "health");
	}

	/** One attack of the player's landing for {@code damage}, as the plugin books and counts it. */
	private void attack(PvmPerformancePlugin plugin, int npcId, int damage) throws Exception
	{
		final Fight f = fight(plugin);
		f.recordAttackMade();
		f.recordExpected(60, 0.5, 15, 300);
		f.recordDamageDealt(damage, tick * 600L, damage > 0);
		health(plugin).damage(INDEX, npcId, damage, tick);
		tick += 4;
	}

	/** The player leaves on a trip (a loading screen) or otherwise, stays away, and her fight is held. */
	private void leaves(PvmPerformancePlugin plugin, int npcId, boolean loading, int ticksAway) throws Exception
	{
		assertTrue("held for the return", (boolean) call(plugin, "canHold", new Class<?>[0]));
		set(plugin, "away", new BossAway(npcId, INDEX, fight(plugin).getTargetName(), WORLD, tick, tick * 600L, loading, -1));
		tick += ticksAway;
	}

	/** She is back in view, and the player's next splat on her lands: the plugin's resume, then its look at her bar. */
	private void returnsAndHits(PvmPerformancePlugin plugin, NPC her, int splat) throws Exception
	{
		call(plugin, "resumeFight", new Class<?>[]{NPC.class}, her);
		assertNull(get(plugin, "away"));
		call(plugin, "barOnReturn", new Class<?>[]{NPC.class, int.class, long.class}, her, splat, tick * 600L);
	}

	// ---- the rule ----------------------------------------------------------------------------------------------------

	@Test
	public void theRuleIsInTheDataAndHersAlone()
	{
		assertTrue(RULES.forNpc(CORP).healsWhileLeft);
		final Set<String> healing = new HashSet<>();
		for (int id = 0; id < 20_000; id++)
		{
			final BossRules.Boss boss = RULES.forNpc(id);
			if (boss != null && boss.healsWhileLeft)
			{
				healing.add(boss.name);
			}
		}
		assertEquals(java.util.Collections.singleton("Corporeal Beast"), healing);
		assertFalse(RULES.forNpc(VENENATIS) != null && RULES.forNpc(VENENATIS).healsWhileLeft);
		// Her drains are as they were: the godsword's doubled, and a level back every 20 ticks, in the cave or out of it.
		assertTrue(RULES.forNpc(CORP).defenceDrain.godswordDoubled);
		assertEquals(20, RULES.forNpc(CORP).defenceDrain.regenTicks());
	}

	// ---- two specials, a trip, a return ------------------------------------------------------------------------------

	/**
	 * Two specials for 38 and 41, a trip of 150 ticks, and she is full again. The next special lands for 35: the same
	 * fight, her drains kept, the count from the bar, what she regained booked.
	 */
	@Test
	public void aReturnWithTheBarFullerThanTheCountIsTheSameFightHealed() throws Exception
	{
		final PvmPerformancePlugin plugin = fighting(CORP, 2000);
		final Fight before = fight(plugin);
		attack(plugin, CORP, 38);
		attack(plugin, CORP, 41);
		assertEquals(1921, health(plugin).remaining(INDEX, tick));
		leaves(plugin, CORP, true, 150);

		returnsAndHits(plugin, npc(CORP, SCALE), 35);
		// The same fight, still open; nothing forgotten.
		assertSame(before, fight(plugin));
		assertFalse(before.isEnded());
		assertTrue("her drains kept", forgotten.isEmpty());
		// The count from the bar: full before this splat, and what she regained booked as her healing.
		assertEquals(2000, health(plugin).remaining(INDEX, tick));
		attack(plugin, CORP, 35);
		assertEquals(1965, health(plugin).remaining(INDEX, tick));
		assertEquals(3, before.getAttempts());
		assertEquals(38 + 41 + 35, before.getDamageDealt());
		// Dealt less regained comes to her hitpoints: 114 dealt, 79 regained, 35 down.
		assertEquals(79, BossAway.regained(SCALE, SCALE, 1921, 2000, 35));
		// The bar is looked at once a return.
		assertFalse((boolean) get(plugin, "barCheckOnReturn"));
	}

	/** She had healed only part of the way: the count goes to the most that bar allows, the safe side for a cap. */
	@Test
	public void aBarPartWayUpRaisesTheCountToTheMostItAllows() throws Exception
	{
		final PvmPerformancePlugin plugin = fighting(CORP, 2000);
		for (int i = 0; i < 10; i++)
		{
			attack(plugin, CORP, 60);
		}
		assertEquals(1400, health(plugin).remaining(INDEX, tick));
		leaves(plugin, CORP, true, 20);
		// 33 of 40 steps: at most 1,692 by T-146's reading of the bar. A splat of 50 read with it may already be in that.
		final int most = TargetHealth.mostLeftForRatio(33, SCALE, 2000);
		assertEquals(1692, most);
		returnsAndHits(plugin, npc(CORP, 33), 50);
		assertEquals(most + 50, health(plugin).remaining(INDEX, tick));
		assertTrue(most >= TargetHealth.leastLeftForRatio(33, SCALE, 2000));
	}

	/** Others hit her while he was away, or she has healed nothing: a bar no fuller than the count raises nothing. */
	@Test
	public void aBarNoFullerThanTheCountChangesNothing() throws Exception
	{
		final PvmPerformancePlugin plugin = fighting(CORP, 2000);
		for (int i = 0; i < 10; i++)
		{
			attack(plugin, CORP, 60);
		}
		leaves(plugin, CORP, true, 20);
		returnsAndHits(plugin, npc(CORP, 20), 50);
		assertEquals(1400, health(plugin).remaining(INDEX, tick));
		assertFalse(fight(plugin).isEnded());
		// No bar shown says nothing.
		assertEquals(0, BossAway.regained(-1, SCALE, 1400, 2000, 50));
		assertTrue(BossAway.regained(20, SCALE, 1400, 2000, 50) <= 0);
	}

	/** Left without a loading screen (out through the passage, her despawn as he went): the bar is looked at all the same. */
	@Test
	public void howeverSheWasLeftTheBarIsLookedAt() throws Exception
	{
		final PvmPerformancePlugin plugin = fighting(CORP, 2000);
		attack(plugin, CORP, 38);
		attack(plugin, CORP, 41);
		leaves(plugin, CORP, false, 60);
		returnsAndHits(plugin, npc(CORP, SCALE), 35);
		assertEquals(2000, health(plugin).remaining(INDEX, tick));

		// Every other boss: after her leaving the player's view (a burrow) no bar is looked at, as before.
		final PvmPerformancePlugin other = fighting(VENENATIS, 850);
		attack(other, VENENATIS, 300);
		leaves(other, VENENATIS, false, 60);
		returnsAndHits(other, npc(VENENATIS, SCALE), 35);
		assertEquals(550, health(other).remaining(INDEX, tick));
		assertFalse(fight(other).isEnded());
	}

	// ---- a trip with nothing dealt yet -------------------------------------------------------------------------------

	/** [32515] to [32848] of his log: two attacks, nothing dealt, a trip. Her fight is held; any other boss's isn't. */
	@Test
	public void aTripWithNothingDealtYetIsHeld() throws Exception
	{
		final PvmPerformancePlugin plugin = fighting(CORP, 2000);
		attack(plugin, CORP, 0);
		attack(plugin, CORP, 0);
		assertTrue((boolean) call(plugin, "canHold", new Class<?>[0]));
		leaves(plugin, CORP, true, 325);
		returnsAndHits(plugin, npc(CORP, SCALE), 40);
		assertFalse(fight(plugin).isEnded());
		assertEquals(2000, health(plugin).remaining(INDEX, tick));

		final PvmPerformancePlugin other = fighting(VENENATIS, 850);
		attack(other, VENENATIS, 0);
		attack(other, VENENATIS, 0);
		assertFalse("never hurt: nothing to carry on", (boolean) call(other, "canHold", new Class<?>[0]));
		// Before a first attack there is no fight to hold, at her either.
		assertFalse((boolean) call(fighting(CORP, 2000), "canHold", new Class<?>[0]));
	}

	// ---- twenty trips and a kill -------------------------------------------------------------------------------------

	/**
	 * The method: two specials and out, twenty times, she full again at every return; then the kill. One fight and one
	 * room, with every attack, all the damage, and her hitpoints coming to nothing at her death and not before.
	 */
	@Test
	public void twentyTripsAndAKillAreOneRoomWithEveryAttack() throws Exception
	{
		final PvmPerformancePlugin plugin = fighting(CORP, 2000);
		final Fight f = fight(plugin);
		final Encounter room = new Encounter("Corporeal Beast", null, tick * 600L);
		room.add(f);
		int dealt = 0;
		int attacks = 0;
		for (int trip = 0; trip < 20; trip++)
		{
			if (trip > 0)
			{
				returnsAndHits(plugin, npc(CORP, SCALE), 30 + trip);
				assertEquals("full at return " + trip, 2000, health(plugin).remaining(INDEX, tick));
			}
			attack(plugin, CORP, 30 + trip);
			attack(plugin, CORP, 20 + trip);
			dealt += 50 + 2 * trip;
			attacks += 2;
			assertEquals(2000 - (50 + 2 * trip), health(plugin).remaining(INDEX, tick));
			leaves(plugin, CORP, true, 120);
		}
		// The kill: back once more, and 2,000 in hits of 50.
		returnsAndHits(plugin, npc(CORP, SCALE), 50);
		for (int i = 0; i < 40; i++)
		{
			assertTrue("alive until her last hitpoints", health(plugin).remaining(INDEX, tick) > 0);
			attack(plugin, CORP, 50);
			dealt += 50;
			attacks++;
		}
		assertEquals(0, health(plugin).remaining(INDEX, tick));
		f.end(true, tick * 600L);

		assertSame(f, fight(plugin));
		assertEquals(1, room.getFights().size());
		assertEquals(attacks, f.getAttempts());
		assertEquals(80, attacks);
		assertEquals(dealt, f.getDamageDealt());
		assertEquals(dealt, room.getDamageDealt());
		assertEquals(15.0 * attacks, f.getSumExpectedAverageHit(), 1e-9);
		assertTrue(room.isKilled());
		assertTrue("her drains were never forgotten", forgotten.isEmpty());
	}

	// ---- every other boss --------------------------------------------------------------------------------------------

	/**
	 * Venenatis fresh on return still starts anew (T-164): a bar fuller than the count by more than a tenth is another
	 * one, its fight ended and its drains forgotten. The bare plugin can't go on to open the new fight, so the test stops
	 * where the old one has been ended as fresh.
	 */
	@Test
	public void venenatisFreshOnReturnStillStartsAnew() throws Exception
	{
		final PvmPerformancePlugin plugin = fighting(VENENATIS, 850);
		attack(plugin, VENENATIS, 300);
		assertTrue(BossAway.freshOnReturn(SCALE, SCALE, 550, 850));
		leaves(plugin, VENENATIS, true, 150);
		try
		{
			returnsAndHits(plugin, npc(VENENATIS, SCALE), 35);
		}
		catch (InvocationTargetException e)
		{
			// finalizeFight or startFight, which need the rest of the plugin.
			assertNotNull(e.getCause());
		}
		// Nothing of the Corporeal Beast's rule: no healing booked on her count.
		assertTrue(health(plugin).remaining(INDEX, tick) <= 550);
		assertFalse((boolean) get(plugin, "barCheckOnReturn"));

		// And one left part-way down whose bar agrees is the same one, as before.
		final PvmPerformancePlugin same = fighting(VENENATIS, 850);
		attack(same, VENENATIS, 300);
		leaves(same, VENENATIS, true, 150);
		returnsAndHits(same, npc(VENENATIS, 26), 35);
		assertFalse(fight(same).isEnded());
		assertEquals(550, health(same).remaining(INDEX, tick));
		assertTrue(forgotten.isEmpty());
	}

	@Test
	public void theWindowAndTheIndexAreAsTheyWere()
	{
		final BossAway away = new BossAway(CORP, INDEX, "Corporeal Beast", WORLD, 33000, 33000 * 600L, true, -1);
		assertTrue(away.isBack(CORP, INDEX, WORLD, false));
		// Another index is another one: her respawn after another player's kill, if the game gives it a new one.
		assertFalse(away.isBack(CORP, INDEX + 1, WORLD, false));
		assertFalse(away.isBack(CORP, INDEX, WORLD + 1, false));
		assertFalse(away.timedOut(33000 + BossAway.TIMEOUT_TICKS, 33000 * 600L));
		assertTrue(away.timedOut(33000 + BossAway.TIMEOUT_TICKS + 1, 33000 * 600L));
		// Her private cave: a hold isn't resumed once the player has left an instance, hers included.
		away.instanced = true;
		assertFalse(away.resumableAfterLeaving());
	}
}
