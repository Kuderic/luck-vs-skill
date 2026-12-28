package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

/** T-318's trial: the party's lines on the screen. */
public class PartyMeterTest
{
	private static List<String> text(PanelSnapshot.PartyTab tab)
	{
		return LoadoutOverlay.party(tab).stream().map(r -> r.left + "|" + r.right).collect(Collectors.toList());
	}

	@Test
	public void aLineForYouAndEachSharingMember()
	{
		final List<String> lines = text(SidePanelParty.party(PartyMeterExamples.maidenFive()).view(0));
		assertEquals("Party (boss)|dps / exp", lines.get(0));
		// Four share, one on an older version; Wren doesn't, so has no line.
		assertEquals(lines.toString(), 5, lines.size());
		assertTrue(lines.toString(), lines.stream().noneMatch(l -> l.startsWith("Wren") || l.startsWith("other")));
		assertTrue(lines.toString(), lines.stream().anyMatch(l -> l.startsWith("Moss Pike|~")));
		assertTrue(lines.toString(), lines.contains("Brindle|12.9 / 13.3"));
	}

	@Test
	public void mostDpsFirst()
	{
		// Moss Pike's whole-room damage is more than yours on the boss alone, but his DPS is less.
		final List<String> lines = text(SidePanelParty.party(PartyMeterExamples.maidenFive()).view(0));
		assertTrue(lines.toString(), lines.get(1).startsWith("Brindle") && lines.get(2).startsWith("you")
			&& lines.get(3).startsWith("Moss Pike") && lines.get(4).startsWith("Corvane Ashe"));
	}

	@Test
	public void nothingWithNoOneSharing()
	{
		final SidePanelParty.Input in = PartyMeterExamples.maidenFive();
		in.members.removeIf(m -> !m.you);
		assertTrue(text(SidePanelParty.party(in).view(0)).isEmpty());
		in.scope = null;
		assertTrue(text(SidePanelParty.party(in)).isEmpty());
		assertTrue(text(null).isEmpty());
	}

	@Test
	public void theHeadingNamesTheSwitchsSide()
	{
		final PanelSnapshot.PartyTab t = SidePanelParty.party(PartyMeterExamples.yamaDuo());
		assertEquals("Party (adds)|dps / exp", text(t.view(1)).get(0));
		assertEquals("Party (all)|dps / exp", text(t.view(2)).get(0));
		final SidePanelParty.Input noAdds = PartyMeterExamples.yamaDuo();
		noAdds.split = null;
		assertEquals("Party|dps / exp", text(SidePanelParty.party(noAdds).view(0)).get(0));
	}
}
