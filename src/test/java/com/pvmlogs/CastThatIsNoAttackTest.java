package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import sun.misc.Unsafe;

/**
 * T-310 (Eric, 2026-12-23: "Yes queue the high alchemy guard. It can also happen with other spells like spellbook
 * swap"): Magic experience with no damage was booked as a cast that splashed (T-136) whatever was in hand, so a
 * spell cast beside the fight with a bow, a melee weapon or a powered staff held became a missed attack of that
 * weapon, expected in full. It is booked only with a spell in hand now: one clicked onto an npc, or a staff's set
 * spell. The rule reads the weapon, not the spell, so it names none.
 *
 * <p>From the full edition's logs of 2026-10-31 to 12-21 (32 logs, 1,726 splash bookings): 95 with no spell in hand,
 * paying 69 (38, the Doom of Mokhaiotl), 65 (24: the Alchemical Hydra 18, Vorkath 4, a Gargoyle 2), 30 (17), 56 (4)
 * and 1 (12, a hit on one of Scorpia's guardians, which pay almost nothing). With a staff's set spell in hand every
 * one of the 1,631 others paid an attack spell's own base (43 and 44 at Yama for Dark Demonbane, 5 and 6, 42 to 46,
 * 51, 52), six of them beside a thrall's 88 (132): no cast beside the fight is among them.
 *
 * <p>The plugin is built bare and its own {@code bookSplash} is run, with a stand-in client and the engine's read of
 * what is in hand. The booking it leads to needs the whole engine, which isn't built here: where a splash is still
 * booked, the test stops at the attack being noted as seen on that tick.
 */
public class CastThatIsNoAttackTest
{
	private static final int NEVER = Integer.MIN_VALUE;
	private static final int TICK = 212183;
	private static final int TARGET_INDEX = 42844;
	// data/spells.json: Dark Demonbane's autocast value.
	private static final int DARK_DEMONBANE = 55;

	private int autocast;

	private final NPC target = (NPC) Proxy.newProxyInstance(NPC.class.getClassLoader(), new Class<?>[]{NPC.class},
		(proxy, method, args) -> "getIndex".equals(method.getName()) ? (Object) TARGET_INDEX
			: method.getReturnType() == int.class ? (Object) 0 : null);

	private Actor interacting = target;

