package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.runelite.api.Client;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-301 (Eric, 2026-12-23: "after wardens phase 3 and we leave the raid, wardens: phase 2 shows up in the side"): the
 * room on show once a raid begins or ends is the last one something was thrown in.
 *
 * <p>The plugin is built bare, with a client that only answers whether the player is in the Chambers, and its own
 * {@code openEncounterFor} and {@code trackRaid} are run on it, so the rooms are opened and ended by the plugin's code.
 */
public class LastRoomOnShowTest
{
	private boolean inChambers;

	private final Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
		(proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "isInInstancedRegion":
					return inChambers;
				case "getVarbitValue":
					return inChambers && (int) args[0] == VarbitID.RAIDS_CLIENT_INDUNGEON ? 1 : 0;
				default:
					return null;
			}
		});

	private PvmPerformancePlugin plugin(RaidType in) throws Exception
	{
		final Field f = Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		final PvmPerformancePlugin plugin = (PvmPerformancePlugin) ((Unsafe) f.get(null))
			.allocateInstance(PvmPerformancePlugin.class);
		set(plugin, "client", client);
		set(plugin, "raidType", in);
		return plugin;
	}

	private static void set(Object o, String name, Object value) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

	/** A fight opened on this npc, filed under its room by the plugin; {@code attacked} books one attack in it. */
	private static Fight open(PvmPerformancePlugin plugin, String name, int npc, int index, RaidType raid, boolean attacked)
		throws Exception
	{
		final Fight fight = new Fight(name, npc, index, 500, 1_000L * index, raid, 1);
		final Method m = PvmPerformancePlugin.class.getDeclaredMethod("openEncounterFor", Fight.class, long.class);
		m.setAccessible(true);
		m.invoke(plugin, fight, 1_000L * index);
		if (attacked)
		{
			fight.recordAttackMade();
			fight.recordExpected(40, 0.8, 16.0, 200);
		}
		return fight;
	}

	private static void trackRaid(PvmPerformancePlugin plugin) throws Exception
	{
		final Method m = PvmPerformancePlugin.class.getDeclaredMethod("trackRaid", long.class);
		m.setAccessible(true);
		m.invoke(plugin, 99_000L);
	}

	private static String onShow(PvmPerformancePlugin plugin)
	{
		final Encounter room = plugin.getDisplayEncounter();
		return room == null ? null : room.getName();
	}

	@Test
	public void theRaidsLastRoomStaysOnShowOnceTheRaidIsLeft() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin(RaidType.TOMBS_OF_AMASCUT);
		open(plugin, "Elidinis' Warden", NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE, 1, RaidType.TOMBS_OF_AMASCUT, true);
		assertEquals("Wardens: phase 2", onShow(plugin));
		open(plugin, "Elidinis' Warden", NpcID.TOA_WARDEN_ELIDINIS_PHASE3, 2, RaidType.TOMBS_OF_AMASCUT, true)
			.end(true, 50_000L);
		assertEquals("Wardens: phase 3", onShow(plugin));

		// Out of the raid: the client no longer reads one.
		trackRaid(plugin);

		assertEquals("Wardens: phase 3", onShow(plugin));
		assertTrue(plugin.getDisplayEncounter().isEnded());
	}

	@Test
	public void aBossKilledOutsideStaysOnShowIntoARaidUntilItsFirstRoomIsUnderWay() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin(null);
		open(plugin, "Vorkath", NpcID.VORKATH, 1, null, true).end(true, 50_000L);
		assertEquals("Vorkath", onShow(plugin));

		inChambers = true;
		trackRaid(plugin);
		assertEquals("Vorkath", onShow(plugin));

		// The first room opens on a look: nothing thrown yet, so the kill before is still what is on show.
		final Fight tekton = open(plugin, "Tekton", NpcID.RAIDS_TEKTON_FIGHTING_STANDARD, 2, RaidType.CHAMBERS_OF_XERIC, false);
		assertEquals("Vorkath", onShow(plugin));
		tekton.recordAttackMade();
		tekton.recordExpected(40, 0.8, 16.0, 200);
		assertEquals("Tekton", onShow(plugin));
	}

	@Test
	public void aRoomNothingWasThrownInDoesNotTakeThePlace() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin(RaidType.TOMBS_OF_AMASCUT);
		open(plugin, "Elidinis' Warden", NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE, 1, RaidType.TOMBS_OF_AMASCUT, true);
		open(plugin, "Elidinis' Warden", NpcID.TOA_WARDEN_ELIDINIS_PHASE3, 2, RaidType.TOMBS_OF_AMASCUT, false);

		trackRaid(plugin);

		assertEquals("Wardens: phase 2", onShow(plugin));
	}

	@Test
	public void withNothingFoughtNothingIsOnShow() throws Exception
	{
		final PvmPerformancePlugin plugin = plugin(RaidType.TOMBS_OF_AMASCUT);
		trackRaid(plugin);
		assertNull(onShow(plugin));
	}
}
