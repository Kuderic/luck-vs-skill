package com.pvmlogs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;
import org.junit.After;
import org.junit.Test;

/**
 * T-357 (Eric, 2026-12-31: "clicking party member to see their weapon rows"): a click on a member in the side panel's
 * party table shows their weapons in the Damage card, from the attack rows their update has always carried.
 */
public class PartyMemberRowsTest
{
	static final String BRINDLE = "Brindle";
	static final String MOSS = "Moss Pike";

	@After
	public void asBefore()
	{
		SidePanelFight.target = 2;
		SidePanelFight.Rows.open.clear();
	}

	/** One attack row of a member's update. */
	static LuckVsSkillUpdate.Row row(int item, Spell spell, boolean special, int attacks, int damage, double expected)
	{
		final LuckVsSkillUpdate.Row r = new LuckVsSkillUpdate.Row();
		r.i = item;
		r.s = spell == null ? 0 : spell.getVarbitValue();
		r.x = special;
		r.a = attacks;
		r.l = attacks;
		r.d = damage;
		r.e = expected;
		return r;
	}

	/** A yours-and-theirs room at Yama, the members' figures as their clients send them. */
	static final class Room extends PvmPerformancePlugin
	{
		Encounter room = SidePanelTargetExamples.yama().room;
		final PartyBoard board = new PartyBoard();
		final PvmPerformancePanel shown;

		Room()
		{
			health = new TargetHealth();
			combatCalc = new CombatCalc(null, null, null, null, null, null, null, null, null, null);
			combatCalc.itemName = id -> id == ItemID.TWISTED_BOW ? "Twisted bow" : id == ItemID.PURGING_STAFF
				? "Purging staff" : id == ItemID.EMBERLIGHT ? "Emberlight" : id == ItemID.DRAGON_CLAWS ? "Dragon claws"
				: "Item " + id;
			shown = new PvmPerformancePanel(this, new PvmPerformanceConfig()
			{
			}, null);
		}

		@Override
		PartyBoard getPartyBoard()
		{
			return board;
		}

		/** A member seen at the fight sends these rows; {@code split} for a version that sends the boss and the adds apart. */
		void sends(long id, String name, int other, boolean split, LuckVsSkillUpdate.Row... rows)
		{
			double[] all = {0, other, 0, 200, 200, 0.5, 0};
			for (LuckVsSkillUpdate.Row r : rows)
			{
				all[0] += r.d;
				all[2] += r.e;
			}
			final LuckVsSkillUpdate u = new LuckVsSkillUpdate().part(all);
			u.r = room.getName();
			u.rs = room.getStartMillis();
			u.w = rows.length == 0 ? null : Arrays.asList(rows);
			if (split)
			{
				u.b = new double[]{all[0] - 100, other, all[2] - 100, 180, 180, 0.5, 0};
				u.ad = new double[]{100, 0, 100, 20, 20, 0.5, 0};
			}
			partySeen.seen(room, id);
			board.accept(id, u, name, room.getStartMillis() + 5_000);
		}

		/** Brindle: a bow, a barrage, a special, and a thrall's or a burn's damage. */
		Room brindle()
		{
			sends(11, BRINDLE, 96, true, row(ItemID.TWISTED_BOW, null, false, 40, 1_204, 1_050.4),
				row(ItemID.PURGING_STAFF, Spell.ICE_BARRAGE, false, 1, 180, 121),
				row(ItemID.DRAGON_CLAWS, null, true, 2, 100, 84.6));
			return this;
		}

		/** The panel after the next update. */
		SidePanelFight update()
		{
			final PanelSnapshot s = new PanelSnapshot(SidePanelModel.fight(SidePanelTargetExamples.input(
				SidePanelTargetExamples.yama())));
			s.fight.party = PvmPerformancePanel.table(shown.readParty(room.getFights().get(0), room), -1);
			shown.apply(s);
			SidePanelProbe.layout(shown.fightTab);
			return shown.fightTab;
		}
	}

	/** The party's table in the tab: the part after the fight's card. */
	static Component table(SidePanelFight tab)
	{
		return tab.getComponent(1);
	}

