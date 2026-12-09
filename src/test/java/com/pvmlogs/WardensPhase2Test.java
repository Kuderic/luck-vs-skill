package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import com.google.gson.Gson;
import java.util.List;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-172: the Wardens' phase 2 in its own units. Eric's duo raid (2026-11-04 15:19 log, build 8e328d6): the core's
 * splats summed 1148 as A, while E scored the attacks on the core at five times (6340), so the fight read z -263. Now
 * poise, the core and what it passed on to her are kept apart, each part's A and E in one unit.
 */
public class WardensPhase2Test
{
	private static final BossRules RULES = BossRules.load(new Gson(), null);

	private static Fight fight(int npcId)
	{
		return new Fight("Elidinis' Warden", npcId, 1, 320, 0L, null, 0);
	}

	@Test
	public void eitherWardensPhase2IdsTakeTheSamePath()
	{
		assertSame(WardensPhase2.Kind.POISE, WardensPhase2.kindOf(NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE));
		assertSame(WardensPhase2.Kind.POISE, WardensPhase2.kindOf(NpcID.TOA_WARDEN_ELIDINIS_PHASE2_RANGE));
		assertSame(WardensPhase2.Kind.POISE, WardensPhase2.kindOf(NpcID.TOA_WARDEN_TUMEKEN_PHASE2_MAGE));
		assertSame(WardensPhase2.Kind.POISE, WardensPhase2.kindOf(NpcID.TOA_WARDEN_TUMEKEN_PHASE2_RANGE));
		assertSame(WardensPhase2.Kind.CORE, WardensPhase2.kindOf(NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED));
		assertSame(WardensPhase2.Kind.CORE, WardensPhase2.kindOf(NpcID.TOA_WARDEN_TUMEKEN_PHASE2_EXPOSED));
		assertSame(WardensPhase2.Kind.CORE, WardensPhase2.kindOf(NpcID.TOA_WARDEN_ELIDINIS_CORE));
		assertSame(WardensPhase2.Kind.CORE, WardensPhase2.kindOf(NpcID.TOA_WARDEN_TUMEKEN_CORE));
		assertNull(WardensPhase2.kindOf(NpcID.TOA_WARDEN_TUMEKEN_PHASE3));
		// Tumeken's core is the same rule as Elidinis': the hit at its own value.
		final List<BossRules.ModifierRule> mods = new ModifierTracker().applying(9,
			RULES.forNpc(NpcID.TOA_WARDEN_TUMEKEN_PHASE2_EXPOSED).damageModifiers, NpcID.TOA_WARDEN_TUMEKEN_PHASE2_EXPOSED,
			"MELEE", 100, 100, false, (id, range) -> false);
		assertEquals(48.0, ModifierTracker.moments(mods, new int[]{48}, 1.0, Integer.MAX_VALUE).mean, 1e-9);
	}

	@Test
	public void aMaxPoiseSplatAtAnExactTopIsNotOverIt()
	{
		// The bowfa's 50 at a share of 40%: 60% is 30 exactly, and its max-poise splat was 30 (type 55, [84435]'s fight).
		final List<BossRules.ModifierRule> raw = new ModifierTracker().applying(9,
			RULES.forNpc(NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE).damageModifiers, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE,
			"RANGED", 100, 100, false, (id, range) -> false);
		final List<BossRules.ModifierRule> at40 = ModifierTracker.withPoise(raw, 40);
		assertEquals(30, ModifierTracker.max(at40, 50));
		assertEquals(20, ModifierTracker.rollFloor(at40, 50));
		// Where 60% isn't whole the top is truncated, as the DPS calc has it (Math.trunc(max * (m + 20) / 100)): 44 at 45%
		// is 19, where Eric's max-poise splats were 20. Left as the DPS calc has it: see the PR.
		assertEquals(19, ModifierTracker.max(ModifierTracker.withPoise(raw, 25), 44));
	}

}
