package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import java.util.List;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/** T-236: GearBonusCalc's item and npc sets moved to data/gear-sets.json; every id answers as the old code ({@link GearBonusCalcOld}). */
public class GearBonusCalcDataTest
{
	private static String bonus(GearBonus b)
	{
		return b.isNone() ? "none" : b.getAccuracy() + "/" + b.getDamage();
	}

	@Test
	public void everyItemIsInTheSetsItWasIn()
	{
		final List<Integer> items = GameIds.all(ItemID.class);
		for (int id : items)
		{
			final String at = "item " + id;
			assertEquals(at, GearBonusCalcOld.CRYSTAL_BOWS.contains(id), GearBonusCalc.CRYSTAL_BOWS.contains(id));
			assertEquals(at, GearBonusCalcOld.CRYSTAL_HELMS.contains(id), GearBonusCalc.CRYSTAL_HELMS.contains(id));
			assertEquals(at, GearBonusCalcOld.CRYSTAL_BODIES.contains(id), GearBonusCalc.CRYSTAL_BODIES.contains(id));
			assertEquals(at, GearBonusCalcOld.CRYSTAL_LEGS.contains(id), GearBonusCalc.CRYSTAL_LEGS.contains(id));
			assertEquals(at, GearBonusCalcOld.isKeris(id), GearBonusCalc.isKeris(id));
			assertEquals(at, GearBonusCalcOld.SMOKE_STAVES.contains(id), GameData.idSet("gear-sets.json", "smokeStaves").contains(id));
			assertEquals(at, GearBonusCalcOld.isDragonHunterCrossbow(id),
				GameData.idSet("gear-sets.json", "dragonHunterCrossbows").contains(id));
			assertEquals(at, GearBonusCalcOld.isObsidianWeapon(id), GameData.idSet("gear-sets.json", "obsidianWeapons").contains(id));
			for (Spell spell : Spell.values())
			{
				assertEquals(at + " " + spell, GearBonusCalcOld.chargeCapeFits(spell, id), GearBonusCalc.chargeCapeFits(spell, id));
			}
			for (AttackType type : AttackType.values())
			{
				assertEquals(at + " " + type, bonus(GearBonusCalcOld.demonbaneWeapon(type, id)),
					bonus(GearBonusCalc.demonbaneWeapon(type, id)));
			}
		}
		for (int id : GameIds.all(NpcID.class))
		{
			for (String name : new String[]{null, "Yama", "Duke Sucellus", "Void Flare", "Imp", "Ice demon"})
			{
				assertEquals("npc " + id, GearBonusCalcOld.demonbaneEffectiveness(id, name),
					GearBonusCalc.demonbaneEffectiveness(id, name));
			}
		}
	}
}
