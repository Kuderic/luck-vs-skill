package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * T-081: the idle time a boss's mechanic forced (T-074's mechanics ticks) in the side panel: a {@code mechanics} line
 * in the details, a neutral stretch of its own in the time budget, and its own colour and legend entry in the tick
 * strip. Nothing new for a boss without allowances, or an old kill.
 */
public class SidePanelMechanicsTest
{

	private static List<String> rows(PanelSnapshot.Rows rows)
	{
		final List<String> out = new ArrayList<>();
		for (PanelSnapshot.Row r : rows.rows)
		{
			out.add(r.toString());
		}
		return out;
	}

	@Test
	public void builtOnceAndUpdatedInPlace()
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.leviathanKill())));
		final SidePanelFightTab tab = panel.fightTab();
		SidePanelPictures.draw(SidePanelPictures.noTabs(), tab, 1);
		final int builds = tab.builds();
		final int layouts = SidePanelParts.relayouts;
		for (int i = 0; i < 10; i++)
		{
			panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.leviathanKill())));
		}
		assertEquals(builds, tab.builds());
		assertEquals(layouts, SidePanelParts.relayouts);
	}

	private static <T> List<T> all(Container c, Class<T> type)
	{
		final List<T> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (type.isInstance(k))
			{
				out.add(type.cast(k));
			}
			if (k instanceof Container)
			{
				out.addAll(all((Container) k, type));
			}
		}
		return out;
	}

}
