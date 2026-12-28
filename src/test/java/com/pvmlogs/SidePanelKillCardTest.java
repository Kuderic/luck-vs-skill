package com.pvmlogs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * T-188, redrawn by T-196's clarity pass and cut by T-238 to edition D: the kill card after the kill, its clock, Luck
 * and the DPS line; live, the clock and luck so far in one word; luck written one way; Damage alone below it. T-248:
 * what's on the panel is read from what the tab draws ({@link SidePanelProbe#drawn}).
 */
public class SidePanelKillCardTest
{
	private static final SidePanelModel.Input[] ALL = {SidePanelKillCardExamples.araxxorKill(),
		SidePanelKillCardExamples.araxxorLive(), SidePanelKillCardExamples.pbKill(), SidePanelKillCardExamples.unrecorded(),
		SidePanelKillCardExamples.vardorvisKill(), SidePanelKillCardExamples.vardorvisLive(),
		SidePanelKillCardExamples.allBadges()};

	private static SidePanelFight tab(SidePanelModel.Input in)
	{
		return SidePanelProbe.panel(in).fightTab();
	}

	/** Every word the card says, on the panel and in its tooltips. */
	private static List<String> words(PanelSnapshot.KillCard c)
	{
		final List<String> out = new ArrayList<>(Arrays.asList(c.corner, c.clock, c.luckTime, c.luckWord.text, c.luckTip,
			c.dps, c.expDps, c.dpsTip, c.luckWords));
		out.removeIf(java.util.Objects::isNull);
		return out;
	}

	// ---- after the kill ----

