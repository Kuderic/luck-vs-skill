package com.pvmlogs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.util.QuantityFormatter;

/**
 * The DPS box's rows as data ({@link #loadout(Loadout, boolean)}), the figures
 * behind the side panel and the party message ({@link Scope}, {@link Numbers}),
 * and the formatting they share. Nothing here draws or reads the client.
 * T-241: the fight overlay ("Ledger") that most of this was built for is gone.
 */
final class LedgerRows
{
	static final double SECONDS_PER_TICK = 0.6;
	/**
	 * T-117: a tick count's short form for a box saved too narrow, {@code 23t},
	 * only through the rows' short forms. A lone {@code t} after the digits reads
	 * clearly in all three RuneScape fonts (see the renders).
	 */
	static final String TICKS_SHORT = "t";
	/** T-077: the DPS overlay's spec section: its head, and its expected damage's label and unit. */
	static final String SPEC = "Spec";
	static final String EXPECTED = " expected";
	static final String DMG = " dmg";

	// The thresholds that decide what is coloured. All in one place: they were set on two of Eric's fights and will be
	// tuned on more.
	/** Luck, and an execution part's cost, is coloured only from this many seconds... */
	static final double MIN_SECONDS = 1;
	/** ...and only from this share of the clock, so a trip's few seconds over twelve minutes stay neutral. */
	static final double MIN_SHARE_OF_CLOCK = 0.02;
	/** " vs your average" is the median of this many of your latest kills of the boss... */
	static final int AVERAGE_OF_LAST = 20;
	/** ...and shows once there are this many (metrics spec, decision 5's sample). */
	static final int AVERAGE_FROM_KILLS = 5;

	/** An unknown value. U+2014 is in all three RuneScape fonts; arrows and bullets are not. */
	static final String UNKNOWN = "—";
	/** Heads the Ledger in Luck's place, and the loadout overlay, when the boss's data can't be believed. */
	static final String WARNING_TEXT = "! Boss data unsure";
	/** After the title's name once its kill has happened. */
	static final String DEAD_SUFFIX = " (dead)";
	/**
	 * The DPS overlay's line naming what its figures are against (T-073), a
	 * sub-row under the attack so the two read together (Eric, 2026-10-28:
	 * "Bow of Faerdhinen vs The Leviathan"): {@code  vs Dusk}.
	 */
	static final String VERSUS = " vs ";
	/** The middle half's edges, for Luck's band and colour (T-029). */
	static final double LOW_QUARTILE = 0.25;
	static final double HIGH_QUARTILE = 0.75;
	/** What a name cut to fit ends with: U+2026, which all three RuneScape fonts have (checked with Font.canDisplay). */
	static final String CUT = "…";
	/** An item's variant tag: a space and a bracketed word in lower case, like " (or)" or " (uncharged)". */
	private static final Pattern VARIANT_TAG = Pattern.compile("\\s*\\([a-z][^()]*\\)");
	/**
	 * A name ending in a bracketed word, as kills saved before T-071 named a cast
	 * ({@code weapon (Spell)}); group 1 is the bracket's text, a spell only if
	 * {@link Spell} knows it.
	 */
	private static final Pattern SPELL = Pattern.compile(".+ \\(([^()]+)\\)");
	/** Luck, or this kill against your average, that rounds to no seconds either way. */
	static final String EVEN = "even";

	private LedgerRows()
	{
	}

	/** Which of the three fonts a side of a row is drawn in, relative to the player's interface font. */
	enum FontRole
	{
		/** The player's interface font itself. */
		BODY,
		/** The title's name and the Luck and Damage values. */
		EMPHASIS,
		/** Sub-rows, the ones whose left text starts with a space. */
		DETAIL,
		/**
		 * A main row's figure (T-073, Eric 2026-10-28: "keep bold on the left and
		 * change the numbers on the right unboldened"): the interface font's
		 * regular weight, beside a bold label.
		 */
		VALUE
	}

	/** What a colour means. Always beside a sign or a word, never alone: Better and Cost are blue and orange, not green and red. */
	enum Colour
	{
		NEUTRAL(0xFFFFFF),
		BETTER(0x5CFFFF),
		COST(0xFFB366),
		WARNING(0xFFFF00),
		DEAD(0xFF7070),
		/**
		 * T-212: a figure under another that it qualifies, read second: a bolt's proc under the max hit. RuneLite's light
		 * grey (ColorScheme.LIGHT_GRAY_COLOR).
		 */
		MUTED(0xA5A5A5),
		/**
		 * A boss's name heading the overlay (Eric, 2026-10-28): its own themed
		 * colour, carried on the row ({@link Row#leftRgb}), this accent where it has
		 * none. See {@link BossColours}.
		 */
		BOSS(BossColours.ACCENT);

		final int rgb;

		Colour(int rgb)
		{
			this.rgb = rgb;
		}
	}

	/** One line of the overlay: left text and right text, each with its own font role and colour role. */
	static final class Row
	{
		final String left;
		final String right;
		final FontRole leftFont;
		final FontRole rightFont;
		final Colour leftColour;
		final Colour rightColour;
		/**
		 * For a left side that may be shortened to fit the panel, the shortest
		 * form worth showing before it's cut; null for a row RuneLite may wrap.
		 * The attack's name has one, as its length isn't ours to choose, and so
		 * does "Damage/expected", one word RuneLite can't wrap.
		 */
		final String shortLeft;
		/**
		 * T-029: the same for the right side, for a figure that may run long (the
		 * Luck row's {@code bottom 20%} without its seconds); null for none.
		 */
		final String shortRight;
		/** A boss's own colour for the left side ({@link Colour#BOSS}), or -1: the left colour's own. */
		final int leftRgb;

		Row(String left, String right, FontRole leftFont, FontRole rightFont, Colour leftColour, Colour rightColour)
		{
			this(left, right, leftFont, rightFont, leftColour, rightColour, null);
		}

		Row(String left, String right, FontRole leftFont, FontRole rightFont, Colour leftColour, Colour rightColour,
			String shortLeft)
		{
			this(left, right, leftFont, rightFont, leftColour, rightColour, shortLeft, null);
		}

