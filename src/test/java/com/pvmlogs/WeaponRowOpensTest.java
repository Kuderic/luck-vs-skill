package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/**
 * T-353 (Eric, 2026-12-30: "Let's change from the box on weapon row hover to the expanded rows", "Lets open on a click and
 * make it clear that its clickable"): a weapon's row in the Damage card opens on a click, with T-350's figures under it.
 */
public class WeaponRowOpensTest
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

	@After
	public void closed()
	{
		SidePanelFight.Rows.open.clear();
	}

	/** The open row's lines as they read, "Landed | 75% | 70%"; the first is the head. */
	private static List<String> lines(SidePanelModel.WeaponRow w, boolean warning)
	{
		return lines(SidePanelModel.weapon(w, 1, warning, SidePanelStyle.MELEE).detail);
	}

	private static List<String> lines(String detail)
	{
		return Arrays.asList(detail.replace("\t", " | ").split("\n"));
	}

	@Test
	public void aWeaponsLines()
	{
		final SidePanelModel.WeaponRow w = row(attack(42, 17, 260), attack(0, 17, 260), attack(1_208, 17, 260), attack(30, 17, 260));
		assertEquals(Arrays.asList(HEAD, "Attacks | 4 | ", "Landed | 75% | 70%",
			"Average hit | 426.7 | 24.3", "Damage | 1,280 | 68", "Biggest hit | 1208 | of 50", "Luck |  | top 0.1%"),
			lines(w, false));
		// Luck's words are the card's, for this weapon alone.
		final SidePanelModel.WeaponRow even = row(attack(34, 17, 260), attack(0, 17, 260));
		assertTrue(lines(even, false).contains("Luck |  | " + SidePanelModel.luckText(
			DamageMoments.percentile(34, 34, 520))));
	}

	@Test
	public void aSpecialCountsSpecs()
	{
		final FightTimeline.Attack a = attack(38, 31, 300);
		a.special = true;
		final List<String> l = lines(row(a), false);
		assertEquals("Specs | 1 | ", l.get(1));
	}

	/** The max is all of an attack's hits together (a scythe's three), so the biggest is too. */
	@Test
	public void theBiggestIsTheWholeAttacks()
	{
		final FightTimeline.Attack scythe = attack(0, 30, 200);
		scythe.damage = 24 + 12 + 6;
		scythe.biggest = 24;
		scythe.hits = 1;
		assertTrue(lines(row(scythe), false).contains("Biggest hit | 42 | of 50"));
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
		assertEquals(Arrays.asList("Attacks | 1 | ", "Landed | 67% | 70%", "Average hit | 24.0 | 21.4", "Damage | 48 | 45",
			"Biggest hit | 28 | of 50"), lines(row(barrage), false).subList(1, 6));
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
		assertEquals(Arrays.asList(HEAD, "Attacks | 2 | ", "Landed | 0% | 70%", "Damage | 0 | 34", "Luck |  | bottom 7%"),
			lines(row(attack(0, 17, 260), attack(0, 17, 260)), false));
		// No chance known and nothing expected (a monster with no stats).
		assertEquals(Arrays.asList(HEAD, "Attacks | 1 | ", "Average hit | 20.0 | ", "Damage | 20 | ", "Biggest hit | 20 | "),
			lines(row(attack(20, -1, -1)), false));
		// Hits that barely vary, or a spread nobody recorded: no luck.
		for (double v : new double[]{0, 0.1, -1})
		{
			final List<String> l = lines(row(attack(17, 17, v)), false);
			assertFalse(l.toString(), l.toString().contains("Luck"));
		}
	}

	private static final String HEAD = " | actual | exp";

	@Test
	public void underTheWarningOnlyWhatHappened()
	{
		assertEquals(Arrays.asList(HEAD, "Attacks | 2 | ", "Landed | 50% | ", "Average hit | 34.0 | ", "Damage | 34 | ",
			"Biggest hit | 34 | "), lines(row(attack(34, 17, 260), attack(0, 17, 260)), true));
		// Nothing landed yet: no biggest hit, though its max isn't said either.
		assertEquals(Arrays.asList(HEAD, "Attacks | 1 | ", "Landed | 0% | ", "Damage | 0 | "),
			lines(row(attack(0, 17, 260)), true));
	}

	// ---- the mouse ----

	private static MouseEvent event(SidePanelFight.Rows r, int id, int y)
	{
		return new MouseEvent(r, id, 0, 0, 90, y, id == MouseEvent.MOUSE_CLICKED ? 1 : 0, false);
	}

	static void move(SidePanelFight.Rows r, int y)
	{
		for (MouseMotionListener l : r.getMouseMotionListeners())
		{
			l.mouseMoved(event(r, MouseEvent.MOUSE_MOVED, y));
		}
	}

	static void click(SidePanelFight.Rows r, int y)
	{
		for (MouseListener l : r.getMouseListeners())
		{
			l.mouseClicked(event(r, MouseEvent.MOUSE_CLICKED, y));
		}
	}

	private static SidePanelFight tab(SidePanelModel.Input in)
	{
		return SidePanelProbe.panel(in).fightTab;
	}

	/** The rows' ground, a pixel in from the card's right edge, at each row's top. */
	private static List<Boolean> lit(SidePanelFight tab)
	{
		SidePanelProbe.layout(tab);
		final BufferedImage img = SidePanelProbe.draw(tab.rows, 1);
		final List<Boolean> out = new ArrayList<>();
		for (int i = 0; i < tab.rows.list.size(); i++)
		{
			final int top = img.getRGB(tab.rows.getWidth() - 2, tab.rows.top(i));
			assertEquals(top, img.getRGB(tab.rows.getWidth() - 2, tab.rows.top(i + 1) - SidePanelStyle.ROW_GAP - 1));
			out.add(top == SidePanelStyle.SEGMENT_TRACK.getRGB());
		}
		return out;
	}

	@Test
	public void aClickOpensARowAndASecondClosesIt()
	{
		final SidePanelFight tab = tab(SidePanelTargetExamples.input(SidePanelTargetExamples.meleeAndBurn()));
		final SidePanelFight.Rows r = tab.rows;
		final int builds = tab.builds;
		final int closed = r.getPreferredSize().height;
		final int second = r.top(1);
		assertFalse(SidePanelProbe.drawn(r).contains("Average hit"));
		click(r, r.top(0) + 20);
		assertEquals(Collections.singleton(r.list.get(0).name), SidePanelFight.Rows.open);
		// Its own lines and bar where they were, its table under them, the rows after it lower by the table.
		final int table = r.getPreferredSize().height - closed;
		assertEquals(second + table, r.top(1));
		final List<String> drawn = SidePanelProbe.drawn(r);
		for (String line : r.list.get(0).detail.split("\n"))
		{
			for (String word : line.split("\t"))
			{
				assertTrue(word + " in " + drawn, word.isEmpty() || drawn.contains(word));
			}
		}
		assertTrue(drawn.contains(r.list.get(0).name));
		// Moving the mouse opens and closes nothing.
		move(r, r.top(1) + 5);
		move(r, r.top(0) + 5);
		move(r, 0);
		assertEquals(closed + table, r.getPreferredSize().height);
		// A second click, on its table as on its name, closes it.
		click(r, r.top(1) - 4);
		assertEquals(closed, r.getPreferredSize().height);
		assertTrue(SidePanelFight.Rows.open.isEmpty());
		assertEquals("Damage alone is laid out, the tab never built again", builds, tab.builds);
	}

	/** The ground and the hand on rows that open, neither on the thrall, damage over time, what isn't matched or the share bar. */
	@Test
	public void onlyWeaponRowsOpenAndLookIt()
	{
		final SidePanelTargetExamples.Room akkha = SidePanelTargetExamples.akkhaWithAThrall();
		SidePanelTargetExamples.fights(akkha).get(0).recordDotDamage(30, net.runelite.api.HitsplatID.BURN);
		final SidePanelModel.Input unmatched = SidePanelExamples.burn(SidePanelExamples.dead(), 80);
		((LedgerExamples.FakeScope) unmatched.scope).damage += 5_000;
		int opens = 0;
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelTargetExamples.input(akkha), unmatched})
		{
			final SidePanelFight tab = tab(in);
			final SidePanelFight.Rows r = tab.rows;
			final int closed = r.getPreferredSize().height;
			for (int i = 0; i < r.list.size(); i++)
			{
				final String name = r.list.get(i).name;
				final boolean weapon = !Arrays.asList("Thrall", "Burn", "Not matched to an attack").contains(name);
				for (int y : new int[]{r.top(i), r.top(i + 1) - 1})
				{
					move(r, y);
					assertEquals(name, weapon ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR, r.getCursor().getType());
					final List<Boolean> lit = new ArrayList<>(Collections.nCopies(r.list.size(), false));
					lit.set(i, weapon);
					assertEquals(name, lit, lit(tab));
				}
				click(r, r.top(i) + 9);
				assertEquals(name, weapon, r.getPreferredSize().height > closed);
				opens += weapon ? 1 : 0;
				SidePanelFight.Rows.open.clear();
			}
			for (int y : new int[]{0, r.top(0) - 1, r.top(r.list.size()) + 1})
			{
				move(r, y);
				assertEquals(Cursor.DEFAULT_CURSOR, r.getCursor().getType());
				click(r, y);
				assertEquals(closed, r.getPreferredSize().height);
			}
			assertFalse(lit(tab).contains(true));
			// No hover box is left on the rows.
			assertNull(r.getToolTipText());
		}
		assertEquals(5, opens);
	}

	/** A repaint as the mouse reaches or leaves a row, none while it stays on one; never a layout. */
	@Test
	public void theMouseRepaintsOnlyAsTheRowChanges()
	{
		final int[] paints = {0};
		final SidePanelFight.Rows r = new SidePanelFight.Rows(SidePanelIcons.NONE)
		{
			@Override
			public void repaint()
			{
				paints[0]++;
			}
		};
		r.set(SidePanelModel.fight(SidePanelTargetExamples.input(SidePanelTargetExamples.akkhaWithAThrall())).damage(0).rows, null, null);
		paints[0] = 0;
		assertEquals(0, SidePanelProbe.layouts(() ->
		{
			for (int y = r.top(0); y < r.top(1); y++)
			{
				move(r, y);
			}
			assertEquals(1, paints[0]);
			move(r, r.top(1));
			assertEquals(2, paints[0]);
			for (MouseListener l : r.getMouseListeners())
			{
				l.mouseExited(event(r, MouseEvent.MOUSE_EXITED, -1));
			}
			assertEquals(3, paints[0]);
		}));
	}

	/** Kept by the row's name: it stays open as the rows change places, and into the next fight; two can be open at once. */
	@Test
	public void anOpenRowIsKeptByItsName()
	{
		final SidePanelFight tab = tab(SidePanelExamples.sireWeapons());
		final SidePanelFight.Rows r = tab.rows;
		final String first = r.list.get(0).name;
		final String second = r.list.get(1).name;
		click(r, r.top(1) + 9);
		final int one = r.getPreferredSize().height;
		final List<PanelSnapshot.Source> turned = new ArrayList<>(r.list);
		Collections.swap(turned, 0, 1);
		r.set(turned, null, null);
		assertEquals(one, r.getPreferredSize().height);
		assertTrue(r.top(1) - r.top(0) > r.top(2) - r.top(1));
		click(r, r.top(1) + 9);
		assertEquals(new HashSet<>(Arrays.asList(first, second)), SidePanelFight.Rows.open);
		assertTrue(r.getPreferredSize().height > one);
		final SidePanelFight.Rows next = tab(SidePanelExamples.sireWeapons()).rows;
		assertEquals(r.getPreferredSize().height, next.getPreferredSize().height);
	}

	/** Closed by a click on its table, the mouse is over the row that moved up under it, and that one is lit. */
	@Test
	public void theRowUnderTheMouseIsLitAfterOneCloses()
	{
		final SidePanelFight tab = tab(SidePanelExamples.sireWeapons());
		final SidePanelFight.Rows r = tab.rows;
		click(r, r.top(0) + 9);
		final int y = r.top(0) + SidePanelFight.Rows.rowHeight() + 20;
		move(r, y);
		assertTrue(lit(tab).get(0));
		click(r, y);
		for (int i = 0; i < r.list.size(); i++)
		{
			assertEquals(y >= r.top(i) && y < r.top(i + 1), lit(tab).get(i));
		}
		assertTrue(lit(tab).contains(true));
	}

	/** Each side of the switch by its own rows. */
	@Test
	public void eachSideHasItsOwn()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelTargetExamples.input(SidePanelTargetExamples.yama()));
		assertTrue(lines(t.damage(0).rows.get(0).detail).stream().anyMatch(l -> l.startsWith("Damage | 673 ")));
		assertFalse(t.damage(0).rows.get(0).detail.equals(t.damage(2).rows.get(0).detail));
	}
}
