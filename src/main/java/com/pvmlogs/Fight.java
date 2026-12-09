package com.pvmlogs;

import lombok.Getter;

/**
 * One fight against one NPC: the measured side from observed facts - damage from
 * {@code hitsplat.isMine()} splats, hits vs zeros, damage taken, duration -
 * alongside the expected side sampled from the combat model once per attack.
 */
@Getter
class Fight
{
	private final String targetName;
	// The room or boss this fight is a part of, or null if it stands alone. A monster's fight (T-089) is grouped under its
	// own name, so a run of them is one room: set once, as the fight opens.
	private String groupName;
	// T-089: this is a fight on a monster rather than a boss, in a room of every monster of its kind fought back to back,
	// and the monsters of that kind that died to the player's damage while it was open, the ones a splash killed included.
	// False and 0 on a fight saved before, which then stands alone as it always did.
	private boolean monsterRoom;
	private int kills;
	// Overrides the group name where the room alone is too coarse to compare against itself - Olm's phases. Null unless
	// set.
	private String encounterLabel;
	// Stored the wrong way round on purpose: deserialisation fills fields without running initialisers, so a fight from an
	// older history file gets false, which has to mean the ordinary case.
	private final boolean unscored;
	// The raid this was fought in and which run of it, so the history reads back as raids without a second file. Null and
	// 0 outside a raid, which is what an older history file reads as.
	private final String raidName;
	private final int raidId;
	private final int targetId;
	private int targetIndex;
	// The NPC's full hitpoints, or -1 if unknown; used to classify bosses. From the version of the monster data in use when
	// the fight opened (RuneLite's NPCManager knows nothing of Vardorvis or the Chambers), corrected at the end from the
	// boss health bar where the game drew one.
	private int maxHp;
	private final long startMillis;

	private long lastActivityMillis;
	/**
	 * The game tick this fight opened on. Not persisted for any purpose beyond
	 * the session it was recorded in: it exists to say whether an attack booked
	 * now was thrown before this fight existed, which is a question only the
	 * live client asks.
	 */
	private int startTick;
	private int damageDealt;
	// Our thrall's damage on this fight's npcs (issue #1). Real damage, so it takes the target's health down, but none of
	// it is the player's: it is kept out of damage dealt, the hits and everything they feed.
	private int thrallDamage;
	// T-204: the player's own cannon's damage on this fight's npcs. Like the thrall's: real damage, in the kill's count, but
	// no attack of the player's threw it, so it is kept out of damage dealt, the hits, luck and skill.
	private int cannonDamage;
	// Damage the player reflected onto this fight's target: a recoil ring's and vengeance's (T-017 Part B). Real damage
	// that takes the target's health down, but no attack threw it, so it is kept out of damage dealt, the hits and the
	// attacks, like the thrall's. Luck-neutral: nothing expects it and nothing marks it down.
	private int reflectDamage;
	// Damage over time on this fight's target: burn (burning claws), poison, venom, bleed. The splat names no owner, so
	// solo it is the player's and in a group it may be anyone's; either way it is kept out of damage dealt and the hits,
	// which are the weapon's, and shown on its own.
	private int dotDamage;
	// T-062: dotDamage and dotTaken by kind (HitsplatKind.typeName: burn, poison, venom, bleed). Null until there is any,
	// which is what a fight saved before T-062 reads as: its totals then show as one DoT line (DotKinds).
	private java.util.Map<String, Integer> dotDamageByKind;
	private java.util.Map<String, Integer> dotTakenByKind;
	// What the target healed while it was being fought, from its heal splats.
	private int healed;
	// Other players' hits on the target, which take its health down and are nobody's business here beyond that.
	private int othersDamage;
	// T-106: the room's damage on the target, a mechanic's or its own (Araxxor's Ruptura explosions and enraged cleave):
	// shown as another player's with no other player there. Takes its health down like others' damage and isn't the
	// player's; not another player's either, so the solo tests stay solo. 0 on a fight saved before, whose room damage
	// is in othersDamage.
	private int roomDamage;
	// T-131: roomDamage by the roomDamage rule that named each splat (RoomDamage.ruleFor), "other" for none. Optional:
	// null on a fight saved before, which Details shows as one "room dmg" total.
	private java.util.Map<String, Integer> roomDamageBySource;
	// T-132: the player was in a RuneLite party at some tick of this fight, so the side panel's label reads "party"
	// rather than "solo" or "group". Being in a party isn't fighting together: "kills like this" still go by othersDamage
	// (LedgerHistory.Like). False on a fight saved before.
	private boolean inParty;
	// Why this fight's expected side should not be trusted, or null: the target's stats carried a warning, or the attacks
	// that landed were too far from the expected count to be luck. See StatsCheck.
	private String statsWarning;

