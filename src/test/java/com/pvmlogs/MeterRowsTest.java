package com.pvmlogs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.google.inject.Injector;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JPanel;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayRenderer;
import org.junit.Test;

/**
 * T-356 (Eric, 2026-12-31): how many rows the DPS meter shows, by the Most rows setting and by dragging its height. The
 * drags run through RuneLite's own OverlayRenderer: its mouse code, its box and its placing, with a stand-in for its window.
 */
public class MeterRowsTest
{
	private static final Font FONT = FontManager.getRunescapeFont();
	private static final Color GROUND = new Color(70, 61, 50, 156);
	private static final String HP = "1,645 hp (66%)   ";
	private static final int LINE = new BufferedImage(1, 1, 2).createGraphics().getFontMetrics(FontManager.getRunescapeSmallFont())
		.getHeight() + PartyOverlay.PAD;
	private static final int TITLE = new BufferedImage(1, 1, 2).createGraphics().getFontMetrics(FONT).getHeight()
		+ PartyOverlay.PAD + PartyOverlay.STRIP;

	/** The meter's height with so many rows under its title. */
	private static int height(int rows)
	{
		return TITLE + (rows + 1) * LINE + 3 * PartyOverlay.EDGE;
	}

	/** Five by DPS, "you" at this place, from 1. */
	private static PanelSnapshot.PartyTab five(int place)
	{
		final List<PanelSnapshot.PartyRow> rows = new ArrayList<>();
		final String[] names = {"Brindle", "Moss Pike", "Corvane Ashe", "Wren"};
		int other = 0;
		for (int i = 1; i <= 5; i++)
		{
			final boolean you = i == place;
			final double rate = 13 - i;
			final PanelSnapshot.PartyRow r = new PanelSnapshot.PartyRow(you ? "you" : names[other], you ? SidePanelStyle.RANGED
				: new Color(0x997744 + 0x1500 * i), null, String.valueOf(1300 - 100 * i), rate, rate + "");
			r.you = you;
			r.luckP = 0.4;
			r.expRate = i == 5 ? 14 : 9;
			r.expRateText = r.expRate + "";
			other += you ? 0 : 1;
			rows.add(r);
		}
		// Not in the order shown.
		rows.add(rows.remove(1));
		return new PanelSnapshot.PartyTab("Yama", "2:24", rows);
	}

	private static PanelSnapshot.PartyTab only(PanelSnapshot.PartyTab t, String... names)
	{
		final List<PanelSnapshot.PartyRow> rows = new ArrayList<>(t.rows);
		rows.removeIf(r -> !Arrays.asList(names).contains(r.name));
		assertEquals(names.length, rows.size());
		return new PanelSnapshot.PartyTab(t.where, t.clock, rows);
	}

	private static Graphics2D screen()
	{
		final Graphics2D g = new BufferedImage(1, 1, 2).createGraphics();
		g.setFont(FONT);
		return g;
	}

	private static int[] pixels(PanelSnapshot.PartyTab t, int most)
	{
		return pixels(PartyOverlay.paint(screen(), t, HP, 0.66, null, GROUND, PartyOverlay.PAD, most));
	}

	private static int[] pixels(BufferedImage i)
	{
		return i.getRGB(0, 0, i.getWidth(), i.getHeight(), null, 0, i.getWidth());
	}

	// ---- the setting ----

	/** The table's first rows, your own in the last place shown when it would be cut; all of it, the bars' scale too, as if they were all. */
	@Test
	public void theTopRowsWithYoursAmongThem()
	{
		final PanelSnapshot.PartyTab fourth = five(4);
		assertArrayEquals(pixels(only(fourth, "Brindle", "you"), 99), pixels(fourth, 2));
		assertArrayEquals(pixels(only(fourth, "Brindle", "Moss Pike", "you"), 99), pixels(fourth, 3));
		assertArrayEquals(pixels(only(fourth, "Brindle", "Moss Pike", "Corvane Ashe", "you"), 99), pixels(fourth, 4));
		assertArrayEquals(pixels(only(fourth, "you"), 99), pixels(fourth, 1));
		final PanelSnapshot.PartyTab first = five(1);
		assertArrayEquals(pixels(only(first, "you", "Brindle"), 99), pixels(first, 2));
		assertArrayEquals(pixels(only(first, "you"), 99), pixels(first, 1));
		final PanelSnapshot.PartyTab last = five(5);
		assertArrayEquals(pixels(only(last, "Brindle", "Moss Pike", "you"), 99), pixels(last, 3));
		for (int most : new int[]{5, 6, 99})
		{
			assertArrayEquals(pixels(last, 99), pixels(last, most));
		}
	}

