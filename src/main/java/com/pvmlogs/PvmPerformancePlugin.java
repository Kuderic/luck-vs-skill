package com.pvmlogs;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.api.coords.*;
import net.runelite.api.events.*;
import net.runelite.client.events.*;
import net.runelite.client.party.*;
import net.runelite.client.party.events.UserPart;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.NPCManager;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.specialcounter.SpecialCounterUpdate;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.*;

@Slf4j
@PluginDescriptor(
	name = PvmPerformanceConfig.DISPLAY_NAME,
	description = "How much of each boss kill was luck and how much was you",
	tags = {"luck", "skill", "pvm", "boss", "dps", "damage", "accuracy", "uptime", "combat", "performance"},
	internalName = PvmPerformanceConfig.INTERNAL_NAME
)
public class PvmPerformancePlugin extends Plugin
{
	// No damage either way for this long, with the player not targeting it, and the fight is over (T-040: fixed, was
	// Arodab's "Fight timeout (ticks)" setting). Fights end on kill, loot, despawn, target changes and logout; this is
	// for one walked away from, so it stays long: a safespot or a phase walk mustn't end one.
	static final int FIGHT_TIMEOUT_TICKS = 100;
	// Single-NPC bosses from the RuneLite hiscore list. Raid and minigame entries are on that list too but never match a
	// combat NPC, so they fall out here and are handled separately.
	private static final Set<String> BOSS_NAMES = buildBossNames();
	// How long a click on an NPC vouches for a projectile aimed at it. A cast is five ticks, so this covers the attack the
	// click ordered and lapses before the next would be thrown without a further click.
	private static final int CLICK_ATTRIBUTION_TICKS = 5;
	// How long a counted projectile is remembered: past any real flight, short enough that the map stays a handful of
	// entries.
	private static final int PROJECTILE_KEY_TICKS = 20;
	// How many of the player's recent tiles a projectile may have been fired from. Long enough to cover a projectile's
	// flight while the player runs.
	private static final int RECENT_TILES = 6;
	// How far a projectile may have left from a tile I am known to have occupied. Two, because that is how far running
	// moves in the tick the shot went out.
	private static final int TILE_SLACK = 2;
	private static final int LOCAL_TILE_SIZE = 128;
	// How far back to look for the loadout that threw a projectile, when a switch has already replaced it. A switch lands
	// within a tick or two.
	private static final int SWITCH_LOOKBACK_TICKS = 4;
	// Worn-item changes remembered for T-065's look back: a switch per tick over the longest booking lag and then some.
	private static final int GEAR_CHANGES_KEPT = 8;
	private static final int PRAYER_HISTORY_TICKS = 10;
	// The switch history needs the same reach as the prayer one, and for the same reason: the gap between an attack and
	// its booking differs by style.
	private static final int SWITCH_HISTORY_TICKS = 10;
	// How long an attack may stay in the air before its expected figures are given up on. Past any real flight, so only
	// one that truly never landed is dropped by this rather than by the fight ending.
	private static final int PENDING_SAMPLE_TICKS = 10;
	/**
	 * How long after an attack of ours another npc's hitsplat can still be that
	 * same attack catching it. Covers a chinchompa's flight, which is the
	 * longest of them; a deliberate switch cannot be mistaken for this, because
	 * switching means a NEW attack, and that books its own target before its
	 * hitsplat lands.
	 */
	private static final int AOE_WINDOW_TICKS = 5;
	// How many ticks after an attack goes out it is booked. Measured, not reasoned about: with a flick on the attack tick
	// the mark lands two ticks below the booking tick for a projectile and one for a melee blow.
	static final int MELEE_BOOKING_LAG = 1;
	// T-256: no tick, the value every "none yet" in here carries.
	private static final int NEVER = Integer.MIN_VALUE;
	private static final int PROJECTILE_BOOKING_LAG = 2;
	// None at all for a cast with no projectile, which is booked from the caster's animation and so is seen on the tick it
	// goes out.
	private static final int CAST_BOOKING_LAG = 0;
	// The animations a projectile-less cast is thrown with. Only these spells reach the animation path. Extend it from the
	// "cast UNKNOWN ANIM" trace.
	private static final Set<Integer> CAST_ANIMATIONS =
		Collections.unmodifiableSet(new HashSet<>(Collections.singletonList(10092)));
	// T-204: a cannonball's projectiles, never an attack of the player's.
	private static final Set<Integer> CANNONBALLS = Set.of(SpotanimID.CANNONBALL_TRAVEL,
		SpotanimID.CANNONBALL_TRAVEL_GRANITE, SpotanimID.CANNONBALL_TRAVEL_LEAGUE,
		SpotanimID.CANNONBALL_TRAVEL_GRANITE_LEAGUE);
	// The ancient spellbook's cast animations, for a spell clicked onto an NPC (T-066). 10092 (the "walkmerge" vertical cast)
	// is the one measured, for the barrages above; T-057 listed only 1978 and 1979, so no stun ever opened. 10091 (the
	// walkmerge single-target cast) is its pair for the rushes and blitzes by RuneLite's name, not yet seen in a log.
	// T-236: these sets are data/animations.json.
	private static final String DATA = "animations.json";
	static final Set<Integer> ANCIENT_CAST_ANIMATIONS = GameData.idSet(DATA, "ancientCastAnimations");
	// The click the MANUAL CAST trace last described, so one click is traced once however many animations follow it.
	private int manualCastTraced = NEVER;
	// Casts with no projectile, waiting to be told whether they landed. Usually none or one; two only while a long-range
	// cast is still in the air as the next goes out. A single slot let the new cast overwrite the old one's verdict, and
	// at range the two coincide exactly.
	private final List<PendingCast> castsAwaiting = new ArrayList<>();
	// The ticks an attack of mine dealt damage on, from the hitpoints experience drop, real or fake. See onFakeXpDrop.
	private final Set<Integer> damageDealtTicks = new HashSet<>();
	// Hitpoints experience as last seen, so a level change is not read as damage.
	private int hitpointsXp;


	// The tick the worn items last changed on.
	private static final int CYCLES_PER_TICK = 30;
	// How far either side of its due tick a projectile may land and still be recognised. One tick each way; nothing swings
	// faster than two.
	private static final int FLIGHT_SLACK_TICKS = 1;
	// How long the player must be looking away before a fight they opened by targeting, and have not yet attacked, is
	// closed.
	private static final int LOOK_AWAY_TICKS = 5;
	// How far a target's defence has to move before the expected figures are logged again.
	private static final int EXPECTED_LOG_DEFENCE_STEP = 5;

	@Inject
	private Client client;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private LoadoutOverlay loadoutOverlay;

	@Inject
	private PartyOverlay partyOverlay;

	@Inject
	private PvmPerformanceConfig config;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private NPCManager npcManager;

	// Only for the names in the EAT debug lines.
	@Inject
	private ItemManager itemManager;

	// For the blowpipe dart remembered per account (T-015), a hidden key rather than a setting.
	@Inject
	private ConfigManager configManager;

	@Inject
	private ScheduledExecutorService executor;

	@Inject
	private CombatCalc combatCalc;

	@Inject
	private MonsterStatsProvider monsterStats;

	// From getPluginDirectory() at startUp; read by the executor's writes. Null if RuneLite couldn't give one.
	private volatile Filepath dataDirectory;

	@Inject
	private ClientThread clientThread;

	@Inject
	private DefenceDrain drain;

	// The bosses' damage modifiers (T-057): the windows that change the player's damage.
	@Inject
	private DamageModifiers damageModifiers;

	@Inject
	private GearBonusCalc gearBonuses;

	@Inject
	private DebugLog debug;

	// What the target has left, from the boss health bar or from every splat on it. Shared with CombatCalc's overkill cap
	// and MonsterStatsProvider's choice of version and hitpoints-scaled defence. See TargetHealth.
	@Inject
	private TargetHealth health;

	// T-124: the RuneLite party, for sharing the player's own figures with it and reading the others'.
	@Inject
	private PartyService partyService;

	@Inject
	private WSClient wsClient;

	// The boss health bar as last read, so a change is logged once rather than every tick.
	private long lastHealthBarReading = Long.MIN_VALUE;
	// The version and defence the expected figures were last logged at, so a boss whose defence moves with its hitpoints
	// (Vardorvis) logs a line as it moves rather than once per target.
	private String debuggedExpectedVersion;
	private int debuggedExpectedDefence = NEVER;

	PvmPerformancePanel panel;
	private NavigationButton navButton;

	// Expected figures for the current loadout, recomputed each tick.
	private int expectedMaxHit;
	private double expectedAccuracy = -1;
	private double expectedAverageHit = -1;
	private int expectedSpecMaxHit;
	// T-073: the max hit and the spec's with no monster, for the DPS overlay once it has gone idle. Worked out only while
	// "Always show DPS overlay" is on and the player has stopped attacking; -1 otherwise.
	private int idleMaxHit = -1;
	private int idleSpecMaxHit = -1;
	// T-212: the attack's own max (the top above has a bolt's proc or the keris's crit in it) and each such proc, for the
	// DPS overlay; the special's alike; and the idle figures of each. MAX EXCEEDED keeps checking against the top.
	private int expectedOwnMaxHit;
	private List<MaxHitProc> expectedProcs = Collections.emptyList();
	private int expectedSpecOwnMaxHit;
	private List<MaxHitProc> expectedSpecProcs = Collections.emptyList();
	private int idleOwnMaxHit = -1;
	private List<MaxHitProc> idleProcs = Collections.emptyList();
	private int idleSpecOwnMaxHit = -1;
	private List<MaxHitProc> idleSpecProcs = Collections.emptyList();
	private double expectedSpecAccuracy = -1;
	private double expectedSpecAverageHit = -1;
	/** T-030: what the special deals beyond its own hitsplats on average (Burning barrage's burn), for the loadout only. */
	private double expectedSpecExtra = -1;
	// The variance of each one's damage (T-028), from the same distributions as the averages.
	private double expectedVariance = -1;
	private double expectedSpecVariance = -1;
	private double expectedDps = -1;
	/** T-159: the special's expected damage as the overlay shows it, not capped at the hp left; the scored one is above. */
	private double expectedSpecAverageShown = -1;
	private SpecialAttack specialAttack;
	// What the loadout's figures are for, named for the overlay (T-016): weapon, and spell when one is cast.
	private String attackName;
	// Which target the figures above were computed against, so an attack is only sampled with figures that were actually
	// meant for it.
	private int expectedForNpcId = -1;
	// The target the debug log last described. Kept so the expected figures are written once per target rather than once
	// per tick, since they hold still through a fight.
	private int debuggedExpectedId = NEVER;
	// The NPC last clicked on, and when. A click is unambiguously mine and always precedes the attack it orders, which the
	// interaction is not on the opening attack of a fight.
	private int clickedNpcIndex = -1;
	private int clickedNpcTick = -1;
	// Every npc clicked or interacted with lately, by the last tick it was (T-021). A shot's projectile surfaces a tick or
	// two after it was thrown, and by then a player switching targets has already clicked the next one: the last click
	// alone said the shot at the respiratory system just left was not mine.
	private final Map<Integer, Integer> engagedNpcs = new HashMap<>();
	// Ticks left before the weapon can attack again; 0 means ready. Counted from the tick the last attack went out, not
	// the tick it was booked: from the booking it measures the gap between bookings, which is a tick longer whenever the
	// style changes from melee to a projectile one.
	private int attackDueTick = NEVER;
	// T-137: the tick the attack booked last was thrown on. An attack paid on a later tick is a new one, whatever the due
	// tick says (unseenShotThrown).
	private int lastBookedThrowTick = NEVER;
	// Whether the last attack was proven by a projectile, and so booked two ticks after it went out rather than one. A
	// switch can leave one weapon's attack in flight while another is in hand.
	private boolean lastAttackFromProjectile;
	// How much of MY damage each npc has taken in the fight now open, so the target's remaining health can be counted
	// rather than read off a health bar that is bucketed into thirtieths and not always drawn. Per npc because one AoE
	// attack puts damage on several and only the target's own counts towards what the target has left.
	private final Map<Integer, Integer> damageByIndex = new HashMap<>();
	// The tick one of my hitsplats last landed on, whichever npc took it. Two in a tick are one attack.
	private int lastMineHitsplatTick = NEVER;
	// The tick my last attack of any style went out on. Apart from attackDueTick, which is only set once booked: this has
	// to be right immediately, being what says the weapon is busy.
	private int lastAttackSeenTick = NEVER;
	// T-267: the DPS box's own target, and the tick it was hit: the monster last hit that opened no fight (T-239: fights
	// are for bosses only). Only ever read by the box: no fight, no luck, no party row, no card in the panel.
	private Fight boxTarget;
	private int boxTick = NEVER;
	// The last tick a melee weapon was in hand. A swap is not wielded until the tick after it, so a blow thrown before the
	// swap lands while the client is already showing the new weapon.
	private int lastMeleeTick = NEVER;
	// How far behind the attack the observation that proved it was.
	private int attackObservedLag = MELEE_BOOKING_LAG;
	// T-136: the attack observed is a splash booked from its XP: nothing will land, so its expectation is booked at once.
	private boolean attackObservedSplash;
	// The last tick a cast was booked from its animation, so the hitsplat does not book the same cast a second time.
	private int lastCastBookedTick = NEVER;
	// Expected figures for attacks that have gone out but not yet landed.
	private final List<PendingSample> pendingSamples = new ArrayList<>();
	// Hits above the max their attack was expected to have (T-056).
	private MaxHitCheck maxHits = new MaxHitCheck();
	// The tick a projectile was last taken as mine, so at most one is taken per tick. A player cannot throw two attacks in
	// one.
	private int acceptedProjectileTick = NEVER;
	// What getAnimation returns when nothing is playing.
	private static final int IDLE_ANIMATION = -1;
	/** How long after a swap a landing blow may still be the melee weapon's. */
	private static final int MELEE_SWAP_GRACE_TICKS = 1;
	// The starts of a punished animation kept (T-086): a melee blow is booked a tick after its throw, two after the start.
	private static final int PUNISH_ANIMS_KEPT = 4;
	// The tick an attack was last seen going out on, from the events that prove one rather than from what the player looks
	// like, and which event proved it: a projectile is a cast or a shot, a hitsplat a melee blow.
	private int attackObservedTick = -1;
	private boolean attackObservedFromProjectile;
	// The tick the attack left on, which is not always the tick its event surfaces: a projectile's start cycle can be a
	// tick before the plugin hears of it, by which time the player may have switched. Melee has no such gap.
	private int attackOriginTick = -1;
	// T-065: the tick the attack being observed was thrown on (the observation less its booking lag); the first tick the
	// worn items changed on since, which the client already shows but the attack was not thrown with (Integer.MIN_VALUE
	// for none); and the tick whose figures it was scored with because of that switch (Integer.MIN_VALUE for none).
	private int attackThrownTick = -1;
	private int attackSwitchTick = NEVER;
	private int attackFiguresTick = NEVER;
	// T-066: the attack being observed was proven by its cast animation (a cast, never a melee blow); and it is a boss
	// mechanic cast that deals nothing (the Leviathan's stun), scored at nothing expected.
	private boolean attackObservedFromCast;
	private boolean attackIsMechanic;
	// T-078: the attack being observed is a cast that resets the attack delay (the Leviathan's stun), and the tick it was
	// observed on, which lets the weapon's next shot go out the tick after; and the attack is a projectile that dropped a
	// spell click that never cast, so it went out at the weapon's speed, not the spell's.
	private boolean attackResetsDelay;
	private int delayResetTick = NEVER;
	// T-136: the last tick an XP drop proved an attack, so the ticks before its booking arrives aren't counted lost.
	private int xpThrowTick = NEVER;
	// T-213: the npc that throw was at (its index), so a fight opened on it this tick knows it is under way.
	private int xpThrowNpcIndex = -1;
	// T-121: the Royal Titans' elementals the player's splats killed, by the tick each went down, and their indices so each
	// counts once. Each brings the next attack a tick sooner (wiki, Royal Titans/Strategies: "For each elemental killed, the
	// player receives a 1-tick reduction to their attack delay"): at [7239] of the 10:30 log a Fire Wave killed three ice
	// elementals and the Twinflame staff cast again at [7242], 3 ticks into its 6.
	private final TreeMap<Integer, Integer> elementalKills = new TreeMap<>();
	private final Set<Integer> elementalsDown = new HashSet<>();
	private boolean attackDroppedCast;
	// T-140: the attack being booked was proven by its drop (UNSEEN SHOT): scored from that tick's row, as a projectile is.
	private boolean attackFromDrop;
	// T-086: the attack being observed is a melee punish (the Maggot King's slam), thrown outside the weapon's speed, so it
	// leaves the next attack due when it was; the ticks the fought boss started the animation a punish answers; and the
	// fought boss's last animation, for the BOSS ANIM line.
	private boolean attackIsPunish;
	private final ArrayDeque<Integer> punishAnimTicks = new ArrayDeque<>();
	private int lastBossAnim = NEVER;
	// T-177: the core's damage passed on to a Warden on this tick (its total and the fight), and the tick of the player's
	// last splat on the core: a passed-on with no core splat beside it is a core hit the client never showed.
	private int passedOnTick = NEVER;
	private int passedOnAmount;
	private Fight passedOnFight;
	private int coreSplatTick = NEVER;
	// The last tick a melee blow at an add of the open boss was booked from its splat (T-086), so its next splat is not
	// another.
	private int lastAddBlowTick = NEVER;
	// T-163: the open boss fight's adds no list knows - the spawns seen while it is open, and the player's last attack on
	// the boss, which a provisional add is released after.
	private final UnlistedAdds unlistedAdds = new UnlistedAdds();
	// T-088: the fought target out of view, alive, its fight held open for it; the last tick the client loaded an area
	// (a teleport); and, after a trip, whether the overhead bar is still to be checked for a fresh one, with the tick the
	// target was last seen before it.
	private BossAway away;
	// T-164: the held fight's count was parked at a logout (which clears every count), to be put back on the return.
	private boolean heldCountParked;
	// T-174: the tick the game's kill message came for the open fight's boss, and the npc it was on: a boss leaving view on
	// that tick, or the next, has died.
	private int killMessageTick = NEVER;
	private int killMessageIndex = -1;
	// T-164: whether the player stood in an instance on the last tick: what a hold left on a loading screen was in.
	private boolean instancedLastTick;
	/** T-164: the "raid" a count held outside a raid is parked under ({@link TargetHealth#park}). */
	static final int HELD_OUTSIDE_RAID = NEVER;
	// T-100: the player's own death, from either signal, once a life.
	private final PlayerDeath playerDeath = new PlayerDeath();
	// T-100: died in a raid, where the room goes on: the player's ticks count as nothing until they attack again.
	private boolean deadInRaid;
	private int lastLoadingTick = NEVER;
	private boolean barCheckOnReturn;
	private long returnLastSeenMillis;
	// T-092: whether the last attack seen was thrown with a weapon or spell that hits more than one target, so another
	// npc's splat in its window can be that attack's splash. Anything else hits one target, and a splat on another npc is
	// an attack of its own.
	private boolean lastAttackSplashes;
	// The Hallowfell (wiki, Hallowfell: "up to two additional unique enemies"), newer than the gamevals this build has: its
	// id from Eric's Hallowfell trip of 2026-10-29 (the GEAR worn lines).
	static final int HALLOWFELL = 34027;
	// The boss modifiers each tick's figures were worked out with (T-078), for the ATTACK line: read at the booking they
	// were the ones left after the attack's own splat had closed its window.
	private final Map<Integer, String> modifiersByTick = new HashMap<>();
	// T-226: the most one hitsplat of an attack thrown on each recent tick could deal, keyed by tick, for a boss with a state
	// that opens on a hit over it (the Hueycoatl's braziers): a splat is judged by its throw's, not by a prayer flicked off
	// since. With the npc id read for, so another target's row isn't taken.
	private final Map<Integer, int[]> splatMaxByTick = new HashMap<>();
	// The figures as they stood when the attack was seen, or on the tick before a switch since it was thrown (T-065). The
	// per-tick snapshot is written at GameTick, after any switch made during it, and a projectile surfaces two ticks after
	// its throw, by when the weapon that threw it may be gone.
	private int attackObservedNpcId = -1;
	private int attackObservedNpcIndex = -1;
	// The npc itself (T-101): a shot is booked into the fight on the npc its projectile was aimed at, opened on it if need be.
	private NPC attackObservedNpc;
	private int attackObservedMaxHit;
	private double attackObservedAccuracy = -1;
	private double attackObservedAverageHit = -1;
	private int attackObservedSpecMaxHit;
	private double attackObservedSpecAccuracy = -1;
	private double attackObservedSpecAverageHit = -1;
	private double attackObservedVariance = -1;
	private double attackObservedSpecVariance = -1;
	// T-161: the hitpoints the observed figures were capped at, as they were read: the booking comes after the splat, and
	// by then a killing blow has taken the count to nothing.
	private int attackObservedCap = -1;
	// The expected figures as they stood on each of the last few ticks, so an attack can be scored with the loadout that
	// actually threw it. Each row carries the ordinary figures AND the special's, because which of the two an attack needs
	// is not known until it is booked - see sampleExpected.
	static final int EXP_MAX = 0;
	static final int EXP_ACCURACY = 1;
	private static final int EXP_AVERAGE = 2;
	static final int EXP_NPC_ID = 3;
	private static final int EXP_SPEC_MAX = 4;
	private static final int EXP_SPEC_ACCURACY = 5;
	private static final int EXP_SPEC_AVERAGE = 6;
	private static final int EXP_VARIANCE = 7;
	private static final int EXP_SPEC_VARIANCE = 8;
	// The hitpoints the row's figures were capped at (T-103), so an attack landing on fewer is re-capped then; -1 unknown.
	static final int EXP_CAP = 9;
	static final int EXP_WIDTH = 10;
	// The hitpoints each npc had just before the first of my splats on it this tick (T-103): {tick, left}. A melee blow is
	// booked after its splat has been counted, and a shot resolved at the tick's end too.
	private final Map<Integer, int[]> capBeforeLanding = new HashMap<>();
	// T-115: the first tick the game showed each npc dead ({@code isDead()}), so an attack landing on a later tick is capped
	// at nothing: a thrall's 2 took an araxyte's last hitpoints, and the axe swing that landed the tick after was expected
	// at 23 (06:38 log, [4230]). Cleared as the npc goes and its index can be reused.
	private final Map<Integer, Integer> deadSince = new HashMap<>();
	private final Map<Integer, double[]> expectedByTick = new HashMap<>();
	// T-158: the index of the target each of those rows was read for (the shown fight's), by tick.
	private final Map<Integer, Integer> rowIndexByTick = new HashMap<>();
	// T-107: the same figures, each tick, for the npc the player is attacking when it isn't the shown fight's target - the
	// first shot at an add before its fight opens. The npc's index rides in the slot after the row's own.
	private final Map<Integer, double[]> aimedByTick = new HashMap<>();
	// The tick the special attack energy last fell, which is the tick a special went out on. Read back at the booking
	// rather than at the sample: the varp can arrive after the tick's onGameTick has already run. How long after the
	// energy falls an attack may still be that special's.
	private static final int SPEC_BOOKING_WINDOW_TICKS = 1;
	// T-137: every fall not yet spent by a booking, oldest first. One tick held only the latest: the Eye of Ayak's Soul
	// Rend lands five ticks after its throw, so a second Soul Rend fired before the first was booked took its place, and
	// the first was scored as an ordinary attack (Eric's 14:02 Yama log, the throw on [7608]).
	private final java.util.Deque<Integer> unspentSpecDrops = new ArrayDeque<>();
	// T-185: the weapon in hand as each of those falls came, by its tick: the special's own, whatever was held before a
	// switch on its tick.
	private final Map<Integer, Integer> specWeaponByDrop = new HashMap<>();
	// T-145: the tick the energy last fell with a special's weapon held: a throw, whether or not it pays experience.
	private int specThrowTick = NEVER;
	// T-213: the npc the special was aimed at (its index), or -1.
	private int specThrowNpcIndex = -1;
	// T-145: a special whose miss pays nothing and shows nothing (the Eye of Ayak's Soul Rend), watched until the tick
	// after its throw: with no experience by then it splashed, and is booked as a miss.
	private PendingSpecial pendingSpecial;

	private static final class PendingSpecial
	{
		final int tick;
		final NPC npc;
		final SpecialAttack special;

		PendingSpecial(int tick, NPC npc, SpecialAttack special)
		{
			this.tick = tick;
			this.npc = npc;
			this.special = special;
		}
	}
	private int specEnergy = -1;
	// Where I stood on each of the last few ticks, in scene coordinates: a projectile names the tile it left, which is
	// where the player was when it was fired, not where they are when the event arrives.
	private final Map<Integer, LocalPoint> recentTiles = new HashMap<>();
	// Consecutive ticks the player has not been interacting with the open fight.
	private int notTargetingTicks;
	// Per NPC: the tick my last hitsplat landed, and whether its burst has been counted as a landed attack. Keyed by index
	// because one attack can land on several NPCs at once, and their bursts must not swallow each other.
	private final Map<Integer, Integer> lastHitsplatTick = new HashMap<>();
	private final Set<Integer> burstLanded = new HashSet<>();
	// NPCs whose current burst has already booked an attack. Claws split one special across two ticks, and each hitsplat
	// was booking its own attack, so one spec counted as two.
	private final Set<Integer> burstBooked = new HashSet<>();
	// Per NPC: the attack of mine whose splats are landing on it now, and how many it has put down (T-017). A splat beyond
	// what the attack deals is not its own: a tentacle hits once, so a second splat on its tick was the zombie's (19:34,
	// tick 439). Kept for projectile attacks too, which burstBooked is not: a dark bow's second arrow is its own.
	private final Map<Integer, AttackSplats.Burst> bursts = new HashMap<>();
	// The ticks the special energy fell on lately. Unlike unspentSpecDrops, never spent by a booking: how many splats an attack
	// puts down turns on whether it was a special, and its last splats are judged after the booking has spent that.
	private final java.util.Deque<Integer> recentSpecDrops = new ArrayDeque<>();
	private static final int SPEC_DROPS_KEPT = 8;
	// The weapon held at the end of each recent tick, so an attack's splats are counted for the weapon that threw it: a
	// special is thrown with the claws, which are usually swapped out again before their splats land.
	private final Map<Integer, Integer> weaponByTick = new HashMap<>();
	// T-170: whether the combat tab showed a melee weapon on each tick, for whether the weapon held then could have thrown
	// an attack of the kind seen.
	private final Map<Integer, Boolean> meleeByTick = new HashMap<>();
	// T-166: the spell the attack on each recent tick casts (null for none), from the same reading as that tick's figures: a
	// cast is booked ticks later, by which time the style can read the next weapon's.
	private final Map<Integer, Spell> spellByTick = new HashMap<>();
	// The recent ticks the worn items changed on, oldest first.
	private final ArrayDeque<Integer> gearChangeTicks = new ArrayDeque<>();

	// The attack speed in force on each recent tick, so the wait after an attack is the throwing weapon's and not that of
	// whatever replaced it.
	private final Map<Integer, Integer> speedByTick = new HashMap<>();

	// The experience each attack paid, which proves a throw the plugin didn't see go out (T-021, T-136). See XpLedger.
	private final XpLedger xpLedger = new XpLedger();
	// T-255: the most a thrall's splat carries (a greater thrall's, OSRS Wiki).
	static final int THRALL_MAX_HIT = 3;
	// The id the fight's target wore on each recent tick, so an attack is judged by the phase it was thrown at (T-020).
	private final TargetIdHistory targetIds = new TargetIdHistory();
	// Each combat skill's experience as last seen, so a StatChanged can be read as a gain.
	private final int[] lastSkillXp = new int[XpLedger.SKILLS.length];
	private static final int MAX_XP = 200_000_000;
	// Every fight's attack-by-attack and tick-by-tick record this session, for the side panel's charts (T-035). Fed from
	// Fight's own counting; the hooks below add what each attack was and whose each splat is.
	private final FightTimeline.Store timelines = new FightTimeline.Store();
	// Specials' splats still to come long after their hit: the ancient godsword's 25 (T-037).
	private final AttackSplats.Delayed delayedSplats = new AttackSplats.Delayed();


	// The room the fights add up to, and the raid the rooms add up to. Both are views over the fights, so the three widths
	// cannot disagree.
	private Encounter currentEncounter;
	// T-124: what the party's Luck vs Skill players have shared (the side panel's Party card, T-125); the room last shared
	// live, whether its summary has gone, the tick the last live update went, and the dev loopback's state.
	private final PartyBoard partyBoard = new PartyBoard();
	// T-209: which party members were in each room's fight, seen in the scene or sharing for it.
	private final PartySeen partySeen = new PartySeen();
	private Encounter partyRoom;
	private boolean partyRoomEndSent;
	private int partyLastSent = NEVER;
	private boolean partyEcho;
	private volatile boolean partyEchoSeen;
	private int partySent;
	// The last room with something in it, kept so a finished kill stays readable while the next room is still empty. See
	// getDisplayEncounter.
	private Encounter lastFinishedEncounter;
	private Raid currentRaid;
	private RaidType raidType;
	private int raidCounter;

	// The id the target wears now, which is not the id the fight opened on once a boss transforms. Kept from the change
	// events rather than looked up.
	private int targetLiveId = -1;
	private NPC targetNpc;

	// Which Nightmare was last seen, so her totems can be told apart. Both fights use the same totem ids and nothing in a
	// totem says whose it is.
	private String nightmareBoss;

	// Which special Olm is running. Reset when the raid is, since it means nothing outside one.
	private OlmPhase olmPhase;

	// The fight currently in progress, or null between fights.
	private Fight current;
	// The most recently finished fight, kept so the overlay lingers briefly.
	private Fight lastFinished;

	// My in-flight projectiles, each credited once. Keyed by start cycle, id and target rather than by the Projectile,
	// whose identity the client recycles.
	private final Map<Long, Integer> countedProjectiles = new HashMap<>();
	// npcIndex -> my launched attacks not yet resolved. A splash carries no caster, so it only counts as mine when it
	// resolves one of these.
	private final Map<Integer, List<PendingHit>> pendingMineHits = new HashMap<>();

	/**
	 * One of my attacks in flight: the tick it lands, and the splats it will put
	 * down there, read from the weapon that threw it rather than whatever is held
	 * when it lands (T-017).
	 */
	private static final class PendingHit
	{
		final int lands;
		final int thrownTick;
		// The tick its attack is booked as thrown on (T-059): for a projectile, two ticks before it surfaced, where its
		// thrownTick comes from its start cycle, usually the tick it surfaced. The timeline knows the attack by this one.
		final int bookedTick;
		final AttackSplats ordinary;
		final AttackSplats special;

		PendingHit(int lands, int thrownTick, int bookedTick, AttackSplats ordinary, AttackSplats special)
		{
			this.lands = lands;
			this.thrownTick = thrownTick;
			this.bookedTick = bookedTick;
			this.ordinary = ordinary;
			this.special = special;
		}
	}

