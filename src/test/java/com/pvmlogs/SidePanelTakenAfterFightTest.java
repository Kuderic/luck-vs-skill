package com.pvmlogs;

import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * T-068 (T-067's finding D-1): the Damage taken card shows its total only while
 * the fight runs; hits, biggest hit and "without protection" come once it has
 * ended, as the overlay keeps them for its Summary. The trip waits for no fight
 * to run.
 */
public class SidePanelTakenAfterFightTest
{

	@Test
	public void theOverlayAgrees()
	{
		// The overlay's live rows hold no hits, biggest hit or without protection; its Summary, after the fight, does.
		final SidePanelModel.Input mid = SidePanelExamples.takenMidFight();
		final List<LedgerRows.Row> live = LedgerRows.build(mid.scope, LedgerRows.State.fight("Vardorvis", false, false,
			false), new LedgerRows.Settings());
		for (LedgerRows.Row r : live)
		{
			final String label = String.valueOf(r.left).trim();
			assertTrue(label, !label.equals("hits") && !label.equals("biggest hit") && !label.equals("without protection"));
		}
	}
}
