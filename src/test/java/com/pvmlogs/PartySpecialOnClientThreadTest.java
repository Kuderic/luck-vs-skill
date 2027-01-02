package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.runelite.api.Client;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.WorldView;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.plugins.specialcounter.SpecialCounterUpdate;
import net.runelite.client.plugins.specialcounter.SpecialWeapon;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-362: a party member's special attack message is posted by the party's socket thread (an OkHttp thread, from
 * {@code WSClient.onMessage}), and the plugin handled it there: the world, the local player, the npc and the drains were
 * read and changed off the client thread. With assertions on, the npc's name fails the client's own check
 * ({@code AssertionError: must be called on client thread} at {@code DefenceDrain.onSpecialCounterUpdate}; Eric's
 * {@code .runelite/logs}, read in place, 558 of them from 2026-12-10 to 2027-01-01), so the message was dropped and its
 * drain never booked; without them it went through from the wrong thread.
 *
 * <p>Here the plugin's own handler is called from another thread, as the socket's calls it, with RuneLite's own
 * {@code ClientThread} and a stand-in client that notes whatever is asked of it, or of its npc, by any thread but the
 * client's. Nothing may be asked, and nothing tracked, until the client thread runs what was queued; then the drain
 * is booked. Made-up figures: an npc of Defence 250, a warhammer that hit.
 */
public class PartySpecialOnClientThreadTest
{
	private static final int WORLD = 301;
	private static final int NPC_INDEX = 4321;
	private static final int NPC_ID = 2215;

	/** The test's own thread stands in for the client's. */
	private final Thread clientThread = Thread.currentThread();
	private final List<String> askedOffThread = Collections.synchronizedList(new ArrayList<>());

