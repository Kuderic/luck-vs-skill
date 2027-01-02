package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-084: a Zulrah kill is one room and one fight across its three forms, the
 * snakelings unscored adds that never end it, its hitpoints carried, its loot
 * closing the room; a recoil on a one-hitpoint snakeling is a recoil; and its
 * dives are a proposed uptime allowance. Synthetic, in the shape of Eric's kill
 * of 2026-10-29 ([5059]-[5269] of the 06:12 log, nothing copied).
 */
public class ZulrahKillTest
{
	private static final BossRules RULES = BossRules.load(new Gson(), null);
	private static final int SERPENTINE = NpcID.SNAKEBOSS_BOSS_RANGED;
	private static final int MAGMA = NpcID.SNAKEBOSS_BOSS_MELEE;
	private static final int TANZANITE = NpcID.SNAKEBOSS_BOSS_MAGIC;
	private static final int SNAKELING_MELEE = NpcID.SNAKEBOSS_MINION_MELEE;
	private static final int SNAKELING_MAGIC = NpcID.SNAKEBOSS_MINION_MAGIC;
	private static final int SNAKELING_DYING = NpcID.SNAKEBOSS_MINION_DYING;

	@Test
	public void theIdsAreTheGamevalsAndTheLogs()
	{
		// 2042-2044 and 2045/2046 are the ids the log shows; 2047 is the gamevals' dying snakeling.
		assertEquals(2042, SERPENTINE);
		assertEquals(2043, MAGMA);
		assertEquals(2044, TANZANITE);
		assertEquals(2045, SNAKELING_MELEE);
		assertEquals(2046, SNAKELING_MAGIC);
		assertEquals(2047, SNAKELING_DYING);
	}

	@Test
	public void zulrahIsOneGroupWithItsSnakelingsAsUnscoredAdds()
	{
		for (int id : new int[]{SERPENTINE, MAGMA, TANZANITE, SNAKELING_MELEE, SNAKELING_MAGIC, SNAKELING_DYING})
		{
			assertEquals("npc " + id, "Zulrah", EncounterGroup.of(id));
		}
		for (int form : new int[]{SERPENTINE, MAGMA, TANZANITE})
		{
			assertFalse(EncounterGroup.isUnscored(form));
			assertTrue("Zulrah's own drop is the kill", EncounterGroup.lootIsTheKill(form));
		}
		for (int add : new int[]{SNAKELING_MELEE, SNAKELING_MAGIC, SNAKELING_DYING})
		{
			assertTrue(EncounterGroup.isUnscored(add));
			assertFalse(EncounterGroup.lootIsTheKill(add));
			// A snakeling dying ends nothing but a fight on itself.
			assertFalse(EncounterGroup.otherFallEndsFight(add, SERPENTINE));
		}
		// Its forms are one boss.
		assertTrue(EncounterGroup.otherFallEndsFight(MAGMA, SERPENTINE));
	}

	@Test
	public void aSnakelingLeavesZulrahsFightOpen()
	{
		// The log's [5155]: a shot at a snakeling ended Zulrah's fight as "a different target was attacked".
		for (int form : new int[]{SERPENTINE, MAGMA, TANZANITE})
		{
			assertTrue(EncounterGroup.addKeepsBossFight(SNAKELING_MELEE, form));
			assertTrue(EncounterGroup.addKeepsBossFight(SNAKELING_MAGIC, form));
		}
		// Not the other way round, not between forms, and not for other bosses' adds.
		assertFalse(EncounterGroup.addKeepsBossFight(SERPENTINE, SNAKELING_MELEE));
		assertFalse(EncounterGroup.addKeepsBossFight(MAGMA, SERPENTINE));
		assertFalse(EncounterGroup.addKeepsBossFight(NpcID.ABYSSALSIRE_LUNG, NpcID.ABYSSALSIRE_SIRE_WANDERING));
		assertFalse(EncounterGroup.addKeepsBossFight(NpcID.SLAYER_KRAKEN_BOSS_TENTACLE, NpcID.SLAYER_KRAKEN_BOSS));
		assertFalse(EncounterGroup.addKeepsBossFight(NpcID.HESPORI_HEALER_ACTIVE, NpcID.HESPORI));
	}

