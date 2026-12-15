package net.thesmallthings.hellcraft.world.terrain;

import java.util.Arrays;

/**
 * A recipe's columns remembered per thread, 32 by 32: generation asks for the same columns over and over (every block
 * of them, and their neighbours for slopes).
 */
final class ColumnCache<C> {
	interface Maker<C> {
		C make(double x, double z);
	}

	private static final int SIZE = 1024;
	private final Maker<C> maker;
	private final ThreadLocal<Object[]> columns = ThreadLocal.withInitial(() -> new Object[SIZE]);
	private final ThreadLocal<long[]> keys = ThreadLocal.withInitial(() -> {
		long[] k = new long[SIZE];
		Arrays.fill(k, Long.MIN_VALUE);
		return k;
	});

	ColumnCache(Maker<C> maker) {
		this.maker = maker;
	}

	@SuppressWarnings("unchecked")
	C get(int x, int z) {
		long key = ((long) x << 32) ^ (z & 0xffffffffL);
		int slot = ((x & 31) << 5) | (z & 31);
		long[] k = keys.get();
		Object[] c = columns.get();
		if (k[slot] != key) {
			c[slot] = maker.make(x, z);
			k[slot] = key;
		}
		return (C) c[slot];
	}
}
