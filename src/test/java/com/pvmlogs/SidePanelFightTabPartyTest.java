package com.pvmlogs;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * T-176 (Eric, 2026-11-05: "rework the party tab to just be part of the fight tab and remove the party tab"): solo, the
 * Fight tab is exactly as before; in a party, the Party section sits between the title and your panels, and saved folds
 * carry under the Party tab's ids. T-205 (Eric, 22:01: "Party and party damage over time should match the way damage is
 * handled bundled into one. Also open party by default"): one Party section, its Timeline inside, open by default.
 */
public class SidePanelFightTabPartyTest
{
	private static List<String> sections(Container c)
	{
		final List<String> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (k instanceof SidePanelFold)
			{
				out.add(((SidePanelFold) k).id());
			}
			if (k instanceof Container)
			{
				out.addAll(sections((Container) k));
			}
		}
		return out;
	}

	@Test
	public void soloTheFightTabBuildsAsBefore()
	{
		// The same kill on a Fight tab that never had a party, and on one out of a party (an empty party read).
		final SidePanelFight alone = SidePanelProbe.panel(SidePanelExamples.dead()).fightTab();
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelModel.fight(SidePanelExamples.dead()), null, SidePanelParty.party(
			new SidePanelParty.Input())));
		assertEquals("", p.partySection().placement());
		assertEquals(sections(alone), sections(p.fightTab()));
		assertEquals(alone.getComponentCount(), p.fightTab().getComponentCount());
		assertFalse(sections(p.fightTab()).contains(SidePanelPartySection.PARTY));
		// Nothing reserved: the party's blocks aren't in the tab at all.
		assertNull(p.partySection().top().getParent());
	}

	@Test
	public void inAPartyThePartySitsBetweenTheTitleAndYourPanels()
	{
		final SidePanelParty.Input in = SidePanelPartyExamples.toaYouAndBrindle();
		final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
		p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
		final List<String> ids = sections(p.fightTab());
		assertEquals("|party", p.partySection().placement());
		assertTrue(ids.toString(), ids.indexOf(SidePanelPartySection.PARTY) < ids.indexOf("damage"));
		assertFalse(ids.toString(), ids.contains(SidePanelPartySection.PARTY_CHART));
		// Your own panels below, as solo: their sections after the party's are the solo tab's, in its order.
		final SidePanelFight solo = SidePanelProbe.panel(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in)), false,
			false).fightTab();
		assertEquals(sections(solo), ids.subList(1, ids.size()));
	}

	@Test
	public void partyOpensByDefault()
	{
		// A fresh profile: open, Celebrations on or off.
		for (boolean celebrations : new boolean[]{true, false})
		{
			final SidePanelParty.Input in = SidePanelPartyExamples.toaYouAndBrindle();
			final PvmPerformancePanel p = new PvmPerformancePanel(null, null, null, null);
			p.apply(new PanelSnapshot(SidePanelPartyMemberViewTest.yours(in), null, SidePanelParty.party(in)));
			final SidePanelFold party = SidePanelProbe.find(p.partySection().top(), SidePanelFold.class);
			assertEquals(SidePanelPartySection.PARTY, party.id());
			assertFalse("open", party.isFolded());
			// Folded, it stays folded through a rebuild in new text settings.
			party.toggle();
			p.setText(true, false);
			try
			{
				assertTrue(SidePanelProbe.find(p.partySection().top(), SidePanelFold.class).isFolded());
			}
			finally
			{
				p.setText(false, false);
			}
		}
	}

	@Test
	public void aProfileThatSavedPartyFoldedOpensItOnce()
	{
		// T-188 to T-204 kept Party open only under party.opened: absent, it read folded. T-205 reads "party", which a
		// build before T-188 saved as folded here: opened once on this build, then remembered.
		final SidePanelFold.MemoryFolds stored = new SidePanelFold.MemoryFolds();
		stored.setFolded(SidePanelPartySection.PARTY, true);
		PvmPerformancePanel.reopenOnce(stored);
		assertFalse(stored.isFolded(SidePanelPartySection.PARTY));
		assertTrue(stored.isFolded(PvmPerformancePanel.PARTY_REOPENED));
		// Folded again by hand: the next start leaves it folded.
		stored.setFolded(SidePanelPartySection.PARTY, true);
		PvmPerformancePanel.reopenOnce(stored);
		assertTrue(stored.isFolded(SidePanelPartySection.PARTY));
		// Damage's own once is a key of its own.
		assertTrue(stored.isFolded(PvmPerformancePanel.DAMAGE_REOPENED));
	}

	private static <T> List<T> all(Container c, Class<T> type)
	{
		final List<T> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (type.isInstance(k))
			{
				out.add(type.cast(k));
			}
			if (k instanceof Container)
			{
				out.addAll(all((Container) k, type));
			}
		}
		return out;
	}

}