	/**
	 * Why this fight's expected side should not be trusted, or null. T-227: a boss the plugin can't score (Zalcano) says
	 * so in every fight on her, those saved before T-227 included, so History, the records and CALIBRATION leave them out.
	 */
	String getStatsWarning()
	{
		final String notScored = EncounterGroup.notScored(targetId);
		return notScored != null ? notScored : statsWarning;
	}
	// What the player took (T-018). damageTaken is hitpoints lost to hits only: before T-018 it was every splat on the
	// player, heals and prayer drains included, and fights saved then keep that total. Damage over time on the player
	// is beside it, not in it. All of these read 0 on a fight from an older history.
	private int damageTaken;
	private int dotTaken;
	// Hit splats on the player, 0s included, and the largest of them.
	private int hitsTaken;
	private int biggestHitTaken;
	// T-076: the part of hitsTaken that were 0s (a miss, or a hit the prayer blocked). 0 on a fight from before T-076,
	// whose hitsTaken stays its one number.
	private int missedHitsTaken;
	// The part of damageTaken taken with no protection prayer up, by the server's varbits (not recorded since T-239).
	private int damageTakenUnprotected;
	// What the hits on the player were, at a boss whose rules describe its attacks (T-041, boss-rules.json schema 3): the
	// rules' version, the avoidable part of the damage taken (off prayer, only what the prayer would have stopped), HP by
	// attack, the eating ticks the avoidable hits cost by the hitpoints replay, and the eating line it used with where that
	// came from. Set once, as the fight ends. A fight with no such rules, and every fight saved before T-041, has version 0,
	// and the getters below read -1 (unknown) for it, as they do for every fight still running: nothing about boss attacks
	// is readable live (Jagex's guidelines).
	private int attackRulesVersion;
	private int damageTakenAvoidable;
	private java.util.Map<String, Integer> damageTakenByAttack;
	private double avoidableEatingTicks;
	// One attempt per attack thrown, and a hit for each attack that landed anything. accuracy = hits / attempts.
	private int attempts;
	private int hits;
	// Attacks that went out and never resolved, because the target died or changed form while they were still in the air.
	// See recordAttackNulled.
	private int nulled;
	private boolean ended;
	private boolean targetDied;
	// Whether this fight is the last of its room: the one the boss's loot dropped on. Not targetDied, which a Hueycoatl
	// sets several times on the way down.
	private boolean closedRoom;
	// T-100: why the room this fight closed ended without its kill: "died" (the player died) or "left" (the boss left
	// alive and a fresh one came, a hop, a logout). Null when it closed on the kill, and on a fight saved before T-100,
	// which only ever closed on one. A boundary either way, so History rebuilds the same rooms as were shown live.
	private String roomEnd;
	// T-110, R1: the build, weapons, setup, context and mechanic windows, as one nested object an upload could copy. Null
	// in an older history file, and on a fight that never got to its first attack.
	private FightContext context;
	private long endMillis;
	// T-088: the time away from this target on trips the player came back from, which the kill's time leaves out.
	private long awayMillis;

	// Sampled once per attack rather than snapshotted once for the fight: with a spec weapon swapped in partway the mean
	// is the actual blend wielded, which no single snapshot could represent.
	private double sumExpectedMaxHit;
	private int expectedMaxHitSamples;
	private double sumExpectedAccuracy;
	// The chance each attack lands a NON-ZERO splat, summed over the same attacks, with the sum of p(1-p) beside it: the
	// mean and variance of the landed count, which StatsCheck tests the actual hits against. Since T-151 it is the
	// accuracy itself: a player's successful 0 is pushed up to 1 (landedChance).
	private double sumExpectedLanded;
	private double sumExpectedLandedVariance;
	private double sumExpectedAverageHit;
	// Accuracy and average hit need target data, so they can be missing while the max hit is known, and are counted
	// separately.
	private int expectedTargetSamples;
	// The variance of each attack's damage, from the distribution its average came from, summed over the same attacks
	// (T-028), and how many carried one. A fight saved before T-028 has none, so its spread is unknown rather than nought:
	// see damageVariance().
	private double sumExpectedDamageVariance;
	private int expectedVarianceSamples;
	// T-050: what averaging the expected damage over the player's own draining specials' outcomes adds to the sums above
	// (both 0 until a special has branched them), and what the drains were worth: the attacks' expectation as made less
	// with nothing drained, realized and averaged. drainValueKnown is false on fights saved before T-050 and where nothing
	// could be drained (an immune boss, no stats).
	private double outcomeExpectedShift;
	private double outcomeVarianceShift;
	private boolean drainValueKnown;
	private double drainValueDamage;
	private double drainValueExpected;

