package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import org.junit.Test;

/**
 * T-247: edition D reads the party update the full plugin ({@code master}) sends, and sends one it reads. The message's
 * shape is unchanged ({@link LuckVsSkillUpdate#VERSION} 1, the same fields), so the two read each other; slim leaves
 * the figures it no longer works out (Skill, uptime, the setup, damage taken) at the unknowns it always had.
 */
public class PartyMasterMessageTest
{
	/**
	 * A room's end at Akkha as {@code master}'s {@code PartyShare.build} wrote it ({@code 54596da}, through RuneLite's
	 * plain Gson): uptime, idle ticks and the damage taken filled in, which slim doesn't read.
	 */
	static final String FROM_MASTER = "{\"v\":1,\"k\":1,\"r\":\"Akkha\",\"rs\":1000,\"rn\":\"Tombs of Amascut\",\"ri\":3,"
		+ "\"d\":550,\"e\":547.5,\"st\":61,\"a\":30,\"ct\":61,\"kill\":true,\"p\":0.51,\"ls\":0.16,\"x\":-1.0,\"u\":0.98,"
		+ "\"il\":1,\"bd\":-1.0,\"gd\":-1.0,\"pd\":-1.0,\"bs\":-1.0,\"gs\":-1.0,\"ps\":-1.0,\"tk\":31,\"th\":1,\"w\":["
		+ "{\"i\":13576,\"s\":0,\"x\":true,\"a\":1,\"l\":1,\"d\":400,\"e\":23.12},"
		+ "{\"i\":20997,\"s\":0,\"x\":false,\"a\":12,\"l\":8,\"d\":248,\"e\":253.48},"
		+ "{\"i\":28810,\"s\":0,\"x\":false,\"a\":13,\"l\":8,\"d\":240,\"e\":261.6},"
		+ "{\"i\":21006,\"s\":46,\"x\":false,\"a\":11,\"l\":7,\"d\":224,\"e\":243.35},"
		+ "{\"i\":22325,\"s\":0,\"x\":false,\"a\":9,\"l\":6,\"d\":204,\"e\":217.11},"
		+ "{\"i\":13576,\"s\":0,\"x\":false,\"a\":9,\"l\":6,\"d\":198,\"e\":208.11},"
		+ "{\"i\":12924,\"s\":0,\"x\":false,\"a\":8,\"l\":5,\"d\":175,\"e\":200.98},"
		+ "{\"i\":-1,\"s\":0,\"x\":false,\"a\":27,\"l\":16,\"d\":605,\"e\":755.32}],\"o\":40}";

	@Test
	public void aFullClientsUpdateReadsOnTheMeter()
	{
		final LuckVsSkillUpdate u = new Gson().fromJson(FROM_MASTER, LuckVsSkillUpdate.class);
		assertEquals(LuckVsSkillUpdate.VERSION, u.v);
		assertEquals("Akkha@1000", u.roomKey());
		final PartyBoard board = new PartyBoard();
		board.accept(51, u, null, 2_000L);
		final PartyBoard.View v = board.view(id -> "Quillon").get(0);
		assertEquals("Akkha", v.lastRoom.r);
		assertEquals(1, v.raidRooms.size());

		final SidePanelParty.Input in = new SidePanelParty.Input();
		in.inParty = true;
		in.scope = "Akkha";
		in.seconds = 61 * LedgerRows.SECONDS_PER_TICK;
		in.members.add(new SidePanelParty.Member(51, "Quillon", false, v.lastRoom));
		final PanelSnapshot.PartyRow row = SidePanelParty.party(in).row(51);
		// All their damage, the weapon's and the thrall's: 550 + 40; expected the same way, 547.5 + 40.
		assertEquals("590", row.dmg[0]);
		assertEquals("588", row.expText);
		assertEquals(587.5, row.expected, 1e-9);
		assertEquals(0.51, row.luckP, 1e-9);
		assertTrue(row.luckWords, row.luckWords.startsWith(SidePanelModel.luckText(0.51) + " ("));
	}

	/**
	 * The same room's end as slim's {@link PartyShare#build} writes it: the same fields, those slim no longer works out at
	 * the unknowns a full client already reads as "not sent". Checked against {@code master}'s code too: this JSON,
	 * decoded by {@code master}'s {@code LuckVsSkillUpdate} and drawn on its Party meter (in the PR).
	 */
	@Test
	public void slimsUpdateKeepsTheShapeAndItsUnknowns()
	{
		final Encounter room = new Encounter("Akkha", RaidType.TOMBS_OF_AMASCUT, 1_000L);
		final Fight fight = new Fight("Akkha", net.runelite.api.gameval.NpcID.AKKHA_MELEE, 1, 1500, 1_000L,
			RaidType.TOMBS_OF_AMASCUT, 3);
		room.add(fight);
		for (int i = 0; i < 30; i++)
		{
			fight.recordAttackMade(false, 0.9);
			fight.recordExpected(45, 0.8, 18.25, 300);
			fight.recordDamageDealt(i % 4 == 0 ? 0 : 25, 1_000L + i, i % 4 != 0);
			fight.recordTickSpent(true);
		}
		fight.recordThrallDamage(40);
		fight.end(true, 2_000L);
		final String json = new Gson().toJson(PartyShare.build(LuckVsSkillUpdate.ROOM_END, room, null, 3));
		System.out.println("T-247 slim's room end: " + json);
		final LuckVsSkillUpdate back = new Gson().fromJson(json, LuckVsSkillUpdate.class);
		assertEquals(LuckVsSkillUpdate.VERSION, back.v);
		assertEquals(550, back.d);
		assertEquals(40, back.o);
		assertEquals(547.5, back.e, 1e-9);
		// Every field a full client reads is there, at its unknown where slim has no figure.
		for (String field : new String[]{"\"x\":-1.0", "\"u\":-1.0", "\"il\":0", "\"bd\":-1.0", "\"gd\":-1.0",
			"\"pd\":-1.0", "\"bs\":-1.0", "\"gs\":-1.0", "\"ps\":-1.0", "\"tk\":0", "\"th\":0"})
		{
			assertTrue(field + " in " + json, json.contains(field));
		}
		assertEquals(json, new Gson().toJson(back));
	}
}
