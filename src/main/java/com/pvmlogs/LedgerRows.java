package com.pvmlogs;

import java.util.Locale;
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

	/** An unknown value. U+2014 is in all three RuneScape fonts; arrows and bullets are not. */
	static final String UNKNOWN = "—";
	/** Heads the Ledger in Luck's place, and the loadout overlay, when the boss's data can't be believed. */
	static final String WARNING_TEXT = "! Boss data unsure";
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

		/** 0 where the scope doesn't keep it (the trip). Only ever shown after the fight. */
		int healed();

		int attacksMade();

		/** T-050/T-051: the specials' share of luck in damage, E(realized) - E(averaged); NaN unknown. */
		default double specLuckDamage()
		{
			return Double.NaN;
		}
	}

	/** T-218, T-248: the scope's figures read once, so the panel builds from them on Swing's thread. */
	static Scope frozen(Scope s)
	{
		if (s == null)
		{
			return null;
		}
		final double[] v = {s.combatTicks(), s.scoredCombatTicks(), s.damage(), s.expectedDamage(), s.thrallDamage(),
			s.reflectDamage(), s.scoredOtherDamage(), s.damageVariance(), s.dotDamage(), s.healed(), s.attacksMade(),
			s.specLuckDamage()};
		return new Scope()
		{
			public int combatTicks()
			{
				return (int) v[0];
			}

			public int scoredCombatTicks()
			{
				return (int) v[1];
			}

			public int damage()
			{
				return (int) v[2];
			}

			public double expectedDamage()
			{
				return v[3];
			}

			public int thrallDamage()
			{
				return (int) v[4];
			}

			public int reflectDamage()
			{
				return (int) v[5];
			}

			public int scoredOtherDamage()
			{
				return (int) v[6];
			}

			public double damageVariance()
			{
				return v[7];
			}

			public int dotDamage()
			{
				return (int) v[8];
			}

			public int healed()
			{
				return (int) v[9];
			}

			public int attacksMade()
			{
				return (int) v[10];
			}

			public double specLuckDamage()
			{
				return v[11];
			}
		};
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

			public int healed()
			{
				return room.getHealed();
			}

			public int attacksMade()
			{
				return room.getAttacksMade();
			}

			public double specLuckDamage()
			{
				return room.getSpecLuckDamage();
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

			public int healed()
			{
				return raid.getHealed();
			}

			public int attacksMade()
			{
				return raid.getAttacksMade();
			}

			public double specLuckDamage()
			{
				return raid.getSpecLuckDamage();
			}
		};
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
		/**
		 * T-134: what {@link #dps} is compared with: the expected damage and the same other damage (luck-neutral, so on
		 * both sides, as Luck treats it) over the scored clock; NaN without an expectation.
		 */
		final double expectedDps;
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
			dps = scoredClock <= 0 ? Double.NaN : (damage + other) / scoredClock;
			expectedDps = scoredClock <= 0 || expected <= 0 ? Double.NaN : (expected + other) / scoredClock;
			final double p = expected > 0 ? DamageMoments.percentile(damage, expected, s.damageVariance()) : -1;
			percentile = p < 0 ? Double.NaN : p;
			expectedDuration = Double.isNaN(luck) ? Double.NaN : clock + luck;
		}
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

	static long roundHalfAway(double v)
	{
		return v < 0 ? -Math.round(-v) : Math.round(v);
	}

	static String percent(double share)
	{
		return Math.round(share * 100) + "%";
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

}