	// What the attacks were set up to deal, against what they would have set up properly. The ratio prices each slip in
	// damage rather than counting alike.
	private int attacksMade;
	private int attacksPrayed;
	private int attacksPotted;
	// Attacks thrown with nothing better available to switch into. The gap to attacksMade is the number that missed at
	// least one switch.
	private int attacksSwitched;
	private double sumActualSetup;
	private double sumIdealSetup;
	// How much of the full boost each attack's stats held, summed with the number of attacks it was read for (T-010).
	// attacksPotted stays beside it: a fight saved before these existed reads back with no samples, and falls back to the
	// count.
	private double sumBoostShare;
	private int boostSamples;
	// What the missing boost and the missed switches cost, in expected damage, summed over the same attacks as the two
	// setup sums. Both are parts of sumIdealSetup - sumActualSetup; the prayer is the rest.
	private double sumBoostCost;
	private double sumSwitchCost;
	// Attacks made with any stat the style rolls on below its base: drained, or brewed down (T-015). Additive, so a fight
	// saved before it loads with none.
	private int attacksDrained;

	// Ticks the weapon was off cooldown with no attack made, against those elapsed since the first attack. Eating is
	// separated out because it is a choice with a known cost.
	// Npcs reached, not attacks thrown: one per attack for the one it was aimed at, plus one for each other npc it
	// caught. The two are the same number until an AoE weapon comes out.
	private int targets;

	private int ticksLostEating;
	private int ticksLostOther;
	// Idle ticks a boss's mechanic forced, inside its allowance (T-074): neutral, like eating, but not lost either. Counted
	// in combatTicks, so the uptime leaves them out as it leaves eating out. Additive: a fight saved before has none.
	private int ticksMechanics;
	// T-191: of those, the stall a strategy calls for (Cerberus held above 400 hp until her 7th or 14th attack), moved out
	// of the lost ticks once the fight has ended, never while it runs. Additive: a fight saved before has none.
	private int ticksStall;
	private int combatTicks;
	private boolean attacking;
	// This session's attack-by-attack and tick-by-tick record (T-035), fed from the methods below where each counts, so
	// its sums are the fight's. Transient: never saved, null for a fight read from history or with recording off.
	private transient FightTimeline timeline;
	// T-213: the tick the fight's first throw is known on, booked or not: see noteThrowKnown. Never saved: a saved fight
	// is over.
	private transient int firstThrowTick = Integer.MIN_VALUE;
	/** T-172: the Wardens' phase 2 in its parts (poise, core, passed on); null for any other fight and older records. */
	private WardensPhase2 wardensP2;

	// The tick this target became attackable, and how long it took to be

	Fight(String targetName, int targetId, int targetIndex, int maxHp, long now,
		RaidType raid, int raidId)
	{
		this.targetName = targetName == null ? "NPC" : targetName;
		this.groupName = EncounterGroup.of(targetId);
		this.unscored = EncounterGroup.isUnscored(targetId);
		this.raidName = raid == null ? null : raid.getDisplayName();
		this.raidId = raid == null ? 0 : raidId;
		this.targetId = targetId;
		this.targetIndex = targetIndex;
		this.maxHp = maxHp;
		this.startMillis = now;
		this.lastActivityMillis = now;
	}

	/**
	 * A fight on a monster, not a boss (T-089): grouped under the monster's
	 * name, so every fight on its kind fought back to back is one room. Not for a
	 * fight already in a group.
	 */
	void groupAsMonster()
	{
		if (groupName == null)
		{
			groupName = targetName;
			monsterRoom = true;
		}
	}

	/**
	 * Whether this fight's damage counts towards its room. An unscored fight
	 * still spends time and loses ticks; it just does not speak for how well the
	 * player was hitting.
	 */
	boolean isScored()
	{
		return !unscored;
	}

	/** The room or boss this belongs to, falling back to the target's own name. */
	String encounterName()
	{
		if (encounterLabel != null)
		{
			return encounterLabel;
		}
		return groupName == null ? getTargetName() : groupName;
	}

	void setEncounterLabel(String label)
	{
		this.encounterLabel = label;
	}

	/**
	 * Damage from one hitsplat. {@code landedAttack} says whether this is the
	 * one that makes its attack count as landed - the first of a burst to deal
	 * anything - since a claw special's four splats are one attack.
	 */
	void recordDamageDealt(int amount, long now, boolean landedAttack)
	{
		damageDealt += amount;
		if (landedAttack)
		{
			hits++;
		}
		lastActivityMillis = now;
		if (timeline != null)
		{
			timeline.damage(amount, landedAttack);
		}
	}

