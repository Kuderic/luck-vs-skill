package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/**
 * T-036's tests: the damage rows add up to the scope's totals, the chart's last
 * point is A, E and V, and the strip's counts are the lost and eating ticks, on
 * Eric's replay fixtures and on fights made with the plugin's own calls.
 */
public class SidePanelChartsTest
{
	static
	{
		System.setProperty("java.awt.headless", "true");
	}

	// ---- the replay fixtures, rebuilt as FightTimelineReplayTest rebuilds them ----

	private static final Pattern LINE = Pattern.compile("^\\[(\\d+)\\] (.*)$");
	private static final Pattern START = Pattern.compile("^fight START (.*?) \\(npc (\\d+), index (\\d+), maxHp (-?\\d+)\\)");
	private static final Pattern ATTACK = Pattern.compile("^ATTACK on .* thrown tick (-?\\d+),");
	private static final Pattern SCORED = Pattern.compile(
		"^\\s*scored as (a SPECIAL|an ordinary attack): max (\\d+), chances ([\\d.]+), avg (-?[\\d.]+)(?:, var (-?[\\d.]+))?");
	private static final Pattern HITSPLAT = Pattern.compile("^hitsplat (\\d+) type \\d+ on .* landedAttack=(true|false)");
	private static final Pattern REJUDGED = Pattern.compile("^RE-JUDGED hitsplat (\\d+) on .*\\(was player.*: THRALL");
	private static final Pattern AOE = Pattern.compile("^AoE (\\d+) on .* newTarget=(true|false) landed=(true|false)");
	private static final Pattern SPENT = Pattern.compile("^tick SPENT: .*attacking=(true|false)");
	private static final Pattern LOST = Pattern.compile("^tick LOST(?: \\(eating \\d+/\\d+\\))?:");

	private static final class Replayed
	{
		final List<Fight> fights = new ArrayList<>();
		final FightTimeline.Store store = new FightTimeline.Store();
		int tick;
	}

	/** The fixture's fights with timelines attached, fed in the plugin's order (FightTimelineReplayTest's harness). */
	private static Replayed replay(String log) throws IOException
	{
		final Replayed r = new Replayed();
		r.store.setClock(() -> r.tick);
		Fight current = null;
		int attacks = 0;
		try (BufferedReader in = new BufferedReader(new InputStreamReader(
			SidePanelChartsTest.class.getResourceAsStream("/com/pvmlogs/replay/" + log), StandardCharsets.UTF_8)))
		{
			String raw;
			while ((raw = in.readLine()) != null)
			{
				final Matcher line = LINE.matcher(raw.trim());
				if (!line.matches())
				{
					continue;
				}
				r.tick = Integer.parseInt(line.group(1));
				final String body = line.group(2);
				Matcher m;
				if ((m = START.matcher(body)).find())
				{
					current = new Fight(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
						Integer.parseInt(m.group(4)), 0L, null, 0);
					r.store.attach(current);
					r.fights.add(current);
				}
				else if (current == null)
				{
					continue;
				}
				else if ((m = ATTACK.matcher(body)).find())
				{
					current.recordAttackMade(false, 1.0, false);
					// Two weapons, by turns, so there's more than one row to add up.
					attacks++;
					r.store.of(current).describeLatest(attacks % 3 == 0 ? "Second weapon" : "First weapon", -1, null,
						FightTimeline.Style.MELEE, Integer.parseInt(m.group(1)));
				}
				else if ((m = SCORED.matcher(body.trim())).find())
				{
					final double average = Double.parseDouble(m.group(4));
					final double variance = m.group(5) != null ? Double.parseDouble(m.group(5)) : average * average / 3;
					if (m.group(1).equals("a SPECIAL"))
					{
						r.store.of(current).markLatestSpecial();
					}
					current.recordExpected(Integer.parseInt(m.group(2)), Double.parseDouble(m.group(3)), average, variance);
				}
				else if ((m = HITSPLAT.matcher(body)).find())
				{
					current.recordDamageDealt(Integer.parseInt(m.group(1)), 0L, Boolean.parseBoolean(m.group(2)));
					r.store.of(current).attributeSplat(Integer.MIN_VALUE);
				}
				else if ((m = REJUDGED.matcher(body)).find())
				{
					final int amount = Integer.parseInt(m.group(1));
					current.revokeDamageDealt(amount, amount > 0);
				}
				else if ((m = AOE.matcher(body)).find())
				{
					current.recordExtraTarget(Integer.parseInt(m.group(1)), 0L, Boolean.parseBoolean(m.group(2)),
						Boolean.parseBoolean(m.group(3)));
				}
				else if ((m = SPENT.matcher(body)).find())
				{
					current.recordTickSpent(Boolean.parseBoolean(m.group(1)));
				}
				else if (LOST.matcher(body).find())
				{
					current.recordTickLost(body.startsWith("tick LOST (eating"), !body.contains("NOT COUNTED"));
				}
			}
		}
		return r;
	}

