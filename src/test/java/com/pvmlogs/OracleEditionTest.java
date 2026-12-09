package com.pvmlogs;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import org.junit.Test;

/** T-250: the full edition's copy for the side-by-side check gets a package and names of its own, or none at all. */
public class OracleEditionTest
{
	private static final String CONFIG = "package com.pvmlogs;\n"
		+ "public interface PvmPerformanceConfig {\n"
		+ "\tString DISPLAY_NAME = \"Luck vs Skill\";\n"
		+ "\tString GROUP = \"luckvsskill\";\n"
		+ "\tString INTERNAL_NAME = \"luck-vs-skill\";\n"
		+ "\tdefault boolean shareWithParty()\n\t{\n\t\treturn true;\n\t}\n"
		+ "}\n";

	private static final String PLUGIN = "package com.pvmlogs;\n"
		+ "import com.pvmlogs.data.Thing;\n"
		+ "class PvmPerformancePlugin {\n"
		+ "\tString icon = \"/com/pvmlogs/panel_icon.png\";\n"
		+ "\tvoid up() { wsClient.registerMessage(LuckVsSkillUpdate.class); wsClient.registerMessage(LuckVsSkillRoom.class); }\n"
		+ "\tpublic void onLuckVsSkillUpdate(LuckVsSkillUpdate u) { LuckVsSkillRoom.Chart c = null; }\n"
		+ "\tString kept = \"com.pvmlogs.oracle stays once\";\n"
		+ "}\n";

	private static Map<String, byte[]> repo(String config)
	{
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("src/main/java/com/pvmlogs/PvmPerformanceConfig.java", config.getBytes(StandardCharsets.UTF_8));
		files.put("src/main/java/com/pvmlogs/PvmPerformancePlugin.java", PLUGIN.getBytes(StandardCharsets.UTF_8));
		files.put("src/main/java/com/pvmlogs/LuckVsSkillUpdate.java",
			"package com.pvmlogs;\nclass LuckVsSkillUpdate {}\n".getBytes(StandardCharsets.UTF_8));
		files.put("src/main/resources/com/pvmlogs/data/boosts.json", "{}".getBytes(StandardCharsets.UTF_8));
		files.put("src/main/resources/runelite-plugin.properties", "x=1".getBytes(StandardCharsets.UTF_8));
		return files;
	}

	private static String text(Map<String, byte[]> out, String path)
	{
		assertTrue(path + " in " + out.keySet(), out.containsKey(path));
		return new String(out.get(path), StandardCharsets.UTF_8);
	}

	@Test
	public void theCopyLivesInItsOwnPackageWithItsOwnNames()
	{
		final Map<String, byte[]> out = OracleEdition.relocate(repo(CONFIG));
		final String config = text(out, "java/com/pvmlogs/oracle/PvmPerformanceConfig.java");
		assertTrue(config, config.startsWith("package com.pvmlogs.oracle;"));
		assertTrue(config, config.contains("DISPLAY_NAME = \"Luck vs Skill (master)\";"));
		assertTrue(config, config.contains("GROUP = \"luckvsskilloracle\";"));
		assertTrue(config, config.contains("INTERNAL_NAME = \"luck-vs-skill-oracle\";"));
		assertTrue(config, config.contains("return false;"));
		assertFalse(config, config.contains("return true;"));

		final String plugin = text(out, "java/com/pvmlogs/oracle/PvmPerformancePlugin.java");
		assertTrue(plugin, plugin.contains("import com.pvmlogs.oracle.data.Thing;"));
		assertTrue(plugin, plugin.contains("\"/com/pvmlogs/oracle/panel_icon.png\""));
		// RuneLite keys a party message type by its simple name, and its event bus wants on<Type>.
		assertTrue(plugin, plugin.contains("registerMessage(OracleLuckVsSkillUpdate.class)"));
		assertTrue(plugin, plugin.contains("registerMessage(OracleLuckVsSkillRoom.class)"));
		assertTrue(plugin, plugin.contains("public void onOracleLuckVsSkillUpdate(OracleLuckVsSkillUpdate u)"));
		assertTrue(plugin, plugin.contains("OracleLuckVsSkillRoom.Chart"));
		assertTrue(plugin, plugin.contains("\"com.pvmlogs.oracle stays once\""));
		assertTrue(text(out, "java/com/pvmlogs/oracle/OracleLuckVsSkillUpdate.java").contains("class OracleLuckVsSkillUpdate"));

		assertEquals("{}", text(out, "resources/com/pvmlogs/oracle/data/boosts.json"));
		assertEquals("files outside com/pvmlogs stay out", 4, out.size());
	}

	@Test
	public void aNameItCantChangeStopsTheCopy()
	{
		for (String broken : new String[]{
			CONFIG.replace("\"luckvsskill\"", "\"something\""),
			CONFIG.replace("\"luck-vs-skill\"", "\"x\""),
			CONFIG.replace("\"Luck vs Skill\"", "\"y\""),
			CONFIG.replace("return true;", "return false;"),
		})
		{
			try
			{
				OracleEdition.relocate(repo(broken));
				fail("copied without its own names:\n" + broken);
			}
			catch (IllegalStateException expected)
			{
				assertTrue(expected.getMessage(), expected.getMessage().startsWith("OracleEdition:"));
			}
		}
	}

	@Test
	public void theCopySaysWhichCommitItCameFrom()
	{
		final String info = new String(OracleEdition.buildInfo("origin/master", "abc1234", "2026-12-08T17:47:14-06:00",
			"2026-12-09T07:00:00Z"), StandardCharsets.UTF_8);
		assertTrue(info, info.contains("\ncommit=abc1234\n"));
		assertTrue(info, info.contains("\nbranch=origin/master\n"));
		assertTrue(info, info.contains("\ndirtyFiles=0\n"));
		assertTrue(info, info.contains("\ncommitTime=2026-12-08T17:47:14-06:00\n"));
	}
}
