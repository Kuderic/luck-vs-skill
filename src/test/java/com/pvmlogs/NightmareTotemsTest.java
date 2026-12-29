package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.game.NPCManager;
import org.junit.Before;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-341, part 2: the totems of both Nightmares count, and nothing is expected of an attack that lands on her while they
 * are up. The ids and figures are the log's of 2026-12-28 (build 0c98ab2): she wears 9426 with her shield up and 9429
 * once it breaks, and his crush weapon read max 54, accuracy 0.747, average 20.19.
 *
 * <p>That she takes nothing there is Eric's (2026-12-29) and the wiki's. No log shows a hit on her there, nor a charge's
 * splat: a client has yet to show both.
 */
public class NightmareTotemsTest
{
	private static final int[] TOTEMS = {NpcID.NIGHTMARE_TOTEM_1_READY, NpcID.NIGHTMARE_TOTEM_1_CHARGED,
		NpcID.NIGHTMARE_TOTEM_2_READY, NpcID.NIGHTMARE_TOTEM_2_CHARGED, NpcID.NIGHTMARE_TOTEM_3_READY,
		NpcID.NIGHTMARE_TOTEM_3_CHARGED, NpcID.NIGHTMARE_TOTEM_4_READY, NpcID.NIGHTMARE_TOTEM_4_CHARGED};
	/** Her forms with the totems up, and one with her shield up. */
	private static final int[][] WEAK = {
		{NpcID.NIGHTMARE_PHASE_01, NpcID.NIGHTMARE_WEAK_PHASE_01, NpcID.NIGHTMARE_WEAK_PHASE_02,
			NpcID.NIGHTMARE_WEAK_PHASE_03},
		{NpcID.NIGHTMARE_CHALLENGE_PHASE_01, NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_01,
			NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_02, NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_03,
			NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_04}};
	private static final int HER = 58264;
	private static final int TICK = 54747;

	private final BossRules rules = BossRules.load(new Gson(), null);
	private int herId = NpcID.NIGHTMARE_PHASE_02;
	private PvmPerformancePlugin plugin;
	private Fight fight;

	// ---- The totems ----

	@Test
	public void aTotemCanBeHit() throws Exception
	{
		for (int id : TOTEMS)
		{
			assertTrue("npc " + id, (boolean) call(plugin, "isFightable", new Class<?>[]{NPC.class}, npc(9, () -> id)));
		}
		// Dormant, behind her shield, it has no option at all.
		assertFalse((boolean) call(plugin, "isFightable", new Class<?>[]{NPC.class},
			npc(9, () -> NpcID.NIGHTMARE_TOTEM_1_DORMANT)));
	}

	@Test
	public void aKillLandingWhileTheFightIsOnATotemClosesHerRoom()
	{
		// Her last totem phase ends in her death: the open fight is on the totem that finished it, and the loot is hers.
		final int[][] bosses = {
			{NpcID.NIGHTMARE_PHASE_01, NpcID.NIGHTMARE_DEAD},
			{NpcID.NIGHTMARE_CHALLENGE_PHASE_02, NpcID.NIGHTMARE_CHALLENGE_DYING}};
		for (int[] boss : bosses)
		{
			final Fight her = fight("Her", boss[0], HER, 2400);
			final Encounter room = new Encounter(her.encounterName(), null, 0L);
			room.add(her);
			for (int id : TOTEMS)
			{
				final String at = boss[0] + ", totem " + id;
				// Turning to it stays in her room and keeps what she has left.
				assertTrue(at, PvmPerformancePlugin.switchesWithinRoom(room, her, id));
				assertTrue(at, PvmPerformancePlugin.keepsCountsOnSwitch(room, her, id, false));
				final Fight totem = fight("Totem", id, 9, 300);
				totem.setEncounterLabel(her.encounterName());
				assertTrue(at, totem.isScored());
				assertFalse(at, PvmPerformancePlugin.opensRoom(room, totem));
				room.add(totem);
				// And back.
				assertTrue(at, PvmPerformancePlugin.switchesWithinRoom(room, totem, boss[0]));
				assertTrue(at, PvmPerformancePlugin.lootEndsFight(totem, boss[1], HER));
				assertTrue(at, room.closesOnLootFrom(boss[1]));
			}
		}
		// The two Nightmares are still two bosses.
		assertFalse(EncounterGroup.sameGroup(NpcID.NIGHTMARE_PHASE_01, NpcID.NIGHTMARE_CHALLENGE_PHASE_01));
	}

