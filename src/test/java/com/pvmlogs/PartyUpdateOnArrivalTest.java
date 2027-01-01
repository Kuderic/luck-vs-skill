package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Test;

/**
 * T-361 (Eric, 2027-01-01: "the party dps from other members lags a bit behind"): a member's update is on the meter at the
 * next frame after it arrives, and in the side panel at the end of the next tick, with no hit of yours needed.
 */
public class PartyUpdateOnArrivalTest
{
	static final long BRINDLE = 11;
	static final long MOSS = 12;

	/** A fight at Vardorvis with its meter and its side panel, open; what was read and built is counted. */
	static final class Game extends PvmPerformancePlugin
	{
		final Encounter room = new Encounter("Vardorvis", null, System.currentTimeMillis());
		final Fight fight = new Fight("Vardorvis", 12223, 1, 700, room.getStartMillis(), null, 0);
		final PartyBoard board = new PartyBoard();
		final PartyOverlay meter;
		/** The times the party was read for a table, the panel's ticks it was built on, and the meter asked for anew. */
		int reads;
		int asked;
		final List<Integer> builds = new ArrayList<>();

		Game()
		{
			room.add(fight);
			health = new TargetHealth();
			client = PartyMeterExamples.proxy(net.runelite.api.Client.class, "getLocalPlayer", () -> null);
			panel = new PvmPerformancePanel(this, new PvmPerformanceConfig()
			{
			}, null)
			{
				@Override
				SidePanelParty.Input readParty(Fight f, Encounter r)
				{
					reads++;
					return super.readParty(f, r);
				}

				@Override
				SidePanelModel.Input read(Fight f, Encounter r, RaidType raid, boolean pre)
				{
					builds.add((int) ticks);
					return super.read(f, r, raid, pre);
				}

				@Override
				void meter()
				{
					asked++;
					super.meter();
				}
			};
			panel.active = true;
			partySeen.seen(room, BRINDLE);
			partySeen.seen(room, MOSS);
			meter = new PartyOverlay(this);
		}

		@Override
		Fight getDisplayFight()
		{
			return fight;
		}

		@Override
		Encounter getDisplayEncounter()
		{
			return room;
		}

		@Override
		PartyBoard getPartyBoard()
		{
			return board;
		}

		@Override
		String getStatsWarning(Fight f)
		{
			return null;
		}

		@Override
		int tick()
		{
			return 100;
		}

		void hit()
		{
			fight.recordAttackMade();
			fight.recordExpected(50, 0.5, 25, 200);
			fight.recordDamageDealt(20, System.currentTimeMillis(), true);
			for (int i = 0; i < 4; i++)
			{
				fight.recordTickSpent(false);
			}
		}

		/** A member's update as it comes in, on RuneLite's socket thread. */
		void arrives(long id, String name, int damage)
		{
			final LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(new double[]{damage, 0, damage, 40, 40, 0.5, 0});
			u.r = room.getName();
			u.rs = room.getStartMillis();
			final Thread socket = new Thread(() -> board.accept(id, u, name, System.currentTimeMillis()));
			socket.start();
			try
			{
				socket.join();
			}
			catch (InterruptedException e)
			{
				throw new AssertionError(e);
			}
		}

		void frame()
		{
			final Graphics2D g = new BufferedImage(600, 400, BufferedImage.TYPE_INT_ARGB).createGraphics();
			meter.render(g);
			g.dispose();
		}

		/** The end of a tick, and the side panel's build of it on Swing's thread. */
		void tickEnds()
		{
			panel.onTick();
			try
			{
				SwingUtilities.invokeAndWait(() ->
				{
				});
			}
			catch (Exception e)
			{
				throw new AssertionError(e);
			}
		}
	}

	@After
	public void asBefore()
	{
		SidePanelFight.target = 2;
	}

	/** A table's rows as {@code name damage}, in its order. */
	private static List<String> rows(PanelSnapshot.PartyTab t)
	{
		final List<String> out = new ArrayList<>();
		t.rows.forEach(r -> out.add(r.name + " " + r.damage));
		return out;
	}

	@Test
	public void theMeterHasAnUpdateAtTheNextFrame()
	{
		final Game g = new Game();
		g.hit();
		g.tickEnds();
		g.frame();
		assertEquals(1, g.panel.table.rows.size());
		// No tick passes from here.
		g.arrives(BRINDLE, "Brindle", 300);
		g.frame();
		assertEquals(Arrays.asList("Brindle 300", "you 20"), rows(g.panel.table));
		g.arrives(MOSS, "Moss Pike", 500);
		g.arrives(BRINDLE, "Brindle", 340);
		final int reads = g.reads;
		g.frame();
		assertEquals(Arrays.asList("Moss Pike 500", "Brindle 340", "you 20"), rows(g.panel.table));
		assertEquals("two updates before a frame are one read", reads + 1, g.reads);
		// The tick's end has nothing left to read.
		g.tickEnds();
		assertEquals(reads + 1, g.reads);
	}

