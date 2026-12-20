package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

/**
 * T-288: the Tombs' party status can stay 1 after a raid, finished or not. A user's release log (1.0.1) filed 14 Duke
 * Sucellus kills under the Tombs after leaving an unfinished raid ({@code [24932] fight END Tumeken's Warden ... idle 100
 * ticks}); Eric's logs of 2026-12-16 and 2026-12-19 filed 8 Doom of Mokhaiotl and 58 Araxxor fights there after finished
 * ones ({@code [206624] fight END Tumeken's Warden ... target died}, then {@code [209982] fight START Doom of Mokhaiotl ...
 * raid=TOMBS_OF_AMASCUT}). So the Tombs also need the player in one of their rooms, by the region the instance is built
 * from.
 */
public class RaidTypeTest
{
	private final Map<Integer, Integer> varbits = new HashMap<>();
	private boolean instanced = true;
	private int region;

	@Test
	public void aStaleStatusOutsideTheTombsIsNoRaid()
	{
		varbits.put(VarbitID.TOA_CLIENT_PARTYSTATUS, 1);
		// An instance built from a region that isn't one of the Tombs' rooms (Duke's, the Doom's, Araxxor's): no raid.
		region = 12132;
		assertNull(RaidType.current(client()));
		region = 5269;
		assertNull(RaidType.current(client()));
	}

	@Test
	public void everyTombsRoomIsTheRaid()
	{
		varbits.put(VarbitID.TOA_CLIENT_PARTYSTATUS, 1);
		for (int room : new int[]{14160, 15698, 15700, 14162, 14164, 15186, 15188, 14674, 14676, 15184, 15696, 14672})
		{
			region = room;
			assertEquals("region " + room, RaidType.TOMBS_OF_AMASCUT, RaidType.current(client()));
		}
		// Out of the raid, the status cleared: no raid, in a Tombs region or not.
		varbits.put(VarbitID.TOA_CLIENT_PARTYSTATUS, 0);
		region = 15700;
		assertNull(RaidType.current(client()));
	}

	@Test
	public void theOtherRaidsAndTheOpenWorldAreAsBefore()
	{
		region = 12132;
		varbits.put(VarbitID.RAIDS_CLIENT_INDUNGEON, 1);
		assertEquals(RaidType.CHAMBERS_OF_XERIC, RaidType.current(client()));
		varbits.clear();
		varbits.put(VarbitID.TOB_CLIENT_WAVEPROGRESS_VAL, 1);
		assertEquals(RaidType.THEATRE_OF_BLOOD, RaidType.current(client()));
		varbits.clear();
		varbits.put(VarbitID.TOA_CLIENT_PARTYSTATUS, 1);
		region = 15700;
		instanced = false;
		assertNull(RaidType.current(client()));
	}

	// ---- the client: an instance built from one region, the player standing in it ----

	private Client client()
	{
		final WorldView view = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(),
			new Class<?>[]{WorldView.class}, (proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "isInstance":
						return true;
					case "getPlane":
						return 0;
					case "getInstanceTemplateChunks":
						// Every chunk taken from the region's south-west corner, unrotated: chunk x in bits 14 on, y in 3 on.
						final int[][][] chunks = new int[4][13][13];
						final int code = ((region >> 8) * 8 << 14) | ((region & 0xff) * 8 << 3);
						for (int[][] plane : chunks)
						{
							for (int[] row : plane)
							{
								java.util.Arrays.fill(row, code);
							}
						}
						return chunks;
					default:
						return null;
				}
			});
		final Player me = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) -> "getLocalLocation".equals(method.getName()) ? new LocalPoint(52 * 128, 52 * 128, -1)
				: null);
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "isInInstancedRegion":
						return instanced;
					case "getVarbitValue":
						return varbits.getOrDefault((Integer) args[0], 0);
					case "getLocalPlayer":
						return me;
					case "getWorldView":
						return view;
					default:
						return null;
				}
			});
	}
}
