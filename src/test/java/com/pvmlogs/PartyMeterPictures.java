package com.pvmlogs;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.imageio.ImageIO;
import net.runelite.client.ui.FontManager;

/** T-318: trial B's box, and the DPS box over it, for the two scenes, at 1x and 2x in the regular and small fonts. */
public final class PartyMeterPictures
{
	private PartyMeterPictures()
	{
	}

	static LoadoutOverlay.Loadout loadout(boolean yama)
	{
		final LoadoutOverlay.Loadout l = LedgerExamples.loadout();
		l.attack = yama ? "Emberlight" : "Scythe of vitur";
		l.versus = yama ? "Yama" : "The Maiden of Sugadinti";
		l.versusRgb = BossColours.of(yama ? "Yama" : "Theatre of Blood");
		l.maxHit = yama ? 62 : 49;
		l.accuracy = yama ? 0.71 : 0.83;
		l.dps = yama ? 8.8 : 11.2;
		l.specMaxHit = 0;
		return l;
	}

	public static void main(String[] args) throws Exception
	{
		final Path out = Paths.get(args[0]);
		Files.createDirectories(out);
		for (boolean yama : new boolean[]{true, false})
		{
			for (int f = 0; f < 2; f++)
			{
				final Font font = f == 0 ? FontManager.getRunescapeFont() : FontManager.getRunescapeSmallFont();
				for (int scale = 1; scale <= 2; scale++)
				{
					final PartyOverlay box = new PartyOverlay(null);
					final PanelSnapshot.PartyTab tab = SidePanelParty.party(yama ? PartyMeterExamples.yamaDuo()
						: PartyMeterExamples.maidenFive()).view(0);
					Dimension size = null;
					BufferedImage image = null;
					// Twice, as RuneLite draws it frame after frame.
					for (int pass = 0; pass < 2; pass++)
					{
						image = new BufferedImage(300 * scale, 220 * scale, BufferedImage.TYPE_INT_RGB);
						final Graphics2D g = image.createGraphics();
						g.setColor(new Color(0x3A342C));
						g.fillRect(0, 0, image.getWidth(), image.getHeight());
						g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
						g.scale(scale, scale);
						g.translate(6, 6);
						g.setFont(font);
						size = box.draw(g, tab);
						g.dispose();
					}
					ImageIO.write(image.getSubimage(0, 0, (size.width + 12) * scale, (size.height + 12) * scale), "png",
						out.resolve("b-" + (yama ? "yama" : "maiden") + (f == 0 ? "-regular@" : "-small@") + scale + "x.png")
							.toFile());
				}
			}
		}
	}
}
