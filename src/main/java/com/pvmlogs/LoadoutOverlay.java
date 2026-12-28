package com.pvmlogs;

import static com.pvmlogs.LedgerRows.*;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.util.Text;

/**
 * The DPS overlay (T-073; T-022's loadout overlay, Eric 2026-10-27: "split the
 * weapon dps section of the panel into a new panel"): {@code vs} the monster
 * the figures are for, the attack's name, its expected DPS, then max hit,
 * accuracy and spec. {@code ! Boss data unsure} goes on top when the boss's data
 * is suspect, as the accuracy is what that gets wrong.
 * <p>
 * Shown whenever a fight is on show (before the first attack, during it,
 * and after it for "Keep last fight up"), under the "bosses only" rule. With "Always show DPS
 * overlay" on it stays up whatever those say, against the last monster fought;
 * and once the player has gone "DPS overlay simplifies after (s)" without
 * attacking, it shows only the attack, max hit and spec, worked out with no
 * monster, until the next attack. Before any fight it shows that too.
 * <p>
 * The class keeps its name: RuneLite saves an overlay's place under it. The
 * rows are {@link LedgerRows#loadout(Loadout, boolean)}, drawn
 * through {@link #lines}. The background is never set. T-241: the fight
 * overlay is gone; the rules it shared with this box and the side panel live here.
 */
class LoadoutOverlay extends OverlayPanel
{
	/** RuneLite's standard overlay width; narrower and the rows wrap. */
	static final int MIN_WIDTH = 129;
	/** Past this a long name is better wrapped than allowed to cross the screen. */
	static final int MAX_WIDTH = 400;
	/** The panel's 4 px border each side plus a 12 px gap between the columns. RuneLite's +14 left only 6. */
	static final int PADDING = 20;
	/** PanelComponent's border, both sides together: a line gets the panel's width less this. */
	static final int BORDER = 8;
	/** The least gap a shortened name keeps before the figure beside it. */
	static final int MIN_GAP = 6;

	final PvmPerformancePlugin plugin;
	final PvmPerformanceConfig config;
	final Client client;

	// Built once a tick: the figures change only when the gear, the target or the levels do, which the plugin reads a
	// tick at a time, and render runs 50+ times a second.
	final OncePerKey<Lines> lines = new OncePerKey<>();

	@Inject
	LoadoutOverlay(PvmPerformancePlugin plugin, PvmPerformanceConfig config, Client client)
	{
		this.plugin = plugin;
		this.config = config;
		this.client = client;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		return draw(graphics);
	}

	Dimension draw(Graphics2D graphics)
	{
		if (!config.overlayShowLoadout())
		{
			return null;
		}
		// T-267: a monster that opens no fight (T-239) is the box's target all the same.
		Fight fight = plugin.boxFight();
		boolean always = config.overlayAlwaysDps();
		if (!shows(fight, always, config, System.currentTimeMillis()))
		{
			return null;
		}
		Font font = graphics.getFont();
		int saved = savedWidth(getPreferredSize());
		int tick = client.getTickCount();
		boolean idle = idleView(fight, always, tick, plugin.getLastAttackSeenTick(), config.overlayDpsIdleSeconds());
		PanelSnapshot.PartyTab party = plugin.panel == null ? null : plugin.panel.meter();
		List<Object> key = Arrays.asList(tick, fight, idle, font, saved, party);
		Lines built = lines.get(key, () ->
		{
			List<Row> rows = new ArrayList<>(loadout(idle ? idleLoadout(plugin) : loadout(plugin, fight),
				!idle && fight != null && plugin.getStatsWarning(fight) != null));
			rows.addAll(party(party));
			return lines(graphics, rows, getPreferredSize());
		});
		if (built == null)
		{
			return null;
		}
		// T-248: drawn the ordinary way, as RuneLite's overlays are; T-047's cache of the drawing served the fight
		// overlay's many rows and went with it.
		panelComponent.getChildren().clear();
		panelComponent.getChildren().addAll(built.components);
		panelComponent.setPreferredSize(new Dimension(built.width, 0));
		return super.render(graphics);
	}

