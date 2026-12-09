package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/**
 * Saved fights rebuilt into rooms, what a room is like, and the quantiles.
 * T-241: the overlay's average on a boss, and its tests, are gone.
 */
public class LedgerHistoryTest
{
	private static final String BOSS = "Vardorvis";
	/**
	 * A kill with no luck in it (damage = expected), so its expected time is its
	 * clock: {@code seconds} of fighting, in ticks of 0.6 s.
	 */
	private static Fight kill(double seconds)
	{
		return fight(BOSS, seconds, true, true);
	}

	private static Fight fight(String name, double seconds, boolean newBuild, boolean died)
	{
		final Fight f = new Fight(name, NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		final int ticks = (int) Math.round(seconds / 0.6);
		final int attacks = Math.max(1, ticks / 4);
		for (int i = 0; i < attacks; i++)
		{
			f.recordAttackMade(false, newBuild ? 1.0 : -1);
			f.recordExpected(40, 0.5, 10);
		}
		for (int i = attacks; i < ticks; i++)
		{
			f.recordTickSpent();
		}
		f.recordDamageDealt(attacks * 10, 1L, true);
		f.end(died, 2L);
		return f;
	}

	/** Newest first, as the plugin keeps its history. */
	private static List<Fight> newestFirst(Fight... oldestFirst)
	{
		final List<Fight> list = new ArrayList<>(Arrays.asList(oldestFirst));
		Collections.reverse(list);
		return list;
	}

	@Test
	public void aGroupedBossIsOneKillUntilItsRoomCloses()
	{
		// The Nightmare's fights share a room; the loot closes it. A part dying isn't the kill.
		final List<Fight> oldestFirst = new ArrayList<>();
		String name = null;
		for (int k = 0; k < 5; k++)
		{
			for (int part = 0; part < 2; part++)
			{
				final Fight f = new Fight("The Nightmare", NpcIds.NIGHTMARE, 1, 2400, 0L, null, 0);
				for (int a = 0; a < 25; a++)
				{
					f.recordAttackMade(false, 1.0);
					f.recordExpected(40, 0.5, 10);
				}
				for (int t = 25; t < 100; t++)
				{
					f.recordTickSpent();
				}
				f.recordDamageDealt(250, 1L, true);
				f.end(true, 2L);
				if (part == 1)
				{
					f.closeRoom();
				}
				oldestFirst.add(f);
				name = f.encounterName();
			}
		}
		final List<Fight> history = newestFirst(oldestFirst.toArray(new Fight[0]));
		assertEquals(5, LedgerHistory.rooms(history, name).size());
	}

	@Test
	public void theRoomOnShowSetsWhatCounts()
	{
		final Fight now = duo(60);
		final Encounter room = new Encounter(BOSS, null, 0L);
		room.add(now);
		final LedgerHistory.Like like = LedgerHistory.Like.of(room);
		assertEquals(700, like.maxHp);
		assertEquals(false, like.solo);
	}

	private static Fight duo(double seconds)
	{
		final Fight f = kill(seconds);
		f.recordOthersDamage(50);
		return f;
	}

	@Test
	public void quantilesAreLinearBetweenRanks()
	{
		final double[] x = {100, 110, 120, 130};
		assertEquals(115, LedgerHistory.quantile(x, 0.5), 1e-9);
		assertEquals(107.5, LedgerHistory.quantile(x, 0.25), 1e-9);
		assertEquals(122.5, LedgerHistory.quantile(x, 0.75), 1e-9);
		assertEquals(100, LedgerHistory.quantile(new double[] {100}, 0.5), 1e-9);
	}
}
