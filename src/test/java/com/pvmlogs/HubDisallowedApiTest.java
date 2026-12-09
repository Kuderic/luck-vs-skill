package com.pvmlogs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.game.ItemManager;
import okhttp3.OkHttpClient;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * T-233: the Plugin Hub packager's "plugin uses terminally deprecated APIs" check, over our compiled classes.
 * <p>
 * <b>The packager</b> ({@code runelite/plugin-hub-tooling} at {@code c9e2fb4}, 2026-11-18, the newest on 2026-12-08):
 * {@code package/.../Plugin.java} records every API the plugin's code refers to (its {@code apirecorder}, a javac
 * plugin) and fails the build with that message, and each matching entry's comment, when one is in {@code
 * disallowed-apis.txt}. That file is copied unchanged as {@code hub-disallowed-apis.txt} beside this test (BSD-2, Adam
 * and Abex); when the tooling's copy changes, copy it again. Its format, as {@code API.parseCommented} reads it:
 * {@code #} lines are the comment for the entries after them; an entry is a class ({@code Lpkg/Name;} and its
 * modifiers), a method ({@code Lpkg/Name;.name(args)ret:modifiers}) or a field, or {@code /regex/} over all of those.
 * <p>
 * <b>Here</b> the references are read from the class files' constant pools (every class, method and field they name,
 * and every class in a descriptor) instead of javac's trees, and compared without the modifier letters, which name the
 * same member either way. Our own classes and the JDK's are left out, as the recorder leaves them out. What the class
 * files can't show (a constant inlined from another class) the source rules in {@link ForbiddenApiTest} still look for
 * by name.
 */
