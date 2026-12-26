package com.pvmlogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.List;
import org.junit.Test;

/**
 * T-314's stall sampler from built stacks: which frames a {@code STALL} line shows and whose they are, the rate limit,
 * a pause of every thread, and the fight's {@code PERF stalls} line. The sampler in a client can't be run here: the
 * threads it reads are RuneLite's (SwingStallProbeTest runs it on a held Swing thread).
 */
public class StallSamplerTest
{
	private static final long MS = 1_000_000L;
	/** As in Eric's {@code gradlew runOracle}: master's code moved to com.pvmlogs.oracle, slim's in com.pvmlogs. */
	private static final String ORACLE = "com.pvmlogs.oracle";

	private static StackTraceElement f(String module, String cls, String method, int line)
	{
		return new StackTraceElement(null, module, null, cls, method, cls.substring(cls.lastIndexOf('.') + 1) + ".java",
			line);
	}

	private static StackTraceElement jdk(String cls, String method, int line)
	{
		return f(cls.startsWith("sun.java2d") || cls.startsWith("javax.swing") || cls.startsWith("sun.awt")
			? "java.desktop" : "java.base", cls, method, line);
	}

	/** Swing's thread as Eric's logs show it most: waiting for the AWT lock in a copy to the screen. */
	private static StackTraceElement[] awtLockWait()
	{
		return new StackTraceElement[]{
			jdk("jdk.internal.misc.Unsafe", "park", -2),
			jdk("java.util.concurrent.locks.LockSupport", "park", 194),
			jdk("java.util.concurrent.locks.AbstractQueuedSynchronizer", "acquireQueued", 917),
			jdk("java.util.concurrent.locks.ReentrantLock", "lock", 267),
			jdk("sun.awt.SunToolkit", "awtLock", 234),
			jdk("sun.java2d.pipe.RenderQueue", "lock", 112),
			jdk("sun.java2d.d3d.D3DBlitLoops", "Blit", 248),
			jdk("javax.swing.RepaintManager", "paint", 1323),
			jdk("java.awt.EventDispatchThread", "run", 90),
		};
	}

	@Test
	public void framesSkipTheParkingAndSayWhoseTheyAre()
	{
		final String line = StallSampler.frames(awtLockWait(), ORACLE);
		assertTrue(line, line.startsWith("parked in ReentrantLock.lock; SunToolkit.awtLock:234 < RenderQueue.lock:112"));
		assertFalse(line, line.contains("Unsafe.park"));
		// All the JDK's: the line says so.
		assertTrue(line, line.endsWith(" | first outside the JDK: none"));
		assertEquals("the JDK only (SunToolkit.awtLock)", StallSampler.top(awtLockWait(), ORACLE));

		final StackTraceElement[] game = {
			f(null, "ck", "ah", 4402),
			f(null, "net.runelite.client.plugins.gpu.GpuPlugin", "draw", 812),
			f(null, "net.runelite.client.callback.Hooks", "draw", 300),
			f(null, "com.pvmlogs.oracle.LoadoutOverlay", "render", 90),
			f(null, "com.pvmlogs.SidePanelFold", "text", 40),
			f(null, "dev.thource.runelite.dudewheresmystuff.StoragePanel", "updateItems", 77),
			f(null, "com.formdev.flatlaf.ui.FlatPanelUI", "update", 10),
		};
		final String client = StallSampler.frames(game, ORACLE);
		assertTrue(client, client.startsWith("ck.ah:4402 [the game] < GpuPlugin.draw:812 [RuneLite's gpu plugin]"
			+ " < Hooks.draw:300 [RuneLite] < LoadoutOverlay.render:90 [master] < SidePanelFold.text:40 [slim]"
			+ " < StoragePanel.updateItems:77 [dev.thource.runelite] < FlatPanelUI.update:10 [FlatLaf]"));
		assertFalse(client, client.contains("first outside"));
		assertEquals("ck.ah [the game]", StallSampler.top(game, ORACLE));
		// Master alone (gradlew run on master): its package is com.pvmlogs.
		assertEquals("master", StallSampler.owner("com.pvmlogs.SidePanelFold", "com.pvmlogs"));
		assertEquals("no stack (the thread isn't known yet, or is gone)", StallSampler.frames(null, ORACLE));
	}

	@Test
	public void aDozenFramesAfterTheParking()
	{
		final StackTraceElement[] deep = new StackTraceElement[30];
		deep[0] = jdk("java.lang.Object", "wait", -2);
		for (int i = 1; i < deep.length; i++)
		{
			deep[i] = jdk("sun.java2d.pipe.DrawImage", "step" + i, i);
		}
		deep[25] = f(null, "com.pvmlogs.oracle.PvmPerformancePanel", "apply", 400);
		final String line = StallSampler.frames(deep, ORACLE);
		assertEquals(StallSampler.FRAMES, line.split(" < ").length);
		assertTrue(line, line.startsWith("parked in Object.wait; DrawImage.step1:1"));
		// The caller past the dozen is still named.
		assertTrue(line, line.endsWith(" | first outside the JDK: PvmPerformancePanel.apply:400 [master]"));
	}

