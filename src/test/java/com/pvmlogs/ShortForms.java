package com.pvmlogs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;

/**
 * T-324: the short forms and plain readers only tests called, moved out of the plugin. A short form names the defaults
 * and calls the plugin's own full form; a reader reads the plugin's own
 * fields. No expected damage, chance or roll is worked out here.
 */
final class ShortForms
{
	private static final int NO_REROLL = Integer.MAX_VALUE;

	private ShortForms()
	{
	}

	// ---- The engine ----

	static DamageMoments shapeMoments(CombatCalc.OrdinaryShape shape, double averageMax, double accuracy, int scytheHits,
		int cap)
	{
		return shapeMoments(shape, averageMax, accuracy, scytheHits, cap, true);
	}

	static DamageMoments shapeMoments(CombatCalc.OrdinaryShape shape, double averageMax, double accuracy, int scytheHits,
		int cap, boolean push)
	{
		return shapeMoments(shape, averageMax, accuracy, scytheHits, cap, push, 0);
	}

	static DamageMoments shapeMoments(CombatCalc.OrdinaryShape shape, double averageMax, double accuracy, int scytheHits,
		int cap, boolean push, int shift)
	{
		return CombatCalc.shapeMoments(shape, averageMax, accuracy, scytheHits, cap, push, shift, NO_REROLL, -1, 0);
	}

	static DamageMoments ordinaryMoments(double averageMax, double accuracy, int hits, int cap)
	{
		return ordinaryMoments(averageMax, accuracy, hits, cap, true);
	}

	static DamageMoments ordinaryMoments(double averageMax, double accuracy, int hits, int cap, boolean push)
	{
		return ordinaryMoments(averageMax, accuracy, hits, cap, push, 0);
	}

	static DamageMoments ordinaryMoments(double averageMax, double accuracy, int hits, int cap, boolean push, int shift)
	{
		return CombatCalc.ordinaryMoments(averageMax, accuracy, hits, cap, push, shift, NO_REROLL, -1, 0);
	}

	static DamageMoments withExtraSplat(int meleeMax, double accuracy, int cap, SpecialAttack spec)
	{
		return CombatCalc.withExtraSplat(meleeMax, accuracy, cap, spec, true, 0);
	}

	static DamageMoments specMoments(int[] hitMaxima, double accuracy, double minFraction, int flatMinimum, int cap,
		boolean sharedRoll)
	{
		return CombatCalc.specMoments(hitMaxima, accuracy, minFraction, flatMinimum, cap, sharedRoll, true, 0);
	}

	static boolean isAmmoless(int weapon)
	{
		return CombatCalc.AMMOLESS_BOWS.contains(weapon);
	}

	static DamageMoments onHit(MagicDamage magic, double mitigation, int splatCap, int attackCap)
	{
		return magic.onHit(mitigation, splatCap, attackCap, -1);
	}

	static int attackMaxHit(MagicDamage magic)
	{
		return magic.maxHit() + magic.secondMaxHit();
	}

	static DamageMoments moments(List<BossRules.ModifierRule> mods, int[] maxima, double accuracy, int cap)
	{
		return moments(mods, maxima, accuracy, cap, true);
	}

	static DamageMoments moments(List<BossRules.ModifierRule> mods, int[] maxima, double accuracy, int cap, boolean push)
	{
		return ModifierTracker.moments(mods, maxima, accuracy, cap, push, 0);
	}

	static int damage(List<BossRules.ModifierRule> mods, int rolled, int max, boolean landed)
	{
		return ModifierTracker.damage(mods, rolled, max, landed, 0);
	}

	static int max(List<BossRules.ModifierRule> mods, int max)
	{
		return ModifierTracker.damage(mods, max, max, true, 0);
	}

	static AttackSplats of(int weaponId, boolean special, int targetSize, Spell spell)
	{
		return AttackSplats.of(weaponId, special, targetSize, spell, true);
	}

	static int size(AttackSplats.Delayed delayed)
	{
		return delayed.due.values().stream().mapToInt(List::size).sum();
	}

	static double getAttackRollMultiplier(SpecialAttack spec)
	{
		return (double) spec.attackRollNumerator / spec.attackRollDenominator;
	}

