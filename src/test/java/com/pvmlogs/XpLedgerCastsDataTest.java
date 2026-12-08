package com.pvmlogs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** T-236: XpLedger's casts moved to data/casts.json; the names and experience are the old arrays, in their order. */
public class XpLedgerCastsDataTest
{
	@Test
	public void theCastsAreTheOldOnes()
	{
		assertArrayEquals(new String[]{
			"Resurrect Greater thrall", "Death Charge", "Vengeance", "Spellbook Swap",
			"Resurrect Superior thrall", "Resurrect Lesser thrall", "Mark of Darkness", "Ward of Arceuus",
			"Shadow Veil", "Vile Vigour", "Lesser Corruption", "Greater Corruption", "Vengeance Other",
			"Demonic Offering", "Sinister Offering"}, XpLedger.CAST_NAMES);
		assertArrayEquals(new int[]{
			88, 90, 112, 130,
			70, 55, 70, 83,
			58, 76, 75, 95, 108,
			175, 180}, XpLedger.CAST_XP);
		assertEquals("Mark of Darkness", XpLedger.CAST_NAMES[XpLedger.MARK]);
	}
}