	@Test
	public void theKillIsOneRoomAndOneFightWithItsHitpointsCarried()
	{
		// One fight on the boss, opened on its Serpentine form, through Magma and Tanzanite and back, as the plugin keeps it
		// now: the snakeling shot is a tick of time in it, nothing scored; the snakeling's splats are nobody's.
		final Fight zulrah = new Fight("Zulrah", SERPENTINE, 33278, 500, 0L, null, 0);
		assertEquals("Zulrah", zulrah.encounterName());
		assertTrue(zulrah.isScored());
		final Encounter room = new Encounter(zulrah.encounterName(), null, 0L);
		room.add(zulrah);
		int dealt = 0;
		final int[][] byForm = {{27, 27, 25, 14, 4}, {27, 7, 1}, {1, 9, 27}, {2, 29, 22, 3, 8, 1}};
		for (int[] form : byForm)
		{
			for (int hit : form)
			{
				zulrah.recordAttackMade();
				zulrah.recordDamageDealt(hit, 0L, hit > 0);
				dealt += hit;
			}
			ShortForms.recordTickSpent(zulrah);
		}
		// The shot at the snakeling on [5153]: a tick of time in Zulrah's fight, no attempt, no damage.
		final int attemptsBefore = zulrah.getAttempts();
		ShortForms.recordTickSpent(zulrah);
		assertEquals(attemptsBefore, zulrah.getAttempts());
		// Then on, through Magma and Tanzanite, to the kill.
		final int[][] after = {{3, 8, 10}, {0, 4, 31}, {40, 10, 6, 19, 26, 2}, {20, 31, 14, 33}};
		for (int[] form : after)
		{
			for (int hit : form)
			{
				zulrah.recordAttackMade();
				zulrah.recordDamageDealt(hit, 0L, hit > 0);
				dealt += hit;
			}
		}
		// Hitpoints carried: everything dealt is against the one 500, not a fresh 500 each fight.
		assertEquals(dealt, zulrah.getDamageDealt());
		assertTrue(dealt <= 500);
		assertEquals(1, room.getFights().size());
		// The loot is Zulrah's in whatever form it dies, and closes the room.
		assertTrue(EncounterGroup.lootIsTheKill(TANZANITE));
		room.end(1L);
		assertTrue(room.isEnded());
	}

	@Test
	public void theDiveIsAWindowAndAProposedAllowance()
	{
		final BossRules.Boss zulrah = RULES.forNpc(SERPENTINE);
		assertNotNull(zulrah.damageModifiers);
		assertTrue(RULES.forNpc(TANZANITE) == zulrah);
		final ModifierTracker tracker = new ModifierTracker();
		// The log's [5231] sink and [5234] emerge, the form changing to Tanzanite on the emerge.
		tracker.onBossAnim(33278, zulrah.damageModifiers, 5072, 5231);
		assertTrue(tracker.isOpen(33278, "diving", 5233));
		tracker.onBossAnim(33278, zulrah.damageModifiers, 5073, 5234);
		assertFalse(tracker.isOpen(33278, "diving", 5234));
		// No damage modifier rides on it.
		assertTrue(tracker.applying(33278, zulrah.damageModifiers, TANZANITE, "RANGED", 5232, true, (id, r) -> false)
			.isEmpty());

	}

	/**
	 * T-363: she regains a hitpoint about every 6 ticks (fitted to Eric's 15 kills of 2027-01-01). Made up: 520 dealt to
	 * her 500 over 130 ticks. At the usual 20 ticks the count had 6 left before the last 20.
	 */
	@Test
	public void theCountFollowsWhatSheRegains()
	{
		final TargetHealth h = new TargetHealth();
		h.setRules(RULES);
		ShortForms.setTableMaxHp(h, 7, SERPENTINE, 500, 1000);
		int form = SERPENTINE;
		for (int tick = 1000; tick < 1130; tick++)
		{
			if (tick % 5 == 0)
			{
				// 26 hits of 20 over 130 ticks; she changes form on the way.
				form = tick < 1040 ? SERPENTINE : tick < 1080 ? MAGMA : TANZANITE;
				final int left = h.countedRemaining(7);
				assertTrue("tick " + tick + ": " + left + " left for a 20", left > 0);
				if (tick == 1125)
				{
					assertEquals("what the last hitsplat shows", 20, left, 5);
				}
				h.damage(7, form, 20, tick);
			}
			if (tick < 1125)
			{
				h.regenerate(7, tick);
			}
		}
		assertEquals(520, ShortForms.damageCounted(h, 7));
	}

	/** T-363: hers alone: every other boss keeps the usual 20. */
	@Test
	public void noOtherBossRegainsAtHerRate()
	{
		assertEquals(6, RULES.forNpc(SERPENTINE).hpRegenTicks);
		for (int npc = 0; npc < 20_000; npc++)
		{
			final BossRules.Boss boss = RULES.forNpc(npc);
			if (boss == null)
			{
				continue;
			}
			assertEquals(boss.name, "Zulrah".equals(boss.name) ? 6 : TargetHealth.REGEN_TICKS, boss.hpRegenTicks);
		}
	}
}
