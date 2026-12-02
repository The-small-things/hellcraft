package net.thesmallthings.hellcraft.util;

import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * How long each of Hellcraft's server systems takes per tick, for {@code /hellcraft perf}: a server of 50 to 100 players
 * needs to see which system lags without a profiler. Each system's time is an average over about the last 30 seconds
 * (an exponential moving average per tick) plus the worst single tick since the last reset. Timing costs two calls to
 * {@link System#nanoTime()} per system per tick; the method references passed in are static, so nothing is allocated.
 */
public final class Perf {
	private Perf() {
	}

	/** About 30 s of ticks: each tick weighs 1/600 in the average. */
	private static final double ALPHA = 1.0 / 600.0;

	private static final class Stat {
		double avgNanos;
		long worstNanos;
		long ticks;
	}

	private static final Map<String, Stat> STATS = new LinkedHashMap<>();
	private static double totalAvgNanos;
	private static long tickStart;
	private static int savedSouls = -1;
	private static long saveNanos;
	private static long worstSaveNanos;

	/** Runs one system's tick and records how long it took. */
	public static void time(String name, Consumer<MinecraftServer> system, MinecraftServer server) {
		long start = System.nanoTime();
		try {
			system.accept(server);
		} finally {
			record(name, System.nanoTime() - start);
		}
	}

	/** Marks the start of Hellcraft's tick handler, so the whole handler is timed too. */
	public static void beginTick() {
		tickStart = System.nanoTime();
	}

	public static void endTick() {
		long took = System.nanoTime() - tickStart;
		totalAvgNanos += (took - totalAvgNanos) * ALPHA;
	}

	static void record(String name, long nanos) {
		Stat s = STATS.computeIfAbsent(name, k -> new Stat());
		s.avgNanos = s.ticks == 0 ? nanos : s.avgNanos + (nanos - s.avgNanos) * ALPHA;
		s.worstNanos = Math.max(s.worstNanos, nanos);
		s.ticks++;
	}

	/**
	 * Hellcraft's saved state (blood/HellState, every soul in one file) was written: how many souls and how long it took to
	 * build. A slow one is logged, since the whole file is written at every autosave.
	 */
	public static void saved(int souls, long nanos) {
		savedSouls = souls;
		saveNanos = nanos;
		worstSaveNanos = Math.max(worstSaveNanos, nanos);
		if (nanos > 50_000_000L) {
			net.thesmallthings.hellcraft.HellcraftMod.LOGGER.warn("Hellcraft's saved state took {} ms to build ({} souls)", nanos / 1_000_000, souls);
		}
	}

	public static void reset() {
		STATS.clear();
		totalAvgNanos = 0;
	}

	/** The report with the whole server's tick (all of Minecraft, Hellcraft included) on top. */
	public static List<String> report(MinecraftServer server, int top) {
		List<String> out = report(top);
		out.addFirst(String.format("Server tick: %.1f ms on average (all of Minecraft; 50 ms is the most before it lags), %d players online",
				server.getAverageTickTimeNanos() / 1e6, server.getPlayerList().getPlayerCount()));
		return out;
	}

	/** The report: the whole handler's average, then the slowest systems first. */
	public static List<String> report(int top) {
		List<Map.Entry<String, Stat>> sorted = new ArrayList<>(STATS.entrySet());
		sorted.sort((a, b) -> Double.compare(b.getValue().avgNanos, a.getValue().avgNanos));
		List<String> out = new ArrayList<>();
		out.add(String.format("Hellcraft tick: %.3f ms/tick on average over %d systems (a tick has 50 ms)", totalAvgNanos / 1e6, STATS.size()));
		out.add(savedSouls < 0 ? "Saved state: not saved since the server started"
				: String.format("Saved state: %d souls, last save built in %.1f ms (worst %.1f ms)", savedSouls, saveNanos / 1e6, worstSaveNanos / 1e6));
		for (int i = 0; i < Math.min(top, sorted.size()); i++) {
			Stat s = sorted.get(i).getValue();
			out.add(String.format("  %-22s %.3f ms avg, %.2f ms worst", sorted.get(i).getKey(), s.avgNanos / 1e6, s.worstNanos / 1e6));
		}
		return out;
	}
}
