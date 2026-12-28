package com.pvmlogs;

import java.awt.event.MouseEvent;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * T-198 (Eric played T-196's card, 2026-11-09 23:34): the card's tooltips wrap at every text size.
 */
public class SidePanelCardFixesTest
{
	@After
	public void plainText()
	{
		SidePanelStyle.setText(false, false);
	}

	@Test
	public void aTooltipWrapsIntoShortLines()
	{
		final String tip = SidePanelStyle.tip("Your hits, from your play only (never luck), against your own last kills"
			+ " of this boss, written out at length so it must wrap.<br>And a second paragraph.");
		assertTrue(tip, tip.startsWith("<html>") && tip.endsWith("</html>"));
		for (String line : tip.substring(6, tip.length() - 7).split("<br>"))
		{
			assertTrue(line, line.length() <= SidePanelStyle.TIP_LINE);
		}
		assertTrue(tip, tip.contains("never luck"));
		assertEquals("<html>short</html>", SidePanelStyle.tip("short"));
	}

	@Test
	public void theCardsTooltipsWrapAtEveryTextSize()
	{
		for (int mode = 0; mode < 3; mode++)
		{
			SidePanelStyle.setText(mode == 1, mode == 2);
			// Every tip on the tab, the card's (luck, DPS, the clock) with Damage's.
			final SidePanelFight tab = SidePanelProbe.panel(SidePanelKillCardExamples.allBadges()).fightTab();
			int tips = 0;
			for (String tip : SidePanelProbe.tips(tab))
			{
				tips++;
				assertTrue(tip, tip.startsWith("<html>"));
				for (String line : tip.replaceAll("</?html>", "").split("<br>"))
				{
					assertTrue(mode + ": " + line, line.replaceAll("<[^>]*>", "").length() <= SidePanelStyle.TIP_LINE);
				}
			}
			assertTrue(tips >= 3);
		}
	}

	/** T-325: Damage's header says what its figure is on hover, over the header alone; nothing on it is clickable. */
	@Test
	public void theHeaderHasItsHoverAndNothingToClick()
	{
		final SidePanelFight tab = SidePanelProbe.panel(SidePanelKillCardExamples.araxxorKill()).fightTab();
		final SidePanelFold damage = tab.damage();
		SidePanelProbe.draw(tab, 1);
		assertEquals(SidePanelStyle.tip(SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).damage.tooltip),
			damage.getToolTipText(at(damage, 5)));
		assertNull(damage.getToolTipText(at(damage, damage.getHeight() - 5)));
		// The one listener is Swing's own, for the tooltip.
		assertEquals(1, damage.getMouseMotionListeners().length);
		final int height = damage.getHeight();
		damage.dispatchEvent(new MouseEvent(damage, MouseEvent.MOUSE_CLICKED, 0, 0, 5, 5, 1, false));
		SidePanelProbe.draw(tab, 1);
		assertEquals(height, damage.getHeight());
	}

	private static MouseEvent at(SidePanelFold s, int y)
	{
		return new MouseEvent(s, MouseEvent.MOUSE_MOVED, 0, 0, 5, y, 0, false);
	}
}
