package com.pvmlogs;

import java.util.*;
import net.runelite.api.gameval.ItemID;

/**
 * How many hitsplats one attack puts on its target (T-017), and an attack's splats as they land ({@link Burst}).
 *
 * <p>From the OSRS Wiki (Multi-hit weapons, the weapons' own pages), read 2026-10-26.
 * <ul>
 * <li>Scythe of vitur: 3 against 3x3 and larger, 2 against 2x2, 1 against 1x1
 * (the arc beside it is other targets).</li>
 * <li>Dual macuahuitl: 2, "spaced 1 game tick apart when attacking monsters";
 * the special, Blood Infusion, likewise 2.</li>
 * <li>Twinflame staff: a second spell "one tick after the first" for elemental
 * spells except Strike and Surge, so bolt, blast and wave.</li>
 * <li>Dark bow: 2 arrows "hitting twice on the same game tick", and 2 on the
 * special.</li>
 * <li>Sulphur blades, glacial temotli, earthbound tecpatl, Torag's hammers: 2
 * on the same tick. Infernal tecpatl: 2; its special, Brand, 4.</li>
 * <li>Tonalztics of Ralos, charged: 2, and 2 on its special. Uncharged: 1.</li>
 * <li>Specials: dragon claws 4, burning claws 3 (two, then the third a tick
 * later: Eric's logs, Vardorvis 2300, 2392, 2730, 4487 and 17:15's 997-998),
 * dragon dagger 2 ("a slight delay between the two hits" on NPCs), abyssal
 * dagger 2, dragon and crystal halberd 2 (twice on targets of two tiles or
 * more, and a 1x1 "may be hit a second time", so 2 for any size), Saradomin
 * sword 2 (the melee hit and its magic hit), magic shortbow 2, webweaver bow 4,
 * dragon knives 2, Dinh's bulwark 2 in multicombat and 1 outside it ("The
 * targeted monster gets hit twice by the attack ... only occur in multicombat
 * areas", wiki, read 2026-10-27; T-032).</li>
 * <li>Everything else: 1.</li>
 * </ul>
 *
 * <p>Left out: Karil's crossbow with its set (a 25% chance of a second hit). The ancient godsword's delayed 25 has
 * its own window: {@link Delayed} (T-037).
 */
final class AttackSplats
{
	/**
	 * Blood Sacrifice (ancient godsword, T-037; wiki, read 2026-10-27): "25
	 * typeless" damage once the target has had "eight ticks (4.8 seconds) to
	 * move at least five tiles away" after a successful hit. Here counted from
	 * the tick the special was booked, its hit's tick.
	 */
	static final int BLOOD_SACRIFICE_TICKS = 8;
	static final int BLOOD_SACRIFICE_DAMAGE = 25;
	/**
	 * How far either side of its due tick the delayed splat is taken. A guess
	 * until a log shows one: the wiki gives the delay, not the tick the client
	 * sees the splat on.
	 */
	static final int DELAYED_WINDOW_TICKS = 1;

	/** The ticks after its hit a special's delayed splat lands, or -1 for a special without one. */
	static int delayedSplatTicks(SpecialAttack special)
	{
		return special == SpecialAttack.ANCIENT_GODSWORD ? BLOOD_SACRIFICE_TICKS : -1;
	}

	/**
	 * Splats a special puts down long after its own (T-037): the ancient
	 * godsword's 25, eight ticks on. It is the special's damage, so it must not
	 * open a burst and book an attack. Pure, so the plugin and the replay tests agree.
	 *
	 * <p>Taken only at its full amount: a delayed hit cut short by the target's
	 * last hitpoints is not recognised (a known gap; the target dies either way).
	 */
	static final class Delayed
	{
		// Per npc index: {due tick, amount, thrown tick} for each delayed splat still to come.
		private final Map<Integer, List<int[]>> due = new HashMap<>();

		void expect(int npcIndex, int dueTick, int amount, int thrownTick)
		{
			due.computeIfAbsent(npcIndex, k -> new ArrayList<>()).add(new int[]{dueTick, amount, thrownTick});
		}

