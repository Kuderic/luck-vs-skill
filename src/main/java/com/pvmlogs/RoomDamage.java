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
	/** T-131: the source of room damage no rule names, in {@code Fight.roomDamageBySource}. */
	static final String OTHER = "other";

	private RoomDamage()
	{
	}

	/**
	 * T-131: the rule a room splat is booked under, for Details' rows: of the rules whose state (if any) is open, the one
	 * whose amounts hold it; with none holding it, of those it fits as a killing splat capped at what the boss had left,
	 * the one with the smallest least (the smallest hit that could have been capped). In Eric's 10:35 log
	 * ({@code pvm-debug-20261031-103506}, [2170]) a 6 with 6 left, enraged, fits the explosion and his cleave; it came
	 * on his cleave's 4 ticks ([2158], [2162], [2166]) just after its animation, so the cleave. Null for none.
	 */
	static BossRules.RoomDamageRule ruleFor(List<BossRules.RoomDamageRule> rules, int amount, int left,
		Predicate<String> open)
	{
		if (rules == null)
		{
			return null;
		}
		BossRules.RoomDamageRule capped = null;
		for (BossRules.RoomDamageRule r : rules)
		{
			if (r.amounts == null || r.amounts.length != 2 || r.state != null && !open.test(r.state))
			{
				continue;
			}
			if (amount >= r.amounts[0] && amount <= r.amounts[1])
			{
				return r;
			}
			if (amount < r.amounts[0] && amount > 0 && amount == left
				&& (capped == null || r.amounts[0] < capped.amounts[0]))
			{
				capped = r;
			}
		}
		return capped;
	}

	/**
	 * T-219: the rule that makes a splat the game shows as another's the room's even with other players there: one marked
	 * {@code evenWithOthers} whose state (if any) is open, whose amounts hold it (or a killing splat capped below them), and,
	 * with {@code afterBossAnim}, that lands {@code ticksAfterAnim} after the boss last started that animation. Null for
	 * none.
	 *
	 * @param ticksSince ticks since the boss last started an animation, or a negative number for not since the fight began
	 */
	static BossRules.RoomDamageRule mechanicFor(List<BossRules.RoomDamageRule> rules, int amount, int left,
		Predicate<String> open, java.util.function.IntUnaryOperator ticksSince)
	{
		if (rules == null)
		{
			return null;
		}
		for (BossRules.RoomDamageRule r : rules)
		{
			if (!r.evenWithOthers || r.amounts == null || r.amounts.length != 2 || r.state != null && !open.test(r.state))
			{
				continue;
			}
			boolean inRange = amount >= r.amounts[0] && amount <= r.amounts[1];
			boolean cappedKill = amount < r.amounts[0] && amount > 0 && amount == left;
			if (!inRange && !cappedKill)
			{
				continue;
			}
			if (r.afterBossAnim != null)
			{
				int since = ticksSince.applyAsInt(r.afterBossAnim);
				int lo = r.ticksAfterAnim != null && r.ticksAfterAnim.length == 2 ? r.ticksAfterAnim[0] : 0;
				int hi = r.ticksAfterAnim != null && r.ticksAfterAnim.length == 2 ? r.ticksAfterAnim[1] : 0;
				if (since < lo || since > hi)
				{
					continue;
				}
			}
			return r;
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
