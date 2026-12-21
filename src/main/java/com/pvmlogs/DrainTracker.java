package com.pvmlogs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.runelite.client.plugins.specialcounter.SpecialWeapon;

/**
 * Each target's stats as the specials thrown at it leave them (T-049). Pure: the
 * plugin's glue ({@link DefenceDrain}) feeds it what the client shows, so every
 * rule below is under test.
 *
 * <p><b>Which splat is the special's.</b> The way RuneLite's special attack counter
 * matches them (core {@code SpecialCounterPlugin}, 1.13.4): the special is aimed at
 * the player's target when the energy falls, and its splat is due a fixed number of
 * ticks later, the weapon's {@code getHitDelay} for the distance. Only the player's
 * own ({@code isMine()}) splats on that target, on that tick, are candidates. On one
 * tick they arrive in the order delayed hits, thrall, vengeance, instant hits
 * (RuneLite PR #20377), so a projectile special's is the first of them and a melee
 * special's the last: a thrall's splat, a recoil, or an earlier attack's late splat
 * on the same tick is never taken. Burn, poison and the rest are not
 * {@code isMine()} and never reach here. The Tonalztics of ralos throws two glaives
 * and is the first two. The elder maul's splat lands two ticks late, so like
 * RuneLite this takes its hit or miss from the hitpoints experience on the tick it
 * was thrown: only hit or miss matters to it.
 *
 * <p><b>Regeneration.</b> Drained levels come back a level at a time, at the
 * target's {@code regenTicks}: see {@link #regenerate}.
 *
 * <p><b>Party.</b> Other members' specials come from RuneLite's
 * {@code SpecialCounterUpdate}, already resolved by their own counter; the glue
 * drops the player's own, which come back as party messages too.
 *
 * <p>T-254: only the stats are kept. The events, the first special to reach a target (T-149) and the specials seen by
 * players outside the party (T-147) served the outcome shift and the Defence card, which edition D drops.
 */
final class DrainTracker
{
	/**
	 * How long a boss's drained stats wait for the actor that replaces it (Kephri's
	 * shield, The Fractured Archive's phases): the game swaps them within a tick,
	 * and a new kill takes far longer to spawn.
	 */
	static final int CARRY_TICKS = 5;

	/** One target's tracked stats. */
	static final class Tracked
	{
		final int npcIndex;
		final int npcId;
		final String name;
		final DrainRule.Target target;
		DrainRule.State state;
		/** The tick its next level comes back on; -1 until it is first drained, or where it never regenerates. */
		int nextRegenTick = -1;
		/** The index of the first actor these stats were tracked on, where a boss's actor was replaced since. */
		final int originIndex;

		Tracked(int npcIndex, int npcId, String name, DrainRule.Target target)
		{
			this(npcIndex, npcId, name, target, DrainRule.State.of(target), npcIndex);
		}

		private Tracked(int npcIndex, int npcId, String name, DrainRule.Target target, DrainRule.State state,
			int originIndex)
		{
			this.npcIndex = npcIndex;
			this.npcId = npcId;
			this.name = name;
			this.target = target;
			this.state = state;
			this.originIndex = originIndex;
		}

		/** The same stats on another actor or form: its regeneration goes with it. */
		Tracked moved(int index, int id, String newName, DrainRule.Target newTarget, DrainRule.State newState)
		{
			Tracked t = new Tracked(index, id, newName == null ? name : newName, newTarget, newState,
				originIndex);
			t.nextRegenTick = nextRegenTick;
			return t;
		}

		boolean drained()
		{
			return !state.equals(DrainRule.State.of(target));
		}
	}

	private static final class Throw
	{
		final int thrownTick;
		final SpecialWeapon weapon;
		final int npcIndex;
		final int npcId;
		final String name;
		final int dueTick;
		final DrainRule.Target target;
		final List<Integer> splats = new ArrayList<>(2);
		/** T-143: whether hitpoints experience came on the tick it was thrown: it dealt damage. */
		final boolean hpXpGiven;
		/** T-160: booked as a splash (T-145: no experience since its throw), so it drains nothing whatever lands. */
		boolean splashBooked;
		/** T-264: thrown by a player outside the RuneLite party, decided by others' splats, not the player's. */
		final boolean seen;

