package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Casts that are not attacks, over Eric's logs (T-024). Each paid Magic the
 * ledger read as an attack, and inside the weapon's cooldown that raised
 * {@code XP CONTRADICTS BOOKING}:
 * <ul>
 * <li>the 23:08 log (2026-10-26) raised it 7 times: a greater thrall's 88 on
 * 283 and 1607, Death Charge's 90 on 284, 1386, 1608 and 1718, and Vengeance's
 * 112 on 2803. With the recognition turned off, this replay raises exactly
 * those seven, so its check is the plugin's;</li>
 * <li>the 14:55 Sire log (2026-10-27, recoil and Vengeance on master) raised it
 * on 266, the Vengeance cast. Its varbit rose on the same tick as the drop, on
 * both casts (266 and 325).</li>
 * </ul>
 *
 * <p>T-255: the replay that booked blows and judged the thrall went with the XP check, and with it the count of
 * contradictions (the line is gone from this edition's log). What the ledger itself does is replayed here: each
 * tick's drops closed into an award, the cast's Magic named and taken out of it.
 */
public class CastXpReplayTest
{
	private static final String CLAWS = "/com/pvmlogs/replay/vardorvis-claws-recoil-veng-20261026-2308.log";
	private static final String SIRE = "/com/pvmlogs/replay/sire-recoil-veng-20261027-1455.log";
	private static final Pattern LINE = Pattern.compile("^\\[(\\d+)\\] xp drop ([A-Z]+) \\+(\\d+)");
	private static final int MAGIC = XpLedger.indexOf(Skill.MAGIC);

	/** The ledger's cast lines over a log, and the ticks a cast's Magic was still in the tick's award (none, ever). */
	private static final class Replay
	{
		final List<String> casts = new ArrayList<>();
		final List<Integer> castsLeftInAnAward = new ArrayList<>();

		Replay(String log, double multiplier) throws IOException
		{
			final XpLedger ledger = new XpLedger();
			int open = Integer.MIN_VALUE;
			try (BufferedReader in = new BufferedReader(new InputStreamReader(
				CastXpReplayTest.class.getResourceAsStream(log), StandardCharsets.UTF_8)))
			{
				for (String line = in.readLine(); line != null; line = in.readLine())
				{
					final Matcher m = LINE.matcher(line);
					if (!m.find())
					{
						continue;
					}
					final int tick = Integer.parseInt(m.group(1));
					if (tick != open && open != Integer.MIN_VALUE)
					{
						close(ledger, open, multiplier);
					}
					open = tick;
					ledger.add(Skill.valueOf(m.group(2)), Integer.parseInt(m.group(3)));
				}
			}
			if (open != Integer.MIN_VALUE)
			{
				close(ledger, open, multiplier);
			}
		}

		private void close(XpLedger ledger, int tick, double multiplier)
		{
			final XpLedger.Award award = ledger.close(tick, 1, multiplier, null);
			if (ledger.castNote() != null)
			{
				casts.add(ledger.castNote());
				if (award != null && award.gains[MAGIC] != 0)
				{
					castsLeftInAnAward.add(tick);
				}
			}
			ledger.expire(tick);
		}
	}

	@Test
	public void theThrallDeathChargeAndVengeanceMakeNoAward() throws IOException
	{
		final Replay r = new Replay(CLAWS, 1.55);
		assertEquals(new ArrayList<Integer>(), r.castsLeftInAnAward);
		assertCast(r.casts, 283, "Resurrect Greater thrall (+88 Magic)");
		assertCast(r.casts, 284, "Death Charge (+90 Magic)");
		assertCast(r.casts, 1386, "Death Charge (+90 Magic)");
		assertCast(r.casts, 1607, "Resurrect Greater thrall (+88 Magic)");
		assertCast(r.casts, 2803, "Vengeance (+112 Magic)");
	}

	@Test
	public void theSireVengeanceCastOn266IsNotAnAttack() throws IOException
	{
		// As logged: x1.125 on the Sire.
		final Replay r = new Replay(SIRE, 1.125);
		assertFalse(r.castsLeftInAnAward.toString(), r.castsLeftInAnAward.contains(266));
		assertCast(r.casts, 266, "Vengeance (+112 Magic)");
		assertCast(r.casts, 325, "Vengeance (+112 Magic)");
	}

	@Test
	public void thrallAndDeathChargeCastsAcrossTheVardorvisLogsMakeNone() throws IOException
	{
		for (String log : Arrays.asList("vardorvis-8-kills-20261026.log", "vardorvis-4-kills-ghost-20261026-1526.log",
			"vardorvis-zombie-eats-20261026-1934.log"))
		{
			final Replay r = new Replay("/com/pvmlogs/replay/" + log, 1.7);
			assertEquals(log, new ArrayList<Integer>(), r.castsLeftInAnAward);
			assertFalse(log, r.casts.isEmpty());
		}
	}

	private static void assertCast(List<String> casts, int tick, String what)
	{
		final String line = "CAST not an attack on " + tick + ": " + what;
		assertTrue(line + " in " + casts, casts.contains(line));
	}
}
