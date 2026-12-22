package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-299 (Eric, 2026-12-22: "baba fight damage is really low because of boulder downtime"): the plan was to list her
 * boulder form, {@code TOA_BABA_DIGGING} (11780), among the forms that can't be attacked, so the fight's clock stops
 * while she wears it. It isn't listed, and must not be: she is attacked in it.
 *
 * <p>Eric's logs from 2026-12-09 to 2026-12-22 hold 42 stretches of her as 11780. In 37 of them he attacked her
 * herself, 317 attacks in all: some thrown on the tick she went down, none in the next twelve, the rest from 13 ticks
 * in. One of them, build {@code 5d88b60} at [70656] to [70714]: two boulders shot, then ten bow attacks at her from [70674], six of
 * them landing for 192. Listed, those 58 ticks would count as the 12 his attacks were booked on, with all the damage.
 *
 * <p>The kill he wrote about, build {@code 2a52cbe} at [28985] to [29043] and [29128] to [29186], is one of the five
 * without: 23 attacks, every one at a boulder, none at her. Boulders are swatted in passing (T-153): their ticks are
 * her fight's and nothing of them is scored, so that kill read 1,064 over 458 ticks. What would change it is the rule
 * for time spent on a boss's adds, not a list of her forms.
 */
public class BabaBouldersTest
{
	@Test
	public void herBoulderFormIsOneSheIsAttackedIn()
	{
		assertFalse(EncounterGroup.isUnattackable(NpcID.TOA_BABA_DIGGING));
		// The boulders and the baboons keep her fight open and score nothing, as before.
		assertTrue(EncounterGroup.addKeepsBossFight(NpcID.TOA_BABA_BOULDER, NpcID.TOA_BABA));
		assertTrue(EncounterGroup.isUnscored(NpcID.TOA_BABA_BOULDER_WEAK));
	}

	@Test
	public void aFormsNameDoesNotSayWhetherItCanBeAttacked()
	{
		// Each of these takes the player's own damage in Eric's logs (244, 54, 50 and 13 hitsplats), whatever it is called.
		assertFalse(EncounterGroup.isUnattackable(NpcID.DOM_BOSS_BURROWED));
		assertFalse(EncounterGroup.isUnattackable(NpcID.PMOON_BLOOD_BOSS_INVIS));
		assertFalse(EncounterGroup.isUnattackable(NpcID.PMOON_BLUE_BOSS_INVIS));
		assertFalse(EncounterGroup.isUnattackable(NpcID.PMOON_ECLIPSE_BOSS_INVIS));
	}

	/** The fight's clock over one 58-tick boulder stretch, by the plugin's two lines: an attack's tick, and every other tick unless the target's form is listed. */
	private static int clock(int form, int attacksAtHer, int attacksAtBoulders)
	{
		final Fight fight = new Fight("Ba-Ba", NpcID.TOA_BABA, 1, 2130, 1_000L, RaidType.TOMBS_OF_AMASCUT, 3);
		fight.recordAttackMade();
		final int before = fight.getCombatTicks();
		for (int i = 0; i < attacksAtHer; i++)
		{
			fight.recordAttackMade();
		}
		for (int i = 0; i < attacksAtBoulders; i++)
		{
			fight.recordTickSpent(false);
		}
		for (int tick = attacksAtHer + attacksAtBoulders; tick < 58; tick++)
		{
			if (!EncounterGroup.isUnattackable(form))
			{
				fight.recordTickSpent(true);
			}
		}
		return fight.getCombatTicks() - before;
	}

	@Test
	public void aBoulderStretchKeepsItsClockWhicheverWayItWasSpent()
	{
		// 2026-12-19, [70656] to [70714]: ten attacks at her, two at boulders.
		assertEquals(58, clock(NpcID.TOA_BABA_DIGGING, 10, 2));
		// 2026-12-22, [28985] to [29043]: eleven at boulders, none at her.
		assertEquals(58, clock(NpcID.TOA_BABA_DIGGING, 0, 11));
		// What a listed form does to the same stretch (the Wardens' charging one): only the attacks' own ticks are left.
		assertEquals(12, clock(NpcID.TOA_WARDEN_ELIDINIS_PHASE3_CHARGING, 10, 2));
	}
}
