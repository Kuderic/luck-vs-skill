package com.pvmlogs;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.HitsplatID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;

/**
 * T-099: rooms with a boss and its adds for the Damage card's Boss · Adds · All switch, each fight played through the
 * plugin's own calls onto one timeline store, as {@link SidePanelTimelineExamples#plan} plays one. Illustrative
 * figures, shaped on Eric's Araxxor kill (2026-10-29: the crossbow on the araxytes, always max hits), the Sire and
 * Zulrah. Shared by {@link SidePanelDamageTargetTest} and {@link SidePanelPictures}.
 */
final class SidePanelTargetExamples
{
	private SidePanelTargetExamples()
	{
	}

	/** One fight in the room: its target and the stretches played on it, in turn. */
	static final class Leg
	{
		final String target;
		final int npcId;
		final int index;
		final SidePanelTimelineExamples.Stretch[] stretches;

		Leg(String target, int npcId, int index, SidePanelTimelineExamples.Stretch... stretches)
		{
			this.target = target;
			this.npcId = npcId;
			this.index = index;
			this.stretches = stretches;
		}
	}

	/** A room and its timelines: its fights in order, each with its own timeline in the one store. */
	static final class Room
	{
		final Encounter room;
		final FightTimeline.Store store;
		/** Whose timelines they are, for its own routing of a splat (T-345). */
		final PvmPerformancePlugin plugin;

		Room(Encounter room, FightTimeline.Store store)
		{
			this.room = room;
			this.plugin = null;
			this.store = store;
		}

		Room(Encounter room, PvmPerformancePlugin plugin)
		{
			this.room = room;
			this.plugin = plugin;
			this.store = plugin.getTimelines();
		}
	}

	/** The legs played one after another on one clock, each a fight of its own. */
	static Room room(String name, Leg... legs)
	{
		final int[] clock = {0};
		final PvmPerformancePlugin plugin = new PvmPerformancePlugin();
		final FightTimeline.Store store = plugin.getTimelines();
		store.setClock(() -> clock[0]);
		final Encounter room = new Encounter(name, null, SidePanelExamples.at(14, 0));
		int t = 0;
		for (Leg leg : legs)
		{
			final Fight f = new Fight(leg.target, leg.npcId, leg.index, 900, SidePanelExamples.at(14, 0) + t * 600L,
				null, 0);
			store.attach(f);
			final FightTimeline line = store.of(f);
			for (SidePanelTimelineExamples.Stretch st : leg.stretches)
			{
				for (int amount : st.damage)
				{
					clock[0] = t;
					f.recordAttackMade();
					ShortForms.describeLatest(line, st.name, st.itemId, null, st.style, t);
					if (st.special)
					{
						ShortForms.markLatestSpecial(line);
					}
					// T-309: a hit that can't miss at Yama's adds is a max hit every time: no spread (Eric's logs: sd 0.0).
					f.recordExpected(st.maxHit, st.accuracy, st.expected, st.accuracy == 1 && name.equals("Yama") ? 0
						: st.expected * st.expected / 3);
					if (amount > 0)
					{
						f.recordDamageDealt(amount, 0L, true);
						line.attributeSplat(Integer.MIN_VALUE);
					}
					for (int k = 1; k < st.speed; k++)
					{
						clock[0] = ++t;
						ShortForms.recordTickSpent(f);
					}
					t++;
				}
				for (int k = 0; k < st.lostAfter; k++)
				{
					t++;
					SidePanelTimelineExamples.idle(f, clock);
				}
			}
			f.end(true, SidePanelExamples.at(14, 0) + t * 600L);
			room.add(f);
		}
		return new Room(room, plugin);
	}

	static SidePanelTimelineExamples.Stretch weapon(String name, int item, FightTimeline.Style style, int speed,
		int[] hits, double expected, int maxHit, double accuracy, int lostAfter)
	{
		return new SidePanelTimelineExamples.Stretch(name, item, style, false, speed, hits, expected, maxHit, accuracy,
			lostAfter);
	}