	static Loadout worn(IntFunction<String> namer, ItemContainer equipment)
	{
		return Loadout.worn(namer, equipment, -1);
	}

	static int endTick(TimedBuff buff)
	{
		return buff.up ? buff.endTick : -1;
	}

	static MonsterStatsProvider.Choice choose(List<MonsterStatsProvider.MonsterStats> versions, BossRules.Boss boss,
		int observedMaxHp, int hintHp)
	{
		return MonsterStatsProvider.choose(versions, boss, observedMaxHp, hintHp, false);
	}

	static int aliasFor(int npcId)
	{
		return MonsterStatsProvider.ALIASES.getOrDefault(npcId, -1);
	}

	/** Whether a kill counts for the task, with no master, area name or correction known. */
	static boolean onTask(int count, String taskName, String npcName)
	{
		return SlayerTasks.onTask(count, taskName, npcName, 0, null, java.util.Collections.emptySet());
	}

	static boolean counts(String taskName, String npcName)
	{
		return SlayerTasks.counts(taskName, npcName, false);
	}

	// ---- Drains ----

	static DrainRule.Target target(int defence, int magic, int magicDefence, int attack, int strength, int ranged,
		int defenceFloor, int magicFloor, boolean immune, boolean demon, boolean tekton, boolean godswordDoubled)
	{
		return new DrainRule.Target(defence, magic, magicDefence, attack, strength, ranged, defenceFloor, magicFloor, immune,
			demon, tekton, godswordDoubled, 0);
	}

	static void forget(DrainTracker tracker, int npcIndex)
	{
		tracker.forget(npcIndex, null, 0);
	}

	static DrainTracker.Tracked tracked(DefenceDrain drain, int npcIndex)
	{
		return drain.tracker.tracked(npcIndex);
	}

	static void onThrallSplat(DefenceDrain drain, NPC npc, int tick, int amount)
	{
		drain.tracker.notOwnSplat(npc.getIndex(), tick, amount);
	}

	// ---- Fights ----

	static void recordExpected(Fight fight, int maxHit, double accuracy, double averageHit)
	{
		fight.recordExpected(maxHit, accuracy, averageHit, -1);
	}

	static void recordTickSpent(Fight fight)
	{
		fight.recordTickSpent(false);
	}

	/** The room's start to its end, or to its last activity while it runs. */
	static long durationMillis(Encounter room)
	{
		long last = room.getStartMillis();
		for (Fight f : room.getFights())
		{
			last = Math.max(last, f.getLastActivityMillis());
		}
		return Math.max(0, (room.isEnded() ? room.getEndMillis() : last) - room.getStartMillis());
	}

	static void expected(FightTimeline line, double mean, double damageVariance)
	{
		line.expected(mean, damageVariance, -1, -1);
	}

	static void describeLatest(FightTimeline line, String key, int itemId, Spell spell, FightTimeline.Style style,
		int thrownTick)
	{
		line.describeLatest(key, itemId, spell, style, thrownTick, 0);
	}

	static void markLatestSpecial(FightTimeline line)
	{
		line.markLatestSpecial(null);
	}

	static byte stateAt(FightTimeline line, int i)
	{
		return i >= 0 && i < line.length ? line.states[i] : FightTimeline.NONE;
	}

	static int unattributedDamage(FightTimeline line)
	{
		return (line.pending ? line.pendingAmount : 0) + line.waiting.values().stream().mapToInt(early -> early[0]).sum();
	}

	/** The attack's row as the panel keys it. */
	static String rowKey(FightTimeline.Attack attack)
	{
		return attack.special ? attack.key + " (special)" : attack.key;
	}

	/** The splats no attack holds, as {thrown tick, damage}. */
	static List<int[]> unmatched(FightTimeline line)
	{
		final List<int[]> out = new ArrayList<>();
		line.waiting.forEach((tick, early) ->
		{
			if (early[0] != 0)
			{
				out.add(new int[]{tick, early[0]});
			}
		});
		out.sort(java.util.Comparator.comparingInt(e -> e[0]));
		if (line.pending && line.pendingAmount != 0)
		{
			out.add(new int[]{Integer.MIN_VALUE, line.pendingAmount});
		}
		return out;
	}

	/** Roughly what a timeline holds: its states, and its attacks at 96 bytes each. */
	static long approximateBytes(FightTimeline line)
	{
		return 64 + line.states.length + (long) line.attacks().size() * 96;
	}

