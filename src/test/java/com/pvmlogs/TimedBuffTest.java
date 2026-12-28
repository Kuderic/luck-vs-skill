package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

// T-026: a buff kept from its chat messages, with its duration as the fallback for a fade the client never showed.
// T-256: the state alone; the log lines it gave are master's.
public class TimedBuffTest
{
	@Test
	public void assumedDownUntilSeen()
	{
		final TimedBuff mark = new TimedBuff();
		assertFalse(mark.isUp());
		assertEquals(-1, ShortForms.endTick(mark));
		assertFalse(mark.tick(1000));
		mark.faded();
		assertFalse(mark.isUp());
	}

	@Test
	public void castRecastWarnFade()
	{
		final TimedBuff mark = new TimedBuff();
		mark.cast(10, 297);
		assertTrue(mark.isUp());
		assertEquals(307, ShortForms.endTick(mark));
		mark.cast(200, 297);
		assertEquals(497, ShortForms.endTick(mark));
		mark.warned(480, 10);
		assertEquals(490, ShortForms.endTick(mark));
		mark.faded();
		assertFalse(mark.isUp());
		assertEquals(-1, ShortForms.endTick(mark));
	}

	@Test
	public void theDurationEndsItWhenNoFadeIsSeen()
	{
		final TimedBuff charge = new TimedBuff();
		charge.cast(0, 700);
		assertFalse(charge.tick(700));
		assertFalse(charge.tick(700 + TimedBuff.GRACE_TICKS));
		assertTrue(charge.isUp());
		assertTrue(charge.tick(701 + TimedBuff.GRACE_TICKS));
		assertFalse(charge.isUp());
		assertFalse(charge.tick(800));
	}

	/** A warning with no cast seen (the plugin started mid-buff): it was up after all, until then. */
	@Test
	public void aWarningAloneSaysItWasUp()
	{
		final TimedBuff mark = new TimedBuff();
		mark.warned(50, 10);
		assertTrue(mark.isUp());
		assertEquals(60, ShortForms.endTick(mark));
		mark.faded();
		assertFalse(mark.isUp());
	}

	@Test
	public void aResetWhileUpTakesItDown()
	{
		final TimedBuff mark = new TimedBuff();
		mark.cast(1, 297);
		mark.faded();
		assertFalse(mark.isUp());
		assertFalse(mark.tick(400));
	}
}
