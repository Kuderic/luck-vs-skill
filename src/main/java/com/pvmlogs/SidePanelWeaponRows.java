package com.pvmlogs;

import static com.pvmlogs.FightTimeline.*;
import static com.pvmlogs.SidePanelModel.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Damage rows' sums kept between snapshots (T-046), so building them
 * costs the same at minute 10 as at minute 1. An attack can still change for a
 * few ticks after it's booked (its expectation arrives, a splat lands late), so
 * the sums hold the attacks more than {@link #SETTLE_TICKS} behind the scope's
 * last tick, added once each; every build adds the newer ones on top of a copy.
 * The result is what {@link SidePanelModel#weaponRows} gives for the whole list.
 * Client thread only.
 */
final class SidePanelWeaponRows
{
	/** How far behind the last tick an attack is taken as final: 60 s. */
	static final int SETTLE_TICKS = 100;

	Object scope;
	int settledCount;
	Attack lastSettled;
	final Map<String, WeaponRow> settled = new LinkedHashMap<>();
	/** Attacks added up on the last build, for tests: the tail, plus any newly settled. */
	int added;

	/** The rows for {@code view} of the scope {@code scopeKey}: grouped by name shown, in the order first thrown. */
	List<WeaponRow> rows(Object scopeKey, View view)
	{
		added = 0;
		if (view == null)
		{
			reset(null);
			return new ArrayList<>();
		}
		List<Attack> attacks = view.attacks;
		// Another scope, or a list that isn't the one the sums came from (shorter, or another attack where the last
		// settled one was): start over.
		if (!scopeKey.equals(scope) || attacks.size() < settledCount
			|| settledCount > 0 && attacks.get(settledCount - 1) != lastSettled)
		{
			reset(scopeKey);
		}
		int cutoff = view.startTick + view.states.length - 1 - SETTLE_TICKS;
		// T-200: never the latest landed attack or one after it: their ticks change as their cooldown runs.
		int landed = lastLanded(view);
		while (settledCount < attacks.size() && settledCount < landed && attacks.get(settledCount).tick <= cutoff)
		{
			lastSettled = attacks.get(settledCount);
			add(settled, lastSettled, ticks(view, settledCount, landed));
			settledCount++;
			added++;
		}
		Map<String, WeaponRow> rows = new LinkedHashMap<>();
		for (Map.Entry<String, WeaponRow> e : settled.entrySet())
		{
			rows.put(e.getKey(), copy(e.getValue()));
		}
		for (int i = settledCount; i < attacks.size(); i++)
		{
			add(rows, attacks.get(i), ticks(view, i, landed));
			added++;
		}
		return new ArrayList<>(rows.values());
	}

	int added()
	{
		return added;
	}

	void reset(Object scopeKey)
	{
		scope = scopeKey;
		settledCount = 0;
		lastSettled = null;
		settled.clear();
	}

	/**
	 * T-085: the ticks spent on attack {@code i} of {@code view}: its own tick and the cooldown after it, up to the next
	 * attack. Only the ticks the timeline drew as the attack, the special or cooldown count: lost ticks, eating and a
	 * boss's mechanic don't. So a weapon's ticks are its attacks times its speed, and a switch before the cooldown ends
	 * gives the earlier weapon only the ticks it held. Over all the attacks they add up to the time spent attacking.
	 * Ticks are where each attack was booked, which trails the throw by its weapon's lag: switching between weapons of
	 * different lags moves a tick between them.
	 */
	static int ticks(View view, int i)
	{
		return ticks(view, i, lastLanded(view));
	}

	/**
	 * T-200 (Eric: "Exp dps in the side bar is too high on the first few hits of the fight"): {@link #ticks} with the
	 * index of the latest landed attack ({@link #lastLanded}). Every landed attack counts its whole cooldown: the latest,
	 * with no attack after it, its speed ({@link FightTimeline.Attack#speed}) even while its cooldown runs or after the
	 * kill cut it short. An attack after it, thrown but not landed yet, counts none until it lands, as its damage and
	 * expected aren't booked yet. So a rate reads its gear's from the first landed hit, with no sawtooth. An attack whose
	 * speed isn't known (0), or one on an unscored tick, counts as before.
	 */
	static int ticks(View view, int i, int landed)
	{
		if (i > landed)
		{
			return 0;
		}
		int n = heldTicks(view, i);
		Attack a = view.attacks.get(i);
		// T-272: no more than its speed either: slim draws idle as cooldown (T-239), and idle isn't the weapon's.
		if (a.speed > 0)
		{
			return i == view.attacks.size() - 1 && scoredAttack(view, a) ? a.speed : Math.min(n, a.speed);
		}
		return n;
	}

	/** The view's attacks grouped by the name shown and whether it was the special, in the order first thrown. */
	static List<WeaponRow> rows(View view)
	{
		Map<String, WeaponRow> byKey = new LinkedHashMap<>();
		int landed = view == null ? -1 : lastLanded(view);
		for (int i = 0; view != null && i < view.attacks.size(); i++)
		{
			add(byKey, view.attacks.get(i), ticks(view, i, landed));
		}
		return new java.util.ArrayList<>(byKey.values());
	}

	/**
	 * T-200: the panel's rate time's correction on {@code view}: what {@link #ticks} counts for the latest landed attack
	 * and those after it, less what the timeline drew for them; once the fight has {@code ended}, every attack has landed. Added to the scored clock, it gives the time every landed
	 * attack's whole cooldown takes, with the idle, eating and mechanic ticks where they are. 0 with no attack.
	 */
	static int rateTicks(View view, boolean ended)
	{
		if (view == null || view.attacks.isEmpty())
		{
			return 0;
		}
		// After the fight, nothing is still in flight.
		int landed = ended ? view.attacks.size() - 1 : lastLanded(view);
		int d = 0;
		for (int i = Math.max(0, landed); i < view.attacks.size(); i++)
		{
			// T-272: the card's clock keeps the idle ticks the rows cap away.
			int h = heldTicks(view, i);
			d += Math.max(ticks(view, i, landed), i > landed ? 0 : h) - h;
		}
		return d;
	}

	/**
	 * T-200: how long an attack can be thrown and not landed, in ticks: longer than any projectile's flight. An attack
	 * older than this counts as landed even with nothing booked for it (a miss with no expectation, as at a monster with
	 * no stats, or a party member's attacks, which carry none).
	 */
	static final int MAX_FLIGHT = 8;

	/**
	 * T-200: the index of the latest attack that has landed (its expected, a hit or damage booked, or thrown more than
	 * {@link #MAX_FLIGHT} ticks before the view's last tick), or -1.
	 */
	static int lastLanded(View view)
	{
		int last = view.startTick + view.states.length - 1;
		for (int i = view.attacks.size() - 1; i >= 0; i--)
		{
			Attack a = view.attacks.get(i);
			if (a.mean >= 0 || a.hits > 0 || a.damage > 0 || last - a.tick > MAX_FLIGHT)
			{
				return i;
			}
		}
		return -1;
	}

	/** T-200: whether the attack's own tick is drawn as an attack or a special (not on an unscored tick). */
	static boolean scoredAttack(View view, Attack a)
	{
		int k = a.tick - view.startTick;
		return k >= 0 && k < view.states.length && (view.states[k] == ATTACK
			|| view.states[k] == SPECIAL);
	}

	/** T-085's count: the ticks drawn as the attack, the special or cooldown from attack {@code i} to the next. */
	static int heldTicks(View view, int i)
	{
		List<Attack> attacks = view.attacks;
		int from = attacks.get(i).tick - view.startTick;
		int to = Math.min(view.states.length, i + 1 < attacks.size() ? attacks.get(i + 1).tick - view.startTick
			: view.states.length);
		int n = 0;
		for (int k = Math.max(0, from); k < to; k++)
		{
			byte s = view.states[k];
			if (s == ATTACK || s == SPECIAL || s == COOLDOWN)
			{
				n++;
			}
		}
		return n;
	}

	/** One attack into its row with no ticks: for rows read without their view. */
	static void add(Map<String, WeaponRow> rows, Attack a)
	{
		add(rows, a, 0);
	}

	/** One attack into its row, as {@link SidePanelModel#weaponRows} adds it, with the ticks spent on it (T-085). */
	static void add(Map<String, WeaponRow> rows, Attack a, int ticks)
	{
		String label = LedgerRows.attackLabel(a.key);
		String name = label == null ? a.key : label;
		// Grouped by the name shown, not the key booked (T-071): a kill saved before casts were named by the spell alone
		// has "Kodai wand (Ice Barrage)" and "Harmonised nightmare staff (Ice Barrage)", one row of Ice Barrage.
		WeaponRow w = rows.computeIfAbsent(a.special ? name + " (special)" : name,
			k -> new WeaponRow());
		w.name = name;
		w.special = a.special;
		w.attacks++;
		w.damage += a.damage;
		// T-085: the time spent on it, and its details.
		w.ticks += ticks;
		if (a.hits > 0)
		{
			w.landed++;
		}
		if (a.landedChance >= 0)
		{
			w.landedExpected += a.landedChance;
			w.landedKnown++;
		}
		w.maxHit = Math.max(w.maxHit, a.maxHit);
		w.biggest = Math.max(w.biggest, a.biggest);
		if (a.mean >= 0)
		{
			w.expected += a.mean;
			w.expectedKnown = true;
		}
		if (a.itemId >= 0)
		{
			w.itemId = a.itemId;
		}
		if (a.spell != null)
		{
			w.spell = a.spell;
		}
		if (a.style != Style.UNKNOWN)
		{
			w.style = a.style;
		}
	}

	static WeaponRow copy(WeaponRow r)
	{
		WeaponRow c = new WeaponRow();
		c.name = r.name;
		c.special = r.special;
		c.attacks = r.attacks;
		c.damage = r.damage;
		c.expected = r.expected;
		c.expectedKnown = r.expectedKnown;
		c.ticks = r.ticks;
		c.landed = r.landed;
		c.landedExpected = r.landedExpected;
		c.landedKnown = r.landedKnown;
		c.maxHit = r.maxHit;
		c.biggest = r.biggest;
		c.itemId = r.itemId;
		c.spell = r.spell;
		c.style = r.style;
		return c;
	}
}
