package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
		assertTrue(card(t).dpsTip, card(t).dpsTip.contains("5.6 DPS over 2:16 of scored fighting:<br>weapon 5.0, burn"
			+ " 0.6."));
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
		assertTrue(card(t).dpsTip, card(t).dpsTip.contains("5.2 DPS over 2:16 of scored fighting:<br>weapon 5.0, venom"
			+ " 0.2."));
	}

	/**
	 * Eric, 2026-12-10: "Not matched to an attack · 0 · average 78 · 0%" on a Yama kill. T-258's thrall expected is no
	 * weapon's, and its splats are in the weapons' rows, so expected with no damage gets no row: the DPS line's hover
	 * says expected counts the thrall. Damage no attack holds still gets its row.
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
		assertFalse(card(t).dpsTip, card(t).dpsTip.contains("weapon "));
	}

	// ---- Compared with expected: the same other damage on both sides ----

	// ---- The Party meter ----

	@Test
	public void theMeterCountsAMembersOtherDamageAndAnOlderSendersWeaponAlone()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toa();
		in.members.get(2).figures.o = 410;
		final PanelSnapshot.PartyTab t = SidePanelParty.party(in);
		final PanelSnapshot.PartyRow brindle = t.row(22);
		// 1,990 weapon and 410 other.
		assertEquals(SidePanelParty.compact(2_400), brindle.dmg[0]);
		// Moss Pike from a sender before T-134: his weapon alone.
		assertEquals(0, in.members.get(1).figures.o);
		assertEquals(SidePanelParty.compact(3_420), t.row(21).dmg[0]);
		// The others: other players' splats less the members' weapon and other damage.
		assertEquals(Math.max(0, in.othersDamage - 3_420 - 2_400), SidePanelParty.others(in.othersDamage, in.members));
		assertFalse(SidePanelParty.OTHERS_NOTE.contains("thrall"));
	}

	@Test
	public void othersIsNeverNegative()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toa();
		in.members.get(1).figures.o = 50_000;
		assertEquals(0, SidePanelParty.others(in.othersDamage, in.members));
		assertNull(SidePanelParty.party(in).row(-1));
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
	public void theTileFitsAtEverySize()
	{
		for (boolean larger : new boolean[]{false, true})
		{
			for (boolean smooth : new boolean[]{false, true})
			{
				for (double scale : new double[]{1, 2})
				{
					final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
					p.setText(larger, smooth);
					try
					{
						final SidePanelModel.Input in = SidePanelExamples.burn(SidePanelExamples.dead(), 1_480);
						final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) in.scope;
						s.damage = 12_880;
						final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
						p.apply(new PanelSnapshot(t));
						// T-248: the DPS line's figures drawn whole.
						final List<String> drawn = SidePanelProbe.drawn(p.fightTab());
						assertTrue(larger + " " + smooth + " " + scale + ": " + drawn, drawn.contains(t.card.dps)
							&& drawn.contains(t.card.expDps));
					}
					finally
					{
						SidePanelStyle.setText(false, false);
					}
				}
			}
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