		Row(String left, String right, FontRole leftFont, FontRole rightFont, Colour leftColour, Colour rightColour,
			String shortLeft, String shortRight)
		{
			this(left, right, leftFont, rightFont, leftColour, rightColour, shortLeft, shortRight, -1);
		}

		Row(String left, String right, FontRole leftFont, FontRole rightFont, Colour leftColour, Colour rightColour,
			String shortLeft, String shortRight, int leftRgb)
		{
			this.leftRgb = leftRgb;
			this.left = left == null ? "" : left;
			this.right = right == null ? "" : right;
			this.leftFont = leftFont;
			this.rightFont = rightFont;
			this.leftColour = leftColour;
			this.rightColour = rightColour;
			this.shortLeft = shortLeft;
			this.shortRight = shortRight;
		}

		/** This row with its left side swapped, e.g. for a shortened name; the rest as it was. */
		Row withLeft(String newLeft)
		{
			return new Row(newLeft, right, leftFont, rightFont, leftColour, rightColour, shortLeft, shortRight, leftRgb);
		}

		/** This row with its right side swapped for its short form; the rest as it was. */
		Row withRight(String newRight)
		{
			return new Row(left, newRight, leftFont, rightFont, leftColour, rightColour, shortLeft, shortRight, leftRgb);
		}

		boolean isBlank()
		{
			return left.isEmpty() && right.isEmpty();
		}

		/** The left side's colour as drawn: a boss's own, else its colour role's. */
		int leftRgb()
		{
			return leftRgb >= 0 ? leftRgb : leftColour.rgb;
		}

		/**
		 * The left side as drawn: a boss's title after its kill has the word
		 * "(dead)" in Dead's red and the name in the boss's colour (Eric,
		 * 2026-10-28: "show only the '(dead)' word in red, so you get both
		 * signals"), by RuneLite's colour tag. Widths are measured without tags.
		 */
		String drawnLeft()
		{
			if (leftColour != Colour.BOSS || !left.endsWith(DEAD_SUFFIX))
			{
				return left;
			}
			final int at = left.length() - DEAD_SUFFIX.length() + 1;
			return left.substring(0, at) + String.format("<col=%06x>", Colour.DEAD.rgb) + left.substring(at);
		}

		@Override
		public boolean equals(Object o)
		{
			if (!(o instanceof Row))
			{
				return false;
			}
			final Row r = (Row) o;
			return left.equals(r.left) && right.equals(r.right) && leftFont == r.leftFont && rightFont == r.rightFont
				&& leftColour == r.leftColour && rightColour == r.rightColour && Objects.equals(shortLeft, r.shortLeft)
				&& Objects.equals(shortRight, r.shortRight) && leftRgb == r.leftRgb;
		}

		@Override
		public int hashCode()
		{
			return Objects.hash(left, right, leftFont, rightFont, leftColour, rightColour, shortLeft, shortRight, leftRgb);
		}

		@Override
		public String toString()
		{
			return String.format("[%s|%s %s/%s %s%s/%s]", left, right, leftFont, rightFont, leftColour,
				leftRgb >= 0 ? String.format("#%06X", leftRgb) : "", rightColour);
		}
	}

	/**
	 * The numbers on show, from whichever scope is picked: the room, the raid or
	 * the trip. Unknown fractions are negative, as the scope classes return them.
	 */
	interface Scope
	{
		int combatTicks();

		/**
		 * T-023: the ticks of the scored fights only, which the damage and expected
		 * damage come from, so luck's seconds and DPS are rates over the same time.
		 * The clock in the title stays {@link #combatTicks()}.
		 */
		int scoredCombatTicks();

		/** The weapon's damage only, which is what the expected side describes. */
		int damage();

		double expectedDamage();

		int thrallDamage();

		/** T-017 Part B: recoil and vengeance on the target, the player's own and luck-neutral like thrall and DoT. */
		int reflectDamage();

		/**
		 * T-025: thrall, DoT and reflected damage on the scored fights only, luck's
		 * other damage {@code O}: damage dealt and expected are scored-only, so a
		 * thrall's or a burn's damage on an unscored add stays out too. The Summary's
		 * rows keep the whole scope's ({@link #thrallDamage()} and the rest).
		 */
		int scoredOtherDamage();

		/**
		 * T-028: the variance of the expected damage on the scored fights, summed;
		 * -1 when any is unknown (fights saved before T-028) or nothing was scored.
		 * T-029's luck percentile divides by its root.
		 */
		double damageVariance();

		/** Burn, poison, venom, bleed. */
		int dotDamage();

		/**
		 * T-062: {@link #dotDamage()} by kind ({@code burn}, {@code poison},
		 * {@code venom}, {@code bleed}); the part with no kind (old kills) is what
		 * the total has beyond these. Empty where nothing is known by kind.
		 */
		default java.util.Map<String, Integer> dotDamageByKind()
		{
			return java.util.Collections.emptyMap();
		}

		/** 0 where the scope doesn't keep it (the trip). Only ever shown after the fight. */
		int healed();

		int ticksLost();

		double ticksLostShare();

		double efficiency();

		/** T-010's share of the full boost, or negative for a scope with no attack it was read for. */
		double boostShare();

		double boostCostShare();

		double switchCostShare();

		/**
		 * T-117: the expected damage the scored fights' attacks would have dealt
		 * with the best setup on hand: T-010's {@code sumIdealSetup}, the same sum
		 * {@link #efficiency()} and the cost shares divide by. -1 where unknown.
		 */
		default double idealSetupDamage()
		{
			return -1;
		}

		int attacksMade();

		int attacksPrayed();

		int attacksSwitched();

		/** T-015: attacks made with any stat the style rolls on below its base (drained or brewed down). */
		int attacksDrained();

		/** The damage the player took (T-016): hits only since T-018. */
		int damageTaken();

		/** T-018: what poison, venom, burn and bleed took from the player. */
		int dotTaken();

		/** T-062: {@link #dotTaken()} by kind, as {@link #dotDamageByKind()}. */
		default java.util.Map<String, Integer> dotTakenByKind()
		{
			return java.util.Collections.emptyMap();
		}