		Throw(int thrownTick, SpecialWeapon weapon, int npcIndex, int npcId, String name, int dueTick,
			DrainRule.Target target, boolean hpXpGiven, boolean seen)
		{
			this.seen = seen;
			this.thrownTick = thrownTick;
			this.weapon = weapon;
			this.npcIndex = npcIndex;
			this.npcId = npcId;
			this.name = name;
			this.dueTick = dueTick;
			this.target = target;
			this.hpXpGiven = hpXpGiven;
		}
	}

	private final Map<Integer, Tracked> targets = new HashMap<>();
	/** Drained stats of a boss whose actor despawned, waiting for the one that replaces it, by boss. */
	private final Map<String, Tracked> carried = new HashMap<>();
	private final Map<String, Integer> carriedTick = new HashMap<>();
	private final List<Throw> pending = new ArrayList<>(4);

	/**
	 * The player's own special went out on {@code thrownTick}, aimed at this target,
	 * its splat due on {@code dueTick}.
	 *
	 * @param target    the target's levels and floors, or null where nothing is known of its stats
	 * @param hpXpGiven whether hitpoints experience came on the tick it was thrown: the elder maul's hit
	 */
	void ownThrow(int thrownTick, SpecialWeapon weapon, int npcIndex, int npcId, String name, int dueTick,
		DrainRule.Target target, boolean hpXpGiven)
	{
		if (!DrainRule.drains(weapon))
		{
			return;
		}
		if (npcIndex < 0)
		{
			return;
		}
		if (target == null)
		{
			return;
		}
		if (weapon == SpecialWeapon.ELDER_MAUL)
		{
			apply(ensure(npcIndex, npcId, name, target), weapon, dueTick, hpXpGiven ? 1 : 0, hpXpGiven);
			return;
		}
		pending.add(new Throw(thrownTick, weapon, npcIndex, npcId, name, dueTick, target, hpXpGiven, false));
	}

	/**
	 * T-264: a draining special by a player outside the RuneLite party, seen from their animation with the weapon in
	 * hand, aimed at the npc; its splat is due {@code dueTick}, among others' splats ({@link #othersSplat}).
	 */
	void seenThrow(int thrownTick, SpecialWeapon weapon, int npcIndex, int npcId, String name, int dueTick,
		DrainRule.Target target, boolean member)
	{
		if (target != null && npcIndex >= 0)
		{
			// T-291: a party member's is marked in hpXpGiven, which a seen throw has no use for.
			pending.add(new Throw(thrownTick, weapon, npcIndex, npcId, name, dueTick, target, member, true));
		}
	}

	/** T-264: another player's splat on an npc: a candidate for a seen special due there on this tick. */
	void othersSplat(int npcIndex, int tick, int amount)
	{
		for (Throw t : pending)
		{
			if (t.seen && t.npcIndex == npcIndex && t.dueTick == tick)
			{
				t.splats.add(Math.max(0, amount));
			}
		}
	}

	/**
	 * T-143: whether a special whose splat never came missed, rather than went unmatched: the Eye of ayak's Soul Rend
	 * with no hitpoints experience on the tick it was thrown. Its attack pays experience only for the damage it deals
	 * (OSRS Wiki, Powered staff: "The built-in spells give no base experience and grants the player 2 Magic experience
	 * per damage dealt"; Splashing: "As no damage is dealt to your target, splashing will not give you any Hitpoints
	 * experience"), so none on its tick says it dealt none. In Eric's logs (2026-10-31, 18:30 and 19:06) all five Soul
	 * Rends read "no matching splat" had no experience on their tick and no splat on Yama. Whether a splash shows a
	 * hitsplat isn't sourced, and doesn't matter here. Every other special keeps its no-splat skip.
	 */
	static boolean splashed(SpecialWeapon weapon, boolean hpXpGiven)
	{
		return weapon == SpecialWeapon.EYE_OF_AYAK && !hpXpGiven;
	}

	/** One of the player's own splats on an npc: a candidate for any special due there on this tick. */
	void ownSplat(int npcIndex, int tick, int amount)
	{
		for (int i = 0; i < pending.size(); i++)
		{
			Throw t = pending.get(i);
			if (!t.seen && t.npcIndex == npcIndex && t.dueTick == tick)
			{
				t.splats.add(Math.max(0, amount));
			}
		}
	}