	private static PvmPerformanceConfig rows(int[] most)
	{
		return new PvmPerformanceConfig()
		{
			@Override
			public int overlayPartyRows()
			{
				return most[0];
			}
		};
	}

	/** 0 is everyone, and a changed setting shows on the next frame. */
	@Test
	public void theSettingIsTheMeters()
	{
		final int[] most = {0};
		final PartyOverlay o = PartyMeterExamples.at(50, 100, 600, true);
		o.plugin.panel = new PvmPerformancePanel(o.plugin, rows(most), null);
		o.plugin.panel.table = five(4);
		o.plugin.panel.hitpoints = HP;
		for (int[] limitAndRows : new int[][]{{0, 5}, {3, 3}, {1, 1}, {0, 5}, {7, 5}})
		{
			most[0] = limitAndRows[0];
			assertEquals(height(limitAndRows[1]), o.render(screen()).height);
		}
	}

	/** Low on the screen it grows upwards by the rows shown, and RuneLite's box is the same at any limit. */
	@Test
	public void lowOnTheScreenItGrowsByTheRowsShown()
	{
		for (int most : new int[]{0, 3, 1})
		{
			final PartyOverlay o = PartyMeterExamples.at(50, 400, 600, true);
			final BufferedImage canvas = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
			final Graphics2D g = canvas.createGraphics();
			g.setFont(FONT);
			g.translate(50, 400);
			assertEquals(height(1), o.draw(g, five(4), HP, 0.66, most).height);
			final int[] lines = lines(canvas, 90);
			assertEquals(400 + height(1) - 1, lines[1]);
			assertEquals(height(most == 0 ? 5 : most), lines[1] - lines[0] + 1);
		}
	}

	/** The first and last lines drawn on. */
	private static int[] lines(BufferedImage canvas, int x)
	{
		int first = -1;
		int last = -1;
		for (int y = 0; y < canvas.getHeight(); y++)
		{
			if (canvas.getRGB(x, y) != 0)
			{
				first = first < 0 ? y : first;
				last = y;
			}
		}
		return new int[]{first, last};
	}

	/** The side panel's table has everyone at any limit. */
	@Test
	public void theSidePanelsTableHasEveryone()
	{
		int[] seen = null;
		for (int most : new int[]{0, 1, 3})
		{
			final PvmPerformancePanel p = new PvmPerformancePanel(new PvmPerformancePlugin(), rows(new int[]{most}), null);
			final PanelSnapshot s = new PanelSnapshot(SidePanelModel.fight(SidePanelTargetExamples.input(
				SidePanelTargetExamples.yama())));
			s.fight.party = PvmPerformancePanel.table(PartyMeterExamples.yamaWithWren(), -1);
			p.apply(s);
			final BufferedImage img = SidePanelProbe.draw(p.fightTab, 1);
			final Rectangle t = p.fightTab.getComponent(1).getBounds();
			final int line = t.height / 4;
			// Its rows' pictures at the left, on each of the three lines under its heads and not on the heads'.
			for (int i = 0; i < 4; i++)
			{
				final java.util.Set<Integer> colours = new java.util.HashSet<>();
				for (int x = 1; x < line - 2; x++)
				{
					colours.add(img.getRGB(t.x + x, t.y + i * line + line / 2));
				}
				assertEquals("line " + i, i > 0, colours.size() > 1);
			}
			final int[] now = pixels(img);
			seen = seen == null ? now : seen;
			assertArrayEquals(seen, now);
		}
	}

	// ---- the height, through RuneLite's own OverlayRenderer ----

	private static void set(Class<?> c, Object o, String field, Object value) throws Exception
	{
		final Field f = c.getDeclaredField(field);
		f.setAccessible(true);
		f.set(o, value);
	}

	/** RuneLite's own class with none of its fields set. */
	private static <T> T bare(Class<T> c) throws Exception
	{
		final Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		return c.cast(((sun.misc.Unsafe) f.get(null)).allocateInstance(c));
	}

	private static Object corners() throws Exception
	{
		final Object out = bare(Class.forName("net.runelite.client.ui.overlay.SnapCorners"));
		for (Field f : out.getClass().getDeclaredFields())
		{
			if (f.getType().getSimpleName().equals("SnapCorner"))
			{
				set(out.getClass(), out, f.getName(), bare(f.getType()));
			}
		}
		return out;
	}

