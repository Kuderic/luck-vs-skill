package com.pvmlogs;

import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;

// The dart loaded in a blowpipe. No varbit says which (RuneLite API 1.13.4 has only the dart count), so since T-015 it is
// read from what the player does: checking the blowpipe, or using darts on it; since T-150 also from the dart seen in
// flight, its projectile. Until then a dragon dart is assumed.
@Getter
public enum BlowpipeDart
{
	NONE,
	BRONZE,
	IRON,
	STEEL,
	BLACK,
	MITHRIL,
	ADAMANT,
	RUNE,
	AMETHYST,
	DRAGON;

	private final String displayName;
	private final int itemId;
	private final int projectileId;

	BlowpipeDart()
	{
		// T-236: the row is data/darts.json's, by this constant's name.
		final JsonObject row = GameData.object(GameData.file("darts.json"), name());
		this.displayName = GameData.str(row, "name") == null ? name() : GameData.str(row, "name");
		this.itemId = GameData.id(row, "item");
		this.projectileId = GameData.id(row, "projectile");
	}

	// The blowpipe's Check message: "Darts: Dragon dart x 1,234. Scales: 12,345 (75.0%)." The wording is from memory of the
	// game, not a log, so any "Darts:" message this does not understand is logged by the plugin.
	private static final Pattern CHECK = Pattern.compile("\\bDarts?:\\s*([A-Za-z]+)(?:\\s+dart)?", Pattern.CASE_INSENSITIVE);
	// Using darts on the blowpipe: the menu target reads "Dragon dart -> Toxic blowpipe".
	private static final Pattern USE = Pattern.compile("^\\s*([A-Za-z]+) dart(?:\\(p\\+*\\))?\\s*->\\s*.*blowpipe",
		Pattern.CASE_INSENSITIVE);

	@Override
	public String toString()
	{
		return displayName;
	}

	/** The dart named in a blowpipe Check message (tags already stripped), or null if it names none this knows. */
	static BlowpipeDart fromCheckMessage(String message)
	{
		if (message == null)
		{
			return null;
		}
		final Matcher m = CHECK.matcher(message);
		return m.find() ? named(m.group(1)) : null;
	}

	/** The dart in a "Use" menu target on a blowpipe (tags stripped), or null if it is not one. */
	static BlowpipeDart fromUseTarget(String target)
	{
		if (target == null)
		{
			return null;
		}
		final Matcher m = USE.matcher(target);
		return m.find() ? named(m.group(1)) : null;
	}

	private static BlowpipeDart named(String word)
	{
		final String w = word.toLowerCase(Locale.ROOT);
		for (BlowpipeDart dart : values())
		{
			if (dart.displayName.toLowerCase(Locale.ROOT).equals(w))
			{
				return dart;
			}
		}
		return null;
	}

	/**
	 * T-150: the dart a blowpipe shot carries, from its projectile (RuneLite's gameval {@code SpotanimID}: the darts'
	 * TRAVEL spot animations), or null for any other. Eric's Adamant shots fly as 230 in every log (10-28 to 11-01); the
	 * special's own projectile (Toxic Siphon) names no dart, and is not one of these.
	 */
	static BlowpipeDart fromProjectile(int projectileId)
	{
		for (BlowpipeDart dart : values())
		{
			if (dart.projectileId == projectileId && projectileId != -1)
			{
				return dart;
			}
		}
		return null;
	}
}
