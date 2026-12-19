package net.thesmallthings.hellcraft.world;

/**
 * Where the Emperor's Spines run, as plain math (no Minecraft), so the terrain recipes ({@code world/terrain}) and the
 * offline previews can keep the ground clear under them. {@link Spine} builds and runs them.
 */
public final class SpineLine {
	private SpineLine() {
	}

	/** Where a spine leaves the Well of Giants (distance from the centre). */
	public static int START;
	/** Where it reaches the rim of the pit. */
	public static final int END = (int) InfernoGeometry.PIT_RADIUS + 4;
	/** From here inward it is a staircase. */
	public static int STAIRS_FROM;

	/** The four spines' directions, in {@link Spine.Way}'s order: east, south, west, north. */
	private static final int[][] AXES = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};

	/**
	 * How far (blocks, sideways) spine {@code k}'s middle has sagged off the straight line at u: two slow waves that
	 * die away at both ends, so it still leaves the Well and meets the pit where its words and the map say. Each
	 * spine sags its own way. Never more than a block's change per block along, so the walkway stays whole.
	 */
	public static int bend(int k, int u) {
		double t = Math.clamp((u - END) / (double) (START - END), 0.0, 1.0);
		double envelope = Math.sin(Math.PI * t);
		double[] phase = {0.4, 2.1, 3.9, 5.3};
		double[] side = {1, -1, -1, 1};
		double wave = 9.0 * Math.sin(Math.PI * 2 * t * 1.3 + phase[k]) + 3.0 * Math.sin(Math.PI * 2 * t * 3.4 + phase[(k + 2) % 4] * 1.7);
		return (int) Math.round(side[k] * envelope * wave);
	}

	/**
	 * How far (blocks, sideways) a point is from the middle of the nearest spine, counting only where a spine runs
	 * between {@code from} and {@code to} blocks from the centre; {@link Double#MAX_VALUE} anywhere else.
	 */
	public static double sideways(double x, double z, int from, int to) {
		double best = Double.MAX_VALUE;
		for (int k = 0; k < AXES.length; k++) {
			double u = x * AXES[k][0] + z * AXES[k][1];
			if (u >= from && u <= to) {
				double v = z * AXES[k][0] - x * AXES[k][1];
				best = Math.min(best, Math.abs(v - bend(k, (int) Math.floor(u))));
			}
		}
		return best;
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		START = (int) Math.round(InfernoGeometry.scaled(450));
		STAIRS_FROM = (int) Math.round(InfernoGeometry.scaled(110));
	}

	static {
		rescale();
	}
}
