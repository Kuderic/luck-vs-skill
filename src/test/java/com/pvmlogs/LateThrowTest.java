package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * T-210: a throw the experience proves came late leaves its late ticks overdue, not its cooldown. Eric's Alchemical Hydra
 * log of 2026-11-11 ({@code pvm-debug-20261111-013332.log}, build {@code dd4fb1a}, read in place), KC 1: thrown 1579,
 * next due 1584, the next throw on 1586 (2 late) booked on 1588; ticks 1586 and 1587 were logged "on cooldown, the throw
 * on 1586 proven by its XP", 24 such ticks a kill.
 */
public class LateThrowTest
{
	private static final int DUE = 1584;
	private static final int LAG = 2;
	private static final int SPEED = 5;

	@Test
	public void theWeaponRowsTimeDropsTheHiddenTicks()
	{
		// The crossbow thrown on 1579 and 1586, drawn from 1579: its own tick, 4 of cooldown, then 1584 and 1585.
		final byte a = FightTimeline.ATTACK;
		final byte c = FightTimeline.COOLDOWN;
		final byte l = FightTimeline.NONE;
		final byte[] before = {a, c, c, c, c, c, c, a, c, c, c, c};
		final byte[] after = {a, c, c, c, c, l, l, a, c, c, c, c};
		// Before, the first throw held 7 ticks, its speed and the 2 late ones: its rate read 5/7 of the gear's. T-272: even
		// drawn as cooldown (slim draws idle so), a throw holds no more than its speed.
		assertEquals(SPEED, SidePanelWeaponRows.ticks(view(before), 0, SidePanelWeaponRows.lastLanded(view(before))));
		// Now the late ticks are idle, nobody's: the throw holds its speed, and its rate is the per-attack one.
		assertEquals(SPEED, SidePanelWeaponRows.ticks(view(after), 0, SidePanelWeaponRows.lastLanded(view(after))));
		assertEquals(SPEED, SidePanelWeaponRows.ticks(view(after), 1, SidePanelWeaponRows.lastLanded(view(after))));
	}

	private static FightTimeline.View view(byte[] states)
	{
		final List<FightTimeline.Attack> attacks = Arrays.asList(new FightTimeline.Attack(1579),
			new FightTimeline.Attack(1586));
		for (FightTimeline.Attack k : attacks)
		{
			k.mean = 10;
			k.speed = SPEED;
		}
		return new FightTimeline.View(1579, states, attacks);
	}

	@Test
	public void theDpsLineSaysWhatItDividesBy()
	{
		final SidePanelModel.Input in = SidePanelExamples.dead();
		final String tip = SidePanelModel.fight(in).card.dpsTip;
		// T-275: the card's line is the panel's one rate, per second of the whole kill; the gear's rate while attacking is
		// the DPS overlay's (and each weapon row's hover), so the line's hover points there instead of repeating it.
		final String line = "Kill DPS is per second of the whole kill, time not attacking included. The DPS overlay shows"
			+ " the gear's rate while attacking.";
		assertTrue(tip, tip.contains(line));
		// Under the boss-data warning, expected is hidden: only what it divides by.
		in.warning = "unsure";
		final String hidden = SidePanelModel.fight(in).card.dpsTip;
		assertTrue(hidden, hidden.contains(line + "<br>"));
		assertFalse(hidden, hidden.contains("Exp "));
	}
}