	/**
	 * T-160: one of the splats {@link #ownSplat} took that wasn't the player's after all: the thrall's (judged so, or
	 * re-judged within its tick). Taken back from any special due there on this tick. In Eric's duo Yama of 2026-11-02, a
	 * Soul Rend that splashed on 16972 drained on the thrall's 3 at its landing tick ([16977]: "hit 3 (landed) ...
	 * reduced by 22 -> 25"), and another on the thrall's 1 ([17332]). Every splat of the player's isMine() reaches
	 * ownSplat before the thrall is weighed, so it is taken back here.
	 */
	void notOwnSplat(int npcIndex, int tick, int amount)
	{
		for (Throw t : pending)
		{
			if (!t.seen && t.npcIndex == npcIndex && t.dueTick == tick)
			{
				t.splats.remove(Integer.valueOf(Math.max(0, amount)));
			}
		}
	}

	/**
	 * T-160: the player's special thrown on {@code thrownTick} at this npc was booked as a splash (T-145): no experience
	 * on its tick or after, so it dealt nothing. Whatever lands on its due tick is someone else's; it drains nothing.
	 */
	void ownSplashed(int npcIndex, int thrownTick)
	{
		for (Throw t : pending)
		{
			// Within a tick: the energy can fall a tick before the attack (T-145).
			if (!t.seen && t.npcIndex == npcIndex && Math.abs(t.thrownTick - thrownTick) <= 1)
			{
				t.splashBooked = true;
			}
		}
	}

	/** Once a tick, after its splats: the specials due now are resolved, and those overdue given up on. */
	void tick(int now)
	{
		for (Iterator<Throw> it = pending.iterator(); it.hasNext(); )
		{
			Throw t = it.next();
			// T-291: a party member's seen special waits 3 ticks past its splat for their counter to send it (master's T-147
			// grace); an outsider's has no counter to wait for.
			if (now < t.dueTick + (t.seen && t.hpXpGiven ? 3 : 0))
			{
				continue;
			}
			boolean twoGlaives = t.weapon == SpecialWeapon.TONALZTICS_OF_RALOS;
			if (now == t.dueTick && (twoGlaives ? t.splats.size() < 2 : t.splats.isEmpty()))
			{
				// RuneLite waits the tick out too: the splats can be late to arrive.
				continue;
			}
			it.remove();
			// T-160: or booked as one, whatever landed on its tick (another's splat, the thrall's).
			if (t.splashBooked || t.splats.isEmpty() && splashed(t.weapon, t.hpXpGiven))
			{
				// T-143: a Soul Rend that splashed: it dealt nothing, so it reduces nothing. A miss, not a skip.
				apply(ensure(t.npcIndex, t.npcId, t.name, t.target), t.weapon, now, 0, false);
				continue;
			}
			// T-264: of several others' splats, which was a seen special's can't be told: only a warhammer's whose splats all
			// hit or all missed is known (its drain is set by its landing alone; a godsword's by its damage).
			if (t.splats.isEmpty() || twoGlaives && t.splats.size() < 2 || t.seen && t.splats.size() > 1
				&& (t.weapon != SpecialWeapon.DRAGON_WARHAMMER || t.splats.contains(0) && Collections.max(t.splats) > 0))
			{
				// No matching splat: nothing is known of it, so it drains nothing.
				ensure(t.npcIndex, t.npcId, t.name, t.target);
				continue;
			}
			int hit;
			if (twoGlaives)
			{
				hit = (t.splats.get(0) > 0 ? 1 : 0) + (t.splats.get(1) > 0 ? 1 : 0);
			}
			else
			{
				boolean delayed = t.weapon.getHitDelay(1) > 1;
				hit = t.splats.get(delayed ? 0 : t.splats.size() - 1);
			}
			apply(ensure(t.npcIndex, t.npcId, t.name, t.target), t.weapon, now, hit, hit > 0);
		}
		regenerate(now);
		if (!carried.isEmpty())
		{
			expireCarried(now);
		}
	}