		/** T-018: the biggest single hit the player took. */
		int biggestHitTaken();

		/** T-018: hit damage taken with no protection prayer up. */
		int damageTakenUnprotected();

		int hits();

		double expectedHits();

		int ticksLostEating();

		/**
		 * T-074/T-080: idle ticks a boss's mechanic forced, inside its allowance:
		 * neither lost nor attacking. 0 for a boss with no allowances and for kills
		 * saved before T-074.
		 */
		default int ticksMechanics()
		{
			return 0;
		}

		/** T-191: of {@link #ticksMechanics()}, a strategy's stall (Cerberus held above 400 hp); 0 for none or an old kill. */
		default int ticksStall()
		{
			return 0;
		}

		/**
		 * T-041/T-043: the eating ticks the avoidable hits cost, over the ended
		 * fights at a boss with attack rules; -1 when none (a running fight, no
		 * rules, a kill saved before T-041).
		 */
		default double avoidableEatingTicks()
		{
			return -1;
		}

		/** T-041/T-043: the avoidable part of {@link #damageTaken()}, over the same fights; -1 when none. */
		default int damageTakenAvoidable()
		{
			return -1;
		}

		/** T-049/T-051: the target's Defence as the scope's first recorded fight opened; -1 unknown or many targets. */
		default int defenceStart()
		{
			return -1;
		}

		/** Its Defence as the scope's last recorded fight ended; -1 unknown. */
		default int defenceEnd()
		{
			return -1;
		}

		/** Its Magic as the first recorded fight opened; -1 unknown. */
		default int magicStart()
		{
			return -1;
		}

		/** Its Magic as the last recorded fight ended; -1 unknown. */
		default int magicEnd()
		{
			return -1;
		}

		/** T-050/T-051: what the drains were worth in damage, realized; NaN unknown (old kills, nothing drainable). */
		default double drainValueDamage()
		{
			return Double.NaN;
		}

		/** T-050/T-051: the specials' share of luck in damage, E(realized) - E(averaged); NaN unknown. */
		default double specLuckDamage()
		{
			return Double.NaN;
		}

		/** T-050/T-051: damage as seconds, the way the scope's luck turns damage into time; NaN without a rate. */
		default double luckSeconds(double damage)
		{
			return Double.NaN;
		}
	}

	/** T-117: the scored fights' ideal setup damage (T-010's {@code sumIdealSetup}), or -1 with none. */
	static double idealSetup(List<Fight> fights)
	{
		double total = 0;
		for (Fight fight : fights)
		{
			if (fight.isScored())
			{
				total += fight.getSumIdealSetup();
			}
		}
		return total > 0 ? total : -1;
	}

	static Scope of(Encounter room)
	{
		return new Scope()
		{
			public int combatTicks()
			{
				return room.getCombatTicks();
			}

			public int scoredCombatTicks()
			{
				return room.getScoredCombatTicks();
			}

			public int damage()
			{
				return room.getDamageDealt();
			}

			public double expectedDamage()
			{
				return room.sumExpectedAverageHit();
			}

			public int thrallDamage()
			{
				return room.getThrallDamage();
			}

			public int reflectDamage()
			{
				return room.getReflectDamage();
			}

			public int scoredOtherDamage()
			{
				// T-204: the cannon's too, as the thrall's.
				return room.getScoredThrallDamage() + room.getScoredCannonDamage() + room.getScoredDotDamage()
					+ room.getScoredReflectDamage();
			}

			public double damageVariance()
			{
				return room.sumExpectedDamageVariance();
			}

			public int dotDamage()
			{
				return room.getDotDamage();
			}

			@Override
			public java.util.Map<String, Integer> dotDamageByKind()
			{
				return room.getDotDamageByKind();
			}

			public int healed()
			{
				return room.getHealed();
			}

			public int ticksLost()
			{
				return room.getTicksLost();
			}

			public double ticksLostShare()
			{
				return room.ticksLostShare();
			}

			public double efficiency()
			{
				return room.efficiency();
			}

			public double idealSetupDamage()
			{
				return idealSetup(room.getFights());
			}

			public double boostShare()
			{
				return room.boostShare();
			}

			public double boostCostShare()
			{
				return room.boostCostShare();
			}

			public double switchCostShare()
			{
				return room.switchCostShare();
			}

			public int attacksMade()
			{
				return room.getAttacksMade();
			}

			public int attacksPrayed()
			{
				return room.getAttacksPrayed();
			}

			public int attacksSwitched()
			{
				return room.getAttacksSwitched();
			}

			public int attacksDrained()
			{
				return room.getAttacksDrained();
			}

			public int damageTaken()
			{
				return room.getDamageTaken();
			}

			public int dotTaken()
			{
				return room.getDotTaken();
			}

			@Override
			public java.util.Map<String, Integer> dotTakenByKind()
			{
				return room.getDotTakenByKind();
			}

			public int biggestHitTaken()
			{
				return room.getBiggestHitTaken();
			}

			public int damageTakenUnprotected()
			{
				return room.getDamageTakenUnprotected();
			}

			public int hits()
			{
				return room.getHits();
			}

			public double expectedHits()
			{
				return room.sumExpectedAccuracy();
			}

			public int ticksLostEating()
			{
				return room.getTicksLostEating();
			}

			@Override
			public int ticksMechanics()
			{
				return room.getTicksMechanics();
			}

			@Override
			public int ticksStall()
			{
				return room.getTicksStall();
			}

			public double avoidableEatingTicks()
			{
				return room.getAvoidableEatingTicks();
			}

			public int damageTakenAvoidable()
			{
				return room.getDamageTakenAvoidable();
			}

			public int defenceStart()
			{
				return room.getDefenceStart();
			}

			public int defenceEnd()
			{
				return room.getDefenceEnd();
			}

			public int magicStart()
			{
				return room.getMagicStart();
			}

			public int magicEnd()
			{
				return room.getMagicEnd();
			}

			public double drainValueDamage()
			{
				return room.getDrainValueDamage();
			}

			public double specLuckDamage()
			{
				return room.getSpecLuckDamage();
			}

			public double luckSeconds(double damage)
			{
				return room.luckSeconds(damage);
			}
		};
	}

