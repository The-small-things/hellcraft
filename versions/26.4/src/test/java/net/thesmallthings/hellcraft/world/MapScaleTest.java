package net.thesmallthings.hellcraft.world;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The circle size can change while the game runs ({@link MapScale#use}): every class that works something out from the
 * map's size must then hold exactly what a fresh start at the new size would. Each check loads the mod's classes afresh
 * (their own class loader, the starting size from the {@code hellcraft.mapScale} property), once started at the size and
 * once started at the default, used a little, then changed to it, and compares every static field of every class and the
 * answers of the map's own functions (world and world.terrain) at points across the map.
 */
class MapScaleTest {
	static final String PKG = "net.thesmallthings.hellcraft.";
	/** Functions not to call: they change things, or start the game's machinery. */
	static final List<String> SKIP = List.of("register", "tick", "use", "forget", "rescale", "onChange", "main", "send", "build",
			"ensure", "selfTest", "forgetCaches", "forgetAll", "reset", "clear", "set", "put", "add", "remove", "load", "save");

	static Path classes;

	@BeforeAll
	static void bootstrap() {
		net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
		classes = Path.of(System.getProperty("hellcraft.classes", "build/classes/java/main"));
	}

	/** Loads the mod's classes afresh, child-first, from a folder of classes. */
	static final class Fresh extends URLClassLoader {
		Fresh(Path dir) throws Exception {
			super(new URL[]{dir.toUri().toURL()}, MapScaleTest.class.getClassLoader());
		}

		@Override
		protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
			if (name.startsWith(PKG) && !name.startsWith(PKG + "world.MapScaleTest")) {
				synchronized (getClassLoadingLock(name)) {
					Class<?> c = findLoadedClass(name);
					if (c == null) {
						try {
							c = findClass(name);
						} catch (ClassNotFoundException e) {
							return super.loadClass(name, resolve);
						}
					}
					return c;
				}
			}
			return super.loadClass(name, resolve);
		}
	}

	static List<String> names(Path root) throws Exception {
		List<String> out = new ArrayList<>();
		try (Stream<Path> s = Files.walk(root)) {
			s.filter(p -> p.toString().endsWith(".class")).forEach(p -> out.add(root.relativize(p).toString().replace('/', '.').replace(".class", "")));
		}
		out.sort(null);
		return out;
	}

	/** Every class loaded at a starting size, then (if `then` > 0) put through {@link MapScale#use} to it. */
	static Map<String, String> state(Path dir, double start, double then, boolean warm) throws Exception {
		System.setProperty("hellcraft.mapScale", Double.toString(start));
		try {
			ClassLoader loader = new Fresh(dir);
			List<String> names = names(dir);
			List<Class<?>> loaded = new ArrayList<>();
			for (String n : names) {
				try {
					loaded.add(Class.forName(n, true, loader));
				} catch (Throwable t) {
					// needs the running game (registries): not a class of the map
				}
			}
			if (warm) {
				calls(loaded, start);
			}
			if (then > 0) {
				loader.loadClass(PKG + "world.MapScale").getMethod("use", double.class).invoke(null, then);
			}
			// both sides used at the size compared, so caches filled as they're needed are filled alike
			Map<String, String> answers = calls(loaded, then > 0 ? then : start);
			Map<String, String> out = new TreeMap<>();
			for (Class<?> c : loaded) {
				Field[] fs;
				try {
					fs = c.getDeclaredFields();
				} catch (Throwable t) {
					continue;
				}
				for (Field f : fs) {
					if (!Modifier.isStatic(f.getModifiers()) || f.getName().startsWith("$") || c.getSimpleName().equals("MapMemo")) {
						continue;
					}
					try {
						f.setAccessible(true);
						out.put(c.getName() + "." + f.getName(), show(f.get(null), 0, new IdentityHashMap<>()));
					} catch (Throwable t) {
						out.put(c.getName() + "." + f.getName(), "?" + t.getClass().getSimpleName());
					}
				}
			}
			out.putAll(answers);
			return out;
		} finally {
			System.clearProperty("hellcraft.mapScale");
		}
	}

	/** The answers of the map's functions at points across a map of this size. */
	static Map<String, String> calls(List<Class<?>> loaded, double size) {
		double[][] points = new double[96][];
		for (int i = 0; i < points.length; i++) {
			double f = (i % 24) / 23.0 * 1.02;
			double a = i * 2.39996;
			double r = f * 3500 * size;
			points[i] = new double[]{Math.cos(a) * r, Math.sin(a) * r, (i * 37) % 200 - 60};
		}
		Map<String, String> out = new TreeMap<>();
		for (Class<?> c : loaded) {
			String pkg = c.getPackageName();
			if (!pkg.equals(PKG + "world") && !pkg.equals(PKG + "world.terrain") || c.getSimpleName().equals("MapMemo")) {
				continue;
			}
			Method[] ms;
			try {
				ms = c.getDeclaredMethods();
			} catch (Throwable t) {
				continue;
			}
			for (Method m : ms) {
				if (!Modifier.isStatic(m.getModifiers()) || m.getReturnType() == void.class || m.isSynthetic()
						|| SKIP.stream().anyMatch(s -> m.getName().startsWith(s))) {
					continue;
				}
				Class<?>[] ps = m.getParameterTypes();
				if (ps.length > 3 || Stream.of(ps).anyMatch(p -> p != double.class && p != int.class)) {
					continue;
				}
				m.setAccessible(true);
				StringBuilder b = new StringBuilder();
				int tries = ps.length == 0 ? 1 : points.length;
				for (int i = 0; i < tries; i++) {
					Object[] args = new Object[ps.length];
					for (int k = 0; k < ps.length; k++) {
						double v = ps.length == 1 && ps[0] == int.class ? i % 12 : points[i][k];
						args[k] = ps[k] == int.class ? (Object) (int) Math.floor(v) : (Object) v;
					}
					try {
						b.append(show(m.invoke(null, args), 0, new IdentityHashMap<>())).append(';');
					} catch (Throwable t) {
						Throwable cause = t.getCause() != null ? t.getCause() : t;
						b.append('!').append(cause.getClass().getSimpleName()).append(';');
					}
				}
				out.put(c.getName() + "#" + m.getName() + List.of(ps).toString(), b.toString());
			}
		}
		return out;
	}

	static String show(Object o, int depth, IdentityHashMap<Object, Boolean> seen) {
		if (o == null) {
			return "null";
		}
		if (depth > 6) {
			return "...";
		}
		Class<?> c = o.getClass();
		if (o instanceof Double d) {
			return Double.toString(Math.round(d * 1e6) / 1e6);
		}
		if (o instanceof Float d) {
			return Double.toString(Math.round(d * 1e4) / 1e4);
		}
		if (o instanceof Number || o instanceof Boolean || o instanceof Character || o instanceof String) {
			return String.valueOf(o);
		}
		if (c.isSynthetic() || c.getName().contains("$$Lambda") || o instanceof ThreadLocal<?> || o instanceof Thread) {
			return "lambda";
		}
		if (seen.put(o, true) != null) {
			return "<again>";
		}
		if (c.isArray()) {
			StringBuilder b = new StringBuilder("[");
			int len = Array.getLength(o);
			for (int i = 0; i < Math.min(len, 600); i++) {
				b.append(show(Array.get(o, i), depth + 1, seen)).append(',');
			}
			return b.append(']').toString();
		}
		if (o instanceof Collection<?> col) {
			StringBuilder b = new StringBuilder("{");
			int i = 0;
			for (Object e : col) {
				if (i++ > 600) {
					break;
				}
				b.append(show(e, depth + 1, seen)).append(',');
			}
			return b.append('}').toString();
		}
		if (o instanceof Map<?, ?> m) {
			// hashed maps in key order, so the order things were added in doesn't matter
			List<String> entries = new ArrayList<>();
			for (Map.Entry<?, ?> e : m.entrySet()) {
				entries.add(show(e.getKey(), depth + 1, seen) + "=" + show(e.getValue(), depth + 1, new IdentityHashMap<>()));
			}
			if (!(m instanceof java.util.SortedMap<?, ?> || m instanceof java.util.LinkedHashMap<?, ?> || m instanceof java.util.EnumMap<?, ?>)) {
				entries.sort(null);
			}
			return "{" + String.join(",", entries.subList(0, Math.min(entries.size(), 600))) + "}";
		}
		if (!c.getName().startsWith(PKG)) {
			String s = String.valueOf(o);
			return s.matches("(?s).*@[0-9a-f]{4,}.*") ? c.getSimpleName() : s;
		}
		StringBuilder b = new StringBuilder(c.getSimpleName()).append(c.isEnum() ? ":" + ((Enum<?>) o).name() : "").append('(');
		for (Class<?> k = c; k != null && k.getName().startsWith(PKG); k = k.getSuperclass()) {
			for (Field f : k.getDeclaredFields()) {
				if (Modifier.isStatic(f.getModifiers())) {
					continue;
				}
				try {
					f.setAccessible(true);
					b.append(f.getName()).append('=').append(show(f.get(o), depth + 1, seen)).append(';');
				} catch (Throwable t) {
					b.append(f.getName()).append("=?;");
				}
			}
		}
		return b.append(')').toString();
	}

	static String differences(Map<String, String> want, Map<String, String> got) {
		StringBuilder out = new StringBuilder();
		for (Map.Entry<String, String> e : want.entrySet()) {
			if (!e.getValue().equals(got.get(e.getKey()))) {
				out.append(e.getKey()).append('\n');
			}
		}
		return out.toString();
	}

	private static void sameAsFresh(double size) throws Exception {
		Map<String, String> fresh = state(classes, size, 0, false);
		Map<String, String> changed = state(classes, MapScale.DEFAULT, size, true);
		assertTrue(fresh.size() > 500, "too few values compared: " + fresh.size());
		assertEquals("", differences(fresh, changed), "values that differ from a fresh start after changing the circle size to " + size);
	}

	@Test
	void smallIsAsIfFresh() throws Exception {
		sameAsFresh(1.5);
	}

	@Test
	void mediumIsAsIfFresh() throws Exception {
		sameAsFresh(2.0);
	}

	@Test
	void customIsAsIfFresh() throws Exception {
		sameAsFresh(2.35);
	}

	@Test
	void sizesSnapToTheSlider() {
		org.junit.jupiter.api.Assertions.assertEquals(2.5, MapScale.clamp(2.5));
		org.junit.jupiter.api.Assertions.assertEquals(2.35, MapScale.clamp(2.3501));
		org.junit.jupiter.api.Assertions.assertEquals(MapScale.MIN, MapScale.clamp(0.4));
		org.junit.jupiter.api.Assertions.assertEquals(MapScale.MAX, MapScale.clamp(9));
		org.junit.jupiter.api.Assertions.assertEquals("Large", MapScale.label(2.5));
		org.junit.jupiter.api.Assertions.assertEquals("Custom 2.35x", MapScale.label(2.35));
		org.junit.jupiter.api.Assertions.assertEquals("Custom 2.4x", MapScale.label(2.4));
	}

	@Test
	void hugeIsAsIfFresh() throws Exception {
		sameAsFresh(3.0);
	}

	/** Out to another size and back gives the default's own values again. */
	@Test
	void backAgain() throws Exception {
		Map<String, String> fresh = state(classes, MapScale.DEFAULT, 0, false);
		Map<String, String> there = state(classes, 3.0, MapScale.DEFAULT, true);
		assertEquals("", differences(fresh, there));
	}
}