	/** Each fixture fight as a room of its own, and its rows, chart and strip against its own totals. */
	private static void assertSums(String log) throws IOException
	{
		final Replayed r = replay(log);
		int checked = 0;
		for (Fight fight : r.fights)
		{
			final FightTimeline line = r.store.of(fight);
			if (line == null || line.length() == 0 || fight.getAttacksMade() == 0)
			{
				continue;
			}
			final String what = log + ": " + fight.getTargetName() + " at " + line.startTick();
			final Encounter room = new Encounter(fight.encounterName(), null, 0L);
			room.add(fight);
			final FightTimeline.View view = FightTimeline.room(room, r.store);
			if (!fight.isScored())
			{
				// An unscored add's ticks show as unscored, and it has no rows.
				assertTrue(what, view.attacks.isEmpty());
				continue;
			}

			// Rows: the weapon rows and what no attack holds add up to the fight's weapon damage; their expected to its.
			int rows = 0;
			double expected = 0;
			int attacks = 0;
			for (SidePanelModel.WeaponRow w : SidePanelModel.weaponRows(view))
			{
				rows += w.damage;
				expected += w.expected;
				attacks += w.attacks;
			}
			assertEquals(what + " row damage", fight.getDamageDealt(), rows + line.unattributedDamage());
			// Expectations that came before any attack of the fight was booked aren't any row's: the "not matched" row's.
			final double unheld = fight.getSumExpectedAverageHit() - expected;
			assertTrue(what + " row expected " + unheld, unheld > -1e-6);
			assertEquals(what + " row attacks", fight.getAttacksMade(), attacks);

			// T-238: the chart's last point (A, E, V) and the strip's counts went with the chart.
			final SidePanelModel.Input in = new SidePanelModel.Input();
			in.kind = SidePanelModel.Kind.ROOM;
			SidePanelModel.fillRoom(in, room);
			in.view = view;

			// The rows as shown: weapon rows, plus "not matched" exactly when something is.
			final PanelSnapshot.Sources sources = SidePanelModel.damage(new LedgerRows.Numbers(in.scope), in, false);
			final boolean unmatched = sources.rows.stream().anyMatch(s -> s.name.equals("Not matched to an attack"));
			assertEquals(what + " unmatched row", line.unattributedDamage() != 0 || Math.abs(unheld) >= 0.5, unmatched);
			// So the rows, the unmatched one included, add up to the fight's damage and expected damage.
			int shownDamage = 0;
			for (PanelSnapshot.Source src : sources.rows)
			{
				shownDamage += Integer.parseInt(src.damage.replace(",", ""));
			}
			assertEquals(what + " shown damage", fight.getDamageDealt(), shownDamage);
			checked++;
		}
		assertTrue(log, checked > 1);
	}

	@Test
	public void vardorvisEightKills() throws IOException
	{
		assertSums("vardorvis-8-kills-20261026.log");
	}

	@Test
	public void vardorvisClawsRecoilVengeance() throws IOException
	{
		assertSums("vardorvis-claws-recoil-veng-20261026-2308.log");
	}

	@Test
	public void sireTenKills() throws IOException
	{
		assertSums("sire-10-kills-20261027-0130.log");
	}

	// ---- the canvas's split, built with the plugin's calls ----

