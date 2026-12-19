package com.pvmlogs;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-282 (Eric, 2026-12-19: "Delve char phase doesnt realize I have 100% accuracy"). His log of 2026-12-16
 * ({@code pvm-debug-20261216-114609.log}, master {@code 9f65c14}, 44 Doom kills, read in place), each attack paired with
 * its hitsplat: thrown at her shield (14708) with a demonbane weapon, 260 of 260 landed; thrown at her burrowed form
 * (14709), 241 of 241, and 15 of 15 that landed after she turned back. Both editions scored them at the ordinary roll,
 * 0.76 to 0.79. The OSRS Wiki's Doom of Mokhaiotl/Strategies says the same: demonbane weapons on the shield "have 100%
 * accuracy", and while she burrows "all attacks made whilst charging are 100% accurate". Certain to land, the damage
 * roll as before (the landed hits average 22.2 and 24.1 there, against 25.3 on 14707). Judged on the form at the throw:
 * of 34 thrown at 14707 that landed on 14708, 31 landed, as 14707's roll expects.
 *
 * <p>On {@code master} the engine can't be built in a test (no item-stats seam), so this checks the rules; {@code slim}'s
 * copy also checks the engine's figures.
 */
public class DoomCertainTest
{
	private static final Gson GSON = new Gson();

	@Test
	public void theRulesReachSpecialsAndSpellsAsTheWikiSays()
	{
		final BossRules rules = BossRules.load(GSON, null);
		final List<BossRules.ModifierRule> shield = on(rules, NpcID.DOM_BOSS_SHIELDED);
		// The Blazing blowpipe's special on the shield dealt 0 twice: the shield resists a special too.
		final List<BossRules.ModifierRule> pipe = ModifierTracker.forSpecials(
			ModifierTracker.forPlayer(shield, ItemID.TOXIC_BLOWPIPE, "THROWN", "RANGED", null));
		assertEquals(1, pipe.size());
		assertEquals("the shield resists", pipe.get(0).name);
		// A demonbane weapon's special on the shield is certain; a spell isn't judged there.
		final List<BossRules.ModifierRule> bow = ModifierTracker.forPlayer(shield, ItemID.SCORCHING_BOW, "BOW", "RANGED",
			null);
		assertEquals(1.0, ModifierTracker.accuracy(ModifierTracker.forSpecials(bow), 0.3), 0);
		assertTrue(ModifierTracker.forPlayer(shield, ItemID.SCORCHING_BOW, "POWERED_STAFF", "MAGIC", null).isEmpty());
		// Burrowed: every attack, a special and a spell included.
		final List<BossRules.ModifierRule> burrowed = on(rules, NpcID.DOM_BOSS_BURROWED);
		for (String[] attack : new String[][]{{"BOW", "RANGED"}, {"POWERED_STAFF", "MAGIC"}, {"SLASH_SWORD", "SLASH"}})
		{
			final List<BossRules.ModifierRule> mods = ModifierTracker.forPlayer(burrowed, ItemID.TWISTED_BOW, attack[0],
				attack[1], null);
			assertEquals(1.0, ModifierTracker.accuracy(mods, 0.3), 0);
			assertEquals(1.0, ModifierTracker.accuracy(ModifierTracker.forSpecials(mods), 0.3), 0);
		}
	}

	/** Her modifiers that name this form (the rules list them per boss; {@link DamageModifiers} picks by npc id). */
	private static List<BossRules.ModifierRule> on(BossRules rules, int npc)
	{
		final List<BossRules.ModifierRule> out = new ArrayList<>();
		for (BossRules.ModifierRule m : rules.forNpc(npc).damageModifiers.modifiers)
		{
			if (java.util.Arrays.stream(m.npcIds).anyMatch(id -> id == npc))
			{
				out.add(m);
			}
		}
		return out;
	}

}
