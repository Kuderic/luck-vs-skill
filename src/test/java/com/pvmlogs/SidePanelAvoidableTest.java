package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * T-044: avoidable eating and damage taken by attack in the side panel, after a
 * ruled fight only. Figures: Eric's 16:03 kill 4 as T-041 replays it (#46).
 */
public class SidePanelAvoidableTest
{
	private static PanelSnapshot.FightTab tab(SidePanelModel.Input in)
	{
		return SidePanelModel.fight(in);
	}

	private static LedgerRows.Numbers numbers(SidePanelModel.Input in)
	{
		return new LedgerRows.Numbers(in.scope);
	}

	// ---- 1. Where the time went ----

	// ---- 2. The Execution card, 3. the tile ----

	@Test
	public void theCardsSecondsLostIncludeAvoidableEating()
	{
		final SidePanelModel.Input in = SidePanelExamples.ruledKill(true);
		final LedgerRows.Numbers n = numbers(in);
		// T-202: the card's Skill (no tiles).
		final PanelSnapshot.KillCard card = tab(in).card;
		assertEquals(LedgerRows.partPercent(n.execution), card.skill);
		final double lost = SidePanelModel.lostSeconds(n, false) + 10.8;
		assertEquals("-" + SidePanelModel.secs(lost), card.lost);
		assertEquals(lost, SidePanelModel.lostSeconds(n, true), 1e-9);
	}

	// ---- 4. Damage taken ----

	// ---- 6. Nothing new mid-fight; unruled unchanged ----

	// ---- 4. The trip's sums ----

	// ---- 5. History ----

}
