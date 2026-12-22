package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import com.google.gson.Gson;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.PlayerComposition;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.After;
import org.junit.Test;

/**
 * T-298: a partner's opening warhammer, thrown before the player's own fight opens, through the plugin's own
 * AnimationChanged hook with no fight open. Eric's duo Tombs of 2026-12-22 (this line's log pvm-debug-20261221-220446,
 * build 2a52cbe, read in place, nothing copied): his horn's Entice at [26269], the fight on Zebak opening at [26273] with
 * her bar already 2990 to 2959 by [26274], and no SEEN line; attempt 2's 43 at [26789], the fight opened on [26788].
 */
public class OpenerBeforeTheFightTest
{
	private int tick;

	@After
	public void raidLevel()
	{
		RaidScaling.setTombsRaidLevel(0);
	}

	@SuppressWarnings("unchecked")
	private static <T> T proxy(Class<T> type, Map<String, Object> answers)
	{
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) ->
		{
			if (answers.containsKey(m.getName()))
			{
				return answers.get(m.getName());
			}
			Class<?> r = m.getReturnType();
			return r == int.class ? 0 : r == boolean.class ? false : r == long.class ? 0L : null;
		});
	}

	private Client client()
	{
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class}, (p, m, a) ->
		{
			if (m.getName().equals("getTickCount"))
			{
				return tick;
			}
			Class<?> r = m.getReturnType();
			return r == int.class ? 0 : r == boolean.class ? false : r == long.class ? 0L : null;
		});
	}

	private static Player player(int animation, NPC aimedAt)
	{
		Map<String, Object> composition = new HashMap<>();
		composition.put("getEquipmentId", ItemID.DRAGON_WARHAMMER);
		Map<String, Object> answers = new HashMap<>();
		answers.put("getPlayerComposition", proxy(PlayerComposition.class, composition));
		answers.put("getAnimation", animation);
		answers.put("getId", 1013);
		answers.put("getWorldLocation", new WorldPoint(3200, 3200, 0));
		answers.put("getInteracting", aimedAt);
		return proxy(Player.class, answers);
	}

	private static NPC zebak(int index)
	{
		Map<String, Object> answers = new HashMap<>();
		answers.put("getIndex", index);
		answers.put("getId", NpcID.TOA_ZEBAK);
		answers.put("getName", "Zebak");
		answers.put("getWorldArea", new WorldArea(3201, 3200, 5, 5, 0));
		return proxy(NPC.class, answers);
	}

	/** Zebak as the logs read him: Defence 70, his floor 50 from the rules. */
	private static DefenceDrain drain(Client client)
	{
		DebugLog debug = new DebugLog(client, null);
		MonsterStatsProvider monsters = new MonsterStatsProvider(null, new Gson(), null, client, debug, new TargetHealth(),
			null);
		MonsterStatsProvider.MonsterStats zebak = new MonsterStatsProvider.MonsterStats("Zebak", 5, 580, 70, 100, 0, 160,
			160, 260, 200, 110, null, 0, Collections.emptySet(), 1.0);
		Map<Integer, List<MonsterStatsProvider.MonsterStats>> byId = new HashMap<>();
		byId.put(NpcID.TOA_ZEBAK, Collections.singletonList(zebak));
		monsters.publish(new MonsterStatsProvider.Parsed(byId, new HashMap<>(), BossRules.load(new Gson(), null)));
		PartyHitpoints hitpoints = new PartyHitpoints(client, null)
		{
			@Override
			int highest()
			{
				return 99;
			}
		};
		return new DefenceDrain(client, monsters, hitpoints, null, debug);
	}

	/** The plugin as its hook needs it: no fight open ({@code current} null). */
	private static PvmPerformancePlugin plugin(Client client, DefenceDrain drain) throws Exception
	{
		Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
		unsafeField.setAccessible(true);
		Object unsafe = unsafeField.get(null);
		PvmPerformancePlugin plugin = (PvmPerformancePlugin) unsafe.getClass().getMethod("allocateInstance", Class.class)
			.invoke(unsafe, PvmPerformancePlugin.class);
		for (Object[] f : new Object[][]{{"client", client}, {"drain", drain}})
		{
			Field field = PvmPerformancePlugin.class.getDeclaredField((String) f[0]);
			field.setAccessible(true);
			field.set(plugin, f[1]);
		}
		return plugin;
	}

	private static void animation(PvmPerformancePlugin plugin, Player player) throws Exception
	{
		AnimationChanged event = new AnimationChanged();
		event.setActor(player);
		Method hook = PvmPerformancePlugin.class.getDeclaredMethod("handleAnimationChanged", AnimationChanged.class);
		hook.setAccessible(true);
		try
		{
			hook.invoke(plugin, event);
		}
		catch (java.lang.reflect.InvocationTargetException e)
		{
			// The rest of the hook is about the player's own animation and thralls: this bare plugin can't run it. The
			// drain's part comes first.
		}
	}

	@Test
	public void anOpenerBeforeTheFightDrainsForIt() throws Exception
	{
		Client client = client();
		DefenceDrain drain = drain(client);
		PvmPerformancePlugin plugin = plugin(client, drain);
		NPC zebak = zebak(52536);
		RaidScaling.setTombsRaidLevel(350);
		tick = 26270;
		animation(plugin, player(AnimationID.DRAGON_WARHAMMER_SA_PLAYER, zebak));
		drain.onGameTick();
		tick = 26271;
		drain.onOthersHitsplat(zebak, 31);
		for (; tick <= 26274; tick++)
		{
			drain.onGameTick();
		}
		assertEquals(50, drain.tracked(52536).state.defence);
		assertEquals(20, drain.drainedFrom(52536));
	}

	@Test
	public void onTheFightsTickAndAMiss() throws Exception
	{
		Client client = client();
		DefenceDrain drain = drain(client);
		PvmPerformancePlugin plugin = plugin(client, drain);
		NPC zebak = zebak(52536);
		NPC other = zebak(52600);
		tick = 26788;
		animation(plugin, player(AnimationID.DRAGON_WARHAMMER_SA_PLAYER, zebak));
		animation(plugin, player(AnimationID.DRAGON_WARHAMMER_SA_PLAYER, other));
		drain.onGameTick();
		tick = 26789;
		drain.onOthersHitsplat(zebak, 43);
		drain.onOthersHitsplat(other, 0);
		for (; tick <= 26793; tick++)
		{
			drain.onGameTick();
		}
		assertEquals(50, drain.tracked(52536).state.defence);
		assertEquals(70, drain.tracked(52600).state.defence);
	}

	/** At an npc nobody then fights: its despawn leaves nothing, a special still waiting included. */
	@Test
	public void nothingLeftOnceItDespawns() throws Exception
	{
		Client client = client();
		DefenceDrain drain = drain(client);
		PvmPerformancePlugin plugin = plugin(client, drain);
		NPC zebak = zebak(52536);
		tick = 100;
		animation(plugin, player(AnimationID.DRAGON_WARHAMMER_SA_PLAYER, zebak));
		drain.onGameTick();
		tick = 101;
		drain.onOthersHitsplat(zebak, 31);
		drain.onGameTick();
		// Resolved by its splat, its 3 ticks of grace for a party counter still to run: the npc goes now.
		drain.forget(zebak);
		for (tick = 102; tick <= 110; tick++)
		{
			drain.onGameTick();
		}
		assertNull(drain.tracked(52536));
	}
}
