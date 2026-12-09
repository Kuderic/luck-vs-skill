package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import java.util.Arrays;
import java.util.HashSet;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/** T-256: the Dizana's quiver sets in gear-sets.json against the Java sets CombatCalc and Loadout had before. */
public class QuiverCapesDataTest
{
	@Test
	public void theSetsMatchTheOldOnes()
	{
		assertEquals(new HashSet<>(Arrays.asList(ItemID.DIZANAS_QUIVER_CHARGED, ItemID.DIZANAS_QUIVER_CHARGED_TROUVER,
			ItemID.DIZANAS_QUIVER_INFINITE, ItemID.DIZANAS_QUIVER_INFINITE_TROUVER, ItemID.SKILLCAPE_MAX_DIZANAS,
			ItemID.SKILLCAPE_MAX_DIZANAS_TROUVER)), GameData.idSet("gear-sets.json", "sunfireCapes"));
		assertEquals(new HashSet<>(Arrays.asList(ItemID.DIZANAS_QUIVER_UNCHARGED, ItemID.DIZANAS_QUIVER_UNCHARGED_TROUVER,
			ItemID.DIZANAS_QUIVER_CHARGED, ItemID.DIZANAS_QUIVER_CHARGED_TROUVER, ItemID.DIZANAS_QUIVER_INFINITE,
			ItemID.DIZANAS_QUIVER_INFINITE_TROUVER, ItemID.SKILLCAPE_MAX_DIZANAS, ItemID.SKILLCAPE_MAX_DIZANAS_TROUVER)),
			GameData.idSet("gear-sets.json", "quiverCapes"));
	}
}
