package com.pvmlogs;

import java.util.ArrayList;
import java.util.List;

/**
 * A max-hit check (T-056): one of the player's ordinary hits bigger than the max the plugin expected for that attack.
 * Since T-211 it tells a boss state that can't hold through such a hit (the Hydra's shield).
 *
 * <p>Pairs, per npc and tick, the player's splats with the attack the plugin scored on that tick: a melee blow is scored
 * by its own hitsplat, a projectile when it lands, so the two arrive in either order and are checked at the end of the
 * tick. Only attacks whose max is one splat's are checked: specials and multi-hit weapons are left out
 * ({@code checkable} false).
 */
final class MaxHitCheck
{
	private static final class Scored
	{
		final int npcIndex;
		final int max;
		final boolean checkable;

		Scored(int npcIndex, int max, boolean checkable)
		{
			this.npcIndex = npcIndex;
			this.max = max;
			this.checkable = checkable;
		}
	}

	private final List<Scored> scored = new ArrayList<>(2);
	private final List<int[]> splats = new ArrayList<>(4);
	private int tick = Integer.MIN_VALUE;

	/** T-211: told of each hit over its max: {npc index, the hit, the max}. */
	interface Exceeded
	{
		void exceeded(int npcIndex, int hit, int max);
	}

	private Exceeded onExceeded = (npcIndex, hit, max) -> { };

	/** T-211: who to tell of a hit over its max (a boss state that can't hold through one, the Hydra's shield). */
	void setOnExceeded(Exceeded onExceeded)
	{
		this.onExceeded = onExceeded == null ? (npcIndex, hit, max) -> { } : onExceeded;
	}

	/** One of the player's own splats on an npc (after the thrall's, recoil and delayed specials are set aside). */
	void splat(int npcIndex, int tick, int amount)
	{
		roll(tick);
		splats.add(new int[] {npcIndex, amount});
	}

	/**
	 * An attack scored on this tick against the npc: its expected max, and whether that max is one splat's
	 * ({@code checkable}: not a special, not a multi-hit weapon).
	 */
	void scored(int npcIndex, int tick, int max, boolean checkable)
	{
		roll(tick);
		scored.add(new Scored(npcIndex, max, checkable));
	}

	/** Checks what the tick brought; called once a tick, and on its own when a later tick's first call arrives. */
	void endTick(int now)
	{
		roll(now + 1);
	}

	// Settles the tick held so far once another begins.
	private void roll(int now)
	{
		if (now == tick)
		{
			return;
		}
		for (Scored s : scored)
		{
			if (!s.checkable || s.max <= 0)
			{
				continue;
			}
			for (int[] splat : splats)
			{
				if (splat[0] == s.npcIndex && splat[1] > s.max)
				{
					onExceeded.exceeded(s.npcIndex, splat[1], s.max);
				}
			}
		}
		scored.clear();
		splats.clear();
		tick = now;
	}
}
