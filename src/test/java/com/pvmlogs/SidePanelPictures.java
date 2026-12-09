package com.pvmlogs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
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
		states.put("c-raid", () -> fight(SidePanelExamples.raid()));
		states.put("e-weapon-rows", () -> fight(SidePanelExamples.sireWeapons()));
		states.put("f-before-the-first-kill", () -> fight(SidePanelExamples.empty()));
		states.put("g-with-a-party", () ->
		{
			final SidePanelParty.Input in = SidePanelPartyExamples.toaYouAndBrindle();
			return new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in));
		});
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

	private static PanelSnapshot fight(SidePanelModel.Input in)
	{
		return new PanelSnapshot(SidePanelModel.fight(in));
	}
}
