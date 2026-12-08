package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** T-236: PvmPerformancePlugin's sets moved to data/animations.json; each is the old set ({@link PvmPerformancePluginSetsOld}). */
public class PvmPerformancePluginSetsDataTest
{
	@Test
	public void eachSetIsTheOldOne()
	{
		assertEquals("ancientCastAnimations", PvmPerformancePluginSetsOld.ANCIENT_CAST_ANIMATIONS, GameData.idSet("animations.json", "ancientCastAnimations"));
		assertEquals("thrallNonAttackAnimations", PvmPerformancePluginSetsOld.THRALL_NON_ATTACK_ANIMATIONS, GameData.idSet("animations.json", "thrallNonAttackAnimations"));
		assertEquals("hastensOnKill", PvmPerformancePluginSetsOld.HASTENS_ON_KILL, GameData.idSet("animations.json", "hastensOnKill"));
	}
}
