package com.pvmlogs;

import net.runelite.client.plugins.specialcounter.SpecialWeapon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * T-085: each weapon or spell row on the Damage card shows its DPS, its damage over the time spent attacking with it,
 * beside its expected DPS; a tooltip has its details. Not for specials or damage over time, nor for a
 * kill with no timeline.
 */
public class SidePanelWeaponDpsTest
{
	/** T-275: a row's DPS while attacking, from its hover (group 1) or the expected beside it (group 2); null for none. */
	static String dps(PanelSnapshot.Source s, int group)
	{
		final java.util.regex.Matcher m = java.util.regex.Pattern.compile(
			"While attacking: ([0-9.,]+) DPS(?: · expected ([0-9.,]+))?").matcher(s.tooltip == null ? "" : s.tooltip);
		return m.find() ? m.group(group) : null;
	}

	private static PanelSnapshot.Source row(PanelSnapshot.FightTab tab, String name, boolean special)
	{
		for (PanelSnapshot.Source s : tab.damage.rows)
		{
			if (s.name.equals(special ? name + SidePanelModel.SPEC : name))
			{
				return s;
			}
		}
		return null;
	}

	private static SidePanelModel.WeaponRow weapon(SidePanelModel.Input in, String name, boolean special)
	{
		for (SidePanelModel.WeaponRow w : SidePanelWeaponRows.rows(in.view))
		{
			if (w.name.equals(name) && w.special == special)
			{
				return w;
			}
		}
		return null;
	}

	// ---- the time spent attacking with each weapon ----

	@Test
	public void aWeaponsTimeIsItsAttacksTimesItsSpeed()
	{
		final SidePanelModel.Input sire = SidePanelExamples.sireWeapons();
		assertEquals(12 * 4, weapon(sire, "Scorching bow", false).ticks);
		assertEquals(30 * 4, weapon(sire, "Emberlight", false).ticks);
		assertEquals(2 * 4, weapon(sire, "Emberlight", true).ticks);
		// The lost ticks between the stretches (8 and 4) are nobody's.
		final SidePanelModel.Input leviathan = SidePanelExamples.leviathanWeapons();
		assertEquals(40 * 5, weapon(leviathan, "Twisted bow", false).ticks);
		assertEquals(30 * 2, weapon(leviathan, "Toxic blowpipe", false).ticks);
	}

	@Test
	public void aSwitchBeforeTheCooldownEndsGivesTheFirstWeaponOnlyTheTicksItHeld()
	{
		// A bow (5 ticks) thrown at 0, a blowpipe at 2 (switched before the bow's cooldown ended), idle at 4 and 5, the
		// bow again at 6 and to the end.
		final byte a = FightTimeline.ATTACK;
		final byte c = FightTimeline.COOLDOWN;
		final byte l = FightTimeline.NONE;
		final byte[] states = {a, c, a, c, l, l, a, c, c, c, c};
		final List<FightTimeline.Attack> attacks = Arrays.asList(new FightTimeline.Attack(100),
			new FightTimeline.Attack(102), new FightTimeline.Attack(106));
		// T-200: all landed (an expectation booked); one thrown and not landed yet counts no ticks.
		for (FightTimeline.Attack k : attacks)
		{
			k.mean = 10;
		}
		final FightTimeline.View view = new FightTimeline.View(100, states, attacks);
		assertEquals(2, SidePanelWeaponRows.ticks(view, 0, SidePanelWeaponRows.lastLanded(view)));
		assertEquals(2, SidePanelWeaponRows.ticks(view, 1, SidePanelWeaponRows.lastLanded(view)));
		assertEquals(5, SidePanelWeaponRows.ticks(view, 2, SidePanelWeaponRows.lastLanded(view)));
	}

