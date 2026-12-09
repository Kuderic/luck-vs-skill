package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import net.runelite.api.Player;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/** T-110, R1: each fight's record of its build, weapons, setup, context and mechanic windows. */
public class FightRecordTest
{
	private static final Gson GSON = new Gson();

	@Test
	public void killCountAndDurationAreReadFromTheGamesMessages()
	{
		assertEquals(123, GameMessages.killCount("Your Araxxor kill count is: 123."));
		assertEquals(1234, GameMessages.killCount("Your Vardorvis kill count is: 1,234."));
		assertEquals(57, GameMessages.killCount("Your completion count for Tombs of Amascut is: 57."));
		assertEquals(23, GameMessages.killCount("Your completed Theatre of Blood count is: 23."));
		assertEquals(5, GameMessages.killCount("Your Gauntlet completion count is: 5."));
		assertEquals(9, GameMessages.killCount("Your Hespori harvest count is: 9."));
		assertEquals(-1, GameMessages.killCount("Your Araxxor kill count is low."));
		assertEquals(-1, GameMessages.killCount("Welcome to Old School RuneScape."));
		// 2:03.00 is 123 s, 205 ticks.
		assertEquals(205, GameMessages.durationTicks("Fight duration: 2:03.00. Personal best: 1:50.40"));
		// A personal best.
		assertEquals(184, GameMessages.durationTicks("Fight duration: 1:50.40 (new personal best)."));
		assertEquals(184, GameMessages.durationTicks("Fight duration: 1:50.40 (new personal best)"));
		assertEquals(3600 / 0.6, GameMessages.durationTicks("Challenge duration: 1:00:00.00."), 0);
		assertEquals(-1, GameMessages.durationTicks("Fight duration: soon"));
		assertEquals(-1, GameMessages.durationTicks("Your Araxxor kill count is: 123."));
	}

	@Test
	public void theKillsMessagesGoToTheFightTheKillClosed()
	{
		final Fight closed = new Fight("Araxxor", NpcID.ARAXXOR, 1, 1020, 0, null, 0);
		closed.recordAttackMade(false);
		closed.end(true, 10_000);
		closed.closeRoom();
		assertTrue(PvmPerformancePlugin.killMessageFight(closed, null, 12_000) == closed);
		// Too long after, it is nobody's.
		assertNull(PvmPerformancePlugin.killMessageFight(closed, null, 10_000 + PvmPerformancePlugin.KILL_MESSAGE_MILLIS + 1));
		// A fight that ended by switching targets was no kill.
		final Fight switched = new Fight("Araxxor", NpcID.ARAXXOR, 1, 1020, 0, null, 0);
		switched.recordAttackMade(false);
		switched.end(false, 10_000);
		assertNull(PvmPerformancePlugin.killMessageFight(switched, null, 11_000));
	}

	private static Player player()
	{
		return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) -> "equals".equals(method.getName()) ? proxy == args[0]
				: "hashCode".equals(method.getName()) ? System.identityHashCode(proxy) : null);
	}

	@Test
	public void teamSizeCountsTheOtherPlayers()
	{
		final Player me = player();
		final Player other = player();
		assertEquals(0, PvmPerformancePlugin.othersIn(Collections.singletonList(me), me));
		assertEquals(1, PvmPerformancePlugin.othersIn(Arrays.asList(me, other), me));
		assertEquals(1, PvmPerformancePlugin.othersIn(Arrays.asList(null, other, me), me));
	}
}
