package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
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
		assertTrue(ShortForms.onTask(12, "Vardorvis", "Vardorvis"));
		// The table's extra names: Dusk for gargoyles, the Kraken for cave kraken.
		assertTrue(ShortForms.onTask(40, "Gargoyles", "Dusk"));
		assertTrue(ShortForms.onTask(40, "Cave kraken", "Kraken"));
		// Singular, whole words, any case.
		assertTrue(ShortForms.onTask(40, "Abyssal demons", "Abyssal demon"));
		assertTrue(ShortForms.counts("Hellhounds", "Cerberus"));
	}

	@Test
	public void offTaskWithAnotherTaskOrNone()
	{
		assertFalse(ShortForms.onTask(40, "Abyssal demons", "Vardorvis"));
		assertFalse(ShortForms.onTask(0, null, "Vardorvis"));
		// A name that only contains the task's as part of a word does not count.
		assertFalse(ShortForms.counts("Rats", "Pirate"));
	}

	@Test
	public void unknownIsAssumedOnTask()
	{
		assertTrue(ShortForms.onTask(12, null, "Vardorvis"));
		// Konar's area is not checked.
		assertTrue(ShortForms.onTask(12, "Abyssal demons", "Abyssal demon"));
		assertTrue(GameData.array("slayer-tasks.json", "tasks").size() > 100);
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

}
