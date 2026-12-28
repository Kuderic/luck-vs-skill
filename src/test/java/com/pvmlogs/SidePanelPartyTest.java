package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

/**
 * The party's rows, as the table on the screen has them (T-320; T-125, T-167, T-208 and T-216's rules for who gets one):
 * every sharing member, then the members not running Luck vs Skill as an estimate, or others.
 */
public class SidePanelPartyTest
{
	private static List<String> names(SidePanelParty.Input in)
	{
		return SidePanelParty.party(in).rows.stream().map(r -> r.name).collect(Collectors.toList());
	}

	private static PanelSnapshot.PartyRow row(SidePanelParty.Input in, String name)
	{
		return PartyMeterExamples.row(SidePanelParty.party(in), name);
	}

	@Test
	public void aRowAMemberAndOthersLast()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toa();
		final PanelSnapshot.PartyTab t = SidePanelParty.party(in);
		assertEquals(Arrays.asList("you", "Moss Pike", "Brindle", "others"), names(in));
		assertEquals("Zebak", t.where);
		assertEquals("2:09", t.clock);
		// 3,420 damage and 3,150 expected over his own 215 ticks.
		final PanelSnapshot.PartyRow moss = t.rows.get(1);
		assertEquals("3,420", moss.damage);
		assertEquals("26.5", moss.rateText);
		assertEquals("24.4", moss.expRateText);
		// 7,240 seen of other players less the members' 5,410, over the room's 129 s; nothing expected, no luck.
		final PanelSnapshot.PartyRow others = t.rows.get(3);
		assertEquals("1,830", others.damage);
		assertEquals("14.2", others.rateText);
		assertEquals("", others.expRateText);
		assertTrue(others.luckP < 0);
		// The player in the row's blue; the members their own colours by slot; others grey.
		assertEquals(SidePanelParty.YOU, t.rows.get(0).colour);
		assertEquals(SidePanelParty.COLOURS[0], moss.colour);
		assertEquals(SidePanelParty.COLOURS[1], t.rows.get(2).colour);
		assertEquals(SidePanelParty.OTHERS, others.colour);
		assertTrue(t.rows.get(0).you && !moss.you);
	}

	@Test
	public void theColoursAreNeverTheCostOrBetterColours()
	{
		for (java.awt.Color c : SidePanelParty.COLOURS)
		{
			assertFalse(c.equals(new java.awt.Color(LedgerRows.Colour.COST.rgb)) || c.equals(new java.awt.Color(
				LedgerRows.Colour.BETTER.rgb)) || c.equals(SidePanelParty.YOU));
		}
		assertEquals(7, new HashSet<>(Arrays.asList(SidePanelParty.COLOURS)).size());
	}

	@Test
	public void othersIsNeverNegative()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toa();
		// The client saw less of other players' damage than the members say they dealt (hits on an add it didn't count).
		in.othersDamage = 1_000;
		assertEquals(0, SidePanelParty.others(in.othersDamage, in.members));
		assertEquals(Arrays.asList("you", "Moss Pike", "Brindle"), names(in));
		// The duo: everyone's damage is a member's.
		assertFalse(names(SidePanelPartyExamples.duo()).contains("others"));
	}

	/** T-216 (Eric: "1 member should show the member's discord picture still when they're the only member in party"). */
	@Test
	public void aLoneMemberNotRunningThePluginTakesOthersByNameAndPicture()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toaOneNotSharing();
		in.unshared.set(0, new SidePanelParty.Unshared(23, "Old Tam", SidePanelPartyExamples.picture(9, 'O')));
		assertEquals(Arrays.asList("you", "Moss Pike", "Brindle", "Old Tam"), names(in));
		final PanelSnapshot.PartyRow tam = row(in, "Old Tam");
		assertEquals("~1,830", tam.damage);
		assertEquals("~14.2", tam.rateText);
		assertNotNull(tam.avatar);
		// A colour of his own, that no sharing member has, not the others' grey.
		assertEquals(SidePanelParty.COLOURS[2], tam.colour);
	}

	/** T-208 (Eric: "the 2 players in my party should be grouped as part of the '2 members' damage"). */
	@Test
	public void twoOrMoreNotRunningThePluginAreOneRow()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.trioTwoNotSharing();
		assertEquals(Arrays.asList("you", "2 members"), names(in));
		assertEquals("~27.4k", row(in, "2 members").damage);
		assertNull(row(in, "2 members").avatar);
		assertEquals(SidePanelParty.OTHERS, row(in, "2 members").colour);
	}

	@Test
	public void aMemberWhoStartsSharingMovesFromTheEstimateToAFullRow()
	{
		final List<SidePanelParty.Unshared> party = Arrays.asList(new SidePanelParty.Unshared(1, "Me", null),
			new SidePanelParty.Unshared(81, "Moss Pike", null), new SidePanelParty.Unshared(82, "Brindle", null));
		// You (and the loopback's echo, which has your id) are never an estimate.
		assertEquals(Arrays.asList(81L, 82L), ids(SidePanelParty.unshared(party, 1, Collections.<Long>emptySet())));
		final List<SidePanelParty.Unshared> left = SidePanelParty.unshared(party, 1, new HashSet<>(Arrays.asList(81L)));
		assertEquals(Collections.singletonList(82L), ids(left));

		final SidePanelParty.Input in = SidePanelPartyExamples.trioTwoNotSharing();
		in.unshared.clear();
		in.unshared.addAll(left);
		in.members.add(SidePanelPartyExamples.member(81, "Moss Pike", false, 0, SidePanelPartyExamples.figures("Nex",
			true, 9_100, 9_000, 420, 0.5, 0, 0.9, 20), 420));
		assertEquals(Arrays.asList("you", "Moss Pike", "Brindle"), names(in));
		assertEquals("9,100", row(in, "Moss Pike").damage);
		assertEquals("~18.3k", row(in, "Brindle").damage);
	}

	private static List<Long> ids(List<SidePanelParty.Unshared> members)
	{
		return members.stream().map(m -> m.id).collect(Collectors.toList());
	}

	@Test
	public void othersSplatsAddUp()
	{
		final Fight f = new Fight("Yama", NpcIds.GOBLIN, 1, 900, 0L, null, 0);
		f.recordOthersDamage(30);
		f.recordOthersDamage(12);
		f.recordOthersDamage(0);
		f.recordOthersDamage(25);
		assertEquals(67, f.getOthersDamage());
	}

	/** T-130 review: a member coming or going as the list is read: no members this time, never an exception. */
	@Test
	public void aListThatChangesWhileItIsReadIsNull()
	{
		final List<String> members = new java.util.ArrayList<>(Arrays.asList("a", "b"));
		assertEquals(members, PvmPerformancePanel.copy(members));
		assertNull(PvmPerformancePanel.copy(new java.util.ArrayList<String>(members)
		{
			@Override
			public java.util.Iterator<String> iterator()
			{
				final java.util.Iterator<String> i = super.iterator();
				add("c");
				return i;
			}
		}));
	}

	/** Names are the party's, shown and never written: nothing that saves or exports reads the board or the table. */
	@Test
	public void namesAreNeverSaved() throws IOException
	{
		final Path src = Paths.get("src/main/java/com/pvmlogs");
		for (String file : new String[]{"SidePanelParty.java", "PartyOverlay.java"})
		{
			final String s = new String(Files.readAllBytes(src.resolve(file)), StandardCharsets.UTF_8);
			for (String writes : new String[]{"Filepath", "java.io.", "java.nio.file", "toJson", "saveHistory", "csv",
				"ConfigManager", "setConfiguration"})
			{
				assertFalse(file + " " + writes, s.contains(writes));
			}
		}
		// What the history and the CSV are written from never sees a party name.
		for (String file : new String[]{"Fight.java", "Encounter.java"})
		{
			final String s = new String(Files.readAllBytes(src.resolve(file)), StandardCharsets.UTF_8);
			assertFalse(file, s.contains("PartyBoard") || s.contains("SidePanelParty") || s.contains("PartyMember")
				|| s.contains("getMemberById"));
		}
	}
}
