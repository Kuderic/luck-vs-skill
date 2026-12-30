package com.pvmlogs;

import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

/**
 * T-112: the Fight tab's order. T-238 (edition D): the card, then Damage, then Tools; a room with adds keeps the same
 * order, its switch in Damage's header (Targets go).
 */
public class SidePanelFightOrderTest
{
	@Test
	public void afterAKillTheTabReadsTheCardThenDamage()
	{
		assertEquals("[card, damage]", order(SidePanelExamples.dead()).toString());
	}

	@Test
	public void liveTheSameOrder()
	{
		assertEquals("[card, damage]", order(SidePanelExamples.live()).toString());
	}

	@Test
	public void aRoomWithAddsTheSameOrder()
	{
		assertEquals("[card, damage]", order(SidePanelExamples.unscoredAdds()).toString());
	}


	/** The tab's parts in order, with the kill card as "card". */
	private static List<String> order(SidePanelModel.Input in)
	{
		final SidePanelFight tab = SidePanelProbe.panel(in).fightTab;
		final List<String> out = new ArrayList<>();
		for (Component k : tab.getComponents())
		{
			if (k instanceof SidePanelFold)
			{
				out.add(((SidePanelFold) k).title.toLowerCase());
			}
			else if (k == tab.head)
			{
				out.add("card");
			}
		}
		return out;
	}
}
