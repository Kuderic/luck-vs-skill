package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.WSClient;
import org.junit.Test;

/**
 * T-353 part 4 (Eric, 2026-12-30: "party dps updates 1 attack later than expected"): the DPS meter reads a hit of yours on
 * the tick it's counted, and your party is sent it on that tick, two ticks apart at the soonest. The plugin's own send,
 * through RuneLite's own party service, with a stand-in for its socket.
 */
public class MeterOnYourHitTest
{
	private static final class Plugin extends PvmPerformancePlugin
	{
		final Encounter room = new Encounter("Vardorvis", null, System.currentTimeMillis());
		final Fight fight = new Fight("Vardorvis", 12223, 1, 700, System.currentTimeMillis(), null, 0);
		/** The ticks something was sent on. */
		final List<Integer> sent = new ArrayList<>();
		int tick = 1_000;

		Plugin() throws Exception
		{
			room.add(fight);
			health = new TargetHealth();
			client = PartyMeterExamples.proxy(net.runelite.api.Client.class, "getLocalPlayer", () -> null);
			set(PvmPerformancePlugin.class, this, "config", new PvmPerformanceConfig()
			{
			});
			set(PvmPerformancePlugin.class, this, "current", fight);
			set(PvmPerformancePlugin.class, this, "currentEncounter", room);
			final WSClient ws = make(WSClient.class);
			set(WSClient.class, ws, "gson", new Gson());
			set(WSClient.class, ws, "webSocket", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{okhttp3.WebSocket.class}, (p, m, a) ->
				{
					if (m.getName().equals("send"))
					{
						sent.add(tick);
						return true;
					}
					return null;
				}));
			final PartyService party = make(PartyService.class);
			set(PartyService.class, party, "wsClient", ws);
			set(PartyService.class, party, "partyId", 7L);
			set(PvmPerformancePlugin.class, this, "partyService", party);
		}

		@Override
		Fight getDisplayFight()
		{
			return fight;
		}

		@Override
		Encounter getDisplayEncounter()
		{
			return room;
		}

		@Override
		int tick()
		{
			return tick;
		}

		void hit()
		{
			fight.recordAttackMade();
			fight.recordExpected(50, 0.5, 25, 200);
			fight.recordDamageDealt(20, 0L, true);
		}

		void share() throws Exception
		{
			final Method m = PvmPerformancePlugin.class.getDeclaredMethod("shareWithParty");
			m.setAccessible(true);
			m.invoke(this);
		}

		/** The ticks after the start something is sent on, with a hit counted on each of these. */
		List<Integer> sends(int ticks, Integer... hits) throws Exception
		{
			final int start = tick;
			sent.clear();
			for (int i = 0; i < ticks; i++, tick++)
			{
				if (Arrays.asList(hits).contains(i))
				{
					hit();
				}
				share();
			}
			final List<Integer> out = new ArrayList<>();
			sent.forEach(t -> out.add(t - start));
			return out;
		}
	}

	private static void set(Class<?> c, Object o, String name, Object value) throws Exception
	{
		final Field f = c.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

	/** RuneLite's own class, its constructor's arguments left out but these two, which it uses. */
	private static <T> T make(Class<T> c) throws Exception
	{
		final Constructor<?> k = c.getDeclaredConstructors()[0];
		k.setAccessible(true);
		final Object[] none = new Object[k.getParameterCount()];
		for (int i = 0; i < none.length; i++)
		{
			none[i] = k.getParameterTypes()[i] == EventBus.class ? new EventBus()
				: k.getParameterTypes()[i] == WSClient.class ? make(WSClient.class) : null;
		}
		return c.cast(k.newInstance(none));
	}

	private static String yours(PvmPerformancePanel p)
	{
		return PartyMeterExamples.row(p.table, SidePanelParty.YOU_NAME).damage;
	}

	/** A hit on any tick is in the table read on that tick, wherever the 5-tick step is; with none the table is as read. */
	@Test
	public void yourOwnRowHasAHitOnItsTick() throws Exception
	{
		final Plugin plugin = new Plugin();
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, new PvmPerformanceConfig()
		{
		}, null);
		plugin.hit();
		panel.onTick();
		int damage = 20;
		int between = 0;
		for (int i = 0; i < 40; i++)
		{
			final Object was = panel.party;
			final boolean hit = i % 7 == 3;
			if (hit)
			{
				plugin.hit();
				damage += 20;
			}
			panel.onTick();
			assertEquals("tick " + i, String.valueOf(damage), yours(panel));
			// The side panel's copy is the same table.
			assertTrue(panel.party == panel.table);
			final boolean step = panel.ticks % PvmPerformancePanel.UPDATE_TICKS == 0;
			between += hit && !step ? 1 : 0;
			assertEquals("read again on tick " + i, hit || step, was != panel.party);
		}
		assertTrue("hits away from the 5-tick step", between >= 4);
	}

	@Test
	public void theUpdateIsDueOnTheHitsTickWithAFloorOfTwo()
	{
		assertTrue(PartyShare.due(102, 100, true));
		assertTrue(PartyShare.due(103, 100, true));
		assertFalse("the floor", PartyShare.due(101, 100, true));
		// The last one's own tick: never twice.
		assertFalse(PartyShare.due(100, 100, true));
		for (int since = 0; since < 10; since++)
		{
			assertEquals(since >= PartyShare.INTERVAL_TICKS, PartyShare.due(100 + since, 100, false));
		}
		assertTrue(PartyShare.due(100, Integer.MIN_VALUE, false));
		assertTrue(PartyShare.due(3, 100, false));
	}

	@Test
	public void yourPartyIsSentAHitOnItsTick() throws Exception
	{
		final Plugin plugin = new Plugin();
		// The first hit, a 4-tick weapon's next two, then nothing landing: every five.
		assertEquals(Arrays.asList(0, 4, 8, 13, 18), plugin.sends(20, 0, 4, 8));
	}

	@Test
	public void aFastWeaponKeepsTheFloor() throws Exception
	{
		// Hits on every tick: every other one. One a tick after a send waits a tick, and goes though nothing lands on it.
		assertEquals(Arrays.asList(0, 2, 4, 6, 8), new Plugin().sends(10, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9));
		assertEquals(Arrays.asList(0, 2, 7), new Plugin().sends(10, 0, 1));
	}

	@Test
	public void nothingIsSentBeforeTheFirstAttackOrWithTheFightOver() throws Exception
	{
		assertEquals(Collections.emptyList(), new Plugin().sends(10));
		final Plugin over = new Plugin();
		over.hit();
		over.fight.end(false, System.currentTimeMillis());
		assertEquals(Collections.emptyList(), over.sends(10));
	}
}