	/**
	 * Araxxor: the Noxious halberd on him (5 ticks), and the Zaryte crossbow on two Acidic and a Mirrorback araxyte
	 * between, every bolt a max hit on their low Defence.
	 */
	static Room araxxor()
	{
		final int index = 41940;
		return room("Araxxor",
			new Leg("Araxxor", NpcID.ARAXXOR, index, weapon("Noxious halberd", ItemID.NOXIOUS_HALBERD,
				FightTimeline.Style.MELEE, 5, SidePanelTimelineExamples.hits(18, 42, 0, 31, 55, 18, 0, 47), 27.5, 61, 0.62,
				3)),
			new Leg("Acidic Araxyte", NpcID.ARAXXOR_MINION_VENOM, 41950, weapon("Zaryte crossbow", ItemID.ZARYTE_XBOW,
				FightTimeline.Style.RANGED, 5, new int[]{48, 48, 48}, 38, 48, 0.95, 1)),
			new Leg("Acidic Araxyte", NpcID.ARAXXOR_MINION_VENOM, 41951, weapon("Zaryte crossbow", ItemID.ZARYTE_XBOW,
				FightTimeline.Style.RANGED, 5, new int[]{48, 48}, 38, 48, 0.95, 2)),
			new Leg("Araxxor", NpcID.ARAXXOR, index, weapon("Noxious halberd", ItemID.NOXIOUS_HALBERD,
				FightTimeline.Style.MELEE, 5, SidePanelTimelineExamples.hits(16, 38, 51, 0, 29, 44, 0), 27.5, 61, 0.62, 2),
				weapon("Zaryte crossbow", ItemID.ZARYTE_XBOW, FightTimeline.Style.RANGED, 5,
					SidePanelTimelineExamples.hits(4, 33, 0, 41), 24, 52, 0.55, 2)),
			new Leg("Mirrorback Araxyte", NpcID.ARAXXOR_MINION_MIRRORBACK, 41952, weapon("Zaryte crossbow",
				ItemID.ZARYTE_XBOW, FightTimeline.Style.RANGED, 5, new int[]{48, 48, 48}, 38, 48, 0.95, 1)),
			new Leg("Araxxor", NpcID.ARAXXOR, index, weapon("Noxious halberd", ItemID.NOXIOUS_HALBERD,
				FightTimeline.Style.MELEE, 5, SidePanelTimelineExamples.hits(14, 45, 0, 36, 52, 21), 27.5, 61, 0.62, 0)));
	}

	/**
	 * T-345, shaped on Eric's Akkha (2026-12-30): 1,043 dealt of 1,095 expected with a thrall out, whose 50 attacks have 75
	 * of the expected. The hits, and that 72 of the damage is the thrall's, are made up.
	 */
	static Room akkhaWithAThrall()
	{
		final FightTimeline.Style magic = FightTimeline.Style.MAGIC;
		final Room r = room("Akkha", new Leg("Akkha", NpcID.AKKHA_MELEE, 1,
			weapon("Bow of faerdhinen", ItemID.BOW_OF_FAERDHINEN, FightTimeline.Style.RANGED, 4,
				SidePanelTimelineExamples.hits(40, 0, 31, 22, 0, 14, 35, 9, 27, 0, 34), 16.75, 41, 0.8, 0),
			weapon("Bow of faerdhinen", ItemID.BOW_OF_FAERDHINEN, FightTimeline.Style.RANGED, 4,
				new int[]{10, 0, 6, 0}, 16.75, 41, 0.8, 0),
			new SidePanelTimelineExamples.Stretch("Eye of ayak", ItemID.EYE_OF_AYAK, magic, true, 5, new int[]{43, 0}, 23,
				57, 0.8, 0),
			weapon("Eye of ayak", ItemID.EYE_OF_AYAK, magic, 3,
				SidePanelTimelineExamples.hits(18, 0, 19, 9, 27, 0, 15, 8, 17, 17), 237 / 18., 38, 0.7, 0)));
		final Fight f = fights(r).get(0);
		for (int i = 0; i < 50; i++)
		{
			f.thrallAttack(DamageMoments.capped(3, 3));
			thrallHit(r, f, i < 48 ? new int[]{3, 0, 2, 1}[i % 4] : 0);
		}
		return r;
	}

	/** T-346: two melee weapons and a special, with a burn that dealt more than the second weapon. Made up. */
	static Room meleeAndBurn()
	{
		final FightTimeline.Style melee = FightTimeline.Style.MELEE;
		final Room r = room("Vardorvis", new Leg("Vardorvis", NpcID.VARDORVIS, 1,
			weapon("Emberlight", ItemID.EMBERLIGHT, melee, 4, SidePanelTimelineExamples.hits(24, 0, 31, 18, 42, 0, 27), 20, 51,
				0.7, 0),
			new SidePanelTimelineExamples.Stretch("Burning claws", ItemID.BONE_CLAWS, melee, true, 4, new int[]{38, 21}, 31,
				60, 0.8, 0),
			weapon("Soulreaper axe", ItemID.SOULREAPER, melee, 5, SidePanelTimelineExamples.hits(5, 35, 0, 41), 24, 62, 0.7,
				0)));
		fights(r).get(0).recordDotDamage(138, HitsplatID.BURN);
		return r;
	}

