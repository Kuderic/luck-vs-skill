package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

/**
 * T-209: which party members were in the fight. Eric, 2026-11-10, after a duo Yama kill in a party of three: the meter
 * split "others" between both members not running Luck vs Skill, though one wasn't there. The names here are made up,
 * as in {@link SidePanelPartyExamples}; no party member's name goes in the repo.
 */
public class PartySeenTest
{
	private static final long YOU = 1;
	private static final long MOSS = 81;
	private static final long BRINDLE = 82;

	private static Map<String, Long> party()
	{
		final Map<Long, String> names = new HashMap<>();
		names.put(YOU, "Me Myself");
		names.put(MOSS, "Moss Pike");
		names.put(BRINDLE, "Brindle");
		return PartySeen.byKey(names, YOU);
	}

	@Test
	public void namesMatchAsJagexWritesThem()
	{
		final Map<String, Long> party = party();
		// You aren't among the members looked for.
		assertNull(party.get(PartySeen.key("Me Myself")));
		// The scene's name as the client gives it: a non-breaking space, any case, colour tags.
		assertEquals(Long.valueOf(MOSS), party.get(PartySeen.key("Moss Pike")));
		assertEquals(Long.valueOf(MOSS), party.get(PartySeen.key("moss pike")));
		assertEquals(Long.valueOf(MOSS), party.get(PartySeen.key("<col=ffffff>Moss Pike</col>")));
		assertEquals(Long.valueOf(BRINDLE), party.get(PartySeen.key("BRINDLE")));
		assertNull(party.get(PartySeen.key("Moss Pikes")));
		assertNull(PartySeen.key(null));
		assertNull(PartySeen.key(""));
	}

	@Test
	public void inAnInstanceAnywhereInTheOpenWorldNearTheTarget()
	{
		assertTrue(PartySeen.inReach(true, 60, -40, 0, 0));
		assertTrue(PartySeen.inReach(false, PartySeen.OPEN_WORLD_TILES, -3, 0, 0));
		assertFalse(PartySeen.inReach(false, PartySeen.OPEN_WORLD_TILES + 1, 0, 0, 0));
		assertFalse("another floor", PartySeen.inReach(false, 2, 2, 1, 0));
	}

	@Test
	public void aMemberInTheSceneCountsOneNotSeenDoesnt()
	{
		final PartySeen seen = new PartySeen();
		final Encounter yama = new Encounter("Yama", null, 1_000L);
		// Not fought in a party: unknown, not "nobody".
		assertNull(seen.inFight(yama));
		seen.looked(yama);
		assertEquals(Collections.emptySet(), seen.inFight(yama));
		seen.seen(yama, MOSS);
		seen.seen(yama, MOSS);
		assertEquals(Collections.singleton(MOSS), seen.inFight(yama));
		// Another room's fight is its own.
		assertNull(seen.inFight(new Encounter("Yama", null, 90_000L)));
	}

	/**
	 * T-327: a member's own update for a room of this name was a second proof, and no proof: a room's name is its boss's.
	 * A sharing member has a row only when seen at the fight, as one who doesn't share is counted only then. Their
	 * updates are still matched to the room, for the log's count of members on the same boss somewhere else.
	 */
	@Test
	public void sharingForARoomOfTheSameNameIsNoProof()
	{
		final PartySeen seen = new PartySeen();
		final Encounter doom = new Encounter("Doom of Mokhaiotl", null, 1_000L);
		// Not looked at yet (the room's first tick hasn't come): no row.
		assertFalse(PartySeen.hasRow(false, seen.inFight(doom), BRINDLE));
		seen.looked(doom);
		// Brindle's update for a Doom of Mokhaiotl, since this room began: theirs, in their own instance.
		seen.shared(BRINDLE, "Doom of Mokhaiotl", 5_000L);
		// An update for another room, or from before this one began, isn't even that.
		seen.shared(MOSS, "Vardorvis", 5_000L);
		seen.shared(MOSS, "Doom of Mokhaiotl", 500L);
		seen.matchShared(doom, 6_000L);
		assertEquals(Collections.emptySet(), seen.inFight(doom));
		assertFalse(PartySeen.hasRow(false, seen.inFight(doom), BRINDLE));
		assertEquals(1, seen.elsewhere(doom));
		// Moss Pike is here; that says nothing of Brindle.
		seen.seen(doom, MOSS);
		assertTrue(PartySeen.hasRow(false, seen.inFight(doom), MOSS));
		assertFalse(PartySeen.hasRow(false, seen.inFight(doom), BRINDLE));
		assertEquals(1, seen.elsewhere(doom));
		// Seen once is in the fight for the room, and no longer counted as elsewhere.
		seen.seen(doom, BRINDLE);
		assertTrue(PartySeen.hasRow(false, seen.inFight(doom), BRINDLE));
		assertEquals(new HashSet<>(Arrays.asList(BRINDLE, MOSS)), seen.inFight(doom));
		assertEquals(0, seen.elsewhere(doom));
		// The dev loopback's echo of your own figures has no player in the scene, and keeps its row.
		assertTrue(PartySeen.hasRow(true, null, YOU));
		assertTrue(PartySeen.hasRow(true, Collections.<Long>emptySet(), YOU));
	}

