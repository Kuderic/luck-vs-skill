package com.pvmlogs;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.runelite.client.hiscore.HiscoreSkill;

/** T-236: SidePanelBossIcons' other names as they were before they moved to data/boss-icons.json, kept to pin the JSON. */
final class BossIconsOld
{
	static final HiscoreSkill FRACTURED_ARCHIVE = SidePanelBossIcons.byName("THE_FRACTURED_ARCHIVE", "FRACTURED_ARCHIVE");
	static final Map<String, HiscoreSkill> OTHER_NAMES = otherNames();

	private BossIconsOld()
	{
	}

	private static Map<String, HiscoreSkill> otherNames()
	{
		final Map<String, HiscoreSkill> m = new HashMap<>();
		// The hiscores' name drops "The"; the plugin's rooms keep the NPC's.
		put(m, HiscoreSkill.NIGHTMARE, "The Nightmare");
		// The hard version of Brutus (the boss rules' COWBOSS_HARDMODE) shares Brutus's kill count entry's icon.
		put(m, HiscoreSkill.BRUTUS, "Demonic Brutus");
		// Bosses whose NPCs have names of their own.
		put(m, HiscoreSkill.GROTESQUE_GUARDIANS, "Dusk", "Dawn");
		put(m, HiscoreSkill.THE_GAUNTLET, "Crystalline Hunllef");
		put(m, HiscoreSkill.THE_CORRUPTED_GAUNTLET, "Corrupted Hunllef");
		put(m, HiscoreSkill.THE_ROYAL_TITANS, "Branda the Fire Queen", "Eldric the Ice King");
		// The Fractured Archive's bosses, as Jagex's "The Fractured Archive - Out Today" names them (the boss rules'
		// sources): the archive's icon. Ocellus's phases are matched by prefix.
		put(m, FRACTURED_ARCHIVE, "Archive Guardian", "Bork", "Ezekiel", "Moia", "Xarth",
			// T-290: the archive's bosses that open a fight by name.
			"The Smorks", "Dreadnoth the Jellied", "Dagon'hai Elder", "Dagon'hai Monk");
		// T-290: the Moons of Peril, under the hiscores' one entry for their chests.
		put(m, HiscoreSkill.LUNAR_CHESTS, "Blood Moon", "Blue Moon", "Eclipse Moon");
		// A raid's rooms, for a room whose raid isn't known: its raid's icon.
		put(m, HiscoreSkill.CHAMBERS_OF_XERIC, "Tekton", "Vasa Nistirio", "Vespula", "Vanguards", "Muttadiles",
			"Guardians", "Lizardman shamans", "Skeletal mystics", "Tightrope", "Ice demon");
		put(m, HiscoreSkill.THEATRE_OF_BLOOD, "The Maiden of Sugadinti", "Pestilent Bloat", "Sotetseg", "Xarpus",
			"Verzik Vitur");
		put(m, HiscoreSkill.TOMBS_OF_AMASCUT, "Akkha", "Ba-Ba", "Kephri", "Zebak", "Baboons", "Wardens",
			// T-270: the Wardens' three rooms.
			"Wardens: Obelisk", "Wardens: phase 2", "Wardens: phase 3",
			"Obelisk (Tombs of Amascut)", "Tumeken's Warden", "Elidinis' Warden", "Akkha's Shadow");
		return Collections.unmodifiableMap(m);
	}

	private static void put(Map<String, HiscoreSkill> m, HiscoreSkill skill, String... names)
	{
		if (skill == null)
		{
			return;
		}
		for (String n : names)
		{
			m.put(key(n), skill);
		}
	}

	static String key(String name)
	{
		return name.toLowerCase(Locale.ENGLISH).replace("'", "").replace("’", "").replace("`", "").trim();
	}
}
