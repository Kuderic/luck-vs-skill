package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JToolTip;
import org.junit.Test;

/** T-350 (Eric, 2026-12-30: "Let's do C ... I would want a custom box"): the box on a weapon's row in the Damage card. */
public class WeaponBoxTest
{
	/** An attack of this style's numbers: landed for {@code dealt} (0 a miss), expected {@code mean}, 70% to land, max 50. */
	private static FightTimeline.Attack attack(int dealt, double mean, double variance)
	{
		final FightTimeline.Attack a = new FightTimeline.Attack(10);
		a.key = "Abyssal whip";
		a.damage = dealt;
		a.biggest = dealt;
		a.hits = dealt > 0 ? 1 : 0;
		a.mean = mean;
		a.variance = variance;
		if (mean >= 0)
		{
			a.landedChance = 0.7;
			a.maxHit = 50;
			a.parts = 1;
		}
		return a;
	}

	private static SidePanelModel.WeaponRow row(FightTimeline.Attack... attacks)
	{
		final java.util.Map<String, SidePanelModel.WeaponRow> rows = new java.util.LinkedHashMap<>();
		for (FightTimeline.Attack a : attacks)
		{
			SidePanelWeaponRows.add(rows, a, 4);
		}
		assertEquals(1, rows.size());
		return rows.values().iterator().next();
	}

	private static String box(SidePanelModel.WeaponRow w, boolean warning)
	{
		return SidePanelModel.weapon(w, 1, warning, SidePanelStyle.MELEE).detail.get();
	}

	/** The box's lines as they read, "Landed | 75% | 70%"; its name first. */
	private static List<String> lines(String html)
	{
		final List<String> out = new ArrayList<>();
		final Matcher m = Pattern.compile("<tr>((?:(?!<tr>|</table>).)*)").matcher(html);
		while (m.find())
		{
			out.add(m.group(1).replaceFirst("^<td[^>]*>", "").replaceAll("<td[^>]*>", " | ").replaceAll("<[^>]*>", "").trim());
		}
		return out;
	}

	@Test
	public void aWeaponsLines()
	{
		final SidePanelModel.WeaponRow w = row(attack(42, 17, 260), attack(0, 17, 260), attack(1_208, 17, 260), attack(30, 17, 260));
		assertEquals(Arrays.asList("Abyssal whip", "| actual | exp", "Attacks | 4", "Landed | 75% | 70%",
			"Average hit | 426.7 | 24.3", "Damage | 1,280 | 68", "Biggest hit | 1208 | of 50", "Luck | top 0.1%"),
			lines(box(w, false)));
		// Luck's words are the card's, for this weapon alone.
		final SidePanelModel.WeaponRow even = row(attack(34, 17, 260), attack(0, 17, 260));
		assertTrue(lines(box(even, false)).contains("Luck | " + SidePanelModel.luckText(
			DamageMoments.percentile(34, 34, 520))));
	}

	@Test
	public void aSpecialsNameAndCount()
	{
		final FightTimeline.Attack a = attack(38, 31, 300);
		a.special = true;
		final List<String> l = lines(box(row(a), false));
		assertEquals("Abyssal whip (spec)", l.get(0));
		assertEquals("Specs | 1", l.get(2));
	}

	/** The max is all of an attack's hits together (a scythe's three), so the biggest is too. */
	@Test
	public void theBiggestIsTheWholeAttacks()
	{
		final FightTimeline.Attack scythe = attack(0, 30, 200);
		scythe.damage = 24 + 12 + 6;
		scythe.biggest = 24;
		scythe.hits = 1;
		assertTrue(lines(box(row(scythe), false)).contains("Biggest hit | 42 | of 50"));
	}

	/** A barrage on three: each target's own chance and landing, and one target's biggest against one's max. */
	@Test
	public void aBarrageCountsEachTarget()
	{
		final FightTimeline.Attack barrage = attack(0, 45, 600);
		barrage.damage = 20 + 28;
		barrage.biggest = 28;
		barrage.hits = 2;
		barrage.landedChance = 2.1;
		barrage.parts = 3;
		assertEquals(Arrays.asList("Attacks | 1", "Landed | 67% | 70%", "Average hit | 24.0 | 21.4", "Damage | 48 | 45",
			"Biggest hit | 28 | of 50"), lines(box(row(barrage), false)).subList(2, 7));
	}

	/** The timeline says how many targets' chances it was told. */
	@Test
	public void thePartsAreCountedAsTheyAreBooked()
	{
		final FightTimeline line = new FightTimeline(() -> 5);
		line.attackMade();
		line.expected(10, 50, 30, 0.6);
		line.expected(10, 50, 30, 0.6);
		assertEquals(2, line.latest().parts);
		assertEquals(1.2, line.latest().landedChance, 1e-9);
	}