	static Scope of(Raid raid)
	{
		return new Scope()
		{
			public int combatTicks()
			{
				return raid.getCombatTicks();
			}

			public int scoredCombatTicks()
			{
				return raid.getScoredCombatTicks();
			}

			public int damage()
			{
				return raid.getDamageDealt();
			}

			public double expectedDamage()
			{
				return raid.sumExpectedAverageHit();
			}

			public int thrallDamage()
			{
				return raid.getThrallDamage();
			}

			public int reflectDamage()
			{
				return raid.getReflectDamage();
			}

			public int scoredOtherDamage()
			{
				return raid.getScoredOtherDamage();
			}

			public double damageVariance()
			{
				return raid.sumExpectedDamageVariance();
			}

			public int dotDamage()
			{
				return raid.getDotDamage();
			}

			@Override
			public java.util.Map<String, Integer> dotDamageByKind()
			{
				return raid.getDotDamageByKind();
			}

			public int healed()
			{
				return raid.getHealed();
			}

			public int ticksLost()
			{
				return raid.getTicksLost();
			}

			public double ticksLostShare()
			{
				return raid.ticksLostShare();
			}

			public double efficiency()
			{
				return raid.efficiency();
			}

			public double idealSetupDamage()
			{
				final List<Fight> fights = new ArrayList<>();
				for (Encounter room : raid.getEncounters())
				{
					fights.addAll(room.getFights());
				}
				return idealSetup(fights);
			}

			public double boostShare()
			{
				return raid.boostShare();
			}

			public double boostCostShare()
			{
				return raid.boostCostShare();
			}

			public double switchCostShare()
			{
				return raid.switchCostShare();
			}

			public int attacksMade()
			{
				return raid.getAttacksMade();
			}

			public int attacksPrayed()
			{
				return raid.getAttacksPrayed();
			}

			public int attacksSwitched()
			{
				return raid.getAttacksSwitched();
			}

			public int attacksDrained()
			{
				return raid.getAttacksDrained();
			}

			public int damageTaken()
			{
				return raid.getDamageTaken();
			}

			public int dotTaken()
			{
				return raid.getDotTaken();
			}

			@Override
			public java.util.Map<String, Integer> dotTakenByKind()
			{
				return raid.getDotTakenByKind();
			}

			public int biggestHitTaken()
			{
				return raid.getBiggestHitTaken();
			}

			public int damageTakenUnprotected()
			{
				return raid.getDamageTakenUnprotected();
			}

			public int hits()
			{
				return raid.getHits();
			}

			public double expectedHits()
			{
				return raid.sumExpectedAccuracy();
			}

			public int ticksLostEating()
			{
				return raid.getTicksLostEating();
			}

			@Override
			public int ticksMechanics()
			{
				return raid.getTicksMechanics();
			}

			@Override
			public int ticksStall()
			{
				return raid.getTicksStall();
			}

			public double avoidableEatingTicks()
			{
				return raid.getAvoidableEatingTicks();
			}

			public int damageTakenAvoidable()
			{
				return raid.getDamageTakenAvoidable();
			}

			// T-051: the drains summed; a raid or a trip has many targets, so no single Defence path.
			public double drainValueDamage()
			{
				return raid.getDrainValueDamage();
			}

			public double specLuckDamage()
			{
				return raid.getSpecLuckDamage();
			}

			public double luckSeconds(double damage)
			{
				return raid.luckSeconds(damage);
			}
		};
	}

	/** The loadout's figures against the target, as the plugin works them out. Unknown values are 0 or negative. */
	static final class Loadout
	{
		/** What the figures are for: the weapon, and the spell when one is cast (T-016). Null reads as "Loadout". */
		String attack;
		/** The top of the attack's damage, a bolt's proc or the keris's crit included: what MAX EXCEEDED checks against. */
		int maxHit;
		/**
		 * T-212: the attack's own max, without those (the crossbow's 54 where ruby bolts make the top 100); 0 for unknown,
		 * when the row shows {@link #maxHit}.
		 */
		int ownMaxHit;
		/** T-212: each proc that sets the top, a muted row of its own under the max hit. */
		List<MaxHitProc> procs = Collections.emptyList();
		double accuracy = -1;
		double dps = -1;
		/** Only for a weapon with a special that hits. */
		int specMaxHit;
		/** T-212: the special's own max, without the bolt's proc; 0 for unknown. */
		int specOwnMaxHit;
		/** T-212: the bolt's proc on the special (the Zaryte crossbow's comes with every landed hit). */
		List<MaxHitProc> specProcs = Collections.emptyList();
		double specAccuracy = -1;
		/** What one spec is expected to deal: hit chance times damage, as the plugin books it (Eric, 2026-10-26). */
		double specAverage = -1;
		/** T-030: what the spec deals beyond its own hitsplats on average (Burning barrage's burn); 0 for none. */
		double specExtra = -1;
		/** What {@link #specExtra} is, for its bracket: "burn". */
		String specExtraKind;
		/**
		 * T-073: the monster the figures are against, for the {@code vs} line: the
		 * fight's own target, so the part being fought in a grouped room ("Dusk").
		 * Null with no monster (before any fight, or gone idle): no line.
		 */
		String versus;
		/** The {@code vs} line's colour: the boss's, as the fight overlay's title has it (Eric, 2026-10-28); -1 white. */
		int versusRgb = -1;
	}

