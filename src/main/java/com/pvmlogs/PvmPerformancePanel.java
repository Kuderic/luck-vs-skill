package com.pvmlogs;

import static com.pvmlogs.SidePanelParty.*;
import static com.pvmlogs.SidePanelModel.*;
import static com.pvmlogs.SidePanelFold.*;
import static com.pvmlogs.LedgerRows.*;
import static com.pvmlogs.SidePanelStyle.*;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.PluginPanel;
import java.util.Collections;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import java.util.function.Consumer;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.PartyMember;
import java.util.ConcurrentModificationException;

/**
 * The side panel (T-033, {@code claude/specs/side-panel-design.md}): the Fight tab (T-238: one tab). The plugin calls
 * {@link #onTick()} at the end of every {@code onGameTick}, on the client thread. Only while the panel is open, and
 * only when something on show changed, it reads the plugin into a {@link SidePanelModel.Input}, writes it as a
 * {@link PanelSnapshot} (T-248: there, a few strings; T-218's build thread and copy are gone with what made the build
 * slow) and hands that to Swing's thread, which sets it on the parts it has.
 */
class PvmPerformancePanel extends PluginPanel
{
	/** The settings key prefix a folded section is remembered under (spec section 7). */
	static final String FOLD_KEY = "panelFold.";
	/**
	 * T-046: while a fight runs, a snapshot is built and applied at most once every this many ticks (3 s); T-223: and on
	 * the tick an attack of the player's is booked, at most every {@link SidePanelCadence#BOOKING_GAP_TICKS}.
	 */
	static final int UPDATE_TICKS = 5;

	final PvmPerformancePlugin plugin;
	final PvmPerformanceConfig config;
	final ClientThread clientThread;
	final SidePanelFight fightTab;
	/** T-176: the party, on the Fight tab. */
	final SidePanelPartySection partySection;

	// Swing's thread writes these, the client thread reads them.
	volatile boolean active;
	volatile boolean dirty = true;
	/** The room/raid switch as the player left it; null until they touch it, so the overlay's setting decides. */

	// Client thread only.
	List<Object> lastKey;
	List<Object> lastShape;
	long ticks;
	/** T-223: when the panel builds in a fight: on the player's bookings, else every {@link #UPDATE_TICKS} ticks. */
	final SidePanelCadence cadence = new SidePanelCadence();
	/** The Damage rows' sums, kept between snapshots so a long fight's build costs what a short one's does (T-046). */
	final SidePanelWeaponRows weaponRows = new SidePanelWeaponRows();
	/** The boss rules, for version names ("Post-quest"); null in tests. */
	final MonsterStatsProvider monsterStats;

	// Swing's thread only.
	PanelSnapshot shown;
	int restyles;

	/**
	 * T-199, T-205 (Eric: "Damage tab should be open by default", "open party by default when player is in a party"):
	 * Damage and Party open once on this build, even where an earlier one saved them folded; after that their folds are
	 * remembered as usual.
	 */
	static void reopenOnce(Folds stored)
	{
		for (String id : new String[]{"damage", SidePanelPartySection.PARTY})
		{
			if (!stored.isFolded(id + ".reopened"))
			{
				stored.setFolded(id, false);
				stored.setFolded(id + ".reopened", true);
			}
		}
	}

	PvmPerformancePanel(PvmPerformancePlugin plugin)
	{
		this(plugin, instance(plugin, PvmPerformanceConfig.class), instance(plugin, ConfigManager.class),
			instance(plugin, ClientThread.class));
	}

