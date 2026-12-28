package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.pvmlogs.SidePanelStyle.Type;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Test;

/**
 * The side panel's text: one look since T-325, a new install's (T-053's Larger text and Smooth font, both on since T-231).
 */
public class SidePanelTextSettingsTest
{
	private static final Object DESKTOP = SidePanelStyle.desktopHints;

	@After
	public void theDesktopsOwnHints()
	{
		SidePanelStyle.desktopHints = DESKTOP;
	}

	@Test
	public void theClockIsRuneScapesAndTheRestTheSystemsAtTheirSizes()
	{
		assertEquals("RuneScape", Type.CLOCK.font.getFamily());
		assertEquals(32, Type.CLOCK.font.getSize());
		assertEquals(26, Type.CLOCK.lineHeight);
		assertEquals(14, Type.TITLE.font.getSize());
		assertEquals(14, Type.BODY.font.getSize());
		assertEquals(12, Type.SMALL.font.getSize());
		assertTrue(Type.TITLE.font.isBold());
		assertFalse(Type.BODY.font.isBold() || Type.SMALL.font.isBold());
		final Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
		for (Type type : new Type[]{Type.TITLE, Type.BODY, Type.SMALL})
		{
			assertEquals(SidePanelStyle.FAMILY, type.font.getName());
			final FontMetrics fm = g.getFontMetrics(type.font);
			assertEquals(type.name(), fm.getAscent() + fm.getDescent(), type.lineHeight);
		}
		g.dispose();
	}

	@Test
	public void segoeUiWhereInstalledElseSansSerif()
	{
		assertEquals("Segoe UI", SidePanelStyle.family(new String[]{"Arial", "Segoe UI"}));
		assertEquals(Font.SANS_SERIF, SidePanelStyle.family(new String[]{"Arial", "Tahoma"}));
		assertEquals(Font.SANS_SERIF, SidePanelStyle.family(new String[0]));
	}

	@Test
	public void aTextLaidOutAtOneScaleIsNotCutAtAnother()
	{
		// A font's rounded advances differ from scale to scale: measured at 100% and drawn at 150%, "+11 s" lost its last
		// characters. Measured and drawn with fractional advances, it fits at every scale.
		final String[] samples = {"+11 s", "14 s slower", "+1:05", "bottom 20%", "688/778", "Damage taken", "99% (-3 s)",
			"Vardorvis", "2:16", "100%"};
		for (Type type : Type.values())
		{
			for (String sample : samples)
			{
				for (double scale : new double[]{1, 1.25, 1.5, 1.75, 2})
				{
					// Measured as a part lays itself out; drawn at the scale into exactly that room.
					final int width = SidePanelFold.width(type, sample);
					final BufferedImage img = new BufferedImage((int) Math.ceil(width * scale) + 1,
						(int) Math.ceil(type.lineHeight * scale) + 1, BufferedImage.TYPE_INT_RGB);
					final Graphics2D g = img.createGraphics();
					g.scale(scale, scale);
					final List<String> drawn = new java.util.ArrayList<>();
					SidePanelFold.drawn = drawn;
					try
					{
						SidePanelFold.text(g, sample, type, Color.WHITE, 0, 0, width, false);
					}
					finally
					{
						SidePanelFold.drawn = null;
					}
					g.dispose();
					assertEquals(type + " \"" + sample + "\" at " + scale + "x", sample, drawn.get(0));
				}
			}
		}
	}

	private static Graphics2D hinted(int imageType)
	{
		final Graphics2D g = new BufferedImage(4, 4, imageType).createGraphics();
		SidePanelStyle.textHints(g);
		return g;
	}

	@Test
	public void subpixelOnOpaqueSurfacesAndGreyscaleOnOthers()
	{
		SidePanelStyle.desktopHints = null;
		final Graphics2D opaque = hinted(BufferedImage.TYPE_INT_RGB);
		assertEquals(RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB, opaque.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING));
		assertEquals(RenderingHints.VALUE_FRACTIONALMETRICS_ON, opaque.getRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS));
		assertEquals(RenderingHints.VALUE_TEXT_ANTIALIAS_ON, hinted(BufferedImage.TYPE_INT_ARGB).getRenderingHint(
			RenderingHints.KEY_TEXT_ANTIALIASING));
	}

	@Test
	public void theDesktopsOwnHintsWhereItGivesThem()
	{
		final Map<RenderingHints.Key, Object> desktop = new HashMap<>();
		desktop.put(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_VRGB);
		desktop.put(RenderingHints.KEY_TEXT_LCD_CONTRAST, 140);
		SidePanelStyle.desktopHints = desktop;
		final Graphics2D g = hinted(BufferedImage.TYPE_INT_RGB);
		assertEquals(RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_VRGB, g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING));
		assertEquals(140, g.getRenderingHint(RenderingHints.KEY_TEXT_LCD_CONTRAST));
		// Still greyscale where there is alpha.
		assertEquals(RenderingHints.VALUE_TEXT_ANTIALIAS_ON, hinted(BufferedImage.TYPE_INT_ARGB).getRenderingHint(
			RenderingHints.KEY_TEXT_ANTIALIASING));
	}

	@Test
	public void theSameShapeAgainIsNoRebuildAndKeepsToTheSidebarsWidth()
	{
		final PvmPerformancePanel panel = SidePanelProbe.panel(SidePanelExamples.ruledKill(true));
		final int builds = panel.fightTab().builds();
		panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.ruledKill(true))));
		assertEquals(builds, panel.fightTab().builds());
		assertTrue(panel.fightTab().getPreferredSize().width <= SidePanelProbe.SIDEBAR - SidePanelProbe.SCROLLBAR);
	}
}
