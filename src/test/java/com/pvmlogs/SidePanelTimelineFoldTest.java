package com.pvmlogs;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.JComponent;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * T-230 (Eric, 2026-12-06: "Timeline should be minimizable under damage in the sidebar, some users wont like the moving
 * timeline in live fights"): the Timeline subhead inside Damage (and Party) folds its chart on its own, from its row,
 * remembered under {@code timeline} ({@code partyTimeline}), open by default, and not drawn or painted while folded.
 */
public class SidePanelTimelineFoldTest
{
	@Test
	public void openByDefaultWithTheChartUnderIt()
	{
		final SidePanelFightTab tab = tab(new SidePanelSection.MemoryFolds());
		tab.apply(SidePanelModel.fight(SidePanelExamples.dead()));
		final SidePanelTimelineFold fold = tab.timelineFold();
		assertNotNull(fold);
		assertFalse(fold.folded());
		assertTrue(chart(tab).isVisible());
		assertEquals(SidePanelStyle.tip(SidePanelTimelineFold.HIDE_TIP), fold.getToolTipText());
	}

	@Test
	public void aClickFoldsTheChartAloneRemembersItAndLaysOutOnce()
	{
		final SidePanelSection.MemoryFolds folds = new SidePanelSection.MemoryFolds();
		final SidePanelFightTab tab = tab(folds);
		tab.apply(SidePanelModel.fight(SidePanelExamples.dead()));
		final SidePanelTimelineFold fold = tab.timelineFold();
		final int layouts = SidePanelParts.relayouts;
		click(fold);
		assertTrue(fold.folded());
		assertEquals(1, SidePanelParts.relayouts - layouts);
		assertTrue(folds.isFolded(SidePanelTimelineFold.DAMAGE));
		// The old sections' keys keep their meaning: nothing written there.
		assertFalse(folds.isFolded("chart"));
		assertFalse(folds.isFolded("chart" + PvmPerformancePanel.OPENED));
		// The subhead stays on Damage's card; the chart, its ends and its legend go.
		assertTrue(fold.isVisible());
		assertFalse(chart(tab).isVisible());
		final Container card = fold.getParent();
		for (Component c : card.getComponents())
		{
			assertEquals(c.getClass().getSimpleName(), c == fold, c.isVisible());
		}
		assertFalse(SidePanelPictures.sectionOf(tab, "damage").isFolded());
		assertEquals(SidePanelStyle.tip(SidePanelTimelineFold.SHOW_TIP), fold.getToolTipText());
		// Again: open.
		click(fold);
		assertFalse(fold.folded());
		assertFalse(folds.isFolded(SidePanelTimelineFold.DAMAGE));
		assertTrue(chart(tab).isVisible());
	}

	@Test
	public void foldedTheChartIsNeitherDrawnNorPaintedLiveAndOpeningCatchesUp()
	{
		final SidePanelHydraLagTest.Hydra h = new SidePanelHydraLagTest.Hydra();
		final SidePanelWeaponRows rows = new SidePanelWeaponRows();
		final PvmPerformancePanel.ChartBook book = new PvmPerformancePanel.ChartBook();
		final SidePanelFightTab tab = tab(new SidePanelSection.MemoryFolds());
		h.run(30);
		tab.apply(SidePanelModel.fight(h.input(rows, book.from(h.room, h.view().states.length), false)));
		SidePanelHydraLagTest.settle(tab);
		final SidePanelDamageChart chart = chart(tab);
		click(tab.timelineFold());
		final int updates = chart.updates();
		final int paints = chart.paints();
		for (int i = 0; i < 10; i++)
		{
			h.run(5);
			tab.apply(SidePanelModel.fight(h.input(rows, book.from(h.room, h.view().states.length), false)));
			SidePanelHydraLagTest.settle(tab);
			paint(tab);
		}
		assertEquals("no draws folded", updates, chart.updates());
		assertEquals("no paints folded", paints, chart.paints());
		// The strip, which shares the chart's data, kept up; the chart catches up as it opens.
		click(tab.timelineFold());
		assertEquals(updates + 1, chart.updates());
		SidePanelHydraLagTest.settle(tab);
		paint(tab);
		assertTrue(chart.paints() > paints);
		assertEquals(h.view().states.length, chart.points());
	}

	@Test
	public void theFoldIsKeptAcrossRebuildsRestartsAndTheKill()
	{
		final SidePanelSection.MemoryFolds folds = new SidePanelSection.MemoryFolds();
		final SidePanelFightTab live = tab(folds);
		final SidePanelHydraLagTest.Hydra h = new SidePanelHydraLagTest.Hydra();
		h.run(30);
		final SidePanelModel.Input fighting = h.input(new SidePanelWeaponRows(), 0, false);
		live.apply(SidePanelModel.fight(fighting));
		click(live.timelineFold());
		// After the kill (a whole rebuild) and on a tab built afresh from the same store (a restart): still folded.
		live.apply(SidePanelModel.fight(SidePanelExamples.dead()));
		assertTrue(live.timelineFold().folded());
		assertFalse(chart(live).isVisible());
		final SidePanelFightTab restarted = tab(folds);
		restarted.apply(SidePanelModel.fight(SidePanelExamples.dead()));
		assertTrue(restarted.timelineFold().folded());
		restarted.apply(SidePanelModel.fight(h.input(new SidePanelWeaponRows(), 0, false)));
		assertTrue(restarted.timelineFold().folded());
		// Saved as the sections' folds are: panelFold.timeline.
		assertEquals("panelFold.timeline", PvmPerformancePanel.FOLD_KEY + SidePanelTimelineFold.DAMAGE);
	}

	@Test
	public void throughThePanelItsFoldIsTimelineAndTheMergedKeysAreUnchanged()
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.dead())));
		final SidePanelTimelineFold fold = panel.fightTab().timelineFold();
		assertFalse(fold.folded());
		click(fold);
		// The panel's next build keeps it folded (the panel's own store), and Damage stays open.
		panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.ruledKill(true))));
		assertTrue(panel.fightTab().timelineFold().folded());
		assertFalse(SidePanelPictures.sectionOf(panel.fightTab(), "damage").isFolded());
		assertEquals(Collections.singletonList("chart"), PvmPerformancePanel.MERGED.get("damage"));
		assertEquals(Collections.singletonList(SidePanelPartySection.PARTY_CHART),
			PvmPerformancePanel.MERGED.get(SidePanelPartySection.PARTY));
		assertFalse(PvmPerformancePanel.MERGED.values().stream().anyMatch(l -> l.contains(SidePanelTimelineFold.DAMAGE)
			|| l.contains(SidePanelTimelineFold.PARTY)));
	}

	@Test
	public void foldingDamageStillFoldsAllOfIt()
	{
		final SidePanelSection.MemoryFolds folds = new SidePanelSection.MemoryFolds();
		final SidePanelFightTab tab = tab(folds);
		tab.apply(SidePanelModel.fight(SidePanelExamples.dead()));
		final SidePanelSection damage = SidePanelPictures.sectionOf(tab, "damage");
		damage.toggle();
		assertFalse(damage.isFolded() == false);
		assertFalse(tab.timelineFold().isShowing() && tab.timelineFold().getParent().isVisible());
		assertFalse(folds.isFolded(SidePanelTimelineFold.DAMAGE));
	}

	@Test
	public void partysTimelineFoldsOnItsOwnUnderItsOwnKey()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toaYouAndBrindle();
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
		final SidePanelPartySection party = p.partySection();
		final SidePanelTimelineFold fold = party.timeline();
		assertNotNull(fold);
		assertFalse(fold.folded());
		final SidePanelPartyChart chart = party.chart();
		assertTrue(chart.isVisible());
		click(fold);
		assertTrue(fold.folded());
		assertFalse(chart.isVisible());
		// Folded, the switch and a new board set nothing on the chart.
		final int changes = chart.changes();
		party.pick(SidePanelParty.Metric.LUCK);
		p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
		assertEquals(changes, chart.changes());
		// Opened, it charts what's picked.
		click(fold);
		assertTrue(chart.isVisible());
		assertTrue(chart.changes() > changes);
		// Damage's own Timeline is apart.
		assertFalse(p.fightTab().timelineFold().folded());
	}

	private static SidePanelFightTab tab(SidePanelSection.Folds folds)
	{
		final SidePanelFightTab tab = new SidePanelFightTab(SidePanelFightTab.NO_ACTIONS, folds);
		tab.setSize(242, 2000);
		return tab;
	}

	private static void click(SidePanelTimelineFold fold)
	{
		fold.dispatchEvent(new java.awt.event.MouseEvent(fold, java.awt.event.MouseEvent.MOUSE_CLICKED, 0L, 0, 3, 3, 1,
			false));
	}

	static SidePanelDamageChart chart(Container tab)
	{
		final List<SidePanelDamageChart> out = all(tab, SidePanelDamageChart.class);
		assertEquals(1, out.size());
		return out.get(0);
	}

	private static void paint(JComponent tab)
	{
		final BufferedImage img = new BufferedImage(tab.getWidth(), Math.max(1, tab.getHeight()),
			BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		tab.paint(g);
		g.dispose();
	}

	static <T> List<T> all(Container c, Class<T> type)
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
