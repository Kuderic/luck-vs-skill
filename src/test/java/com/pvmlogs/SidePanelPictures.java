package com.pvmlogs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.ui.laf.RuneLiteLAF;

/**
 * Not a test: draws the side panel with the real panel classes, RuneLite's own look and feel and fonts, for the PRs
 * (T-033 item 7). T-238 (edition D): one tab; T-248: each state at 1× and 2×, through {@link SidePanelProbe}.
 * <pre>
 *   java -Djava.awt.headless=true -cp &lt;test classpath&gt; com.pvmlogs.SidePanelPictures &lt;out dir&gt;
 * </pre>
 * The sidebar is drawn 242 px wide: the tab's content in its 225 px, and RuneLite's 17 px scrollbar track beside it.
 */
public final class SidePanelPictures
{
	private SidePanelPictures()
	{
	}

	public static void main(String[] args) throws IOException
	{
		final Path out = Paths.get(args.length > 0 ? args[0] : "build/side-panel-renders");
		Files.createDirectories(out);
		RuneLiteLAF.setup();
		SidePanelBossIcons.setSource(SidePanelIcons.NONE);
		final Map<String, Supplier<PanelSnapshot>> states = new LinkedHashMap<>();
		states.put("a-during-a-fight", () -> fight(SidePanelKillCardExamples.araxxorLive()));
		states.put("b-after-a-kill", () -> fight(SidePanelKillCardExamples.araxxorKill()));
		states.put("e-weapon-rows", () -> fight(SidePanelExamples.sireWeapons()));
		states.put("f-before-the-first-kill", () -> fight(SidePanelExamples.empty()));
		states.put("g-with-a-party", () -> new PanelSnapshot(SidePanelPartyExamples.toaYourPanels()));
		// T-319: the card's other states.
		states.put("h-vardorvis-lucky", () -> vardorvis(true, 5, 0.94, "+18 s"));
		states.put("i-vardorvis-unlucky", () -> fight(SidePanelKillCardExamples.vardorvisKill()));
		states.put("j-vardorvis-calculating", () -> vardorvis(false, 2, Double.NaN, null));
		states.put("k-vardorvis-live", () -> fight(SidePanelKillCardExamples.vardorvisLive()));
		states.put("l-no-seconds", () -> vardorvis(true, 5, 0.55, null));
		states.put("m-not-random", () -> raid("Wardens", SidePanelNotRandomTest.room("Wardens", 11753, 77, 2347, 2415.3,
			22.2)));
		states.put("n-raid-room", () -> raid("Zebak", SidePanelNotRandomTest.room("Zebak", 11730, 90, 2600, 2532, 190)));
		states.put("o-before-the-first-attack", () -> fight(SidePanelExamples.preAttack()));
		states.put("p-five-weapons", () -> fight(fiveWeapons()));
		states.put("q-live-duo-with-adds", SidePanelPictures::duo);
		// T-329: the party's table under the card.
		states.put("r-party-duo-live", () -> party(true, PartyMeterExamples.yamaDuo()));
		states.put("s-party-duo-after", () -> party(false, PartyMeterExamples.yamaDuo()));
		states.put("t-party-five", () -> party(true, PartyMeterExamples.maidenFive()));
		states.put("u-party-adds", () -> party(true, PartyMeterExamples.yamaDuo()));
		states.put("v-party-not-sharing", () -> party(true, PartyMeterExamples.yamaWithWren()));
		states.put("w-party-alone", () -> party(true, PartyMeterExamples.yamaAlone()));
		// T-334: Brindle well short of expected, in the panel's table.
		states.put("v-party-short", () ->
		{
			final PanelSnapshot s = fight(SidePanelKillCardExamples.vardorvisLive());
			s.fight.party = SidePanelParty.party(PartyMeterExamples.wellShort(false));
			return s;
		});
		// T-337: one over expected, one short of it.
		for (boolean you : new boolean[]{true, false})
		{
			states.put(you ? "v-shades-you" : "v-shades-partner", () ->
			{
				final PanelSnapshot s = fight(SidePanelKillCardExamples.vardorvisLive());
				s.fight.party = SidePanelParty.party(PartyMeterExamples.overAndShort(you));
				return s;
			});
		}
		// T-345: a thrall's damage in its own row.
		states.put("w-akkha-thrall", () ->
		{
			final SidePanelModel.Input in = SidePanelTargetExamples.input(SidePanelTargetExamples.akkhaWithAThrall());
			in.ended = false;
			in.killed = false;
			return fight(in);
		});
		// T-346: a burn, a venom and a poison among the weapons.
		states.put("w-melee-burn", () -> fight(SidePanelTargetExamples.input(SidePanelTargetExamples.meleeAndBurn())));
		states.put("w-ranged-venom", () -> fight(SidePanelTargetExamples.input(SidePanelTargetExamples.rangedPoisonAndVenom())));
		// T-347: the warning box and its button.
		states.put("w-warning", () -> fight(SidePanelExamples.unsure()));
		// T-332: luck's words under 1%.
		states.put("x-top-finished", () -> vardorvis(true, 5, 0.996, "+1:18"));
		states.put("y-top-live", () -> vardorvis(false, 5, 0.996, null));
		states.put("z-bottom-finished", () -> vardorvis(true, 5, 0.0004, "-1:42"));
		states.put("z-bottom-live", () -> vardorvis(false, 5, 0.0004, null));
		// T-349: the whole panel, its cards over the footer, in a sidebar 760 px high.
		for (String key : new String[]{"w-melee-burn", "t-party-five", "w-warning", "f-before-the-first-kill"})
		{
			ImageIO.write(SidePanelProbe.whole(SidePanelProbe.panel(states.get(key).get()), 760, 2), "png", out.resolve("whole-"
				+ key + ".png").toFile());
		}
		clocks(out);
		for (double scale : new double[]{1, 2})
		{
			for (Map.Entry<String, Supplier<PanelSnapshot>> e : states.entrySet())
			{
				SidePanelFight.target = e.getKey().startsWith("u-") ? 1 : SidePanelModel.DEFAULT_TARGET;
				final PvmPerformancePanel p = SidePanelProbe.panel(e.getValue().get());
				ImageIO.write(SidePanelProbe.draw(p.fightTab, scale), "png", out.resolve(e.getKey() + "@"
					+ (int) scale + "x.png").toFile());
			}
		}
	}