	/**
	 * Takes back a splat counted as the player's that turned out to be the
	 * thrall's, within the tick it landed (see the plugin's same-tick re-judging).
	 */
	void revokeDamageDealt(int amount, boolean hit)
	{
		final int before = damageDealt;
		final boolean hitTaken = hit && hits > 0;
		damageDealt = Math.max(0, damageDealt - amount);
		if (hitTaken)
		{
			hits--;
		}
		if (timeline != null)
		{
			timeline.revoked(before - damageDealt, hitTaken);
		}
	}

	/** This session's timeline (T-035), or null. Set by {@link FightTimeline.Store}. */
	void setTimeline(FightTimeline timeline)
	{
		this.timeline = timeline;
	}

	/** A splat our thrall landed. Counted on its own and nowhere else - see thrallDamage. */
	void recordThrallDamage(int amount)
	{
		thrallDamage += amount;
	}

	/** T-204: a splat of the player's cannon. Counted on its own and nowhere else - see cannonDamage. */
	void recordCannonDamage(int amount)
	{
		cannonDamage += Math.max(0, amount);
	}

	/** A recoil or vengeance splat on the target. See reflectDamage. */
	void recordReflectDamage(int amount)
	{
		reflectDamage += Math.max(0, amount);
	}

	/** A burn, poison, venom or bleed splat on the target, its kind unknown. See dotDamage. */
	void recordDotDamage(int amount)
	{
		dotDamage += Math.max(0, amount);
	}

	/** A burn, poison, venom or bleed splat on the target, by its hitsplat type (T-062). See dotDamage. */
	void recordDotDamage(int amount, int type)
	{
		recordDotDamage(amount);
		dotDamageByKind = DotKinds.add(dotDamageByKind, HitsplatKind.typeName(type), amount);
	}

	/** dotDamage by kind (T-062); empty on a fight saved before T-062. */
	java.util.Map<String, Integer> getDotDamageByKind()
	{
		return dotDamageByKind == null ? java.util.Collections.emptyMap()
			: java.util.Collections.unmodifiableMap(dotDamageByKind);
	}

	/** dotTaken by kind (T-062); empty on a fight saved before T-062. */
	java.util.Map<String, Integer> getDotTakenByKind()
	{
		return dotTakenByKind == null ? java.util.Collections.emptyMap()
			: java.util.Collections.unmodifiableMap(dotTakenByKind);
	}

	/** A heal splat on the target. */
	void recordHeal(int amount)
	{
		healed += Math.max(0, amount);
	}

	/** T-132: the player is in a RuneLite party this tick. */
	void markInParty()
	{
		inParty = true;
	}

	/** Another player's hit on the target. */
	void recordOthersDamage(int amount)
	{
		othersDamage += Math.max(0, amount);
	}

	/** The room's damage on the target (T-106). See roomDamage. */
	void recordRoomDamage(int amount)
	{
		recordRoomDamage(amount, null);
	}

	/** T-131: under the roomDamage rule that named it, by its name; null for none ({@link RoomDamage#OTHER}). */
	void recordRoomDamage(int amount, String source)
	{
		final int d = Math.max(0, amount);
		if (d == 0)
		{
			return;
		}
		roomDamage += d;
		if (roomDamageBySource == null)
		{
			roomDamageBySource = new java.util.LinkedHashMap<>();
		}
		roomDamageBySource.merge(source == null ? RoomDamage.OTHER : source, d, Integer::sum);
	}

	/**
	 * T-153: the core's damage passed on fivefold to a Warden whose core is out: her hitpoints, but not an attack's
	 * damage (that is the splat on the core). For RECONCILE only; not saved.
	 */
	void recordPassedOn(int amount)
	{
		// T-172: saved, as phase 2's third part: what the core did to her, not scored again.
		wardensP2().passedOn += Math.max(0, amount);
	}

	/**
	 * T-219: another player's core damage, passed on to the Warden five times over (wiki, Core), as their splat on her shows
	 * it (Eric's 11-11 duo: 25 of 25 such splats multiples of 5, only while her core was out). Their hit on the core, a
	 * fifth of it, is what goes into others' damage, the units the player's own core hits count in (T-172). Not scored.
	 */
	void recordOthersCore(int passedOnAmount)
	{
		recordOthersDamage(Math.max(0, passedOnAmount) / 5);
	}

	/** T-172: the Wardens' phase 2 in its parts, or null for any other fight (and a record saved before T-172). */
	WardensPhase2 getWardensP2()
	{
		return wardensP2;
	}

	private WardensPhase2 wardensP2()
	{
		if (wardensP2 == null)
		{
			wardensP2 = new WardensPhase2();
		}
		return wardensP2;
	}

