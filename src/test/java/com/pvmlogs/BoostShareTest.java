package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import com.google.gson.Gson;
import org.junit.Test;

/**
 * T-010: the fight's and the room's boost share, as Fight and Encounter still keep it. T-244: the engine's share
 * (CombatCalc.boostShare) and the raid's are gone with Skill.
 */
public class BoostShareTest
{
	private static Fight fight()
	{
		return new Fight("Vardorvis", NpcIds.GOBLIN, 1, 700, 0L, null, 0);
	}

	@Test
	public void theFightsShareIsTheMeanOverAttacks()
	{
		final Fight f = fight();
		f.recordAttackMade(true, 1.0);
		f.recordAttackMade(false, 18 / 19.0);
		f.recordAttackMade(false, 0.5);
		assertEquals((1.0 + 18 / 19.0 + 0.5) / 3, f.boostShare(), 1e-9);
		// The old count is still kept beside it.
		assertEquals(1, f.getAttacksPotted());
	}

	@Test
	public void anAttackWhoseShareWasNotReadDoesNotCount()
	{
		final Fight f = fight();
		f.recordAttackMade(false, 0.5);
		f.recordAttackMade(false, -1);
		assertEquals(0.5, f.boostShare(), 1e-9);
		assertEquals(2, f.getAttacksMade());
	}

	@Test
	public void aFightSavedBeforeT010LoadsWithItsCountAndNoShare()
	{
		// history.json from before: Gson fills what it finds and leaves the new fields at zero.
		final String saved = "{\"targetName\":\"Vardorvis\",\"targetId\":12223,\"attacksMade\":30,\"attacksPrayed\":30,"
			+ "\"attacksPotted\":5,\"attacksSwitched\":3,\"sumActualSetup\":441.0,\"sumIdealSetup\":450.0}";
		final Fight old = new Gson().fromJson(saved, Fight.class);
		assertEquals(5, old.getAttacksPotted());
		assertEquals(-1, old.boostShare(), 1e-9);
	}

	@Test
	public void theNewFieldsSurviveASaveAndLoad()
	{
		final Fight f = fight();
		f.recordAttackMade(false, 0.9);
		final Gson gson = new Gson();
		final Fight back = gson.fromJson(gson.toJson(f), Fight.class);
		assertEquals(0.9, back.boostShare(), 1e-9);
	}

	@Test
	public void roomsAddUpTheSameWay()
	{
		final Fight a = fight();
		a.recordAttackMade(false, 1.0);
		final Fight b = fight();
		b.recordAttackMade(false, 0.5);
		final Encounter room = new Encounter("Vardorvis", null, 0L);
		room.add(a);
		room.add(b);
		assertEquals(0.75, room.boostShare(), 1e-9);
	}
}