	/** The Vardorvis example with this many attacks and this luck. */
	private static PanelSnapshot vardorvis(boolean dead, int attacks, double luckP, String luckTime)
	{
		final SidePanelModel.Input in = dead ? SidePanelKillCardExamples.vardorvisKill()
			: SidePanelKillCardExamples.vardorvisLive();
		((LedgerExamples.FakeScope) in.scope).attacksMade = attacks;
		final PanelSnapshot s = fight(in);
		s.fight.card.luckP = luckP;
		s.fight.card.luckTime = luckTime;
		if (!dead && attacks >= 5)
		{
			s.fight.card.luckWord = PanelSnapshot.Text.title(SidePanelModel.luckText(luckP), SidePanelModel.luckInk(luckP));
		}
		return s;
	}

	private static PanelSnapshot raid(String name, SidePanelTargetExamples.Room r)
	{
		final SidePanelModel.Input in = SidePanelTargetExamples.input(r);
		in.raidType = RaidType.TOMBS_OF_AMASCUT;
		return fight(in);
	}

	/** Five sources: three styles, a spell and a special. */
	private static SidePanelModel.Input fiveWeapons()
	{
		final FightTimeline.Style melee = FightTimeline.Style.MELEE;
		final SidePanelTimelineExamples.Built b = SidePanelTimelineExamples.plan("Vardorvis",
			new SidePanelTimelineExamples.Stretch("Noxious halberd", ItemID.NOXIOUS_HALBERD, melee, false, 5,
				SidePanelTimelineExamples.hits(40, 31, 0, 44, 25, 38), 27, 52, 0.75, 4),
			new SidePanelTimelineExamples.Stretch("Harmonised nightmare staff (Fire Surge)", ItemID.NIGHTMARE_STAFF_HARMONISED,
				FightTimeline.Style.MAGIC, false, 4, SidePanelTimelineExamples.hits(18, 40, 22, 0), 24, 48, 0.7, 0),
			new SidePanelTimelineExamples.Stretch("Burning claws", ItemID.BONE_CLAWS, melee, true, 4, new int[]{44, 30}, 34, 60,
				0.8, 0),
			new SidePanelTimelineExamples.Stretch("Twisted bow", ItemID.TWISTED_BOW, FightTimeline.Style.RANGED, false, 5,
				SidePanelTimelineExamples.hits(8, 33, 0, 41), 26, 70, 0.6, 0),
			new SidePanelTimelineExamples.Stretch("Abyssal tentacle", ItemID.ABYSSAL_TENTACLE, melee, false, 4,
				SidePanelTimelineExamples.hits(6, 17, 21, 9), 14, 38, 0.6, 0));
		b.fight.end(true, SidePanelExamples.at(22, 1));
		final SidePanelModel.Input in = SidePanelTimelineExamples.input(b, true);
		in.zone = SidePanelExamples.ZONE;
		in.endMillis = SidePanelExamples.at(22, 1);
		in.solo = true;
		in.maxHp = 700;
		return in;
	}

