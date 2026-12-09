package com.pvmlogs;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JComponent;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * T-118, to the brief's split (Eric, 2026-10-30 10:04): time spent not attacking reads in ticks (uptime, eating,
 * mechanics, unscored adds, the Execution total); luck and comparisons with a kill's time stay in seconds; the setup
 * costs (stat boost, prayer, gear) read in damage, from T-117's figures: on the Execution card, and since T-123 (Eric,
 * 2026-10-31) in Where the time went too, with their ticks there on hover. Clocks stay clocks, and everything fits at 1×
 * and 2× in Normal, Smooth and Larger text.
 */
public class SidePanelTicksTest
{

	@Test
	public void theCardIsSeconds()
	{
		// T-196: the card writes time in seconds, never ticks, with T-199's sign (T-202: no tiles any more).
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelExamples.dead());
		assertEquals("-14 s", t.card.luckTime);
		assertEquals("-17 s", t.card.lost);
	}

	@Test
	public void aRunsPaceStaysInSeconds()
	{
		// "one every 18 s" is a pace, not time won or lost.
		final PanelSnapshot.FightTab run = SidePanelModel.fight(SidePanelRunExamples.saved());
		boolean pace = false;
		for (PanelSnapshot.Tile t : run.tiles)
		{
			pace |= t.sub.text.startsWith("one every ") && t.sub.text.endsWith(" s");
		}
		assertTrue(pace);
	}

	private static PvmPerformancePanel fight(SidePanelModel.Input in)
	{
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelModel.fight(in)));
		// T-202: every view's sections fold under the card; open them so their texts are drawn.
		SidePanelPictures.openAll(p.fightTab());
		return p;
	}

	private static List<Component> all(Container c)
	{
		final List<Component> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			out.add(k);
			if (k instanceof Container)
			{
				out.addAll(all((Container) k));
			}
		}
		return out;
	}
}