	@Test
	public void aLineWithNothingToSayIsLeftOut()
	{
		// Nothing landed: no average and no biggest hit.
		assertEquals(Arrays.asList("Attacks | 2", "Landed | 0% | 70%", "Damage | 0 | 34", "Luck | bottom 7%"),
			lines(box(row(attack(0, 17, 260), attack(0, 17, 260)), false)).stream().skip(2)
				.collect(java.util.stream.Collectors.toList()));
		// No chance known and nothing expected (a monster with no stats).
		assertEquals(Arrays.asList("Attacks | 1", "Average hit | 20.0 |", "Damage | 20 |", "Biggest hit | 20 |"),
			lines(box(row(attack(20, -1, -1)), false)).stream().skip(2)
				.collect(java.util.stream.Collectors.toList()));
		// Hits that barely vary, or a spread nobody recorded: no luck.
		for (double v : new double[]{0, 0.1, -1})
		{
			final String box = WeaponBoxTest.box(row(attack(17, 17, v)), false);
			assertFalse(box, box.contains("Luck"));
		}
	}

	@Test
	public void underTheWarningOnlyWhatHappened()
	{
		assertEquals(Arrays.asList("Attacks | 2", "Landed | 50% |", "Average hit | 34.0 |", "Damage | 34 |", "Biggest hit | 34 |"),
			lines(box(row(attack(34, 17, 260), attack(0, 17, 260)), true)).stream().skip(2)
				.collect(java.util.stream.Collectors.toList()));
	}

	private static String at(SidePanelFight.Rows r, int y)
	{
		return r.getToolTipText(new MouseEvent(r, MouseEvent.MOUSE_MOVED, 0, 0, 90, y, 0, false));
	}

	/** On weapons and specials alone: none over the share bar, the thrall, damage over time, what isn't matched, or under them. */
	@Test
	public void onlyWeaponRowsHaveIt()
	{
		final SidePanelTargetExamples.Room akkha = SidePanelTargetExamples.akkhaWithAThrall();
		SidePanelTargetExamples.fights(akkha).get(0).recordDotDamage(30, net.runelite.api.HitsplatID.BURN);
		final SidePanelModel.Input unmatched = SidePanelExamples.burn(SidePanelExamples.dead(), 80);
		((LedgerExamples.FakeScope) unmatched.scope).damage += 5_000;
		int boxes = 0;
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelTargetExamples.input(akkha), unmatched})
		{
			final SidePanelFight.Rows r = SidePanelProbe.panel(in).fightTab.rows;
			for (int y = 0; y < r.top(0); y++)
			{
				assertNull(at(r, y));
			}
			for (int i = 0; i < r.list.size(); i++)
			{
				final PanelSnapshot.Source s = r.list.get(i);
				final boolean weapon = !Arrays.asList("Thrall", "Burn", "Not matched to an attack").contains(s.name);
				for (int y : new int[]{r.top(i), r.top(i + 1) - 1})
				{
					assertEquals(s.name, weapon ? s.name : null, at(r, y) == null ? null : lines(at(r, y)).get(0));
				}
				boxes += weapon ? 1 : 0;
			}
			assertNull(at(r, r.top(r.list.size()) + 1));
		}
		assertEquals(5, boxes);
	}

	/** Each side of the switch by its own rows. */
	@Test
	public void eachSideHasItsOwn()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelTargetExamples.input(SidePanelTargetExamples.yama()));
		assertTrue(lines(t.damage(0).rows.get(0).detail.get()).stream().anyMatch(l -> l.startsWith("Damage | 673 ")));
		assertFalse(t.damage(0).rows.get(0).detail.get().equals(t.damage(2).rows.get(0).detail.get()));
	}

	/** Its own look: the panel's small font on a dark ground, nothing of the client's; the same box twice reads the same. */
	@Test
	public void theBoxIsItsOwn()
	{
		final SidePanelFight.Rows r = SidePanelProbe.panel(SidePanelTargetExamples.input(SidePanelTargetExamples.meleeAndBurn()))
			.fightTab.rows;
		final JToolTip t = r.createToolTip();
		assertEquals(SidePanelStyle.Type.SMALL.font, t.getFont());
		assertEquals(new java.awt.Color(0x141414), t.getBackground());
		assertEquals(1, t.getInsets().left);
		assertEquals(at(r, r.top(0)), at(r, r.top(0) + 9));
	}
}
