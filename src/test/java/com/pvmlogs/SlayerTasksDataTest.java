package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** T-236: SlayerTasks' table moved to data/slayer-tasks.json; every task matches as the old table ({@link SlayerTasksOld}). */
public class SlayerTasksDataTest
{
	@Test
	public void everyTaskMatchesAsTheOldTable()
	{
		assertEquals(SlayerTasksOld.size(), GameData.array("slayer-tasks.json", "tasks").size());
		final List<String> tasks = new ArrayList<>();
		final List<String> npcs = new ArrayList<>();
		for (JsonElement e : GameData.array("slayer-tasks.json", "tasks"))
		{
			final String task = GameData.str(e.getAsJsonObject(), "task");
			tasks.add(task);
			npcs.add(task);
			GameData.array(e.getAsJsonObject(), "targets").forEach(t -> npcs.add(t.getAsString()));
		}
		for (String extra : new String[]{"Goblin", "Kalphite Queen", "Cave kraken", "Dusk", "Deranged archaeologist",
			"Zulrah", "Vorkath", "General Graardor", "Abyssal demon", "Greater demon", "Rune dragon", "TzTok-Jad"})
		{
			npcs.add(extra);
		}
		for (String task : tasks)
		{
			for (String npc : npcs)
			{
				for (boolean wild : new boolean[]{false, true})
				{
					assertEquals(task + " / " + npc + " / " + wild, SlayerTasksOld.counts(task, npc, wild),
						SlayerTasks.counts(task, npc, wild));
				}
			}
		}
	}
}