	@Test
	public void overAFightTheTicksAreTheTimeSpentAttacking()
	{
		// Every tick the timeline drew as an attack or cooldown is one weapon's, once.
		final SidePanelModel.Input in = SidePanelExamples.leviathanWeapons();
		int sum = 0;
		for (SidePanelModel.WeaponRow w : SidePanelWeaponRows.rows(in.view))
		{
			sum += w.ticks;
		}
		int attacking = 0;
		for (byte s : in.view.states)
		{
			attacking += s == FightTimeline.ATTACK || s == FightTimeline.SPECIAL || s == FightTimeline.COOLDOWN ? 1 : 0;
		}
		assertEquals(attacking, sum);
	}

	@Test
	public void theCachedSumsCountTheSameTicks()
	{
		// The panel keeps the rows' sums between snapshots (T-046): the same ticks as adding up the whole list.
		final SidePanelModel.Input in = SidePanelExamples.leviathanWeapons();
		final List<SidePanelModel.WeaponRow> cached = new SidePanelWeaponRows().rows("key", in.view);
		for (SidePanelModel.WeaponRow w : cached)
		{
			assertEquals(w.name, weapon(in, w.name, w.special).ticks, w.ticks);
		}
	}

	// ---- the rows ----

	@Test
	public void eachWeaponRowShowsItsRateWhileAttacking()
	{
		final PanelSnapshot.FightTab tab = SidePanelModel.fight(SidePanelExamples.sireWeapons());
		final PanelSnapshot.Source ember = row(tab, "Emberlight", false);
		// T-277 (Eric: "one of the best parts of my plugin was showing dps breakdown per weapon"): the row's rate while
		// attacking, 620 over 120 ticks (72 s), against expected 546 over the same; shorter forms for a narrow row.
		assertEquals("8.6 dps · exp 7.6", ember.sub);
		assertEquals(Arrays.asList("8.6 · exp 7.6", "8.6 dps"), ember.subShort);
		assertTrue(ember.rate);
		assertEquals("75%", ember.share);
		// The same figures as the hover's "While attacking" line.
		assertEquals("8.6", dps(ember, 1));
		assertEquals("7.6", dps(ember, 2));
		// A special has no rate: its own words, as T-276 left them (this one drains on landing).
		final PanelSnapshot.Source spec = row(tab, "Emberlight", true);
		assertFalse(spec.rate);
		assertFalse(spec.sub, spec.sub.contains("dps"));
		final PanelSnapshot.Source bow = row(tab, "Scorching bow", false);
		assertEquals("5.4", dps(bow, 1));
		assertEquals("5.6", dps(bow, 2));
		final PanelSnapshot.FightTab lev = SidePanelModel.fight(SidePanelExamples.leviathanWeapons());
		assertNotNull(dps(row(lev, "Twisted bow", false), 1));
		assertNotNull(dps(row(lev, "Toxic blowpipe", false), 1));
	}

	@Test
	public void specialsAndDamageOverTimeHaveNone()
	{
		final PanelSnapshot.FightTab tab = SidePanelModel.fight(SidePanelExamples.sireWeapons());
		final PanelSnapshot.Source spec = row(tab, "Emberlight", true);
		assertNull(dps(spec, 1));
		// T-112 item 6: Emberlight drains on landing, so it reads its landing.
		assertEquals("2 specs (100% landed, chance 80%)", spec.sub);
		assertTrue(spec.tooltip, spec.tooltip.endsWith("<br>A special costs energy, not time, so it has no DPS."));
		// T-255: a burn row (the 2:17 kill's thrall row is gone with the XP check).
		final PanelSnapshot.Source burn = row(SidePanelModel.fight(SidePanelExamples.burn(SidePanelExamples.dead(), 80)),
			"Burn", false);
		assertNotNull(burn);
		assertNull(dps(burn, 1));
		assertNull(burn.tooltip);
	}

	@Test
	public void underTheStatsWarningNoExpected()
	{
		final SidePanelModel.Input in = SidePanelExamples.sireWeapons();
		in.warning = "two versions share this HP";
		final PanelSnapshot.Source ember = row(SidePanelModel.fight(in), "Emberlight", false);
		assertEquals("8.6", dps(ember, 1));
		assertNull(dps(ember, 2));
		assertEquals("8.6 dps", ember.sub);
		assertTrue(ember.subShort.isEmpty());
		assertFalse(ember.tooltip, ember.tooltip.contains("expected"));
	}