	/**
	 * Every figure the rows show, worked out once from the scope (spec section
	 * 3). Seconds are seconds; unknown values are NaN.
	 */
	static final class Numbers
	{
		/** T: the clock, from the first attack. */
		final double clock;
		/** T on the scored fights only (T-023): what luck's seconds and DPS are rates over. */
		final double scoredClock;
		/**
		 * T-029: the share of fights with these same attacks that would have dealt
		 * less, Φ((A − E) / √V) over T-028's variance; NaN when V is unknown.
		 */
		final double percentile;
		/** A: the weapon's damage. */
		final int damage;
		/** E: what the weapon's attacks were expected to deal. */
		final double expected;
		/** O: the player's other damage, thrall and DoT, treated as luck-neutral. */
		final int other;
		/** T* - T: positive when the rolls saved time. */
		final double luck;
		/**
		 * T-134 (Eric, 2026-10-31: "DPS should include thralls as part of your dps", and "All your damage"): the weapon's
		 * damage and the player's other damage (thrall, recoil and vengeance, damage over time) over the scored clock.
		 */
		final double dps;
		/** T-134: the weapon's damage alone over the scored clock, the DPS before T-134 (the tile's sub-line). */
		final double weaponDps;
		/**
		 * T-134: what {@link #dps} is compared with: the expected damage and the same other damage (luck-neutral, so on
		 * both sides, as Luck treats it) over the scored clock; NaN without an expectation.
		 */
		final double expectedDps;
		/** The share of the clock spent attacking or on cooldown: idle ticks count against it, eating doesn't (T-038). */
		final double uptime;
		/** The idle ticks' seconds: off cooldown, no attack, not eating. */
		final double uptimeCost;
		/**
		 * Ticks lost to eating, in seconds (T-038): out of Execution, as the
		 * plugin can't tell eating through chip damage you can't avoid from eating
		 * for damage you could have.
		 */
		final double eatingCost;
		/**
		 * T-080: the idle seconds a boss's mechanic forced (T-074). Out of uptime
		 * and out of the setup's time, as eating is; never a cost.
		 */
		final double mechanicsCost;
		/** T-191: of {@link #mechanicsCost}, the seconds a strategy's stall took, shown as its own part; never a cost. */
		final double stallCost;
		/**
		 * T-043: the eating the avoidable hits cost, in seconds, and its share
		 * kept (1 − avoidable eating ticks ÷ combat ticks); NaN when unknown (a
		 * running fight, no attack rules, an old kill).
		 */
		final double avoidableEatingCost;
		final double avoidableEatingShare;
		/** T-038's Execution, without avoidable eating: what the overlay shows while the fight runs. */
		final double executionLive;
		final double efficiency;
		final double execution;
		/** What the setup (boost, prayer, gear) cost in seconds. */
		final double setupCost;
		/**
		 * T-117: what the setup cost in expected damage, ideal − actual over T-010's
		 * setup sums ({@link Scope#idealSetupDamage()} × (1 − efficiency)); NaN when
		 * unknown. The boost, gear and prayer damage below add up to it.
		 */
		final double setupDamage;
		/** T-117: its parts in expected damage, split as their seconds are; NaN without T-010's split. */
		final double boostDamage;
		final double gearDamage;
		final double prayerDamage;
		/** Whether T-010's split exists for this scope; without it the setup shows as one row. */
		final boolean split;
		/** More than half the attacks were made below base (T-016): the stat boost row says so in words. */
		final boolean drained;
		/**
		 * T-126 (Eric, 2026-10-31, option C): the share of the ideal setup's damage
		 * the boost kept, 1 − {@link #boostDamage} ÷ ideal, like prayer's and gear's.
		 * Before, it was T-016's share of a full boost held, a different kind of
		 * number (a 97% that cost 5 damage). The held share is still each scope's
		 * {@code boostShare()}, which the CSV's boost column and the split's test read.
		 */
		final double boostShare;
		final double boostCost;
		final double prayerShare;
		final double prayerCost;
		final double gearShare;
		final double gearCost;
		/** T + luck: the same play at average luck. */
		final double expectedDuration;

