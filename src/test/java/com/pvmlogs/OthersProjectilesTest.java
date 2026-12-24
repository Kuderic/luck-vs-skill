package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.runelite.client.util.Filepath;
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
 */
public class OthersProjectilesTest
{
	private static final int NEVER = Integer.MIN_VALUE;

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

	@Test
	public void afterAnAttackBookedFromItsProjectileTheCooldownStands()
	{
		// Eric's phase 3, [71420]: the partner's arrow booked as his attack thrown on 71416 (due again on 71420), his own
		// arrow thrown on 71417 by its experience, and its 4 landing with no flight: his thrall's splat had taken it.
		// The plugin hands the rule no last-booked throw after an attack booked from a projectile.
		assertEquals(NEVER, PvmPerformancePlugin.shotThrownOn(71420, 71417, 71420, NEVER));
		// As slim booked it before: a second attack, a tick after the one already booked.
		assertEquals(71417, PvmPerformancePlugin.shotThrownOn(71420, 71417, 71420, 71416));
		// The same two ticks on, the partner leading by two.
		assertEquals(NEVER, PvmPerformancePlugin.shotThrownOn(71421, 71418, 71420, NEVER));
	}

	@Test
	public void aShotWhoseProjectileWasNotSeenIsStillBookedOnceTheWeaponIsDue()
	{
		// T-021: thrown on the tick the weapon came round (or the one before, the drop's slack), paid for by its drop.
		assertEquals(104, PvmPerformancePlugin.shotThrownOn(106, 104, 104, NEVER));
		assertEquals(103, PvmPerformancePlugin.shotThrownOn(106, 103, 104, NEVER));
		// And a miss pays nothing, so there is nothing to book it by: a shot's miss is booked from its projectile.
		assertEquals(NEVER, PvmPerformancePlugin.shotThrownOn(106, NEVER, 104, NEVER));
	}

	@Test
	public void aCastBookedWithoutAProjectileKeepsTheRuleOfT137()
	{
		// The Purging staff after a kill: the next cast three ticks on, not five, booked by its drop ahead of the due tick.
		assertEquals(103, PvmPerformancePlugin.shotThrownOn(105, 103, 105, 100));
	}

	@Test
	public void aMissWithAThrallOutIsStillAnAttack()
	{
		// A 0 is never taken for the thrall's (T-263): a melee miss opens its burst and is booked from its splat.
		assertFalse(PvmPerformancePlugin.thralls(0, true, false));
		// With the weapon ready, the cooldown rule doesn't refuse it either.
		assertFalse(PvmPerformancePlugin.thrownInCooldown(104, 104, false));
		// A small splat no experience paid for is the thrall's, and books nothing, as before.
		assertTrue(PvmPerformancePlugin.thralls(2, true, false));
	}

	@Test
	public void theSavedMessageNamesTheFileAndItsFolder() throws Exception
	{
		final Path dir = Files.createTempDirectory("luck-vs-skill");
		final Filepath folder = Filepath.Unchecked.getRooted(dir);
		final Filepath file = folder.joinSegment("pvm-debug-recent-20261220-040901.log");
		final String said = PvmPerformancePlugin.savedMessage(file);
		assertEquals("Saved the recent debug log as pvm-debug-recent-20261220-040901.log in " + folder, said);
		assertTrue(said, said.endsWith(dir.getFileName().toString()));
		assertTrue(said, said.contains(dir.getParent().getFileName().toString()));
		assertEquals("Nothing to save yet - fight something first.", PvmPerformancePlugin.savedMessage(null));
	}
}