	@Test
	public void timeIsTheClockWithTheKillCountInTheCorner()
	{
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).card;
		assertEquals("kill 555", c.corner);
		assertEquals("1:26", c.clock);
		final List<String> drawn = SidePanelProbe.drawn(tab(SidePanelKillCardExamples.araxxorKill()));
		assertTrue(drawn.toString(), drawn.contains("kill 555"));
		assertTrue(drawn.toString(), drawn.contains("1:26"));
	}

	@Test
	public void luckIsItsBandItsTrackAndItsTimeWithTheWordsOnHover()
	{
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).card;
		assertEquals("+10 s", c.luckTime);
		// T-201: the band, explained once.
		assertEquals(0.81, c.luckP, 0.005);
		assertTrue(c.luckTip, c.luckTip.startsWith("Top 19%: 81 in 100 rolls of these attacks dealt less."));
		// T-276: four lines at the tooltip's wrap: the band, the damage against expected and the time, the sign, the rule.
		assertTrue(c.luckTip, c.luckTip.contains("Dealt 112% of expected, 10 s faster."));
		assertEquals(4, SidePanelStyle.tip(c.luckTip).split("<br>").length);
		final PanelSnapshot.KillCard v = SidePanelModel.fight(SidePanelKillCardExamples.vardorvisKill()).card;
		assertEquals("-16 s", v.luckTime);
		assertTrue(v.luckTip, v.luckTip.contains("Dealt 88% of expected, 16 s slower."));
		final List<String> drawn = SidePanelProbe.drawn(tab(SidePanelKillCardExamples.araxxorKill()));
		assertTrue(drawn.toString(), drawn.contains("luck · +10 s"));
		assertTrue(SidePanelProbe.tips(tab(SidePanelKillCardExamples.araxxorKill())).toString(),
			String.join("\n", SidePanelProbe.tips(tab(SidePanelKillCardExamples.araxxorKill()))).contains("81 in 100 rolls"));
	}

	/**
	 * T-276 (Eric, 2026-12-15: "like top 5% or bottom 5%"): live, the card's luck reads as the finished card's for the same
	 * roll, in the same ink, from the fifth attack; before it, T-277's "calculating" and no marker (one hit moves it by
	 * tens of points).
	 */
	@Test
	public void liveLuckReadsAsTheFinishedCardFromTheFifthAttack()
	{
		// sd √5,000 ≈ 70.7 about 403.2 expected: 520 is the top 5%, 286 the bottom 5%.
		final Object[][] rolls = {{520, "top 5%", SidePanelStyle.LUCK_BRIGHT}, {428, "average", SidePanelStyle.LUCK},
			{286, "bottom 5%", SidePanelStyle.LUCK_DIM}};
		for (Object[] r : rolls)
		{
			final SidePanelModel.Input in = SidePanelKillCardExamples.araxxorLive();
			final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) in.scope;
			s.damage = (int) r[0];
			s.attacksMade = 5;
			final PanelSnapshot.KillCard c = SidePanelModel.fight(in).card;
			assertEquals(r[1], c.luckWord.text);
			assertEquals(r[2], c.luckWord.colour);
			assertEquals(SidePanelModel.luckText(c.luckP), c.luckWord.text);
			assertFalse(c.luckTip, c.luckTip.contains("comes when"));
			s.attacksMade = 4;
			final PanelSnapshot.KillCard early = SidePanelModel.fight(in).card;
			assertEquals("calculating", early.luckWord.text);
			assertEquals(SidePanelStyle.MUTED, early.luckWord.colour);
			assertTrue(Double.isNaN(early.luckP));
		}
	}

	/**
	 * T-277 (Eric, 2026-12-15: "i DON'T LIKE how the luck bar is missing at the start and says rolling"): the live tile at
	 * 0, 4 and 5 attacks: "calculating" with the bar and no marker, then the band and the marker; the tile keeps its
	 * height, and the hover says why in one line.
	 */
	@Test
	public void theLiveLuckTileKeepsItsBarAndSaysCalculating()
	{
		int height = -1;
		for (int attacks : new int[]{0, 4, 5})
		{
			final SidePanelModel.Input in = SidePanelKillCardExamples.araxxorLive();
			((LedgerExamples.FakeScope) in.scope).attacksMade = attacks;
			final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
			final SidePanelFight.Head head = SidePanelProbe.panel(new PanelSnapshot(t), false, false).fightTab().head();
			final java.awt.image.BufferedImage img = SidePanelProbe.draw(head, 1);
			boolean bar = false;
			for (int y = 0; y < img.getHeight() && !bar; y++)
			{
				for (int x = 0; x < img.getWidth() && !bar; x++)
				{
					bar = img.getRGB(x, y) == SidePanelStyle.LUCK_TRACK_NORMAL.getRGB();
				}
			}
			assertTrue(attacks + ": the bar", bar);
			assertEquals(attacks + ": the word", attacks < 5 ? "calculating" : "average", t.card.luckWord.text);
			assertEquals(attacks + ": the marker", attacks < 5, head.markerX < 0);
			assertEquals(attacks < 5, t.card.luckTip.endsWith("Luck shows from the fifth attack, once it settles."));
			assertTrue(height < 0 || height == head.getPreferredSize().height);
			height = head.getPreferredSize().height;
		}
	}

	/**
	 * T-286 (Eric, 2026-12-20: "we want to build user trust that the luck and dps calculated by the plugin is correct"):
	 * each hover says, in one line at the tooltip's wrap, what its figure covers.
	 */
	@Test
	public void theHoversSayWhatTheFiguresCover()
	{
		final PanelSnapshot.FightTab kill = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill());
		assertTrue(kill.card.luckTip, kill.card.luckTip.endsWith("<br>Luck, not skill, over the whole kill: boss and adds."));
		assertTrue(kill.card.dpsTip, kill.card.dpsTip.contains(
			"<br>Per attack, vs Defence after everyone's specs drain it."));
		// T-294: the weapon rows' hover is gone; live luck says what it covers as the finished card does.
		final PanelSnapshot.FightTab live = SidePanelModel.fight(SidePanelKillCardExamples.araxxorLive());
		assertTrue(live.card.luckTip, live.card.luckTip.endsWith("Luck, not skill, over the whole kill: boss and adds."));
		for (String key : new String[]{"expectedHow", "fromTheirs", "wholeOnly"})
		{
			assertTrue(key, SidePanelStyle.w(key).length() <= 56);
		}
	}

	/** T-276: every tooltip the panel builds is plain text before {@code tip}, so no tag shows as text on hover. */
	@Test
	public void noTooltipShowsATag()
	{
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelKillCardExamples.araxxorKill(),
			SidePanelKillCardExamples.araxxorLive(), SidePanelKillCardExamples.vardorvisKill(), SidePanelExamples.sireWeapons(),
			SidePanelExamples.burn(SidePanelExamples.dead(), 40)})
		{
			final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
			final List<String> tips = new ArrayList<>(Arrays.asList(t.card.luckTip, t.card.dpsTip, t.damage.tooltip));
			for (String tip : tips)
			{
				final String shown = SidePanelStyle.tip(tip);
				assertFalse(shown, shown != null && shown.contains("&lt;"));
			}
		}
	}

	@Test
	public void noSentenceOnTheCardOrInAFoldedSummary()
	{
		// T-198: every explanation is a tooltip; what's on the panel is numbers and a word or two, no full stops.
		for (SidePanelModel.Input in : ALL)
		{
			final SidePanelFight tab = tab(in);
			final List<String> shown = new ArrayList<>(SidePanelProbe.drawn(tab.head()));
			if (tab.damage() != null)
			{
				shown.add(tab.damage().summary());
			}
			for (String w : shown)
			{
				assertFalse(w, w.matches(".*\\.(\\s.*|$)"));
				int wordy = 0;
				for (String word : w.split(" "))
				{
					wordy += word.matches("[A-Za-z']{3,}") ? 1 : 0;
				}
				assertTrue(w, wordy <= 3);
			}
		}
	}

	@Test
	public void theCardIsLuckAndDpsLiveAndAfter()
	{
		// T-201: Luck first; T-238: no Skill, no Fix next; T-199: the DPS line under it, live and after.
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelKillCardExamples.araxxorKill(),
			SidePanelKillCardExamples.araxxorLive()})
		{
			final List<String> drawn = SidePanelProbe.drawn(tab(in).head());
			final int luck = indexStarting(drawn, "luck");
			final int dps = indexStarting(drawn, "Kill DPS");
			assertTrue(drawn.toString(), luck >= 0 && dps > luck);
			// T-319: the label "Luck" went with its box; "luck" is under the band.
			assertFalse(drawn.toString(), drawn.contains("Luck"));
			assertFalse(drawn.toString(), drawn.contains("Skill"));
			assertFalse(drawn.toString(), drawn.contains("Fix next"));
		}
	}

	private static int indexStarting(List<String> drawn, String start)
	{
		for (int i = 0; i < drawn.size(); i++)
		{
			if (drawn.get(i).startsWith(start))
			{
				return i;
			}
		}
		return -1;
	}

	@Test
	public void noTicksOnTheCard()
	{
		for (SidePanelModel.Input in : ALL)
		{
			for (String w : words(SidePanelModel.fight(in).card))
			{
				assertFalse(w, w.toLowerCase(java.util.Locale.ROOT).matches(".*\\btick.*"));
			}
		}
	}

	// ---- live ----

	@Test
	public void liveItShowsTheClockAndLucksWord()
	{
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorLive()).card;
		assertTrue(c.live);
		assertEquals("live", c.corner);
		assertEquals("0:42", c.clock);
		// Luck so far: one word, its strength; the damage against expected on hover (T-225).
		assertEquals("average", c.luckWord.text);
		assertEquals(SidePanelStyle.LUCK, c.luckWord.colour);
		assertTrue(c.luckTip, c.luckTip.contains("You've dealt 428. Expected: 403."));
		final List<String> drawn = SidePanelProbe.drawn(tab(SidePanelKillCardExamples.araxxorLive()));
		assertTrue(drawn.toString(), drawn.contains("live"));
		assertTrue(drawn.toString(), drawn.contains("average"));
	}

	// ---- luck, written one way ----

	@Test
	public void luckIsWrittenOneWay()
	{
		// T-201 (Eric's pick, "Top x% everywhere"): the band, as the old sidebar wrote it; no roll.
		assertEquals("bottom 20%", SidePanelModel.luckText(0.20));
		assertEquals("top 19%", SidePanelModel.luckText(0.81));
		assertEquals("average", SidePanelModel.luckText(0.5));
		// No roll anywhere on the tab, Celebrations on or off.
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelKillCardExamples.araxxorKill(),
			SidePanelKillCardExamples.off(), SidePanelKillCardExamples.vardorvisKill()})
		{
			for (String text : SidePanelProbe.drawn(tab(in)))
			{
				assertFalse(text, text.matches(".*\\b(rolled|\\d+ of 100)\\b.*"));
			}
		}
	}

	// ---- the tab ----

	@Test
	public void damageAloneUnderTheCardWithItsRows()
	{
		final SidePanelFight tab = tab(SidePanelKillCardExamples.araxxorKill());
		// T-238 (edition D): Damage alone.
		final List<String> titles = new ArrayList<>();
		for (java.awt.Component k : SidePanelProbe.components(tab))
		{
			if (k instanceof SidePanelFold)
			{
				titles.add(((SidePanelFold) k).title());
			}
		}
		// Tools under it, with Save log (#295).
		assertEquals(Arrays.asList("Damage", "Tools"), titles);
		assertFalse(tab.damage().isFolded());
		// T-319: the share bar has no names under it; the rows below say them.
		final List<String> drawn = SidePanelProbe.drawn(tab);
		assertFalse(drawn.toString(), drawn.contains("tentacle") || drawn.contains("crossbow · spec"));
		// Its row ends "(spec)", whole when the weapon's name gives way.
		final int hammer = drawn.indexOf(" (spec)");
		assertTrue(drawn.toString(), hammer > 0 && drawn.get(hammer - 1).startsWith("Dragon warham"));
		// T-277: each weapon row's rate while attacking against expected, as before T-275.
		assertTrue(drawn.toString(), drawn.contains("10.8 dps · exp 9.3"));
		assertFalse(drawn.toString(), drawn.toString().contains("expected"));
		// A special's damage reads against its expected (Vardorvis's claws).
		final List<String> claws = SidePanelProbe.drawn(tab(SidePanelKillCardExamples.vardorvisKill()));
		assertFalse(claws.toString(), claws.toString().contains("expected"));
		assertTrue(claws.toString(), claws.toString().contains("exp 88 · 2 specs"));
	}

	/** T-319: a row's share is a line under its text in its colour, over the track's; nothing is behind the text. */
	@Test
	public void aRowsShareIsABarUnderItsText()
	{
		final SidePanelFight.Rows rows = tab(SidePanelKillCardExamples.araxxorKill()).rows;
		final java.awt.image.BufferedImage img = SidePanelProbe.draw(rows, 1);
		final int left = 43;
		final int right = rows.getWidth() - SidePanelStyle.CARD_PAD_H;
		for (int i = 0; i < rows.rows().size(); i++)
		{
			final PanelSnapshot.Source s = rows.rows().get(i);
			final int y = rows.top(i) + SidePanelFight.Rows.rowHeight() - 6;
			int filled = 0;
			for (int x = left; x < right; x++)
			{
				final int rgb = img.getRGB(x, y);
				assertTrue(rgb == s.colour.getRGB() || rgb == SidePanelStyle.TRACK.getRGB());
				filled += rgb == s.colour.getRGB() ? 1 : 0;
			}
			assertEquals(s.name, s.shareFraction * (right - left), filled, 0.51);
			// Above the text, the row is its section's ground from edge to edge.
			assertEquals(img.getRGB(1, rows.top(i)), img.getRGB(right, rows.top(i)));
		}
	}

	@Test
	public void theBossesHealingShowsOnlyWhenItIsntZero()
	{
		assertNull(SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).healed);
		assertFalse(SidePanelProbe.drawn(tab(SidePanelKillCardExamples.araxxorKill())).contains("Boss healed"));
		final SidePanelModel.Input healed = SidePanelKillCardExamples.araxxorKill();
		((LedgerExamples.FakeScope) healed.scope).healed = 12;
		assertEquals("12", SidePanelModel.fight(healed).healed);
		final List<String> drawn = SidePanelProbe.drawn(tab(healed));
		assertTrue(drawn.toString(), drawn.contains("Boss healed"));
		assertTrue(drawn.toString(), drawn.contains("12"));
	}

	@Test
	public void foldedDamageHasItsLineAndShares()
	{
		final SidePanelFold damage = tab(SidePanelKillCardExamples.araxxorKill()).damage();
		damage.toggle();
		// T-199: against expected, as the header has it.
		assertEquals("901 · exp 804", damage.summary());
	}

	@Test
	public void aValueChangeRepaintsTheCardAndLaysNothingOut()
	{
		final PvmPerformancePanel p = SidePanelProbe.panel(SidePanelKillCardExamples.araxxorLive());
		final SidePanelFight tab = p.fightTab();
		final int height = tab.head().getPreferredSize().height;
		final int builds = tab.builds();
		final int layouts = SidePanelProbe.layouts(() ->
		{
			for (int k = 1; k <= 20; k++)
			{
				final SidePanelModel.Input next = SidePanelKillCardExamples.araxxorLive();
				final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) next.scope;
				// The clock and lost ticks move; the weapon damage stays the timeline's, so no row comes or goes.
				s.combatTicks += k;
				s.ticksLost += k / 4;
				p.apply(new PanelSnapshot(SidePanelModel.fight(next)));
			}
		});
		assertEquals(builds, tab.builds());
		assertEquals(height, tab.head().getPreferredSize().height);
		assertTrue(SidePanelProbe.drawn(tab.head()).toString(), SidePanelProbe.drawn(tab.head()).contains("0:54"));
		assertEquals("the card asks for no layout", 0, layouts);
	}
}
