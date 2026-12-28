package com.pvmlogs;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.ui.overlay.components.PanelComponent;

/**
 * Not a test: writes every picture in the README (T-048) from the plugin's own drawing code, so they look exactly as
 * the game draws them, show no account details, and can be made again whenever the look changes.
 * <pre>
 *   ./gradlew shadowJar
 *   java -Djava.awt.headless=true -cp build/libs/pvm-logs-*-all.jar com.pvmlogs.ReadmePictures [out dir]
 * </pre>
 * The out dir defaults to {@code docs/images}. It reads the render harness ({@link SidePanelProbe} and the panel's
 * examples) without changing it.
 * <ul>
 * <li>The DPS box: rows turned into line components by {@link LoadoutOverlay#lines} as the overlay does, in
 * RuneLite's own {@link PanelComponent} with its standard background, over a neutral dark scene (the box is
 * see-through). The box and the Fight tab come from one simulated kill, {@link Graardor}. T-241: the fight overlay's
 * pictures are gone with it.</li>
 * <li>The side panel's party, through {@link SidePanelProbe}: a ToA room where every member runs the plugin.</li>
 * <li>The kill card after that kill, cut above Tools.</li>
 * </ul>
 * T-280: the panels at {@link #SCALE} with a new install's text (Larger text, Smooth font), shown at half size. T-281:
 * the README shows only the DPS overlay, drawn at {@link #OVERLAY_SCALE}; {@code main} writes only that one, and
 * T-330's candidate for it.
 */
public final class ReadmePictures
{
	/** Space around a box on its backdrop, and between two stacked boxes (RuneLite stacks overlays 2 px apart). */
	private static final int MARGIN = 10;
	private static final int STACK_GAP = 2;


	private ReadmePictures()
	{
	}

	public static void main(String[] args) throws IOException
	{
		final Path out = Paths.get(args.length > 0 ? args[0] : "docs/images");
		Files.createDirectories(out);
		RuneLiteLAF.setup();

		// T-281: the README draws only the DPS overlay, at 3x and shown at half (about 1.5x), so the pixel font lands on
		// whole pixels. The panel pictures (fightTab, party) are no longer on the page; their code stays for a later one.
		final Graardor g = new Graardor();
		png(out, "overlay-loadout", overlays(OVERLAY_SCALE, null, LoadoutOverlay.loadout(g.versus(hammer()), false)));
		// T-330: a candidate for its place, with the DPS meter under it. Eric picks one.
		png(out, "overlay-loadout-and-meter", overlays(OVERLAY_SCALE, g.meter(), LoadoutOverlay.loadout(g.versus(hammer()),
			false)));
	}

	/** T-280: the panel pictures are drawn at this scale and shown at 1 / SCALE of their pixels. */
	static final double SCALE = 2;
	/** T-281: the README's DPS overlay is drawn at this scale and shown at half its pixels. */
	static final double OVERLAY_SCALE = 3;
	/** T-330: Graardor's hitpoints on the meter's title, as the panel writes them. */
	private static final String METER_HITPOINTS = "68 hp (27%)   ";
	private static final double METER_LEFT = 68 / 255.0;

