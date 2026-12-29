package com.pvmlogs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

// Which NPCs are worth reading together.
final class EncounterGroup
{
	// T-236: the tables are data/encounter-groups.json; the reasons behind each row are kept with the old table in the
	// tests (EncounterGroupOld).
	private static final String FILE = "encounter-groups.json";
	private static final Map<Integer, String> GROUPS = buildGroups();
	private static final Set<Integer> IGNORED = GameData.idSet(FILE, "ignored");
	private static final Set<Integer> UNSCORED = GameData.idSet(FILE, "unscored");
	private static final Set<Integer> UNATTACKABLE = GameData.idSet(FILE, "unattackable");
	private static final Set<Integer> ADDS = GameData.idSet(FILE, "adds");
	private static final Set<Integer> DEFEATED = GameData.idSet(FILE, "defeated");
	private static final Map<String, DeathClose> CLOSES_ON_DEATH = buildClosesOnDeath();
	private static final Map<String, Falls> FALLS = buildFalls();
	// Groups whose adds are swatted in passing while the boss fight goes on (T-084): a hit on one, or its death, never ends
	// the boss's fight.
	private static final Set<String> ADDS_KEEP_BOSS_FIGHT = names("addsKeepBossFight");
	// Bosses the hiscores' list names otherwise or not at all (T-089), lower case, as the names are compared.
	private static final Set<String> ALSO_BOSSES = names("alsoBosses");
	/**
	 * T-227: bosses whose kills are kept (time, kill count, history) but whose damage the plugin can't score, and why. On
	 * the path of a target without monster data ({@link MonsterStatsProvider} returns nothing for it): no expected damage,
	 * so no luck, no Skill grade, no record and no CALIBRATION group, with its fights' warning saying so
	 * ({@link Fight#getStatsWarning}), old fights in history included.
	 */
	private static final Map<Integer, String> NOT_SCORED = buildNotScored();
	private static final JsonObject OLM = GameData.object(GameData.file(FILE), "olmParts");
	private static final Set<Integer> OLM_HEAD = GameData.idSet(GameData.array(OLM, "head"));
	private static final Set<Integer> OLM_LEFT = GameData.idSet(GameData.array(OLM, "leftClaw"));
	private static final Set<Integer> OLM_RIGHT = GameData.idSet(GameData.array(OLM, "rightClaw"));
	private static final Set<Integer> NIGHTMARE_TOTEMS = GameData.idSet(FILE, "nightmareTotems");
	private static final Set<Integer> SCAVENGERS = GameData.idSet(FILE, "scavengers");
	private static final Set<Integer> GUARDIANS = GameData.idSet(FILE, "guardians");

	private static Set<String> names(String key)
	{
		final Set<String> names = new HashSet<>();
		GameData.array(FILE, key).forEach(e -> names.add(e.getAsString()));
		return Collections.unmodifiableSet(names);
	}

	private static Map<Integer, String> buildNotScored()
	{
		final Map<Integer, String> m = new HashMap<>();
		for (JsonElement e : GameData.array(FILE, "notScored"))
		{
			for (int id : GameData.ids(e.getAsJsonObject(), "npcs"))
			{
				m.put(id, GameData.str(e.getAsJsonObject(), "why"));
			}
		}
		return Collections.unmodifiableMap(m);
	}

	/** T-227: why this boss isn't scored, or null for one that is. */
	static String notScored(int npcId)
	{
		return NOT_SCORED.get(npcId);
	}

	private EncounterGroup()
	{
	}

	/**
	 * Whether this name is a boss the hiscores' list misses (T-089): see
	 * {@link #ALSO_BOSSES}. Case and apostrophes aside, as the list is compared.
	 */
	static boolean isBossByName(String name)
	{
		return name != null && ALSO_BOSSES.contains(name.toLowerCase().replace("'", "").replace("’", "").trim());
	}