	/**
	 * Whether the DPS overlay is up (T-073): always, with "Always show DPS
	 * overlay" on; otherwise when a fight is on show.
	 */
	static boolean shows(Fight fight, boolean always, PvmPerformanceConfig config, long now)
	{
		return always || onShow(fight, config, now);
	}

	/**
	 * Whether the DPS overlay shows its idle rows (T-073): only with "Always
	 * show" on, after a fight, once it has gone idle. Before any fight there's no
	 * monster anyway, and the plugin's figures already have none.
	 */
	static boolean idleView(Fight fight, boolean always, int tick, int lastAttackTick, int idleSeconds)
	{
		return always && fight != null && idle(tick, lastAttackTick, idleSeconds);
	}

	/**
	 * Whether the DPS overlay has gone idle (T-073): {@code idleSeconds} or more
	 * since the player's last attack (60 s is 100 ticks), or no attack seen yet.
	 * 0 never.
	 */
	static boolean idle(int tick, int lastAttackTick, int idleSeconds)
	{
		if (idleSeconds <= 0)
		{
			return false;
		}
		if (lastAttackTick == Integer.MIN_VALUE)
		{
			return true;
		}
		int ticks = (int) Math.round(idleSeconds / SECONDS_PER_TICK);
		return tick - lastAttackTick >= ticks;
	}

	/**
	 * The plugin's figures against the fight on show's target, named on the
	 * {@code vs} line. With no fight, the plugin's figures are already worked
	 * out with no monster, and there's no line.
	 */
	static Loadout loadout(PvmPerformancePlugin plugin, Fight fight)
	{
		Loadout l = loadout(plugin);
		l.versus = versus(fight);
		l.versusRgb = versusColour(fight);
		return l;
	}

	/**
	 * The {@code vs} line's colour (Eric, 2026-10-28): the boss's, as the fight
	 * overlay's title has it. A raid's rooms take the raid's; a boss's part or
	 * add takes its room's (Dusk the Grotesque Guardians'); else the target's
	 * own; -1 (white) for anything that isn't a boss.
	 */
	static int versusColour(Fight fight)
	{
		if (fight == null)
		{
			return -1;
		}
		if (fight.getRaidName() != null)
		{
			return BossColours.of(fight.getRaidName());
		}
		int room = BossColours.of(fight.encounterName());
		return room >= 0 ? room : BossColours.of(fight.getTargetName());
	}

	/**
	 * The monster the figures are for (T-073): the fight's own target, which the
	 * plugin works them out against, so in a grouped room the part being fought
	 * ("Dusk", not "Grotesque Guardians"). Null with no fight.
	 */
	static String versus(Fight fight)
	{
		return fight == null ? null : fight.getTargetName();
	}

	/** Idle (T-073): the attack's name, max hit and the spec's max, all with no monster; nothing that needs one. */
	static Loadout idleLoadout(PvmPerformancePlugin plugin)
	{
		Loadout l = new Loadout();
		l.attack = plugin.getAttackName();
		// The plugin works these out on the tick the overlay goes idle; until it has, the last figures stand in.
		boolean worked = plugin.getIdleMaxHit() > 0;
		l.maxHit = worked ? plugin.getIdleMaxHit() : plugin.getExpectedMaxHit();
		// T-212: the attack's own max, and each proc with its rule where its hit needs a monster.
		l.ownMaxHit = worked ? plugin.getIdleOwnMaxHit() : plugin.getExpectedOwnMaxHit();
		l.procs = worked ? plugin.getIdleProcs() : plugin.getExpectedProcs();
		if (plugin.getSpecialAttack() != null)
		{
			boolean spec = plugin.getIdleSpecMaxHit() > 0;
			l.specMaxHit = spec ? plugin.getIdleSpecMaxHit() : plugin.getExpectedSpecMaxHit();
			l.specOwnMaxHit = spec ? plugin.getIdleSpecOwnMaxHit() : plugin.getExpectedSpecOwnMaxHit();
			l.specProcs = spec ? plugin.getIdleSpecProcs() : plugin.getExpectedSpecProcs();
		}
		return l;
	}