	/** T-336: a finished kill with adds on each side of the switch, and the meter's title and table for the same side. */
	private static void clocks(Path out) throws IOException
	{
		final Encounter room = SidePanelTargetExamples.yama().room;
		final Encounter[] parts = SidePanelModel.parts(room);
		for (int v = 0; v < 3; v++)
		{
			SidePanelFight.target = v;
			final SidePanelParty.Input in = PartyMeterExamples.yamaDuo();
			// Both players for the whole kill, so the titles' times are this room's; party() halves what it's given.
			in.seconds = 2 * room.getCombatTicks() * LedgerRows.SECONDS_PER_TICK;
			in.split[1] = 2 * parts[0].getCombatTicks() * LedgerRows.SECONDS_PER_TICK;
			in.split[3] = 2 * parts[1].getCombatTicks() * LedgerRows.SECONDS_PER_TICK;
			final PanelSnapshot s = party(false, in);
			final PanelSnapshot.PartyTab meter = s.fight.party.view(v);
			meter.tint = BossColours.of("Yama");
			ImageIO.write(SidePanelProbe.draw(SidePanelProbe.panel(s).fightTab, 2), "png", out.resolve("clock-card-" + v
				+ ".png").toFile());
			final java.awt.Graphics2D g = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB)
				.createGraphics();
			g.setFont(net.runelite.client.ui.FontManager.getRunescapeFont());
			ImageIO.write(PartyOverlay.paint(g, meter, "", 0, null, new java.awt.Color(70, 61, 50),
				PartyOverlay.PAD), "png", out.resolve("clock-meter-" + v + ".png").toFile());
		}
		SidePanelFight.target = SidePanelModel.DEFAULT_TARGET;
	}

	/** Yama, still going, with one member sharing: the switch and Damage. */
	private static PanelSnapshot duo()
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		final SidePanelModel.Input in = SidePanelTargetExamples.input(r);
		for (SidePanelModel.Input part : new SidePanelModel.Input[]{in, in.bossOnly, in.addsOnly})
		{
			part.ended = false;
			part.killed = false;
		}
		in.inParty = true;
		return fight(in);
	}

	/** Yama's card, live or after the kill, with this party's table: your row from the card's own room, the rest half as long. */
	private static PanelSnapshot party(boolean live, SidePanelParty.Input party)
	{
		final SidePanelTargetExamples.Room r = SidePanelTargetExamples.yama();
		final PanelSnapshot s;
		if (live)
		{
			s = duo();
		}
		else
		{
			final SidePanelModel.Input in = SidePanelTargetExamples.input(r);
			in.inParty = true;
			s = fight(in);
		}
		final SidePanelParty.Member you = new SidePanelParty.Member(SidePanelParty.YOU_ID, SidePanelParty.YOU_NAME, true,
			PartyShare.build(LuckVsSkillUpdate.LIVE, r.room, null, 0));
		you.avatar = party.members.get(0).avatar;
		party.members.set(0, you);
		for (SidePanelParty.Member m : party.members.subList(1, party.members.size()))
		{
			final LuckVsSkillUpdate u = m.figures;
			u.d /= 2;
			u.o /= 2;
			u.e /= 2;
			u.st /= 2;
			u.ct /= 2;
			for (double[] side : new double[][]{u.b, u.ad})
			{
				for (int i = 0; side != null && i < 5; i++)
				{
					side[i] = Math.floor(side[i] / 2);
				}
			}
		}
		party.othersDamage /= 2;
		party.seconds /= 2;
		for (int i = 0; i < 4; i++)
		{
			party.split[i] /= 2;
		}
		s.fight.party = SidePanelParty.party(party);
		return s;
	}

	private static PanelSnapshot fight(SidePanelModel.Input in)
	{
		return new PanelSnapshot(SidePanelModel.fight(in));
	}
}
