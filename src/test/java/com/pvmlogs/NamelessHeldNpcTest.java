package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.runelite.api.NPC;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-362: an attack is booked at the end of the tick it is seen on, and the npc it was seen at is kept until then
 * ({@code attackObservedNpc}). One that has left the scene in between has no name, and {@code swatOf} read it:
 * a {@code NullPointerException} at {@code Text.removeTags}, from {@code trackAttackCooldown}, from the tick's handler,
 * so the plugin's work for that tick stopped with the attack unbooked.
 *
 * <p>Eric's {@code .runelite/logs}, read in place: 37 traces at 25 moments from 2026-12-03 to 2027-01-01 (where both
 * editions ran side by side, both threw), every one from the same line of {@code trackAttackCooldown}. At 04:06:22 on
 * 2027-01-01 (build f503ee8) it was Akkha, the fight's own target, despawned alive between a shot being seen and its
 * booking; another plugin's line on that tick reads the same npc as id -1 with no name. The stand-in below is that: its
 * index kept, id -1, no name.
 */
public class NamelessHeldNpcTest
{
	private static final int INDEX = 39780;

	private static NPC npc(String name, int id)
	{
		return npc(name, id, 0);
	}

	private static NPC npc(String name, int id, int combatLevel)
	{
		return (NPC) Proxy.newProxyInstance(NPC.class.getClassLoader(), new Class<?>[]{NPC.class}, (proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "getName":
					return name;
				case "getId":
					return id;
				case "getIndex":
					return INDEX;
				case "getCombatLevel":
					return combatLevel;
				default:
					final Class<?> r = method.getReturnType();
					return r == int.class ? (Object) 0 : r == boolean.class ? (Object) false : null;
			}
		});
	}

	private static PvmPerformancePlugin bare() throws Exception
	{
		final Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		return (PvmPerformancePlugin) ((Unsafe) unsafe.get(null)).allocateInstance(PvmPerformancePlugin.class);
	}

	private static Object swatOf(PvmPerformancePlugin plugin, NPC npc) throws Exception
	{
		final Method swatOf = PvmPerformancePlugin.class.getDeclaredMethod("swatOf", NPC.class);
		swatOf.setAccessible(true);
		return swatOf.invoke(plugin, npc);
	}

	@Test
	public void aHeldNpcWithNoNameGivesNoSwatAndThrowsNothing() throws Exception
	{
		assertSame(PvmPerformancePlugin.Swat.NONE, swatOf(bare(), npc(null, -1)));
	}

	/** Whatever id it still reads: the name alone decides, since the name is what threw. */
	@Test
	public void noNameIsNoSwatWhateverItsId() throws Exception
	{
		assertSame(PvmPerformancePlugin.Swat.NONE, swatOf(bare(), npc(null, 11723)));
	}

	// ---- the tick's own booking, as the log had it ----

	private static final int TICK = 1469;

	/** The engine, for the little the booking asks of it here: a bow in hand, four ticks an attack. */
	private static class Bow extends CombatCalc
	{
		Bow()
		{
			super(null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		void noteAttackKind(boolean fromProjectile)
		{
		}

		@Override
		boolean usesConflictionGauntlets()
		{
			return false;
		}

		@Override
		int attackSpeedTicks()
		{
			return 4;
		}

		@Override
		void noteAttackThrown()
		{
		}

		@Override
		double attackLandChance(double accuracy, int npcId)
		{
			return accuracy;
		}

		@Override
		double shownLandChance(double accuracy, int npcId)
		{
			return accuracy;
		}

		@Override
		void checkVersions(int npcId)
		{
		}

		@Override
		boolean maxIsOneSplat()
		{
			return true;
		}
	}

	private static Object standIn(Class<?> type, String answers, Object with)
	{
		return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
		{
			final Class<?> r = method.getReturnType();
			return answers.equals(method.getName()) ? with
				: r == int.class ? (Object) 0 : r == boolean.class ? (Object) false : r == long.class ? (Object) 0L : null;
		});
	}

	private static void set(PvmPerformancePlugin plugin, String name, Object value) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(plugin, value);
	}

	/** The plugin at a tick's end with a shot seen this tick at {@code held}, thrown two ticks ago, and this fight open. */
	@SuppressWarnings("unchecked")
	private static PvmPerformancePlugin bookingAShotAt(NPC held, int seenAsId, Fight fight) throws Exception
	{
		final PvmPerformancePlugin plugin = new PvmPerformancePlugin()
		{
		};
		final Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		set(plugin, "combatCalc", ((Unsafe) unsafe.get(null)).allocateInstance(Bow.class));
		// The scene with no npc in it: the one shot at has left.
		final Object nobody = standIn(net.runelite.api.IndexedObjectSet.class, "iterator", java.util.Collections.emptyIterator());
		final Object view = standIn(net.runelite.api.WorldView.class, "npcs", nobody);
		set(plugin, "client", Proxy.newProxyInstance(net.runelite.api.Client.class.getClassLoader(),
			new Class<?>[]{net.runelite.api.Client.class}, (proxy, method, args) ->
			{
				final Class<?> r = method.getReturnType();
				return "getTickCount".equals(method.getName()) ? (Object) TICK
					: "getTopLevelWorldView".equals(method.getName()) ? view
					: r == int.class ? (Object) 0 : r == boolean.class ? (Object) false : r == long.class ? (Object) 0L : null;
			}));
		fight.noteStartTick(TICK - 8);
		set(plugin, "current", fight);
		set(plugin, "health", new TargetHealth());
		set(plugin, "attackObservedTick", TICK);
		set(plugin, "attackObservedNpc", held);
		set(plugin, "attackObservedNpcIndex", held.getIndex());
		// The npc's id as the attack was seen at it, while it was still there.
		set(plugin, "attackObservedNpcId", seenAsId);
		set(plugin, "attackObservedFromProjectile", true);
		set(plugin, "attackObservedLag", 2);
		set(plugin, "attackThrownTick", TICK - 2);
		set(plugin, "attackOriginTick", TICK);
		// The throw's tick's figures for it, as read while it was there (made up: max 50, 0.784 to land, 19.63 a shot).
		final double[] row = new double[PvmPerformancePlugin.EXP_WIDTH + 1];
		row[PvmPerformancePlugin.EXP_MAX] = 50;
		row[PvmPerformancePlugin.EXP_ACCURACY] = 0.784;
		row[2] = 19.63;
		row[PvmPerformancePlugin.EXP_NPC_ID] = seenAsId;
		row[7] = 210;
		row[PvmPerformancePlugin.EXP_CAP] = -1;
		final Field rows = PvmPerformancePlugin.class.getDeclaredField("expectedByTick");
		rows.setAccessible(true);
		((java.util.Map<Integer, double[]>) rows.get(plugin)).put(TICK - 2, row);
		return plugin;
	}

	private static void tickEnds(PvmPerformancePlugin plugin) throws Exception
	{
		final Method booking = PvmPerformancePlugin.class.getDeclaredMethod("trackAttackCooldown");
		booking.setAccessible(true);
		booking.invoke(plugin);
	}

	private static Object read(PvmPerformancePlugin plugin, String name) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(plugin);
	}

	/**
	 * The shape of 04:06:22: a shot at the fight's own target seen this tick, the target gone from the scene before the
	 * tick's end, when the attack is booked. It is booked in its fight, its expectation waits for its landing as any
	 * shot's does, and the weapon's cooldown runs from its throw. On {@code slim} before T-362 this threw from
	 * {@code swatOf} and none of it happened. Made-up figures; the engine stands in for the little it is asked.
	 */
	@Test
	public void theAttackAtATargetThatLeftIsStillBookedInItsFight() throws Exception
	{
		final Fight fight = new Fight("Akkha", 11790, INDEX, 1050, 0L, null, 1);
		final PvmPerformancePlugin plugin = bookingAShotAt(npc(null, -1), 11790, fight);

		tickEnds(plugin);

		assertEquals(1, fight.getAttempts());
		assertEquals(1, ((java.util.List<?>) read(plugin, "pendingSamples")).size());
		assertEquals(TICK - 2 + 4, read(plugin, "attackDueTick"));
	}

	/**
	 * A shot at another npc than the open fight's target would reopen that npc's fight ({@code startFight}, by way of
	 * {@code isFightable}): both read its name. One with no name reopens nothing and throws nothing, whatever else it
	 * still reads (a combat level here, which would have passed it as attackable); the fight open stays as it was and
	 * the cooldown still runs from the throw.
	 */
	@Test
	public void aShotAtAnotherNpcThatLeftReopensNothing() throws Exception
	{
		final Fight fight = new Fight("Akkha", 11790, INDEX + 1, 1050, 0L, null, 1);
		final PvmPerformancePlugin plugin = bookingAShotAt(npc(null, -1, 100), 11797, fight);

		tickEnds(plugin);

		assertSame(fight, read(plugin, "current"));
		assertEquals(0, fight.getAttempts());
		assertEquals(TICK - 2 + 4, read(plugin, "attackDueTick"));
	}
}
