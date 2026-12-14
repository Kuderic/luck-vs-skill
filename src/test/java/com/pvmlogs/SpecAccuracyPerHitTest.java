package com.pvmlogs;

import java.lang.reflect.Field;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-273 (Eric, 2026-12-14 03:16, of the dragon dagger's special: "it should be per stab"): the DPS box's spec accuracy
 * is one roll's chance, worked back from the chance the special lands at least one hitsplat
 * ({@link CombatCalc#specialAttackLandChance}, which every scoring path keeps). Only the box's figure
 * ({@link PvmPerformancePlugin#getExpectedSpecAccuracy}) changes; the field scoring reads stays the land chance.
 */
public class SpecAccuracyPerHitTest
{
	@Test
	public void theDragonDaggerShowsItsChancePerStab() throws Exception
	{
		// Two stabs at 60% each land at least one 84% of the time: the box shows 60%.
		final PvmPerformancePlugin plugin = plugin(SpecialAttack.DRAGON_DAGGER, CombatCalc.landChance(0.6, 2));
		assertEquals(0.6, plugin.getExpectedSpecAccuracy(), 1e-12);
		// What scoring reads is untouched.
		assertEquals(0.84, field(plugin, "expectedSpecAccuracy"), 1e-12);
	}

	@Test
	public void aSingleHitSpecialIsAsItWas() throws Exception
	{
		for (double chance : new double[]{0.0, 0.31, 0.7, 0.995})
		{
			assertEquals(chance, plugin(SpecialAttack.DRAGON_WARHAMMER, chance).getExpectedSpecAccuracy(), 1e-12);
		}
	}

	@Test
	public void aSpecialThatCantMissStaysCertain() throws Exception
	{
		// The Voidwaker can't miss; the dark bow's arrows always deal their minimum; a boss's modifier can make any certain.
		for (SpecialAttack s : new SpecialAttack[]{SpecialAttack.VOIDWAKER, SpecialAttack.DARK_BOW,
			SpecialAttack.DRAGON_DAGGER, SpecialAttack.DRAGON_CLAWS})
		{
			assertEquals(s.name(), 1.0, plugin(s, 1.0).getExpectedSpecAccuracy(), 0);
		}
	}

	@Test
	public void theClawsShowTheirFirstRoll() throws Exception
	{
		assertEquals(0.55, plugin(SpecialAttack.DRAGON_CLAWS, CombatCalc.landChance(0.55, 4)).getExpectedSpecAccuracy(),
			1e-12);
	}

	/** The abyssal dagger's two hits share one roll: its land chance already is that roll's. */
	@Test
	public void theAbyssalDaggersSharedRollIsAsItWas() throws Exception
	{
		assertEquals(0.65, plugin(SpecialAttack.ABYSSAL_DAGGER, 0.65).getExpectedSpecAccuracy(), 0);
	}

	/** No figure (-1) stays below 0, which the box doesn't draw. */
	@Test
	public void noFigureStaysHidden() throws Exception
	{
		assertTrue(plugin(SpecialAttack.DRAGON_DAGGER, -1).getExpectedSpecAccuracy() < 0);
		assertTrue(plugin(SpecialAttack.DRAGON_WARHAMMER, -1).getExpectedSpecAccuracy() < 0);
	}

	private static PvmPerformancePlugin plugin(SpecialAttack spec, double landChance) throws Exception
	{
		final Field f = Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		final PvmPerformancePlugin plugin = (PvmPerformancePlugin) ((Unsafe) f.get(null))
			.allocateInstance(PvmPerformancePlugin.class);
		set(plugin, "specialAttack", spec);
		set(plugin, "expectedSpecAccuracy", landChance);
		return plugin;
	}

	private static void set(Object o, String name, Object value) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

	private static double field(Object o, String name) throws Exception
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.getDouble(o);
	}
}
