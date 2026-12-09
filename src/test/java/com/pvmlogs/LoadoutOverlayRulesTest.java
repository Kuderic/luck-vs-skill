package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.Font;
import java.util.Arrays;
import net.runelite.client.ui.FontManager;
import org.junit.Test;

/**
 * What the overlay decides outside the rows: which fonts the roles get from the
 * player's interface font, how wide the panel is, and when it's before the
 * first attack.
 */
public class LoadoutOverlayRulesTest
{
	private static LoadoutOverlay.FontRoles roles(Font body)
	{
		return LoadoutOverlay.FontRoles.of(body);
	}

	@Test
	public void regularBodyEmphasisesInBoldAndDetailsInSmall()
	{
		final Font body = FontManager.getRunescapeFont();
		final LoadoutOverlay.FontRoles f = roles(body);
		assertSame(body, f.get(LoadoutOverlay.FontRole.BODY));
		assertSame(FontManager.getRunescapeBoldFont(), f.get(LoadoutOverlay.FontRole.EMPHASIS));
		assertSame(FontManager.getRunescapeSmallFont(), f.get(LoadoutOverlay.FontRole.DETAIL));
	}

	@Test
	public void boldBodyKeepsBoldAndDetailsInRegular()
	{
		final Font body = FontManager.getRunescapeBoldFont();
		final LoadoutOverlay.FontRoles f = roles(body);
		assertSame(body, f.get(LoadoutOverlay.FontRole.EMPHASIS));
		assertSame(FontManager.getRunescapeFont(), f.get(LoadoutOverlay.FontRole.DETAIL));
	}

	@Test
	public void smallBodyIsSmallThroughout()
	{
		final Font body = FontManager.getRunescapeSmallFont();
		final LoadoutOverlay.FontRoles f = roles(body);
		assertSame(body, f.get(LoadoutOverlay.FontRole.BODY));
		assertSame(body, f.get(LoadoutOverlay.FontRole.EMPHASIS));
		assertSame(body, f.get(LoadoutOverlay.FontRole.DETAIL));
	}

	@Test
	public void anyOtherFontEmphasisesByBoldingItself()
	{
		final Font body = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
		final LoadoutOverlay.FontRoles f = roles(body);
		assertTrue(f.get(LoadoutOverlay.FontRole.EMPHASIS).isBold());
		assertEquals(body.getFamily(), f.get(LoadoutOverlay.FontRole.EMPHASIS).getFamily());
		assertEquals(14, f.get(LoadoutOverlay.FontRole.EMPHASIS).getSize());
		assertSame(body, f.get(LoadoutOverlay.FontRole.DETAIL));
	}

	@Test
	public void aRunescapeFontAtAnotherSizeCountsAsAnyOther()
	{
		// RuneLite allows the built-in fonts at any size; the bold and small fonts only come at 16.
		final Font body = FontManager.getRunescapeFont().deriveFont(20f);
		final LoadoutOverlay.FontRoles f = roles(body);
		assertEquals(20, f.get(LoadoutOverlay.FontRole.EMPHASIS).getSize());
		assertTrue(f.get(LoadoutOverlay.FontRole.EMPHASIS).isBold());
		assertSame(body, f.get(LoadoutOverlay.FontRole.DETAIL));
	}

	@Test
	public void widthIsTheWidestRowPlusTwentyHeldTo129And400()
	{
		assertEquals(129, LoadoutOverlay.width(0));
		assertEquals(129, LoadoutOverlay.width(109));
		assertEquals(130, LoadoutOverlay.width(110));
		assertEquals(220, LoadoutOverlay.width(200));
		assertEquals(400, LoadoutOverlay.width(380));
		assertEquals(400, LoadoutOverlay.width(900));
	}

	// ---- before the first attack ----

	private static Fight fight()
	{
		return new Fight("Vardorvis", NpcIds.GOBLIN, 1, 100, 0L, null, 0);
	}

	@Test
	public void aNewRoomIsBeforeTheFirstAttackWhileTheLastOneIsStillOnShow()
	{
		final Encounter last = new Encounter("Duke Sucellus", null, 0L);
		final Fight old = fight();
		old.recordAttackMade(false);
		last.add(old);
		// The new fight's room has nothing in it yet, so getDisplayEncounter still returns the last room.
		final Fight now = fight();
		new Encounter("Vardorvis", null, 0L).add(now);
		assertTrue(LoadoutOverlay.isBeforeFirstAttack(now, last));
	}

	@Test
	public void theFirstFightOfTheSessionIsBeforeTheFirstAttack()
	{
		final Encounter room = new Encounter("Vardorvis", null, 0L);
		final Fight now = fight();
		room.add(now);
		assertTrue(LoadoutOverlay.isBeforeFirstAttack(now, room));
		assertTrue(LoadoutOverlay.isBeforeFirstAttack(now, null));
	}

