package com.pvmlogs;

import java.util.List;
import java.util.function.Predicate;

/**
 * The room's damage on a boss (T-106): a splat that is neither the player's nor
 * another player's. Araxxor's are the Ruptura araxytes' explosions under him and,
 * once enraged, his own cleave on the tiles he stands on (OSRS Wiki,
 * Araxxor/Strategies). The game shows them as another player's damage, type 17,
 * so the plugin read every such kill of Eric's as a group kill.
 *
 * <p><b>Whose it is.</b> A splat the game shows as someone else's is another
 * player's only if another player is there to have dealt it. With no other
 * player in the scene, it is the room's, at any boss. That is the deciding test;
 * the boss's rules ({@code roomDamage} in {@code boss-rules.json}) only name the
 * source in the log. A player attacking from beyond the scene the client loads
 * (about 15 tiles from the local player, past the boss) would be missed and their
 * splats taken as the room's: a guess at how rare that is, not measured.
 */
final class RoomDamage
{
	private RoomDamage()
	{
	}

	/**
	 * T-219: the rule that makes a splat the game shows as another's the room's even with other players there: one marked
	 * {@code evenWithOthers} whose state (if any) is open and whose amounts hold it (or a killing splat capped below them).
	 * T-304: the P3 Warden's skull goes by its states, not by an animation seen first. Null for none.
	 */
	static BossRules.RoomDamageRule mechanicFor(List<BossRules.RoomDamageRule> rules, int amount, int left,
		Predicate<String> open)
	{
		if (rules == null)
		{
			return null;
		}
		for (BossRules.RoomDamageRule r : rules)
		{
			if (r.evenWithOthers && r.amounts != null && r.amounts.length == 2 && (r.state == null || open.test(r.state))
				&& (amount >= r.amounts[0] && amount <= r.amounts[1] || amount < r.amounts[0] && amount > 0 && amount == left))
			{
				return r;
			}
		}
		return null;
	}

	/**
	 * What a splat the game shows as another's is: another player's while one is
	 * there, else the room's. Any other kind is left as it is.
	 *
	 * @param otherPlayers the players in the scene besides the local player
	 */
	static HitsplatKind kindOf(HitsplatKind kind, int otherPlayers)
	{
		return kind == HitsplatKind.OTHER_PLAYER && otherPlayers <= 0 ? HitsplatKind.ROOM : kind;
	}
}
