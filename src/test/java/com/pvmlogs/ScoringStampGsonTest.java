package com.pvmlogs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.runelite.http.api.RuneLiteAPI;
import net.runelite.http.api.gson.ColorTypeAdapter;
import net.runelite.http.api.gson.InstantTypeAdapter;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-233: the grade stamp (T-195) is written with the client's Gson ({@code newBuilder()}), not a fresh one, which the
 * Plugin Hub rejects. A changed stamp restarts every boss's grade window, so every boss's stamp must be what the old
 * fresh {@code new GsonBuilder().serializeSpecialFloatingPointValues()} wrote.
 * <p>
 * The client's Gson is {@code RuneLiteAPI.GSON} (bound in {@code RuneLiteModule}, client 1.13.9): a {@code GsonBuilder}
 * with an {@code Instant} and a {@code Color} adapter, and, only when assertions are on, {@code
 * IllegalReflectionExclusion}, which looks only at fields of the JDK's own classes. These tests run with {@code -ea}, so
 * {@code RuneLiteAPI.GSON} here has it; the copy without it is the client as players run it.
 */
public class ScoringStampGsonTest
{
	/** What T-195 wrote the stamp with, until T-233. */
	private static final Gson OLD = new GsonBuilder().serializeSpecialFloatingPointValues().create();

	/** The client's Gson as a player's client has it (assertions off: no exclusion strategy). */
	private static final Gson CLIENT_AS_PLAYED = new GsonBuilder()
		.registerTypeAdapter(Instant.class, new InstantTypeAdapter())
		.registerTypeAdapter(Color.class, new ColorTypeAdapter())
		.create();

	@Test
	public void everyBossKeepsItsStamp() throws IOException
	{
		final List<BossRules.Boss> bosses = bundledBosses();
		assertTrue("too few bosses read: " + bosses.size(), bosses.size() > 50);
		final List<String> changed = new ArrayList<>();
		for (Gson client : new Gson[]{RuneLiteAPI.GSON, CLIENT_AS_PLAYED})
		{
			final Gson stampGson = BossRecords.stampGson(client);
			for (BossRules.Boss b : bosses)
			{
				final String before = BossRecords.scoringStamp(OLD, b);
				final String now = BossRecords.scoringStamp(stampGson, b);
				if (!before.equals(now))
				{
					changed.add(b.name + ": " + before + " -> " + now);
				}
			}
		}
		assertEquals("stamps changed by the client's Gson:\n" + String.join("\n", changed), 0, changed.size());
	}

	/** The plugin's own path: npc id to stamp, through {@code stamps(clientGson, rules)}, for every boss's every id. */
	@Test
	public void thePluginsStampsAreTheOldOnes() throws IOException
	{
		final BossRules rules = BossRules.load(RuneLiteAPI.GSON, null);
		final java.util.function.IntFunction<String> stamps = BossRecords.stamps(RuneLiteAPI.GSON, rules);
		int ids = 0;
		for (BossRules.Boss b : bundledBosses())
		{
			for (int id : b.npcIds)
			{
				// The boss the rules hand out for this id (a later boss of the same name replaces an earlier one).
				assertEquals(b.name + " (" + id + ")", BossRecords.scoringStamp(OLD, rules.forNpc(id)), stamps.apply(id));
				ids++;
			}
		}
		assertTrue(ids > 100);
		assertEquals(BossRecords.NO_RULES_STAMP, stamps.apply(-1));
	}

	/** A boss with no scoring parts, and the code that stamps without a Gson: {@code {"formula":2}}'s hash. */
	@Test
	public void theNoRulesStampIsTheFormulasAlone()
	{
		assertEquals(BossRecords.scoringStamp(OLD, null), BossRecords.NO_RULES_STAMP);
		assertEquals(BossRecords.scoringStamp(BossRecords.stampGson(RuneLiteAPI.GSON), null), BossRecords.NO_RULES_STAMP);
		assertEquals(BossRecords.scoringStamp(BossRecords.stampGson(CLIENT_AS_PLAYED), null),
			BossRecords.NO_RULES_STAMP);
		assertEquals(BossRecords.scoringStamp(OLD, new BossRules.Boss()), BossRecords.NO_RULES_STAMP);
		assertTrue(BossRecords.NO_RULES_STAMP.startsWith("e" + BossRecords.EXECUTION_FORMULA + "-"));
	}

	/** The stamp's Gson writes NaN and the infinities as T-195's did, rather than refusing them. */
	@Test
	public void specialFloatingPointValuesStillWrite()
	{
		final BossRules.Boss b = new BossRules.Boss();
		b.stall = new BossRules.StallRule();
		b.stall.holdAboveHp = 400;
		final BossRules.UptimeAllowance a = new BossRules.UptimeAllowance();
		b.uptimeAllowances = new ArrayList<>();
		b.uptimeAllowances.add(a);
		assertEquals(BossRecords.scoringStamp(OLD, b), BossRecords.scoringStamp(BossRecords.stampGson(RuneLiteAPI.GSON), b));
		final Gson stampGson = BossRecords.stampGson(RuneLiteAPI.GSON);
		assertEquals("NaN", stampGson.toJson(Double.NaN));
		assertEquals("Infinity", stampGson.toJson(Double.POSITIVE_INFINITY));
	}

	/** Every boss in the bundled {@code boss-rules.json}, read as the plugin reads it (the client's Gson). */
	private static List<BossRules.Boss> bundledBosses() throws IOException
	{
		try (InputStream in = BossRules.class.getResourceAsStream("boss-rules.json"))
		{
			assertNotNull(in);
			final BossRules.RulesFile file = BossRules.read(RuneLiteAPI.GSON,
				new InputStreamReader(in, StandardCharsets.UTF_8));
			assertNotNull(file);
			final List<BossRules.Boss> out = new ArrayList<>();
			for (BossRules.Boss b : file.bosses)
			{
				if (b != null && b.name != null && b.npcIds != null)
				{
					out.add(b);
				}
			}
			return out;
		}
	}
}
