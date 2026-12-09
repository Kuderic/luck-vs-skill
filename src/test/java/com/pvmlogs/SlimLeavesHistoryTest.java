package com.pvmlogs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-240: edition D saves no kills, and leaves a player's existing {@code history.json} (and {@code records.json}, the
 * CSV exports, the install id) exactly as it found them, so the full plugin installed later from {@code master} still
 * has them. Checked against {@code src/main/java}: the only files the plugin names in its data folder are its debug
 * logs, the monster data cache and the rules override; nothing moves or deletes a file there; and no code names a
 * history, records or CSV file.
 */
public class SlimLeavesHistoryTest
{
	// A file named in the data folder: the argument of each joinSegment call.
	private static final Pattern JOIN = Pattern.compile("joinSegment\\(([^;]*?)\\)\\s*[;:)]");
	// What the data folder may hold from edition D.
	private static final List<String> NAMED = Arrays.asList("\"pvm-debug-\" + LocalDateTime.now().format(STAMP) + \".log\"",
		"\"pvm-debug-recent-\" + LocalDateTime.now().format(STAMP) + \".log\"", "\"monsters.json\"", "\"boss-rules.json\"");

	private static String code(Path file) throws IOException
	{
		final String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
		// Comments out: they may tell a file's history.
		return text.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\\n]*", "");
	}

	private static List<Path> sources() throws IOException
	{
		try (Stream<Path> walk = Files.walk(Paths.get("src/main/java")))
		{
			return walk.filter(p -> p.toString().endsWith(".java")).sorted().collect(Collectors.toList());
		}
	}

	@Test
	public void theDataFolderHoldsOnlyLogsTheMonsterCacheAndTheRulesOverride() throws IOException
	{
		final List<String> named = new ArrayList<>();
		for (Path file : sources())
		{
			final Matcher m = JOIN.matcher(code(file));
			while (m.find())
			{
				named.add(m.group(1).trim());
			}
		}
		assertTrue(named.toString(), NAMED.containsAll(named));
		assertTrue(named.toString(), named.containsAll(NAMED));
	}

	@Test
	public void nothingMovesDeletesOrNamesASavedFile() throws IOException
	{
		final List<String> found = new ArrayList<>();
		final Pattern touches = Pattern.compile("\\.(delete|deleteIfExists|moveTo)\\(|\"[^\"\\n]*(history\\.json|history-|records\\.json|records-|\\.csv|"
			+ "install-id)[^\"\\n]*\"");
		for (Path file : sources())
		{
			final Matcher m = touches.matcher(code(file));
			while (m.find())
			{
				found.add(file.getFileName() + ": " + m.group());
			}
		}
		assertEquals(new ArrayList<String>(), found);
	}
}