		Numbers(Scope s)
		{
			clock = Math.max(0, s.combatTicks()) * SECONDS_PER_TICK;
			scoredClock = Math.max(0, s.scoredCombatTicks()) * SECONDS_PER_TICK;
			damage = s.damage();
			expected = s.expectedDamage();
			// Recoil and vengeance are the player's too and luck-neutral, like thrall and DoT (T-023); all three on the
			// scored fights only, like the damage and expected damage (T-025).
			other = Math.max(0, s.scoredOtherDamage());

			// Rates over the time the damage and expected damage come from: the scored fights. A room with unscored fights in
			// it (the Sire's respiratory systems, T-020) would otherwise spread the damage gap over time spent elsewhere
			// and overstate luck's seconds, and understate DPS (T-023). The clock in the title stays the whole room's.
			luck = expected <= 0 || expected + other <= 0 || scoredClock <= 0
				? Double.NaN : scoredClock * (damage - expected) / (expected + other);
			weaponDps = scoredClock <= 0 ? Double.NaN : damage / scoredClock;
			dps = scoredClock <= 0 ? Double.NaN : (damage + other) / scoredClock;
			expectedDps = scoredClock <= 0 || expected <= 0 ? Double.NaN : (expected + other) / scoredClock;
			final double p = expected > 0 ? DamageMoments.percentile(damage, expected, s.damageVariance()) : -1;
			percentile = p < 0 ? Double.NaN : p;
			expectedDuration = Double.isNaN(luck) ? Double.NaN : clock + luck;

			// Eating comes out of uptime and gets a line of its own (Eric, 2026-10-27, option C; T-038). The lost share is
			// lost ticks over combat ticks, so the idle ticks' share is the eating ticks' share less of it.
			final double lostShare = s.ticksLostShare();
			final int lost = Math.max(0, s.ticksLost());
			final int eating = Math.min(lost, Math.max(0, s.ticksLostEating()));
			final int idle = lost - eating;
			uptime = lostShare < 0 ? Double.NaN : 1 - (lost == 0 ? lostShare : lostShare * idle / lost);
			uptimeCost = idle * SECONDS_PER_TICK;
			eatingCost = eating * SECONDS_PER_TICK;
			mechanicsCost = Math.max(0, s.ticksMechanics()) * SECONDS_PER_TICK;
			stallCost = Math.min(Math.max(0, s.ticksStall()), Math.max(0, s.ticksMechanics())) * SECONDS_PER_TICK;

			efficiency = s.efficiency();
			final boolean setupKnown = efficiency >= 0;
			executionLive = !setupKnown || Double.isNaN(uptime) ? Double.NaN : uptime * efficiency;
			// T-043: once the fight has ended at a boss with attack rules, the eating its avoidable hits cost counts against
			// Execution again, as a fifth part (Eric, 2026-10-27). The scope's figure is -1 until then, and for no rules.
			final double avoidableTicks = s.avoidableEatingTicks();
			final int ticks = s.combatTicks();
			final boolean avoidableKnown = avoidableTicks >= 0 && ticks > 0;
			avoidableEatingCost = avoidableKnown ? avoidableTicks * SECONDS_PER_TICK : Double.NaN;
			avoidableEatingShare = avoidableKnown ? Math.max(0, 1 - avoidableTicks / ticks) : Double.NaN;
			execution = avoidableKnown ? executionLive * avoidableEatingShare : executionLive;
			// The setup applies to the time you were attacking: neither idle nor eating, nor held off by a boss's mechanic
			// (T-080). The same number as before T-038, when uptime's seconds held the eating too.
			setupCost = setupKnown ? Math.max(0, clock - uptimeCost - eatingCost - mechanicsCost)
				* Math.max(0, 1 - efficiency) : Double.NaN;
			final double ideal = s.idealSetupDamage();
			setupDamage = setupKnown && ideal > 0 ? ideal * Math.max(0, 1 - efficiency) : Double.NaN;

			final int made = s.attacksMade();
			split = setupKnown && s.boostShare() >= 0 && made > 0;
			if (split)
			{
				// The setup's seconds, split in proportion to what T-010 says the missing boost and the missed switches cost;
				// the prayer is what's left. Both costs are parts of the same setup loss, so when they come to more than it the
				// two are scaled down to fit and the prayer gets nothing.
				final double loss = Math.max(0, 1 - efficiency);
				double boost = Math.max(0, s.boostCostShare());
				double gear = Math.max(0, s.switchCostShare());
				if (boost + gear > loss)
				{
					final double scale = boost + gear <= 0 ? 0 : loss / (boost + gear);
					boost *= scale;
					gear *= scale;
				}
				final double prayer = Math.max(0, loss - boost - gear);
				final double perShare = loss <= 0 ? 0 : setupCost / loss;
				boostCost = boost * perShare;
				gearCost = gear * perShare;
				prayerCost = prayer * perShare;
				// T-117: the same split in damage. The shares are of the ideal setup's damage, so share × ideal is the
				// expected damage each cost: T-010's sumBoostCost and sumSwitchCost (scaled to fit as above), and the prayer
				// the rest of ideal − actual.
				final boolean inDamage = !Double.isNaN(setupDamage);
				boostDamage = inDamage ? boost * ideal : Double.NaN;
				gearDamage = inDamage ? gear * ideal : Double.NaN;
				prayerDamage = inDamage ? prayer * ideal : Double.NaN;
				// T-126: the damage kept, as prayer and gear below. The scaled share is exactly boostDamage ÷ ideal.
				boostShare = Math.max(0, 1 - boost);
				// Like gear, the damage the setup kept against what the best prayer you can use would have dealt (Eric,
				// 2026-10-26), not the share of attacks with it up: a weaker prayer (Chivalry with Piety unlocked) counted
				// as none at all. It's the same remainder of the setup loss its seconds are.
				prayerShare = Math.max(0, 1 - prayer);
				// Your gear's damage against the best gear on hand, not the share of attacks with nothing better to switch
				// to (Eric, 2026-10-26): blood fury worn over a torture flagged nearly every attack, so it read 6% while
				// costing 2 s. The seconds beside it were right all along.
				gearShare = Math.max(0, 1 - gear);
				drained = (long) s.attacksDrained() * 2 > made;
			}
			else
			{
				boostCost = gearCost = prayerCost = Double.NaN;
				boostDamage = gearDamage = prayerDamage = Double.NaN;
				boostShare = prayerShare = gearShare = Double.NaN;
				drained = false;
			}
		}
	}

	/**
	 * The loadout overlay's rows (T-022): {@code ! Boss data unsure} on top when
	 * the warning applies, as the accuracy is what bad boss data gets wrong, then
	 * the loadout. Nothing at all when none of the figures is known.
	 */
	static List<Row> loadout(Loadout l, boolean warning)
	{
		final List<Row> figures = loadout(l);
		if (figures.isEmpty() || !warning)
		{
			return figures;
		}
		final List<Row> rows = new ArrayList<>(figures.size() + 1);
		rows.add(row(WARNING_TEXT, "", FontRole.BODY, FontRole.BODY, Colour.WARNING, Colour.NEUTRAL));
		rows.addAll(figures);
		return rows;
	}

	/**
	 * The DPS overlay's rows (T-073; T-022's loadout overlay): the attack's name
	 * as a main row of its own, {@code  vs} the monster under it, {@code DPS} as
	 * a main row with max hit and accuracy under it, then a {@code Spec} section
	 * with the special's max hit, accuracy and expected damage (T-077), each only when
	 * known. With no monster (before any fight, or gone idle) the figures that
	 * need one are unknown, so it's the attack's name, max hit and the spec's max
	 * alone. Nothing at all when none of the figures is known.
	 */
	private static List<Row> loadout(Loadout l)
	{
		final List<Row> rows = new ArrayList<>();
		if (l.dps >= 0)
		{
			rows.add(main("DPS", oneDecimal(l.dps)));
		}
		if (l.maxHit > 0)
		{
			rows.add(detail(" max hit", String.valueOf(l.ownMaxHit > 0 ? l.ownMaxHit : l.maxHit), Colour.NEUTRAL));
			rows.addAll(procRows(l.procs));
		}
		if (l.accuracy >= 0)
		{
			rows.add(detail(" accuracy", percent(l.accuracy), Colour.NEUTRAL));
		}
		if (l.specMaxHit > 0)
		{
			// A bold section of its own, like DPS (T-077, Eric 2026-10-29): its max hit, accuracy and expected damage under
			// it. Gone idle there's no target, so the max hit alone.
			rows.add(main(SPEC, ""));
			rows.add(detail(" max hit", String.valueOf(l.specOwnMaxHit > 0 ? l.specOwnMaxHit : l.specMaxHit),
				Colour.NEUTRAL));
			rows.addAll(procRows(l.specProcs));
			if (l.specAccuracy >= 0)
			{
				rows.add(detail(" accuracy", percent(l.specAccuracy), Colour.NEUTRAL));
			}
			if (l.specAverage >= 0)
			{
				rows.add(specExpected(l));
			}
		}
		if (rows.isEmpty())
		{
			return rows;
		}
		// The attack's name on a row of its own (T-073), its figures under it. A name too wide for a saved width is cut.
		final String name = attackLabel(l.attack);
		final String label = name == null ? "Loadout" : name;
		rows.add(0, new Row(label, "", FontRole.EMPHASIS, FontRole.VALUE, Colour.NEUTRAL, Colour.NEUTRAL, label));
		if (l.versus != null && !l.versus.isEmpty())
		{
			// Straight under the attack (Eric, 2026-10-28), so it reads "Bow of Faerdhinen vs The Leviathan".
			final String versus = VERSUS + l.versus;
			// In the boss's colour, as the fight overlay's title (Eric, 2026-10-28).
			rows.add(1, l.versusRgb < 0
				? new Row(versus, "", FontRole.DETAIL, FontRole.DETAIL, Colour.NEUTRAL, Colour.NEUTRAL, versus)
				: new Row(versus, "", FontRole.DETAIL, FontRole.DETAIL, Colour.BOSS, Colour.NEUTRAL, versus, null,
					l.versusRgb));
		}
		return rows;
	}