	/** The group this NPC also belongs to, or null if it stands on its own. */
	static String of(int npcId)
	{
		return GROUPS.get(npcId);
	}

	/** Whether two NPCs are parts of the same thing. T-341: a totem is a part of either Nightmare, who share its ids. */
	static boolean sameGroup(int npcId, int otherId)
	{
		final String group = GROUPS.get(npcId);
		return group != null && group.equals(GROUPS.get(otherId))
			|| isNightmareTotem(npcId) && nightmareBossName(otherId) != null
			|| isNightmareTotem(otherId) && nightmareBossName(npcId) != null;
	}

	/**
	 * NPCs never tracked at all. Zebak's water jugs die to one hit and exist to
	 * be broken, so counting them would bury the boss's figures.
	 */
	static boolean isIgnored(int npcId)
	{
		return IGNORED.contains(npcId);
	}

	/**
	 * Whether loot from this NPC is its boss's kill (T-055). It is, for every NPC
	 * but a boss's adds: their drops end only their own fight and never close the
	 * room. The Abyssal Sire's scions and spawns drop loot mid-kill (Eric's logs of
	 * 2026-10-28: a scion's in phase 2 split one kill into two rooms, a spawn's
	 * ended the Sire's own fight), so a drop from anything in a boss's group was
	 * not enough to mean the boss was dead.
	 */
	static boolean lootIsTheKill(int npcId)
	{
		return !ADDS.contains(npcId);
	}

	/**
	 * Whether {@code npcId} is a part of the boss of the room whose add {@code addId}
	 * is (T-108): one group, the one an add and the other not. While the player is
	 * on an araxyte, Araxxor's hitpoints still fall to the explosions, his cleave,
	 * the burn and the thrall.
	 */
	static boolean isBossOfAdd(int npcId, int addId)
	{
		return ADDS.contains(addId) && !ADDS.contains(npcId) && sameGroup(npcId, addId);
	}

	/**
	 * Whether {@code npcId} is another part of a SEPARATE group whose part
	 * {@code targetId} is (T-122): one group, each fought to its own end, neither an
	 * add, and {@code npcId} not in a beaten form. While the player is on Branda,
	 * Eldric's burn goes on ticking.
	 */
	static boolean isPartnerPart(int npcId, int targetId)
	{
		final Falls rule = falls(npcId);
		return rule != null && rule.kind == FallKind.SEPARATE && sameGroup(npcId, targetId) && !ADDS.contains(npcId)
			&& !ADDS.contains(targetId) && !isDefeated(npcId) && !UNATTACKABLE.contains(npcId);
	}

	/**
	 * What closes the room of a boss that drops no loot event (T-061): this
	 * many of its parts going down, each counted once. A part goes down by
	 * despawning dead while wearing one of {@link #live}, or by changing into one
	 * of {@link #fallen}, the form a beaten part lies in.
	 */
	static final class DeathClose
	{
		final int deaths;
		final Set<Integer> live;
		final Set<Integer> fallen;

		DeathClose(int deaths, Set<Integer> live, Set<Integer> fallen)
		{
			this.deaths = deaths;
			this.live = live;
			this.fallen = fallen;
		}

		/** Whether this npc going down, by dying ({@code fell} false) or by falling, is one the rule counts. */
		boolean counts(int npcId, boolean fell)
		{
			return fell ? fallen.contains(npcId) : live.contains(npcId);
		}
	}

	/**
	 * What one of a group's NPCs going down (dying, or changing into its beaten
	 * form) does to a fight open on another of them (T-064).
	 */
	enum FallKind
	{
		/**
		 * The group is one boss in parts: any of {@link Falls#boss} going down is the boss down, and ends a fight on any
		 * of them (the Hueycoatl's head, body and tail). Its adds' going down ends nothing but a fight on themselves.
		 */
		ONE_BOSS,
		/**
		 * Separate monsters fought as one encounter (the Royal Titans, the Chambers' vanguards): one going down ends only
		 * a fight on itself.
		 */
		SEPARATE
	}

