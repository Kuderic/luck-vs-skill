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
 * The side panel's model, built from the fixture scopes ({@link LedgerExamples}),
 * and the luck-removed average. T-241: the checks against the fight overlay's
 * rows went with the overlay.
 */
public class SidePanelModelTest
{
	private static PanelSnapshot.FightTab tab(SidePanelModel.Input in)
	{
		return SidePanelModel.fight(in);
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