	@Test
	public void aRowWithNoTicksHasNoDps()
	{
		// Rows read without their view (no ticks): no DPS rather than a wrong one.
		final SidePanelModel.WeaponRow w = new SidePanelModel.WeaponRow();
		w.name = "Abyssal tentacle";
		w.attacks = 10;
		w.damage = 200;
		final SidePanelModel.Input in = SidePanelExamples.dead();
		in.weaponRows = new ArrayList<>(java.util.Collections.singletonList(w));
		in.view = null;
		final PanelSnapshot.Source s = SidePanelModel.fight(in).damage.rows.get(0);
		assertEquals("Abyssal tentacle", s.name);
		assertNull(dps(s, 1));
	}

	// ---- the tooltip ----

	@Test
	public void theTooltipHasTheDetails()
	{
		final String tip = row(SidePanelModel.fight(SidePanelExamples.sireWeapons()), "Emberlight", false).tooltip;
		// T-276: one idea a line, the same order on every row; plain text, so tip() leaves no tag showing.
		// 30 attacks, 25 landed: the pattern has a miss in every 6; expected to land 82% of the time less the 0 rolls.
		assertEquals("Emberlight<br>Damage 620 · expected 546 (75% of yours)<br>Hit 25 of 30 (83%) · expected 82%<br>"
			+ "Average hit 24.8 · biggest 40 of max 46<br>While attacking: 8.6 DPS · expected 7.6 (1:12)<br>"
			+ "Its DPS counts its own attacks × speed, not dodge time.", tip);
		assertEquals("<html>" + tip + "</html>", SidePanelStyle.tip(tip));
	}

