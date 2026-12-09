package com.pvmlogs;

import java.awt.Component;
import java.util.Arrays;

/**
 * T-128's helpers, kept for the party tests that use them. T-238 (edition D): a member's click-in Fight tab is gone, and
 * its tests with it.
 */
final class SidePanelPartyMemberViewTest
{
	private SidePanelPartyMemberViewTest()
	{
	}

	/** T-176: your own Fight panels, the Fight tab's: the example's where it has them, else a kill of yours. */
	static PanelSnapshot.FightTab yours(SidePanelParty.Input in)
	{
		final PanelSnapshot.FightTab f = SidePanelPartyExamples.YOURS.get(in);
		return f != null ? f : SidePanelModel.fight(SidePanelExamples.dead());
	}

	/** T-176: {@code c}'s place among the Fight tab's own children (the child it sits in); -1 for none. */
	static int place(SidePanelFightTab tab, Component c)
	{
		for (Component k = c; k != null; k = k.getParent())
		{
			if (k.getParent() == tab)
			{
				return Arrays.asList(tab.getComponents()).indexOf(k);
			}
		}
		return -1;
	}
}
