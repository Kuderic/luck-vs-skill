package com.pvmlogs;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * T-250: the full edition (another branch's {@code src/main}, {@code master} by default) made loadable beside this one in
 * one dev client, for the side-by-side check. Dev only: it lives in the tests, and nothing of it is in what the Plugin
 * Hub builds.
 * <p>
 * Both editions name every class {@code com.pvmlogs.*}, so one JVM can't hold both. This moves the other edition's
 * sources and resources to {@code com.pvmlogs.oracle} and gives it names of its own:
 * <ul>
 * <li>{@link PvmPerformanceConfig#DISPLAY_NAME} "Luck vs Skill (master)", so the plugin list and the sidebar tell them
 * apart;</li>
 * <li>its own settings group ({@link #GROUP}) and internal name ({@link #INTERNAL_NAME}), so its settings and its data
 * folder ({@code ~/.runelite/plugin-data/luck-vs-skill-oracle/}) never touch the real ones;</li>
 * <li>its party messages renamed ({@code OracleLuckVsSkillUpdate}, {@code OracleLuckVsSkillRoom}, and their
 * {@code on...} handlers, which RuneLite's event bus requires to be named after the type): RuneLite keys a party
 * message type by its simple name, so with the same names the two would unregister each other's types at shutdown and
 * one would take the other's incoming messages;</li>
 * <li>Share with my RuneLite party off by default, so the dev copy sends nothing a friend's client would only drop.</li>
 * </ul>
 * Each rename must match exactly where it's expected, or this stops: a silent miss would let the copy write into the
 * real settings or folder. Also writes the copy's {@code build-info.properties}, naming the commit it was made from, so
 * its debug log's first line says which build of the full edition wrote it.
 * <p>
 * {@code build.gradle}'s {@code oracleSource} task runs it on {@code git archive}'s zip of the other branch.
 */
public final class OracleEdition
{
	static final String PACKAGE = "com.pvmlogs.oracle";
	static final String DISPLAY_NAME = "Luck vs Skill (master)";
	static final String GROUP = "luckvsskilloracle";
	static final String INTERNAL_NAME = "luck-vs-skill-oracle";

	private static final String JAVA = "src/main/java/com/pvmlogs/";
	private static final String RESOURCES = "src/main/resources/com/pvmlogs/";
	private static final Pattern PACKAGE_NAME = Pattern.compile("\\bcom\\.pvmlogs\\b(?!\\.oracle\\b)");
	private static final Pattern PACKAGE_PATH = Pattern.compile("\\bcom/pvmlogs\\b(?!/oracle\\b)");
	private static final Pattern MESSAGE_TYPE = Pattern.compile("\\b(on)?(LuckVsSkillUpdate|LuckVsSkillRoom)\\b");
	private static final Pattern SHARE_DEFAULT = Pattern.compile(
		"(default boolean shareWithParty\\(\\)\\s*\\{\\s*return )true;");

	private OracleEdition()
	{
	}

	/** {@code args}: the zip, the output folder, the ref, its commit (short hash) and its commit time. */
	public static void main(String[] args) throws IOException
	{
		if (args.length != 5)
		{
			throw new IllegalArgumentException("usage: OracleEdition <zip> <out> <ref> <commit> <commitTime>");
		}
		final Map<String, byte[]> files;
		try (InputStream in = Files.newInputStream(Paths.get(args[0])))
		{
			files = unzip(in);
		}
		final Map<String, byte[]> out = relocate(files);
		out.put("resources/com/pvmlogs/oracle/build-info.properties", buildInfo(args[2], args[3], args[4],
			java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).withNano(0).toString()));
		final Path root = Paths.get(args[1]);
		write(root, out);
		System.out.println("OracleEdition: " + args[2] + " (" + args[3] + ") as " + PACKAGE + ", " + out.size()
			+ " files in " + root);
	}

	static Map<String, byte[]> unzip(InputStream in) throws IOException
	{
		final Map<String, byte[]> files = new LinkedHashMap<>();
		try (ZipInputStream zip = new ZipInputStream(in))
		{
			for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry())
			{
				if (!e.isDirectory())
				{
					final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
					final byte[] buffer = new byte[8192];
					for (int n = zip.read(buffer); n > 0; n = zip.read(buffer))
					{
						bytes.write(buffer, 0, n);
					}
					files.put(e.getName(), bytes.toByteArray());
				}
			}
		}
		return files;
	}

	/**
	 * The other edition's files, by their path in its repo, moved and renamed: {@code java/com/pvmlogs/oracle/...} and
	 * {@code resources/com/pvmlogs/oracle/...}. Files outside {@code com/pvmlogs} are left out.
	 */
	static Map<String, byte[]> relocate(Map<String, byte[]> files)
	{
		final Map<String, byte[]> out = new LinkedHashMap<>();
		int config = 0;
		int shares = 0;
		for (Map.Entry<String, byte[]> f : files.entrySet())
		{
			final String path = f.getKey();
			if (path.startsWith(JAVA) && path.endsWith(".java"))
			{
				String source = new String(f.getValue(), StandardCharsets.UTF_8);
				source = PACKAGE_PATH.matcher(PACKAGE_NAME.matcher(source).replaceAll(PACKAGE)).replaceAll("com/pvmlogs/oracle");
				source = MESSAGE_TYPE.matcher(source).replaceAll("$1Oracle$2");
				String name = path.substring(JAVA.length());
				if (name.equals("PvmPerformanceConfig.java"))
				{
					config++;
					source = constant(source, "DISPLAY_NAME", "Luck vs Skill", DISPLAY_NAME);
					source = constant(source, "GROUP", "luckvsskill", GROUP);
					source = constant(source, "INTERNAL_NAME", "luck-vs-skill", INTERNAL_NAME);
					final Matcher share = SHARE_DEFAULT.matcher(source);
					if (share.find())
					{
						shares++;
						source = share.replaceFirst("$1false;");
					}
				}
				name = MESSAGE_TYPE.matcher(name).replaceAll("$1Oracle$2");
				out.put("java/com/pvmlogs/oracle/" + name, source.getBytes(StandardCharsets.UTF_8));
			}
			else if (path.startsWith(RESOURCES))
			{
				out.put("resources/com/pvmlogs/oracle/" + path.substring(RESOURCES.length()), f.getValue());
			}
		}
		if (config != 1 || shares != 1)
		{
			throw new IllegalStateException("OracleEdition: expected one PvmPerformanceConfig.java with a "
				+ "shareWithParty() default, found " + config + " and " + shares);
		}
		return out;
	}

	/** {@code String NAME = "from";} made {@code String NAME = "to";}, which must be there exactly once. */
	static String constant(String source, String name, String from, String to)
	{
		final String old = "String " + name + " = \"" + from + "\";";
		final int at = source.indexOf(old);
		if (at < 0 || source.indexOf(old, at + 1) >= 0)
		{
			throw new IllegalStateException("OracleEdition: PvmPerformanceConfig." + name + " isn't \"" + from
				+ "\" exactly once, so the copy can't be given a name of its own");
		}
		return source.substring(0, at) + "String " + name + " = \"" + to + "\";" + source.substring(at + old.length());
	}

	/** The copy's {@code build-info.properties}, in the format {@code build.gradle}'s {@code buildInfo} writes. */
	static byte[] buildInfo(String ref, String commit, String commitTime, String buildTime)
	{
		final List<String> lines = new ArrayList<>();
		lines.add("# Written by OracleEdition (T-250) for the dev copy of " + ref + "; read by its BuildInfo.");
		lines.add("commit=" + commit);
		lines.add("branch=" + ref);
		lines.add("dirtyFiles=0");
		lines.add("commitTime=" + commitTime);
		lines.add("buildTime=" + buildTime);
		return (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
	}

	private static void write(Path root, Map<String, byte[]> files) throws IOException
	{
		if (Files.exists(root))
		{
			try (java.util.stream.Stream<Path> walk = Files.walk(root))
			{
				final List<Path> old = new ArrayList<>();
				walk.forEach(old::add);
				for (int i = old.size() - 1; i >= 0; i--)
				{
					Files.delete(old.get(i));
				}
			}
		}
		for (Map.Entry<String, byte[]> f : files.entrySet())
		{
			final Path file = root.resolve(f.getKey());
			Files.createDirectories(file.getParent());
			Files.write(file, f.getValue());
		}
	}
}