	/**
	 * Drained levels come back one at a time, every {@code regenTicks} (wiki,
	 * Temporary skill drain). The game's timer for an npc is not visible, so this
	 * one starts at the first drain: a level may come back up to one interval
	 * later here than in the game. O(targets drained), a handful.
	 */
	private void regenerate(int now)
	{
		for (Tracked t : targets.values())
		{
			if (t.nextRegenTick < 0 || now < t.nextRegenTick)
			{
				continue;
			}
			t.nextRegenTick += t.target.regenTicks;
			t.state = DrainRule.regenerate(t.state, t.target);
		}
	}

	/** A party member's special, as their counter resolved it. */
	void partyDrain(int tick, SpecialWeapon weapon, int hit, int npcIndex, int npcId, String name,
		DrainRule.Target target)
	{
		if (!DrainRule.drains(weapon))
		{
			return;
		}
		if (target == null)
		{
			return;
		}
		// T-291: a member's special seen from their animation and still waiting is this one: counted once, as sent.
		pending.removeIf(t -> t.seen && t.hpXpGiven && t.npcIndex == npcIndex && t.weapon == weapon);
		apply(ensure(npcIndex, npcId, name, target), weapon, tick, hit, hit > 0);
	}

	/** The target's stats come back to its base: a new phase, Sotetseg's maze. */
	void reset(int npcIndex)
	{
		Tracked t = targets.get(npcIndex);
		if (t != null)
		{
			reset(t, t.npcId, t.name, t.target);
		}
	}

	/**
	 * The npc changed form. Where its rules restore its stats on the new form
	 * ({@code restores}), they start again from the new form's base; otherwise the
	 * drains carry over (Zulrah, the Kalphite Queen, Araxxor's enrage), measured
	 * against the new form's levels.
	 */
	void changed(int npcIndex, int npcId, String name, DrainRule.Target target, boolean restores)
	{
		Tracked t = targets.get(npcIndex);
		if (t == null || target == null)
		{
			return;
		}
		if (restores)
		{
			reset(t, npcId, name, target);
			return;
		}
		targets.put(npcIndex, t.moved(npcIndex, npcId, name, target, within(t.state, t.target, target)));
	}

	private void reset(Tracked t, int npcId, String name, DrainRule.Target target)
	{
		targets.put(t.npcIndex, t.moved(t.npcIndex, npcId, name, target, DrainRule.State.of(target)));
	}

	// Drained levels carried onto a form with other levels: none above its base, none below its floors. T-141: the Eye of
	// ayak's reduction carries whole, onto the new form's bonus (the wiki: "This also applies to Zulrah"). T-228: what is
	// carried is what was taken off, not the level left: Vorkath wakes through npc 8058, whose table entry is the quest's
	// (Defence 164), into his own 214, and the old form's undrained 164 carried as the level read as 50 drained. His
	// shots were scored at Defence 164: a chance of 0.84 where 214 gives 0.80 (Eric's log of 2026-12-01).
	static DrainRule.State within(DrainRule.State s, DrainRule.Target from, DrainRule.Target t)
	{
		return new DrainRule.State(clamp(t.defence - (from.defence - s.defence), t.defenceFloor, t.defence),
			clamp(t.magic - (from.magic - s.magic), t.magicFloor, t.magic),
			t.magicDefence - DrainRule.magicDefenceReduction(s, from), carried(s.attack, from.attack, t.attack),
			carried(s.strength, from.strength, t.strength), carried(s.ranged, from.ranged, t.ranged));
	}

	// T-228: a level less what was taken off it on the old form, no lower than 0 and no higher than the new form's base.
	private static int carried(int level, int fromBase, int toBase)
	{
		return clamp(toBase - Math.max(0, fromBase - level), 0, toBase);
	}

	private static int clamp(int v, int lo, int hi)
	{
		return Math.max(lo, Math.min(hi, v));
	}

	/** Whether any boss's drained stats are waiting for the actor that replaces it. */
	boolean hasCarried()
	{
		return !carried.isEmpty();
	}

	/** Whether stats are waiting under this key. */
	boolean isCarried(String key)
	{
		return key != null && carried.containsKey(key);
	}

