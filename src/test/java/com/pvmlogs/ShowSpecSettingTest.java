package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.lang.reflect.Field;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

/** T-348 (Eric, 2026-12-30: "Let's have a setting to hide spec in the dps box"): the DPS box with Show spec on and off. */
public class ShowSpecSettingTest
{
	/** The plugin with a whip's and its special's figures worked out, fighting or idle, and the setting at {@code spec}. */
	static PvmPerformancePlugin plugin(boolean spec) throws ReflectiveOperationException
	{
		final PvmPerformancePlugin p = new PvmPerformancePlugin();
		set(p, "config", new PvmPerformanceConfig()
		{
			@Override
			public boolean overlayShowSpec()
			{
				return spec;
			}
		});
		set(p, "attackName", "Abyssal tentacle");
		set(p, "specialAttack", SpecialAttack.forItem(net.runelite.api.gameval.ItemID.ABYSSAL_TENTACLE));
		set(p, "expectedMaxHit", 46);
		set(p, "expectedAccuracy", 0.71);
		set(p, "expectedDps", 6.8);
		set(p, "expectedSpecMaxHit", 46);
		set(p, "expectedSpecAccuracy", 0.79);
		set(p, "idleMaxHit", 46);
		set(p, "idleSpecMaxHit", 46);
		return p;
	}

	private static void set(PvmPerformancePlugin p, String field, Object value) throws ReflectiveOperationException
	{
		final Field f = PvmPerformancePlugin.class.getDeclaredField(field);
		f.setAccessible(true);
		f.set(p, value);
	}

	private static List<String> rows(LoadoutOverlay.Loadout l)
	{
		return LoadoutOverlay.loadout(l, false).stream().map(r -> r.left.trim()).collect(Collectors.toList());
	}

	@Test
	public void offTheBoxHasNoSpecSectionFightingOrIdle() throws ReflectiveOperationException
	{
		final List<String> fighting = rows(LoadoutOverlay.loadout(plugin(true)));
		final List<String> idle = rows(LoadoutOverlay.idleLoadout(plugin(true)));
		assertTrue(fighting.toString(), fighting.contains("Spec"));
		assertTrue(idle.toString(), idle.contains("Spec"));
		// The rest is as it was, to the row.
		assertEquals(fighting.subList(0, fighting.indexOf("Spec")), rows(LoadoutOverlay.loadout(plugin(false))));
		assertEquals(idle.subList(0, idle.indexOf("Spec")), rows(LoadoutOverlay.idleLoadout(plugin(false))));
	}

	/** Only the box: the figures the fight books and the debug log writes are the same. */
	@Test
	public void theFiguresStay() throws ReflectiveOperationException
	{
		assertEquals(46, plugin(false).getExpectedSpecMaxHit());
		assertEquals(0.79, plugin(false).getExpectedSpecAccuracy(), 0);
	}
}
