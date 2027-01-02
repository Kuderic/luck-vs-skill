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
import net.runelite.api.HitsplatID;
import net.runelite.api.SpriteID;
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
	public void withDamageOverTimeTheTileCountsIt()
	{
		final SidePanelModel.Input in = SidePanelExamples.burn(SidePanelExamples.dead(), 80);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		final LedgerRows.Numbers n = new LedgerRows.Numbers(in.scope);
		// 688 weapon and 80 burn over 2:16.8 (T-255: was the thrall's 80, which now counts as the weapon's).
		assertEquals("5.6", card(t).dps);
		// Luck and damage against expected stay the weapon's, the burn a row of its own.
		assertEquals("688 · exp 778", t.damage.hint.text);
		assertEquals("80", t.damage.rows.get(2).damage);
		assertEquals(-14.35, n.luck, 0.01);
	}

	@Test
	public void withVenomTheTileCountsIt()
	{
		final SidePanelModel.Input in = SidePanelExamples.dead();
		final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) in.scope;
		s.dotDamage = 30;
		in.scoredDot = 30;
		in.scoredDotByKind = Collections.singletonMap("venom", 30);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		// (688 + 30) / 136.8 (T-255: the thrall's and recoil's parts are gone).
		assertEquals("5.2", card(t).dps);
	}

	/**
	 * Eric, 2026-12-10: "Not matched to an attack · 0 · average 78 · 0%" on a Yama kill. T-258's thrall expected is no
	 * weapon's: since T-345 it's the Thrall row's, there from its first attack, with no damage yet too. Damage no attack
	 * holds still gets its own row.
	 */
	@Test
	public void theThrallsExpectedAloneIsItsRow()
	{
		final SidePanelModel.Input plain = SidePanelExamples.dead();
		final PanelSnapshot.FightTab without = SidePanelModel.fight(plain);
		assertFalse(names(without).contains("Not matched to an attack"));
		assertFalse(names(without).contains("Thrall"));

		final SidePanelModel.Input withThrall = SidePanelExamples.dead();
		((LedgerExamples.FakeScope) withThrall.scope).expectedDamage += 78;
		final PanelSnapshot.FightTab t = SidePanelModel.fight(withThrall);
		final List<String> rows = names(t);
		assertFalse(rows.contains("Not matched to an attack"));
		assertTrue(rows.remove("Thrall"));
		assertEquals(names(without), rows);
		assertEquals("0, no luck", thrall(t));
		// The 78 is still in the kill's expected: 688 against 778 + 78.
		assertEquals("688 · exp 856", t.damage.hint.text);

		final SidePanelModel.Input unheld = SidePanelExamples.dead();
		((LedgerExamples.FakeScope) unheld.scope).damage += 20;
		final PanelSnapshot.FightTab u = SidePanelModel.fight(unheld);
		assertTrue(names(u).toString(), names(u).contains("Not matched to an attack"));
		assertFalse(names(u).contains("Thrall"));
	}

	/**
	 * T-345 (Eric, 2026-12-30, at Akkha: every weapon above its expected, luck below the middle): the thrall's damage is in a
	 * row of its own, so a weapon's row is the weapon alone, and the rows add up to the card's on both sides.
	 */
	@Test
	public void theThrallHasItsOwnRow()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.akkhaWithAThrall();
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelTargetExamples.input(r));
		assertEquals("1,043 · exp 1,095", t.damage.hint.text);
		assertEquals(Arrays.asList("Bow of faerdhinen 704, 6.7 dps · exp 7.0", "Eye of ayak 224, 6.9 dps · exp 7.3",
			"Eye of ayak (spec) 43, exp 46 · 2 specs", "Thrall 72, no luck"),
			t.damage.rows.stream().map(s -> s.name + " " + s.damage + ", " + s.sub).collect(Collectors.toList()));
		// A thrall's spell has its picture; RuneLite has the lesser ghost's and no greater one's.
		assertEquals(SpriteID.SPELL_RESURRECT_LESSER_GHOST, t.damage.rows.get(3).spriteId);
		// Boss data unsure: its expected is hidden, as the weapons' is.
		assertEquals("", SidePanelModel.damage(new LedgerRows.Numbers(LedgerRows.of(r.room)),
			SidePanelTargetExamples.input(r), true).rows.get(3).sub);
	}

	/** T-364: the row says "no luck"; the thrall's expected and its spread are in the fight's as before, so in its luck. */
	@Test
	public void theThrallSaysNoLuckAndStaysInTheSums()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.meleeAndBurn();
		final Fight f = SidePanelTargetExamples.fights(r).get(0);
		final LedgerRows.Numbers before = new LedgerRows.Numbers(LedgerRows.of(r.room));
		final double variance = f.damageVariance();
		final DamageMoments roll = DamageMoments.capped(3, 3);
		for (int i = 0; i < 50; i++)
		{
			f.thrallAttack(roll);
			SidePanelTargetExamples.thrallHit(r, f, i % 4);
		}
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelTargetExamples.input(r));
		assertEquals("73, no luck", thrall(t));
		final LedgerRows.Numbers after = new LedgerRows.Numbers(LedgerRows.of(r.room));
		assertEquals(before.expected + 50 * roll.mean, after.expected, 1e-6);
		assertEquals(variance + 50 * roll.variance(), f.damageVariance(), 1e-6);
		assertEquals(before.damage + 73, after.damage);
		assertEquals(after.damage + " · exp " + Math.round(after.expected), t.damage.hint.text);
	}

	/** T-364 (Eric, 2027-01-02: 'Chance "no luck either way" to no luck'): every kind of damage over time. */
	@Test
	public void damageOverTimeSaysNoLuck()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.rangedPoisonAndVenom();
		SidePanelTargetExamples.fights(r).get(0).recordDotDamage(12, HitsplatID.BURN);
		final SidePanelModel.Input in = SidePanelTargetExamples.input(r);
		// 7 of a kind nobody named.
		in.scoredDot += 7;
		final List<PanelSnapshot.Source> rows = SidePanelModel.fight(in).damage.rows;
		assertEquals(Arrays.asList("Venom no luck", "Poison no luck", "Burn no luck", "Damage over time no luck"),
			rows.subList(2, rows.size()).stream().map(s -> s.name + " " + s.sub).collect(Collectors.toList()));
	}

	/** Each side of the switch by its own fights' thrall. */
	@Test
	public void eachSideHasItsOwnThrall()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		final Fight yama = SidePanelTargetExamples.fights(r).get(0);
		final Fight judge = SidePanelTargetExamples.fights(r).get(2);
		yama.thrallAttack(DamageMoments.fixed(30));
		judge.thrallAttack(DamageMoments.fixed(7));
		SidePanelTargetExamples.thrallHit(r, yama, 28);
		SidePanelTargetExamples.thrallHit(r, judge, 5);
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelTargetExamples.input(r));
		assertEquals("28, no luck", thrall(t.byTarget.get(0).damage.rows));
		assertEquals("5, no luck", thrall(t.byTarget.get(1).damage.rows));
		assertEquals("33, no luck", thrall(t));
	}

	/** The tally moves nothing the card or the log's LUCK line reads: the same splats, the thrall's told apart or not. */
	@Test
	public void theTallyChangesNoFigureOfTheFight()
	{
		final Fight[] f = new Fight[2];
		for (int told = 0; told < 2; told++)
		{
			final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
			f[told] = SidePanelTargetExamples.fights(r).get(0);
			for (int amount : new int[]{3, 1, 2})
			{
				f[told].thrallAttack(DamageMoments.capped(3, 3));
				f[told].recordDamageDealt(amount, 0L, true);
				r.plugin.attributeForTimeline(f[told], f[told].getTargetIndex(), told * amount);
			}
			final FightTimeline line = r.store.of(f[told]);
			final List<FightTimeline.Attack> attacks = line.attacks();
			final int held = attacks.stream().mapToInt(a -> a.damage).sum();
			assertEquals(line.totalDamage - told * 6, held);
			// The landing stays with the attack it was counted by: a blow beside the splat may have no other.
			assertEquals(f[told].getHits(), attacks.stream().mapToInt(a -> a.hits).sum());
		}
		assertEquals(0, f[0].thrall);
		assertEquals(6, f[1].thrall);
		assertEquals(PvmPerformancePlugin.luckLine(f[0]), PvmPerformancePlugin.luckLine(f[1]));
		assertEquals(f[0].getDamageDealt(), f[1].getDamageDealt());
		assertEquals(f[0].getAttempts(), f[1].getAttempts());
		assertEquals(f[0].getSumExpectedAverageHit(), f[1].getSumExpectedAverageHit(), 0);
	}

	private static String thrall(PanelSnapshot.FightTab t)
	{
		return thrall(t.damage.rows);
	}

	private static String thrall(List<PanelSnapshot.Source> rows)
	{
		return rows.stream().filter(s -> s.name.equals("Thrall")).map(s -> s.damage + ", " + s.sub)
			.collect(Collectors.joining("; "));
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
	public void withoutOtherDamageItsTheWeapons()
	{
		final SidePanelModel.Input in = SidePanelExamples.dead();
		final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
		assertEquals("5.0", card(t).dps);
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
