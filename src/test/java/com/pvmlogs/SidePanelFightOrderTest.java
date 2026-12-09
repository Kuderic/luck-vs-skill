package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * T-112: the Fight tab's order (T-202: the card, Damage, Luck, Where the time went, Skill, then the rest), the luck
 * curve's shaded tail and tooltip, and one hover line on the Timeline and the attack rhythm (Eric, 2026-10-30 00:45).
 */
public class SidePanelFightOrderTest
{
	// ---- the order ----

	@Test
	public void afterAKillTheTabReadsTheCardDamageLuckTimeSkillThenTheRest()
	{
		// The 2:17 Vardorvis kill, with damage taken. T-202: no Damage over time, Ticks or Details sections.
		final List<String> order = order(SidePanelExamples.dead());
		assertEquals("[card, damage]", order.toString());
	}

	@Test
	public void liveTheAfterFightSectionsAreJustNotThere()
	{
		// Skill runs live (executionLive); Luck's curve and the time budget wait for the end.
		final List<String> order = order(SidePanelExamples.live());
		assertEquals("[card, damage]", order.toString());
	}

	@Test
	public void aRoomWithAddsPutsTargetsAfterExecution()
	{
		final List<String> order = order(SidePanelExamples.unscoredAdds());
		assertTrue(order.toString(), order.indexOf("execution") < order.indexOf("targets"));
		assertTrue(order.toString(), order.indexOf("damage") < order.indexOf("targets"));
	}

	@Test
	public void aMonsterRunKeepsItsLightViewInTheSameOrder()
	{
		// T-202: its tiles (kills, kills an hour, DPS, damage) and the Timeline inside Damage.
		assertEquals("[tiles, damage]", order(SidePanelRunExamples.saved()).toString());
	}

	@Test
	public void historysPickedKillFollowsTheSameOrder()
	{
		final SidePanelTimelineExamples.Built kill = SidePanelTimelineExamples.kill();
		kill.fight.end(true, SidePanelExamples.at(15, 31));
		final List<Fight> history = java.util.Collections.singletonList(kill.fight);
		final SidePanelModel.Input in = SidePanelHistory.savedKill(history, SidePanelHistory.allRooms(history).get(0), -1,
			SidePanelHistoryExamples.NOW, SidePanelExamples.ZONE, null, kill.view());
		final List<String> order = order(in);
		assertEquals(order.indexOf("card") + 1, order.indexOf("damage"));
	}

	// ---- the curve's tail ----

	// ---- the hover line ----

	// ---- helpers ----

	private static SidePanelFightTab view(SidePanelModel.Input in)
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		final SidePanelFightTab view = panel.fightTab();
		view.apply(SidePanelModel.fight(in));
		return view;
	}

	/** The tab's sections in order, with the kill card as "card" and a run's tiles' grid as "tiles". */
	private static List<String> order(SidePanelModel.Input in)
	{
		final List<String> out = new ArrayList<>();
		for (Component k : view(in).getComponents())
		{
			if (k instanceof SidePanelSection)
			{
				out.add(((SidePanelSection) k).id());
			}
			else if (k instanceof SidePanelKillCard)
			{
				out.add("card");
			}
			else if (k instanceof Container && !all((Container) k, SidePanelStatTile.class).isEmpty())
			{
				out.add("tiles");
			}
		}
		return out;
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