	/**
	 * T-197: the Fight tab as a new install shows it: the panel's folds follow Celebrations, as the setting drives both in
	 * game (the same steps as SidePanelPictures' own Celebrations renders).
	 */
	static BufferedImage fightTab(SidePanelModel.Input in)
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(in)));
		// T-280: the card and Damage, cut above Tools, so it sits beside the party picture at about its height.
		return upTo(panel.fightTab, 1);
	}

	// ---- Overlays ----

	/**
	 * One simulated kill at General Graardor for the README's overlays and Fight tab, so every picture tells the same
	 * story (Eric, 2026-10-28: the Defence card's hammer and the Damage card's specs must agree). An Abyssal tentacle,
	 * two Dragon warhammer specs to open, the first missed and the second landed (Defence 250 → 175), a thrall, no
	 * healing. Graardor, not Vardorvis, because Vardorvis's Defence can't be drained.
	 */
	static final class Graardor
	{
		/** Graardor's levels, from the wiki: 255 hitpoints, 250 Defence, 80 Magic; a hammer takes 30% of Defence. */
		static final int HP = 255;
		static final int DEFENCE = 250;
		static final int MAGIC = 80;
		final SidePanelModel.Input panel;
		private final Fight fight;

		Graardor()
		{
			final Kill kill = Kill.graardor();
			fight = kill.fight;
			while (!kill.over())
			{
				kill.run(1);
			}
			kill.end();
			panel = kill.input(new SidePanelWeaponRows());
			panel.ended = true;
			panel.killed = true;
			panel.endMillis = kill.now();
			// T-197: the kill card (T-188) as a new install shows it: KC 412. T-238: no record on the card.
			panel.kc = 412;
		}

		/** The DPS overlay's `vs` line (T-073), named and coloured as the plugin does it for this fight. */
		LoadoutOverlay.Loadout versus(LoadoutOverlay.Loadout l)
		{
			l.versus = LoadoutOverlay.versus(fight);
			l.versusRgb = LoadoutOverlay.versusColour(fight);
			return l;
		}

		/** T-330: the DPS meter in a duo at him, 21 seconds in. An invented name; figures that fit his 255 hitpoints. */
		PanelSnapshot.PartyTab meter()
		{
			final SidePanelParty.Input in = new SidePanelParty.Input();
			in.scope = fight.getTargetName();
			in.seconds = 35 * 0.6;
			in.members.add(member(SidePanelParty.YOU_ID, "you", 83, 97, 0.27, 'Y', 1));
			in.members.add(member(21, "Brindle", 104, 93, 0.70, 'B', 6));
			return PvmPerformancePanel.table(in, LoadoutOverlay.versusColour(fight));
		}

		private static SidePanelParty.Member member(long id, String name, int damage, double expected, double luck,
			char letter, int picture)
		{
			final LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(new double[]{damage, 0, expected, 35, 35, luck, 0});
			u.r = "General Graardor";
			final SidePanelParty.Member m = new SidePanelParty.Member(id, name, id == SidePanelParty.YOU_ID, u);
			m.avatar = SidePanelPartyExamples.picture(picture, letter);
			return m;
		}
	}

	/** The Dragon warhammer, for the DPS overlay's picture: its own figures and its special's (×1.5 max hit). */
	static LoadoutOverlay.Loadout hammer()
	{
		final LoadoutOverlay.Loadout l = new LoadoutOverlay.Loadout();
		l.attack = "Dragon warhammer";
		l.maxHit = 44;
		l.accuracy = 0.49;
		// 44 max, 49%: about 10.8 a swing every 3.6 s.
		l.dps = 3.0;
		l.specMaxHit = Kill.HAMMER_MAX;
		l.specAccuracy = Kill.HAMMER_ACCURACY;
		l.specAverage = Kill.HAMMER_ACCURACY * Kill.HAMMER_MAX / 2.0;
		return l;
	}

	/** One or more overlay boxes stacked top-left over the scene, as RuneLite stacks them, the DPS meter under them if given. */
	static BufferedImage overlays(double scale, PanelSnapshot.PartyTab meter, List<?>... boxes)
	{
		final Font font = FontManager.getRunescapeFont();
		final List<PanelComponent> panels = new ArrayList<>();
		final List<Dimension> sizes = new ArrayList<>();
		final Graphics2D probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		probe.setFont(font);
		int width = 0;
		int height = 0;
		for (List<?> box : boxes)
		{
			@SuppressWarnings("unchecked")
			final List<LoadoutOverlay.Row> rows = (List<LoadoutOverlay.Row>) box;
			final LoadoutOverlay.Lines lines = LoadoutOverlay.lines(probe, rows, null);
			final PanelComponent panel = new PanelComponent();
			panel.getChildren().addAll(lines.components);
			panel.setPreferredSize(new Dimension(lines.width, 0));
			// Twice, as RuneLite does across frames: the first lays out, the second draws at the settled size.
			panel.render(probe);
			final Dimension size = panel.render(probe);
			panels.add(panel);
			sizes.add(size);
			width = Math.max(width, size.width);
			height += size.height + (height == 0 ? 0 : STACK_GAP);
		}
		// His 68 hitpoints left of 255 are what the two have dealt.
		final PartyOverlay table = new PartyOverlay(null);
		if (meter != null)
		{
			final Dimension size = table.draw(probe, meter, METER_HITPOINTS, METER_LEFT);
			width = Math.max(width, size.width);
			height += STACK_GAP + size.height;
		}
		probe.dispose();

		// T-280: the scene only as wide as the box and its margin; the picture sits on a line of its own.
		// T-281: an even width, so half the scaled picture is whole pixels.
		final int w = (width + 2 * MARGIN + 1) / 2 * 2;
		final int h = height + 2 * MARGIN;
		final BufferedImage img = new BufferedImage((int) Math.ceil(w * scale), (int) Math.ceil(h * scale),
			BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = img.createGraphics();
		g.scale(scale, scale);
		scene(g, w, h);
		g.setFont(font);
		int y = MARGIN;
		for (int i = 0; i < panels.size(); i++)
		{
			panels.get(i).setPreferredLocation(new Point(MARGIN, y));
			panels.get(i).render(g);
			y += sizes.get(i).height + STACK_GAP;
		}
		if (meter != null)
		{
			// The meter paints itself once at the game's size and copies the picture, as in the game.
			g.translate(MARGIN, y);
			table.draw(g, meter, METER_HITPOINTS, METER_LEFT);
		}
		g.dispose();
		return img;
	}

	/**
	 * A neutral dark scene standing in for the game behind the overlay: a dim, slightly warm floor with some grain and
	 * a darker edge. Seeded, so the same picture comes out every time.
	 */
	static void scene(Graphics2D g, int w, int h)
	{
		g.setPaint(new GradientPaint(0, 0, new Color(58, 52, 44), w, h, new Color(30, 28, 26)));
		g.fillRect(0, 0, w, h);
		final Random rng = new Random(48);
		for (int i = 0; i < w * h / 40; i++)
		{
			final int x = rng.nextInt(w);
			final int y = rng.nextInt(h);
			final int v = rng.nextInt(18);
			g.setColor(new Color(0, 0, 0, 20 + v));
			g.fillRect(x, y, 2 + rng.nextInt(3), 1 + rng.nextInt(2));
		}
		g.setPaint(null);
	}

	// ---- The simulated kill ----

	/**
	 * A simulated kill, ticks counted from 0, seeded so the pictures come out the same every time. {@link #graardor()}
	 * is the README's drain example.
	 */
	static final class Kill
	{
		/** When the kill starts: an afternoon, as the panel examples use. */
		static final long START = SidePanelExamples.at(16, 3);
		/** Picked for an ordinary kill: about two minutes, luck in the middle. */
		static final long SEED = 255;
		static final int TENTACLE_MAX = 49;
		/** The tentacle's accuracy at Graardor's full Defence, and at 175 once a hammer lands (illustrative). */
		static final double TENTACLE_FULL = 0.54;
		static final double TENTACLE_DRAINED = 0.66;
		static final int HAMMER_MAX = 66;
		static final double HAMMER_ACCURACY = 0.60;

		final String boss;
		final int maxHp;
		final int[] clock = {0};
		final FightTimeline.Store store = new FightTimeline.Store();
		final Fight fight;
		final Encounter room;
		final FightTimeline line;
		final Random rng;
		int tick;
		int hp;
		private int cooldown;
		private int attacks;
		/** Graardor only: the hammer specs to open with, and whether each lands; null for Vardorvis's claws. */
		private final boolean[] hammers;
		private int specsLanded;
		private double accuracy = TENTACLE_FULL;

		Kill()
		{
			this("Vardorvis", 700, SEED, null);
		}

		Kill(long seed)
		{
			this("Vardorvis", 700, seed, null);
		}

		private Kill(String boss, int maxHp, long seed, boolean[] hammers)
		{
			this.boss = boss;
			this.maxHp = maxHp;
			this.hp = maxHp;
			this.hammers = hammers;
			rng = new Random(seed);
			fight = new Fight(boss, NpcIds.GOBLIN, 1, maxHp, START, null, 0);
			room = new Encounter(boss, null, START);
			store.setClock(() -> clock[0]);
			store.attach(fight);
			line = store.of(fight);
			room.add(fight);
		}

		/** Picked for an ordinary Graardor kill: 0:34, damage on expected (luck 50%). */
		static final long GRAARDOR_SEED = 42;

		/** General Graardor: two hammer specs to open, the first missed, the second landed. */
		static Kill graardor()
		{
			return graardor(GRAARDOR_SEED);
		}

		static Kill graardor(long seed)
		{
			return new Kill("General Graardor", Graardor.HP, seed, new boolean[]{false, true});
		}

		boolean over()
		{
			return hp <= 0;
		}

		void run(int ticks)
		{
			for (int end = tick + ticks; tick < end && hp > 0; tick++)
			{
				clock[0] = tick;
				final long now = now();
				// A thrall's hit every four ticks, from the tenth.
				if (tick >= 10 && tick % 4 == 2)
				{
					damage(rng.nextInt(4), true);
				}
				// Hits taken now and then.
				if (tick % 7 == 3 && rng.nextInt(3) == 0)
				{
					rng.nextInt(25);
					fight.keepOpen(now);
				}
				// Short idle stretches, and a bite to eat in each.
				if (tick % 61 >= 57)
				{
					ShortForms.recordTickSpent(fight);
					cooldown = 0;
					continue;
				}
				if (cooldown > 0)
				{
					ShortForms.recordTickSpent(fight);
					cooldown--;
					continue;
				}
				attacks++;
				if (hammers != null && attacks <= hammers.length)
				{
					hammer(hammers[attacks - 1], now);
					cooldown = 5;
					continue;
				}
				final boolean special = hammers == null && attacks % 15 == 0;
				fight.recordAttackMade();
				ShortForms.describeLatest(line, special ? "Burning claws" : "Abyssal tentacle", special ? ItemID.BONE_CLAWS
					: ItemID.ABYSSAL_TENTACLE, null, FightTimeline.Style.MELEE, tick);
				if (special)
				{
					ShortForms.markLatestSpecial(line);
				}
				// Vardorvis at full HP blocks about half of a tentacle's swings (08-boss-stats.md: 54% at full HP).
				final int maxHit = special ? 48 : TENTACLE_MAX;
				final double chance = special ? 0.85 : accuracy;
				fight.recordExpected(maxHit, chance, chance * maxHit / 2.0, maxHit * maxHit / 12.0);
				if (rng.nextDouble() < chance)
				{
					final int hit = rng.nextInt(maxHit + 1);
					fight.recordDamageDealt(Math.min(hit, hp), now, true);
					line.attributeSplat(Integer.MIN_VALUE);
					hp -= Math.min(hit, hp);
				}
				cooldown = 3;
			}
		}

		/** A Dragon warhammer special: it lands as the plan says, and a landed one takes 30% of Defence. */
		private void hammer(boolean lands, long now)
		{
			fight.recordAttackMade();
			ShortForms.describeLatest(line, "Dragon warhammer", ItemID.DRAGON_WARHAMMER, null, FightTimeline.Style.MELEE, tick);
			ShortForms.markLatestSpecial(line);
			fight.recordExpected(HAMMER_MAX, HAMMER_ACCURACY, HAMMER_ACCURACY * HAMMER_MAX / 2.0,
				HAMMER_MAX * HAMMER_MAX / 12.0);
			if (lands)
			{
				final int hit = 18 + rng.nextInt(HAMMER_MAX - 17);
				fight.recordDamageDealt(Math.min(hit, hp), now, true);
				line.attributeSplat(Integer.MIN_VALUE);
				hp -= Math.min(hit, hp);
				specsLanded++;
				accuracy = TENTACLE_DRAINED;
			}
		}

		private void damage(int amount, boolean thrall)
		{
			final int dealt = Math.min(amount, hp);
			hp -= dealt;
		}

		long now()
		{
			return START + tick * 600L;
		}

		void end()
		{
			fight.end(true, now());
			room.end(now());
		}

		SidePanelModel.Input input(SidePanelWeaponRows rows)
		{
			final SidePanelModel.Input in = new SidePanelModel.Input();
			in.zone = SidePanelExamples.ZONE;
			in.kind = SidePanelModel.Kind.ROOM;
			SidePanelModel.fillRoom(in, room);
			in.view = FightTimeline.room(room, store);
			in.weaponRows = rows.rows(room, in.view);
			return in;
		}
	}

	// ---- Files ----

	private static void png(Path out, String name, BufferedImage img) throws IOException
	{
		final Path file = out.resolve(name + ".png");
		try (OutputStream o = Files.newOutputStream(file))
		{
			ImageIO.write(img, "png", o);
		}
		System.out.println(file + " " + img.getWidth() + "x" + img.getHeight() + " " + Files.size(file) / 1024 + " KB");
	}

	/**
	 * T-280, T-325: the party's table. A ToA room at Zebak, three members each running the plugin, so every row has its
	 * damage, expected and luck, each from its own played fight; nobody outside the party hit the boss. Invented names and
	 * letter pictures.
	 */
	static BufferedImage party()
	{
		final SidePanelTimelineExamples.Built[] b = {
			SidePanelPartyExamples.played("Zebak", 1, ItemID.TWISTED_BOW, "Twisted bow", 5, 38, 2_410, 2_290, 81,
				ItemID.ZARYTE_XBOW, "Zaryte crossbow", 4, 550, 5),
			SidePanelPartyExamples.played("Zebak", 2, ItemID.TWISTED_BOW, "Twisted bow", 5, 42, 3_420, 3_150, 81, 0, null,
				0, 0, 5),
			SidePanelPartyExamples.played("Zebak", 3, ItemID.BOW_OF_FAERDHINEN, "Bow of faerdhinen", 4, 49, 1_990, 2_310,
				52, 0, null, 0, 0, 19)};
		for (SidePanelTimelineExamples.Built x : b)
		{
			x.fight.end(true, 1_000L + 129_000L);
		}
		final SidePanelParty.Input in = new SidePanelParty.Input();
		in.scope = "Zebak";
		in.seconds = new LedgerRows.Numbers(LedgerRows.of(b[0].room)).clock;
		in.members.add(SidePanelPartyExamples.row(SidePanelParty.YOU_ID, "you", true, 0, b[0], false));
		in.members.add(SidePanelPartyExamples.row(21, "Moss", false, 0, b[1], false));
		in.members.add(SidePanelPartyExamples.row(22, "Brindle", false, 1, b[2], false));
		in.members.get(0).avatar = SidePanelPartyExamples.picture(1, 'Y');
		in.members.get(1).avatar = SidePanelPartyExamples.picture(4, 'M');
		in.members.get(2).avatar = SidePanelPartyExamples.picture(6, 'B');
		// The table on the screen (T-320), at the game's font and the pictures' scale.
		final java.awt.Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		g.setFont(net.runelite.client.ui.FontManager.getRunescapeFont());
		final BufferedImage table = PartyOverlay.paint(g, PvmPerformancePanel.table(in, BossColours.of("Tombs of Amascut")), "", 0,
			null, net.runelite.client.ui.overlay.components.ComponentConstants.STANDARD_BACKGROUND_COLOR, PartyOverlay.PAD);
		final BufferedImage img = new BufferedImage((int) (table.getWidth() * SCALE), (int) (table.getHeight() * SCALE),
			BufferedImage.TYPE_INT_ARGB);
		final java.awt.Graphics2D out = img.createGraphics();
		out.drawImage(table, 0, 0, img.getWidth(), img.getHeight(), null);
		out.dispose();
		return img;
	}

	/** The tab at {@link #SCALE}, cut below its section {@code last} (0 is the card) with the gap the top has. */
	static BufferedImage upTo(javax.swing.JComponent tab, int last)
	{
		final BufferedImage img = SidePanelProbe.draw(tab, SCALE);
		final java.awt.Component c = tab.getComponent(last);
		final int h = (int) Math.ceil((c.getY() + c.getHeight() + tab.getComponent(0).getY()) * SCALE);
		return img.getSubimage(0, 0, img.getWidth(), Math.min(h, img.getHeight()));
	}
}