	/** In the fight, before its first attack and after it alike. */
	@Test
	public void aFrameWithNoUpdateReadsNothing()
	{
		final Game g = new Game();
		for (int state = 0; state < 3; state++)
		{
			if (state == 1)
			{
				g.hit();
			}
			if (state == 2)
			{
				g.fight.end(true, System.currentTimeMillis() - 11_000);
				g.room.end(System.currentTimeMillis() - 11_000);
			}
			g.tickEnds();
			g.arrives(BRINDLE, "Brindle", 300 + state);
			int asked = g.asked;
			g.frame();
			assertEquals("state " + state, asked + 1, g.asked);
			final PanelSnapshot.PartyTab was = g.panel.table;
			final int reads = g.reads;
			for (int i = 0; i < 50; i++)
			{
				g.frame();
			}
			assertEquals("state " + state, asked + 1, g.asked);
			assertEquals(reads, g.reads);
			assertSame(was, g.panel.table);
		}
	}

	private static String brindle(Game g)
	{
		return PartyMeterExamples.row(g.panel.shown.fight.party.view(2), "Brindle").damage;
	}

	@Test
	public void theSidePanelHasAnUpdateAtTheNextTicksEnd()
	{
		final Game g = new Game();
		g.hit();
		g.arrives(BRINDLE, "Brindle", 100);
		g.tickEnds();
		g.tickEnds();
		int damage = 100;
		for (int i = 0; i < 20; i++)
		{
			final int built = g.builds.size();
			final boolean update = i % 3 == 1;
			if (update)
			{
				damage += 7;
				g.arrives(BRINDLE, "Brindle", damage);
				// With a frame between, or none (the meter off the screen).
				if (i % 2 == 0)
				{
					g.frame();
				}
			}
			g.tickEnds();
			if (update)
			{
				assertEquals("one build a tick", built + 1, g.builds.size());
			}
			assertEquals("tick " + i, String.valueOf(damage), brindle(g));
		}
	}

	/** The ticks the panel is built on with these hits of yours, and a member's update before each tick of these. */
	private static List<Integer> builds(List<Integer> hits, int updateEvery)
	{
		final Game g = new Game();
		g.hit();
		g.arrives(BRINDLE, "Brindle", 100);
		g.tickEnds();
		for (int i = 2; i < 80; i++)
		{
			if (hits.contains(i))
			{
				g.hit();
			}
			if (updateEvery > 0 && i % updateEvery == 0)
			{
				g.arrives(BRINDLE, "Brindle", 100 + i);
			}
			g.tickEnds();
		}
		return g.builds;
	}

	/** Your bookings' builds come on the ticks they did: a member's update adds builds and moves none. */
	@Test
	public void yourOwnBuildsComeWhenTheyDid()
	{
		final List<Integer> fast = new ArrayList<>();
		final List<Integer> slow = new ArrayList<>();
		for (int i = 2; i < 80; i++)
		{
			if (i % 2 == 0)
			{
				fast.add(i);
			}
			if (i % 5 == 1 && i < 50)
			{
				slow.add(i);
			}
		}
		for (List<Integer> hits : Arrays.asList(fast, slow, Collections.<Integer>emptyList()))
		{
			final List<Integer> alone = builds(hits, 0);
			// Without an update since, T-223's: three ticks apart at least; with nothing landing, five.
			for (int i = 1; i < alone.size(); i++)
			{
				final int apart = alone.get(i) - alone.get(i - 1);
				assertTrue(hits + ": " + alone, hits.isEmpty() ? apart == 5 : apart >= 3);
			}
			for (int every : new int[]{1, 2, 5, 7})
			{
				final List<Integer> with = builds(hits, every);
				assertTrue(hits + " and an update every " + every + ": " + with, with.containsAll(alone));
				assertEquals("never two a tick", with.size(), with.stream().distinct().count());
				for (int tick : with)
				{
					assertTrue("tick " + tick + " built for nothing", tick % every == 0 || alone.contains(tick));
				}
			}
		}
	}

	/** Ten seconds after the fight the meter is down and the side panel's copy is as it stood, whatever comes in. */
	@Test
	public void afterTenSecondsNothingChanges()
	{
		final Game g = new Game();
		g.hit();
		g.arrives(BRINDLE, "Brindle", 300);
		g.tickEnds();
		final long now = System.currentTimeMillis();
		g.fight.end(true, now - 5_000);
		g.room.end(now - 5_000);
		// Their last hit, within the ten.
		g.arrives(BRINDLE, "Brindle", 310);
		g.frame();
		assertEquals(Arrays.asList("Brindle 310", "you 20"), rows(g.panel.table));
		g.tickEnds();
		assertEquals("310", brindle(g));
		final Game late = new Game();
		late.hit();
		late.arrives(BRINDLE, "Brindle", 300);
		late.tickEnds();
		late.fight.end(true, now - 11_000);
		late.room.end(now - 11_000);
		late.tickEnds();
		final int builds = late.builds.size();
		late.arrives(BRINDLE, "Brindle", 999);
		late.frame();
		assertNull(late.panel.table);
		late.tickEnds();
		late.tickEnds();
		assertEquals("300", brindle(late));
		assertEquals(builds, late.builds.size());
	}

	/** A member who leaves between two ticks keeps their row, as at a tick's end. */
	@Test
	public void aMemberWhoLeavesKeepsTheirRow()
	{
		final Game g = new Game();
		g.hit();
		g.arrives(BRINDLE, "Brindle", 300);
		g.tickEnds();
		g.board.part(BRINDLE);
		g.frame();
		assertEquals(Arrays.asList("Brindle 300", "you 20"), rows(g.panel.table));
	}
}