	/** The client's window, 800 by 600, with the meter in it. */
	private static class Window
	{
		final PartyOverlay o;
		final JPanel content = new JPanel();
		final OverlayRenderer renderer = bare(OverlayRenderer.class);
		PanelSnapshot.PartyTab table = five(4);
		int most;
		String hp = HP;
		int[] lines;

		Window(int y, Dimension saved) throws Exception
		{
			o = PartyMeterExamples.at(200, y, 600, true);
			final ClientUI ui = bare(ClientUI.class);
			set(ClientUI.class, ui, "content", content);
			set(Plugin.class, o.plugin, "injector", PartyMeterExamples.proxy(Injector.class, "getInstance", () -> ui));
			set(OverlayRenderer.class, renderer, "client", o.plugin.client);
			set(OverlayRenderer.class, renderer, "clientUI", ui);
			set(OverlayRenderer.class, renderer, "snapCorners", corners());
			set(OverlayRenderer.class, renderer, "mousePosition", new Point());
			set(OverlayRenderer.class, renderer, "overlayOffset", new Point());
			set(OverlayRenderer.class, renderer, "inOverlayManagingMode", true);
			set(OverlayRenderer.class, renderer, "lastHoveredOverlay", o);
			// As RuneLite's start does, with the cursor its usual one.
			o.setPreferredSize(saved);
			frame();
		}

		/** A frame, as renderOverlays has it: the box kept on the screen, the saved size, then the meter's own. */
		void frame() throws Exception
		{
			final Point at = new Point(o.getPreferredLocation());
			final Rectangle b = o.getBounds();
			final Method clamp = OverlayRenderer.class.getDeclaredMethod("clampOverlayLocation", int.class, int.class, int.class,
				int.class, Rectangle.class, Point.class);
			clamp.setAccessible(true);
			clamp.invoke(renderer, at.x, at.y, b.width, b.height, null, at);
			b.setLocation(at);
			if (o.getPreferredSize() != null)
			{
				b.setSize(o.getPreferredSize());
			}
			final BufferedImage canvas = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
			final Graphics2D g = canvas.createGraphics();
			g.setFont(FONT);
			g.translate(at.x, at.y);
			b.setSize(o.draw(g, table, hp, 0.66, most));
			lines = lines(canvas, at.x + 90);
		}

		int rows()
		{
			return (lines[1] - lines[0] + 1 - height(0)) / LINE;
		}

		/** Alt, the mouse down on this edge, and moves of a pixel, with a frame at each. */
		void drag(int cursor, int dx, int dy) throws Exception
		{
			final Rectangle b = new Rectangle(o.getBounds());
			// Two pixels inside the edge, where its cursor shows.
			final boolean left = cursor == Cursor.W_RESIZE_CURSOR || cursor == Cursor.NW_RESIZE_CURSOR
				|| cursor == Cursor.SW_RESIZE_CURSOR;
			final boolean top = cursor == Cursor.N_RESIZE_CURSOR || cursor == Cursor.NW_RESIZE_CURSOR
				|| cursor == Cursor.NE_RESIZE_CURSOR;
			final int x = left ? b.x + 2 : b.x + b.width - 2;
			final int y = top ? b.y + 2 : b.y + b.height - 2;
			content.setCursor(Cursor.getPredefinedCursor(cursor));
			renderer.mousePressed(event(MouseEvent.MOUSE_PRESSED, x, y));
			// Else its first move sorts the overlays' layers, which aren't here.
			set(OverlayRenderer.class, renderer, "startedMovingOverlay", false);
			final int steps = Math.max(Math.abs(dx), Math.abs(dy));
			for (int i = 1; i <= steps; i++)
			{
				renderer.mouseDragged(event(MouseEvent.MOUSE_DRAGGED, x + dx * i / steps, y + dy * i / steps));
				frame();
				between();
			}
			content.setCursor(null);
			frame();
		}

		/** Looked at on every frame of a drag. */
		void between()
		{
		}

		private MouseEvent event(int id, int x, int y)
		{
			return new MouseEvent(content, id, 0, MouseEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1);
		}
	}

	private static final int HIGH = 100;
	private static final int LOW = 420;

