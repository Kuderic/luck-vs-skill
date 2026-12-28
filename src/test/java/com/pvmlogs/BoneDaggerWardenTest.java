package com.pvmlogs;

import com.google.gson.Gson;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarPlayerID;
import static org.junit.Assert.assertEquals;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * T-271: Eric's bone dagger special on the Wardens' phase 3 (2026-12-13, slim b803ed7): "my 35 or so bone dagger spec on
 * warden p3 did not get tracked", and "i shot my bow from far away then quickly swapped to bone dagger and ran close and
 * specced warden p3, this was like maybe 30 sec or so into the fight". Every `expected vs Tumeken's Warden` after it read
 * the undrained accuracy. Walked here through {@link DefenceDrain} as the plugin's hooks call it: the energy varp falling
 * (onEnergyChanged), the tick (onGameTick), the player's own splats (onMyHitsplat), the Warden changing form
 * (onNpcChanged).
 *
 * <p>What today's code does, case by case (the tests pin it): the special thrown beside her with the dagger in hand is
 * tracked, 150 to her floor of 120, and kept through her charging form; a thrall's splat on its tick doesn't disturb it.
 * It is lost when the dagger isn't in hand as the energy falls, when the player isn't aimed at her on that tick, when
 * the dagger's splat isn't on the tick after the energy fell (the energy falling while still running in), or when a
 * missed arrow's 0 lands after it on its tick. RuneLite's own special attack counter reads the weapon, the target and
 * the hit tick the same way, from the energy's fall.
 */
public class BoneDaggerWardenTest
{
	private static final int WARDEN = 44241;
	private static final int[] DAGGERS = {ItemID.DTTD_BONE_DAGGER, ItemID.DTTD_BONE_DAGGER_P, ItemID.DTTD_BONE_DAGGER_P_,
		ItemID.DTTD_BONE_DAGGER_P__};

	private int tick;
	private int energy = 1000;
	private int weapon = ItemID.BOW_OF_FAERDHINEN;
	private int wardenId = NpcID.TOA_WARDEN_TUMEKEN_PHASE3;
	private Object interacting;
	private WorldPoint at = new WorldPoint(3200, 3200, 0);
	private NPC warden;
	private DefenceDrain drain;

	@Before
	public void setUp()
	{
		RaidScaling.setTombsRaidLevel(350);
		tick = 0;
		energy = 1000;
		wardenId = NpcID.TOA_WARDEN_TUMEKEN_PHASE3;
		warden = warden();
		interacting = warden;
		drain = drain(client());
		drain.onEnergyChanged();
	}

	@After
	public void tearDown()
	{
		RaidScaling.setTombsRaidLevel(0);
	}

	/** The spec thrown next to her with the dagger in hand, a 35 landing: 150 to her floor of 120. Each of its item ids. */
	@Test
	public void aThirtyFiveTakesHerToHerFloor()
	{
		for (int dagger : DAGGERS)
		{
			setUp();
			weapon = dagger;
			spec(1000);
			splats(1001, 35);
			tickTo(1002);
			assertEquals("dagger " + dagger, 120, defence());
			assertEquals("dagger " + dagger, 30, drain.drainedFrom(WARDEN));
		}
	}

	/** She charges (11764) and comes back (11762): the drain goes with her. */
	@Test
	public void herChargingFormKeepsIt()
	{
		weapon = DAGGERS[0];
		spec(1000);
		splats(1001, 35);
		tickTo(1002);
		changeTo(NpcID.TOA_WARDEN_TUMEKEN_PHASE3_CHARGING, 1010);
		assertEquals(120, defence());
		changeTo(NpcID.TOA_WARDEN_TUMEKEN_PHASE3, 1030);
		assertEquals(120, defence());
		assertEquals(30, drain.drainedFrom(WARDEN));
	}

	/** The weapon already switched back (the bow in hand) when the energy's fall is read: no draining weapon, nothing. */
	@Test
	public void theWeaponSwitchedBackFirstLosesIt()
	{
		weapon = ItemID.BOW_OF_FAERDHINEN;
		spec(1000);
		splats(1001, 35);
		tickTo(1002);
		assertEquals(150, defenceOrBase());
	}

	/** 1: a bow shot still in the air lands on the dagger's tick, before it or after it. */
	@Test
	public void anArrowLandingOnItsTick()
	{
		weapon = DAGGERS[0];
		spec(1000);
		splats(1001, 12, 35);
		tickTo(1002);
		assertEquals(120, defence());
		setUp();
		weapon = DAGGERS[0];
		spec(1000);
		splats(1001, 35, 12);
		tickTo(1002);
		// The last of the tick's splats is taken for a melee special's (RuneLite's order: delayed hits, then instant):
		// the arrow's 12 after it would be read as the dagger's.
		assertEquals(138, defence());
		// And a missed arrow after it: the 0 is read as the dagger's, a miss, and nothing is drained.
		setUp();
		weapon = DAGGERS[0];
		spec(1000);
		splats(1001, 35, 0);
		tickTo(1002);
		assertEquals(150, defence());
	}

	/** 2: thrown running in. The energy falls with her 5 tiles off; the dagger connects when he arrives. */
	@Test
	public void thrownRunningIn()
	{
		weapon = DAGGERS[0];
		at = new WorldPoint(3194, 3200, 0);
		spec(1000);
		// A melee special is due the tick after its energy fell, whatever the distance (RuneLite's hit delay for it).
		at = new WorldPoint(3200, 3200, 0);
		splats(1004, 35);
		tickTo(1005);
		assertEquals(150, defenceOrBase());
	}

