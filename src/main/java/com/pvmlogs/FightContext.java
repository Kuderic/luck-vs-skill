package com.pvmlogs;

/**
 * T-110: what the fight a kill closed learns from the game's messages: the kill count the kill card shows, and the
 * fight's duration. T-245: the rest of the fight's record served the saved history, which edition D doesn't keep.
 */
final class FightContext
{
	/** The game's kill count and fight duration, from its messages, on the fight a kill closed; 0 when none came. */
	int kc;
	int gameDurationTicks;
}