		/**
		 * Claims a splat landing now on this npc as a special's delayed splat, once.
		 *
		 * @return the tick the special was thrown on, or {@code Integer.MIN_VALUE} for none
		 */
		int claim(int npcIndex, int tick, int amount)
		{
			final List<int[]> pending = due.get(npcIndex);
			if (pending == null || amount <= 0)
			{
				return Integer.MIN_VALUE;
			}
			for (Iterator<int[]> it = pending.iterator(); it.hasNext(); )
			{
				final int[] d = it.next();
				if (amount == d[1] && Math.abs(tick - d[0]) <= DELAYED_WINDOW_TICKS)
				{
					it.remove();
					return d[2];
				}
			}
			return Integer.MIN_VALUE;
		}

		/** Forgets those whose window has passed. */
		void prune(int tick)
		{
			due.values().forEach(list -> list.removeIf(d -> tick - d[0] > DELAYED_WINDOW_TICKS));
			due.values().removeIf(List::isEmpty);
		}

		int size()
		{
			int n = 0;
			for (List<int[]> list : due.values())
			{
				n += list.size();
			}
			return n;
		}

		void clear()
		{
			due.clear();
		}
	}

	/** An attack that puts one splat on its target, which is nearly all of them. */
	static final AttackSplats ONE = new AttackSplats(1);

	// T-236: these sets are data/weapons.json.
	private static final String DATA = "weapons.json";
	private static final Set<Integer> SCYTHES = GameData.idSet(DATA, "scythes");
	private static final Set<Integer> MACUAHUITLS = GameData.idSet(DATA, "macuahuitls");
	// Two independently rolled hits on the same tick, every attack.
	private static final Set<Integer> TWO_ON_ONE_TICK = GameData.idSet(DATA, "twoHitsOnOneTick");

	/** All the splats the attack can put on this target. */
	final int count;

	private AttackSplats(int count)
	{
		this.count = count;
	}

	private static AttackSplats upTo(int count)
	{
		return count <= 1 ? ONE : new AttackSplats(count);
	}

	/** Whether this is a scythe of vitur, in any of its forms (T-092: it hits other targets in its arc too). */
	static boolean isScythe(int weaponId)
	{
		return SCYTHES.contains(weaponId);
	}

	static boolean isMacuahuitl(int weaponId)
	{
		return MACUAHUITLS.contains(weaponId);
	}

	/**
	 * Two independently rolled hits that split the max between them, ⌊M/2⌋ and
	 * the rest (wiki, Multi-hit weapons, "45 → 22 + 23"): Torag's hammers, the
	 * sulphur blades, the glacial temotli and both tecpatls (T-032).
	 */
	static boolean splitsMaxInTwo(int weaponId)
	{
		return TWO_ON_ONE_TICK.contains(weaponId) || weaponId == ItemID.INFERNAL_TECPATL;
	}

	/** The splats one attack puts on its target, counting Dinh's bulwark's special at its multicombat most. */
	static AttackSplats of(int weaponId, boolean special, int targetSize, Spell spell)
	{
		return of(weaponId, special, targetSize, spell, true);
	}

	/**
	 * The splats one attack puts on its target.
	 *
	 * @param weaponId   the weapon that threw it
	 * @param special    whether it was the weapon's special
	 * @param targetSize the target's size in tiles, which only the scythe reads
	 * @param spell      the spell cast, or null; only the twinflame staff reads it
	 * @param multi      whether the player is in a multicombat area; only Dinh's bulwark's special reads it
	 */
	static AttackSplats of(int weaponId, boolean special, int targetSize, Spell spell, boolean multi)
	{
		if (SCYTHES.contains(weaponId))
		{
			// The scythe has no special, and its swing is the same whatever is asked.
			return upTo(CombatCalc.scytheHits(targetSize));
		}
		if (MACUAHUITLS.contains(weaponId) || TWO_ON_ONE_TICK.contains(weaponId)
			|| weaponId == ItemID.TONALZTICS_OF_RALOS_CHARGED)
		{
			return upTo(2);
		}
		if (weaponId == ItemID.INFERNAL_TECPATL)
		{
			return upTo(special ? 4 : 2);
		}
		if (weaponId == ItemID.TWINFLAME_STAFF)
		{
			// The same rule as the expected damage's second hit (T-026's Spell.twinflameFiresTwice), so the two cannot drift.
			return upTo(spell != null && spell.twinflameFiresTwice() ? 2 : 1);
		}
		final SpecialAttack weapon = SpecialAttack.forItem(weaponId);
		if (weapon == SpecialAttack.DARK_BOW)
		{
			return upTo(2);
		}
		if (!special || weapon == null)
		{
			return ONE;
		}
		switch (weapon)
		{
			case DRAGON_CLAWS:
			case WEBWEAVER_BOW:
				return upTo(4);
			case BURNING_CLAWS:
				return upTo(3);
			case DRAGON_DAGGER:
			case ABYSSAL_DAGGER:
			case DRAGON_HALBERD:
			case CRYSTAL_HALBERD:
			case SARADOMIN_SWORD:
			case MAGIC_SHORTBOW:
			case DRAGON_KNIFE:
				return upTo(2);
			case DINHS_BULWARK:
				return multi ? upTo(2) : ONE;
			default:
				return ONE;
		}
	}

