package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import org.junit.Test;

/**
 * T-090: the slayer table's alternatives, the Wilderness exception, and the game's own check on the table.
 * <p>
 * A debug log of 2026-10-29 has fourteen Deranged archaeologist kills on a Crazy Archaeologists task, the task's count
 * falling 14 to 1 across them, every one logged "on task no". The same log's hits went over the expected max by up to
 * 15% (37 against 33, 36 against 32), which is the imbued slayer helmet's magic damage the calc had left out.
 */
public class SlayerTasksTest
{
	private static final String CRAZY = "Crazy Archaeologists";
	private static final String DERANGED = "Deranged archaeologist";
	private static final Set<String> NONE = Collections.emptySet();

	private static boolean onTask(String task, String npc, int master, String areaName)
	{
		return SlayerTasks.onTask(14, task, npc, master, areaName, NONE);
	}

	// --- The Deranged archaeologist ------------------------------------------------------------------------------------

	/** The log's case: Duradel or Nieve, say, give the task (5 and 6); the master unread is 0. */
	@Test
	public void derangedArchaeologistCountsForACrazyArchaeologistTask()
	{
		for (int master : new int[]{0, 5, 6})
		{
			assertTrue("master " + master, onTask(CRAZY, DERANGED, master, null));
		}
		// The boss himself, of course, and in any case.
		assertTrue(onTask(CRAZY, "Crazy archaeologist", 0, null));
		assertTrue(ShortForms.counts("CRAZY ARCHAEOLOGISTS", "deranged archaeologist"));
	}

	/** "unless the Wilderness is specified as the task location when given by Krystilia or Konar" (wiki). */
	@Test
	public void derangedArchaeologistDoesNotCountForAWildernessTask()
	{
		for (int master : new int[]{SlayerTasks.KRYSTILIA, SlayerTasks.KONAR})
		{
			assertFalse("master " + master, onTask(CRAZY, DERANGED, master, null));
			// The Crazy archaeologist still counts there: he lives in it.
			assertTrue(onTask(CRAZY, "Crazy archaeologist", master, null));
		}
		// A task whose area names the Wilderness, whoever gave it.
		assertFalse(onTask(CRAZY, DERANGED, 0, "the Wilderness"));
		assertFalse(SlayerTasks.counts(CRAZY, DERANGED, true));
		assertTrue(SlayerTasks.counts(CRAZY, DERANGED, false));
		assertTrue(SlayerTasks.inWilderness(7, null));
		assertTrue(SlayerTasks.inWilderness(0, "Wilderness"));
		assertFalse(SlayerTasks.inWilderness(5, null));
		assertFalse(SlayerTasks.inWilderness(0, "Kourend Catacombs"));
	}

	/** Only the alternatives the game turns down there: the rest of a Wilderness task's table is untouched. */
	@Test
	public void theWildernessLeavesOtherAlternativesAlone()
	{
		assertTrue(SlayerTasks.counts("Callisto", "Artio", true));
		assertTrue(SlayerTasks.counts("Bears", "Callisto", true));
	}

	// --- The audit's additions ----------------------------------------------------------------------------------------

	/** Boss Slayer: "Artio can be killed instead", "Spindel may be killed instead", "Calvar'ion may be killed instead". */
	@Test
	public void wildernessBossesTakeTheirSmallerVersions()
	{
		assertTrue(ShortForms.counts("Callisto", "Artio"));
		assertTrue(ShortForms.counts("Venenatis", "Spindel"));
		assertTrue(ShortForms.counts("Vet'ion", "Calvar'ion"));
		// Not the other way round's neighbours.
		assertFalse(ShortForms.counts("Callisto", "Spindel"));
		assertFalse(ShortForms.counts("Venenatis", "Calvar'ion"));
	}