	/** What RuneLite saved with a width before, 190 high, limits nothing: today's box and picture, high and low. */
	@Test
	public void aSavedWidthAloneIsAsBefore() throws Exception
	{
		for (int y : new int[]{HIGH, LOW})
		{
			for (Dimension saved : new Dimension[]{null, new Dimension(320, 190)})
			{
				final Window w = new Window(y, saved);
				assertEquals(5, w.rows());
				assertEquals(y == HIGH ? height(5) : height(1), w.o.getBounds().height);
				assertEquals(y == HIGH ? HIGH : LOW + height(1) - height(5), w.lines[0]);
				assertEquals(saved, w.o.getPreferredSize());
				assertArrayEquals(pixels(PartyOverlay.paint(screen(), w.table, HP, 0.66, saved, GROUND, PartyOverlay.PAD, 99)),
					pixels(PartyOverlay.paint(screen(), w.table, HP, 0.66, w.o.getPreferredSize(), GROUND, PartyOverlay.PAD, 5)));
			}
		}
	}

	/** A height that fits so many rows shows them, to the nearest; one at least; 190 and up all, however many. */
	@Test
	public void aHeightShowsTheRowsThatFitIt() throws Exception
	{
		for (int y : new int[]{HIGH, LOW})
		{
			for (int n = 1; n <= 5; n++)
			{
				for (int off : new int[]{-LINE / 2, 0, LINE / 2 - 1})
				{
					assertEquals(n + " rows, " + off, n, new Window(y, new Dimension(300, height(n) + off)).rows());
				}
			}
			assertEquals(1, new Window(y, new Dimension(300, 41)).rows());
			for (int h : new int[]{190, 191, 260})
			{
				final Window w = new Window(y, new Dimension(300, h));
				w.table = many(12);
				w.frame();
				assertEquals(12, w.rows());
			}
			final Window w = new Window(y, new Dimension(300, 189));
			w.table = many(12);
			w.frame();
			assertEquals(8, w.rows());
		}
	}

	private static PanelSnapshot.PartyTab many(int n)
	{
		final List<PanelSnapshot.PartyRow> rows = new ArrayList<>();
		for (int i = 0; i < n; i++)
		{
			rows.add(new PanelSnapshot.PartyRow("Member " + i, Color.GRAY, null, "100", 20 - i, "9.9"));
		}
		return new PanelSnapshot.PartyTab("Yama", "2:24", rows);
	}

	/** The lower of the two limits counts, high and low; without the title there's room for one row more. */
	@Test
	public void theLowerOfTheTwoLimitsCounts() throws Exception
	{
		for (int y : new int[]{HIGH, LOW})
		{
			for (int[] c : new int[][]{{2, 3, 2}, {4, 3, 3}, {0, 3, 3}, {3, 3, 3}})
			{
				final Window w = new Window(y, new Dimension(300, height(c[1])));
				w.most = c[0];
				w.frame();
				assertEquals(c[2], w.rows());
			}
			final Window w = new Window(y, new Dimension(300, height(3)));
			w.hp = null;
			w.frame();
			assertEquals(height(4) - TITLE, w.lines[1] - w.lines[0] + 1);
		}
	}

	/**
	 * The rule: a drag of the left or right edge never changes the rows, on any frame of it, high or low, with a height or
	 * without, even with a member joining on the way. Nor does it change the height that's saved.
	 */
	@Test
	public void aDragOfTheWidthNeverChangesTheRows() throws Exception
	{
		for (int y : new int[]{HIGH, LOW})
		{
			for (Dimension saved : new Dimension[]{null, new Dimension(320, 190), new Dimension(320, height(3) + 5),
				new Dimension(320, 231)})
			{
				for (int[] d : new int[][]{{Cursor.E_RESIZE_CURSOR, 60}, {Cursor.E_RESIZE_CURSOR, -60}, {Cursor.W_RESIZE_CURSOR, 60},
					{Cursor.W_RESIZE_CURSOR, -60}})
				{
					final int[] bad = {0};
					final int rows = saved != null && saved.height < 190 ? 3 : 5;
					// A tall box low on the screen starts a little higher, to be on it.
					final Window w = new Window(y == LOW && saved != null && saved.height > 200 ? 330 : y, saved)
					{
						@Override
						void between()
						{
							bad[0] += rows() == rows ? 0 : 1;
						}
					};
					final int bottom = w.lines[1];
					final int before = w.o.getBounds().width;
					w.drag(d[0], d[1], 7);
					assertEquals(0, bad[0]);
					assertEquals(bottom, w.lines[1]);
					assertEquals(saved == null ? 190 : saved.height, w.o.getPreferredSize().height);
					assertEquals(before + (d[0] == Cursor.E_RESIZE_CURSOR ? d[1] - 2 : 2 - d[1]), w.o.getPreferredSize().width, 4);
				}
			}
			// Three are there, and two more join halfway.
			final PanelSnapshot.PartyTab all = five(4);
			final int[] frames = {0};
			final Window w = new Window(y, null)
			{
				@Override
				void between()
				{
					table = ++frames[0] < 10 ? only(all, "Brindle", "Moss Pike", "you") : all;
				}
			};
			w.between();
			w.frame();
			assertEquals(3, w.rows());
			w.drag(Cursor.E_RESIZE_CURSOR, 30, 0);
			assertEquals(5, w.rows());
		}
	}