	@SuppressWarnings("unchecked")
	private <T> T standIn(Class<T> type, Map<String, Object> answers)
	{
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) ->
		{
			if ("isClientThread".equals(m.getName()))
			{
				return Thread.currentThread() == clientThread;
			}
			if (Thread.currentThread() != clientThread)
			{
				askedOffThread.add(type.getSimpleName() + "." + m.getName());
			}
			if (answers.containsKey(m.getName()))
			{
				return answers.get(m.getName());
			}
			final Class<?> r = m.getReturnType();
			return r == int.class ? 0 : r == boolean.class ? false : r == long.class ? 0L : null;
		});
	}

	private Client client()
	{
		final Map<String, Object> npc = new HashMap<>();
		npc.put("getIndex", NPC_INDEX);
		npc.put("getId", NPC_ID);
		npc.put("getName", "A made-up boss");
		final Map<String, Object> npcs = new HashMap<>();
		npcs.put("byIndex", standIn(NPC.class, npc));
		final Map<String, Object> view = new HashMap<>();
		view.put("npcs", standIn(IndexedObjectSet.class, npcs));
		final Map<String, Object> client = new HashMap<>();
		client.put("getWorld", WORLD);
		client.put("getTickCount", 100);
		client.put("getTopLevelWorldView", standIn(WorldView.class, view));
		return standIn(Client.class, client);
	}

	private static DefenceDrain drain(Client client)
	{
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, new Gson(), null, client, new TargetHealth(), null);
		final Map<Integer, List<MonsterStatsProvider.MonsterStats>> byId = new HashMap<>();
		byId.put(NPC_ID, Collections.singletonList(new MonsterStatsProvider.MonsterStats("A made-up boss", 4, 255, 250, 80,
			0, 90, 90, 90, 298, 90, null, 0, Collections.emptySet(), 1.0)));
		monsters.publish(new MonsterStatsProvider.Parsed(byId, new HashMap<>(), BossRules.load(new Gson(), null)));
		final PartyHitpoints hitpoints = new PartyHitpoints(client, null)
		{
			@Override
			int highest()
			{
				return 99;
			}
		};
		return new DefenceDrain(client, monsters, hitpoints, null);
	}

	private static PvmPerformancePlugin pluginWith(Client client, DefenceDrain drain) throws Exception
	{
		final Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		final PvmPerformancePlugin plugin = (PvmPerformancePlugin) ((Unsafe) unsafe.get(null))
			.allocateInstance(PvmPerformancePlugin.class);
		// RuneLite's own, as the plugin is given it: it runs at once on the client thread and queues from any other.
		final ClientThread runelites = new ClientThread();
		final Field itsClient = ClientThread.class.getDeclaredField("client");
		itsClient.setAccessible(true);
		itsClient.set(runelites, client);
		for (Object[] f : new Object[][]{{"client", client}, {"drain", drain}, {"clientThread", runelites}})
		{
			final Field field = PvmPerformancePlugin.class.getDeclaredField((String) f[0]);
			field.setAccessible(true);
			field.set(plugin, f[1]);
		}
		return plugin;
	}

	/** What RuneLite's client loop does each cycle: runs what other threads queued. */
	private static void clientThreadRuns(PvmPerformancePlugin plugin) throws Exception
	{
		final Field field = PvmPerformancePlugin.class.getDeclaredField("clientThread");
		field.setAccessible(true);
		final Method cycle = ClientThread.class.getDeclaredMethod("invoke");
		cycle.setAccessible(true);
		cycle.invoke(field.get(plugin));
	}

	/** The handler as the party's socket thread calls it; whatever it throws there comes back. */
	private static Throwable fromTheSocketsThread(PvmPerformancePlugin plugin, SpecialCounterUpdate message) throws Exception
	{
		final AtomicReference<Throwable> thrown = new AtomicReference<>();
		final Thread socket = new Thread(() ->
		{
			try
			{
				plugin.onSpecialCounterUpdate(message);
			}
			catch (Throwable t)
			{
				thrown.set(t);
			}
		}, "OkHttp (the party's socket)");
		socket.start();
		socket.join();
		return thrown.get();
	}

	@Test
	public void nothingIsTouchedUntilTheClientThreadRunsItThenTheDrainIsBooked() throws Exception
	{
		final Client client = client();
		final DefenceDrain drain = drain(client);
		final PvmPerformancePlugin plugin = pluginWith(client, drain);
		final SpecialCounterUpdate message = new SpecialCounterUpdate(NPC_INDEX, SpecialWeapon.DRAGON_WARHAMMER, 31, WORLD, 77);

		assertNull(fromTheSocketsThread(plugin, message));
		assertTrue("asked off the client thread: " + askedOffThread, askedOffThread.isEmpty());
		assertNull("a drain tracked from the socket's thread", ShortForms.tracked(drain, NPC_INDEX));

		clientThreadRuns(plugin);
		final DrainTracker.Tracked tracked = ShortForms.tracked(drain, NPC_INDEX);
		assertNotNull("the drain, once the client thread has run it", tracked);
		// A warhammer that hit takes 30% of Defence: 250 to 175.
		assertEquals(175, tracked.state.defence);
		assertTrue(askedOffThread.isEmpty());
	}

	@Test
	public void onTheClientThreadItIsHandledAtOnce() throws Exception
	{
		final Client client = client();
		final DefenceDrain drain = drain(client);
		final PvmPerformancePlugin plugin = pluginWith(client, drain);

		plugin.onSpecialCounterUpdate(new SpecialCounterUpdate(NPC_INDEX, SpecialWeapon.DRAGON_WARHAMMER, 31, WORLD, 77));
		assertEquals(175, ShortForms.tracked(drain, NPC_INDEX).state.defence);
	}

	@Test
	public void aMessageForAnotherWorldStillBooksNothing() throws Exception
	{
		final Client client = client();
		final DefenceDrain drain = drain(client);
		final PvmPerformancePlugin plugin = pluginWith(client, drain);

		assertNull(fromTheSocketsThread(plugin,
			new SpecialCounterUpdate(NPC_INDEX, SpecialWeapon.DRAGON_WARHAMMER, 31, WORLD + 1, 77)));
		clientThreadRuns(plugin);
		assertNull(ShortForms.tracked(drain, NPC_INDEX));
		assertTrue(askedOffThread.isEmpty());
	}
}