	/** A group's fall rule: its kind, and which of its NPCs are the boss rather than its adds. */
	static final class Falls
	{
		final FallKind kind;
		final Set<Integer> boss;

		Falls(FallKind kind, Set<Integer> boss)
		{
			this.kind = kind;
			this.boss = boss;
		}
	}

	/** The fall rule of this NPC's group, or null if it has none (it stands alone). */
	static Falls falls(int npcId)
	{
		final String group = GROUPS.get(npcId);
		return group == null ? null : FALLS.get(group);
	}

	/**
	 * Whether {@code fallenId}, another NPC than the fight's target, going down
	 * ends the fight open on {@code targetId} as a kill (T-064): only where both
	 * are one boss and the fallen one is a part of it, not an add. A partner's
	 * titan, or a Kraken tentacle dying to venom, no longer ends your fight.
	 */
	static boolean otherFallEndsFight(int fallenId, int targetId)
	{
		if (!sameGroup(fallenId, targetId))
		{
			return false;
		}
		final Falls rule = falls(fallenId);
		return rule != null && rule.kind == FallKind.ONE_BOSS && rule.boss.contains(fallenId)
			&& !UNSCORED.contains(fallenId);
	}

	/**
	 * Whether an attack on, or a splat on, {@code addId} leaves the fight open on
	 * {@code bossId} as it is (T-084): an unscored add of a group whose adds are
	 * swatted in passing, Zulrah's snakelings. Before, hitting one ended Zulrah's
	 * fight, and each Zulrah fight after began at full hitpoints.
	 */
	static boolean addKeepsBossFight(int addId, int bossId)
	{
		final String group = GROUPS.get(addId);
		return group != null && ADDS_KEEP_BOSS_FIGHT.contains(group) && group.equals(GROUPS.get(bossId))
			&& UNSCORED.contains(addId) && !UNSCORED.contains(bossId);
	}

	/**
	 * T-175: whether this npc is one of its group's boss forms (a one-boss group's part, scored), not an add: Akkha's melee,
	 * ranged and magic forms, Ba-Ba's, the Wardens'.
	 */
	static boolean isBossForm(int npcId)
	{
		final Falls rule = falls(npcId);
		return rule != null && rule.kind == FallKind.ONE_BOSS && rule.boss.contains(npcId) && !UNSCORED.contains(npcId);
	}

	/** T-175: whether two ids are forms of one boss ({@link #isBossForm}, the same group): the same npc in another form. */
	static boolean sameBoss(int npcId, int otherId)
	{
		return npcId == otherId || sameGroup(npcId, otherId) && isBossForm(npcId) && isBossForm(otherId)
			|| sameOlmPart(npcId, otherId);
	}

	/**
	 * T-183: Olm's head and claws. Their fights stay apart (the head in no group, the claws a SEPARATE group of their own,
	 * labelled by {@code labelOlmPhase}), but they're one boss for counting: a turn from one to the other keeps every
	 * part's count, and a part leaving the scene alive keeps its own for its return.
	 */
	static boolean isOlmPart(int npcId)
	{
		return olmPart(npcId) != 0;
	}

	/** T-183: whether two ids are the same part of Olm in its forms (spawning, standing, dying). */
	static boolean sameOlmPart(int npcId, int otherId)
	{
		final int part = olmPart(npcId);
		return part != 0 && part == olmPart(otherId);
	}

	// 1 the head, 2 the left claw, 3 the right claw, 0 not Olm.
	private static int olmPart(int npcId)
	{
		return OLM_HEAD.contains(npcId) ? 1 : OLM_LEFT.contains(npcId) ? 2 : OLM_RIGHT.contains(npcId) ? 3 : 0;
	}