public class HubDisallowedApiTest
{
	@Test
	public void pluginCodeUsesNoTerminallyDeprecatedApi() throws IOException, URISyntaxException
	{
		final Map<Pattern, String> disallowed = disallowedApis();
		final Path classes = Paths.get(PvmPerformancePlugin.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		final List<Path> files;
		try (Stream<Path> walk = Files.walk(classes))
		{
			files = walk.filter(p -> p.toString().endsWith(".class")).sorted().collect(Collectors.toList());
		}
		assertTrue("too few classes in " + classes + ": " + files.size(), files.size() > 100);
		final List<String> found = new ArrayList<>();
		for (Path f : files)
		{
			found.addAll(violations(classes.relativize(f).toString(), references(Files.readAllBytes(f)), disallowed));
		}
		assertTrue("plugin uses terminally deprecated APIs (the Plugin Hub's build fails on these):\n"
			+ String.join("\n", found), found.isEmpty());
	}

	/** The check itself, on a class made to break it: what the packager rejected on 2026-12-08, and the rest. */
	@Test
	public void theCheckCatchesTheFreshGsonTheHubRejected() throws IOException
	{
		final Map<Pattern, String> disallowed = disallowedApis();
		final String cls = Breaks.class.getName().replace('.', '/') + ".class";
		final byte[] bytes;
		try (InputStream in = Breaks.class.getClassLoader().getResourceAsStream(cls))
		{
			assertNotNull(cls, in);
			bytes = readAll(in);
		}
		final String found = String.join("\n", violations("Breaks", references(bytes), disallowed));
		for (String ref : new String[]{
			"Lcom/google/gson/GsonBuilder;.<init>()V", "Lcom/google/gson/Gson;.<init>()V",
			"Lokhttp3/OkHttpClient;.<init>()V", "Lokhttp3/OkHttpClient$Builder;.<init>()V",
			"Lnet/runelite/client/chat/ChatMessageManager;.update(Lnet/runelite/api/MessageNode;)V",
			"Lnet/runelite/client/game/ItemManager;.getItemStats(IZ)Lnet/runelite/http/api/item/ItemStats;"})
		{
			assertTrue("should be caught: " + ref + "\n" + found, found.contains(ref));
		}
		assertTrue(found, found.contains("Do not create fresh Gson instances, always @Inject the client's Gson."));
		// What the plugin does instead: the client's Gson, customised.
		assertEquals("", String.join("\n", violations("Allowed", references(bytesOf(Allowed.class)), disallowed)));
	}

	/** The list's every entry and regex read, each with its comment, as the packager reads it. */
	@Test
	public void theListReadsAsThePackagerReadsIt() throws IOException
	{
		final Map<Pattern, String> disallowed = disallowedApis();
		assertEquals("entries in hub-disallowed-apis.txt (c9e2fb4)", 29, disallowed.size());
		assertEquals("Do not create fresh Gson instances, always @Inject the client's Gson.\n"
				+ "You can customize it by calling .newBuilder() on it",
			comment(disallowed, "Lcom/google/gson/GsonBuilder;.<init>()V"));
		assertEquals("Use ComponentID or InterfaceID instead of WidgetInfo or WidgetID",
			comment(disallowed, "Lnet/runelite/api/widgets/WidgetInfo;"));
		assertEquals("Use ComponentID or InterfaceID instead of WidgetInfo or WidgetID",
			comment(disallowed, "Lnet/runelite/api/widgets/WidgetID$1;.x:I"));
	}

	// ---- the list ----

	/**
	 * Each entry, as a pattern over a reference without its modifier letters, to its comment (the entry itself when it
	 * has none), as {@code API.parseCommented}: consecutive {@code #} lines make one comment, which an entry ends.
	 */
	static Map<Pattern, String> disallowedApis() throws IOException
	{
		final Map<Pattern, String> out = new LinkedHashMap<>();
		try (InputStream in = HubDisallowedApiTest.class.getResourceAsStream("hub-disallowed-apis.txt"))
		{
			assertNotNull("hub-disallowed-apis.txt", in);
			final BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			String comment = "";
			boolean clearComment = true;
			for (String line; (line = br.readLine()) != null; )
			{
				if (line.trim().isEmpty())
				{
					continue;
				}
				if (line.startsWith("#"))
				{
					if (clearComment)
					{
						clearComment = false;
						comment = "";
					}
					else
					{
						comment += "\n";
					}
					comment += line.substring(1).trim();
					continue;
				}
				clearComment = true;
				final String entry = line.trim();
				final Pattern p = entry.startsWith("/")
					? Pattern.compile(entry.substring(1, entry.length() - 1))
					: Pattern.compile(Pattern.quote(withoutModifiers(entry)));
				out.put(p, comment.isEmpty() ? entry : comment);
			}
		}
		return out;
	}

	private static final Pattern METHOD = Pattern.compile("^(L[^;]+;\\.[^(:]+\\([^)]*\\)[^:]*):.*$");
	private static final Pattern FIELD = Pattern.compile("^(L[^;]+;\\.[^(:]+:[^:]+):.*$");
	private static final Pattern CLASS = Pattern.compile("^(L[^;]+;)[a-z]*$");

	/** {@code Lx;.m(I)V:b} to {@code Lx;.m(I)V}, {@code Lx;.f:I:bsf:3} to {@code Lx;.f:I}, {@code Lx;b} to {@code Lx;}. */
	static String withoutModifiers(String entry)
	{
		for (Pattern p : new Pattern[]{METHOD, FIELD, CLASS})
		{
			final Matcher m = p.matcher(entry);
			if (m.matches())
			{
				return m.group(1);
			}
		}
		return entry;
	}

	private static String comment(Map<Pattern, String> disallowed, String ref)
	{
		for (Map.Entry<Pattern, String> e : disallowed.entrySet())
		{
			if (matches(e.getKey(), ref))
			{
				return e.getValue();
			}
		}
		return null;
	}

	private static boolean matches(Pattern p, String ref)
	{
		// An exact entry matches the whole reference; a regex, as the packager's find over the recorded strings.
		return p.pattern().startsWith("\\Q") ? p.matcher(ref).matches() : p.matcher(ref).find();
	}

	/** "file: reference: comment" for each reference the list names. */
	static List<String> violations(String file, Set<String> refs, Map<Pattern, String> disallowed)
	{
		final List<String> out = new ArrayList<>();
		for (String ref : refs)
		{
			final String c = comment(disallowed, ref);
			if (c != null)
			{
				out.add(file + ": " + ref + ": " + c.replace("\n", " "));
			}
		}
		return out;
	}

	// ---- the class files ----

	private static final Pattern DESCRIPTOR_CLASS = Pattern.compile("L[\\w/$]+;");

	/**
	 * Every class, method and field a class file names in its constant pool, as {@code Lpkg/Name;}, {@code
	 * Lpkg/Name;.name(args)ret} and {@code Lpkg/Name;.name:type}, and every class in a descriptor or signature; the JDK's
	 * and our own left out.
	 */
	static Set<String> references(byte[] classFile) throws IOException
	{
		final DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(classFile));
		if (in.readInt() != 0xCAFEBABE)
		{
			throw new IOException("not a class file");
		}
		in.readUnsignedShort();
		in.readUnsignedShort();
		final int count = in.readUnsignedShort();
		final Object[] pool = new Object[count];
		final int[] tags = new int[count];
		for (int i = 1; i < count; i++)
		{
			final int tag = in.readUnsignedByte();
			tags[i] = tag;
			switch (tag)
			{
				case 1: // Utf8
					pool[i] = in.readUTF();
					break;
				case 7: // Class
				case 8: // String
				case 16: // MethodType
				case 19: // Module
				case 20: // Package
					pool[i] = new int[]{in.readUnsignedShort()};
					break;
				case 9: // Fieldref
				case 10: // Methodref
				case 11: // InterfaceMethodref
				case 12: // NameAndType
				case 17: // Dynamic
				case 18: // InvokeDynamic
					pool[i] = new int[]{in.readUnsignedShort(), in.readUnsignedShort()};
					break;
				case 15: // MethodHandle
					pool[i] = new int[]{in.readUnsignedByte(), in.readUnsignedShort()};
					break;
				case 3: // Integer
				case 4: // Float
					in.readInt();
					break;
				case 5: // Long
				case 6: // Double
					in.readLong();
					i++;
					break;
				default:
					throw new IOException("constant pool tag " + tag);
			}
		}
		final Set<String> refs = new TreeSet<>();
		for (int i = 1; i < count; i++)
		{
			switch (tags[i])
			{
				case 7:
				{
					final String name = (String) pool[((int[]) pool[i])[0]];
					if (!name.startsWith("["))
					{
						refs.add("L" + name + ";");
					}
					break;
				}
				case 9:
				case 10:
				case 11:
				{
					final int[] ref = (int[]) pool[i];
					String owner = (String) pool[((int[]) pool[ref[0]])[0]];
					if (owner.startsWith("["))
					{
						continue;
					}
					final int[] nat = (int[]) pool[ref[1]];
					final String name = (String) pool[nat[0]];
					final String desc = (String) pool[nat[1]];
					refs.add("L" + owner + ";." + name + (tags[i] == 9 ? ":" + desc : desc));
					break;
				}
				case 1:
				{
					final Matcher m = DESCRIPTOR_CLASS.matcher((String) pool[i]);
					while (m.find())
					{
						refs.add(m.group());
					}
					break;
				}
				default:
					break;
			}
		}
		refs.removeIf(r -> !recorded(r));
		return refs;
	}

