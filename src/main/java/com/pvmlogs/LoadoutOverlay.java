package com.pvmlogs;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.ComponentConstants;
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
 * rows are {@link LedgerRows#loadout(LedgerRows.Loadout, boolean)}, drawn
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

	private final PvmPerformancePlugin plugin;
	private final PvmPerformanceConfig config;
	private final Client client;

	// Built once a tick: the figures change only when the gear, the target or the levels do, which the plugin reads a
	// tick at a time, and render runs 50+ times a second.
	private final OncePerKey<Lines> lines = new OncePerKey<>();
	// And drawn from what it drew last time until those lines change (T-047).
	private final OverlayCache drawn = new OverlayCache();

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

	private Dimension draw(Graphics2D graphics)
	{
		if (!config.overlayShowLoadout())
		{
			return null;
		}
		final Fight fight = plugin.getDisplayFight();
		final boolean always = config.overlayAlwaysDps();
		if (!shows(fight, always, config, System.currentTimeMillis()))
		{
			return null;
		}
		final Font font = graphics.getFont();
		final int saved = savedWidth(getPreferredSize());
		final int tick = client.getTickCount();
		final boolean idle = idleView(fight, always, tick, plugin.getLastAttackSeenTick(), config.overlayDpsIdleSeconds());
		final List<Object> key = Arrays.asList(tick, fight, idle, font, saved);
		final Lines built = lines.get(key, () -> lines(graphics,
			LedgerRows.loadout(idle ? idleLoadout(plugin) : loadout(plugin, fight),
				!idle && fight != null && plugin.getStatsWarning(fight) != null), getPreferredSize()));
		if (built == null)
		{
			return null;
		}
		return drawn.draw(graphics, built.look(getPreferredSize()), background(this),
			g -> paint(g, built));
	}

	/** The panel drawn the ordinary way: what {@link OverlayCache} records, or falls back to. */
	private Dimension paint(Graphics2D g, Lines built)
	{
		panelComponent.getChildren().clear();
		panelComponent.getChildren().addAll(built.components);
		panelComponent.setPreferredSize(new Dimension(built.width, 0));
		return super.render(g);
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
		final int ticks = (int) Math.round(idleSeconds / LedgerRows.SECONDS_PER_TICK);
		return tick - lastAttackTick >= ticks;
	}

	/**
	 * The plugin's figures against the fight on show's target, named on the
	 * {@code vs} line. With no fight, the plugin's figures are already worked
	 * out with no monster, and there's no line.
	 */
	static LedgerRows.Loadout loadout(PvmPerformancePlugin plugin, Fight fight)
	{
		final LedgerRows.Loadout l = loadout(plugin);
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
		final int room = BossColours.of(fight.encounterName());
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
	static LedgerRows.Loadout idleLoadout(PvmPerformancePlugin plugin)
	{
		final LedgerRows.Loadout l = new LedgerRows.Loadout();
		l.attack = plugin.getAttackName();
		// The plugin works these out on the tick the overlay goes idle; until it has, the last figures stand in.
		final boolean worked = plugin.getIdleMaxHit() > 0;
		l.maxHit = worked ? plugin.getIdleMaxHit() : plugin.getExpectedMaxHit();
		// T-212: the attack's own max, and each proc with its rule where its hit needs a monster.
		l.ownMaxHit = worked ? plugin.getIdleOwnMaxHit() : plugin.getExpectedOwnMaxHit();
		l.procs = worked ? plugin.getIdleProcs() : plugin.getExpectedProcs();
		if (plugin.getSpecialAttack() != null)
		{
			final boolean spec = plugin.getIdleSpecMaxHit() > 0;
			l.specMaxHit = spec ? plugin.getIdleSpecMaxHit() : plugin.getExpectedSpecMaxHit();
			l.specOwnMaxHit = spec ? plugin.getIdleSpecOwnMaxHit() : plugin.getExpectedSpecOwnMaxHit();
			l.specProcs = spec ? plugin.getIdleSpecProcs() : plugin.getExpectedSpecProcs();
		}
		return l;
	}

	/** The plugin's figures for the loadout against the current target, as the side panel's Loadout card reads them too. */
	static LedgerRows.Loadout loadout(PvmPerformancePlugin plugin)
	{
		final LedgerRows.Loadout l = new LedgerRows.Loadout();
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

	/**
	 * The colour {@code OverlayPanel.render} draws an overlay's background in:
	 * the player's "Overlay color" while the panel keeps RuneLite's standard
	 * colour, which ours always do.
	 */
	static Color background(OverlayPanel overlay)
	{
		final Color own = overlay.getPanelComponent().getBackgroundColor();
		final Color preferred = overlay.getPreferredColor();
		return preferred != null && ComponentConstants.STANDARD_BACKGROUND_COLOR.equals(own) ? preferred : own;
	}

	/** What one build makes: the line components in order, the rows they show, and the panel's width for them. */
	static final class Lines
	{
		final List<LineComponent> components;
		/** The rows as fitted to the width, which is what the box shows. */
		final List<LedgerRows.Row> rows;
		final int width;

		Lines(List<LineComponent> components, List<LedgerRows.Row> rows, int width)
		{
			this.components = Collections.unmodifiableList(components);
			this.rows = Collections.unmodifiableList(rows);
			this.width = width;
		}

		/** Everything about these lines that changes the box's pixels, for {@link OverlayCache}. */
		Object look(Dimension saved)
		{
			return Arrays.asList(rows, width, saved == null ? 0 : saved.width, saved == null ? 0 : saved.height);
		}
	}

	/**
	 * Rows as line components in the player's fonts, and the panel's width for
	 * them, or null for no rows. The DPS box draws through this (T-022).
	 */
	static Lines lines(Graphics2D graphics, List<LedgerRows.Row> rows, Dimension saved)
	{
		if (rows.isEmpty())
		{
			return null;
		}
		final FontRoles fonts = FontRoles.of(graphics.getFont());
		final List<LineComponent> components = new ArrayList<>(rows.size());
		final List<LedgerRows.Row> fitted = new ArrayList<>(rows.size());
		// A width the player dragged the panel to wins over ours (OverlayPanel.render), and a row wider than it wraps
		// onto a second line, so the panel grows taller (Eric, 2026-10-26, "Abyssal tentacle (or)"). The attack's name
		// is shortened to fit instead.
		final int panelWidth = savedWidth(saved);
		int widest = 0;
		for (LedgerRows.Row given : rows)
		{
			final Font left = fonts.get(given.leftFont);
			final Font right = fonts.get(given.rightFont);
			final FontMetrics leftMetrics = graphics.getFontMetrics(left);
			final FontMetrics rightMetrics = graphics.getFontMetrics(right);
			final LedgerRows.Row row = fit(given, t -> leftMetrics.stringWidth(Text.removeTags(t)),
				t -> rightMetrics.stringWidth(Text.removeTags(t)), panelWidth);
			fitted.add(row);
			widest = Math.max(widest, leftMetrics.stringWidth(Text.removeTags(row.left))
				+ rightMetrics.stringWidth(Text.removeTags(row.right)));
			components.add(LineComponent.builder()
				.left(row.drawnLeft())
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
		private boolean held;
		private Object key;
		private V value;
		private int builds;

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
	static LedgerRows.Row fit(LedgerRows.Row row, ToIntFunction<String> leftWidth, ToIntFunction<String> rightWidth,
		int panelWidth)
	{
		// A long figure with a short form (T-029: Luck's band without its seconds) gives way first.
		if (row.shortRight != null)
		{
			final int line = panelWidth - BORDER - MIN_GAP;
			return leftWidth.applyAsInt(row.left) + rightWidth.applyAsInt(row.right) <= line
				? row : row.withRight(row.shortRight);
		}
		return fit(row, leftWidth, rightWidth.applyAsInt(row.right), panelWidth);
	}

	/** {@link #fit(LedgerRows.Row, ToIntFunction, ToIntFunction, int)} for a row with a fixed right side. */
	static LedgerRows.Row fit(LedgerRows.Row row, ToIntFunction<String> leftWidth, int rightWidth, int panelWidth)
	{
		final int room = panelWidth - BORDER - rightWidth - (row.right.isEmpty() ? 0 : MIN_GAP);
		if (row.shortLeft == null || leftWidth.applyAsInt(row.left) <= room)
		{
			return row;
		}
		if (leftWidth.applyAsInt(row.shortLeft) <= room)
		{
			return row.withLeft(row.shortLeft);
		}
		return row.withLeft(LedgerRows.cutKeepingCount(row.shortLeft, leftWidth, room));
	}

	/** The widest row's two sides plus the padding, held to the standard width and the cap. */
	static int width(int widestRow)
	{
		return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, widestRow + PADDING));
	}

	/**
	 * Whether the box has a fight to show (T-022). A finished fight is left up so the kill
	 * can be read, for "Keep last fight up (s)" (T-040; until the next fight at
	 * 0); and "bosses only" hides both off a boss.
	 */
	static boolean onShow(Fight fight, PvmPerformanceConfig config, long now)
	{
		return onShow(fight, config.overlayHoldSeconds(), config.overlayBossesOnly(), isBossFight(fight), now);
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
		final boolean ownRoomUnderway = room != null && isUnderway(room) && containsSame(room, fight);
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

	private static boolean containsSame(Encounter room, Fight fight)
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

		private FontRoles(Font body, Font emphasis, Font detail, Font value)
		{
			this.body = body;
			this.emphasis = emphasis;
			this.detail = detail;
			this.value = value;
		}

		Font get(LedgerRows.FontRole role)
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
			final Font regular = FontManager.getRunescapeFont();
			final Font small = FontManager.getRunescapeSmallFont();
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
}
