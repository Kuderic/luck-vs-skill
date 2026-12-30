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

	private static final java.awt.Color GROUND = net.runelite.client.ui.overlay.components.ComponentConstants
		.STANDARD_BACKGROUND_COLOR;

	/** A row of the screen's table, and its title without the strip. */
	private static final int HEIGHT = G.getFontMetrics().getHeight() + PartyOverlay.PAD;

	@After
	public void theSwitchBack()
	{
		SidePanelFight.target = SidePanelModel.DEFAULT_TARGET;
	}

	private static PanelSnapshot.PartyRow row(PanelSnapshot.PartyTab t, String name)
	{
		return PartyMeterExamples.row(t, name);
	}

	private static List<String> names(PanelSnapshot.PartyTab t)
	{
		return t.rows.stream().map(r -> r.name).collect(Collectors.toList());
	}

	@Test
	public void theCells()
	{
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.maidenFive(), -1);
		assertArrayEquals(new String[]{"Corvane Ashe", "742", "9.5", "11.3", "-16%"}, PartyOverlay.cells(row(t, "Corvane Ashe")));
		// An older version's whole-room figures, marked.
		assertEquals("~10.6", PartyOverlay.cells(row(t, "Moss Pike"))[2]);
		// Not sharing: estimated from the splats seen, with no expected.
		final PanelSnapshot.PartyRow wren = row(t, "Wren");
		assertArrayEquals(new String[]{"Wren", "~560", "~7.2", "", ""}, PartyOverlay.cells(wren));
		// Sharing, with nothing expected yet: no figure and no colour, not a zero.
		final SidePanelParty.Input in = PartyMeterExamples.yamaDuo();
		in.members.get(1).figures.b[2] = 0;
		in.members.get(1).figures.b[5] = -1;
		final String[] cells = PartyOverlay.cells(row(PvmPerformancePanel.table(in, -1), "Brindle"));
		assertArrayEquals(new String[]{"", ""}, new String[]{cells[3], cells[4]});
	}

	@Test
	public void eachRowHasItsPictureOrItsColour()
	{
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.maidenFive(), -1);
		for (String name : new String[]{SidePanelParty.YOU_NAME, "Brindle", "Moss Pike"})
		{
			assertNotNull(row(t, name).avatar);
		}
		assertNotNull(row(t, "Wren").avatar);
		final int height = HEIGHT;
		// Corvane Ashe is fourth by DPS, two lines down for the title and the heads, and has no picture.
		assertEquals(row(t, "Corvane Ashe").colour.getRGB(), PartyOverlay.paint(G, t, "", 0, null, GROUND, PartyOverlay.PAD)
			.getRGB(height / 2, 5 * height + height / 2));
	}

	/**
	 * T-326 (Eric, 2026-12-28: "a 1 row with just the user's dps"): with nobody else sharing on the fight, your row alone;
	 * and with a party member seen at it who isn't sharing, their estimate under it.
	 */
	@Test
	public void yourRowIsThereWhoeverElseIs()
	{
		final SidePanelParty.Input in = PartyMeterExamples.maidenFive();
		in.members.removeIf(m -> !m.you);
		in.inFight.remove(13L);
		in.othersDamage = 0;
		in.split[0] = 0;
		in.split[2] = 0;
		assertEquals(java.util.Collections.singletonList("you"), names(PvmPerformancePanel.table(in, -1)));
		in.inFight.add(13L);
		in.split[0] = 560;
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(in, -1);
		assertEquals(java.util.Arrays.asList("you", "Wren"), names(t));
		assertEquals("~560", row(t, "Wren").damage);
		assertNull(new PartyOverlay(null).draw(G, null, "", 0));
	}

	/** T-326: alone at a boss, out of a party: the boss, its hitpoints and one row, from your first attack. */
	@Test
	public void aloneItIsOneRowWhoeverElseIsAtTheBoss()
	{
		final long now = System.currentTimeMillis();
		final Fight fight = new Fight("Vardorvis", 12223, 1, 700, now, null, 0);
		final Encounter room = new Encounter("Vardorvis", null, now);
		room.add(fight);
		final Stub plugin = new Stub(room);
		final PvmPerformancePanel panel = panel(plugin);
		panel.onTick();
		assertNull(panel.table);
		ShortForms.setTableMaxHp(plugin.health, 1, 12223, 700, 100);
		plugin.health.damage(1, 12223, 20, 100);
		hit(fight);
		// Strangers at a boss anyone can hit: theirs is not in it, however long they go on.
		for (int t = 0; t < 40; t++)
		{
			fight.recordOthersDamage(50);
			panel.onTick();
			assertEquals(java.util.Collections.singletonList("you"), names(panel.table));
		}
		assertEquals("Vardorvis", panel.table.where);
		assertEquals("20", yours(panel));
		assertEquals("680 hp (97%)   ", panel.hitpoints);
		assertTrue(PartyOverlay.paint(G, panel.table, panel.hitpoints, panel.left, null, GROUND, PartyOverlay.PAD).getHeight()
			== 3 * HEIGHT + PartyOverlay.STRIP + 2 + 2 * PartyOverlay.EDGE);
		// Until the party has been looked for at the fight, nobody of it is taken as there.
		assertTrue(panel.readParty(fight, room).inFight.isEmpty());
	}

	@Test
	public void aFightWithNoRoomOnShowHasNoTable()
	{
		final Stub plugin = new Stub(SidePanelTargetExamples.yama().room)
		{
			@Override
			Encounter getDisplayEncounter()
			{
				return null;
			}
		};
		plugin.fight.end(true, System.currentTimeMillis());
		final PvmPerformancePanel panel = panel(plugin);
		assertNull(panel.table());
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
			SidePanelFight.target = v;
			final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1);
			assertEquals(sides[v], t.side);
			assertEquals(new String[]{"1,430", "150", "1,580"}[v], row(t, "Brindle").damage);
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
		final java.awt.Dimension size = o.draw(G, t, "1,645 hp   ", 0.66);
		final BufferedImage first = o.picture.value;
		assertEquals(new java.awt.Dimension(first.getWidth(), first.getHeight()), size);
		o.draw(G, t, "1,645 hp   ", 0.66);
		assertSame(first, o.picture.value);
		assertEquals(1, o.picture.builds);
		// The boss's hitpoints moved: painted again, from the same rows.
		o.draw(G, t, "1,602 hp   ", 0.66);
		assertNotSame(first, o.picture.value);
		o.draw(G, PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1), "1,602 hp   ", 0.66);
		assertEquals(3, o.picture.builds);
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
			final BufferedImage img = PartyOverlay.paint(G, PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), rgb[i]),
				"1,645 hp   ", 0.66, null, GROUND, PartyOverlay.PAD);
			final int height = HEIGHT;
			final int name = PartyOverlay.EDGE + PartyOverlay.PAD + G.getFontMetrics().stringWidth("Yama");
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

	/**
	 * Every boss's colour against the title: WCAG's 4.5 to 1 for text. T-328: the title is RuneLite's Overlay color made
	 * darker, so it holds at the default, over any scenery; a light colour set there can fail it.
	 */
	@Test
	public void everyBosssColourReadsOnTheTitleAtTheDefaultGround()
	{
		final BufferedImage scene = new BufferedImage(200, 60, BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = scene.createGraphics();
		g.setColor(java.awt.Color.WHITE);
		g.fillRect(0, 0, 200, 60);
		g.drawImage(PartyOverlay.paint(G, PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1), "", 0, null, GROUND,
			PartyOverlay.PAD), 0, 0, null);
		final double title = light(scene.getRGB(3, 3)) + 0.05;
		for (java.util.Map.Entry<String, Integer> e : BossColours.COLOURS.entrySet())
		{
			final double ratio = (light(e.getValue()) + 0.05) / title;
			assertTrue(e.getKey() + " " + ratio, ratio >= 4.5);
		}
		assertTrue((light(BossColours.ACCENT) + 0.05) / title >= 4.5);
	}

	/**
	 * T-328 (Eric, 2026-12-28: "the bar is always 100% width, does this make sense?"): one scale for the table, the largest
	 * DPS or expected DPS its full width, and a mark at a row's expected where it has a +/-. T-347 (Eric: "A"): the bar's top
	 * line lighter and its bottom one darker, as far as the damage goes; none on the hint short of expected.
	 */
	@Test
	public void theBarsAreOnOneScaleWithAMarkAtExpected()
	{
		final int height = HEIGHT;
		final SidePanelParty.Input below = PartyMeterExamples.yamaDuo();
		below.split = null;
		below.members.remove(1);
		below.othersDamage = 0;
		final SidePanelParty.Input above = PartyMeterExamples.yamaDuo();
		above.split = null;
		above.members.remove(1);
		above.othersDamage = 0;
		above.members.get(0).figures.d += 330;
		final SidePanelParty.Input flat = PartyMeterExamples.yamaDuo();
		flat.split = null;
		flat.members.forEach(m ->
		{
			m.figures.p = -1;
			// Expected over everyone's DPS, and no mark for it: the longest bar is still full.
			m.figures.e = 2 * m.figures.d;
		});
		for (SidePanelParty.Input in : new SidePanelParty.Input[]{below, above, PartyMeterExamples.yamaDuo(),
			PartyMeterExamples.maidenFive(), flat})
		{
			final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(in, -1);
			final List<PanelSnapshot.PartyRow> rows = t.rows.stream().sorted(java.util.Comparator.comparingDouble(r -> -r.rate))
				.collect(Collectors.toList());
			final double most = rows.stream().mapToDouble(r -> r.luckP < 0 ? r.rate : Math.max(r.rate, r.expRate))
				.max().getAsDouble();
			// On a black ground, along each row's second line, its top one and its bottom one, which no figure reaches.
			final BufferedImage img = PartyOverlay.paint(G, t, "", 0, null, java.awt.Color.BLACK, PartyOverlay.PAD);
			final int full = img.getWidth() - 2 * PartyOverlay.EDGE;
			for (int i = 0; i < rows.size(); i++)
			{
				final PanelSnapshot.PartyRow r = rows.get(i);
				final int bar = (int) (full / most * r.rate);
				final int mark = (int) (full / most * r.expRate);
				final java.awt.Color own = r.you ? r.colour : new java.awt.Color(0x4A4A4A);
				for (int line : new int[]{1, 0, height - 2})
				{
					for (int x = height; x < full; x++)
					{
						final java.awt.Color got = new java.awt.Color(img.getRGB(x + PartyOverlay.EDGE, (i + 2) * height
							+ PartyOverlay.STRIP + PartyOverlay.EDGE + line));
						// T-331: the row's colour up to expected; past it a lighter shade, short of it a dim one up to the mark.
						final boolean luck = r.luckP >= 0;
						final java.awt.Color plain = x < (luck ? Math.min(bar, mark) : bar) ? own : !luck || x >= Math.max(bar, mark)
							? java.awt.Color.BLACK : x < bar ? SidePanelStyle.towardWhite(own, 0.1)
							: new java.awt.Color(own.getRed() * 31 / 255, own.getGreen() * 31 / 255, own.getBlue() * 31 / 255);
						final java.awt.Color want = x >= bar || line == 1 ? plain : line == 0 ? over(255, 0.28, plain) : over(0, 0.36, plain);
						final String at = r.name + " at " + x + ", " + line;
						if (luck && x >= mark - 2 && x < mark)
						{
							assertTrue(at, light(got.getRGB()) > light(want.getRGB()) + 0.2);
							continue;
						}
						assertEquals(at, want.getRed(), got.getRed(), 1);
						assertEquals(at, want.getGreen(), got.getGreen(), 1);
						assertEquals(at, want.getBlue(), got.getBlue(), 1);
					}
				}
			}
		}
	}

	/** A see-through grey over a colour. */
	private static java.awt.Color over(int grey, double share, java.awt.Color c)
	{
		return new java.awt.Color((int) Math.round(c.getRed() + (grey - c.getRed()) * share),
			(int) Math.round(c.getGreen() + (grey - c.getGreen()) * share), (int) Math.round(c.getBlue() + (grey - c.getBlue()) * share));
	}

	/**
	 * T-334 (Eric, 2026-12-28: "people might think it's damage they dealt"): well short of expected, the row past the bar's
	 * end is far nearer to the ground than to the bar, on a dark ground and in the side panel too.
	 */
	@Test
	public void theBarEndsWhereTheDamageDoes()
	{
		for (java.awt.Color ground : new java.awt.Color[]{new java.awt.Color(70, 61, 50), new java.awt.Color(20, 34, 64),
			SidePanelStyle.CARD})
		{
			final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.wellShort(true), -1);
			final BufferedImage img = PartyOverlay.paint(G, t, "", 0, null, ground, PartyOverlay.PAD);
			final int y = 2 * HEIGHT + PartyOverlay.STRIP + PartyOverlay.EDGE + 1;
			final int end = (int) ((img.getWidth() - 2 * PartyOverlay.EDGE) * 5.8 / 8.2) + PartyOverlay.EDGE;
			final java.awt.Color bar = new java.awt.Color(img.getRGB(end - 3, y));
			final java.awt.Color past = new java.awt.Color(img.getRGB(end + 3, y));
			assertEquals(SidePanelParty.YOU, bar);
			assertTrue(apart(past, ground) > 0);
			assertTrue(apart(past, ground) + " " + apart(past, bar), 6 * apart(past, ground) < apart(past, bar));
		}
	}

	private static int apart(java.awt.Color a, java.awt.Color b)
	{
		return Math.abs(a.getRed() - b.getRed()) + Math.abs(a.getGreen() - b.getGreen()) + Math.abs(a.getBlue() - b.getBlue());
	}

	/** T-331 (Eric's first solo run, 2026-12-28): nothing on RuneLite's two lines, and room at the title and the last row. */
	@Test
	public void nothingTouchesTheEdge()
	{
		for (SidePanelParty.Input in : new SidePanelParty.Input[]{PartyMeterExamples.yamaAlone(), PartyMeterExamples.maidenFive()})
		{
			final BufferedImage img = PartyOverlay.paint(G, PvmPerformancePanel.table(in, 0x00FF00), "1,645 hp (66%)   ", 0.66, null,
				GROUND, PartyOverlay.PAD);
			final int w = img.getWidth();
			final int h = img.getHeight();
			final BufferedImage box = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			new net.runelite.client.ui.overlay.components.BackgroundComponent(GROUND, new java.awt.Rectangle(w, h), true)
				.render(box.createGraphics());
			for (int x = 0; x < w; x++)
			{
				for (int y = 0; y < h; y++)
				{
					// The two lines, and three pixels of ground under the last row.
					if (x < 2 || x >= w - 2 || y < 2 || y >= h - 5)
					{
						assertEquals(x + ", " + y, box.getRGB(x, y), img.getRGB(x, y));
					}
				}
			}
			// The title's text: clear of the top line and, its clock, of the right one.
			assertTrue(!has(img, 2, w - 2, 5, 0xFFFFFFFF) && !has(img, w - 2 - PartyOverlay.PAD, w - 2, HEIGHT, 0xFFFFFFFF));
		}
	}

	/** T-331: alone there is no Player head, and with no picture (out of a party) no square: the name starts at the edge. */
	@Test
	public void aloneWithNoPictureThereIsNoSquare()
	{
		final int[] widths = new int[2];
		for (int i = 0; i < 2; i++)
		{
			final SidePanelParty.Input in = PartyMeterExamples.yamaAlone();
			in.members.get(0).avatar = i == 0 ? null : SidePanelPartyExamples.picture(1, 'Y');
			final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(in, -1);
			final BufferedImage img = PartyOverlay.paint(G, t, "", 0, null, GROUND, PartyOverlay.PAD);
			widths[i] = img.getWidth();
			final int heads = HEIGHT + PartyOverlay.STRIP + PartyOverlay.EDGE;
			// Left of the Damage head: nothing in the heads' line.
			for (int x = 2; x < (i == 0 ? 0 : HEIGHT) + 30; x++)
			{
				for (int y = heads; y < heads + HEIGHT; y++)
				{
					assertEquals(img.getRGB(2, heads), img.getRGB(x, y));
				}
			}
			// The bar's own blue at the row's left end, or the picture.
			assertEquals(i == 0, img.getRGB(3, heads + HEIGHT + 1) == SidePanelParty.YOU.getRGB());
		}
		assertEquals(HEIGHT, widths[1] - widths[0]);
	}

	/** T-328: RuneLite's Overlay color, as the DPS box has it: the standard one at first, and a change shows at once. */
	@Test
	public void theGroundIsRuneLitesOverlayColour()
	{
		final PartyOverlay o = new PartyOverlay(null);
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1);
		final int height = HEIGHT;
		for (java.awt.Color c : new java.awt.Color[]{null, new java.awt.Color(20, 34, 64, 200),
			new java.awt.Color(200, 200, 200, 110)})
		{
			// As OverlayManager does, for every OverlayPanel, when it's added and when the setting changes.
			if (c != null)
			{
				o.setPreferredColor(c);
			}
			o.draw(G, t, "", 0);
			final int builds = o.picture.builds;
			o.draw(G, t, "", 0);
			assertEquals(builds, o.picture.builds);
			final BufferedImage img = o.picture.value;
			final java.awt.Color ground = c == null ? GROUND : c;
			// RuneLite's own box in that colour, the same size: its edge and its ground, beside the line of the heads.
			final BufferedImage box = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
			new net.runelite.client.ui.overlay.components.BackgroundComponent(ground, new java.awt.Rectangle(box.getWidth(),
				box.getHeight()), true).render(box.createGraphics());
			for (int x = 0; x < height; x++)
			{
				assertEquals(box.getRGB(x, height + 10), img.getRGB(x, height + 10));
			}
			// The title: the ground at 0.55 of its brightness, and nearly opaque however see-through that is.
			final int title = img.getRGB(3, 3);
			for (int shift = 0; shift <= 16; shift += 8)
			{
				assertEquals(0.55 * (ground.getRGB() >> shift & 0xFF), title >> shift & 0xFF, 3);
			}
			assertTrue(title >>> 24 > 240);
		}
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
	private static class Stub extends PvmPerformancePlugin
	{
		Encounter room;
		final PartyBoard board = new PartyBoard();
		Fight fight;

		Stub(Encounter room)
		{
			this.room = room;
			health = new TargetHealth();
			final net.runelite.api.Player me = PartyMeterExamples.proxy(net.runelite.api.Player.class, "getName", () -> name);
			client = PartyMeterExamples.proxy(net.runelite.api.Client.class, "getLocalPlayer", () -> name == null ? null : me);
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

		/** Your name in the game; null until it's known. */
		String name;

		// No boss rules here, for the side panel's own read (T-329).
		@Override
		String getStatsWarning(Fight f)
		{
			return null;
		}

		int tick = 100;

		@Override
		int tick()
		{
			return tick;
		}

		// T-327: a sharing member has a row only when seen at the fight. In these tests every member who shares is at it.
		@Override
		java.util.Set<Long> partyInFight(Encounter r)
		{
			final java.util.Set<Long> at = new java.util.HashSet<>();
			for (PartyBoard.View v : board.view(id -> null))
			{
				at.add(v.memberId);
			}
			return at;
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
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, config, null);
		final LuckVsSkillUpdate u = PartyMeterExamples.yamaDuo().members.get(1).figures;
		u.rs = plugin.room.getStartMillis();
		plugin.board.accept(11, u, "Brindle", plugin.room.getStartMillis() + 5_000);
		// The example's fights ended long ago: past its ten seconds. A panel of its own, since a fight ends once (T-335).
		final PvmPerformancePanel late = panel(plugin);
		late.onTick();
		assertNull(late.table);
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
		plugin.board.accept(11, u, "Brindle", plugin.room.getStartMillis() + 6_000);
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

	/**
	 * T-331 (Eric, 2026-12-28: "a setting for always show party dps box so that people can drag it around outside of a
	 * fight"): on, there's a row before any fight, and between fights the last one's table; off, neither.
	 */
	@Test
	public void keptUpItShowsBetweenFights()
	{
		final boolean[] on = {true, true};
		final PvmPerformanceConfig config = new PvmPerformanceConfig()
		{
			@Override
			public boolean overlayParty()
			{
				return on[0];
			}

			@Override
			public boolean overlayPartyAlways()
			{
				return on[1];
			}
		};
		final Stub plugin = new Stub(SidePanelTargetExamples.yama().room);
		final Fight last = plugin.fight;
		plugin.fight = null;
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, config, null);
		// Before any fight: a title, the heads and your row with no figures, the same picture tick after tick.
		panel.onTick();
		final PanelSnapshot.PartyTab empty = panel.table;
		assertEquals(java.util.Collections.singletonList("you"), names(empty));
		assertArrayEquals(new String[]{"you", "", "", "", ""}, PartyOverlay.cells(empty.rows.get(0)));
		assertEquals("", panel.hitpoints);
		final PartyOverlay o = new PartyOverlay(null);
		assertEquals(3 * HEIGHT + PartyOverlay.STRIP + 2 + 2 * PartyOverlay.EDGE,
			o.draw(G, empty, panel.hitpoints, panel.left).height);
		panel.onTick();
		assertSame(empty, panel.table);

		// A fight, just over; then long over: the same rows, no hitpoints.
		plugin.fight = last;
		last.end(true, System.currentTimeMillis() - 3_000);
		panel.onTick();
		assertEquals("Yama", panel.table.where);
		last.end(true, System.currentTimeMillis() - 60_000);
		panel.onTick();
		final PanelSnapshot.PartyTab kept = panel.table;
		assertEquals("Yama", kept.where);
		assertEquals("", panel.hitpoints);
		assertEquals(0, panel.left, 0);
		// On the switch's side, in the boss's colour on each.
		SidePanelFight.target = 1;
		panel.onTick();
		assertEquals(" (adds)", panel.table.side);
		assertEquals(kept.tint, panel.table.tint);
		SidePanelFight.target = SidePanelModel.DEFAULT_TARGET;
		// The next fight opened and not attacked yet: still the last one's.
		plugin.fight = new Fight("Vardorvis", 12223, 9, 700, System.currentTimeMillis(), null, 0);
		panel.onTick();
		assertSame(kept, panel.table);

		// Off, or the meter itself off: nothing.
		for (int i = 1; i >= 0; i--)
		{
			on[i] = false;
			panel.onTick();
			assertNull(panel.table);
			on[1] = true;
		}
	}

	/**
	 * T-331 (Eric, 2026-12-28: "Maybe in solo we change "you" to the player's username"): alone, your name in the game, on
	 * the empty table too, and "you" until it's known; with anyone else there, "you" again.
	 */
	@Test
	public void aloneTheRowHasYourName()
	{
		final long now = System.currentTimeMillis();
		final Fight fight = new Fight("Vardorvis", 12223, 1, 700, now, null, 0);
		final Encounter room = new Encounter("Vardorvis", null, now);
		room.add(fight);
		final Stub plugin = new Stub(room);
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, new PvmPerformanceConfig()
		{
			@Override
			public boolean overlayPartyAlways()
			{
				return true;
			}
		}, null);
		panel.onTick();
		assertEquals("[you]", names(panel.table).toString());
		plugin.name = "Tamsin Vale";
		panel.onTick();
		assertEquals("DPS meter", panel.table.where);
		assertEquals("[Tamsin Vale]", names(panel.table).toString());
		hit(fight);
		panel.onTick();
		assertEquals("Vardorvis", panel.table.where);
		assertEquals("[Tamsin Vale]", names(panel.table).toString());
		plugin.board.accept(11, dealt(300, now), "Brindle", now + 1);
		panel.onTick();
		assertEquals("[you, Brindle]", names(panel.table).toString());
	}

	/** T-331 (Eric's pick, B): in RuneLite's regular font the rows are in the DPS box's detail font, the title as it was. */
	@Test
	public void theRowsAreInTheDpsBoxsDetailFont()
	{
		final Graphics2D g = (Graphics2D) G.create();
		g.setFont(net.runelite.client.ui.FontManager.getRunescapeFont());
		final int title = g.getFontMetrics().getHeight() + PartyOverlay.PAD + PartyOverlay.STRIP;
		final int row = g.getFontMetrics(net.runelite.client.ui.FontManager.getRunescapeSmallFont()).getHeight()
			+ PartyOverlay.PAD;
		assertTrue(row + PartyOverlay.STRIP < title);
		final BufferedImage img = PartyOverlay.paint(g, PvmPerformancePanel.table(PartyMeterExamples.maidenFive(), -1), "", 0,
			null, GROUND, PartyOverlay.PAD);
		assertEquals(title + 6 * row + 3 * PartyOverlay.EDGE, img.getHeight());
		// Brindle, first by DPS: the bar starts a title and the heads down.
		assertEquals(0xFF4A4A4A, img.getRGB(PartyOverlay.EDGE + row + 2, PartyOverlay.EDGE + title + row + 1));
	}

	// ---- T-335 (Eric, 2026-12-28: "TP'ing out from the vardorvis boss fight makes the dps meter stay up") ----

	/** The fought boss's hold as the plugin has it, {@code seconds} old: you left, or it did (a burrow). */
	private static BossAway hold(double seconds, boolean youLeft, boolean instanced, BossAway.Cause why)
	{
		final BossAway away = new BossAway(12223, 1, "Vardorvis", 420, 100, System.currentTimeMillis() - (long) (1000 * seconds),
			youLeft, 0, why, false);
		away.instanced = instanced;
		return away;
	}

	/** A fight of yours under way against a boss that's alive, on tick 100, your last attack that tick. */
	private static Stub fighting()
	{
		final long now = System.currentTimeMillis();
		final Fight fight = new Fight("Vardorvis", 12223, 1, 700, now, null, 0);
		hit(fight);
		final Encounter room = new Encounter("Vardorvis", null, now);
		room.add(fight);
		final Stub plugin = new Stub(room);
		ShortForms.setTableMaxHp(plugin.health, 1, 12223, 700, 100);
		plugin.health.damage(1, 12223, 20, 100);
		return plugin;
	}

	@Test
	public void itGoesTenSecondsAfterYouLeaveTheBoss()
	{
		// A teleport, a death, a logout; in an instance and out of one.
		for (BossAway.Cause why : new BossAway.Cause[]{BossAway.Cause.OUT_OF_VIEW, BossAway.Cause.PLAYER_DIED,
			BossAway.Cause.LOGGED_OUT})
		{
			for (boolean instanced : new boolean[]{true, false})
			{
				final Stub plugin = fighting();
				final PvmPerformancePanel panel = panel(plugin);
				panel.onTick();
				assertNotNull(panel.table);
				plugin.tick = 101;
				plugin.away = hold(0, true, instanced, why);
				panel.onTick();
				assertNotNull(why + " at the despawn", panel.table);
				plugin.away = hold(9, true, instanced, why);
				panel.onTick();
				assertNotNull(why + " nine seconds on", panel.table);
				plugin.away = hold(11, true, instanced, why);
				panel.onTick();
				assertNull(why + " eleven seconds on", panel.table);
				if (instanced)
				{
					// What Eric's log shows next: the idle rule ends the fight, and it doesn't come back for that.
					plugin.away = null;
					plugin.fight.end(false, System.currentTimeMillis());
					plugin.room.end(System.currentTimeMillis());
					panel.onTick();
					assertNull(panel.table);
				}
			}
		}
	}

	/** Paused as idle, a fight's hold counts from its last activity, a minute back, as an idle fight's end does. */
	@Test
	public void anIdlePauseTakesItDown()
	{
		final Stub plugin = fighting();
		final PvmPerformancePanel panel = panel(plugin);
		plugin.away = hold(60, true, false, BossAway.Cause.IDLE);
		panel.onTick();
		assertNull(panel.table);
	}

	@Test
	public void itComesBackAtYourFirstAttackOnTheReturn()
	{
		final Stub plugin = fighting();
		final PvmPerformancePanel panel = panel(plugin);
		panel.onTick();
		plugin.away = hold(11, true, false, BossAway.Cause.OUT_OF_VIEW);
		plugin.tick = 150;
		panel.onTick();
		assertNull(panel.table);
		// The boss is back in view, and not attacked yet.
		plugin.away = null;
		plugin.tick = 200;
		panel.onTick();
		assertNull(panel.table);
		plugin.tick = 204;
		hit(plugin.fight);
		for (int i = 0; i < PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			panel.onTick();
			assertNotNull(panel.table);
		}
		assertEquals("40", yours(panel));
		assertEquals("680 hp (97%)   ", panel.hitpoints);
		// And it stays, between attacks too.
		plugin.tick = 230;
		panel.onTick();
		assertNotNull(panel.table);
	}

	/** Paused as idle beside it, the hold ends when your hit lands, after the throw is counted: that attack brings it up. */
	@Test
	public void afterAPauseTheFirstHitBringsItBack()
	{
		final Stub plugin = fighting();
		final PvmPerformancePanel panel = panel(plugin);
		plugin.away = hold(60, true, false, BossAway.Cause.IDLE);
		panel.onTick();
		assertNull(panel.table);
		plugin.fight.recordAttackMade();
		panel.onTick();
		plugin.away = null;
		plugin.fight.recordExpected(50, 0.5, 25, 200);
		plugin.fight.recordDamageDealt(20, 0L, true);
		panel.onTick();
		assertNotNull(panel.table);
	}

	/** Left after one attack: the next boss's first attack brings it up, though that's one attack too. */
	@Test
	public void theNextBossBringsItBack()
	{
		final Stub plugin = fighting();
		final PvmPerformancePanel panel = panel(plugin);
		plugin.away = hold(11, true, true, BossAway.Cause.OUT_OF_VIEW);
		panel.onTick();
		assertNull(panel.table);
		final long now = plugin.fight.getStartMillis() + 60_000;
		final Fight next = new Fight("Duke Sucellus", 12191, 2, 485, now, null, 0);
		hit(next);
		plugin.away = null;
		plugin.fight = next;
		plugin.room = new Encounter("Duke Sucellus", null, now);
		plugin.room.add(next);
		panel.onTick();
		assertNotNull(panel.table);
		assertEquals("Duke Sucellus", panel.table.where);
	}

	/** The boss went and you stayed: the fight goes on, and so does the meter. */
	@Test
	public void aBurrowLeavesItUp()
	{
		final Stub plugin = fighting();
		final PvmPerformancePanel panel = panel(plugin);
		plugin.away = hold(30, false, false, BossAway.Cause.OUT_OF_VIEW);
		panel.onTick();
		assertNotNull(panel.table);
	}

	@Test
	public void inARaidLeavingChangesNothing()
	{
		final Stub plugin = fighting();
		plugin.raidType = RaidType.TOMBS_OF_AMASCUT;
		final PvmPerformancePanel panel = panel(plugin);
		plugin.away = hold(30, true, true, BossAway.Cause.OUT_OF_VIEW);
		panel.onTick();
		assertNotNull(panel.table);
	}

	/** Keep DPS meter up keeps it as between fights, with no hitpoints; the side panel's card and table are as they were. */
	@Test
	public void keptUpAndInTheSidePanelItStays() throws Exception
	{
		final Stub plugin = fighting();
		plugin.board.accept(11, dealt(300, plugin.room.getStartMillis()), "Brindle", System.currentTimeMillis() + 1);
		final boolean[] keep = {true};
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, new PvmPerformanceConfig()
		{
			@Override
			public boolean overlayPartyAlways()
			{
				return keep[0];
			}
		}, null);
		panel.active = true;
		tick(panel);
		assertEquals("680 hp (97%)   ", panel.hitpoints);
		plugin.away = hold(11, true, false, BossAway.Cause.OUT_OF_VIEW);
		tick(panel);
		assertEquals("Vardorvis", panel.table.where);
		assertEquals("", panel.hitpoints);
		keep[0] = false;
		for (int i = 0; i < PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			tick(panel);
		}
		assertNull(panel.table);
		assertNotNull(panel.fightTab.last.card);
		assertEquals(3, sideRows(panel.fightTab));
	}

	/** One attack of yours landing: 20 damage of 25 expected, and its four ticks. */
	private static void hit(Fight f)
	{
		f.recordAttackMade();
		f.recordExpected(50, 0.5, 25, 200);
		f.recordDamageDealt(20, 0L, true);
		for (int i = 0; i < 4; i++)
		{
			ShortForms.recordTickSpent(f);
		}
	}

	private static String yours(PvmPerformancePanel panel)
	{
		return row(panel.table, SidePanelParty.YOU_NAME).damage;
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
		}, null);
		final LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(new double[]{300, 0, 280, 40, 40, -1, 0});
		u.r = "Vardorvis";
		u.rs = now;
		plugin.board.accept(11, u, "Brindle", now + 1);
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
		assertEquals("300", row(panel.table, "Brindle").damage);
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
		plugin.board.accept(12, second, "Moss Pike", now + 2);
		panel.onTick();
		plugin.board.part(11);
		hit(fight);
		for (int i = 0; i < PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			panel.onTick();
		}
		assertEquals("80", yours(panel));
		assertEquals("300", row(panel.table, "Brindle").damage);
		assertEquals("150", row(panel.table, "Moss Pike").damage);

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

		// The last one sharing leaves too: their last figures stay for the rest of the ten seconds.
		plugin.board.part(12);
		panel.onTick();
		assertEquals("150", row(panel.table, "Moss Pike").damage);
		// And the members' colours start again with the next party.
		assertTrue(panel.partySlots.isEmpty());
	}

	/**
	 * Eric, 2026-12-28: "during warden p2, which is not random, the party dps meter still shows + and -". A fight whose hits
	 * barely vary has no luck, so no +/-, as the side panel's row has no mark; an ordinary one's shows from the first hit.
	 */
	@Test
	public void aFightThatIsNotRandomHasNoPlusOrMinus()
	{
		for (boolean random : new boolean[]{false, true})
		{
			final long now = System.currentTimeMillis();
			final Fight fight = new Fight("Elidinis' Warden", 11755, 1, 2235, now, null, 0);
			for (int i = 0; i < 3; i++)
			{
				fight.recordAttackMade();
				fight.recordExpected(48, 1, 48, random ? 200 : 0.5);
				fight.recordDamageDealt(i == 0 ? 42 : 48, 0L, true);
				ShortForms.recordTickSpent(fight);
			}
			final Encounter room = new Encounter("Wardens: phase 2", null, now);
			room.add(fight);
			final Stub plugin = new Stub(room);
			final PvmPerformancePanel panel = panel(plugin);
			// The partner's, as this version sends it.
			final LuckVsSkillUpdate u = PartyShare.build(LuckVsSkillUpdate.LIVE, room, null, 0);
			plugin.board.accept(11, u, "Brindle", now + 1);
			panel.onTick();
			for (String name : new String[]{SidePanelParty.YOU_NAME, "Brindle"})
			{
				final PanelSnapshot.PartyRow r = row(panel.table, name);
				assertEquals(random ? "-4%" : "", PartyOverlay.cells(r)[4]);
				// The figure it would come from is there all the same, and the side panel's row agrees on luck.
				assertTrue(r.expRateText, r.expRate > 0);
				assertEquals(random, r.luckP >= 0);
			}
		}
	}

	// ---- T-329 (Eric, 2026-12-28: "I like your pick, meter's table in the side panel") ----

	/** The rows of the side panel's table, heads included; 0 with none. */
	private static int sideRows(SidePanelFight tab)
	{
		final int h = SidePanelStyle.Type.SMALL.metrics.getHeight() + 4;
		return SidePanelFight.others(tab.last) < 1 ? 0 : tab.getComponent(1).getPreferredSize().height / h;
	}

	private static void tick(PvmPerformancePanel panel) throws Exception
	{
		panel.onTick();
		javax.swing.SwingUtilities.invokeAndWait(() ->
		{
		});
	}

	/**
	 * Under the card with the meter off too, live and after the ten seconds, as it was then: the partner's next kill of the
	 * same boss, and their leaving, change nothing. Alone there's none.
	 */
	@Test
	public void theSidePanelKeepsTheTableAsLongAsItsCard() throws Exception
	{
		final long now = System.currentTimeMillis();
		final Fight fight = new Fight("Vardorvis", 12223, 1, 700, now, null, 0);
		hit(fight);
		final Encounter room = new Encounter("Vardorvis", null, now);
		room.add(fight);
		final Stub plugin = new Stub(room);
		final PvmPerformancePanel panel = new PvmPerformancePanel(plugin, new PvmPerformanceConfig()
		{
			@Override
			public boolean overlayParty()
			{
				return false;
			}
		}, null);
		panel.active = true;
		final SidePanelFight tab = panel.fightTab;
		tick(panel);
		assertNotNull(tab.last.card);
		assertEquals(0, sideRows(tab));

		plugin.board.accept(11, dealt(300, now), "Brindle", now + 1);
		for (int i = 0; i < PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			tick(panel);
		}
		assertNull(panel.table);
		assertEquals(3, sideRows(tab));
		assertEquals("300", row(tab.last.party, "Brindle").damage);
		// A new figure is painted, and lays nothing out again.
		final int builds = tab.builds;
		plugin.board.accept(11, dealt(340, now), "Brindle", now + 2);
		for (int i = 0; i < PvmPerformancePanel.UPDATE_TICKS; i++)
		{
			tick(panel);
		}
		assertEquals("340", row(tab.last.party, "Brindle").damage);
		assertEquals(builds, tab.builds);

		// Over: their last figures, then a minute on, the same.
		fight.end(true, now);
		room.end(now);
		plugin.board.accept(11, dealt(360, now), "Brindle", now + 3);
		tick(panel);
		assertEquals("360", row(tab.last.party, "Brindle").damage);
		fight.end(true, now - 60_000);
		tick(panel);
		final PanelSnapshot.FightTab shown = tab.last;
		plugin.board.accept(11, dealt(25, now), "Brindle", now + 4);
		tick(panel);
		plugin.board.part(11);
		tick(panel);
		// Not even a new snapshot: nothing on show changed.
		assertSame(shown, tab.last);
		assertEquals("360", row(tab.last.party, "Brindle").damage);
		assertEquals(3, sideRows(tab));
	}

	/** The switch moves the card, Damage and the table together, at the click, after the fight as in it. */
	@Test
	public void theSidePanelsTableFollowsTheSwitchAtOnce()
	{
		final PanelSnapshot s = new PanelSnapshot(SidePanelModel.fight(SidePanelTargetExamples.input(
			SidePanelTargetExamples.yama())));
		// As the plugin gives it: the side that was picked when it was read.
		s.fight.party = PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1);
		final PvmPerformancePanel p = SidePanelProbe.panel(s);
		final String[] theirs = {"1,430", "150", "1,580"};
		for (int v : new int[]{1, 2, 0})
		{
			p.fightTab.pick(v);
			assertEquals(theirs[v], row(s.fight.party.view(v), "Brindle").damage);
			assertEquals(3, sideRows(p.fightTab));
			SidePanelProbe.draw(p.fightTab, 1);
		}
	}

	/** At the panel's narrowest every figure has its place, however long the names and with the marks of an older version. */
	@Test
	public void theSidePanelsTableFitsItsWidth()
	{
		final SidePanelParty.Input big = PartyMeterExamples.maidenFive();
		big.members.forEach(m -> m.figures.d *= 3);
		final Graphics2D g = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB).createGraphics();
		SidePanelStyle.textHints(g);
		g.setFont(SidePanelStyle.Type.SMALL.font);
		for (SidePanelParty.Input in : new SidePanelParty.Input[]{PartyMeterExamples.yamaDuo(), PartyMeterExamples.yamaWithWren(),
			PartyMeterExamples.maidenFive(), big})
		{
			assertEquals(SidePanelStyle.CONTENT_WIDTH + 2 * PartyOverlay.EDGE, PartyOverlay.paint((Graphics2D) g.create(), PvmPerformancePanel.table(in, -1),
				"", 0, new java.awt.Dimension(SidePanelStyle.CONTENT_WIDTH + 2 * PartyOverlay.EDGE, 0), SidePanelStyle.CARD, 3).getWidth());
		}
	}

	/** It has the rows and no title: no boss's name in his colour, no health bar, and the heads at the top. */
	@Test
	public void theSidePanelsTableHasNoTitle()
	{
		final PanelSnapshot s = new PanelSnapshot(SidePanelModel.fight(SidePanelTargetExamples.input(
			SidePanelTargetExamples.yama())));
		s.fight.party = PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), 0x00FF00);
		final PvmPerformancePanel p = SidePanelProbe.panel(s);
		SidePanelProbe.draw(p.fightTab, 1);
		final java.awt.Component c = p.fightTab.getComponent(1);
		final BufferedImage img = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
		c.paint(img.createGraphics());
		final int h = img.getHeight() / 3;
		for (int argb : new int[]{0xFF00FF00, 0xFFF04848, 0xFF5A2226})
		{
			assertTrue(!has(img, 0, img.getWidth(), img.getHeight(), argb));
		}
		// Brindle's bar starts right under the heads, and yours under that.
		assertEquals(SidePanelStyle.CARD.getRGB(), img.getRGB(h + 2, h - 1));
		assertEquals(0xFF4A4A4A, img.getRGB(h + 2, h + 1));
		assertEquals(SidePanelParty.YOU.getRGB(), img.getRGB(h + 2, 2 * h + 1));
		// T-347: a bar's first line is lighter and its last one darker, as on the screen.
		assertEquals(0xFF7C7C7C, img.getRGB(h + 2, h));
		assertEquals(0xFF2F2F2F, img.getRGB(h + 2, 2 * h - 2));
	}

	private static PvmPerformancePanel panel(Stub plugin)
	{
		return new PvmPerformancePanel(plugin, new PvmPerformanceConfig()
		{
		}, null);
	}

	private static LuckVsSkillUpdate dealt(int damage, long start)
	{
		final LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(new double[]{damage, 0, damage, 40, 40, -1, 0});
		u.r = "Vardorvis";
		u.rs = start;
		return u;
	}

	/**
	 * Eric, 2026-12-27: "Others keeps randomly popping up in the dps meter". A duo, both sharing: the partner hits every 4
	 * ticks, and their figures come every 5, two ticks late. No tick of it has an others row, on the table or in the side
	 * panel's Party.
	 */
	@Test
	public void aPartnersHitsNotReportedYetAreNoOthersRow()
	{
		final long now = System.currentTimeMillis();
		final Fight fight = new Fight("Vardorvis", 12223, 1, 700, now, null, 0);
		hit(fight);
		final Encounter room = new Encounter("Vardorvis", null, now);
		room.add(fight);
		final Stub plugin = new Stub(room);
		final PvmPerformancePanel panel = panel(plugin);
		int seen = 0;
		int sent = 0;
		int ahead = 0;
		for (int t = 0; t < 200; t++)
		{
			if (t % 4 == 0)
			{
				seen += 35;
				fight.recordOthersDamage(35);
			}
			if (t % 5 == 0)
			{
				sent = seen;
			}
			if (t % 5 == 2)
			{
				plugin.board.accept(11, dealt(sent, now), "Brindle", now + t);
			}
			panel.onTick();
			if (!plugin.board.isEmpty())
			{
				ahead += seen > Integer.parseInt(row(panel.table, "Brindle").damage.replace(",", "")) ? 1 : 0;
				assertEquals(t + ": " + names(panel.table), 2, panel.table.rows.size());
				assertEquals(2, SidePanelParty.party(panel.readParty(fight, room)).rows.size());
			}
		}
		// It isn't that nothing was ever ahead: most ticks something was.
		assertTrue(String.valueOf(ahead), ahead > 100);

		// A stranger joins in, and nobody accounts for their hits: others comes within 20 ticks and stays.
		for (int t = 200; t < 260; t++)
		{
			fight.recordOthersDamage(10);
			if (t % 5 == 2)
			{
				plugin.board.accept(11, dealt(seen, now), "Brindle", now + t);
			}
			panel.onTick();
			assertTrue(t + ": " + names(panel.table), t < 222 || panel.table.rows.size() == 3);
		}
	}

	/** Who isn't sharing keeps their estimate from the first read: only a row with nobody to put it on waits. */
	@Test
	public void aMemberNotSharingIsEstimatedAtOnce()
	{
		final SidePanelParty.Input in = PartyMeterExamples.maidenFive();
		in.stood = new int[3];
		assertTrue(names(PvmPerformancePanel.table(in, -1)).contains("Wren"));
		in.unshared.clear();
		assertEquals(4, PvmPerformancePanel.table(in, -1).rows.size());
		in.stood = null;
		assertEquals(5, PvmPerformancePanel.table(in, -1).rows.size());
	}

	/** Eric, 2026-12-27: "Can we have boss hp at the top bar": the boss's, through an add, and none once it's over. */
	@Test
	public void theTitleHasTheBosssHitpoints()
	{
		final long now = System.currentTimeMillis();
		final Fight yama = new Fight("Yama", 14176, 1, 2500, now, null, 0);
		hit(yama);
		final Encounter room = new Encounter("Yama", null, now);
		room.add(yama);
		final Stub plugin = new Stub(room);
		final PvmPerformancePanel panel = panel(plugin);
		final LuckVsSkillUpdate u = dealt(300, now);
		u.r = "Yama";
		plugin.board.accept(11, u, "Brindle", now + 1);
		// Nothing known of him yet.
		panel.onTick();
		assertEquals("", panel.hitpoints);
		assertEquals(0, panel.left, 0);
		ShortForms.setTableMaxHp(plugin.health, 1, 14176, 2500, 100);
		plugin.health.damage(1, 14176, 855, 100);
		panel.onTick();
		assertEquals("1,645 hp (66%)   ", panel.hitpoints);
		assertEquals(0.658, panel.left, 1e-9);
		// On a Judge: still his, falling to the partner's hits.
		final Fight judge = new Fight("Judge of Yama", 14180, 2, 200, now, null, 0);
		hit(judge);
		room.add(judge);
		plugin.fight = judge;
		ShortForms.setTableMaxHp(plugin.health, 2, 14180, 200, 100);
		plugin.health.damage(1, 14176, 45, 100);
		panel.onTick();
		assertEquals("1,600 hp (64%)   ", panel.hitpoints);
		assertEquals(0.64, panel.left, 1e-9);
		// Over: none.
		judge.end(true, now);
		yama.end(true, now);
		room.end(now);
		plugin.fight = yama;
		panel.onTick();
		assertNotNull(panel.table);
		assertEquals("", panel.hitpoints);
		assertEquals(0, panel.left, 0);
	}

	/** Eric, 2026-12-28: "I want an HP Bar, not just hp number": a strip under the title's text, clear of it. */
	@Test
	public void theBosssHealthBarIsAStripUnderTheTitle()
	{
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1);
		final BufferedImage none = PartyOverlay.paint(G, t, "1,645 hp   ", 0, null, GROUND, PartyOverlay.PAD);
		final int height = HEIGHT;
		for (double left : new double[]{1, 0.658, 0.05, 0.001, 0})
		{
			final BufferedImage img = PartyOverlay.paint(G, t, "1,645 hp   ", left, null, GROUND, PartyOverlay.PAD);
			final int end = (int) Math.ceil((img.getWidth() - 4) * left) + 2;
			// Inside RuneLite's edge, two lines since T-328.
			for (int x = 2; x < img.getWidth() - 2; x++)
			{
				for (int y = 0; y < img.getHeight(); y++)
				{
					// Every pixel outside the strip is as it is with no bar: the text, and the rows under it.
					final boolean strip = left > 0 && y >= height + 2 && y < height + 2 + PartyOverlay.STRIP;
					assertEquals(left + " at " + x + ", " + y, strip ? x < end ? 0xFFF04848 : 0xFF5A2226
						: none.getRGB(x, y), img.getRGB(x, y));
				}
			}
			// The same height with it and without, so the rows don't move when his hitpoints become known.
			assertEquals(none.getHeight(), img.getHeight());
		}
	}

	/** Eric, 2026-12-27, on dragging it to size: the table is as wide as dragged, its text and its rows' height the same. */
	@Test
	public void draggedToAWidthItIsThatWide()
	{
		final PartyOverlay o = new PartyOverlay(null);
		assertTrue(o.isResizable());
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.maidenFive(), -1);
		final java.awt.Dimension own = o.draw(G, t, "", 0);
		for (int width : new int[]{own.width + 80, own.width - 20})
		{
			o.setPreferredSize(new java.awt.Dimension(width, 0));
			assertEquals(new java.awt.Dimension(width, own.height), o.draw(G, t, "", 0));
		}
		// Narrower than its figures need: they stay whole, and the names' column stops at 40 pixels.
		o.setPreferredSize(new java.awt.Dimension(10, 0));
		final int least = o.draw(G, t, "", 0).width;
		assertTrue(least + " of " + own.width, least > 100 && least < own.width);
	}

	/** The first and last lines of the canvas the meter drew on, at this spot; {@code size} gets what it told RuneLite. */
	private static int[] drawnAt(PartyOverlay o, SidePanelParty.Input in, java.awt.Dimension size, java.awt.Font font)
	{
		final java.awt.Point spot = o.getBounds().getLocation();
		final BufferedImage canvas = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = canvas.createGraphics();
		g.setFont(font);
		g.translate(spot.x, spot.y);
		size.setSize(o.draw(g, PvmPerformancePanel.table(in, -1), "", 0));
		int first = -1;
		int last = -1;
		for (int y = 0; y < 600; y++)
		{
			if (canvas.getRGB(spot.x + 40, y) >>> 24 > 0)
			{
				first = first < 0 ? y : first;
				last = y;
			}
		}
		return new int[]{first, last};
	}

	/**
	 * T-333 (Eric, 2026-12-28: "I just dragged my party box to somewhere above my chat bar ... I would like it to expand
	 * upwards by default"): low on the screen, one, two and five rows end on the same line, and RuneLite is told the one-row
	 * box each time, so the spot it saves holds. High on it, or in RuneLite's own corner, they start on the same line.
	 */
	@Test
	public void lowOnTheScreenItGrowsUpward()
	{
		// At its own width and at a dragged one, the rows in the title's font and, with RuneLite's regular, in a smaller one.
		for (int width : new int[]{0, 400})
		{
			final java.awt.Font font = width == 0 ? G.getFont() : net.runelite.client.ui.FontManager.getRunescapeFont();
			final int line = G.getFontMetrics(width == 0 ? font : net.runelite.client.ui.FontManager.getRunescapeSmallFont())
				.getHeight() + PartyOverlay.PAD;
			final int one = G.getFontMetrics(font).getHeight() + PartyOverlay.PAD + PartyOverlay.STRIP + 2 * line
				+ 3 * PartyOverlay.EDGE;
			for (int spot = 0; spot < 3; spot++)
			{
				// Low and dragged; high and dragged; low in a corner of RuneLite's.
				final int y = spot == 1 ? 100 : 400;
				final boolean up = spot == 0;
				int rows = 0;
				for (SidePanelParty.Input in : new SidePanelParty.Input[]{PartyMeterExamples.yamaAlone(), PartyMeterExamples.yamaDuo(),
					PartyMeterExamples.maidenFive()})
				{
					final PartyOverlay o = PartyMeterExamples.at(50, y, 600, up || spot == 1);
					if (width > 0)
					{
						o.setPreferredSize(new java.awt.Dimension(width, 0));
					}
					rows = in.members.size() + in.unshared.size();
					final java.awt.Dimension size = new java.awt.Dimension();
					final int[] at = drawnAt(o, in, size, font);
					final int height = one + (rows - 1) * line;
					assertEquals(up ? y + one - height : y, at[0]);
					assertEquals(up ? y + one - 1 : y + height - 1, at[1]);
					assertEquals(up ? one : height, size.height);
					// Dragged to a width, it is that wide, whichever way it grows.
					assertTrue(width == 0 || size.width == width);
				}
				assertEquals(5, rows);
			}
		}
	}

	/** On the middle of the canvas exactly it still grows down. */
	@Test
	public void theUpperHalfGrowsDown()
	{
		for (int y : new int[]{300, 301})
		{
			final java.awt.Dimension size = new java.awt.Dimension();
			assertEquals(y == 300, drawnAt(PartyMeterExamples.at(50, y, 600, true), PartyMeterExamples.yamaDuo(), size, G.getFont())[0] == y);
		}
	}

	/** The width holds while the hitpoints and the clock change: their digits are measured as noughts. */
	@Test
	public void theTableKeepsItsWidthAsTheTitlesDigitsChange()
	{
		final PanelSnapshot.PartyTab t = PvmPerformancePanel.table(PartyMeterExamples.maidenFive(), -1);
		final int width = PartyOverlay.paint(G, t, "3,000 hp   ", 0.5, null, GROUND, PartyOverlay.PAD).getWidth();
		for (String hp : new String[]{"1,111 hp   ", "2,745 hp   ", "3,488 hp   "})
		{
			assertEquals(width, PartyOverlay.paint(G, t, hp, 0.5, null, GROUND, PartyOverlay.PAD).getWidth());
		}
	}
}
