package com.pvmlogs;

import java.awt.Component;
import java.awt.Container;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JPanel;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * T-188, redrawn by T-196's clarity pass (Eric approved the canvas's top row): the kill card's four blocks after the
 * kill, Speed, Your play, Luck and Fix next, each in plain words with its scale and no ticks; live, the clock, your
 * play so far with its idle moments and luck so far (T-198: no Weapon row, no Fix next); luck written one way; the sections folded below it,
 * their bodies left alone while folded; Celebrations off as the tab was.
 */
public class SidePanelKillCardTest
{
	static PvmPerformancePanel panel(SidePanelModel.Input in)
	{
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelModel.fight(in), null, SidePanelParty.party(new SidePanelParty.Input())));
		return p;
	}

	static <T> List<T> all(Container c, Class<T> type)
	{
		final List<T> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (type.isInstance(k))
			{
				out.add(type.cast(k));
			}
			if (k instanceof Container)
			{
				out.addAll(all((Container) k, type));
			}
		}
		return out;
	}

	/** Every word the card puts on the panel (its tooltips are apart). */
	static List<String> panelWords(PanelSnapshot.KillCard c)
	{
		final List<String> out = new ArrayList<>(Arrays.asList(c.corner, c.clock, c.skill, c.lost, c.luckTime,
			c.luckWord.text, c.rolled > 0 ? String.valueOf(c.rolled) : null));
		out.removeIf(java.util.Objects::isNull);
		return out;
	}

	/** Every word the card says, on the panel and in its tooltips. */
	static List<String> words(PanelSnapshot.KillCard c)
	{
		final List<String> out = new ArrayList<>(panelWords(c));
		out.addAll(Arrays.asList(c.skillTip, c.luckTip));
		out.removeIf(java.util.Objects::isNull);
		return out;
	}

	// ---- after the kill: Time, Skill, Luck (T-198: glance first, words on hover) ----

	@Test
	public void timeIsTheClockAndYourUsualWithTheRestOnHover()
	{
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).card;
		assertEquals("kill 555", c.corner);
		assertEquals("1:26", c.clock);
	}

	@Test
	public void skillIsTheGradeTheShareAndTheLossWithTheWhyOnHover()
	{
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).card;
		assertEquals("99%", c.skill);
		assertEquals("-1.1 s", c.lost);
		for (String part : new String[]{"99% of a perfect fight (" + SidePanelModel.PERFECT + ").",
			"Lost 1.1 s: 0.6 s idle, a boost wore off.", "Biggest loss: 0.6 s idle.",
			SidePanelModel.SIGN_RULE})
		{
			assertTrue(c.skillTip, c.skillTip.contains(part));
		}
	}

	@Test
	public void luckIsTheRollItsTrackAndItsTimeWithTheWordsOnHover()
	{
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).card;
		assertEquals(81, c.rolled);
		assertEquals("+10 s", c.luckTime);
		// T-201: the band, explained once.
		assertEquals(0.81, c.luckP, 0.005);
		assertTrue(c.luckTip, c.luckTip.startsWith("Top 19%: of 100 fights with these attacks, 81 dealt less damage."));
		assertTrue(c.luckTip, c.luckTip.contains("Your hits did 12% more damage than expected: 10 s faster."));
		final PanelSnapshot.KillCard v = SidePanelModel.fight(SidePanelKillCardExamples.vardorvisKill()).card;
		assertEquals(20, v.rolled);
		assertEquals("-14 s", v.luckTime);
		assertTrue(v.luckTip, v.luckTip.contains("12% less damage than expected: 14 s slower."));
	}

	@Test
	public void noSentenceOnTheCardOrInAFoldedSummary()
	{
		// T-198: every explanation is a tooltip; what's on the panel is numbers and a word or two, no full stops.
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelKillCardExamples.araxxorKill(),
			SidePanelKillCardExamples.araxxorLive(), SidePanelKillCardExamples.pbKill(),
			SidePanelKillCardExamples.vardorvisKill(), SidePanelKillCardExamples.allBadges()})
		{
			final PanelSnapshot.FightTab t = SidePanelModel.fight(in);
			final List<String> shown = new ArrayList<>(panelWords(t.card));
			shown.addAll(SidePanelKillCard.blocks(t.card));
			for (PanelSnapshot.Text line : t.summaries.values())
			{
				shown.add(line.text);
			}
			for (String w : shown)
			{
				assertFalse(w, w.matches(".*\\.(\\s.*|$)"));
				int wordy = 0;
				for (String word : w.split(" "))
				{
					wordy += word.matches("[A-Za-z']{3,}") ? 1 : 0;
				}
				assertTrue(w, wordy <= 2);
			}
		}
	}

	@Test
	public void noFixNextAfterTheKillAndNoWeaponLive()
	{
		// T-198: the blocks after the kill are Speed, Your play and Luck; live, Your play so far and Luck so far.
		final PanelSnapshot.KillCard kill = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill()).card;
		assertFalse(kill.structure(), kill.structure().contains("f"));
		// T-199: and the DPS line under them, live and after.
		// T-201: Luck, then Skill.
		assertEquals(Arrays.asList("Luck", "Skill", "DPS"), SidePanelKillCard.blocks(kill));
		final PanelSnapshot.KillCard live = SidePanelModel.fight(SidePanelKillCardExamples.araxxorLive()).card;
		assertEquals(Arrays.asList("Luck", "Skill", "DPS"), SidePanelKillCard.blocks(live));
	}

	@Test
	public void noTicksOnTheCard()
	{
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelKillCardExamples.araxxorKill(),
			SidePanelKillCardExamples.araxxorLive(), SidePanelKillCardExamples.pbKill(),
			SidePanelKillCardExamples.unrecorded(), SidePanelKillCardExamples.vardorvisKill(),
			SidePanelKillCardExamples.vardorvisLive(), SidePanelKillCardExamples.allBadges()})
		{
			for (String w : words(SidePanelModel.fight(in).card))
			{
				assertFalse(w, w.toLowerCase(java.util.Locale.ROOT).matches(".*\\btick.*"));
			}
		}
	}

	@Test
	public void secondsAreWrittenOneWay()
	{
		assertEquals("0.6 s", SidePanelModel.secs(0.6));
		assertEquals("1.2 s", SidePanelModel.secs(1.2));
		assertEquals("1 s", SidePanelModel.secs(1.0));
		assertEquals("14 s", SidePanelModel.secs(14.2));
		assertEquals("1:05", SidePanelModel.secs(65.4));
	}

	// ---- live ----

	@Test
	public void liveItShowsSkillSoFarItsStripAndLucksWordAndNoGradeRollOrPb()
	{
		final PanelSnapshot.KillCard c = SidePanelModel.fight(SidePanelKillCardExamples.araxxorLive()).card;
		assertTrue(c.live);
		assertEquals("live", c.corner);
		assertEquals("0:42", c.clock);
		// Skill so far: T-201, the Skill score (not uptime) and the time lost so far, with the fight's strip.
		final LedgerRows.Numbers n = new LedgerRows.Numbers(SidePanelKillCardExamples.araxxorLive().scope);
		assertEquals(LedgerRows.partPercent(n.executionLive), c.skill);
		assertEquals("96%", c.skill);
		assertEquals("-" + SidePanelModel.secs(SidePanelModel.lostSeconds(n, false)), c.lost);
		// T-214: the last 10 attacks; the timeline's two lost ticks made one of them 2 ticks late.
		assertNotNull(c.attacks);
		assertEquals(PanelSnapshot.KillCard.CELLS, c.attacks.length);
		int late = 0;
		for (int d : c.attacks)
		{
			late += d > 0 ? 1 : 0;
		}
		assertEquals(1, late);
		assertTrue(c.skillTip, c.skillTip.contains("Uptime 97%, idle 1.2 s of 42 s"));
		assertTrue(c.skillTip, c.skillTip.contains("Late so far: 1 of 17 attacks."));
		// Luck so far: one word, its strength; the damage against expected on hover (T-225).
		assertEquals("average", c.luckWord.text);
		assertEquals(SidePanelStyle.LUCK, c.luckWord.colour);
		assertTrue(c.luckTip, c.luckTip.contains("You've dealt 428. Expected: 403."));
		// Never a roll number live.
		assertEquals(-1, c.rolled);
	}

	// ---- luck, written one way ----

	@Test
	public void luckIsWrittenOneWay()
	{
		// T-201 (Eric's pick, "Top x% everywhere"): the band, as the old sidebar wrote it; no roll.
		assertEquals("bottom 20%", SidePanelModel.luckText(0.20));
		assertEquals("top 19%", SidePanelModel.luckText(0.81));
		assertEquals("average", SidePanelModel.luckText(0.5));
		// The roll stays only as the marker's place on the track: never 0, 100 at the very top.
		assertEquals(1, SidePanelModel.roll(0.001));
		assertEquals(100, SidePanelModel.roll(0.999));
		// No roll anywhere on the tab, Celebrations on or off.
		for (SidePanelModel.Input in : new SidePanelModel.Input[]{SidePanelKillCardExamples.araxxorKill(),
			SidePanelKillCardExamples.off(), SidePanelKillCardExamples.vardorvisKill()})
		{
			final PvmPerformancePanel p = panel(in);
			SidePanelPictures.openAll(p.fightTab());
			for (SidePanelText text : all(p.fightTab(), SidePanelText.class))
			{
				assertFalse(text.getText(), text.getText().matches(".*\\b(rolled|\\d+ of 100)\\b.*"));
			}
		}
	}

	// ---- the tab ----

	private static List<String> titles(PvmPerformancePanel p)
	{
		final List<String> out = new ArrayList<>();
		for (SidePanelSection s : all(p.fightTab(), SidePanelSection.class))
		{
			out.add(s.title());
		}
		return out;
	}

	private static SidePanelSection sectionOf(PvmPerformancePanel p, String id)
	{
		return SidePanelPictures.sectionOf(p.fightTab(), id);
	}

	@Test
	public void theSectionsAreRenamedAndMergedUnderTheCard()
	{
		final PvmPerformancePanel p = panel(SidePanelKillCardExamples.araxxorKill());
		final List<String> ids = new ArrayList<>();
		final List<String> titles = new ArrayList<>();
		for (SidePanelSection s : all(p.fightTab(), SidePanelSection.class))
		{
			ids.add(s.id());
			titles.add(s.title());
		}
		// T-238 (edition D): Damage alone.
		assertEquals(Arrays.asList("damage"), ids);
		assertEquals(Arrays.asList("Damage"), titles);
		// Damage: open, its share bar and its rows.
		final SidePanelSection damage = SidePanelPictures.sectionOf(p.fightTab(), "damage");
		assertFalse(damage.isFolded());
		assertEquals(1, all(damage, SidePanelShareBar.class).size());
		assertEquals(Arrays.asList("tentacle", "crossbow · thrall · warhammer"),
			Arrays.asList(SidePanelShareBar.names(all(damage, SidePanelShareBar.class).get(0).rows())));
		assertFalse(texts(damage).contains("Second by second"));
		// T-199: each weapon row against expected again.
		assertTrue(texts(damage).toString(), texts(damage).contains("10.8 dps \u00b7 exp 9.3"));
		assertFalse(texts(damage).toString(), texts(damage).toString().contains("expected"));
		// No "expected" on any row: a special's damage reads against average rolls (Vardorvis's claws).
		final SidePanelSection claws = SidePanelPictures.sectionOf(panel(SidePanelKillCardExamples.vardorvisKill())
			.fightTab(), "damage");
		assertFalse(texts(claws).toString(), texts(claws).toString().contains("expected"));
		assertTrue(texts(claws).toString(), texts(claws).toString().contains("(average 88)"));
	}

	@Test
	public void detailsAreGoneAndTheBossesHealingShowsOnlyWhenItIsntZero()
	{
		final PanelSnapshot.FightTab t = SidePanelModel.fight(SidePanelKillCardExamples.araxxorKill());
		assertFalse(t.summaries.containsKey("details"));
		assertFalse(t.summaries.containsKey("chart"));
		assertFalse(t.summaries.containsKey("ticks"));
		assertNull(t.clear.healed);
		final PvmPerformancePanel p = panel(SidePanelKillCardExamples.araxxorKill());
		for (String gone : new String[]{"details", "chart", "ticks"})
		{
			for (SidePanelSection s : all(p.fightTab(), SidePanelSection.class))
			{
				assertNotEquals(gone, s.id());
			}
		}
		final SidePanelModel.Input healed = SidePanelKillCardExamples.araxxorKill();
		((LedgerExamples.FakeScope) healed.scope).healed = 12;
		final PanelSnapshot.FightTab h = SidePanelModel.fight(healed);
		assertEquals("Boss healed", h.clear.healed.left.text);
		assertEquals("12", h.clear.healed.right.text);
		assertTrue(texts(SidePanelPictures.sectionOf(panel(healed).fightTab(), "damage")).contains("Boss healed"));
	}

	@Test
	public void eachFoldedSectionHasItsLineAndPicture()
	{
		final PvmPerformancePanel p = panel(SidePanelKillCardExamples.araxxorKill());
		final SidePanelSection damageFolded = SidePanelPictures.sectionOf(p.fightTab(), "damage");
		damageFolded.toggle();
		// T-199: against expected, as the header has it.
		assertEquals("901 \u00b7 exp 804", damageFolded.summary());
		assertEquals(PanelSnapshot.Mark.Kind.SHARES, damageFolded.summaryMark().kind);
	}

	private static List<String> texts(Container c)
	{
		final List<String> out = new ArrayList<>();
		for (SidePanelText t : all(c, SidePanelText.class))
		{
			out.add(t.getText());
		}
		return out;
	}

	@Test
	public void aValueChangeRepaintsTheCardAndLaysNothingOut()
	{
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.setSize(242, 1000);
		final SidePanelModel.Input in = SidePanelKillCardExamples.araxxorLive();
		p.apply(new PanelSnapshot(SidePanelModel.fight(in), null, SidePanelParty.party(new SidePanelParty.Input())));
		SidePanelPictures.layout(p);
		final SidePanelKillCard card = all(p.fightTab(), SidePanelKillCard.class).get(0);
		final int height = card.getPreferredSize().height;
		final int builds = p.fightTab().builds();
		// T-046: the first update after a build reserves every value's widest digits, in one pass; none after it.
		p.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelKillCardExamples.araxxorLive()), null,
			SidePanelParty.party(new SidePanelParty.Input())));
		SidePanelPictures.layout(p);
		final int before = SidePanelParts.relayouts;
		for (int k = 1; k <= 20; k++)
		{
			final SidePanelModel.Input next = SidePanelKillCardExamples.araxxorLive();
			final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) next.scope;
			// The clock, lost ticks and thrall move; the weapon damage stays the timeline's, so no row comes or goes.
			s.combatTicks += k;
			s.ticksLost += k / 4;
			s.thrallDamage += k;
			p.apply(new PanelSnapshot(SidePanelModel.fight(next), null, SidePanelParty.party(new SidePanelParty.Input())));
		}
		assertEquals(builds, p.fightTab().builds());
		assertEquals(height, card.getPreferredSize().height);
		assertEquals("0:54", card.card().clock);
		assertEquals("the card asks for no layout, and the folded sections' bodies none", before,
			SidePanelParts.relayouts);
	}
}
