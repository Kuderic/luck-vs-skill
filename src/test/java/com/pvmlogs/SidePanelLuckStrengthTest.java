package com.pvmlogs;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * T-194: a roll in three strengths of luck's violet: dim (1 to 25), normal (26 to 75), bright (76 to 100). They differ
 * in lightness, each text readable on its chip, never in skill's colours (gold and green are S and A, orange is ticks
 * lost, and the overlay's better and cost), with the roll's words on hover.
 */
public class SidePanelLuckStrengthTest
{
	private static final Set<Color> INKS = new HashSet<>(Arrays.asList(SidePanelStyle.LUCK_DIM, SidePanelStyle.LUCK,
		SidePanelStyle.LUCK_BRIGHT));
	private static final Set<Color> CHIP_INKS = new HashSet<>(Arrays.asList(SidePanelStyle.LUCK_CHIP_DIM_INK,
		SidePanelStyle.LUCK, SidePanelStyle.LUCK_CHIP_BRIGHT_INK));
	private static final Set<Color> CHIP_FILLS = new HashSet<>(Arrays.asList(SidePanelStyle.LUCK_CHIP_DIM_FILL,
		SidePanelStyle.LUCK_CHIP_FILL, SidePanelStyle.LUCK_CHIP_BRIGHT_FILL));

	private static double luminance(Color c)
	{
		final double[] v = {c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0};
		for (int i = 0; i < 3; i++)
		{
			v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
		}
		return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
	}

	private static double contrast(Color a, Color b)
	{
		final double x = luminance(a);
		final double y = luminance(b);
		return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
	}

	private static double p(int roll)
	{
		return roll / 100.0;
	}

	/** Skill's colours, and every band colour the overlay uses, with their chip fills. */
	private static Set<Color> skill()
	{
		// T-238: the grade's colours were gradeColour("S") and ("A"), GOLD and GRADE_A, listed here already.
		final Set<Color> s = new HashSet<>(Arrays.asList(SidePanelStyle.GOLD, SidePanelStyle.GRADE_A, SidePanelStyle.COST,
			SidePanelStyle.BETTER));
		for (LedgerRows.Colour c : LedgerRows.Colour.values())
		{
			if (c != LedgerRows.Colour.NEUTRAL)
			{
				s.add(SidePanelStyle.of(c));
				s.add(SidePanelStyle.chip(c));
			}
		}
		return s;
	}

	@Test
	public void theBandsEdges()
	{
		// T-201: one cut-off rule, the band's: the strength and the words never disagree at an edge.
		final double[][] edges = {{0.001, 0}, {0.249, 0}, {0.2499, 0}, {0.25, 1}, {0.254, 1}, {0.5, 1}, {0.75, 1},
			{0.7501, 2}, {0.755, 2}, {0.999, 2}};
		for (double[] e : edges)
		{
			final SidePanelModel.LuckStrength want = SidePanelModel.LuckStrength.values()[(int) e[1]];
			final String band = SidePanelModel.luckText(e[0]);
			assertEquals(e[0] + " " + band, want, SidePanelModel.strength(e[0]));
			assertEquals(e[0] + " " + band, want == SidePanelModel.LuckStrength.DIM, band.startsWith("bottom "));
			assertEquals(e[0] + " " + band, want == SidePanelModel.LuckStrength.BRIGHT, band.startsWith("top "));
			assertEquals(e[0] + " " + band, want == SidePanelModel.LuckStrength.NORMAL, band.equals("average"));
		}
		// N is never 0, and the edges read as the band says.
		assertEquals("bottom 1%", SidePanelModel.luckText(0.001));
		assertEquals("bottom 25%", SidePanelModel.luckText(0.249));
		assertEquals("average", SidePanelModel.luckText(0.25));
		assertEquals("average", SidePanelModel.luckText(0.75));
		assertEquals("top 25%", SidePanelModel.luckText(0.7501));
		assertEquals("top 1%", SidePanelModel.luckText(0.9999));
		assertEquals(SidePanelStyle.LUCK_CHIP_DIM_FILL, SidePanelModel.luckChipFill(0.249));
		assertEquals(SidePanelStyle.LUCK_CHIP_FILL, SidePanelModel.luckChipFill(0.25));
		assertEquals(SidePanelStyle.LUCK_CHIP_FILL, SidePanelModel.luckChipFill(0.75));
		assertEquals(SidePanelStyle.LUCK_CHIP_BRIGHT_FILL, SidePanelModel.luckChipFill(0.751));
	}

	@Test
	public void everyRollUsesOneOfTheThreeAndNoSkillColour()
	{
		final Set<Color> skill = skill();
		for (int r = 1; r <= 100; r++)
		{
			final Color ink = SidePanelModel.luckInk(p(r));
			final Color chipInk = SidePanelModel.luckChipInk(p(r));
			final Color fill = SidePanelModel.luckChipFill(p(r));
			assertTrue("rolled " + r, INKS.contains(ink) && CHIP_INKS.contains(chipInk) && CHIP_FILLS.contains(fill));
			assertFalse("rolled " + r, skill.contains(ink) || skill.contains(chipInk) || skill.contains(fill));
		}
	}

