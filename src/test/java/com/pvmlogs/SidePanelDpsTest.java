package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

/**
 * T-134 (Eric, 2026-10-31: "DPS should include thralls as part of your dps", then "All your damage"): every DPS counts
 * the weapon, thrall, recoil and vengeance and damage over time over the scored clock; compared with expected, the
 * same other damage is on both sides; Luck and Damage/expected stay the weapon's.
 */
public class SidePanelDpsTest
{
	/** T-202: the DPS line is the card's (no tiles); its hover names the parts. */
	private static PanelSnapshot.KillCard card(PanelSnapshot.FightTab t)
	{
		assertNotNull(t.card);
		return t.card;
	}

	// ---- The card's DPS line ----

	@Test
	public void withDamageOverTimeTheTileCountsItAndSaysTheWeaponsAlone()
	{
		final SidePanelModel.Input in = SidePanelExamples.burn(SidePanelExamples.dead(), 80);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		final LedgerRows.Numbers n = new LedgerRows.Numbers(in.scope);
		// 688 weapon and 80 burn over 2:16.8 (T-255: was the thrall's 80, which now counts as the weapon's).
		assertEquals("5.6", card(t).dps);
		assertTrue(card(t).dpsTip, card(t).dpsTip.contains("5.6 DPS: weapon 5.0, burn 0.6."));
		// Luck and damage against expected stay the weapon's, the burn a row of its own.
		assertEquals("688 · exp 778", t.damage.hint.text);
		assertEquals("80", t.damage.rows.get(2).damage);
		assertEquals(-14.35, n.luck, 0.01);
	}

