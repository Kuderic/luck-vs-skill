package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import org.junit.Test;

/**
 * T-015: the settings the plugin can see for itself, worked out instead of
 * asked: whether a fight is on task, and the blowpipe dart. T-244: the ideal
 * boost and prayer are gone with Skill.
 */
public class WorkedOutSetupTest
{
	// --- On task -------------------------------------------------------------------------------------------------------

	@Test
	public void onTaskWhenTheNpcIsTheTask()
	{
		final SlayerTasks.Verdict v = SlayerTasks.verdict(12, "Vardorvis", "Vardorvis", 0);
		assertTrue(v.onTask);
		assertTrue(v.known);
		// The table's extra names: Dusk for gargoyles, the Kraken for cave kraken.
		assertTrue(SlayerTasks.verdict(40, "Gargoyles", "Dusk", 0).onTask);
		assertTrue(SlayerTasks.verdict(40, "Cave kraken", "Kraken", 0).onTask);
		// Singular, whole words, any case.
		assertTrue(SlayerTasks.verdict(40, "Abyssal demons", "Abyssal demon", 0).onTask);
		assertTrue(SlayerTasks.counts("Hellhounds", "Cerberus"));
	}

	@Test
	public void offTaskWithAnotherTaskOrNone()
	{
		final SlayerTasks.Verdict other = SlayerTasks.verdict(40, "Abyssal demons", "Vardorvis", 0);
		assertFalse(other.onTask);
		assertTrue(other.known);
		final SlayerTasks.Verdict none = SlayerTasks.verdict(0, null, "Vardorvis", 0);
		assertFalse(none.onTask);
		assertTrue(none.known);
		// A name that only contains the task's as part of a word does not count.
		assertFalse(SlayerTasks.counts("Rats", "Pirate"));
	}

	@Test
	public void unknownIsAssumedOnTaskAndSaysSo()
	{
		final SlayerTasks.Verdict unreadable = SlayerTasks.verdict(12, null, "Vardorvis", 0);
		assertTrue(unreadable.onTask);
		assertFalse(unreadable.known);
		assertTrue(unreadable.toString().startsWith("assumed yes"));
		// Konar's area is not checked.
		final SlayerTasks.Verdict konar = SlayerTasks.verdict(12, "Abyssal demons", "Abyssal demon", 7);
		assertTrue(konar.onTask);
		assertFalse(konar.known);
		assertTrue(SlayerTasks.size() > 100);
	}

	// --- Blowpipe dart -------------------------------------------------------------------------------------------------

	@Test
	public void theBlowpipeCheckMessageNamesItsDart()
	{
		assertEquals(BlowpipeDart.DRAGON, BlowpipeDart.fromCheckMessage("Darts: Dragon dart x 1,234. Scales: 12,345 (75.0%)."));
		assertEquals(BlowpipeDart.AMETHYST, BlowpipeDart.fromCheckMessage("Darts: Amethyst dart x 50. Scales: 300 (1.8%)."));
		assertEquals(BlowpipeDart.NONE, BlowpipeDart.fromCheckMessage("Darts: None. Scales: 0 (0.0%)."));
		assertNull(BlowpipeDart.fromCheckMessage("You eat the shark."));
		assertNull(BlowpipeDart.fromCheckMessage(null));
	}

	@Test
	public void dartsUsedOnTheBlowpipeAreTheDart()
	{
		assertEquals(BlowpipeDart.RUNE, BlowpipeDart.fromUseTarget("Rune dart -> Toxic blowpipe"));
		assertEquals(BlowpipeDart.DRAGON, BlowpipeDart.fromUseTarget("Dragon dart(p++) -> Toxic blowpipe"));
		assertNull(BlowpipeDart.fromUseTarget("Rune dart -> Fishing spot"));
		assertNull(BlowpipeDart.fromUseTarget("Shark -> Toxic blowpipe"));
	}

	// --- Drained attacks -----------------------------------------------------------------------------------------------

	@Test
	public void drainedAttacksAddUpAndOldFightsLoadWithNone()
	{
		final Fight f = new Fight("Vardorvis", NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		f.recordAttackMade(false, 0.0, true);
		f.recordAttackMade(false, 0.0, true);
		f.recordAttackMade(true, 1.0, false);
		assertEquals(2, f.getAttacksDrained());
		assertEquals(3, f.getAttacksMade());

		final Encounter room = new Encounter("Vardorvis", null, 0L);
		room.add(f);
		assertEquals(2, room.getAttacksDrained());

		final Fight old = new Gson().fromJson("{\"targetName\":\"Vardorvis\",\"attacksMade\":30,\"attacksPotted\":5}",
			Fight.class);
		assertEquals(0, old.getAttacksDrained());
	}
}
