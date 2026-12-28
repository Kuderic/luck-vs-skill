package com.pvmlogs;

import java.awt.Color;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * T-194: a roll in three strengths of luck's violet: dim (1 to 25), normal (26 to 75), bright (76 to 100). They differ
 * in lightness, each readable on the card, never the overlay's band colours, with the roll's words on hover. T-248: the
 * chips went with T-201's band; the three inks stay (the band's word and the track).
 */
public class SidePanelLuckStrengthTest
{
	private static final Set<Color> INKS = new HashSet<>(Arrays.asList(SidePanelStyle.LUCK_DIM, SidePanelStyle.LUCK,
		SidePanelStyle.LUCK_BRIGHT));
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
		// T-248: the grade's, the chips' and the old cost/better colours are gone from the panel; the overlay's band
		// colours stay.
		final Set<Color> s = new HashSet<>();
		for (LedgerRows.Colour c : LedgerRows.Colour.values())
		{
			if (c != LedgerRows.Colour.NEUTRAL)
			{
				s.add(new Color(c.rgb));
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
			final Color want = new Color[]{SidePanelStyle.LUCK_DIM, SidePanelStyle.LUCK, SidePanelStyle.LUCK_BRIGHT}[(int) e[1]];
			final String band = SidePanelModel.luckText(e[0]);
			assertEquals(e[0] + " " + band, want, SidePanelModel.luckInk(e[0]));
			assertEquals(e[0] + " " + band, want == SidePanelStyle.LUCK_DIM, band.startsWith("bottom "));
			assertEquals(e[0] + " " + band, want == SidePanelStyle.LUCK_BRIGHT, band.startsWith("top "));
			assertEquals(e[0] + " " + band, want == SidePanelStyle.LUCK, band.equals("average"));
			// T-276: the live card reads the band too, so there is no second word to disagree.
		}
		// N is never 0, and the edges read as the band says.
		assertEquals("bottom 0.1%", SidePanelModel.luckText(0.001));
		assertEquals("bottom 25%", SidePanelModel.luckText(0.249));
		assertEquals("average", SidePanelModel.luckText(0.25));
		assertEquals("average", SidePanelModel.luckText(0.75));
		assertEquals("top 25%", SidePanelModel.luckText(0.7501));
		assertEquals("top 0.1%", SidePanelModel.luckText(0.9999));
		// T-332: the sentence on the card's hover counts as finely as the word.
		assertEquals("Top 0.4%: 996 in 1000 rolls of these attacks dealt less.", SidePanelModel.luckSentence(0.996));
		assertEquals("Bottom 0.1%: 1 in 1000 rolls of these attacks dealt less.", SidePanelModel.luckSentence(0));
		assertEquals("Top 1%: 99 in 100 rolls of these attacks dealt less.", SidePanelModel.luckSentence(0.99));
	}

	@Test
	public void everyRollUsesOneOfTheThreeAndNoSkillColour()
	{
		final Set<Color> skill = skill();
		for (int r = 1; r <= 100; r++)
		{
			final Color ink = SidePanelModel.luckInk(p(r));
			assertTrue("rolled " + r, INKS.contains(ink));
			assertFalse("rolled " + r, skill.contains(ink));
		}
	}

	@Test
	public void theyDifferInLightnessAndEachReads()
	{
		// Lighter at each step, so a reader without hue still sees it.
		assertTrue(luminance(SidePanelStyle.LUCK_DIM) < luminance(SidePanelStyle.LUCK));
		assertTrue(luminance(SidePanelStyle.LUCK) < luminance(SidePanelStyle.LUCK_BRIGHT));
		// Each text at 4.5 or more on the card and the panel.
		final StringBuilder said = new StringBuilder("T-194 contrast:");
		for (int r : new int[]{9, 50, 96})
		{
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
		// T-276: one line each at the tooltip's 56-character wrap.
		assertEquals("Top 4%: 96 in 100 rolls of these attacks dealt less.<br>Dealt 112% of expected, 9 s faster.",
			SidePanelModel.luckWords(0.96, 1120, 1000, 9));
		assertEquals("Bottom 9%: 9 in 100 rolls of these attacks dealt less.<br>Dealt 88% of expected, 14 s slower.",
			SidePanelModel.luckWords(0.09, 880, 1000, -14));
		assertEquals("Average: 50 in 100 rolls of these attacks dealt less.<br>Dealt 101% of expected, 1 s faster.",
			SidePanelModel.luckWords(0.5, 1010, 1000, 1));
		// The top is 0.1%, not 0%; the parts not known are left out.
		assertEquals("Top 0.1%: 999 in 1000 rolls of these attacks dealt less.", SidePanelModel.luckWords(1.0, 0, 0, Double.NaN));
	}
}