	@Test
	public void oneStallASecondAndTwoSamplesEach()
	{
		final StallSampler s = new StallSampler(ORACLE);
		final long t = 10_000 * MS;
		// Not yet 50 ms: nothing.
		assertEquals(0, s.due(t + 40 * MS, t));
		assertEquals(1, s.due(t + 60 * MS, t));
		assertEquals(0, s.due(t + 80 * MS, t));
		assertEquals(2, s.due(t + 210 * MS, t));
		assertEquals(0, s.due(t + 400 * MS, t));
		// Another stall half a second after: counted, not logged.
		final long t2 = t + 500 * MS;
		assertEquals(0, s.due(t2 + 60 * MS, t2));
		assertEquals(0, s.due(t2 + 300 * MS, t2));
		// A second after the first: logged.
		final long t3 = t + 1100 * MS;
		assertEquals(1, s.due(t3 + 60 * MS, t3));
		// At most LOGGED_PER_FIGHT logged.
		for (int i = 0; i < 100; i++)
		{
			final long ti = t + (3 + i) * 1000 * MS;
			s.due(ti + 60 * MS, ti);
		}
		final String summary = s.summary(103, 353 * MS, null);
		assertTrue(summary, summary.startsWith("PERF stalls: 103 waits over 50 ms, the longest 353 ms; 103 sampled"));
		assertTrue(summary, summary.contains("(0 a pause of every thread, " + (103 - StallSampler.LOGGED_PER_FIGHT)
			+ " not logged by the limit of one a second and 40 a fight)"));
		s.reset();
		assertEquals("PERF stalls: none over 50 ms", s.summary(0, 0, null));
	}

	@Test
	public void aPauseOfEveryThreadBlamesNoThread()
	{
		final StallSampler s = new StallSampler(ORACLE);
		final long t = 10_000 * MS;
		assertEquals(1, s.due(t + 230 * MS, t));
		final boolean[] read = {false};
		// The watch and the client's frames both stopped for most of the 230 ms.
		final List<String> lines = s.lines(1, 230 * MS, 228 * MS, 231 * MS, null, () ->
		{
			read[0] = true;
			return awtLockWait();
		}, null);
		assertEquals(1, lines.size());
		assertTrue(lines.get(0), lines.get(0).startsWith("STALL 1: a pause of every thread, at least 230 ms"));
		assertFalse("no stack is read for a pause", read[0]);
		// No second sample of a pause.
		assertEquals(0, s.due(t + 400 * MS, t));
		assertTrue(StallSampler.pause(228 * MS, 231 * MS, 230 * MS));
		// Frames went on: only Swing (and the watch) held.
		assertFalse(StallSampler.pause(228 * MS, 8 * MS, 230 * MS));
		assertFalse(StallSampler.pause(20 * MS, 231 * MS, 230 * MS));
		assertTrue(s.summary(1, 230 * MS, null).contains("(1 a pause of every thread"));
	}

	@Test
	public void theFightsSummaryCountsTheCommonestFrames()
	{
		final StallSampler s = new StallSampler(ORACLE);
		final StackTraceElement[] client = {f(null, "ck", "ah", 4402)};
		long t = 10_000 * MS;
		for (int i = 0; i < 3; i++, t += 2000 * MS)
		{
			assertEquals(1, s.due(t + 60 * MS, t));
			final List<String> lines = s.lines(1, 60 * MS, 20 * MS, 9 * MS, "the debug log's last write took 1.0 ms,"
				+ " ended 5 ms ago", StallSamplerTest::awtLockWait, () -> client);
			assertEquals(3, lines.size());
			assertEquals("STALL " + (i + 1) + ": Swing's queue has waited 60 ms; the watch's own gap 20 ms, the client's"
				+ " frame gap 9 ms; the debug log's last write took 1.0 ms, ended 5 ms ago", lines.get(0));
			assertTrue(lines.get(1), lines.get(1).startsWith("STALL " + (i + 1) + " Swing: parked in ReentrantLock.lock;"));
			assertEquals("STALL " + (i + 1) + " client: ck.ah:4402 [the game]", lines.get(2));
		}
		final String summary = s.summary(4, 120 * MS, "the debug log's writes (RuneLite's executor): 9, the longest"
			+ " 2.0 ms, 300 KB");
		assertEquals("PERF stalls: 4 waits over 50 ms, the longest 120 ms; 3 sampled (0 a pause of every thread, 0 not"
			+ " logged by the limit of one a second and 40 a fight); Swing's thread in: 3x the JDK only"
			+ " (SunToolkit.awtLock); the client thread in: 3x ck.ah [the game]; the debug log's writes (RuneLite's"
			+ " executor): 9, the longest 2.0 ms, 300 KB", summary);
	}
}
