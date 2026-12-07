package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.List;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * T-229: four misses from Eric's ToA and Yama logs of 2026-11-29 and 12-01.
 * <ul>
 * <li>Yama: a Purging staff cast thrown on the tick of a switch from the Eye
 * of Ayak or the Soulflame horn was scored as that weapon's (max 32 for a 49,
 * 16 for a 25); its Magic carries Dark Demonbane's base, which neither
 * pays.</li>
 * <li>Elidinis' Warden at P2: her magic defence bonus of -30 was floored at 0,
 * so the Eye of Ayak's poise share read 27-28% where her max-poise splats say
 * 30%.</li>
 * <li>The Path of Apmeken: its baboons take the player's max hit from their
 * weak style (wiki), and an attack read at a baboon before its fight opened
 * was capped twice.</li>
 * <li>Akkha: his damage stops at each 20% of his hitpoints, and he takes
 * nothing there while a shadow is up.</li>
 * </ul>
 */
public class ToaAndPurgingStaffTest
{
	private static final int INDEX = 46224;
	private static BossRules rules;

	@BeforeClass
	public static void load()
	{
		rules = BossRules.load(new Gson(), null);
	}

	// ---- Yama: the spell's base in a throw's Magic ----

	/** One tick's drops closed into an award, and the spell base it carries. */
	private static double spellBase(int defence, int hitpoints, int magic, double bonus)
	{
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.DEFENCE, defence);
		ledger.add(Skill.HITPOINTS, hitpoints);
		ledger.add(Skill.MAGIC, magic);
		assertNotNull(ledger.close(100, 14176, bonus, null));
		return ledger.spellBaseOn(100);
	}

	@Test
	public void aDarkDemonbaneCarriesItsBaseAndTheEyeOfAyakNone()
	{
		// [74985]: a 49 cast defensively at x1.825 paid Defence 89, Hitpoints 119, Magic 163: 44 over 1.33 a point.
		assertEquals(44, spellBase(89, 119, 163, 1.825), 1.0);
		// [71617]: a 25 paid 46, 61 and 104: 43 over.
		assertEquals(43, spellBase(46, 61, 104, 1.825), 1.0);
		// [70591]: the Eye of Ayak's 21 paid Magic 52 and Hitpoints 51 with Defence 38: nothing over its share.
		assertEquals(0, spellBase(38, 51, 52, 1.825), 1.5);
		// No award on that tick: nothing.
		assertEquals(0, new XpLedger().spellBaseOn(100), 0);
	}

	@Test
	public void aSpellCastOnTheSwitchTickIsTheNewWeapons()
	{
		// The weapon before had no spell in hand, and the throw paid a spell's base: the spell after the switch.
		assertTrue(PvmPerformancePlugin.spellCastAfterSwitch(44, true, null));
		// A powered staff's own attack pays no base: the weapon before threw it (T-065).
		assertFalse(PvmPerformancePlugin.spellCastAfterSwitch(0.5, true, null));
		// Staff to staff, each with a spell in hand: T-065 as before.
		assertFalse(PvmPerformancePlugin.spellCastAfterSwitch(44, true, Spell.values()[0]));
		// A tick that wasn't read says nothing.
		assertFalse(PvmPerformancePlugin.spellCastAfterSwitch(44, false, null));
	}

	// ---- Elidinis' Warden: a negative magic defence bonus ----

	@Test
	public void aNegativeMagicDefenceBonusIsntFlooredAtNought()
	{
		// Her -30 (the DPS calc's data) stays -30: (190 + 9) x 34 = 6,766, not (190 + 9) x 64 = 12,736.
		assertEquals(-30, CombatCalc.magicDefenceWithChange(-30, 0));
		// T-087's burn stacks still take a positive bonus no lower than 0.
		assertEquals(0, CombatCalc.magicDefenceWithChange(10, -20));
		assertEquals(30, CombatCalc.magicDefenceWithChange(50, -20));
		// And leave a bonus already below 0 where it is.
		assertEquals(-30, CombatCalc.magicDefenceWithChange(-30, -20));
		assertEquals(8, CombatCalc.magicDefenceWithChange(5, 3));
	}

	@Test
	public void herPoiseShareForTheEyeIsThirtyPercent()
	{
		// Raid level 345: her magic defence roll x (250 + 345) / 250.
		final int defenceRoll = RaidScaling.tombsDefenceRoll(199 * 34, 11753, 345);
		assertEquals(16103, defenceRoll);
		// The Eye's attack roll 31,824 (Eric's log): 30%, so 12 to 20 of its max 41. The max-poise splats read 20.
		final int share = ModifierTracker.wardensPoisePercent(31824, defenceRoll);
		assertEquals(30, share);
		assertEquals(20, 41 * (share + 20) / 100);
		// At the floored bonus it read 27%, a top of 19.
		assertEquals(27, ModifierTracker.wardensPoisePercent(31824, 30311));
	}

	// ---- The Path of Apmeken's baboons ----

	private static List<BossRules.ModifierRule> taken(int npcId, String style, int weapon, String category,
		String attackType)
	{
		final BossRules.Boss boss = rules.forNpc(npcId);
		assertNotNull(boss);
		final List<BossRules.ModifierRule> mods = new ModifierTracker(null).applying(INDEX, boss.damageModifiers, npcId,
			style, 100, 101, false, (id, range) -> false);
		return ModifierTracker.forPlayer(mods, weapon, category, attackType, attackType);
	}

	private static boolean maxHit(List<BossRules.ModifierRule> mods)
	{
		for (BossRules.ModifierRule m : mods)
		{
			if (Boolean.TRUE.equals(m.guaranteedMax))
			{
				return true;
			}
		}
		return false;
	}

	@Test
	public void eachBaboonTakesTheMaxFromItsWeakStyleOnly()
	{
		final int bow = ItemID.BOW_OF_FAERDHINEN;
		final int eye = ItemID.EYE_OF_AYAK;
		final int keris = ItemID.KERIS_PARTISAN;
		// Brawlers: magic.
		for (int id : new int[]{11709, 11712})
		{
			assertTrue(maxHit(taken(id, "MAGIC", eye, "POWERED_STAFF", "MAGIC")));
			assertFalse(maxHit(taken(id, "RANGED", bow, "BOW", "RANGED")));
		}
		// Throwers: melee.
		for (int id : new int[]{11710, 11713})
		{
			assertTrue(maxHit(taken(id, "MELEE", keris, "STAB_SWORD", "STAB")));
			assertFalse(maxHit(taken(id, "RANGED", bow, "BOW", "RANGED")));
		}
		// Mages, the Shaman and the Cursed Baboon: ranged.
		for (int id : new int[]{11711, 11714, 11715, 11717})
		{
			assertTrue(maxHit(taken(id, "RANGED", bow, "BOW", "RANGED")));
			assertFalse(maxHit(taken(id, "MAGIC", eye, "POWERED_STAFF", "MAGIC")));
		}
		// The Thrall and the Volatile Baboon: no rule.
		assertNull(rules.forNpc(11718));
		assertNull(rules.forNpc(11716));
	}

	@Test
	public void aRowKeepsTheCapTheCalculatorReadItAt()
	{
		// Nothing counted yet: the calculator's own cap (a Brawler's 25), not -1, so the landing doesn't cap it again.
		assertEquals(25, PvmPerformancePlugin.rowCap(-1, 25));
		// The count's, where it has one.
		assertEquals(4, PvmPerformancePlugin.rowCap(4, 2));
		// Neither capped.
		assertEquals(-1, PvmPerformancePlugin.rowCap(-1, -1));
		// The landing cap leaves figures read at the cap they land at alone: the Brawler's 15.17 ...
		assertNull(LandingCap.recap(49, 0.82, 15.17, 106.1, 25, 25));
		// ... where with -1 it took them as uncapped and capped them again ([34805]: 15.17 to 10.26).
		final double[] twice = LandingCap.recap(49, 0.82, 15.17, 106.1, -1, 25);
		assertNotNull(twice);
		assertTrue(twice[0] < 11);
	}

	// ---- Akkha ----

	private static final int[] AKKHA = {80, 60, 40, 20};

	@Test
	public void akkhasDamageStopsAtEachFifthOfHisHitpoints()
	{
		// 905 of 1120: no more than the 9 above 896 ([34129]: a shot paid 13, its splat 9).
		assertEquals(9, BossRules.PhaseCaps.cap(905, 1120, AKKHA));
		// On 896, the next is 672.
		assertEquals(224, BossRules.PhaseCaps.cap(896, 1120, AKKHA));
		// Below the last threshold, all of it; the final stand's 224 too.
		assertEquals(100, BossRules.PhaseCaps.cap(100, 1120, AKKHA));
		assertEquals(224, BossRules.PhaseCaps.cap(224, 1120, AKKHA));
		// Nothing known, nothing changed.
		assertEquals(-1, BossRules.PhaseCaps.cap(-1, 1120, AKKHA));
		assertTrue(BossRules.PhaseCaps.onThreshold(672, 1120, AKKHA));
		assertFalse(BossRules.PhaseCaps.onThreshold(673, 1120, AKKHA));
	}

	@Test
	public void everyAkkhaFormHasThePhasesAndTheShadowsDont()
	{
		for (int id = 11789; id <= 11795; id++)
		{
			final BossRules.PhaseCaps caps = CombatCalc.phaseCaps(rules, id);
			assertNotNull("npc " + id, caps);
			assertEquals(4, caps.percents.length);
			assertEquals(11797, caps.invulnerableWhileNpcs[0]);
		}
		assertNull(CombatCalc.phaseCaps(rules, 11797));
	}
}
