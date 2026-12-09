package com.pvmlogs;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * T-238 (edition D): the History tab is gone; what's left of its figures is what the plugin and the replay tests still
 * read: the saved fights' rooms ({@link #allRooms}, by {@link LedgerHistory#rooms}, the overlay's own rule), whether a
 * room was a kill or a death, a room's first start, and a saved room as the Fight tab's input ({@link #savedKill}).
 * T-240 decides the rest.
 */
final class SidePanelHistory
{

	private SidePanelHistory()
	{
	}

	/** The boss version's name for a room of this full HP, or null; {@link SidePanelModel#versionName} in the client. */
	interface Versions
	{
		Versions NONE = (room, maxHp) -> null;

		String name(Encounter room, int maxHp);

		/** T-044: the attack names the boss rules call avoidable at this room's boss; empty without rules. */
		default java.util.Set<String> avoidable(Encounter room)
		{
			return Collections.emptySet();
		}

		/** T-142: whether the room's boss rolls magic defence off its Defence (boss-rules.json); false without rules. */
		default boolean magicUsesDefence(Encounter room)
		{
			return false;
		}
	}

	// ---- rooms ----

	/**
	 * Every room in the history, newest first: each name's rooms from
	 * {@link LedgerHistory#rooms}, merged by their start.
	 */
	static List<Encounter> allRooms(List<Fight> history)
	{
		final Set<String> names = new LinkedHashSet<>();
		for (Fight f : history)
		{
			names.add(f.encounterName());
		}
		final List<Encounter> rooms = new ArrayList<>();
		for (String name : names)
		{
			rooms.addAll(LedgerHistory.rooms(history, name));
		}
		rooms.sort(Comparator.comparingLong(Encounter::getStartMillis).reversed());
		return rooms;
	}

	/**
	 * Whether a rebuilt room was a kill: the loot closed a grouped boss's room,
	 * or an ungrouped target died. One of a boss's parts dying is not the kill
	 * (the Sire's respiratory systems): the same test {@link LedgerHistory#counts}
	 * makes, without its build and raid filters, as old kills are still kills.
	 */
	static boolean isKill(Encounter room)
	{
		// T-095: the overlay's own test (T-094), so the two agree: a run of monsters (T-089) is a kill once it has
		// closed with a kill in it.
		return LedgerHistory.isKill(room);
	}

	static long endMillis(Encounter room)
	{
		long end = room.getEndMillis();
		for (Fight f : room.getFights())
		{
			end = Math.max(end, f.getEndMillis());
		}
		return end;
	}

	// ---- all bosses ----

	// ---- T-102: Bosses and Monsters ----

	/**
	 * T-102: the room ended because the player died (T-100's {@code roomEnd = "died"} on its last fight), so it reads
	 * {@code (died)} where a room that isn't a kill reads {@code (ended)}. A room left ({@code "left"}) keeps {@code
	 * (ended)}.
	 */
	static boolean died(Encounter room)
	{
		if (room == null)
		{
			return false;
		}
		for (Fight f : room.getFights())
		{
			if (DIED.equals(f.getRoomEnd()))
			{
				return true;
			}
		}
		return false;
	}

	/** T-100's word for a room the player died in. */
	static final String DIED = "died";

	// ---- the boss card ----

	// ---- the kills list ----

	// ---- T-190: History's top as progress, from T-187's record ----

	// ---- the saved kill view ----

	/**
	 * A saved room as the Fight tab's after-fight input (spec 3.2, state 11).
	 * Kills from before this RuneLite session ({@code sessionStart}) get the
	 * "later" card in the damage rows' place; this session's keep the Now rows
	 * until T-036 adds charts.
	 */
	static SidePanelModel.Input savedKill(List<Fight> history, Encounter room, long sessionStart, long now, ZoneId zone,
		Versions names)
	{
		return savedKill(history, room, sessionStart, now, zone, names, null);
	}

	/**
	 * {@code view}: the room's timeline from this session (T-036), for its damage
	 * rows, chart and strip; null while it's being fetched. An empty one (charts
	 * off, or the fights dropped past the store's cap) gets a card saying so.
	 */
	static SidePanelModel.Input savedKill(List<Fight> history, Encounter room, long sessionStart, long now, ZoneId zone,
		Versions names, FightTimeline.View view)
	{
		return savedKill(history, room, sessionStart, now, zone, names, view, null);
	}

	/**
	 * T-099: {@code partViews}, the timelines of the room's boss parts and adds ({@link SidePanelModel#parts}), in that
	 * order, for the Damage card's switch; null while they're fetched, or for a room without one.
	 */
	static SidePanelModel.Input savedKill(List<Fight> history, Encounter room, long sessionStart, long now, ZoneId zone,
		Versions names, FightTimeline.View view, FightTimeline.View[] partViews)
	{
		final SidePanelModel.Input in = new SidePanelModel.Input();
		in.kind = SidePanelModel.Kind.ROOM;
		SidePanelModel.fillRoom(in, room);
		in.saved = true;
		in.ended = true;
		in.killed = isKill(room);
		if (in.run)
		{
			in.runSeconds = SidePanelModel.savedRunSeconds(room);
		}
		in.endMillis = endMillis(room);
		in.warning = room.getStatsWarning();
		in.now = now;
		in.zone = zone;
		in.version = names == null ? null : names.name(room, in.maxHp);
		in.avoidableAttacks = names == null ? Collections.emptySet() : names.avoidable(room);
		if (view != null && view.states.length > 0)
		{
			in.view = view;
			if (in.bossOnly != null && partViews != null)
			{
				in.bossOnly.view = partViews[0];
				in.addsOnly.view = partViews[1];
			}
		}
		return in;
	}

	// ---- the trip ----

	/** T-123: when a room began, by its first fight: a live room can be opened a moment before its fight. */
	static long firstStart(Encounter room)
	{
		long first = Long.MAX_VALUE;
		for (Fight f : room.getFights())
		{
			first = Math.min(first, f.getStartMillis());
		}
		return first == Long.MAX_VALUE ? room.getStartMillis() : first;
	}

}
