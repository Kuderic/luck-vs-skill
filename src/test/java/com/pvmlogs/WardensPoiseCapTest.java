package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-303: the Wardens' phase 2 read the bottom 0% on nearly every kill (z -4.11 and -5.11 on 12-22, 0.0% on 12-23). Her
 * poise forms fill a bar as she's hit, and the hit that fills it is cut to what was left: in Eric's 12-22 duo (master
 * {@code 1f7cdf1}, {@code pvm-debug-20261222-043433}, read in place, nothing copied) his 7 at [83963] filled 612 + 21
 * (the partner's) to 640 against a 20 to 30 roll, and at [29760] of 12-21 a 3 filled 637. An attack landing on the bar
 * full deals nothing: his 0 at [83874] as the bar read 640 of 640, and no splat at all for the one landing [84071] after
 * the partner filled it. The cap read the bar the other way round (what was filled), so neither was capped.
 */
public class WardensPoiseCapTest
{
	private static final int WARDEN = 48950;
	private static final int RANGE = NpcID.TOA_WARDEN_ELIDINIS_PHASE2_RANGE;
	private static final int EXPOSED = NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED;

	@Test
	public void thePoiseBarCapsAtWhatItStillTakes()
	{
		final TargetHealth h = new TargetHealth();
		ShortForms.hud(h, WARDEN, RANGE, 0, 640, 83816);
		assertEquals(640, h.capRemaining(WARDEN, 83816));
		ShortForms.hud(h, WARDEN, RANGE, 612, 640, 83962);
		assertEquals(28, h.capRemaining(WARDEN, 83963));
		ShortForms.hud(h, WARDEN, RANGE, 640, 640, 83963);
		assertEquals(0, h.capRemaining(WARDEN, 83964));
		// What is left by the bar is still the bar's own reading for the rest of the plugin.
		assertEquals(640, h.remaining(WARDEN, 83964));
	}

	@Test
	public void herCoreAndOtherBossesAreUnchanged()
	{
		final TargetHealth h = new TargetHealth();
		ShortForms.hud(h, WARDEN, EXPOSED, 7780, 11540, 83899);
		assertEquals(7780, h.capRemaining(WARDEN, 83899));
		ShortForms.hud(h, 7, NpcID.TOA_ZEBAK, 2959, 2990, 26274);
		assertEquals(2959, h.capRemaining(7, 26274));
		assertTrue(WardensPhase2.poise(RANGE));
		assertFalse(WardensPhase2.poise(EXPOSED));
		assertFalse(WardensPhase2.poise(NpcID.TOA_ZEBAK));
	}

	/** The capped hit's expected: a 20 to 30 poise roll (average 25) landing with 28 left. */
	@Test
	public void theHitThatFillsItIsExpectedAtWhatWasLeft()
	{
		// LandingCap's recap of the figures (the exact poise band would give 24.73): under 25, and never over what was left.
		final double[] at = LandingCap.recap(30, 1.0, 25.0, 10.0, -1, 28);
		assertTrue(at[0] > 24.5 && at[0] < 25.0);
		// With 7 left (12-21's 3 filled 637 against a 12 to 21 roll): no more than 7.
		final double[] low = LandingCap.recap(21, 1.0, 16.5, 8.25, -1, 7);
		assertTrue(low[0] <= 7.0 && low[0] > 6.0);
		// Full: nothing (and the plugin nulls it, out of the count, as the core closing does).
		final double[] none = LandingCap.recap(21, 1.0, 16.5, 8.25, -1, 0);
		assertEquals(0.0, none[0], 0.0);
	}
}
