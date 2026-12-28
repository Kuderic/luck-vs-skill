package com.pvmlogs;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class PvmPerformancePluginTest
{
	/**
	 * T-209: the environment variable this launcher sets {@link PartyShare#ECHO_PROPERTY} from: the loopback is off unless
	 * it's {@code true}, since in a real party it shows your own damage beside your own (Eric, 2026-11-10: 56% beside 56%).
	 */
	static final String ECHO_ENV = "LUCKVSSKILL_PARTY_ECHO";

	/** T-209, here since T-320 (only the launchers ask): whether {@link #ECHO_ENV} is {@code true} (or 1). */
	static boolean echoAsked(String env)
	{
		final String v = env == null ? "" : env.trim();
		return "true".equalsIgnoreCase(v) || "1".equals(v);
	}

	public static void main(String[] args) throws Exception
	{
		// T-124's dev loopback: your own party update shown back as "You (echo)", so one client can test the Party card.
		// T-209: opt-in, since in a real party it shows your own damage twice: only with LUCKVSSKILL_PARTY_ECHO=true in the
		// environment (docs/DEVELOPING.md). Only this launcher can set it; a hub build ignores it.
		if (echoAsked(System.getenv(ECHO_ENV)))
		{
			System.setProperty(PartyShare.ECHO_PROPERTY, "true");
		}
		ExternalPluginManager.loadBuiltin(PvmPerformancePlugin.class);
		RuneLite.main(args);
	}
}