	@Test
	public void everyTotemHasTheFirstOnesStatsAndTakesMagicDouble()
	{
		for (int id : TOTEMS)
		{
			final int first = id == NpcID.NIGHTMARE_TOTEM_1_READY || id == NpcID.NIGHTMARE_TOTEM_1_CHARGED ? -1
				: (id - NpcID.NIGHTMARE_TOTEM_1_READY) % 3 == 0 ? NpcID.NIGHTMARE_TOTEM_1_READY
				: NpcID.NIGHTMARE_TOTEM_1_CHARGED;
			assertEquals("npc " + id, first, MonsterStatsProvider.aliasFor(id));
			assertEquals(2.0, RaidScaling.damageTaken(id, AttackType.MAGIC), 0);
		}
	}

	// ---- Her, with the totems up ----

	@Test
	public void aBlowThrownAtHerShieldAndLandingWithItDownExpectsNothing() throws Exception
	{
		blow(NpcID.NIGHTMARE_PHASE_02, false);
		assertEquals("her shield up: a miss", 20.19, fight.getSumExpectedAverageHit(), 1e-9);
		blow(NpcID.NIGHTMARE_WEAK_PHASE_02, false);
		assertEquals("the totems up: nothing more", 20.19, fight.getSumExpectedAverageHit(), 1e-9);
	}

	@Test
	public void theBlowThatBreaksHerShieldKeepsItsExpectation() throws Exception
	{
		// She can change on the tick it lands: it dealt damage, so she could be hit.
		blow(NpcID.NIGHTMARE_WEAK_PHASE_02, true);
		assertEquals(20.19, fight.getSumExpectedAverageHit(), 1e-9);
	}

	@Test
	public void aShotInTheAirAsHerShieldBreaksExpectsNothing() throws Exception
	{
		shot(NpcID.NIGHTMARE_PHASE_02);
		assertEquals(20.19, fight.getSumExpectedAverageHit(), 1e-9);
		shot(NpcID.NIGHTMARE_WEAK_PHASE_02);
		assertEquals(20.19, fight.getSumExpectedAverageHit(), 1e-9);
	}

	@Test
	public void everyWeakFormOfBothAndNoOther() throws Exception
	{
		for (int[] forms : WEAK)
		{
			for (int i = 0; i < forms.length; i++)
			{
				herId = forms[i];
				assertEquals("npc " + herId, i > 0, call(plugin, "phaseInvulnerable", new Class<?>[]{int.class}, HER));
			}
		}
	}

	/** The plugin reads the list without asking whether a rule has one. */
	@Test
	public void everyPhaseRuleNamesItsNpcs()
	{
		for (int id : GameIds.all(NpcID.class))
		{
			final BossRules.PhaseCaps caps = CombatCalc.phaseCaps(rules, id);
			assertTrue("npc " + id, caps == null || caps.invulnerableWhileNpcs != null);
		}
	}

	// ---- The plugin, in a fight with her ----