	/**
	 * T-212: a row per proc under a max hit, both sides muted: {@code  ruby proc 6.6%   100}, or its rule with no target
	 * ({@code 20% hp}). On a box saved narrow the label is cut to the proc's name first ({@code  ruby}), never the number.
	 */
	static List<Row> procRows(List<MaxHitProc> procs)
	{
		if (procs == null || procs.isEmpty())
		{
			return Collections.emptyList();
		}
		final List<Row> rows = new ArrayList<>(procs.size());
		for (MaxHitProc p : procs)
		{
			final String name = " " + p.name;
			final String left = name + (p.name.endsWith("crit") ? " " : " proc ") + p.chanceLabel();
			rows.add(new Row(left, p.hitLabel(), FontRole.DETAIL, FontRole.DETAIL, Colour.MUTED, Colour.MUTED, name));
		}
		return rows;
	}

	/**
	 * T-077: {@code  expected  22.8 dmg}, or {@code 26.0 dmg (8.2 burn)} when the
	 * spec deals extra (T-030). On a box saved too narrow the bracket goes first:
	 * {@code 26.0 dmg}, the total, burn and all.
	 */
	static Row specExpected(Loadout l)
	{
		final double extra = Math.max(0, l.specExtra);
		final String total = oneDecimal(l.specAverage + extra) + DMG;
		final boolean named = extra >= 0.05 && l.specExtraKind != null;
		final String figure = named ? total + " (" + oneDecimal(extra) + " " + l.specExtraKind + ")" : total;
		return new Row(EXPECTED, figure, FontRole.DETAIL, FontRole.DETAIL, Colour.NEUTRAL, Colour.NEUTRAL, null,
			named ? total : null);
	}

	/**
	 * The attack's name as the loadout row and the Damage card show it, without
	 * the item's variant tags: the bracketed lower-case words like {@code (or)},
	 * {@code (i)}, {@code (e)} or {@code (uncharged)} that ornament kits and
	 * charges add. They don't change the attack and widened the panel until the
	 * row wrapped (Eric, 2026-10-26: "Abyssal tentacle (or)"). A cast is named by
	 * its spell alone (T-071), so a kill saved as {@code weapon (Spell)} shows the
	 * spell: only a bracket {@link Spell} knows by name is a spell, so
	 * {@code Bow of faerdhinen (c)} stays a bow. Null when there's no name yet.
	 */
	static String attackLabel(String attack)
	{
		if (attack == null)
		{
			return null;
		}
		final String label = VARIANT_TAG.matcher(attack).replaceAll("").trim();
		final Matcher m = SPELL.matcher(label);
		if (m.matches())
		{
			final Spell spell = Spell.forDisplayName(m.group(1));
			if (spell != null)
			{
				return spell.getDisplayName();
			}
		}
		return label.isEmpty() ? null : label;
	}

	/**
	 * {@code text} cut from the end, with {@link #CUT} added, until it fits
	 * {@code room} by {@code width}; whole when it already fits, empty when not
	 * even the dots do.
	 */
	static String cut(String text, ToIntFunction<String> width, int room)
	{
		if (width.applyAsInt(text) <= room)
		{
			return text;
		}
		for (int end = text.length() - 1; end > 0; end--)
		{
			// Trailing spaces only: a sub-row keeps its indent when cut (" vs Eldric the Fire Qu…").
			final String shorter = text.substring(0, end).stripTrailing() + CUT;
			if (width.applyAsInt(shorter) <= room)
			{
				return shorter;
			}
		}
		return width.applyAsInt(CUT) <= room ? CUT : "";
	}

	/** A name's count at its end, as a run's title has it (T-094): {@code Abyssal demon ×12}. */
	private static final Pattern COUNT_TAIL = Pattern.compile("(.+?)( \u00d7\\d+)");

	/**
	 * {@link #cut}, but a name ending in a count ({@link #TIMES}) keeps it and
	 * cuts the name before it (T-094): {@code Abyssal d… ×12}. Anything else is
	 * cut as before.
	 */
	static String cutKeepingCount(String text, ToIntFunction<String> width, int room)
	{
		final java.util.regex.Matcher m = COUNT_TAIL.matcher(text);
		if (!m.matches() || width.applyAsInt(text) <= room)
		{
			return cut(text, width, room);
		}
		final String tail = m.group(2);
		final String head = cut(m.group(1), width, room - width.applyAsInt(tail));
		return head.isEmpty() ? cut(text, width, room) : head + tail;
	}

	/** Better at +1 s and +2% of the clock, Cost at -1 s and -2%, else neutral. */
	static Colour luckColour(double luck, double clock)
	{
		if (Double.isNaN(luck))
		{
			return Colour.NEUTRAL;
		}
		final double needed = Math.max(MIN_SECONDS, MIN_SHARE_OF_CLOCK * clock);
		if (luck >= needed)
		{
			return Colour.BETTER;
		}
		if (luck <= -needed)
		{
			return Colour.COST;
		}
		return Colour.NEUTRAL;
	}

