package com.pvmlogs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

/**
 * T-285: attacks booked that were never made, with a party member on the player's tile.
 *
 * <p>The report: a party member's saved logs (release 1.0.1) of a duo Tombs raid. The Wardens' phase 2, where nothing
 * can miss ({@code acc 1.000} on every line): {@code attempts=61 hits=52}, {@code z -8.33}. Phase 3:
 * {@code attempts=116 hits=70} in 434 ticks of a 4-tick bow and a 6-tick warhammer.
 *
 * <p>What Eric's own pair of logs of that raid shows ({@code master}'s has every projectile and splat): the partner's
 * arrows set off from Eric's tile (projectile 1887; Eric's own bow's is 1926), and one that sets off with Eric's weapon
 * off cooldown is taken for his attack. Two things then book an attack nobody threw:
 * <ul>
 * <li>with a melee weapon in hand nothing else stands in its way: [71542], his warhammer out, a partner's arrow booked
 * as {@code ATTACK ... projectile=true ... style crush/defensive};</li>
 * <li>with a bow in hand his own next arrow is refused as too soon and his own splat lands on the partner's flight,
 * one attack for one, unless that flight is gone: then it is booked again by its experience. On {@code slim} a
 * thrall's splat takes a flight as his own would, and phase 3 read 105 attacks to {@code master}'s 98.</li>
 * </ul>
 *
 * <p>The plugin's handlers have no harness, so these drive the rules they ask.
 *
 * <p>T-313: the melee-in-hand rule ({@code heldMelee}) brought to {@code master} as T-302 left it on {@code slim}
 * (#348, #379), with its tests from both. Not brought, because {@code master} doesn't have what they test: T-285's
 * second rule (no second booking by experience after an attack booked from its projectile), {@code slim}'s rules for
 * a thrall's splat, and the Save debug log message's folder.
 */
public class OthersProjectilesTest
{
	private static Map<Integer, Boolean> held(int fromTick, boolean... melee)
	{
		final Map<Integer, Boolean> m = new HashMap<>();
		for (int i = 0; i < melee.length; i++)
		{
			m.put(fromTick + i, melee[i]);
		}
		return m;
	}

	@Test
	public void aProjectileSetOffWithAMeleeWeaponInHandIsNotThePlayers()
	{
		// The warhammer out on 97, 98 and 99; a neighbour's arrow sets off on 100.
		assertTrue(PvmPerformancePlugin.heldMelee(held(95, false, false, true, true, true), 100));
		// And for as long as it stays out.
		assertTrue(PvmPerformancePlugin.heldMelee(held(90, true, true, true, true, true, true, true, true, true, true), 100));
	}

	@Test
	public void withABowOrAStaffInHandItCanBe()
	{
		assertFalse(PvmPerformancePlugin.heldMelee(held(95, false, false, false, false, false), 100));
		// The bow back in hand by the tick it was thrown on, two before it sets off.
		assertFalse(PvmPerformancePlugin.heldMelee(held(95, true, true, true, false, false), 100));
	}

	/**
	 * T-302: Eric's Theatre of Blood of 2026-12-23, Nylocas Vasilias, from {@code master}'s log (build {@code 1f7cdf1}).
	 * The Saradomin sword in hand to [133865] and the Eye of Ayak from [133866]; another player's Eye of Ayak bolt from
	 * his tile sets off on [133867] and was booked as his cast thrown on 133865, with the sword. His own cast is the
	 * experience of [133867], and its projectile sets off on [133869]. Until this the rule also asked for the sword on
	 * the tick before the bolt set off, so the tick after a switch from melee was open to any neighbour.
	 */
	@Test
	public void aNeighboursProjectileOnTheTickAfterASwitchFromMeleeIsNotHis()
	{
		final Map<Integer, Boolean> held = held(133862, true, true, true, true, false, false, false, false, false);
		// The neighbour's bolt: thrown, if his, on 133865, with the sword.
		assertTrue(PvmPerformancePlugin.heldMelee(held, 133867));
		// His own first cast after the switch, thrown on 133867, and the next, thrown on 133870.
		assertFalse(PvmPerformancePlugin.heldMelee(held, 133869));
		assertFalse(PvmPerformancePlugin.heldMelee(held, 133872));
		// The same room, [133885]: the sword to 133883, the blowpipe from 133884, and another player's dart (1384; his
		// own is 1122) on 133885. His own first dart was thrown on 133885 and set off on 133887.
		final Map<Integer, Boolean> dart = held(133880, true, true, true, true, false, false, false, false);
		assertTrue(PvmPerformancePlugin.heldMelee(dart, 133885));
		assertFalse(PvmPerformancePlugin.heldMelee(dart, 133887));
	}