	/**
	 * T-172: the player's damage on one of phase 2's npcs, to its part: on the warden with her core in, the poise; on the
	 * core, the core. Nothing for any other npc, nor for the passed-on (see {@link #recordPassedOn}).
	 */
	void recordWardensDamage(int npcId, int amount)
	{
		final WardensPhase2.Kind kind = WardensPhase2.kindOf(npcId);
		if (kind != null && amount > 0)
		{
			wardensP2().part(kind).damage += amount;
		}
	}

	/**
	 * T-172: an attack scored against one of phase 2's npcs, to its part: its expected damage and variance, as booked into
	 * the fight. Against the warden with her core out, the core's (the attack is on the core, scored by the core's rule).
	 */
	void recordWardensExpected(int npcId, double mean, double variance)
	{
		final WardensPhase2.Kind kind = WardensPhase2.kindOf(npcId);
		if (kind == null || mean < 0)
		{
			return;
		}
		final WardensPhase2.Part part = wardensP2().part(kind);
		part.expected += mean;
		part.variance += Math.max(0, variance);
		part.attacks++;
	}

	/**
	 * The chance an attack puts a non-zero splat on the target: its accuracy. T-151: OSRS Wiki, Successful hit, read
	 * 2026-11-03: "If the roll is from a player, then 0s are pushed up to 1", since 29 May 2024 ("Successful hits of 0
	 * from a player will now be pushed up to 1", Project Rebalance: Combat Changes). So every successful roll shows.
	 * This took the 1 in (max + 1) zeros a roll used to have off, which put Eric's expected landings ~2.4% low on every
	 * boss: Araxxor's +4.9σ over 720 fights was +1.8σ against the plain accuracy.
	 */
	static double landedChance(double accuracy, int maxHit)
	{
		return Math.max(0, Math.min(1, accuracy));
	}

	/** The full hitpoints the game showed for the target, where that beats the table's. Ignored when not positive. */
	void noteMaxHp(int hitpoints)
	{
		if (hitpoints > 0)
		{
			maxHp = hitpoints;
		}
	}

	/** Adds a reason not to trust this fight's expected side, once each. */
	void addStatsWarning(String warning)
	{
		if (warning == null || warning.isEmpty() || (statsWarning != null && statsWarning.contains(warning)))
		{
			return;
		}
		statsWarning = statsWarning == null ? warning : statsWarning + "; " + warning;
	}

	/** A magic splash on the target: an attack that landed nothing. */
	void recordSplash(long now)
	{
		lastActivityMillis = now;
	}

	/**
	 * A hit on the player during this fight: an attack's damage or its 0 (see
	 * {@link HitsplatKind#onPlayer}). Like the player's own damage, it keeps the
	 * fight open.
	 *
	 * @param unprotected whether no protection prayer was up as it landed
	 */
	void recordHitTaken(int amount, boolean unprotected, long now)
	{
		final int hit = Math.max(0, amount);
		damageTaken += hit;
		hitsTaken++;
		if (hit == 0)
		{
			missedHitsTaken++;
		}
		biggestHitTaken = Math.max(biggestHitTaken, hit);
		if (unprotected)
		{
			damageTakenUnprotected += hit;
		}
		touch(now);
	}

	/** A hit taken with no word on the prayer, so it is not counted as unprotected. See recordHitTaken. */
	void recordDamageTaken(int amount, long now)
	{
		recordHitTaken(amount, false, now);
	}

	/** Poison, venom, burn or bleed on the player during this fight. Kept out of damageTaken; keeps the fight open. */
	void recordDotTaken(int amount, long now)
	{
		dotTaken += Math.max(0, amount);
		touch(now);
	}

	/** {@link #recordDotTaken(int, long)} by the splat's hitsplat type (T-062). */
	void recordDotTaken(int amount, int type, long now)
	{
		recordDotTaken(amount, now);
		dotTakenByKind = DotKinds.add(dotTakenByKind, HitsplatKind.typeName(type), amount);
	}

	private void touch(long now)
	{
		if (now > lastActivityMillis)
		{
			lastActivityMillis = now;
		}
	}

	void noteStartTick(int tick)
	{
		this.startTick = tick;
	}

	void closeRoom()
	{
		closedRoom = true;
	}

	/** The room ends on this fight without its kill (T-100): {@code why} is "died" or "left". */
	void closeRoomWithoutKill(String why)
	{
		closedRoom = true;
		roomEnd = why;
	}

	/** Whether the room closed on this fight because the boss was killed: its loot or its death rule (T-055, T-061). */
	boolean isClosedRoomOnKill()
	{
		return closedRoom && roomEnd == null;
	}

	/** This fight's R1 record (T-110), made on first use. */
	FightContext context()
	{
		if (context == null)
		{
			context = new FightContext();
		}
		return context;
	}

	/** Whether this fight's avoidable figures can be read: it has ended, at a boss with attack rules (T-041). */
	boolean hasAvoidable()
	{
		return ended && attackRulesVersion > 0;
	}

