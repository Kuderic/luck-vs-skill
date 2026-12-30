package com.pvmlogs;

import java.awt.event.MouseEvent;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * T-198 (Eric played T-196's card, 2026-11-09 23:34): the card's tooltips wrap.
 */
public class SidePanelCardFixesTest
{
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
	public void theCardsTooltipsWrap()
	{
		// Every tip on the panel: the live clock's, the switch's, the warning's and the buttons'.
		int tips = 0;
		for (String tip : SidePanelProbe.states().values().stream().flatMap(s -> SidePanelProbe.tips(SidePanelProbe.panel(s))
			.stream()).collect(java.util.stream.Collectors.toList()))
		{
			tips++;
			assertTrue(tip, tip.startsWith("<html>"));
			if (tip.contains("<table"))
			{
				// T-350: a weapon's box, a table in columns of its own (WeaponBoxTest).
				continue;
			}
			for (String line : tip.replaceAll("</?html>", "").split("<br>"))
			{
				// An address has no space to break at.
				assertTrue(line, line.length() <= SidePanelStyle.TIP_LINE || !line.contains(" "));
			}
		}
		assertTrue(tips > 20);
	}

	/** T-325: nothing on Damage is clickable; T-349: nor has it a hover. */
	@Test
	public void damageHasNoHoverAndNothingToClick()
	{
		final SidePanelFight tab = SidePanelProbe.panel(SidePanelKillCardExamples.araxxorKill()).fightTab;
		final SidePanelFold damage = tab.damage;
		SidePanelProbe.draw(tab, 1);
		for (int y = 0; y < damage.getHeight(); y++)
		{
			assertNull(damage.getToolTipText(at(damage, y)));
		}
		assertEquals(0, damage.getMouseMotionListeners().length);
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
