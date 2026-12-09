package com.pvmlogs;

import net.runelite.api.gameval.ItemID;

/**
 * T-188: the kill card's examples, with Celebrations on: the Vardorvis example live and after its kill, Eric's Araxxor
 * kill at KC 555 live and after (T-186's figures from history.json, read in place), a PB kill, and a kill before the
 * record has it. The standings stand in for T-187's record until it's wired.
 */
final class SidePanelKillCardExamples
{
	private SidePanelKillCardExamples()
	{
	}

	/** T-238: was Celebrations on; the kill-end moment is gone, so the input as it is. */
	static SidePanelModel.Input on(SidePanelModel.Input in)
	{
		return in;
	}

	/** T-238: was the record's badges; the record no longer reaches the card, so the input as it is. */
	static SidePanelModel.Input recorded(SidePanelModel.Input in)
	{
		return in;
	}

	/** The Vardorvis example at 1:13. */
	static SidePanelModel.Input vardorvisLive()
	{
		return SidePanelExamples.live();
	}

	/** The Vardorvis example's 2:16 kill, KC 271. */
	static SidePanelModel.Input vardorvisKill()
	{
		final SidePanelModel.Input in = SidePanelExamples.dead();
		in.kc = 271;
		return in;
	}

	/** Eric's Araxxor kill at KC 555, 42 s in. */
	static SidePanelModel.Input araxxorLive()
	{
		return araxxorLiveInput();
	}

	/** Eric's Araxxor kill at KC 555 (history.json, T-186): 1:26; execution 98.7%; luck rolled 81. */
	static SidePanelModel.Input araxxorKill()
	{
		final SidePanelModel.Input in = araxxorKillInput();
		in.kc = 555;
		return in;
	}

	/** T-238: was a PB kill; no PB on the card now: the same Araxxor kill as its 17th. */
	static SidePanelModel.Input pbKill()
	{
		final SidePanelModel.Input in = araxxorKill();
		in.kc = 17;
		return in;
	}

	/**
	 * T-238: was the kill with every badge; no badges now: the same kill as its 600th, with no avoidable damage, two
	 * ticks of eating, no idle tick and the setup at 99.96%.
	 */
	static SidePanelModel.Input allBadges()
	{
		final SidePanelModel.Input in = pbKill();
		in.kc = 600;
		final LedgerExamples.FakeScope s = (LedgerExamples.FakeScope) in.scope;
		s.avoidableEatingTicks = 0;
		s.damageTakenAvoidable = 0;
		s.ticksLost = 2;
		s.ticksLostEating = 2;
		s.efficiency = 0.9996;
		s.boostCostShare = 0.0003;
		s.switchCostShare = 0;
		return in;
	}

	/** T-238: was the kill before the record had it; the card never reads the record now, so the same kill. */
	static SidePanelModel.Input unrecorded()
	{
		return araxxorKill();
	}

	/** T-238: was Celebrations off; the card is the same either way now. */
	static SidePanelModel.Input off()
	{
		return araxxorKill();
	}

	// ---- T-186's Araxxor kill, as its prototypes had it ----

	/**
	 * Eric's Araxxor kill at KC 555 (history.json, 2026-11-09; read in place): 1:26, 901 against 803.6 expected over a
	 * variance of 11,966, thrall 51; one idle tick and two of eating in 144; setup 99.38% (stat boost 0.61 of it).
	 * Execution 98.7%, luck the 80th percentile, 10 s saved. The room's three fights (Araxxor, a Mirrorback, Araxxor)
	 * are one scope here; the weapons are its own: a hammer spec, the tentacle (or), the sunlight crossbow on the add.
	 */
	static SidePanelModel.Input araxxorKillInput()
	{
		final LedgerExamples.FakeScope s = new LedgerExamples.FakeScope();
		s.combatTicks = 144;
		s.damage = 901;
		s.expectedDamage = 803.6;
		s.thrallDamage = 51;
		s.damageVariance = 11_966;
		s.ticksLost = 3;
		s.ticksLostEating = 2;
		s.damageTaken = 12;
		s.biggestHitTaken = 3;
		s.attacksMade = 35;
		s.attacksPrayed = 35;
		s.attacksSwitched = 35;
		s.hits = 30;
		s.expectedHits = 29.6;
		s.efficiency = 0.9938;
		s.boostShare = 0.95;
		s.boostCostShare = 0.0061;
		s.switchCostShare = 0.0001;
		final SidePanelModel.Input in = araxxor(s, araxxorPlan(32));
		in.ended = true;
		in.killed = true;
		return in;
	}

