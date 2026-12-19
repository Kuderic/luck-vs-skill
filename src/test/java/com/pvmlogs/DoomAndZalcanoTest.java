package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-227 (Eric, 2026-12-04: "look through recent boss logs and fix any mis calculations"). Doom of Mokhaiotl, his log of
 * 2026-12-03 ({@code pvm-debug-20261203-214701.log}, build {@code e654d8a}, read in place): her shielded (14708) and
 * burrowed (14709) forms had no stats, so nothing was expected there and the demonbane was lost (MAX EXCEEDED 52 > 40),
 * and each larva or form change ended her fight: a kill was up to nine fights on her and fifteen on larvae. Zalcano: her
 * damage comes from mining and tephra (CALIBRATION A/E 5.70 over 7 kills, mean z +24.67).
 */
public class DoomAndZalcanoTest
{
	private static final int[] FORMS = {NpcID.DOM_BOSS, NpcID.DOM_BOSS_SHIELDED, NpcID.DOM_BOSS_BURROWED};
	private static final int[] ADDS = {NpcID.DOM_DEMONIC_ENERGY, NpcID.DOM_DEMONIC_ENERGY_RANGE,
		NpcID.DOM_DEMONIC_ENERGY_MAGE, NpcID.DOM_DEMONIC_ENERGY_MELEE, NpcID.DOM_SHOCKWAVE_PATH_NODE};

	@Test
	public void herThreeFormsAreOneBossAndHerLarvaeKeepHerFight()
	{
		for (int form : FORMS)
		{
			assertEquals("Doom of Mokhaiotl", EncounterGroup.of(form));
			assertFalse(EncounterGroup.isUnscored(form));
			assertFalse(EncounterGroup.isBossesAdd(form));
			for (int other : FORMS)
			{
				assertTrue(EncounterGroup.sameBoss(form, other));
			}
			// A larva or the volatile earth going down never ends a fight on her.
			for (int add : ADDS)
			{
				assertFalse(EncounterGroup.otherFallEndsFight(add, form));
			}
		}
		for (int add : ADDS)
		{
			assertEquals("Doom of Mokhaiotl", EncounterGroup.of(add));
			assertTrue(EncounterGroup.isBossesAdd(add));
			assertTrue(EncounterGroup.isUnscored(add));
			// Hit or killed in passing, her fight goes on (the 2-hp larvae, one demonbane shot each).
			assertTrue(EncounterGroup.addKeepsBossFight(add, NpcID.DOM_BOSS));
		}
		// Her death in any form closes the room: no loot event between delves.
		assertNotNull(EncounterGroup.deathClose(NpcID.DOM_BOSS));
		assertEquals(EncounterGroup.FallKind.ONE_BOSS, EncounterGroup.falls(NpcID.DOM_BOSS_BURROWED).kind);
	}

	@Test
	public void aKillThroughEveryFormIsOneFightScoredThroughout() throws Exception
	{
		// Shielded and burrowed take her stats: the data lists only 14707, in nine versions differing only in hitpoints.
		assertEquals(NpcID.DOM_BOSS, MonsterStatsProvider.aliasFor(NpcID.DOM_BOSS_SHIELDED));
		assertEquals(NpcID.DOM_BOSS, MonsterStatsProvider.aliasFor(NpcID.DOM_BOSS_BURROWED));
		assertEquals(-1, MonsterStatsProvider.aliasFor(NpcID.DOM_BOSS));
		final MonsterStatsProvider provider = SirePhaseStatsTest.provider();
		final MonsterStatsProvider.MonsterStats doom = provider.get(NpcID.DOM_BOSS);
		assertNotNull(doom);
		for (int form : FORMS)
		{
			final MonsterStatsProvider.MonsterStats s = provider.get(form);
			assertNotNull("stats for " + form, s);
			// The demon, so demonbane applies in every form: the Scorching bow's 52 in her shielded form was its max.
			assertTrue(s.hasAttribute("demon"));
			assertEquals(doom.getDefenceLevel(), s.getDefenceLevel());
			assertEquals(doom.getName(), s.getName());
		}
		// 14707 -> 14708 -> 14707 -> 14709: one fight (the same npc index throughout, her larvae swatted in passing), each
		// attack scored, and her death closes the room.
		final Fight fight = new Fight("Doom of Mokhaiotl", NpcID.DOM_BOSS, 45618, 600, 0L, null, 0);
		final Encounter room = new Encounter("Doom of Mokhaiotl", null, 0L);
		room.add(fight);
		for (int i = 0; i < 4; i++)
		{
			fight.recordAttackMade(false, 1.0);
			fight.recordExpected(52, 0.6, 18, 300);
		}
		fight.recordDamageDealt(600, 100L, true);
		fight.end(true, 200L);
		assertEquals(1, room.getFights().size());
		assertEquals(4, fight.getExpectedTargetSamples());
		assertTrue(room.isOver());
		assertNull(fight.getStatsWarning());
	}

