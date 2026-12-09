package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.Map;
import net.runelite.client.plugins.specialcounter.SpecialWeapon;
import org.junit.Test;

/**
 * T-141: a fight's drains per stat and per source, each with the expected damage it added. Driven as the plugin drives
 * {@link DrainLuck}, with the real {@link DrainTracker}; the figures are a model of the game's: a melee blow rolls
 * against Defence, a cast against Magic and the magic defence bonus (Yama's +60 while his target uses magic, with the
 * Eye of ayak's reduction on it, the wiki's rule).
 */
public class DrainsPerStatTest
{
	private static final int INDEX = 7;
	private static final int YAMA = 14176;
	/** Yama as the drains see him: 225 Defence (floor 145), 250 Magic, the data's +0 magic defence. */
	private static final DrainRule.Target TARGET = new DrainRule.Target(225, 250, 0, 250, 250, 250, 145, 0, false, true,
		false, false, 100);
	/** T-135: his +60 while his target uses magic, which the figures add as the plugin's modifiers do. */
	private static final int TANK_USES_MAGIC = 60;

	private final DrainTracker tracker = new DrainTracker(null);
	private String inHand = "melee";

	// A melee blow: attack roll 30000 against (Defence + 9) x 64, max 60. A cast: 40000 against (Magic + 9) x (64 + bonus),
	// max 61. A special is the same roll with its own max.
	private double[] figuresAt(DrainRule.Target base, DrainRule.State s)
	{
		final boolean magic = "magic".equals(inHand);
		final int bonus = DrainRule.magicDefenceBonus(base.magicDefence + TANK_USES_MAGIC,
			DrainRule.magicDefenceReduction(s, base));
		final double p = magic ? CombatCalc.hitChanceFrom(40000, (s.magic + 9) * (64 + bonus))
			: CombatCalc.hitChanceFrom(30000, (s.defence + 9) * 64);
		final int max = magic ? 61 : 60;
		final int specMax = magic ? 42 : 60;
		final double[] ordinary = SpecOutcomesTest.roll(p, max);
		final double[] special = SpecOutcomesTest.roll(p, specMax);
		final double[] f = new double[CombatCalc.AT_WIDTH];
		f[CombatCalc.AT_MEAN] = ordinary[0];
		f[CombatCalc.AT_VARIANCE] = ordinary[1];
		f[CombatCalc.AT_SPEC_MEAN] = special[0];
		f[CombatCalc.AT_SPEC_VARIANCE] = special[1];
		f[CombatCalc.AT_SPEC_LAND] = p;
		f[CombatCalc.AT_SPEC_ACCURACY] = p;
		f[CombatCalc.AT_SPEC_MAX] = specMax;
		f[CombatCalc.AT_CAP] = Integer.MAX_VALUE;
		f[CombatCalc.AT_MAGIC_DEFENCE] = bonus;
		return f;
	}

	private DrainLuck luck()
	{
		return new DrainLuck(tracker::tracked, (npcId, base, s) -> figuresAt(base, s), (e, v) -> { });
	}

	private static Fight fight()
	{
		return new Fight("Yama", YAMA, INDEX, 2500, 0L, null, 0);
	}

	private DrainRule.State now()
	{
		return tracker.tracked(INDEX).state;
	}

	private void attack(DrainLuck luck, Fight f, int tick, String style)
	{
		inHand = style;
		luck.snapshot(f, YAMA, tick);
		final double[] fig = figuresAt(TARGET, now());
		f.recordExpected(60, fig[CombatCalc.AT_SPEC_ACCURACY], fig[CombatCalc.AT_MEAN], fig[CombatCalc.AT_VARIANCE]);
		luck.booked(f, tick, tick + 1, false, null, fig[CombatCalc.AT_MEAN], fig[CombatCalc.AT_VARIANCE]);
		tracker.tick(tick + 1);
		luck.tick(tick + 1);
	}

	// An own special thrown on `tick`, landing for `hit` on the next: booked from its splat, the tracker draining as it lands.
	private void special(DrainLuck luck, Fight f, int tick, SpecialWeapon weapon, String style, int hit)
	{
		inHand = style;
		tracker.ownThrow(tick, weapon, INDEX, YAMA, "Yama", tick + 1, TARGET, false);
		luck.snapshot(f, YAMA, tick);
		final double[] fig = figuresAt(TARGET, now());
		f.recordExpected(60, fig[CombatCalc.AT_SPEC_LAND], fig[CombatCalc.AT_SPEC_MEAN], fig[CombatCalc.AT_SPEC_VARIANCE]);
		luck.booked(f, tick, tick + 1, true, weapon, fig[CombatCalc.AT_SPEC_MEAN], fig[CombatCalc.AT_SPEC_VARIANCE]);
		tracker.ownSplat(INDEX, tick + 1, hit);
		tracker.tick(tick + 1);
		luck.tick(tick + 1);
	}

