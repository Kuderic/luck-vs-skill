package com.pvmlogs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * T-314: when the 20 ms watch's probe has waited on Swing's queue over 50 ms, what Swing's thread and the client thread
 * are running, so a stall gets a name. Eric, 2026-12-25: "Sometimes game lags when doing many gear swaps, wanna make
 * sure our plugin isnt causing it".
 *
 * <p>One {@code STALL} sample at 50 ms, a second if the same probe still waits at 200 ms. At most one stall a second and
 * {@link #LOGGED_PER_FIGHT} a fight are logged; the rest are only counted. A stall in which the watch itself and the
 * client's frames stopped for about as long as the probe waited is every thread stopped at once (a garbage collection,
 * or the machine): it is logged as a pause, with no stacks, since no thread held the others up.
 *
 * <p>The stacks are each thread's own {@link Thread#getStackTrace()}, from references taken on each thread:
 * {@code java.lang.management} is on the Plugin Hub's rejected list (ForbiddenApiTest). Lines hold class and method
 * names and line numbers only.
 *
 * <p>Whose a frame is: by its package. {@code gradlew runOracle} loads this edition moved to {@code com.pvmlogs.oracle}
 * beside {@code slim}'s {@code com.pvmlogs}, both from the same class loader ({@code app}), so the loader can't tell
 * them apart and the package does. Frames in this class's own package are {@code master}'s (this code is only on
 * {@code master}); any other {@code com.pvmlogs} frame is {@code slim}'s.
 *
 * <p>Threads: {@link #due} and {@link #lines} on RuneLite's executor, {@link #summary} and {@link #reset} on the client
 * thread; all under this object's lock.
 */
final class StallSampler
{
	static final long FIRST_NANOS = 50_000_000L;
	static final long SECOND_NANOS = 200_000_000L;
	/** Logged stalls at least this far apart. */
	static final long GAP_NANOS = 1_000_000_000L;
	static final int LOGGED_PER_FIGHT = 40;
	/** Frames shown per thread after the parking frames at the top. */
	static final int FRAMES = 12;
	/** A thread is taken as stopped through the wait when its own gap covers this much of it. */
	static final double STOPPED_SHARE = 0.8;
	static final int TOPS_SHOWN = 5;
	private static final int TOPS_KEPT = 64;

	private final String own;

	// The fight's (or the window's) counts.
	private int sampled;
	private int pauses;
	private int unlogged;
	private int logged;
	private long lastLogged;
	private final Map<String, int[]> swingTops = new LinkedHashMap<>();
	private final Map<String, int[]> clientTops = new LinkedHashMap<>();

	// The stall being watched: the probe's post time, the samples taken of it, whether it is logged.
	private long stallPosted;
	private int stallSamples;
	private boolean stallLogged;

	/** @param ownPackage this edition's package: its frames are {@code master}'s. */
	StallSampler(String ownPackage)
	{
		this.own = ownPackage;
		reset();
	}

	/** A fight or a window starts: every count empty. */
	synchronized void reset()
	{
		sampled = 0;
		pauses = 0;
		unlogged = 0;
		logged = 0;
		lastLogged = Long.MIN_VALUE / 2;
		swingTops.clear();
		clientTops.clear();
		stallPosted = 0;
		stallSamples = 0;
		stallLogged = false;
	}

	/**
	 * Which sample is due for a probe posted at {@code posted} still waiting at {@code now}: 0 none, 1 the first, 2 the
	 * second. A new stall is counted here once, and decided logged or not by the rate limit.
	 */
	synchronized int due(long now, long posted)
	{
		final long waited = now - posted;
		if (waited <= FIRST_NANOS)
		{
			return 0;
		}
		if (posted != stallPosted)
		{
			stallPosted = posted;
			stallSamples = 0;
			sampled++;
			stallLogged = logged < LOGGED_PER_FIGHT && now - lastLogged >= GAP_NANOS;
			if (!stallLogged)
			{
				unlogged++;
				return 0;
			}
			logged++;
			lastLogged = now;
		}
		if (!stallLogged)
		{
			// Counted once, left unlogged by the limit.
			return 0;
		}
		if (stallSamples == 0)
		{
			stallSamples = 1;
			return 1;
		}
		if (stallSamples == 1 && waited >= SECOND_NANOS)
		{
			stallSamples = 2;
			return 2;
		}
		return 0;
	}

	/** Every thread stopped: the watch's own gap and the client's frame gap both cover most of the wait. */
	static boolean pause(long watchGap, long frameGap, long waited)
	{
		return watchGap >= STOPPED_SHARE * waited && frameGap >= STOPPED_SHARE * waited;
	}

	/**
	 * The {@code STALL} lines of one sample, counted in the summary. The stacks are read only when the sample isn't a
	 * pause.
	 *
	 * @param which     1 or 2, from {@link #due}
	 * @param waited    how long the probe has waited
	 * @param watchGap  the watch's own gap: since its run before this one
	 * @param frameGap  the client's frame interval across the probe's post (or since its last frame, if none came after)
	 * @param write     a note on the debug log's last write if it fell in the wait, or null
	 * @param swing     Swing's thread's stack, or null if not yet known
	 * @param client    the client thread's stack, or null if not yet known
	 */
	synchronized List<String> lines(int which, long waited, long watchGap, long frameGap, String write,
		Supplier<StackTraceElement[]> swing, Supplier<StackTraceElement[]> client)
	{
		final List<String> out = new ArrayList<>();
		final String n = "STALL " + logged;
		final String gaps = String.format("the watch's own gap %.0f ms, the client's frame gap %.0f ms%s", watchGap / 1e6,
			frameGap / 1e6, write == null ? "" : "; " + write);
		if (which == 1 && pause(watchGap, frameGap, waited))
		{
			pauses++;
			stallSamples = 2;
			out.add(String.format("%s: a pause of every thread, at least %.0f ms (Swing's queue waited %.0f ms; %s):"
				+ " a garbage collection or the machine, no thread to blame", n, waited / 1e6, waited / 1e6, gaps));
			return out;
		}
		final StackTraceElement[] s = swing == null ? null : swing.get();
		final StackTraceElement[] c = client == null ? null : client.get();
		if (which == 1)
		{
			out.add(String.format("%s: Swing's queue has waited %.0f ms; %s", n, waited / 1e6, gaps));
			count(swingTops, top(s, own));
			count(clientTops, top(c, own));
		}
		else
		{
			out.add(String.format("%s again: Swing's queue still waiting at %.0f ms; %s", n, waited / 1e6, gaps));
		}
		out.add(n + " Swing: " + frames(s, own));
		out.add(n + " client: " + frames(c, own));
		return out;
	}

	/**
	 * The fight's {@code PERF stalls} line.
	 *
	 * @param over50  the probes that waited over 50 ms, from the watch's own count
	 * @param longest the longest wait
	 * @param writes  the debug log's writes in the stretch, said in words
	 */
	synchronized String summary(int over50, long longest, String writes)
	{
		final StringBuilder out = new StringBuilder("PERF stalls: ");
		if (over50 == 0 && sampled == 0)
		{
			out.append("none over 50 ms");
		}
		else
		{
			out.append(String.format("%d waits over 50 ms, the longest %.0f ms; %d sampled (%d a pause of every thread,"
				+ " %d not logged by the limit of one a second and %d a fight)", over50, longest / 1e6, sampled, pauses,
				unlogged, LOGGED_PER_FIGHT));
			out.append("; Swing's thread in: ").append(tops(swingTops));
			out.append("; the client thread in: ").append(tops(clientTops));
		}
		if (writes != null)
		{
			out.append("; ").append(writes);
		}
		return out.toString();
	}

	private static String tops(Map<String, int[]> tops)
	{
		if (tops.isEmpty())
		{
			return "nothing sampled";
		}
		final List<Map.Entry<String, int[]>> ranked = new ArrayList<>(tops.entrySet());
		ranked.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));
		final StringBuilder out = new StringBuilder();
		for (int i = 0; i < ranked.size() && i < TOPS_SHOWN; i++)
		{
			out.append(i == 0 ? "" : " | ").append(ranked.get(i).getValue()[0]).append("x ").append(ranked.get(i).getKey());
		}
		return out.toString();
	}

	private static void count(Map<String, int[]> tops, String key)
	{
		final int[] n = tops.get(key);
		if (n != null)
		{
			n[0]++;
		}
		else if (tops.size() < TOPS_KEPT)
		{
			tops.put(key, new int[]{1});
		}
	}

	// ---- Frames ----

	/** A thread's frames: the parking frames at the top named once, then {@link #FRAMES}, then the first outside the JDK. */
	static String frames(StackTraceElement[] stack, String own)
	{
		if (stack == null || stack.length == 0)
		{
			return "no stack (the thread isn't known yet, or is gone)";
		}
		int i = 0;
		String parked = null;
		while (i < stack.length && parking(stack[i]))
		{
			parked = shortName(stack[i]);
			i++;
		}
		final StringBuilder out = new StringBuilder(parked == null ? "" : "parked in " + parked + "; ");
		boolean outside = false;
		for (int shown = 0; i < stack.length && shown < FRAMES; i++, shown++)
		{
			out.append(shown == 0 ? "" : " < ").append(frame(stack[i], own));
			outside |= !jdk(stack[i]);
		}
		if (!outside)
		{
			final StackTraceElement first = firstOutside(stack);
			out.append(" | first outside the JDK: ").append(first == null ? "none" : frame(first, own));
		}
		return out.toString();
	}

	/** The summary's key for a stack: its first frame outside the JDK, or the first after the parking ones. */
	static String top(StackTraceElement[] stack, String own)
	{
		if (stack == null || stack.length == 0)
		{
			return "no stack";
		}
		final StackTraceElement first = firstOutside(stack);
		if (first != null)
		{
			return shortName(first) + " [" + owner(first.getClassName(), own) + "]";
		}
		int i = 0;
		while (i < stack.length - 1 && parking(stack[i]))
		{
			i++;
		}
		return "the JDK only (" + shortName(stack[i]) + ")";
	}

	private static StackTraceElement firstOutside(StackTraceElement[] stack)
	{
		for (StackTraceElement f : stack)
		{
			if (!jdk(f))
			{
				return f;
			}
		}
		return null;
	}

	/** {@code Class.method:line}, with whose it is when it isn't the JDK's. */
	static String frame(StackTraceElement f, String own)
	{
		final String at = shortName(f) + (f.getLineNumber() >= 0 ? ":" + f.getLineNumber() : "");
		return jdk(f) ? at : at + " [" + owner(f.getClassName(), own) + "]";
	}

	private static String shortName(StackTraceElement f)
	{
		final String c = f.getClassName();
		return c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethodName();
	}

	/** Whose a class is, by its package. */
	static String owner(String cls, String own)
	{
		final int dot = cls.lastIndexOf('.');
		final String pkg = dot < 0 ? "" : cls.substring(0, dot);
		if (pkg.equals(own))
		{
			return "master";
		}
		if (pkg.equals("com.pvmlogs") || pkg.startsWith("com.pvmlogs."))
		{
			return "slim";
		}
		if (pkg.isEmpty())
		{
			// The game's own classes are in no package.
			return "the game";
		}
		if (pkg.startsWith("net.runelite.client.plugins."))
		{
			final String rest = pkg.substring("net.runelite.client.plugins.".length());
			final int end = rest.indexOf('.');
			return "RuneLite's " + (end < 0 ? rest : rest.substring(0, end)) + " plugin";
		}
		if (pkg.startsWith("net.runelite."))
		{
			return "RuneLite";
		}
		if (pkg.startsWith("com.formdev.flatlaf"))
		{
			return "FlatLaf";
		}
		// Another plugin or a library: its package's first three parts.
		final String[] parts = pkg.split("\\.");
		return String.join(".", Arrays.copyOf(parts, Math.min(3, parts.length)));
	}

	static boolean jdk(StackTraceElement f)
	{
		final String module = f.getModuleName();
		if (module != null && (module.startsWith("java.") || module.startsWith("jdk.")))
		{
			return true;
		}
		final String c = f.getClassName();
		return c.startsWith("java.") || c.startsWith("javax.") || c.startsWith("sun.") || c.startsWith("jdk.")
			|| c.startsWith("com.sun.");
	}

	/** The JDK's own waiting frames: a lock, a park, {@code Object.wait}, a sleep. */
	static boolean parking(StackTraceElement f)
	{
		final String c = f.getClassName();
		final String m = f.getMethodName();
		return c.equals("jdk.internal.misc.Unsafe") || c.equals("sun.misc.Unsafe")
			|| c.startsWith("java.util.concurrent.locks.")
			|| c.equals("java.lang.Object") && m.equals("wait")
			|| c.equals("java.lang.Thread") && (m.equals("sleep") || m.equals("onSpinWait") || m.equals("yield"));
	}
}
