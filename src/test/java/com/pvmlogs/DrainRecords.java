package com.pvmlogs;

/**
 * T-244: a fight's drain record, as DrainTracker.record built it before the plugin stopped keeping one (nothing read it).
 * The drain tests read the tracker through it, so it's built here from the tracker's {@code Tracked}, the same way.
 */
final class DrainRecords
{
	private DrainRecords()
	{
	}

	/**
	 * A fight's record: its target's stats when the fight opened (before the first
	 * event on or after {@code fromTick}) and now, its base and floors, and the
	 * events since. Null where nothing is known of the target.
	 */
	static DrainRecord of(DrainTracker tracker, int npcIndex, int fromTick)
	{
		DrainTracker.Tracked t = tracker.find(npcIndex);
		if (t == null)
		{
			return null;
		}
		DrainRecord r = new DrainRecord();
		r.immune = t.target.immune;
		r.defenceBase = t.target.defence;
		r.defenceFloor = t.target.defenceFloor;
		r.magicBase = t.target.magic;
		r.magicFloor = t.target.magicFloor;
		r.magicDefenceBase = t.target.magicDefence;
		DrainRule.State start = null;
		for (DrainEvent e : t.events)
		{
			if (e.thrownTick < fromTick && e.landedTick < fromTick)
			{
				continue;
			}
			if (start == null)
			{
				start = new DrainRule.State(e.defenceBefore, e.magicBefore, e.magicDefenceBefore, 0, 0, 0);
			}
			r.events.add(e);
			if (e.isReset() || e.isRegen())
			{
				continue;
			}
			if (e.own)
			{
				int[] counts = r.specs.computeIfAbsent(e.weapon, w -> new int[2]);
				counts[0]++;
				if (e.landed)
				{
					counts[1]++;
				}
			}
			else
			{
				r.partyDrains++;
			}
		}
		r.defenceEnd = t.state.defence;
		r.magicEnd = t.state.magic;
		r.magicDefenceEnd = t.state.magicDefence;
		r.defenceStart = start == null ? r.defenceEnd : start.defence;
		r.magicStart = start == null ? r.magicEnd : start.magic;
		r.magicDefenceStart = start == null ? r.magicDefenceEnd : start.magicDefence;
		return r;
	}
}
