package com.pvmlogs;

import net.runelite.api.Actor;
import net.runelite.api.ActorSpotAnim;

/**
 * T-317, part 2: how a client tells that its player was enticed by someone else's Soulflame horn.
 *
 * <p>The horn's Entice reaches up to three other players within three tiles of its user, and an enticed player's next
 * melee attack within 10 ticks always lands (OSRS Wiki, Soulflame horn). The enticed player's own client is told of it
 * by nothing the plugin had been reading: no energy of theirs falls. What it shows was named from Eric's duo Tombs
 * raid of 2026-12-27 (master {@code 85686fe}, {@code pvm-debug-20261227-225314.log}, the {@code ENTICE WATCH} lines
 * of his five Entices, read on his PC):
 * <ul>
 * <li>the horn's user: animation {@link #HORN_ANIMATION} and graphic {@link #HORN_GRAPHIC}, 5 of 5;</li>
 * <li>the player it reached: graphic {@link #ENTICED_GRAPHIC}, 4 of 5, on the Entice's tick. The fifth ([2655]): the
 * partner threw a dragon warhammer's special on that tick and showed its graphic (1292) alone, though the horn's user
 * was charged for one player;</li>
 * <li>no varbit and no varp.</li>
 * </ul>
 * That was seen from the horn's side. What the enticed player's own client is told (a message, most of all) is not
 * yet in any log: the watch now opens on these signals too, to find out.
 *
 * <p>Two rules follow, {@link By#GRAPHIC} and {@link By#HORN}; see each.
 */
final class Enticed
{
	/** The horn's user's animation as they blow it. */
	static final int HORN_ANIMATION = 12158;
	/** The graphic on the horn's user. */
	static final int HORN_GRAPHIC = 3282;
	/** The graphic on each player the Entice reached. */
	static final int ENTICED_GRAPHIC = 3283;
	/** The Entice's reach from its user, in tiles. */
	static final int REACH_TILES = 3;
	/** As many other players as one Entice reaches. */
	static final int REACHES = 3;

	/** Which rule says the player was enticed by someone else on a tick. */
	enum By
	{
		/** Not enticed, as far as can be told. */
		NOBODY,
		/**
		 * Graphic {@link #ENTICED_GRAPHIC} went up on the player. The game puts it on a player it enticed, so nothing is
		 * guessed here.
		 */
		GRAPHIC,
		/**
		 * The graphic didn't show, but a horn was blown within its reach of the player, and it had no more players in
		 * reach than it can reach: so it reached this one. For the tick a graphic of the player's own (a special's)
		 * stands where the Entice's would. One case in the logs ([2655] above, seen from the horn's side); a rule from
		 * one case, kept narrow.
		 */
		HORN
	}

	private Enticed()
	{
	}

	/** The actor's graphic of this id, or null. */
	static ActorSpotAnim graphic(Actor actor, int id)
	{
		if (actor != null && actor.getSpotAnims() != null)
		{
			for (ActorSpotAnim spot : actor.getSpotAnims())
			{
				if (spot.getId() == id)
				{
					return spot;
				}
			}
		}
		return null;
	}

	/** Whether the actor shows a horn being blown: its animation with its graphic. */
	static boolean hornBlown(Actor actor)
	{
		return actor != null && actor.getAnimation() == HORN_ANIMATION && graphic(actor, HORN_GRAPHIC) != null;
	}

	/**
	 * Which rule, if either, says the player was enticed by another's horn on a tick.
	 *
	 * <p>The horn's rule is left out when more than {@link #REACHES} other players stand in the horn's reach: it then
	 * reaches some of them and not others, and nothing on this client says which. There a miss would be scored as an
	 * attack that could not miss, which is worse than a landed hit read as a little lucky; so in a group that size
	 * only the graphic counts.
	 *
	 * @param graphicOnMe whether the enticed graphic went up on the player this tick
	 * @param tilesToHorn the tiles from the player to the nearest horn blown this tick by another, or a number over
	 * {@link #REACH_TILES} for none
	 * @param othersInItsReach the players within that horn's reach of its user, the user left out and this player
	 * counted
	 */
	static By by(boolean graphicOnMe, int tilesToHorn, int othersInItsReach)
	{
		if (graphicOnMe)
		{
			return By.GRAPHIC;
		}
		return tilesToHorn <= REACH_TILES && othersInItsReach <= REACHES ? By.HORN : By.NOBODY;
	}
}
