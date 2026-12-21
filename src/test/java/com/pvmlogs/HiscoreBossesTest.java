package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;
import org.junit.Test;

/**
 * T-290. On {@code slim} only bosses open a fight, and a boss is a name on the hiscores' boss list, an encounter group, a
 * boss rule or a name in {@code alsoBosses} ({@link PvmPerformancePlugin#isMonster}). A hiscores entry whose name isn't the
 * monster's opens nothing unless the tables cover it: the hiscores call the Moons of Peril "Lunar Chests", so Eric's Blue
 * Moon of 2026-12-19 opened no fight on {@code slim} ({@code ae8c4c6}, {@code pvm-debug-20261219-124337}, ticks 100662 to
 * 100991; {@code master} opened {@code fight START Blue Moon (npc 13013 ...)}).
 *
 * <p>Every boss entry of RuneLite's {@link HiscoreSkill} is named here as one of four kinds, so the next one added to the
 * hiscores fails this test until someone says which it is:
 * <ul>
 * <li>its name is the monster's own (checked against the DPS calculator's monster data on Eric's PC, 2026-12-20);</li>
 * <li>a raid, where every monster opens a fight;</li>
 * <li>not a fight the plugin scores (a skilling boss, Zalcano);</li>
 * <li>a name that isn't a monster's, with the monsters it stands for, each of which must open a fight.</li>
 * </ul>
 */
public class HiscoreBossesTest
{
	private static final BossRules RULES = BossRules.load(new Gson(), null);

	private static final Set<String> OWN_NAME = new HashSet<>(Arrays.asList("Abyssal Sire", "Alchemical Hydra", "Amoxliatl",
		"Araxxor", "Artio", "Brutus", "Bryophyta", "Callisto", "Calvar'ion", "Cerberus", "Chaos Elemental", "Chaos Fanatic",
		"Commander Zilyana", "Corporeal Beast", "Crazy Archaeologist", "Dagannoth Prime", "Dagannoth Rex",
		"Dagannoth Supreme", "Deranged Archaeologist", "Doom of Mokhaiotl", "Duke Sucellus", "General Graardor", "Giant Mole",
		"Hespori", "Kalphite Queen", "King Black Dragon", "Kraken", "Kree'Arra", "K'ril Tsutsaroth", "Mad Angel",
		"Maggot King", "Nex", "Phosani's Nightmare", "Obor", "Phantom Muspah", "Sarachnis", "Scorpia", "Scurrius",
		"Shellbane Gryphon", "Skotizo", "Sol Heredit", "Spindel", "The Hueycoatl", "The Leviathan", "The Whisperer",
		"Thermonuclear Smoke Devil", "TzKal-Zuk", "TzTok-Jad", "Vardorvis", "Venenatis", "Vet'ion", "Vorkath", "Yama",
		"Zulrah"));
	private static final Set<String> RAIDS = new HashSet<>(Arrays.asList("Chambers of Xeric",
		"Chambers of Xeric: Challenge Mode", "Theatre of Blood", "Theatre of Blood: Hard Mode", "Tombs of Amascut",
		"Tombs of Amascut: Expert Mode"));
	private static final Set<String> NOT_A_FIGHT = new HashSet<>(Arrays.asList("Wintertodt", "Tempoross", "Zalcano"));

	/** Hiscores entries named otherwise, and the monsters (in-game name, npc id) each stands for. */
	private static final Map<String, Object[][]> STANDS_FOR = new HashMap<>();

	static
	{
		STANDS_FOR.put("Lunar Chests", new Object[][]{{"Blood Moon", NpcID.PMOON_BOSS_BLOOD_MOON_VIS},
			{"Blue Moon", NpcID.PMOON_BOSS_BLUE_MOON_VIS}, {"Eclipse Moon", NpcID.PMOON_BOSS_ECLIPSE_MOON_VIS},
			{"Enraged Blood Moon", NpcID.PMOON_BLOOD_BOSS_INVIS}, {"Enraged Blue Moon", NpcID.PMOON_BLUE_BOSS_INVIS},
			{"Enraged Eclipse Moon", NpcID.PMOON_ECLIPSE_BOSS_INVIS}});
		STANDS_FOR.put("Barrows Chests", new Object[][]{{"Ahrim the Blighted", -1}, {"Dharok the Wretched", -1},
			{"Guthan the Infested", -1}, {"Karil the Tainted", -1}, {"Torag the Corrupted", -1}, {"Verac the Defiled", -1}});
		STANDS_FOR.put("Grotesque Guardians", new Object[][]{{"Dusk", NpcID.GARGBOSS_DUSK_PHASE1_DEFENSIVE}, {"Dawn", NpcID.GARGBOSS_DAWN_PHASE1}});
		STANDS_FOR.put("The Gauntlet", new Object[][]{{"Crystalline Hunllef", -1}});
		STANDS_FOR.put("The Corrupted Gauntlet", new Object[][]{{"Corrupted Hunllef", -1}});
		STANDS_FOR.put("The Royal Titans", new Object[][]{{"Branda the Fire Queen", NpcID.RT_FIRE_QUEEN},
			{"Eldric the Ice King", NpcID.RT_ICE_KING}});
		STANDS_FOR.put("Nightmare", new Object[][]{{"The Nightmare", NpcID.NIGHTMARE_PHASE_01}});
		STANDS_FOR.put("Mimic", new Object[][]{{"The Mimic", -1}});
		// Its eight bosses (OSRS Wiki, The Fractured Archive, read 2026-12-20); the Smorks, Dreadnoth and the Dagon'hai opened
		// no fight before T-290.
		STANDS_FOR.put("The Fractured Archive", new Object[][]{{"Archive Guardian", NpcID.TFA_GUARDIAN},
			{"Ezekiel", NpcID.TFA_EZEKIEL}, {"Bork", NpcID.TFA_BORK}, {"The Smorks", NpcID.TFA_SMORK},
			{"Moia", NpcID.TFA_MOIA}, {"Dreadnoth the Jellied", NpcID.TFA_JELLY_BOSS},
			{"Dagon'hai Elder", NpcID.TFA_DAGONHAI_LEADER}, {"Dagon'hai Monk", NpcID.TFA_DAGONHAI_MINION_1},
			{"Xarth", NpcID.TFA_XARTH}, {"Ocellus", NpcID.TFA_OCELLUS_P1}});
	}

