package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.Random;
import net.runelite.client.plugins.specialcounter.SpecialWeapon;
import org.junit.Test;

/**
 * T-254: the lean tracker keeps only the stats. Against the tracker before it ({@link DrainTrackerOld}), on random
 * sequences of the player's own specials (thrown, their splats, the thrall's taken back, splashes, the elder maul's
 * experience), party members' specials, form changes that carry or restore, resets, replaced actors and moved indices,
 * every target's stats are the same on every tick: what the DPS box and the expected figures read
 * ({@link DefenceDrain#drainedFrom} and its Magic and magic defence siblings).
 */
public class DrainTrackerRewriteTest
{
	private static final int INDICES = 5;
	private static final String[] KEYS = {"Kephri", "Xarth"};

	@Test
	public void theStatsMatchTheOldTrackerTickByTick()
	{
		final Random random = new Random(254);
		long checked = 0;
		int drainedSeen = 0;
		for (int run = 0; run < 400; run++)
		{
			final DrainTracker now = new DrainTracker();
			final DrainTrackerOld old = new DrainTrackerOld();
			final DrainRule.Target[] targets = new DrainRule.Target[4];
			for (int i = 0; i < targets.length; i++)
			{
				targets[i] = target(random);
			}
			for (int tick = 1000; tick < 1200; tick++)
			{
				final int ops = random.nextInt(4);
				for (int op = 0; op < ops; op++)
				{
					step(random, tick, targets, now, old);
				}
				now.tick(tick);
				old.tick(tick);
				for (int index = -1; index <= INDICES; index++)
				{
					drainedSeen += same(run + " tick " + tick + " index " + index, now, old, index);
					checked++;
				}
				for (String key : KEYS)
				{
					assertEquals(now.isCarried(key), old.isCarried(key));
				}
				assertEquals(now.hasCarried(), old.hasCarried());
				assertEquals(now.pendingCount(), old.pendingCount());
			}
		}
		assertTrue("drained states compared: " + drainedSeen, drainedSeen > 20_000);
		assertTrue(checked > 500_000);
	}

	// One random event, fed to both.
	private static void step(Random random, int tick, DrainRule.Target[] targets, DrainTracker now,
		DrainTrackerOld old)
	{
		final int index = random.nextInt(INDICES + 1);
		final int npcId = 100 + random.nextInt(4);
		final DrainRule.Target target = random.nextInt(12) == 0 ? null : targets[random.nextInt(targets.length)];
		final SpecialWeapon weapon = weapon(random);
		switch (random.nextInt(11))
		{
			case 0:
			case 1:
			{
				final int aimed = random.nextInt(15) == 0 ? -1 : index;
				final int due = tick + random.nextInt(4);
				final boolean xp = random.nextBoolean();
				now.ownThrow(tick, weapon, aimed, npcId, "Boss", due, target, xp);
				old.ownThrow(tick, weapon, aimed, npcId, "Boss", due, target, xp);
				break;
			}
			case 2:
			case 3:
			{
				final int amount = random.nextInt(3) == 0 ? 0 : random.nextInt(70);
				now.ownSplat(index, tick, amount);
				old.ownSplat(index, tick, amount);
				break;
			}
			case 4:
			{
				final int amount = random.nextInt(8);
				now.notOwnSplat(index, tick, amount);
				old.notOwnSplat(index, tick, amount);
				break;
			}
			case 5:
			{
				final int thrown = tick - random.nextInt(4);
				now.ownSplashed(index, thrown);
				old.ownSplashed(index, thrown);
				break;
			}
			case 6:
			case 7:
			{
				final int hit = random.nextInt(3) == 0 ? 0 : random.nextInt(70);
				now.partyDrain(tick, weapon, hit, index, npcId, "Boss", target);
				old.partyDrain(tick, weapon, hit, index, npcId, "Boss", target);
				break;
			}
			case 8:
			{
				final boolean restores = random.nextInt(3) == 0;
				now.changed(index, npcId, "Boss", target, restores);
				old.changed(index, tick, npcId, "Boss", target, restores);
				break;
			}
			case 9:
				if (random.nextBoolean())
				{
					now.reset(index);
					old.reset(index, tick, "varbit");
				}
				else
				{
					final int to = random.nextInt(INDICES + 1);
					now.move(index, to);
					old.move(index, to);
				}
				break;
			default:
			{
				final String key = KEYS[random.nextInt(KEYS.length)];
				if (random.nextBoolean())
				{
					final String carry = random.nextInt(4) == 0 ? null : key;
					now.forget(index, carry, tick);
					old.forget(index, carry, tick);
				}
				else
				{
					final boolean restores = random.nextInt(4) == 0;
					now.adopt(key, index, npcId, "Boss", target, restores);
					old.adopt(key, index, npcId, "Boss", target, tick, restores);
				}
			}
		}
	}

	// 1 where the index holds drained stats, after checking both trackers agree on it.
	private static int same(String where, DrainTracker now, DrainTrackerOld old, int index)
	{
		for (int pass = 0; pass < 2; pass++)
		{
			final DrainTracker.Tracked n = pass == 0 ? now.tracked(index) : now.find(index);
			final DrainTrackerOld.Tracked o = pass == 0 ? old.tracked(index) : old.find(index);
			assertEquals(where, o == null, n == null);
			if (n == null)
			{
				continue;
			}
			assertEquals(where, o.state, n.state);
			assertEquals(where, o.npcId, n.npcId);
			assertEquals(where, o.npcIndex, n.npcIndex);
			assertEquals(where, o.originIndex, n.originIndex);
			assertEquals(where, o.nextRegenTick, n.nextRegenTick);
			assertTrue(where, o.target == n.target);
			assertEquals(where, o.drained(), n.drained());
		}
		final DrainTracker.Tracked n = now.tracked(index);
		return n != null && n.drained() ? 1 : 0;
	}

	// Most draining, some not (the bulwark, the claws): the tracker drops those.
	private static SpecialWeapon weapon(Random random)
	{
		final SpecialWeapon[] all = SpecialWeapon.values();
		for (int i = 0; i < 4; i++)
		{
			final SpecialWeapon w = all[random.nextInt(all.length)];
			if (DrainRule.drains(w))
			{
				return w;
			}
		}
		return all[random.nextInt(all.length)];
	}

	// A target with random levels, floors, immunity, demon, Tekton, Corp's doubled godsword and regeneration.
	private static DrainRule.Target target(Random random)
	{
		final int defence = 1 + random.nextInt(300);
		final int magic = 1 + random.nextInt(300);
		final int magicDefence = random.nextInt(4) == 0 ? -10 + random.nextInt(20) : random.nextInt(250);
		final int defenceFloor = random.nextBoolean() ? 0 : random.nextInt(defence + 1);
		final int magicFloor = random.nextBoolean() ? 0 : random.nextInt(magic + 1);
		final int[] regen = {0, 5, 10, 20, 100};
		return new DrainRule.Target(defence, magic, magicDefence, random.nextInt(300), random.nextInt(300),
			random.nextInt(300), defenceFloor, magicFloor, random.nextInt(10) == 0, random.nextInt(4) == 0,
			random.nextInt(5) == 0, random.nextInt(5) == 0, regen[random.nextInt(regen.length)]);
	}
}