	/** What the recorder keeps: classes from the plugin's classpath, not the JDK's and not the plugin's own. */
	private static boolean recorded(String ref)
	{
		final String cls = ref.substring(1, ref.indexOf(';'));
		if (cls.startsWith("com/pvmlogs/"))
		{
			return false;
		}
		return ClassLoader.getPlatformClassLoader().getResource(cls + ".class") == null;
	}

	private static byte[] bytesOf(Class<?> c) throws IOException
	{
		try (InputStream in = c.getClassLoader().getResourceAsStream(c.getName().replace('.', '/') + ".class"))
		{
			assertNotNull(c.getName(), in);
			return readAll(in);
		}
	}

	private static byte[] readAll(InputStream in) throws IOException
	{
		final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		final byte[] buf = new byte[8192];
		for (int n; (n = in.read(buf)) > 0; )
		{
			out.write(buf, 0, n);
		}
		return out.toByteArray();
	}

	/** Test code, never run: it breaks the packager's rules, written fully qualified as BossRecords was. */
	@SuppressWarnings("unused")
	private static final class Breaks
	{
		Object all(ChatMessageManager chat, ItemManager items)
		{
			chat.update(null);
			items.getItemStats(1, false);
			new OkHttpClient();
			new OkHttpClient.Builder();
			new com.google.gson.Gson();
			return new com.google.gson.GsonBuilder().serializeSpecialFloatingPointValues().create();
		}
	}

	/** Test code, never run: what the plugin does instead. */
	@SuppressWarnings("unused")
	private static final class Allowed
	{
		Gson customised(Gson clientGson, OkHttpClient clientHttp, ItemManager items)
		{
			clientHttp.newBuilder().build();
			items.getItemStats(1);
			final GsonBuilder b = clientGson.newBuilder();
			return b.serializeSpecialFloatingPointValues().create();
		}
	}
}