	@Test
	public void withOtherDamageTheTooltipListsEachPart()
	{
		final SidePanelModel.Input in = SidePanelExamples.dead();
		final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) in.scope;
		s.dotDamage = 30;
		in.scoredDot = 30;
		in.scoredDotByKind = Collections.singletonMap("venom", 30);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		// (688 + 30) / 136.8 (T-255: the thrall's and recoil's parts are gone).
		assertEquals("5.2", card(t).dps);
		assertTrue(card(t).dpsTip, card(t).dpsTip.contains("5.2 DPS: weapon 5.0, venom 0.2."));
	}

	/**
	 * Eric, 2026-12-10: "Not matched to an attack · 0 · average 78 · 0%" on a Yama kill. T-258's thrall expected is no
	 * weapon's, and its splats are in the weapons' rows, so expected with no damage gets no row of its own (T-344: the
	 * weapons share it): the DPS line's hover says expected counts the thrall. Damage no attack holds still gets its row.
	 */
	@Test
	public void theThrallsExpectedAloneShowsNoRowAndTheHoverSaysSo()
	{
		final String thrall = SidePanelStyle.w("thrallExpected");
		final SidePanelModel.Input plain = SidePanelExamples.dead();
		final PanelSnapshot.FightTab without = SidePanelModel.fight(plain);
		assertFalse(names(without).contains("Not matched to an attack"));
		assertFalse(card(without).dpsTip, card(without).dpsTip.contains(thrall));

		final SidePanelModel.Input withThrall = SidePanelExamples.dead();
		((LedgerExamples.FakeScope) withThrall.scope).expectedDamage += 78;
		final PanelSnapshot.FightTab t = SidePanelModel.fight(withThrall);
		assertEquals(names(without), names(t));
		assertTrue(card(t).dpsTip, card(t).dpsTip.contains(thrall));
		// The 78 is still in the kill's expected: 688 against 778 + 78.
		assertEquals("688 · exp 856", t.damage.hint.text);

		final SidePanelModel.Input unheld = SidePanelExamples.dead();
		((LedgerExamples.FakeScope) unheld.scope).damage += 20;
		final PanelSnapshot.FightTab u = SidePanelModel.fight(unheld);
		assertTrue(names(u).toString(), names(u).contains("Not matched to an attack"));
		assertFalse(card(u).dpsTip, card(u).dpsTip.contains(thrall));
	}

	/**
	 * T-344 (Eric, 2026-12-30, at Akkha: every weapon above its expected, luck below the middle): a thrall's damage is in the
	 * rows, so its expected is shared among them by the time on each, and they add up to the card's.
	 */
	@Test
	public void theThrallsExpectedIsSharedAmongTheWeapons()
	{
		final SidePanelModel.Input in = SidePanelTargetExamples.input(SidePanelTargetExamples.akkhaWithAThrall());
		in.weaponRows = SidePanelWeaponRows.rows(in.view);
		// Without the share, each of them reads above expected, and they are the thrall's 75 short of the card's 1,095.
		for (SidePanelModel.WeaponRow w : in.weaponRows)
		{
			assertTrue(w.name, w.special || w.damage > w.expected);
		}
		assertEquals(1020, expected(in), 0.01);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		assertEquals("1,043 · exp 1,095", t.damage.hint.text);
		assertEquals(1095, expected(in), 0.01);
		// 75 over 176 ticks with the bow, 54 with the staff and 10 on its specials.
		assertEquals(Arrays.asList("7.2 dps · exp 7.5", "7.4 dps · exp 7.8", "exp 49 · 2 specs"),
			t.damage.rows.stream().map(s -> s.sub).collect(Collectors.toList()));
	}

	/** Each side of the switch by its own fights' thrall. Damage no attack holds takes the expected as before: no share. */
	@Test
	public void eachSidesRowsAddUpToItsOwnExpected()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		SidePanelTargetExamples.fights(r).get(0).thrallAttack(DamageMoments.fixed(30));
		SidePanelTargetExamples.fights(r).get(2).thrallAttack(DamageMoments.fixed(7));
		final SidePanelModel.Input in = SidePanelTargetExamples.input(r);
		final double[] own = new double[3];
		final SidePanelModel.Input[] sides = {in.bossOnly, in.addsOnly, in};
		for (int i = 0; i < 3; i++)
		{
			sides[i].weaponRows = SidePanelWeaponRows.rows(sides[i].view);
			own[i] = expected(sides[i]);
		}
		SidePanelModel.fight(in);
		assertEquals(own[0] + 30, expected(in.bossOnly), 0.01);
		assertEquals(own[1] + 7, expected(in.addsOnly), 0.01);
		assertEquals(own[2] + 37, expected(in), 0.01);

		final SidePanelModel.Input unheld = SidePanelExamples.dead();
		unheld.weaponRows = SidePanelWeaponRows.rows(unheld.view);
		final double before = expected(unheld);
		((LedgerExamples.FakeScope) unheld.scope).damage += 20;
		((LedgerExamples.FakeScope) unheld.scope).expectedDamage += 78;
		SidePanelModel.fight(unheld);
		assertEquals(before, expected(unheld), 0);
	}

	private static double expected(SidePanelModel.Input in)
	{
		return in.weaponRows.stream().mapToDouble(w -> w.expected).sum();
	}

	private static List<String> names(PanelSnapshot.FightTab t)
	{
		final List<String> out = new ArrayList<>();
		for (PanelSnapshot.Source s : t.damage.rows)
		{
			out.add(s.name);
		}
		return out;
	}

	@Test
	public void withoutOtherDamageItsTheWeaponsAndSaysSo()
	{
		final SidePanelModel.Input in = SidePanelExamples.dead();
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		assertEquals("5.0", card(t).dps);
		assertFalse(card(t).dpsTip, card(t).dpsTip.contains("weapon 5"));
	}

	// ---- Compared with expected: the same other damage on both sides ----

	// ---- The Party meter ----

	@Test
	public void theMeterCountsAMembersOtherDamageAndAnOlderSendersWeaponAlone()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toa();
		in.members.get(2).figures.o = 410;
		final PanelSnapshot.PartyTab t = SidePanelParty.party(in);
		final PanelSnapshot.PartyRow brindle = PartyMeterExamples.row(t, "Brindle");
		// 1,990 weapon and 410 other.
		assertEquals(SidePanelParty.compact(2_400), brindle.damage);
		// Moss Pike from a sender before T-134: his weapon alone.
		assertEquals(0, in.members.get(1).figures.o);
		assertEquals(SidePanelParty.compact(3_420), PartyMeterExamples.row(t, "Moss Pike").damage);
		// The others: other players' splats less the members' weapon and other damage.
		assertEquals(Math.max(0, in.othersDamage - 3_420 - 2_400), SidePanelParty.others(in.othersDamage, in.members));
	}

	@Test
	public void othersIsNeverNegative()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toa();
		in.members.get(1).figures.o = 50_000;
		assertEquals(0, SidePanelParty.others(in.othersDamage, in.members));
		assertNull(PartyMeterExamples.row(SidePanelParty.party(in), "others"));
	}

	@Test
	public void anOlderUpdateWithoutOReadsZero()
	{
		final com.google.gson.Gson gson = new com.google.gson.Gson();
		final LuckVsSkillUpdate older = gson.fromJson("{\"v\":1,\"k\":1,\"r\":\"Zebak\",\"d\":1990,\"st\":215}",
			LuckVsSkillUpdate.class);
		assertEquals(0, older.o);
		assertEquals(1990, older.all());
	}

	// ---- Fit ----

	@Test
	public void theTileFitsAtEveryScale()
	{
		for (double scale : new double[]{1, 2})
		{
			final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null);
			final SidePanelModel.Input in = SidePanelExamples.burn(SidePanelExamples.dead(), 1_480);
			final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) in.scope;
			s.damage = 12_880;
			final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
			p.apply(new PanelSnapshot(t));
			// T-248: the DPS line's figures drawn whole.
			final List<String> drawn = SidePanelProbe.drawn(p.fightTab);
			assertTrue(scale + ": " + drawn, drawn.contains(t.card.dps)
				&& drawn.contains(t.card.expDps));
		}
	}

	private static List<Component> all(Container c)
	{
		final List<Component> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			out.add(k);
			if (k instanceof Container)
			{
				out.addAll(all((Container) k));
			}
		}
		return out;
	}
}
