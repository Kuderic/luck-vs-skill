package com.pvmlogs;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.Plugin;

/**
 * T-250: the dev client with both editions loaded, for the side-by-side check: this branch's plugin and the full edition's
 * copy that {@link OracleEdition} moved to {@code com.pvmlogs.oracle} ("Luck vs Skill (master)"). Run by
 * {@code ./gradlew runOracle}, which builds the copy first; {@code ./gradlew run} still loads this edition alone.
 * <p>
 * The copy is loaded by name, so this compiles without it.
 */
public class OracleLauncher
{
	static final String ORACLE_PLUGIN = OracleEdition.PACKAGE + ".PvmPerformancePlugin";

	@SuppressWarnings("unchecked")
	public static void main(String[] args) throws Exception
	{
		if (PvmPerformancePluginTest.echoAsked(System.getenv(PvmPerformancePluginTest.ECHO_ENV)))
		{
			System.setProperty(PartyShare.ECHO_PROPERTY, "true");
		}
		final Class<? extends Plugin> oracle = (Class<? extends Plugin>) Class.forName(ORACLE_PLUGIN);
		ExternalPluginManager.loadBuiltin(PvmPerformancePlugin.class, oracle);
		RuneLite.main(args);
	}
}
