package net.thesmallthings.hellcraft.util;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A token bucket per player, for packets that make the server do real work (a waymark edit is sent on to everyone): on a
 * server of 50 to 100 players one client sending them as fast as it can mustn't lag the rest. Used on the server thread.
 */
public final class RateLimit {
	private final double perSecond;
	private final double burst;
	/** Each player's tokens and when they were last topped up (System.nanoTime). */
	private final Map<UUID, double[]> buckets = new HashMap<>();

	/** Up to {@code burst} at once, then {@code perSecond} a second. */
	public RateLimit(double perSecond, double burst) {
		this.perSecond = perSecond;
		this.burst = burst;
	}

	/** True if this player may do it now (and spends a token). */
	public boolean allow(UUID who) {
		return allow(who, System.nanoTime());
	}

	boolean allow(UUID who, long nanos) {
		double[] b = buckets.computeIfAbsent(who, k -> new double[] {burst, nanos});
		b[0] = Math.min(burst, b[0] + (nanos - (long) b[1]) / 1e9 * perSecond);
		b[1] = nanos;
		if (b[0] < 1) {
			return false;
		}
		b[0]--;
		return true;
	}

	public void forget(UUID who) {
		buckets.remove(who);
	}

	/** For the smoke test: a burst of 3 at 1 a second lets 3 through at once, then one more a second later. */
	public static String selfTest() {
		RateLimit limit = new RateLimit(1, 3);
		UUID who = UUID.nameUUIDFromBytes("hellcraft-rate-test".getBytes());
		int first = 0;
		for (int i = 0; i < 10; i++) {
			first += limit.allow(who, 0L) ? 1 : 0;
		}
		int later = 0;
		for (int i = 0; i < 10; i++) {
			later += limit.allow(who, 1_000_000_000L) ? 1 : 0;
		}
		return "Rate limit test: " + first + " at once, " + later + " a second later";
	}
}
