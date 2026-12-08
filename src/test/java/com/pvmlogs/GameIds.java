package com.pvmlogs;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** T-236's pin tests: every value of a gameval class (NpcID, ItemID, …), the domain each moved table is compared over. */
final class GameIds
{
	private GameIds()
	{
	}

	static List<Integer> all(Class<?> gameval)
	{
		final TreeSet<Integer> ids = new TreeSet<>();
		for (Field f : gameval.getFields())
		{
			if (Modifier.isStatic(f.getModifiers()) && f.getType() == int.class)
			{
				try
				{
					ids.add(f.getInt(null));
				}
				catch (IllegalAccessException e)
				{
					throw new AssertionError(e);
				}
			}
		}
		return new ArrayList<>(ids);
	}
}
