package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-236: EncounterGroup's tables moved from Java to data/encounter-groups.json. Every answer EncounterGroup gives, for
 * every npc id the game has, is the same as the old Java table's ({@link EncounterGroupOld}, kept as it was).
 */
public class EncounterGroupDataTest
{
	/** Every NpcID gameval value. */
	static List<Integer> allNpcIds()
	{
		final List<Integer> ids = new ArrayList<>();
		for (Field f : NpcID.class.getFields())
		{
			if (Modifier.isStatic(f.getModifiers()) && f.getType() == int.class)
			{
				try
				{
					ids.add(f.getInt(null));
				}
				catch (IllegalAccessException e)
				{
					throw new AssertionError(e);
				}
			}
		}
		return ids;
	}

	private static String falls(EncounterGroup.Falls f)
	{
		return f == null ? null : f.kind + " " + new TreeSet<>(f.boss);
	}

	private static String falls(EncounterGroupOld.Falls f)
	{
		return f == null ? null : f.kind + " " + new TreeSet<>(f.boss);
	}

	private static String close(EncounterGroup.DeathClose c)
	{
		return c == null ? null : c.deaths + " " + new TreeSet<>(c.live) + " " + new TreeSet<>(c.fallen);
	}

	private static String close(EncounterGroupOld.DeathClose c)
	{
		return c == null ? null : c.deaths + " " + new TreeSet<>(c.live) + " " + new TreeSet<>(c.fallen);
	}

	@Test
	public void everyIdAnswersAsTheOldTable()
	{
		final List<Integer> all = allNpcIds();
		assertTrue(all.size() > 10000);
		final Set<Integer> listed = new TreeSet<>();
		for (int id : all)
		{
			final String at = "npc " + id;
			assertEquals(at, EncounterGroupOld.of(id), EncounterGroup.of(id));
			assertEquals(at, EncounterGroupOld.isIgnored(id), EncounterGroup.isIgnored(id));
			assertEquals(at, EncounterGroupOld.lootIsTheKill(id), EncounterGroup.lootIsTheKill(id));
			assertEquals(at, falls(EncounterGroupOld.falls(id)), falls(EncounterGroup.falls(id)));
			assertEquals(at, EncounterGroupOld.isBossForm(id), EncounterGroup.isBossForm(id));
			assertEquals(at, EncounterGroupOld.isOlmPart(id), EncounterGroup.isOlmPart(id));
			assertEquals(at, EncounterGroupOld.isBossesAdd(id), EncounterGroup.isBossesAdd(id));
			assertEquals(at, EncounterGroupOld.isBossEncounter(id), EncounterGroup.isBossEncounter(id));
			assertEquals(at, EncounterGroupOld.isScavenger(id), EncounterGroup.isScavenger(id));
			assertEquals(at, close(EncounterGroupOld.deathClose(id)), close(EncounterGroup.deathClose(id)));
			assertEquals(at, EncounterGroupOld.isUnscored(id), EncounterGroup.isUnscored(id));
			assertEquals(at, EncounterGroupOld.isUnattackable(id), EncounterGroup.isUnattackable(id));
			assertEquals(at, EncounterGroupOld.isNightmareTotem(id), EncounterGroup.isNightmareTotem(id));
			assertEquals(at, EncounterGroupOld.nightmareBossName(id), EncounterGroup.nightmareBossName(id));
			assertEquals(at, EncounterGroupOld.isDefeated(id), EncounterGroup.isDefeated(id));
			assertEquals(at, EncounterGroupOld.isGuardian(id), EncounterGroup.isGuardian(id));
			assertEquals(at, EncounterGroupOld.notScored(id), EncounterGroup.notScored(id));
			for (int hp : new int[]{0, 12, 40, 41, 300})
			{
				assertEquals(at, EncounterGroupOld.isRaidTrash(true, id, hp), EncounterGroup.isRaidTrash(true, id, hp));
			}
			if (EncounterGroupOld.of(id) != null || EncounterGroupOld.isIgnored(id) || !EncounterGroupOld.lootIsTheKill(id)
				|| EncounterGroupOld.isUnscored(id) || EncounterGroupOld.isUnattackable(id)
				|| EncounterGroupOld.isDefeated(id) || EncounterGroupOld.isOlmPart(id))
			{
				listed.add(id);
			}
		}
		assertTrue(listed.size() > 300);
		for (int a : listed)
		{
			for (int b : listed)
			{
				final String at = "npcs " + a + ", " + b;
				assertEquals(at, EncounterGroupOld.sameGroup(a, b), EncounterGroup.sameGroup(a, b));
				assertEquals(at, EncounterGroupOld.isBossOfAdd(a, b), EncounterGroup.isBossOfAdd(a, b));
				assertEquals(at, EncounterGroupOld.isPartnerPart(a, b), EncounterGroup.isPartnerPart(a, b));
				assertEquals(at, EncounterGroupOld.otherFallEndsFight(a, b), EncounterGroup.otherFallEndsFight(a, b));
				assertEquals(at, EncounterGroupOld.addKeepsBossFight(a, b), EncounterGroup.addKeepsBossFight(a, b));
				assertEquals(at, EncounterGroupOld.sameBoss(a, b), EncounterGroup.sameBoss(a, b));
				assertEquals(at, EncounterGroupOld.sameOlmPart(a, b), EncounterGroup.sameOlmPart(a, b));
			}
		}
	}

	@Test
	public void theNamedListsAndGroupsAreTheOldOnes()
	{
		assertEquals(EncounterGroupOld.groupNames(), EncounterGroup.groupNames());
		for (String group : EncounterGroupOld.groupNames())
		{
			assertEquals(group, falls(EncounterGroupOld.fallsOf(group)), falls(EncounterGroup.fallsOf(group)));
		}
		for (String name : new String[]{"Ahrim the Blighted", "Dharok the Wretched", "Guthan the Infested",
			"Karil the Tainted", "Torag the Corrupted", "Verac the Defiled", "Crystalline Hunllef", "Corrupted Hunllef",
			"The Mimic", "Zulrah", "the mimic ", "Kril Tsutsaroth", null})
		{
			assertEquals(name, EncounterGroupOld.isBossByName(name), EncounterGroup.isBossByName(name));
		}
		assertEquals(EncounterGroupOld.WEAK_ADD_HP, EncounterGroup.WEAK_ADD_HP);
	}
}
