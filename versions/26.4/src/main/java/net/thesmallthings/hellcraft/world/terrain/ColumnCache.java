package net.thesmallthings.hellcraft.world.terrain;

import java.util.Arrays;

import net.thesmallthings.hellcraft.world.MapMemo;

/**
 * A recipe's columns remembered per thread, 32 by 32: generation asks for the same columns over and over (every block
 * of them, and their neighbours for slopes). Forgotten when the map changes ({@link MapMemo#forgetAll}).
 */
final class ColumnCache<C> {

	interface Maker<C> {
		C make(double x, double z);
	}

	private static final int SIZE = 1024;
	private final Maker<C> maker;
	private final ThreadLocal<Slots> slots = ThreadLocal.withInitial(Slots::new);

	private static final class Slots {
		final Object[] columns = new Object[SIZE];
		final long[] keys = new long[SIZE];
		int generation = Integer.MIN_VALUE;

		void check() {
			int now = MapMemo.epoch();
			if (generation != now) {
				Arrays.fill(keys, Long.MIN_VALUE);
				Arrays.fill(columns, null);
				generation = now;
			}
		}
	}

	ColumnCache(Maker<C> maker) {
		this.maker = maker;
	}

	@SuppressWarnings("unchecked")
	C get(int x, int z) {
		long key = ((long) x << 32) ^ (z & 0xffffffffL);
		int slot = ((x & 31) << 5) | (z & 31);
		Slots s = slots.get();
		s.check();
		long[] k = s.keys;
		Object[] c = s.columns;
		if (k[slot] != key) {
			c[slot] = maker.make(x, z);
			k[slot] = key;
		}
		return (C) c[slot];
	}
}