	@Test
	public void oneAttackEndsIt()
	{
		final Encounter room = new Encounter("Vardorvis", null, 0L);
		final Fight now = fight();
		room.add(now);
		now.recordAttackMade(false);
		assertFalse(LoadoutOverlay.isBeforeFirstAttack(now, room));
	}

	@Test
	public void aNewAddInARoomUnderWayIsNotBeforeTheFirstAttack()
	{
		// Otherwise the panel would blink back to the loadout on every add in a grouped room.
		final Encounter room = new Encounter("Nylocas", null, 0L);
		final Fight first = fight();
		first.recordAttackMade(false);
		room.add(first);
		final Fight next = fight();
		room.add(next);
		assertFalse(LoadoutOverlay.isBeforeFirstAttack(next, room));
	}

	@Test
	public void anEndedFightIsNeverBeforeTheFirstAttack()
	{
		final Fight done = fight();
		done.recordAttackMade(false);
		done.end(true, 1L);
		assertFalse(LoadoutOverlay.isBeforeFirstAttack(done, null));
		assertFalse(LoadoutOverlay.isBeforeFirstAttack(null, null));
	}

	// ---- built once a tick (T-016) ----

	@Test
	public void twoFramesInOneTickBuildOnce()
	{
		final LoadoutOverlay.OncePerKey<String> lines = new LoadoutOverlay.OncePerKey<>();
		final int[] built = {0};
		final java.util.function.Supplier<String> build = () -> "lines " + ++built[0];
		assertEquals("lines 1", lines.get(Arrays.asList(1000, "Vardorvis", 370), build));
		assertEquals("lines 1", lines.get(Arrays.asList(1000, "Vardorvis", 370), build));
		assertEquals(1, lines.builds());
		// A splat landing within the tick changes the key, and so does the next tick.
		assertEquals("lines 2", lines.get(Arrays.asList(1000, "Vardorvis", 388), build));
		assertEquals("lines 3", lines.get(Arrays.asList(1001, "Vardorvis", 388), build));
		assertEquals(3, lines.builds());
	}

	@Test
	public void nothingToShowIsKeptToo()
	{
		final LoadoutOverlay.OncePerKey<String> lines = new LoadoutOverlay.OncePerKey<>();
		assertNull(lines.get(Arrays.asList(1000), () -> null));
		assertNull(lines.get(Arrays.asList(1000), () -> "built again"));
		assertEquals(1, lines.builds());
	}

	// ---- the loadout's name (T-016; T-071: a cast is its spell) ----

	@Test
	public void theLoadoutIsNamedForTheWeaponOrTheSpellCast()
	{
		assertEquals("Abyssal tentacle", CombatCalc.attackName("Abyssal tentacle", null));
		assertEquals("Fire Surge", CombatCalc.attackName("Purging staff", "Fire Surge"));
		assertEquals("Ice Barrage", CombatCalc.attackName(null, "Ice Barrage"));
		assertEquals("Unarmed", CombatCalc.attackName(null, null));
	}

	// ---- trip totals ----

	@Test
	public void tripKeepsThrallAndDotDamageUntilReset()
	{
		final SessionTotals trip = new SessionTotals(0L);
		trip.recordThrallDamage(80);
		trip.recordThrallDamage(4);
		trip.recordDotDamage(10);
		trip.recordDotDamage(-3);
		assertEquals(84, trip.getThrallDamage());
		assertEquals(10, trip.getDotDamage());
		// Kept out of damage dealt, as Fight keeps them.
		assertEquals(0, trip.getDamageDealt());
		trip.reset(1L);
		assertEquals(0, trip.getThrallDamage());
		assertEquals(0, trip.getDotDamage());
	}

	// ---- fitting the attack's name to a width the player saved (Eric, 2026-10-26) ----

	private static LoadoutOverlay.Row name(String left, String shortLeft)
	{
		return new LoadoutOverlay.Row(left, "5.5 DPS", LoadoutOverlay.FontRole.EMPHASIS, LoadoutOverlay.FontRole.EMPHASIS,
			LedgerRows.Colour.NEUTRAL, LedgerRows.Colour.NEUTRAL, shortLeft);
	}

	/** 7 px a character. */
	private static int sevens(String text)
	{
		return text.length() * 7;
	}

	@Test
	public void aNameThatFitsIsLeftAlone()
	{
		final LoadoutOverlay.Row row = name("Abyssal tentacle", "Abyssal tentacle");
		// 112 + 49 + the 6 px gap + the 8 px border = 175.
		assertSame(row, LoadoutOverlay.fit(row, LoadoutOverlayRulesTest::sevens, 49, 175));
	}

