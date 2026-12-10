package com.pvmlogs;

/**
 * A spell's buff that no varbit carries, kept from its chat messages and its
 * known duration (T-026): Mark of Darkness and Charge. The buff-bar varbits named
 * for them ({@code BUFF_MARK_OF_DARKNESS_DISABLED}, {@code BUFF_CHARGE_SPELL_DISABLED})
 * only say whether the bar shows them.
 *
 * <p>Up from the cast message; refreshed by a recast; down on the fade message.
 * The duration is the fallback for a fade the client never showed: once the
 * expected end is a few ticks past with no message, it is taken as down. A
 * warning message, where the spell has one, corrects the end. Not seen since the
 * plugin started or since the last login, it is assumed down.
 *
 * <p>Plain bookkeeping on the client thread, tested on its own.
 */
final class TimedBuff
{
	/** How long past its expected end a buff with no fade message is still believed. */
	static final int GRACE_TICKS = 3;

	private boolean up;
	private int endTick = -1;

	boolean isUp()
	{
		return up;
	}

	int endTick()
	{
		return up ? endTick : -1;
	}

	/** Cast (or recast) on this tick, lasting this many ticks. */
	void cast(int tick, int durationTicks)
	{
		warned(tick, durationTicks);
	}

	/** A warning that it ends in this many ticks: the end it gives beats the estimate, and with no cast seen it was up. */
	void warned(int tick, int ticksLeft)
	{
		up = true;
		endTick = tick + ticksLeft;
	}

	/** The fade message, or a login, a hop or the plugin starting: down until seen again. */
	void faded()
	{
		up = false;
	}

	/** Each tick: down once the expected end is well past with no fade seen. True when that took it down. */
	boolean tick(int tick)
	{
		if (!up || tick <= endTick + GRACE_TICKS)
		{
			return false;
		}
		up = false;
		return true;
	}
}
