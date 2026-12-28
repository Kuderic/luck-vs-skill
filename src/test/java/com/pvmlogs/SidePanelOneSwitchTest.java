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
 * adds' figures; each view's rate over its own fights' time.
 */
public class SidePanelOneSwitchTest
{
	private static final int BOSS = 0;
	private static final int ADDS = 1;
	private static final int ALL = 2;

	@After
	public void reset()
	{
		SidePanelFight.target = SidePanelModel.DEFAULT_TARGET;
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
		// The header's names are the room's on every view; the clock is the view's own (T-336).
		assertEquals(all.boss, adds.boss);
		// Luck is each view's own, and says what it covers.
		assertTrue(boss.luckTip, boss.luckTip.endsWith("Luck, not skill, over the time on the boss."));
		assertTrue(all.luckTip, all.luckTip.endsWith("Luck, not skill, over the whole kill: boss and adds."));
		assertTrue(boss.dpsTip, boss.dpsTip.contains("Per second of the time on the boss, idle time included"));
		// Damage follows as before: the boss's Demonbane row is its time on Yama, 673 damage.
		assertEquals("673", t.damage(BOSS).rows.get(0).damage);
	}

	/**
	 * T-336 (Eric, 2026-12-28: his Yama card read 3:13 on "boss" beside a meter at 2:46): each view's clock is the time its
	 * figures are over, the meter's title's, and all's is the whole kill's.
	 */
	@Test
	public void eachViewsClockIsItsOwnTime()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		final PanelSnapshot.FightTab t = tab(r);
		final int[] ticks = {114, 25, 139};
		final int[] damage = {698, 262, 960};
		final PanelSnapshot.PartyTab meter = SidePanelParty.party(mixedParty(r));
		for (int v = 0; v < 3; v++)
		{
			final PanelSnapshot.KillCard c = t.card(v);
			assertEquals(LedgerRows.clock(ticks[v]), c.clock);
			assertEquals(meter.view(v).clock, c.clock);
			// The DPS shown times the clock is the damage, to the DPS's rounding.
			final double seconds = ticks[v] * LedgerRows.SECONDS_PER_TICK;
			assertEquals(damage[v], Double.parseDouble(c.dps) * seconds, 0.05 * seconds + 0.5);
		}
	}

	/** Live, on an add: the boss's clock stands, the adds' and the kill's run. Back on the boss, the other way round. */
	@Test
	public void aSidesClockStandsWhileYouFightTheOther()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		final List<Fight> fights = r.room.getFights();
		for (int on : new int[]{ADDS, BOSS})
		{
			final PanelSnapshot.FightTab before = live(r);
			for (int i = 0; i < 10; i++)
			{
				ShortForms.recordTickSpent(fights.get(on == BOSS ? 0 : 2));
			}
			final PanelSnapshot.FightTab after = live(r);
			for (int v = 0; v < 3; v++)
			{
				assertEquals(on + ", " + v, v == BOSS + ADDS - on, before.card(v).clock.equals(after.card(v).clock));
			}
		}
	}

	private static PanelSnapshot.FightTab live(SidePanelTargetExamples.Room r)
	{
		final SidePanelModel.Input in = SidePanelTargetExamples.input(r);
		for (SidePanelModel.Input part : new SidePanelModel.Input[]{in, in.bossOnly, in.addsOnly})
		{
			part.ended = false;
			part.killed = false;
		}
		return SidePanelModel.fight(in);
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
			SidePanelFight.target = v;
			final SidePanelFight view = SidePanelProbe.panel(SidePanelTargetExamples.input(SidePanelTargetExamples.yama()))
				.fightTab;
			SidePanelProbe.draw(view, 1);
			final List<String> drawn = SidePanelProbe.drawn(view);
			assertTrue(drawn.toString(), drawn.contains(new String[]{"Boss DPS", "Adds DPS", "Kill DPS"}[v]));
		}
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
		final PanelSnapshot.PartyRow brindle = PartyMeterExamples.row(boss, "Brindle");
		assertEquals("940", brindle.damage);
		assertEquals("13.7", brindle.rateText);
		// Yours: the boss part of your own room.
		assertEquals("698", PartyMeterExamples.row(boss, SidePanelParty.YOU_NAME).damage);
		// Moss Pike's version sends whole-kill figures only: shown, and marked.
		final PanelSnapshot.PartyRow moss = PartyMeterExamples.row(boss, "Moss Pike");
		assertEquals("~880", moss.damage);
		assertTrue(moss.expRateText, moss.expRateText.startsWith("~"));
		assertEquals("880", PartyMeterExamples.row(whole, "Moss Pike").damage);
		// The adds' side: Brindle's 270 in 15 s.
		assertEquals("270", PartyMeterExamples.row(whole.view(ADDS), "Brindle").damage);
		assertEquals("18.0", PartyMeterExamples.row(whole.view(ADDS), "Brindle").rateText);
		// The clock is each side's: on the boss, the viewer's time on it.
		assertFalse(boss.clock, boss.clock.equals(whole.clock));
	}

	@Test
	public void othersAreSplitByTheFightsTargets()
	{
		final SidePanelParty.Input in = mixedParty(SidePanelTargetExamples.yama());
		final PanelSnapshot.PartyTab whole = SidePanelParty.party(in);
		// Wren's estimate on each side: the others' damage there less the members' (Moss Pike's whole figures count
		// on every side, as his row shows them).
		assertEquals("~690", estimate(whole).damage);
		assertEquals("~600", estimate(whole.view(BOSS)).damage);
		assertEquals("~0", estimate(whole.view(ADDS)).damage);
	}

	static PanelSnapshot.PartyRow estimate(PanelSnapshot.PartyTab t)
	{
		return PartyMeterExamples.row(t, "Wren");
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
