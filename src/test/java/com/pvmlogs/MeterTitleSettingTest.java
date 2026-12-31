package com.pvmlogs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.components.ComponentConstants;
import org.junit.Test;

/**
 * T-354 (Eric, 2026-12-30: "can we have an option to hide the boss tilte and just show Player damage dps exp +/- and the
 * player rows?"): Show boss title. On, the meter as it was; off, the same table from its heads down.
 */
public class MeterTitleSettingTest
{
	private static final String HP = "1,645 hp (66%)   ";

	private static SidePanelParty.Input[] parties()
	{
		return new SidePanelParty.Input[]{PartyMeterExamples.yamaAlone(), PartyMeterExamples.yamaDuo(),
			PartyMeterExamples.maidenFive()};
	}

	private static Graphics2D in(Font font)
	{
		final Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		g.setFont(font);
		return g;
	}

	private static int line(Graphics2D g)
	{
		return g.getFontMetrics(LoadoutOverlay.FontRoles.of(g.getFont()).detail).getHeight() + PartyOverlay.PAD;
	}

	private static int title(Graphics2D g)
	{
		return g.getFontMetrics().getHeight() + PartyOverlay.PAD + PartyOverlay.STRIP;
	}

	/** The meter as the plugin draws it, by the setting. */
	private static final class Meter
	{
		final boolean[] title = {true};
		final PartyOverlay overlay;

		Meter(PartyOverlay overlay, SidePanelParty.Input in)
		{
			this.overlay = overlay;
			overlay.plugin.panel = new PvmPerformancePanel(overlay.plugin, new PvmPerformanceConfig()
			{
				@Override
				public boolean overlayPartyTitle()
				{
					return title[0];
				}
			}, null);
			overlay.plugin.panel.table = PvmPerformancePanel.table(in, 0xFF8800);
			overlay.plugin.panel.hitpoints = HP;
			overlay.plugin.panel.left = 0.66;
		}
	}

	/** Off, it is the title's height shorter, and from the heads down the same to the pixel where the width is. */
	@Test
	public void offItStartsAtTheHeads()
	{
		for (Font font : new Font[]{FontManager.getRunescapeFont(), FontManager.getRunescapeSmallFont()})
		{
			final Graphics2D g = in(font);
			for (SidePanelParty.Input in : parties())
			{
				final Meter m = new Meter(new PartyOverlay(new PvmPerformancePlugin()), in);
				m.overlay.setPreferredSize(new Dimension(300, 190));
				final Dimension on = m.overlay.render(g);
				final BufferedImage with = m.overlay.picture.value;
				m.title[0] = false;
				final Dimension off = m.overlay.render(g);
				final BufferedImage without = m.overlay.picture.value;
				assertEquals(new Dimension(300, on.height - title(g)), off);
				final int edge = PartyOverlay.EDGE;
				for (int y = edge; y < off.height; y++)
				{
					for (int x = 0; x < off.width; x++)
					{
						assertEquals(x + ", " + y, with.getRGB(x, y + title(g)), without.getRGB(x, y));
					}
				}
				// And RuneLite's own edge over the heads.
				assertEquals(with.getRGB(60, 0), without.getRGB(60, 0));
				assertEquals(with.getRGB(60, 1), without.getRGB(60, 1));
			}
		}
	}

	/** The next frame has it, and a frame with nothing changed paints nothing. */
	@Test
	public void theSwitchShowsAtOnce()
	{
		final Graphics2D g = in(FontManager.getRunescapeFont());
		final Meter m = new Meter(new PartyOverlay(new PvmPerformancePlugin()), PartyMeterExamples.yamaDuo());
		final int on = m.overlay.render(g).height;
		m.title[0] = false;
		assertEquals(on - title(g), m.overlay.render(g).height);
		m.overlay.render(g);
		assertEquals(2, m.overlay.picture.builds);
		m.title[0] = true;
		assertEquals(on, m.overlay.render(g).height);
	}

