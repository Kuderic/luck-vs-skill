package com.pvmlogs;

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
	/** T-199, T-205: the keys that say Damage and Party have been opened once on this build. */
	static final String DAMAGE_REOPENED = "damage.reopened";
	static final String PARTY_REOPENED = "party.reopened";

	private final PvmPerformancePlugin plugin;
	private final PvmPerformanceConfig config;
	private final ClientThread clientThread;
	private final SidePanelFight fightTab;
	/** T-176: the party, on the Fight tab. */
	private final SidePanelPartySection partySection;

	// Swing's thread writes these, the client thread reads them.
	private volatile boolean active;
	private volatile boolean dirty = true;
	/** The room/raid switch as the player left it; null until they touch it, so the overlay's setting decides. */
	private volatile Boolean wholeRaid;

	// Client thread only.
	private List<Object> lastKey;
	private List<Object> lastShape;
	private long ticks;
	/** T-223: when the panel builds in a fight: on the player's bookings, else every {@link #UPDATE_TICKS} ticks. */
	private final SidePanelCadence cadence = new SidePanelCadence();
	/** The Damage rows' sums, kept between snapshots so a long fight's build costs what a short one's does (T-046). */
	private final SidePanelWeaponRows weaponRows = new SidePanelWeaponRows();
	/** The boss rules, for version names ("Post-quest"); null in tests. */
	private final MonsterStatsProvider monsterStats;

	// Swing's thread only.
	private PanelSnapshot shown;
	private int restyles;

	/**
	 * T-199, T-205 (Eric: "Damage tab should be open by default", "open party by default when player is in a party"):
	 * Damage and Party open once on this build, even where an earlier one saved them folded; after that their folds are
	 * remembered as usual.
	 */
	static void reopenOnce(SidePanelFold.Folds stored)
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
		final SidePanelIcons icons = icons(plugin);
		// The boss icons' sprites (T-054). Tests and renders give their own, so only a running client's replaces them.
		if (icons != SidePanelIcons.NONE)
		{
			SidePanelBossIcons.setSource(icons);
		}
		setBackground(SidePanelStyle.PANEL);
		setLayout(new BorderLayout());
		// The text settings before anything is built (T-053), so nothing is built twice.
		SidePanelStyle.setText(config != null && config.panelLargerText(), config != null && config.panelSmoothFont());
		final SidePanelFold.Folds stored = configManager == null ? new SidePanelFold.MemoryFolds()
			: new ConfigFolds(configManager);
		reopenOnce(stored);
		// A fold updates at once (T-046): an opened section shows this tick's figures, not those of up to 3 s ago.
		final SidePanelFold.Folds folds = new SidePanelFold.Folds()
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
		final JScrollPane scroll = new JScrollPane(fightTab, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(new EmptyBorder(0, 0, 0, 0));
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		scroll.getViewport().setBackground(SidePanelStyle.PANEL);
		add(scroll, BorderLayout.CENTER);
		// Until the first snapshot arrives: the empty state, so the tab is never blank.
		apply(new PanelSnapshot(SidePanelModel.fight(new SidePanelModel.Input())));
	}

	private static <T> T instance(PvmPerformancePlugin plugin, Class<T> type)
	{
		return plugin == null || plugin.getInjector() == null ? null : plugin.getInjector().getInstance(type);
	}

	/** The next snapshot is built whatever the interval or its key says, as soon as the client thread can (T-046). */
	private void requestUpdate()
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
		if (!active || plugin == null)
		{
			return;
		}
		final Fight fight = plugin.getDisplayFight();
		final Encounter display = plugin.getDisplayEncounter();
		final Raid raid = plugin.getCurrentRaid();
		final boolean whole = raid != null && wholeRaid();
		final Encounter room = display;
		final boolean pre = fight != null && LoadoutOverlay.isBeforeFirstAttack(fight, display);

		// T-068 part 2 (T-070): over by the overlay's rule, the room's, so an add's or one titan's death isn't the end.
		final boolean over = LoadoutOverlay.isOver(fight, display);
		// T-125: the party's board changes whatever the player is doing.
		final PartyBoard board = plugin.getPartyBoard();
		final boolean fighting = fight != null && !over && !pre;
		final List<Object> shape = Arrays.asList(fight, over, pre, room, raid, whole,
			// T-130 review: during your fight, a member's update waits for the next snapshot (every 5 ticks), as your own
			// figures do: members' updates come at their own ticks, so a 4-man party's would build nearly every tick.
			board == null || fighting ? 0L : board.revision(),
			// T-129: joining or leaving a party, or a member coming or going, rebuilds the party's block at once, in or out
			// of a fight. T-167: with each member's picture and name, from the same read. One read of the members a tick:
			// out of a party, none (isInParty is a field).
			partyState());
		final boolean force = dirty;
		final boolean sameShape = shape.equals(lastShape);
		// T-223: the expected samples, one int a tick: bumped at the splat (resolvePendingSample), when the hit's damage
		// and expected damage are in. Attacks made is bumped at the throw for a projectile or a cast, a tick or two early.
		// T-248: the room's fights', not the trip's (the session totals go in T-245).
		if (!cadence.due(ticks, samples(display), force, fighting, sameShape,
			config == null || config.panelLive()))
		{
			return;
		}
		// A running fight's clock changes every tick, so its key always differs: only out of a fight is it worth comparing.
		final List<Object> key = fighting && sameShape && !force ? null : key(shape, fight, room, raid, whole, pre);
		if (key != null && !force && key.equals(lastKey))
		{
			return;
		}
		dirty = false;
		lastKey = key;
		lastShape = shape;
		cadence.built(ticks);
		// T-218: the read and its copy here; the build on Swing's thread, off the game's.
		final SidePanelModel.Input in = SidePanelModel.ready(read(fight, display, room, raid, whole, pre));
		// T-176: the party with the Fight tab, in a party or with the board holding anyone (the dev loopback's echo
		// too); out of one, an empty party, so the party's block goes.
		// A read that clashed with a member coming or going (rare) keeps what's shown, and reads again next tick.
		final SidePanelParty.Input partyIn = partyMembers != null || board != null && !board.isEmpty()
			? readParty(fight, display, room, raid, whole, pre, false)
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

	/** Whether the switch reads Whole raid: the player's last choice, else whether the overlay covers the whole raid. */
	private boolean wholeRaid()
	{
		final Boolean choice = wholeRaid;
		if (choice != null)
		{
			return choice;
		}
		return config != null && config.overlayCovers() == OverlayCovers.RAID;
	}

	/** Everything that can change what the Fight tab shows; a running fight's clock changes it every tick. */
	private List<Object> key(List<Object> shape, Fight fight, Encounter room, Raid raid, boolean whole, boolean pre)
	{
		final List<Object> key = new ArrayList<>(shape);
		key.add(fight == null ? null : plugin.getStatsWarning(fight));
		if (!pre)
		{
			final LedgerRows.Scope s = whole ? LedgerRows.of(raid) : room == null ? null : LedgerRows.of(room);
			if (s != null)
			{
				key.addAll(Arrays.asList(s.combatTicks(), s.damage(), s.expectedDamage(), s.thrallDamage(), s.dotDamage(),
					s.reflectDamage(), s.attacksMade(), s.healed(),
					room == null ? 0 : room.getFights().size(), room == null || whole ? 0 : room.getKills()));
			}
		}
		return key;
	}

	/** T-248: the expected hits booked in the room's fights so far: a new one is a hit of yours landing (T-223). */
	static int samples(Encounter room)
	{
		int n = 0;
		for (Fight f : room == null ? java.util.Collections.<Fight>emptyList() : room.getFights())
		{
			n += f.getExpectedTargetSamples();
		}
		return n;
	}

	/** The plugin's state as the model's input; client thread only. */
	private SidePanelModel.Input read(Fight fight, Encounter display, Encounter room, Raid raid, boolean whole, boolean pre)
	{
		final SidePanelModel.Input in = new SidePanelModel.Input();
		in.wholeRaid = raid == null ? null : whole;
		if (fight == null)
		{
			in.kind = SidePanelModel.Kind.EMPTY;
			return in;
		}
		if (pre)
		{
			in.kind = SidePanelModel.Kind.PRE_ATTACK;
			in.name = fight.encounterName();
			in.raidType = raid == null ? null : raid.getType();
			in.maxHp = fight.getMaxHp();
			in.version = version(java.util.Collections.singletonList(fight), in.maxHp);
			in.warning = plugin.getStatsWarning(fight);
			return in;
		}
		if (whole)
		{
			in.kind = SidePanelModel.Kind.RAID;
			SidePanelModel.fillRaid(in, raid);
			charts(in, raid, FightTimeline.raid(raid, plugin.getTimelines()));
			// As the overlay's raid view: over when the fight on show and its room are (T-070).
			in.ended = LoadoutOverlay.isOver(fight, display);
			in.warning = plugin.getStatsWarning(fight);
			return in;
		}
		if (room == null)
		{
			in.kind = SidePanelModel.Kind.EMPTY;
			return in;
		}
		in.kind = SidePanelModel.Kind.ROOM;
		SidePanelModel.fillRoom(in, room);
		in.version = version(room.getFights(), in.maxHp);
		charts(in, room, FightTimeline.room(room, plugin.getTimelines()));
		if (in.view != null && in.bossOnly != null)
		{
			// T-099: each side of the Damage card's switch over its own fights' timelines.
			in.bossOnly.view = FightTimeline.room(in.bossOnly.part, plugin.getTimelines());
			in.addsOnly.view = FightTimeline.room(in.addsOnly.part, plugin.getTimelines());
		}
		final boolean current = contains(room, fight);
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
	private void charts(SidePanelModel.Input in, Object scope, FightTimeline.View view)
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
	private static SidePanelIcons icons(PvmPerformancePlugin plugin)
	{
		final net.runelite.client.game.ItemManager items = instance(plugin, net.runelite.client.game.ItemManager.class);
		final net.runelite.client.game.SpriteManager sprites = instance(plugin, net.runelite.client.game.SpriteManager.class);
		if (items == null || sprites == null)
		{
			return SidePanelIcons.NONE;
		}
		return new SidePanelIcons()
		{
			@Override
			public void item(int itemId, java.util.function.Consumer<java.awt.image.BufferedImage> done)
			{
				final net.runelite.client.util.AsyncBufferedImage image = items.getImage(itemId);
				image.onLoaded(() -> SwingUtilities.invokeLater(() -> done.accept(image)));
				done.accept(image);
			}

			@Override
			public void sprite(int spriteId, java.util.function.Consumer<java.awt.image.BufferedImage> done)
			{
				sprites.getSpriteAsync(spriteId, 0, img -> SwingUtilities.invokeLater(() -> done.accept(img)));
			}
		};
	}

	/** The boss version's name for these fights at this full HP, from the boss rules; null where they don't say. */
	private String version(List<Fight> fights, int maxHp)
	{
		return monsterStats == null ? null : SidePanelModel.versionName(monsterStats.rules(), fights, maxHp);
	}

	// ---- T-125: the party (on the Fight tab since T-176) ----

	/** Each member's colour, by the order they were first seen, kept while the board has anyone on it. Client thread. */
	private final java.util.Map<Long, Integer> partySlots = new java.util.HashMap<>();
	/** The members seen on the scope on show, so one who leaves stays as a muted row. Client thread. */
	private final java.util.Map<Long, SidePanelParty.Member> partySeen = new java.util.LinkedHashMap<>();
	private Object partySeenScope;

	/**
	 * T-125: the party's input. The player's own row is {@link PartyShare#build}'s, the same as what they send; the
	 * members' are the board's, for the room on show (by its name, updated since it started) or summed over the raid.
	 * {@code light}: the Fight tab's line only, without attack rows or series. Client thread.
	 */
	/** T-209: the party members in any of these rooms' fights; null when none was fought in a party. */
	private java.util.Set<Long> inFight(List<Encounter> rooms)
	{
		java.util.Set<Long> all = null;
		for (Encounter r : rooms)
		{
			final java.util.Set<Long> seen = plugin.partyInFight(r);
			if (seen != null)
			{
				all = all == null ? new java.util.HashSet<>() : all;
				all.addAll(seen);
			}
		}
		return all;
	}

	private SidePanelParty.Input readParty(Fight fight, Encounter display, Encounter room, Raid raid, boolean whole,
		boolean pre, boolean light)
	{
		final SidePanelParty.Input in = new SidePanelParty.Input();
		final net.runelite.client.party.PartyService party = instance(plugin, net.runelite.client.party.PartyService.class);
		in.inParty = party != null && party.isInParty();
		// T-129, T-130: the party's size, and which party it is.
		in.partySize = in.inParty ? party.getMembers().size() : 0;
		in.partyKey = in.inParty ? party.getPartyId() : 0;
		final PartyBoard board = plugin.getPartyBoard();
		if (board == null)
		{
			return in;
		}
		final List<PartyBoard.View> views = board.view(id ->
		{
			final net.runelite.client.party.PartyMember m = memberById(party, id);
			return m == null ? null : m.getDisplayName();
		});
		in.shared = views.size();
		if (!light && in.inParty && partyMembers != null)
		{
			// T-167: the members who haven't shared, from this tick's read for the party key (no read of its own).
			final java.util.Set<Long> onBoard = new java.util.HashSet<>();
			for (PartyBoard.View v : views)
			{
				onBoard.add(v.memberId);
			}
			final net.runelite.client.party.PartyMember me = localMember(party);
			final List<SidePanelParty.Unshared> all = new ArrayList<>(partyMembers.size());
			for (net.runelite.client.party.PartyMember m : partyMembers)
			{
				all.add(new SidePanelParty.Unshared(m.getMemberId(), m.getDisplayName(), m.getAvatar()));
			}
			in.unshared.addAll(SidePanelParty.unshared(all, me == null ? Long.MIN_VALUE : me.getMemberId(), onBoard));
		}
		if (views.isEmpty())
		{
			partySlots.clear();
		}
		for (PartyBoard.View v : views)
		{
			partySlots.computeIfAbsent(v.memberId, k -> partySlots.size());
		}
		in.wholeRaid = raid == null ? null : whole;
		final boolean raidScope = whole && raid != null;
		if (fight == null || pre && !raidScope || !raidScope && room == null)
		{
			return in;
		}
		final LedgerRows.Numbers n = new LedgerRows.Numbers(raidScope ? LedgerRows.of(raid) : LedgerRows.of(room));
		in.seconds = n.clock;
		in.live = raidScope ? !LoadoutOverlay.isOver(fight, display) : !roomEnded(room, fight);
		final List<Encounter> rooms = raidScope ? raid.getEncounters() : java.util.Collections.singletonList(room);
		in.scope = raidScope ? raid.getName() : room.getName();
		// T-209: who of the party was in the fight, for others' split (and T-208's rows): over the raid, any room of it.
		in.inFight = inFight(rooms);
		// The player's own figures, as they send them.
		final List<LuckVsSkillUpdate> mine = new ArrayList<>();
		for (Encounter e : rooms)
		{
			final boolean running = in.live && e == rooms.get(rooms.size() - 1);
			mine.add(PartyShare.build(running ? LuckVsSkillUpdate.LIVE : LuckVsSkillUpdate.ROOM_END, e, light
				? java.util.Collections.<FightTimeline.Attack>emptyList() : FightTimeline.room(e, plugin.getTimelines()).attacks,
				0));
			for (Fight f : e.getFights())
			{
				in.othersDamage += f.getOthersDamage();
			}
		}
		// The player's own row has an id of its own: the dev loopback's echo is a member with the player's party id.
		final SidePanelParty.Member you = new SidePanelParty.Member(SidePanelParty.YOU_ID, SidePanelParty.YOU_NAME, true,
			raidScope ? SidePanelParty.sum(mine) : mine.get(0));
		final net.runelite.client.party.PartyMember me = localMember(party);
		you.avatar = me == null ? null : me.getAvatar();
		in.members.add(you);
		// The party's: the room on show by its name, sent since it started; or their raid's rooms summed.
		final long since = rooms.get(0).getStartMillis();
		final Object scopeKey = Arrays.asList(in.scope, since, raidScope);
		if (!scopeKey.equals(partySeenScope))
		{
			partySeen.clear();
			partySeenScope = scopeKey;
		}
		final java.util.Set<Long> present = new java.util.HashSet<>();
		for (PartyBoard.View v : views)
		{
			final SidePanelParty.Member m = member(v, raidScope, in.scope, since);
			if (m == null)
			{
				continue;
			}
			m.slot = partySlots.getOrDefault(v.memberId, 0);
			// T-169: the loopback's echo of your own figures: shown, never counted.
			m.echo = SidePanelParty.echo(v.memberId, v.name, me == null ? Long.MIN_VALUE : me.getMemberId());
			final net.runelite.client.party.PartyMember pm = memberById(party, v.memberId);
			m.avatar = pm == null ? null : pm.getAvatar();
			in.members.add(m);
			present.add(v.memberId);
			partySeen.put(v.memberId, m);
		}
		// One who left the party with the scope still on show stays, muted, with their last figures.
		for (SidePanelParty.Member gone : partySeen.values())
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
	private List<net.runelite.client.party.PartyMember> partyMembers;
	/** T-176: this tick's read of the members clashed with one coming or going: the party's block stays as it was. */
	private boolean partyClashed;

	/**
	 * T-129: whether the player is in a party, which, and its members, as they stand; two reads of PartyService. T-167:
	 * with each member's picture and name, so one arriving later rebuilds the tab, and the members kept for its list.
	 */
	private List<Object> partyState()
	{
		partyMembers = null;
		partyClashed = false;
		final net.runelite.client.party.PartyService party = instance(plugin, net.runelite.client.party.PartyService.class);
		if (party == null || !party.isInParty())
		{
			return partyState(false, 0, java.util.Collections.<Long>emptyList());
		}
		final List<net.runelite.client.party.PartyMember> members = copy(party.getMembers());
		if (members == null)
		{
			// A member came or went mid-read: a change, so the tab builds now and reads them again next tick.
			partyClashed = true;
			return changing();
		}
		partyMembers = members;
		final List<Long> ids = new ArrayList<>(members.size());
		final List<Object> looks = new ArrayList<>(members.size() * 2);
		for (net.runelite.client.party.PartyMember m : members)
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
	static List<Integer> look(java.awt.image.BufferedImage avatar, String name)
	{
		return Arrays.asList(avatar == null ? 0 : System.identityHashCode(avatar), name == null ? 0 : name.hashCode());
	}

	/** T-167: the party key with each member's {@link #look}, so a picture or name arriving later rebuilds the tab. */
	static List<Object> partyState(boolean inParty, long partyId, List<Long> members, List<Object> looks)
	{
		final List<Object> out = new ArrayList<>(partyState(inParty, partyId, members));
		if (inParty)
		{
			out.add(new ArrayList<>(looks));
		}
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
			final List<T> out = new ArrayList<>(members.size());
			for (T m : members)
			{
				out.add(m);
			}
			return out;
		}
		catch (java.util.ConcurrentModificationException e)
		{
			return null;
		}
	}

	/** T-130 review: PartyService's lookups walk the same list: null on a clash, and the next tick builds again. */
	private net.runelite.client.party.PartyMember memberById(net.runelite.client.party.PartyService party, long id)
	{
		try
		{
			return party == null ? null : party.getMemberById(id);
		}
		catch (java.util.ConcurrentModificationException e)
		{
			dirty = true;
			return null;
		}
	}

	private net.runelite.client.party.PartyMember localMember(net.runelite.client.party.PartyService party)
	{
		try
		{
			return party == null ? null : party.getLocalMember();
		}
		catch (java.util.ConcurrentModificationException e)
		{
			dirty = true;
			return null;
		}
	}

	/** T-130 review: a party key equal to no other, so the tick that hit a member list mid-change builds. */
	static List<Object> changing()
	{
		return java.util.Collections.<Object>singletonList(new Object());
	}

	/** T-129: the party key: whether in one, which, and who's in it; equal while none of those changed. */
	static List<Object> partyState(boolean inParty, long partyId, List<Long> members)
	{
		if (!inParty)
		{
			return java.util.Collections.emptyList();
		}
		final List<Object> out = new ArrayList<>(members.size() + 1);
		out.add(partyId);
		out.addAll(members);
		return out;
	}

	/** T-125: a member's figures for the scope on show; null when they have none for it. */
	private static SidePanelParty.Member member(PartyBoard.View v, boolean raidScope, String scope, long since)
	{
		final LuckVsSkillUpdate figures;
		if (raidScope)
		{
			final List<LuckVsSkillUpdate> rooms = new ArrayList<>(v.raidRooms);
			if (v.live != null && v.live.rn != null)
			{
				rooms.add(v.live);
			}
			figures = rooms.isEmpty() ? null : SidePanelParty.sum(rooms);
		}
		else
		{
			figures = v.updatedMillis < since ? null : v.live != null && scope.equals(v.live.r) ? v.live
				: v.lastRoom != null && scope.equals(v.lastRoom.r) ? v.lastRoom : null;
		}
		return figures == null ? null : new SidePanelParty.Member(v.memberId, v.name, false, figures);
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

	private static boolean contains(Encounter room, Fight fight)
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
		final PanelSnapshot.FightTab fight = snapshot.fight != null ? snapshot.fight : shown == null ? null : shown.fight;
		shown = new PanelSnapshot(fight, null, snapshot.party);
		final PanelSnapshot.KillCard card = fight == null ? null : fight.card;
		partySection.setYours(card == null || !card.live ? null : card.dps, card == null || !card.live ? null
			: card.expDps);
		partySection.apply(snapshot.party);
		if (fight != null)
		{
			fightTab.apply(fight);
		}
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
	private final class Actions implements SidePanelFight.Actions
	{
		@Override
		public void saveDebugLog()
		{
			if (plugin != null)
			{
				plugin.saveDebugLog();
			}
		}

		@Override
		public void wholeRaid(boolean whole)
		{
			wholeRaid = whole;
			// A choice made between ticks shows at once rather than on the next tick.
			requestUpdate();
		}
	}

	/** Folded sections, kept in the settings group under hidden keys (spec section 7). */
	private static final class ConfigFolds implements SidePanelFold.Folds
	{
		private final ConfigManager configManager;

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
