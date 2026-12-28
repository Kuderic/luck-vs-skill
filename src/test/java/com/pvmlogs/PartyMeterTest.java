package com.pvmlogs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.After;
import org.junit.Test;

/** T-320: the party's table on the screen. */
public class PartyMeterTest
{
	private static final Graphics2D G = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics();

	@After
	public void theSwitchBack()
	{
		SidePanelFight.useTarget(SidePanelModel.DEFAULT_TARGET);
	}

	private static List<String> names(PanelSnapshot.PartyTab t)
	{
		return t.rows.stream().map(r -> r.name).collect(Collectors.toList());
	}

	@Test
	public void theCells()
	{
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.maidenFive(), -1);
		assertArrayEquals(new String[]{"Corvane Ashe", "742", "9.5", "11.3", "-16%"}, PartyOverlay.cells(t.row(14)));
		// An older version's whole-room figures, marked.
		assertEquals("~10.6", PartyOverlay.cells(t.row(12))[2]);
		// Not sharing: estimated from the splats seen, with no expected.
		final PanelSnapshot.PartyRow wren = t.rows.stream().filter(r -> r.estimate).findFirst().get();
		assertArrayEquals(new String[]{"Wren", "~560", "~7.2", "", ""}, PartyOverlay.cells(wren));
		// Sharing, with nothing expected yet: no figure and no colour, not a zero.
		final SidePanelParty.Input in = PartyMeterExamples.yamaDuo();
		in.members.get(1).figures.b[2] = 0;
		final String[] cells = PartyOverlay.cells(PvmPerformancePanel.table(in, -1).row(11));
		assertArrayEquals(new String[]{"", ""}, new String[]{cells[3], cells[4]});
	}

	@Test
	public void eachRowHasItsPictureOrItsColour()
	{
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.maidenFive(), -1);
		for (long id : new long[]{SidePanelParty.YOU_ID, 11, 12})
		{
			assertNotNull(t.row(id).avatar);
		}
		assertNotNull(t.rows.stream().filter(r -> r.estimate).findFirst().get().avatar);
		final int height = G.getFontMetrics().getHeight() + 4;
		// Corvane Ashe is fourth by DPS, two lines down for the title and the heads, and has no picture.
		assertEquals(t.row(14).colour.getRGB(), PartyOverlay.paint(G, t).getRGB(height / 2, 5 * height + height / 2));
	}

	@Test
	public void onlyWithSomeoneElseSharingOnThisFight()
	{
		final SidePanelParty.Input in = PartyMeterExamples.maidenFive();
		assertNotNull(PvmPerformancePanel.table(in, -1));
		// You alone at it, whoever else is in the party and whether or not they share elsewhere: no table.
		in.members.removeIf(m -> !m.you);
		assertNull(PvmPerformancePanel.table(in, -1));
		// No room on show.
		in.members.clear();
		assertNull(PvmPerformancePanel.table(in, -1));
		assertNull(new PartyOverlay(null).draw(G, null));
	}

	@Test
	public void aMemberWhoIsntInTheFightHasNoRow()
	{
		final SidePanelParty.Input in = PartyMeterExamples.maidenFive();
		in.inFight.remove(13L);
		in.othersDamage = 0;
		for (SidePanelParty.Member m : in.members)
		{
			in.othersDamage += m.you ? 0 : m.figures.all();
		}
		in.split[0] = in.othersDamage;
		in.split[2] = 0;
		assertTrue(names(PvmPerformancePanel.table(in, -1)).toString(),
			!names(PvmPerformancePanel.table(in, -1)).contains("Wren"));
	}

	@Test
	public void itFollowsTheSwitch()
	{
		final String[] sides = {" (boss)", " (adds)", " (all)"};
		for (int v = 0; v < 3; v++)
		{
			SidePanelFight.useTarget(v);
			final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1);
			assertEquals(sides[v], t.side);
			assertEquals(new String[]{"1,430", "150", "1,580"}[v], t.row(11).dmg[0]);
		}
		// A boss with no adds has no switch, so no side.
		final SidePanelParty.Input in = PartyMeterExamples.yamaDuo();
		in.split = null;
		assertEquals("", PvmPerformancePanel.table(in, -1).side);
	}

	@Test
	public void aFrameCopiesThePictureUntilTheFiguresChange()
	{
		final PartyOverlay o = new PartyOverlay(null);
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1);
		final java.awt.Dimension size = o.draw(G, t);
		final BufferedImage first = o.picture.value;
		assertEquals(new java.awt.Dimension(first.getWidth(), first.getHeight()), size);
		o.draw(G, t);
		assertSame(first, o.picture.value);
		assertEquals(1, o.picture.builds());
		o.draw(G, PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1));
		assertNotSame(first, o.picture.value);
	}

	/** Eric, 2026-12-27: "make sure the party table boss color matches the boss color in the dps overlay". */
	@Test
	public void theTitleIsInTheDpsBoxsColour()
	{
		final long now = 1_000L;
		final Fight[] fights = {
			// A boss, a raid's room, a boss's add (its room's colour), and a monster that is no boss.
			new Fight("Yama", 14176, 1, 2500, now, null, 0),
			new Fight("Zebak", 11730, 1, 2500, now, RaidType.TOMBS_OF_AMASCUT, 1),
			new Fight("Void Flare", 14179, 2, 100, now, null, 0),
			new Fight("Goblin", 3028, 3, 5, now, null, 0)};
		final int[] rgb = new int[fights.length];
		for (int i = 0; i < fights.length; i++)
		{
			rgb[i] = LoadoutOverlay.versusColour(fights[i]);
			final BufferedImage img = PartyOverlay.paint(G, PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), rgb[i]));
			final int height = G.getFontMetrics().getHeight() + 4;
			final int name = PartyOverlay.PAD + G.getFontMetrics().stringWidth("Yama");
			assertTrue(fights[i].getTargetName(), has(img, 0, name, height, 0xFF000000 | rgb[i]));
			// The switch's side and the clock are white.
			assertTrue(has(img, name + 1, img.getWidth(), height, 0xFFFFFFFF));
			assertTrue(rgb[i] < 0 || !has(img, name + 1, img.getWidth(), height, 0xFF000000 | rgb[i]));
		}
		assertEquals(BossColours.of("Yama"), rgb[0]);
		assertEquals(BossColours.of("Tombs of Amascut"), rgb[1]);
		assertEquals(rgb[0], rgb[2]);
		assertEquals(-1, rgb[3]);
	}

	private static boolean has(BufferedImage img, int from, int to, int height, int argb)
	{
		for (int y = 0; y < height; y++)
		{
			for (int x = from; x < to; x++)
			{
				if (img.getRGB(x, y) == argb)
				{
					return true;
				}
			}
		}
		return false;
	}

	/** Every boss's colour against the title's bar: WCAG's 4.5 to 1 for text. */
	@Test
	public void everyBosssColourReadsOnTheBar()
	{
		for (java.util.Map.Entry<String, Integer> e : BossColours.COLOURS.entrySet())
		{
			final double ratio = (light(e.getValue()) + 0.05) / (light(PartyOverlay.BAR) + 0.05);
			assertTrue(e.getKey() + " " + ratio, ratio >= 4.5);
		}
		assertTrue((light(BossColours.ACCENT) + 0.05) / (light(PartyOverlay.BAR) + 0.05) >= 4.5);
	}

	private static double light(int rgb)
	{
		double sum = 0;
		final double[] weight = {0.0722, 0.7152, 0.2126};
		for (int i = 0; i < 3; i++)
		{
			final double v = (rgb >> 8 * i & 0xFF) / 255.0;
			sum += weight[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
		}
		return sum;
	}

	/** The plugin with a room and a board of its own: what {@link PvmPerformancePanel#onTick} reads. */
	private static final class Stub extends PvmPerformancePlugin
	{
		final Encounter room;
		final PartyBoard board = new PartyBoard();
		Fight fight;

		Stub(Encounter room)
		{
			this.room = room;
			fight = room.getFights().get(room.getFights().size() - 1);
		}

		@Override
		Fight getDisplayFight()
		{
			return fight;
		}

		@Override
		Encounter getDisplayEncounter()
		{
			return room;
		}

		@Override
		PartyBoard getPartyBoard()
		{
			return board;
		}
	}

	/** With the side panel never opened: each tick keeps the table while the fight and its last ten seconds are on. */
	@Test
	public void itShowsFromTheFirstAttackToTenSecondsAfterWithTheSidePanelClosed()
	{
		final boolean[] on = {true};
		final PvmPerformanceConfig config = new PvmPerformanceConfig()
		{
			@Override
			public boolean overlayParty()
			{
				return on[0];
			}
		};
		final Stub plugin = new Stub(SidePanelTargetExamples.yama().room);
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, config, null, null);
		// Nobody has shared.
		panel.onTick();
		assertNull(panel.table);

		final LuckVsSkillUpdate u = PartyMeterExamples.yamaDuo().members.get(1).figures;
		u.rs = plugin.room.getStartMillis();
		plugin.board.accept(11, u, null, plugin.room.getStartMillis() + 5_000);
		// The example's fights ended long ago: past its ten seconds.
		panel.onTick();
		assertNull(panel.table);
		// Just over.
		final Fight last = plugin.fight;
		last.end(true, System.currentTimeMillis() - 3_000);
		panel.onTick();
		assertNotNull(panel.table);
		assertEquals("Yama", panel.table.where);
		assertEquals(LoadoutOverlay.versusColour(last), panel.table.tint);
		// The same table until something changes, then a new one.
		final PanelSnapshot.PartyTab shown = panel.table;
		panel.onTick();
		assertSame(shown, panel.table);
		plugin.board.accept(11, u, null, plugin.room.getStartMillis() + 6_000);
		panel.onTick();
		assertNotSame(shown, panel.table);
		// Off in the settings.
		on[0] = false;
		panel.onTick();
		assertNull(panel.table);
		on[0] = true;
		// Eleven seconds on.
		last.end(true, System.currentTimeMillis() - 11_000);
		panel.onTick();
		assertNull(panel.table);
		// The next fight, opened and not attacked yet: the old table doesn't come back.
		plugin.fight = new Fight("Yama", 14176, 9, 2500, System.currentTimeMillis(), null, 0);
		panel.onTick();
		assertNull(panel.table);
	}

	/** One attack of yours landing: 20 damage of 25 expected, and its four ticks. */
	private static void hit(Fight f)
	{
		f.recordAttackMade();
		f.recordExpected(50, 0.5, 25, 200);
		f.recordDamageDealt(20, 0L, true);
		for (int i = 0; i < 4; i++)
		{
			f.recordTickSpent();
		}
	}

	private static String yours(PvmPerformancePanel panel)
	{
		return panel.table.row(SidePanelParty.YOU_ID).dmg[0];
	}

	/**
	 * The Orchestrator's review of #385: with the only sharing member gone quiet no update comes in, and your own row still
	 * moves every 5 ticks, as the side panel's does. One who leaves keeps their row while another shares.
	 */
	@Test
	public void yourRowMovesOnWithTheOtherMemberQuietOrGone()
	{
		final long now = System.currentTimeMillis();
		final Fight fight = new Fight("Vardorvis", 12223, 1, 700, now, null, 0);
		hit(fight);
		final Encounter room = new Encounter("Vardorvis", null, now);
		room.add(fight);
		final Stub plugin = new Stub(room);
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, new PvmPerformanceConfig()
		{
		}, null, null);
		final LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(new double[]{300, 0, 280, 40, 40, -1, 0});
		u.r = "Vardorvis";
		u.rs = now;
		plugin.board.accept(11, u, null, now + 1);
		panel.onTick();
		assertEquals("20", yours(panel));

		// Quiet: two more hits, and no update.
		hit(fight);
		hit(fight);
		for (int i = 0; i < PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			panel.onTick();
		}
		assertEquals("60", yours(panel));
		assertEquals("300", panel.table.row(11).dmg[0]);
		// Worked out once in the next five ticks, not each tick.
		PanelSnapshot.PartyTab shown = panel.table;
		int built = 0;
		for (int i = 0; i < PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			panel.onTick();
			built += panel.table == shown ? 0 : 1;
			shown = panel.table;
		}
		assertEquals(1, built);

		// Another shares; then the first leaves the party: their last figures stay, and yours go on.
		final LuckVsSkillUpdate second = new LuckVsSkillUpdate().part(new double[]{150, 0, 160, 40, 40, -1, 0});
		second.r = "Vardorvis";
		second.rs = now;
		plugin.board.accept(12, second, null, now + 2);
		panel.onTick();
		plugin.board.part(11);
		hit(fight);
		for (int i = 0; i < PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			panel.onTick();
		}
		assertEquals("80", yours(panel));
		assertEquals("300", panel.table.row(11).dmg[0]);
		assertEquals("150", panel.table.row(12).dmg[0]);

		// Over: the figures are final, so nothing is worked out again.
		fight.end(true, System.currentTimeMillis());
		room.end(System.currentTimeMillis());
		panel.onTick();
		final PanelSnapshot.PartyTab last = panel.table;
		assertNotNull(last);
		for (int i = 0; i < 2 * PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			panel.onTick();
			assertSame(last, panel.table);
		}

		// The last one sharing leaves too: nobody to compare with, so no table.
		plugin.board.part(12);
		panel.onTick();
		assertNull(panel.table);
	}
}
