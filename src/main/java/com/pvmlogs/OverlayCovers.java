package com.pvmlogs;

/**
 * Which the side panel's Fight tab opens on in a raid (T-040, T-242): the room or
 * the whole raid. Public because the config proxy returns it, and a type it
 * cannot reach throws on every read.
 * <p>
 * T-242 removed T-040's {@code TRIP} ("Whole trip") with the Trip. A profile that
 * saved it reads the default, {@link #FIGHT}: RuneLite's config proxy catches the
 * failed {@code valueOf} and returns the default (read in client 1.13.9's
 * {@code ConfigInvocationHandler}). The panel already treated it as {@link #FIGHT}.
 */
public enum OverlayCovers
{
	/** The fight on show and its room: a boss's adds and phases, or a raid's room. */
	FIGHT("This room"),
	/** The raid so far; outside a raid, the same as {@link #FIGHT}. */
	RAID("Whole raid");

	private final String label;

	OverlayCovers(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
