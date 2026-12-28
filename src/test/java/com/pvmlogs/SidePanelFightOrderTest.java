package com.pvmlogs;

import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * T-112: the Fight tab's order. T-238 (edition D): the card, then Damage, then Tools; a room with adds keeps the same
 * order, its switch in Damage's header (Targets go).
 */
public class SidePanelFightOrderTest
{
	@Test
	public void afterAKillTheTabReadsTheCardThenDamage()
	{
		assertEquals("[card, damage, tools]", order(SidePanelExamples.dead()).toString());
	}

	@Test
	public void liveTheSameOrder()
	{
		assertEquals("[card, damage, tools]", order(SidePanelExamples.live()).toString());
	}

	@Test
	public void aRoomWithAddsTheSameOrder()
	{
		assertEquals("[card, damage, tools]", order(SidePanelExamples.unscoredAdds()).toString());
	}

	@Test
	public void saveLogIsUnderToolsBeforeDuringAndAfterAFight()
	{
		// #295's finding: Save log showed only in the empty state; T-238 put it under Tools, there at any time.
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelExamples.empty(), SidePanelExamples.preAttack(),
			SidePanelExamples.live(), SidePanelExamples.dead(), SidePanelKillCardExamples.araxxorKill()})
		{
			final SidePanelFight tab = SidePanelProbe.panel(in).fightTab();
			javax.swing.JButton save = null;
			for (Component k : SidePanelProbe.components(tab))
			{
				if (k instanceof javax.swing.JButton && "Save log".equals(((javax.swing.JButton) k).getText()))
				{
					save = (javax.swing.JButton) k;
				}
			}
			assertNotNull(in.kind + " has Save log", save);
			assertEquals(SidePanelFight.SAVE_TIP, Tips.plain(save.getToolTipText()));
			final SidePanelFold tools = (SidePanelFold) javax.swing.SwingUtilities.getAncestorOfClass(SidePanelFold.class,
				save);
			assertEquals("Tools", tools.title);
			assertTrue(save.isShowing() || save.getWidth() > 0);
		}
	}

	/** The tab's parts in order, with the kill card as "card". */
	private static List<String> order(SidePanelModel.Input in)
	{
		final SidePanelFight tab = SidePanelProbe.panel(in).fightTab();
		final List<String> out = new ArrayList<>();
		for (Component k : tab.getComponents())
		{
			if (k instanceof SidePanelFold)
			{
				out.add(((SidePanelFold) k).title.toLowerCase());
			}
			else if (k == tab.head())
			{
				out.add("card");
			}
		}
		return out;
	}
}
