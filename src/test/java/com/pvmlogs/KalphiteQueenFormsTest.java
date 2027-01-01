package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.io.StringReader;
import java.lang.reflect.Proxy;
import net.runelite.api.Client;
import org.junit.Test;

/**
 * T-359: the Kalphite Queen's two forms have 255 hitpoints each, on one npc index. The count went on from the crawling
 * form's into the airborne one's, so it was spent at the change and a kill expected little past its first 255: Eric's
 * kills of 2026-12-31 dealt 510 to 512 against 168 to 420 expected. Her overhead bar in the oracle's log of 2026-12-26 is
 * full again after the change (56 of 60 after a 16). The hits here are made up.
 */
public class KalphiteQueenFormsTest
{
	private static final Gson GSON = new Gson();
	private static final int INDEX = 7;
	private static final int FULL = 255;
	/** Crawling, airborne: the lair's, and the two other pairs in the game's cache. */
	private static final int[][] PAIRS = {{963, 965}, {4303, 4304}, {6500, 6501}};
	/** The DPS calc's two entries for her (monsters.json at 69eb3b4), as far as the plugin reads them. */
	private static final String DATA = "[" + entry(965, "Airborne", 100, 100, 100, 10) + ","
		+ entry(963, "Crawling", 50, 50, 10, 100) + "]";

	private static String entry(int id, String version, int stab, int slash, int crush, int other)
	{
		return "{\"id\":" + id + ",\"name\":\"Kalphite Queen\",\"version\":\"" + version + "\",\"level\":333,\"size\":5,"
			+ "\"skills\":{\"atk\":300,\"def\":300,\"hp\":255,\"magic\":150,\"ranged\":1,\"str\":300},"
			+ "\"offensive\":{\"atk\":0,\"magic\":0,\"str\":0},\"defensive\":{\"flat_armour\":0,\"stab\":" + stab + ",\"slash\":"
			+ slash + ",\"crush\":" + crush + ",\"magic\":" + other + ",\"heavy\":" + other + ",\"standard\":" + other
			+ ",\"light\":" + other + "},\"attributes\":[\"kalphite\"],\"weakness\":{\"element\":\"fire\",\"severity\":40}}";
	}

	@Test
	public void theAirborneFormStartsFull()
	{
		for (int[] pair : PAIRS)
		{
			final TargetHealth h = health(pair[0]);
			h.damage(INDEX, pair[0], FULL, 1);
			assertEquals(0, h.capRemaining(INDEX, 2));
			// She changes on a tick with no splat.
			h.noteId(INDEX, pair[1], 10);
			assertEquals("npc " + pair[1], FULL, h.capRemaining(INDEX, 10));
			h.damage(INDEX, pair[1], 200, 11);
			assertEquals(55, h.capRemaining(INDEX, 11));
			// Back to crawling, 20 minutes on: with what the airborne form had left (wiki).
			h.noteId(INDEX, pair[0], 2000);
			assertEquals(55, h.capRemaining(INDEX, 2000));
		}
	}

	@Test
	public void aKillExpectsBothForms()
	{
		// Ten hits kill each form, the last of them cut to what was left.
		final int[] hits = {30, 0, 41, 25, 0, 38, 44, 12, 40, 25};
		final TargetHealth h = health(963);
		final double crawling = expected(h, 963, hits, 1);
		assertEquals(0, h.capRemaining(INDEX, 50));
		h.noteId(INDEX, 965, 60);
		final double airborne = expected(h, 965, hits, 61);
		// The same hits on the same hitpoints expect the same again. Without the rule the second form's came to 0.
		assertTrue(crawling > 100);
		assertEquals(crawling, airborne, 1e-9);
	}

	/** What these hits were expected to deal, each read and landed as the plugin does it: max 45 at a 78% chance. */
	private static double expected(TargetHealth h, int npcId, int[] hits, int from)
	{
		double sum = 0;
		for (int i = 0; i < hits.length; i++)
		{
			final int tick = from + 4 * i;
			final int left = h.capRemaining(INDEX, tick);
			final DamageMoments read = DamageMoments.capped(45, left > 0 ? left : 45).landing(0.78);
			final int cap = PvmPerformancePlugin.landingCap(h.capRemaining(INDEX, tick), h.trustedMaxHp(INDEX));
			final double[] landed = LandingCap.recap(45, 0.78, read.mean, read.variance(), left, cap);
			sum += landed == null ? read.mean : landed[0];
			h.damage(INDEX, npcId, hits[i], tick);
		}
		return sum;
	}

	/** The rule says nothing else of her: her stats, her drains and her place among the bosses are as they were. */
	@Test
	public void nothingElseMoves()
	{
		final BossRules rules = BossRules.load(GSON, null);
		final MonsterStatsProvider with = provider(rules);
		final MonsterStatsProvider without = provider(BossRules.empty());
		for (int id : PAIRS[0])
		{
			final MonsterStatsProvider.MonsterStats now = with.get(id);
			final MonsterStatsProvider.MonsterStats then = without.get(id);
			assertEquals(then.getVersion(), now.getVersion());
			assertEquals(then.getHitpoints(), now.getHitpoints());
			assertEquals(then.getDefenceLevel(), now.getDefenceLevel());
			assertEquals(GSON.toJson(then), GSON.toJson(now));
			assertNull(now.getWarning());
			assertFalse(PvmPerformancePlugin.isMonster("Kalphite Queen", id, false, rules));
			assertFalse(PvmPerformancePlugin.isMonster("Kalphite Queen", id, false, BossRules.empty()));
			final BossRules.Boss queen = rules.forNpc(id);
			assertNotNull(queen);
			assertNull(queen.defenceDrain);
			assertNull(queen.damageModifiers);
			assertNull(queen.unmodelled);
			assertEquals(0, queen.countedHpMargin);
			assertEquals(0, queen.xpBonus, 0);
		}
	}

	/** The pairs the DPS calc doesn't list are scored as the form they are. */
	@Test
	public void theOtherPairsHaveTheirFormsStats()
	{
		final MonsterStatsProvider monsters = provider(BossRules.load(GSON, null));
		for (int[] pair : PAIRS)
		{
			assertEquals("npc " + pair[0], "Crawling", monsters.get(pair[0]).getVersion());
			assertEquals("npc " + pair[1], "Airborne", monsters.get(pair[1]).getVersion());
		}
	}

	private static TargetHealth health(int npcId)
	{
		final TargetHealth h = new TargetHealth();
		h.setRules(BossRules.load(GSON, null));
		ShortForms.setTableMaxHp(h, INDEX, npcId, FULL, 0);
		return h;
	}

	private static MonsterStatsProvider provider(BossRules rules)
	{
		final Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(p, m, a) -> m.getReturnType() == int.class ? (Object) 0 : m.getReturnType() == boolean.class ? (Object) false
				: null);
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, GSON, null, client, new TargetHealth(), null);
		monsters.publish(MonsterStatsProvider.parse(GSON, new StringReader(DATA), rules));
		return monsters;
	}
}
