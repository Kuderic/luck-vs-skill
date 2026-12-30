package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.HitsplatID;
import net.runelite.api.gameval.SpriteID;
import org.junit.Test;

/**
 * T-346 (Eric, 2026-12-30: "Let's also make thrall row purple", "Can we make burn red, poison green, venom dark green"): the Damage card's rows
 * and bar, weapons first, and a colour for each kind that isn't a weapon.
 */
public class DamageRowsTest
{
	private static final Color PINK = new Color(0xE6A0D4);

	private static List<String> names(List<PanelSnapshot.Source> rows)
	{
		return rows.stream().map(s -> s.name).collect(Collectors.toList());
	}

	private static PanelSnapshot.Sources damage(SidePanelTargetExamples.Room r)
	{
		return SidePanelModel.fight(SidePanelTargetExamples.input(r)).damage;
	}

	private static Color colour(PanelSnapshot.Sources d, String name)
	{
		return d.rows.get(names(d.rows).indexOf(name)).colour;
	}

	private static List<String> withDamage(PanelSnapshot.Sources d)
	{
		return d.rows.stream().map(s -> s.name + " " + s.damage).collect(Collectors.toList());
	}

	/**
	 * Eric, 2026-12-30: "I think thrall and burn / poison / status effects should go at the bottom after weapons", and
	 * "poison should be below venom since it did less damage".
	 */
	@Test
	public void weaponsByDamageThenTheRestByDamage()
	{
		final PanelSnapshot.Sources burn = damage(SidePanelTargetExamples.meleeAndBurn());
		assertEquals(Arrays.asList("Emberlight 472", "Soulreaper axe 111", "Burning claws (spec) 59", "Burn 138"),
			withDamage(burn));
		final PanelSnapshot.Sources venom = damage(SidePanelTargetExamples.rangedPoisonAndVenom());
		assertEquals(Arrays.asList("Toxic blowpipe 352", "Bow of faerdhinen 78", "Venom 96", "Poison 41"),
			withDamage(venom));
		// The thrall under the weapons, a small special included, and under a burn that did more.
		final SidePanelTargetExamples.Room akkha = SidePanelTargetExamples.akkhaWithAThrall();
		SidePanelTargetExamples.fights(akkha).get(0).recordDotDamage(300, HitsplatID.BURN);
		final PanelSnapshot.Sources thrall = damage(akkha);
		assertEquals(Arrays.asList("Bow of faerdhinen 704", "Eye of ayak 224", "Eye of ayak (spec) 43", "Burn 300",
			"Thrall 72"), withDamage(thrall));
		for (PanelSnapshot.Sources d : new PanelSnapshot.Sources[]{burn, venom, thrall})
		{
			// They still add up to all of it, and the bar over them has their order.
			assertEquals(1, d.rows.stream().mapToDouble(s -> s.shareFraction).sum(), 1e-9);
			assertEquals(d.rows, SidePanelFight.shares(d.rows));
		}
	}

	@Test
	public void whatNoAttackHoldsStaysLast()
	{
		final SidePanelModel.Input in = SidePanelExamples.burn(SidePanelExamples.dead(), 80);
		((LedgerExamples.FakeScope) in.scope).damage += 5_000;
		final List<PanelSnapshot.Source> rows = SidePanelModel.fight(in).damage.rows;
		assertEquals("5,000", rows.get(3).damage);
		assertEquals("Not matched to an attack", rows.get(3).name);
		// In the bar too.
		assertEquals(rows, SidePanelFight.shares(rows));
	}

	@Test
	public void eachKindHasItsColour()
	{
		final PanelSnapshot.Sources thrall = damage(SidePanelTargetExamples.akkhaWithAThrall());
		final PanelSnapshot.Sources burn = damage(SidePanelTargetExamples.meleeAndBurn());
		final PanelSnapshot.Sources venom = damage(SidePanelTargetExamples.rangedPoisonAndVenom());
		final Color[] own = {colour(thrall, "Thrall"), colour(burn, "Burn"), colour(venom, "Poison"), colour(venom, "Venom")};
		assertEquals(Arrays.asList(SidePanelStyle.LUCK, new Color(0xF5834F), new Color(0x2FD9BE), new Color(0x14897F)),
			Arrays.asList(own));
		for (Color c : own)
		{
			// A graphic's 3 to 1 on the card.
			assertTrue(c.toString(), SidePanelWeaponShadesTest.contrast(c, SidePanelStyle.CARD) >= 3);
		}
		// A bleed, a kind with no name and one without a colour are pink, as they were.
		for (String kind : new String[]{"bleed", DotKinds.REMAINDER, "disease"})
		{
			assertEquals(PINK, SidePanelStyle.dealt(kind));
		}
	}

	/** Eric, 2026-12-30: "Can we use the burn, venom, etc hitsplat images instead of a little colored box". */
	@Test
	public void burnPoisonAndVenomShowTheGamesHitsplat()
	{
		final List<PanelSnapshot.Source> venom = damage(SidePanelTargetExamples.rangedPoisonAndVenom()).rows;
		assertEquals(SpriteID.Hitmark.BURN_DAMAGE, damage(SidePanelTargetExamples.meleeAndBurn()).rows.get(3).spriteId);
		assertEquals(SpriteID.Hitmark.HITSPLAT_DARK_GREEN_VENOM, venom.get(2).spriteId);
		assertEquals(SpriteID.Hitmark.HITSPLAT_GREEN_POISON, venom.get(3).spriteId);
		// What has no hitsplat of its own keeps the square.
		final SidePanelModel.Input in = SidePanelExamples.burn(SidePanelExamples.dead(), 80);
		in.scoredDotByKind = null;
		final List<PanelSnapshot.Source> rows = SidePanelModel.fight(in).damage.rows;
		assertEquals("Damage over time", rows.get(2).name);
		assertEquals(-1, rows.get(2).spriteId);
	}
}
