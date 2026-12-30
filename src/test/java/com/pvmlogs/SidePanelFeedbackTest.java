package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.JButton;
import org.junit.Test;

/**
 * T-353 (Eric, 2026-12-30: "Let's move the Looks wrong? section from the bottom to instead be below the weapon row like it
 * was before, but don't put it in a subsection box"): the line and its two buttons after the last card, in every state
 * (#295, T-238: Save log is there at any time), and nothing at the sidebar's bottom.
 */
public class SidePanelFeedbackTest
{
	private static List<JButton> buttons(Container c)
	{
		return SidePanelProbe.components(c).stream().filter(k -> k instanceof JButton).map(k -> (JButton) k)
			.collect(Collectors.toList());
	}

	@Test
	public void lastInEveryStateAndNothingAtTheSidebarsBottom()
	{
		for (Map.Entry<String, PanelSnapshot> e : SidePanelProbe.states().entrySet())
		{
			final PvmPerformancePanel p = SidePanelProbe.panel(e.getValue());
			final SidePanelFight tab = p.fightTab;
			assertSame(e.getKey(), tab.feedback, tab.getComponent(tab.getComponentCount() - 1));
			final List<JButton> b = buttons(tab.feedback);
			assertEquals(e.getKey(), Arrays.asList("Save log", "GitHub"),
				b.stream().map(JButton::getText).collect(Collectors.toList()));
			assertEquals(SidePanelFight.SAVE_TIP, Tips.plain(b.get(0).getToolTipText()));
			// A link's hover is its address.
			assertEquals("https://github.com/Kuderic/luck-vs-skill/issues/new/choose", Tips.plain(b.get(1).getToolTipText()));
			final List<String> drawn = SidePanelProbe.drawn(p);
			assertEquals(e.getKey(), 1, SidePanelProbe.components(p).stream().filter(k -> k instanceof SidePanelFold.Words
				&& ((SidePanelFold.Words) k).text.equals("Looks wrong? Save a log and tell us.")).count());
			assertFalse(e.getKey(), drawn.contains("Tools"));
			// Among the cards only the warning box has a button, its own.
			assertEquals(e.getKey(), e.getValue().fight.warning == null ? 2 : 3, buttons(tab).size());
			// The cards' scroll pane is all the sidebar has.
			assertEquals(e.getKey(), 1, p.getComponentCount());
		}
	}

	/** After an update that builds the cards again, once; and right under the last card, on the panel's own ground, with no border or shadow. */
	@Test
	public void itIsNoCard()
	{
		final PvmPerformancePanel p = SidePanelProbe.panel(SidePanelExamples.empty());
		p.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelTargetExamples.input(SidePanelTargetExamples.meleeAndBurn()))));
		final SidePanelFight tab = p.fightTab;
		final BufferedImage img = SidePanelProbe.draw(tab, 1);
		assertEquals(3, tab.getComponentCount());
		final int under = tab.damage.getY() + tab.damage.getHeight();
		assertEquals(under + SidePanelStyle.BLOCK_GAP, tab.feedback.getY());
		final int ground = SidePanelStyle.PANEL.getRGB();
		final SidePanelFold.Words line = SidePanelProbe.find(tab.feedback, SidePanelFold.Words.class);
		assertEquals(SidePanelStyle.MUTED, line.colour);
		// Down both sides of it, and between its line and its buttons, nothing is drawn.
		for (int y = tab.feedback.getY() + 1; y < tab.getHeight(); y++)
		{
			assertEquals(ground, img.getRGB(tab.feedback.getX() - 2, y));
			assertEquals(ground, img.getRGB(tab.feedback.getX() + tab.feedback.getWidth() + 1, y));
		}
		for (int x = 0; x < SidePanelProbe.SIDEBAR - SidePanelProbe.SCROLLBAR; x++)
		{
			assertEquals(ground, img.getRGB(x, tab.feedback.getY() + line.getHeight() + 2));
		}
	}

	/** T-351 (Eric): the hover on Save log and on the warning box's Save debug log says the file names nobody. */
	@Test
	public void saveLogsHoverSaysNoNamesAreSaved()
	{
		final PvmPerformancePanel p = SidePanelProbe.panel(SidePanelExamples.unsure());
		for (JButton b : Arrays.asList(buttons(p.fightTab.feedback).get(0), buttons(p.fightTab).get(0)))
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

	/** Save log saves, from under the cards and from the warning box. */
	@Test
	public void saveLogSaves()
	{
		final List<String> saved = new ArrayList<>();
		final SidePanelFight tab = new SidePanelFight(() -> saved.add("saved"), null);
		tab.apply(SidePanelModel.fight(SidePanelExamples.unsure()));
		buttons(tab.feedback).get(0).doClick();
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
		assertNull(tab.rows.getToolTipText());
	}
}
