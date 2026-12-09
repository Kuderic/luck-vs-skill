package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

// The player's shield, armour, charge and poise damage: still part of damage dealt.
public class NotHitpointsTest
{
	@Test
	public void itStaysInDamageDealt()
	{
		final Fight f = new Fight("Verzik Vitur", 8370, 1, 2000, 0L, null, 0);
		f.recordDamageDealt(12, 1L, true);
		f.recordDamageDealt(8, 2L, true);
		f.recordDamageDealt(5, 3L, true);
		// The expected side scores these attacks, so damage dealt keeps them (T-011 item 3, Eric's call).
		assertEquals(25, f.getDamageDealt());
	}
}