	/** The same kill 42 s in (illustrative: its first 70 ticks, the hammer, 14 tentacle attacks and the add). */
	static SidePanelModel.Input araxxorLiveInput()
	{
		final LedgerExamples.FakeScope s = new LedgerExamples.FakeScope();
		s.combatTicks = 70;
		s.damage = 428;
		s.expectedDamage = 403.2;
		s.thrallDamage = 25;
		s.damageVariance = 5_000;
		s.ticksLost = 2;
		s.ticksLostEating = 0;
		s.damageTaken = 12;
		s.biggestHitTaken = 3;
		s.attacksMade = 17;
		s.attacksPrayed = 17;
		s.attacksSwitched = 17;
		s.hits = 14;
		s.expectedHits = 14.4;
		s.efficiency = 0.9930;
		s.boostShare = 0.95;
		s.boostCostShare = 0.0068;
		s.switchCostShare = 0.0002;
		final SidePanelModel.Input in = araxxor(s, araxxorPlan(14));
		return in;
	}

	private static SidePanelModel.Input araxxor(LedgerExamples.FakeScope s, SidePanelTimelineExamples.Built b)
	{
		final SidePanelModel.Input in = SidePanelTimelineExamples.input(b, false);
		in.scope = s;
		in.name = "Araxxor";
		in.scoredName = "Araxxor";
		in.maxHp = 1020;
		in.solo = true;
		in.scoredThrall = s.thrallDamage;
		in.hitsTaken = 4;
		in.endMillis = SidePanelExamples.at(20, 41);
		return in;
	}

	/** The kill's weapons, played in order; {@code tentacle} attacks of the tentacle in all (32 at the kill). */
	private static SidePanelTimelineExamples.Built araxxorPlan(int tentacle)
	{
		final int first = Math.min(18, tentacle);
		final SidePanelTimelineExamples.Stretch hammer = new SidePanelTimelineExamples.Stretch("Dragon warhammer",
			ItemID.DRAGON_WARHAMMER, FightTimeline.Style.MELEE, true, 6, new int[]{16}, 35.8, 64, 0.7, 0);
		final SidePanelTimelineExamples.Stretch tentA = new SidePanelTimelineExamples.Stretch("Abyssal tentacle (or)",
			ItemID.ABYSSAL_TENTACLE, FightTimeline.Style.MELEE, false, 4,
			SidePanelTimelineExamples.hits(first, 31, 27, 0, 38, 23, 30), 22.24, 42, 0.84, 2);
		final SidePanelTimelineExamples.Stretch xbow = new SidePanelTimelineExamples.Stretch("Hunters' sunlight crossbow",
			ItemID.HUNTING_CROSSBOW_SUNLIGHT, FightTimeline.Style.RANGED, false, 3, new int[]{28, 28}, 28, 28, 1.0, 0);
		if (tentacle <= first)
		{
			return SidePanelTimelineExamples.plan("Araxxor", hammer, tentA, xbow);
		}
		final SidePanelTimelineExamples.Stretch tentB = new SidePanelTimelineExamples.Stretch("Abyssal tentacle (or)",
			ItemID.ABYSSAL_TENTACLE, FightTimeline.Style.MELEE, false, 4,
			SidePanelTimelineExamples.hits(tentacle - first, 31, 35, 28, 0, 37, 26, 34), 22.24, 42, 0.84, 1);
		return SidePanelTimelineExamples.plan("Araxxor", hammer, tentA, xbow, tentB);
	}
}
