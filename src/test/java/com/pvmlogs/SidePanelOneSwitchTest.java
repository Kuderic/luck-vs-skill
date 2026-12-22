package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.List;
import net.runelite.client.party.messages.PartyMemberMessage;
import org.junit.After;
import org.junit.Test;

/**
 * T-294 (Eric, 2026-12-21 19:38 to 20:35, of a live Yama fight where the card read {@code Kill DPS 11.5 · exp 10.9} over a
 * Dark Demonbane row of {@code 11.8 dps · exp 10.1}: "The card should follow which is selected: boss only, add, all"):
 * one boss · adds · all switch, on the card, for the card, Party and Damage; the party update carries the boss's and the
 * adds' figures; each view's rate over its own time, with time not attacking counted in boss and all while the room is
 * open.
 */
public class SidePanelOneSwitchTest
{
	private static final int BOSS = 0;
	private static final int ADDS = 1;
	private static final int ALL = 2;

	@After
	public void reset()
	{
		SidePanelFight.useTarget(SidePanelModel.DEFAULT_TARGET);
		SidePanelStyle.setText(false, false);
	}

	private static PanelSnapshot.FightTab tab(SidePanelTargetExamples.Room r)
	{
		return SidePanelModel.fight(SidePanelTargetExamples.input(r));
	}

	// ---- the card follows the switch ----

	/** The queue's first T-294 note worked these out from Eric's log at 1:24; the example is shaped on them. */
	@Test
	public void yamasCardReadsEachViewOnItsOwnTime()
	{
		final PanelSnapshot.FightTab t = tab(SidePanelTargetExamples.yama());
		final PanelSnapshot.KillCard boss = t.card(BOSS);
		assertEquals("Boss", boss.what);
		assertEquals("10.2", boss.dps);
		assertEquals("8.9", boss.expDps);
		final PanelSnapshot.KillCard adds = t.card(ADDS);
		assertEquals("Adds", adds.what);
		assertEquals("17.5", adds.dps);
		assertEquals("20.3", adds.expDps);
		final PanelSnapshot.KillCard all = t.card(ALL);
		assertEquals("Kill", all.what);
		assertEquals("11.5", all.dps);
		assertEquals("10.9", all.expDps);
		assertTrue(all == t.card);
		// The header is the room's on every view: the clock and the kill don't change with the switch.
		assertEquals(all.clock, boss.clock);
		assertEquals(all.boss, adds.boss);
		// Luck is each view's own, and says what it covers.
		assertTrue(boss.luckTip, boss.luckTip.endsWith("Luck, not skill, over the time on the boss."));
		assertTrue(all.luckTip, all.luckTip.endsWith("Luck, not skill, over the whole kill: boss and adds."));
		assertTrue(boss.dpsTip, boss.dpsTip.contains("Per second of the time on the boss, idle time included"));
		// Damage follows as before: the boss's Demonbane row is its time on Yama, 673 damage.
		assertEquals("673", t.damage(BOSS).rows.get(0).damage);
	}