	@Test
	public void herShieldTakesNothingFromAWeaponThatIsntDemonbane()
	{
		final BossRules rules = BossRules.load(new Gson(), null);
		final List<BossRules.ModifierRule> mods = rules.forNpc(NpcID.DOM_BOSS_SHIELDED).damageModifiers.modifiers;
		final BossRules.ModifierRule shield = mods.get(0);
		assertEquals("the shield resists", shield.name);
		assertEquals(0, shield.multiply[0]);
		// The Scorching bow and Emberlight: demonbane, so the shield doesn't resist them (T-282: they are certain there).
		assertTrue(ModifierTracker.forPlayer(mods, ItemID.SCORCHING_BOW, "BOW", "RANGED", null).stream()
			.noneMatch(m -> m == shield));
		assertTrue(ModifierTracker.forPlayer(mods, ItemID.EMBERLIGHT, "SLASH_SWORD", "SLASH", null).stream()
			.noneMatch(m -> m == shield));
		// A weapon that isn't: the shield resists it.
		assertTrue(ModifierTracker.forPlayer(mods, ItemID.TWISTED_BOW, "BOW", "RANGED", null).contains(shield));
		assertTrue(ModifierTracker.forPlayer(mods, ItemID.ABYSSAL_WHIP, "WHIP", "SLASH", null).contains(shield));
		// A spell isn't judged.
		assertTrue(ModifierTracker.forPlayer(mods, ItemID.TWISTED_BOW, "POWERED_STAFF", "MAGIC", null).stream()
			.noneMatch(m -> m == shield));
		assertEquals(Boolean.TRUE, ModifierTracker.demonbaneWeapon(ItemID.SCORCHING_BOW, "RANGED"));
		assertEquals(Boolean.FALSE, ModifierTracker.demonbaneWeapon(ItemID.TWISTED_BOW, "RANGED"));
		assertNull(ModifierTracker.demonbaneWeapon(ItemID.TWISTED_BOW, "MAGIC"));
	}

	private static long clock = 1_000_000L;

	private static Fight zalcano(int damage)
	{
		final Fight f = new Fight("Zalcano", NpcID.ZALCANO, 1, 1000, clock += 300_000L, null, 0);
		for (int i = 0; i < 15; i++)
		{
			f.recordAttackMade(false, 1.0);
			f.recordExpected(30, 0.5, 9, 60);
		}
		f.recordDamageDealt(damage, clock + 1, true);
		f.end(true, clock + 255_600L);
		f.context().build = "e654d8a";
		return f;
	}

	@Test
	public void zalcanosKillsAreKeptAndNotScored() throws Exception
	{
		final String why = EncounterGroup.notScored(NpcID.ZALCANO);
		assertTrue(why, why.startsWith("Not scored: Zalcano's damage comes from mining and imbued tephra"));
		assertEquals(why, EncounterGroup.notScored(NpcID.ZALCANO_WEAK));
		assertNull(EncounterGroup.notScored(NpcID.DOM_BOSS));
		// No stats: nothing expected against her.
		assertNull(SirePhaseStatsTest.provider().get(NpcID.ZALCANO));
		// Kept, with its time and kill: but every fight on her says why, those saved before T-227 included.
		final Fight kill = zalcano(689);
		assertTrue(kill.isTargetDied());
		assertEquals(255_600L, kill.getEndMillis() - kill.getStartMillis());
		assertEquals(why, kill.getStatsWarning());
		final Encounter room = new Encounter("Zalcano", null, kill.getStartMillis());
		room.add(kill);
		assertEquals(why, room.getStatsWarning());
		// No record (no luck, no grade): the "kills like this" leave it out.
		assertFalse(LedgerHistory.counts(room, Collections.emptySet()));
		// No CALIBRATION group, seven kills at A/E 5.7 or not.
		final List<Fight> history = new ArrayList<>();
		for (int i = 0; i < 7; i++)
		{
			history.add(0, zalcano(600 + i * 30));
		}
		final String report = Calibration.report(history, null);
		assertFalse(report, report.contains("Zalcano"));
	}
}
