package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * T-306 (Eric, 2026-12-23, of a Hydra kill with a crossbow row and a blowpipe row both the same green: "The weapon colors
 * here are very similar"): the first weapon of a style keeps the style's colour, each further one is a step darker, and a
 * special is its own weapon's shade mixed toward white.
 */
public class SidePanelWeaponShadesTest
{
	private static final Color FIRST = SidePanelStyle.RANGED;
	private static final Color SECOND = FIRST.darker();
	private static final Color THIRD = SECOND.darker();

	private static SidePanelModel.WeaponRow row(String name, FightTimeline.Style style, boolean special, int damage)
	{
		final SidePanelModel.WeaponRow w = new SidePanelModel.WeaponRow();
		w.name = name;
		w.style = style;
		w.special = special;
		w.attacks = 1;
		w.damage = damage;
		return w;
	}

	/** The rows' colours by name, for weapons in the order first used. */
	private static Color colour(String name, SidePanelModel.WeaponRow... used)
	{
		final SidePanelModel.Input in = SidePanelTargetExamples.input(SidePanelTargetExamples.hydra(false));
		in.weaponRows = new ArrayList<>(Arrays.asList(used));
		return colour(name, SidePanelModel.damage(new LedgerRows.Numbers(in.scope), in, false, null).rows);
	}

	private static Color colour(String name, List<PanelSnapshot.Source> rows)
	{
		for (PanelSnapshot.Source s : rows)
		{
			if (s.name.equals(name))
			{
				return s.colour;
			}
		}
		throw new AssertionError("no " + name);
	}

	private static SidePanelModel.WeaponRow ranged(String name, int damage)
	{
		return row(name, FightTimeline.Style.RANGED, false, damage);
	}

	@Test
	public void theHydrasTwoRangedWeaponsAreTwoShades()
	{
		final List<PanelSnapshot.Source> rows = SidePanelModel.fight(SidePanelTargetExamples.input(
			SidePanelTargetExamples.hydra(false))).damage.rows;
		assertEquals(3, rows.size());
		assertEquals(FIRST, colour("Dragon hunter crossbow", rows));
		assertEquals(SECOND, colour("Blazing blowpipe", rows));
		assertEquals(SidePanelStyle.towardWhite(SECOND, 0.7), colour("Blazing blowpipe (spec)", rows));
	}

	@Test
	public void threeWeaponsOfAStyleAreThreeShades()
	{
		final List<PanelSnapshot.Source> rows = SidePanelModel.fight(SidePanelTargetExamples.input(
			SidePanelTargetExamples.hydra(true))).damage.rows;
		assertEquals(FIRST, colour("Dragon hunter crossbow", rows));
		assertEquals(SECOND, colour("Blazing blowpipe", rows));
		assertEquals(THIRD, colour("Bow of faerdhinen", rows));
	}

	@Test
	public void aWeaponOfEachStyleKeepsItsStylesColour()
	{
		final SidePanelModel.WeaponRow whip = row("Whip", FightTimeline.Style.MELEE, false, 40);
		assertEquals(SidePanelStyle.MELEE, colour("Whip", whip, ranged("Bow", 60)));
		assertEquals(FIRST, colour("Bow", whip, ranged("Bow", 60)));
	}

	/** By the order first used, not by share: the rows change places, their colours don't. */
	@Test
	public void theShadeHoldsWhenTheSecondWeaponOvertakes()
	{
		for (int second : new int[]{10, 500})
		{
			assertEquals(FIRST, colour("A", ranged("A", 100), ranged("B", second)));
			assertEquals(SECOND, colour("B", ranged("A", 100), ranged("B", second)));
		}
	}

	/** Opening with another weapon's special (a warhammer's) leaves the main weapon its style's colour. */
	@Test
	public void aSpecialAloneTakesNoShadeFromTheWeapons()
	{
		final SidePanelModel.WeaponRow hammer = row("Hammer", FightTimeline.Style.MELEE, true, 50);
		final SidePanelModel.WeaponRow whip = row("Whip", FightTimeline.Style.MELEE, false, 40);
		assertEquals(SidePanelStyle.MELEE, colour("Whip", hammer, whip));
		assertEquals(SidePanelStyle.towardWhite(SidePanelStyle.MELEE, 0.7), colour("Hammer (spec)", hammer, whip));
	}

	/** The grey small text (the white name and damage more so) reads better on each darker fill than on the style's own. */
	@Test
	public void theTextReadsOnEveryShadesFill()
	{
		for (Color style : new Color[]{SidePanelStyle.RANGED, SidePanelStyle.MAGIC, SidePanelStyle.MELEE})
		{
			double before = 0;
			for (Color c : new Color[]{style, style.darker(), style.darker().darker()})
			{
				final double contrast = contrast(SidePanelStyle.SECONDARY, over(c, 0.30, SidePanelStyle.CARD));
				assertTrue(c + ": " + contrast, contrast > before);
				before = contrast;
			}
		}
	}

	private static Color over(Color c, double a, Color ground)
	{
		return new Color((int) (c.getRed() * a + ground.getRed() * (1 - a)), (int) (c.getGreen() * a + ground.getGreen()
			* (1 - a)), (int) (c.getBlue() * a + ground.getBlue() * (1 - a)));
	}

	private static double contrast(Color a, Color b)
	{
		final double x = luminance(a);
		final double y = luminance(b);
		return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
	}

	private static double luminance(Color c)
	{
		double l = 0;
		final int[] v = {c.getRed(), c.getGreen(), c.getBlue()};
		final double[] k = {0.2126, 0.7152, 0.0722};
		for (int i = 0; i < 3; i++)
		{
			final double s = v[i] / 255.0;
			l += k[i] * (s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4));
		}
		return l;
	}
}
