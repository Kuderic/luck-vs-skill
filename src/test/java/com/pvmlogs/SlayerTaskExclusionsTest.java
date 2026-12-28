package com.pvmlogs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.Collections;
import org.junit.Test;

/** Synthetic cases for the exclusions requested in the T-090 follow-up. */
public class SlayerTaskExclusionsTest
{
	@Test
	public void rockTheTrollDoesNotMatchCrabs()
	{
		assertTrue(ShortForms.counts("Trolls", "Rock"));
		assertTrue(ShortForms.counts("Trolls", "rOcK"));
		for (String crab : new String[]{"Rock Crab", "Giant Rock Crab", "Rock\u00A0Crab"})
		{
			assertFalse(crab, ShortForms.counts("Trolls", crab));
			assertTrue(crab, ShortForms.counts("Crabs", crab));
		}
		assertTrue(ShortForms.counts("Trolls", "Dad"));
		assertTrue(ShortForms.counts("Trolls", "Ice troll"));
	}

	@Test
	public void revenantsAreNotTheirLivingTaskTargets()
	{
		final String[][] pairs = {
			{"Goblins", "Revenant goblin"},
			{"Hobgoblins", "Revenant hobgoblin"},
			{"Hill giants", "Revenant cyclops"},
			{"Pyrefiends", "Revenant pyrefiend"},
			{"Hellhounds", "Revenant hellhound"},
			{"Dark beasts", "Revenant dark beast"}
		};
		for (String[] pair : pairs)
		{
			for (String npc : new String[]{pair[1], pair[1].toUpperCase(java.util.Locale.ROOT), pair[1].replace(' ', '\u00A0')})
			{
				assertFalse(pair[0] + " / " + npc, ShortForms.counts(pair[0], npc));
				assertFalse(pair[0] + " / " + npc, SlayerTasks.counts(pair[0], npc, true));
				assertTrue(npc, ShortForms.counts("Ghosts", npc));
				assertTrue(npc, ShortForms.counts("Revenants", npc));
			}
		}
		assertTrue(ShortForms.counts("Hellhounds", "Hellhound"));
		assertTrue(ShortForms.counts("Hellhounds", "Cerberus"));
		assertTrue(ShortForms.counts("Hill giants", "Cyclops"));
	}

	@Test
	public void zombiesChampionDoesNotGetTheZombiesTaskBonus()
	{
		assertFalse(ShortForms.counts("Zombies", "Zombies Champion"));
		assertFalse(ShortForms.counts("Zombies", "zombies champion"));
		assertFalse(ShortForms.counts("Zombies", "Zombies\u00A0Champion"));
		assertTrue(ShortForms.counts("Zombies", "Zombie"));
		assertTrue(ShortForms.counts("Zombies", "Armoured zombie"));
		assertTrue(ShortForms.counts("Zombies", "Vorkath"));
	}

	@Test
	public void theOffTaskVerdictUsesTheExclusions()
	{
		assertFalse(ShortForms.onTask(10, "Trolls", "Rock Crab"));
		assertFalse(ShortForms.onTask(10, "Hellhounds", "Revenant hellhound"));
		assertFalse(ShortForms.onTask(10, "Zombies", "Zombies Champion"));
		assertTrue(SlayerTasks.onTask(10, "Ghosts", "Revenant hellhound", SlayerTasks.KRYSTILIA, null,
			Collections.emptySet()));
	}
}
