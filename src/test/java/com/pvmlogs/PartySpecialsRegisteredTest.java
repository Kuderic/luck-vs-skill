package com.pvmlogs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/**
 * T-254: RuneLite's party client drops a message whose type nobody registered, so a party member's special reached the
 * drain tracking only when RuneLite's Special Attack Counter or Better Party Defence was on in this client. The plugin
 * registers the type itself at startup, and never unregisters it: that would stop the counter's while it runs.
 */
public class PartySpecialsRegisteredTest
{
	@Test
	public void thePluginRegistersSpecialCounterUpdateAndNeverUnregistersIt() throws Exception
	{
		final String plugin = new String(Files.readAllBytes(Paths.get("src/main/java/com/pvmlogs/PvmPerformancePlugin.java")),
			StandardCharsets.UTF_8);
		final String startUp = plugin.substring(plugin.indexOf("protected void startUp()"),
			plugin.indexOf("protected void shutDown()"));
		assertTrue(startUp.contains("wsClient.registerMessage(SpecialCounterUpdate.class);"));
		assertFalse(plugin.contains("unregisterMessage(SpecialCounterUpdate.class)"));
		assertTrue(plugin.contains("public void onSpecialCounterUpdate(SpecialCounterUpdate event)"));
	}
}