	/** One Emberlight landing, then melee blows and staff casts in turn: the fight as the 18:30 log's first Yama stretch. */
	private Fight emberlightFight(DrainLuck luck, boolean melee, boolean casts)
	{
		final Fight f = fight();
		luck.start(f, tracker.track(INDEX, YAMA, "Yama", TARGET));
		special(luck, f, 10, SpecialWeapon.EMBERLIGHT, "melee", 48);
		for (int tick = 20; tick < 80; tick += 5)
		{
			if (melee)
			{
				attack(luck, f, tick, "melee");
			}
			if (casts)
			{
				attack(luck, f, tick + 2, "magic");
			}
		}
		return f;
	}

	private Fight soulRendFight(DrainLuck luck, boolean melee, boolean casts)
	{
		final Fight f = fight();
		luck.start(f, tracker.track(INDEX, YAMA, "Yama", TARGET));
		special(luck, f, 10, SpecialWeapon.EYE_OF_AYAK, "magic", 33);
		for (int tick = 20; tick < 80; tick += 5)
		{
			if (melee)
			{
				attack(luck, f, tick, "melee");
			}
			if (casts)
			{
				attack(luck, f, tick + 2, "magic");
			}
		}
		return f;
	}

	private static double value(Map<String, Double> m, String key)
	{
		return m.getOrDefault(key, 0.0);
	}

	private static double sum(Map<String, Double> m)
	{
		return m.values().stream().mapToDouble(Double::doubleValue).sum();
	}

	/** A record saved before T-141: no per-stat or per-source fields, and filling values into it does nothing. */
	@Test
	public void anOldRecord()
	{
		final String json = "{\"version\":1,\"defenceBase\":225,\"defenceFloor\":145,\"defenceStart\":225,\"defenceEnd\":191,"
			+ "\"specs\":{\"EMBERLIGHT\":[1,1]},\"partyDrains\":0,\"events\":[]}";
		final DrainRecord r = new Gson().fromJson(json, DrainRecord.class);
		assertEquals(1, r.version);
		assertNull(r.stats);
		assertNull(r.sources);
		r.fillValues(java.util.Collections.singletonMap(DrainRecord.StatDrain.DEFENCE, 12.0), null, 60, 27);
		assertNull(r.stats);
		assertNull(r.stat(DrainRecord.StatDrain.DEFENCE));
		assertEquals(1, r.ownLanded());
		final Fight f = fight();
		f.recordDrain(r);
		f.recordDrainValues(java.util.Collections.singletonMap(DrainRecord.StatDrain.DEFENCE, 12.0), null, null, null);
		assertEquals(191, f.getDefenceEnd());
	}

	// ---- T-144: drains carried into a later fight stay with the special that made them ----

	/** A second fight on the same target, opened drained: melee blows only, nothing thrown. */
	private Fight laterFight(DrainLuck luck, int from, String style)
	{
		final Fight f = fight();
		luck.start(f, tracker.tracked(INDEX));
		for (int tick = from; tick < from + 60; tick += 5)
		{
			attack(luck, f, tick, style);
		}
		return f;
	}

	/** A fight with nothing carried builds its record as T-141 did. */
	@Test
	public void nothingCarriedIsAsBefore()
	{
		final DrainRecord r = new DrainRecord();
		r.defenceStart = 225;
		r.defenceEnd = 225;
		r.magicStart = 250;
		r.magicEnd = 250;
		DrainTracker.perStatAndSource(r, TARGET);
		assertTrue(r.stats.isEmpty());
		assertTrue(r.sources.isEmpty());
	}

	/** A form change carries the Eye of ayak's reduction whole onto the new form's bonus (the wiki: Zulrah). */
	@Test
	public void aFormChangeCarriesTheReduction()
	{
		final DrainRule.Target serpentine = new DrainRule.Target(300, 300, 0, 1, 1, 1, 0, 0, false, false, false, false);
		final DrainRule.Target tanzanite = new DrainRule.Target(300, 300, 50, 1, 1, 1, 0, 0, false, false, false, false);
		final DrainRule.State hit = DrainRule.apply(DrainRule.State.of(serpentine), SpecialWeapon.EYE_OF_AYAK, 30, true,
			serpentine).after;
		final DrainRule.State onto = DrainTracker.within(hit, serpentine, tanzanite);
		assertEquals(30, DrainRule.magicDefenceReduction(onto, tanzanite));
		assertEquals(20, DrainRule.magicDefenceBonus(tanzanite.magicDefence, 30));
		assertNotNull(onto);
	}
}
