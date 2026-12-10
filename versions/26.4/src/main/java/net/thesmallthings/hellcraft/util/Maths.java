package net.thesmallthings.hellcraft.util;


/**
 * Clamps with the old {@code Mth.clamp} behaviour (26.4 removed it for {@link Math#clamp}, which throws when
 * min is above max; these return min then, as Mth did).
 */
public final class Maths {
	private Maths() {
	}

	public static int clamp(int value, int min, int max) {
		return value < min ? min : Math.min(value, max);
	}

	public static long clamp(long value, long min, long max) {
		return value < min ? min : Math.min(value, max);
	}

	public static float clamp(float value, float min, float max) {
		return value < min ? min : Math.min(value, max);
	}

	public static double clamp(double value, double min, double max) {
		return value < min ? min : Math.min(value, max);
	}
}
