package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.List;
import net.runelite.api.gameval.NpcID;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * T-283 (Eric, 2026-12-19: "Vorkath luck reads low because it doesnt know about the 50% dr during special acid"). His log
 * of 2026-12-16 ({@code pvm-debug-20261216-114609.log}, master {@code 9f65c14}, 15 kills, the Dragon hunter crossbow with
 * ruby and diamond bolts (e), read in place), each attack paired with its splat by the tick it landed, counted from the
 * tick the acid spit (animation 7957) first shows:
 * <ul>
 * <li>landing 3 or 4 ticks after it: 49, 58, 40, 37, 44 and a ruby's 100 among 12 landed, over half the max of 63: not
 * halved;</li>
 * <li>landing 6 to 30 ticks after it: 81 landed, none over 31 but two rubies' 40 (of 81) and 44 (of 89): halved, rounded
 * down;</li>
 * <li>landing 33 ticks after it, thrown as 7957 ends: 53 and 35: not halved.</li>
 * </ul>
 * The OSRS Wiki's Vorkath/Strategies: "the halved damage he takes during this special attack".
 */
public class VorkathAcidTest
{
	private static final int VORKATH = NpcID.VORKATH;
	private static final int INDEX = 46789;
	private static final int SPIT = 1000;
	private static BossRules.DamageModifierRules rules;

	@BeforeClass
	public static void load()
	{
		final BossRules.Boss boss = BossRules.load(new Gson(), null).forNpc(VORKATH);
		assertNotNull(boss);
		rules = boss.damageModifiers;
		assertNotNull(rules);
	}

	private static List<BossRules.ModifierRule> landing(ModifierTracker tracker, int lands)
	{
		return tracker.applying(INDEX, rules, VORKATH, "RANGED", lands - 3, lands, false, (id, range) -> false);
	}

	private static ModifierTracker spat()
	{
		final ModifierTracker tracker = new ModifierTracker(line -> { });
		tracker.onBossAnim(INDEX, "Vorkath", rules, 7957, SPIT);
		return tracker;
	}

	@Test
	public void theAcidHalvesWhatLandsFromItsFifthTickToItsThirtieth()
	{
		final ModifierTracker tracker = spat();
		for (int after = 0; after <= 40; after++)
		{
			final boolean halved = after >= 5 && after <= 30;
			assertEquals("landing " + after + " ticks after the spit", halved ? 1 : 0,
				landing(tracker, SPIT + after).size());
		}
		// The spit's animation seen again while the window is open doesn't stretch it.
		tracker.onBossAnim(INDEX, "Vorkath", rules, 7957, SPIT + 20);
		assertTrue(landing(tracker, SPIT + 31).isEmpty());
	}

	@Test
	public void aHitAndARubyAreHalvedRoundedDownAsTheLogShows()
	{
		final List<BossRules.ModifierRule> acid = landing(spat(), SPIT + 10);
		assertEquals("acid halves it", acid.get(0).name);
		assertTrue(acid.get(0).hiddenLive);
		assertEquals(31, ModifierTracker.max(acid, 63));
		// Ruby procs seen in the window: 40 where the proc was 81, 44 where it was 89.
		assertEquals(40, ModifierTracker.max(acid, 81));
		assertEquals(44, ModifierTracker.max(acid, 89));
		// The ordinary average: each roll 0 to 63 (a landed 0 pushed to 1) halved, rounded down, at the accuracy.
		double sum = 0;
		for (int roll = 0; roll <= 63; roll++)
		{
			sum += Math.max(roll, 1) / 2;
		}
		final double expected = 0.8 * sum / 64;
		assertEquals(expected, ModifierTracker.moments(acid, new int[]{63}, 0.8, Integer.MAX_VALUE, true, 0).mean, 1e-9);
		// Outside it, as before.
		assertTrue(landing(spat(), SPIT + 3).isEmpty());
		assertTrue(landing(new ModifierTracker(line -> { }), SPIT + 10).isEmpty());
	}

	@Test
	public void itIsHiddenLiveAndReachesASpecial()
	{
		final List<BossRules.ModifierRule> acid = landing(spat(), SPIT + 10);
		assertEquals(1, ModifierTracker.forSpecials(acid).size());
	}
}