	/** The plugin's figures for the loadout against the current target, as the side panel's Loadout card reads them too. */
	static Loadout loadout(PvmPerformancePlugin plugin)
	{
		Loadout l = new Loadout();
		l.attack = plugin.getAttackName();
		l.maxHit = plugin.getExpectedMaxHit();
		// T-212: the max hit row shows the attack's own; each proc gets a muted row under it.
		l.ownMaxHit = plugin.getExpectedOwnMaxHit();
		l.procs = plugin.getExpectedProcs();
		l.accuracy = plugin.getExpectedAccuracy();
		l.dps = plugin.getExpectedDps();
		if (plugin.getSpecialAttack() != null)
		{
			l.specMaxHit = plugin.getExpectedSpecMaxHit();
			l.specOwnMaxHit = plugin.getExpectedSpecOwnMaxHit();
			l.specProcs = plugin.getExpectedSpecProcs();
			l.specAccuracy = plugin.getExpectedSpecAccuracy();
			// T-159: the gear's figure, not capped at the hp left.
			l.specAverage = plugin.getExpectedSpecAverageShown();
			l.specExtra = plugin.getExpectedSpecExtra();
			// Every extra the plugin counts today is a burn (T-030).
			l.specExtraKind = "burn";
		}
		return l;
	}

	/** What one build makes: the line components in order, the rows they show, and the panel's width for them. */
	static final class Lines
	{
		final List<LineComponent> components;
		/** The rows as fitted to the width, which is what the box shows. */
		final List<Row> rows;
		final int width;

		Lines(List<LineComponent> components, List<Row> rows, int width)
		{
			this.components = Collections.unmodifiableList(components);
			this.rows = Collections.unmodifiableList(rows);
			this.width = width;
		}
	}

	/**
	 * Rows as line components in the player's fonts, and the panel's width for
	 * them, or null for no rows. The DPS box draws through this (T-022).
	 */
	static Lines lines(Graphics2D graphics, List<Row> rows, Dimension saved)
	{
		if (rows.isEmpty())
		{
			return null;
		}
		FontRoles fonts = FontRoles.of(graphics.getFont());
		List<LineComponent> components = new ArrayList<>(rows.size());
		List<Row> fitted = new ArrayList<>(rows.size());
		// A width the player dragged the panel to wins over ours (OverlayPanel.render), and a row wider than it wraps
		// onto a second line, so the panel grows taller (Eric, 2026-10-26, "Abyssal tentacle (or)"). The attack's name
		// is shortened to fit instead.
		int panelWidth = savedWidth(saved);
		int widest = 0;
		for (Row given : rows)
		{
			Font left = fonts.get(given.leftFont);
			Font right = fonts.get(given.rightFont);
			FontMetrics leftMetrics = graphics.getFontMetrics(left);
			FontMetrics rightMetrics = graphics.getFontMetrics(right);
			Row row = fit(given, t -> leftMetrics.stringWidth(Text.removeTags(t)),
				t -> rightMetrics.stringWidth(Text.removeTags(t)), panelWidth);
			fitted.add(row);
			widest = Math.max(widest, leftMetrics.stringWidth(Text.removeTags(row.left))
				+ rightMetrics.stringWidth(Text.removeTags(row.right)));
			components.add(LineComponent.builder()
				.left(row.left)
				.right(row.right)
				.leftFont(left)
				.rightFont(right)
				.leftColor(new Color(row.leftRgb()))
				.rightColor(new Color(row.rightColour.rgb))
				.build());
		}
		return new Lines(components, fitted, width(widest));
	}

	/**
	 * One value, kept until its key changes. The overlay's lines are one: built
	 * on the first frame of a tick, reused by the rest of that tick's frames.
	 */
	static final class OncePerKey<V>
	{
		boolean held;
		Object key;
		V value;
		int builds;

		V get(Object key, Supplier<V> build)
		{
			if (!held || !Objects.equals(key, this.key))
			{
				this.key = key;
				value = build.get();
				held = true;
				builds++;
			}
			return value;
		}

		/** How many times it has built, for tests. */
		int builds()
		{
			return builds;
		}
	}