	/**
	 * T-180: the full hitpoints at or under which a boss's add, or a monster hit during a boss's fight, opens no fight of
	 * its own: swatted in passing. Kephri's eggs (35), agile scarabs and swarms, Hespori's flowers (10), the spiders'
	 * spiderlings (5); not Araxxor's araxytes (58), Yama's void flares (71), Kephri's guardian scarabs or Akkha's shadows.
	 * T-184: the hitpoints it's fought at (a raid's scaling of the table's), and never a Tombs monster that scales.
	 */
	static final int WEAK_ADD_HP = 40;

	/**
	 * T-220 (Eric, 2026-11-12: "Scarab should not show as a boss"): a raid's monster that's in none of its groups and no
	 * boss's add, at {@link #WEAK_ADD_HP} full hitpoints or less as it's fought (T-184's scaling): the Path of Scabaras
	 * puzzle's scarabs (11697: 12 hp, 27 and 28 at higher levels in Eric's logs), which opened a fight and a room "Scarab"
	 * beside Akkha and the Wardens. It opens no fight and no room; its hits stay in the trip's totals (T-180). Never a
	 * Tombs monster that scales with the raid (T-184: Kephri's guardians).
	 */
	static boolean isRaidTrash(boolean inRaid, int npcId, int fullHp)
	{
		return inRaid && of(npcId) == null && !isBossesAdd(npcId) && !isBossForm(npcId) && fullHp > 0
			&& fullHp <= WEAK_ADD_HP && !RaidScaling.tombsScales(npcId);
	}

	/** T-180: whether this npc is an add its group lists: a one-boss group's npc that isn't one of the boss's forms. */
	static boolean isBossesAdd(int npcId)
	{
		final Falls rule = falls(npcId);
		return rule != null && rule.kind == FallKind.ONE_BOSS && !rule.boss.contains(npcId);
	}

	/** T-180: whether a fight on this npc is in a boss's encounter: its group is one boss with its adds. */
	static boolean isBossEncounter(int npcId)
	{
		final Falls rule = falls(npcId);
		return rule != null && rule.kind == FallKind.ONE_BOSS;
	}

	/**
	 * T-180: the Chambers' Scavenger beasts, a resource room's monsters fought for their drops: 21 fights of one or two
	 * hits in Eric's log of 2026-11-06 11:38, each taking over the Fight tab.
	 */
	static boolean isScavenger(int npcId)
	{
		return SCAVENGERS.contains(npcId);
	}

	/** Every group's name, for the audit test. */
	static Set<String> groupNames()
	{
		return new HashSet<>(GROUPS.values());
	}

	/** A group's fall rule by its name, or null; for the audit test. */
	static Falls fallsOf(String group)
	{
		return FALLS.get(group);
	}

	/** The death rule of this NPC's group, or null if its room closes on loot or not at all. */
	static DeathClose deathClose(int npcId)
	{
		final String group = GROUPS.get(npcId);
		return group == null ? null : CLOSES_ON_DEATH.get(group);
	}

	// NPCs that are part of the room but must not be scored: the time spent on them counts, the damage does not.
	static boolean isUnscored(int npcId)
	{
		return UNSCORED.contains(npcId);
	}

	// Forms an NPC wears while it cannot be fought - a transition, a charge, a death not yet despawned. No tick is lost
	// while the target is one of these.
	static boolean isUnattackable(int npcId)
	{
		return UNATTACKABLE.contains(npcId);
	}

	private static Map<Integer, String> buildGroups()
	{
		final Map<Integer, String> groups = new HashMap<>();
		for (JsonElement e : GameData.array(FILE, "groups"))
		{
			for (int id : GameData.ids(e.getAsJsonObject(), "npcs"))
			{
				groups.put(id, GameData.str(e.getAsJsonObject(), "name"));
			}
		}
		return Collections.unmodifiableMap(groups);
	}

	/**
	 * Whether this is one of the totems, whose ids both Nightmares share. Which
	 * fight one belongs to is decided by the boss standing in the room.
	 */
	static boolean isNightmareTotem(int npcId)
	{
		return NIGHTMARE_TOTEMS.contains(npcId);
	}

