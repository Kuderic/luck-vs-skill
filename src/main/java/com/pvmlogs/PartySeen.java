package com.pvmlogs;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.runelite.client.util.Text;

/**
 * T-209: which party members were in each room's fight. Eric, 2026-11-10: "Is there a way to tell which players are in
 * the fight with me?" after a duo Yama kill in a party of three, whose meter split "others" between both members not
 * running Luck vs Skill, though only one was there.
 *
 * <p><b>One proof: seen.</b> While a fight is open, at its room's first tick and then every
 * {@link PartyShare#INTERVAL_TICKS} ticks (with the party update), the scene's players are matched to the party's
 * members by name. In an instance anywhere in it (whoever is in it is in the fight's instance); in the open world
 * within {@link #OPEN_WORLD_TILES} of the fight's target.
 *
 * <p>T-327: a member's own update for a room of the same name was a second proof, "the stronger" one, and it was no
 * proof: a room's name is its boss's, so two members each on their own Doom of Mokhaiotl, or on any boss in separate
 * instances or worlds, were each shown in the other's fight. A sharing member now needs to be seen like any other
 * ({@link #hasRow}). A third proof was weighed and left out (other players' damage on your targets covering what
 * a member reports, for one who stays out of the scene a whole fight): in master's logs of 2026-12-09 to 12-27, of the
 * 1,141 fights tagged as a raid's with another member in the party, 472 had a member seen and another player's damage
 * on the target. The 36 with that damage and nobody seen: 33 at Araxxor and the Doom of Mokhaiotl (his own instances,
 * with the raid's tag left on; no player in the scene at any of their splats, which were not players') and three of
 * five ticks or fewer, over before the first look.
 * Hence the look at a room's first tick.
 *
 * <p>Names are matched as RuneLite's party and the scene both give them, through {@link Text#toJagexName} (tags off; a
 * non-breaking space, underscore or hyphen read as a space; trimmed) and lower case, as Jagex names are. A member's
 * name as the party has it is read again at each scan, so a name change shows at the next one.
 *
 * <p>Kept with the room (by identity, weakly: a room no one holds goes). Only member ids are kept.
 */
final class PartySeen
{
	/**
	 * The open world's reach around the target. A fight's attacks reach 10 tiles at most (a spell, a crossbow on
	 * long-range), and a member moving about the boss is a few tiles further; past that a player is passing by. Bosses
	 * fought in the open world (the wilderness's, Corporeal's cave, the God Wars rooms) are within this of their target
	 * for the whole fight.
	 */
	static final int OPEN_WORLD_TILES = 15;
	/** How long after a room ends a member's last update for it still counts (the room-end message comes after). */
	final Map<Encounter, Set<Long>> rooms = new WeakHashMap<>();

	/**
	 * T-327: whether a member who shares has a row in the room's fight: one seen at it, and the dev loopback's echo of
	 * your own figures, which has no player in the scene. {@code inFight} is null for a room not looked at.
	 */
	static boolean hasRow(boolean echo, Set<Long> inFight, long memberId)
	{
		return echo || inFight != null && inFight.contains(memberId);
	}

	static String key(String name)
	{
		if (name == null)
		{
			return null;
		}
		String jagex = Text.toJagexName(Text.removeTags(name));
		return jagex == null || jagex.isEmpty() ? null : jagex.toLowerCase(Locale.ENGLISH);
	}

	/** The party's members but you, by {@link #key}: their ids. */
	static Map<String, Long> byKey(Map<Long, String> membersById, long localId)
	{
		Map<String, Long> out = new HashMap<>();
		for (Map.Entry<Long, String> e : membersById.entrySet())
		{
			String k = key(e.getValue());
			if (e.getKey() != localId && k != null)
			{
				out.put(k, e.getKey());
			}
		}
		return out;
	}

	/** Whether a player this far from the target (in tiles) is at the fight: anywhere in an instance. */
	static boolean inReach(boolean instance, int dx, int dy, int plane, int targetPlane)
	{
		return instance || plane == targetPlane && Math.max(Math.abs(dx), Math.abs(dy)) <= OPEN_WORLD_TILES;
	}

	/** A member was seen at the room's fight. */
	/** A member was seen at the room's fight. */
	synchronized void seen(Encounter room, long memberId)
	{
		looked(room).add(memberId);
	}

	/** The members seen at the room's fight; null when none was looked for (not in a party). */
	synchronized Set<Long> inFight(Encounter room)
	{
		Set<Long> seen = rooms.get(room);
		return seen == null ? null : new HashSet<>(seen);
	}

	/** Marks the room as looked at, so a fight in a party where no member was seen reads nobody, not unknown. */
	synchronized Set<Long> looked(Encounter room)
	{
		return rooms.computeIfAbsent(room, r -> new HashSet<>());
	}

	synchronized void clear()
	{
		rooms.clear();
	}
}
