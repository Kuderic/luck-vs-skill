package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * T-095: a run of monsters (T-089) in the side panel: kills, time, kills/hr and DPS against expected, live and in
 * History, with no Luck or Execution; a kill only with kills; and none of the runs in the trip's Luck and Execution.
 */
public class SidePanelMonsterRunTest
{
	private static final String DEMON = SidePanelRunExamples.DEMON;

	// ---- the Fight tab, live ----

	@Test
	public void aLiveRunShowsKillsTimeKillsPerHourAndDps()
	{
		final SidePanelModel.Input in = SidePanelRunExamples.live();
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		assertEquals("Abyssal demon ×12", t.header.name.text);
		assertEquals(PanelSnapshot.State.LIVE, t.state);
		assertEquals(labels(t.tiles), "Kills, Kills/hr, DPS, Damage");
		assertEquals("12", tile(t.tiles, "Kills").value.text);
		// Kills over the run's own clock, the overlay's (T-094): 3:40, its start to now, the respawn wait and all, where
		// the combat clock is 3:11.
		assertEquals(220.0, in.runSeconds, 1e-9);
		assertEquals("3:40", t.header.clock.text);
		assertEquals(String.valueOf(Math.round(12 * 3600 / 220.0)), tile(t.tiles, "Kills/hr").value.text);
		assertEquals("over 3:40", tile(t.tiles, "Kills/hr").sub.text);
		assertEquals(LedgerRows.State.run(DEMON, 12, 220, false, false).runSeconds, in.runSeconds, 1e-9);
		final LedgerRows.Numbers n = new LedgerRows.Numbers(in.scope);
		assertEquals(LedgerRows.oneDecimal(n.dps), tile(t.tiles, "DPS").value.text);
		assertEquals("expected " + LedgerRows.oneDecimal(n.expected / n.scoredClock), tile(t.tiles, "DPS").sub.text);
		for (PanelSnapshot.Tile tile : t.tiles)
		{
			// Neutral: no luck colours on a run.
			assertEquals(tile.label.text, SidePanelStyle.TRACK, tile.edge);
		}
	}

	@Test
	public void aRunHasNoLuckNorExecutionNorAnythingMadeOfThem()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelRunExamples.saved());
		for (PanelSnapshot.Tile tile : t.tiles)
		{
			assertFalse(tile.label.text, tile.label.text.contains("Luck") || tile.label.text.contains("Skill"));
		}
	}

	@Test
	public void aRunKeepsItsDamageCardChartAndDamageTaken()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelRunExamples.saved());
		assertNotNull(t.damage);
		assertEquals("Abyssal tentacle", t.damage.rows.get(0).name);
	}

	@Test
	public void killsPerHourWaitsForAMinute()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelRunExamples.liveUnderAMinute());
		assertEquals("Abyssal demon ×1", t.header.name.text);
		assertEquals(LedgerRows.UNKNOWN, tile(t.tiles, "Kills/hr").value.text);
		assertEquals("after a minute", tile(t.tiles, "Kills/hr").sub.text);
	}

	@Test
	public void aRunWithNoKillYetIsItsNameAlone()
	{
		final SidePanelModel.Input in = SidePanelRunExamples.live(SidePanelRunExamples.demonRun(0));
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		assertEquals(DEMON, t.header.name.text);
		assertEquals("none yet", tile(t.tiles, "Kills").sub.text);
	}

	@Test
	public void aKillChangesTextsOnlyNotTheTabsStructure()
	{
		final SidePanelTimelineExamples.Built b = SidePanelRunExamples.demonRun(11);
		final PanelSnapshot.FightTab before = SidePanelModel.fight(SidePanelRunExamples.live(b));
		b.fight.recordKill();
		final PanelSnapshot.FightTab after = SidePanelModel.fight(SidePanelRunExamples.live(b));
		assertEquals(before.structure(), after.structure());
		assertEquals("Abyssal demon ×11", before.header.name.text);
		assertEquals("Abyssal demon ×12", after.header.name.text);
	}

	// ---- the Fight tab, from History ----

	@Test
	public void aSavedRunReadsEndedNeverDeadAndHasNoAverage()
	{
		final SidePanelModel.Input in = SidePanelRunExamples.saved();
		assertTrue(in.run);
		assertTrue(in.killed);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		assertEquals("Abyssal demon ×12", t.header.name.text);
		// No " (ended)": "saved run" says so, and the name with its kills fills the line beside the clock.
		assertEquals("", t.header.suffix.text);
		assertEquals("today 3:03 pm · saved run", t.header.sub.text);
		assertEquals(labels(t.tiles), "Kills, Kills/hr, DPS, Damage");
	}

	@Test
	public void aRunThatHasEndedSaysSoOnItsSubLine()
	{
		final SidePanelModel.Input in = SidePanelRunExamples.live();
		in.ended = true;
		in.killed = true;
		in.endMillis = SidePanelExamples.at(15, 20);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		assertEquals("", t.header.suffix.text);
		assertTrue(t.header.sub.text, t.header.sub.text.endsWith("ended 3:20 pm"));
	}

	// ---- History ----

	@Test
	public void aRunIsAKillOnlyWithKills()
	{
		final List<Fight> none = reversed(SidePanelRunExamples.runFights(SidePanelExamples.at(15, 0), 3, 0, 5));
		final Encounter empty = SidePanelHistory.allRooms(none).get(0);
		assertTrue(empty.isMonsterRoom());
		assertFalse(SidePanelHistory.isKill(empty));
		final List<Fight> some = reversed(SidePanelRunExamples.runFights(SidePanelExamples.at(15, 0), 3, 1, 5));
		assertTrue(SidePanelHistory.isKill(SidePanelHistory.allRooms(some).get(0)));
		// Not until it has closed, as the overlay has it (T-094): a run still going, its fights saved as it switched.
		final List<Fight> going = reversed(SidePanelRunExamples.runFights(SidePanelExamples.at(15, 0), 3, 1, 5)
			.subList(0, 2));
		final Encounter open = SidePanelHistory.allRooms(going).get(0);
		assertEquals(1, open.getKills());
		assertFalse(SidePanelHistory.isKill(open));
		// The panel's test is the overlay's.
		for (Encounter r : new Encounter[]{empty, SidePanelHistory.allRooms(some).get(0), open})
		{
			assertEquals(LedgerHistory.isKill(r), SidePanelHistory.isKill(r));
		}
	}

	// ---- the Trip tab ----

	// ---- bosses ----

	@Test
	public void aBossIsUnchanged()
	{
		final SidePanelModel.Input in = SidePanelExamples.dead();
		assertFalse(in.run);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		assertEquals("Vardorvis", t.header.name.text);
		assertEquals(" (dead)", t.header.suffix.text);
		// T-202: its kill card, no tiles (only a run has those).
		assertNull(t.tiles);
		assertNotNull(t.card);
	}

	private static List<Fight> reversed(List<Fight> oldestFirst)
	{
		final List<Fight> out = new ArrayList<>(oldestFirst);
		java.util.Collections.reverse(out);
		return out;
	}

	private static PanelSnapshot.Tile tile(List<PanelSnapshot.Tile> tiles, String label)
	{
		for (PanelSnapshot.Tile t : tiles)
		{
			if (t.label.text.equals(label))
			{
				return t;
			}
		}
		throw new AssertionError("no tile " + label);
	}

	private static String labels(List<PanelSnapshot.Tile> tiles)
	{
		final List<String> out = new ArrayList<>();
		for (PanelSnapshot.Tile t : tiles)
		{
			out.add(t.label.text);
		}
		return String.join(", ", out);
	}
}
