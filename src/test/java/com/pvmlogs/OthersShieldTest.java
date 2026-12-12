package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * T-268: another player's hit on a shield counts in the fight's others' damage. It was dropped: at the duo's Kephri of
 * 2026-12-10 master logged 91 {@code others' shield (type 19, others')} splats worth 1,055 as {@code NO_HEALTH_EFFECT},
 * and every shield phase's {@code RECONCILE} read {@code others 0}, while the player's own shield hits counted as
 * weapon damage. So the party meter showed the player's shield damage and almost none of the partner's.
 *
 * <p>The plugin's splat handler has no harness (see {@link RoomDamageTest}), so this drives the parts it is made of,
 * in its order: RuneLite's own {@code Hitsplat.isOthers()}, the players near, {@link RoomDamage#kindOf} on
 * {@link HitsplatKind#of}, the plugin's {@link PvmPerformancePlugin#othersShield} rule, the {@link Fight} total, and
 * {@link TargetHealth} taking the damage only where the kind takes hitpoints.
 */
public class OthersShieldTest
{
	private static final int KEPHRI = NpcID.TOA_KEPHRI_BOSS_SHIELDED;
	private static final int INDEX = 1234;
	/** "alt charge": a splat with no owner, which RuneLite doesn't show as another's. */
	private static final int ALT_CHARGE = HitsplatID.CYAN_UP;

	private static Hitsplat hitsplat(int type, int amount)
	{
		return new Hitsplat()
		{
			@Override
			public int getHitsplatType()
			{
				return type;
			}

			@Override
			public int getAmount()
			{
				return amount;
			}

			@Override
			public int getDisappearsOnGameCycle()
			{
				return 0;
			}
		};
	}

	/** What the handler does with a splat that isn't the player's, on the fight and the target's hitpoints. */
	private static HitsplatKind splat(Fight fight, TargetHealth health, int type, int amount, int playersNear)
	{
		final Hitsplat h = hitsplat(type, amount);
		final int others = h.isOthers() ? playersNear : 0;
		final HitsplatKind kind = RoomDamage.kindOf(HitsplatKind.of(false, h.isOthers(), type), others);
		switch (kind)
		{
			case OTHER_PLAYER:
				fight.recordOthersDamage(amount);
				break;
			case ROOM:
				fight.recordRoomDamage(amount);
				break;
			default:
				if (PvmPerformancePlugin.othersShield(kind, others))
				{
					// With its tick here, for the party chart's line of the members not running the plugin (T-216).
					fight.recordOthersDamage(amount, 101);
				}
				break;
		}
		if (kind.damagesTarget())
		{
			health.damage(INDEX, KEPHRI, amount, 101);
		}
		return kind;
	}

	private static Fight fight()
	{
		return new Fight("Kephri", KEPHRI, INDEX, 400, 0L, null, 0);
	}

	private static TargetHealth health()
	{
		final TargetHealth h = new TargetHealth();
		h.setTableMaxHp(INDEX, KEPHRI, 400, 100);
		return h;
	}

	@Test
	public void anothersHitOnAShieldIsTheirDamageAndNotHerHitpoints()
	{
		final Fight fight = fight();
		final TargetHealth health = health();
		assertTrue(PvmPerformancePlugin.othersShield(HitsplatKind.NO_HEALTH_EFFECT, 1));
		assertEquals(HitsplatKind.NO_HEALTH_EFFECT, splat(fight, health, HitsplatID.DAMAGE_OTHER_CYAN, 14, 1));
		assertEquals(HitsplatKind.NO_HEALTH_EFFECT, splat(fight, health, HitsplatID.DAMAGE_OTHER_CYAN, 9, 1));
		assertEquals(23, fight.getOthersDamage());
		// On the party chart's line for the others, at the tick it landed.
		assertEquals(23, fight.getOthersSeries()[1][0]);
		// Her hitpoints are as they were, and nothing of it is the player's or the room's.
		assertFalse(HitsplatKind.NO_HEALTH_EFFECT.damagesTarget());
		assertEquals(400, health.remaining(INDEX, 101));
		assertEquals(0, fight.getDamageDealt());
		assertEquals(0, fight.getRoomDamage());
	}

	@Test
	public void withNobodyThereItStaysOut()
	{
		final Fight fight = fight();
		final TargetHealth health = health();
		assertFalse(PvmPerformancePlugin.othersShield(HitsplatKind.NO_HEALTH_EFFECT, 0));
		assertEquals(HitsplatKind.NO_HEALTH_EFFECT, splat(fight, health, HitsplatID.DAMAGE_OTHER_CYAN, 14, 0));
		assertEquals(0, fight.getOthersDamage());
		assertEquals(0, fight.getRoomDamage());
		assertEquals(400, health.remaining(INDEX, 101));
	}

	@Test
	public void aSplatWithNoOwnerStaysOutWhoeverIsThere()
	{
		final Fight fight = fight();
		final TargetHealth health = health();
		for (int type : new int[] {ALT_CHARGE, HitsplatID.CYAN_DOWN, HitsplatID.PRAYER_DRAIN, HitsplatID.DISEASE})
		{
			assertEquals("type " + type, HitsplatKind.NO_HEALTH_EFFECT, splat(fight, health, type, 14, 3));
		}
		assertEquals(0, fight.getOthersDamage());
		assertEquals(400, health.remaining(INDEX, 101));
	}

	@Test
	public void everyOthersTypeThatIsNotHitpointsCounts()
	{
		// Shield, armour, charge, uncharge and poise: the others' variant of each kind the player's own hit counts for.
		final int[] types = {HitsplatID.DAMAGE_OTHER_CYAN, HitsplatID.DAMAGE_OTHER_ORANGE, HitsplatID.DAMAGE_OTHER_YELLOW,
			HitsplatID.DAMAGE_OTHER_WHITE, HitsplatID.DAMAGE_OTHER_POISE};
		final Fight fight = fight();
		final TargetHealth health = health();
		for (int type : types)
		{
			assertTrue("type " + type, HitsplatKind.notHitpoints(type));
			assertEquals("type " + type, HitsplatKind.NO_HEALTH_EFFECT, splat(fight, health, type, 10, 2));
		}
		assertEquals(50, fight.getOthersDamage());
		assertEquals(400, health.remaining(INDEX, 101));
	}

	@Test
	public void anothersHitOnHerHitpointsIsAsItWas()
	{
		final Fight fight = fight();
		final TargetHealth health = health();
		assertEquals(HitsplatKind.OTHER_PLAYER, splat(fight, health, HitsplatID.DAMAGE_OTHER, 30, 1));
		assertEquals(30, fight.getOthersDamage());
		assertEquals(370, health.remaining(INDEX, 101));
		// And with nobody there it is the room's (T-106).
		assertEquals(HitsplatKind.ROOM, splat(fight, health, HitsplatID.DAMAGE_OTHER, 30, 0));
		assertEquals(30, fight.getOthersDamage());
		assertEquals(30, fight.getRoomDamage());
		assertEquals(340, health.remaining(INDEX, 101));
	}

	@Test
	public void noOtherKindIsTakenForIt()
	{
		for (HitsplatKind k : HitsplatKind.values())
		{
			assertEquals(k.name(), k == HitsplatKind.NO_HEALTH_EFFECT, PvmPerformancePlugin.othersShield(k, 2));
			assertFalse(k.name(), PvmPerformancePlugin.othersShield(k, 0));
		}
	}
}
