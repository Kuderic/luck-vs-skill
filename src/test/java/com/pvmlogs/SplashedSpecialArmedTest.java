package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.HashMap;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-305 (Eric, 2026-12-23: "my ayak specs at the start did not show up in the side panel. The first one missed"): a
 * Soul Rend that misses shows nothing, so it is booked from its energy falling (T-145), at the npc the player is
 * interacting with. With the player interacting with nothing as the energy fell, nothing was set to wait for it and
 * the miss was never booked. It waits at the fight's target then.
 *
 * <p>How often, from the full edition's logs of 2026-12-16 to 12-23: 38 of the player's Soul Rends missed; 17 were
 * booked ({@code SPLASHED SPECIAL ... booked as a miss}) and 21 left no line at all, 20 of them with no experience
 * on the throw tick or the next. Every way out of the booking that comes after the wait is set writes a line there,
 * so for those 20 the wait was never set. That the cause is the player's interaction is read from the code, not seen
 * in a log: the log doesn't print it.
 *
 * <p>The plugin is built bare and its own {@code noteSpecialEnergy} is run, with a stand-in client.
 */
public class SplashedSpecialArmedTest
{
	private static final int EYE_OF_AYAK = 31113;
	private static final int TICK = 88737;

	private int energy = 270;
	private Actor interacting;

	private final Player me = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
		(proxy, method, args) -> "getInteracting".equals(method.getName()) ? interacting : null);

	private final Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
		(proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "getVarpValue":
					return (int) args[0] == VarPlayerID.SA_ENERGY ? energy : 0;
				case "getTickCount":
					return TICK;
				case "getLocalPlayer":
					return me;
				default:
					return null;
			}
		});

	private static NPC npc(int index)
	{
		return (NPC) Proxy.newProxyInstance(NPC.class.getClassLoader(), new Class<?>[]{NPC.class},
			(proxy, method, args) -> "getIndex".equals(method.getName()) ? (Object) index : null);
	}

	private static <T> T bare(Class<T> type) throws Exception
	{
		final Field f = Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		return type.cast(((Unsafe) f.get(null)).allocateInstance(type));
	}

	private static void set(Object o, String name, Object value) throws Exception
	{
		final Field f = o.getClass().getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

	private static Object get(Object o, String name) throws Exception
	{
		final Field f = o.getClass().getDeclaredField(name);
		f.setAccessible(true);
		return f.get(o);
	}

	/** The plugin with the Eye of Ayak in hand and 52% energy read, and this npc as its fight's target. */
	private PvmPerformancePlugin plugin(NPC target) throws Exception
	{
		final CombatCalc calc = bare(CombatCalc.class);
		set(calc, "client", client);
		set(calc, "memoTick", TICK);
		set(calc, "memoLoadout", ShortForms.worn(null, null).with(EquipmentInventorySlot.WEAPON, EYE_OF_AYAK));
		final PvmPerformancePlugin plugin = bare(PvmPerformancePlugin.class);
		set(plugin, "client", client);
		set(plugin, "combatCalc", calc);
		set(plugin, "specEnergy", 520);
		set(plugin, "weaponByTick", new HashMap<Integer, Integer>());
		set(plugin, "specWeaponByDrop", new HashMap<Integer, Integer>());
		set(plugin, "unspentSpecDrops", new ArrayDeque<Integer>());
		set(plugin, "recentSpecDrops", new ArrayDeque<Integer>());
		set(plugin, "targetNpc", target);
		return plugin;
	}

	/** The npc the miss waits at once the energy has fallen, or null where nothing waits. */
	private static NPC waitsAt(PvmPerformancePlugin plugin) throws Exception
	{
		final Method m = PvmPerformancePlugin.class.getDeclaredMethod("noteSpecialEnergy");
		m.setAccessible(true);
		m.invoke(plugin);
		final Object pending = get(plugin, "pendingSpecial");
		if (pending == null)
		{
			return null;
		}
		assertEquals(TICK, get(pending, "tick"));
		assertSame(SpecialAttack.EYE_OF_AYAK, get(pending, "special"));
		return (NPC) get(pending, "npc");
	}

	@Test
	public void interactingWithNothingItWaitsAtTheFightsTarget() throws Exception
	{
		final NPC warden = npc(40401);
		assertSame(warden, waitsAt(plugin(warden)));
	}

	@Test
	public void theNpcThePlayerIsInteractingWithComesFirst() throws Exception
	{
		final NPC warden = npc(40401);
		final NPC other = npc(7);
		interacting = other;
		assertSame(other, waitsAt(plugin(warden)));
	}

	@Test
	public void withNoTargetAndNoInteractionNothingWaits() throws Exception
	{
		assertNull(waitsAt(plugin(null)));
	}

	@Test
	public void energyThatRoseIsNoSpecial() throws Exception
	{
		energy = 620;
		assertNull(waitsAt(plugin(npc(40401))));
	}
}