	/** The meter's own least width holds, and the left edge stops there with the box where it is. */
	@Test
	public void theWidthStopsAt190() throws Exception
	{
		for (int y : new int[]{HIGH, LOW})
		{
			final Window w = new Window(y, new Dimension(260, 190));
			final int right = w.o.getPreferredLocation().x + 260;
			w.drag(Cursor.W_RESIZE_CURSOR, 200, 0);
			assertEquals(190, w.o.getPreferredSize().width);
			assertEquals(right - 190, w.o.getPreferredLocation().x);
			final Window corner = new Window(y, new Dimension(260, 190));
			corner.drag(Cursor.SE_RESIZE_CURSOR, -200, 0);
			assertEquals(190, corner.o.getPreferredSize().width);
		}
	}

	/** The bottom edge: the rows follow it up and down, all of them again at 190, and the corner stays where it is. */
	@Test
	public void aDragOfTheBottomEdge() throws Exception
	{
		final Window w = new Window(HIGH, null);
		final Point corner = new Point(w.o.getPreferredLocation());
		w.drag(Cursor.S_RESIZE_CURSOR, 0, -2 * LINE);
		assertEquals(3, w.rows());
		assertEquals(HIGH, w.lines[0]);
		w.drag(Cursor.S_RESIZE_CURSOR, 0, -300);
		assertEquals(1, w.rows());
		w.drag(Cursor.S_RESIZE_CURSOR, 0, LINE);
		assertEquals(2, w.rows());
		w.drag(Cursor.S_RESIZE_CURSOR, 0, 200);
		assertEquals(5, w.rows());
		assertTrue(w.o.getPreferredSize().height >= 190);
		assertEquals(corner, w.o.getPreferredLocation());
	}

	/** Taking hold of an edge and letting go changes no row. */
	@Test
	public void aTouchChangesNothing() throws Exception
	{
		for (int cursor = Cursor.SW_RESIZE_CURSOR; cursor <= Cursor.E_RESIZE_CURSOR; cursor++)
		{
			for (int rows = 2; rows <= 5; rows++)
			{
				final Window w = new Window(HIGH, new Dimension(300, height(rows)));
				w.drag(cursor, 1, 1);
				assertEquals(cursor + ", " + rows, rows, w.rows());
			}
		}
	}

	/** Low on the screen: the box is as high as dragged, the rows at its bottom, which stays put while the top is dragged. */
	@Test
	public void aDragOfTheTopEdgeLowOnTheScreen() throws Exception
	{
		final Window w = new Window(500, null)
		{
			@Override
			void between()
			{
				// One lower from 190 up, which is saved a pixel higher than the 190 of before.
				assertEquals(500 + height(1) - 1 + (o.getPreferredSize().height > 190 ? 1 : 0), lines[1]);
				assertEquals(lines[1], o.getBounds().y + o.getBounds().height - 1);
			}
		};
		w.drag(Cursor.N_RESIZE_CURSOR, 0, -2 * LINE);
		assertEquals(3, w.rows());
		assertEquals(500 - 2 * LINE, w.o.getPreferredLocation().y, 4);
		// Its corner stays as the setting changes the rows, and the bottom with it.
		final Point corner = new Point(w.o.getPreferredLocation());
		w.most = 1;
		w.frame();
		assertEquals(1, w.rows());
		assertEquals(500 + height(1) - 1, w.lines[1]);
		assertEquals(corner, w.o.getPreferredLocation());
		w.most = 0;
		w.frame();
		// Down again, to one row, then past 190: no jump on the way, and all the rows.
		w.drag(Cursor.N_RESIZE_CURSOR, 0, 2 * LINE);
		assertEquals(1, w.rows());
		w.drag(Cursor.N_RESIZE_CURSOR, 0, -150);
		assertTrue(w.o.getPreferredSize().height > 190);
		assertEquals(5, w.rows());
	}
}