	private static MouseEvent at(SidePanelFight tab, int id, String name)
	{
		final List<PanelSnapshot.PartyRow> rows = SidePanelFight.party(tab.last);
		int i = 0;
		while (!rows.get(i).name.equals(name))
		{
			i++;
		}
		final int h = SidePanelStyle.Type.SMALL.metrics.getHeight() + 4;
		return new MouseEvent(table(tab), id, 0, 0, 40, (i + 1) * h + h / 2, 1, false);
	}

	/** The mouse onto a member's row: whether there's a hand over it. */
	static boolean hand(SidePanelFight tab, String name)
	{
		for (MouseMotionListener l : table(tab).getMouseMotionListeners())
		{
			l.mouseMoved(at(tab, MouseEvent.MOUSE_MOVED, name));
		}
		return table(tab).getCursor().getType() == Cursor.HAND_CURSOR;
	}

	static void click(SidePanelFight tab, String name)
	{
		final MouseEvent e = at(tab, MouseEvent.MOUSE_CLICKED, name);
		for (MouseListener l : table(tab).getMouseListeners())
		{
			l.mouseClicked(e);
		}
		SidePanelProbe.layout(tab);
	}

	/** The Damage card's rows as {@code name|line|damage|share}. */
	private static List<String> rows(SidePanelFight tab)
	{
		return tab.rows.list.stream().map(s -> s.name + "|" + s.sub + "|" + s.damage + "|" + s.share)
			.collect(Collectors.toList());
	}

	private static int[] pixels(SidePanelFight tab)
	{
		final BufferedImage img = SidePanelProbe.draw(tab, 1);
		return img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
	}

	private static final List<String> BRINDLES = Arrays.asList("Twisted bow|exp 1,050 · 40 attacks|1,204|76%",
		"Ice Barrage|exp 121 · 1 attack|180|11%", "Dragon claws (spec)|exp 85 · 2 specs|100|6%",
		"Other damage|no luck either way|96|6%");

	@Test
	public void aClickOnAMemberShowsTheirRows()
	{
		final SidePanelFight tab = new Room().brindle().update();
		final List<String> yours = rows(tab);
		final int[] before = pixels(tab);
		assertEquals("Damage", tab.damage.title);
		assertTrue(hand(tab, BRINDLE));
		click(tab, BRINDLE);
		assertEquals(BRINDLES, rows(tab));
		assertEquals(BRINDLE, tab.damage.title);
		assertEquals("1,580 · exp 1,352", tab.damage.hint);
		// Drawn, and the head whole. (A line can be cut in a wide font, so not asked here.)
		final List<String> drawn = SidePanelProbe.drawn(tab);
		assertTrue(drawn.toString(), drawn.containsAll(Arrays.asList(BRINDLE, "1,580 · exp 1,352", "Twisted bow",
			"exp 85 · 2 specs", "Other damage")));
		// Grey, a spell in magic's colour under its own sprite, and what isn't an attack darker.
		assertEquals(Arrays.asList(SidePanelStyle.SECONDARY, SidePanelStyle.MAGIC, SidePanelStyle.SECONDARY,
			SidePanelStyle.UNSCORED), tab.rows.list.stream().map(s -> s.colour).collect(Collectors.toList()));
		assertEquals(Arrays.asList(ItemID.TWISTED_BOW, -2 - SidePanelIcons.spellSprite(Spell.ICE_BARRAGE),
			ItemID.DRAGON_CLAWS, Integer.MIN_VALUE), tab.rows.list.stream().map(SidePanelFight.Rows::key)
			.collect(Collectors.toList()));
		// Again: yours, to the pixel once the mouse has left.
		click(tab, BRINDLE);
		assertEquals(yours, rows(tab));
		leave(tab);
		assertArrayEquals(before, pixels(tab));
		// And by your own row.
		click(tab, BRINDLE);
		assertTrue(hand(tab, SidePanelParty.YOU_NAME));
		click(tab, SidePanelParty.YOU_NAME);
		assertEquals(yours, rows(tab));
		assertEquals("Damage", tab.damage.title);
		// Yours is what's on show, so there's nothing there to click.
		assertEquals(false, hand(tab, SidePanelParty.YOU_NAME));
		leave(tab);
		assertArrayEquals(before, pixels(tab));
	}