	/** The attack rules' version this fight was classed by, or 0: no rules, saved before T-041, or still running. */
	int getAttackRulesVersion()
	{
		return ended ? attackRulesVersion : 0;
	}

	/** The avoidable part of the damage taken, or -1 (unknown) while the fight runs or with no attack rules. */
	int getDamageTakenAvoidable()
	{
		return hasAvoidable() ? damageTakenAvoidable : -1;
	}

	/** HP taken by attack ({@code melee}, {@code melee off prayer}, {@code axe}, ...); empty while running or with no rules. */
	java.util.Map<String, Integer> getDamageTakenByAttack()
	{
		return hasAvoidable() && damageTakenByAttack != null ? java.util.Collections.unmodifiableMap(damageTakenByAttack)
			: java.util.Collections.emptyMap();
	}

	/** The eating ticks the avoidable hits cost, or -1 (unknown) while the fight runs or with no attack rules. */
	double getAvoidableEatingTicks()
	{
		return hasAvoidable() ? avoidableEatingTicks : -1;
	}

	void end(boolean died, long now)
	{
		ended = true;
		targetDied = died;
		endMillis = now;
	}

	long durationMillis()
	{
		final long stop = ended ? endMillis : lastActivityMillis;
		// Less the time the player was away on trips (T-088), which is no part of the kill.
		return Math.max(0, stop - startMillis - awayMillis);
	}

	/**
	 * The player came back from a trip to the same target (T-088), now at {@code
	 * index}: its index can change on the way. The time away is kept, so the
	 * kill's time leaves it out and its record can say it was resumed.
	 */
	void resumeAfterTrip(int index, long away)
	{
		targetIndex = index;
		awayMillis += Math.max(0, away);
	}

	double durationSeconds()
	{
		// Floor at one tick so a one-shot kill doesn't produce an infinite DPS.
		return Math.max(0.6, durationMillis() / 1000.0);
	}

	double dps()
	{
		return damageDealt / durationSeconds();
	}

	/**
	 * Mean damage per attack, counting misses as zero. This is what the expected
	 * side is compared against, depending only on the loadout and the target.
	 */
	double averageHit()
	{
		final int resolved = resolvedAttempts();
		return resolved == 0 ? 0 : (double) damageDealt / resolved;
	}

	/** 0..1; share of the npcs my attacks reached that took damage. */
	double accuracy()
	{
		final int resolved = resolvedTargets();
		return resolved == 0 ? 0 : (double) hits / resolved;
	}

	/**
	 * One sample of the expected figures for the attack just resolved. A
	 * negative accuracy or average hit means no target stats were available.
	 */
	void recordExpected(int maxHit, double accuracy, double averageHit)
	{
		recordExpected(maxHit, accuracy, averageHit, -1);
	}

	/**
	 * As above, with the variance of the attack's damage (T-028); negative when
	 * it has none, which leaves the fight's spread unknown.
	 */
	void recordExpected(int maxHit, double accuracy, double averageHit, double damageVariance)
	{
		recordExpected(maxHit, accuracy, averageHit, damageVariance, landedChance(accuracy, maxHit));
	}

	/**
	 * As above, T-228: with the chance the attack shows a hitsplat over 0 ({@link CombatCalc#shownLandChance}), which
	 * STATS CHECK's landed count is held against; the accuracy where it's negative.
	 */
	void recordExpected(int maxHit, double accuracy, double averageHit, double damageVariance, double shown)
	{
		if (maxHit > 0)
		{
			sumExpectedMaxHit += maxHit;
			expectedMaxHitSamples++;
		}
		if (accuracy >= 0 && averageHit >= 0)
		{
			sumExpectedAccuracy += accuracy;
			final double landed = shown >= 0 ? Math.min(1, shown) : landedChance(accuracy, maxHit);
			sumExpectedLanded += landed;
			sumExpectedLandedVariance += landed * (1 - landed);
			sumExpectedAverageHit += averageHit;
			expectedTargetSamples++;
			if (damageVariance >= 0)
			{
				sumExpectedDamageVariance += damageVariance;
				expectedVarianceSamples++;
			}
			if (timeline != null)
			{
				// T-085: with the max hit and the chance to land, for the side panel's weapon details.
				timeline.expected(averageHit, damageVariance, maxHit, landed);
			}
		}
	}

	/**
	 * The variance of the damage the attacks were expected to deal, summed
	 * (T-028): what a luck percentile divides by. -1 when unknown, because an
	 * attack in it had no figure (a fight saved before T-028) or none was made.
	 */
	double damageVariance()
	{
		return expectedTargetSamples > 0 && expectedVarianceSamples == expectedTargetSamples
			? Math.max(0, sumExpectedDamageVariance + outcomeVarianceShift) : -1;
	}

