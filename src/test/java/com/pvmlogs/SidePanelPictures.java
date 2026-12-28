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
 * (T-033 item 7). T-238 (edition D): one tab; T-248: each state at 1× and 2×, Normal and Larger text, plain and Smooth
 * font, through {@link SidePanelProbe}.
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
		states.put("g-with-a-party", () ->
		{
			final SidePanelParty.Input in = SidePanelPartyExamples.toaYouAndBrindle();
			return new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in));
		});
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
		for (double scale : new double[]{1, 2})
		{
			for (boolean larger : new boolean[]{false, true})
			{
				for (boolean smooth : new boolean[]{false, true})
				{
					final String t = (larger ? "larger" : "normal") + "-" + (smooth ? "smooth" : "plain");
					for (Map.Entry<String, Supplier<PanelSnapshot>> e : states.entrySet())
					{
						final PvmPerformancePanel p = SidePanelProbe.panel(e.getValue().get(), larger, smooth);
						ImageIO.write(SidePanelProbe.draw(p.fightTab(), scale), "png", out.resolve(e.getKey() + "-" + t + "@"
							+ (int) scale + "x.png").toFile());
					}
				}
			}
		}
		SidePanelStyle.setText(false, false);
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

	/** Yama, still going, with one member sharing: the switch, the party and Damage. */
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
		final SidePanelParty.Input p = SidePanelOneSwitchTest.mixedParty(r);
		p.members.remove(2);
		p.unshared.clear();
		p.live = true;
		p.partySize = 2;
		p.othersDamage = 1210;
		p.split[0] = 940;
		p.split[2] = 270;
		p.members.get(0).avatar = SidePanelPartyExamples.picture(1, 'Y');
		p.members.get(1).avatar = SidePanelPartyExamples.picture(6, 'B');
		return new PanelSnapshot(SidePanelModel.fight(in), null, SidePanelParty.party(p));
	}

	private static PanelSnapshot fight(SidePanelModel.Input in)
	{
		return new PanelSnapshot(SidePanelModel.fight(in));
	}
}