	/**
	 * A part's figure ({@code NN%} or {@code drained}), then {@code (-N ticks)}
	 * when its cost, given in seconds, rounds to at least a tick: {@code 86%
	 * (-25 ticks)}, {@code 97% (-1 tick)} (T-117; it was {@code (-15 s)}).
	 */
	static String withTicks(String figure, double costSeconds)
	{
		final long ticks = Double.isNaN(costSeconds) ? 0 : ticks(costSeconds);
		return ticks >= 1 ? figure + " (-" + ticksWord(ticks) + ")" : figure;
	}

	/**
	 * T-117: a setup part's figure, then {@code (-N dmg)}, the expected damage
	 * it cost, once that rounds to at least 1: {@code 97% (-45 dmg)}.
	 */
	static String withDamage(String figure, double damage)
	{
		final long d = Double.isNaN(damage) ? 0 : roundHalfAway(damage);
		return d >= 1 ? figure + " (-" + number(d) + DMG + ")" : figure;
	}

	/**
	 * {@code bottom N%} under the middle half, {@code top N%} over it,
	 * {@code average} inside; N is never 0, as a fight can't be luckier than all
	 * of them.
	 */
	static String band(double percentile)
	{
		if (percentile < LOW_QUARTILE)
		{
			return "bottom " + Math.max(1, Math.round(100 * percentile)) + "%";
		}
		if (percentile > HIGH_QUARTILE)
		{
			return "top " + Math.max(1, Math.round(100 * (1 - percentile))) + "%";
		}
		return "average";
	}

	/** Luck's colour from the percentile: Better over the middle half, Cost under it, as " your average" goes (T-029). */
	static Colour percentileBand(double percentile)
	{
		if (percentile > HIGH_QUARTILE)
		{
			return Colour.BETTER;
		}
		return percentile < LOW_QUARTILE ? Colour.COST : Colour.NEUTRAL;
	}

	/**
	 * Seconds saved or lost, in words: {@code 10 s faster}, {@code 14 s slower},
	 * {@code even}. A sign on a time was ambiguous (Eric, 2026-10-26): "+10 s"
	 * read as ten seconds added to the kill, when it meant the rolls saved ten.
	 * Positive is time saved. Rounded half away from zero. Luck and comparisons
	 * with a kill's time stay in seconds (T-117's update, Eric 2026-10-30 10:04);
	 * time spent not attacking is in ticks ({@link #withTicks}).
	 */
	static String fasterOrSlower(double secondsSaved)
	{
		final long r = roundHalfAway(secondsSaved);
		if (r == 0)
		{
			return EVEN;
		}
		return Math.abs(r) + " s " + (r > 0 ? "faster" : "slower");
	}

	/**
	 * T-117: seconds as whole ticks of {@link #SECONDS_PER_TICK}, rounded half
	 * away from zero: 0.3 s is a tick, 0.29 s none. NaN is none.
	 */
	static long ticks(double seconds)
	{
		if (Double.isNaN(seconds))
		{
			return 0;
		}
		// The nearest of a millionth of a tick first, so 3.6 / 0.6 (5.999…) is 6 and 0.3 / 0.6 (0.4999…) is a half.
		final double t = Math.round(seconds / SECONDS_PER_TICK * 1e6) / 1e6;
		return roundHalfAway(t);
	}

	/** {@code 1 tick}, {@code 23 ticks}, {@code 1,500 ticks}. */
	static String ticksWord(long ticks)
	{
		return number(ticks) + (Math.abs(ticks) == 1 ? " tick" : " ticks");
	}

	static long roundHalfAway(double v)
	{
		return v < 0 ? -Math.round(-v) : Math.round(v);
	}

	static String percent(double share)
	{
		return Math.round(share * 100) + "%";
	}

	/**
	 * Execution's or a part's share: rounded, but never up to 100% unless it is
	 * 100%, so a fight that cost something doesn't read as perfect (parts:
	 * Orchestrator, PR #14 review; Execution: Eric, 2026-10-26).
	 */
	static String partPercent(double share)
	{
		if (Double.isNaN(share))
		{
			return UNKNOWN;
		}
		final long p = Math.round(share * 100);
		return (p >= 100 && share < 1 - 1e-9 ? 99 : p) + "%";
	}

	static String oneDecimal(double v)
	{
		return String.format(Locale.ENGLISH, "%.1f", v);
	}

	static String number(long v)
	{
		return QuantityFormatter.formatNumber(v);
	}

	/**
	 * Every clock: whole seconds, {@code m:ss}, {@code h:mm:ss} past an hour,
	 * counted up like a stopwatch. No tenths once the fight ends either (Eric,
	 * 2026-10-26).
	 */
	static String clock(int ticks)
	{
		return hms(Math.max(0, (long) ticks) * 6 / 10);
	}

	/** A time in seconds, e.g. your average: whole seconds, cut down like the clock in the title. */
	static String duration(double seconds)
	{
		return hms((long) Math.floor(Math.max(0, seconds)));
	}

	private static String hms(long seconds)
	{
		final long h = seconds / 3600;
		final long m = seconds % 3600 / 60;
		final long s = seconds % 60;
		return h > 0 ? String.format(Locale.ENGLISH, "%d:%02d:%02d", h, m, s)
			: String.format(Locale.ENGLISH, "%d:%02d", m, s);
	}

	// ---- row shapes ----

	private static Row row(String left, String right, FontRole lf, FontRole rf, Colour lc, Colour rc)
	{
		return new Row(left, right, lf, rf, lc, rc);
	}

	/**
	 * A main row: bold label, regular value (T-073, Eric 2026-10-28; before it
	 * both were bold). Its sub-rows stay in the detail font.
	 */
	private static Row main(String left, String right)
	{
		return row(left, right, FontRole.EMPHASIS, FontRole.VALUE, Colour.NEUTRAL, Colour.NEUTRAL);
	}

	private static Row detail(String left, String right, Colour rightColour)
	{
		return row(left, right, FontRole.DETAIL, FontRole.DETAIL, Colour.NEUTRAL, rightColour);
	}
}