	@Test
	public void theyDifferInLightnessAndEachReads()
	{
		// Lighter at each step, chip and text alone, so a reader without hue still sees it.
		assertTrue(luminance(SidePanelStyle.LUCK_CHIP_DIM_FILL) < luminance(SidePanelStyle.LUCK_CHIP_FILL));
		assertTrue(luminance(SidePanelStyle.LUCK_CHIP_FILL) < luminance(SidePanelStyle.LUCK_CHIP_BRIGHT_FILL));
		assertTrue(luminance(SidePanelStyle.LUCK_CHIP_DIM_INK) < luminance(SidePanelStyle.LUCK));
		assertTrue(luminance(SidePanelStyle.LUCK) < luminance(SidePanelStyle.LUCK_CHIP_BRIGHT_INK));
		assertTrue(luminance(SidePanelStyle.LUCK_DIM) < luminance(SidePanelStyle.LUCK));
		assertTrue(luminance(SidePanelStyle.LUCK) < luminance(SidePanelStyle.LUCK_BRIGHT));
		// Each text at 4.5 or more on its chip, and alone on the card and the tiles.
		final StringBuilder said = new StringBuilder("T-194 contrast:");
		for (int r : new int[]{9, 50, 96})
		{
			final double c = contrast(SidePanelModel.luckChipInk(p(r)), SidePanelModel.luckChipFill(p(r)));
			said.append(String.format(" chip %d %.2f;", r, c));
			assertTrue("chip " + r + ": " + c, c >= 4.5);
			for (Color bg : new Color[]{SidePanelStyle.CARD, SidePanelStyle.PANEL})
			{
				final double t = contrast(SidePanelModel.luckInk(p(r)), bg);
				said.append(String.format(" text %d on %06X %.2f;", r, bg.getRGB() & 0xFFFFFF, t));
				assertTrue("text " + r + ": " + t, t >= 4.5);
			}
		}
		System.out.println(said);
	}

	@Test
	public void theTooltipsWords()
	{
		// T-201: the band explained once, then the damage against average and the seconds.
		assertEquals("Top 4%: of 100 fights with these attacks, 96 dealt less damage.<br>Dealt 112% of expected, 9 s"
			+ " faster.", SidePanelModel.luckWords(0.96, 1120, 1000, 9));
		assertEquals("Bottom 9%: of 100 fights with these attacks, 9 dealt less damage.<br>Dealt 88% of expected, 14 s"
			+ " slower.", SidePanelModel.luckWords(0.09, 880, 1000, -14));
		assertEquals("Average: of 100 fights with these attacks, 50 dealt less damage.<br>Dealt 101% of expected, 1 s"
			+ " faster.", SidePanelModel.luckWords(0.5, 1010, 1000, 1));
		// The top is 1%, not 0%; the parts not known are left out.
		assertEquals("Top 1%: of 100 fights with these attacks, 99 dealt less damage.",
			SidePanelModel.luckWords(1.0, 0, 0, Double.NaN));
	}

	// ---- on the tabs ----

	@Test
	public void damageOpensByDefaultWithCelebrationsOn()
	{
		// A fresh setup: Damage open, live and after the kill; the rest folded under the card with their summaries.
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		for (SidePanelModel.Input in : Arrays.asList(SidePanelKillCardExamples.araxxorLive(),
			SidePanelKillCardExamples.araxxorKill()))
		{
			p.apply(new PanelSnapshot(SidePanelModel.fight(in), null, SidePanelParty.party(new SidePanelParty.Input())));
			final List<SidePanelSection> sections = new ArrayList<>();
			collect(p.fightTab(), sections);
			boolean damage = false;
			for (SidePanelSection s : sections)
			{
				if (s.id().equals("damage"))
				{
					damage = true;
					assertFalse("Damage open", s.isFolded());
				}
				else if (PvmPerformancePanel.FOLDED_UNDER_CARD.contains(s.id()))
				{
					assertTrue(s.id() + " folded", s.isFolded());
				}
			}
			assertTrue(damage);
		}
	}

	private static void collect(java.awt.Container c, List<SidePanelSection> out)
	{
		for (java.awt.Component k : c.getComponents())
		{
			if (k instanceof SidePanelSection)
			{
				out.add((SidePanelSection) k);
			}
			if (k instanceof java.awt.Container)
			{
				collect((java.awt.Container) k, out);
			}
		}
	}

	@Test
	public void thePartysRollsInTheirStrengths()
	{
		final PanelSnapshot.PartyTab after = SidePanelParty.party(SidePanelPartyExamples.toa());
		assertEquals(SidePanelStyle.LUCK_BRIGHT, after.rows.get(0).luckColour);
		assertEquals(SidePanelStyle.LUCK_DIM, after.rows.get(2).luckColour);
	}
}