	static long approximateBytes(FightTimeline.Store store)
	{
		return store.byFight.values().stream().mapToLong(ShortForms::approximateBytes).sum();
	}

	static PlayerDeath.Outcome outcome(boolean inRaid, Encounter room)
	{
		return PlayerDeath.outcome(inRaid, room, false);
	}

	static int unspentSpecialFor(Iterable<Integer> unspent, int attackOriginTick)
	{
		return PvmPerformancePlugin.unspentSpecialFor(unspent, attackOriginTick, attackOriginTick);
	}

	static int scoringTick(int beforeSwitchTick, boolean fromProjectile, boolean thrownHasFigures, int thrownTick,
		int originTick)
	{
		return PvmPerformancePlugin.scoringTick(beforeSwitchTick, fromProjectile, false, thrownHasFigures, thrownTick,
			originTick);
	}

	static int shotThrownOn(int tick, int paidOnTick, int attackDueTick)
	{
		return PvmPerformancePlugin.shotThrownOn(tick, paidOnTick, attackDueTick, Integer.MIN_VALUE);
	}

	static Fight killMessageFight(Fight lastFinished, Fight current, long now)
	{
		return PvmPerformancePlugin.killMessageFight(lastFinished, current, now, null);
	}

	static void spend(XpLedger ledger, int amount, int tick, boolean certain)
	{
		ledger.spend(amount, tick, certain, -1);
	}

	// ---- The target's health ----

	static void setTableMaxHp(TargetHealth health, int index, int npcId, int maxHp, int tick)
	{
		setTableMaxHp(health, index, npcId, maxHp, tick, false);
	}

	static void setTableMaxHp(TargetHealth health, int index, int npcId, int maxHp, int tick, boolean raidScaled)
	{
		health.setTableMaxHp(index, npcId, maxHp, tick, raidScaled, false);
	}

	static void hud(TargetHealth health, int index, int npcId, int hp, int base, int tick)
	{
		health.hud(index, npcId, hp, base, tick, false);
	}

	static int damageCounted(TargetHealth health, int index)
	{
		final TargetHealth.Entry e = health.byIndex.get(index);
		return e == null ? 0 : e.damage;
	}

	static int healed(TargetHealth health, int index)
	{
		final TargetHealth.Entry e = health.byIndex.get(index);
		return e == null ? 0 : e.healed;
	}

	static int regenerated(TargetHealth health, int index)
	{
		final TargetHealth.Entry e = health.byIndex.get(index);
		return e == null ? 0 : e.regenerated;
	}

	static int unseenDamage(TargetHealth health, int index)
	{
		final TargetHealth.Entry e = health.byIndex.get(index);
		return e == null ? 0 : e.unseen;
	}

	// ---- The party's message ----

	static List<LuckVsSkillUpdate.Row> rows(LuckVsSkillUpdate update)
	{
		return update.w == null ? new ArrayList<>() : update.w;
	}

	// ---- The rules file ----

	/** Every {@code source} the rules file gives {@code rule} ({@code defenceDrain}, {@code roomDamage}), by boss. */
	static java.util.Map<String, List<String>> sources(String rule)
	{
		final java.util.Map<String, List<String>> out = new java.util.LinkedHashMap<>();
		final com.google.gson.JsonObject file = new com.google.gson.Gson().fromJson(new java.io.InputStreamReader(
			BossRules.class.getResourceAsStream("boss-rules.json"), java.nio.charset.StandardCharsets.UTF_8),
			com.google.gson.JsonObject.class);
		for (com.google.gson.JsonElement b : file.getAsJsonArray("bosses"))
		{
			final com.google.gson.JsonElement r = b.getAsJsonObject().get(rule);
			if (r == null)
			{
				continue;
			}
			final List<String> found = new ArrayList<>();
			for (com.google.gson.JsonElement e : r.isJsonArray() ? r.getAsJsonArray() : java.util.Collections.singleton(r))
			{
				final com.google.gson.JsonElement s = e.getAsJsonObject().get("source");
				found.add(s == null ? null : s.getAsString());
			}
			out.put(b.getAsJsonObject().get("name").getAsString(), found);
		}
		return out;
	}
}