	@Test
	public void everyHiscoresBossIsAccountedFor()
	{
		for (HiscoreSkill skill : HiscoreSkill.values())
		{
			if (skill.getType() != HiscoreSkillType.BOSS)
			{
				continue;
			}
			final String name = skill.getName();
			final int kinds = (OWN_NAME.contains(name) ? 1 : 0) + (RAIDS.contains(name) ? 1 : 0)
				+ (NOT_A_FIGHT.contains(name) ? 1 : 0) + (STANDS_FOR.containsKey(name) ? 1 : 0);
			assertEquals("a hiscores boss entry this test doesn't know: \"" + name + "\". If the monster isn't called that,"
				+ " add a group, a rule or an alsoBosses name for it and list it in STANDS_FOR", 1, kinds);
		}
	}

	@Test
	public void eachOpensAFightOnSlim()
	{
		for (String name : OWN_NAME)
		{
			assertFalse(name, PvmPerformancePlugin.isMonster(name, -1, false, RULES));
		}
		for (Map.Entry<String, Object[][]> e : STANDS_FOR.entrySet())
		{
			for (Object[] monster : e.getValue())
			{
				assertFalse(e.getKey() + ": " + monster[0],
					PvmPerformancePlugin.isMonster((String) monster[0], (Integer) monster[1], false, RULES));
			}
		}
		// In a raid every monster does.
		assertFalse(PvmPerformancePlugin.isMonster("Zebak", -1, true, RULES));
	}

	@Test
	public void eachMoonIsOneFightInEveryForm()
	{
		final int[][] moons = {
			{NpcID.PMOON_BOSS_BLOOD_MOON_VIS, NpcID.PMOON_BOSS_BLOOD_MOON, NpcID.PMOON_BLOOD_BOSS_INVIS},
			{NpcID.PMOON_BOSS_BLUE_MOON_VIS, NpcID.PMOON_BOSS_BLUE_MOON, NpcID.PMOON_BLUE_BOSS_INVIS},
			{NpcID.PMOON_BOSS_ECLIPSE_MOON_VIS, NpcID.PMOON_BOSS_ECLIPSE_MOON, NpcID.PMOON_ECLIPSE_BOSS_INVIS}};
		final String[] names = {"Blood Moon", "Blue Moon", "Eclipse Moon"};
		for (int m = 0; m < moons.length; m++)
		{
			for (int form : moons[m])
			{
				assertEquals(names[m], EncounterGroup.of(form));
				assertTrue(EncounterGroup.sameBoss(moons[m][0], form));
				assertTrue(EncounterGroup.isBossForm(form));
			}
			// The enraged form reads the Moon's stats: the monster data has none of its own.
			assertEquals(moons[m][0], MonsterStatsProvider.aliasFor(moons[m][2]));
			// Three fights, not one.
			assertFalse(EncounterGroup.sameGroup(moons[m][0], moons[(m + 1) % 3][0]));
		}
		// The Blue Moon's frozen weapons: hers, unscored, swatted without ending her fight.
		for (int ice : new int[]{NpcID.PMOON_BOSS_ICICLE_UNCRACKED, NpcID.PMOON_BOSS_ICICLE_CRACKED})
		{
			assertEquals("Blue Moon", EncounterGroup.of(ice));
			assertTrue(EncounterGroup.isUnscored(ice));
			assertTrue(EncounterGroup.addKeepsBossFight(ice, NpcID.PMOON_BOSS_BLUE_MOON_VIS));
		}
		// The Blood Moon's jaguars are scored (the monster data has them); the Eclipse Moon's clones aren't.
		assertTrue(EncounterGroup.isBossesAdd(NpcID.PMOON_BOSS_JAGUAR));
		assertFalse(EncounterGroup.isUnscored(NpcID.PMOON_BOSS_JAGUAR));
		assertTrue(EncounterGroup.isUnscored(NpcID.PMOON_BOSS_ECLIPSE_CLONE));
		// Her death closes the room; a frozen weapon's doesn't.
		assertTrue(EncounterGroup.deathClose(NpcID.PMOON_BLUE_BOSS_INVIS) != null);
	}
}