	/** The width the player saved for the panel, or {@link #MAX_WIDTH} when they haven't resized it. */
	static int savedWidth(Dimension saved)
	{
		return saved == null || saved.width <= 0 ? MAX_WIDTH : saved.width;
	}

	/**
	 * The row as it fits a panel {@code panelWidth} wide. A row with a short
	 * form (the attack's name) that's too wide tries the short form, then cuts it
	 * with "…"; any other row is left to RuneLite, which wraps it.
	 */
	static Row fit(Row row, ToIntFunction<String> leftWidth, ToIntFunction<String> rightWidth,
		int panelWidth)
	{
		// A long figure with a short form (T-029: Luck's band without its seconds) gives way first.
		if (row.shortRight != null)
		{
			int line = panelWidth - BORDER - MIN_GAP;
			return leftWidth.applyAsInt(row.left) + rightWidth.applyAsInt(row.right) <= line
				? row : row.withRight(row.shortRight);
		}
		return fit(row, leftWidth, rightWidth.applyAsInt(row.right), panelWidth);
	}

	/** {@link #fit(Row, ToIntFunction, ToIntFunction, int)} for a row with a fixed right side. */
	static Row fit(Row row, ToIntFunction<String> leftWidth, int rightWidth, int panelWidth)
	{
		int room = panelWidth - BORDER - rightWidth - (row.right.isEmpty() ? 0 : MIN_GAP);
		if (row.shortLeft == null || leftWidth.applyAsInt(row.left) <= room)
		{
			return row;
		}
		if (leftWidth.applyAsInt(row.shortLeft) <= room)
		{
			return row.withLeft(row.shortLeft);
		}
		return row.withLeft(cut(row.shortLeft, leftWidth, room));
	}

