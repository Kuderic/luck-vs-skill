package com.pvmlogs;

import static com.pvmlogs.PanelSnapshot.*;
import static com.pvmlogs.SidePanelParty.*;
import static com.pvmlogs.SidePanelModel.*;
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
import net.runelite.api.Player;
import net.runelite.client.callback.ClientThread;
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
	/**
	 * T-046: while a fight runs, a snapshot is built and applied at most once every this many ticks (3 s); T-223: and on
	 * the tick an attack of the player's is booked, at most every {@link SidePanelCadence#BOOKING_GAP_TICKS}.
	 */
	static final int UPDATE_TICKS = 5;

	final PvmPerformancePlugin plugin;
	final PvmPerformanceConfig config;
	final ClientThread clientThread;
	final SidePanelFight fightTab;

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

	PvmPerformancePanel(PvmPerformancePlugin plugin)
	{
		this(plugin, instance(plugin, PvmPerformanceConfig.class), instance(plugin, ClientThread.class));
	}

	/** With every dependency given: tests and renders pass nulls and drive {@link #apply} themselves. */
	PvmPerformancePanel(PvmPerformancePlugin plugin, PvmPerformanceConfig config, ClientThread clientThread)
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
		fightTab = new SidePanelFight(new Actions(), icons);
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

	// ---- open and closed ----

	@Override
	public void onActivate()
	{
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
	 * T-223: {@link SidePanelCadence}); T-361: and on the tick after a party
	 * member's update.
	 */
	void onTick()
	{
		ticks++;
		meter();
		if (!active)
		{
			return;
		}
		Fight fight = plugin.getDisplayFight();
		Encounter room = plugin.getDisplayEncounter();
		RaidType raid = plugin.getCurrentRaid();
		boolean pre = fight != null && LoadoutOverlay.isBeforeFirstAttack(fight, room);

		// T-068 part 2 (T-070): over by the overlay's rule, the room's, so an add's or one titan's death isn't the end.
		boolean over = LoadoutOverlay.isOver(fight, room);
		boolean fighting = fight != null && !over && !pre;
		List<Object> shape = Arrays.asList(fight, over, pre, room, raid);
		boolean sameShape = shape.equals(lastShape);
		// T-223: the expected samples, one int a tick: bumped at the splat (resolvePendingSample), when the hit's damage
		// and expected damage are in. Attacks made is bumped at the throw for a projectile or a cast, a tick or two early.
		// T-248: the room's fights', not the trip's (the session totals go in T-245).
		if (cadence.due(ticks, samples(room), dirty, fighting, sameShape))
		{
			cadence.built(ticks);
		}
		// T-361: a member's update builds too. The cadence doesn't count that one, so your bookings' builds come when they did.
		else if (revision == builtRevision)
		{
			return;
		}
		// A running fight's clock changes every tick, so its key always differs: only out of a fight is it worth comparing.
		List<Object> key = fighting && sameShape && !dirty ? null : key(shape, fight, room, pre);
		if (key != null && !dirty && key.equals(lastKey))
		{
			return;
		}
		dirty = false;
		lastKey = key;
		lastShape = shape;
		builtRevision = revision;
		// T-218: the read and its copy here; the build on Swing's thread, off the game's.
		SidePanelModel.Input in = ready(read(fight, room, raid, pre));
		SwingUtilities.invokeLater(() -> apply(new PanelSnapshot(SidePanelModel.fight(in))));
	}

	/**
	 * The table on the screen, read again if anything in it changed: at the end of each tick, and T-361: on the first frame
	 * after a member's update, which comes between two ticks. Client thread.
	 */
	void meter()
	{
		table = table();
		if (table == null && config.overlayParty() && config.overlayPartyAlways())
		{
			// T-331: between fights the last one's, on the switch's side, until your next fight's first attack.
			table = party.view(SidePanelFight.target);
		}
		if (table != null && table.rows.size() < 2)
		{
			// T-331 (Eric, 2026-12-28): alone the row has your name in the game, "you" until it's known.
			Player me = plugin.client.getLocalPlayer();
			table.rows.get(0).name = me == null || me.getName() == null ? YOU_NAME : me.getName();
		}
	}

	/** Everything that can change what the Fight tab shows; a running fight's clock changes it every tick. */
	List<Object> key(List<Object> shape, Fight fight, Encounter room, boolean pre)
	{
		List<Object> key = new ArrayList<>(shape);
		key.add(fight == null ? null : plugin.getStatsWarning(fight));
		key.add(party);
		if (!pre && room != null)
		{
			Scope s = of(room);
			key.addAll(Arrays.asList(s.combatTicks(), s.damage(), s.expectedDamage(), s.dotDamage(), s.attacksMade(),
				s.healed(), room.getFights().size()));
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
	SidePanelModel.Input read(Fight fight, Encounter room, RaidType raid, boolean pre)
	{
		SidePanelModel.Input in = new SidePanelModel.Input();
		if (fight == null)
		{
			return in;
		}
		if (pre)
		{
			in.kind = Kind.PRE_ATTACK;
			in.name = fight.encounterName();
			in.raidType = raid;
			in.maxHp = fight.getMaxHp();
			in.version = version(Collections.singletonList(fight), in.maxHp);
			in.warning = plugin.getStatsWarning(fight);
			return in;
		}
		if (room == null)
		{
			return in;
		}
		in.kind = Kind.ROOM;
		in.party = party;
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

	// ---- T-125: the party, for the table on the screen (T-320) ----

	/** Each member's colour, by the order they were first seen, kept while the board has anyone on it. Client thread. */
	final Map<Long, Integer> partySlots = new java.util.HashMap<>();
	/** The members seen on the scope on show, so one who leaves keeps their row. Client thread. */
	final Map<Long, Member> partySeen = new java.util.LinkedHashMap<>();
	Object partySeenScope;

	/** T-361: the board's count of updates as the table last read it, and as the side panel last built with it. Client thread. */
	long revision;
	long builtRevision;
	/** T-320: the party's table on the screen, as last read; null for none. Client thread, as the overlay is. */
	PartyTab table;
	final LoadoutOverlay.OncePerKey<PartyTab> tables = new LoadoutOverlay.OncePerKey<>();
	/** T-329: the table as last read, for the side panel. T-331: before any fight, your row with no figures, to drag. */
	PartyTab party = new PartyTab("DPS meter", "", Collections.singletonList(
		new PartyRow(YOU_NAME, YOU, null, "", 0, "")));

	/**
	 * T-320, T-326: the DPS meter on the screen, on the switch's side, whether the side panel is open or not, in a party or
	 * alone: from your first attack to 10 seconds after the fight. T-335: outside a raid, leaving the boss (a trip, a death,
	 * a logout, an idle pause) starts the 10 seconds as the fight's end does; the meter is then down until your next attack,
	 * while the side panel's copy is read on, its card being still this fight's. T-329: the side panel's copy is read
	 * whether it's open or the meter is on, and kept as it was at those 10 seconds, so a member's next kill of the same
	 * boss doesn't change it. Asked each tick, and on a frame after an update (T-361); read again only when a member's update
	 * came in, a hit of yours was counted (T-353), the room, its end or the switch changed, or, during the fight, every {@link #UPDATE_TICKS} ticks.
	 */
	PartyTab table()
	{
		Fight fight = plugin.getDisplayFight();
		Encounter room = plugin.getDisplayEncounter();
		PartyBoard board = plugin.getPartyBoard();
		boolean over = LoadoutOverlay.isOver(fight, room);
		// Before the read: an update that comes during it is a later one.
		revision = board.revision();
		if (board.isEmpty())
		{
			partySlots.clear();
		}
		hitpoints = "";
		left = 0;
		if (fight == null || room == null || LoadoutOverlay.isBeforeFirstAttack(fight, room))
		{
			return null;
		}
		long at = fight.getStartMillis() + fight.getAttempts() + samples(room);
		leftAt = System.currentTimeMillis() - (over ? fight.getEndMillis() : plugin.away != null && plugin.away.playerLeft
			&& plugin.raidType == null ? plugin.away.millis : Long.MAX_VALUE) > 10_000 ? at : leftAt;
		for (Fight f : room.getFights())
		{
			if (!over && at != leftAt && EncounterGroup.lootIsTheKill(f.getTargetId()))
			{
				int hp = plugin.health.remaining(f.getTargetIndex(), plugin.tick());
				left = Math.max(0d, hp) / plugin.health.maxHp(f.getTargetIndex());
				hitpoints = hp < 0 ? "" : number(hp) + " hp (" + Math.round(100 * left) + "%)   ";
			}
		}
		if (!over || at != leftAt || room != seenRoom)
		{
			party = tables.get(Arrays.asList(revision, room, over ? 0 : ticks / UPDATE_TICKS, over,
				SidePanelFight.target, samples(room)), () -> table(readParty(fight, room), LoadoutOverlay.versusColour(fight)));
		}
		return config.overlayParty() && at != leftAt ? party : null;
	}

	/**
	 * T-320 (Eric, 2026-12-27): what the boss the title names has left, for the title; empty where not known, and after the
	 * fight. The newest fight on a part of the boss, whichever side of the switch is on show, so it stays through an add.
	 */
	String hitpoints;
	/** The same as a share of all it had, for the bar behind the title; 0 where not known. */
	double left;

	/** The table for this party, or you alone. */
	static PartyTab table(SidePanelParty.Input in, int tint)
	{
		PartyTab t = SidePanelParty.party(in);
		for (int v = 0; v < 3; v++)
		{
			t.view(v).tint = tint;
			t.view(v).rows.sort(java.util.Comparator.comparingDouble(r -> -r.rate));
		}
		return t.view(SidePanelFight.target);
	}

	/** T-320: others' damage in the room on show (boss, adds, all) at two reads 10 ticks or more apart, the older first. */
	int[][] stood;
	Encounter seenRoom;
	/**
	 * T-335: the fight's start plus its attacks made and hits booked (one number for all), ten seconds after its end or
	 * your leaving. Both counts, since a hold in place ends only when your hit lands.
	 */
	long leftAt;
	long seenTick;

	/**
	 * T-125: the party's input. The player's own row is {@link PartyShare#build}'s, the same as what they send; the
	 * members' are the board's, for the room on show (by its name, updated since it started). Client thread.
	 */
	SidePanelParty.Input readParty(Fight fight, Encounter room)
	{
		SidePanelParty.Input in = new SidePanelParty.Input();
		PartyService party = instance(plugin, PartyService.class);
		List<PartyBoard.View> views = plugin.getPartyBoard().view(id ->
		{
			PartyMember m = member(party, id);
			return m == null ? null : m.getDisplayName();
		});
		PartyMember me = member(party, Long.MIN_VALUE);
		long self = me == null ? Long.MIN_VALUE : me.getMemberId();
		List<PartyMember> members = party == null || !party.isInParty() ? null : copy(party.getMembers());
		Set<Long> onBoard = new HashSet<>();
		for (PartyBoard.View v : views)
		{
			onBoard.add(v.memberId);
			partySlots.computeIfAbsent(v.memberId, k -> partySlots.size());
		}
		if (members != null)
		{
			// T-167: the members who haven't shared.
			List<Unshared> all = new ArrayList<>();
			for (PartyMember m : members)
			{
				all.add(new Unshared(m.getMemberId(), m.getDisplayName(), m.getAvatar()));
			}
			in.unshared.addAll(unshared(all, self, onBoard));
		}
		in.seconds = new Numbers(of(room)).clock;
		boolean live = !roomEnded(room, fight);
		in.scope = room.getName();
		// T-209: who of the party was in the fight, for others' split; nobody until the first look, up to 5 ticks in.
		in.inFight = plugin.partyInFight(room);
		if (in.inFight == null)
		{
			in.inFight = Collections.emptySet();
		}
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
			stood = new int[][]{room == seenRoom ? stood[1] : live ? new int[3] : seen, seen};
			seenRoom = room;
			seenTick = ticks;
		}
		// T-326: with no one else in your party, your row alone, whoever else is at the boss.
		in.stood = views.isEmpty() && in.unshared.isEmpty() ? new int[3] : stood[0];
		// The player's own row, as they send it; it has an id of its own: the dev loopback's echo is a member with the
		// player's party id.
		Member you = new Member(YOU_ID, YOU_NAME, true, PartyShare.build(LuckVsSkillUpdate.LIVE, room, null, 0));
		you.avatar = me == null ? null : me.getAvatar();
		in.members.add(you);
		// The party's: the room on show by its name, sent since it started.
		long since = room.getStartMillis();
		Object scopeKey = Arrays.asList(in.scope, since);
		if (!scopeKey.equals(partySeenScope))
		{
			partySeen.clear();
			partySeenScope = scopeKey;
			// T-357: the next fight starts on your own rows.
			fightTab.member = null;
		}
		for (PartyBoard.View v : views)
		{
			Member m = member(v, in.scope, since);
			if (m == null)
			{
				continue;
			}
			m.slot = partySlots.getOrDefault(v.memberId, 0);
			// T-169: the loopback's echo of your own figures: shown, never counted.
			m.echo = echo(v.memberId, v.name, self);
			// T-327: a member on a boss of this name somewhere else has no row: only one seen at this fight.
			if (!PartySeen.hasRow(m.echo, in.inFight, v.memberId))
			{
				continue;
			}
			PartyMember pm = member(party, v.memberId);
			m.avatar = pm == null ? null : pm.getAvatar();
			m.sources = theirs(m.figures);
			in.members.add(m);
			partySeen.put(v.memberId, m);
		}
		// One who left the party with the scope still on show stays, with their last figures.
		for (Member gone : partySeen.values())
		{
			if (!in.members.contains(gone))
			{
				in.members.add(gone);
			}
		}
		return in;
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

	/** T-130 review: PartyService's lookups walk the same list: null on a clash, and the next read has it. */
	PartyMember member(PartyService party, long id)
	{
		try
		{
			return party == null ? null : id == Long.MIN_VALUE ? party.getLocalMember() : party.getMemberById(id);
		}
		catch (ConcurrentModificationException e)
		{
			return null;
		}
	}

	/**
	 * T-357: a member's Damage rows from the attack rows they sent, the whole room's: the message has no style, clock or
	 * split for them. Null from one who sent none, so your own too. Client thread, for the weapons' names.
	 */
	Sources theirs(LuckVsSkillUpdate u)
	{
		if (u.w == null || u.w.isEmpty())
		{
			return null;
		}
		List<Source> rows = new ArrayList<>();
		double all = Math.max(1, u.all());
		for (LuckVsSkillUpdate.Row r : u.w)
		{
			Spell spell = Spell.forVarbit(r.s);
			// PartyShare.rows sums the smallest into one with no item; bare hands have none either.
			rows.add(new Source((spell != null ? spell.getDisplayName() : r.i < 0 ? "Other attacks"
				: plugin.combatCalc.itemLabel(r.i)) + (r.x ? SPEC : ""), "exp " + number(Math.round(r.e)) + DOT + r.a
				+ (r.x ? " spec" : " attack") + (r.a == 1 ? "" : "s"), null, number(r.d), r.d / all, spell == null
				? SECONDARY : MAGIC, r.i, SidePanelIcons.spellSprite(spell)));
		}
		if (u.o > 0)
		{
			rows.add(new Source("Other damage", "no luck either way", null, number(u.o), u.o / all, UNSCORED, -1, -1));
		}
		return new Sources(Text.small(number(u.all()) + DOT + "exp " + number(Math.round(u.e + u.o)), SECONDARY), rows);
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

	/** Shows a snapshot (spec 5.1 step 2). Swing's thread only. */
	void apply(PanelSnapshot snapshot)
	{
		shown = snapshot;
		fightTab.apply(snapshot.fight);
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
}