	/** The rest of the audit, each against the wiki page named beside it in {@code SlayerTasks}. */
	@Test
	public void theAuditsAdditions()
	{
		final String[][] cases = {
			{"Barrows Brothers", "Ahrim the Blighted", "Dharok the Wretched", "Guthan the Infested", "Karil the Tainted",
				"Torag the Corrupted", "Verac the Defiled"},
			{"Dagannoth Kings", "Dagannoth Rex", "Dagannoth Prime", "Dagannoth Supreme"},
			{"TzTok-Jad", "Tz-Kih", "Tz-Kek", "Tok-Xil", "Yt-MejKot", "Ket-Zek", "Yt-HurKot"},
			{"TzKal-Zuk", "Jal-Nib", "Jal-MejRah", "Jal-Ak", "Jal-AkRek-Mej", "Jal-AkRek-Xil", "Jal-AkRek-Ket", "Jal-ImKot",
				"Jal-Xil", "Jal-Zek", "JalTok-Jad", "Jal-MejJak", "Yt-HurKot"},
			{"Tzhaar", "TzHaar-Hur", "TzHaar-Mej", "TzHaar-Xil", "TzHaar-Ket"},
			{"Rats", "Hell-Rat Behemoth", "Scurrius"},
			{"Pyrefiends", "Pyrelord", "Infernal pyrelord"},
			{"Lesser Nagua", "Earthen Nagua"},
			{"Vampyres", "Venator", "Blood-starved venator"},
			{"Skeletons", "Skogre"},
			{"Scorpions", "Giant lobster", "Scorpia's offspring", "Scorpia's guardian"},
			{"Dogs", "Shadow hound"},
		};
		for (String[] c : cases)
		{
			for (int i = 1; i < c.length; i++)
			{
				assertTrue(c[0] + " / " + c[i], ShortForms.counts(c[0], c[i]));
				// As an NPC's name comes, with a non-breaking space.
				assertTrue(c[0] + " / " + c[i], ShortForms.counts(c[0], c[i].replace(' ', '\u00A0')));
			}
		}
		// Whole names, not parts: the Inferno's Jal-Ak is not every Jal-AkRek, but each is listed.
		assertFalse(ShortForms.counts("Tzhaar", "TzHaar-Ket-Rak"));
		assertFalse(ShortForms.counts("Dagannoth Kings", "Dagannoth spawn"));
	}

	/** RuneLite spells boss tasks with "The"; the NPC has none. Either spelling of the task finds the boss. */
	@Test
	public void aBossTaskMatchesWithoutItsThe()
	{
		assertTrue(ShortForms.counts("The Giant Mole", "Giant Mole"));
		assertTrue(ShortForms.counts("The Abyssal Sire", "Abyssal Sire"));
		assertTrue(ShortForms.counts("The Maggot King", "Maggot King"));
		assertTrue(ShortForms.counts("The Kalphite Queen", "Kalphite Queen"));
		assertTrue(ShortForms.counts("The King Black Dragon", "King Black Dragon"));
		assertTrue(ShortForms.counts("The Leviathan", "The Leviathan"));
		// The table's row is found from the bare name too: Dusk for the guardians, the Kraken for the kraken boss.
		assertTrue(ShortForms.counts("Grotesque Guardians", "Dusk"));
		assertTrue(ShortForms.counts("Cave Kraken Boss", "Kraken"));
		// "The" is a word of its own, not the start of one.
		assertFalse(ShortForms.counts("The Giant Mole", "Giant Rat"));
	}

	// --- TASK MISMATCH ------------------------------------------------------------------------------------------------

	private static SlayerTasks.Watch watching(String task, int count)
	{
		final SlayerTasks.Watch w = new SlayerTasks.Watch();
		w.noteTask(task, false, count);
		return w;
	}

	/** An NPC the table says is off task dies as the count falls: on task from then on. */
	@Test
	public void aCountFallingOnAnOffTaskNpcIsCaught()
	{
		final SlayerTasks.Watch w = watching("Abyssal Demons", 10);
		w.onCount(9, 100);
		// Seen as it despawns, after its death animation. Nothing yet: an NPC the table counts may still die in the window.
		w.onDeath("Sire spawn", true, 104);
		w.check(110);
		w.check(100 + SlayerTasks.Watch.WINDOW + 1);
		assertFalse(w.learned().isEmpty());
		// Once only.
		w.check(200);

		assertTrue(SlayerTasks.onTask(9, "Abyssal Demons", "Sire spawn", 0, null, w.learned()));
		// For that task only.
		assertFalse(SlayerTasks.onTask(9, "Kalphites", "Sire spawn", 0, null, w.learned()));
		// And the watch itself now counts its deaths as on task.
		w.onCount(8, 300);
		w.onDeath("Sire spawn", true, 303);
		w.check(400);
	}

	/** The death can come before the count falls as well as after. */
	@Test
	public void theDeathMayComeFirst()
	{
		final SlayerTasks.Watch w = watching(CRAZY, 14);
		// The Wilderness version, where the table turns the Deranged archaeologist down.
		w.noteTask(CRAZY, true, 14);
		w.onDeath(DERANGED, true, 50);
		w.onCount(13, 52);
		w.check(52 + SlayerTasks.Watch.WINDOW + 1);
		assertFalse(w.learned().isEmpty());
	}

