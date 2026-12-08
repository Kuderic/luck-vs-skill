package com.pvmlogs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;

/**
 * T-236: the game's tables (boss groups, boosts, specials, slayer tasks, item sets, …) as JSON resources under
 * {@code com/pvmlogs/data/}, each read once from the jar on first use. Ids are numbers, each beside its gameval name for
 * the reader ({@code {"id": 8615, "name": "HYDRA"}}): nothing resolves a name at runtime.
 *
 * <p>Parsed with Gson's {@link JsonParser}, not the client's Gson: the tables are read by enums and static code as their
 * classes load, before any injection, and by the tests. A file that fails to load is logged once and reads as empty, as
 * {@code boss-rules.json} does.
 */
@Slf4j
final class GameData
{
	private static final Map<String, JsonObject> FILES = new ConcurrentHashMap<>();

	private GameData()
	{
	}

	/** The file's top-level object, read on first use; empty if it's missing or bad. */
	static JsonObject file(String name)
	{
		return FILES.computeIfAbsent(name, GameData::read);
	}

	private static JsonObject read(String name)
	{
		try (InputStream in = GameData.class.getResourceAsStream("data/" + name))
		{
			if (in == null)
			{
				throw new IOException("not in the jar");
			}
			return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Luck vs Skill: game data {} unreadable, its table is empty", name, e);
			return new JsonObject();
		}
	}

	/** A member of the file's top level as an array; empty if it isn't one. */
	static JsonArray array(String file, String key)
	{
		return array(file(file), key);
	}

	static JsonArray array(JsonObject o, String key)
	{
		final JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
	}

	/** A member as an object; empty if it isn't one. */
	static JsonObject object(JsonObject o, String key)
	{
		final JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
	}

	/** The ids in an array of {@code {"id": N, "name": …}} entries or bare numbers. */
	static int[] ids(JsonArray a)
	{
		final int[] ids = new int[a.size()];
		for (int i = 0; i < ids.length; i++)
		{
			final JsonElement e = a.get(i);
			ids[i] = e.isJsonObject() ? e.getAsJsonObject().get("id").getAsInt() : e.getAsInt();
		}
		return ids;
	}

	/** One id, a {@code {"id": N, "name": …}} entry or a bare number; -1 if missing. */
	static int id(JsonObject o, String key)
	{
		final JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? -1 : e.isJsonObject() ? e.getAsJsonObject().get("id").getAsInt() : e.getAsInt();
	}

	static int[] ids(JsonObject o, String key)
	{
		return ids(array(o, key));
	}

	/** The ids as an unmodifiable set. */
	static Set<Integer> idSet(JsonArray a)
	{
		final Set<Integer> set = new HashSet<>();
		for (int id : ids(a))
		{
			set.add(id);
		}
		return Collections.unmodifiableSet(set);
	}

	static Set<Integer> idSet(String file, String key)
	{
		return idSet(array(file, key));
	}

	static String str(JsonObject o, String key)
	{
		final JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}

	static int num(JsonObject o, String key, int otherwise)
	{
		final JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? otherwise : e.getAsInt();
	}

	static double dbl(JsonObject o, String key, double otherwise)
	{
		final JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? otherwise : e.getAsDouble();
	}

	static boolean flag(JsonObject o, String key)
	{
		final JsonElement e = o.get(key);
		return e != null && !e.isJsonNull() && e.getAsBoolean();
	}

	static double[] doubles(JsonObject o, String key)
	{
		final JsonArray a = array(o, key);
		final double[] d = new double[a.size()];
		for (int i = 0; i < d.length; i++)
		{
			d[i] = a.get(i).getAsDouble();
		}
		return d;
	}
}