	@Test
	public void aBossWithNoAddsHasOneCardAndNoSwitch()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelTargetExamples.ungrouped());
		assertNull(t.byTarget);
		for (int v = 0; v < 3; v++)
		{
			assertTrue(t.card(v) == t.card);
		}
		assertEquals("Kill", t.card.what);
	}

	@Test
	public void theCardsLabelIsTheViews()
	{
		for (int v = 0; v < 3; v++)
		{
			SidePanelFight.useTarget(v);
			final SidePanelFight view = SidePanelProbe.panel(SidePanelTargetExamples.input(SidePanelTargetExamples.yama()))
				.fightTab();
			SidePanelProbe.draw(view, 1);
			final List<String> drawn = SidePanelProbe.drawn(view);
			assertTrue(drawn.toString(), drawn.contains(new String[]{"Boss DPS ", "Adds DPS ", "Kill DPS "}[v]));
		}
	}

	// ---- time not attacking ----

	/** 17 ticks between fights while the room was open (157 on the wall at 1:24 against the panel's 140). */
	@Test
	public void timeNotAttackingCountsInBossAndAll()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		assertEquals(139, r.room.getCombatTicks());
		r.room.dead = 17;
		assertEquals(156, r.room.getCombatTicks());
		final PanelSnapshot.FightTab t = tab(r);
		// All: 10.9 to 9.8. Boss: 8.9 to 7.7, the ticks between fights being the boss not attacked. Adds: unchanged.
		assertEquals("9.8", t.card(ALL).expDps);
		assertEquals("7.7", t.card(BOSS).expDps);
		assertEquals("20.3", t.card(ADDS).expDps);
		// Luck's seconds are the rolls' time: standing still isn't part of them.
		final PanelSnapshot.FightTab before = tab(SidePanelTargetExamples.yama());
		assertEquals(before.card(BOSS).luckTime, t.card(BOSS).luckTime);
		assertEquals(before.card(ALL).luckTime, t.card(ALL).luckTime);
		final Encounter[] parts = SidePanelModel.parts(r.room);
		assertEquals(17, parts[0].dead);
		assertEquals(0, parts[1].dead);
		// No fight's own ticks change: the debug log's fight END lines keep their combatTicks.
		int fights = 0;
		for (Fight f : r.room.getFights())
		{
			fights += f.getCombatTicks();
		}
		assertEquals(139, fights);
	}

	@Test
	public void ticksAwayCountOnlyWhenThePlayerComesBack()
	{
		final Encounter room = SidePanelTargetExamples.yama().room;
		final int before = room.getCombatTicks();
		room.idle += 30;
		// Walked off: nothing yet, and nothing if no attack or kill follows.
		assertEquals(before, room.getCombatTicks());
		room.noteAttack(1L);
		assertEquals(before + 30, room.getCombatTicks());
		room.idle += 5;
		room.keepIdle();
		assertEquals(before + 35, room.getCombatTicks());
	}

	/** Eric, 20:04: "I want players who are afk for a lot of the fight to have low dps." */
	@Test
	public void standingStillForMostOfTheKillReadsAQuarterOfTheRate()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		final double attacking = Double.parseDouble(tab(r).card(BOSS).dps);
		// The boss's fights held 114 ticks; standing still four times as long, as 50 attacking and 200 still.
		r.room.dead = 4 * 114;
		final PanelSnapshot.FightTab t = tab(r);
		assertTrue(t.card(BOSS).dps, Double.parseDouble(t.card(BOSS).dps) <= attacking / 4 + 0.05);
		assertTrue(t.card(ALL).dps, Double.parseDouble(t.card(ALL).dps) <= Double.parseDouble(tab(
			SidePanelTargetExamples.yama()).card(ALL).dps) / 2);
	}

	// ---- the party ----

	static LuckVsSkillUpdate member(double[] all, double[] boss, double[] adds)
	{
		final LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(all);
		u.k = LuckVsSkillUpdate.ROOM_END;
		u.r = "Yama";
		u.b = boss;
		u.ad = adds;
		return u;
	}

	/** You, a member with the split, one on 1.0.3 (no split), one without the plugin: the switch's three sides. */
	static SidePanelParty.Input mixedParty(SidePanelTargetExamples.Room r)
	{
		final SidePanelParty.Input in = new SidePanelParty.Input();
		in.inParty = true;
		in.partySize = 4;
		in.shared = 3;
		in.scope = "Yama";
		final LedgerRows.Numbers n = new LedgerRows.Numbers(LedgerRows.of(r.room));
		in.seconds = n.clock;
		in.members.add(new SidePanelParty.Member(SidePanelParty.YOU_ID, SidePanelParty.YOU_NAME, true,
			PartyShare.build(LuckVsSkillUpdate.ROOM_END, r.room, null, 0)));
		final SidePanelParty.Member brindle = new SidePanelParty.Member(11, "Brindle", false, member(
			new double[]{1210, 0, 1150, 139, 139, 0.71, 4.1}, new double[]{940, 0, 880, 114, 114, 0.74, 3.8},
			new double[]{270, 0, 270, 25, 25, 0.5, 0}));
		brindle.slot = 0;
		in.members.add(brindle);
		final SidePanelParty.Member moss = new SidePanelParty.Member(12, "Moss Pike", false, member(
			new double[]{880, 0, 905, 139, 139, 0.38, -1.6}, null, null));
		moss.slot = 1;
		in.members.add(moss);
		in.unshared.add(new SidePanelParty.Unshared(13, "Wren", null));
		in.inFight = new java.util.HashSet<>(java.util.Arrays.asList(11L, 12L, 13L));
		// Others: Wren's splats the viewer saw, 600 on Yama and 90 on the adds, with the members' 3,710 in all.
		in.othersDamage = 1210 + 880 + 690;
		final Encounter[] parts = SidePanelModel.parts(r.room);
		in.split = new double[]{940 + 880 + 600, new LedgerRows.Numbers(LedgerRows.of(parts[0])).clock, 270 + 90,
			new LedgerRows.Numbers(LedgerRows.of(parts[1])).clock};
		return in;
	}

	@Test
	public void partyRowsFollowTheSwitch()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		final PanelSnapshot.PartyTab whole = SidePanelParty.party(mixedParty(r));
		assertNotNull(whole.byView);
		assertTrue(whole.view(ALL) == whole);
		final PanelSnapshot.PartyTab boss = whole.view(BOSS);
		// Brindle's boss figures, as his update sends them: 940 over his 114 ticks on Yama.
		final PanelSnapshot.PartyRow brindle = boss.row(11);
		assertEquals("940", brindle.dmg[0]);
		assertEquals("13.7", brindle.dmg[1]);
		// Yours: the boss part of your own room.
		assertEquals("698", boss.row(SidePanelParty.YOU_ID).dmg[0]);
		// Moss Pike's version sends whole-kill figures only: shown, marked, and said on hover.
		final PanelSnapshot.PartyRow moss = boss.row(12);
		assertEquals("~880", moss.dmg[0]);
		assertEquals("~905", moss.expText);
		assertTrue(SidePanelPartyMeter.rowTip(moss, null).endsWith("<br>" + SidePanelStyle.w("wholeOnly")));
		assertEquals("880", whole.row(12).dmg[0]);
		assertFalse(SidePanelPartyMeter.rowTip(whole.row(12), null).contains(SidePanelStyle.w("wholeOnly")));
		// The adds' side: Brindle's 270 in 15 s.
		assertEquals("270", whole.view(ADDS).row(11).dmg[0]);
		assertEquals("18.0", whole.view(ADDS).row(11).dmg[1]);
		// The party's line is each side's: on the boss, over the viewer's time on it.
		assertTrue(boss.partyDps, !boss.partyDps.equals(whole.partyDps));
	}

	@Test
	public void othersAreSplitByTheFightsTargets()
	{
		final SidePanelParty.Input in = mixedParty(SidePanelTargetExamples.yama());
		final PanelSnapshot.PartyTab whole = SidePanelParty.party(in);
		// Wren's estimate on each side: the others' damage there less the members' (Moss Pike's whole figures count
		// on every side, as his row shows them).
		assertEquals("~690", estimate(whole).dmg[0]);
		assertEquals("~600", estimate(whole.view(BOSS)).dmg[0]);
		assertEquals("~0", estimate(whole.view(ADDS)).dmg[0]);
	}

	/** Wren's row: an estimate is an others row, which {@code PartyTab.row} leaves out. */
	static PanelSnapshot.PartyRow estimate(PanelSnapshot.PartyTab t)
	{
		for (PanelSnapshot.PartyRow r : t.rows)
		{
			if (r.id == 13)
			{
				return r;
			}
		}
		throw new AssertionError("no estimate");
	}

	@Test
	public void theSectionShowsThePickedSide()
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		panel.apply(new PanelSnapshot(tab(r), null, SidePanelParty.party(mixedParty(r))));
		assertEquals(SidePanelModel.DEFAULT_TARGET, SidePanelFight.target());
		assertEquals("~880", panel.partySection().shown.row(12).dmg[0]);
		panel.fightTab().pick(ALL);
		assertEquals("880", panel.partySection().shown.row(12).dmg[0]);
		panel.fightTab().pick(ADDS);
		assertEquals("270", panel.partySection().shown.row(11).dmg[0]);
	}

	// ---- the message: old and new read each other ----

	/** The update 1.0.3's code wrote (its fields alone), for the reader before T-294. */
	static final class Update103 extends PartyMemberMessage
	{
		int v;
		int k;
		String r;
		long rs;
		int d;
		double e;
		int st;
		int a;
		int ct;
		double p;
		double ls;
		int o;
	}

	@Test
	public void anUpdateFrom103ReadsWithNoSplit()
	{
		final LuckVsSkillUpdate u = new Gson().fromJson(PartyMasterMessageTest.FROM_MASTER, LuckVsSkillUpdate.class);
		assertNull(u.b);
		assertNull(u.ad);
		final SidePanelParty.Member m = new SidePanelParty.Member(51, "Quillon", false, u).view(BOSS);
		assertTrue(m.whole);
		assertTrue(m.figures == u);
	}

	@Test
	public void anUpdateFromThisBuildReadsOn103AsTheRoomsTotals()
	{
		final LuckVsSkillUpdate u = PartyShare.build(LuckVsSkillUpdate.ROOM_END, SidePanelTargetExamples.yama().room,
			null, 0);
		assertNotNull(u.b);
		final String json = new Gson().toJson(u);
		final Update103 old = new Gson().fromJson(json, Update103.class);
		assertEquals(u.d, old.d);
		assertEquals(u.e, old.e, 0);
		assertEquals(u.st, old.st);
		assertEquals(u.ct, old.ct);
		assertEquals(u.p, old.p, 0);
		assertEquals(u.ls, old.ls, 0);
		// And on this build, the boss's and adds' parts round-trip.
		final LuckVsSkillUpdate back = new Gson().fromJson(json, LuckVsSkillUpdate.class);
		assertEquals(698, back.part(back.b).d + back.part(back.b).o);
		assertEquals(262, back.part(back.ad).d);
		System.out.println("T-294 room end with the split: " + json.length() + " bytes");
		// The split's own size: with PartyShareTest's eight-row update (722 bytes) it stays under that test's 1,024.
		u.b = null;
		u.ad = null;
		final int split = json.length() - new Gson().toJson(u).length();
		assertTrue(split + " bytes", split < 1024 - 722);
	}
}
