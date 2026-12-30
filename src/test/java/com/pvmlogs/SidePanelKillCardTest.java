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
		return SidePanelProbe.panel(in).fightTab;
	}

	/** Every word the card says. */
	private static List<String> words(PanelSnapshot.KillCard c)
	{
		final List<String> out = new ArrayList<>(Arrays.asList(c.corner, c.clock, c.luckTime, c.luckWord.text,
			c.dps, c.expDps));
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
	public void luckIsItsBandItsTrackAndItsTime()
	{
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).card;
		assertEquals("+10 s", c.luckTime);
		assertEquals(0.81, c.luckP, 0.005);
		final PanelSnapshot.KillCard v = SidePanelModel.fight(SidePanelKillCardExamples.vardorvisKill()).card;
		assertEquals("-16 s", v.luckTime);
		final List<String> drawn = SidePanelProbe.drawn(tab(SidePanelKillCardExamples.araxxorKill()));
		assertTrue(drawn.toString(), drawn.contains("luck · +10 s"));
		assertTrue(drawn.toString(), drawn.contains("top 19%"));
	}

	/**
	 * T-276 (Eric, 2026-12-15: "like top 5% or bottom 5%"): live, the card's luck reads as the finished card's for the same
	 * roll, in the same ink. T-353 (Eric, 2026-12-30: "lets remove calculating luck for the first 5 hits and just show luck
	 * straight away"): from the first attack.
	 */
	@Test
	public void liveLuckReadsAsTheFinishedCardFromTheFirstAttack()
	{
		// sd √5,000 ≈ 70.7 about 403.2 expected: 520 is the top 5%, 286 the bottom 5%.
		final Object[][] rolls = {{520, "top 5%", SidePanelStyle.LUCK_BRIGHT}, {428, "average", SidePanelStyle.LUCK},
			{286, "bottom 5%", SidePanelStyle.LUCK_DIM}};
		for (Object[] r : rolls)
		{
			final SidePanelModel.Input in = SidePanelKillCardExamples.araxxorLive();
			final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) in.scope;
			s.damage = (int) r[0];
			for (int attacks : new int[]{1, 4, 5})
			{
				s.attacksMade = attacks;
				final PanelSnapshot.KillCard c = SidePanelModel.fight(in).card;
				assertEquals(r[1], c.luckWord.text);
				assertEquals(r[2], c.luckWord.colour);
				assertEquals(SidePanelModel.luckText(c.luckP), c.luckWord.text);
			}
		}
	}

	/**
	 * T-277 (Eric, 2026-12-15: "i DON'T LIKE how the luck bar is missing at the start and says rolling"): the live tile with
	 * its first attack in the air, then landed (T-353: luck from there on), then at five: the bar always, the band and the
	 * marker once a hit is in; the tile keeps its height.
	 */
	@Test
	public void theLiveLuckTileKeepsItsBarAndHasLuckFromTheFirstHit()
	{
		int height = -1;
		for (int attacks : new int[]{0, 1, 5})
		{
			final SidePanelModel.Input in = SidePanelKillCardExamples.araxxorLive();
			final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) in.scope;
			s.attacksMade = Math.max(1, attacks);
			if (attacks == 0)
			{
				s.damage = 0;
				s.expectedDamage = 0;
				s.damageVariance = 0;
			}
			final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
			final SidePanelFight.Head head = SidePanelProbe.panel(new PanelSnapshot(t)).fightTab.head;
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
			assertEquals(attacks + ": the word", attacks < 1 ? "no data" : "average", t.card.luckWord.text);
			assertEquals(attacks + ": the marker", attacks < 1, head.markerX < 0);
			assertTrue(height < 0 || height == head.getPreferredSize().height);
			height = head.getPreferredSize().height;
		}
	}



	@Test
	public void noSentenceOnTheCardOrInDamagesHeader()
	{
		// T-198: every explanation is a tooltip; what's on the panel is numbers and a word or two, no full stops.
		for (SidePanelModel.Input in : ALL)
		{
			final SidePanelFight tab = tab(in);
			final List<String> shown = new ArrayList<>(SidePanelProbe.drawn(tab.head));
			if (tab.damage != null)
			{
				shown.add(tab.damage.hint);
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
			final List<String> drawn = SidePanelProbe.drawn(tab(in).head);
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
		// Luck so far: one word, its strength.
		assertEquals("average", c.luckWord.text);
		assertEquals(SidePanelStyle.LUCK, c.luckWord.colour);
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
				titles.add(((SidePanelFold) k).title);
			}
		}
		assertEquals(Arrays.asList("Damage"), titles);
		// T-319: the share bar has no names under it; the rows below say them.
		final List<String> drawn = SidePanelProbe.drawn(tab);
		assertFalse(drawn.toString(), drawn.contains("tentacle") || drawn.contains("crossbow · spec"));
		// Its row ends "(spec)", whole when the weapon's name gives way.
		final int hammer = drawn.indexOf(" (spec)");
		assertTrue(drawn.toString(), hammer > 0 && drawn.get(hammer - 1).startsWith("Dragon "));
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
		for (int i = 0; i < rows.list.size(); i++)
		{
			final PanelSnapshot.Source s = rows.list.get(i);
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
	public void aValueChangeRepaintsTheCardAndLaysNothingOut()
	{
		final PvmPerformancePanel p = SidePanelProbe.panel(SidePanelKillCardExamples.araxxorLive());
		final SidePanelFight tab = p.fightTab;
		final int height = tab.head.getPreferredSize().height;
		final int builds = tab.builds;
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
		assertEquals(builds, tab.builds);
		assertEquals(height, tab.head.getPreferredSize().height);
		assertTrue(SidePanelProbe.drawn(tab.head).toString(), SidePanelProbe.drawn(tab.head).contains("0:54"));
		assertEquals("the card asks for no layout", 0, layouts);
	}
}
