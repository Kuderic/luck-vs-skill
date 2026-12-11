package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

/**
 * T-262, from Eric's duo Tombs of Amascut of 2026-12-10 (raid level 350; slim 0663470 and master 63d68ab side by side,
 * read in place, nothing copied): the party a Tombs raid is scaled for is its non-zero party slots. Both editions read
 * the slots 27,27,0,0,0,0,0,0 at Zebak and took the party as 1 (1570); his bar read 2990, Akkha's 2150 (1130 as 1).
 */
public class TombsPartySizeTest
{
	private static Client client(Map<Integer, Integer> varbits)
	{
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) -> "getVarbitValue".equals(method.getName()) ? varbits.getOrDefault((Integer) args[0], 0)
				: method.getReturnType() == int.class ? 0 : method.getReturnType() == boolean.class ? false : null);
	}

	@Test
	public void theDuosBarsFitAPartyOfTwo()
	{
		assertEquals(2990, RaidScaling.tombsHitpoints(580, NpcID.TOA_ZEBAK, 350, 2, 2));
		assertEquals(2150, RaidScaling.tombsHitpoints(400, NpcID.AKKHA_MELEE, 350, 3, 2));
		// What both editions read with the party taken as 1.
		assertEquals(1570, RaidScaling.tombsHitpoints(580, NpcID.TOA_ZEBAK, 350, 2, 1));
		assertEquals(1130, RaidScaling.tombsHitpoints(400, NpcID.AKKHA_MELEE, 350, 3, 1));
	}

	@Test
	public void thePartyIsTheSlotsThatArentZero()
	{
		final Map<Integer, Integer> varbits = new HashMap<>();
		assertEquals(0, RaidScaling.tombsPartySize(client(varbits)));
		varbits.put(VarbitID.TOA_CLIENT_P0, 27);
		varbits.put(VarbitID.TOA_CLIENT_P1, 27);
		assertEquals(2, RaidScaling.tombsPartySize(client(varbits)));
		varbits.put(VarbitID.TOA_CLIENT_P1, 12);
		varbits.put(VarbitID.TOA_CLIENT_P7, 3);
		assertEquals(3, RaidScaling.tombsPartySize(client(varbits)));
	}

	@Test
	public void hitpointsInTheRaidTakeTheParty()
	{
		final Map<Integer, Integer> varbits = new HashMap<>();
		varbits.put(VarbitID.TOA_CLIENT_CRONDIS_LEVEL, 2);
		varbits.put(VarbitID.TOA_CLIENT_P0, 27);
		varbits.put(VarbitID.TOA_CLIENT_P1, 27);
		RaidScaling.setTombsRaidLevel(350);
		try
		{
			assertEquals(2990, RaidScaling.hitpoints(client(varbits), 580, NpcID.TOA_ZEBAK, null));
			// No slot read (solo, or before the varbits arrive): a party of 1, as before.
			varbits.remove(VarbitID.TOA_CLIENT_P0);
			varbits.remove(VarbitID.TOA_CLIENT_P1);
			assertEquals(1570, RaidScaling.hitpoints(client(varbits), 580, NpcID.TOA_ZEBAK, null));
		}
		finally
		{
			RaidScaling.setTombsRaidLevel(0);
		}
	}
}
