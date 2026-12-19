package net.thesmallthings.hellcraft.world;

import java.util.function.Supplier;

/**
 * A thread's own memo of worked-out ground (columns, cells), like a ThreadLocal, but forgotten in every thread at once when
 * the map changes under it: its size ({@link MapScale}) or the world's options ({@link WorldOptions#use}).
 */
public final class MapMemo<T> {
	private static volatile int epoch;

	private final Supplier<T> make;
	private final ThreadLocal<Slot<T>> slot = ThreadLocal.withInitial(Slot::new);

	private MapMemo(Supplier<T> make) {
		this.make = make;
	}

	public static <T> MapMemo<T> of(Supplier<T> make) {
		return new MapMemo<>(make);
	}

	/** Forgets every memo, in every thread (each starts afresh the next time it asks). */
	public static void forgetAll() {
		epoch++;
	}

	/** Changes each time {@link #forgetAll} is called (for caches that keep their own slots). */
	public static int epoch() {
		return epoch;
	}

	public T get() {
		Slot<T> s = slot.get();
		int now = epoch;
		if (s.epoch != now || s.value == null) {
			s.value = make.get();
			s.epoch = now;
		}
		return s.value;
	}

	private static final class Slot<T> {
		int epoch = Integer.MIN_VALUE;
		T value;
	}
}
