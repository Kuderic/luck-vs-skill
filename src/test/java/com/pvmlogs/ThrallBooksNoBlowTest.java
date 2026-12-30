package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.Skill;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-263: with a thrall out and a melee weapon in hand, which splats are taken for the thrall's. Eric's duo Tombs raid of
 * 2026-12-10: slim (0663470) booked 28 and 24 attacks at shielded Kephri where master booked 26 and 23. The extra ones
 * were the thrall's splats landing with the keris ready while he was dodging: a blow booked for each. And since T-260 a
 * 0 was taken for the thrall's too, which left his melee misses unbooked.
 */
public class ThrallBooksNoBlowTest
{
	private static final int KEPHRI = NpcID.TOA_KEPHRI_BOSS_SHIELDED;

	/** A melee blow's XP: Strength at 4 a point of damage and Hitpoints at 4/3, on the tick it is thrown. */
	private static XpLedger meleePaid(int damage, int tick)
	{
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.STRENGTH, damage * 4);
		ledger.add(Skill.HITPOINTS, damage * 4 / 3);
		ledger.close(tick, KEPHRI, 1.0, null);
		return ledger;
	}

	@Test
	public void aZeroIsNeverTakenForTheThralls()
	{
		// A miss pays no XP, and neither does a thrall's 0: nothing tells them apart, so it stays an attack's splat. It
		// opens its burst and is booked unless the weapon was still on cooldown (thrownInCooldown).
		assertFalse(PvmPerformancePlugin.thralls(0, true, false));
		assertTrue(PvmPerformancePlugin.thrownInCooldown(102, 104, false));
		assertFalse(PvmPerformancePlugin.thrownInCooldown(104, 104, false));
	}

	@Test
	public void aSmallSplatNoXpPaidForIsTheThralls()
	{
		// [27853] of Eric's raid: the thrall's 3 with the keris due since 27851 and no blow of his since 27848.
		final XpLedger idle = meleePaid(37, 27847);
		idle.spend(37, 27848, true, KEPHRI);
		idle.expire(27853);
		assertFalse(idle.paidExactly(3, 27853));
		assertTrue(PvmPerformancePlugin.thralls(3, true, idle.paidExactly(3, 27853)));
		// With no thrall out, or more than a thrall can hit, it is the player's whatever the XP says.
		assertFalse(PvmPerformancePlugin.thralls(3, false, false));
	}

	@Test
	public void aSmallHitOfThePlayersIsHis()
	{
		// [27803]: his own 1 on the shield, paid on 27802 (Strength 5, Hitpoints 1).
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.STRENGTH, 5);
		ledger.add(Skill.HITPOINTS, 1);
		ledger.close(27802, KEPHRI, 1.0, null);
		assertTrue(ledger.paidExactly(1, 27803));
		assertFalse(PvmPerformancePlugin.thralls(1, true, ledger.paidExactly(1, 27803)));
	}

	@Test
	public void partOfAMeleeBlowsAwardIsHisTheTickAfterIt()
	{
		// The dual macuahuitl on the Hueycoatl's tail ([13518] of the 2026-11-29 log): one award of 2 for a 1 and a 1.
		final XpLedger two = meleePaid(2, 13518);
		assertTrue(two.paidExactly(1, 13519));
		two.spend(1, 13519, false, KEPHRI);
		assertTrue(two.paidExactly(1, 13520));
		// And [13522]: 6 paid, landing as a 1 and a 5.
		final XpLedger six = meleePaid(6, 13522);
		assertTrue(six.paidExactly(1, 13523));
		// More than the award paid is no part of it.
		assertFalse(two.paidExactly(3, 13520));
		assertFalse(meleePaid(2, 13518).paidExactly(3, 13519));
	}

	/**
	 * T-345: Eric's log of 2026-12-25 at Araxxor ([18636]): a blow paid 7, and on the next tick the thrall's 3 lands ahead of
	 * it. Booking still takes the 3 for part of the blow, as above; the thrall's tally doesn't.
	 */
	@Test
	public void besideABiggerBlowItIsTheThrallsInTheTallyAlone()
	{
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.STRENGTH, 47);
		ledger.add(Skill.HITPOINTS, 15);
		ledger.close(18636, NpcID.ARAXXOR, 1.675, null);
		assertTrue(ledger.paidExactly(3, 18637));
		assertFalse(ledger.paid(3, 18637, false));
		assertTrue(PvmPerformancePlugin.thralls(3, true, ledger.paid(3, 18637, false)));
		// A small blow of his own finishes its award: his on both.
		final XpLedger small = meleePaid(2, 100);
		assertTrue(small.paidExactly(2, 101));
		assertTrue(small.paid(2, 101, false));
		// What it can't tell: the dual macuahuitl's 1 of a 1 and a 1, paid as one 2.
		assertFalse(meleePaid(2, 13518).paid(1, 13519, false));
	}

	@Test
	public void notPartOfACastsAwardWhileItFlies()
	{
		// T-258's Void Flare: the cast paid 77 on 470 and lands on 472. The thrall's 2 on 471 is the tick after the award,
		// but the award is a cast's: still not the thrall's to take.
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.DEFENCE, 77);
		ledger.add(Skill.HITPOINTS, 103);
		ledger.add(Skill.MAGIC, 146);
		ledger.close(470, NpcID.YAMA_VOIDFLARE, 1.0, null);
		assertFalse(ledger.paidExactly(2, 471));
		assertTrue(PvmPerformancePlugin.thralls(2, true, ledger.paidExactly(2, 471)));
		assertEquals(470, ledger.attackTickFor(77, 472));
	}
}
