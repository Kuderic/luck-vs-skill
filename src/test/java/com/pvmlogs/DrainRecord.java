package com.pvmlogs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A fight's defence drains (T-049): the target's Defence and Magic at the start and the end, its base and floor, the
 * player's own specials thrown and landed per weapon, the party's drains, and every drain on the way. T-244: the
 * per-stat and per-source values (T-141) are gone with the Defence card, and the plugin no longer keeps the rest: this
 * is the tests' copy, built by {@link DrainRecords}.
 */
final class DrainRecord
{
	boolean immune;
	int defenceBase;
	int defenceFloor;
	int magicBase;
	int magicFloor;
	int magicDefenceBase;
	int defenceStart;
	int defenceEnd;
	int magicStart;
	int magicEnd;
	int magicDefenceStart;
	int magicDefenceEnd;
	/** The player's own specials by RuneLite's weapon name: {thrown, landed}. Only draining specials. */
	Map<String, int[]> specs = new LinkedHashMap<>();
	/** Drains by other party members, as their special attack counters sent them. */
	int partyDrains;
	List<DrainEvent> events = new ArrayList<>();
}
