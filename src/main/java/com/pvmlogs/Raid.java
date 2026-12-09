package com.pvmlogs;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;

// One run of a raid: its rooms, in the order they were fought.
@Getter
class Raid
{
	private final RaidType type;
	private final String name;
	private final int id;
	private final long startMillis;
	private final List<Encounter> encounters = new ArrayList<>();
	private long endMillis;

	Raid(RaidType type, int id, long now)
	{
		this(type, type.getDisplayName(), id, now);
	}

	/** Rebuilt from a history file, which stores the raid's name and not its type. */
	Raid(String name, int id, long now)
	{
		this(null, name, id, now);
	}

	private Raid(RaidType type, String name, int id, long now)
	{
		this.type = type;
		this.name = name;
		this.id = id;
		this.startMillis = now;
	}

	void add(Encounter encounter)
	{
		encounters.add(encounter);
	}

	void end(long now)
	{
		endMillis = now;
	}

	int getThrallDamage()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getThrallDamage();
		}
		return total;
	}

	int getReflectDamage()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getReflectDamage();
		}
		return total;
	}

	int getDotDamage()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getDotDamage();
		}
		return total;
	}

	int getHealed()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getHealed();
		}
		return total;
	}

	int getDamageDealt()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getDamageDealt();
		}
		return total;
	}

	int getTargets()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getTargets();
		}
		return total;
	}

	int getHits()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getHits();
		}
		return total;
	}

	/** The rooms' damage variance, summed (T-028); -1 when any room's is unknown, or none has one. */
	double sumExpectedDamageVariance()
	{
		double total = 0;
		boolean any = false;
		for (Encounter encounter : encounters)
		{
			if (encounter.sumExpectedAverageHit() <= 0)
			{
				continue;
			}
			double variance = encounter.sumExpectedDamageVariance();
			if (variance < 0)
			{
				return -1;
			}
			total += variance;
			any = true;
		}
		return any ? total : -1;
	}

	double sumExpectedAverageHit()
	{
		double total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.sumExpectedAverageHit();
		}
		return total;
	}

	int getAttacksMade()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getAttacksMade();
		}
		return total;
	}

	int getTicksLost()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getTicksLost();
		}
		return total;
	}

	int getCombatTicks()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getCombatTicks();
		}
		return total;
	}

	/** Thrall, DoT and reflected damage on the scored fights only (T-025); see {@link Encounter#getScoredThrallDamage()}. */
	int getScoredOtherDamage()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getScoredThrallDamage() + encounter.getScoredCannonDamage() + encounter.getScoredDotDamage()
				+ encounter.getScoredReflectDamage();
		}
		return total;
	}

	// T-050: the rooms' drain figures summed; NaN where none knows them.
	private double drainSum(int which)
	{
		double total = 0;
		boolean any = false;
		for (Encounter encounter : encounters)
		{
			double room = which == 0 ? encounter.getDrainValueDamage() : which == 1
				? encounter.getDrainValueExpected() : encounter.getSpecLuckDamage();
			if (!Double.isNaN(room))
			{
				total += room;
				any = true;
			}
		}
		return any ? total : Double.NaN;
	}

	/** E(realized) - E(averaged): the specials' share of luck. */
	double getSpecLuckDamage()
	{
		return drainSum(2);
	}

	/** The ticks of the scored fights only (T-023); see {@link Encounter#getScoredCombatTicks()}. */
	int getScoredCombatTicks()
	{
		int total = 0;
		for (Encounter encounter : encounters)
		{
			total += encounter.getScoredCombatTicks();
		}
		return total;
	}

}
