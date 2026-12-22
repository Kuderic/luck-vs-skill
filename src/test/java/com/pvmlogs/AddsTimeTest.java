package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-300: from an attack at one of a boss's swatted adds until the next attack at the boss, no tick is the boss's fight's.
 * Eric, 2026-12-22: "baba fight damage is really low because of boulder downtime"; 2026-12-21, at Kephri's swarms: "mine
 * drops ... but we are both hitting adds".
 *
 * <p>Each sequence below is a fight as the full edition's log booked it, tick by tick: {@code H} an attack at the
 * fight's target, {@code A} an attack at one of its adds ({@code on an add of ...: nothing scored}), a dot a tick with
 * neither ({@code tick SPENT} or {@code tick LOST}), a number before a letter a run of it. The log's own lines stay on
 * Eric's PC; these are their order only. A sequence is run through {@link Fight} as the plugin's booking does it: an
 * attack at the target is {@link Fight#recordAttackMade}, one at an add sets {@link Fight#atAdds} (before T-300 it
 * took a tick), and every other tick is {@link Fight#recordTickSpent()}.
 */
public class AddsTimeTest
{
	/** Ba-Ba, build {@code 2a52cbe}, [28870] to [29333]: both boulder stretches spent on boulders. */
	private static final String BABA_BOULDERS_ONLY = ". H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 7. A 2. A 4. H 3. H 3. H 3. H"
		+ " 3. H 8. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 13. A 3. A 3. A 3. A 3. A 3. A 5. A 3. A 4. A 5. A 3. A 3."
		+ " A 3. A 8. H 3. H 3. H 3. H 4. H 3. H 3. H 3. H 3. H 5. H 3. H 3. H 5. H 3. H 3. H 3. H 3. H 10. A 3. A 3. A 3. A"
		+ " 7. A 3. A 3. A 3. A 3. A 4. A 3. A 3. A 3. A 3. A 4. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 4. H 3. H 3. H"
		+ " 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. A 4. H 3. H 3. H 3. H 3. H 3. H";

	/** Ba-Ba, build {@code 5d88b60}, [70426] to [70767]: a usual kill, she herself attacked through her boulders. */
	private static final String BABA_USUAL = "4. H 3. H 7. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 4. H 3. H 3. H 3. H 3. H 3. H"
		+ " 3. H 3. H 4. H 3. H 3. H 7. H 3. H 4. H 9. A 3. A 7. A 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H"
		+ " 3. H 4. H 3. H 3. H 3. H 4. H 3. H 3. H 3. H 5. H 3. H 13. A 5. A 4. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H 3. H"
		+ " 5. H 3. H 3. H 3. H 3. H 3. H 3. H 3. A . H 2. H 3. H 3. H 3.";

	/** Kephri's first add phase, build {@code 5d88b60}, [121745] to [121797]: a Soldier Scarab's fight, 8 of 17 attacks at swarms. */
	private static final String SOLDIER_SCARAB_AND_SWARMS = "H 2. H 2. A 2. A 2. H 2. H 2. H 2. H 2. A 2. A 2. A 2. A 2. A 2. A"
		+ " 2. H 2. H 2. H 3.";

	/** The fight a sequence books: by T-300's rule, or as it was before, when an attack at an add took its tick. */
	private static Fight run(String sequence, boolean rule)
	{
		final Fight fight = new Fight("Ba-Ba", NpcID.TOA_BABA, 1, 2130, 1_000L, RaidType.TOMBS_OF_AMASCUT, 3);
		for (String step : sequence.split(" "))
		{
			final char what = step.charAt(step.length() - 1);
			final int times = step.length() == 1 ? 1 : Integer.parseInt(step.substring(0, step.length() - 1));
			for (int i = 0; i < times; i++)
			{
				if (what == 'H')
				{
					fight.recordAttackMade();
					fight.recordExpected(50, 0.53, 13.27, 200);
				}
				else if (what == 'A' && rule)
				{
					fight.atAdds = true;
				}
				else
				{
					fight.recordTickSpent();
				}
			}
		}
		return fight;
	}

	private static void assertTicks(String sequence, int attacks, int before, int after)
	{
		final Fight was = run(sequence, false);
		final Fight is = run(sequence, true);
		assertEquals(before, was.getCombatTicks());
		assertEquals(after, is.getCombatTicks());
		// Nothing scored moves: the same attacks and the same expected.
		assertEquals(attacks, is.resolvedAttempts());
		assertEquals(was.resolvedAttempts(), is.resolvedAttempts());
		assertEquals(was.getSumExpectedAverageHit(), is.getSumExpectedAverageHit(), 0.0);
	}

	@Test
	public void theKillSpentOnBouldersLosesTheBouldersTime()
	{
		// The log's own fight END: attempts=73 combatTicks=458. 1,064 damage: 3.9 a second before, 5.5 after.
		assertTicks(BABA_BOULDERS_ONLY, 73, 458, 321);
	}

	@Test
	public void aUsualBabaKillLosesOnlyItsSixSwats()
	{
		// attempts=68 combatTicks=333.
		assertTicks(BABA_USUAL, 68, 333, 304);
	}

	@Test
	public void swarmsSwattedInAScarabsFightAreNotItsTime()
	{
		// attempts=9 combatTicks=52 expDamage=120.9: 3.9 expected a second before, 7.2 after, where Kephri's own read 7.7.
		assertTicks(SOLDIER_SCARAB_AND_SWARMS, 9, 52, 28);
	}

	@Test
	public void aFightWithNoAddsIsUnchanged()
	{
		assertTicks("H 3. H 3. H 3. H 40. H 3.", 5, 57, 57);
		assertTicks("2. H 4. H 4.", 2, 10, 10);
	}

	@Test
	public void afterASwatTheClockWaitsForTheNextAttackAtTheBoss()
	{
		// Standing still after a swat counts nothing, however long; the attack that ends it is counted, and what follows.
		assertTicks("H 3. A 50.", 1, 55, 4);
		assertTicks("H 3. A 50. H 3.", 2, 59, 8);
		// A second swat in a row changes nothing more.
		assertTicks("H 3. A 3. A 3. H", 2, 13, 5);
	}
}
