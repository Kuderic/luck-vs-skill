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
import net.runelite.client.ui.overlay.OverlayPanel;

/**
 * T-320, not a test: the party's table under the DPS box, as RuneLite stacks two boxes in one corner, for two bosses and a
 * raid's room, at 1x and 2x in the regular and small fonts. Names, pictures and figures are made up.
 */
public final class PartyMeterPictures
{
	/** A width dragged to; 0 for none. */
	private static int width;
	/** The hitpoints as a strip under the title, not its ground. */
	private static boolean strip;

	private PartyMeterPictures()
	{
	}

	/** The DPS box as {@link LoadoutOverlay#draw} paints it. */
	private static final class Box extends OverlayPanel
	{
		Dimension draw(Graphics2D g, LoadoutOverlay.Loadout l)
		{
			final LoadoutOverlay.Lines built = LoadoutOverlay.lines(g, LoadoutOverlay.loadout(l, false), getPreferredSize());
			panelComponent.getChildren().clear();
			panelComponent.getChildren().addAll(built.components);
			panelComponent.setPreferredSize(new Dimension(built.width, 0));
			return super.render(g);
		}
	}

	private static void scene(Path out, String name, Fight fight, String attack, SidePanelParty.Input in,
		String hp, double left) throws Exception
	{
		final LoadoutOverlay.Loadout l = LedgerExamples.loadout();
		l.attack = attack;
		l.versus = fight.getTargetName();
		l.versusRgb = LoadoutOverlay.versusColour(fight);
		l.specMaxHit = 0;
		in.scope = fight.getTargetName();
		final PanelSnapshot.PartyTab tab = PvmPerformancePanel.table(in, LoadoutOverlay.versusColour(fight));
		for (Font font : new Font[]{FontManager.getRunescapeFont(), FontManager.getRunescapeSmallFont()})
		{
			for (int scale = 1; scale <= 2; scale++)
			{
				final Box box = new Box();
				BufferedImage image = null;
				int w = 0;
				int h = 0;
				// Twice, as RuneLite draws it frame after frame.
				for (int pass = 0; pass < 2; pass++)
				{
					image = new BufferedImage(420 * scale, 320 * scale, BufferedImage.TYPE_INT_RGB);
					final Graphics2D g = image.createGraphics();
					g.setColor(new Color(0x3A342C));
					g.fillRect(0, 0, image.getWidth(), image.getHeight());
					g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
					g.scale(scale, scale);
					g.translate(6, 6);
					g.setFont(font);
					final Dimension dps = box.draw(g, l);
					g.translate(0, dps.height + 2);
					g.setFont(font);
					final PartyOverlay overlay = new PartyOverlay(null);
					if (width > 0)
					{
						overlay.setPreferredSize(new Dimension(width, 0));
					}
					final Dimension table = overlay.draw(g, tab, hp, strip ? 0 : left);
					if (strip)
					{
						// The other form (the queue's 00:25 note), for Eric to choose from: drawn here alone.
						final int title = g.getFontMetrics().getHeight() + 4;
						g.setColor(new Color(0xC83C3C));
						g.fillRect(1, title - 3, (int) Math.ceil((table.width - 2) * left), 3);
					}
					w = Math.max(dps.width, table.width) + 12;
					h = dps.height + 2 + table.height + 12;
					g.dispose();
				}
				ImageIO.write(image.getSubimage(0, 0, w * scale, h * scale), "png", out.resolve(name
					+ (font == FontManager.getRunescapeFont() ? "-regular@" : "-small@") + scale + "x.png").toFile());
			}
		}
	}

	public static void main(String[] args) throws Exception
	{
		final Path out = Paths.get(args[0]);
		width = args.length > 1 ? Integer.parseInt(args[1]) : 0;
		strip = args.length > 2;
		Files.createDirectories(out);
		scene(out, "yama", new Fight("Yama", 14176, 1, 2500, 1_000L, null, 0), "Emberlight", PartyMeterExamples.yamaDuo(),
			"1,645 hp   ", 0.658);
		scene(out, "araxxor", new Fight("Araxxor", 13668, 1, 1020, 1_000L, null, 0), "Abyssal tentacle",
			PartyMeterExamples.yamaDuo(), "512 hp   ", 0.502);
		scene(out, "maiden", new Fight("The Maiden of Sugadinti", 8360, 1, 3500, 1_000L, RaidType.THEATRE_OF_BLOOD, 1),
			"Scythe of vitur", PartyMeterExamples.maidenFive(), "2,745 hp   ", 0.784);
	}
}
