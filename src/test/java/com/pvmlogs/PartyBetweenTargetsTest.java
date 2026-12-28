package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-292 (Eric, 2026-12-21: a party member's expected "keeps staying the same while mine drops but we are both hitting
 * adds", in Kephri's room): what a member's row is made of, and what moves it.
 *
 * <p>The guess was that the row stands still because {@code shareWithParty} sends nothing without an open fight. It
 * does send nothing then (read from the plugin; it can't be run in a test). But what it would send is the room's
 * figures, and those are sums over the room's fights: a tick is counted only on the open fight
 * ({@code trackAttackCooldown} returns without one), so with none open the update would repeat the last one, and the
 * viewer's own row stands as still in the same state. Sending it would move no row.
 *
 * <p>What Eric's logs of that room show (builds {@code ae8c4c6} and {@code 5d88b60}): the two were at different adds.
 * <ul>
 * <li>Eric, [121745] to [121797]: 17 attacks, 8 of them at scarab swarms. A swarm swatted with a fight open takes its
 * tick and is expected nothing, so his rate fell: 120.9 expected in 52 ticks, against 390.5 in 84 before.</li>
 * <li>The partner's thrall threw at a Spitting Scarab from [121757] to [121773] (Eric's own had gone at [121747]) and
 * again from [121920] to [121948]; its projectile lands as his thrall-sized splats wherever both are logged, at
 * [121784] to [121796]. A guardian scarab is never a weak add: a fight of its own, scored, so his expected went on
 * growing at his weapon's rate.</li>
 * </ul>
 * Both rows were right. Eric's log holds other players' splats only on what he fought himself, which is why the
 * Spitting Scarabs' weren't in it.
 *
 * <p>T-300 then changed the rule his own row fell by: a swatted add's time is no longer the open fight's
 * ({@link AddsTimeTest}).
 */
public class PartyBetweenTargetsTest
{
	private static final int KEPHRI = 11719;
	private static final int SOLDIER_SCARAB = 11724;
	private static final int SCARAB_SWARM = 11723;

	private static Fight open(Encounter room, String name, int id, int index, long now)
	{
		final Fight fight = new Fight(name, id, index, 215, now, RaidType.TOMBS_OF_AMASCUT, 3);
		room.add(fight);
		return fight;
	}

	/** One attack of a 3-tick weapon: thrown, expected, landed, and its two ticks of cooldown. */
	private static void attack(Fight fight)
	{
		fight.recordAttackMade();
		fight.recordExpected(40, 0.8, 16.0, 200);
		fight.recordDamageDealt(20, 1_000L, true);
		ShortForms.recordTickSpent(fight);
		ShortForms.recordTickSpent(fight);
	}

	private static LuckVsSkillUpdate live(Encounter room)
	{
		return PartyShare.build(LuckVsSkillUpdate.LIVE, room, null, 3);
	}

	@Test
	public void theRoomsClockIsItsFightsTicksSoAGapBetweenTwoFightsIsNotInIt()
	{
		final Encounter room = new Encounter("Kephri", RaidType.TOMBS_OF_AMASCUT, 1_000L);
		final Fight kephri = open(room, "Kephri", KEPHRI, 1, 1_000L);
		for (int i = 0; i < 5; i++)
		{
			attack(kephri);
		}
		kephri.end(false, 10_000L);
		final LuckVsSkillUpdate atTheEnd = live(room);
		assertEquals(15, atTheEnd.ct);
		assertEquals(15, atTheEnd.st);
		assertEquals(80.0, atTheEnd.e, 0.01);

		// A minute with no fight open, then the next target: the update is what it was, to the tick.
		final Fight soldier = open(room, "Soldier Scarab", SOLDIER_SCARAB, 2, 70_000L);
		final LuckVsSkillUpdate afterTheGap = live(room);
		assertEquals(atTheEnd.ct, afterTheGap.ct);
		assertEquals(atTheEnd.st, afterTheGap.st);
		assertEquals(atTheEnd.e, afterTheGap.e, 0.0);
		assertEquals(atTheEnd.d, afterTheGap.d);

		// And the clock goes on from there with the next fight's ticks.
		attack(soldier);
		assertEquals(18, live(room).ct);
	}

	@Test
	public void aMembersRateIsOverTheirOwnClockHoweverLongTheViewersRoomHasRun()
	{
		final Encounter room = new Encounter("Kephri", RaidType.TOMBS_OF_AMASCUT, 1_000L);
		final Fight kephri = open(room, "Kephri", KEPHRI, 1, 1_000L);
		for (int i = 0; i < 5; i++)
		{
			attack(kephri);
		}
		final LuckVsSkillUpdate theirs = live(room);
		// 100 damage over their 15 ticks (9 s), whether the viewer's room is 9 s old or 90.
		assertEquals(100 / 9.0, SidePanelParty.rate(theirs.all(), theirs, 9.0), 0.001);
		assertEquals(SidePanelParty.rate(theirs.all(), theirs, 9.0), SidePanelParty.rate(theirs.all(), theirs, 90.0), 0.0);
		assertEquals(SidePanelParty.rate(theirs.e, theirs, 9.0), SidePanelParty.rate(theirs.e, theirs, 90.0), 0.0);
	}

	@Test
	public void aSwarmSwattedInAnOpenFightTookItsTickAndLoweredTheRateUntilT300()
	{
		final Encounter room = new Encounter("Kephri", RaidType.TOMBS_OF_AMASCUT, 1_000L);
		final Fight soldier = open(room, "Soldier Scarab", SOLDIER_SCARAB, 2, 1_000L);
		for (int i = 0; i < 3; i++)
		{
			attack(soldier);
		}
		final LuckVsSkillUpdate before = live(room);
		// Eight swats of a 3-tick weapon. On the build Eric saw it on they were the fight's ticks: 24 more, nothing expected.
		final int then = before.ct + 24;
		assertTrue(SidePanelParty.rate(before.e, before, 0) * before.ct / then < SidePanelParty.rate(before.e, before, 0) / 3);
		// Since T-300 the plugin marks the fight instead, and no tick counts until the next attack at the scarab.
		soldier.atAdds = true;
		for (int tick = 0; tick < 24; tick++)
		{
			soldier.recordTickSpent(true);
		}
		final LuckVsSkillUpdate after = live(room);
		assertEquals(before.e, after.e, 0.0);
		assertEquals(before.ct, after.ct);
		attack(soldier);
		assertEquals(before.ct + 3, live(room).ct);
	}

	@Test
	public void theSameSwatWithNoFightOpenOpensNoneSoNothingOfItIsCounted()
	{
		// Kephri's swarm, 10 hitpoints, is one of her listed adds.
		assertEquals(PvmPerformancePlugin.Swat.IN_FIGHT,
			PvmPerformancePlugin.weakAddSwat(true, SCARAB_SWARM, true, 10, true));
		assertEquals(PvmPerformancePlugin.Swat.NO_FIGHT,
			PvmPerformancePlugin.weakAddSwat(true, SCARAB_SWARM, true, 10, false));
		// Her guardian scarabs are never weak: a hit on one opens its fight, and the clock runs again.
		assertEquals(PvmPerformancePlugin.Swat.NONE,
			PvmPerformancePlugin.weakAddSwat(true, SOLDIER_SCARAB, true, 215, false));
	}
}
