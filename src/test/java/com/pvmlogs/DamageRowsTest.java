package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.gameval.SpriteID;
import org.junit.Test;

/**
 * T-346 (Eric, 2026-12-30: "Do you think thrall and burn/poison should move above weapon rows if they did more damage?",
 * "Let's also make thrall row purple", "Can we make burn red, poison green, venom dark green"): the Damage card's rows by
 * damage whatever dealt it, and a colour for each kind that isn't a weapon.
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

	@Test
	public void theRowsAreByDamageWhateverDealtIt()
	{
		final PanelSnapshot.Sources burn = damage(SidePanelTargetExamples.meleeAndBurn());
		assertEquals(Arrays.asList("Emberlight 472", "Burn 138", "Soulreaper axe 111", "Burning claws (spec) 59"),
			burn.rows.stream().map(s -> s.name + " " + s.damage).collect(Collectors.toList()));
		final PanelSnapshot.Sources venom = damage(SidePanelTargetExamples.rangedPoisonAndVenom());
		assertEquals(Arrays.asList("Toxic blowpipe 352", "Venom 96", "Bow of faerdhinen 78", "Poison 41"),
			venom.rows.stream().map(s -> s.name + " " + s.damage).collect(Collectors.toList()));
		for (PanelSnapshot.Sources d : new PanelSnapshot.Sources[]{burn, venom})
		{
			// They still add up to all of it, and the bar over them has their order.
			assertEquals(1, d.rows.stream().mapToDouble(s -> s.shareFraction).sum(), 1e-9);
			assertEquals(d.rows, SidePanelFight.shares(d.rows));
		}
	}

	@Test
	public void equalDamageKeepsTheOrderItHad()
	{
		// The special's 76 and a burn of 76: weapons first, as before.
		final List<String> rows = names(SidePanelModel.fight(SidePanelExamples.burn(SidePanelExamples.dead(), 76)).damage.rows);
		assertEquals("Burn", rows.get(2));
		assertEquals(3, rows.size());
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
		assertEquals(Arrays.asList(SidePanelStyle.LUCK, new Color(0xF5834F), new Color(0x12BF5B), new Color(0x1F7A55)),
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
		assertEquals(SpriteID.Hitmark.BURN_DAMAGE, damage(SidePanelTargetExamples.meleeAndBurn()).rows.get(1).spriteId);
		assertEquals(SpriteID.Hitmark.HITSPLAT_DARK_GREEN_VENOM, venom.get(1).spriteId);
		assertEquals(SpriteID.Hitmark.HITSPLAT_GREEN_POISON, venom.get(3).spriteId);
		// What has no hitsplat of its own keeps the square.
		final SidePanelModel.Input in = SidePanelExamples.burn(SidePanelExamples.dead(), 80);
		in.scoredDotByKind = null;
		final List<PanelSnapshot.Source> rows = SidePanelModel.fight(in).damage.rows;
		assertEquals("Damage over time", rows.get(1).name);
		assertEquals(-1, rows.get(1).spriteId);
	}
}
