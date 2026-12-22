package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/**
 * T-099: the Damage card's Boss · Adds · All switch. Eric, 2026-10-29: "araxxor weapon dps includes the damage done to
 * araxytes, but these are always max hits and so it sort of skews this data".
 */
public class SidePanelDamageTargetTest
{
	private static final int BOSS = 0;
	private static final int ADDS = 1;
	private static final int ALL = 2;

	@After
	public void reset()
	{
		SidePanelFight.useTarget(SidePanelModel.DEFAULT_TARGET);
	}

	// ---- the views ----

	@Test
	public void araxxorHasTheSwitchBossAddsAll()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.araxxor());
		assertNotNull(t.byTarget);
		final List<String> labels = new ArrayList<>();
		for (PanelSnapshot.TargetView v : t.byTarget)
		{
			labels.add(v.label);
		}
		assertEquals("[Boss, Adds, All]", labels.toString());
		// T-295: opens on all, so the rows add up to the card (boss and adds).
		assertEquals(2, SidePanelModel.DEFAULT_TARGET);
	}

	/**
	 * T-295 (Eric, 2026-12-18 and 12-21, at Yama: the card's exp over a weapon row's lower exp read as a bug): Damage opens
	 * on all, so its rows add up to the card's damage (boss and adds). A row's rate is still over its own attacks: a weaker
	 * weapon's can sit under the card's (here the halberd's 9.7 under 10.1), so only the sum is pinned.
	 */
	@Test
	public void theDefaultViewsRowsAddUpToTheCard()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.araxxor());
		final PanelSnapshot.TargetView shown = t.byTarget.get(SidePanelModel.DEFAULT_TARGET);
		assertEquals("All", shown.label);
		int sum = 0;
		for (PanelSnapshot.Source s : shown.damage.rows)
		{
			sum += Integer.parseInt(s.damage.replace(",", ""));
		}
		assertTrue(shown.note, shown.note.startsWith(String.format("%,d on the boss and adds", sum)));
	}

	@Test
	public void theBossViewHoldsOnlyTheAttacksOnAraxxor()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.araxxor());
		final PanelSnapshot.Source halberd = row(t.byTarget.get(BOSS), "Noxious halberd");
		final PanelSnapshot.Source bossBow = row(t.byTarget.get(BOSS), "Zaryte crossbow");
		// The crossbow's four bolts at Araxxor himself, none of the eight at the araxytes.
		assertTrue(bossBow.tooltip, bossBow.tooltip.contains("<br>Hit 3 of 4 "));
		assertTrue(halberd.tooltip, halberd.tooltip.contains(" of 48 ("));
		final PanelSnapshot.Source addsBow = row(t.byTarget.get(ADDS), "Zaryte crossbow");
		assertTrue(addsBow.tooltip, addsBow.tooltip.contains(" of 8 ("));
		assertNull(find(t.byTarget.get(ADDS), "Noxious halberd"));
		final PanelSnapshot.Source allBow = row(t.byTarget.get(ALL), "Zaryte crossbow");
		assertTrue(allBow.tooltip, allBow.tooltip.contains(" of 12 ("));
	}

	@Test
	public void theDpsFollowsTheSwitch()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.araxxor());
		final double boss = Double.parseDouble(SidePanelWeaponDpsTest.dps(row(t.byTarget.get(BOSS), "Zaryte crossbow"), 1));
		final double adds = Double.parseDouble(SidePanelWeaponDpsTest.dps(row(t.byTarget.get(ADDS), "Zaryte crossbow"), 1));
		final double all = Double.parseDouble(SidePanelWeaponDpsTest.dps(row(t.byTarget.get(ALL), "Zaryte crossbow"), 1));
		// Max hits on the araxytes: their DPS is the crossbow's best, the boss's its real one, and All between.
		assertTrue(adds + " > " + all, adds > all);
		assertTrue(all + " > " + boss, all > boss);
		// 48 every 5 ticks, over the time spent shooting them (each bolt's tick and the cooldown after it).
		assertEquals(16.0, adds, 0.05);
		// The tooltips follow too.
		assertTrue(row(t.byTarget.get(BOSS), "Zaryte crossbow").tooltip.contains("4"));
	}

	@Test
	public void theRoomsLuckAndExecutionStayTheWholeKills()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.araxxor());
		for (int i = 0; i < 3; i++)
		{
			// The card is the room's whichever view: one card, the switch only changes Damage's rows.
			assertTrue(t.byTarget.get(i).note, t.byTarget.get(i).note.endsWith(SidePanelModel.WHOLE_KILL));
			assertEquals(t.byTarget.get(i).damage, t.damage(i));
		}
		// T-105: the switch's tooltip, the side's damage and time, then the note.
		assertEquals("1,504 on the boss over 2:40. " + SidePanelModel.WHOLE_KILL, t.byTarget.get(BOSS).note);
		assertTrue(t.byTarget.get(ADDS).note, t.byTarget.get(ADDS).note.startsWith("384 on the adds over "));
		assertTrue(t.byTarget.get(ALL).note, t.byTarget.get(ALL).note.startsWith("1,888 on the boss and adds over 3:06."));
		// T-199: against expected, as every Damage header (the folded line under the switch).
		assertTrue(hintText(t.byTarget.get(BOSS)), hintText(t.byTarget.get(BOSS)).matches("[\\d,]+ · exp [\\d,]+"));
	}

	@Test
	public void theSiresAddsAreTheirTimeOnly()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.sire());
		assertNotNull(t.byTarget);
		final PanelSnapshot.TargetView adds = t.byTarget.get(ADDS);
		assertNull(adds.damage);
		assertTrue(adds.note, adds.note.contains(" on the adds, not scored."));
		assertNotNull(row(t.byTarget.get(BOSS), "Emberlight"));
	}

	@Test
	public void zulrahsSnakelingsAreTheirTimeOnly()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.zulrah());
		assertNotNull(t.byTarget);
		assertNull(t.byTarget.get(ADDS).damage);
		assertTrue(t.byTarget.get(ADDS).note, t.byTarget.get(ADDS).note.startsWith("0:03 on the adds, not scored."));
		final PanelSnapshot.Source bow = row(t.byTarget.get(BOSS), "Twisted bow");
		assertTrue(bow.tooltip, bow.tooltip.contains("<br>Hit 18 of 24 "));
	}

	@Test
	public void noSwitchForAnUngroupedBossARunOrAnOldKill()
	{
		assertNull(SidePanelModel.fight(SidePanelTargetExamples.ungrouped()).byTarget);
	}

	@Test
	public void noSwitchWhenTheAddsTookNoDamage()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.room("Araxxor",
			new SidePanelTargetExamples.Leg("Araxxor", net.runelite.api.gameval.NpcID.ARAXXOR, 1,
				SidePanelTargetExamples.weapon("Noxious halberd", net.runelite.api.gameval.ItemID.NOXIOUS_HALBERD,
					FightTimeline.Style.MELEE, 5, new int[]{40, 0, 30}, 27.5, 61, 0.62, 0)),
			new SidePanelTargetExamples.Leg("Acidic Araxyte", net.runelite.api.gameval.NpcID.ARAXXOR_MINION_VENOM, 2,
				SidePanelTargetExamples.weapon("Noxious halberd", net.runelite.api.gameval.ItemID.NOXIOUS_HALBERD,
					FightTimeline.Style.MELEE, 5, new int[]{0}, 27.5, 61, 0.62, 0)));
		assertNull(SidePanelModel.parts(r.room));
		assertNull(tab(r).byTarget);
	}

	// ---- no lag: the switch is a structure change, on a click only ----

	@Test
	public void theTabShowsAllFirstAndAClickRebuildsItOnce()
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		final SidePanelFight view = panel.fightTab();
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.araxxor());
		view.apply(t);
		// T-295: all first, so the rows add up to the card.
		assertEquals(ALL, SidePanelFight.target());
		final int built = view.builds();
		// The same snapshot again: no rebuild.
		view.apply(t);
		assertEquals(built, view.builds());
		view.pick(ADDS);
		assertEquals(built + 1, view.builds());
		assertEquals(ADDS, SidePanelFight.target());
		// The choice lasts: the next snapshot shows the adds too, without another build.
		view.apply(tab(SidePanelTargetExamples.araxxor()));
		assertEquals(built + 1, view.builds());
	}

	// ---- from History ----

	private static PanelSnapshot.FightTab tab(SidePanelTargetExamples.Room r)
	{
		return SidePanelModel.fight(SidePanelTargetExamples.input(r));
	}

	private static PanelSnapshot.Source row(PanelSnapshot.TargetView v, String name)
	{
		final PanelSnapshot.Source s = find(v, name);
		if (s == null)
		{
			throw new AssertionError("no row " + name + " in " + v.label);
		}
		return s;
	}

	private static PanelSnapshot.Source find(PanelSnapshot.TargetView v, String name)
	{
		if (v.damage == null)
		{
			return null;
		}
		for (PanelSnapshot.Source s : v.damage.rows)
		{
			if (s.name.equals(name))
			{
				return s;
			}
		}
		return null;
	}

	private static String hintText(PanelSnapshot.TargetView v)
	{
		return v.damage.hint.text;
	}

	@Test
	public void theAddsSideIsEveryAddTogether()
	{
		final Encounter[] parts = SidePanelModel.parts(SidePanelTargetExamples.araxxor().room);
		assertNotNull(parts);
		assertEquals(3, parts[0].getFights().size());
		assertEquals(3, parts[1].getFights().size());
		assertFalse(parts[1].getFights().stream().anyMatch(f -> "Araxxor".equals(f.getTargetName())));
	}
}
