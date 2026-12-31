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
	/** RuneLite's Overlay color, as OverlayManager hands it to both boxes; null before it has. */
	private static Color ground;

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
		int hitpoints, double left) throws Exception
	{
		in.scope = fight.getTargetName();
		scene(out, name, fight, attack, PvmPerformancePanel.table(in, LoadoutOverlay.versusColour(fight)),
			LedgerRows.number(hitpoints) + " hp (" + Math.round(100 * left) + "%)   ", left);
	}

	private static void scene(Path out, String name, Fight fight, String attack, PanelSnapshot.PartyTab tab, String hp,
		double left) throws Exception
	{
		// T-331: alone the row has the player's name; this one is made up.
		if (tab.rows.size() < 2)
		{
			tab.rows.get(0).name = "Tamsin Vale";
		}
		final LoadoutOverlay.Loadout l = LedgerExamples.loadout();
		l.attack = attack;
		l.versus = fight.getTargetName();
		l.versusRgb = LoadoutOverlay.versusColour(fight);
		l.specMaxHit = 0;
		for (Font font : new Font[]{FontManager.getRunescapeFont(), FontManager.getRunescapeSmallFont()})
		{
			for (int scale = 1; scale <= 2; scale++)
			{
				final Box box = new Box();
				box.setPreferredColor(ground);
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
					if (ground != null)
					{
						overlay.setPreferredColor(ground);
					}
					if (width > 0)
					{
						overlay.setPreferredSize(new Dimension(width, 190));
					}
					final Dimension table = overlay.draw(g, tab, hp, left, 0);
					w = Math.max(dps.width, table.width) + 12;
					h = dps.height + 2 + table.height + 12;
					g.dispose();
				}
				ImageIO.write(image.getSubimage(0, 0, w * scale, h * scale), "png", out.resolve(name
					+ (font == FontManager.getRunescapeFont() ? "-regular@" : "-small@") + scale + "x.png").toFile());
			}
		}
	}

	/** T-333: one, two and five rows at one saved spot, low or high on a canvas, RuneLite's bounds drawn in yellow. */
	private static void grows(Path out, boolean low) throws Exception
	{
		final int y = low ? 176 : 24;
		final BufferedImage image = new BufferedImage(2 * 900, 2 * 260, BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = image.createGraphics();
		g.scale(2, 2);
		g.setColor(new Color(0x3A342C));
		g.fillRect(0, 0, 900, 260);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		int x = 10;
		for (SidePanelParty.Input in : new SidePanelParty.Input[]{PartyMeterExamples.yamaAlone(), PartyMeterExamples.yamaDuo(),
			PartyMeterExamples.maidenFive()})
		{
			final Graphics2D at = (Graphics2D) g.create();
			at.translate(x, y);
			at.setFont(FontManager.getRunescapeFont());
			final PanelSnapshot.PartyTab tab = PvmPerformancePanel.table(in, BossColours.of(in.scope));
			tab.rows.get(0).name = tab.rows.size() < 2 ? "Tamsin Vale" : tab.rows.get(0).name;
			final Dimension size = PartyMeterExamples.at(x, y, 260, true).draw(at, tab, "", 0, 0);
			at.setColor(Color.YELLOW);
			at.drawRect(-1, -1, size.width + 1, size.height + 1);
			at.fillRect(-4, -4, 7, 7);
			x += size.width + 20;
		}
		ImageIO.write(image.getSubimage(0, 0, 2 * (x - 10), image.getHeight()), "png", out.resolve(low ? "grows-low.png"
			: "grows-high.png").toFile());
	}

	public static void main(String[] args) throws Exception
	{
		final Path out = Paths.get(args[0]);
		width = args.length > 1 ? Integer.parseInt(args[1]) : 0;
		Files.createDirectories(out);
		grows(out, true);
		grows(out, false);
		scene(out, "yama", new Fight("Yama", 14176, 1, 2500, 1_000L, null, 0), "Emberlight", PartyMeterExamples.yamaDuo(),
			2500, 1);
		scene(out, "araxxor", new Fight("Araxxor", 13668, 1, 1020, 1_000L, null, 0), "Abyssal tentacle",
			PartyMeterExamples.yamaDuo(), 512, 0.502);
		scene(out, "maiden", new Fight("The Maiden of Sugadinti", 8360, 1, 3500, 1_000L, RaidType.THEATRE_OF_BLOOD, 1),
			"Scythe of vitur", PartyMeterExamples.maidenFive(), 175, 0.05);
		// The Wardens' phase 2: hits that can't miss and barely vary, so no member has a percentile.
		final SidePanelParty.Input flat = PartyMeterExamples.yamaDuo();
		flat.split = null;
		flat.members.forEach(m ->
		{
			m.figures.p = -1;
			m.figures.b = null;
			m.figures.ad = null;
			m.figures.e = m.figures.d * 1.02;
		});
		scene(out, "wardens", new Fight("Elidinis' Warden", 11755, 1, 2235, 1_000L, RaidType.TOMBS_OF_AMASCUT, 2),
			"Tumeken's shadow", flat, 1120, 0.5);
		// T-326: alone, and three with one not sharing.
		final SidePanelParty.Input alone = PartyMeterExamples.yamaDuo();
		alone.members.remove(1);
		// Out of a party RuneLite has no picture of you.
		alone.members.get(0).avatar = null;
		alone.othersDamage = 0;
		alone.split = null;
		scene(out, "alone", new Fight("Vardorvis", 12223, 1, 700, 1_000L, null, 0), "Emberlight", alone, 418, 0.597);
		// T-331: the same in a party of one, where RuneLite has your picture.
		alone.members.get(0).avatar = SidePanelPartyExamples.picture(1, 'Y');
		scene(out, "alone-picture", new Fight("Vardorvis", 12223, 1, 700, 1_000L, null, 0), "Emberlight", alone, 418, 0.597);
		alone.members.get(0).avatar = null;
		// T-328: the same, ahead of expected.
		alone.members.get(0).figures.d += 330;
		scene(out, "alone-above", new Fight("Vardorvis", 12223, 1, 700, 1_000L, null, 0), "Emberlight", alone, 418, 0.597);
		final SidePanelParty.Input trio = PartyMeterExamples.yamaDuo();
		trio.unshared.add(new SidePanelParty.Unshared(13, "Wren", SidePanelPartyExamples.picture(2, 'W')));
		trio.othersDamage += 1_020;
		trio.split[0] += 1_020;
		scene(out, "trio", new Fight("Yama", 14176, 1, 2500, 1_000L, null, 0), "Emberlight", trio, 1645, 0.658);
		// T-334: well short of expected, alone and in a duo, on the standard ground and a dark one.
		for (Color c : new Color[]{null, new Color(20, 34, 64, 200)})
		{
			ground = c;
			for (boolean one : new boolean[]{true, false})
			{
				final SidePanelParty.Input in = PartyMeterExamples.wellShort(one);
				if (one)
				{
					in.members.get(0).avatar = null;
				}
				scene(out, "short-" + (one ? "alone" : "duo") + (c == null ? "" : "-dark"), new Fight("Vardorvis", 12223, 1, 700, 1_000L,
					null, 0), "Emberlight", in, 233, 0.333);
				// T-337: a row over expected and a row short of it, you over in the first.
				scene(out, "shades-" + (one ? "you" : "partner") + (c == null ? "" : "-dark"), new Fight("Yama", 14176, 1, 2500, 1_000L,
					null, 0), "Emberlight", PartyMeterExamples.overAndShort(one), 754, 0.302);
			}
		}
		ground = null;
		// T-331: kept up between fights, and before any.
		final Fight yama = new Fight("Yama", 14176, 1, 2500, 1_000L, null, 0);
		scene(out, "kept", yama, "Emberlight", PvmPerformancePanel.table(PartyMeterExamples.yamaDuo(),
			LoadoutOverlay.versusColour(yama)), "", 0);
		scene(out, "before", yama, "Emberlight", new PvmPerformancePanel(null, null, null).party, "", 0);
		// T-328: RuneLite's Overlay color, a dark blue and a light, see-through grey.
		for (Color c : new Color[]{new Color(20, 34, 64, 200), new Color(200, 200, 200, 110)})
		{
			ground = c;
			// T-347: five, and alone ahead of expected.
			scene(out, "maiden-" + c.getBlue(), new Fight("The Maiden of Sugadinti", 8360, 1, 3500, 1_000L,
				RaidType.THEATRE_OF_BLOOD, 1), "Scythe of vitur", PartyMeterExamples.maidenFive(), 175, 0.05);
			scene(out, "alone-above-" + c.getBlue(), new Fight("Vardorvis", 12223, 1, 700, 1_000L, null, 0), "Emberlight", alone, 418,
				0.597);
			scene(out, "ground-" + c.getBlue(), new Fight("Yama", 14176, 1, 2500, 1_000L, null, 0), "Emberlight",
				PartyMeterExamples.yamaDuo(), 1645, 0.658);
		}
	}
}
