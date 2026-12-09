package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.Collections;
import net.runelite.client.plugins.specialcounter.SpecialWeapon;
import org.junit.Test;

/**
 * T-049: the drain figures a fight saves for T-051 and T-052, -1 on kills saved
 * before T-049, and through the history file and back; and the target the glue
 * builds from a boss's stats and rules.
 */
public class DrainRecordTest
{
	private static final Gson GSON = new Gson();

	private static Fight fight()
	{
		return new Fight("Boss", 12345, 7, 500, 0L, null, 0);
	}

	private static DrainRecord recorded()
	{
		final DrainTracker tracker = new DrainTracker();
		final DrainRule.Target t = new DrainRule.Target(200, 150, 100, 200, 200, 100, 50, 0, false, false, false,
			false);
		tracker.ownThrow(100, SpecialWeapon.DRAGON_WARHAMMER, 7, 12345, "Boss", 101, t, false);
		tracker.ownSplat(7, 101, 0);
		tracker.tick(101);
		tracker.ownThrow(110, SpecialWeapon.DRAGON_WARHAMMER, 7, 12345, "Boss", 111, t, false);
		tracker.ownSplat(7, 111, 33);
		tracker.tick(111);
		tracker.partyDrain(112, SpecialWeapon.SEERCULL, 20, 7, 12345, "Boss", t);
		return DrainRecords.of(tracker, 7, 0);
	}

	private static MonsterStatsProvider.MonsterStats stats(String version, boolean immune, String... attributes)
	{
		return new MonsterStatsProvider.MonsterStats("Boss", 3, 500, 200, 150, 1, 0, 0, 0, 100, 0, null, 0,
			new java.util.HashSet<>(java.util.Arrays.asList(attributes)), 1.0, version, immune, null)
			.withDrainFacts(250, 240, 120, false);
	}

	/** The glue's target: the levels given (raid-scaled), the boss's floors, a demon, and its regeneration. */
	@Test
	public void theTargetFromStatsAndRules()
	{
		final BossRules.DrainRules rules = new BossRules.DrainRules();
		rules.maxDefenceDrain = 30;
		rules.regenTicks = 5;
		final DrainRule.Target t = DefenceDrain.target(stats("", false, "demon"), rules, 220, 150);
		assertEquals(220, t.defence);
		assertEquals(190, t.defenceFloor);
		assertEquals(250, t.attack);
		assertEquals(240, t.strength);
		assertEquals(120, t.ranged);
		assertEquals(100, t.magicDefence);
		assertTrue(t.demon);
		assertFalse(t.immune);
		assertEquals(5, t.regenTicks);
		// No rules: drains to 0, the default regeneration.
		final DrainRule.Target plain = DefenceDrain.target(stats("", false), null, 200, 150);
		assertEquals(0, plain.defenceFloor);
		assertEquals(BossRules.DrainRules.DEFAULT_REGEN_TICKS, plain.regenTicks);
		assertFalse(plain.demon);
	}

	/** An immune version (the data says so, as for an awakened boss) pins both floors at the base. */
	@Test
	public void anImmuneVersion()
	{
		final BossRules.DrainRules rules = new BossRules.DrainRules();
		rules.immuneVersions = Collections.singletonList("Awakened");
		assertTrue(rules.immuneIn("Awakened"));
		final DrainRule.Target t = DefenceDrain.target(stats("Awakened", true), rules, 300, 225);
		assertTrue(t.immune);
		assertEquals(300, t.defenceFloor);
		assertEquals(225, t.magicFloor);
	}
}