	/**
	 * What every attack was expected to deal, summed: averaged over the player's
	 * own draining specials' outcomes (T-050), so a missed hammer is bad luck and
	 * a landed one good. The same as {@link #getRealizedExpected()} until a
	 * special has branched them, and on every fight saved before T-050.
	 */
	double getSumExpectedAverageHit()
	{
		return sumExpectedAverageHit + outcomeExpectedShift;
	}

	/** The attacks' expectations as made, each at the state the target was really in (T-050): E(realized). */
	double getRealizedExpected()
	{
		return sumExpectedAverageHit;
	}

	/**
	 * T-050's figures, as they stand: what averaging over the specials' outcomes
	 * adds to the expected damage and its variance, and the drains' worth realized
	 * and averaged. Set again after every attack, so live luck includes them.
	 */
	void recordSpecOutcomes(double expectedShift, double varianceShift, double valueDamage, double valueExpected)
	{
		outcomeExpectedShift = expectedShift;
		outcomeVarianceShift = varianceShift;
		drainValueKnown = true;
		drainValueDamage = valueDamage;
		drainValueExpected = valueExpected;
	}

	/** Whether the drains' worth is known: false before T-050 and where nothing could be drained. */
	boolean hasDrainValue()
	{
		return drainValueKnown;
	}

	/**
	 * The drains' worth in damage: the attacks' expectation as made less what it
	 * would have been with nothing drained, the party's drains included. NaN when
	 * unknown.
	 */
	double getDrainValueDamage()
	{
		return drainValueKnown ? drainValueDamage : Double.NaN;
	}

	/** The same, averaged over the player's own specials' outcomes; NaN when unknown. */
	double getDrainValueExpected()
	{
		return drainValueKnown ? drainValueExpected : Double.NaN;
	}

	/**
	 * E(realized) - E(averaged): the part of luck that came from the specials,
	 * positive when they landed better than average. The rest of luck is the
	 * attacks' own rolls. NaN when unknown.
	 */
	double getSpecLuckDamage()
	{
		return drainValueKnown ? -outcomeExpectedShift : Double.NaN;
	}

	/** Damage as seconds, the way luck turns damage into time (T-050): over this fight, NaN where it has no rate. */
	double luckSeconds(double damage)
	{
		return DrainValue.seconds(damage, isScored() ? combatTicks : 0, getSumExpectedAverageHit(),
			Math.max(0, thrallDamage) + Math.max(0, cannonDamage) + Math.max(0, dotDamage) + Math.max(0, reflectDamage));
	}

	/** Mean expected max hit over the attacks made, or -1 if never sampled. */
	double expectedMaxHit()
	{
		return expectedMaxHitSamples == 0 ? -1 : sumExpectedMaxHit / expectedMaxHitSamples;
	}

	/** Mean expected hit chance (0..1) over the attacks made, or -1 if never sampled. */
	double expectedAccuracy()
	{
		return expectedTargetSamples == 0 ? -1 : sumExpectedAccuracy / expectedTargetSamples;
	}

	/** Mean expected damage per attack over the attacks made, or -1 if never sampled. */
	double expectedAverageHit()
	{
		return expectedTargetSamples == 0 ? -1 : sumExpectedAverageHit / expectedTargetSamples;
	}

	/**
	 * An attack that went out and never got an answer: the target died or
	 * changed form while it was in the air, so the damage was nulled.
	 */
	void recordAttackNulled()
	{
		nulled++;
	}

	/** Attacks that actually got an answer, which is what the damage divides by. */
	int resolvedAttempts()
	{
		return Math.max(0, attempts - nulled);
	}

	/**
	 * Another npc caught by the attack already booked - chinchompas, a barrage,
	 * a scythe's arc. One throw stays one attack: this adds its damage and one
	 * more target for the accuracy to divide by, and never touches attempts.
	 *
	 * @param newTarget whether this is the first hitsplat this npc took from
	 *                  this attack, so a burst on one npc counts as one target
	 * @param landed    whether this is the splat that makes the npc a hit
	 */
	void recordExtraTarget(int damage, long now, boolean newTarget, boolean landed)
	{
		damageDealt += damage;
		if (newTarget)
		{
			targets++;
		}
		if (landed)
		{
			hits++;
		}
		lastActivityMillis = now;
		if (timeline != null)
		{
			timeline.damage(damage, landed);
		}
	}

