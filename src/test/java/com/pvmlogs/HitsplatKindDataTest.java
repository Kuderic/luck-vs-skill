package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * T-256: HitsplatKind's switches are {@code data/hitsplats.json} now. Every type from -5 to 300, mine or not, another
 * player's or not, gets the same answers as the old switches ({@link HitsplatKindOld}).
 */
public class HitsplatKindDataTest
{
	@Test
	public void everyTypeAnswersAsTheOldSwitches()
	{
		for (int type = -5; type <= 300; type++)
		{
			for (boolean mine : new boolean[]{false, true})
			{
				for (boolean others : new boolean[]{false, true})
				{
					assertEquals(type + " " + mine + " " + others, HitsplatKindOld.of(mine, others, type).name(),
						HitsplatKind.of(mine, others, type).name());
				}
			}
			assertEquals("onPlayer " + type, HitsplatKindOld.onPlayer(type).name(), HitsplatKind.onPlayer(type).name());
			assertEquals("notHitpoints " + type, HitsplatKindOld.notHitpoints(type), HitsplatKind.notHitpoints(type));
			assertEquals("typeName " + type, HitsplatKindOld.typeName(type), HitsplatKind.typeName(type));
		}
		for (HitsplatKind kind : HitsplatKind.values())
		{
			assertEquals(kind.name(), HitsplatKindOld.valueOf(kind.name()).damagesTarget(), kind.damagesTarget());
		}
	}
}