	/** 3: aimed at nothing when the tick reads the target (after the swap and the run): nothing to drain. */
	@Test
	public void aimedAtNothing()
	{
		weapon = DAGGERS[0];
		interacting = null;
		spec(1000);
		interacting = warden;
		splats(1001, 35);
		tickTo(1002);
		assertEquals(150, defenceOrBase());
	}

	/** 4: a thrall's splat on the dagger's tick, judged the thrall's (T-260): the dagger's own is still the special's. */
	@Test
	public void aThrallsSplatOnItsTick()
	{
		weapon = DAGGERS[0];
		spec(1000);
		tick = 1001;
		drain.onMyHitsplat(warden, 2);
		ShortForms.onThrallSplat(drain, warden, tick, 2);
		drain.onMyHitsplat(warden, 35);
		drain.onGameTick();
		tickTo(1002);
		assertEquals(120, defence());
	}

	// ---- the world --------------------------------------------------------------------------------------------------

	/** The energy falls 100% to 25% on {@code t} (its varp, then the tick), the bone dagger's 75%. */
	private void spec(int t)
	{
		tickTo(t - 1);
		tick = t;
		energy = 250;
		drain.onEnergyChanged();
		drain.onGameTick();
	}

	private void splats(int t, int... amounts)
	{
		tickTo(t - 1);
		tick = t;
		for (int a : amounts)
		{
			drain.onMyHitsplat(warden, a);
		}
		drain.onGameTick();
	}

	private void changeTo(int id, int t)
	{
		tickTo(t - 1);
		tick = t;
		wardenId = id;
		drain.onNpcChanged(warden);
		drain.onGameTick();
	}

	private void tickTo(int t)
	{
		while (tick < t)
		{
			tick++;
			drain.onGameTick();
		}
	}

	private int defence()
	{
		return ShortForms.tracked(drain, WARDEN).state.defence;
	}

	private int defenceOrBase()
	{
		final DrainTracker.Tracked t = ShortForms.tracked(drain, WARDEN);
		return t == null ? 150 : t.state.defence;
	}

	@SuppressWarnings("unchecked")
	private static <T> T proxy(Class<T> type, java.util.function.Function<String, Object> answers)
	{
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) ->
		{
			final Object answer = answers.apply(m.getName());
			if (answer != null)
			{
				return answer;
			}
			final Class<?> r = m.getReturnType();
			return r == int.class ? 0 : r == boolean.class ? false : r == long.class ? 0L : null;
		});
	}

	private NPC warden()
	{
		return proxy(NPC.class, name ->
		{
			switch (name)
			{
				case "getIndex":
					return WARDEN;
				case "getId":
					return wardenId;
				case "getName":
					return "Tumeken's Warden";
				case "getWorldArea":
					return new WorldArea(3201, 3200, 5, 5, 0);
				default:
					return null;
			}
		});
	}

	private Client client()
	{
		final Player me = proxy(Player.class, name -> "getInteracting".equals(name) ? interacting
			: "getWorldLocation".equals(name) ? at : null);
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class}, (p, m, a) ->
		{
			switch (m.getName())
			{
				case "getTickCount":
					return tick;
				case "getVarpValue":
					return (Integer) a[0] == VarPlayerID.SA_ENERGY ? energy : 0;
				case "getLocalPlayer":
					return me;
				case "getItemContainer":
					if (a[0] instanceof Integer && (Integer) a[0] == InventoryID.WORN)
					{
						final Item[] worn = new Item[14];
						worn[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(weapon, 1);
						return Proxy.newProxyInstance(ItemContainer.class.getClassLoader(), new Class<?>[]{ItemContainer.class},
							(q, mm, aa) -> "getItem".equals(mm.getName()) ? worn[(Integer) aa[0]]
								: "getItems".equals(mm.getName()) ? worn : null);
					}
					return null;
				default:
					final Class<?> r = m.getReturnType();
					return r == int.class ? 0 : r == boolean.class ? false : r == long.class ? 0L : null;
			}
		});
	}

	/** Tumeken's Warden at phase 3 as the DPS calc's data has her (69eb3b4): Damaged, Defence and Magic 150, +20. */
	private DefenceDrain drain(Client client)
	{
		final MonsterStatsProvider monsters = new MonsterStatsProvider(null, new Gson(), null, client, new TargetHealth(),
			null);
		final Map<Integer, List<MonsterStatsProvider.MonsterStats>> byId = new HashMap<>();
		for (int id : new int[]{NpcID.TOA_WARDEN_TUMEKEN_PHASE3, NpcID.TOA_WARDEN_TUMEKEN_PHASE3_CHARGING})
		{
			byId.put(id, new ArrayList<>(Collections.singletonList(new MonsterStatsProvider.MonsterStats(
				"Tumeken's Warden", 5, 880, 150, 150, 150, 40, 40, 20, 20, 20, null, 0, Collections.emptySet(), 1.0))));
		}
		monsters.publish(new MonsterStatsProvider.Parsed(byId, new HashMap<>(), BossRules.load(new Gson(), null)));
		final PartyHitpoints hitpoints = new PartyHitpoints(client, null)
		{
			@Override
			int highest()
			{
				return 99;
			}
		};
		return new DefenceDrain(client, monsters, hitpoints, null);
	}
}