	@Test
	public void aNameTooWideForTheSavedWidthIsCutRatherThanWrapped()
	{
		final LoadoutOverlay.Row row = name("Abyssal tentacle", "Abyssal tentacle");
		assertEquals("Abyssal tent\u2026", LoadoutOverlay.fit(row, LoadoutOverlayRulesTest::sevens, 49, 154).left);
		// Only the name changes.
		assertEquals("5.5 DPS", LoadoutOverlay.fit(row, LoadoutOverlayRulesTest::sevens, 49, 154).right);
	}

	@Test
	public void aSpellTooWideIsCutLikeAnyName()
	{
		// T-071: the spell is the whole name now, so there is no shorter form to fall back to before it's cut.
		final LoadoutOverlay.Row row = LoadoutOverlay.loadout(spell("Fire Surge"), false).get(0);
		assertEquals("Fire Surge", row.shortLeft);
		assertSame(row, LoadoutOverlay.fit(row, LoadoutOverlayRulesTest::sevens, 49, 175));
		assertEquals("Fire\u2026", LoadoutOverlay.fit(row, LoadoutOverlayRulesTest::sevens, 49, 98).left);
	}

	private static LoadoutOverlay.Loadout spell(String attack)
	{
		final LoadoutOverlay.Loadout l = new LoadoutOverlay.Loadout();
		l.attack = attack;
		l.dps = 5.5;
		return l;
	}

	@Test
	public void aRowWithNoShortFormIsLeftToRuneLite()
	{
		final LoadoutOverlay.Row row = new LoadoutOverlay.Row(" thrall dmg", "80", LoadoutOverlay.FontRole.DETAIL,
			LoadoutOverlay.FontRole.DETAIL, LedgerRows.Colour.NEUTRAL, LedgerRows.Colour.NEUTRAL);
		assertSame(row, LoadoutOverlay.fit(row, LoadoutOverlayRulesTest::sevens, 14, 60));
	}

	@Test
	public void damageExpectedFallsBackToDamageRatherThanRunIntoItsFigures()
	{
		// One word, so RuneLite can't wrap it: it would draw over "688/778".
		final LoadoutOverlay.Row row = new LoadoutOverlay.Row("Damage/expected", "688/778", LoadoutOverlay.FontRole.EMPHASIS,
			LoadoutOverlay.FontRole.EMPHASIS, LedgerRows.Colour.NEUTRAL, LedgerRows.Colour.COST, "Damage");
		// 105 + 49 + 6 + 8 = 168 fits; one pixel less and it reads "Damage".
		assertSame(row, LoadoutOverlay.fit(row, LoadoutOverlayRulesTest::sevens, 49, 168));
		assertEquals("Damage", LoadoutOverlay.fit(row, LoadoutOverlayRulesTest::sevens, 49, 167).left);
	}

	@Test
	public void withNoSavedWidthTheCapIsTheLimit()
	{
		assertEquals(LoadoutOverlay.MAX_WIDTH, LoadoutOverlay.savedWidth(null));
		assertEquals(LoadoutOverlay.MAX_WIDTH, LoadoutOverlay.savedWidth(new java.awt.Dimension(0, 0)));
		assertEquals(180, LoadoutOverlay.savedWidth(new java.awt.Dimension(180, 0)));
	}

	// ---- T-030: the spec's two rows are no wider than the one they replace ----

	// ---- T-029: Luck's band gives up its seconds on a narrow panel ----

	@Test
	public void luckDropsItsSecondsWhenThePanelIsTooNarrow()
	{
		final LoadoutOverlay.Row luck = new LoadoutOverlay.Row("Luck", "bottom 20% (14 s slower)", LoadoutOverlay.FontRole.EMPHASIS,
			LoadoutOverlay.FontRole.EMPHASIS, LedgerRows.Colour.NEUTRAL, LedgerRows.Colour.COST, null, "bottom 20%");
		// 4 + 24 characters at 7 px, the 6 px gap and the 8 px border: 210.
		assertSame(luck, LoadoutOverlay.fit(luck, LoadoutOverlayRulesTest::sevens, LoadoutOverlayRulesTest::sevens,
			210));
		final LoadoutOverlay.Row narrow = LoadoutOverlay.fit(luck, LoadoutOverlayRulesTest::sevens,
			LoadoutOverlayRulesTest::sevens, 209);
		assertEquals("bottom 20%", narrow.right);
		assertEquals("Luck", narrow.left);
		assertEquals(LedgerRows.Colour.COST, narrow.rightColour);
	}
}