	private static void leave(SidePanelFight tab)
	{
		for (MouseListener l : table(tab).getMouseListeners())
		{
			l.mouseExited(at(tab, MouseEvent.MOUSE_EXITED, BRINDLE));
		}
	}

	@Test
	public void theRowUnderTheMouseIsLighter()
	{
		final SidePanelFight tab = new Room().brindle().update();
		final BufferedImage without = SidePanelProbe.draw((javax.swing.JComponent) table(tab), 1);
		hand(tab, BRINDLE);
		final BufferedImage with = SidePanelProbe.draw((javax.swing.JComponent) table(tab), 1);
		final int h = SidePanelStyle.Type.SMALL.metrics.getHeight() + 4;
		final int y = at(tab, MouseEvent.MOUSE_MOVED, BRINDLE).getY() / h * h;
		for (int i = 0; i < without.getHeight(); i++)
		{
			final int a = new Color(without.getRGB(200, i)).getRed();
			final int b = new Color(with.getRGB(200, i)).getRed();
			assertEquals("line " + i, i >= y && i < y + h - 1, b > a);
		}
	}

	@Test
	public void oneMemberAtATime()
	{
		final Room r = new Room().brindle();
		r.sends(12, MOSS, 0, true, row(ItemID.EMBERLIGHT, null, false, 30, 900, 950));
		final SidePanelFight tab = r.update();
		click(tab, BRINDLE);
		click(tab, MOSS);
		assertEquals(MOSS, tab.damage.title);
		assertEquals(Collections.singletonList("Emberlight|exp 950 · 30 attacks|900|100%"), rows(tab));
	}

	/** An older version's member may send no rows; one not running the plugin has an estimate; and others are nobody. */
	@Test
	public void aMemberWithoutRowsCantBeChosen()
	{
		final Room r = new Room().brindle();
		r.sends(12, MOSS, 700, true);
		final SidePanelParty.Input in = r.shown.readParty(r.room.getFights().get(0), r.room);
		in.unshared.add(new SidePanelParty.Unshared(13, "Wren", null));
		in.inFight = null;
		in.othersDamage = 9_000;
		in.split[0] = 8_000;
		final SidePanelFight tab = r.update();
		final PanelSnapshot s = new PanelSnapshot(tab.last);
		for (boolean wren : new boolean[]{true, false})
		{
			if (!wren)
			{
				in.members.clear();
				in.members.addAll(r.shown.readParty(r.room.getFights().get(0), r.room).members);
				in.unshared.clear();
				in.stood = null;
				in.othersDamage = 9_000;
			}
			s.fight.party = PvmPerformancePanel.table(in, -1);
			r.shown.apply(s);
			SidePanelProbe.layout(tab);
			final List<String> yours = rows(tab);
			for (String name : new String[]{MOSS, wren ? "Wren" : "others", SidePanelParty.YOU_NAME})
			{
				assertEquals(name, false, hand(tab, name));
				click(tab, name);
				assertNull(tab.member);
				assertEquals(yours, rows(tab));
			}
			assertTrue(hand(tab, BRINDLE));
		}
		// An empty list is no rows either.
		final LuckVsSkillUpdate none = new LuckVsSkillUpdate();
		none.w = Collections.emptyList();
		assertNull(r.shown.theirs(none));
	}

	/** On one side of the switch the rows are still the room's, and the card says so; on all of it there's nothing to say. */
	@Test
	public void onTheBossAndTheAddsTheCardSaysTheRowsAreTheRooms()
	{
		final String words = SidePanelStyle.w("theirs");
		final Room r = new Room().brindle();
		for (int side = 0; side < 3; side++)
		{
			SidePanelFight.target = side;
			final SidePanelFight tab = r.update();
			assertNull(tab.member);
			assertTrue(!SidePanelProbe.drawn(tab).contains(words));
			click(tab, BRINDLE);
			assertEquals(BRINDLES, rows(tab));
			assertEquals(side < 2, SidePanelProbe.drawn(tab).contains(words));
			click(tab, BRINDLE);
		}
		// The switch keeps the choice.
		SidePanelFight.target = 2;
		final SidePanelFight tab = r.update();
		click(tab, BRINDLE);
		tab.pick(0);
		assertEquals(BRINDLE, tab.damage.title);
		assertEquals(BRINDLES, rows(tab));
	}