	@Provides
	PvmPerformanceConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PvmPerformanceConfig.class);
	}

	@Override
	protected void startUp()
	{
		// Turned off and on again, the plugin cannot know what happened in between: Mark of Darkness and Charge read down
		// until their messages say otherwise (T-026).
		gearBonuses.resetBuffs();
		maxHits = new MaxHitCheck();
		// T-211: a hit over the shielded max ends the Hydra's shield, whatever the message says.
		maxHits.setOnExceeded(damageModifiers::onMaxExceeded);
		timelines.setClock(client::getTickCount);
		// T-135: a boss's hitpoints for its modifiers (Yama's phase 3 from a third), as counted here.
		damageModifiers.setHitpoints(index -> new int[]{health.remaining(index, tick()), health.maxHp(index)});
		SettingsMigrations.run(SettingsMigrations.Settings.of(configManager));
		overlayManager.add(loadoutOverlay);
		overlayManager.add(partyOverlay);

		panel = new PvmPerformancePanel(this);
		final BufferedImage icon = ImageUtil.loadImageResource(getClass(), "/com/pvmlogs/panel_icon.png");
		navButton = NavigationButton.builder()
			.tooltip(PvmPerformanceConfig.DISPLAY_NAME)
			.icon(icon)
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);

		dataDirectory = openDataDirectory();
		debug.setDirectory(dataDirectory);
		monsterStats.startUp(dataDirectory);
		if (config.debugLogging())
		{
			debug.start();
		}
		// T-124: the party message, and the dev loopback when the dev launcher asks for it (never on a hub build).
		wsClient.registerMessage(LuckVsSkillUpdate.class);
		// T-254: party members' specials, so their drains don't wait on RuneLite's Special Attack Counter or Better Party
		// Defence being on here. RuneLite's own class: registering it again is harmless, and it's never unregistered, since
		// that would stop the counter's while it runs (Better Party Defence does the same).
		wsClient.registerMessage(SpecialCounterUpdate.class);
		partyEcho = PartyShare.echoEnabled(System.getProperty(PartyShare.ECHO_PROPERTY), BuildInfo.describe());
	}

	/**
	 * The plugin's data folder, {@code ~/.runelite/plugin-data/<INTERNAL_NAME>/}. Null if RuneLite can't give one: the
	 * plugin still runs, without debug files or the monster cache.
	 */
	private Filepath openDataDirectory()
	{
		try
		{
			return getPluginDirectory();
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Luck vs Skill: no data folder, so debug files are off", e);
			return null;
		}
	}

	@Override
	protected void shutDown()
	{
		wsClient.unregisterMessage(LuckVsSkillUpdate.class);
		partyBoard.clear();
		partyRoom = null;
		overlayManager.remove(loadoutOverlay);
		overlayManager.remove(partyOverlay);
		clientToolbar.removeNavigation(navButton);
		panel = null;
		navButton = null;
		// This session's timelines go with it (T-035): they are never saved.
		timelines.clear();
		current = null;
		lastFinished = null;
		boxTick = NEVER;
		countedProjectiles.clear();
		recentTiles.clear();
		expectedByTick.clear();
		rowIndexByTick.clear();
		aimedByTick.clear();
		// Both re-read from scratch: a stale energy reading across a reset would look like a special the moment the bar came
		// back lower than it was.
		unspentSpecDrops.clear();
		specWeaponByDrop.clear();
		specThrowTick = NEVER;
		specThrowNpcIndex = -1;
		pendingSpecial = null;
		specEnergy = -1;
		recentSpecDrops.clear();
		weaponByTick.clear();
		meleeByTick.clear();
		spellByTick.clear();
		engagedNpcs.clear();
		gearChangeTicks.clear();
		modifiersByTick.clear();
		splatMaxByTick.clear();
		lastHitsplatTick.clear();
		burstLanded.clear();
		bursts.clear();
		pendingMineHits.clear();
		drain.clear();
		damageModifiers.clear();
		health.clear();
		xpLedger.clear();
		targetIds.clear();
		Arrays.fill(lastSkillXp, 0);
		nightmareBoss = null;
		targetNpc = null;
		debug.stop();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		handleConfigChanged(event);
	}

	private void handleConfigChanged(ConfigChanged event)
	{
		if (!PvmPerformanceConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}
		if (!"debugLogging".equals(event.getKey()))
		{
			return;
		}
		if (config.debugLogging())
		{
			debug.start();
		}
		else
		{
			debug.stop();
		}
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		handleHitsplatApplied(event);
	}

	private void handleHitsplatApplied(HitsplatApplied event)
	{
		final Actor actor = event.getActor();
		final Hitsplat hitsplat = event.getHitsplat();
		final long now = System.currentTimeMillis();
		if (actor instanceof NPC && hitsplat.isMine() && !EncounterGroup.isIgnored(((NPC) actor).getId()))
		{
			final NPC npc = (NPC) actor;
			// T-153: the core's damage, passed on fivefold to a Warden whose core is out: her hitpoints, but not an attack of
			// the player's on her. The attack's own splat is the one on the core, beside it.
			final boolean passedOn = coreDamagePassedOn(npc.getId(), hitsplat.getAmount());
			// Every splat of mine, before anything judges it (T-049): a special's own is picked from them by its tick and the
			// order they arrive in, as RuneLite's special attack counter picks it.
			if (!passedOn)
			{
				drain.onMyHitsplat(npc, hitsplat.getAmount());
			}
			// A hit into the Leviathan's wound breaks its stun (T-057).
			if (damageModifiers.hasModifiers(npc))
			{
				damageModifiers.onMyHitsplat(npc);
			}
			// A special's delayed splat before anything else (T-037): the ancient godsword's 25, eight ticks after its hit,
			// would otherwise open a burst and book an attack, or be weighed as the thrall's.
			if (onDelayedSpecialSplat(npc, hitsplat.getAmount(), now))
			{
				return;
			}
			// T-153: one no attack of the player's could deal, which the game nonetheless shows as his. Kept out of his damage,
			// counted on the target, and opening no fight.
			if (!passedOn && notAnAttack(hitsplat.getAmount(), combatCalc.maxHit(npc.getId()),
				combatCalc.specialAttackMaxHit(npc.getId())))
			{
				onSplatNoAttackMade(npc, hitsplat);
				return;
			}
			// The tick the attack this splat finishes was thrown on, from the experience it paid: asked before the splat spends
			// it. What books a shot whose projectile was never taken as mine (T-021).
			// T-255: nothing tells a thrall's splat from the player's now (isMine() passes both). One small enough to be a
			// thrall's while one is out teaches the ledger nothing; the core's passed-on damage was paid by the core's splat.
			final boolean thrallSized = hitsplat.getAmount() <= THRALL_MAX_HIT
				&& client.getVarbitValue(VarbitID.ARCEUUS_RESURRECTION_ACTIVE) == 1;
			// T-258: and unless an award paid just that much, it is no award's: it neither books the attack the award is
			// waiting on nor spends it. Eric's log of 2026-12-09 20:46 ([472], build 64d6f7b): a Purging staff cast at a Void
			// Flare, booked nowhere in the flare's fight (attempts=0, damage=73). A cast with no projectile is booked by
			// its award alone, and a thrall's splat on Yama in the ticks between the drop and the landing took it.
			// T-263: never a 0. No XP tells a thrall's 0 from a miss of the player's, and called a thrall's (T-260) his melee
			// misses opened no burst and went unbooked with a thrall out. A 0 is left to the cooldown rule below.
			final boolean thralls = thralls(hitsplat.getAmount(), thrallSized,
				xpLedger.paidExactly(hitsplat.getAmount(), tick()));
			final int paidOnTick = thralls ? NEVER : xpLedger.attackTickFor(hitsplat.getAmount(), tick());
			// Whether Ranged or Magic paid it (T-136), asked here for the same reason: once the splat is spent below, the award
			// that paid it is used up and no longer answers (T-137: the Judge's casts kept booking as Emberlight blows).
			final boolean paidByShot = xpLedger.paidAsShot(hitsplat.getAmount(), tick());
			if (!passedOn && !thralls)
			{
				xpLedger.spend(hitsplat.getAmount(), tick(), !thrallSized, npc.getId());
			}
			// T-226: a hitsplat of an ordinary attack over the most one could deal opens a state with no signal of its own (the
			// Hueycoatl's braziers, +30%).
			if (!passedOn && damageModifiers.opensOnHitOverMax(npc) && ordinarySplatNow(tick()))
			{
				damageModifiers.onHitOverMax(npc, hitsplat.getAmount(), recentSplatMax(npc.getId(), tick()));
			}
			final int previousMineTick = lastMineHitsplatTick;
			lastMineHitsplatTick = tick();
			// T-154: a fight this splat opens reads the overhead bar at the tick's end, not before the splat is counted.
			openingSplatIndex = npc.getIndex();
			if (!inFight() || current.getTargetIndex() != npc.getIndex())
			{
				if (!playerDeath.opensFights(tick()))
				{
					return;
				}
				if (!isAttackable(npc))
				{
					return;
				}
				if (swattedAddOfOpenBoss(npc, now, isAoeCollateral(npc, previousMineTick)))
				{
					// Swatted in passing (T-084): the boss's fight stays open, and the add's damage, unscored, is nobody's.
					final List<PendingHit> flew = pendingMineHits.remove(npc.getIndex());
					// A melee blow at it is seen only here, where a shot was booked from its projectile (T-086: an axe at a
					// Maggot King larva that had landed). Booked as an attack at the add: a tick in the boss's fight, with the
					// weapon on cooldown after it.
					if ((flew == null || flew.isEmpty()) && combatCalc.isMeleeEquipped()
						&& !withinTicks(tick(), lastAddBlowTick, 1))
					{
						lastAddBlowTick = tick();
						recordAttackObserved(false, npc);
					}
					return;
				}
				if (isAoeCollateral(npc, previousMineTick))
				{
					recordExtraTarget(npc, hitsplat.getAmount(), now);
					return;
				}
				// T-180: a weak add with no boss fight open (a Scavenger beast, Kephri's egg before her): no fight.
				if (swatOf(npc) == Swat.NO_FIGHT)
				{
					final List<PendingHit> flew = pendingMineHits.remove(npc.getIndex());
					if ((flew == null || flew.isEmpty()) && combatCalc.isMeleeEquipped()
						&& !withinTicks(tick(), lastAddBlowTick, 1))
					{
						lastAddBlowTick = tick();
						recordAttackObserved(false, npc);
					}
					noteWeakAdd(npc, false);
					return;
				}
				// T-239: fights are for bosses only. T-267: the DPS box still takes it as its target, as a fight just ended
				// (Eric, 2026-12-11: no "vs" line against an ordinary monster; after a boss, the boss's figures stayed up).
				if (isMonster(npc))
				{
					boxTarget = boxOn(Text.removeTags(npc.getName()), npc.getId(), npc.getIndex(), now);
					boxTick = tick();
					return;
				}
				startFight(npc, now);
			}
			// The held fight's target hit on its own index before any spawn was seen for it (T-088): back.
			if (away != null && npc.getIndex() == away.npcIndex && npc.getIndex() == current.getTargetIndex())
			{
				resumeFight(npc);
			}
			noteBossAttacked(npc);
			// After a trip (T-088): the first overhead bar on the target says whether it is still the one left part-way down.
			// Read with this splat, before its damage is counted: a fresh one shows more of its bar than the fight has left.
			if (barCheckOnReturn && npc.getIndex() == current.getTargetIndex())
			{
				barCheckOnReturn = false;
				final int left = health.remaining(npc.getIndex(), tick());
				final boolean fresh = BossAway.freshOnReturn(npc.getHealthRatio(), npc.getHealthScale(), left,
					current.getMaxHp());
				if (fresh)
				{
					finalizeFight(false, returnLastSeenMillis, "a fresh one on return: the one left was another's kill or reset");
					// Nothing carried to it: what was counted, and drained, was the other one's.
					health.forget(npc.getIndex());
					damageByIndex.remove(npc.getIndex());
					drain.forget(npc);
					startFight(npc, now);
				}
			}
			// Hitsplats arriving together are one attack: a claw special lands four across two ticks, a dark bow two on one.
			// Grouped by adjacency, and nothing swings faster than two ticks, so no two real attacks merge.
			final int tick = tick();
			// T-260: a thrall's splat (T-258's test) is no part of any attack of the player's. It neither opens a burst nor
			// holds one open (one a tick after a blowpipe's dart ran that dart's burst into the next dart's), and it lands
			// nothing: Eric's Yama fights of 2026-12-09 21:49 read hits=20 on attempts=15, and STATS CHECK called the boss's
			// stats wrong.
			final Integer seen = thralls ? null : lastHitsplatTick.put(npc.getIndex(), tick);
			final AttackSplats.Burst open = bursts.get(npc.getIndex());
			// Or a single-hit melee weapon's second splat at a boss whose slam is punished (T-086): the punish and the weapon's
			// own swing a tick apart are two attacks, not one blow's two splats.
			final boolean newBurst = !thralls && (seen == null || tick - seen > 1
				|| punishRuleFor(npc.getId()) != null && combatCalc.isMeleeEquipped() && burstBooked.contains(npc.getIndex())
				&& secondSplatIsOwnAttack(open, tick));
			if (newBurst)
			{
				burstLanded.remove(npc.getIndex());
				burstBooked.remove(npc.getIndex());
			}
			// The first hitsplat of the burst to actually deal damage is what makes its attack a landed one. A claw special that
			// opens with a zero and then connects still landed once.
			final boolean alreadyLanded = burstLanded.contains(npc.getIndex());
			final boolean landedAttack = lands(hitsplat.getAmount(), alreadyLanded, thralls);
			if (landedAttack)
			{
				burstLanded.add(npc.getIndex());
			}
			// Whether this hitsplat is one of MY projectiles landing. Consumed here rather than further down because the resolve
			// below depends on it.
			final PendingHit flight = consumePending(npc.getIndex());
			final boolean arrivedFromFlight = flight != null;
			// KNOWN-WRONG, deliberately: this resolves on ANY hitsplat of mine, so a melee blow can resolve a projectile still
			// in the air. The melee attack then books its own too, so the tick adds both and the total comes out right by luck -
			// and would not if the target died in between. It is left this way because the obvious fix is worse, and
			// deliberately left that way for now - see "the melee blow that resolved a crossbow" in CODE_NOTES.md. Gating it on
			// arrivedFromFlight was tried and reverted: it made ranged resolution depend on the landing-tick estimate being
			// accurate, and where that missed, the expectation was never counted at all. Magic did not show it because a cast
			// has a SECOND route through recordSplash, which is what proved the cause. Trading a total that is right by luck for
			// one that is silently short is the worse bargain; the real fix is to match a held sample to its own landing tick.
			// What it had just before this splat (T-103), for the attack landing now: its own damage is counted further down.
			// T-146: its overhead bar as the splat lands. T-154: read at the tick's end, once every splat of this tick is
			// counted: the bar already shows them all as the first arrives.
			overheadBarDue(npc);
			noteCapBeforeLanding(npc.getIndex());
			resolvePendingSample(npc.getIndex());
			// A cast waiting on an answer has it the moment one of my hitsplats DEALS DAMAGE to the NPC it was aimed at; nothing
			// later can unsay that. A zero is deliberately taken as a splash rather than a hit that rolled nothing - not
			// strictly true, but rare, and it makes damage dealt the single question both witnesses answer.
			if (hitsplat.getAmount() > 0)
			{
				for (PendingCast cast : castsAwaiting)
				{
					// The oldest unanswered cast on this NPC is the one that landed: they resolve in the order they were thrown.
					if (cast.npcIndex == npc.getIndex() && !cast.connected)
					{
						cast.connected = true;
						break;
					}
				}
			}
			// A zero is a miss, which is what arms the confliction gauntlets for the next cast against this same enemy.
			if (combatCalc.usesConflictionGauntlets())
			{
				combatCalc.noteMagicResolved(npc.getIndex(), hitsplat.getAmount() == 0);
			}
			// The TYPE, because the amount alone cannot say where a hitsplat came from. Pairs carrying the same number on one
			// tick looked like one splat arriving twice and were burning claws: three hitsplats to a special, split across
			// two ticks, which the burst logic already books as the single attack it is. A thrall, a bleed, poison and a max
			// hit all carry their own type, and telling those apart from a real hit of the player's is the whole question
			// whenever measured damage and attacks disagree.
			// Shield, armour, charge and poise splats are the player's attack landing on something that is not hitpoints:
			// still the attack and its weapon damage, which the expected side scores, but not the target's health. See
			// HitsplatKind.
			final boolean onHitpoints = HitsplatKind.of(true, false, hitsplat.getHitsplatType()) == HitsplatKind.PLAYER;
			// T-153: an unscored fight counts no landings: nothing was expected to land (the Scarab Swarms' "landed 1 of 0").
			// The core's damage passed on lands its attack, but deals none of its own: the core's splat carries that.
			final int weaponDamage = passedOn ? 0 : hitsplat.getAmount();
			current.recordDamageDealt(weaponDamage, now, countsLanding(landedAttack, current.isScored()));
			if (passedOn)
			{
				notePassedOn(hitsplat.getAmount());
			}
			if (!passedOn)
			{
				maxHits.splat(npc.getIndex(), tick(), hitsplat.getAmount());
			}
			// Melee, plus a projectile-less cast the animation route did not recognise; everything else is booked from its
			// projectile. That route sees misses and this one cannot, so it books first and this is only here so an unknown cast
			// animation costs the misses rather than everything. Its lag is the hit delay, since it books from the landing and
			// so is exactly as late as the spell was slow.
			final int castLag = magicHitDelay(castDistance(npc));
			final boolean unbookedCast = combatCalc.castLandsWithoutProjectile()
				&& !withinTicks(tick(), lastCastBookedTick, castLag);
			// Melee as it was when the blow was THROWN, not as the client shows it now. A swap is not wielded until the tick
			// after it, so swinging and then switching to a blowpipe left the melee hitsplat arriving while a ranged weapon was
			// on screen - the attack was never booked and its damage counted against no expectation. Only non-projectile
			// hitsplats reach here, so widening this cannot claim a ranged attack.
			final boolean meleeRecently = combatCalc.isMeleeEquipped()
				|| withinTicks(tick(), lastMeleeTick, MELEE_SWAP_GRACE_TICKS);
			// A ranged or magic splat that arrived as no projectile of mine: one whose projectile was not taken as mine, which
			// target switching causes (T-021: the Abyssal Sire's respiratory systems on 78, 82 and 100, each paid for by a
			// Ranged drop four ticks before). Booked from the drop's tick when the experience paid for it.
			final int shot = arrivedFromFlight ? NEVER : unseenShotThrown(npc.getIndex(), tick, paidOnTick);
			// Paid for by Ranged or Magic, it was a shot or a cast whatever is in hand now (T-136: a Purging staff cast at the
			// Judge of Yama, landing with the Emberlight back in hand, was booked as a melee blow two ticks after its throw).
			final boolean paidAsShot = shot != NEVER && paidByShot;
			final boolean melee = (meleeRecently || unbookedCast) && !paidAsShot;
			final int unseenShot = melee ? NEVER : shot;
			// A melee blow seen after switching off the melee weapon is still a melee blow, a tick old (T-065); only a cast the
			// animation route missed is as late as its spell.
			final int bookingLag = unseenShot != NEVER ? tick - unseenShot
				: combatCalc.isMeleeEquipped() || !unbookedCast ? MELEE_BOOKING_LAG : castLag;
			// T-255: a thrall-sized splat that would book a blow thrown while the weapon was still on cooldown is no blow: the
			// thrall's (T-003). Its damage counts; it books nothing. Not where a slam is punished (T-086): that blow doesn't
			// wait for the cooldown.
			final boolean booked = !arrivedFromFlight && (melee || unseenShot != NEVER)
				&& !(melee && thrallSized && punishRuleFor(npc.getId()) == null
				&& thrownInCooldown(tick - bookingLag, attackDueTick, lastAttackFromProjectile))
				// T-263: nor does a thrall's splat with the weapon ready (the player dodging at Kephri, Eric's duo raid of
				// 2026-12-10: 28 and 24 attacks booked where master booked 26 and 23).
				&& !thralls && burstBooked.add(npc.getIndex());
			if (booked)
			{
				recordAttackObserved(false, npc, bookingLag, melee);
				if (unseenShot != NEVER)
				{
					// It went out on the drop's tick, which is what says the weapon was busy from then and which loadout threw it.
					lastAttackSeenTick = unseenShot;
					attackOriginTick = unseenShot;
					// T-140: and its figures are that tick's row, as a projectile's are: by its splat the weapon is often the
					// next one, its attack style a tick behind (Eric's 19:06 log: the Judge's staff casts at [977] and [987],
					// landing with the Emberlight back in hand, scored at 28 against their 54s).
					attackFromDrop = true;
				}
			}
			// Counted against what the target has left only now, after the attack it books was judged: the overkill cap reads
			// that count, and with the blow's own damage already in it a 39 on a Sire with 42 left was judged against 3 - an
			// expected 2.16 - and the blow after it, with the count at 0, against no cap at all (T-020).
			if (onHitpoints)
			{
				damageByIndex.merge(npc.getIndex(), hitsplat.getAmount(), Integer::sum);
				health.damage(npc.getIndex(), npc.getId(), hitsplat.getAmount(), tick);
				noteElementalKill(npc, tick);
			}
			countSplat(npc, tick, booked ? tick - bookingLag : NEVER, flight);
			attributeForTimeline(current, npc.getIndex());
		}
		else if (actor instanceof NPC && !hitsplat.isMine())
		{
			if (hitsplat.isOthers())
			{
				// T-264: a candidate for a special seen thrown by a player outside the party.
				drain.onOthersHitsplat((NPC) actor, hitsplat.getAmount());
			}
			onNotMineSplat((NPC) actor, hitsplat);
		}
		else if (actor != null && actor == client.getLocalPlayer())
		{
			onSplatOnMe(hitsplat, now);
		}
	}

	// T-153: how many times over a splat must pass any attack's max to be no attack at all, and the least it must be. Wide,
	// for a max the calculator has too low (T-152: the Keris partisan of amascut's 48s over a max of 31) and a hit that
	// can triple (it "retains the 1/51 chance to deal triple damage" against kalphites and scabarites, wiki, Keris
	// partisan of amascut): no real hit comes near it.
	static final int NOT_AN_ATTACK_TIMES = 5;
	static final int NOT_AN_ATTACK_LEAST = 200;

	/**
	 * T-153: whether a splat the game shows as the player's is past anything an attack of his could deal: more than
	 * {@link #NOT_AN_ATTACK_TIMES} times the larger of his weapon's and its special's max on this target, and at least
	 * {@link #NOT_AN_ATTACK_LEAST}. False when neither max is known. In Eric's raid of 2026-11-02, [33075]: a 1890 (type
	 * 16, his own) on Tumeken's Warden as the Wardens' first phase ended, three ticks after the Obelisk died, with no
	 * attack of his at her and his max 40; it opened a fight on her and counted as his. What it is, the phase change
	 * taking her down, is a guess: it came on her "dead but still standing" animation (9669).
	 */
	static boolean notAnAttack(int amount, int maxHit, int specialMaxHit)
	{
		final int most = Math.max(maxHit, specialMaxHit);
		return most > 0 && amount >= NOT_AN_ATTACK_LEAST && amount > NOT_AN_ATTACK_TIMES * most;
	}

	/**
	 * T-255: whether a blow thrown on {@code thrownTick} went out while the weapon was still on cooldown from the last
	 * attack booked, which is due on {@code attackDueTick} ({@code Integer.MIN_VALUE} for none): no blow of the
	 * player's. A projectile's own tick is known a tick less exactly, so after one the window opens a tick early
	 * (T-003, as the thrall check judged it).
	 */
	static boolean thrownInCooldown(int thrownTick, int attackDueTick, boolean lastFromProjectile)
	{
		return attackDueTick != NEVER && thrownTick < attackDueTick - (lastFromProjectile ? 1 : 0);
	}

	/**
	 * T-258, T-263: whether a splat is taken for a thrall's: small enough to be one while one is out, more than 0, and
	 * paid for by no XP award of the player's. It books no attack, lands none (T-260) and spends no award.
	 */
	static boolean thralls(int amount, boolean thrallSized, boolean paid)
	{
		return amount > 0 && thrallSized && !paid;
	}

	/**
	 * Whether this splat is the one that makes its attack a landed one: the first of its burst to deal anything. T-260:
	 * never a thrall's, which is no attack of the player's and has nothing expected to land for it.
	 */
	static boolean lands(int amount, boolean alreadyLanded, boolean thralls)
	{
		return amount > 0 && !alreadyLanded && !thralls;
	}

	/** T-153: whether a landed attack counts as one in its fight: not in an unscored one, where none was expected. */
	static boolean countsLanding(boolean landedAttack, boolean scored)
	{
		return landedAttack && scored;
	}

	/**
	 * T-153: whether a splat of the player's on this npc is the core's damage passed on to a Warden whose core is out
	 * (wiki, Core: "damage dealt to the core deals five times the damage towards the Warden"): hitpoints of hers, not an
	 * attack's. A multiple of five, so a thrall's 1 to 3 is never taken for one. In Eric's raid every one of her 25
	 * such splats came on the tick of his splat on the core, a fifth of it: 42 and 210, 48 and 240, 12 and 60.
	 */
	static boolean coreDamagePassedOn(int npcId, int amount)
	{
		return (npcId == NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED || npcId == NpcID.TOA_WARDEN_TUMEKEN_PHASE2_EXPOSED)
			&& amount >= 5 && amount % 5 == 0;
	}

	/**
	 * T-177: whether a Warden going from {@code fromId} to {@code toId} is her core closing: from her exposed form back to
	 * her poise ones. At [84213] and [84315] of Eric's duo Tombs of 2026-11-04 (build {@code 8e328d6}) an attack thrown at
	 * the core two ticks before was still in the air: it made no splat anywhere and her bar didn't move, but it was resolved
	 * by her next splat, poise, and scored as the core's certain 48 against a 0.
	 */
	static boolean coreClosed(int fromId, int toId)
	{
		return (fromId == NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED || fromId == NpcID.TOA_WARDEN_TUMEKEN_PHASE2_EXPOSED)
			&& WardensPhase2.poise(toId);
	}

	/**
	 * T-177: the attacks scored against the core still in the air at this warden, nulled as an attack whose target died in
	 * the air is ({@link #dropPendingSamples}): nothing expected and out of the accuracy's count, its tick still spent.
	 */
	private int nullCoreAttacksInTheAir(int npcIndex)
	{
		int nulled = 0;
		for (Iterator<PendingSample> it = pendingSamples.iterator(); it.hasNext(); )
		{
			final PendingSample sample = it.next();
			if (!landsNowhere(sample.npcIndex, sample.scoredNpcId, npcIndex))
			{
				continue;
			}
			it.remove();
			nulled++;
			if (sample.fight != null)
			{
				sample.fight.recordAttackNulled();
			}
		}
		return nulled;
	}

	/** T-177: whether an attack scored against {@code scoredNpcId} lands on a warden wearing {@code liveId}, core closed. */
	static boolean coreClosedFor(int scoredNpcId, int liveId)
	{
		return WardensPhase2.kindOf(scoredNpcId) == WardensPhase2.Kind.CORE
			&& WardensPhase2.poise(liveId);
	}

	/** T-177: whether an attack in the air at this index, scored against this npc, lands nowhere as her core closes. */
	static boolean landsNowhere(int sampleIndex, int scoredNpcId, int closingIndex)
	{
		return sampleIndex == closingIndex && WardensPhase2.kindOf(scoredNpcId) == WardensPhase2.Kind.CORE;
	}

	private void notePassedOn(int amount)
	{
		final int tick = tick();
		if (passedOnTick != tick)
		{
			settleUnseenCoreHit(true);
			passedOnTick = tick;
			passedOnAmount = 0;
		}
		passedOnAmount += amount;
		passedOnFight = current;
	}

	/**
	 * T-177: a core hit passed on to a Warden whose own splat on the core never came: its damage is the passed-on's
	 * fifth, so the core's part adds up. Eric's killing hit at [84419] of his 11-04 log: her last 200 passed on, and no
	 * splat on the core (the passed-on, 5940, is 5 x the core's 1148 and that hit's 40). Settled once that tick's splats
	 * are all in (the next tick's start at the latest), or now, as the fight closes.
	 */
	private void settleUnseenCoreHit(boolean now)
	{
		if (passedOnTick == NEVER)
		{
			return;
		}
		final int tick = tick();
		if (coreSplatTick == passedOnTick)
		{
			passedOnTick = NEVER;
			return;
		}
		if (!now && tick <= passedOnTick)
		{
			return;
		}
		final int core = unseenCoreHit(passedOnAmount);
		final Fight fight = passedOnFight;
		passedOnTick = NEVER;
		if (fight == null || fight.isEnded() || core <= 0)
		{
			return;
		}
		final long millis = System.currentTimeMillis();
		fight.recordExtraTarget(core, millis, false, false);
	}

	/** T-177: the core hit a passed-on total was, five times over (wiki, Core). */
	static int unseenCoreHit(int passedOn)
	{
		return passedOn > 0 ? passedOn / 5 : 0;
	}

	/** T-153: a splat of {@link #notAnAttack}: counted on the target, in no one's damage, and opening no fight. */
	private void onSplatNoAttackMade(NPC npc, Hitsplat hitsplat)
	{
		final int tick = tick();
		final int amount = hitsplat.getAmount();
		health.damage(npc.getIndex(), npc.getId(), amount, tick);
		damageByIndex.merge(npc.getIndex(), Math.max(0, amount), Integer::sum);
	}

	/**
	 * A splat on the local player (T-018), classified by {@link HitsplatKind#onPlayer}: a hit or damage over time keeps
	 * an open fight going. Heals and splats that leave hitpoints alone count nowhere.
	 */
	private void onSplatOnMe(Hitsplat hitsplat, long now)
	{
		final HitsplatKind kind = HitsplatKind.onPlayer(hitsplat.getHitsplatType());
		if (!inFight())
		{
			return;
		}
		if (kind == HitsplatKind.HIT_TAKEN || kind == HitsplatKind.DAMAGE_OVER_TIME)
		{
			current.keepOpen(now);
		}
	}

	/**
	 * T-211: the boss's states shown where the time went (the Hydra's shield) go into the fight's record as it ends, read
	 * by its npc's index (the Hydra keeps hers through every form). Shown only: they move no other figure.
	 */
	private void recordShownStates(Fight fight)
	{
		// T-215: a state's end missed (a hit over its max while it held): the fight's luck is held back.
		for (String warning : damageModifiers.warnings(fight.getTargetIndex()))
		{
			fight.addStatsWarning(warning);
		}
	}

	/**
	 * A splat on the fight's target that {@code isMine()} does not claim: burn,
	 * poison, venom, bleed, a heal, another player's hit, or a type not known here.
	 * Each is counted against the target's health where it changes it, kept on the
	 * fight under its own heading, and logged with its type number - never as the
	 * player's damage, hits or attacks. Splats on anything else are not this
	 * fight's business.
	 */
	private void onNotMineSplat(NPC npc, Hitsplat hitsplat)
	{
		// The current fight's target, or the room's boss while the fight is on one of its adds (T-108).
		final Fight fight = bookedFightFor(npc);
		if (fight == null)
		{
			return;
		}
		final int index = npc.getIndex();
		final int amount = hitsplat.getAmount();
		final int type = hitsplat.getHitsplatType();
		final int tick = tick();
		// T-106: another's splat with no other player there is the room's (Araxxor's Ruptura explosions, his own cleave).
		final int others = hitsplat.isOthers() ? otherPlayersNear() : 0;
		final int leftBefore = health.remaining(index, tick);
		// T-219: a mechanic's damage is the room's even with other players there (the P3 Warden's skull, a 200 as she comes
		// back): a boss rule says so.
		final BossRules.RoomDamageRule mechanic = hitsplat.isOthers() && others > 0 ? mechanicRuleFor(npc, amount, leftBefore)
			: null;
		final HitsplatKind kind = mechanic != null ? HitsplatKind.ROOM
			: RoomDamage.kindOf(HitsplatKind.of(false, hitsplat.isOthers(), type), others);
		switch (kind)
		{
			case DAMAGE_OVER_TIME:
				// Damage over time is the target's health going down with no attack behind it: no activity, no hit, no attempt.
				fight.recordDotDamage(amount, type);
				// A burn splat shows how many burn stacks the Maggot King carries, which take off its magic defence (T-087).
				damageModifiers.onBossDot(npc, HitsplatKind.typeName(type), amount);
				break;
			case HEAL:
				fight.recordHeal(amount);
				health.heal(index, npc.getId(), amount, tick);
				// T-041: Vardorvis heals off his melee and spikes, not his axes: that is how they are told apart.
						damageByIndex.compute(index, (i, v) -> Math.max(0, (v == null ? 0 : v) - Math.max(0, amount)));
				break;
			case OTHER_PLAYER:
				if (coreDamagePassedOn(npc.getId(), amount)) // T-219: in others' at a fifth, as the player's own core hits are
				{
					fight.recordOthersCore(amount);
					break;
				}
				fight.recordOthersDamage(amount);
				break;
			case ROOM:
				// T-131: under the rule that names it.
				fight.recordRoomDamage(amount, mechanic != null ? mechanic.name : roomSourceName(npc, amount, leftBefore));
				break;
			default:
				if (othersShield(kind, others))
				{
					fight.recordOthersDamage(amount);
				}
				break;
		}
		if (kind.damagesTarget())
		{
			health.damage(index, npc.getId(), amount, tick);
			damageByIndex.merge(index, Math.max(0, amount), Integer::sum);
		}
	}

	/**
	 * T-268: whether a splat is another player's hit on something other than hitpoints: a shield, an armour, a charge
	 * or a poise (the others' types marked {@code notHitpoints}: 19, 21, 23, 25 and 54). It is their damage, as the
	 * player's own such hit is the player's, and it was dropped: Kephri's shield showed the partner's damage as almost
	 * none (Eric's duo, 2026-12-10: 91 type-19 splats worth 1,055 in master's log, {@code others 0} in every shield
	 * phase). With nobody there to have dealt it, or a type with no owner (11, "alt charge"), it stays out. It takes no
	 * hitpoints, so the target's health is left alone ({@code damagesTarget()} is false for the kind).
	 *
	 * @param others the players in the scene besides the local player when the game shows the splat as another's
	 *               ({@code Hitsplat.isOthers()}), else 0
	 */
	static boolean othersShield(HitsplatKind kind, int others)
	{
		return kind == HitsplatKind.NO_HEALTH_EFFECT && others > 0;
	}

	/**
	 * The fight a splat on this npc is booked to (T-108): the current fight, on its
	 * target; while the current fight is on an add of a grouped room, the boss's
	 * latest fight in the room for a splat on the boss; else null. Before, every
	 * splat on Araxxor while the player was on an araxyte went uncounted: the room's
	 * explosions, his cleave, the burn. His kill came out 1 to 17 short of his bar.
	 */
	private Fight bookedFightFor(NPC npc)
	{
		if (!inFight())
		{
			return null;
		}
		return npc.getIndex() == current.getTargetIndex() ? current : roomBossFight(npc);
	}

	/**
	 * While the current fight is on an add, the room's latest fight on this npc
	 * if it is a part of that add's boss (T-108); null otherwise. That fight
	 * ended when the player turned to the add, and the room is still open: the
	 * boss's hitpoints went on falling, so what took them is the boss's. One with
	 * no attempts was never kept, so it is passed over.
	 */
	private Fight roomBossFight(NPC npc)
	{
		return roomBossFight(currentEncounter, current, npc.getIndex(), npc.getId());
	}

	/** {@link #roomBossFight(NPC)} on its parts, for the tests. */
	static Fight roomBossFight(Encounter room, Fight current, int npcIndex, int npcId)
	{
		// The boss while the player is on its add (T-108), or another part of a SEPARATE group, the other titan (T-122).
		if (current == null || current.isEnded() || room == null || room.isEnded()
			|| !(EncounterGroup.isBossOfAdd(npcId, current.getTargetId())
			|| EncounterGroup.isPartnerPart(npcId, current.getTargetId())))
		{
			return null;
		}
		final List<Fight> fights = room.getFights();
		for (int i = fights.size() - 1; i >= 0; i--)
		{
			final Fight f = fights.get(i);
			if (f != current && f.getTargetIndex() == npcIndex && f.getAttempts() > 0)
			{
				return f;
			}
		}
		return null;
	}

	/** T-131: the name of the roomDamage rule a room splat on this npc fits, as RoomDamage.ruleFor picks it; null for none. */
	private String roomSourceName(NPC npc, int amount, int leftBefore)
	{
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		final BossRules.Boss boss = rules == null ? null : rules.forNpc(npc.getId());
		final BossRules.RoomDamageRule rule = boss == null ? null
			: RoomDamage.ruleFor(boss.roomDamage, amount, leftBefore, state -> damageModifiers.isOpen(npc, state));
		return rule == null ? null : rule.name;
	}

	/** T-219: the boss rule that makes another's splat on this npc the room's even with others there, or null. */
	private BossRules.RoomDamageRule mechanicRuleFor(NPC npc, int amount, int leftBefore)
	{
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		final BossRules.Boss boss = rules == null ? null : rules.forNpc(npc.getId());
		return boss == null ? null : RoomDamage.mechanicFor(boss.roomDamage, amount, leftBefore,
			state -> damageModifiers.isOpen(npc, state));
	}

	/** The players in the scene besides the local player (T-106): whether another's splat can be another player's. */
	private int otherPlayersNear()
	{
		return othersIn(client.getTopLevelWorldView().players(), client.getLocalPlayer());
	}

	/** The players in a scene besides {@code me} (T-106, T-110). */
	static int othersIn(Iterable<? extends Player> players, Player me)
	{
		int n = 0;
		for (Player p : players)
		{
			if (p != null && p != me)
			{
				n++;
			}
		}
		return n;
	}

	/**
	 * Counts a splat the player's path kept against the attack it belongs to
	 * (T-017). A booked blow or a projectile arriving starts an attack's count;
	 * a splat beside it on its tick, or on the next, is one more of its splats.
	 *
	 * @param bookedThrownTick the tick a blow this splat booked was thrown on,
	 *                         or {@code Integer.MIN_VALUE} if it booked none
	 * @param flight           the projectile attack this splat arrived as, or null
	 */
	private void countSplat(NPC npc, int tick, int bookedThrownTick, PendingHit flight)
	{
		final int index = npc.getIndex();
		if (flight != null)
		{
			bursts.put(index, new AttackSplats.Burst(flight.thrownTick, tick, flight.ordinary, flight.special,
				AttackSplats.specialNear(recentSpecDrops, flight.thrownTick), flight.bookedTick));
			return;
		}
		if (bookedThrownTick != NEVER)
		{
			final PendingHit blow = attackThrownOn(bookedThrownTick, tick, npc.getId(), bookedThrownTick);
			bursts.put(index, new AttackSplats.Burst(bookedThrownTick, tick, blow.ordinary, blow.special,
				AttackSplats.specialNear(recentSpecDrops, bookedThrownTick)));
			return;
		}
		final AttackSplats.Burst burst = bursts.get(index);
		if (burst == null || !burst.belongsOn(tick))
		{
			// Not landing beside any attack this plugin saw go out, so there is nothing to count it against.
			bursts.remove(index);
			return;
		}
		refreshSpecial(burst);
		burst.give(tick);
	}

	/**
	 * The splats an attack thrown on this tick puts on this npc, read from the
	 * weapons held around the throw rather than from what is held when its
	 * splats land: a special is thrown with the claws, which are usually swapped
	 * out again by then. A swap is taken as wielded from the tick after it, as
	 * recordAttackObserved takes it, so the weapon held at the end of the tick
	 * before the throw; that tick's, and the weapon held now, are asked as well,
	 * and the larger count kept, so a switch never costs an attack its own
	 * splats.
	 */
	private PendingHit attackThrownOn(int thrownTick, int lands, int npcId, int bookedTick)
	{
		final List<Integer> held = new ArrayList<>();
		for (int t = thrownTick - 1; t <= thrownTick; t++)
		{
			final Integer weapon = weaponByTick.get(t);
			if (weapon != null && !held.contains(weapon))
			{
				held.add(weapon);
			}
		}
		final int now = combatCalc.equippedWeaponId();
		if (!held.contains(now))
		{
			held.add(now);
		}
		AttackSplats ordinary = null;
		AttackSplats special = null;
		for (int weapon : held)
		{
			ordinary = AttackSplats.atLeast(ordinary, combatCalc.splatsPerAttack(npcId, false, weapon));
			special = AttackSplats.atLeast(special, combatCalc.splatsPerAttack(npcId, true, weapon));
		}
		return new PendingHit(lands, thrownTick, bookedTick, ordinary, special);
	}

	// The energy can be read after the attack's first splat, so an attack counted as ordinary may turn out a special.
	private void refreshSpecial(AttackSplats.Burst burst)
	{
		if (!burst.isSpecial() && AttackSplats.specialNear(recentSpecDrops, burst.thrownTick()))
		{
			burst.markSpecial();
		}
	}

	private int tick()
	{
		return client.getTickCount();
	}

	/** Whether a fight is open: one started and not ended. */
	private boolean inFight()
	{
		return current != null && !current.isEnded();
	}

	/** Closes the tick's experience into an award. Run first in the tick. */
	private void trackXp()
	{
		final int tick = tick();
		delayedSplats.prune(tick);
		final boolean[] cannotReport = new boolean[XpLedger.SKILLS.length];
		for (int i = 0; i < cannotReport.length; i++)
		{
			cannotReport[i] = client.getSkillExperience(XpLedger.SKILLS[i]) >= MAX_XP;
		}
		// The fight's target, or what the player is aimed at: a melee blow pays its drop the tick before its splat opens
		// the fight, and read against no target its bonus would be missing.
		int targetId = inFight() ? targetLiveId : -1;
		int targetIndex = inFight() ? current.getTargetIndex() : -1;
		final Player me = client.getLocalPlayer();
		// Or rather what the player is aimed at, when that is an npc (T-086, T-092): the drop is on the attack's tick, so it
		// pays at the bonus of the npc that attack was on. A shot at a Maggot King larva read at the King's x2.45 was
		// undecodable, and Eric's axe on Araxxor between shots at an araxyte was read at the araxyte's bonus.
		if (me != null && me.getInteracting() instanceof NPC)
		{
			targetId = ((NPC) me.getInteracting()).getId();
			targetIndex = ((NPC) me.getInteracting()).getIndex();
		}
		final MonsterStatsProvider.MonsterStats stats = targetId < 0 ? null : monsterStats.get(targetId);
		final XpLedger.Award award = xpLedger.close(tick, targetId, stats == null ? 1.0 : stats.getXpMultiplier(),
			cannotReport);
		// A cast that is not an attack (Vengeance, a thrall, Death Charge; T-024) pays Magic the ledger takes out before
		// the award, so it can neither make one nor raise the contradiction below.
		inferMark(tick, xpLedger.castNote(), xpLedger.castMagic());
		if (award != null)
		{
			// T-136: the drop is on the attack's tick, so it proves a throw before its booking arrives.
			xpThrowTick = tick;
			xpThrowNpcIndex = targetIndex;
			noteThrowKnown(tick, targetIndex);
			bookSplash(award, tick);
		}
		xpLedger.expire(tick);
	}

	/**
	 * Writes the last few thousand log lines to a file, with the setup that
	 * produced them at the top.
	 *
	 * <p>Called from the side panel, so it runs on Swing's thread: the loadout
	 * has to be read on the client's, and the file written on neither.
	 */
	void saveDebugLog()
	{
		clientThread.invoke(() ->
		{
			// T-256: the build line (the saved log's own header) and the gear worn, with ids; master keeps the rest.
			final List<String> header = Collections.singletonList(combatCalc.describeWorn());
			executor.execute(() ->
			{
				final Filepath written = debug.saveRecent(header);
				clientThread.invoke(() -> client.addChatMessage(ChatMessageType.CONSOLE,
					PvmPerformanceConfig.DISPLAY_NAME, savedMessage(written), null));
			});
		});
	}

	/**
	 * What the chat box says after Save debug log. T-285 (Eric, 2026-12-20: "make sure that the chat messaged 'saved as'
	 * includes the directory that it's saved in"): the file's name and then its folder, as RuneLite gives the plugin's
	 * directory, with a space between so the line can wrap there. Shown in the player's own chat box only; nothing is sent.
	 */
	static String savedMessage(Filepath written)
	{
		return written == null ? "Nothing to save yet - fight something first."
			: "Saved the recent debug log as " + written.getFileName() + " in " + written.getParent();
	}

	// Catches a spell cast by hand onto an NPC. The autocast varbit only knows about autocasting, so a spell clicked while
	// holding a powered staff would otherwise be reported as the staff's own attack.
	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		handleMenuOptionClicked(event);
	}

	private void handleMenuOptionClicked(MenuOptionClicked event)
	{
		noteDartsLoaded(event);
		// Any click on an NPC, whatever it ordered: attacking it, casting on it, or firing at it. What matters is that I
		// aimed something at that NPC.
		final NPC clicked = event.getMenuEntry().getNpc();
		if (clicked != null)
		{
			clickedNpcIndex = clicked.getIndex();
			clickedNpcTick = tick();
			engagedNpcs.put(clicked.getIndex(), tick());
		}
		if (event.getMenuAction() != MenuAction.WIDGET_TARGET_ON_NPC || !client.isWidgetSelected())
		{
			return;
		}
		final Widget selected = client.getSelectedWidget();
		if (selected == null || selected.getName() == null)
		{
			return;
		}
		final Spell spell = Spell.forDisplayName(Text.removeTags(selected.getName()));
		if (spell != null)
		{
			combatCalc.recordManualCast(spell);
		}
	}

	@Subscribe
	public void onProjectileMoved(ProjectileMoved event)
	{
		handleProjectileMoved(event);
	}

	private void handleProjectileMoved(ProjectileMoved event)
	{
		// Magic and ranged fire a projectile before impact. Recognising mine lets a fight begin on my first cast even if it
		// splashes.
		final Projectile projectile = event.getProjectile();
		final Player me = client.getLocalPlayer();
		final Actor target = projectile.getTargetActor();
		if (me == null || !(target instanceof NPC))
		{
			return;
		}
		if (countedProjectiles.put(projectileKey(projectile, (NPC) target), tick()) != null)
		{
			return; // this projectile was already counted on an earlier frame
		}
		final Actor source = projectile.getSourceActor();
		// A thrall's projectile is nobody's attack of mine. Ours name no source in practice and set off beside the player,
		// so "from my tile" would take some for his shots. (T-255: its splat counts as the player's.)
		if (source == null && Thralls.PROJECTILES.contains(projectile.getId()))
		{
			// T-258: and one of the thrall's attacks going out.
			thrallAttack(((NPC) target).getIndex());
			return;
		}
		// T-204: a cannonball is never an attack of the player's, whoever's cannon fired it. It sets off beside the player
		// standing at his cannon, so "from my tile" took some for his shots. (T-246: its splat counts as the player's.)
		if (source == null && CANNONBALLS.contains(projectile.getId()))
		{
			return;
		}
		if (!isProjectileMine(projectile, me, target))
		{
			// T-145: what flew as a special went out, for the next log to name Soul Rend's projectile, if it has one.
			if (specThrowTick != NEVER && tick() - specThrowTick <= 1)
			{
				final Actor from = projectile.getSourceActor();
			}
			return;
		}
		// One attack a tick, because a player cannot throw two. The booking was already capped on a tick stamp; what was not
		// is everything this sets up - the figures the attack is scored against and the pending hit that says where its
		// hitsplat came from - which a neighbour's projectile could overwrite. First one wins: there is nothing to choose
		// between them, and taking the first at least keeps the figures and the hit consistent with each other.
		if (acceptedProjectileTick == tick())
		{
			return;
		}
		acceptedProjectileTick = tick();

		final NPC npc = (NPC) target;
		if (EncounterGroup.isIgnored(npc.getId()))
		{
			return;
		}
		final long now = System.currentTimeMillis();
		// A shot at one of the boss's adds swatted in passing leaves the boss's fight open (T-084: Zulrah's snakelings).
		if (!swattedAddOfOpenBoss(npc, now, false)
			&& (!inFight() || current.getTargetIndex() != npc.getIndex()))
		{
			if (!isFightable(npc))
			{
				return;
			}
			// T-180: or no fight at all, for a weak add with no boss fight open.
			if (swatOf(npc) != Swat.NO_FIGHT)
			{
				startFight(npc, now);
			}
			else
			{
				noteWeakAdd(npc, false);
			}
		}
		noteBossAttacked(npc);
		final int lands = landingTick(projectile);
		pendingMineHits.computeIfAbsent(npc.getIndex(), k -> new ArrayList<>())
			.add(attackThrownOn(startTick(projectile), lands, npc.getId(), projectileBookedTick(tick())));
		noteThrowKnown(startTick(projectile), npc.getIndex());
		noteDartInFlight(projectile.getId(), startTick(projectile));
		// A projectile is never a spell that has none (T-066): a shadow spell clicked at a boss it stuns and still in hand
		// is not what this is, whatever the cast animation did. The bow's next shot was scored as the Shadow Rush before it.
		final Spell manual = combatCalc.recentManualCast();
		final boolean dropped = manual != null && stunsWith(npc, manual);
		if (dropped)
		{
			combatCalc.dropManualCast();
		}
		recordAttackObserved(true, npc);
		attackDroppedCast = dropped;
		// Not always the tick the event surfaces on: the start cycle says when the projectile was fired, which for a slow one
		// can be a tick earlier.
		attackOriginTick = startTick(projectile);
	}

	// Whether a projectile left a tile the player was standing on recently.


	// Close enough to have been fired by me. Not exact, because running covers two tiles a tick while the history records
	// one, so the tile an attack was thrown from is often never in it.



	/**
	 * Identifies one cast: two projectiles sharing a start cycle, an id and a
	 * target are the same cast seen on a later frame.
	 */
	private static long projectileKey(Projectile projectile, NPC target)
	{
		return ((long) projectile.getStartCycle() << 32)
			^ ((long) projectile.getId() << 16)
			^ target.getIndex();
	}

	// Whether this projectile came from me. It names its own source actor, which settles it outright and cannot confuse me
	// with another player on my tile.
	/**
	 * T-285, T-302: whether a melee weapon was in hand on the tick a projectile setting off on {@code firedTick} was
	 * thrown, two before it ({@code PROJECTILE_BOOKING_LAG}), and on the tick before that: then it was not thrown by the
	 * player, whoever stands on his tile. The tick before the throw as well, because a switch shows a tick early (T-065),
	 * so the last shot before a switch to melee is still his. A tick with nothing recorded is not counted as melee. A
	 * spell clicked by hand is the caller's exception: it flies whatever is held.
	 * <p>
	 * Before T-285, only the weapon's cooldown kept a neighbour's projectile from being his attack, and a melee blow is
	 * booked from its splat, not from a projectile. So with a melee weapon out, a party member's arrows from his tile were
	 * booked as attacks of his, scored with the melee weapon's figures and landing nothing. Eric's duo Wardens of
	 * 2026-12-19, [71542] of {@code master}'s log: {@code projectile 1887 taken as mine} (his partner's bow; his own is
	 * 1926) with his warhammer in hand, booked as {@code ATTACK ... projectile=true ... style crush/defensive}. The
	 * partner's own log of that night reads {@code attempts=116 hits=70} in the 434 ticks of phase 3.
	 * <p>
	 * T-302: the tick before it set off had to be melee too, which let through a neighbour's projectile on the tick after
	 * a switch from melee, when the cooldown says nothing either. Eric's Theatre of Blood of 2026-12-23, Nylocas Vasilias,
	 * {@code master}'s log: the sword in hand to [133865], the Eye of Ayak from [133866], and another player's bolt from
	 * his tile on [133867] was booked as his cast thrown on 133865. His own cast was the experience of [133867]; its
	 * projectile, on [133869], was refused as too soon. The same on [133885] with a dart. What is in hand on the tick
	 * after the throw says nothing of who threw: over the 77,278 attacks booked from a projectile in {@code master}'s
	 * logs of 2026-11-12 to 12-22, 67 had a melee style on their throw's tick, and none of the 67 was paid experience
	 * on that tick or the next (four were on the tick they set off, each by his own next shot, whose projectile came two
	 * ticks later). Nothing in the logs shows any of them to be his.
	 */
	static boolean heldMelee(Map<Integer, Boolean> meleeByTick, int firedTick)
	{
		return meleeByTick.getOrDefault(firedTick - 2, false) && meleeByTick.getOrDefault(firedTick - 3, false);
	}

	/**
	 * Whether a projectile set off too soon after my last attack to have been
	 * mine. Static so the arithmetic stays under test without a Client.
	 */
	static boolean tooSoonToBeMine(int firedTick, int lastAttackTick, int fastestSpeed)
	{
		return lastAttackTick != NEVER && firedTick < lastAttackTick + fastestSpeed;
	}

	/**
	 * The shortest attack speed seen in the last few ticks, for deciding whether a
	 * projectile could have been mine.
	 *
	 * <p>The FASTEST rather than the current one, and deliberately. The live
	 * reading is unusable at exactly the moment this is asked: ProjectileMoved
	 * fires earlier in the frame than the GameTick that records the speed, so the
	 * current tick has no entry yet, and mid-switch the weapon is not readable at
	 * all so it defaults to four. A two tick blowpipe shot was being judged
	 * against that four and rejected as too early to be mine, while its hitsplat
	 * still counted damage - a hit that added damage and no expectation.
	 *
	 * <p>The two errors are not equal. A wrongly REJECTED attack disappears from
	 * the expected side and nothing says so; a wrongly accepted one is a
	 * neighbour's projectile that already had to leave a tile I stood on, at a
	 * target I am fighting, while I was animating. This guard is the weakest of
	 * the four and should behave like it.
	 */
	private int fastestSpeedSeen()
	{
		int fastest = combatCalc.attackSpeedTicks();
		for (int speed : speedByTick.values())
		{
			if (speed > 0 && speed < fastest)
			{
				fastest = speed;
			}
		}
		return Math.max(1, fastest);
	}

	private boolean isProjectileMine(Projectile projectile, Player me, Actor target)
	{
		final Actor source = projectile.getSourceActor();
		if (source != null)
		{
			return source == me;
		}
		// The firing tile is the only thing that identifies a caster, so it is required rather than consulted last: in
		// company, everyone else is casting at what I am fighting too. Compared in scene coordinates, which an instance does
		// not translate, against where I stood on the tick it set off - a projectile is counted once, on first sight.
		if (!firedFromWhereIWas(projectile, me))
		{
			return false;
		}
		// And I have to have been able to fire it. Two players stand on one tile as a matter of course, so position alone
		// cannot separate them - but a weapon on cooldown cannot have thrown anything.
		//
		// Judged on the tick the projectile SET OFF, and against the fastest speed seen lately rather than the live one - see
		// fastestSpeedSeen for why the live reading is unusable here.
		final int firedTick = startTick(projectile);
		// T-285: nor with a melee weapon in hand, unless a spell was clicked: see heldMelee.
		if (heldMelee(meleeByTick, firedTick) && combatCalc.recentManualCast() == null)
		{
			return false;
		}
		if (tooSoonToBeMine(firedTick, lastAttackSeenTick, Math.max(1,
			speedSinceLastAttack(delayResetTick, lastAttackSeenTick, fastestSpeedSeen())
				- hasteSince(elementalKills, lastAttackSeenTick))))
		{
			return false;
		}
		// There is deliberately NO animation check here. There was one - a player with nothing playing did not throw this -
		// and it had to go: RuneLite delivers ProjectileMoved BEFORE AnimationChanged within a tick, so on the first attack
		// of a fight, or the first after a switch, getAnimation() is still IDLE when this is asked. Traced at six ticks stale
		// on a shot that was plainly mine, whose 24 damage counted against no expectation. No grace window fixes that: the
		// evidence does not exist yet at the moment it is needed, and widening the window only delays the same rejection.
		//
		// The three checks above carry the work: the projectile left a tile I stood on, my weapon was off cooldown when it
		// set off, and it is aimed at what I am fighting. Do not add a fourth that is unavailable exactly when the first
		// attack needs it. And aimed at something I am engaged with. Held loosely on purpose - any one of the three will do,
		// because getInteracting lapses between a cast leaving and its projectile appearing. The check above does the work.
		final NPC aimedAt = (NPC) target;
		final boolean engaged = (clickedNpcIndex == aimedAt.getIndex()
				&& tick() - clickedNpcTick <= CLICK_ATTRIBUTION_TICKS)
			|| me.getInteracting() == target
			|| (inFight()
				&& current.getTargetIndex() == aimedAt.getIndex())
			|| engagedLately(aimedAt.getIndex());
		return engaged;
	}

	/** Whether I clicked or interacted with this npc within the click window (T-021). */
	private boolean engagedLately(int npcIndex)
	{
		final Integer last = engagedNpcs.get(npcIndex);
		return last != null && tick() - last <= CLICK_ATTRIBUTION_TICKS;
	}

	// What the player is interacting with this tick, kept for the click window: see engagedNpcs.
	private void noteEngaged()
	{
		final Player me = client.getLocalPlayer();
		final Actor target = me == null ? null : me.getInteracting();
		if (target instanceof NPC)
		{
			engagedNpcs.put(((NPC) target).getIndex(), tick());
		}
		if (tick() % 5 == 0)
		{
			engagedNpcs.values().removeIf(t -> tick() - t > CLICK_ATTRIBUTION_TICKS);
		}
	}

	// Whether the projectile set off from where I stood when it did: the start cycle says which tick that was, so one
	// still in the air after several ticks of running is judged against the right position.
	private boolean firedFromWhereIWas(Projectile projectile, Player me)
	{
		final int ticksAgo = Math.max(0,
			(client.getGameCycle() - projectile.getStartCycle()) / CYCLES_PER_TICK);
		final LocalPoint then = recentTiles.get(tick() - ticksAgo);
		final LocalPoint here = me.getLocalLocation();
		if (then != null
			&& Math.abs(projectile.getX1() - then.getX()) <= TILE_SLACK * LOCAL_TILE_SIZE
			&& Math.abs(projectile.getY1() - then.getY()) <= TILE_SLACK * LOCAL_TILE_SIZE)
		{
			return true;
		}
		if (here != null
			&& Math.abs(projectile.getX1() - here.getX()) <= TILE_SLACK * LOCAL_TILE_SIZE
			&& Math.abs(projectile.getY1() - here.getY()) <= TILE_SLACK * LOCAL_TILE_SIZE)
		{
			return true;
		}
		return false;
	}

	/**
	 * Watches for what Olm's phase is made of. Each special leaves something of
	 * its own in the scene, and his head spawning starts a phase.
	 */
	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		handleGameObjectSpawned(event);
	}

	/**
	 * T-226: whether a splat landing now is an ordinary attack's of the weapon held: no special's energy fell in the last
	 * ten ticks, and the weapon is the one held for the last three, so the max read now is the attack's.
	 */
	private boolean ordinarySplatNow(int tick)
	{
		for (int drop : recentSpecDrops)
		{
			if (drop >= tick - 10)
			{
				return false;
			}
		}
		final int weapon = combatCalc.equippedWeaponId();
		for (int t = tick - 3; t < tick; t++)
		{
			final Integer held = weaponByTick.get(t);
			if (held == null || held != weapon)
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * T-226: the most one hitsplat of an attack at this npc thrown in the last four ticks could deal, by the rows read as
	 * they went out (a melee blow's splats land up to two ticks after its throw, the macuahuitl's second among them); the
	 * largest, so a tick with the prayer flicked off doesn't lower it. 0 where no row was read for it, which opens nothing.
	 */
	private int recentSplatMax(int npcId, int tick)
	{
		int largest = 0;
		for (int t = tick - 4; t <= tick; t++)
		{
			final int[] row = splatMaxByTick.get(t);
			if (row != null && row[0] == npcId)
			{
				largest = Math.max(largest, row[1]);
			}
		}
		return largest;
	}

	private void handleGameObjectSpawned(GameObjectSpawned event)
	{
		final int id = event.getGameObject().getId();
		if (OlmPhase.isHeadObject(id))
		{
			// A new phase begins with nothing known about it yet.
			olmPhase = null;
			return;
		}
		final OlmPhase phase = OlmPhase.forObject(id);
		if (phase != null)
		{
			olmPhase = phase;
		}
	}

	/**
	 * A hitpoints experience drop, which is the one thing that says an attack of
	 * mine dealt damage on the tick it went out.
	 */
	@Subscribe
	public void onFakeXpDrop(FakeXpDrop event)
	{
		handleFakeXpDrop(event);
	}

	private void handleFakeXpDrop(FakeXpDrop event)
	{
		if (XpLedger.indexOf(event.getSkill()) >= 0 && event.getXp() > 0)
		{
			xpLedger.add(event.getSkill(), event.getXp());
		}
		if (event.getSkill() == Skill.HITPOINTS && event.getXp() > 0)
		{
			noteDamageDealt();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		handleStatChanged(event);
	}

	private void handleStatChanged(StatChanged event)
	{
		final int skill = XpLedger.indexOf(event.getSkill());
		if (skill >= 0)
		{
			final int before = lastSkillXp[skill];
			lastSkillXp[skill] = event.getXp();
			// Only a rise, and only once a first reading exists: a level change fires this too.
			if (before > 0 && event.getXp() > before && event.getSkill() != Skill.HITPOINTS)
			{
				xpLedger.add(event.getSkill(), event.getXp() - before);
			}
		}
		if (event.getSkill() != Skill.HITPOINTS)
		{
			return;
		}
		// The player's hitpoints reaching 0 is one of the two death signals (T-100); back above 0 is the respawn. Only once
		// the stats are loaded: a first reading at login is not a death.
		if (client.getGameState() == GameState.LOGGED_IN && client.getRealSkillLevel(Skill.HITPOINTS) > 0
			&& playerDeath.hitpoints(event.getBoostedLevel(), tick()))
		{
			playerDied();
		}
		// Only a rise in experience counts: this event also fires for a level change, and hitpoints has one every time the
		// player regenerates or eats.
		final int was = hitpointsXp;
		hitpointsXp = event.getXp();
		if (was > 0 && hitpointsXp > was)
		{
			// The elder maul's hit or miss (T-049): its splat comes two ticks late, the experience on the tick.
			drain.onHitpointsXp();
			xpLedger.add(Skill.HITPOINTS, hitpointsXp - was);
			noteDamageDealt();
		}
	}

	/**
	 * Whether the attack that went out on this tick dealt damage.
	 */
	private boolean dealtDamageOn(int attackTick)
	{
		return damageDealtTicks.contains(attackTick)
			|| damageDealtTicks.contains(attackTick - 1)
			|| damageDealtTicks.contains(attackTick + 1);
	}

	private void noteDamageDealt()
	{
		damageDealtTicks.add(tick());
		damageDealtTicks.removeIf(t -> tick() - t > PRAYER_HISTORY_TICKS);
	}

	@Subscribe
	public void onGraphicChanged(GraphicChanged event)
	{
		handleGraphicChanged(event);
	}

	private void handleGraphicChanged(GraphicChanged event)
	{
		// A splash produces no hitsplat, so this is what sees a missed cast - but only the fast route: it needs the spotanim
		// id to be right and the splash to land on the NPC the fight is open on, neither of which holds for an area spell.
		// resolveCasts answers the same question without either.
		if (!inFight())
		{
			return;
		}
		final Actor actor = event.getActor();
		// gameval's name for the splash graphic shown when a spell misses.
		if (!(actor instanceof NPC) || !actor.hasSpotAnim(SpotanimID.FAILEDSPELL_IMPACT))
		{
			return;
		}
		final int index = ((NPC) actor).getIndex();
		if (current.getTargetIndex() != index)
		{
			return;
		}
		// A splash names no caster, so ordinarily it counts as mine only when it resolves a projectile I fired. The ancient
		// area spells have none, and no hitsplat either, so for those this graphic is the only evidence the cast happened -
		// which is why the attack itself is recorded here too.
		final boolean noProjectile = combatCalc.castLandsWithoutProjectile();
		if (!noProjectile && consumePending(index) == null)
		{
			return;
		}
		recordSplash(index, System.currentTimeMillis());
	}

	/**
	 * A cast of mine that missed, however it was found out. The attack itself is
	 * not booked here - a projectile-less cast is booked from the animation, so
	 * booking it again would double it.
	 */
	private void recordSplash(int index, long now)
	{
		// Nothing is left waiting on this NPC, whichever route got here first: both can fire for one cast, and a splash
		// counted twice would leave attempts running ahead of attacks made.
		castsAwaiting.removeIf(cast -> cast.npcIndex == index);
		resolvePendingSample(index);
		if (combatCalc.usesConflictionGauntlets())
		{
			combatCalc.noteMagicResolved(index, true);
		}
		current.recordSplash(now);
		// Gated as a landed hit is: an unscored NPC spends the tick but contributes no damage, accuracy or efficiency.
	}

	/**
	 * Judges the casts whose damage should have landed by now.
	 */
	private void resolveCasts(long now)
	{
		final Iterator<PendingCast> waiting = castsAwaiting.iterator();
		while (waiting.hasNext())
		{
			final PendingCast cast = waiting.next();
			if (tick() < cast.resolveTick)
			{
				continue;
			}
			waiting.remove();
			if (cast.connected || !inFight())
			{
				continue;
			}
			splashed(cast, now);
		}
	}

	/** A cast of mine that reached the enemy it was aimed at and did nothing. */
	private void splashed(PendingCast cast, long now)
	{
		if (combatCalc.usesConflictionGauntlets())
		{
			combatCalc.noteMagicResolved(cast.npcIndex, true);
		}
		recordSplash(cast.npcIndex, now);
	}

	/**
	 * Recomputes the tick's expected figures. Everything that reads them - the
	 * overlay, the attack-tick sample, ::loadout - takes this one snapshot, so
	 * they cannot disagree within a tick.
	 */
	private void refreshExpected()
	{
		final Fight shown = boxFight();
		specialAttack = combatCalc.specialAttack();
		attackName = combatCalc.attackName();
		// for the same reason the prayer is: booking happens a tick or two later, and a trident attack judged at its booking
		// was judged against the whip switched to by then. Cheap: the search is held until the weapon, style, target or
		// carried items change.
		// The id the shown fight's target wears now, not the one the fight opened on: a boss's phases are different stats.
		final int shownId = shown == null ? -1 : targetIdOn(shown, tick());
		// A sample whose attack should long since have landed is dropped, so a resolve that never comes cannot wait for the
		// next fight's hitsplat.
		pendingSamples.removeIf(sample -> tick() - sample.tick > PENDING_SAMPLE_TICKS);
		// The speed of the weapon that will throw an attack on this tick. Asked at the booking it answers for whatever is
		// held by then, and worse: the combat tab lags a swap by a tick, so rapid would be read off the old style and applied
		// to the new weapon's speed.
		speedByTick.put(tick(), combatCalc.attackSpeedTicks());
		weaponByTick.put(tick(), combatCalc.equippedWeaponId());
		meleeByTick.put(tick(), combatCalc.isMeleeEquipped());
		spellByTick.put(tick(), combatCalc.timelineSpell());
		if (combatCalc.isMeleeEquipped())
		{
			lastMeleeTick = tick();
		}
		if (tick() % 5 == 0)
		{
			speedByTick.keySet().removeIf(t -> tick() - t > SWITCH_HISTORY_TICKS);
			weaponByTick.keySet().removeIf(t -> tick() - t > SWITCH_HISTORY_TICKS);
			meleeByTick.keySet().removeIf(t -> tick() - t > SWITCH_HISTORY_TICKS);
			spellByTick.keySet().removeIf(t -> tick() - t > SWITCH_HISTORY_TICKS);
		}
		if (shown != null)
		{
			combatCalc.noteTargetDamageTaken(damageByIndex.getOrDefault(shown.getTargetIndex(), 0));
			// Pass the target so salve, dragon hunter and the rest can apply.
			expectedMaxHit = combatCalc.maxHit(shownId);
			expectedAccuracy = combatCalc.hitChance(shownId);
			// Each average and its variance from one working (T-028).
			final DamageMoments ordinary = combatCalc.averageHitMoments(shownId);
			final DamageMoments special = combatCalc.specialAttackMoments(shownId);
			expectedAverageHit = meanOf(ordinary);
			expectedDps = combatCalc.expectedDps(shownId);
			expectedSpecMaxHit = combatCalc.specialAttackMaxHit(shownId);
			expectedSpecAccuracy = combatCalc.specialAttackLandChance(shownId);
			expectedSpecAverageHit = meanOf(special);
			expectedSpecAverageShown = combatCalc.specialAttackAverageShown(shownId);
			expectedSpecExtra = combatCalc.specialExtraAverage(shownId);
			expectedVariance = varianceOf(ordinary);
			expectedSpecVariance = varianceOf(special);
			noteMaxHitParts(shownId);
			expectedForNpcId = shownId;
			final double[] row = new double[EXP_WIDTH];
			row[EXP_MAX] = expectedMaxHit;
			row[EXP_ACCURACY] = expectedAccuracy;
			row[EXP_AVERAGE] = expectedAverageHit;
			row[EXP_NPC_ID] = expectedForNpcId;
			row[EXP_SPEC_MAX] = expectedSpecMaxHit;
			row[EXP_SPEC_ACCURACY] = expectedSpecAccuracy;
			row[EXP_SPEC_AVERAGE] = expectedSpecAverageHit;
			row[EXP_VARIANCE] = expectedVariance;
			row[EXP_SPEC_VARIANCE] = expectedSpecVariance;
			row[EXP_CAP] = rowCap(capLeft(shown.getTargetIndex()), combatCalc.figuresCap(shownId));
			expectedByTick.put(tick(), row);
			rowIndexByTick.put(tick(), shown.getTargetIndex());
			if (targetNpc != null && targetNpc.getId() == shownId && damageModifiers.opensOnHitOverMax(targetNpc))
			{
				splatMaxByTick.put(tick(), new int[]{shownId, combatCalc.largestHitsplatMax(shownId)});
			}
			// T-087: the row above scores the attack going out now with every modifier it lands with. What is shown live
			// leaves out the ones the player must not be told about - the Maggot King's slam and punish - so the overlay and the side
			// panel never change on a slam's tick (Jagex's rule: nothing of the boss's behaviour).
			if (combatCalc.hiddenModifiersApply(shownId))
			{
				combatCalc.setLiveFigures(true);
				try
				{
					expectedMaxHit = combatCalc.maxHit(shownId);
					expectedAccuracy = combatCalc.hitChance(shownId);
					final DamageMoments shownOrdinary = combatCalc.averageHitMoments(shownId);
					final DamageMoments shownSpecial = combatCalc.specialAttackMoments(shownId);
					expectedAverageHit = meanOf(shownOrdinary);
					expectedDps = combatCalc.expectedDps(shownId);
					expectedSpecMaxHit = combatCalc.specialAttackMaxHit(shownId);
					expectedSpecAccuracy = combatCalc.specialAttackLandChance(shownId);
					expectedSpecAverageHit = meanOf(shownSpecial);
					expectedSpecAverageShown = combatCalc.specialAttackAverageShown(shownId);
					expectedVariance = varianceOf(shownOrdinary);
					expectedSpecVariance = varianceOf(shownSpecial);
					noteMaxHitParts(shownId);
				}
				finally
				{
					combatCalc.setLiveFigures(false);
				}
			}
			expectedByTick.keySet().removeIf(t -> tick() - t > RECENT_TILES);
			rowIndexByTick.keySet().removeIf(t -> tick() - t > RECENT_TILES);
			modifiersByTick.keySet().removeIf(t -> tick() - t > RECENT_TILES);
			splatMaxByTick.keySet().removeIf(t -> tick() - t > RECENT_TILES);
			// Once per target, and again whenever the version in use changes or the defence has moved (Vardorvis's follows his
			// hitpoints), so a log shows the figures the attacks were judged by as they changed. Not gated on the debug
			// setting: the panel's saved window keeps every line whether or not the file is being written.
			final MonsterStatsProvider.MonsterStats judgedBy = monsterStats.get(expectedForNpcId);
			final String version = judgedBy == null ? null : judgedBy.getVersion();
			final int defence = judgedBy == null ? NEVER : judgedBy.getDefenceLevel();
			if (expectedForNpcId != debuggedExpectedId
				|| !Objects.equals(version, debuggedExpectedVersion)
				|| Math.abs(defence - debuggedExpectedDefence) >= EXPECTED_LOG_DEFENCE_STEP)
			{
				debuggedExpectedId = expectedForNpcId;
				debuggedExpectedVersion = version;
				debuggedExpectedDefence = defence;
				// An accuracy of -1 means the monster data had nothing for this id: without the target's defence there is no
				// hit chance, and without a hit chance there is no expected damage and no expected dps. That is what an
				// overlay showing a max hit and nothing under it is saying.
				// T-159: avg is as scored, capped at the hp left; dps is the gear's rate, uncapped, as the overlay shows it.
				// T-203: golembane and the target's flat armour, where they apply, after the dps.
				// T-212: the attack's own max, then each proc that sets the top: "max 64 (ruby proc 100 at 6.6%)".
				// T-221: the style and the prayer the figures were worked out with.
				debug.log("expected vs %s (npc %d%s): %s, prayer %s, %s, acc %.3f, avg %.2f (capped at the hp left), gear's dps "
						+ "%.2f%s%s%s",
					shown.getTargetName(), expectedForNpcId,
					judgedBy == null ? "" : String.format(", '%s' def %d, %d hp left (%s)", version, defence,
						health.remaining(shown.getTargetIndex(), tick()),
						health.source(shown.getTargetIndex(), tick())),
					combatCalc.styleLabel(), combatCalc.offensivePrayerLabel(),
					CombatCalc.maxHitLabel(expectedOwnMaxHit, expectedProcs), expectedAccuracy, expectedAverageHit,
					expectedDps, combatCalc.targetEffectsNote(expectedForNpcId), expectedAccuracy < 0 ? "  <- NO MONSTER STATS FOR THIS ID" : "",
					// A guardian reads zero for everything unless a pickaxe is in hand, which is the mechanic and not a fault.
					EncounterGroup.isGuardian(expectedForNpcId)
						? "  (guardian: only a pickaxe does damage here)" : "");
			}
		}
		else
		{
			expectedMaxHit = combatCalc.maxHit(-1);
			noteMaxHitParts(-1);
			expectedAccuracy = -1;
			expectedAverageHit = -1;
			expectedDps = -1;
			expectedSpecMaxHit = combatCalc.specialAttackMaxHit(-1);
			expectedSpecAccuracy = -1;
			expectedSpecAverageHit = -1;
			expectedSpecAverageShown = -1;
			expectedSpecExtra = -1;
			expectedVariance = -1;
			expectedSpecVariance = -1;
			expectedForNpcId = -1;
		}
		// T-073: with no monster, as above, for the DPS overlay gone idle. Once a tick, and only then.
		if (shown != null && config.overlayAlwaysDps()
			&& LoadoutOverlay.idle(tick(), getLastAttackSeenTick(), config.overlayDpsIdleSeconds()))
		{
			idleMaxHit = combatCalc.maxHit(-1);
			idleSpecMaxHit = combatCalc.specialAttackMaxHit(-1);
			idleOwnMaxHit = combatCalc.ownMaxHit(-1);
			idleProcs = combatCalc.procs(-1);
			idleSpecOwnMaxHit = combatCalc.specialAttackOwnMaxHit(-1);
			idleSpecProcs = combatCalc.specialProcs(-1);
		}
		else
		{
			idleMaxHit = -1;
			idleSpecMaxHit = -1;
			idleOwnMaxHit = -1;
			idleProcs = Collections.emptyList();
			idleSpecOwnMaxHit = -1;
			idleSpecProcs = Collections.emptyList();
		}
		// Last: the calculator is aimed elsewhere while it runs, and put back.
		recordAimedRow(shown);
	}

	/**
	 * Whether the target is dead but still standing. A fight ends on the
	 * despawn, and the death animation runs for several ticks first - long enough
	 * for the next attack to come due against something unattackable. Those ticks
	 * are neither lost nor spent: no attack was possible.
	 */
	private boolean targetIsDying()
	{
		return targetNpc != null && targetNpc.isDead();
	}

	/**
	 * Ticks between an area spell going out and its damage landing. The wiki's
	 * Hit delay formula plus one, measured: the wiki says when the SERVER
	 * applies the hit, this needs when the CLIENT sees the hitsplat. Distance is
	 * Chebyshev to the NPC's south-west tile, barrage's documented exception.
	 */
	static int magicHitDelay(int distance)
	{
		return 2 + (1 + Math.max(0, distance)) / 3;
	}

	/**
	 * T-136: a cast that splashed, booked from its XP drop. The game shows no
	 * hitsplat for a splash, so a cast the plugin doesn't see go out (the Purging
	 * staff's, at Yama: no projectile, no cast animation it knows) was never
	 * booked: the attack missing, its expectation dropped with its unresolved
	 * sample, and the ticks after it read as idle. Booked now, on the drop's
	 * tick, at the npc aimed at, expected at once and landing nothing. Not when
	 * the cast route booked this cast already.
	 *
	 * <p>T-310: and only with a spell in hand (one clicked onto an npc, or a staff's set spell). Magic experience with
	 * no damage paid while a bow, a melee weapon or a powered staff is held is no attack of that weapon's: a spell
	 * cast beside the fight (an alchemy, a cure, a teleport out, Spellbook Swap), whatever it pays. It was booked as
	 * a missed attack with the weapon's whole expected: 95 times in Eric's logs of 2026-10-31 to 12-21 (38 at the Doom
	 * of Mokhaiotl, 18 at the Alchemical Hydra, 6 at Vorkath), 27 of them in place of his real attack, whose
	 * projectile was then refused as thrown too soon after it. No list of spells: a powered staff's own attack pays
	 * nothing when it misses (OSRS Wiki, Powered staff), and a bow or a blade never pays Magic.
	 */
	private void bookSplash(XpLedger.Award award, int tick)
	{
		if (!award.splash() || !inFight() || withinTicks(tick, lastCastBookedTick, 1)
			|| combatCalc.timelineSpell() == null)
		{
			return;
		}
		final Player me = client.getLocalPlayer();
		final Actor aimed = me == null ? null : me.getInteracting();
		if (!(aimed instanceof NPC) || ((NPC) aimed).getIndex() != current.getTargetIndex())
		{
			return;
		}
		recordAttackObserved(false, (NPC) aimed, 0);
		attackObservedSplash = true;
	}

	/**
	 * T-145: a special thrown with nothing to show for a miss (the Eye of Ayak's Soul Rend: no experience, no splat, a
	 * projectile the plugin doesn't know) booked as the miss it was, once the tick after its throw has passed with no
	 * experience. Its throw is the energy falling with its weapon in hand, aimed at the fight's target. One that landed
	 * paid experience on its throw tick (or the next, as the energy can fall a tick ahead) and is booked by that, so it is
	 * never booked twice. OSRS Wiki, Powered staff: the built-in spells "grant ... 2 Magic experience per damage
	 * dealt"; Splashing: "splashing will not give you any Hitpoints experience".
	 *
	 * <p>T-308: one that landed is booked here too, on the same tick, and no longer by its splat five ticks later. That
	 * splat lands on the tick the next cast is thrown, and one attack is booked a tick: when the next cast was a spell
	 * that splashed, booked there from its experience, the Soul Rend's own booking was lost and its damage had nothing
	 * expected behind it (25 of the 334 that landed in Eric's logs of 2026-10-29 to 12-22, all before a Purging staff
	 * cast). It is booked as thrown on the tick its experience was paid (the energy's tick in 332 of the 334, and never
	 * later in those logs), so its splat doesn't book it again: that experience is no later than the throw booked
	 * ({@link #shotThrownOn}). With another attack seen on the tick after the throw (none in those logs) it is left to
	 * its splat as before.
	 */
	private void bookSplashedSpecial(int now)
	{
		final PendingSpecial p = pendingSpecial;
		if (p == null || now <= p.tick)
		{
			return;
		}
		pendingSpecial = null;
		final boolean missed = splashedSpecial(p.tick, xpThrowTick);
		if (missed)
		{
			// T-160: it drains nothing, whatever lands on its tick; and what does land is logged once its window is over.
			drain.onSplashedSpecial(p.npc.getIndex(), p.tick);
		}
		if (!inFight() || current.getTargetIndex() != p.npc.getIndex())
		{
			return;
		}
		if (attackObservedTick == now)
		{
			return;
		}
		recordAttackObserved(false, p.npc, now - Math.max(p.tick, xpThrowTick));
		attackObservedSplash = missed;
	}

	/** T-145: whether a special thrown on {@code throwTick} has paid no experience since: none on its tick or after. */
	static boolean splashedSpecial(int throwTick, int lastXpTick)
	{
		return lastXpTick == NEVER || lastXpTick < throwTick;
	}

	/**
	 * T-136: whether a target despawning died: flagged dead by the game, or
	 * with nothing left, by the boss bar or by every splat counted on it. A
	 * boss that burrows or a player who leaves on a trip (T-088) leaves it with
	 * hitpoints, so they are still held.
	 */
	static boolean diedOnDespawn(boolean flaggedDead, int hitpointsLeft)
	{
		return flaggedDead || hitpointsLeft == 0;
	}

	/**
	 * T-213: the open fight's first throw at {@code npcIndex} is known on {@code tick}, before its booking: the fight is
	 * under way, and the panel and overlay show it live, not as "no attacks yet". A throw at another npc changes nothing.
	 */
	private void noteThrowKnown(int tick, int npcIndex)
	{
		if (!inFight() || npcIndex < 0 || current.getTargetIndex() != npcIndex
			|| current.isThrowKnown())
		{
			return;
		}
		current.noteThrowKnown(tick);
	}

	/**
	 * Whether the special that fired on {@code specFiredTick} is the one that threw
	 * the attack which left on {@code attackOriginTick}.
	 *
	 * <p>NOT an equality. The energy varp does not fall on the tick the attack goes
	 * out: a traced burning claws special put the drop on tick 45 and the hitsplat
	 * on 46, so asking for equality booked it against the ordinary expectation and
	 * threw the special's own figure away. DefenceDrain has carried a window over
	 * the same varp all along, for the same reason.
	 *
	 * <p>One tick, and no wider. The fastest weapon here attacks every two ticks,
	 * so a window of two would start claiming the NEXT attack as a special as well.
	 */
	static boolean specialWentOutFor(int attackOriginTick, int specFiredTick)
	{
		if (specFiredTick == NEVER || attackOriginTick < specFiredTick)
		{
			return false;
		}
		return attackOriginTick - specFiredTick <= SPEC_BOOKING_WINDOW_TICKS;
	}

	/**
	 * T-137: the oldest unspent fall of the special energy that threw the attack which left on {@code attackOriginTick}
	 * ({@link #specialWentOutFor}); {@link Integer#MIN_VALUE} when none.
	 */
	static int unspentSpecialFor(Iterable<Integer> unspent, int attackOriginTick)
	{
		return unspentSpecialFor(unspent, attackOriginTick, attackOriginTick);
	}

	/**
	 * T-150: as above, by the tick the attack was thrown as well as the tick it was seen on. A projectile is seen when it
	 * surfaces, the blowpipe's two ticks after its throw, past the window, while the energy fell on the throw. Two Toxic
	 * Siphons back to back were booked as one special and one ordinary attack, the first claiming the second's fall
	 * (the 11-01 Hydra, [48185] and [48187]; 10-28 19:46, [1566] and [1568]), and a lone one as ordinary.
	 *
	 * <p>So a fall in the window before the throw is this attack's; one in the window before it was seen is too, but
	 * never one more than a tick after its throw: on a two-tick weapon that is the next attack's. Where the attack is seen
	 * the tick after its throw (melee, by its splat), that is the window as it was.
	 */
	static int unspentSpecialFor(Iterable<Integer> unspent, int attackOriginTick, int attackThrownTick)
	{
		for (int drop : unspent)
		{
			if (specialWentOutFor(attackThrownTick, drop)
				|| specialWentOutFor(attackOriginTick, drop) && drop <= attackThrownTick + SPEC_BOOKING_WINDOW_TICKS)
			{
				return drop;
			}
		}
		return NEVER;
	}

	/** T-137: the speed Scatter ashes leaves the Purging staff at after killing a demon (OSRS Wiki, Purging staff). */
	static final int SCATTER_ASHES_KILL_SPEED = 3;

	/** T-137: whether this attack was the Purging staff's Scatter ashes, landing on a demon and leaving it with nothing. */
	static boolean scatterAshesKill(SpecialAttack thrownSpecial, boolean demon, int hitpointsLeft)
	{
		return thrownSpecial == SpecialAttack.PURGING_STAFF && demon && hitpointsLeft == 0;
	}

	/**
	 * T-137: the speed an attack starts its cooldown with: a special's own where it has one (the Eye of Ayak's Soul Rend,
	 * 5 ticks against the staff's 3, {@link SpecialAttack#speedTicks}), the weapon's otherwise. A stun's reset wins.
	 */
	static int speedAfter(int weaponSpeed, SpecialAttack thrownSpecial, boolean resetsDelay)
	{
		return thrownSpecial == null || resetsDelay ? weaponSpeed : thrownSpecial.speedTicks(weaponSpeed);
	}

	// The expected average and its variance from one working (T-028); -1 for each where the target has no stats.
	private static double meanOf(DamageMoments moments)
	{
		return moments == null ? -1 : moments.mean;
	}

	private static double varianceOf(DamageMoments moments)
	{
		return moments == null ? -1 : moments.variance();
	}

	/** @param attackTick the tick the attack is booked as thrown on: the timeline knows it by this (T-059) */
	private void sampleExpected(Fight fight, int attackTick)
	{
		// The id the target wore when the attack left, which the tick cache's rows are keyed by too (T-020). The thrown tick,
		// not the origin, which for a projectile is the tick it surfaced on (T-065).
		final int targetId = targetIdOn(fight, attackThrownTick);
		// Where the worn items changed since the throw, the figures from before the switch, which recordAttackObserved found
		// (T-065); otherwise the tick the attack left on, as before.
		final boolean beforeSwitch = attackFiguresTick != NEVER;
		final int figuresTick = scoringTick();
		if (attackIsMechanic)
		{
			fight.recordExpected(0, 0, 0, 0);
			attackObservedNpcId = -1;
			attackObservedAccuracy = -1;
			attackObservedAverageHit = -1;
			attackObservedVariance = -1;
			attackObservedCap = -1;
			return;
		}
		int maxHit = expectedMaxHit;
		double accuracy = expectedAccuracy;
		double averageHit = expectedAverageHit;
		int specMaxHit = expectedSpecMaxHit;
		double specLandChance = expectedSpecAccuracy;
		double specAverageHit = expectedSpecAverageHit;
		double variance = expectedVariance;
		double specVariance = expectedSpecVariance;
		// The hitpoints the figures below are capped at (T-103): the row's where they come from one, else now's.
		int capThen = capLeft(fight.getTargetIndex());
		// Prefer the figures from the tick the attack left on. A slow projectile surfaces a tick late, and scoring it with
		// the loadout held by then credited a shadow's attack to the whip switched to mid-flight.
		// Or, where that row was another npc's - the shown fight's, as a first shot goes out at an add - the row read that tick
		// for the npc it was aimed at (T-107): the figures, and the prayer, of the tick it was thrown on.
		final double[] atOrigin = rowFor(expectedByTick.get(figuresTick), aimedByTick.get(figuresTick), targetId,
			fight.getTargetIndex());
		// A PROJECTILE is scored from the tick it set off, not from the live reading taken when its event surfaced - by then
		// the player may have switched, and the observed figures are the new weapon's. Alternating a blowpipe and a crossbow
		// scored every shot with the OTHER one's average, which is what this ordering is for and what it was not doing: the
		// observed branch below was consulted first and always matched.
		//
		// Melee is left alone. It lands on the tick it is thrown, so the figures taken at its hitsplat are already the right
		// ones. Every kind takes the row from before a switch since its throw (T-065): a bow of faerdhinen shot thrown on the
		// tick before swapping to a blowpipe surfaced with the blowpipe held and was scored as it, origin row and all.
		// A shot that dropped a spell click that never cast takes the figures read once the click was gone (T-078): every
		// row while it was in hand has the spell's.
		// A melee punish takes its throw's row too (T-086): the punish window is the tick it was thrown on, and figures read
		// at its hitsplat are an ordinary swing's.
		// T-165: a melee blow seen a tick after its throw takes its throw's row as well: the prayer flicked off on the tick
		// between scored it without Piety (9 MAX EXCEEDED in Eric's logs of 11-02 and 11-03, each "PRAYER at the throw up,
		// when the attack was seen not up": Cerberus's 57 against the 51 read then, his 61 with it).
		final boolean originIsAuthoritative = scoresFromRow(attackObservedFromProjectile || attackFromDrop, beforeSwitch,
			punishedAttack() || meleeFromThrow(), attackDroppedCast, atOrigin, targetId);
		// T-158: a row read for another npc of the same kind (the shown fight's, the last of a run of monsters) carries that
		// npc's hitpoints as its cap, not this one's.
		final boolean fromRow = originIsAuthoritative
			|| !(attackObservedNpcId == targetId && attackObservedAccuracy >= 0)
			&& atOrigin != null && (int) atOrigin[EXP_NPC_ID] == targetId;
		final boolean rowOfAnother = fromRow && rowOfAnotherNpc(atOrigin, rowIndexByTick.get(figuresTick),
			fight.getTargetIndex());
		if (originIsAuthoritative)
		{
			maxHit = (int) atOrigin[EXP_MAX];
			capThen = (int) atOrigin[EXP_CAP];
			accuracy = atOrigin[EXP_ACCURACY];
			averageHit = atOrigin[EXP_AVERAGE];
			specMaxHit = (int) atOrigin[EXP_SPEC_MAX];
			specLandChance = atOrigin[EXP_SPEC_ACCURACY];
			specAverageHit = atOrigin[EXP_SPEC_AVERAGE];
			variance = atOrigin[EXP_VARIANCE];
			specVariance = atOrigin[EXP_SPEC_VARIANCE];
		}
		else if (attackObservedNpcId == targetId && attackObservedAccuracy >= 0)
		{
			// T-161: capped at what was left when they were read, not at the booking: a melee blow is booked by its splat, and
			// its killing one left the count at nothing - "-1 when its figures were read", so the landing cap took figures
			// already capped at 9 for uncapped and scored the blow 0 ([9799] of Eric's 11-02 log, 7.35 -> 0.00; 123
			// such blows in his logs of 11-02 and 11-03).
			capThen = attackObservedCap;
			maxHit = attackObservedMaxHit;
			accuracy = attackObservedAccuracy;
			averageHit = attackObservedAverageHit;
			specMaxHit = attackObservedSpecMaxHit;
			specLandChance = attackObservedSpecAccuracy;
			specAverageHit = attackObservedSpecAverageHit;
			variance = attackObservedVariance;
			specVariance = attackObservedSpecVariance;
		}
		else if (atOrigin != null && (int) atOrigin[EXP_NPC_ID] == targetId)
		{
			maxHit = (int) atOrigin[EXP_MAX];
			capThen = (int) atOrigin[EXP_CAP];
			accuracy = atOrigin[EXP_ACCURACY];
			averageHit = atOrigin[EXP_AVERAGE];
			specMaxHit = (int) atOrigin[EXP_SPEC_MAX];
			specLandChance = atOrigin[EXP_SPEC_ACCURACY];
			specAverageHit = atOrigin[EXP_SPEC_AVERAGE];
			variance = atOrigin[EXP_VARIANCE];
			specVariance = atOrigin[EXP_SPEC_VARIANCE];
		}
		else if (expectedForNpcId != targetId)
		{
			// The opening attack of a fight, whose figures the tick cache cannot hold: the fight was created by the very event
			// being sampled. Asking for them now is a memo lookup on the tick already being served.
			maxHit = combatCalc.maxHit(targetId);
			accuracy = combatCalc.hitChance(targetId);
			final DamageMoments ordinary = combatCalc.averageHitMoments(targetId);
			final DamageMoments specialMoments = combatCalc.specialAttackMoments(targetId);
			averageHit = meanOf(ordinary);
			specMaxHit = combatCalc.specialAttackMaxHit(targetId);
			specLandChance = combatCalc.specialAttackLandChance(targetId);
			specAverageHit = meanOf(specialMoments);
			variance = varianceOf(ordinary);
			specVariance = varianceOf(specialMoments);
		}
		// Held rather than added, unless the attack has already resolved: an expectation only belongs beside a measured
		// figure if the attack got the chance to deal it, and a cast still in the air when someone else lands the kill reads
		// as underperformance. A melee blow is booked by its own hitsplat, so it has already resolved and goes straight in.
		//
		// One attack can be several rolls, and the measured side counts the ATTACK: three scythe hitsplats land on one tick
		// and book as one landed attack. So the expectation is the chance at least one roll connected, not the sum of them. A
		// special is not the attack the ordinary figures describe: it has its own accuracy, its own per-hitsplat maxima and,
		// on Verzik's first phase, its own exemption from the cap. Decided HERE rather than when the figures were sampled
		// because the energy varp can arrive after that tick's onGameTick has already run, so whether the attack was a
		// special is only reliably known by the time it is booked.
		final int specDrop = unspentSpecialFor(unspentSpecDrops, attackOriginTick, attackTick);
		final boolean special = specDrop != NEVER && specAverageHit >= 0;
		double expectedChances =
			combatCalc.attackLandChance(accuracy, targetId);
		// T-185: the special's weapon: the one in hand as its energy fell. The tick before a switch is the ordinary row's
		// rule; a Dragon warhammer switched to and specced on one tick read as the Burning claws held before it, named
		// twice on the Damage card and left out of the draining specials ([6672] of Eric's log of 2026-11-09 15:33).
		final int specWeaponId = special ? specialWeapon(specWeaponByDrop, specDrop,
			weaponByTick.getOrDefault(heldTick(attackSwitchTick, attackOriginTick), combatCalc.equippedWeaponId())) : -1;
		if (special)
		{
			// The special's weapon, the name the Damage card gives it (T-166).
			final String specWeaponName = combatCalc.itemLabel(specWeaponId);
			// Spent: one activation books one attack, so the next attack inside the window cannot claim it too.
			unspentSpecDrops.remove(specDrop);
			specWeaponByDrop.remove(specDrop);
			expectDelayedSplat(fight, attackTick);
			final FightTimeline line = timelines.of(fight);
			if (line != null)
			{
				// T-166: named for the weapon whose special it is, not the row's attack: the Eye of ayak's Soul Rend scored from
				// the Purging staff's row was "Dark Demonbane (special)".
				line.markLatestSpecial(specWeaponName);
			}
			// A special the table doesn't know is scored with the ordinary figures, its max included: the line read "max 0"
			// beside the ordinary average (T-050, an Emberlight on the Sire).
			maxHit = specMaxHit > 0 ? specMaxHit : maxHit;
			averageHit = specAverageHit;
			variance = specVariance;
			expectedChances = specLandChance;
		}
		// T-158: figures read for another npc: capped at its hitpoints, if at all. Taken back to uncapped, and capped at this
		// one's as the attack lands. In Eric's log of 2026-11-02 20:17, a blowpipe dart thrown at an undead cow on [7034] was
		// read with the last cow, dead, as the target: its 0 left read as "capped at nothing", the landing cap passed it over,
		// and the 8-hitpoint cow took an expected 13.7 ([7036]). The next one, read at -1, was capped ([7038]).
		if (rowOfAnother)
		{
			final double[] uncapped = LandingCap.uncapped(maxHit, expectedChances, averageHit, variance, capThen);
			averageHit = uncapped[0];
			variance = uncapped[1];
			capThen = -1;
		}
		// T-228: the chance it shows a hitsplat over 0, for STATS CHECK: its rolls that show 0 (flat armour, no push) aren't
		// misses. A special keeps its land chance.
		final double shown = special ? expectedChances : combatCalc.shownLandChance(accuracy, targetId);
		// T-157: versions of the target that can't be told apart warn only where they'd change the figures (one check an attack).
		combatCalc.checkVersions(targetId);
		// Only an ordinary one-splat attack's max can be checked against a single splat (T-056).
		final boolean checkable = !special && combatCalc.maxIsOneSplat();
		if (attackObservedLag == MELEE_BOOKING_LAG || attackObservedSplash)
		{
			maxHits.scored(fight.getTargetIndex(), tick(), maxHit, checkable);
			// Already landed: capped at what was left just before its splat (T-103), a thrall's in the tick between included.
			final double[] at = cappedAtLanding(maxHit, expectedChances, averageHit, variance, capThen,
				fight.getTargetIndex());
			fight.recordExpected(maxHit, expectedChances, at[0], at[1], shown);
		}
		else
		{
			final FightTimeline line = timelines.of(fight);
			final PendingSample pending = new PendingSample(fight,
				fight.getTargetIndex(), tick(), maxHit, expectedChances, averageHit, variance,
				line == null ? null : line.latest(), checkable, capThen);
			pending.scoredNpcId = targetId;
			pending.shown = shown;
			pendingSamples.add(pending);
		}
		// Spent: they describe one attack, not the next.
		attackObservedNpcId = -1;
		attackObservedAccuracy = -1;
		attackObservedAverageHit = -1;
		attackObservedVariance = -1;
		attackObservedCap = -1;
	}

	/**
	 * The row an attack at this npc is scored from (T-107): the shown fight's
	 * row of that tick when it is this npc's, else the row read that tick for the
	 * npc the player was attacking when that is this one (same id and index),
	 * else the shown one as before.
	 */
	/**
	 * T-158: whether the row the figures came from was read for another npc than {@code targetIndex}: an aimed row
	 * (T-107) names its index; the shown fight's is {@code shownRowIndex}, null where unknown.
	 */
	static boolean rowOfAnotherNpc(double[] row, Integer shownRowIndex, int targetIndex)
	{
		if (row == null)
		{
			return false;
		}
		final int index = row.length > EXP_WIDTH ? (int) row[EXP_WIDTH] : shownRowIndex == null ? -1 : shownRowIndex;
		return index >= 0 && index != targetIndex;
	}

	static double[] rowFor(double[] shownRow, double[] aimedRow, int targetId, int targetIndex)
	{
		if (shownRow != null && (int) shownRow[EXP_NPC_ID] == targetId)
		{
			return shownRow;
		}
		if (aimedRow != null && aimedRow.length > EXP_WIDTH && (int) aimedRow[EXP_NPC_ID] == targetId
			&& (int) aimedRow[EXP_WIDTH] == targetIndex)
		{
			return aimedRow;
		}
		return shownRow;
	}

	/**
	 * The figures, as a row, for the npc the player is attacking when it isn't
	 * the shown fight's target (T-107). A shot at an add goes out while the fight
	 * on the boss is still the one shown, so the throw's row was the boss's, and
	 * the shot took figures read when its projectile was seen, two ticks later,
	 * with the prayer as it was by then: in Eric's 22:32 log a Deadeye flicked
	 * on for the throw at [1752] was off by [1754], and a shot at [2658] thrown
	 * without it was read with it on at [2660]. Read with the calculator aimed at
	 * that npc - its stats, its drains, its hitpoints, its boss modifiers - and
	 * put back. Only on ticks the player attacks something other than what is
	 * shown: a switch's tick or two.
	 */
	private void recordAimedRow(Fight shown)
	{
		final int tick = tick();
		aimedByTick.keySet().removeIf(t -> tick - t > RECENT_TILES);
		final Player me = client.getLocalPlayer();
		final Actor at = me == null ? null : me.getInteracting();
		if (!(at instanceof NPC))
		{
			return;
		}
		final NPC npc = (NPC) at;
		if (shown != null && !shown.isEnded() && shown.getTargetIndex() == npc.getIndex()
			|| EncounterGroup.isIgnored(npc.getId()) || !isAttackable(npc))
		{
			return;
		}
		final NPC was = targetNpc;
		combatCalc.setTarget(npc);
		combatCalc.noteTargetDamageTaken(damageByIndex.getOrDefault(npc.getIndex(), 0));
		try
		{
			final int id = npc.getId();
			final DamageMoments ordinary = combatCalc.averageHitMoments(id);
			final DamageMoments special = combatCalc.specialAttackMoments(id);
			final double[] row = new double[EXP_WIDTH + 1];
			row[EXP_MAX] = combatCalc.maxHit(id);
			row[EXP_ACCURACY] = combatCalc.hitChance(id);
			row[EXP_AVERAGE] = meanOf(ordinary);
			row[EXP_NPC_ID] = id;
			row[EXP_SPEC_MAX] = combatCalc.specialAttackMaxHit(id);
			row[EXP_SPEC_ACCURACY] = combatCalc.specialAttackLandChance(id);
			row[EXP_SPEC_AVERAGE] = meanOf(special);
			row[EXP_VARIANCE] = varianceOf(ordinary);
			row[EXP_SPEC_VARIANCE] = varianceOf(special);
			row[EXP_CAP] = rowCap(capLeft(npc.getIndex()), combatCalc.figuresCap(id));
			row[EXP_WIDTH] = npc.getIndex();
			aimedByTick.put(tick, row);
		}
		finally
		{
			combatCalc.setTarget(was);
			combatCalc.noteTargetDamageTaken(shown == null ? 0 : damageByIndex.getOrDefault(shown.getTargetIndex(), 0));
		}
	}

	/**
	 * T-229: the cap a row's figures were read at: what the count has left ({@link #capLeft(int)}), or, where it has
	 * nothing, the calculator's own (its full hitpoints less what it saw dealt), -1 where neither capped them. With -1
	 * where the calculator had capped, the landing capped them a second time: a shot at a Baboon Brawler read before its
	 * fight opened, already averaged at its 25 left, went from 15.17 to 10.26 and a variance of 0, and the Baboon Thrall's
	 * 1.94 to 0 (Eric's log of 2026-12-01, [34805] and [34798]).
	 */
	static int rowCap(int counted, int calculator)
	{
		return counted >= 0 ? counted : calculator;
	}

	/**
	 * What this npc has left, for capping an attack (T-103): as the calculator's overkill cap reads it; -1 unknown. 0
	 * only when the count is at 0 and the game showed it dead on an earlier tick (T-115).
	 */
	private int capLeft(int npcIndex)
	{
		final int tick = tick();
		if (npcIndex < 0)
		{
			return -1;
		}
		final NPC npc = client.getTopLevelWorldView().npcs().byIndex(npcIndex);
		noteDead(npc, tick);
		final int left = capLeft(health.capRemaining(npcIndex, tick), deadSince.get(npcIndex), tick);
		// T-229: and no further than the boss's next phase threshold (Akkha's), as the calculator caps.
		final BossRules.PhaseCaps caps = npc == null ? null
			: CombatCalc.phaseCaps(monsterStats == null ? null : monsterStats.rules(), npc.getId());
		return caps == null ? left : BossRules.PhaseCaps.cap(left, fightHitpoints(npc), caps.percents);
	}

	/**
	 * T-229: whether the npc on this index takes nothing as an attack lands: its hitpoints on one of its phase thresholds
	 * while one of the npcs that phase brings is alive (Akkha with a shadow up). Eric's log of 2026-12-01: 8 shots landed
	 * 0 on Akkha at 896, 672, 448 or 224 of 1120 with a shadow out, scored at 152 expected.
	 */
	private boolean phaseInvulnerable(int npcIndex)
	{
		final NPC npc = npcIndex < 0 ? null : client.getTopLevelWorldView().npcs().byIndex(npcIndex);
		final BossRules.PhaseCaps caps = npc == null ? null
			: CombatCalc.phaseCaps(monsterStats == null ? null : monsterStats.rules(), npc.getId());
		if (caps == null || caps.invulnerableWhileNpcs == null
			|| !BossRules.PhaseCaps.onThreshold(health.capRemaining(npcIndex, tick()), fightHitpoints(npc),
			caps.percents))
		{
			return false;
		}
		for (NPC other : client.getTopLevelWorldView().npcs())
		{
			if (other != null && !other.isDead() && contains(caps.invulnerableWhileNpcs, other.getId()))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean contains(int[] ids, int id)
	{
		for (int i : ids)
		{
			if (i == id)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * What is left for a cap, from the count and when the game first showed the
	 * npc dead (T-115). Above 0, the count. At 0, nothing - but only once it was
	 * dead before this tick: the game shows an npc dead on its killing hit's
	 * tick (T-100), and a splat of mine landing that same tick may be the
	 * killing hit, or one the game applied before the thrall's that the count
	 * saw first. Otherwise unknown, as the calculator's overkill cap reads a
	 * count that has run out: something it didn't see may have been at work.
	 */
	static int capLeft(int counted, Integer deadTick, int tick)
	{
		if (counted > 0)
		{
			return counted;
		}
		return counted == 0 && deadTick != null && deadTick < tick ? 0 : -1;
	}

	/**
	 * T-146: what the npc's overhead health bar says it has left at most, read where the game shows one, when its fight
	 * opens and as each splat of the player's lands - never per tick over the scene. Where the count has more left
	 * than that, the rest was taken unseen: teammates' damage from before the fight opened (a Scavenger beast at 1 of
	 * 30 in Eric's raid of 2026-11-01 13:02, [5570]-[5574], judged against 30 and its killing 1 uncapped).
	 */
	private void seeOverheadBar(NPC npc, int extra)
	{
		if (npc == null)
		{
			return;
		}
		final int ratio = npc.getHealthRatio();
		final int scale = npc.getHealthScale();
		if (ratio < 0 || scale <= 0)
		{
			return;
		}
		final int tick = tick();
		health.boundByRatio(npc.getIndex(), npc.getId(), ratio, scale, extra, tick);
	}

	// T-154: the npc whose splat of mine opened a fight this tick, and the overhead bar read due at the tick's end.
	private int openingSplatIndex = -1;
	private int overheadDueIndex = -1;
	private int overheadDueTick = NEVER;

	/**
	 * T-154: the fight's target's overhead bar, to be read at this tick's end ({@link #readOverheadBarIfDue}). The game
	 * sends the bar with the tick's splats, so as the first of them is handled it already shows every one, and the count
	 * has none of them yet: at Araxxor [2301] of Eric's log of 2026-11-02 his own opening 25 was "19 taken unseen" on a
	 * bar of 108/120 (the boss bar 919, the count 944), and then counted as well. Every later Araxxor kill reconciled over
	 * his full hitpoints by exactly that. By the tick's end every splat of the tick is counted.
	 */
	private void overheadBarDue(NPC npc)
	{
		final int tick = tick();
		if (overheadDueIndex != npc.getIndex() || tick - overheadDueTick > 1)
		{
			overheadDueIndex = npc.getIndex();
			overheadDueTick = tick;
		}
	}

	/** T-154: whether a fight opening on this npc now was opened by a splat of the player's on it this tick. */
	static boolean openedBySplat(int openingSplatIndex, int lastMineSplatTick, int npcIndex, int tick)
	{
		return openingSplatIndex == npcIndex && lastMineSplatTick == tick;
	}

	/** T-154: the read {@link #overheadBarDue} left for the tick's end, on the fight's target only. */
	private void readOverheadBarIfDue()
	{
		final int index = overheadDueIndex;
		overheadDueIndex = -1;
		// The tick it was due, or the one after should that tick's end have come before its splats.
		if (index < 0 || tick() - overheadDueTick > 1 || !inFight()
			|| current.getTargetIndex() != index || targetNpc == null || targetNpc.getIndex() != index)
		{
			return;
		}
		seeOverheadBar(targetNpc, 0);
	}

	// T-161: the gap the last HP ABOVE COUNT line gave, so the next is written only when it changes.
	private int hpAboveCountGap;

	/**
	 * T-161: the fight's target, alive and in view, regains a hitpoint every {@link TargetHealth#REGEN_TICKS} below full
	 * ({@link TargetHealth#regenerate}), outside a raid. Cerberus's kills each took 3 to 7 more than her 600, and
	 * Venenatis's 9 to 19 more than her 850, at that rate. And, everywhere, its overhead bar read at the tick's end (the
	 * fight's target only, never the scene): where it shows more left than the count allows, the HP ABOVE COUNT line
	 * says how much, so a later log can check the rate. Logged, not taken: a splat counted on the tick the bar hasn't
	 * caught up with reads the same way.
	 */
	private void regenerateTarget()
	{
		final NPC npc = targetNpc;
		if (!inFight() || away != null || npc == null || npc.getIndex() != current.getTargetIndex()
			|| npc.isDead())
		{
			return;
		}
		final int index = npc.getIndex();
		final int tick = tick();
		if (raidType == null)
		{
			health.regenerate(index, tick);
		}
		final int ratio = npc.getHealthRatio();
		final int scale = npc.getHealthScale();
		final int full = health.trustedMaxHp(index);
		final int counted = health.countedRemaining(index);
		if (ratio <= 0 || scale <= 0 || full <= 0 || counted < 0 || health.lastHudMax(index) > 0)
		{
			return;
		}
		final int least = TargetHealth.leastLeftForRatio(ratio, scale, full);
		final int gap = least - counted;
		if (gap <= 0)
		{
			hpAboveCountGap = 0;
			return;
		}
		if (gap != hpAboveCountGap)
		{
			hpAboveCountGap = gap;
		}
	}

	/** Notes the first tick an npc is seen dead (T-115). */
	private void noteDead(NPC npc, int tick)
	{
		if (npc == null || !npc.isDead())
		{
			return;
		}
		deadSince.putIfAbsent(npc.getIndex(), tick);
		if (deadSince.size() > 64)
		{
			deadSince.values().removeIf(t -> tick - t > 100);
		}
	}

	/** Notes what this npc had just before the first of my splats on it this tick (T-103). */
	private void noteCapBeforeLanding(int npcIndex)
	{
		final int tick = tick();
		final int[] seen = capBeforeLanding.get(npcIndex);
		if (seen == null || seen[0] != tick)
		{
			capBeforeLanding.put(npcIndex, new int[]{tick, capLeft(npcIndex)});
		}
		if (capBeforeLanding.size() > 64)
		{
			capBeforeLanding.values().removeIf(e -> tick - e[0] > 2);
		}
	}

	/**
	 * An attack's expected mean and variance, capped at what its npc had just
	 * before it landed this tick rather than at {@code capThen}, what it had
	 * when the figures were read (T-103). Unchanged where either is unknown or
	 * nothing less is left.
	 */
	private double[] cappedAtLanding(int maxHit, double chances, double mean, double variance, int capThen, int npcIndex)
	{
		final int[] seen = capBeforeLanding.get(npcIndex);
		// T-153: a count run out on a target whose full hitpoints are known still says no attack deals more than them.
		final int capNow = landingCap(seen != null && seen[0] == tick() ? seen[1] : capLeft(npcIndex),
			health.trustedMaxHp(npcIndex));
		final double[] recapped = LandingCap.recap(maxHit, chances, mean, variance, capThen, capNow);
		if (recapped == null)
		{
			return new double[]{mean, variance};
		}
		return recapped;
	}

	/**
	 * T-153: what caps an attack as it lands: what was left ({@link #capLeft}); where that is unknown - a count run out
	 * on a target not yet seen dead - its full hitpoints where they can be trusted, since no attack deals more than a
	 * whole life. A 4-hitpoint Baboon Thrall was expected to take 20.2 of a crossbow shot whose count had already gone
	 * to 0 on its own splat ([32416] of Eric's raid of 2026-11-02).
	 */
	static int landingCap(int left, int trustedFull)
	{
		return left >= 0 ? left : trustedFull > 0 ? trustedFull : -1;
	}

	/**
	 * What an attack was expected to do, held until it is known to have
	 * resolved. Only the expected damage and hits wait: the attempt, the tick
	 * and the prayer, boost and switch counters are all recorded when the
	 * attack goes out, because those describe how it was set up and that
	 * happened whatever became of it.
	 */
	private static final class PendingSample
	{
		// The fight the attack was booked into, which takes the expectation when it lands, whatever is open by then: a
		// player switching between a room's targets has moved on before the shot arrives (T-021).
		private final Fight fight;
		private final int npcIndex;
		private final int tick;
		private final int maxHit;
		private final double accuracy;
		// T-228: the chance it shows a hitsplat over 0 (CombatCalc.shownLandChance), -1 for the accuracy.
		private double shown = -1;
		private final double averageHit;
		private final double variance;
		// The attack in the fight's timeline the expectation is for (T-035), or null.
		private final FightTimeline.Attack attack;
		// Whether its max is one splat's (T-056's max-hit check).
		private final boolean checkable;
		// The hitpoints its figures were capped at (T-103); -1 unknown.
		private final int capThen;
		/** T-172: the npc the attack was scored against, for the Wardens' phase 2 parts; -1 unknown. */
		private int scoredNpcId = -1;

		private PendingSample(Fight fight, int npcIndex, int tick, int maxHit, double accuracy, double averageHit,
			double variance, FightTimeline.Attack attack, boolean checkable, int capThen)
		{
			this.capThen = capThen;
			this.checkable = checkable;
			this.variance = variance;
			this.attack = attack;
			this.fight = fight;
			this.npcIndex = npcIndex;
			this.tick = tick;
			this.maxHit = maxHit;
			this.accuracy = accuracy;
			this.averageHit = averageHit;
		}
	}

	// An attack landed on this NPC, so the oldest thing waiting on it resolved. A splash counts: it landed for nought,
	// which is a real miss.
	private void resolvePendingSample(int npcIndex)
	{
		// T-177: the form the npc wears as the splat lands, for an attack on the Wardens' core booked as it closed.
		final int liveId = inFight() && current.getTargetIndex() == npcIndex
			? targetIdOn(current, tick()) : -1;
		for (int i = 0; i < pendingSamples.size(); i++)
		{
			final PendingSample sample = pendingSamples.get(i);
			if (sample.npcIndex != npcIndex)
			{
				continue;
			}
			pendingSamples.remove(i);
			// T-177: one scored against her core, landing with it closed (booked on the closing tick, after the change: [3442]
			// of Eric's 11-05 log): it landed nowhere, and this splat is the next attack's.
			final boolean invulnerable = phaseInvulnerable(npcIndex);
			// T-303: or landing on her poise with its bar full, where it deals nothing.
			if (coreClosedFor(sample.scoredNpcId, liveId) || invulnerable
				|| WardensPhase2.poise(liveId) && health.capRemaining(npcIndex, tick()) == 0)
			{
				if (sample.fight != null)
				{
					sample.fight.recordAttackNulled();
				}
				i--;
				continue;
			}
			maxHits.scored(sample.npcIndex, tick(), sample.maxHit, sample.checkable);
			// Capped at what was left as it landed, not as it was thrown (T-103).
			final double[] at = cappedAtLanding(sample.maxHit, sample.accuracy, sample.averageHit, sample.variance,
				sample.capThen, npcIndex);
			final double averageHit = at[0];
			final double variance = at[1];
			if (sample.fight != null)
			{
				final FightTimeline line = timelines.of(sample.fight);
				if (line != null && sample.attack != null)
				{
					// Other attacks may have gone out while it flew: the expectation is this one's.
					line.expectNextFor(sample.attack);
				}
				sample.fight.recordExpected(sample.maxHit, sample.accuracy, averageHit, variance, sample.shown);
			}
			return;
		}
	}

	/**
	 * Throws away what was expected of attacks that never landed.
	 *
	 * <p>Whether the attempt goes with it depends on WHY the fight ended, and
	 * that distinction was missing. The case this was written for is a target
	 * that DIED while a cast of ours was in the air: the attack never got its
	 * chance, so counting the expectation against the nought it dealt reads as
	 * underperformance, and leaving the attempt in the denominator reads as a
	 * miss. Both halves have to go.
	 *
	 * <p>A fight that merely ENDED is not that. The attack had its chance and
	 * the answer simply arrived after the bookkeeping moved on - an ordinary
	 * miss, in other words. Nulling those erased them from the denominator, and
	 * a denominator missing its misses gives an accuracy above 100%: a real
	 * export reads 81 hits against 80 attempts in one room, with 224 of 304
	 * attacks erased. The expectation is still dropped, since nothing resolved
	 * it, but the attempt stays.
	 */
	private void dropPendingSamples(boolean died)
	{
		if (current != null && died)
		{
			for (int i = 0; i < pendingSamples.size(); i++)
			{
				current.recordAttackNulled();
			}
		}
		pendingSamples.clear();
	}

	/** The trip totals shown when the overlay is set to whole-trip mode. */
	// The special just booked puts a splat down long after its hit (T-037): the ancient godsword's 25, eight ticks from the
	// booking, which for a melee special is its hit's tick.
	private void expectDelayedSplat(Fight fight, int attackTick)
	{
		final Integer held = weaponByTick.get(heldTick(attackSwitchTick, attackOriginTick));
		final SpecialAttack special = SpecialAttack.forItem(held != null ? held : combatCalc.equippedWeaponId());
		final int delay = AttackSplats.delayedSplatTicks(special);
		if (delay > 0)
		{
			// Under the tick the attack is booked as thrown on, which the timeline knows it by (T-059): attackOriginTick is the
			// tick its splat landed on for a melee blow, so the 25 waited under a tick no attack had.
			delayedSplats.expect(fight.getTargetIndex(), tick() + delay, AttackSplats.BLOOD_SACRIFICE_DAMAGE,
				attackTick);
		}
	}

	/**
	 * A special's delayed splat landing (T-037): the special's own damage, so it
	 * counts as weapon damage and against the target's health, but it books no
	 * attack, opens no burst, and is neither an extra nor the thrall's.
	 *
	 * @return whether the splat was one
	 */
	private boolean onDelayedSpecialSplat(NPC npc, int amount, long now)
	{
		final int thrownTick = delayedSplats.claim(npc.getIndex(), tick(), amount);
		if (thrownTick == NEVER)
		{
			return false;
		}
		if (!inFight() || current.getTargetIndex() != npc.getIndex())
		{
			return false;
		}
		current.recordDamageDealt(amount, now, false);
		damageByIndex.merge(npc.getIndex(), amount, Integer::sum);
		health.damage(npc.getIndex(), npc.getId(), amount, tick());
		final FightTimeline line = timelines.of(current);
		if (line != null)
		{
			line.attributeSplat(thrownTick);
		}
		return true;
	}

	/** Every fight's timeline this session (T-035), for the side panel. Read on the client thread. */
	FightTimeline.Store getTimelines()
	{
		return timelines;
	}

	private void describeForTimeline(Fight fight, int thrownTick, int heldTick)
	{
		final FightTimeline line = timelines.of(fight);
		if (line == null)
		{
			return;
		}
		final Integer held = weaponByTick.get(heldTick);
		final int weapon = held != null ? held : combatCalc.equippedWeaponId();
		// T-166: the spell as the throw's tick read it, not the booking's: a Purging staff's Dark Demonbane booked by its
		// drop three ticks later read the staff's melee style by then, and was keyed "Purging staff".
		final Spell now = combatCalc.timelineSpell();
		final Spell spell = CombatCalc.spellAtThrow(spellByTick, heldTick, now);
		final Integer speed = speedByTick.get(heldTick);
		line.describeLatest(CombatCalc.attackName(combatCalc.itemLabel(weapon), spell == null ? null : spell.getDisplayName()),
			weapon, spell, combatCalc.timelineStyle(), thrownTick, speed != null ? speed : combatCalc.attackSpeedTicks());
	}

	// Whose the splat just counted is (T-035): the attack of its burst, which countSplat has just opened or continued.
	private void attributeForTimeline(Fight fight, int npcIndex)
	{
		final FightTimeline line = timelines.of(fight);
		if (line == null)
		{
			return;
		}
		final AttackSplats.Burst burst = bursts.get(npcIndex);
		line.attributeSplat(burst == null ? NEVER : burst.bookedTick());
	}

	/**
	 * Catches the boss just killed coming back, so the wait between kills can be
	 * timed. Nothing is counted here - the tick is remembered and spent when a
	 * fight opens on that NPC.
	 */
	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		handleNpcSpawned(event);
	}

	private void handleNpcSpawned(NpcSpawned event)
	{
		final NPC npc = event.getNpc();
		// The held fight's target back in view on its own index (T-088): a burrow over.
		if (away != null && inFight() && npc.getIndex() == away.npcIndex
			&& away.isBack(npc.getId(), npc.getIndex(), client.getWorld(), false))
		{
			resumeFight(npc);
		}
		if (Thralls.isThrall(npc.getId()))
		{
			lastThrallSpawnTick = tick();
		}
		final OlmPhase phase = OlmPhase.forNpc(npc.getId());
		if (phase != null)
		{
			// The flame wall is an NPC rather than an object, so it arrives here.
			olmPhase = phase;
		}
		// T-163: what spawns during a boss's fight, and how near the boss, for an add no list knows. Kept only while one is
		// open; judged only if the player attacks it.
		if (!Thralls.isThrall(npc.getId()) && inFight()
			&& npc.getIndex() != current.getTargetIndex() && bossFightOpen())
		{
			final WorldArea boss = targetNpc.getWorldArea();
			final WorldArea area = npc.getWorldArea();
			final int distance = boss == null || area == null ? -1 : boss.distanceTo(area);
			unlistedAdds.spawned(npc.getIndex(), tick(), distance == Integer.MAX_VALUE ? -1 : distance);
		}
	}

	/**
	 * Follows the target through a transform: a boss that changes form keeps its
	 * index and changes its id, and the new id is what says whether it can be
	 * fought at all.
	 */
	@Subscribe
	public void onNpcChanged(NpcChanged event)
	{
		handleNpcChanged(event);
	}

	private void handleNpcChanged(NpcChanged event)
	{
		final NPC npc = event.getNpc();
		// A new form carries its drains over, or restores them where its rules say so (T-049: Muspah's shield).
		drain.onNpcChanged(npc);
		// And may be one a damage modifier keys on (T-057: the Sire walking).
		damageModifiers.onNpcChanged(npc);
		if (!inFight())
		{
			closeRoomOnFall(npc);
			return;
		}
		if (current.getTargetIndex() == npc.getIndex())
		{
			targetLiveId = npc.getId();
			// A boss that heals a phase back starts its count again the moment it changes (T-020), not at the next tick's
			// bar reading, which an attack landing this tick would be judged before.
			health.noteId(npc.getIndex(), npc.getId(), tick());
			// Anything of mine still in the air was nulled by the change, and a cast waiting on damage that will never arrive is
			// not a splash: left in place it resolves as one and arms the gauntlets against an enemy that never dodged anything.
			// Only the pending cast is fooled - the experience is paid whether the damage lands or is nulled.
			castsAwaiting.removeIf(cast -> cast.npcIndex == npc.getIndex());
		}
		// T-177: the Wardens' core closing: an attack on it still in the air lands nowhere.
		final int oldId = event.getOld() == null ? -1 : event.getOld().getId();
		if (coreClosed(oldId, npc.getId()))
		{
			nullCoreAttacksInTheAir(npc.getIndex());
		}
		// A boss never removed from the scene announces its defeat by changing into a beaten form. That is the kill, and it
		// beats waiting for loot: in a group there may be no drop for this player at all. Another NPC of the group falling
		// ends the fight only where it is the same boss (T-064): a partner's titan falling leaves yours to fight on.
		if (EncounterGroup.isDefeated(npc.getId())
			&& (current.getTargetIndex() == npc.getIndex()
			|| EncounterGroup.otherFallEndsFight(npc.getId(), current.getTargetId())))
		{
			// A partner part's fall the room goes on past keeps what the others have left (T-121): Eldric falling cleared
			// Branda's count, so her kill reconciled 57 of 600.
			finalizeFight(true, System.currentTimeMillis(), "changed into its beaten form",
				separatePartGoesOn(currentEncounter, current, npc.getId(), npc.getIndex(), true));
		}
		closeRoomOnFall(npc);
	}

	// A Royal Titan lies beaten rather than despawning (T-061): the second to fall closes the room.
	private void closeRoomOnFall(NPC npc)
	{
		if (EncounterGroup.isDefeated(npc.getId()))
		{
			closeRoomOnDeath(npc, true, System.currentTimeMillis());
		}
	}

	/**
	 * A drain landed by another party member, from the special attack counter's
	 * message. It carries only what others did, so it adds to rather than
	 * replaces watching our own energy.
	 */
	@Subscribe
	public void onSpecialCounterUpdate(SpecialCounterUpdate event)
	{
		handleSpecialCounterUpdate(event);
	}

	private void handleSpecialCounterUpdate(SpecialCounterUpdate event)
	{
		// On any npc, not only the fight's target (T-049): a teammate's hammer on the boss before the player engages counts.
		drain.onSpecialCounterUpdate(event);
	}

	/**
	 * A cast with no projectile is only visible as the caster's own animation.
	 */
	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		handleAnimationChanged(event);
	}

	private void handleAnimationChanged(AnimationChanged event)
	{
		if (event.getActor() instanceof NPC && inFight()
			&& ((NPC) event.getActor()).getIndex() == current.getTargetIndex())
		{
			noteBossAnimation((NPC) event.getActor());
		}
		// A boss's damage-modifier windows its animations open and close (T-057: the Leviathan's specials).
		if (event.getActor() instanceof NPC && damageModifiers.hasModifiers((NPC) event.getActor()))
		{
			damageModifiers.onNpcAnimation((NPC) event.getActor());
		}
		final Player me = client.getLocalPlayer();
		// T-264: another player's special at an npc. T-298: whatever the fight, so a partner's opener thrown before the
		// player's own first hit drains too; the drain waits on the npc's index for the fight.
		if (event.getActor() instanceof Player && event.getActor() != me && event.getActor().getInteracting() instanceof NPC)
		{
			drain.onOtherPlayerAnimation((Player) event.getActor(), (NPC) event.getActor().getInteracting());
		}
		if (event.getActor() != me || me.getAnimation() == IDLE_ANIMATION)
		{
			return;
		}
		// A spell clicked onto an NPC going out (T-066), from the ancient cast animation and the manual cast the menu named.
		// A shadow spell at a boss it stuns (T-057: the Leviathan) starts the stun when it lands.
		if (onManualCast(me.getAnimation()))
		{
			return;
		}
		if (!combatCalc.castLandsWithoutProjectile()
			|| tick() < lastAttackSeenTick + combatCalc.attackSpeedTicks())
		{
			return;
		}
		// Any animation at all was too generous: being hit plays one and so does eating, and both booked an attack once the
		// weapon was off cooldown. So the cast animation is named - a short list, not a table, because only projectile-less
		// spells come through here and a missing id costs the misses but not the hits.
		if (!CAST_ANIMATIONS.contains(me.getAnimation()))
		{
			return;
		}
		final NPC target = castTarget();
		if (target == null)
		{
			return;
		}
		bookCast(target, false, false);
	}

	/**
	 * A spell clicked onto an NPC, going out as its cast animation plays (T-066).
	 * Traced once a click whatever the animation, so a log says which of the
	 * animation, the target and the boss is missing when nothing happens. A cast
	 * with no projectile is booked here, since nothing else will book it: the
	 * ancient area spells, and a shadow spell at a boss it stuns, which deals
	 * nothing. The stun opens from the same cast, timed from its landing.
	 *
	 * @return whether the cast was booked, so nothing else books it again
	 */
	private boolean onManualCast(int animation)
	{
		final Spell manual = combatCalc.recentManualCast();
		if (manual == null)
		{
			return false;
		}
		final boolean castAnimation = isAncientCast(animation, manual);
		final NPC castAt = castTarget();
		final boolean stuns = stunsWith(castAt, manual);
		if (castAnimation || manualCastTraced != combatCalc.recentManualCastTick())
		{
			manualCastTraced = combatCalc.recentManualCastTick();
		}
		if (!castAnimation || castAt == null)
		{
			return false;
		}
		if (damageModifiers.hasModifiers(castAt))
		{
			damageModifiers.onPlayerCast(castAt, manual, tick() + magicHitDelay(castDistance(castAt)));
		}
		if (!booksFromAnimation(manual, stuns) || lastCastBookedTick == tick())
		{
			// One with a projectile is booked from it, which spends the click.
			return false;
		}
		return bookCast(castAt, isMechanicCast(manual, stuns), stuns && resetsDelayWith(castAt, manual));
	}

	/** Whether this animation is a manual cast of {@code manual} going out (T-066): an ancient spell's cast animation. */
	static boolean isAncientCast(int animation, Spell manual)
	{
		return manual != null && manual.getSpellbook() == Spellbook.ANCIENT && ANCIENT_CAST_ANIMATIONS.contains(animation);
	}

	/**
	 * Whether a manual cast is booked from its animation (T-066): one with no
	 * projectile to book it from. The ancient area spells, as the autocast route
	 * books them, and a shadow spell at a boss it stuns.
	 */
	static boolean booksFromAnimation(Spell manual, boolean stuns)
	{
		return manual != null && (manual.landsWithoutProjectile() || stuns);
	}

	/**
	 * Whether a manual cast is a boss mechanic that deals nothing (T-066): a
	 * shadow rush or blitz at a boss it stuns. Eric's Leviathan logs of
	 * 2026-10-28: nine Shadow Rush casts, each paying its 31 Magic and no damage,
	 * with no splat and no projectile. The blitz is taken to be the same (a
	 * guess); the burst and barrage are booked as the area spells they are.
	 */
	static boolean isMechanicCast(Spell spell, boolean stuns)
	{
		return stuns && spell != null && !spell.landsWithoutProjectile();
	}

	/** Whether this spell's state on this npc resets the player's attack delay (T-078: the Leviathan's stun). */
	private boolean resetsDelayWith(NPC npc, Spell spell)
	{
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		return npc != null && rules != null && resetsAttackDelay(rules.forNpc(npc.getId()), spell);
	}

	static boolean resetsAttackDelay(BossRules.Boss boss, Spell spell)
	{
		if (boss == null || spell == null || boss.damageModifiers == null || boss.damageModifiers.states == null)
		{
			return false;
		}
		for (BossRules.StateRule state : boss.damageModifiers.states)
		{
			if (state.resetsAttackDelay && state.startOnPlayerSpell != null && state.startOnPlayerSpell.contains(spell.name()))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The speed an attack is booked at (T-078): one tick after a cast that
	 * resets the attack delay; the weapon's own for a projectile that dropped a
	 * spell click that never cast (the tick's recorded speed was the spell's);
	 * otherwise the speed recorded on the tick it was held, else the live one.
	 */
	static int bookedSpeed(boolean resetsDelay, boolean droppedCastNoSwitch, Integer heldSpeed, int liveSpeed)
	{
		if (resetsDelay)
		{
			return 1;
		}
		if (droppedCastNoSwitch || heldSpeed == null)
		{
			return liveSpeed;
		}
		return heldSpeed;
	}

	/**
	 * The fastest the weapon could have fired again, for judging whether a
	 * projectile could be mine (T-078): a tick, after a cast that reset the
	 * attack delay - the Leviathan's free shot - else the fastest speed seen.
	 */
	static int speedSinceLastAttack(int delayResetTick, int lastAttackTick, int fastestSpeed)
	{
		return delayResetTick != NEVER && delayResetTick == lastAttackTick ? 1 : fastestSpeed;
	}

	/**
	 * The tick whose figures an attack is scored with (T-065, T-078): before a
	 * switch since its throw, that switch's; a projectile's own throw where that
	 * tick has figures - the window it was thrown into, and where the player
	 * stood, which its own splat may since have closed (the shot into the
	 * Leviathan's wound); otherwise the tick it left on, as before.
	 */
	static int scoringTick(int beforeSwitchTick, boolean fromProjectile, boolean thrownHasFigures, int thrownTick,
		int originTick)
	{
		return scoringTick(beforeSwitchTick, fromProjectile, false, thrownHasFigures, thrownTick, originTick);
	}

	/**
	 * As above, for a melee punish too (T-086): it is scored from its throw's
	 * row, where its one-tick window is open. Its hitsplat's tick, where the
	 * figures of a melee blow are otherwise read, is a tick past it.
	 */
	static int scoringTick(int beforeSwitchTick, boolean fromProjectile, boolean punish, boolean thrownHasFigures,
		int thrownTick, int originTick)
	{
		if (beforeSwitchTick != NEVER)
		{
			return beforeSwitchTick;
		}
		return (fromProjectile || punish) && thrownHasFigures ? thrownTick : originTick;
	}

	private int scoringTick()
	{
		// Not the throw's row for a shot that dropped a spell click that never cast: that tick's figures were worked out
		// with the click in hand, so the bow's 35 was judged against Shadow Rush's 14 (Eric's 05:01 log, [314]-[317]).
		return scoringTick(attackFiguresTick, (attackObservedFromProjectile || attackFromDrop) && !attackDroppedCast,
			punishedAttack() || meleeFromThrow(), expectedByTick.containsKey(attackThrownTick), attackThrownTick,
			attackOriginTick);
	}

	/**
	 * T-165: whether the attack being booked is a melee blow seen after its throw's tick: scored from the throw's row, as
	 * a punish is (T-086), not from figures read when it was seen. The prayer, the boost and the target's state are the
	 * throw's; the tick after may have the prayer flicked off.
	 */
	private boolean meleeFromThrow()
	{
		return isMeleeBlow(attackObservedFromProjectile, attackFromDrop, attackObservedFromCast, attackIsMechanic,
			attackThrownTick, attackOriginTick);
	}

	/** T-165: a blow, not a shot, a cast or a mechanic, thrown on an earlier tick than it was seen on. */
	static boolean isMeleeBlow(boolean fromProjectile, boolean fromDrop, boolean fromCast, boolean mechanic, int thrownTick,
		int originTick)
	{
		return !fromProjectile && !fromDrop && !fromCast && !mechanic && thrownTick != NEVER
			&& thrownTick < originTick;
	}

	/** Whether the attack being booked is a melee punish (T-086): thrown on its tick, and proven by no cast or shot. */
	private boolean punishedAttack()
	{
		return attackIsPunish && !attackObservedFromCast && !attackObservedFromProjectile;
	}

	/**
	 * Whether an attack is scored from the row of {@code figuresTick} rather
	 * than the figures read when it was seen: a projectile, or an attack thrown
	 * before a switch (T-065), or a melee punish (T-086), where that row is the
	 * target's and was worked out. A shot that dropped a spell click that never
	 * cast never is (T-078).
	 */
	static boolean scoresFromRow(boolean fromProjectile, boolean beforeSwitch, boolean punish, boolean droppedCast,
		double[] row, int targetId)
	{
		return (fromProjectile || beforeSwitch || punish) && !droppedCast && row != null
			&& (int) row[EXP_NPC_ID] == targetId && row[EXP_ACCURACY] >= 0;
	}

	/** Whether this spell starts one of this npc's damage-modifier states (T-057's stun). */
	private boolean stunsWith(NPC npc, Spell spell)
	{
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		return npc != null && rules != null && startsAState(rules.forNpc(npc.getId()), spell);
	}

	static boolean startsAState(BossRules.Boss boss, Spell spell)
	{
		if (boss == null || spell == null || boss.damageModifiers == null || boss.damageModifiers.states == null)
		{
			return false;
		}
		for (BossRules.StateRule state : boss.damageModifiers.states)
		{
			if (state.startOnPlayerSpell != null && state.startOnPlayerSpell.contains(spell.name()))
			{
				return true;
			}
		}
		return false;
	}

	/** T-245: what a cast seen from its animation at an npc other than the open fight's target books. */
	enum CastAt
	{
		FIGHT, ADD, NOTHING
	}

	/**
	 * T-245 (T-239's review note 1): a cast at a monster books an attack at an add when the boss's open fight takes it as
	 * one ({@link #swattedAddOfOpenBoss}), as a shot or a blow at it does: the boss's fight stays open and nothing is
	 * scored. Any other monster opens nothing (T-239). Anything else is as before: a fight of its own, or nothing at a weak
	 * add (T-180).
	 */
	static CastAt castAt(boolean attackable, boolean monster, java.util.function.BooleanSupplier addOfOpenBoss,
		java.util.function.Supplier<Swat> swat)
	{
		if (!attackable)
		{
			return CastAt.NOTHING;
		}
		if (monster)
		{
			return addOfOpenBoss.getAsBoolean() ? CastAt.ADD : CastAt.NOTHING;
		}
		return swat.get() == Swat.NONE ? CastAt.FIGHT : CastAt.NOTHING;
	}

	/**
	 * Books a cast seen from its animation. A mechanic cast deals nothing, so
	 * nothing waits for it to land.
	 *
	 * @return whether it was booked: not where the target cannot be fought
	 */
	private boolean bookCast(NPC target, boolean mechanic, boolean resetsDelay)
	{
		final long now = System.currentTimeMillis();
		if (!inFight() || current.getTargetIndex() != target.getIndex())
		{
			final CastAt at = castAt(isAttackable(target), isMonster(target),
				() -> swattedAddOfOpenBoss(target, now, false), () -> swatOf(target));
			if (at == CastAt.NOTHING)
			{
				return false;
			}
			if (at == CastAt.FIGHT)
			{
				startFight(target, now);
			}
		}
		lastCastBookedTick = tick();
		if (!mechanic)
		{
			noteThrowKnown(tick(), target.getIndex());
		}
		// Due when the damage would land: hitpoints xp arrives WITH THE DAMAGE, not at the cast. Judged on the cast tick,
		// every cast read as a splash - the gauntlets armed on hits and expected damage counted at the cast.
		final int distance = castDistance(target);
		final int due = tick() + magicHitDelay(distance);
		if (!mechanic)
		{
			castsAwaiting.add(new PendingCast(target.getIndex(), due));
		}
		recordAttackObserved(false, target, CAST_BOOKING_LAG);
		attackObservedFromCast = true;
		attackIsMechanic = mechanic;
		attackResetsDelay = resetsDelay;
		delayResetTick = resetsDelay ? tick() : NEVER;
		return true;
	}

	/**
	 * Chebyshev distance to the target's south-west tile, which is what these
	 * spells measure. getWorldLocation on an NPC is that tile already.
	 */
	private int castDistance(NPC target)
	{
		final Player me = client.getLocalPlayer();
		if (me == null || me.getWorldLocation() == null || target.getWorldLocation() == null)
		{
			return 0;
		}
		return Math.max(
			Math.abs(me.getWorldLocation().getX() - target.getWorldLocation().getX()),
			Math.abs(me.getWorldLocation().getY() - target.getWorldLocation().getY()));
	}

	/** A cast with no projectile, and the tick its damage should land on. */
	private static final class PendingCast
	{
		private final int npcIndex;
		private final int resolveTick;
		private boolean connected;

		PendingCast(int npcIndex, int resolveTick)
		{
			this.npcIndex = npcIndex;
			this.resolveTick = resolveTick;
		}
	}

	// What the cast is aimed at: what I am interacting with, or the fight already open, which covers the tick an autocast
	// rolls onto a new target.
	private NPC castTarget()
	{
		final Player me = client.getLocalPlayer();
		final Actor interacting = me == null ? null : me.getInteracting();
		if (interacting instanceof NPC)
		{
			return (NPC) interacting;
		}
		return inFight() ? targetNpc : null;
	}

	/**
	 * Whether {@code since} was no more than {@code window} ticks before {@code
	 * now}; never for {@code Integer.MIN_VALUE}, "not yet". Subtracted as ints,
	 * {@code now - Integer.MIN_VALUE} overflows to a negative, so "never wielded
	 * melee" read as "melee a moment ago": every splat that came with no
	 * projectile of the player's was booked as a melee blow (T-084, Eric's 13:20
	 * Zulrah log, 14 of them, each pushing the next real shot out as "too soon").
	 */
	static boolean withinTicks(int now, int since, int window)
	{
		return since != NEVER && (long) now - since <= window;
	}

	/** The melee punish of this npc's boss (T-086: the Maggot King's slam), or null for none. */
	private BossRules.MeleePunish punishRuleFor(int npcId)
	{
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		final BossRules.Boss boss = rules == null ? null : rules.forNpc(npcId);
		return boss == null ? null : boss.meleePunish;
	}

	/**
	 * The fought boss started an animation (T-086): one BOSS ANIM line each, so
	 * a new boss's phases can be found from a log, and the tick of the one a
	 * punish answers kept.
	 */
	private void noteBossAnimation(NPC npc)
	{
		final int tick = tick();
		final int anim = npc.getAnimation();
		lastBossAnim = anim;
		final BossRules.MeleePunish punish = punishRuleFor(npc.getId());
		if (punish != null && anim == punish.onBossAnim)
		{
			punishAnimTicks.addLast(tick);
			while (punishAnimTicks.size() > PUNISH_ANIMS_KEPT)
			{
				punishAnimTicks.removeFirst();
			}
		}
	}

	/**
	 * The weapon's next due tick after an attack thrown on {@code thrownTick}
	 * at {@code speed}: a punish (T-086) waited for no cooldown and starts none,
	 * so the weapon's own next attack is due when it was, or on the next tick
	 * where it was already free.
	 */
	/**
	 * T-124: the player's own figures to the party, once a tick at most: a live
	 * update every {@link PartyShare#INTERVAL_TICKS} ticks while a fight in a
	 * boss's room runs, and the room's summary once it has ended. Only in a
	 * party and with the setting on.
	 */
	private void shareWithParty()
	{
		if (!PartyShare.mayShare(config.shareWithParty(), partyService.isInParty()))
		{
			return;
		}
		if (partyRoom != null && partyRoom.isEnded() && !partyRoomEndSent)
		{
			partyRoomEndSent = true;
			sendToParty(PartyShare.build(LuckVsSkillUpdate.ROOM_END, partyRoom, roomAttacks(partyRoom), raidNumber(partyRoom)));
		}
		final Encounter room = currentEncounter;
		final int tick = tick();
		if (room == null || room.isEnded() || !room.hasAttempts() || current == null
			|| current.isEnded() || !PartyShare.due(tick, partyLastSent))
		{
			return;
		}
		if (room != partyRoom)
		{
			partyRoom = room;
			partyRoomEndSent = false;
		}
		partyLastSent = tick;
		sendToParty(PartyShare.build(LuckVsSkillUpdate.LIVE, room, roomAttacks(room), raidNumber(room)));
	}

	private void sendToParty(LuckVsSkillUpdate update)
	{
		partyService.send(update);
		partySent++;
		// The loopback, when the server sends nothing back: your own update, fed to the board here.
		if (partyEcho && !partyEchoSeen && partySent > PartyShare.ECHO_WAIT)
		{
			final PartyMember me = partyService.getLocalMember();
			partyBoard.accept(me == null ? -1 : me.getMemberId(), update, PartyBoard.LOCAL_NAME, System.currentTimeMillis());
		}
	}

	// Every attack of the room's fights, as their timelines have them (none with Charts off).
	private List<FightTimeline.Attack> roomAttacks(Encounter room)
	{
		final List<FightTimeline.Attack> attacks = new ArrayList<>();
		for (Fight fight : room.getFights())
		{
			final FightTimeline line = timelines.of(fight);
			if (line != null)
			{
				attacks.addAll(line.attacks());
			}
		}
		return attacks;
	}

	// The plugin's own number for the room's raid, grouping its rooms on the board; 0 outside a raid.
	private static int raidNumber(Encounter room)
	{
		return room.getFights().isEmpty() ? 0 : room.getFights().get(0).getRaidId();
	}

	/**
	 * T-124: another member's update, from RuneLite's websocket thread (the
	 * board is synchronized). Your own echo is ignored, as RuneLite's DPS
	 * Counter ignores it, unless the dev loopback is on.
	 */
	@Subscribe
	public void onLuckVsSkillUpdate(LuckVsSkillUpdate update)
	{
		final PartyMember me = partyService.getLocalMember();
		final boolean own = me != null && me.getMemberId() == update.getMemberId();
		if (!PartyShare.keep(own, partyEcho))
		{
			return;
		}
		if (own && !partyEchoSeen)
		{
			partyEchoSeen = true;
		}
		partyBoard.accept(update.getMemberId(), update, own ? PartyBoard.ECHO_NAME : null, System.currentTimeMillis());
		// T-209: a member's own update for a room is the stronger proof they were in it; matched on the client thread.
		if (!own)
		{
			partySeen.shared(update.getMemberId(), update.r, System.currentTimeMillis());
		}
	}

	@Subscribe
	public void onPartyChanged(PartyChanged event)
	{
		partyBoard.clear();
		partySeen.clear();
		partyRoom = null;
		partyEchoSeen = false;
		partySent = 0;
	}

	@Subscribe
	public void onUserPart(UserPart event)
	{
		partyBoard.part(event.getMemberId());
	}

	/**
	 * T-209: the party's members in the scene now, at the fight: anywhere in an instance, within {@link
	 * PartySeen#OPEN_WORLD_TILES} of the target in the open world. Matched by name; only their ids are kept. And the
	 * sharing members' updates for this room, waiting since the last scan.
	 */
	private void scanPartyInFight()
	{
		final Encounter room = currentEncounter;
		final WorldView view = client.getTopLevelWorldView();
		if (room == null || view == null)
		{
			return;
		}
		partySeen.looked(room);
		partySeen.matchShared(room, System.currentTimeMillis());
		final PartyMember me = partyService.getLocalMember();
		final Map<Long, String> names = new HashMap<>();
		for (PartyMember m : partyService.getMembers())
		{
			names.put(m.getMemberId(), m.getDisplayName());
		}
		final Map<String, Long> byKey = PartySeen.byKey(names, me == null ? Long.MIN_VALUE : me.getMemberId());
		if (byKey.isEmpty())
		{
			return;
		}
		final Player local = client.getLocalPlayer();
		final WorldPoint at = targetNpc != null && targetNpc.getIndex() == current.getTargetIndex()
			? targetNpc.getWorldLocation() : local == null ? null : local.getWorldLocation();
		final boolean instance = view.isInstance();
		for (Player p : view.players())
		{
			if (p == null || p == local)
			{
				continue;
			}
			final Long id = byKey.get(PartySeen.key(p.getName()));
			final WorldPoint where = p.getWorldLocation();
			if (id != null && (at == null || where != null && PartySeen.inReach(instance, where.getX() - at.getX(),
				where.getY() - at.getY(), where.getPlane(), at.getPlane())))
			{
				partySeen.seen(room, id);
			}
		}
	}

	/**
	 * T-209: the party members in the room's fight, by id: seen in the scene at it, or sharing for it. Null when the
	 * room wasn't fought in a party. For the side panel's party rows (T-208).
	 */
	Set<Long> partyInFight(Encounter room)
	{
		return partySeen.inFight(room);
	}

	/** T-124: what the party has shared, for the side panel's Party card (T-125). Safe from any thread. */
	PartyBoard getPartyBoard()
	{
		return partyBoard;
	}

	/** The Royal Titans' elementals, each of whose deaths to the player brings the next attack a tick sooner (T-121). */
	static final Set<Integer> HASTENS_ON_KILL = GameData.idSet(DATA, "hastensOnKill");

	/** How many ticks sooner kills since {@code fromTick} bring the next attack (T-121): one each. */
	static int hasteSince(NavigableMap<Integer, Integer> kills, int fromTick)
	{
		if (fromTick == NEVER)
		{
			return 0;
		}
		int haste = 0;
		for (int n : kills.tailMap(fromTick, true).values())
		{
			haste += n;
		}
		return haste;
	}

	/**
	 * A splat of mine on an elemental of the Royal Titans that took its last
	 * hitpoints (T-121): once per elemental, the next attack a tick sooner -
	 * now, for a cooldown already booked, and for the attack whose own splats
	 * these were when it is booked after them, from {@link #elementalKills}.
	 */
	private void noteElementalKill(NPC npc, int tick)
	{
		if (!HASTENS_ON_KILL.contains(npc.getId()) || health.countedRemaining(npc.getIndex()) != 0
			|| !elementalsDown.add(npc.getIndex()))
		{
			return;
		}
		elementalKills.merge(tick, 1, Integer::sum);
		elementalKills.headMap(tick - 30).clear();
		if (attackDueTick != NEVER)
		{
			attackDueTick--;
		}
	}

	static int dueAfter(boolean punish, int dueBefore, int thrownTick, int speed)
	{
		return punish ? Math.max(dueBefore, thrownTick + 1) : thrownTick + speed;
	}

	/**
	 * Whether an attack thrown on {@code thrownTick} is a punish (T-086): the
	 * boss started the animation it answers {@code afterTicks} before.
	 */
	static boolean isPunishTick(Iterable<Integer> animTicks, int thrownTick, int afterTicks)
	{
		for (int t : animTicks)
		{
			if (t + afterTicks == thrownTick)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether a splat on {@code tick} is an attack of its own rather than the
	 * open burst's next splat (T-086), at a boss whose slam is punished: the
	 * burst is an ordinary blow of one splat that has had it, landed the tick
	 * before. A punish and the weapon's own swing land a tick apart, each its own
	 * attack: in Eric's Maggot King log each Zombie axe pair that dealt damage
	 * twice had two experience drops, a tick apart (58 then 22, 66 then 18).
	 */
	static boolean secondSplatIsOwnAttack(AttackSplats.Burst open, int tick)
	{
		return open != null && !open.isSpecial() && open.splats().count == 1 && open.given() >= 1
			&& open.lastTick() == tick - 1;
	}

	/** Whether a world has only one of this boss (T-088: the Giant Mole), so it is the same one after a trip away. */
	private boolean onePerWorld(int npcId)
	{
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		final BossRules.Boss boss = rules == null ? null : rules.forNpc(npcId);
		return boss != null && boss.onePerWorld;
	}

	/** The fight's target despawned alive (T-088): its fight is held for it. */
	private void leaveView(NPC npc)
	{
		final int tick = tick();
		final GameState state = client.getGameState();
		away = new BossAway(npc.getId(), npc.getIndex(), current.getTargetName(), client.getWorld(), tick,
			System.currentTimeMillis(), BossAway.playerLeft(state, lastLoadingTick, tick), lastBossAnim);
		away.instanced = instancedLastTick;
		// A boss part left alive on a trip (T-100): a fresh one under another index on the return is a new attempt.
		if (away.playerLeft && currentEncounter != null && currentEncounter.getFights().contains(current))
		{
			currentEncounter.noteLeftAlive(npc.getIndex(), npc.getId());
		}
	}

	/**
	 * T-164: whether the open fight can be held for the player's return ({@link BossAway#resumable}): a boss, outside a
	 * raid, alive, with something counted on it.
	 */
	private boolean canHold()
	{
		if (!inFight() || current.getAttempts() == 0)
		{
			return false;
		}
		final int index = current.getTargetIndex();
		final boolean targetDead = targetNpc != null && targetNpc.getIndex() == index && targetNpc.isDead();
		final int left = health.remaining(index, tick());
		final int full = current.getMaxHp();
		final boolean hurt = left >= 0 && full > 0 ? left < full
			: current.getDamageDealt() > 0;
		return BossAway.resumable(raidType != null, false, EncounterGroup.isUnscored(current.getTargetId()),
			targetDead, hurt);
	}

	/** T-164: the npc id a hold waits for: the target's as last seen, its form now. */
	private int heldId()
	{
		return targetLiveId > 0 ? targetLiveId : current.getTargetId();
	}

	/** T-164: the held fight's count, parked at a logout, back on its index; whether there was one to put back. */
	private boolean restoreHeldCount(int npcId)
	{
		if (!heldCountParked || away == null)
		{
			return false;
		}
		heldCountParked = false;
		final TargetHealth.Parked kept = health.unpark(away.npcIndex, npcId, client.getWorld(), HELD_OUTSIDE_RAID);
		if (kept == null)
		{
			return false;
		}
		damageByIndex.put(away.npcIndex, kept.extra);
		return true;
	}

	/**
	 * The held fight's target is back (T-088): after a burrow on its own index;
	 * after a trip on the same world, its index perhaps changed, with what was
	 * counted on it, its drain and its timeline carried to the new one.
	 */
	private void resumeFight(NPC npc)
	{
		final int from = current.getTargetIndex();
		// T-164: after a logout, the count kept for it.
		restoreHeldCount(npc.getId());
		final int to = npc.getIndex();
		if (from != to)
		{
			final Integer dealt = damageByIndex.remove(from);
			if (dealt != null)
			{
				damageByIndex.put(to, dealt);
			}
			health.move(from, to);
			drain.move(from, to);
		}
		final long gone = System.currentTimeMillis() - away.millis;
		if (currentEncounter != null)
		{
			// Still the same attempt (T-100), on the index it left from or, for a boss of one per world, another.
			currentEncounter.noteBack(from);
		}
		if (away.playerLeft)
		{
			current.resumeAfterTrip(to, gone);
			// The first overhead bar after the return says whether she is still the one left part-way down.
			barCheckOnReturn = true;
			returnLastSeenMillis = away.millis;
		}
		targetNpc = npc;
		targetLiveId = npc.getId();
		combatCalc.setTarget(npc);
		away = null;
	}

	/**
	 * Whether this npc is an add of the open fight's boss that leaves its fight open: one its group lists (T-084: Zulrah's
	 * snakelings), or one no list knows (T-163, {@link UnlistedAdds}). The second is judged on each attack at it, and a
	 * release past {@link UnlistedAdds#RELEASE_TICKS} ends the boss's fight here, at the switch, as it would have ended
	 * without the rule. A splat that is one attack's share across several npcs ({@code collateral}) is never taken as an
	 * unlisted add's: it stays the extra target it was.
	 */
	private boolean swattedAddOfOpenBoss(NPC npc, long now, boolean collateral)
	{
		if (npc == null || !inFight() || current.getTargetIndex() == npc.getIndex())
		{
			return false;
		}
		if (EncounterGroup.addKeepsBossFight(npc.getId(), current.getTargetId()))
		{
			return true;
		}
		if (!collateral && swatOf(npc) == Swat.IN_FIGHT)
		{
			noteWeakAdd(npc, true);
			return true;
		}
		if (collateral || !bossFightOpen() || !isAttackable(npc))
		{
			return false;
		}
		final String name = Text.removeTags(npc.getName());
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		final boolean isBoss = !isMonster(name, npc.getId(), false, rules);
		final int addHp = isBoss ? -1 : fullHitpoints(npc.getId());
		final int bossHp = current.getMaxHp();
		final UnlistedAdds.Spawn spawn = unlistedAdds.spawnOf(npc.getIndex());
		final int tick = tick();
		final UnlistedAdds.Verdict verdict = UnlistedAdds.judge(true, isBoss, name, current.getTargetName(), addHp, bossHp,
			spawn, tick, unlistedAdds.bossAttackTick());
		if (verdict == UnlistedAdds.Verdict.ADD)
		{
			unlistedAdds.addAttacked(npc.getIndex(), npc.getId(), tick, now);
			return true;
		}
		if (verdict == UnlistedAdds.Verdict.RELEASED)
		{
			unlistedAdds.releasedAt(tick, now);
			finalizeFight(false, Math.max(current.getStartMillis(), unlistedAdds.switchMillis()),
				"a different target was attacked: an add no list knows, " + UnlistedAdds.RELEASE_TICKS
					+ " ticks with the boss unattacked");
		}
		return false;
	}

	/**
	 * T-163: a boss's fight is open outside a raid (a boss by the hiscores' list, {@link EncounterGroup#isBossByName}, a
	 * group or the boss rules: whatever isn't a monster), its boss alive and in view.
	 */
	private boolean bossFightOpen()
	{
		return inFight() && raidType == null && away == null
			&& targetNpc != null && targetNpc.getIndex() == current.getTargetIndex() && !targetNpc.isDead()
			&& !isMonster(current.getTargetName(), current.getTargetId(), false,
				monsterStats == null ? null : monsterStats.rules());
	}

	/** T-180: how a weak add is swatted in passing: not at all (a fight of its own), into the fight open, or with none. */
	enum Swat
	{
		NONE, IN_FIGHT, NO_FIGHT
	}

	/**
	 * T-180: whether a hit on this npc opens a fight of its own. While a boss's fight is open, a monster or a boss's listed
	 * add of {@link EncounterGroup#WEAK_ADD_HP} full hitpoints or less is swatted in passing: nothing scored, its tick in the
	 * boss's fight. With none open, a boss's listed add that weak (Kephri's eggs before her, Hespori's flowers between her
	 * pieces), and a Scavenger beast anywhere in a raid, open no fight: their ticks go to the trip's time. Anything else,
	 * and everything outside a boss's fight that isn't a boss's add, is as before: a goblin killed on its own is a fight
	 * (T-157), the Tombs' Baboons room keeps its fights (no boss), and grouped parts (Olm's hands, the Guardians) are left
	 * alone.
	 */
	static Swat weakAddSwat(boolean inRaid, int addId, boolean addIsMonster, int addFullHp, boolean bossFightOpen)
	{
		if (inRaid && EncounterGroup.isScavenger(addId))
		{
			return Swat.NO_FIGHT;
		}
		final boolean listedAdd = EncounterGroup.isBossesAdd(addId);
		final boolean monster = EncounterGroup.of(addId) == null && addIsMonster;
		// T-220: a raid's weak monster outside its groups (the Scabaras puzzle's scarabs), boss fight or none.
		final boolean trash = EncounterGroup.isRaidTrash(inRaid, addId, addFullHp);
		// T-184: a Tombs monster whose hitpoints scale with the raid is never weak, at any raid level: Kephri's guardian
		// scarabs (a table's 40, 99 to 110 as Eric fights them) were swatted, and he wants their fights and the overlay's
		// DPS against them to weigh his weapons. A full hp read from the table alone had them at 40.
		if (!listedAdd && !monster && !trash || addFullHp <= 0 || addFullHp > EncounterGroup.WEAK_ADD_HP
			|| RaidScaling.tombsScales(addId))
		{
			return Swat.NONE;
		}
		if (bossFightOpen)
		{
			return Swat.IN_FIGHT;
		}
		return listedAdd || trash ? Swat.NO_FIGHT : Swat.NONE;
	}

	/** T-180: {@link #weakAddSwat} for this npc, against the fight open now. */
	private Swat swatOf(NPC npc)
	{
		if (npc == null || EncounterGroup.isBossForm(npc.getId()))
		{
			return Swat.NONE;
		}
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		final boolean monster = isMonster(Text.removeTags(npc.getName()), npc.getId(), false, rules);
		return weakAddSwat(raidType != null, npc.getId(), monster, fightHitpoints(npc), bossFightForAdds(npc));
	}

	/**
	 * T-184: the full hitpoints an npc is fought at: the raid's scaling of its table figure (RAID HP's: the Chambers' party
	 * factor, the Tombs' raid and path levels), the table's outside a raid.
	 */
	private int fightHitpoints(NPC npc)
	{
		final int table = fullHitpoints(npc.getId());
		if (raidType == null || table <= 0)
		{
			return table;
		}
		final MonsterStatsProvider.MonsterStats stats = monsterStats == null ? null : monsterStats.get(npc.getId());
		return RaidScaling.hitpoints(client, table, npc.getId(), stats == null ? null : stats.getVersion());
	}

	/** T-180: a boss's fight open, its target not this npc: a boss's encounter (its own parts and adds), or a boss alone. */
	private boolean bossFightForAdds(NPC npc)
	{
		if (!inFight() || away != null
			|| current.getTargetIndex() == npc.getIndex())
		{
			return false;
		}
		final int id = current.getTargetId();
		if (EncounterGroup.isBossEncounter(id))
		{
			return true;
		}
		return EncounterGroup.of(id) == null && !isMonster(current.getTargetName(), id, false,
			monsterStats == null ? null : monsterStats.rules());
	}

	// T-180: the weak adds already said in the log, by index, so each is said once.
	private final Set<Integer> weakAddsSaid = new HashSet<>();

	private void noteWeakAdd(NPC npc, boolean inFight)
	{
		if (weakAddsSaid.add(npc.getIndex()))
		{
			if (weakAddsSaid.size() > 256)
			{
				weakAddsSaid.clear();
			}
			if (!inFight && EncounterGroup.isRaidTrash(raidType != null, npc.getId(), fightHitpoints(npc)))
			{
				return;
			}
		}
	}

	/** T-163: the player's own attack on the open fight's target, what a provisional add's release counts from. */
	private void noteBossAttacked(NPC npc)
	{
		if (npc != null && inFight() && current.getTargetIndex() == npc.getIndex())
		{
			unlistedAdds.bossAttacked(tick());
		}
	}

	/** Full hitpoints from the monster data, else RuneLite's table; -1 when neither knows. */
	private int fullHitpoints(int npcId)
	{
		final MonsterStatsProvider.MonsterStats stats = monsterStats == null ? null : monsterStats.get(npcId);
		if (stats != null && stats.getHitpoints() > 0)
		{
			return stats.getHitpoints();
		}
		final Integer known = npcManager == null ? null : npcManager.getHealth(npcId);
		return known == null ? -1 : known;
	}

	/** A boss that never despawns still drops loot, and that is what says it died. */
	@Subscribe
	public void onNpcLootReceived(NpcLootReceived event)
	{
		handleNpcLootReceived(event);
	}

	private void handleNpcLootReceived(NpcLootReceived event)
	{
		final NPC npc = event.getNpc();
		final long now = System.currentTimeMillis();
		if (lootEndsFight(current, npc.getId(), npc.getIndex()))
		{
			finalizeFight(true, now, "loot received");
		}
		// A room ends with the kill that closed it, so the next opens a fresh one. Without it a grouped boss kept a whole
		// trip in the room the first kill opened, and the overlay read as a running total with the trip totals off. The loot
		// drop is the one event that says a KILL happened rather than a part of the boss dying - several deaths are one
		// Hueycoatl - and no loot fires inside a raid, so Olm and the Nylocas are untouched. Ended rather than dropped, so
		// the kill stays on the overlay to read. An add's drop is not the kill (T-055): the Sire's scions and spawns drop
		// loot mid-kill.
		if (currentEncounter != null && currentEncounter.closesOnLootFrom(npc.getId()))
		{
			closeRoom(now);
		}
	}

	/**
	 * A part of the room went down (T-061): for a boss that drops no loot event,
	 * that is what closes the room - Hespori at its death, the Royal Titans at the
	 * second titan's. {@code fell}: it changed into its beaten form rather than
	 * despawning dead.
	 */
	private void closeRoomOnDeath(NPC npc, boolean fell, long now)
	{
		closeRoomOnDeath(npc.getId(), npc.getIndex(), fell, now);
	}

	private void closeRoomOnDeath(int npcId, int npcIndex, boolean fell, long now)
	{
		if (currentEncounter != null && currentEncounter.closesOnDeathOf(npcId, npcIndex, fell))
		{
			closeRoom(now);
		}
	}

	/**
	 * T-174: whether an npc leaving view on {@code tick} has died by its kill message: the message for the fight on it
	 * came on that tick or the one before.
	 */
	static boolean killedByMessage(int messageTick, int messageIndex, int npcIndex, int tick)
	{
		return messageIndex == npcIndex && messageTick != NEVER && tick - messageTick >= 0
			&& tick - messageTick <= 1;
	}

	// Ends the room open now on its kill. Ended rather than dropped, so the kill stays on the overlay to read.
	private void closeRoom(long now)
	{
		currentEncounter.end(now);
		// The export rebuilds its rooms from the fights alone, so the fight the kill closed on carries the boundary into the
		// file.
		final List<Fight> held = currentEncounter.getFights();
		if (!held.isEmpty())
		{
			held.get(held.size() - 1).closeRoom();
		}
	}

	/**
	 * Whether loot from this NPC ends the fight open on {@code current} (T-055):
	 * its own loot always does; another NPC's only when it is part of the same
	 * boss and not one of its adds. An add's drop ends the add's own fight and
	 * nothing else.
	 */
	static boolean lootEndsFight(Fight current, int npcId, int npcIndex)
	{
		return current != null && !current.isEnded()
			&& (current.getTargetIndex() == npcIndex
			|| EncounterGroup.lootIsTheKill(npcId) && EncounterGroup.sameGroup(npcId, current.getTargetId()));
	}

	/** The other death signal (T-100): RuneLite's own, for the local player, as its Death Indicator plugin reads it. */
	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		if (event.getActor() != null && event.getActor() == client.getLocalPlayer()
			&& playerDeath.died(tick()))
		{
			playerDied();
		}
	}

	/**
	 * The player died (T-100). Outside a raid the attempt is over: the open
	 * fight ends there, and the room closes without its kill, with "died" on
	 * its last fight. No T-088 hold follows: the respawn's loading screen is not
	 * a trip. In a raid the team can still kill the boss, so the room goes on,
	 * the death is marked, and the player's ticks count as nothing until they
	 * attack again (a guess: no raid log yet).
	 */
	private void playerDied()
	{
		final int tick = tick();
		final long now = System.currentTimeMillis();
		final boolean targetDead = inFight() && targetNpc != null && targetNpc.isDead()
			&& targetNpc.getIndex() == current.getTargetIndex();
		final PlayerDeath.Outcome outcome = PlayerDeath.outcome(raidType != null, currentEncounter, targetDead);
		if (outcome == PlayerDeath.Outcome.KILL_STANDS)
		{
			return;
		}
		if (outcome == PlayerDeath.Outcome.RAID_GOES_ON)
		{
			deadInRaid = true;
			return;
		}
		// T-164: a boss left alive and hurt, outside a raid, is held for the return rather than ended: fought again on the
		// same index and world within the window, the fight carries on with its count; otherwise the room ends here, as
		// the death ended it before (T-100), when the hold runs out or another target is fought.
		if (canHold() && !instancedLastTick && (away == null || away.resumableAfterLeaving()))
		{
			away = away == null ? new BossAway(heldId(), current.getTargetIndex(), current.getTargetName(), client.getWorld(),
				tick, now, true, lastBossAnim, BossAway.Cause.PLAYER_DIED, true) : away.withPlayerDied(tick, now);
			return;
		}
		final Encounter room = currentEncounter;
		if (inFight())
		{
			finalizeFight(false, now, "the player died");
		}
		away = null;
		if (outcome == PlayerDeath.Outcome.ROOM_ENDS)
		{
			room.closeWithoutKill(now, "died");
		}
	}

	/**
	 * Ends a boss's room the player left without its kill (T-100): a logout or
	 * a hop. Its last fight carries the boundary, with "left", so History does
	 * not join it to the next attempt under the same name. A killed room or an
	 * empty one ends as before.
	 */
	private void endRoomLeft(Encounter room, long now)
	{
		if (room != null && !room.isEnded() && room.hasAttempts() && !room.isKilled())
		{
			room.closeWithoutKill(now, "left");
			return;
		}
		endRoom(room, now);
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		handleNpcDespawned(event);
	}

	private void handleNpcDespawned(NpcDespawned event)
	{
		final NPC npc = event.getNpc();
		// T-174: gone on the tick of its kill message, or the next, is dead, whatever its dead flag says.
		final boolean byMessage = !npc.isDead()
			&& killedByMessage(killMessageTick, killMessageIndex, npc.getIndex(), tick());
		// Before the fight on it is closed: whether it was the player's target, for the slayer table's check (T-090).
		if (npc.isDead())
		{
			combatCalc.onNpcDiedForSlayer(npc, current != null && current.getTargetIndex() == npc.getIndex(),
				tick());
		}
		closeOnDespawn(npc, byMessage);
		deadSince.remove(npc.getIndex());
		elementalsDown.remove(npc.getIndex());
		// After the fight on it is closed. Whatever was fighting it: a death a party member landed counts as well.
		if (npc.isDead() || byMessage)
		{
			closeRoomOnDeath(npc, false, System.currentTimeMillis());
		}
		// The drain dies with the NPC, as its stats do: after the fight on it has been closed, which saves them. Not a held
		// fight's target's (T-088): it is coming back, and its drain regenerates through the gap.
		if (away == null || away.npcIndex != npc.getIndex())
		{
			drain.forget(npc);
			damageModifiers.forget(npc);
		}
	}

	/** T-175: whether an npc leaving the scene keeps its count for its return: a boss form, alive, in a raid. */
	static boolean parksOnLeaving(boolean inRaid, boolean dead, int npcId)
	{
		return inRaid && !dead && (EncounterGroup.isBossForm(npcId) || EncounterGroup.isOlmPart(npcId));
	}

	private void closeOnDespawn(NPC npc, boolean killedByMessage)
	{
		// What it had left goes too - the server can hand its index to the next spawn. The fight's own target is kept until
		// the fight is closed below, which reconciles against it. A dead one's damage as well: a respawn on the index
		// would otherwise start at what the last one had left.
		if (!inFight() || current.getTargetIndex() != npc.getIndex())
		{
			// T-175: a boss's form leaving alive in a raid (Akkha, teleporting away while his shadow is fought) comes back to
			// the count it left with.
			if (parksOnLeaving(raidType != null, npc.isDead(), npc.getId()))
			{
				final int extra = damageByIndex.getOrDefault(npc.getIndex(), 0);
				health.parkGone(npc.getIndex(), client.getWorld(), raidCounter, extra);
			}
			else
			{
				health.forget(npc.getIndex());
			}
			if (npc.isDead())
			{
				damageByIndex.remove(npc.getIndex());
			}
		}
		if (!inFight())
		{
			return;
		}
		// T-136: gone with nothing left is a death, whatever the npc's dead flag says. The Judge of Yama took its last
		// hitpoints at [7712] of Eric's first Yama log (Eric's 199 and the partner's 201 of its 400), played 9042, and
		// despawned at [7717] not flagged dead: held as gone alive (T-088), its eleven ticks went uncounted and Yama's fight
		// waited for a target switch.
		final boolean dead = diedOnDespawn(npc.isDead() || killedByMessage, current.getTargetIndex() == npc.getIndex()
			? health.remaining(npc.getIndex(), tick()) : -1);
		if (current.getTargetIndex() == npc.getIndex() && !dead && away != null && away.npcIndex == npc.getIndex())
		{
			return;
		}
		if (current.getTargetIndex() == npc.getIndex() && !dead && PlayerDeath.holdsOnDespawn(playerDeath.isDead()))
		{
			// Gone alive (T-088): a burrow, or the player leaving on a trip. Held, not finished. Never after a death (T-100):
			// the fight ended there, and the respawn's loading screen is not a trip.
			leaveView(npc);
			return;
		}
		if (current.getTargetIndex() == npc.getIndex())
		{
			// An add of the room dying is the room going on (T-021): what the boss and the other adds have left is kept.
			finalizeFight(dead, System.currentTimeMillis(), dead ? "target died" : "target despawned",
				dead && (roomGoesOnAtDeath(currentEncounter, current, npc.getId())
					|| separatePartGoesOn(currentEncounter, current, npc.getId(), npc.getIndex(), false)));
			return;
		}
		// A boss made of several NPCs does not die on the one being hit: the Hueycoatl is killed at its head while the fight
		// is open on a body segment, so the death despawns an index the fight never heard of. Only a death, and only within
		// the group, so an add dying beside a boss cannot claim it - nor one of the group's own adds: an unscored npc is
		// never the boss. With the Abyssal Sire's spawns in its group, every spawn that died would otherwise have ended the
		// fight on the Sire as a kill (T-020). And only a part of the same boss (T-064): a Kraken tentacle dying, or a partner's
		// titan, is not the boss you are fighting.
		if (npc.isDead() && EncounterGroup.otherFallEndsFight(npc.getId(), current.getTargetId()))
		{
			finalizeFight(true, System.currentTimeMillis(), "another part of the same boss died");
		}
	}

	// Advances the attack cooldown by a tick and books the tick as an attack, as wasted, or as still on cooldown.
	private void trackAttackCooldown()
	{
		final boolean attacked = attackObservedTick == tick();
		attackObservedTick = -1;
		// A held fight whose target never came back ends as left, at the tick it was last seen (T-088).
		if (away != null && inFight() && away.timedOut(tick(),
			System.currentTimeMillis()))
		{
			finalizeFight(false, away.millis, String.format("its target %s since tick %d, %d ticks: left",
				away.cause == BossAway.Cause.OUT_OF_VIEW ? "out of view" : "held (" + away.describe() + ")", away.tick,
				tick() - away.tick));
			away = null;
		}

		if (!inFight())
		{
			attackDueTick = NEVER;
			lastBookedThrowTick = NEVER;
			lastAttackFromProjectile = false;
			return;
		}
		if (deadInRaid)
		{
			// Died in a raid (T-100): nothing counts until the player attacks again.
			if (!attacked)
			{
				return;
			}
			deadInRaid = false;
		}
		if (attacked)
		{
			// Before anything reads the style: which event proved this attack decides whether a queued cast can be what went
			// out.
			combatCalc.noteAttackKind(attackObservedFromProjectile || attackObservedFromCast);
			// The tick the attack went out on, which is the lag of whatever proved it and not a fixed offset. The prayer is read
			// back from there, never live: read live it counts one switched on after the swing. The potion is taken as it stood
			// when the attack went out, since drinking after it cannot have boosted it.
			final int attackTick = tick() - attackObservedLag;
			// And the fight it was thrown IN, which is not always the one open now. A booking arrives a tick or two after the
			// attack, and a kill in between opens the next fight first - so the last swings of one kill were being counted
			// against the next, which began life reading two attacks and two switches before a blow had been struck.
			// An attack at one of the boss's adds swatted in passing is not the boss's (T-084): the fight open on the attack's
			// tick would otherwise take it, with the boss's expectation and no splat to answer it.
			final boolean onAdd = attackObservedNpcIndex >= 0 && attackObservedNpcId >= 0 && current != null
				&& !current.isEnded() && current.getTargetIndex() != attackObservedNpcIndex
				&& (EncounterGroup.addKeepsBossFight(attackObservedNpcId, current.getTargetId())
					|| unlistedAdds.isAccepted(attackObservedNpcIndex)
					|| attackObservedNpc != null && attackObservedNpc.getIndex() == attackObservedNpcIndex
						&& swatOf(attackObservedNpc) == Swat.IN_FIGHT);
			// T-180: at a weak add with no fight open: its tick goes to the trip's time.
			final boolean onWeakAdd = !onAdd && attackObservedNpc != null && attackObservedNpc.getIndex() == attackObservedNpcIndex
				&& swatOf(attackObservedNpc) == Swat.NO_FIGHT;
			Fight attacker = onAdd || onWeakAdd ? null : attackerFor(attackObservedNpcIndex, attackTick, current, lastFinished);
			// A shot lands only on the npc its projectile was aimed at (T-101), unless what threw it hits several. A splat of
			// mine on another npc in between opened a fight there - a thrall's last 0 on Araxxor, in Eric's 21:40 log - and the
			// crossbow shot at a Mirrorback was booked to Araxxor, its 31 left unmatched. Booked on the npc it was aimed at,
			// opening its fight again if that one was dropped.
			if (belongsToAimedNpc(attackObservedFromProjectile, lastAttackSplashes, attackObservedNpcIndex, attacker))
			{
				final NPC aimed = attackObservedNpc;
				final boolean reopen = aimed != null && aimed.getIndex() == attackObservedNpcIndex && !aimed.isDead()
					&& swatOf(aimed) == Swat.NONE
					&& isFightable(aimed);
				if (reopen)
				{
					startFight(aimed, System.currentTimeMillis());
				}
				attacker = reopen && current != null && current.getTargetIndex() == attackObservedNpcIndex ? current : null;
			}
			if (attacker == null)
			{
				// Thrown during a fight that has since been discarded. The cooldown still has to advance.
				// At the speed held when it went out (T-086): a bow shot at a larva is booked two ticks later, by when the staff
				// is often back in hand.
				final Integer threwAt = onAdd ? speedByTick.get(heldTick(attackSwitchTick, attackTick)) : null;
				attackDueTick = attackTick + (threwAt != null ? threwAt : combatCalc.attackSpeedTicks())
					- hasteSince(elementalKills, attackTick);
				lastBookedThrowTick = attackTick;
				lastAttackFromProjectile = attackObservedFromProjectile;
				combatCalc.noteAttackKind(true);
				// T-181: a cast spends its click here too. A Crumble Undead at Vorkath's spawn was left in hand for the rest of
				// its window, so his next bolt was read, named and scored as the spell ([37098] of Eric's log of 2026-11-06
				// 11:38: "named by the throw's spell Crumble Undead", max 18, chances 0.11, against the bolt's 63 and 0.84).
				if (spendsTheCast(attackObservedFromProjectile, attackObservedFromCast))
				{
					combatCalc.noteAttackThrown();
				}
				if (onAdd && !onWeakAdd)
				{
					/* At one of the boss's adds (T-084): nothing about it is scored. T-300: nor is its time the boss's fight's,
					 * from here until the next attack at the boss (Fight.atAdds). */
					current.atAdds = true;
				}
				return;
			}
			// The target's id on the attack tick: the phase the attack was rolled against (T-020).
			final int targetId = targetIdOn(attacker, attackTick);
			// T-137: whether a special threw it, asked before the scoring below spends its energy fall.
			final int thrownDrop = unspentSpecialFor(unspentSpecDrops, attackOriginTick, attackTick);
			final SpecialAttack thrownSpecial = thrownDrop == NEVER ? null
				: SpecialAttack.forItem(specialWeapon(specWeaponByDrop, thrownDrop,
				weaponByTick.getOrDefault(heldTick(attackSwitchTick, attackTick), combatCalc.equippedWeaponId())));
			// Whether this attack dealt damage, read from the tick it went out, which is where the gauntlets are armed or spent:
			// every style passes through this one place with its attack tick worked out.
			if (combatCalc.usesConflictionGauntlets())
			{
				combatCalc.noteMagicResolved(attacker.getTargetIndex(), !dealtDamageOn(attackTick));
			}
			attacker.recordAttackMade();
			describeForTimeline(attacker, attackTick, heldTick(attackSwitchTick, attackTick));
			// The room remembers it too. From here every fight under it counts its ticks from the first one, rather than each
			// waiting to be attacked in its own right.
			if (currentEncounter != null && !currentEncounter.isEnded())
			{
				currentEncounter.noteAttack(System.currentTimeMillis());
			}
			if (attacker.isScored())
			{
				// Sampled on the tick the attack went out, so the figures describe the loadout that threw it and one attack takes
				// one sample however it ends.
				sampleExpected(attacker, attackTick);
			}
			// Last of all: everything above describes the attack that just went out, the cooldown included. Taken from the tick
			// the attack went out on and with the speed in force then - this is the booking tick, which trails the attack, so
			// reading the speed here reads it off whatever is held now.
			final Integer threwAt = speedByTick.get(heldTick(attackSwitchTick, attackTick));
			final int speed = speedAfter(bookedSpeed(attackResetsDelay, attackDroppedCast && attackSwitchTick == NEVER,
				threwAt, combatCalc.attackSpeedTicks()), thrownSpecial, attackResetsDelay);
			final boolean punished = punishedAttack();
			attackDueTick = dueAfter(punished, attackDueTick, attackTick, speed);
			lastBookedThrowTick = Math.max(lastBookedThrowTick, attackTick);
			// Elementals its own splats killed before it was booked, as a projectile's are on the tick it is seen (T-121).
			final int haste = punished ? 0 : hasteSince(elementalKills, attackTick);
			if (haste > 0)
			{
				attackDueTick -= haste;
			}
			// T-137: Scatter ashes that killed a demon. OSRS Wiki, read 2026-10-31: Purging staff: "if the demonic creature
			// targeted dies from Scatter ashes ... the player's next attack can be used three ticks earlier"; "will effectively
			// change the player's attack speed from 5 down to 3". Eric's 14:02 Yama log: the special thrown on 8242 killed a
			// Void Flare (a demon in the monster data) as it landed on 8245, and the next cast went out on 8245.
			final MonsterStatsProvider.MonsterStats targetStats = monsterStats == null ? null : monsterStats.get(targetId);
			if (!punished && scatterAshesKill(thrownSpecial, targetStats != null && targetStats.hasAttribute("demon"),
				health.remaining(attacker.getTargetIndex(), tick())))
			{
				attackDueTick = Math.min(attackDueTick, attackTick + SCATTER_ASHES_KILL_SPEED);
			}
			lastAttackFromProjectile = attackObservedFromProjectile;
			if (spendsTheCast(attackObservedFromProjectile, attackObservedFromCast))
			{
				// Only a cast can spend a cast. A melee blow landing on the tick the spell was clicked would otherwise consume it,
				// and the cast a tick later then read as the weapon. A cast seen from its animation spends it too (T-066): it was
				// left in hand, and the bow's next shot was taken as the spell.
				combatCalc.noteAttackThrown();
			}
			// Last: back to describing the loadout rather than one past attack, so the overlay goes on showing a queued cast
			// between attacks.
			combatCalc.noteAttackKind(true);
			return;
		}
		// The target out of view (T-088): no attack is possible, so nothing counts. On a trip the time away is no part of the
		// fight; gone from a player who stayed (a burrow), the run to her once she is back is what counts (T-097).
		if (away != null)
		{
			return;
		}
		// The trip totals take the same ticks as they happen, so the share shown in whole-trip mode moves during a fight
		// rather than only at its end.
		if (EncounterGroup.isUnattackable(targetLiveId) || targetIsDying())
		{
			return;
		}
		// The room's exemption, not this fight's: a room of one-attack fights would otherwise never get past it.
		final boolean roomEngaged = currentEncounter != null && !currentEncounter.isEnded()
			&& currentEncounter.isEngaged();
		// Every tick from the first attack is the fight's time (T-239: on cooldown or idle, no longer told apart).
		current.recordTickSpent(roomEngaged);
	}

	// The hidden per-account key holding the blowpipe dart last seen (T-015).
	private static final String DART_SEEN_KEY = "blowpipeDartSeen";
	// Whether this login's remembered dart has been read. Read on the first tick logged in, when the account's profile is
	// known, and again after every logout or hop.
	private boolean dartLoaded;

	// Darts used on the blowpipe: "Dragon dart -> Toxic blowpipe". Loading them is the one moment the game shows which.
	private void noteDartsLoaded(MenuOptionClicked event)
	{
		if (!"Use".equals(event.getMenuOption()) || event.getMenuTarget() == null)
		{
			return;
		}
		final BlowpipeDart dart = BlowpipeDart.fromUseTarget(Text.removeTags(event.getMenuTarget()));
		if (dart != null)
		{
			rememberDart(dart, "darts used on the blowpipe, tick " + tick());
		}
	}

	// The blowpipe's Check message names its darts. Any "Darts:" message not understood is logged, since the wording was
	// written from memory of the game rather than a log.
	private void noteBlowpipeCheck(String message)
	{
		if (!message.contains("Darts"))
		{
			return;
		}
		final BlowpipeDart dart = BlowpipeDart.fromCheckMessage(message);
		if (dart == null)
		{
			return;
		}
		rememberDart(dart, "blowpipe checked, tick " + tick());
	}

	// T-150: a blowpipe shot of mine flies as its dart's projectile (gameval SpotanimID), so the dart is known from every
	// ordinary shot. Remembered only when it differs: the Check message and darts used on it are the other ways.
	private void noteDartInFlight(int projectileId, int thrownTick)
	{
		final BlowpipeDart dart = BlowpipeDart.fromProjectile(projectileId);
		if (dart == null || dart == combatCalc.getLoadedDart()
			|| !isDartBlowpipe(weaponByTick.getOrDefault(thrownTick, combatCalc.equippedWeaponId())))
		{
			return;
		}
		rememberDart(dart, "seen in flight, tick " + tick());
	}

	/** T-150: the Toxic blowpipe or the Blazing blowpipe, the two that shoot darts. */
	static boolean isDartBlowpipe(int weaponItemId)
	{
		return SpecialAttack.forItem(weaponItemId) == SpecialAttack.TOXIC_BLOWPIPE;
	}

	private void rememberDart(BlowpipeDart dart, String how)
	{
		combatCalc.setBlowpipeDart(dart, how);
		configManager.setRSProfileConfiguration(PvmPerformanceConfig.GROUP, DART_SEEN_KEY, dart.name());
	}

	// The dart remembered for this account, else nothing (the calc then assumes dragon).
	private void loadRememberedDart()
	{
		final String name = configManager.getRSProfileConfiguration(PvmPerformanceConfig.GROUP, DART_SEEN_KEY);
		if (name == null)
		{
			// Another account may have been logged in before: its dart is not this one's.
			combatCalc.setBlowpipeDart(BlowpipeDart.DRAGON, "assumed, not seen yet");
			return;
		}
		try
		{
			combatCalc.setBlowpipeDart(BlowpipeDart.valueOf(name), "remembered for this account");
		}
		catch (IllegalArgumentException e)
		{
			debug.log("BLOWPIPE remembered dart '%s' is not one this knows", name);
		}
	}

	/**
	 * Notes that an attack went out this tick. Called only from the two events
	 * that prove one did, and whose tick is exact: a melee hitsplat lands on the
	 * tick it was thrown, and a projectile is created on the tick it was fired.
	 */
	private void recordAttackObserved(boolean fromProjectile, NPC npc)
	{
		recordAttackObserved(fromProjectile, npc,
			fromProjectile ? PROJECTILE_BOOKING_LAG : MELEE_BOOKING_LAG, !fromProjectile);
	}

	private void recordAttackObserved(boolean fromProjectile, NPC npc, int bookingLag)
	{
		recordAttackObserved(fromProjectile, npc, bookingLag, false);
	}

	// How far behind the attack this observation is depends on what proved it, and there are three answers rather than
	// two: a melee blow lands the tick it is thrown, a projectile surfaces two ticks later, and a cast with no projectile
	// lands three.
	private void recordAttackObserved(boolean fromProjectile, NPC npc, int bookingLag, boolean meleeBlow)
	{
		final int npcId = npc.getId();
		attackFromDrop = false;
		// The npc it was aimed at: the attack is booked into that npc's fight, whatever is open by the booking (T-021).
		attackObservedNpcIndex = npc.getIndex();
		attackObservedNpc = npc;
		attackObservedLag = bookingLag;
		// Recorded here rather than at the booking, which is a tick or two later: this is what says a weapon is on cooldown,
		// and it has to be true from the moment the attack goes out.
		lastAttackSeenTick = tick();
		attackObservedTick = tick();
		attackObservedFromProjectile = fromProjectile;
		attackObservedFromCast = false;
		attackObservedSplash = false;
		attackIsMechanic = false;
		attackResetsDelay = false;
		delayResetTick = NEVER;
		attackDroppedCast = false;
		attackOriginTick = tick();
		attackObservedNpcId = npcId;
		attackObservedMaxHit = combatCalc.maxHit(npcId);
		attackObservedAccuracy = combatCalc.hitChance(npcId);
		final DamageMoments ordinary = combatCalc.averageHitMoments(npcId);
		final DamageMoments special = combatCalc.specialAttackMoments(npcId);
		attackObservedAverageHit = meanOf(ordinary);
		attackObservedSpecMaxHit = combatCalc.specialAttackMaxHit(npcId);
		attackObservedSpecAccuracy = combatCalc.specialAttackLandChance(npcId);
		attackObservedSpecAverageHit = meanOf(special);
		attackObservedVariance = varianceOf(ordinary);
		attackObservedSpecVariance = varianceOf(special);
		attackObservedCap = capLeft(npc.getIndex());
		// A weapon swapped on a tick is not wielded until the next one, so an attack thrown on the tick of a switch used what
		// was held before it. The client shows the new weapon immediately, which is why the figures have to come from the
		// tick before the change rather than from now. This holds for every switch, not only one that lands on a melee
		// weapon: magic to ranged and staff to staff are the same case. Judged against the tick the attack was THROWN on
		// (T-065): a projectile is seen two ticks after its throw, so a switch on the throw's tick was missed, and a bow of
		// faerdhinen shot fired just before swapping to a blowpipe was scored as the blowpipe.
		attackThrownTick = tick() - bookingLag;
		// T-140: a melee blow carries a switch made on its own tick: in Eric's logs, 7 of 48 blows whose worn items changed on
		// their throw's tick hit over the loadout from before it, each within the one after ([734] of the 19:06 log: a 56
		// against the Tormented bracelet's 51, within the Barrows gloves' 56; the Judge's 54s with the Emberlight against the
		// staff's 36). Shots and casts keep T-065's rule.
		attackSwitchTick = switchSinceThrow(switchSearchFrom(attackThrownTick, meleeBlow), tick(),
			gearChangeTicks);
		// T-170: unless what was held before the switch couldn't have thrown it: a shot after switching back from the
		// Soulflame horn, whose special only enticed, was scored as the horn's (Eric's duo Tombs of 2026-11-04, [72672] and
		// [74124]: a 33 against the horn's max 21, the bow's XP on its throw).
		if (attackSwitchTick != NEVER)
		{
			final int before = heldTick(attackSwitchTick, attackThrownTick);
			// The horn is a melee weapon whatever the combat tab has caught up with (a 5-tick crush, OSRS Wiki).
			final Boolean heldMelee = weaponByTick.getOrDefault(before, -1) == ItemID.SOULFLAME_HORN ? Boolean.TRUE
				: settledMelee(before);
			if (!couldHaveThrown(fromProjectile, meleeBlow, heldMelee))
			{
				attackSwitchTick = NEVER;
			}
		}
		// T-229: unless the throw's Magic carries a spell's base and the weapon held before the switch had no spell in hand
		// (a powered staff, a melee weapon): it was the spell, cast with what came after. At Yama a Dark Demonbane thrown
		// on the tick of a switch from the Eye of Ayak was scored as the Eye's (max 32 for a 49), and one from the Soulflame
		// horn as the horn's (max 16 for a 25): Eric's log of 2026-12-01, [74988] and [71620], each paying 43-44 Magic
		// over its damage's share, the spell's base.
		if (attackSwitchTick != NEVER)
		{
			final int before = heldTick(attackSwitchTick, attackThrownTick);
			final double base = xpLedger.spellBaseOn(attackThrownTick);
			if (spellCastAfterSwitch(base, spellByTick.containsKey(before), spellByTick.get(before)))
			{
				attackSwitchTick = NEVER;
			}
		}
		// What it was thrown with decides whether another npc's splat in its window is its splash (T-092).
		lastAttackSplashes = hitsSeveralTargets(weaponByTick.getOrDefault(heldTick(attackSwitchTick, attackThrownTick),
			combatCalc.equippedWeaponId()), combatCalc.isMeleeEquipped() ? null : combatCalc.activeSpellName());
		// A melee blow thrown on the tick a slam is punished on (T-086). The booking also asks that no cast or projectile
		// proved it.
		final BossRules.MeleePunish punish = fromProjectile || !combatCalc.isMeleeEquipped() ? null : punishRuleFor(npcId);
		attackIsPunish = punish != null && isPunishTick(punishAnimTicks, attackThrownTick, punish.afterTicks);
		// The rows are keyed by the id the target wore on their tick, and the attack was rolled against the one it wore at
		// the throw.
		final int thrownAtId = targetIds.idOn(attackThrownTick, npc.getIndex(), npcId);
		attackFiguresTick = figuresTickBeforeSwitch(attackThrownTick, attackSwitchTick, gearChangeTicks,
			tick ->
			{
				// T-140: or the row for the npc it was aimed at, where the shown fight was another's (T-107): the Judge's
				// first staff cast at [716], thrown while Yama's fight was the one shown.
				final double[] row = rowFor(expectedByTick.get(tick), aimedByTick.get(tick), thrownAtId, npc.getIndex());
				return row != null && (int) row[EXP_NPC_ID] == thrownAtId && row[EXP_ACCURACY] >= 0;
			}, SWITCH_LOOKBACK_TICKS);
		if (attackFiguresTick != NEVER)
		{
			final double[] earlier = rowFor(expectedByTick.get(attackFiguresTick), aimedByTick.get(attackFiguresTick),
				thrownAtId, npc.getIndex());
			attackObservedNpcId = thrownAtId;
			attackObservedMaxHit = (int) earlier[EXP_MAX];
			attackObservedAccuracy = earlier[EXP_ACCURACY];
			attackObservedAverageHit = earlier[EXP_AVERAGE];
			attackObservedSpecMaxHit = (int) earlier[EXP_SPEC_MAX];
			attackObservedSpecAccuracy = earlier[EXP_SPEC_ACCURACY];
			attackObservedSpecAverageHit = earlier[EXP_SPEC_AVERAGE];
			attackObservedVariance = earlier[EXP_VARIANCE];
			attackObservedSpecVariance = earlier[EXP_SPEC_VARIANCE];
			attackObservedCap = (int) earlier[EXP_CAP];
		}
	}

	/**
	 * The first tick the worn items changed on since an attack thrown on
	 * {@code thrownTick} (T-065), up to {@code now} when it was seen; {@code
	 * Integer.MIN_VALUE} where nothing changed. A swap is wielded only from the
	 * tick after it, so a change on the throw's own tick counts: the attack still
	 * went out with what was held before it.
	 */
	/**
	 * T-140: the first tick a switch can have come after an attack thrown on {@code thrownTick}: that tick for a shot or a
	 * cast (T-065), the next one for a melee blow, which carries a switch made on its own tick.
	 */
	static int switchSearchFrom(int thrownTick, boolean meleeBlow)
	{
		return meleeBlow ? thrownTick + 1 : thrownTick;
	}

	static int switchSinceThrow(int thrownTick, int now, Iterable<Integer> changeTicks)
	{
		int earliest = Integer.MAX_VALUE;
		for (int t : changeTicks)
		{
			if (t >= thrownTick && t <= now)
			{
				earliest = Math.min(earliest, t);
			}
		}
		return earliest == Integer.MAX_VALUE ? NEVER : earliest;
	}

	/**
	 * T-170: whether a fall in special energy is the Soulflame horn's Entice: the horn in hand, or held on the tick before
	 * by a player who has already switched to a weapon with no special of its own (a switch back made on the same tick).
	 */
	static boolean isEntice(int weaponNow, int weaponBefore, boolean nowHasSpecial)
	{
		return weaponNow == ItemID.SOULFLAME_HORN || weaponBefore == ItemID.SOULFLAME_HORN && !nowHasSpecial;
	}

	/** T-170: an item's name for the log, or its id when there is none. */
	private String itemName(int itemId)
	{
		if (itemId <= 0)
		{
			return "nothing";
		}
		final net.runelite.api.ItemComposition item = itemManager == null ? null : itemManager.getItemComposition(itemId);
		return item == null ? "item " + itemId : item.getName() + " #" + itemId;
	}

	/**
	 * T-170: whether the combat tab showed a melee weapon on {@code tick}, where the weapon then had been held since the
	 * tick before (the tab lags a swap by a tick); null when it can't say.
	 */
	private Boolean settledMelee(int tick)
	{
		final Integer weapon = weaponByTick.get(tick);
		final Integer before = weaponByTick.get(tick - 1);
		return weapon == null || !weapon.equals(before) ? null : meleeByTick.get(tick);
	}

	/**
	 * T-170: whether a weapon held as a melee weapon ({@code heldMelee}) or not could have thrown an attack seen as a
	 * projectile or as a melee blow: a melee weapon throws no projectile, and a bow strikes no blow. Unknown says yes.
	 */
	/**
	 * Whether a booked attack spends the manual cast in hand: only a cast or a projectile can (a melee blow landing on the
	 * tick the spell was clicked would otherwise consume it). T-181: wherever it was booked, a fight's target or one of its
	 * adds swatted in passing.
	 */
	static boolean spendsTheCast(boolean fromProjectile, boolean fromCast)
	{
		return fromProjectile || fromCast;
	}

	/**
	 * T-229: the least spell base taken as a spell's: the smallest combat spell's is 5.5 (Wind Strike, OSRS Wiki), and a
	 * powered staff's attack reads within about 1 of none, from rounding.
	 */
	static final double SPELL_BASE_MIN = 5.0;

	/**
	 * T-229: whether an attack whose throw paid {@code spellBase} Magic over its damage's share was the spell in hand
	 * after a switch made on its throw's tick, not the attack of the weapon held before it: that tick was read
	 * ({@code heldRead}) and had no spell in hand ({@code held} null: a powered staff or a melee weapon).
	 */
	static boolean spellCastAfterSwitch(double spellBase, boolean heldRead, Spell held)
	{
		return spellBase >= SPELL_BASE_MIN && heldRead && held == null;
	}

	static boolean couldHaveThrown(boolean fromProjectile, boolean meleeBlow, Boolean heldMelee)
	{
		if (heldMelee == null)
		{
			return true;
		}
		if (fromProjectile)
		{
			return !heldMelee;
		}
		return !meleeBlow || heldMelee;
	}

	/**
	 * Which tick's figures an attack thrown on {@code thrownTick} is scored with
	 * when the worn items changed on {@code switchTick}, at or after the throw
	 * (T-065): the last tick with figures before that switch. A tick's figures
	 * are read at its GameTick, after any switch made on it, so the tick before
	 * the switch holds the loadout the attack was thrown with. Never earlier than
	 * a change before the throw, whose tick already shows it but whose earlier
	 * ones do not. {@code Integer.MIN_VALUE} for no switch, or no such figures.
	 */
	static int figuresTickBeforeSwitch(int thrownTick, int switchTick, Iterable<Integer> changeTicks,
		java.util.function.IntPredicate hasFigures, int lookback)
	{
		if (switchTick == NEVER)
		{
			return NEVER;
		}
		int floor = switchTick - lookback;
		for (int t : changeTicks)
		{
			if (t < thrownTick)
			{
				floor = Math.max(floor, t);
			}
		}
		for (int t = switchTick - 1; t >= floor; t--)
		{
			if (hasFigures.test(t))
			{
				return t;
			}
		}
		return NEVER;
	}

	/**
	 * The tick whose per-tick records describe the loadout an attack was
	 * thrown with (T-065): the one before a switch since the throw, else {@code
	 * otherwise}, the tick each record was already read from.
	 */
	/**
	 * T-185: a special's weapon: the one in hand as its energy fell ({@code byDrop}, by the fall's tick), or, where none
	 * was kept, {@code otherwise} (the weapon held on its throw's tick, before a switch).
	 */
	static int specialWeapon(Map<Integer, Integer> byDrop, int dropTick, int otherwise)
	{
		final Integer atDrop = byDrop.get(dropTick);
		return atDrop != null && atDrop > 0 ? atDrop : otherwise;
	}

	static int heldTick(int switchTick, int otherwise)
	{
		return switchTick == NEVER ? otherwise : switchTick - 1;
	}

	// Notices the intended prayer going up part-way through a tick, so a prayer switched on and attacked with on the same
	// tick counts.
	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		handleItemContainerChanged(event);
	}

	private void handleItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() == InventoryID.WORN)
		{
			combatCalc.invalidateGear();
			if (gearChangeTicks.isEmpty() || gearChangeTicks.peekLast() != tick())
			{
				gearChangeTicks.addLast(tick());
				while (gearChangeTicks.size() > GEAR_CHANGES_KEPT)
				{
					gearChangeTicks.removeFirst();
				}
			}
		}
	}

	/**
	 * Mark of Darkness and Charge, from the game's own messages: no varbit carries
	 * either, and the ones named for them are buff bar display toggles. Their
	 * durations are only the fallback (T-026, see GearBonusCalc.onGameMessage).
	 */
	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		handleChatMessage(event);
	}

	// T-135: the last tick a thrall spawned, for the Mark of Darkness's fallback (GearBonusCalc.markFromCasts).
	private int lastThrallSpawnTick = NEVER;
	// T-258: the tick a thrall's attack was last expected on.
	private int thrallTick;

	/**
	 * T-258: expects one attack of the player's thrall, if one is going out now. His is out while the resurrection
	 * varbit is up (it carries no tier, HANDOFF.md), and a thrall attacks on a four-tick cycle, so at most one in four
	 * ticks. It goes out when a thrall's projectile sets off at the fight's target ({@code targetIndex}; whose thrall
	 * fired it nothing cheap says), or, called each tick with -1, by the clock where the thralls in view fire none
	 * (zombies). The tier is the highest in view; the roll is capped at what the target has left, as an attack's is.
	 */
	private void thrallAttack(int targetIndex)
	{
		if (!inFight() || client.getVarbitValue(VarbitID.ARCEUUS_RESURRECTION_ACTIVE) != 1)
		{
			return;
		}
		int max = 0;
		boolean fires = false;
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (npc != null)
			{
				max = Math.max(max, Thralls.maxHit(npc.getId()));
				fires |= Thralls.FIRE.contains(npc.getId());
			}
		}
		if (thrallGoesOut(tick() - thrallTick, targetIndex == current.getTargetIndex(), targetIndex < 0 && !fires))
		{
			thrallTick = tick();
			final int left = capLeft(current.getTargetIndex());
			current.thrallAttack(DamageMoments.capped(max, left < 0 ? max : left));
		}
	}

	/** T-258: whether to expect a thrall's attack now: its projectile at the target, or the clock for one that fires none. */
	static boolean thrallGoesOut(int ticksSinceLast, boolean projectileAtTarget, boolean clockOfAMeleeThrall)
	{
		return ticksSinceLast >= 4 && (projectileAtTarget || clockOfAMeleeThrall);
	}

	/** T-135: the Mark of Darkness from its cast, when no message said so (T-139: GearBonusCalc.markFromCasts). */
	private void inferMark(int tick, String castNote, int castMagic)
	{
		if (gearBonuses.markFromCasts(tick, castMagic, castNote, lastThrallSpawnTick == tick))
		{
			combatCalc.invalidateGear();
		}
	}

	private void handleChatMessage(ChatMessage event)
	{

		// T-135: the buffs' messages come as SPAM too, as RuneLite's Timers & Buffs takes them: the Mark of Darkness was
		// never seen at Yama (Eric's 14:02 log, [7572]), so its +50% and accuracy were missing.
		final boolean game = event.getType() == ChatMessageType.GAMEMESSAGE;
		if (!game && event.getType() != ChatMessageType.SPAM)
		{
			return;
		}
		final String message = Text.removeTags(event.getMessage());
		if (game)
		{
			noteBlowpipeCheck(message);
			recordKillMessage(message);
		}
		// T-211, T-215: in a fight with a boss whose states listen for one, a GAMEMESSAGE or SPAM with no sender; logged
		// only when it could tell of the boss's state, never one naming a player.
		if (current != null && targetNpc != null && (event.getName() == null || event.getName().isEmpty()))
		{
			damageModifiers.onGameMessage(targetNpc, message, event.getType().name());
		}
		if (gearBonuses.onGameMessage(message, tick()))
		{
			combatCalc.invalidateGear();
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		handleVarbitChanged(event);
	}

	private void handleVarbitChanged(VarbitChanged event)
	{
		// Watched here because the energy falling is what says a special went out, and the player's own specials are not
		// carried by the party message.
		drain.onEnergyChanged();
		// A varbit that restores a boss's stats (T-049: Sotetseg's maze).
		if (event.getVarbitId() >= 0)
		{
			drain.onVarbitChanged(event.getVarbitId(), event.getValue());
		}
		noteSpecialEnergy();
		// T-182: the ammo in Dizana's quiver, read again when its varps change rather than every tick.
		combatCalc.onVarpChanged(event.getVarpId());
		// The slayer task's count: the game's check on the slayer table (T-090).
		if (event.getVarpId() == VarPlayerID.SLAYER_COUNT)
		{
			combatCalc.onSlayerCountChanged(tick());
		}
	}

	@Subscribe
	public void onOverheadTextChanged(OverheadTextChanged event)
	{
		handleOverheadTextChanged(event);
	}

	private void handleOverheadTextChanged(OverheadTextChanged event)
	{
		// T-215: and handed to its states, in a fight or before one: the Hydra's roar as the vent sprays her ends her shield.
		if (event.getActor() instanceof NPC)
		{
			damageModifiers.onOverheadText((NPC) event.getActor(), event.getOverheadText());
		}
	}

	/**
	 * Marks the tick a special went out on, which is the tick the energy falls.
	 *
	 * <p>Tracked here rather than taken from {@link DefenceDrain}, which watches
	 * the same varp: that only arms for the handful of weapons whose special
	 * drains defence, and every special needs booking against its own expected
	 * damage rather than the ordinary attack's.
	 */
	/**
	 * Whether the special energy moving from {@code previous} to {@code energy} is a special going out: it fell. A first
	 * reading (previous below 0) can't say; a rise never is one. T-168: that includes the Purging staff's refund on a kill
	 * ("the special attack energy used is refunded", OSRS Wiki, Purging staff), which comes back as a rise and books
	 * nothing; the next special is a fall from the refunded energy. Eric's 8 Scatter ashes at Void Flares (2026-11-04
	 * 01:54 log) were each booked once, the pairs three ticks apart at [3063]/[3066] and [3137]/[3140] too.
	 */
	static boolean specialFired(int previous, int energy)
	{
		return previous >= 0 && energy < previous;
	}

	private void noteSpecialEnergy()
	{
		final int energy = client.getVarpValue(VarPlayerID.SA_ENERGY);
		final int previous = specEnergy;
		specEnergy = energy;
		// A first reading cannot be compared against anything, and energy that went up is regeneration rather than a special.
		if (specialFired(previous, energy))
		{
			final int specFiredTick = tick();
			// T-170: the Soulflame horn's Entice is no attack: it enchants up to three other players' next melee attack (25%
			// each, OSRS Wiki, Soulflame horn) and deals nothing. Its fall pairs with no attack, so the shot after the switch
			// back isn't booked as a special.
			final int heldBefore = weaponByTick.getOrDefault(specFiredTick - 1, -1);
			if (isEntice(combatCalc.equippedWeaponId(), heldBefore,
				SpecialAttack.forItem(combatCalc.equippedWeaponId()) != null))
			{
				return;
			}
			// T-145: the weapon in hand as the energy falls threw it, as DefenceDrain reads it.
			final SpecialAttack thrown = SpecialAttack.forItem(combatCalc.equippedWeaponId());
			if (thrown != null)
			{
				specThrowTick = specFiredTick;
				final Player me = client.getLocalPlayer();
				final Actor aimed = me == null ? null : me.getInteracting();
				/* T-305: the fight's target when the player is interacting with nothing as the energy falls. Without it a
				 * Soul Rend that missed then was never booked: 20 of the 38 misses in Eric's logs of 2026-12-16 to 12-23. */
				final NPC at = aimed instanceof NPC ? (NPC) aimed : targetNpc;
				specThrowNpcIndex = at == null ? -1 : at.getIndex();
				noteThrowKnown(specFiredTick, specThrowNpcIndex);
				if (thrown.missShowsNothing() && at != null)
				{
					pendingSpecial = new PendingSpecial(specFiredTick, at, thrown);
				}
			}
			unspentSpecDrops.addLast(specFiredTick);
			if (thrown != null)
			{
				specWeaponByDrop.put(specFiredTick, combatCalc.equippedWeaponId());
			}
			while (unspentSpecDrops.size() > SPEC_DROPS_KEPT)
			{
				specWeaponByDrop.remove(unspentSpecDrops.removeFirst());
			}
			recentSpecDrops.addLast(specFiredTick);
			while (recentSpecDrops.size() > SPEC_DROPS_KEPT)
			{
				recentSpecDrops.removeFirst();
			}
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		handleGameTick();
	}

	private void handleGameTick()
	{
		// T-164: where the player stands, for a hold a loading screen or a death leaves on the next.
		instancedLastTick = client.isInInstancedRegion();
		if (!dartLoaded)
		{
			dartLoaded = true;
			loadRememberedDart();
		}
		// T-177: last tick's bar fall as the target left view, now its attack is booked.
		settleFallAsItLeft();
		// Before anything asks for the target's stats: the bar decides which version of a boss this is, and what it has left
		// moves Vardorvis's defence.
		readHealthBar();
		// T-154: and its overhead bar, where a splat of mine landed this tick, now that the tick's splats are all counted.
		readOverheadBarIfDue();
		// T-161: what the target has regained, and whether its overhead bar shows more left than the count.
		regenerateTarget();
		// T-177: a core hit passed on to a Warden that the client never showed on the core.
		settleUnseenCoreHit(false);
		// The target seen dead by the tick's end, for a blow landing next tick (T-115).
		noteDead(targetNpc, tick());
		combatCalc.onSlayerTick(tick());
		// First: the tick's experience has all arrived by now, and none of the splats it pays for can have.
		trackXp();
		// T-145: a Soul Rend thrown last tick that has paid no experience by now splashed.
		bookSplashedSpecial(tick());
		// The specials due this tick land their drains before anything works out an expectation (T-049).
		drain.onGameTick();
		// Damage-modifier windows that ran out (T-057), and the target's hitpoints for a state that opens on them (T-152).
		damageModifiers.onGameTick(targetNpc);
		RaidScaling.setTombsRaidLevel(gearBonuses.tombsRaidLevel());
		// A buff whose fade message never came is let go once its duration is well past (T-026).
		if (gearBonuses.tickBuffs(tick()))
		{
			combatCalc.invalidateGear();
		}
		trackRaid(System.currentTimeMillis());
		noteEngaged();
		startFightOnTarget();
		// After any fight this tick opened, before anything is judged against the target: what it wears now.
		if (inFight())
		{
			targetIds.record(tick(), current.getTargetIndex(), targetLiveId);
			// T-258: a thrall that fires nothing (a zombie) is expected to attack by the clock.
			thrallAttack(-1);
		}
		// Both before the attack is booked. The expected figures must describe the loadout that threw it, and the cast
		// verdict must be on screen the moment the miss is known - safe ahead of the booking because a cast is never judged
		// on its own tick.
		resolveCasts(System.currentTimeMillis());
		refreshExpected();
		trackAttackCooldown();

		// For ranged attacks where the player is right next to the target, the hitsplat can arrive on the exact same tick the
		// projectile sets off. If it did, the hitsplat's resolvePendingSample call fired empty because trackAttackCooldown
		// hadn't created the sample yet. Resolving again here catches that sample.
		for (Map.Entry<Integer, Integer> entry : lastHitsplatTick.entrySet())
		{
			if (entry.getValue() == tick())
			{
				resolvePendingSample(entry.getKey());
			}
		}
		// The tick's splats against the max each attack was expected to have (T-056). After the last place that scores an
		// attack (T-135): settled earlier in the tick, a shot booked from its drop (UNSEEN SHOT) and resolved just above met
		// a tick already cleared of its splats, so none of Eric's 33 casts over their max at Yama was flagged.
		maxHits.endTick(tick());

		final Player me = client.getLocalPlayer();
		if (me != null && me.getLocalLocation() != null)
		{
			recentTiles.put(tick(), me.getLocalLocation());
			if (tick() % 5 == 0)
			{
				recentTiles.keySet().removeIf(t -> tick() - t > RECENT_TILES);
			}
		}

		// Drop projectiles that have landed so the set doesn't retain them.
		countedProjectiles.values().removeIf(seen -> tick() - seen > PROJECTILE_KEY_TICKS);
		// Bursts are over long before this; the entries are dropped so the two collections cannot grow with every NPC ever
		// hit.
		lastHitsplatTick.values().removeIf(seen -> tick() - seen > PROJECTILE_KEY_TICKS);
		burstLanded.retainAll(lastHitsplatTick.keySet());
		burstBooked.retainAll(lastHitsplatTick.keySet());
		bursts.keySet().retainAll(lastHitsplatTick.keySet());

		if (inFight())
		{
			if (current.getAttempts() == 0)
			{
				// Opened by targeting and not yet fought. The idle timeout cannot judge it - that would expire while the player is
				// still walking into range - so it ends when they look away, and not the instant it blinks, because the interaction
				// lapses between a cast and its projectile.
				notTargetingTicks = isTargeting(current.getTargetIndex())
					? 0 : notTargetingTicks + 1;
				if (notTargetingTicks > LOOK_AWAY_TICKS)
				{
					// Looking at another of the room's targets is the player moving on within the room (T-021).
					final Player self = client.getLocalPlayer();
					final boolean sameRoom = self != null && self.getInteracting() instanceof NPC
						&& switchesWithinRoom(current, ((NPC) self.getInteracting()).getId());
					finalizeFight(false, System.currentTimeMillis(), "looked away before attacking",
						keepsCountsOnLookAway(sameRoom, currentEncounter != null && !currentEncounter.isEnded()
							&& currentEncounter.getFights().contains(current), current.getGroupName() != null));
				}
			}
			else
			{
				final long idle = System.currentTimeMillis() - current.getLastActivityMillis();
				// Still aimed at it is still fighting it. The timeout is for a fight walked away from, and it was ending
				// safespotted ones too: no damage passes either way while the target is out of reach, so the clock ran out
				// while the player stood there doing exactly what the fight asks of them, and every tick after that went
				// uncounted.
				if (idle > FIGHT_TIMEOUT_TICKS * 600L && !isTargeting(current.getTargetIndex()))
				{
					// T-164: a boss left hurt is paused from its last activity, held for the return, rather than ended; one held
					// already as gone from the player's view (a burrow) becomes a pause too. A pause already held stays.
					if (away != null && away.playerLeft && away.resumableAfterLeaving())
					{
						// Held: its own timeout decides.
					}
					else if (canHold() && (away == null || away.resumableAfterLeaving()))
					{
						final int lastTick = tick() - (int) (idle / 600L);
						if (away == null)
						{
							away = new BossAway(heldId(), current.getTargetIndex(), current.getTargetName(), client.getWorld(),
								lastTick, current.getLastActivityMillis(), true, lastBossAnim, BossAway.Cause.IDLE, false);
							// Standing idle beside it: the instance, if any, is still there (instanced stays false).
						}
						else
						{
							away = away.pausedFrom(lastTick, current.getLastActivityMillis(), BossAway.Cause.IDLE);
						}
					}
					else
					{
						finalizeFight(false, current.getLastActivityMillis(),
							"idle " + (idle / 600L) + " ticks with no damage either way");
					}
				}
			}
		}

		// T-132: the fight was fought in a RuneLite party (the side panel's "party" label), kept with the kill.
		if (inFight() && partyService != null && partyService.isInParty())
		{
			current.markInParty();
			// T-209: who of the party is at it, every 5 ticks (with the party update), never a tick.
			if (tick() % PartyShare.INTERVAL_TICKS == 0)
			{
				scanPartyInFight();
			}
		}

		// After the tick's bookings, before the panel reads the board (T-124).
		shareWithParty();

		// Last, after the tick's bookings (T-033): the side panel builds its snapshot here, only while it's open.
		if (panel != null)
		{
			panel.onTick();
		}
	}

	/** Whether the player is still interacting with this NPC. */
	private boolean isTargeting(int npcIndex)
	{
		final Player me = client.getLocalPlayer();
		final Actor target = me == null ? null : me.getInteracting();
		return target instanceof NPC && ((NPC) target).getIndex() == npcIndex;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		handleGameStateChanged(event);
	}

	private void handleGameStateChanged(GameStateChanged event)
	{
		final GameState state = event.getGameState();
		// T-171: in a fight or a raid, every change of the game's state, so a disconnect (CONNECTION_LOST), a relog or a hop
		// shows in the log: Eric's at [74540]-[74804] of his duo Tombs left no line.
		if (state == GameState.LOADING)
		{
			// A teleport loads the new area: what tells a trip away from a boss leaving view (T-088).
			lastLoadingTick = tick();
		}
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			// Possibly another account next, with its own blowpipe.
			dartLoaded = false;
			// T-164: a logout from a boss left alive and hurt, outside a raid, holds its fight for the login: its count parked,
			// as every count is cleared below, and its room left open. A hop is another world, so another boss.
			final boolean keepHold = state == GameState.LOGIN_SCREEN && canHold() && !instancedLastTick
				&& (away == null || away.resumableAfterLeaving());
			if (keepHold)
			{
				final long last = current.getLastActivityMillis();
				final int lastTick = tick() - (int) Math.max(0, (System.currentTimeMillis() - last) / 600L);
				away = away != null ? away.pausedFrom(lastTick, last, BossAway.Cause.LOGGED_OUT)
					: new BossAway(heldId(), current.getTargetIndex(), current.getTargetName(), client.getWorld(), lastTick, last,
						true, lastBossAnim, BossAway.Cause.LOGGED_OUT, false);
				health.park(current.getTargetIndex(), client.getWorld(), HELD_OUTSIDE_RAID,
					damageByIndex.getOrDefault(current.getTargetIndex(), 0));
				heldCountParked = true;
			}
			else if (inFight())
			{
				// A held fight ends as left, at the tick its target was last seen (T-088): a hop is a different boss.
				finalizeFight(false, away != null ? away.millis : current.getLastActivityMillis(), away != null
					? "logged out or hopped while its target was out of view since tick " + away.tick : "logged out or hopped");
			}
			if (!keepHold)
			{
				away = null;
			}
			barCheckOnReturn = false;
			playerDeath.clear();
			deadInRaid = false;
			// And the ROOM with it. Left open, it waits for a kill that may be a night away and counts the whole gap as
			// room time: one Hueycoatl room in a real export ran 33,541 seconds across a night's sleep and swallowed two
			// kills, because a room only ends at its loot drop and nothing else was closing it.
			// A boss's room left without its kill carries a boundary, so History keeps it apart from the next attempt (T-100).
			if (!keepHold)
			{
				endRoomLeft(currentEncounter, System.currentTimeMillis());
			}
			countedProjectiles.clear();
			capBeforeLanding.clear();
			deadSince.clear();
			elementalKills.clear();
			elementalsDown.clear();
			recentTiles.clear();
			lastHitsplatTick.clear();
			burstLanded.clear();
			bursts.clear();
		gearChangeTicks.clear();
		modifiersByTick.clear();
		splatMaxByTick.clear();
			pendingMineHits.clear();
			damageByIndex.clear();
			health.clear();
			lastHealthBarReading = Long.MIN_VALUE;
			drain.clear();
		damageModifiers.clear();
			xpLedger.clear();
			targetIds.clear();
			// Whether Mark of Darkness or Charge outlasts a logout or a hop is not known here, so both read down until a
			// message says otherwise (T-026).
			gearBonuses.resetBuffs();
			if (state == GameState.LOGIN_SCREEN)
			{
				// Possibly another account next: its experience is not a gain on this one's.
				Arrays.fill(lastSkillXp, 0);
			}
			nightmareBoss = null;
			targetNpc = null;
		}
	}

	private void startFight(NPC npc, long now)
	{
		// A held fight (T-088): its target back, after a trip, under a new index, or another target, and it ends as left
		// at the tick it was last seen.
		if (away != null && inFight())
		{
			if (away.isBack(npc.getId(), npc.getIndex(), client.getWorld(), onePerWorld(npc.getId())))
			{
				resumeFight(npc);
				return;
			}
		}
		if (inFight())
		{
			final boolean sameRoom = switchesWithinRoom(current, npc.getId());
			// A held fight ends at the tick its target was last seen (T-088), as left.
			final String held = away == null ? "" : String.format(", its target out of view since tick %d (%s)", away.tick,
				npc.getId() == away.npcId ? "another of it, on world " + client.getWorld() : "never came back");
			finalizeFight(false, away == null ? now : away.millis, (sameRoom ? "a different target in the room was attacked"
				: "a different target was attacked") + held, keepsCountsOnSwitch(currentEncounter, current, npc.getId()));
			away = null;
		}
		// Full hitpoints from the version of the monster data in use, which knows the Chambers and Vardorvis where
		// RuneLite's table does not; RuneLite's (nullable) as the fallback. The boss health bar, once read, beats both.
		// T-155: the same npc as a fight in this raid left alive, through the player's death or a turn to another target:
		// what was counted on it carries on.
		final TargetHealth.Parked kept = raidType == null ? null
			: health.unpark(npc.getIndex(), npc.getId(), client.getWorld(), raidCounter);
		if (kept != null)
		{
			damageByIndex.put(npc.getIndex(), kept.extra);
		}
		final MonsterStatsProvider.MonsterStats stats = monsterStats.get(npc.getId());
		final Integer known = npcManager.getHealth(npc.getId());
		final int tableHp = stats != null && stats.getHitpoints() > 0 ? stats.getHitpoints() : known == null ? -1 : known;
		// T-146: as the raid it stands in scales it, where the boss bar isn't read (Tekton's table 300 against a bar of 590).
		final int raidHp = RaidScaling.hitpoints(client, tableHp, npc.getId(), stats == null ? null : stats.getVersion());
		// T-135: one that spawns damaged while the boss it serves is low (Yama's phase 3 flares at 71 of 140).
		final int maxHp = spawnHp(npc, raidHp);
		health.setTableMaxHp(npc.getIndex(), npc.getId(), maxHp, tick(), raidHp != tableHp,
			RaidScaling.fullMayBeShort(client, npc.getId()));
		// T-146: its overhead bar, where the game shows one: damage from before the fight opened. T-154: opened by a splat of
		// the player's, at the tick's end, once it is counted: the bar shows it already, the count doesn't yet.
		if (openedBySplat(openingSplatIndex, lastMineHitsplatTick, npc.getIndex(), tick()))
		{
			overheadBarDue(npc);
		}
		else
		{
			seeOverheadBar(npc, 0);
		}
		// Tags stripped: some names carry colour markup and it was reaching the CSV verbatim, "<col=00ffff>Rubble</col>" and
		// all.
		punishAnimTicks.clear();
		lastBossAnim = NEVER;
		current = new Fight(Text.removeTags(npc.getName()), npc.getId(), npc.getIndex(),
			maxHp, now,
			raidType, raidCounter);
		current.noteStartTick(tick());
		killMessageTick = NEVER;
		killMessageIndex = -1;
		unlistedAdds.reset(tick());
		hpAboveCountGap = 0;
		timelines.attach(current);
		// A boss the monster data cannot describe says so from the first tick, not only once the fight's numbers show it.
		if (stats != null)
		{
			current.addStatsWarning(stats.getWarning());
		}
		targetLiveId = npc.getId();
		targetNpc = npc;
		combatCalc.setTarget(npc);
		// A new fight: the slayer read starts again.
		combatCalc.startFight();
		labelOlmPhase(current);
		labelNightmareTotem(current, npc.getId());
		openEncounterFor(current, now);
		debug.log("fight START %s (npc %d, index %d, maxHp %d) group=%s room=%s raid=%s world=%d",
			current.getTargetName(), npc.getId(), npc.getIndex(), maxHp,
			current.getGroupName(), current.encounterName(), raidType, client.getWorld());
		// T-213: opened on a throw this tick's experience or energy already showed (a respawned boss, Eric's Hydra log of
		// 2026-11-11): under way at once, not shown as "no attacks yet" while the throw flies.
		if (xpThrowTick == tick() && xpThrowNpcIndex == npc.getIndex())
		{
			noteThrowKnown(xpThrowTick, npc.getIndex());
		}
		else if (specThrowTick == tick() && specThrowNpcIndex == npc.getIndex())
		{
			noteThrowKnown(specThrowTick, npc.getIndex());
		}
	}

	// Opens a fight as soon as the player targets something attackable, so the overlay is up while the first attack is
	// still in the air.
	private void startFightOnTarget()
	{
		if (inFight())
		{
			return;
		}
		final Player me = client.getLocalPlayer();
		final Actor target = me == null ? null : me.getInteracting();
		if (!(target instanceof NPC))
		{
			return;
		}
		final NPC npc = (NPC) target;
		// T-180: a weak add opens no fight by being targeted either.
		if (!isFightable(npc) || swatOf(npc) == Swat.NO_FIGHT)
		{
			return;
		}
		startFight(npc, System.currentTimeMillis());
	}

	/**
	 * The id this fight's target wore on a tick: the phase an attack thrown then
	 * was rolled against. A fight keeps the id it opened on, which for a boss that
	 * changes id with its phases is the wrong set of stats for the rest of it - every
	 * attack on the Abyssal Sire was judged as its first phase, and its last stage
	 * has half the defences (T-020).
	 */
	private int targetIdOn(Fight fight, int tick)
	{
		final int fallback = fight == current && !fight.isEnded() && targetLiveId >= 0 ? targetLiveId
			: fight.getTargetId();
		return targetIds.idOn(tick, fight.getTargetIndex(), fallback);
	}

	/**
	 * Whether ending this fight for one on {@code npcId} is the player moving
	 * between targets of one room (T-021): the same group, its room open.
	 */
	private boolean switchesWithinRoom(Fight fight, int npcId)
	{
		return switchesWithinRoom(currentEncounter, fight, npcId);
	}

	static boolean switchesWithinRoom(Encounter room, Fight fight, int npcId)
	{
		return room != null && !room.isEnded() && fight.getGroupName() != null
			&& EncounterGroup.sameGroup(npcId, fight.getTargetId());
	}

	/**
	 * Whether ending {@code fight} for one on this NPC keeps what every target
	 * has left (finalizeFight's keepCounts): a switch between targets of one
	 * room (T-021).
	 */
	static boolean keepsCountsOnSwitch(Encounter room, Fight fight, int npcId)
	{
		return switchesWithinRoom(room, fight, npcId)
			// T-183: Olm's head and claws, one boss for counting: a turn from the head to a claw dropped the claw's 598 at
			// [161973] of Eric's log of 2026-11-06 11:38, and its kill reconciled 4 against 600.
			|| EncounterGroup.isOlmPart(fight.getTargetId()) && EncounterGroup.isOlmPart(npcId);
	}

	/**
	 * Whether the room goes on past the death of {@code fight}'s target, keeping
	 * what the others have left: an add of an open room, unscored (T-021) or
	 * scored (T-091).
	 */
	static boolean roomGoesOnAtDeath(Encounter room, Fight fight, int npcId)
	{
		// Any add, scored or not (T-091): an araxyte dying left Araxxor's counts cleared, so his last fight's RECONCILE held
		// only its own segment, 254 of his 1,020.
		return (EncounterGroup.isUnscored(npcId) || !EncounterGroup.lootIsTheKill(npcId))
			&& switchesWithinRoom(room, fight, npcId);
	}

	/**
	 * Whether the room goes on past one of its separate parts going down (T-121),
	 * keeping what the others have left: a part of a SEPARATE group (T-064: the
	 * Royal Titans, the Grotesque Guardians, the Chambers' vanguards, guardians,
	 * shamans, mystics and Olm's hands, the muttadiles, the baboons, the nylocas)
	 * dying or falling while its room is open and isn't closed by it. Eric's
	 * 10:30 log: Eldric's fall at [7428] cleared every count, so Branda's kill at
	 * [7437] reconciled 57 of her 600.
	 */
	static boolean separatePartGoesOn(Encounter room, Fight fight, int npcId, int npcIndex, boolean fell)
	{
		final EncounterGroup.Falls rule = EncounterGroup.falls(npcId);
		return rule != null && rule.kind == EncounterGroup.FallKind.SEPARATE && switchesWithinRoom(room, fight, npcId)
			&& !room.wouldCloseOnDeathOf(npcId, npcIndex, fell);
	}

	/**
	 * Whether this NPC is a monster rather than a boss (T-089), which opens no fight (T-239): see
	 * {@link #isMonster(String, int, boolean, BossRules)}.
	 */
	private boolean isMonster(NPC npc)
	{
		return isMonster(Text.removeTags(npc.getName()), npc.getId(), raidType != null,
			monsterStats == null ? null : monsterStats.rules());
	}

	/**
	 * Whether this is a monster rather than a boss (T-089): outside a raid, and none of the boss list, a group or the
	 * boss rules knows it. A raid's monsters are its rooms'.
	 */
	static boolean isMonster(String name, int npcId, boolean inRaid, BossRules rules)
	{
		return !inRaid && EncounterGroup.of(npcId) == null && (rules == null || rules.forNpc(npcId) == null)
			&& !isBossName(name) && !EncounterGroup.isBossByName(name);
	}

	/** Ends the room open now. */
	/**
	 * Ends a room, and keeps it as the last one finished when something was thrown in it. T-301: kept here for every
	 * caller. It was kept only where the next room opens, so a raid's last room, ended by {@link #trackRaid} on the way
	 * out, was never kept and the panel fell back to the room before it (the Wardens' phase 2 after phase 3).
	 */
	private void endRoom(Encounter room, long now)
	{
		if (room != null)
		{
			if (!room.isEnded())
			{
				room.end(now);
			}
			if (room.hasAttempts())
			{
				lastFinishedEncounter = room;
			}
		}
	}


	/**
	 * The fight an attack is booked into (T-021): the one on the npc it was aimed
	 * at, whatever was open when it was thrown. The booking trails the attack by a
	 * tick or two, and the fight that was open then is not always the attack's: on
	 * the Abyssal Sire a shot thrown at a respiratory system on 68 was booked to the
	 * Sire fight that the shot itself ended on 70, and the respiratory system's 40
	 * on 72 landed against no attack and no expectation. The fight on that npc is
	 * the current one when the attack opened it or found it open, else the one just
	 * finished on it (its last swing, booked after the next fight opened); failing
	 * both, the fight open on the attack's tick, as before.
	 */
	/**
	 * Whether a shot chosen to be booked into {@code chosen} belongs to the npc
	 * its projectile was aimed at instead (T-101): proved by a projectile, aimed
	 * at another npc than the chosen fight's, and thrown with something that hits
	 * one target. A splat on another npc is never its landing.
	 */
	static boolean belongsToAimedNpc(boolean fromProjectile, boolean splashes, int aimedIndex, Fight chosen)
	{
		return fromProjectile && !splashes && aimedIndex >= 0 && chosen != null && chosen.getTargetIndex() != aimedIndex;
	}

	static Fight attackerFor(int npcIndex, int attackTick, Fight current, Fight lastFinished)
	{
		if (npcIndex >= 0)
		{
			if (current != null && !current.isEnded() && current.getTargetIndex() == npcIndex)
			{
				return current;
			}
			if (lastFinished != null && lastFinished.getTargetIndex() == npcIndex
				&& attackTick >= lastFinished.getStartTick())
			{
				return lastFinished;
			}
		}
		return fightAsOf(attackTick, current, lastFinished);
	}

	/**
	 * The tick a shot landing now with no projectile of mine due was thrown on, or
	 * {@code Integer.MIN_VALUE} when it should not be booked (T-021). Only with the
	 * experience's word for it: the attack this splat finishes was paid for on that
	 * tick. A miss pays nothing, so an unseen shot's 0 stays unbooked. Not while a
	 * projectile of mine is still due on this npc (it may be that one, landing off
	 * its estimate), and not when the weapon was still busy with the attack booked
	 * last.
	 * <p>
	 * T-285: after an attack booked from its projectile the weapon's cooldown stands, and T-137's rule (a drop after the
	 * last booked throw is a new attack, even ahead of the due tick) is for an attack booked without one, as the Purging
	 * staff's casts are. With a party member on the player's tile it booked attacks that were never thrown: the partner's
	 * projectile is taken for his (on {@code master} too), his own next one is refused as too soon, and his own splat
	 * lands on the partner's flight, one attack for one. When that flight was gone (since T-255 a thrall's splat takes one
	 * as his own would, or it landed off the estimate), his own splat was booked again by its experience, a tick after
	 * the throw already booked. Eric's duo Wardens of 2026-12-19, phase 3: {@code slim} booked 105 attacks where
	 * {@code master} booked 98; replayed from {@code master}'s log, the extra ones are these, at [71420] to [71452].
	 */
	private int unseenShotThrown(int npcIndex, int tick, int paidOnTick)
	{
		final List<PendingHit> due = pendingMineHits.get(npcIndex);
		if (due != null && !due.isEmpty())
		{
			return NEVER;
		}
		return shotThrownOn(tick, paidOnTick, attackDueTick, lastAttackFromProjectile ? NEVER : lastBookedThrowTick);
	}

	static int shotThrownOn(int tick, int paidOnTick, int attackDueTick)
	{
		return shotThrownOn(tick, paidOnTick, attackDueTick, NEVER);
	}

	/**
	 * As above, and a drop on a tick after the last booked attack's throw is a new attack, even ahead of the due tick
	 * (T-137): the weapon came round sooner than its speed said. At Yama a cast that killed a Void Flare was followed by
	 * the next cast three ticks later, not five (Scatter ashes, OSRS Wiki: Purging staff); its splat on the next flare
	 * went unbooked, and the flare's fight read no attack ([1392] and [1462] of Eric's 18:00 log).
	 */
	static int shotThrownOn(int tick, int paidOnTick, int attackDueTick, int lastBookedThrowTick)
	{
		if (paidOnTick == NEVER || paidOnTick >= tick)
		{
			return NEVER;
		}
		if (lastBookedThrowTick != NEVER && paidOnTick > lastBookedThrowTick)
		{
			return paidOnTick;
		}
		// A tick of slack: the due tick is the weapon's, and the drop can read a tick early against it.
		if (attackDueTick != NEVER && paidOnTick < attackDueTick - 1)
		{
			return NEVER;
		}
		return paidOnTick;
	}

	/**
	 * The fight that was open on a given tick: the current one if it had started
	 * by then, otherwise the one before it, and null if neither covers it.
	 *
	 * <p>Only two are ever candidates. A booking trails its attack by a tick or
	 * two, and nothing can close and open more than one fight in that gap.
	 */
	static Fight fightAsOf(int tick, Fight current, Fight lastFinished)
	{
		if (current != null && !current.isEnded() && tick >= current.getStartTick())
		{
			return current;
		}
		if (lastFinished != null && tick >= lastFinished.getStartTick())
		{
			return lastFinished;
		}
		return current != null && !current.isEnded() ? current : null;
	}

	/**
	 * Whether this is something the player can fight at all. Asked by every path
	 * that can open a fight, not just by the one that watches what is targeted.
	 *
	 * <p>The Hueycoatl's seer is why. It is scenery with a name - no hitpoints in
	 * RuneLite's table, no entry in the monster data, no attack option - and
	 * something in that fight puts a single point of damage on it that
	 * {@code Hitsplat.isMine()} reports as the player's. That opened a fight,
	 * booked an attack against it, and counted a kill when it vanished: nine
	 * fights and nine kills in one trip against an NPC nobody had touched.
	 * {@code isMine()} is not evidence on its own that a hitsplat was ours.
	 *
	 * <p>And a boss (T-239): a monster that isn't one opens no fight. Still
	 * {@link #isAttackable} for the DPS box and for a boss's unlisted adds.
	 */
	private boolean isFightable(NPC npc)
	{
		return isAttackable(npc) && !isMonster(npc);
	}

	/** Whether the player can attack this npc at all: see {@link #isFightable}. */
	private boolean isAttackable(NPC npc)
	{
		if (npc == null || EncounterGroup.isIgnored(npc.getId()))
		{
			return false;
		}
		// Nothing opens while the player is dead (T-127): every way a fight opens asks here.
		if (!playerDeath.opensFights(tick()))
		{
			return false;
		}
		if (npc.getCombatLevel() > 0 || npcManager.getHealth(npc.getId()) != null)
		{
			return true;
		}
		// Last resort for a boss part the other two cannot answer for: something the game offers to attack is fightable
		// whatever the tables know about it.
		final NPCComposition composition = npc.getTransformedComposition();
		if (composition == null)
		{
			return false;
		}
		for (String action : composition.getActions())
		{
			if ("Attack".equals(action))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether this hitsplat is the attack we already booked catching another
	 * npc, rather than a new fight starting.
	 *
	 * <p>Without this, one throw of chinchompas into a pile of adds opened a
	 * fight per npc, each finalising the last: a real tightrope room came out as
	 * 300 fights holding one attack apiece, with the damage split across them
	 * and the ticks between them counted nowhere.
	 */
	private boolean isAoeCollateral(NPC npc, int previousMineHitsplatTick)
	{
		if (!inFight() || current.getTargetIndex() == npc.getIndex())
		{
			return false;
		}
		// Landing in the same tick as another of my hitsplats, which does not need an attack to have been booked at all.
		// Nobody throws two attacks in one tick, so two of my hitsplats on two npcs in one tick are one attack whatever the
		// plugin did or did not see going out. A barrage cast while being hit plays the BLOCK animation instead of the cast
		// one - the log named it, 403, and the animation route is right to refuse it - so the cast is invisible and five
		// hitsplats arrived on one tick as five fights of no attacks each, all discarded. Whatever the weapon (T-092): one
		// attack's damage shared on its tick is one attack. Araxxor's Mirrorbacks "redirect 20% of the damage dealt to
		// Araxxor towards themselves" (wiki, Mirrorback araxyte): Eric's axe dealt 41 to Araxxor and 10 to a Mirrorback on one
		// tick ([7550] of his 17:11 log, 51 paid), and 44 and 10, 26 and 6, 5 and 1.
		if (previousMineHitsplatTick == tick())
		{
			return true;
		}
		// Or close behind an attack we booked - if what threw it hits several targets (T-092). With any other weapon a splat
		// on another npc later on is an attack on it: Eric's axe on Araxxor between crossbow shots at an araxyte was read as
		// the shot's splash, twice ([7530], [7538] of his 17:11 log).
		return withinTicks(tick(), lastAttackSeenTick, AOE_WINDOW_TICKS) && lastAttackSplashes;
	}

	/**
	 * Whether an attack with this weapon, or this spell, hits more than one
	 * target (T-092), so a splat of the player's on another npc beside it is its
	 * splash rather than an attack of its own. From the wiki:
	 * <ul>
	 * <li>burst and barrage spells: "up to nine targets in a 3x3 square area";</li>
	 * <li>chinchompas: "hitting any targets in a 3x3 area";</li>
	 * <li>the venator bow: the arrow "bouncing up to two other nearby monsters", in multicombat;</li>
	 * <li>the Hallowfell: "up to two additional unique enemies";</li>
	 * <li>the scythe of vitur: it "can also hit additional 1x1 targets in front of the wielder in a 1x3 arc"
	 * (Multi-hit weapons). Its several splats on one big target are one attack either way.</li>
	 * </ul>
	 * The other multi-hit weapons (the dual macuahuitl, the twinflame staff's second cast, a dark bow) hit their one
	 * target several times and are not here.
	 */
	static boolean hitsSeveralTargets(int weaponId, String spellName)
	{
		if (spellName != null)
		{
			final String spell = spellName.toLowerCase();
			if (spell.contains("burst") || spell.contains("barrage"))
			{
				return true;
			}
		}
		return weaponId == ItemID.CHINCHOMPA_CAPTURED || weaponId == ItemID.CHINCHOMPA_BIG_CAPTURED
			|| weaponId == ItemID.CHINCHOMPA_BLACK || weaponId == ItemID.VENATOR_BOW || weaponId == HALLOWFELL
			|| AttackSplats.isScythe(weaponId);
	}

	/**
	 * Another npc caught by the throw already booked. Its damage joins the
	 * attack that dealt it. With a weapon that hits several targets it brings
	 * its OWN expectation - rolled against its own defence, since the adds
	 * beside a target are rarely the same monster - so what one throw is
	 * expected to deal is the sum over everything it reached. With any other
	 * weapon it is a share of the one roll (T-101: a Mirrorback araxyte takes 20%
	 * of the damage dealt to Araxxor): its damage joins, with no expectation,
	 * target or hit of its own.
	 */
	private void recordExtraTarget(NPC npc, int damage, long now)
	{
		final int tick = tick();
		final boolean ownRoll = shareHasOwnRoll(withinTicks(tick, lastAttackSeenTick, AOE_WINDOW_TICKS) && lastAttackSplashes,
			combatCalc.equippedWeaponId(), combatCalc.isMeleeEquipped() ? null : combatCalc.activeSpellName());
		// A burst on one npc is one target, for the same reason it is one landed attack: a scythe lands three splats on the
		// same enemy and they are one blow.
		final Integer seen = lastHitsplatTick.put(npc.getIndex(), tick);
		final boolean newTarget = ownRoll && (seen == null || tick - seen > 1);
		if (newTarget)
		{
			burstLanded.remove(npc.getIndex());
			burstBooked.remove(npc.getIndex());
		}
		final boolean landed = ownRoll && damage > 0 && burstLanded.add(npc.getIndex());
		damageByIndex.merge(npc.getIndex(), damage, Integer::sum);
		health.damage(npc.getIndex(), npc.getId(), damage, tick);
		noteElementalKill(npc, tick);
		current.recordExtraTarget(damage, now, newTarget, landed);
		if (WardensPhase2.isCore(npc.getId()))
		{
			coreSplatTick = tick;
		}
		// The attack whose splat on the fight's target it lands beside (T-059): a chinchompa's collateral otherwise waited for
		// the next damage and went to whatever attack was latest by then. With no splat on the target this tick, the latest.
		final FightTimeline line = timelines.of(current);
		if (line != null)
		{
			final AttackSplats.Burst beside = bursts.get(current.getTargetIndex());
			line.attributeSplat(beside != null && beside.belongsOn(tick) ? beside.bookedTick() : NEVER);
		}
		if (newTarget)
		{
			// Its own figures, not the primary target's. A negative accuracy means this npc has no stats, and then it lends
			// its damage without lending an expectation - the same rule the primary target follows.
			final double accuracy = combatCalc.hitChance(npc.getId());
			final DamageMoments moments = combatCalc.averageHitMoments(npc.getId());
			final double average = meanOf(moments);
			if (accuracy >= 0 && average >= 0 && current.isScored())
			{
				final double chances = combatCalc.attackLandChance(accuracy, npc.getId());
				final double variance = varianceOf(moments);
				current.recordExpected(combatCalc.maxHit(npc.getId()), chances, average, variance,
					combatCalc.shownLandChance(accuracy, npc.getId()));
			}
		}
	}

	/**
	 * Whether another npc's splat beside the attack brings a roll of its own
	 * (T-101): only when what dealt it hits several targets (T-092's
	 * {@link #hitsSeveralTargets}). Asked of the attack booked in the window
	 * ({@code bookedSplashes}) and of the weapon and spell held now, for an attack
	 * not seen going out: a barrage cast while being hit plays the BLOCK
	 * animation and is booked by nothing, and its splats on the others still
	 * bring their own. Otherwise it is a share of the one roll: Araxxor's
	 * Mirrorbacks "redirect 20% of the damage dealt to Araxxor towards
	 * themselves" (wiki), and each share booked a whole expected hit, about 30
	 * for about 5, in Eric's 21:40 log.
	 */
	static boolean shareHasOwnRoll(boolean bookedSplashes, int weaponNow, String spellNow)
	{
		return bookedSplashes || hitsSeveralTargets(weaponNow, spellNow);
	}

	// Files a fight under the room it belongs to, continuing the room already open when it is the same one.
	private void openEncounterFor(Fight fight, long now)
	{
		// Only a grouped NPC continues a room. Without that a second Vorkath would join the first - same name, same room -
		// and the overlay would quietly become a running total of the trip.
		final String name = fight.encounterName();
		// A fresh boss after a trip is a new attempt (T-100): the part that left alive never came back, and another of it is
		// fought now. The old room ends without its kill, so this one opens its own.
		if (currentEncounter != null && currentEncounter.freshPartAfterLeaving(fight))
		{
			currentEncounter.closeWithoutKill(now, "left");
		}
		// An ended room takes nothing more. It is left on show so the kill can be read, and this is what stops the fight
		// after it being added to it. Nor does one nothing was thrown in: a fight opens on merely looking at an npc, and a
		// grouped room opened by a look carried on into the next kill with the gap counted as its time - one Abyssal Sire
		// room would have run from a glance at 4191 to a kill at 4896, twice the 351 ticks of the kill (T-020).
		if (opensRoom(currentEncounter, fight))
		{
			endRoom(currentEncounter, now);
			currentEncounter = new Encounter(name, raidType, now);
			if (currentRaid != null)
			{
				currentRaid.add(currentEncounter);
			}
		}
		currentEncounter.add(fight);
	}

	/**
	 * Whether this fight starts a room of its own rather than joining the one open:
	 * it does unless that room is open, has had something thrown in it, and is the
	 * same grouped encounter. See {@link #openEncounterFor}.
	 */
	static boolean opensRoom(Encounter room, Fight fight)
	{
		return room == null || room.isEnded() || !room.hasAttempts() || fight.getGroupName() == null
			|| !room.accepts(fight.encounterName());
	}

	/**
	 * Opens and closes raids from the game's own varbits, so a run is bounded by
	 * entering and leaving rather than by what happens to be fought.
	 */
	private void trackRaid(long now)
	{
		final RaidType now_ = RaidType.current(client);
		if (now_ == raidType)
		{
			return;
		}
		if (currentRaid != null)
		{
			currentRaid.end(now);
			currentRaid = null;
		}
		// A room does not span two raids, nor a raid and the world outside it.
		endRoom(currentEncounter, now);
		currentEncounter = null;
		raidType = now_;
		olmPhase = null;
		deadInRaid = false;
		if (raidType != null)
		{
			currentRaid = new Raid(raidType, ++raidCounter, now);
		}
	}

	/**
	 * Names an Olm fight by the special its phase is running, so the three can
	 * be compared. A phase whose special has not shown yet keeps the plain name.
	 */
	private void labelOlmPhase(Fight fight)
	{
		if (olmPhase == null || fight.getGroupName() == null
			|| !fight.getGroupName().startsWith("Great Olm"))
		{
			return;
		}
		fight.setEncounterLabel(fight.getGroupName() + " · " + olmPhase.getLabel());
	}

	/**
	 * Files a totem under whichever Nightmare is being fought: the two share
	 * their totem ids, and the boss is always met before its totems.
	 */
	private void labelNightmareTotem(Fight fight, int npcId)
	{
		final String boss = EncounterGroup.nightmareBossName(npcId);
		if (boss != null)
		{
			nightmareBoss = boss;
			return;
		}
		if (nightmareBoss != null && EncounterGroup.isNightmareTotem(npcId))
		{
			fight.setEncounterLabel(nightmareBoss);
		}
	}

	/**
	 * The end-of-fight checks on the target: its full hitpoints corrected from the
	 * boss health bar, the reconciliation of every splat counted on it against
	 * them, and the verdict on whether its expected side can be believed.
	 *
	 * <p>The killing blow is capped by what was left, so on a kill of a target that
	 * started full, everything that hit it less everything it healed IS its full
	 * hitpoints. A gap means a splat went uncounted or was counted twice, or the
	 * table is wrong - the cheapest check there is, and logged on every kill.
	 */
	private void closeTargetHealth()
	{
		final int index = current.getTargetIndex();
		final int full = health.maxHp(index);
		final String fullFrom = health.maxSource(index);
		if (full > 0 && ("bar".equals(fullFrom) || current.getMaxHp() <= 0))
		{
			current.noteMaxHp(full);
		}
		final MonsterStatsProvider.MonsterStats stats = monsterStats.get(targetLiveId >= 0 ? targetLiveId
			: current.getTargetId());
		if (stats != null)
		{
			current.addStatsWarning(stats.getWarning());
		}
		final String verdict = StatsCheck.accuracyVerdict(current);
		current.addStatsWarning(verdict);
		maxHits.endTick(tick());
	}

	/**
	 * Reads the boss health bar the game draws, and hands it to TargetHealth when
	 * it names the fight's target. Varp {@code HPBAR_HUD_NPC} holds the npc's
	 * composition id, the varbits its exact current and full hitpoints; RuneLite's
	 * opponent info reads the same three and gives up when the player has turned the
	 * boss bar off, as this does. Logged whenever the reading changes, raw values and
	 * all, so a log can settle what the game actually sends.
	 */
	/**
	 * T-135: the hitpoints an npc starts its fight with: its rules' {@code spawnHp} while the boss bar (the HUD) names
	 * the boss that rule follows at or below its share, else the table's. The HUD still shows Yama while the player is on
	 * a flare, and the counts are gone by then (a flare is a room of its own).
	 */
	private int spawnHp(NPC npc, int tableHp)
	{
		final BossRules rules = monsterStats == null ? null : monsterStats.rules();
		final BossRules.Boss boss = rules == null ? null : rules.forNpc(npc.getId());
		final BossRules.SpawnHp rule = boss == null ? null : boss.spawnHp;
		if (rule == null || rule.hp <= 0 || rule.hudNpcIds == null)
		{
			return tableHp;
		}
		final int barNpc = client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC);
		final int hp = client.getVarbitValue(VarbitID.HPBAR_HUD_HP);
		final int base = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
		if (!spawnsDamaged(rule, barNpc, hp, base))
		{
			return tableHp;
		}
		return rule.hp;
	}

	/** T-135: whether the HUD's reading puts the npc's spawn under its rule. */
	static boolean spawnsDamaged(BossRules.SpawnHp rule, int barNpc, int hp, int base)
	{
		if (rule == null || rule.hudNpcIds == null || base <= 0 || hp < 0)
		{
			return false;
		}
		for (int id : rule.hudNpcIds)
		{
			if (id == barNpc)
			{
				return (double) hp / base <= rule.hudHpAtMost;
			}
		}
		return false;
	}

	private void readHealthBar()
	{
		if (!inFight())
		{
			return;
		}
		final int barNpc = client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC);
		final int hp = client.getVarbitValue(VarbitID.HPBAR_HUD_HP);
		final int base = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
		final boolean disabled = client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED) != 0;
		final NPC target = targetNpc;
		final int index = current.getTargetIndex();
		final int liveId = target == null ? -1 : target.getId();
		final NPCComposition composition = target == null ? null : target.getComposition();
		final int compositionId = composition == null ? -1 : composition.getId();
		// The id it wears now, whether or not a bar is drawn: a boss that heals a phase back restarts its count on the
		// change (T-020, the Abyssal Sire), and that has to happen before the next attack is judged against it.
		if (target != null && target.getIndex() == index)
		{
			health.noteId(index, liveId, tick());
		}
		final boolean named = !disabled && target != null && target.getIndex() == index
			&& healthBarNames(barNpc, compositionId, liveId);
		// The bar names an id, not an npc. With adds of the target's id about, it may be showing one of them: then it is
		// only believed while it agrees with the count, and the count carries on otherwise.
		final int sameId = named ? npcsWithId(barNpc) : 0;
		final int counted = health.countedRemaining(index);
		final boolean ours = named && TargetHealth.barIsTarget(sameId, hp, base, counted);
		final long reading = ((long) (barNpc & 0xFFFFF) << 40) | ((long) (hp & 0xFFFFF) << 20) | (base & 0xFFFFF)
			| (disabled ? 1L << 62 : 0) | (ours ? 1L << 61 : 0) | (named ? 1L << 60 : 0);
		if (reading != lastHealthBarReading)
		{
			lastHealthBarReading = reading;
		}
		// T-177: the target left view this tick as an attack of mine landed on it: its splat never came, but the bar shows it.
		if (!ours && !disabled && away != null && away.npcIndex == index && away.tick == tick())
		{
			noteFallAsItLeft(index, barNpc, hp, base);
		}
		if (ours)
		{
			health.hud(index, liveId, hp, base, tick(), raidType == null);
		}
	}

	// T-177: a boss bar's fall on the tick the target left view, waiting for the attack landing then to be booked: its tick,
	// index, the id the bar named and the fall; null for none.
	private int[] fallAsItLeft;

	private void noteFallAsItLeft(int index, int barNpc, int hp, int base)
	{
		final int fall = health.unseenFall(index, barNpc, hp, base);
		fallAsItLeft = fall > 0 ? new int[]{tick(), index, barNpc, fall, hp, base} : null;
	}

	/**
	 * T-177: Akkha teleporting away as a shot of mine landed: no splat, but his boss bar, still naming him, fell by the
	 * hit. In Eric's raid of 2026-11-05 17:22 the shot thrown at [2512] landed at [2514] as he left view, his bar 149 ->
	 * 101, and was scored at an expected 19.80 against a 0, his count 48 short to the kill; at [82846] of the 11-04 log,
	 * 624 -> 590. Booked as that shot's hit, where the fall is one it could deal. Asked once that tick's attacks are
	 * booked: at the next tick's start, or as the fight closes.
	 */
	private void settleFallAsItLeft()
	{
		final int[] f = fallAsItLeft;
		fallAsItLeft = null;
		if (f == null)
		{
			return;
		}
		final int tick = f[0];
		final int index = f[1];
		final int barNpc = f[2];
		final int fall = f[3];
		PendingSample landing = null;
		for (PendingSample sample : pendingSamples)
		{
			if (sample.npcIndex == index && sample.tick == tick)
			{
				landing = sample;
				break;
			}
		}
		final Fight fight = landing == null ? null : landing.fight;
		if (fight == null || fight.isEnded() || !hitUnseenAsItLeft(fall, landing.maxHit))
		{
			return;
		}
		final long now = System.currentTimeMillis();
		fight.recordDamageDealt(fall, now, countsLanding(true, fight.isScored()));
		damageByIndex.merge(index, fall, Integer::sum);
		health.damage(index, barNpc, fall, tick);
		resolvePendingSample(index);
	}

	/** T-177: whether a bar's fall, unseen, is the hit of an attack of mine landing then (its max, or -1 for none). */
	static boolean hitUnseenAsItLeft(int fall, int maxHit)
	{
		return fall > 0 && maxHit > 0 && fall <= maxHit;
	}

	/** How many npcs in the scene wear this id, by composition or as they stand. */
	private int npcsWithId(int npcId)
	{
		if (client.getTopLevelWorldView() == null)
		{
			return 0;
		}
		int n = 0;
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (npc == null)
			{
				continue;
			}
			final NPCComposition c = npc.getComposition();
			if (npc.getId() == npcId || (c != null && c.getId() == npcId))
			{
				n++;
			}
		}
		return n;
	}

	/** Whether the bar's npc varp names this npc. -1 is no bar at all. */
	static boolean healthBarNames(int barNpc, int compositionId, int liveId)
	{
		return barNpc >= 0 && (barNpc == compositionId || barNpc == liveId);
	}

	/**
	 * Why the expected figures on screen should not be believed, or null: the
	 * target's monster data carries a warning, or the attacks landed so far are too
	 * far from expected to be luck.
	 */
	String getStatsWarning(Fight fight)
	{
		if (fight == null)
		{
			return null;
		}
		if (fight.getStatsWarning() != null)
		{
			return fight.getStatsWarning();
		}
		if (fight.isEnded())
		{
			return null;
		}
		final MonsterStatsProvider.MonsterStats stats = monsterStats.get(targetLiveId >= 0 ? targetLiveId
			: fight.getTargetId());
		if (stats != null && stats.getWarning() != null)
		{
			return stats.getWarning();
		}
		return StatsCheck.accuracyVerdict(fight);
	}

	/**
	 * The fight's luck as a percentile (T-028): the player's damage A against the
	 * expected E, over the spread √V of the same attacks, z and Φ(z). Thrall, DoT
	 * and reflected damage are in neither A nor E. Attacks still in the air are in
	 * neither yet.
	 */
	static String luckLine(Fight fight)
	{
		final double variance = fight.damageVariance();
		final double z = DamageMoments.z(fight.getDamageDealt(), fight.getSumExpectedAverageHit(), variance);
		return String.format("LUCK %s (npc %d)%s: A %d, E %.1f, sd %s, z %s, percentile %s",
			fight.getTargetName(), fight.getTargetId(), fight.isScored() ? "" : " (unscored)", fight.getDamageDealt(),
			fight.getSumExpectedAverageHit(), variance < 0 ? "unknown" : String.format("%.1f", Math.sqrt(variance)),
			Double.isNaN(z) ? "unknown" : String.format("%+.2f", z),
			Double.isNaN(z) ? "unknown" : String.format("%.1f%%", 100 * DamageMoments.phi(z)));
	}

	/**
	 * T-137: whether an unfought fight ended by looking away keeps what the room's targets have left. Yes when the player
	 * is already aimed at another of the room's targets (T-021), and now also while it is a part of a boss's room that
	 * is still open: its boss's count is the room's. In Eric's 18:00 log (KC 353) a Void Flare killed by a cast that
	 * booked nothing ended this way twice with nothing aimed at ([1980], [2407]), and each time Yama's count started
	 * again: his kill reconciled 124 of 2500.
	 */
	static boolean keepsCountsOnLookAway(boolean aimedInRoom, boolean inOpenRoom, boolean grouped)
	{
		return aimedInRoom || inOpenRoom && grouped;
	}

	private void finalizeFight(boolean died, long now, String reason)
	{
		finalizeFight(died, now, reason, false);
	}

	/**
	 * @param keepCounts the player is switching between targets of one open room
	 *                   (T-021): what each target has left, the shots still in
	 *                   the air and their expectations carry on, since the player
	 *                   is coming back to them. Before, every switch between the
	 *                   Abyssal Sire's respiratory systems wiped all of it, so a
	 *                   system came back counted at full health and a shot landing
	 *                   after the switch had lost its expectation.
	 */
	private void finalizeFight(boolean died, long now, String reason, boolean keepCounts)
	{
		// T-177: the last tick's core hit, if its splat never came, before the fight's figures close; and a hit its bar showed
		// as the target left view.
		settleUnseenCoreHit(true);
		settleFallAsItLeft();
		// T-164: a hold ending here: its count put back if a logout parked it, and a death in it ends the room below.
		final BossAway held = away;
		if (held != null)
		{
			restoreHeldCount(held.npcId);
		}
		heldCountParked = false;
		// Whatever ends a fight ends its hold (T-088), and a death's uncounted ticks (T-100).
		away = null;
		deadInRaid = false;
		barCheckOnReturn = false;
		unlistedAdds.reset(NEVER);
		recordShownStates(current);
		debug.log("fight END %s (npc %d) %s: attempts=%d made=%d damage=%d thrallDamage=%d cannonDamage=%d hits=%d "
				+ "ticksLost=%d combatTicks=%d expDamage=%.1f",
			current.getTargetName(), current.getTargetId(), reason, current.getAttempts(), current.getAttacksMade(),
			current.getDamageDealt(), 0, 0, current.getHits(),
			0, current.getCombatTicks(), current.getSumExpectedAverageHit());
		debug.log("%s", luckLine(current));
		// T-209: how many of the party were at it: counts only, never a name (logs end up in fixtures).
		if (partyService != null && partyService.isInParty() && currentEncounter != null)
		{
			partySeen.matchShared(currentEncounter, System.currentTimeMillis());
		}
		// T-059: weapon damage the timeline could give no attack, which the Damage card shows as "Not matched to an attack".
		final FightTimeline ended = timelines.of(current);
		if (ended != null)
		{
			ended.settle();
		}
		closeTargetHealth();
		current.end(died, now);
		if (!keepCounts)
		{
			// Anything still in the air never landed. Counting what it was expected to deal against the nought it dealt made a
			// group kill read as underperformance.
			dropPendingSamples(died);
			// A cast still in the air when the target died is not a splash, and the fight is over either way. The charge goes
			// with it because the server reuses NPC indices, so a respawn can wear the one it was held against.
			castsAwaiting.clear();
			combatCalc.forgetConflictionCharge();
			pendingMineHits.clear();
			// T-155: in a raid, a target left alive keeps its count for when it's fought again: the room goes on (T-100).
			if (!died && raidType != null)
			{
				health.park(current.getTargetIndex(), client.getWorld(), raidCounter,
					damageByIndex.getOrDefault(current.getTargetIndex(), 0));
			}
			damageByIndex.clear();
			health.clear();
		}
		else if (died)
		{
			// One of the room's adds died and the room goes on: only what was its own goes, and its attacks still in the air
			// never landed, as dropPendingSamples has it for a target that died.
			final int index = current.getTargetIndex();
			for (Iterator<PendingSample> it = pendingSamples.iterator(); it.hasNext(); )
			{
				if (it.next().fight == current)
				{
					it.remove();
					current.recordAttackNulled();
				}
			}
			pendingMineHits.remove(index);
			damageByIndex.remove(index);
			health.forget(index);
		}
		// T-164: held through the player's death, or a logout, and never fought again: the room ends as the death or the
		// logout ended it before (T-100), not a kill.
		if (held != null && (held.playerDied || held.cause == BossAway.Cause.LOGGED_OUT) && currentEncounter != null
			&& !currentEncounter.isEnded() && currentEncounter.getFights().contains(current))
		{
			currentEncounter.closeWithoutKill(now, held.playerDied ? "died" : "left");
		}
		// Nothing is being fought, so no drain should be read against anything.
		combatCalc.setTarget(null);
		targetNpc = null;
		targetLiveId = -1;
		if (current.getAttempts() == 0)
		{
			// Opened because the player looked at something and then didn't fight it. Nothing happened, so nothing is recorded.
			current = null;
			return;
		}
		lastFinished = current;
		current = null;
	}

	/**
	 * The game's kill count or fight duration (T-110), onto the fight a kill
	 * just closed: the room's closing fight, ended a moment ago. Saved again,
	 * since it was already.
	 */
	private void recordKillMessage(String message)
	{
		final int kc = GameMessages.killCount(message);
		final int ticks = kc >= 0 ? -1 : GameMessages.durationTicks(message);
		if (kc < 0 && ticks < 0)
		{
			return;
		}
		final Fight onto = killMessageFight(lastFinished, current, System.currentTimeMillis(), roomBossForMessage());
		if (onto == null)
		{
			return;
		}
		if (kc >= 0)
		{
			onto.context().kc = kc;
		}
		else
		{
			onto.context().gameDurationTicks = ticks;
		}
		debug.log("KILL MESSAGE on %s: %s", onto.getTargetName(), kc >= 0 ? "kill count " + kc : "duration " + ticks + " ticks");
		// T-174: the kill message on the fight still open is its boss's death, whatever the view says. At the Wardens' P3 the
		// message came and the warden left view on the same tick ([84909] of Eric's 11-04 log, and [27395] of his 11-03):
		// held as gone alive, its fight ran on 99 ticks to an idle close.
		if (onto == current && !current.isEnded())
		{
			killMessageTick = tick();
			killMessageIndex = current.getTargetIndex();
			if (away != null && away.npcIndex == current.getTargetIndex())
			{
				// Gone from view a moment before the message: dead at the tick it went.
				final int index = away.npcIndex;
				final int id = away.npcId;
				final long at = away.millis;
				finalizeFight(true, at, "target died: its kill message came as it left view");
				closeRoomOnDeath(id, index, false, at);
			}
		}
	}

	/**
	 * Which fight the game's kill message belongs to (T-110): the last fight to
	 * end, if it ended in the last {@link #KILL_MESSAGE_MILLIS} and closed its
	 * room, or killed a boss that stands alone; else the one still open (a
	 * message ahead of the death); else, with none open, the last to end on its
	 * target's death in that time, grouped or not. A grouped part's death isn't
	 * the kill while another fight of the room is open (T-121): the 10:30 log's
	 * kill count came as Branda fell, onto Eldric's fight, which had ended at
	 * his fall 9 ticks before. But a grouped boss whose room closes on its loot
	 * (the Sire, the Kraken, the Guardians) has no fight open between its death
	 * and the loot, so a message in that gap is its own.
	 */
	static Fight killMessageFight(Fight lastFinished, Fight current, long now)
	{
		return killMessageFight(lastFinished, current, now, null);
	}

	/**
	 * As above, and never an add's fight while the room has a boss fight
	 * (T-136): {@code roomBoss}, the room's latest fight on its boss, takes a
	 * kill message that would otherwise land on an add. At Yama a Void Flare
	 * killed last took the kill count and the kill's duration.
	 */
	static Fight killMessageFight(Fight lastFinished, Fight current, long now, Fight roomBoss)
	{
		final boolean recent = lastFinished != null && lastFinished.isEnded()
			&& now - lastFinished.getEndMillis() <= KILL_MESSAGE_MILLIS;
		final Fight picked;
		if (recent && (lastFinished.isTargetDied() && lastFinished.getGroupName() == null || lastFinished.isClosedRoom()))
		{
			picked = lastFinished;
		}
		else if (current != null && !current.isEnded() && current.getAttempts() > 0)
		{
			picked = current;
		}
		else
		{
			picked = recent && lastFinished.isTargetDied() ? lastFinished : null;
		}
		return picked != null && roomBoss != null && !EncounterGroup.lootIsTheKill(picked.getTargetId()) ? roomBoss : picked;
	}

	/** The open (or last) room's latest fight on its boss rather than an add, with an attack in it (T-136); null when none. */
	private Fight roomBossForMessage()
	{
		final Encounter room = currentEncounter;
		if (room == null)
		{
			return null;
		}
		final List<Fight> fights = room.getFights();
		for (int i = fights.size() - 1; i >= 0; i--)
		{
			final Fight f = fights.get(i);
			if (f.getAttempts() > 0 && EncounterGroup.lootIsTheKill(f.getTargetId()))
			{
				return f;
			}
		}
		return null;
	}

	/** How long after a kill its messages may still come (T-110): the loot and the messages follow within a few ticks. */
	static final long KILL_MESSAGE_MILLIS = 15_000;

	// The tick a projectile was fired on, from the cycle it started. Cycles run at 20ms and ticks at 600, so thirty of the
	// former make one of the latter.
	/**
	 * The tick a projectile's attack is booked as thrown on: two ticks before it
	 * surfaced (recordAttackObserved), whatever its start cycle says. Its
	 * splats are credited to the attack by this tick (T-059): taken from the
	 * start cycle, usually the tick it surfaced, every bow of faerdhinen splat
	 * waited under a tick no attack had and showed as "Not matched to an attack".
	 */
	static int projectileBookedTick(int surfacedTick)
	{
		return surfacedTick - PROJECTILE_BOOKING_LAG;
	}

	private int startTick(Projectile projectile)
	{
		final int cyclesAgo = Math.max(0, client.getGameCycle() - projectile.getStartCycle());
		return tick() - cyclesAgo / CYCLES_PER_TICK;
	}

	private int landingTick(Projectile projectile)
	{
		final int cyclesOut = Math.max(0, projectile.getEndCycle() - client.getGameCycle());
		return tick() + cyclesOut / CYCLES_PER_TICK;
	}

	// Whether a hitsplat landing now is one of my attacks arriving from flight rather than a fresh melee blow. Matched on
	// when the attack was due rather than counted, because a count cannot expire: a projectile that never produces a
	// hitsplat would leave it high forever.
	//
	// Returns the attack it was, or null for none.
	private PendingHit consumePending(int npcIndex)
	{
		final List<PendingHit> due = pendingMineHits.get(npcIndex);
		if (due == null)
		{
			return null;
		}
		final int now = tick();
		// Anything that should have landed and did not is dropped rather than left to be matched against something unrelated
		// later.
		due.removeIf(hit -> now - hit.lands > FLIGHT_SLACK_TICKS);
		for (int i = 0; i < due.size(); i++)
		{
			if (Math.abs(due.get(i).lands - now) <= FLIGHT_SLACK_TICKS)
			{
				return due.remove(i);
			}
		}
		if (due.isEmpty())
		{
			pendingMineHits.remove(npcIndex);
		}
		return null;
	}

	/** The fight the overlay should display: the active one, else the last finished. */
	Fight getDisplayFight()
	{
		return current != null ? current : lastFinished;
	}

	/**
	 * T-267: the fight the DPS box and the tick's figures are for: the monster last hit that opened no fight, while it is
	 * the newest thing attacked; else {@link #getDisplayFight()}, as before.
	 */
	Fight boxFight()
	{
		return boxOnMonster(boxTick, lastAttackSeenTick, inFight() && away == null, config.overlayBossesOnly())
			? boxTarget : getDisplayFight();
	}

	/**
	 * T-267: a monster for the DPS box alone, as a fight that ended on the hit: named on the {@code vs} line in white
	 * (no raid, no room), its figures worked out by its id, held as a finished fight is ("Keep last fight up").
	 */
	static Fight boxOn(String name, int npcId, int npcIndex, long now)
	{
		final Fight f = new Fight(name, npcId, npcIndex, -1, now, null, 0);
		f.end(false, now);
		return f;
	}

	/**
	 * T-267: whether the box is on the monster hit on {@code hitTick}: hit since the last attack in a fight, with no
	 * fight under way (one held gives way: T-088 and T-164 hold a boss gone from view, or left alone, for up to 1,000
	 * ticks), and never with "Bosses only" on.
	 */
	static boolean boxOnMonster(int hitTick, int lastAttackTick, boolean fighting, boolean bossesOnly)
	{
		return hitTick > lastAttackTick && !fighting && !bossesOnly;
	}

	/** The room the overlay should display, or null if nothing has been fought. */
	Encounter getDisplayEncounter()
	{
		// T-213: from the first throw known, not its booking, so a fight opened on a throw isn't shown as not begun.
		if (currentEncounter != null && LoadoutOverlay.isUnderway(currentEncounter))
		{
			return currentEncounter;
		}
		return lastFinishedEncounter != null ? lastFinishedEncounter : currentEncounter;
	}

	/** The raid in progress, or null outside one. */
	Raid getCurrentRaid()
	{
		return currentRaid;
	}

	/** Expected max hit for the current loadout/style (0 if unknown). */
	int getExpectedMaxHit()
	{
		return expectedMaxHit;
	}

	/** T-212: the ordinary attack's own max and the special's, against the target (or none), worked out as shown. */
	private void noteMaxHitParts(int npcId)
	{
		expectedOwnMaxHit = combatCalc.ownMaxHit(npcId);
		expectedProcs = combatCalc.procs(npcId);
		expectedSpecOwnMaxHit = combatCalc.specialAttackOwnMaxHit(npcId);
		expectedSpecProcs = combatCalc.specialProcs(npcId);
	}

	/** T-212: the attack's own max, without a bolt's proc or the keris's crit (0 if unknown). */
	int getExpectedOwnMaxHit()
	{
		return expectedOwnMaxHit;
	}

	/** T-212: the procs that set the attack's top above its own max, each with its chance and hit. */
	List<MaxHitProc> getExpectedProcs()
	{
		return expectedProcs;
	}

	/** T-212: the special's own max, without the bolt's proc. */
	int getExpectedSpecOwnMaxHit()
	{
		return expectedSpecOwnMaxHit;
	}

	/** T-212: the bolt's proc on the special, or none. */
	List<MaxHitProc> getExpectedSpecProcs()
	{
		return expectedSpecProcs;
	}

	/** T-212: {@link #getIdleMaxHit}'s own max, -1 when not idle. */
	int getIdleOwnMaxHit()
	{
		return idleOwnMaxHit;
	}

	/** T-212: the procs with no monster while idle: the ruby's is its rule. */
	List<MaxHitProc> getIdleProcs()
	{
		return idleProcs;
	}

	/** T-212: {@link #getIdleSpecMaxHit}'s own max, -1 when not idle. */
	int getIdleSpecOwnMaxHit()
	{
		return idleSpecOwnMaxHit;
	}

	/** T-212: the special's procs with no monster while idle. */
	List<MaxHitProc> getIdleSpecProcs()
	{
		return idleSpecProcs;
	}

	/** T-073: the max hit with no monster while the DPS overlay is idle, else -1. */
	int getIdleMaxHit()
	{
		return idleMaxHit;
	}

	/** T-073: the spec's max hit with no monster while the DPS overlay is idle, else -1. */
	int getIdleSpecMaxHit()
	{
		return idleSpecMaxHit;
	}

	/**
	 * T-073: the tick the player's last attack went out on, or Integer.MIN_VALUE before any. T-267: the box's monster's
	 * last hit while the box is on it, so it goes idle from that.
	 */
	int getLastAttackSeenTick()
	{
		return boxFight() == boxTarget ? boxTick : lastAttackSeenTick;
	}

	/** Expected hit chance vs the shown target (0..1), or -1 if unavailable. */
	double getExpectedAccuracy()
	{
		return expectedAccuracy;
	}

	/** Expected damage a second for the loadout in hand; see CombatCalc.expectedDps. */
	double getExpectedDps()
	{
		return expectedDps;
	}

	/** Max total damage of one special attack activation (0 if the weapon has none). */
		int getExpectedSpecMaxHit()
	{
		return expectedSpecMaxHit;
	}

	/**
	 * T-273: the DPS box's spec accuracy is one roll's chance (the dragon dagger's per stab, the claws' first roll), worked
	 * back from the chance the special lands at least one hitsplat, 1 - (1 - p)^rolls, which scoring keeps. 100% stays
	 * 100% where it can't miss, and the abyssal dagger's one shared roll is as it was.
	 */
	double getExpectedSpecAccuracy()
	{
		return specialAttack == null || specialAttack.sharedAccuracyRoll() ? expectedSpecAccuracy
			: 1 - Math.pow(1 - expectedSpecAccuracy, 1.0 / specialAttack.hits());
	}

	/** T-159: the special's expected damage as the overlay shows it, not capped at the hp left (-1 where there's none). */
	double getExpectedSpecAverageShown()
	{
		return expectedSpecAverageShown;
	}

	/** See expectedSpecExtra (T-030). */
	double getExpectedSpecExtra()
	{
		return expectedSpecExtra;
	}

	/** The weapon, and the spell when one is cast, that the loadout's figures are for; null before the first tick. */
	String getAttackName()
	{
		return attackName;
	}

	/** The equipped weapon's special attack, or null if it has none that hits. */
	SpecialAttack getSpecialAttack()
	{
		return specialAttack;
	}

	boolean isBoss(Fight fight)
	{
		return fight != null && isBossName(fight.getTargetName());
	}

	/** Whether this is a boss's name on the hiscores' list (T-027: the overlays also ask it of the room's name). */
	static boolean isBossName(String name)
	{
		return name != null && BOSS_NAMES.contains(normalizeName(name));
	}

	private static Set<String> buildBossNames()
	{
		final Set<String> names = new HashSet<>();
		for (HiscoreSkill skill : HiscoreSkill.values())
		{
			if (skill.getType() == HiscoreSkillType.BOSS)
			{
				names.add(normalizeName(skill.getName()));
			}
		}
		return names;
	}

	private static String normalizeName(String name)
	{
		return name == null ? "" : name.toLowerCase().replace("'", "").replace("’", "").replace("`", "").trim();
	}
}
