package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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
		// The card replaces the old header and its " (dead)" suffix; no kill count known, so no corner.
		assertEquals("", t.card.corner);
		assertEquals("700 HP · solo · 3:31 pm", t.card.sub);
		assertEquals("2:16", t.card.clock);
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
		assertNull(tab(in).healed);
		// T-202: in Damage, under its rows (Details is gone).
		assertEquals("68", tab(SidePanelExamples.dead()).healed);
		assertTrue(SidePanelProbe.drawn(SidePanelProbe.panel(SidePanelExamples.dead()).fightTab()).containsAll(
			java.util.Arrays.asList("Boss healed", "68")));
	}

	@Test
	public void theWarningHidesLuckAndExpected()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelExamples.unsure());
		assertNotNull(t.warning);
		assertEquals("unsure", t.card.luckWord.text);
		assertNull(t.card.expDps);
		assertEquals("418 yours", t.damage.hint.text);
	}

	@Test
	public void unscoredAddsReadOnTheBoss()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelExamples.unscoredAdds());
		assertNotNull(t.unscoredNote);
		assertTrue(t.unscoredNote, t.unscoredNote.contains("(1:21)"));
		assertTrue(t.card.dpsTip, t.card.dpsTip.contains("burn 0.1"));
	}


	// ---- luck removed: the same kills LedgerHistory takes your average from ----

	// ---- T-038: eating as its own stretch of the time budget ----
}