	/**
	 * A new actor of a boss whose stats were waiting ({@link #forget} with a key):
	 * they move onto it, or, where it is the form that restores them
	 * ({@code restores}, Kephri's last phase), start again from its base.
	 */
	void adopt(String key, int npcIndex, int npcId, String name, DrainRule.Target target, boolean restores)
	{
		Tracked old = carried.remove(key);
		carriedTick.remove(key);
		if (old == null || target == null || targets.containsKey(npcIndex))
		{
			return;
		}
		Tracked t = old.moved(npcIndex, npcId, name, target, restores ? DrainRule.State.of(target)
			: within(old.state, old.target, target));
		targets.put(npcIndex, t);
	}

	/**
	 * The same target came back under another index (T-088: the Giant Mole after
	 * a trip away): its drained stats go with it, regenerated through the gap as
	 * they would have been.
	 */
	void move(int fromIndex, int toIndex)
	{
		Tracked old = targets.remove(fromIndex);
		if (old == null || fromIndex == toIndex)
		{
			if (old != null)
			{
				targets.put(fromIndex, old);
			}
			return;
		}
		targets.put(toIndex, old.moved(toIndex, old.npcId, old.name, old.target, old.state));
	}

	/** Drops waiting stats no actor took up in time. */
	void expireCarried(int now)
	{
		for (Iterator<Map.Entry<String, Integer>> it = carriedTick.entrySet().iterator(); it.hasNext(); )
		{
			Map.Entry<String, Integer> e = it.next();
			if (now - e.getValue() > CARRY_TICKS)
			{
				it.remove();
				carried.remove(e.getKey());
			}
		}
	}

	private void apply(Tracked t, SpecialWeapon weapon, int landedTick, int hit, boolean landed)
	{
		DrainRule.Result r = DrainRule.apply(t.state, weapon, hit, landed, t.target);
		if (r.changed(t.state))
		{
			t.state = r.after;
			if (t.nextRegenTick < 0 && t.target.regenTicks > 0)
			{
				t.nextRegenTick = landedTick + t.target.regenTicks;
			}
		}
	}

	private Tracked ensure(int npcIndex, int npcId, String name, DrainRule.Target target)
	{
		Tracked t = targets.get(npcIndex);
		if (t == null || t.npcId != npcId && !t.drained())
		{
			t = new Tracked(npcIndex, npcId, name, target);
			targets.put(npcIndex, t);
		}
		return t;
	}

	/** The target's tracked stats, or null where nothing has been thrown at it. */
	Tracked tracked(int npcIndex)
	{
		return targets.get(npcIndex);
	}

	/** The npc died or left: its stats go with it, as the game's do, and anything still due on it is dropped. */
	void forget(int npcIndex)
	{
		forget(npcIndex, null, 0);
	}

	/**
	 * As {@link #forget(int)}, but a boss whose actor the game replaces mid-fight
	 * ({@code carryKey} not null) keeps its drained stats for {@link #CARRY_TICKS}
	 * for the next actor to {@link #adopt}.
	 */
	void forget(int npcIndex, String carryKey, int tick)
	{
		Tracked gone = targets.remove(npcIndex);
		if (carryKey != null && gone != null && gone.drained())
		{
			carried.put(carryKey, gone);
			carriedTick.put(carryKey, tick);
		}
		for (Iterator<Throw> it = pending.iterator(); it.hasNext(); )
		{
			Throw t = it.next();
			if (t.npcIndex == npcIndex)
			{
				it.remove();
			}
		}
	}

	void clear()
	{
		targets.clear();
		pending.clear();
		carried.clear();
		carriedTick.clear();
	}

	/** Specials still waiting for their splat. */
	int pendingCount()
	{
		return pending.size();
	}

	// The stats tracked on this index, or on the actor that has since replaced it. Package-private for the tests' record
	// (T-244: DrainRecords).
	Tracked find(int npcIndex)
	{
		Tracked t = targets.get(npcIndex);
		if (t != null)
		{
			return t;
		}
		for (Tracked other : targets.values())
		{
			if (other.originIndex == npcIndex)
			{
				return other;
			}
		}
		for (Tracked other : carried.values())
		{
			if (other.originIndex == npcIndex || other.npcIndex == npcIndex)
			{
				return other;
			}
		}
		return null;
	}

}