	/** With every dependency given: tests and renders pass nulls and drive {@link #apply} themselves. */
	PvmPerformancePanel(PvmPerformancePlugin plugin, PvmPerformanceConfig config, ConfigManager configManager,
		ClientThread clientThread)
	{
		super(false);
		this.plugin = plugin;
		this.config = config;
		this.clientThread = clientThread;
		this.monsterStats = instance(plugin, MonsterStatsProvider.class);
		SidePanelIcons icons = icons(plugin);
		// The boss icons' sprites (T-054). Tests and renders give their own, so only a running client's replaces them.
		if (icons != SidePanelIcons.NONE)
		{
			SidePanelBossIcons.setSource(icons);
		}
		setBackground(PANEL);
		setLayout(new BorderLayout());
		// The text settings before anything is built (T-053), so nothing is built twice.
		SidePanelStyle.setText(config != null && config.panelLargerText(), config != null && config.panelSmoothFont());
		Folds stored = configManager == null ? new MemoryFolds()
			: new ConfigFolds(configManager);
		reopenOnce(stored);
		// A fold updates at once (T-046): an opened section shows this tick's figures, not those of up to 3 s ago.
		Folds folds = new Folds()
		{
			@Override
			public boolean isFolded(String id)
			{
				return stored.isFolded(id);
			}

			@Override
			public void setFolded(String id, boolean folded)
			{
				stored.setFolded(id, folded);
				requestUpdate();
			}
		};
		partySection = new SidePanelPartySection(folds);
		fightTab = new SidePanelFight(new Actions(), folds, icons, partySection);
		fightTab.repick = () -> party(shown);
		JScrollPane scroll = new JScrollPane(fightTab, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(new EmptyBorder(0, 0, 0, 0));
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		scroll.getViewport().setBackground(PANEL);
		add(scroll, BorderLayout.CENTER);
		// Until the first snapshot arrives: the empty state, so the tab is never blank.
		apply(new PanelSnapshot(SidePanelModel.fight(new SidePanelModel.Input())));
	}

	static <T> T instance(PvmPerformancePlugin plugin, Class<T> type)
	{
		return plugin == null || plugin.getInjector() == null ? null : plugin.getInjector().getInstance(type);
	}

	/** The next snapshot is built whatever the interval or its key says, as soon as the client thread can (T-046). */
	void requestUpdate()
	{
		dirty = true;
		if (clientThread != null && active)
		{
			clientThread.invokeLater(this::onTick);
		}
	}

	// ---- open and closed ----

	@Override
	public void onActivate()
	{
		// The settings are a panel of their own in RuneLite's sidebar, so a change there is seen when this one opens again.
		if (config != null)
		{
			setText(config.panelLargerText(), config.panelSmoothFont());
		}
		active = true;
		dirty = true;
		// One full snapshot now rather than at the next tick, which never comes on the login screen.
		if (clientThread != null)
		{
			clientThread.invokeLater(this::onTick);
		}
	}

	@Override
	public void onDeactivate()
	{
		active = false;
	}

	// ---- the plugin's calls ----

	/**
	 * The end of {@code onGameTick}, on the client thread (spec 5.1 step 1). Does
	 * nothing while the panel is closed, or when nothing on show changed; while a
	 * fight runs, builds on the tick an attack of the player's is booked, at most
	 * every 3 ticks, and otherwise every {@link #UPDATE_TICKS} ticks (T-046,
	 * T-223: {@link SidePanelCadence}), and with "Update during fights" off not
	 * until its end.
	 */
	void onTick()
	{
		ticks++;
		if (plugin == null)
		{
			return;
		}
		table = table();
		if (!active)
		{
			return;
		}
		Fight fight = plugin.getDisplayFight();
		Encounter display = plugin.getDisplayEncounter();
		Raid raid = plugin.getCurrentRaid();
		Encounter room = display;
		boolean pre = fight != null && LoadoutOverlay.isBeforeFirstAttack(fight, display);

		// T-068 part 2 (T-070): over by the overlay's rule, the room's, so an add's or one titan's death isn't the end.
		boolean over = LoadoutOverlay.isOver(fight, display);
		// T-125: the party's board changes whatever the player is doing.
		PartyBoard board = plugin.getPartyBoard();
		boolean fighting = fight != null && !over && !pre;
		List<Object> shape = Arrays.asList(fight, over, pre, room, raid,
			// T-130 review: during your fight, a member's update waits for the next snapshot (every 5 ticks), as your own
			// figures do: members' updates come at their own ticks, so a 4-man party's would build nearly every tick.
			board == null || fighting ? 0L : board.revision(),
			// T-129: joining or leaving a party, or a member coming or going, rebuilds the party's block at once, in or out
			// of a fight. T-167: with each member's picture and name, from the same read. One read of the members a tick:
			// out of a party, none (isInParty is a field).
			partyState());
		boolean force = dirty;
		boolean sameShape = shape.equals(lastShape);
		// T-223: the expected samples, one int a tick: bumped at the splat (resolvePendingSample), when the hit's damage
		// and expected damage are in. Attacks made is bumped at the throw for a projectile or a cast, a tick or two early.
		// T-248: the room's fights', not the trip's (the session totals go in T-245).
		if (!cadence.due(ticks, samples(display), force, fighting, sameShape,
			config == null || config.panelLive()))
		{
			return;
		}
		// A running fight's clock changes every tick, so its key always differs: only out of a fight is it worth comparing.
		List<Object> key = fighting && sameShape && !force ? null : key(shape, fight, room, pre);
		if (key != null && !force && key.equals(lastKey))
		{
			return;
		}
		dirty = false;
		lastKey = key;
		lastShape = shape;
		cadence.built(ticks);
		// T-218: the read and its copy here; the build on Swing's thread, off the game's.
		SidePanelModel.Input in = ready(read(fight, room, raid, pre));
		// T-176: the party with the Fight tab, in a party or with the board holding anyone (the dev loopback's echo
		// too); out of one, an empty party, so the party's block goes.
		// A read that clashed with a member coming or going (rare) keeps what's shown, and reads again next tick.
		SidePanelParty.Input partyIn = partyMembers != null || board != null && !board.isEmpty()
			? readParty(fight, room, pre)
			: partyClashed ? null : new SidePanelParty.Input();
		SwingUtilities.invokeLater(() -> apply(new PanelSnapshot(SidePanelModel.fight(in), null, partyIn == null ? null
			: SidePanelParty.party(partyIn))));
	}

	/**
	 * Whether this tick builds a snapshot, before its key is compared (T-046). Out of a fight, on a change of what's on
	 * show (a fight starting or ending, a tab), or when forced (opening, a fold): yes. The same fight still running: with
	 * "Update during fights" off, not until it ends; on, every {@link #UPDATE_TICKS} ticks with no booking. T-223's rule
	 * with bookings is {@link SidePanelCadence}'s.
	 */
	static boolean due(boolean force, boolean fighting, boolean sameShape, boolean live, long ticksSinceBuild)
	{
		return SidePanelCadence.due(force, fighting, sameShape, live, ticksSinceBuild, false, ticksSinceBuild, 0);
	}

	/** Everything that can change what the Fight tab shows; a running fight's clock changes it every tick. */
	List<Object> key(List<Object> shape, Fight fight, Encounter room, boolean pre)
	{
		List<Object> key = new ArrayList<>(shape);
		key.add(fight == null ? null : plugin.getStatsWarning(fight));
		if (!pre)
		{
			Scope s = room == null ? null : of(room);
			if (s != null)
			{
				key.addAll(Arrays.asList(s.combatTicks(), s.damage(), s.expectedDamage(), s.dotDamage(),
					s.attacksMade(), s.healed(),
					room == null ? 0 : room.getFights().size()));
			}
		}
		return key;
	}

	/** T-248: the expected hits booked in the room's fights so far: a new one is a hit of yours landing (T-223). */
	static int samples(Encounter room)
	{
		int n = 0;
		for (Fight f : room == null ? Collections.<Fight>emptyList() : room.getFights())
		{
			n += f.getExpectedTargetSamples();
		}
		return n;
	}

	/** The plugin's state as the model's input; client thread only. */
	SidePanelModel.Input read(Fight fight, Encounter room, Raid raid, boolean pre)
	{
		SidePanelModel.Input in = new SidePanelModel.Input();
		if (fight == null)
		{
			in.kind = Kind.EMPTY;
			return in;
		}
		if (pre)
		{
			in.kind = Kind.PRE_ATTACK;
			in.name = fight.encounterName();
			in.raidType = raid == null ? null : raid.getType();
			in.maxHp = fight.getMaxHp();
			in.version = version(Collections.singletonList(fight), in.maxHp);
			in.warning = plugin.getStatsWarning(fight);
			return in;
		}
		if (room == null)
		{
			in.kind = Kind.EMPTY;
			return in;
		}
		in.kind = Kind.ROOM;
		fillRoom(in, room);
		in.version = version(room.getFights(), in.maxHp);
		charts(in, room, FightTimeline.room(room, plugin.getTimelines()));
		if (in.view != null && in.bossOnly != null)
		{
			// T-099: each side of the Damage card's switch over its own fights' timelines.
			in.bossOnly.view = FightTimeline.room(in.bossOnly.part, plugin.getTimelines());
			in.addsOnly.view = FightTimeline.room(in.addsOnly.part, plugin.getTimelines());
		}
		boolean current = contains(room, fight);
		in.ended = roomEnded(room, fight);
		in.killed = in.ended && room.isKilled();
		in.warning = current ? plugin.getStatsWarning(fight) : room.getStatsWarning();
		long end = 0;
		for (Fight f : room.getFights())
		{
			end = Math.max(end, f.getEndMillis());
		}
		in.endMillis = end;
		if (in.killed)
		{
			// T-188: the game's kill count the kill message gave, for the card's corner.
			for (Fight f : room.getFights())
			{
				in.kc = Math.max(in.kc, f.getContext() == null ? 0 : f.getContext().kc);
			}
		}
		return in;
	}

	/** The scope's timeline view for the Damage rows and the card's last attacks (T-036). Client thread. */
	void charts(SidePanelModel.Input in, Object scope, FightTimeline.View view)
	{
		if (view.states.length == 0)
		{
			in.view = null;
			return;
		}
		in.view = view;
		in.weaponRows = weaponRows.rows(Arrays.asList(scope, view.startTick), view);
	}

	/** RuneLite's item images and spell sprites, delivered on Swing's thread; none without a plugin. */
	static SidePanelIcons icons(PvmPerformancePlugin plugin)
	{
		ItemManager items = instance(plugin, ItemManager.class);
		SpriteManager sprites = instance(plugin, SpriteManager.class);
		if (items == null || sprites == null)
		{
			return SidePanelIcons.NONE;
		}
		return new SidePanelIcons()
		{
			@Override
			public void item(int itemId, Consumer<BufferedImage> done)
			{
				net.runelite.client.util.AsyncBufferedImage image = items.getImage(itemId);
				image.onLoaded(() -> SwingUtilities.invokeLater(() -> done.accept(image)));
				done.accept(image);
			}

			@Override
			public void sprite(int spriteId, Consumer<BufferedImage> done)
			{
				sprites.getSpriteAsync(spriteId, 0, img -> SwingUtilities.invokeLater(() -> done.accept(img)));
			}
		};
	}

	/** The boss version's name for these fights at this full HP, from the boss rules; null where they don't say. */
	String version(List<Fight> fights, int maxHp)
	{
		return monsterStats == null ? null : versionName(monsterStats.rules(), fights, maxHp);
	}

	// ---- T-125: the party (on the Fight tab since T-176) ----

	/** Each member's colour, by the order they were first seen, kept while the board has anyone on it. Client thread. */
	final Map<Long, Integer> partySlots = new java.util.HashMap<>();
	/** The members seen on the scope on show, so one who leaves stays as a muted row. Client thread. */
	final Map<Long, Member> partySeen = new java.util.LinkedHashMap<>();
	Object partySeenScope;

	/** T-209: the party members in any of these rooms' fights; null when none was fought in a party. */
	Set<Long> inFight(List<Encounter> rooms)
	{
		Set<Long> all = null;
		for (Encounter r : rooms)
		{
			Set<Long> seen = plugin.partyInFight(r);
			if (seen != null)
			{
				all = all == null ? new HashSet<>() : all;
				all.addAll(seen);
			}
		}
		return all;
	}

	/** T-320: the party's table on the screen, as of this tick; null for none. Client thread, as the overlay is. */
	PanelSnapshot.PartyTab table;
	final LoadoutOverlay.OncePerKey<PanelSnapshot.PartyTab> tables = new LoadoutOverlay.OncePerKey<>();

	/**
	 * T-320: the party's block for the screen, on the switch's side, whether the side panel is open or not: with someone
	 * sharing on this fight, from its first attack to 10 seconds after it. Asked each tick, read again only when a
	 * member's update came in, the room, its end or the switch changed, or, during the fight, every {@link #UPDATE_TICKS}
	 * ticks: your own row moves on with every other member quiet or gone.
	 */
	PanelSnapshot.PartyTab table()
	{
		Fight fight = plugin.getDisplayFight();
		Encounter room = plugin.getDisplayEncounter();
		PartyBoard board = plugin.getPartyBoard();
		boolean over = LoadoutOverlay.isOver(fight, room);
		if (!config.overlayParty() || fight == null || board.isEmpty() || LoadoutOverlay.isBeforeFirstAttack(fight, room)
			|| over && System.currentTimeMillis() - fight.getEndMillis() > 10_000)
		{
			return null;
		}
		hitpoints = "";
		for (Fight f : over ? Collections.<Fight>emptyList() : room.getFights())
		{
			if (EncounterGroup.lootIsTheKill(f.getTargetId()))
			{
				int left = plugin.health.remaining(f.getTargetIndex(), plugin.tick());
				hitpoints = left < 0 ? "" : number(left) + " hp   ";
			}
		}
		return tables.get(Arrays.asList(board.revision(), room, over ? 0 : ticks / UPDATE_TICKS, over,
			SidePanelFight.target), () ->
		{
			partyState();
			return table(readParty(fight, room, false), LoadoutOverlay.versusColour(fight));
		});
	}

	/**
	 * T-320 (Eric, 2026-12-27): what the boss the title names has left, for the title; empty where not known, and after the
	 * fight. The newest fight on a part of the boss, whichever side of the switch is on show, so it stays through an add.
	 */
	String hitpoints;

	/** The table for this party: none with no one else sharing on the fight. */
	static PanelSnapshot.PartyTab table(SidePanelParty.Input in, int tint)
	{
		if (in.members.size() < 2)
		{
			return null;
		}
		PanelSnapshot.PartyTab t = SidePanelParty.party(in).view(SidePanelFight.target);
		t.tint = tint;
		return t;
	}

	/** T-320: others' damage in the room on show (boss, adds, all) at two reads 10 ticks or more apart, the older first. */
	int[][] stood;
	Encounter seenRoom;
	long seenTick;

	/**
	 * T-125: the party's input. The player's own row is {@link PartyShare#build}'s, the same as what they send; the
	 * members' are the board's, for the room on show (by its name, updated since it started) or summed over the raid.
	 * Client thread.
	 */
	SidePanelParty.Input readParty(Fight fight, Encounter room, boolean pre)
	{
		SidePanelParty.Input in = new SidePanelParty.Input();
		PartyService party = instance(plugin, PartyService.class);
		in.inParty = party != null && party.isInParty();
		// T-129, T-130: the party's size, and which party it is.
		in.partySize = in.inParty ? party.getMembers().size() : 0;
		in.partyKey = in.inParty ? party.getPartyId() : 0;
		PartyBoard board = plugin.getPartyBoard();
		if (board == null)
		{
			return in;
		}
		List<PartyBoard.View> views = board.view(id ->
		{
			PartyMember m = member(party, id);
			return m == null ? null : m.getDisplayName();
		});
		in.shared = views.size();
		if (in.inParty && partyMembers != null)
		{
			// T-167: the members who haven't shared, from this tick's read for the party key (no read of its own).
			Set<Long> onBoard = new HashSet<>();
			for (PartyBoard.View v : views)
			{
				onBoard.add(v.memberId);
			}
			PartyMember me = member(party, Long.MIN_VALUE);
			List<Unshared> all = new ArrayList<>(partyMembers.size());
			for (PartyMember m : partyMembers)
			{
				all.add(new Unshared(m.getMemberId(), m.getDisplayName(), m.getAvatar()));
			}
			in.unshared.addAll(unshared(all, me == null ? Long.MIN_VALUE : me.getMemberId(), onBoard));
		}
		if (views.isEmpty())
		{
			partySlots.clear();
		}
		for (PartyBoard.View v : views)
		{
			partySlots.computeIfAbsent(v.memberId, k -> partySlots.size());
		}
		if (fight == null || pre || room == null)
		{
			return in;
		}
		Numbers n = new Numbers(of(room));
		in.seconds = n.clock;
		in.live = !roomEnded(room, fight);
		in.scope = room.getName();
		// T-209: who of the party was in the fight, for others' split (and T-208's rows).
		in.inFight = inFight(Collections.singletonList(room));
		for (Fight f : room.getFights())
		{
			in.othersDamage += f.getOthersDamage();
		}
		// T-294: others' damage and the clock on each side of the switch, split by the fights' targets.
		int[] seen = {0, 0, in.othersDamage};
		Encounter[] parts = SidePanelModel.parts(room);
		if (parts != null)
		{
			in.split = new double[4];
			for (int v = 0; v < 2; v++)
			{
				for (Fight f : parts[v].getFights())
				{
					in.split[2 * v] += f.getOthersDamage();
				}
				in.split[2 * v + 1] = new Numbers(of(parts[v])).clock;
				seen[v] = (int) in.split[2 * v];
			}
		}
		// T-320: others' damage as it was 10 ticks or more ago, so a member's hit not in their figures yet is no one else's. A
		// room first read once it's over has every member's last figures.
		if (room != seenRoom || ticks - seenTick >= 10)
		{
			stood = new int[][]{room == seenRoom ? stood[1] : in.live ? new int[3] : seen, seen};
			seenRoom = room;
			seenTick = ticks;
		}
		in.stood = stood[0];
		// The player's own row, as they send it; it has an id of its own: the dev loopback's echo is a member with the
		// player's party id.
		Member you = new Member(YOU_ID, YOU_NAME, true, PartyShare.build(in.live ? LuckVsSkillUpdate.LIVE
			: LuckVsSkillUpdate.ROOM_END, room, FightTimeline.room(room, plugin.getTimelines()).attacks, 0));
		PartyMember me = member(party, Long.MIN_VALUE);
		you.avatar = me == null ? null : me.getAvatar();
		in.members.add(you);
		// The party's: the room on show by its name, sent since it started.
		long since = room.getStartMillis();
		Object scopeKey = Arrays.asList(in.scope, since);
		if (!scopeKey.equals(partySeenScope))
		{
			partySeen.clear();
			partySeenScope = scopeKey;
		}
		Set<Long> present = new HashSet<>();
		for (PartyBoard.View v : views)
		{
			Member m = member(v, in.scope, since);
			if (m == null)
			{
				continue;
			}
			m.slot = partySlots.getOrDefault(v.memberId, 0);
			// T-169: the loopback's echo of your own figures: shown, never counted.
			m.echo = echo(v.memberId, v.name, me == null ? Long.MIN_VALUE : me.getMemberId());
			PartyMember pm = member(party, v.memberId);
			m.avatar = pm == null ? null : pm.getAvatar();
			in.members.add(m);
			present.add(v.memberId);
			partySeen.put(v.memberId, m);
		}
		// One who left the party with the scope still on show stays, muted, with their last figures.
		for (Member gone : partySeen.values())
		{
			if (!present.contains(gone.id))
			{
				gone.left = true;
				in.members.add(gone);
			}
		}
		return in;
	}

	/**
	 * T-167: the party's members as the last party key read them (the Fight tab's, each tick it shows), for its list of
	 * members who haven't shared; null out of a party, or after a read that clashed. Client thread.
	 */
	List<PartyMember> partyMembers;
	/** T-176: this tick's read of the members clashed with one coming or going: the party's block stays as it was. */
	boolean partyClashed;

	/**
	 * T-129: whether the player is in a party, which, and its members, as they stand; two reads of PartyService. T-167:
	 * with each member's picture and name, so one arriving later rebuilds the tab, and the members kept for its list.
	 */
	List<Object> partyState()
	{
		partyMembers = null;
		partyClashed = false;
		PartyService party = instance(plugin, PartyService.class);
		if (party == null || !party.isInParty())
		{
			return Collections.emptyList();
		}
		List<PartyMember> members = copy(party.getMembers());
		if (members == null)
		{
			// A member came or went mid-read: a change, so the tab builds now and reads them again next tick.
			partyClashed = true;
			return changing();
		}
		partyMembers = members;
		List<Long> ids = new ArrayList<>(members.size());
		List<Object> looks = new ArrayList<>(members.size() * 2);
		for (PartyMember m : members)
		{
			ids.add(m.getMemberId());
			looks.add(look(m.getAvatar(), m.getDisplayName()));
		}
		return partyState(true, party.getPartyId(), ids, looks);
	}

	/**
	 * T-167: a member's picture and name in the party key, without holding either: the picture's identity, the name's
	 * hash (the key is never written anywhere, but a name needn't sit in it).
	 */
	static List<Integer> look(BufferedImage avatar, String name)
	{
		return Arrays.asList(avatar == null ? 0 : System.identityHashCode(avatar), name == null ? 0 : name.hashCode());
	}

	/**
	 * T-129: the party key: whether in one, which, and who's in it; T-167: with each member's {@link #look}, so a picture
	 * or name arriving later rebuilds the tab. Equal while none of those changed.
	 */
	static List<Object> partyState(boolean inParty, long partyId, List<Long> members, List<Object> looks)
	{
		if (!inParty)
		{
			return Collections.emptyList();
		}
		List<Object> out = new ArrayList<>(members.size() + 2);
		out.add(partyId);
		out.addAll(members);
		out.add(new ArrayList<>(looks));
		return out;
	}

	/**
	 * T-130 review: the party's members as they stand, or null when the list changed while it was read. In RuneLite
	 * 1.13.4 {@code getMembers()} is a plain ArrayList, which {@code onUserJoin} and {@code onUserPart} change on OkHttp's
	 * thread (WSClient posts there), so walking it from the client thread can throw.
	 */
	static <T> List<T> copy(List<T> members)
	{
		try
		{
			List<T> out = new ArrayList<>(members.size());
			for (T m : members)
			{
				out.add(m);
			}
			return out;
		}
		catch (ConcurrentModificationException e)
		{
			return null;
		}
	}

	/** T-130 review: PartyService's lookups walk the same list: null on a clash, and the next tick builds again. */
	PartyMember member(PartyService party, long id)
	{
		try
		{
			return party == null ? null : id == Long.MIN_VALUE ? party.getLocalMember() : party.getMemberById(id);
		}
		catch (ConcurrentModificationException e)
		{
			dirty = true;
			return null;
		}
	}

	/** T-130 review: a party key equal to no other, so the tick that hit a member list mid-change builds. */
	static List<Object> changing()
	{
		return Collections.<Object>singletonList(new Object());
	}

	/** T-125: a member's figures for the scope on show; null when they have none for it. */
	static Member member(PartyBoard.View v, String scope, long since)
	{
		LuckVsSkillUpdate figures = v.updatedMillis < since ? null : v.live != null && scope.equals(v.live.r)
			? v.live : v.lastRoom != null && scope.equals(v.lastRoom.r) ? v.lastRoom : null;
		return figures == null ? null : new Member(v.memberId, v.name, false, figures);
	}

	/**
	 * T-068 part 2 (T-067's finding D-3): whether the Fight tab shows the room after its fight. A room other than the
	 * running fight's (one picked from the raid's list) is; the running fight's room is over only by T-070's rule, as
	 * the overlay has it. A dead respiratory system or one titan down ends that fight, not the room: the panel stays
	 * live, and the after-fight cards, "your average" and "luck removed" wait for the boss.
	 */
	static boolean roomEnded(Encounter room, Fight fight)
	{
		return !contains(room, fight) || LoadoutOverlay.isOver(fight, room);
	}

	static boolean contains(Encounter room, Fight fight)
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

	// ---- Swing's thread ----

	/**
	 * The "Larger text" and "Smooth font" settings (T-053), Swing's thread. When they changed: the fonts and line heights
	 * are made once, each tab is built again once from its last snapshot in them, every cached image holding text is
	 * dropped, and the panel is laid out and repainted once. Nothing happens when they're as they were.
	 */
	boolean setText(boolean larger, boolean smooth)
	{
		if (!SidePanelStyle.setText(larger, smooth))
		{
			return false;
		}
		restyles++;
		partySection.restyle();
		fightTab.restyle();
		revalidate();
		repaint();
		return true;
	}

	int restyles()
	{
		return restyles;
	}

	/** Shows a snapshot (spec 5.1 step 2). Swing's thread only. */
	void apply(PanelSnapshot snapshot)
	{
		// T-176: the party first, so the Fight tab places its blocks as this snapshot has them. T-216: your live DPS
		// for your row in the party's meter.
		PanelSnapshot.FightTab fight = snapshot.fight != null ? snapshot.fight : shown == null ? null : shown.fight;
		shown = new PanelSnapshot(fight, null, snapshot.party);
		party(shown);
		if (fight != null)
		{
			fightTab.apply(fight);
		}
	}

	/** The party's block for the snapshot, the switch's side of it (T-294); your live DPS from the card's. */
	void party(PanelSnapshot s)
	{
		PanelSnapshot.KillCard card = s == null || s.fight == null ? null : s.fight.card(SidePanelFight.target);
		partySection.setYours(card == null || !card.live ? null : card.dps, card == null || !card.live ? null
			: card.expDps);
		partySection.apply(s == null ? null : s.party);
	}

	PanelSnapshot shown()
	{
		return shown;
	}

	SidePanelFight fightTab()
	{
		return fightTab;
	}

	/** T-176: the party's blocks on the Fight tab. */
	SidePanelPartySection partySection()
	{
		return partySection;
	}

	/** The buttons' actions, passed on to the plugin. */
	final class Actions implements SidePanelFight.Actions
	{
		@Override
		public void saveDebugLog()
		{
			if (plugin != null)
			{
				plugin.saveDebugLog();
			}
		}
	}

	/** Folded sections, kept in the settings group under hidden keys (spec section 7). */
	static final class ConfigFolds implements Folds
	{
		final ConfigManager configManager;

		ConfigFolds(ConfigManager configManager)
		{
			this.configManager = configManager;
		}

		@Override
		public boolean isFolded(String id)
		{
			return "true".equals(configManager.getConfiguration(PvmPerformanceConfig.GROUP, FOLD_KEY + id));
		}

		@Override
		public void setFolded(String id, boolean folded)
		{
			if (folded)
			{
				configManager.setConfiguration(PvmPerformanceConfig.GROUP, FOLD_KEY + id, "true");
			}
			else
			{
				configManager.unsetConfiguration(PvmPerformanceConfig.GROUP, FOLD_KEY + id);
			}
		}
	}
}
