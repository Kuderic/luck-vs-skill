package com.pvmlogs;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.gameval.ItemID;

/** T-236: AttackSplats's sets as they were before they moved to data/weapons.json, kept to pin the JSON. */
final class AttackSplatsSetsOld
{
	static final Set<Integer> SCYTHES = ids(ItemID.SCYTHE_OF_VITUR, ItemID.SCYTHE_OF_VITUR_UNCHARGED,
		ItemID.SCYTHE_OF_VITUR_OR, ItemID.SCYTHE_OF_VITUR_UNCHARGED_OR, ItemID.SCYTHE_OF_VITUR_BL,
		ItemID.SCYTHE_OF_VITUR_UNCHARGED_BL, ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR,
		ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR_UNCHARGED);

	static final Set<Integer> MACUAHUITLS = ids(ItemID.DUAL_MACUAHUITL, ItemID.BR_DUAL_MACUAHUITL);

	static final Set<Integer> TWO_ON_ONE_TICK = ids(ItemID.SULPHUR_BLADES, ItemID.GLACIAL_TEMOTLI,
		ItemID.EARTHBOUND_TECPATL, ItemID.BARROWS_TORAG_WEAPON, ItemID.BARROWS_TORAG_WEAPON_100,
		ItemID.BARROWS_TORAG_WEAPON_75, ItemID.BARROWS_TORAG_WEAPON_50, ItemID.BARROWS_TORAG_WEAPON_25);

	private static Set<Integer> ids(int... ids)
	{
		final Set<Integer> s = new HashSet<>();
		for (int id : ids)
		{
			s.add(id);
		}
		return Collections.unmodifiableSet(s);
	}

	private AttackSplatsSetsOld()
	{
	}
}