	@Test
	public void hisOwnFirstCastAfterASwitchIsStillHisHoweverSoonItIsThrown()
	{
		// The switch shows on 104. Thrown on that very tick (T-229: a cast on the switch's tick was the new staff's), its
		// projectile sets off on 106: the staff was in hand on the tick it was thrown.
		final Map<Integer, Boolean> held = held(100, true, true, true, true, false, false, false);
		assertFalse(PvmPerformancePlugin.heldMelee(held, 106));
		// Thrown a tick later, as a swap is usually wielded (T-065).
		assertFalse(PvmPerformancePlugin.heldMelee(held, 107));
		// Only a projectile that would have had to be thrown before the switch showed is refused.
		assertTrue(PvmPerformancePlugin.heldMelee(held, 105));
	}

	/**
	 * T-313: what {@code master} booked without the rule, from its own logs (each {@code projectile N taken as mine}
	 * with a melee style on the {@code ATTACK} line it made). The weapon on each tick is the log's: a melee style on a
	 * line of that tick, or experience paid for a blow or a shot on it.
	 */
	@Test
	public void whatMasterBookedWithAMeleeWeaponInHand()
	{
		// Verzik's phase 1, 2026-12-23 (build 1f7cdf1): the Saradomin sword in hand from [135007]. Five of the team's
		// projectiles, one each of her turns, set off on these ticks and were booked as slashes thrown two ticks before.
		final Map<Integer, Boolean> verzik = new HashMap<>();
		for (int tick = 135007; tick <= 135069; tick++)
		{
			verzik.put(tick, true);
		}
		for (int setOff : new int[]{135013, 135027, 135041, 135055, 135069})
		{
			assertTrue("set off " + setOff, PvmPerformancePlugin.heldMelee(verzik, setOff));
		}
		// The Eye of Ayak back in hand: his own cast is the experience of [135111], its bolt sets off on [135113].
		verzik.put(135110, false);
		verzik.put(135111, false);
		assertFalse(PvmPerformancePlugin.heldMelee(verzik, 135113));

		// The duo Wardens of 2026-12-19 that T-285 was built on (build 5d88b60), [71542]: the warhammer swatting the
		// siphons to [71541], the partner's arrow (1887) booked as a blow thrown on 71540. His own arrow (1926) was
		// thrown on 71545 and set off on [71547].
		final Map<Integer, Boolean> wardens = held(71534, true, true, true, true, true, true, true, true);
		wardens.put(71545, false);
		assertTrue(PvmPerformancePlugin.heldMelee(wardens, 71542));
		assertFalse(PvmPerformancePlugin.heldMelee(wardens, 71547));

		// The Tombs of 2026-12-25 (build 7b0f599), phase 3's opening: the claws in hand on [71710] and [71711], the
		// partner's arrow (2126) set off on [71713]. His own cast is the experience of [71714], its bolt on [71716].
		final Map<Integer, Boolean> phase3 = held(71708, true, true, true, true, false, false, false);
		assertTrue(PvmPerformancePlugin.heldMelee(phase3, 71713));
		assertFalse(PvmPerformancePlugin.heldMelee(phase3, 71716));

		// Xarpus, 2026-12-23, [134671]: another player's projectile (1936) with the sword in hand. It had stood in for
		// his own blow of that tick, which is booked from its splat once the projectile is refused.
		assertTrue(PvmPerformancePlugin.heldMelee(held(134666, true, true, true, true, true), 134671));
	}

	@Test
	public void theLastShotBeforeASwitchToMeleeIsStillHis()
	{
		// Thrown with the bow on 98, the warhammer in hand from 99; its projectile sets off on 100.
		assertFalse(PvmPerformancePlugin.heldMelee(held(95, false, false, false, false, true), 100));
		// A switch made on the throw's own tick shows the warhammer on 98 already (T-065): the bow was last seen on 97.
		assertFalse(PvmPerformancePlugin.heldMelee(held(95, false, false, false, true, true), 100));
	}

	@Test
	public void aTickWithNothingRecordedIsNotCountedAsMelee()
	{
		assertFalse(PvmPerformancePlugin.heldMelee(new HashMap<>(), 100));
		assertFalse(PvmPerformancePlugin.heldMelee(held(98, true, true), 100));
	}
}