	@Before
	public void setUp() throws Exception
	{
		final NPC her = npc(HER, () -> herId);
		final IndexedObjectSet<NPC> npcs = new Npcs(her);
		final WorldView view = proxy(WorldView.class, (m, a) -> "npcs".equals(m.getName()) ? npcs : null);
		final Client client = proxy(Client.class, (m, a) -> "getTickCount".equals(m.getName()) ? (Object) TICK
			: "getTopLevelWorldView".equals(m.getName()) ? view : null);
		final TargetHealth health = new TargetHealth();
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, new Gson(), null, client, new DebugLog(client, null), health,
			null);
		monsters.publish(new MonsterStatsProvider.Parsed(new HashMap<>(), new HashMap<>(), rules));
		plugin = new PvmPerformancePlugin();
		set("client", client);
		set("monsterStats", monsters);
		set("health", health);
		final NPCManager table = bare(NPCManager.class);
		final Field map = NPCManager.class.getDeclaredField("npcMap");
		map.setAccessible(true);
		map.set(table, Collections.emptyMap());
		set("npcManager", table);
		set("debug", new DebugLog(client, null));
		set("combatCalc", new Engine());
		fight = fight("The Nightmare", NpcID.NIGHTMARE_PHASE_01, HER, 2400);
		set("current", fight);
	}

	/** A melee blow thrown at 9426 on the tick before, scored from that tick's row, landing on her in this form. */
	private void blow(int landsOn, boolean dealt) throws Exception
	{
		herId = landsOn;
		final double[] row = new double[(int) constant("EXP_WIDTH")];
		row[(int) constant("EXP_NPC_ID")] = NpcID.NIGHTMARE_PHASE_02;
		row[(int) constant("EXP_MAX")] = 54;
		row[(int) constant("EXP_ACCURACY")] = 0.747;
		row[(int) constant("EXP_AVERAGE")] = 20.19;
		row[(int) constant("EXP_CAP")] = -1;
		row[(int) constant("EXP_SPEC_AVERAGE")] = -1;
		row[(int) constant("EXP_VARIANCE")] = 300;
		this.<Map<Integer, double[]>>get("expectedByTick").put(TICK - 1, row);
		this.<TargetIdHistory>get("targetIds").record(TICK - 1, HER, NpcID.NIGHTMARE_PHASE_02);
		set("attackThrownTick", TICK - 1);
		set("attackOriginTick", TICK);
		set("attackObservedNpcId", landsOn);
		landed(dealt);
		call(plugin, "sampleExpected", new Class<?>[]{Fight.class, int.class}, fight, TICK - 1);
	}

	/** A shot thrown at 9426, landing for 0 on her in this form. */
	private void shot(int landsOn) throws Exception
	{
		herId = landsOn;
		landed(false);
		final Class<?> type = Class.forName("com.pvmlogs.PvmPerformancePlugin$PendingSample");
		final Constructor<?> make = type.getDeclaredConstructors()[0];
		make.setAccessible(true);
		final Object sample = make.newInstance(fight, HER, TICK - 3, 54, 0.747, 20.19, 300.0, null, false, null, TICK - 3, false,
			null, -1, false, null);
		final Field scored = type.getDeclaredField("scoredNpcId");
		scored.setAccessible(true);
		scored.set(sample, NpcID.NIGHTMARE_PHASE_02);
		this.<List<Object>>get("pendingSamples").add(sample);
		call(plugin, "resolvePendingSample", new Class<?>[]{int.class}, HER);
		assertTrue(this.<List<Object>>get("pendingSamples").isEmpty());
	}

	private void landed(boolean dealt) throws Exception
	{
		final Collection<Integer> landed = get("burstLanded");
		landed.clear();
		if (dealt)
		{
			landed.add(HER);
		}
	}

	private static Fight fight(String name, int npcId, int index, int hp)
	{
		final Fight f = new Fight(name, npcId, index, hp, 0L, null, 0);
		f.recordAttackMade(false);
		return f;
	}

	/** The engine, where booking a blow asks it anything beyond the row it is scored from. */
	private static final class Engine extends CombatCalc
	{
		private Engine()
		{
			super(null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		double attackLandChance(double accuracy, int npcId)
		{
			return accuracy;
		}

		@Override
		double shownLandChance(double accuracy, int npcId)
		{
			return accuracy;
		}

		@Override
		String checkVersions(int npcId)
		{
			return null;
		}

		@Override
		String poiseBand(int npcId)
		{
			return null;
		}

		@Override
		java.util.function.Supplier<String> wornNow()
		{
			return () -> "";
		}

		@Override
		boolean maxIsOneSplat()
		{
			return false;
		}
	}

	private interface Answer
	{
		Object of(Method method, Object[] args);
	}

	private static <T> T proxy(Class<T> type, Answer answer)
	{
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) ->
		{
			final Object known = answer.of(m, a);
			final Class<?> r = m.getReturnType();
			return known != null ? known : r == int.class ? (Object) 0 : r == boolean.class ? (Object) false : null;
		}));
	}

	private static NPC npc(int index, java.util.function.IntSupplier id)
	{
		return proxy(NPC.class, (m, a) -> "getIndex".equals(m.getName()) ? (Object) index
			: "getId".equals(m.getName()) ? (Object) id.getAsInt() : null);
	}

	private static final class Npcs implements IndexedObjectSet<NPC>
	{
		private final NPC npc;

		private Npcs(NPC npc)
		{
			this.npc = npc;
		}

		@Override
		public NPC byIndex(int index)
		{
			return index == npc.getIndex() ? npc : null;
		}

		@Override
		public Iterator<NPC> iterator()
		{
			return Collections.singletonList(npc).iterator();
		}
	}

	private static <T> T bare(Class<T> type) throws Exception
	{
		final Field f = Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		return type.cast(((Unsafe) f.get(null)).allocateInstance(type));
	}

	private static Object constant(String name) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(null);
	}

	private void set(String name, Object value) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(plugin, value);
	}

	@SuppressWarnings("unchecked")
	private <T> T get(String name) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		final Object value = f.get(plugin);
		assertNotNull(name, value);
		return (T) value;
	}

	private static Object call(Object on, String name, Class<?>[] types, Object... args) throws Exception
	{
		final Method m = PvmPerformancePlugin.class.getDeclaredMethod(name, types);
		m.setAccessible(true);
		try
		{
			return m.invoke(on, args);
		}
		catch (InvocationTargetException e)
		{
			throw e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
		}
	}
}