	/**
	 * The larger of two counts: what either of two weapons
	 * could have put down. Used either side of a switch on the tick an attack
	 * was thrown, so the switch never costs the attack its own splats.
	 */
	static AttackSplats atLeast(AttackSplats a, AttackSplats b)
	{
		if (a == null)
		{
			return b;
		}
		if (b == null)
		{
			return a;
		}
		return a.count >= b.count ? a : b;
	}

	/**
	 * Whether the special energy fell close enough to an attack thrown on this
	 * tick to have been its special. The energy falls on the throw (a traced
	 * burning claws special: the drop on 45, its first splat on 46), but its varp
	 * can arrive late, and a projectile can be seen a tick after it was thrown,
	 * so a tick either side. Never wider: the fastest weapon attacks every two
	 * ticks.
	 */
	static boolean specialNear(Iterable<Integer> energyDrops, int thrownTick)
	{
		for (int drop : energyDrops)
		{
			if (drop >= thrownTick - 1 && drop <= thrownTick + 1)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * One attack's splats on one target as they arrive: how many it can put
	 * down, and how many it has. Pure, so the plugin and the replay tests count
	 * alike.
	 */
	static final class Burst
	{
		private final int thrownTick;
		// The tick the attack was booked as thrown on (T-059): what the timeline knows it by. The same as thrownTick but for
		// a projectile, whose throw is read from its start cycle and whose booking is two ticks before it surfaced.
		private final int bookedTick;
		private final AttackSplats ordinary;
		private final AttackSplats specialSplats;
		private boolean special;
		private int given = 1;
		private int lastTick;

		/**
		 * The attack's first splat, which has just landed.
		 *
		 * @param thrownTick the tick the attack went out on
		 * @param startTick  the tick its first splat landed on: now
		 * @param ordinary   the splats if it was an ordinary attack
		 * @param special    the splats if it was the weapon's special
		 * @param isSpecial  whether it is known to have been the special; it can be
		 *                   marked later, as the energy can fall after its first splat
		 */
		Burst(int thrownTick, int startTick, AttackSplats ordinary, AttackSplats special, boolean isSpecial)
		{
			this(thrownTick, startTick, ordinary, special, isSpecial, thrownTick);
		}

		/** As above, with the tick the attack was booked as thrown on, where that differs. */
		Burst(int thrownTick, int startTick, AttackSplats ordinary, AttackSplats special, boolean isSpecial, int bookedTick)
		{
			this.bookedTick = bookedTick;
			this.thrownTick = thrownTick;
			this.ordinary = ordinary;
			this.specialSplats = special;
			this.special = isSpecial;
			this.lastTick = startTick;
		}

		AttackSplats splats()
		{
			return special ? specialSplats : ordinary;
		}

		void markSpecial()
		{
			special = true;
		}

		boolean isSpecial()
		{
			return special;
		}

		int thrownTick()
		{
			return thrownTick;
		}

		/** The tick the attack was booked as thrown on: its key in the fight's timeline (T-059). */
		int bookedTick()
		{
			return bookedTick;
		}

		int given()
		{
			return given;
		}

		int lastTick()
		{
			return lastTick;
		}

		/** Whether a splat landing now can still be this attack's, on its own tick or the one after. */
		boolean belongsOn(int tick)
		{
			return tick == lastTick || tick == lastTick + 1;
		}

		/** Counts a splat given to the player as this attack's. */
		void give(int tick)
		{
			given++;
			lastTick = tick;
		}
	}
}
