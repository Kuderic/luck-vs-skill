package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/**
 * T-033 item 6: the side panel's figures are the overlay's. Each state is built
 * from the overlay's own fixture scopes ({@link LedgerExamples}) and every
 * tile, part and word is checked against what {@link LedgerRows} puts on the
 * overlay for the same scope, so the two can't drift apart. Then the time
 * budget's arithmetic (spec section 4) and the luck-removed average.
 */
public class SidePanelModelTest
{
	private static PanelSnapshot.FightTab tab(SidePanelModel.Input in)
	{
		return SidePanelModel.fight(in);
	}

	/** The overlay's rows for this scope and state, with every setting on. */
	private static List<LedgerRows.Row> overlay(LedgerRows.Scope s, LedgerRows.State state)
	{
		return LedgerRows.build(s, state, new LedgerRows.Settings());
	}

	private static LedgerRows.Row row(List<LedgerRows.Row> rows, String left)
	{
		for (LedgerRows.Row r : rows)
		{
			if (r.left.equals(left))
			{
				return r;
			}
		}
		throw new AssertionError("no overlay row " + left + " in " + rows);
	}

	private static LedgerRows.Numbers n0(SidePanelModel.Input in)
	{
		return new LedgerRows.Numbers(in.scope);
	}

	/**
	 * The figures say what the overlay says. T-202: no tiles in any view; a room's are on its card, and every view's
	 * sections carry theirs in their headers' lines.
	 */
	private static void sameAsOverlay(SidePanelModel.Input in, LedgerRows.State state)
	{
		final PanelSnapshot.FightTab t = tab(in);
		assertNull(t.tiles);
		final List<LedgerRows.Row> rows = overlay(in.scope, state);
		final LedgerRows.Numbers n = n0(in);

		// The overlay's "bottom 20% (14 s slower)": the band is Luck's line (after the fight) and the card's word.
		final LedgerRows.Row luck = row(rows, "Luck");
		if (!Double.isNaN(n.percentile))
		{
			assertTrue(luck.right, luck.right.startsWith(LedgerRows.band(n.percentile) + " ("));
		}

		// Damage's line holds the overlay's total.
		final String damage = row(rows, "Damage/expected").right.split(" ")[0];
		assertTrue(t.summaries.get("damage").text, t.summaries.get("damage").text.replace(",", "")
			.contains(damage.replace(",", "").split("/")[0]));

		// The card's DPS reads the same Numbers the overlay's rows do (T-200's rate).
		if (t.card != null)
		{
			final SidePanelModel.Rate r = SidePanelModel.rate(n, in);
			assertEquals(Double.isNaN(r.dps) ? null : LedgerRows.oneDecimal(r.dps), t.card.dps);
		}
	}

	@Test
	public void liveFiguresAreTheOverlays()
	{
		sameAsOverlay(SidePanelExamples.live(), LedgerRows.State.fight("Vardorvis", false, false, false));
	}

	@Test
	public void killFiguresAreTheOverlays()
	{
		sameAsOverlay(SidePanelExamples.dead(), LedgerRows.State.fight("Vardorvis", true, true, false));
	}

	@Test
	public void endedFiguresAreTheOverlays()
	{
		sameAsOverlay(SidePanelExamples.ended(), LedgerRows.State.fight("Vardorvis", true, false, false));
	}

	@Test
	public void raidFiguresAreTheOverlays()
	{
		sameAsOverlay(SidePanelExamples.raid(), LedgerRows.State.raid("Tombs of Amascut", 3, false, false));
	}

