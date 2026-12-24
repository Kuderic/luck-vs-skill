package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import org.junit.After;
import org.junit.Test;

/**
 * T-309 (Eric, 2026-12-23: "Go with not random"): a view whose expected sd is under 2% of its expected damage has no luck to
 * measure. The tile reads "not random" with no percentile and no seconds, the player's party row has no luck mark, and
 * the update sends luck as unknown.
 */
public class SidePanelNotRandomTest
{
	private static final String TIP = "Hits here can't miss and barely vary, so luck isn't measured.";

	@After
	public void reset()
	{
		SidePanelFight.useTarget(SidePanelModel.DEFAULT_TARGET);
		SidePanelStyle.setText(false, false);
	}

	/** A room of one fight: {@code dealt} over {@code attacks} attacks expected {@code expected} with {@code sd} in all. */
	static SidePanelTargetExamples.Room room(String name, int npc, int attacks, int dealt, double expected, double sd)
	{
		final int[] clock = {0};
		final FightTimeline.Store store = new FightTimeline.Store();
		store.setClock(() -> clock[0]);
		final Encounter room = new Encounter(name, null, SidePanelExamples.at(14, 0));
		final Fight f = new Fight(name, npc, 1, 2500, SidePanelExamples.at(14, 0), null, 0);
		store.attach(f);
		for (int i = 0; i < attacks; i++)
		{
			clock[0] = 4 * i;
			f.recordAttackMade();
			store.of(f).describeLatest("Twisted bow", 20997, null, FightTimeline.Style.RANGED, 4 * i);
			f.recordExpected(60, 1, expected / attacks, sd < 0 ? -1 : sd * sd / attacks);
			f.recordDamageDealt(dealt * (i + 1) / attacks - dealt * i / attacks, 0L, true);
			store.of(f).attributeSplat(Integer.MIN_VALUE);
			for (int k = 0; k < 4; k++)
			{
				clock[0] = 4 * i + k;
				f.recordTickSpent();
			}
		}
		f.end(true, SidePanelExamples.at(14, 0) + attacks * 2400L);
		room.add(f);
		return new SidePanelTargetExamples.Room(room, store);
	}

	private static PanelSnapshot.KillCard card(SidePanelTargetExamples.Room r)
	{
		return SidePanelModel.fight(SidePanelTargetExamples.input(r)).card;
	}

	private static void notRandom(PanelSnapshot.KillCard c)
	{
		assertEquals("not random", c.luckWord.text);
		assertEquals(SidePanelStyle.MUTED, c.luckWord.colour);
		assertTrue(Double.isNaN(c.luckP));
		assertNull(c.luckTime);
		assertTrue(c.luckTip, c.luckTip.endsWith(TIP));
	}

	/** Eric's log: {@code LUCK Elidinis' Warden (npc 11753): A 2347, E 2415.3, sd 22.2 ... percentile 0.1%}. */
	@Test
	public void theWardensPhaseTwoIsNotRandom()
	{
		final PanelSnapshot.KillCard c = card(room("Wardens", 11753, 77, 2347, 2415.3, 22.2));
		notRandom(c);
		// The DPS line stays.
		assertFalse(c.dps == null || c.expDps == null);
	}

	/** Two certain max hits, no spread at all: it read "no spread" before. */
	@Test
	public void aVoidFlareAloneIsNotRandom()
	{
		notRandom(card(room("Void Flare", 14179, 2, 140, 137, 0)));
	}

	/** An sd of 7.5% of the expected, the smallest of Eric's Zebak kills. */
	@Test
	public void zebakKeepsItsPercentile()
	{
		final PanelSnapshot.KillCard c = card(room("Zebak", 11730, 90, 2600, 2532, 190));
		assertEquals(DamageMoments.percentile(2600, 2532, 190 * 190), c.luckP, 1e-9);
		assertFalse(c.luckTime == null);
		assertFalse(c.luckTip, c.luckTip.contains(TIP));
	}

	/** A spread nobody recorded isn't a certain hit. */
	@Test
	public void anUnknownSpreadIsStillNoSpread()
	{
		final PanelSnapshot.KillCard c = card(room("Zebak", 11730, 90, 2600, 2532, -1));
		assertEquals("no spread", c.luckWord.text);
		assertFalse(c.luckTip, c.luckTip.contains(TIP));
	}

	@Test
	public void atYamaTheAddsAreNotRandomAndTheBossIs()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelTargetExamples.input(SidePanelTargetExamples.yama()));
		assertFalse(Double.isNaN(t.card(0).luckP));
		notRandom(t.card(1));
		assertFalse(Double.isNaN(t.card(2).luckP));
	}

	@Test
	public void liveItSaysCalculatingUntilTheFifthAttack()
	{
		for (int attacks : new int[]{4, 5})
		{
			final SidePanelModel.Input in = SidePanelTargetExamples.input(room("Wardens", 11753, attacks, 160, 157, 2));
			final PanelSnapshot.KillCard c = SidePanelModel.figures(new PanelSnapshot.KillCard(true, "Wardens",
				SidePanelStyle.MELEE, -1, "", null, "live", "0:12"), in, new LedgerRows.Numbers(in.scope), false, null);
			assertEquals(attacks < 5 ? "calculating" : "not random", c.luckWord.text);
			assertEquals(attacks >= 5, c.luckTip.endsWith(TIP));
		}
	}

	/** The update sends that luck as unknown, as today's code does, whole and by side; the row then has no mark. */
	@Test
	public void theUpdateAndThePartyRowHaveNoLuck()
	{
		final SidePanelTargetExamples.Room yama = SidePanelTargetExamples.yama();
		final LuckVsSkillUpdate u = new Gson().fromJson(new Gson().toJson(PartyShare.build(LuckVsSkillUpdate.ROOM_END,
			yama.room, null, 0)), LuckVsSkillUpdate.class);
		assertTrue(u.p >= 0);
		assertTrue(u.part(u.b).p >= 0);
		assertEquals(-1, u.part(u.ad).p, 0);
		assertEquals(0, u.part(u.ad).ls, 0);
		final PanelSnapshot.PartyTab t = SidePanelParty.party(SidePanelOneSwitchTest.mixedParty(yama));
		final PanelSnapshot.PartyRow adds = t.view(1).row(SidePanelParty.YOU_ID);
		assertTrue(Double.isNaN(adds.luckP));
		assertEquals("", adds.luckWords);
		assertFalse(Double.isNaN(t.view(0).row(SidePanelParty.YOU_ID).luckP));
	}
}