	/** With no saved size, as wide as its columns whatever the boss's name; never wider than with the title. */
	@Test
	public void offItsWidthIsItsColumns()
	{
		for (Font font : new Font[]{FontManager.getRunescapeFont(), FontManager.getRunescapeSmallFont()})
		{
			final Graphics2D g = in(font);
			for (SidePanelParty.Input in : parties())
			{
				in.split = null;
				in.scope = "Yama";
				final PanelSnapshot.PartyTab yama = PvmPerformancePanel.table(in, -1);
				in.scope = "A boss whose name is very much longer than the table is wide";
				final PanelSnapshot.PartyTab longer = PvmPerformancePanel.table(in, -1);
				final int own = paint(g, yama, null).getWidth();
				assertEquals(own, paint(g, longer, null).getWidth());
				assertTrue(own <= paint(g, yama, HP).getWidth());
				assertTrue(own < paint(g, longer, HP).getWidth() - 100);
			}
		}
	}

	private static BufferedImage paint(Graphics2D g, PanelSnapshot.PartyTab t, String hitpoints)
	{
		return PartyOverlay.paint(g, t, hitpoints, 0.66, null, ComponentConstants.STANDARD_BACKGROUND_COLOR, PartyOverlay.PAD, 99);
	}

	/**
	 * Low on the screen (T-333) it still grows upwards: one row, two and five end on the same line. RuneLite is told the box
	 * of the heads and one row, whose top left corner, the one it saves, is where it was with the title on.
	 */
	@Test
	public void lowOnTheScreenItStillGrowsUpward()
	{
		final Font font = FontManager.getRunescapeFont();
		final int one = 2 * line(in(font)) + 3 * PartyOverlay.EDGE;
		for (SidePanelParty.Input in : parties())
		{
			final PartyOverlay o = PartyMeterExamples.at(50, 400, 600, true);
			final Meter m = new Meter(o, in);
			final int rows = o.plugin.panel.table.rows.size();
			for (boolean title : new boolean[]{true, false})
			{
				m.title[0] = title;
				final BufferedImage canvas = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
				final Graphics2D g = canvas.createGraphics();
				g.setFont(font);
				g.translate(50, 400);
				final int box = o.render(g).height;
				assertEquals(one + (title ? title(g) : 0), box);
				int first = 0;
				while (canvas.getRGB(90, first) == 0)
				{
					first++;
				}
				assertEquals(400 - (rows - 1) * line(g), first);
				assertTrue(canvas.getRGB(90, 400 + box - 1) != 0);
				assertEquals(0, canvas.getRGB(90, 400 + box));
				assertEquals(new Point(50, 400), o.getPreferredLocation());
			}
		}
	}

	/** The side panel's table has never had a title, and is the same with either. */
	@Test
	public void theSidePanelsTableIsTheSame()
	{
		final int[][] seen = new int[2][];
		for (int i = 0; i < 2; i++)
		{
			final boolean on = i == 0;
			final PvmPerformancePanel p = new PvmPerformancePanel(new PvmPerformancePlugin(), new PvmPerformanceConfig()
			{
				@Override
				public boolean overlayPartyTitle()
				{
					return on;
				}
			}, null);
			final PanelSnapshot s = new PanelSnapshot(SidePanelModel.fight(SidePanelTargetExamples.input(
				SidePanelTargetExamples.yama())));
			s.fight.party = PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(), -1);
			p.apply(s);
			final BufferedImage img = SidePanelProbe.draw(p.fightTab, 1);
			seen[i] = img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
		}
		assertArrayEquals(seen[0], seen[1]);
	}

	/** Between fights, and with no meter to show, the setting changes nothing. */
	@Test
	public void withNoTableThereIsNoMeter()
	{
		final Meter m = new Meter(new PartyOverlay(new PvmPerformancePlugin()), PartyMeterExamples.yamaDuo());
		m.overlay.plugin.panel.table = null;
		m.title[0] = false;
		assertNull(m.overlay.render(in(FontManager.getRunescapeFont())));
	}
}
