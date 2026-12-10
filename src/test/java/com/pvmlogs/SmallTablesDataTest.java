package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

/**
 * T-256: the small tables that moved from code to JSON (the pickaxe levels, the weapon-name categories, the Wardens'
 * phase-2 kinds and the rune pouch's varbits), each against the code it replaced.
 */
public class SmallTablesDataTest
{
	private static final String[] NAMES = {null, "", "Bronze pickaxe", "Iron pickaxe", "Steel pickaxe", "Black pickaxe",
		"Mithril pickaxe", "Adamant pickaxe", "Rune pickaxe", "Gilded pickaxe", "Dragon pickaxe", "Crystal pickaxe",
		"3rd age pickaxe", "Infernal pickaxe (or)", "Toxic blowpipe", "Dragon dart", "Rune knife", "Rune thrownaxe",
		"Red chinchompa", "Toktz-xil-ul", "Rune crossbow", "Dragon c'bow", "Twisted bow", "Seercull",
		"Bow of faerdhinen (c)", "Dragon hunter crossbow", "Abyssal whip", "Ironwood staff", "Blackthorn bow"};

	@Test
	public void pickaxeLevelsMatchTheOldChain()
	{
		for (String name : NAMES)
		{
			assertEquals(name, CombatCalcOld.pickaxeLevelRequirement(name), CombatCalc.pickaxeLevelRequirement(name));
		}
	}

	@Test
	public void weaponNameCategoriesMatchTheOldChain()
	{
		for (String name : NAMES)
		{
			assertEquals(name, oldByName(name), WeaponCategory.byWeaponName(name));
		}
	}

	// The checks CombatCalc.weaponCategory made before T-256.
	private static WeaponCategory oldByName(String weaponName)
	{
		if (weaponName != null)
		{
			String lower = weaponName.toLowerCase(Locale.ROOT);
			if (lower.contains("blowpipe") || lower.contains("dart") || lower.contains("knife") || lower.contains("thrownaxe")
				|| lower.contains("chinchompa") || lower.contains("toktz-xil-ul"))
			{
				return WeaponCategory.THROWN;
			}
			if (lower.contains("crossbow") || lower.contains("c'bow"))
			{
				return WeaponCategory.CROSSBOW;
			}
			if (lower.contains("bow") || lower.contains("seercull"))
			{
				return WeaponCategory.BOW;
			}
		}
		return null;
	}

	@Test
	public void wardensKindsMatchTheOldSwitch()
	{
		for (int id : new int[]{NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_RANGE,
			NpcID.TOA_WARDEN_TUMEKEN_PHASE2_MAGE, NpcID.TOA_WARDEN_TUMEKEN_PHASE2_RANGE})
		{
			assertEquals(WardensPhase2.Kind.POISE, WardensPhase2.kindOf(id));
		}
		for (int id : new int[]{NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED, NpcID.TOA_WARDEN_TUMEKEN_PHASE2_EXPOSED,
			NpcID.TOA_WARDEN_ELIDINIS_CORE, NpcID.TOA_WARDEN_TUMEKEN_CORE})
		{
			assertEquals(WardensPhase2.Kind.CORE, WardensPhase2.kindOf(id));
		}
		int kinds = 0;
		for (int id = 0; id < 20000; id++)
		{
			kinds += WardensPhase2.kindOf(id) == null ? 0 : 1;
		}
		assertEquals(8, kinds);
		assertNull(WardensPhase2.kindOf(-1));
	}

	@Test
	public void runePouchSlotsMatchTheOldArray()
	{
		List<Integer> slots = new ArrayList<>();
		for (JsonElement e : GameData.array("gear-sets.json", "runePouchSlots"))
		{
			JsonObject slot = e.getAsJsonObject();
			slots.add(GameData.id(slot, "type"));
			slots.add(GameData.id(slot, "quantity"));
		}
		assertEquals(Arrays.asList(VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_QUANTITY_1, VarbitID.RUNE_POUCH_TYPE_2,
			VarbitID.RUNE_POUCH_QUANTITY_2, VarbitID.RUNE_POUCH_TYPE_3, VarbitID.RUNE_POUCH_QUANTITY_3,
			VarbitID.RUNE_POUCH_TYPE_4, VarbitID.RUNE_POUCH_QUANTITY_4, VarbitID.RUNE_POUCH_TYPE_5,
			VarbitID.RUNE_POUCH_QUANTITY_5, VarbitID.RUNE_POUCH_TYPE_6, VarbitID.RUNE_POUCH_QUANTITY_6), slots);
	}
}
