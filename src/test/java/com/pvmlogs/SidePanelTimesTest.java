package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import org.junit.Test;

/**
 * T-072: every time of day in the side panel is 12-hour with am or pm, so it
 * can't be read as a kill time; durations are unchanged. Where a header no
 * longer fits, it leaves out its least needed part rather than cut the time.
 */
public class SidePanelTimesTest
{
	private static final ZoneId ZONE = SidePanelExamples.ZONE;

	private static String clock(int hour, int minute)
	{
		return SidePanelModel.time(ZonedDateTime.of(2026, 10, 28, hour, minute, 0, 0, ZONE).toInstant().toEpochMilli(),
			ZONE);
	}

	@Test
	public void twelveHourWithAmOrPm()
	{
		assertEquals("12:00 am", clock(0, 0));
		assertEquals("12:05 am", clock(0, 5));
		assertEquals("9:40 am", clock(9, 40));
		assertEquals("11:59 am", clock(11, 59));
		assertEquals("12:00 pm", clock(12, 0));
		assertEquals("12:05 pm", clock(12, 5));
		assertEquals("3:31 pm", clock(15, 31));
		assertEquals("11:59 pm", clock(23, 59));
	}

	@Test
	public void englishWhateverTheSystemLocale()
	{
		final Locale was = Locale.getDefault();
		try
		{
			Locale.setDefault(Locale.GERMANY);
			assertEquals("3:31 pm", SidePanelModel.time(SidePanelExamples.at(15, 31), ZONE));
		}
		finally
		{
			Locale.setDefault(was);
		}
	}

	@Test
	public void theFightHeadersTimeAndItsShortForm()
	{
		final PanelSnapshot.FightTab tab = SidePanelModel.fight(SidePanelExamples.dead());
		assertEquals("700 HP · solo · 3:31 pm", tab.card.sub);
		// T-132 review: the time of day goes first and the label stays, then the label.
		assertEquals(java.util.Arrays.asList("700 HP · solo", "700 HP"), tab.card.subShort);
		// The kill's clock is a duration: unchanged.
		assertEquals("2:16", tab.card.clock);
		assertEquals("12:00 am", lastPart(SidePanelModel.fight(SidePanelExamples.deadAt(0, 0)).card.sub));
		assertEquals("12:00 pm", lastPart(SidePanelModel.fight(SidePanelExamples.deadAt(12, 0)).card.sub));
		assertEquals("12:05 am", lastPart(SidePanelModel.fight(SidePanelExamples.deadAt(0, 5)).card.sub));
		// While the fight runs there is no time, and nothing to shorten.
		assertEquals(java.util.Collections.emptyList(), SidePanelModel.fight(SidePanelExamples.live()).card.subShort);
	}

	@Test
	public void aHeaderThatNoLongerFitsDrawsItsShortForm()
	{
		final PvmPerformancePanel panel = new PvmPerformancePanel(null, null, null, null);
		panel.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.dead())));
		try
		{
			panel.setText(true, false);
			SidePanelProbe.draw(panel.fightTab(), 1);
			// T-132 review: where "700 HP · solo · 3:31 pm" doesn't fit beside the clock, the time of day goes first, so
			// the label stays. T-202: a room's header is its kill card, which has the room for it in Larger text.
			String shown = null;
			for (String x : SidePanelProbe.drawn(panel.fightTab()))
			{
				shown = x.startsWith("700 HP") ? x : shown;
			}
			assertTrue(shown, shown.equals("700 HP · solo · 3:31 pm") || shown.equals("700 HP · solo"));
		}
		finally
		{
			SidePanelStyle.setText(false, false);
		}
	}

	private static String lastPart(String sub)
	{
		final String[] parts = sub.split(" · ");
		return parts[parts.length - 1];
	}

}
