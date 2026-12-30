package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.BorderLayout;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.JButton;
import org.junit.Test;

/**
 * T-349 (Eric, 2026-12-30: "Let's move Tools somewhere less visible, maybe to the bottom of the side panel?"): the footer,
 * in every state (#295, T-238: Save log is there at any time), and Tools nowhere.
 */
public class SidePanelFooterTest
{
	private static Container footer(PvmPerformancePanel p)
	{
		return (Container) ((BorderLayout) p.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
	}

	private static List<JButton> buttons(Container c)
	{
		return SidePanelProbe.components(c).stream().filter(k -> k instanceof JButton).map(k -> (JButton) k)
			.collect(Collectors.toList());
	}

	@Test
	public void inEveryStateWithToolsNowhere()
	{
		for (Map.Entry<String, PanelSnapshot> e : SidePanelProbe.states().entrySet())
		{
			final PvmPerformancePanel p = SidePanelProbe.panel(e.getValue());
			final List<JButton> b = buttons(footer(p));
			assertEquals(e.getKey(), Arrays.asList("Save log", "GitHub"),
				b.stream().map(JButton::getText).collect(Collectors.toList()));
			assertEquals(SidePanelFight.SAVE_TIP, Tips.plain(b.get(0).getToolTipText()));
			// A link's hover is its address.
			assertEquals("https://github.com/Kuderic/luck-vs-skill/issues/new/choose", Tips.plain(b.get(1).getToolTipText()));
			final List<String> drawn = SidePanelProbe.drawn(p);
			assertFalse(e.getKey(), drawn.contains("Tools"));
			// Among the cards only the warning box has a button, its own.
			assertEquals(e.getKey(), e.getValue().fight.warning == null ? 0 : 1, buttons(p.fightTab).size());
		}
	}

	/** At the panel's end in a short sidebar and a tall one: the cards scroll, the footer doesn't, and its line is on one line. */
	@Test
	public void itStaysAtTheBottom()
	{
		for (int height : new int[]{300, 900})
		{
			final PvmPerformancePanel p = SidePanelProbe.panel(SidePanelTargetExamples.input(
				SidePanelTargetExamples.meleeAndBurn()));
			SidePanelProbe.whole(p, height, 1);
			final Container f = footer(p);
			assertEquals(height, f.getY() + f.getHeight());
			assertEquals(p.getWidth(), f.getWidth());
			final SidePanelFold.Words line = SidePanelProbe.find(f, SidePanelFold.Words.class);
			assertEquals(1, line.lines(line.getWidth()).size());
			assertEquals(SidePanelStyle.MUTED, line.colour);
		}
	}

	/** T-351 (Eric): the hover on Save log and on the warning box's Save debug log says the file names nobody. */
	@Test
	public void saveLogsHoverSaysNoNamesAreSaved()
	{
		final PvmPerformancePanel p = SidePanelProbe.panel(SidePanelExamples.unsure());
		for (JButton b : Arrays.asList(buttons(footer(p)).get(0), buttons(p.fightTab).get(0)))
		{
			assertTrue(b.getText(), Tips.plain(b.getToolTipText()).endsWith("No names or personal information are saved in it."));
		}
	}

	/** T-350: the cards take the sidebar's width by rule, however wide a card would like to be. */
	@Test
	public void theCardsAreNeverWiderThanTheSidebar()
	{
		final PvmPerformancePanel p = SidePanelProbe.panel(SidePanelExamples.unsure());
		p.fightTab.setPreferredSize(new java.awt.Dimension(900, 1200));
		SidePanelProbe.whole(p, 600, 1);
		assertEquals(p.fightTab.getParent().getWidth(), p.fightTab.getWidth());
		assertTrue(p.fightTab.getWidth() <= p.getWidth());
	}

	/** Save log saves, from the footer and from the warning box. */
	@Test
	public void saveLogSaves()
	{
		final List<String> saved = new ArrayList<>();
		final SidePanelFight tab = new SidePanelFight(() -> saved.add("saved"), null);
		tab.apply(SidePanelModel.fight(SidePanelExamples.unsure()));
		buttons(tab.footer()).get(0).doClick();
		buttons(tab).get(0).doClick();
		assertEquals(Arrays.asList("saved", "saved"), saved);
	}

	/** The three hovers Eric took out: nothing on Damage, luck or the DPS line; the live clock keeps its own. */
	@Test
	public void noHoverOnDamageLuckOrTheDpsLine()
	{
		for (PanelSnapshot s : SidePanelProbe.states().values())
		{
			for (String tip : SidePanelProbe.tips(SidePanelProbe.panel(s)))
			{
				assertFalse(tip, tip.matches("(?s).*(rolls of these|Your weapons dealt|Per second of|luck is hidden).*"));
			}
		}
		final SidePanelFight tab = SidePanelProbe.panel(SidePanelKillCardExamples.araxxorKill()).fightTab;
		assertNull(tab.damage.getToolTipText());
		// The share bar, over the weapon rows with a box of their own (T-350).
		assertNull(tab.rows.getToolTipText(new java.awt.event.MouseEvent(tab.rows, 0, 0, 0, 90, 8, 0, false)));
	}
}