	@Test
	public void theKillsRowsAreTheCanvasSplit()
	{
		final SidePanelTimelineExamples.Built kill = SidePanelTimelineExamples.kill();
		final SidePanelModel.Input in = SidePanelTimelineExamples.input(kill, true);
		in.scoredThrall = 80;
		final LedgerRows.Numbers n = new LedgerRows.Numbers(in.scope);
		final PanelSnapshot.Sources d = SidePanelModel.damage(n, in, false);
		assertEquals("768 yours", d.hint.text);
		assertEquals("Abyssal tentacle", d.rows.get(0).name);
		assertEquals("612", d.rows.get(0).damage);
		// T-085: the expected damage is in the row's details; its sub-line has the DPS against expected.
		assertTrue(d.rows.get(0).tooltip, d.rows.get(0).tooltip.contains("damage 612, expected 690 ("));
		assertEquals(ItemID.ABYSSAL_TENTACLE, d.rows.get(0).itemId);
		assertEquals(SidePanelStyle.MELEE, d.rows.get(0).colour);
		assertEquals("Burning claws", d.rows.get(1).name);
		assertEquals("2 specs (expected 88 dmg)", d.rows.get(1).sub);
		// A special's colour: its style's, 70% toward white (#FFD6DA from melee's #E06C75, rounded).
		assertEquals(SidePanelStyle.towardWhite(SidePanelStyle.MELEE, 0.7), d.rows.get(1).colour);
		assertEquals("Thrall", d.rows.get(2).name);
		assertEquals(SidePanelIcons.THRALL_SPRITE, d.rows.get(2).spriteId);
		// 612 + 76 + 80 = 768: 80%, 10%, 10% (spec §10).
		assertEquals(Arrays.asList("80%", "10%", "10%"), Arrays.asList(d.rows.get(0).share, d.rows.get(1).share,
			d.rows.get(2).share));
		assertEquals(3, d.rows.size());
	}

	private static List<java.awt.Component> all(java.awt.Container c)
	{
		final List<java.awt.Component> out = new ArrayList<>();
		for (java.awt.Component k : c.getComponents())
		{
			out.add(k);
			if (k instanceof java.awt.Container)
			{
				out.addAll(all((java.awt.Container) k));
			}
		}
		return out;
	}

	// ---- icons ----

	@Test
	public void everySpellHasASprite()
	{
		for (Spell spell : Spell.values())
		{
			assertTrue(spell.name(), SidePanelIcons.spellSprite(spell) >= 0);
		}
		assertEquals(-1, SidePanelIcons.spellSprite(null));
	}

	@Test
	public void aRowShowsItsIconWhenItArrives()
	{
		final List<Integer> asked = new ArrayList<>();
		final List<Consumer<BufferedImage>> pending = new ArrayList<>();
		final SidePanelIcons icons = new SidePanelIcons()
		{
			public void item(int itemId, Consumer<BufferedImage> done)
			{
				asked.add(itemId);
				pending.add(done);
			}

			public void sprite(int spriteId, Consumer<BufferedImage> done)
			{
				asked.add(-spriteId);
				pending.add(done);
			}
		};
		final SidePanelParts.SourceRowView row = new SidePanelParts.SourceRowView(new PanelSnapshot.Source("Abyssal tentacle",
			"27 attacks", "330", "79%", 0.79, SidePanelStyle.MELEE, ItemID.ABYSSAL_TENTACLE, -1), icons);
		assertEquals(Arrays.asList(ItemID.ABYSSAL_TENTACLE), asked);
		assertFalse(row.hasIcon());
		pending.get(0).accept(new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB));
		assertTrue(row.hasIcon());
		// The same row reused for the thrall: asks for its sprite, and a late tentacle image is dropped.
		row.set(new PanelSnapshot.Source("Thrall", "no luck either way", "48", "11%", 0.11, SidePanelStyle.THRALL, -1,
			SidePanelIcons.THRALL_SPRITE));
		assertEquals(-SidePanelIcons.THRALL_SPRITE, (int) asked.get(1));
		assertFalse(row.hasIcon());
		pending.get(0).accept(new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB));
		assertFalse(row.hasIcon());
	}

	// ---- the saved kill view ----

}