	/** T-346: two ranged weapons, venom that dealt more than the second, and poison. Made up. */
	static Room rangedPoisonAndVenom()
	{
		final FightTimeline.Style ranged = FightTimeline.Style.RANGED;
		final Room r = room("Sarachnis", new Leg("Sarachnis", NpcID.SARACHNIS, 1,
			weapon("Toxic blowpipe", ItemID.TOXIC_BLOWPIPE_LOADED, ranged, 2, SidePanelTimelineExamples.hits(32, 0, 14, 21, 9), 10,
				28, 0.8, 0),
			weapon("Bow of faerdhinen", ItemID.BOW_OF_FAERDHINEN, ranged, 4, SidePanelTimelineExamples.hits(6, 22, 0, 17), 14, 38,
				0.8, 0)));
		fights(r).get(0).recordDotDamage(96, HitsplatID.VENOM);
		fights(r).get(0).recordDotDamage(41, HitsplatID.POISON);
		return r;
	}

	/** A thrall's splat on the fight, as the plugin routes it: the fight's damage, and no attack's. */
	static void thrallHit(Room r, Fight f, int amount)
	{
		f.recordDamageDealt(amount, 0L, false);
		r.plugin.attributeForTimeline(f, f.getTargetIndex(), amount);
	}

	/** The Sire: Emberlight on him in his forms, the respiratory systems (not scored) between. */
	static Room sire()
	{
		final SidePanelTimelineExamples.Stretch lungs = weapon("Emberlight", ItemID.EMBERLIGHT,
			FightTimeline.Style.MELEE, 4, new int[]{24, 26}, 20, 46, 0.85, 1);
		return room("Abyssal Sire",
			new Leg("Abyssal Sire", NpcID.ABYSSALSIRE_SIRE_STASIS_AWAKE, 1, weapon("Emberlight", ItemID.EMBERLIGHT,
				FightTimeline.Style.MELEE, 4, SidePanelTimelineExamples.hits(10, 30, 0, 24, 41, 17), 18.2, 46, 0.8, 2)),
			new Leg("Respiratory system", NpcID.ABYSSALSIRE_LUNG, 10, lungs),
			new Leg("Respiratory system", NpcID.ABYSSALSIRE_LUNG, 11, lungs),
			new Leg("Respiratory system", NpcID.ABYSSALSIRE_LUNG, 12, lungs),
			new Leg("Respiratory system", NpcID.ABYSSALSIRE_LUNG, 13, lungs),
			new Leg("Abyssal Sire", NpcID.ABYSSALSIRE_SIRE_PUPPET, 1, weapon("Emberlight", ItemID.EMBERLIGHT,
				FightTimeline.Style.MELEE, 4, SidePanelTimelineExamples.hits(24, 30, 24, 0, 41, 17, 33), 18.2, 46, 0.8, 0)));
	}

	/** Zulrah: the Twisted bow on its green and blue forms, and a snakeling (not scored) swatted between. */
	static Room zulrah()
	{
		return room("Zulrah",
			new Leg("Zulrah", NpcID.SNAKEBOSS_BOSS_RANGED, 3, weapon("Twisted bow", ItemID.TWISTED_BOW,
				FightTimeline.Style.RANGED, 5, SidePanelTimelineExamples.hits(12, 41, 0, 50, 38), 31.5, 58, 0.72, 2)),
			new Leg("Snakeling", NpcID.SNAKEBOSS_MINION_MAGIC, 20, weapon("Twisted bow", ItemID.TWISTED_BOW,
				FightTimeline.Style.RANGED, 5, new int[]{1}, 1, 1, 1, 1)),
			new Leg("Zulrah", NpcID.SNAKEBOSS_BOSS_MAGIC, 3, weapon("Twisted bow", ItemID.TWISTED_BOW,
				FightTimeline.Style.RANGED, 5, SidePanelTimelineExamples.hits(12, 47, 30, 0, 55), 33, 58, 0.74, 0)));
	}