	/**
	 * The npcs this fight's attacks were aimed at, which stops being the number
	 * of attacks the moment one throw can hit several. Accuracy divides by this:
	 * a chinchompa that catches five and connects with three is three of five,
	 * not three of one.
	 */
	int resolvedTargets()
	{
		// NOT reduced by the nulled attacks, unlike the attempts the damage divides by. An attack that was thrown was
		// thrown, and striking it from the accuracy left the Hits line reading 13 of 17 while prayed, potted and switches
		// on the same panel all read out of 18. One denominator, and it is the one you can count yourself.
		//
		// A fight read back from an older history file has no targets at all: deserialisation fills fields without running
		// initialisers, so the count is zero where it should be one per attack. Falling back to the attempts keeps every
		// kill already on disk reading as it did, instead of reporting 0% accuracy for all of them.
		return targets == 0 ? attempts : targets;
	}

	/**
	 * T-213 (Eric: "When a boss respawns the side panel flashes a new screen for like a brief moment before going to the
	 * live fight display"): the fight's first throw is known on {@code tick} before its booking, from the experience it
	 * paid, the special's energy fall, a projectile of the player's at the target or a cast seen. The first one counts;
	 * later ones change nothing.
	 */
	void noteThrowKnown(int tick)
	{
		if (firstThrowTick == Integer.MIN_VALUE)
		{
			firstThrowTick = tick;
		}
	}

	/** T-213: whether the fight is under way: a throw known ({@link #noteThrowKnown}) or an attack booked. */
	boolean isThrowKnown()
	{
		return firstThrowTick != Integer.MIN_VALUE || attempts > 0;
	}

	void recordAttackMade(boolean potted)
	{
		recordAttackMade(potted, -1);
	}

	/**
	 * @param boostShare how much of the full boost the attack's stats held, 0
	 *                   to 1, or negative when it was not read
	 */
	void recordAttackMade(boolean potted, double boostShare)
	{
		recordAttackMade(potted, boostShare, false);
	}

	/**
	 * @param drained whether any stat the attack rolled on was below its base
	 */
	void recordAttackMade(boolean potted, double boostShare, boolean drained)
	{
		if (drained)
		{
			attacksDrained++;
		}
		if (boostShare >= 0)
		{
			sumBoostShare += Math.min(1, boostShare);
			boostSamples++;
		}
		attacking = true;
		combatTicks++;
		attacksMade++;
		// The npc it was aimed at. Anything else it catches adds itself as the hitsplats arrive.
		targets++;
		// One attack, one attempt. Counted here rather than where the damage arrives, so a spec landing four hitsplats is the
		// single attack it was and both sides are denominated per attack thrown.
		attempts++;
		if (potted)
		{
			attacksPotted++;
		}
		if (timeline != null)
		{
			timeline.attackMade();
		}
	}

	/** The mean share of the full boost the attacks held, or -1 when none was read (a fight saved before T-010). */
	double boostShare()
	{
		return boostSamples == 0 ? -1 : sumBoostShare / boostSamples;
	}

	/** Every tick off cooldown with no attack, whatever the reason. */
	int getTicksLost()
	{
		return ticksLostEating + ticksLostOther;
	}

	/** A monster of this fight's kind died to the player's damage while it was open (T-089). */
	void recordKill()
	{
		kills++;
	}

	/**
	 * A tick that passed with the weapon off cooldown and no attack made.
	 * Ignored before the first attack: walking to a boss is not wasted time.
	 */
	void recordTickLost(boolean eating)
	{
		recordTickLost(eating, false);
	}

	/**
	 * As above, but the exemption is the ROOM's rather than this fight's.
	 *
	 * <p>It was written for the walk to a boss and it is right for the first
	 * fight in a room. Applied to every fight it becomes a hole: a room whose
	 * fights are one attack each - chinning a pile of adds opens a fight per
	 * npc, and a target that dies and is replaced does the same - never gets
	 * past the exemption, so the tick loss reads zero however long the room
	 * takes. A real tightrope room booked 8 lost ticks against 1354 that
	 * passed.
	 *
	 * <p>Once anything in the room has been attacked, the walk is over and every
	 * fight under it counts from its first tick.
	 */
	void recordTickLost(boolean eating, boolean roomEngaged)
	{
		if (!attacking && !roomEngaged)
		{
			return;
		}
		if (eating)
		{
			ticksLostEating++;
		}
		else
		{
			ticksLostOther++;
		}
		combatTicks++;
		if (timeline != null)
		{
			timeline.tickLost(eating);
		}
	}

	/** A tick that passed while the weapon was still on cooldown. */
	void recordTickSpent()
	{
		recordTickSpent(false);
	}

	/** As above, under the room's exemption rather than this fight's. */
	void recordTickSpent(boolean roomEngaged)
	{
		if (attacking || roomEngaged)
		{
			combatTicks++;
			if (timeline != null)
			{
				timeline.tickSpent();
			}
		}
	}

	int getCombatTicks()
	{
		return combatTicks;
	}
}