	/** T-327: the card reads "party" with a member at the fight, not for being in a party. */
	@Test
	public void aFightIsThePartysOnlyWithAMemberAtIt()
	{
		assertFalse("not looked at", PvmPerformancePlugin.partyWith(false, null));
		assertFalse("in a party, nobody here", PvmPerformancePlugin.partyWith(false, Collections.<Long>emptySet()));
		assertTrue(PvmPerformancePlugin.partyWith(false, Collections.singleton(MOSS)));
		assertTrue("the dev loopback", PvmPerformancePlugin.partyWith(true, Collections.<Long>emptySet()));
	}

	@Test
	public void othersIsSplitOnlyBetweenThoseInTheFight()
	{
		// The trio: two members not running Luck vs Skill. Only Moss Pike was in the fight.
		final SidePanelParty.Input in = SidePanelPartyExamples.trioTwoNotSharing();
		in.inFight = Collections.singleton(MOSS);
		final PanelSnapshot.PartyTab t = SidePanelParty.party(in);
		// One member: the estimate row is theirs, by name (T-216); Brindle is set apart, out of it.
		final List<String> names = new ArrayList<>();
		for (PanelSnapshot.PartyRow r : t.rows)
		{
			names.add(r.name);
		}
		assertTrue(names.toString(), names.contains("Moss Pike"));
		assertFalse(names.contains("2 members"));
		assertFalse(names.contains("Brindle"));
		final PanelSnapshot.PartyRow group = t.rows.get(t.rows.size() - 1);
		assertTrue(group.tip, group.tip.contains("Moss Pike"));
		assertFalse(group.tip, group.tip.contains("Brindle"));
		assertEquals("not in this fight: 1", t.away);
		assertTrue(t.awayTip.contains("Brindle"));
		// For T-208's rows.
		assertSame(in.inFight, t.inFight);
		// Both in it: one combined row.
		in.inFight = new HashSet<>(Arrays.asList(MOSS, BRINDLE));
		assertTrue(SidePanelParty.party(in).rows.stream().anyMatch(r -> r.name.equals("2 members")));
		assertEquals(null, SidePanelParty.party(in).away);
		// Not known (no fight in a party): as before, every member who hasn't shared.
		in.inFight = null;
		assertTrue(SidePanelParty.party(in).rows.stream().anyMatch(r -> r.name.equals("2 members")));
		// Neither in it: others stays others, no one's; both set apart.
		in.inFight = Collections.emptySet();
		final PanelSnapshot.PartyTab neither = SidePanelParty.party(in);
		assertEquals("others", neither.rows.get(neither.rows.size() - 1).name);
		assertEquals("not in this fight: 2", neither.away);
	}

	private static PanelSnapshot.PartyRow rowById(PanelSnapshot.PartyTab t, long id)
	{
		for (PanelSnapshot.PartyRow r : t.rows)
		{
			if (r.id == id)
			{
				return r;
			}
		}
		throw new AssertionError("no row " + id);
	}

	@Test
	public void theLogLineHasCountsNeverNames()
	{
		final String line = PartySeen.line("Yama", 1, 2, 1);
		assertEquals("PARTY SEEN Yama: 1 of 2 members seen at the fight; 1 more shared for a room of this name and were "
			+ "not seen: not in it", line);
		for (String name : party().keySet())
		{
			assertFalse(line.toLowerCase(java.util.Locale.ENGLISH).contains(name));
		}
		// Only ids are kept with the room.
		final PartySeen seen = new PartySeen();
		final Encounter yama = new Encounter("Yama", null, 1_000L);
		seen.seen(yama, MOSS);
		final Set<Long> ids = seen.inFight(yama);
		assertEquals(Collections.singleton(MOSS), ids);
	}

	@Test
	public void theDevEchoIsOffUnlessAskedFor()
	{
		assertFalse(PartyShare.echoAsked(null));
		assertFalse(PartyShare.echoAsked(""));
		assertFalse(PartyShare.echoAsked("false"));
		assertFalse(PartyShare.echoAsked("0"));
		assertTrue(PartyShare.echoAsked("true"));
		assertTrue(PartyShare.echoAsked(" TRUE "));
		assertTrue(PartyShare.echoAsked("1"));
		assertEquals("LUCKVSSKILL_PARTY_ECHO", PartyShare.ECHO_ENV);
		// And the property it sets is still never on for a hub build.
		assertFalse(PartyShare.echoEnabled("true", "release 1.0.0"));
	}
}