	/**
	 * T-306: an Alchemical Hydra kill shaped on Eric's picture of 2026-12-23: the Dragon hunter crossbow, the Blazing
	 * blowpipe and the blowpipe's specials; {@code third} adds the Bow of faerdhinen. Made-up hits, not a log's.
	 */
	static Room hydra(boolean third)
	{
		final FightTimeline.Style ranged = FightTimeline.Style.RANGED;
		final SidePanelTimelineExamples.Stretch bow = weapon("Bow of faerdhinen", ItemID.BOW_OF_FAERDHINEN, ranged, 4,
			new int[]{28, 0, 31, 25}, 20, 38, 0.75, 0);
		final SidePanelTimelineExamples.Stretch pipe = weapon("Blazing blowpipe", ItemID.TOXIC_BLOWPIPE_ORNAMENT, ranged, 2,
			new int[]{14, 0, 22, 17, 9, 25, 0, 19, 12, 21}, 13, 30, 0.76, 0);
		return room("Alchemical Hydra", new Leg("Alchemical Hydra", NpcID.HYDRABOSS, 5,
			hydraCrossbow(6),
			new SidePanelTimelineExamples.Stretch("Blazing blowpipe", ItemID.TOXIC_BLOWPIPE_ORNAMENT, ranged, true, 2,
				new int[]{38, 24}, 19, 45, 0.76, 0),
			pipe, third ? bow : hydraCrossbow(4)));
	}

	private static SidePanelTimelineExamples.Stretch hydraCrossbow(int attacks)
	{
		return weapon("Dragon hunter crossbow", ItemID.DRAGONHUNTER_XBOW, FightTimeline.Style.RANGED, 5,
			SidePanelTimelineExamples.hits(attacks, 44, 0, 58, 31), 30, 61, 0.74, 0);
	}

	/** The room read as the panel reads a kill: its own view, and each side's of the switch. */
	/**
	 * T-294: a Yama room shaped on Eric's of 2026-12-21 at 1:24 (log {@code pvm-debug-20261221-113003.log}, the room
	 * from [32615]): Dark Demonbane at Yama with a special, about 11 s not attacking while on him, and the Void Flares and
	 * the Judge, certain hits, in 15 s. Not his attacks one by one: the totals the queue's first T-294 note worked out
	 * (Yama 590 expected plus the special's 19 over the time on him; the adds 304 in 15 s; the card's exp 10.9).
	 */
	static Room yama()
	{
		final int demonbane = ItemID.PURGING_STAFF;
		return room("Yama",
			new Leg("Yama", NpcID.YAMA, 1, weapon("Dark Demonbane", demonbane, FightTimeline.Style.MAGIC, 5,
				new int[]{38, 0, 44, 51, 41, 45, 39, 47, 36, 42, 0, 45, 40, 37, 43, 39, 46, 0, 40}, 31.05, 51, 0.82, 0),
				new SidePanelTimelineExamples.Stretch("Purging staff", demonbane, FightTimeline.Style.MAGIC, true, 5,
					new int[]{25}, 19, 39, 0.75, 14)),
			new Leg("Void Flare", NpcID.YAMA_VOIDFLARE, 2, weapon("Dark Demonbane", demonbane, FightTimeline.Style.MAGIC,
				5, new int[]{52, 53}, 60.8, 62, 1, 0)),
			new Leg("Judge of Yama", NpcID.YAMA_JUDGE_OF_YAMA, 3, weapon("Dark Demonbane", demonbane,
				FightTimeline.Style.MAGIC, 5, new int[]{52, 53, 52}, 60.8, 62, 1, 0)));
	}

	static SidePanelModel.Input input(Room r)
	{
		final SidePanelModel.Input in = new SidePanelModel.Input();
		in.zone = SidePanelExamples.ZONE;
		in.kind = SidePanelModel.Kind.ROOM;
		SidePanelModel.fillRoom(in, r.room);
		in.ended = true;
		in.killed = true;
		in.endMillis = SidePanelExamples.at(14, 6);
		in.view = FightTimeline.room(r.room, r.store);
		if (in.bossOnly != null)
		{
			in.bossOnly.view = FightTimeline.room(in.bossOnly.part, r.store);
			in.addsOnly.view = FightTimeline.room(in.addsOnly.part, r.store);
		}
		return in;
	}

	/** An ungrouped boss: the Leviathan's weapons kill, which has no adds. */
	static SidePanelModel.Input ungrouped()
	{
		return SidePanelExamples.leviathanWeapons();
	}

	/** The fights of a room, for tests. */
	static List<Fight> fights(Room r)
	{
		return new ArrayList<>(r.room.getFights());
	}
}