	@Test
	public void killReadsAsTheCanvasHasIt()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelExamples.dead());
		assertEquals(PanelSnapshot.State.DEAD, t.state);
		assertEquals(" (dead)", t.header.suffix.text);
		assertEquals(SidePanelStyle.DEAD, t.header.suffix.colour);
		assertEquals("700 HP · solo · 3:31 pm", t.header.sub.text);
		assertEquals("2:16", t.header.clock.text);
		// T-202: no tiles; their figures are the card's and the sections' lines.
		assertNull(t.tiles);
		assertEquals("-14 s", t.card.luckTime);
		assertEquals("Thrall", t.damage.rows.get(2).name);
		assertEquals("80", t.damage.rows.get(2).damage);
		// T-134: the DPS counts the thrall; its hover keeps the weapon's alone.
		assertTrue(t.card.dpsTip, t.card.dpsTip.contains("weapon 5.0, thrall 0.6"));
		// Uptime's 15 idle seconds and stat boost 2.4 s: 17.4 s, rounded. Eating's 4.2 s isn't one of Execution's parts
		// (T-038).
		assertEquals("87%", t.card.skill);
		assertEquals("-17 s", t.card.lost);
	}

	// ---- the time budget (spec section 4) ----

	// ---- the guardrails (spec section 8) ----

	@Test
	public void bossHealedAfterTheFightOnly()
	{
		final SidePanelModel.Input in = SidePanelExamples.live();
		((LedgerExamples.FakeScope) in.scope).healed = 40;
		assertNull(tab(in).clear.healed);
		// T-202: in Damage, under its share bar (Details is gone).
		final PanelSnapshot.Row healed = tab(SidePanelExamples.dead()).clear.healed;
		assertEquals("Boss healed", healed.left.text);
		assertEquals("68", healed.right.text);
	}

	@Test
	public void theWarningHidesLuckAndExpected()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelExamples.unsure());
		assertNotNull(t.banner);
		assertNull(t.tiles);
		assertEquals("unsure", t.card.luckWord.text);
		assertNull(t.card.expDps);
		assertEquals("418", t.summaries.get("damage").text);
	}

	@Test
	public void unscoredAddsReadOnTheBoss()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelExamples.unscoredAdds());
		assertNotNull(t.unscoredNote);
		assertTrue(t.unscoredNote, t.unscoredNote.contains("(1:21)"));
		assertEquals(2, t.targets.rows.size());
		assertEquals("not scored", t.targets.rows.get(1).chip.text);
		assertTrue(t.card.dpsTip, t.card.dpsTip.contains("burn 0.1"));
	}

	@Test
	public void structureChangesOnlyWithTheSections()
	{
		final SidePanelModel.Input a = SidePanelExamples.live();
		final SidePanelModel.Input b = SidePanelExamples.live();
		((LedgerExamples.FakeScope) b.scope).combatTicks += 1;
		b.scoredThrall += 12;
		assertEquals(tab(a).structure(), tab(b).structure());
		assertFalse(tab(a).structure().equals(tab(SidePanelExamples.dead()).structure()));
	}

	// ---- luck removed: the same kills LedgerHistory takes your average from ----

	private static final String BOSS = "Vardorvis";

	/** A kill of {@code seconds}, its damage {@code luck} off what was expected. */
	private static Fight kill(double seconds, int luck, boolean newBuild, boolean died)
	{
		final Fight f = new Fight(BOSS, NpcIds.GOBLIN, 1, 700, 0L, null, 0);
		final int ticks = (int) Math.round(seconds / 0.6);
		final int attacks = Math.max(1, ticks / 4);
		for (int i = 0; i < attacks; i++)
		{
			f.recordAttackMade(false, newBuild ? 1.0 : -1);
			f.recordExpected(40, 0.5, 10);
		}
		for (int i = attacks; i < ticks; i++)
		{
			f.recordTickSpent();
		}
		f.recordDamageDealt(attacks * 10 + luck, 1L, true);
		f.end(died, 2L);
		return f;
	}

	private static List<Fight> newestFirst(Fight... oldestFirst)
	{
		final List<Fight> list = new ArrayList<>(Arrays.asList(oldestFirst));
		Collections.reverse(list);
		return list;
	}

	private static Encounter current()
	{
		final Encounter room = new Encounter(BOSS, null, 0L);
		room.add(kill(100, 0, true, true));
		return room;
	}

	@Test
	public void luckRemovedTakesTheSameKillsAsYourAverage()
	{
		// No luck in any of them, so each kill's T* is its clock and the two spreads must be the same: an old-build kill and a
		// fight that wasn't a kill are left out of both.
		final List<Fight> history = newestFirst(kill(110, 0, true, true), kill(300, 0, false, true),
			kill(120, 0, true, true), kill(50, 0, true, false), kill(115, 0, true, true), kill(130, 0, true, true),
			kill(125, 0, true, true));
		final Encounter room = current();
		final LedgerHistory.Average a = LedgerHistory.of(history, room);
		final LedgerHistory.Spread r = SidePanelModel.luckRemoved(history, room);
		assertNotNull(a);
		assertNotNull(r);
		assertEquals(a.actual.median, r.median, 1e-9);
		assertEquals(a.actual.lowerQuartile, r.lowerQuartile, 1e-9);
		assertEquals(a.actual.upperQuartile, r.upperQuartile, 1e-9);
	}

	@Test
	public void luckRemovedIsTheClockPlusLuck()
	{
		final List<Fight> history = newestFirst(kill(120, -50, true, true), kill(120, -50, true, true),
			kill(120, -50, true, true), kill(120, -50, true, true), kill(120, -50, true, true));
		final LedgerHistory.Spread r = SidePanelModel.luckRemoved(history, current());
		assertNotNull(r);
		final double star = new LedgerRows.Numbers(LedgerRows.of(LedgerHistory.rooms(history, BOSS).get(0)))
			.expectedDuration;
		assertTrue(star < 120);
		assertEquals(star, r.median, 1e-9);
	}

	@Test
	public void luckRemovedNeedsFiveKills()
	{
		assertNull(SidePanelModel.luckRemoved(newestFirst(kill(110, 0, true, true), kill(120, 0, true, true),
			kill(115, 0, true, true), kill(130, 0, true, true)), current()));
	}

	// ---- T-038: eating as its own stretch of the time budget ----
}