	@Test
	public void theRowsTooltipAndHover()
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.sireWeapons())));
		final SidePanelFight.Rows rows = panel.fightTab().rows();
		SidePanelProbe.draw(panel.fightTab(), 1);
		final int y = rowY(rows, 0);
		assertTrue(rows.getToolTipText(move(rows, y)).contains("Emberlight"));
		rows.dispatchEvent(move(rows, y));
		assertEquals(0, rows.hovered());
		rows.dispatchEvent(new java.awt.event.MouseEvent(rows, java.awt.event.MouseEvent.MOUSE_EXITED, 0L, 0, 2, y, 0,
			false));
		assertEquals(-1, rows.hovered());
		// A burn's row has no details, so no hover.
		final PvmPerformancePanel other = new PvmPerformancePanel(null, null, null, null);
		other.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.burn(SidePanelExamples.dead(), 80))));
		final SidePanelFight.Rows withBurn = other.fightTab().rows();
		SidePanelProbe.draw(other.fightTab(), 1);
		final int last = rowY(withBurn, withBurn.rows().size() - 1);
		assertNull(withBurn.getToolTipText(move(withBurn, last)));
		withBurn.dispatchEvent(move(withBurn, last));
		assertEquals(-1, withBurn.hovered());
	}

	private static int rowY(SidePanelFight.Rows rows, int i)
	{
		for (int y = 0; y < rows.getHeight(); y++)
		{
			if (rows.rowAt(y) == i)
			{
				return y + 3;
			}
		}
		throw new AssertionError("no row " + i);
	}

	private static java.awt.event.MouseEvent move(java.awt.Component c, int y)
	{
		return new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_MOVED, 0L, 0, 20, y, 0, false);
	}

	// ---- fit, and no lag ----

	/** The card's weapon rows' sub-lines as drawn, after a render at {@code scale} with Smooth on or off. */
	private static List<String> drawn(SidePanelModel.Input in, boolean smooth, double scale, boolean larger)
	{
		return drawn(in, smooth, scale, larger, true);
	}

	/**
	 * {@code everyText}: every text in the rows must fit; else only the sub-lines (T-112 item 6: CI's Smooth font cuts a
	 * long weapon name like "Dragon warhammer" on its name line, which this task doesn't change).
	 */
	private static List<String> drawn(SidePanelModel.Input in, boolean smooth, double scale, boolean larger,
		boolean everyText)
	{
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelModel.fight(in)));
		p.setText(larger, smooth);
		try
		{
			final List<String> drawn = new ArrayList<>();
			SidePanelFold.drawn = drawn;
			try
			{
				SidePanelProbe.draw(p.fightTab(), scale);
			}
			finally
			{
				SidePanelFold.drawn = null;
			}
			final SidePanelFight.Rows rows = p.fightTab().rows();
			final List<String> out = new ArrayList<>(rows.subs);
			for (String sub : out)
			{
				assertTrue(smooth + " " + scale + ": " + sub + " => " + drawn, drawn.contains(sub));
			}
			if (everyText)
			{
				for (PanelSnapshot.Source r : rows.rows())
				{
					// T-276: a special's name is drawn as the weapon's and its "(spec)".
					final boolean spec = r.name.endsWith(SidePanelModel.SPEC);
					assertTrue(smooth + " " + scale + ": " + r.name + " => " + drawn, drawn.contains(spec ? r.name.substring(0,
						r.name.length() - SidePanelModel.SPEC.length()) : r.name) && (!spec || drawn.contains(SidePanelModel.SPEC)));
				}
			}
			return out;
		}
		finally
		{
			SidePanelStyle.setText(false, false);
		}
	}

	@Test
	public void everyRowFitsAt1xAnd2xInBothFonts()
	{
		for (boolean smooth : new boolean[]{false, true})
		{
			for (double scale : new double[]{1, 2})
			{
				drawn(SidePanelExamples.sireWeapons(), smooth, scale, false);
				drawn(SidePanelExamples.leviathanWeapons(), smooth, scale, false);
			}
		}
	}

	/**
	 * T-112 item 6: a spec row's sub-line reads "1 spec (expected 36 dmg)", the DPS rows' form with the unit, not "1 spec ·
	 * expected 36" (read as 1 × 36). It fits beside the damage and share at 1× in every text setting, or takes its shorter
	 * form, "(exp 36)". The unmatched row reads "weapon damage (expected N)", or "(exp N)" where that doesn't fit.
	 */
	@Test
	public void aSpecRowsExpectedIsInBracketsWithItsUnit()
	{
		// The fixture's special as a Bandos godsword: it drains by the damage dealt, so it keeps the damage form.
		final SidePanelModel.Input in = withSpecial(SidePanelExamples.sireWeapons(), "Bandos godsword",
			net.runelite.api.gameval.ItemID.BGS, 2, 2);
		final PanelSnapshot.Source spec = row(SidePanelModel.fight(in), "Bandos godsword", true);
		assertEquals("exp 44 · 2 specs", spec.sub);
		assertEquals(Arrays.asList("2 specs"), spec.subShort);
		// One spec: the same row, its damage and expected as they were (so no unmatched row), as one special.
		final SidePanelModel.Input one = withSpecial(SidePanelExamples.sireWeapons(), "Voidwaker", -1, 1, 1);
		final PanelSnapshot.FightTab tab = SidePanelModel.fight(one);
		final PanelSnapshot.Source v = row(tab, "Voidwaker", true);
		assertEquals("exp 44 · 1 spec", v.sub);
		fitsInEverySetting(one, tab, v);
	}

	/**
	 * T-112 item 6 (Eric, 06:52): a special that drains on landing (the Dragon warhammer, elder maul, Arclight family,
	 * accursed sceptre, Tonalztics) reads what landed against its chance; the damage stays on the right.
	 */
	@Test
	public void aSpecialThatDrainsOnLandingReadsItsLanding()
	{
		// The fixture's Emberlight specials: both landed, at 80% each (T-151: a successful 0 is pushed to 1).
		final PanelSnapshot.Source ember = row(SidePanelModel.fight(SidePanelExamples.sireWeapons()), "Emberlight", true);
		assertEquals("2 specs (100% landed, chance 80%)", ember.sub);
		assertEquals(Arrays.asList("2 specs (100% landed, chance 80%)", "100% landed (chance 80%)", "2 specs (100% landed)",
			"2 specs"), ember.subShort);
		// A warhammer: two specs, one landed.
		final SidePanelModel.Input dwh = withSpecial(SidePanelExamples.sireWeapons(), "Dragon warhammer",
			net.runelite.api.gameval.ItemID.DRAGON_WARHAMMER, 2, 1);
		final PanelSnapshot.FightTab tab = SidePanelModel.fight(dwh);
		final PanelSnapshot.Source two = row(tab, "Dragon warhammer", true);
		assertEquals("2 specs (50% landed, chance 80%)", two.sub);
		assertEquals("47", two.damage);
		fitsInEverySetting(dwh, tab, two);
		// One spec, landed and missed.
		assertEquals("1 spec (landed, chance 80%)", row(SidePanelModel.fight(withSpecial(SidePanelExamples
			.sireWeapons(), "Elder maul", net.runelite.api.gameval.ItemID.ELDER_MAUL, 1, 1)), "Elder maul", true).sub);
		final SidePanelModel.Input missed = withSpecial(SidePanelExamples.sireWeapons(), "Elder maul",
			net.runelite.api.gameval.ItemID.ELDER_MAUL, 1, 0);
		final PanelSnapshot.FightTab missedTab = SidePanelModel.fight(missed);
		final PanelSnapshot.Source m = row(missedTab, "Elder maul", true);
		assertEquals("1 spec (missed, chance 80%)", m.sub);
		fitsInEverySetting(missed, missedTab, m);
		// Under the stats warning, no chance: only what landed.
		dwh.warning = "two versions share this HP";
		assertEquals("2 specs (50% landed)", row(SidePanelModel.fight(dwh), "Dragon warhammer", true).sub);
	}

	@Test
	public void theSplitComesFromDrainRule()
	{
		assertTrue(DrainRule.drainsOnLanding(SpecialWeapon.DRAGON_WARHAMMER));
		assertTrue(DrainRule.drainsOnLanding(SpecialWeapon.ELDER_MAUL));
		assertTrue(DrainRule.drainsOnLanding(SpecialWeapon.ARCLIGHT));
		assertTrue(DrainRule.drainsOnLanding(SpecialWeapon.DARKLIGHT));
		assertTrue(DrainRule.drainsOnLanding(SpecialWeapon.EMBERLIGHT));
		assertTrue(DrainRule.drainsOnLanding(SpecialWeapon.ACCURSED_SCEPTRE));
		assertTrue(DrainRule.drainsOnLanding(SpecialWeapon.TONALZTICS_OF_RALOS));
		for (SpecialWeapon w : new SpecialWeapon[]{SpecialWeapon.BANDOS_GODSWORD, SpecialWeapon.BONE_DAGGER,
			SpecialWeapon.DORGESHUUN_CROSSBOW, SpecialWeapon.BARRELCHEST_ANCHOR, SpecialWeapon.SEERCULL,
			SpecialWeapon.EYE_OF_AYAK, null})
		{
			assertFalse(String.valueOf(w), DrainRule.drainsOnLanding(w));
		}
		// Every landing one drains; and RuneLite's item ids find them.
		for (SpecialWeapon w : SpecialWeapon.values())
		{
			assertTrue(w.name(), !DrainRule.drainsOnLanding(w) || DrainRule.drains(w));
			assertEquals(w, SidePanelModel.specialWeapon(w.getItemID()[0]));
		}
		assertNull(SidePanelModel.specialWeapon(-1));
	}

	/** The fixture with its special row as this weapon: {@code attacks} specials, {@code landed} of them landing. */
	private static SidePanelModel.Input withSpecial(SidePanelModel.Input in, String name, int itemId, int attacks,
		int landed)
	{
		in.weaponRows = new ArrayList<>(in.weaponRows != null ? in.weaponRows : SidePanelWeaponRows.rows(in.view));
		final SidePanelModel.WeaponRow w = in.weaponRows.stream().filter(r -> r.special).findFirst().orElse(null);
		assertNotNull(w);
		final double chance = w.landedKnown == 0 ? 0 : w.landedExpected / w.landedKnown;
		w.name = name;
		w.itemId = itemId;
		w.attacks = attacks;
		w.landed = landed;
		w.landedKnown = attacks;
		w.landedExpected = chance * attacks;
		return in;
	}

	/** At 1× in every text setting the row is never cut, and shows one of its forms. */
	private static void fitsInEverySetting(SidePanelModel.Input in, PanelSnapshot.FightTab tab, PanelSnapshot.Source v)
	{
		final int at = tab.damage.rows.indexOf(v);
		for (boolean larger : new boolean[]{false, true})
		{
			for (boolean smooth : new boolean[]{false, true})
			{
				// drawn() fails on a cut text; what's shown is one of the row's forms.
				final String shown = drawn(in, smooth, 1, larger, false).get(at);
				assertTrue(larger + " " + smooth + ": " + shown, shown.equals(v.sub) || v.subShort.contains(shown));
				System.out.println("T-112 " + v.name + ", larger " + larger + ", smooth " + smooth + ": " + shown);
			}
		}
	}

	@Test
	public void theUnmatchedRowsExpectedIsInBrackets()
	{
		for (PanelSnapshot.Source s : SidePanelModel.fight(SidePanelExamples.sireWeapons()).damage.rows)
		{
			assertFalse(s.sub, s.sub.contains(" · expected"));
		}
		final PanelSnapshot.Source unmatched = SidePanelModel.fight(SidePanelExamples.sireWeapons()).damage.rows.stream()
			.filter(r -> r.name.equals("Not matched to an attack")).findFirst().orElse(null);
		if (unmatched != null)
		{
			assertTrue(unmatched.sub, unmatched.sub.matches("weapon damage \\(average -?[0-9,]+\\)"));
		}
	}

	@Test
	public void theCardsWeaponRowsShareOneForm()
	{
		// T-277: each card's rate rows are drawn in one form, the longest that fits them all ("8.6 dps · exp 7.6", then
		// "8.6 · exp 7.6", then "8.6 dps"), as before T-275.
		for (boolean smooth : new boolean[]{false, true})
		{
			for (double scale : new double[]{1, 2})
			{
				for (boolean larger : new boolean[]{false, true})
				{
					for (SidePanelModel.Input in : Arrays.asList(SidePanelExamples.sireWeapons(),
						SidePanelExamples.leviathanWeapons()))
					{
						final PanelSnapshot.FightTab tab = SidePanelModel.fight(in);
						final List<String> shown = drawn(in, smooth, scale, larger);
						int form = -1;
						for (int i = 0; i < tab.damage.rows.size(); i++)
						{
							final PanelSnapshot.Source s = tab.damage.rows.get(i);
							if (!s.rate || s.subShort.isEmpty())
							{
								continue;
							}
							final List<String> forms = new ArrayList<>();
							forms.add(s.sub);
							forms.addAll(s.subShort);
							final int f = forms.indexOf(shown.get(i));
							assertTrue(shown.get(i), f >= 0);
							assertTrue(smooth + " " + scale + " " + larger + ": " + shown, form < 0 || form == f);
							form = f;
						}
					}
				}
			}
		}
	}

	@Test
	public void builtOnceAndUpdatedInPlace()
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.sireWeapons())));
		final SidePanelFight tab = panel.fightTab();
		SidePanelProbe.draw(tab, 1);
		final int builds = tab.builds();
		final SidePanelFight.Rows rows = tab.rows();
		final int height = rows.getHeight();
		for (int i = 0; i < 10; i++)
		{
			panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.sireWeapons())));
		}
		assertEquals(builds, tab.builds());
		assertSame(rows, tab.rows());
		assertEquals(height, rows.getPreferredSize().height);
	}

	private static <T> List<T> all(Container c, Class<T> type)
	{
		final List<T> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (type.isInstance(k))
			{
				out.add(type.cast(k));
			}
			if (k instanceof Container)
			{
				out.addAll(all((Container) k, type));
			}
		}
		return out;
	}
}
