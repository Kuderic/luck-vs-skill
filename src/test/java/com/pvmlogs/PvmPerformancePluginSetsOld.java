package com.pvmlogs;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;

/** T-236: PvmPerformancePlugin's sets as they were before they moved to data/animations.json, kept to pin the JSON. */
final class PvmPerformancePluginSetsOld
{
	static final Set<Integer> ANCIENT_CAST_ANIMATIONS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		AnimationID.ZAROS_CASTING, AnimationID.ZAROS_VERTICAL_CASTING, AnimationID.ZAROS_CASTING_WALKMERGE,
		AnimationID.ZAROS_VERTICAL_CASTING_WALKMERGE)));

	static final Set<Integer> THRALL_NON_ATTACK_ANIMATIONS = Collections.unmodifiableSet(new HashSet<>(
		Arrays.asList(AnimationID.GHOST_UPDATE_THRALL_SPAWN, AnimationID.SKELETON_UPDATE_THRALL_SPAWN,
			AnimationID.GHOST_UPDATE_THRALL_SPAWN_RAISED, AnimationID.GHOST_UPDATE_TENDRILL_DEATH_THRALL,
			AnimationID.SKELETON_UPDATE_CHAMPION_DEATH_THRALL)));

	static final Set<Integer> HASTENS_ON_KILL = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		NpcID.RT_SUMMON_ELEMENTAL_FIRE, NpcID.RT_SUMMON_ELEMENTAL_ICE)));

	private PvmPerformancePluginSetsOld()
	{
	}
}