	/** The table already explains the fall: nothing learned. */
	@Test
	public void anOnTaskDeathExplainsTheFall()
	{
		final SlayerTasks.Watch w = watching(CRAZY, 14);
		w.onCount(13, 100);
		w.onDeath(DERANGED, true, 104);
		w.check(200);
		assertTrue(w.learned().isEmpty());

		// An off-task kill beside an on-task one teaches nothing either: which one counted cannot be told.
		final SlayerTasks.Watch both = watching("Abyssal Demons", 10);
		both.onCount(9, 100);
		both.onDeath("Sire spawn", true, 103);
		both.onDeath("Abyssal demon", false, 105);
		both.check(200);
		assertTrue(both.learned().isEmpty());
	}

	/** Only an NPC the player was fighting, and only a death near the fall. */
	@Test
	public void otherDeathsTeachNothing()
	{
		final SlayerTasks.Watch w = watching("Abyssal Demons", 10);
		w.onCount(9, 100);
		// Another player's kill.
		w.onDeath("Goblin", false, 103);
		// Too long after.
		w.onDeath("Hill Giant", true, 100 + SlayerTasks.Watch.WINDOW + 5);
		w.check(300);
		assertTrue(w.learned().isEmpty());

		// A death with no fall: the count did not move, so the table was right.
		final SlayerTasks.Watch still = watching("Abyssal Demons", 10);
		still.onDeath("Vardorvis", true, 100);
		still.check(200);
		assertTrue(still.learned().isEmpty());
	}

	/** The task's last kill: the count falls to none, and the task is matched by the name it had. */
	@Test
	public void theLastKillStillHasTheTasksName()
	{
		final SlayerTasks.Watch w = watching("Abyssal Demons", 1);
		w.onCount(0, 100);
		w.onDeath("Sire spawn", true, 102);
		w.check(200);
		assertFalse(w.learned().isEmpty());
	}

	/** A count going up is a new task, not a kill. */
	@Test
	public void aNewTaskIsNotAKill()
	{
		final SlayerTasks.Watch w = watching("Abyssal Demons", 0);
		w.onCount(150, 100);
		w.onDeath("Goblin", true, 101);
		w.check(200);
		assertTrue(w.learned().isEmpty());
	}

	// --- The helmet ---------------------------------------------------------------------------------------------------

	/**
	 * The log's helmet, "Oathplate slayer helmet (i)" (item 33443 in its GEAR line), is a slayer helmet to
	 * {@code GearBonusCalc}, which goes by the name: imbued, so x1.15 for magic and ranged, and 7/6 for melee, on task
	 * only. Its hits over the expected max in that log fit x1.15 to the damage.
	 */
	@Test
	public void theOathplateSlayerHelmetIsASlayerHelmet() throws Exception
	{
		final GearBonusCalc calc = new GearBonusCalc(client());
		final Loadout imbued = head(33443, "Oathplate slayer helmet (i)");
		assertEquals(1.15, blackMask(calc, AttackType.MAGIC, imbued, true).getAccuracy(), 1e-9);
		assertEquals(1.15, blackMask(calc, AttackType.MAGIC, imbued, true).getDamage(), 1e-9);
		assertEquals(1.15, blackMask(calc, AttackType.RANGED, imbued, true).getDamage(), 1e-9);
		assertEquals(7.0 / 6.0, blackMask(calc, AttackType.SLASH, imbued, true).getDamage(), 1e-9);
		assertTrue(blackMask(calc, AttackType.MAGIC, imbued, false).isNone());
		// Not imbued: melee only.
		// The id does not matter here: the name is what is matched.
		final Loadout plain = head(1, "Oathplate slayer helmet");
		assertTrue(blackMask(calc, AttackType.MAGIC, plain, true).isNone());
		assertEquals(7.0 / 6.0, blackMask(calc, AttackType.CRUSH, plain, true).getAccuracy(), 1e-9);
	}

	// A worn helmet with its name already known, as the item manager would answer it.
	private static Loadout head(int id, String name) throws Exception
	{
		final Loadout gear = ShortForms.worn(null, null).with(EquipmentInventorySlot.HEAD, id);
		final Field names = Loadout.class.getDeclaredField("names");
		names.setAccessible(true);
		((String[]) names.get(gear))[EquipmentInventorySlot.HEAD.getSlotIdx()] = name;
		return gear;
	}

	private static GearBonus blackMask(GearBonusCalc calc, AttackType type, Loadout gear, boolean onTask)
		throws Exception
	{
		final Method m = GearBonusCalc.class.getDeclaredMethod("blackMaskBonus", AttackType.class, Loadout.class,
			boolean.class);
		m.setAccessible(true);
		return (GearBonus) m.invoke(calc, type, gear, onTask);
	}

	private static Client client()
	{
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) ->
			{
				final Class<?> type = method.getReturnType();
				if (type == int.class)
				{
					return 0;
				}
				if (type == boolean.class)
				{
					return false;
				}
				if (type == long.class)
				{
					return 0L;
				}
				return null;
			});
	}
}