	private final Player me = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
		(proxy, method, args) -> "getInteracting".equals(method.getName()) ? interacting : null);

	private final Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
		(proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "getTickCount":
					return TICK;
				case "getLocalPlayer":
					return me;
				case "getVarbitValue":
					return (int) args[0] == VarbitID.AUTOCAST_SPELL ? autocast : 0;
				case "getBoostedSkillLevel":
					return 99;
				default:
					return method.getReturnType() == int.class ? (Object) 0 : null;
			}
		});

	private static <T> T bare(Class<T> type) throws Exception
	{
		final Field f = Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		return type.cast(((Unsafe) f.get(null)).allocateInstance(type));
	}

	private static void set(Object o, String name, Object value) throws Exception
	{
		final Field f = o.getClass().getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

	private static Object get(Object o, String name) throws Exception
	{
		final Field f = o.getClass().getDeclaredField(name);
		f.setAccessible(true);
		return f.get(o);
	}

	/** The engine as it reads this weapon and combat option on this tick; {@code clicked} is a spell clicked onto an npc. */
	private CombatCalc holding(int weaponId, String weaponName, AttackStyle style, Spell clicked) throws Exception
	{
		final CombatCalc calc = bare(CombatCalc.class);
		set(calc, "client", client);
		set(calc, "memoStyle", style);
		set(calc, "memoWeaponName", weaponName);
		set(calc, "memoWeaponNameSet", true);
		set(calc, "memoTick", TICK);
		set(calc, "memoLoadout", Loadout.worn(null, null).with(EquipmentInventorySlot.WEAPON, weaponId));
		set(calc, "manualCast", new CombatCalc.ManualCast());
		if (clicked != null)
		{
			calc.recordManualCast(clicked);
		}
		return calc;
	}

	private CombatCalc bow() throws Exception
	{
		return holding(ItemID.TWISTED_BOW, "Twisted bow", new AttackStyle(1, "Rapid", AttackType.RANGED, CombatStyle.RAPID), null);
	}

	private CombatCalc purgingStaff() throws Exception
	{
		autocast = DARK_DEMONBANE;
		return holding(ItemID.PURGING_STAFF, "Purging staff", new AttackStyle(4, "Spell", AttackType.MAGIC, CombatStyle.AUTOCAST), null);
	}

	/** The plugin in a fight with {@link #target}, nothing seen this tick. */
	private PvmPerformancePlugin fighting(CombatCalc calc) throws Exception
	{
		final PvmPerformancePlugin plugin = bare(PvmPerformancePlugin.class);
		set(plugin, "client", client);
		set(plugin, "combatCalc", calc);
		set(plugin, "current", new Fight("Doom of Mokhaiotl", 14707, TARGET_INDEX, 650, 0L, null, 1));
		set(plugin, "lastCastBookedTick", NEVER);
		set(plugin, "attackObservedTick", NEVER);
		set(plugin, "debug", new DebugLog(client, null));
		return plugin;
	}

	/** One tick's experience as the ledger closes it: Magic alone, which is what a splash and a spell beside the fight both pay. */
	private static XpLedger.Award magicAlone(int magic)
	{
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.MAGIC, magic);
		return ledger.close(TICK, 14707, 1.0, null);
	}

	/** Runs the plugin's own bookSplash; whether an attack was then noted as seen on this tick, at the fight's target. */
	private boolean booked(PvmPerformancePlugin plugin, XpLedger.Award award) throws Exception
	{
		final Method m = PvmPerformancePlugin.class.getDeclaredMethod("bookSplash", XpLedger.Award.class, int.class);
		m.setAccessible(true);
		try
		{
			m.invoke(plugin, award, TICK);
		}
		catch (InvocationTargetException e)
		{
			// The engine's figures for the attack: not built here. Anything else is a fault.
			assertTrue(String.valueOf(e.getCause()), e.getCause() instanceof NullPointerException);
			assertEquals("the booking's figures", TICK, get(plugin, "attackObservedTick"));
		}
		if ((int) get(plugin, "attackObservedTick") == NEVER)
		{
			return false;
		}
		assertSame(target, get(plugin, "attackObservedNpc"));
		return true;
	}

	@Test
	public void anAlchemyWithABowInHandBooksNothing() throws Exception
	{
		// High Level Alchemy pays 65 (OSRS Wiki); the Hydra's 18 in the logs are this amount.
		final XpLedger.Award alchemy = magicAlone(65);
		assertNotNull(alchemy);
		assertTrue("read as a cast that dealt nothing", alchemy.splash());
		final PvmPerformancePlugin plugin = fighting(bow());
		assertEquals(false, booked(plugin, alchemy));
		final Fight fight = (Fight) get(plugin, "current");
		assertEquals(0, fight.getAttempts());
		assertEquals(0.0, fight.getSumExpectedAverageHit(), 0.0);
	}

	@Test
	public void theFullEditionsLogSaysWhatItLeftOut() throws Exception
	{
		final PvmPerformancePlugin plugin = fighting(bow());
		assertEquals(false, booked(plugin, magicAlone(65)));
		final java.util.Deque<?> lines = (java.util.Deque<?>) get(get(plugin, "debug"), "recent");
		assertEquals("[" + TICK + "] CAST BESIDE THE FIGHT on " + TICK + ": Magic with no damage and no spell in hand"
			+ " (ranged/rapid (Rapid)): not booked as a splash", lines.getLast());
	}

	@Test
	public void noAmountIsReadForASpellsName() throws Exception
	{
		// The five amounts the logs hold with no spell in hand: none is in the ledger's table, so each makes an award.
		for (int magic : new int[]{69, 65, 56, 30, 1})
		{
			final XpLedger.Award award = magicAlone(magic);
			assertNotNull("Magic +" + magic, award);
			assertEquals("Magic +" + magic, false, booked(fighting(bow()), award));
		}
		// And every other amount up to 300 that the table doesn't take out first, an attack spell's own base among them
		// (43 and 44, Dark Demonbane's): with a bow in hand it is no cast of the bow's, whatever it pays.
		int tried = 0;
		for (int magic = 1; magic <= 300; magic++)
		{
			final XpLedger.Award award = magicAlone(magic);
			if (award != null)
			{
				tried++;
				assertEquals("Magic +" + magic, false, booked(fighting(bow()), award));
			}
		}
		assertTrue(tried + " amounts", tried > 100);
	}

	@Test
	public void spellbookSwapBooksNothingWithoutTheLedgersTable() throws Exception
	{
		// The ledger's table of casts takes Spellbook Swap's 130 out before any award is made (T-024) ...
		assertNull(magicAlone(130));
		// ... and without the table, as for a spell it doesn't list, the weapon in hand says the same.
		final int[] gains = new int[XpLedger.SKILLS.length];
		gains[java.util.Arrays.asList(XpLedger.SKILLS).indexOf(Skill.MAGIC)] = 130;
		final XpLedger.Award swap = new XpLedger.Award(TICK, 14707, gains, 1.0, -1, 0);
		assertTrue(swap.splash());
		assertEquals(false, booked(fighting(bow()), swap));
	}

	@Test
	public void aMeleeWeaponOrAPoweredStaffInHandBooksNothing() throws Exception
	{
		final CombatCalc blade = holding(ItemID.EMBERLIGHT, "Emberlight",
			new AttackStyle(1, "Slash", AttackType.SLASH, CombatStyle.AGGRESSIVE), null);
		assertEquals(false, booked(fighting(blade), magicAlone(65)));
		// A powered staff's own attack pays nothing when it misses, and a set spell left on from another staff is not its.
		autocast = DARK_DEMONBANE;
		final CombatCalc eye = holding(ItemID.EYE_OF_AYAK, "Eye of ayak",
			new AttackStyle(3, "Powered staff", AttackType.MAGIC, CombatStyle.LONGRANGE), null);
		assertEquals(false, booked(fighting(eye), magicAlone(30)));
	}

	@Test
	public void aStaffsSetSpellThatSplashesIsStillBooked() throws Exception
	{
		// Yama, the Purging staff's Dark Demonbane: 43 and 44 with nothing dealt (1,025 in the logs), T-136's case.
		assertEquals(true, booked(fighting(purgingStaff()), magicAlone(44)));
		assertEquals(true, booked(fighting(purgingStaff()), magicAlone(43)));
		// And beside a thrall raised on the same tick (88 and 44: six in the logs).
		assertEquals(true, booked(fighting(purgingStaff()), magicAlone(132)));
	}

	@Test
	public void aSpellClickedOntoTheNpcIsStillBookedWhateverIsHeld() throws Exception
	{
		final CombatCalc clicked = holding(ItemID.TWISTED_BOW, "Twisted bow",
			new AttackStyle(1, "Manual cast", AttackType.MAGIC, CombatStyle.ACCURATE), Spell.ICE_BARRAGE);
		assertEquals(true, booked(fighting(clicked), magicAlone(52)));
		final CombatCalc withTheEye = holding(ItemID.EYE_OF_AYAK, "Eye of ayak",
			new AttackStyle(3, "Powered staff", AttackType.MAGIC, CombatStyle.LONGRANGE), Spell.ICE_BARRAGE);
		assertEquals(true, booked(fighting(withTheEye), magicAlone(52)));
	}

	@Test
	public void theRulesBeforeItStand() throws Exception
	{
		// Experience that came with damage is no splash, staff or not.
		final XpLedger ledger = new XpLedger();
		ledger.add(Skill.MAGIC, 100);
		ledger.add(Skill.HITPOINTS, 37);
		assertEquals(false, booked(fighting(purgingStaff()), ledger.close(TICK, 14707, 1.0, null)));
		// Aimed at something that isn't the fight's target.
		interacting = null;
		assertEquals(false, booked(fighting(purgingStaff()), magicAlone(44)));
		interacting = target;
		// Already booked by the cast's own route on this tick.
		final PvmPerformancePlugin plugin = fighting(purgingStaff());
		set(plugin, "lastCastBookedTick", TICK);
		assertEquals(false, booked(plugin, magicAlone(44)));
	}
}
