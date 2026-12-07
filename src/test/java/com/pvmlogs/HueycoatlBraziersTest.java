package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/**
 * T-226: the Hueycoatl's lit braziers give the players 30% more damage (OSRS Wiki, The Hueycoatl: "activating a 30%
 * damage bonus for players"). No signal for them is known, so they count as lit from the first hitsplat of an ordinary
 * attack over the most one could deal without them, on the head and the body alike, until her defeat (14012).
 */
public class HueycoatlBraziersTest
{
	private static final BossRules RULES = BossRules.load(new Gson(), null);
	private static final int HEAD = 3345;
	private static final int BODY = 2001;
	private static final int TAIL = 65102;
	private static final ModifierTracker.InsideCheck NOWHERE = (id, range) -> false;

	private final List<String> lines = new ArrayList<>();
	private final ModifierTracker tracker = new ModifierTracker(lines::add);

	private static BossRules.DamageModifierRules rules()
	{
		final BossRules.Boss boss = RULES.forNpc(14009);
		assertNotNull(boss);
		assertEquals("The Hueycoatl", boss.name);
		assertNotNull(boss.damageModifiers);
		return boss.damageModifiers;
	}

	private static BossRules.StateRule lit()
	{
		for (BossRules.StateRule s : rules().states)
		{
			if ("braziers lit".equals(s.name))
			{
				return s;
			}
		}
		throw new AssertionError("no braziers lit state");
	}

	private List<BossRules.ModifierRule> on(int index, int npcId, int tick)
	{
		return tracker.applying(index, rules(), npcId, "MELEE", tick, false, NOWHERE);
	}

	@Test
	public void theRuleIsAsTheBriefSays()
	{
		final BossRules.StateRule s = lit();
		assertTrue(s.startOnHitOverMax);
		assertTrue(s.wholeBoss);
		assertEquals(1, s.endOnNpcId.length);
		assertEquals(14012, s.endOnNpcId[0]);
		assertTrue(ModifierTracker.opensOnHitOverMax(rules()));
		// Her defeated form is hers, so the change into it reaches the rules.
		assertNotNull(RULES.forNpc(14012));
		// The seer isn't a target of hers: the probe logs it by id.
		assertNull(RULES.forNpc(14008));
		assertNotNull(RULES.forNpc(14009).signalProbe);
	}

	@Test
	public void offUntilAHitOverTheMaxThenThirtyPercentOnTheHeadAndBody()
	{
		tracker.onNpcId(HEAD, "The Hueycoatl", rules(), 14009, 100);
		// Off: nothing applies, the 24 max stays 24.
		assertEquals(Collections.emptyList(), on(HEAD, 14009, 110));
		assertEquals(24, ModifierTracker.max(on(HEAD, 14009, 110), 24, 1));

		// A 27 on a 24 max at [140]: lit from then.
		tracker.onHitOverMax(HEAD, "The Hueycoatl", rules(), 27, 24, 140);
		final List<BossRules.ModifierRule> head = on(HEAD, 14009, 141);
		assertEquals(1, head.size());
		assertEquals("braziers", head.get(0).name);
		// On damage, rounded down: 24 x 1.3 = 31.2.
		assertEquals(31, ModifierTracker.max(head, 24, 1));
		assertEquals(61, ModifierTracker.max(head, 47, 0));

		// The body takes it too, carried over as DamageModifiers.spread does; the tail never (its hitsplats re-roll).
		tracker.openWith(BODY, "The Hueycoatl", rules(), lit(), 141, "opened on npc 14009");
		assertEquals(1, on(BODY, 14017, 142).size());
		tracker.openWith(TAIL, "The Hueycoatl", rules(), lit(), 141, "opened on npc 14009");
		assertEquals(Collections.emptyList(), on(TAIL, 14014, 142));

		// The moments: every roll of a 23 and a 24 max through the 1.3, each rounded down: 26.1% more on average, by a
		// brute-force walk of floor(1.3 x max(1, r)) over r = 0..23 and 0..24.
		final DamageMoments off = ModifierTracker.moments(Collections.emptyList(), new int[]{23, 24}, 0.87,
			Integer.MAX_VALUE, true);
		final DamageMoments lit = ModifierTracker.moments(head, new int[]{23, 24}, 0.87, Integer.MAX_VALUE, true);
		assertEquals(1.2612198741960565, lit.mean / off.mean, 1e-9);
	}

	@Test
	public void herDefeatPutsThemOut()
	{
		tracker.onNpcId(HEAD, "The Hueycoatl", rules(), 14009, 100);
		tracker.onHitOverMax(HEAD, "The Hueycoatl", rules(), 28, 24, 140);
		// Through the invulnerable phase: still lit (Eric's second head phases show it from their first ticks).
		tracker.onNpcId(HEAD, "The Hueycoatl", rules(), 14011, 200);
		tracker.onNpcId(HEAD, "The Hueycoatl", rules(), 14009, 300);
		assertEquals(1, on(HEAD, 14009, 301).size());
		// Defeated: out, and the body with her (spread closes it there).
		tracker.openWith(BODY, "The Hueycoatl", rules(), lit(), 141, "opened on npc 14009");
		tracker.onNpcId(HEAD, "The Hueycoatl", rules(), 14012, 400);
		tracker.closeWith(BODY, lit(), 400, "npc 14012");
		assertEquals(Collections.emptyList(), on(HEAD, 14009, 401));
		assertEquals(Collections.emptyList(), on(BODY, 14017, 401));
		// The next kill starts unlit.
		tracker.onNpcId(HEAD, "The Hueycoatl", rules(), 14009, 500);
		assertEquals(Collections.emptyList(), on(HEAD, 14009, 501));
	}

	@Test
	public void namesNoPlayerLeavesOutDropsAndBroadcasts()
	{
		assertTrue(DamageModifiers.namesNoPlayer("An invented message with no name in it."));
		assertTrue(!DamageModifiers.namesNoPlayer("Someone has lit a brazier."));
		assertTrue(!DamageModifiers.namesNoPlayer("Someone received a drop: Tome of earth"));
	}
}
