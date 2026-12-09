package com.pvmlogs;

/**
 * T-238 (edition D): the History tab is gone. T-240: so is the history; what's left is what the plugin and the panel
 * still read: whether a room was a death ({@link #died}) and a room's first start ({@link #firstStart}).
 */
final class SidePanelHistory
{
	private SidePanelHistory()
	{
	}

	/** T-123: when a room began, by its first fight: a live room can be opened a moment before its fight. */
	static long firstStart(Encounter room)
	{
		long first = Long.MAX_VALUE;
		for (Fight f : room.getFights())
		{
			first = Math.min(first, f.getStartMillis());
		}
		return first == Long.MAX_VALUE ? room.getStartMillis() : first;
	}
}
