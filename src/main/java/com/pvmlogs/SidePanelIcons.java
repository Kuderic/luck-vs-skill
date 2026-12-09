package com.pvmlogs;

import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import net.runelite.api.SpriteID;
import net.runelite.api.gameval.ItemID;

/**
 * Where the Damage rows' icons come from (T-036; spec 3.1): an item's image
 * through RuneLite's {@code ItemManager} for a weapon, a spell's sprite through
 * its {@code SpriteManager} for a cast. Behind an interface so tests and renders
 * run without a client; the panel's implementation is in
 * {@link PvmPerformancePanel}. Callbacks arrive on Swing's thread.
 */
interface SidePanelIcons
{
	/** No icons: a painted swatch stands in. */
	SidePanelIcons NONE = new SidePanelIcons()
	{
		@Override
		public void item(int itemId, Consumer<BufferedImage> done)
		{
		}

		@Override
		public void sprite(int spriteId, Consumer<BufferedImage> done)
		{
		}
	};

	/** The thrall row's icon: the Resurrect spells' ghost (1.13.4 has a sprite for the lesser one only). */
	int THRALL_SPRITE = SpriteID.SPELL_RESURRECT_LESSER_GHOST;
	/** The recoil and vengeance row's icon. */
	int RECOIL_ITEM = ItemID.RING_OF_RECOIL;

	void item(int itemId, Consumer<BufferedImage> done);

	void sprite(int spriteId, Consumer<BufferedImage> done);

	/** T-256: the spellbook sprite for a spell this plugin knows, from {@code words.properties}; -1 for any other. */
	static int spellSprite(Spell spell)
	{
		final String id = spell == null ? null : SidePanelStyle.w("sprite." + spell.name());
		return id == null ? -1 : Integer.parseInt(id);
	}
}