	/** The widest row's two sides plus the padding, held to the standard width and the cap. */
	static int width(int widestRow)
	{
		return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, widestRow + PADDING));
	}

	/**
	 * Whether the box has a fight to show (T-022). A finished fight is left up so the kill
	 * can be read, for "DPS overlay idle after (s)" (T-040, T-284; until the next fight at
	 * 0); and "bosses only" hides both off a boss.
	 */
	static boolean onShow(Fight fight, PvmPerformanceConfig config, long now)
	{
		return onShow(fight, config.overlayDpsIdleSeconds(), config.overlayBossesOnly(), isBossFight(fight), now);
	}

	/**
	 * Whether a fight is a boss's for "bosses only": its target is on the boss
	 * list, or its room is (T-027). A boss's adds are in the boss's room but have
	 * names of their own: the Sire's respiratory systems hid both overlays the
	 * moment one was hit (Eric, 2026-10-27).
	 */
	static boolean isBossFight(Fight fight)
	{
		return fight != null && (PvmPerformancePlugin.isBossName(fight.getTargetName())
			|| PvmPerformancePlugin.isBossName(fight.encounterName()));
	}

	/** {@link #onShow(Fight, PvmPerformanceConfig, long)} with the answers read out. */
	static boolean onShow(Fight fight, int holdSeconds, boolean bossesOnly, boolean boss, long now)
	{
		if (fight == null)
		{
			return false;
		}
		// 0 holds it until the next fight takes its place.
		if (fight.isEnded() && holdSeconds > 0 && now - fight.getEndMillis() > holdSeconds * 1000L)
		{
			return false;
		}
		return !bossesOnly || boss;
	}

	/**
	 * Whether the fight on show reads as over (T-070): the fight on show
	 * has ended and so has its room ({@link Encounter#isOver()}). A boss's add or
	 * one titan dying ends its own fight while the room runs on; until the
	 * room's kill, that finished fight reads as running, with the room's figures.
	 * With no room on show, the fight alone decides, as before.
	 */
	static boolean isOver(Fight fight, Encounter room)
	{
		return fight != null && fight.isEnded() && (room == null || room.isOver());
	}

	/**
	 * Whether the fight on show hasn't started in its own room yet, so the
	 * side panel shows its title alone (T-022). Asked of the fight, not
	 * the room on show: until the new room has an attempt, the room on show is
	 * the last one. A fight on a new add in a room already under way is not "before
	 * the first attack", so a room's adds don't blink the panel back to its
	 * title one by one.
	 * <p>
	 * T-213: under way from the first throw known, not its booking ({@link Fight#isThrowKnown}). A fight opened on a
	 * throw's experience showed the title, "no attacks yet", while its bolt flew (Eric's Hydra log, 2026-11-11: START on
	 * 2026, booked on 2028). The title stays for a fight opened by targeting, until the throw.
	 */
	static boolean isBeforeFirstAttack(Fight fight, Encounter room)
	{
		if (fight == null || fight.isEnded())
		{
			return false;
		}
		boolean ownRoomUnderway = room != null && isUnderway(room) && containsSame(room, fight);
		return !ownRoomUnderway;
	}

	/**
	 * T-213: whether the room has begun: an attack booked in it, or a throw known in one of its fights. The plugin shows
	 * the room from then ({@code getDisplayEncounter}), where it waited for the booking.
	 */
	static boolean isUnderway(Encounter room)
	{
		if (room == null)
		{
			return false;
		}
		for (Fight f : room.getFights())
		{
			if (f.isThrowKnown())
			{
				return true;
			}
		}
		return false;
	}

	static boolean containsSame(Encounter room, Fight fight)
	{
		for (Fight f : room.getFights())
		{
			if (f == fight)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The three fonts a row can use, picked from the player's interface font
	 * (spec section 6). Our overlay sits TOP_LEFT, so RuneLite hands render() the
	 * "Interface font" setting, which may be any family at any size.
	 */
	static final class FontRoles
	{
		final Font body;
		final Font emphasis;
		final Font detail;
		/** T-073: a main row's figure, the interface font's regular weight. */
		final Font value;

		FontRoles(Font body, Font emphasis, Font detail, Font value)
		{
			this.body = body;
			this.emphasis = emphasis;
			this.detail = detail;
			this.value = value;
		}

		Font get(FontRole role)
		{
			switch (role)
			{
				case EMPHASIS:
					return emphasis;
				case DETAIL:
					return detail;
				case VALUE:
					return value;
				default:
					return body;
			}
		}

		static FontRoles of(Font body)
		{
			Font regular = FontManager.getRunescapeFont();
			Font small = FontManager.getRunescapeSmallFont();
			if (body.getSize() == 16)
			{
				// Regular and Bold share a family; isBold tells them apart.
				if (body.getFamily().equals(regular.getFamily()))
				{
					// With Bold as the interface font, the figures still read regular beside the bold labels (T-073).
					return body.isBold()
						? new FontRoles(body, body, regular, regular)
						: new FontRoles(body, FontManager.getRunescapeBoldFont(), small, body);
				}
				if (body.getFamily().equals(small.getFamily()))
				{
					return new FontRoles(body, body, body, body);
				}
			}
			return new FontRoles(body, body.deriveFont(Font.BOLD), body, body.deriveFont(Font.PLAIN));
		}
	}

	/** T-077: the DPS overlay's spec section: its head, and its expected damage's label and unit. */
	static final String SPEC = "Spec";

	static final String EXPECTED = " expected";

	/**
	 * The DPS overlay's line naming what its figures are against (T-073), a
	 * sub-row under the attack so the two read together (Eric, 2026-10-28:
	 * "Bow of Faerdhinen vs The Leviathan"): {@code  vs Dusk}.
	 */
	static final String VERSUS = " vs ";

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

		/** The left side's colour as drawn: a boss's own, else its colour role's. */
		int leftRgb()
		{
			return leftRgb >= 0 ? leftRgb : leftColour.rgb;
		}

		@Override
		public boolean equals(Object o)
		{
			if (!(o instanceof Row))
			{
				return false;
			}
			Row r = (Row) o;
			return left.equals(r.left) && right.equals(r.right) && leftFont == r.leftFont && rightFont == r.rightFont
				&& leftColour == r.leftColour && rightColour == r.rightColour && Objects.equals(shortLeft, r.shortLeft)
				&& Objects.equals(shortRight, r.shortRight) && leftRgb == r.leftRgb;
		}

		@Override
		public int hashCode()
		{
			return Objects.hash(left, right, leftFont, rightFont, leftColour, rightColour, shortLeft, shortRight, leftRgb);
		}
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
	 * The loadout overlay's rows (T-022): {@code ! Boss data unsure} on top when
	 * the warning applies, as the accuracy is what bad boss data gets wrong, then
	 * the loadout. Nothing at all when none of the figures is known.
	 */
	static List<Row> loadout(Loadout l, boolean warning)
	{
		List<Row> figures = loadout(l);
		if (figures.isEmpty() || !warning)
		{
			return figures;
		}
		List<Row> rows = new ArrayList<>(figures.size() + 1);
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
	static List<Row> loadout(Loadout l)
	{
		List<Row> rows = new ArrayList<>();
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
		String name = attackLabel(l.attack);
		String label = name == null ? "Loadout" : name;
		rows.add(0, new Row(label, "", FontRole.EMPHASIS, FontRole.VALUE, Colour.NEUTRAL, Colour.NEUTRAL, label));
		if (l.versus != null && !l.versus.isEmpty())
		{
			// Straight under the attack (Eric, 2026-10-28), so it reads "Bow of Faerdhinen vs The Leviathan".
			String versus = VERSUS + l.versus;
			// In the boss's colour, as the fight overlay's title (Eric, 2026-10-28).
			rows.add(1, l.versusRgb < 0
				? new Row(versus, "", FontRole.DETAIL, FontRole.DETAIL, Colour.NEUTRAL, Colour.NEUTRAL, versus)
				: new Row(versus, "", FontRole.DETAIL, FontRole.DETAIL, Colour.BOSS, Colour.NEUTRAL, versus, null,
					l.versusRgb));
		}
		return rows;
	}

	/**
	 * T-318: a line for you and each sharing member of the party, most DPS first: name, DPS, expected DPS. None with
	 * no one else sharing on this fight. A member not running Luck vs Skill has no figures of their own, so no line.
	 */
	static List<Row> party(PanelSnapshot.PartyTab tab)
	{
		List<Row> rows = new ArrayList<>();
		if (tab != null && tab.sharing)
		{
			List<PanelSnapshot.PartyRow> members = new ArrayList<>(tab.rows);
			members.sort(Comparator.comparingDouble(r -> -r.rate));
			for (PanelSnapshot.PartyRow r : members)
			{
				if (!r.others && !r.estimate)
				{
					rows.add(new Row(r.name, r.rateText + " / " + r.expRateText, FontRole.DETAIL, FontRole.DETAIL,
						Colour.NEUTRAL, Colour.NEUTRAL, r.name));
				}
			}
		}
		if (rows.size() < 2)
		{
			return Collections.emptyList();
		}
		// The side panel's switch, by name where the boss has adds.
		rows.add(0, main("Party" + tab.side, "dps / exp"));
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
		List<Row> rows = new ArrayList<>(procs.size());
		for (MaxHitProc p : procs)
		{
			String name = " " + p.name;
			String left = name + (p.name.endsWith("crit") ? " " : " proc ") + p.chanceLabel();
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
		double extra = Math.max(0, l.specExtra);
		String total = oneDecimal(l.specAverage + extra) + " dmg";
		boolean named = extra >= 0.05 && l.specExtraKind != null;
		String figure = named ? total + " (" + oneDecimal(extra) + " " + l.specExtraKind + ")" : total;
		return new Row(EXPECTED, figure, FontRole.DETAIL, FontRole.DETAIL, Colour.NEUTRAL, Colour.NEUTRAL, null,
			named ? total : null);
	}

	static Row row(String left, String right, FontRole lf, FontRole rf, Colour lc, Colour rc)
	{
		return new Row(left, right, lf, rf, lc, rc);
	}

	/**
	 * A main row: bold label, regular value (T-073, Eric 2026-10-28; before it
	 * both were bold). Its sub-rows stay in the detail font.
	 */
	static Row main(String left, String right)
	{
		return row(left, right, FontRole.EMPHASIS, FontRole.VALUE, Colour.NEUTRAL, Colour.NEUTRAL);
	}

	static Row detail(String left, String right, Colour rightColour)
	{
		return row(left, right, FontRole.DETAIL, FontRole.DETAIL, Colour.NEUTRAL, rightColour);
	}
}
