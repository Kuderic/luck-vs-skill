package com.pvmlogs;

import java.util.Collection;
import net.runelite.api.Actor;
import net.runelite.api.ActorSpotAnim;

/**
 * T-317, part 2: what a client shows around the Soulflame horn's Entice, written to the debug log so the signal an
 * enticed player's own plugin could key on can be named from a log, not guessed.
 *
 * <p>The horn's user is enticed by their own horn (OSRS Wiki, Soulflame horn), so the user's client sees whatever an
 * enticed client sees. From the Entice's tick to {@link #TICKS} after it (the effect lasts 10, and what ends it is
 * part of the signal) the plugin logs, each line opening {@code ENTICE WATCH +n}: every varbit and varp that changes,
 * the graphics of every player whose graphics change (the horn's user and the players it reached alike, so a graphic
 * that is the same on both shows), the user's own animations, and the game's messages with no sender. Nothing is
 * scored from any of it.
 *
 * <p>Since part 2's rules ({@link Enticed}) the watch also opens when the player is enticed by someone else, when a
 * horn is blown near them and not taken as reaching them, and when their own horn shows with no energy spent: its
 * first line then has that tick's messages too, since those are what the enticed side has not yet been seen to get.
 */
final class EnticeWatch
{
	/** The effect's 10 ticks and two more, to see what ends it. */
	static final int TICKS = 12;
	/** As many changes of one tick as are kept for the Entice's own line: the ones before the energy fell. */
	static final int KEPT = 60;
	/** As many of one tick's messages as are kept for a watch that opens at the tick's end. */
	static final int MESSAGES_KEPT = 8;

	/** The tick of the Entice watched. */
	final int tick;

	EnticeWatch(int tick)
	{
		this.tick = tick;
	}

	/** Whether {@code now} is inside the watch: the Entice's tick to {@link #TICKS} after it. */
	boolean open(int now)
	{
		return now >= tick && now - tick <= TICKS;
	}

	/** One line of the watch: how many ticks after the Entice, and what was seen. */
	String line(int now, String what)
	{
		return String.format("ENTICE WATCH +%d: %s", now - tick, what);
	}

	/** A varbit's or a varp's change, as the watch writes it: the event's varbit id is -1 for a varp. */
	static String change(int varbitId, int varpId, int value)
	{
		return varbitId != -1 ? "varbit " + varbitId + " -> " + value : "varp " + varpId + " -> " + value;
	}

	/**
	 * The changes of one tick, as {@link #change} writes each: three ints a change (varbit id, varp id, value), the
	 * first {@link #KEPT} of the {@code seen} that happened. "nothing" for none.
	 */
	static String changes(int[] kept, int seen)
	{
		final StringBuilder out = new StringBuilder();
		for (int i = 0; kept != null && i < Math.min(seen, kept.length / 3); i++)
		{
			out.append(i == 0 ? "" : ", ").append(change(kept[i * 3], kept[i * 3 + 1], kept[i * 3 + 2]));
		}
		if (kept != null && seen > kept.length / 3)
		{
			out.append(" and ").append(seen - kept.length / 3).append(" more");
		}
		return out.length() == 0 ? "nothing" : out.toString();
	}

	/** An actor's graphics by id, or "none". */
	static String graphics(Actor actor)
	{
		final StringBuilder ids = new StringBuilder();
		if (actor != null && actor.getSpotAnims() != null)
		{
			for (ActorSpotAnim spot : actor.getSpotAnims())
			{
				ids.append(ids.length() == 0 ? "" : ", ").append(spot.getId());
			}
		}
		return ids.length() == 0 ? "none" : ids.toString();
	}

	/**
	 * A game message with every player's name in view taken out, the watcher's own included: the log names no player.
	 * A name the message doesn't hold changes nothing.
	 */
	static String withoutNames(String message, Collection<String> names)
	{
		String out = message == null ? "" : message;
		for (String name : names)
		{
			if (name != null && !name.isEmpty())
			{
				// The game writes a name's spaces as no-break spaces in some messages.
				out = out.replace(name, "<a player>").replace(name.replace(' ', '\u00a0'), "<a player>");
			}
		}
		return out;
	}
}