	/** Which Nightmare this NPC is a form of, or null if it is not one. */
	static String nightmareBossName(int npcId)
	{
		if (isNightmareTotem(npcId))
		{
			return null;
		}
		final String group = GROUPS.get(npcId);
		return "The Nightmare".equals(group) || "Phosani's Nightmare".equals(group) ? group : null;
	}

	/**
	 * Whether wearing this id means the boss has been beaten. A transform to it
	 * is a kill, which matters for a boss whose NPCs are never removed from the
	 * scene: the Hueycoatl's are not, so nothing despawns to end the fight.
	 */
	static boolean isDefeated(int npcId)
	{
		return DEFEATED.contains(npcId);
	}

	/**
	 * The Chambers' stone guardians, which only a pickaxe can hurt. All four ids
	 * on purpose: the gamevals read as left, right and their two dead forms,
	 * while the wiki's calculator reads the same four as a normal and a
	 * challenge mode pair. Both cannot be right and the disagreement is not
	 * settled here, so the whole block is claimed - the two that are the dead
	 * forms are already unattackable, and a multiplier on a corpse costs
	 * nothing, where a missing one on the live guardian silently drops the
	 * pickaxe rule in whichever mode is misread.
	 */
	static boolean isGuardian(int npcId)
	{
		return GUARDIANS.contains(npcId);
	}

	// The Royal Titans' beaten forms (T-061): a titan falls and lies there to be looted rather than despawning (wiki). And
	// Araxxor's corpse (T-091): at [7704] of Eric's kill his index changed from 13668 to 13669 (ARAXXOR_DEAD) once his bar
	// read 0, and it despawned 33 ticks later at [7737], when he was harvested.

	/**
	 * The groups whose room closes on a death rather than on loot (T-061): no
	 * loot event fires for them (RuneLite's LootManager has no case for either,
	 * and Eric's Hespori kill in pvm-debug-20261028-130529.log, at [2962], logged its death with no LOOT line).
	 * Hespori's room closes at its own death - its flowers don't count; the Royal
	 * Titans' at the second titan's, whichever goes down first. Every other
	 * group closes on its boss's loot, or not at all.
	 */
	private static Map<String, DeathClose> buildClosesOnDeath()
	{
		final Map<String, DeathClose> rules = new HashMap<>();
		for (JsonElement e : GameData.array(FILE, "closesOnDeath"))
		{
			final JsonObject o = e.getAsJsonObject();
			rules.put(GameData.str(o, "group"), new DeathClose(GameData.num(o, "deaths", 1),
				GameData.idSet(GameData.array(o, "live")), GameData.idSet(GameData.array(o, "fallen"))));
		}
		return Collections.unmodifiableMap(rules);
	}

	/**
	 * T-064's audit: every group, with what one of its NPCs going down does to a fight open on another. ONE_BOSS lists the
	 * boss's own NPCs (its forms and parts, or "all" of the group); the rest of the group are its adds. SEPARATE groups are
	 * monsters fought together, each its own fight to the end. EncounterGroupFallsTest fails if a group has no rule.
	 */
	private static Map<String, Falls> buildFalls()
	{
		final Map<String, Falls> rules = new HashMap<>();
		for (JsonElement e : GameData.array(FILE, "falls"))
		{
			final JsonObject o = e.getAsJsonObject();
			final String group = GameData.str(o, "group");
			final Set<Integer> boss = new HashSet<>(GameData.idSet(GameData.array(o, "boss")));
			if ("all".equals(GameData.str(o, "boss")))
			{
				GROUPS.forEach((id, name) ->
				{
					if (name.equals(group))
					{
						boss.add(id);
					}
				});
			}
			rules.put(group, new Falls(FallKind.valueOf(GameData.str(o, "kind")), Collections.unmodifiableSet(boss)));
		}
		return Collections.unmodifiableMap(rules);
	}

}