	@Test
	public void theChoiceLastsThroughUpdatesAndTheEnd()
	{
		final Room r = new Room().brindle();
		click(r.update(), BRINDLE);
		r.sends(11, BRINDLE, 0, true, row(ItemID.TWISTED_BOW, null, false, 41, 1_250, 1_076));
		final SidePanelFight tab = r.update();
		assertEquals(BRINDLE, tab.damage.title);
		assertEquals(Collections.singletonList("Twisted bow|exp 1,076 · 41 attacks|1,250|100%"), rows(tab));
		// They leave the party with the fight's card still up: their row stays, and so do these.
		r.board.part(11);
		assertEquals(BRINDLE, r.update().damage.title);
	}

	@Test
	public void theChoiceEndsWithTheirRowAndAtTheNextFight()
	{
		final Room r = new Room().brindle();
		final SidePanelFight tab = r.update();
		click(tab, BRINDLE);
		// No table: before the next fight's first attack.
		final PanelSnapshot s = new PanelSnapshot(tab.last);
		final PanelSnapshot.PartyTab party = s.fight.party;
		s.fight.party = null;
		r.shown.apply(s);
		assertNull(tab.member);
		s.fight.party = party;
		r.shown.apply(s);
		SidePanelProbe.layout(tab);
		assertEquals("Damage", tab.damage.title);
		// The next fight with them in its first table already.
		click(tab, BRINDLE);
		assertEquals(BRINDLE, tab.damage.title);
		final Encounter next = new Encounter(r.room.getName(), null, r.room.getStartMillis() + 60_000);
		r.room.getFights().forEach(next::add);
		r.room = next;
		r.brindle();
		assertEquals("Damage", r.update().damage.title);
		assertTrue(hand(tab, BRINDLE));
	}

	/** Their rows don't open, one of a weapon you have open among them; yours is still open when it's back. */
	@Test
	public void theirRowsDontOpen()
	{
		final Room r = new Room();
		r.sends(11, BRINDLE, 40, true, row(ItemID.PURGING_STAFF, null, true, 2, 60, 50));
		final SidePanelFight tab = r.update();
		int spec = 0;
		while (!tab.rows.list.get(spec).name.equals("Purging staff (spec)"))
		{
			spec++;
		}
		WeaponRowOpensTest.click(tab.rows, tab.rows.top(spec) + 9);
		tab.rows.hover(-1);
		final int[] open = pixels(tab);
		click(tab, BRINDLE);
		assertEquals("Purging staff (spec)", tab.rows.list.get(0).name);
		SidePanelProbe.draw(tab, 1);
		assertEquals(tab.rows.top(1) - tab.rows.top(0), SidePanelFight.Rows.rowHeight() + SidePanelStyle.ROW_GAP);
		WeaponRowOpensTest.move(tab.rows, tab.rows.top(0) + 9);
		assertNotEquals(Cursor.HAND_CURSOR, tab.rows.getCursor().getType());
		WeaponRowOpensTest.click(tab.rows, tab.rows.top(0) + 9);
		assertTrue(SidePanelFight.Rows.open.contains("Purging staff (spec)"));
		click(tab, BRINDLE);
		leave(tab);
		assertArrayEquals(open, pixels(tab));
	}

	/** Eight rows and more: the sender's own sum of the smallest, which has no weapon. */
	@Test
	public void theRestOfManyWeaponsIsOtherAttacks()
	{
		final LuckVsSkillUpdate u = new LuckVsSkillUpdate();
		u.d = 100;
		u.e = 90;
		u.w = Collections.singletonList(row(-1, null, false, 7, 100, 90));
		final PanelSnapshot.Source s = new Room().shown.theirs(u).rows.get(0);
		assertEquals("Other attacks|exp 90 · 7 attacks", s.name + "|" + s.sub);
	}
}
