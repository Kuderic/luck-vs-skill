package com.pvmlogs;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The plugin's room and fight lifecycle (T-089), driven event by event the way
 * {@code PvmPerformancePlugin} drives it: startFight's switch (a boss's only,
 * T-239), openEncounterFor's rooms, and closeOnDespawn's and the loot's kills.
 * Each decision is the plugin's own static rule
 * ({@link PvmPerformancePlugin#keepsCountsOnSwitch},
 * {@link PvmPerformancePlugin#roomGoesOnAtDeath},
 * {@link PvmPerformancePlugin#opensRoom}, {@link PvmPerformancePlugin#lootEndsFight},
 * {@link PvmPerformancePlugin#isMonster}, {@link Encounter}); only the glue
 * between them is written again here, as the plugin needs a client.
 *
 * <p>The counts each target has left are kept as the plugin's
 * {@code damageByIndex}: kept on a switch that keeps counts, the dead one's
 * dropped at its death, all of them dropped otherwise.
 */
final class MonsterRunReplay
{
	static final BossRules RULES = BossRules.load(new Gson(), null);

	final List<Encounter> rooms = new ArrayList<>();
	/** The saved fights, newest first, as the plugin keeps its history. */
	final List<Fight> history = new ArrayList<>();
	final Map<Integer, Integer> damageByIndex = new HashMap<>();
	final Map<Integer, String> names = new HashMap<>();
	Encounter room;
	Fight open;
	long now;
	boolean inRaid;
	/** Set by a log replay, which sets {@link #now} from each line's tick: no event moves the clock on its own. */
	boolean clocked;
	/** Fights opened on a monster the player's damage had already reached, and what they had taken by then. */
	int startedHurt;
	int hpCarried;

	/** The clock moves to {@code millis}. */
	MonsterRunReplay at(long millis)
	{
		now = Math.max(now, millis);
		return this;
	}

	/** A fight opens on this NPC: the player attacked or targeted it (startFight). None on a monster (T-239). */
	MonsterRunReplay fight(String name, int npcId, int index, int maxHp)
	{
		tick();
		names.put(index, name);
		if (PvmPerformancePlugin.isMonster(name, npcId, inRaid, RULES))
		{
			return this;
		}
		if (open != null && !open.isEnded())
		{
			finish(false, PvmPerformancePlugin.keepsCountsOnSwitch(room, open, npcId));
		}
		if (damageByIndex.getOrDefault(index, 0) > 0)
		{
			startedHurt++;
			hpCarried += damageByIndex.get(index);
		}
		open = new Fight(name, npcId, index, maxHp, now, null, 0);
		openEncounterFor(open);
		return this;
	}

	/** openEncounterFor. */
	private void openEncounterFor(Fight fight)
	{
		if (!PvmPerformancePlugin.opensRoom(room, fight))
		{
			room.add(fight);
			return;
		}
		end(room);
		room = new Encounter(fight.encounterName(), null, now);
		rooms.add(room);
		room.add(fight);
	}

	/** An attack thrown at the open fight's target, booked (recordAttackMade and the room's noteAttack). */
	MonsterRunReplay attack()
	{
		tick();
		open.recordAttackMade(false);
		room.noteAttack(now);
		return this;
	}

	/** One of the player's splats on the open fight's target. */
	MonsterRunReplay hit(int amount)
	{
		open.recordDamageDealt(amount, now, amount > 0);
		damage(open.getTargetIndex(), amount);
		return this;
	}

	/** The expectation of the attack just thrown (sampleExpected). */
	MonsterRunReplay expect(double average, double variance)
	{
		open.recordExpected(59, 0.84, average, variance);
		return this;
	}

	/** Damage on an NPC that is not the player's weapon - a thrall's, a DoT, another source - counted on what it has left. */
	MonsterRunReplay counted(int index, int amount)
	{
		damageByIndex.merge(index, amount, Integer::sum);
		return this;
	}

	/** The attack's splash on another NPC (recordExtraTarget). */
	MonsterRunReplay splash(String name, int index, int amount)
	{
		names.put(index, name);
		open.recordExtraTarget(amount, now, true, amount > 0);
		damage(index, amount);
		return this;
	}

	private void damage(int index, int amount)
	{
		damageByIndex.merge(index, amount, Integer::sum);
	}

	/** The NPC despawns dead (closeOnDespawn). */
	MonsterRunReplay dies(int index)
	{
		tick();
		if (open == null || open.isEnded() || open.getTargetIndex() != index)
		{
			damageByIndex.remove(index);
			return this;
		}
		lastCounted = damageByIndex.getOrDefault(index, 0);
		finish(true, PvmPerformancePlugin.roomGoesOnAtDeath(room, open, open.getTargetId()));
		return this;
	}

	/** The open fight's target despawns alive: walked out of view (closeOnDespawn). */
	MonsterRunReplay despawns(int index)
	{
		tick();
		if (open != null && !open.isEnded() && open.getTargetIndex() == index)
		{
			finish(false, false);
		}
		return this;
	}

	/**
	 * The NPC changes into another form (handleNpcChanged): into its beaten form,
	 * the fight on it ends a kill (T-091: Araxxor into his corpse), and the room
	 * closes if its death rule counts the fall.
	 */
	MonsterRunReplay becomes(int index, int newId)
	{
		tick();
		if (!EncounterGroup.isDefeated(newId))
		{
			return this;
		}
		if (open != null && !open.isEnded() && (open.getTargetIndex() == index
			|| EncounterGroup.otherFallEndsFight(newId, open.getTargetId())))
		{
			lastCounted = damageByIndex.getOrDefault(index, 0);
			finish(true, false);
		}
		if (room != null && room.closesOnDeathOf(newId, index, true))
		{
			room.end(now);
			final List<Fight> held = room.getFights();
			held.get(held.size() - 1).closeRoom();
		}
		return this;
	}

	/** What the target that fell last had counted on it as its fight closed: what its RECONCILE reads. */
	int lastCounted = -1;

	/** The NPC drops loot (handleNpcLootReceived). */
	MonsterRunReplay loot(int npcId, int index)
	{
		tick();
		if (PvmPerformancePlugin.lootEndsFight(open, npcId, index))
		{
			finish(true, false);
		}
		if (room != null && room.closesOnLootFrom(npcId))
		{
			room.end(now);
			final List<Fight> held = room.getFights();
			held.get(held.size() - 1).closeRoom();
		}
		return this;
	}

	private void finish(boolean died, boolean keepCounts)
	{
		final int index = open.getTargetIndex();
		open.end(died, now);
		if (!keepCounts)
		{
			damageByIndex.clear();
		}
		else if (died)
		{
			damageByIndex.remove(index);
		}
		keep(open);
	}

	private void keep(Fight fight)
	{
		if (fight.getAttempts() > 0)
		{
			history.add(0, fight);
		}
	}

	private void end(Encounter r)
	{
		if (r == null || r.isEnded())
		{
			return;
		}
		r.end(now);
	}

	private void tick()
	{
		if (!clocked)
		{
			now += 600;
		}
	}

	/** The rooms that had anything thrown in them, as the overlay and History would show them. */
	List<Encounter> fought()
	{
		final List<Encounter> out = new ArrayList<>();
		for (Encounter r : rooms)
		{
			if (r.hasAttempts())
			{
				out.add(r);
			}
		}
		return out;
	}
}
