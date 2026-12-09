package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * T-052: what the defence drains did, in the side panel. The Defence card after
 * a kill (the path and floor, the specials, what the drains added, the
 * specials' share of luck), the header's live line, the trip's sums; nothing for
 * an immune target or an old kill.
 */
public class SidePanelDefenceDrainTest
{
	// ---- the Defence card ----

	// ---- from a room's fights (T-049's record, T-050's figures) ----

	private static Fight fight(String name, long start, DrainRecord record, double value, double specLuck)
	{
		final Fight f = new Fight(name, NpcIds.GOBLIN, 1, 700, start, null, 0);
		for (int i = 0; i < 30; i++)
		{
			f.recordAttackMade(false, 0.92);
			f.recordExpected(40, 0.55, 12, 140);
			f.recordAttackResolved(true, true, 0.98, 1.0, 0.012, 0);
		}
		for (int i = 0; i < 90; i++)
		{
			f.recordTickSpent();
		}
		if (record != null)
		{
			f.recordDrain(record);
		}
		if (!Double.isNaN(value))
		{
			f.recordSpecOutcomes(-specLuck, 0, value, value - specLuck);
		}
		return f;
	}

	private static DrainRecord record(int start, int end, int thrown, int landed, int party, boolean immune)
	{
		final DrainRecord r = new DrainRecord();
		r.immune = immune;
		r.defenceBase = 250;
		r.defenceFloor = immune ? 250 : 0;
		r.magicBase = 80;
		r.magicFloor = 0;
		r.defenceStart = start;
		r.defenceEnd = end;
		r.magicStart = 80;
		r.magicEnd = 80;
		if (thrown > 0)
		{
			r.specs.put("DRAGON_WARHAMMER", new int[]{thrown, landed});
		}
		r.partyDrains = party;
		return r;
	}

	// ---- live ----

	private static DrainTracker.Tracked tracked(int defence, int magic, int floor, boolean immune)
	{
		final DrainRule.Target target = new DrainRule.Target(250, 80, 0, 200, 200, 1, floor, 0, immune, false, false, false);
		final DrainTracker.Tracked t = new DrainTracker.Tracked(5, 1, "General Graardor", target);
		t.state = new DrainRule.State(defence, magic, 0, 200, 200, 1);
		return t;
	}

	@Test
	public void theLiveLineOnceADrainHasLanded()
	{
		assertNull(SidePanelModel.liveDefence(null));
		assertNull("nothing drained yet", SidePanelModel.liveDefence(tracked(250, 80, 0, false)));
		assertNull("immune", SidePanelModel.liveDefence(tracked(200, 80, 0, true)));
		assertEquals("defence 175 / 250", SidePanelModel.liveDefenceText(SidePanelModel.liveDefence(
			tracked(175, 80, 0, false))).text);
		assertEquals("defence 150 (floor)", SidePanelModel.liveDefenceText(SidePanelModel.liveDefence(
			tracked(150, 80, 150, false))).text);
		assertEquals("defence 175 / 250 · magic 60 / 80", SidePanelModel.liveDefenceText(SidePanelModel.liveDefence(
			tracked(175, 60, 0, false))).text);
	}

	@Test
	public void theHeadersLiveLineAppearsOnceThenUpdatesInPlace()
	{
		// T-202: a room's header is its kill card, which has no live Defence line (as with Celebrations on since T-188);
		// the title header's line is a run of monsters'. The model still gives it, and the title header updates it in place.
		final SidePanelModel.Input before = runWith(SidePanelExamples.liveDrained());
		before.liveDefence = null;
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(before)));
		assertTrue(SidePanelModel.fight(before).header.defence.isEmpty());
		final SidePanelFightTab tab = panel.fightTab();
		final int builds = tab.builds();
		// The first drain lands: the line comes, one rebuild.
		panel.apply(new PanelSnapshot(SidePanelModel.fight(runWith(SidePanelExamples.liveDrained()))));
		assertEquals(builds + 1, tab.builds());
		assertTrue(texts(tab).contains("defence 175 / 250"));
		// A second hammer: the same line, set in place.
		final SidePanelModel.Input later = runWith(SidePanelExamples.liveDrained());
		later.liveDefence.defence = 123;
		panel.apply(new PanelSnapshot(SidePanelModel.fight(later)));
		assertEquals(builds + 1, tab.builds());
		assertTrue(texts(tab).contains("defence 123 / 250"));
		// The fight over: the line goes, the Defence section has it.
		final SidePanelModel.Input ended = SidePanelExamples.liveDrained();
		ended.ended = true;
		assertTrue(SidePanelModel.fight(ended).header.defence.isEmpty());
	}

	/** The same fight in a run of monsters (T-095): the title header. */
	private static SidePanelModel.Input runWith(SidePanelModel.Input in)
	{
		in.run = true;
		return in;
	}

	// ---- trip ----

	// ---- no lag ----

	private static List<String> texts(Container c)
	{
		final List<String> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (k instanceof SidePanelText)
			{
				out.add(((SidePanelText) k).getText());
			}
			if (k instanceof Container)
			{
				out.addAll(texts((Container) k));
			}
		}
		return out;
	}
}
