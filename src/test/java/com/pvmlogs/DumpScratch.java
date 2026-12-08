package com.pvmlogs;

import java.io.PrintWriter;
import java.util.*;
import org.junit.Test;

public class DumpScratch
{
	static final String OUT = "/tmp/claude-0/-home-claude/cb7b5083-1c61-56d4-af4c-4c146b983a2e/scratchpad/t236/";

	@Test
	public void boosts() throws Exception
	{
		final Map<BoostTableOld.Boost, List<Integer>> by = new IdentityHashMap<>();
		final List<BoostTableOld.Boost> order = new ArrayList<>();
		for (Map.Entry<Integer, BoostTableOld.Boost> e : new TreeMap<>(BoostTableOld.TABLE).entrySet())
		{
			if (!by.containsKey(e.getValue())) { by.put(e.getValue(), new ArrayList<>()); order.add(e.getValue()); }
			by.get(e.getValue()).add(e.getKey());
		}
		try (PrintWriter w = new PrintWriter(OUT + "boosts.raw"))
		{
			for (BoostTableOld.Boost b : order)
			{
				w.println(Arrays.toString(b.percent) + "|" + Arrays.toString(b.flat) + "|" + b.divine + "|" + b.heart + "|" + b.moonlight + "|" + by.get(b));
			}
		}
	}
}
