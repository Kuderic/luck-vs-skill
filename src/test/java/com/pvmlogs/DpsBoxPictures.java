package com.pvmlogs;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayPanel;

/**
 * T-241: the DPS box drawn the way {@link LoadoutOverlay} draws it (its rows,
 * {@code lines} and an {@code OverlayPanel}), for a fixed
 * set of states, in the three RuneScape fonts at 1x and 2x. Run before and after
 * a change to the overlays and compare the pictures pixel for pixel.
 * <p>
 * {@code java -cp <test classpath> com.pvmlogs.DpsBoxPictures <out dir>}
 */
public final class DpsBoxPictures
{
	private DpsBoxPictures()
	{
	}

	/** The box as the overlay builds and paints it (T-248: directly, as RuneLite's overlays are). */
	private static final class Box extends OverlayPanel
	{
		Dimension draw(Graphics2D g, LoadoutOverlay.Loadout l, boolean warning, Dimension saved)
		{
			setPreferredSize(saved);
			final LoadoutOverlay.Lines built = LoadoutOverlay.lines(g, LoadoutOverlay.loadout(l, warning),
				getPreferredSize());
			if (built == null)
			{
				return null;
			}
			panelComponent.getChildren().clear();
			panelComponent.getChildren().addAll(built.components);
			panelComponent.setPreferredSize(new Dimension(built.width, 0));
			return super.render(g);
		}
	}

	/** One state: the figures, the warning and a saved width (null for none). */
	private static final class State
	{
		final LoadoutOverlay.Loadout loadout;
		final boolean warning;
		final Dimension saved;

		State(LoadoutOverlay.Loadout loadout, boolean warning, Dimension saved)
		{
			this.loadout = loadout;
			this.warning = warning;
			this.saved = saved;
		}
	}

	static Map<String, State> states()
	{
		final Map<String, State> s = new LinkedHashMap<>();
		final LoadoutOverlay.Loadout tentacle = LedgerExamples.loadout();
		tentacle.versus = "Vardorvis";
		tentacle.versusRgb = BossColours.of("Vardorvis");
		s.put("1-fight", new State(tentacle, false, null));
		s.put("2-unsure", new State(tentacle, true, null));

		final LoadoutOverlay.Loadout fang = new LoadoutOverlay.Loadout();
		fang.attack = "Osmumten's fang";
		fang.maxHit = 44;
		fang.versus = "Vardorvis";
		s.put("3-no-data", new State(fang, false, null));

		final LoadoutOverlay.Loadout blowpipe = new LoadoutOverlay.Loadout();
		blowpipe.attack = "Toxic blowpipe";
		blowpipe.versus = "Dusk";
		blowpipe.versusRgb = BossColours.of("Grotesque Guardians");
		blowpipe.maxHit = 27;
		blowpipe.accuracy = 0.58;
		blowpipe.dps = 6.4;
		blowpipe.specMaxHit = 40;
		blowpipe.specAccuracy = 0.58;
		blowpipe.specAverage = 11.6;
		s.put("4-grouped", new State(blowpipe, false, null));

		final LoadoutOverlay.Loadout idle = new LoadoutOverlay.Loadout();
		idle.attack = "Abyssal tentacle";
		idle.maxHit = 46;
		idle.specMaxHit = 48;
		s.put("5-idle", new State(idle, false, null));

		final LoadoutOverlay.Loadout claws = new LoadoutOverlay.Loadout();
		claws.attack = "Burning claws";
		claws.versus = "Vorkath";
		claws.versusRgb = BossColours.of("Vorkath");
		claws.maxHit = 41;
		claws.accuracy = 0.62;
		claws.dps = 5.9;
		claws.specMaxHit = 48;
		claws.specAccuracy = 0.71;
		claws.specAverage = 17.8;
		claws.specExtra = 8.2;
		claws.specExtraKind = "burn";
		s.put("6-burn", new State(claws, false, null));

		final LoadoutOverlay.Loadout bolts = new LoadoutOverlay.Loadout();
		bolts.attack = "Dragon hunter crossbow";
		bolts.versus = "Vorkath";
		bolts.versusRgb = BossColours.of("Vorkath");
		bolts.ownMaxHit = 52;
		bolts.maxHit = 67;
		bolts.accuracy = 0.81;
		bolts.dps = 9.7;
		bolts.procs = Arrays.asList(new MaxHitProc("ruby", 0.066, false, 100, EnchantedBolt.RUBY.rule()));
		s.put("7-proc", new State(bolts, false, null));

		final LoadoutOverlay.Loadout queen = LedgerExamples.loadout();
		queen.attack = "Toxic blowpipe";
		queen.versus = "Eldric the Fire Queen";
		queen.versusRgb = BossColours.of("The Royal Titans");
		s.put("8-narrow", new State(queen, false, new Dimension(110, 0)));

		final LoadoutOverlay.Loadout staff = LedgerExamples.loadout();
		staff.attack = "Harmonised nightmare staff (Fire Surge)";
		staff.versus = "Vardorvis";
		s.put("9-spell", new State(staff, false, null));
		return s;
	}

	/** Each state's rows as the box builds them, before any saved width cuts them. */
	static Map<String, List<LoadoutOverlay.Row>> rows()
	{
		final Map<String, List<LoadoutOverlay.Row>> rows = new LinkedHashMap<>();
		for (Map.Entry<String, State> state : states().entrySet())
		{
			rows.put(state.getKey(), LoadoutOverlay.loadout(state.getValue().loadout, state.getValue().warning));
		}
		return rows;
	}

	public static void main(String[] args) throws IOException
	{
		final Path out = Paths.get(args.length > 0 ? args[0] : "build/dps-box-pictures");
		Files.createDirectories(out);
		final Map<String, Font> fonts = new LinkedHashMap<>();
		fonts.put("regular", FontManager.getRunescapeFont());
		fonts.put("bold", FontManager.getRunescapeBoldFont());
		fonts.put("small", FontManager.getRunescapeSmallFont());
		for (Map.Entry<String, State> state : states().entrySet())
		{
			for (Map.Entry<String, Font> font : fonts.entrySet())
			{
				for (int scale = 1; scale <= 2; scale++)
				{
					final BufferedImage image = new BufferedImage(260 * scale, 160 * scale, BufferedImage.TYPE_INT_ARGB);
					final Graphics2D g = image.createGraphics();
					g.setColor(new Color(0x3A, 0x34, 0x2C));
					g.fillRect(0, 0, image.getWidth(), image.getHeight());
					g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
					g.scale(scale, scale);
					g.translate(6, 6);
					g.setFont(font.getValue());
					final State st = state.getValue();
					// Twice, as RuneLite draws it frame after frame: the first lays out, the second draws at the settled size.
					final Box box = new Box();
					final Graphics2D scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
					scratch.setTransform(g.getTransform());
					scratch.setFont(g.getFont());
					box.draw(scratch, st.loadout, st.warning, st.saved);
					scratch.dispose();
					final Dimension size = box.draw(g, st.loadout, st.warning, st.saved);
					g.dispose();
					final BufferedImage cropped = size == null ? image
						: image.getSubimage(0, 0, Math.min(image.getWidth(), (size.width + 12) * scale),
						Math.min(image.getHeight(), (size.height + 12) * scale));
					ImageIO.write(cropped, "png", out.resolve(state.getKey() + "-" + font.getKey() + "@" + scale + "x.png")
						.toFile());
				}
			}
		}
	}
}
