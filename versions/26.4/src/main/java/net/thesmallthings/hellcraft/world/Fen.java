package net.thesmallthings.hellcraft.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.thesmallthings.hellcraft.hazard.guardian.Guardian;

/**
 * Wrath's Fen of Styx (L-V): where its watchtowers stand and where its plank roads wind, shared by the worldgen
 * (WatchtowerFeature, BoardwalkFeature) and the ferry. A watchtower stands on the Fen's outer shore beside each of the
 * four roads, its two beacons on top; light them and the ferryman comes.
 */
public final class Fen {
	private Fen() {
	}

	/** Half the tower's width (it is 2 * HALF + 1 square) and its height to the platform. */
	public static final int HALF = 3;
	public static final int HEIGHT = 20;

	/** Tower k's centre column (x, z), k by road (east, south, west, north). */
	public static int[] tower(int k) {
		return net.thesmallthings.hellcraft.world.terrain.StyxTerrain.tower(k);
	}

	public static int towers() {
		return InfernoGeometry.ROAD_ANGLES.length;
	}

	/** The tower whose footprint (with its platform's overhang) holds this column, or -1. */
	public static int towerAt(int x, int z) {
		for (int k = 0; k < towers(); k++) {
			int[] t = tower(k);
			if (Math.abs(x - t[0]) <= HALF + 1 && Math.abs(z - t[1]) <= HALF + 1) {
				return k;
			}
		}
		return -1;
	}

	/** The two beacons on top of tower k, at the platform's corners away from the road, given its platform height. */
	public static BlockPos[] beacons(int k, int platformY) {
		int[] t = tower(k);
		return new BlockPos[]{new BlockPos(t[0] - HALF + 1, platformY + 1, t[1] - HALF + 1), new BlockPos(t[0] + HALF - 1, platformY + 1, t[1] + HALF - 1)};
	}

	/** The tower's door step: the shore, or a block above the water. */
	public static int base(int[] t) {
		return Math.max((int) Math.round(InfernoGeometry.baseHeight(t[0], t[1])) + 1, InfernoGeometry.fluidLevel(t[0], t[1]) + 1);
	}

	/** The height of tower k's platform (its beacons stand on it). */
	public static int platform(int k) {
		return base(tower(k)) + HEIGHT;
	}

	/** True if both of tower k's beacons burn (and the tower is loaded). */
	public static boolean beaconsLit(ServerLevel level, int k) {
		for (BlockPos b : beacons(k, platform(k))) {
			if (!level.isLoaded(b)) {
				return false;
			}
			BlockState state = level.getBlockState(b);
			if (!state.hasProperty(CampfireBlock.LIT) || !state.getValue(CampfireBlock.LIT)) {
				return false;
			}
		}
		return true;
	}

	/** Puts tower k's beacons out (so they can be lit again). */
	public static void douse(ServerLevel level, int k) {
		for (BlockPos b : beacons(k, platform(k))) {
			BlockState state = level.getBlockState(b);
			if (level.isLoaded(b) && state.hasProperty(CampfireBlock.LIT)) {
				level.setBlock(b, state.setValue(CampfireBlock.LIT, false), 3);
			}
		}
	}

	// ------------------------------------------------------------------ Phlegyas's landing

	/**
	 * Phlegyas's landings, one on each diagonal between the roads (his lairs, Guardian; k as the towers, landing k a
	 * quarter turn on from tower k): a ring of planks on the water round the deep pool he rises from, with a jetty
	 * running straight out toward the Fen's outer shore.
	 */
	public static int[] landing(int k) {
		BlockPos c = Guardian.PHLEGYAS.lairColumn(k);
		return new int[]{c.getX(), c.getZ()};
	}

	public static final double POOL = 3.5;
	public static final double LANDING = 21;
	/** How far the jetty runs on past the deck's rail, outward (it stops being built where the ground rises dry). */
	public static final double JETTY = 44;

	public enum Landing {
		NONE,
		/** The deep water he stands in. */
		POOL,
		/** Planks on the water. */
		DECK,
		/** The rail round the deck's edge (posts with lanterns here and there). */
		RAIL,
		/** The jetty out toward the outer shore. */
		JETTY
	}

	public static Landing landingAt(double x, double z) {
		for (int k = 0; k < towers(); k++) {
			Landing part = landingAt(k, x, z);
			if (part != Landing.NONE) {
				return part;
			}
		}
		return Landing.NONE;
	}

	/** Which part of landing k this is: measured across its radius (u) and outward from the pit (v). */
	private static Landing landingAt(int k, double x, double z) {
		int[] c = landing(k);
		double a = Math.atan2(c[1], c[0]);
		double rx = x - c[0] - 0.5;
		double rz = z - c[1] - 0.5;
		double v = rx * Math.cos(a) + rz * Math.sin(a);
		double u = -rx * Math.sin(a) + rz * Math.cos(a);
		double d = Math.hypot(rx, rz);
		if (d < POOL) {
			return Landing.POOL;
		}
		// the jetty runs from the deck straight outward, toward the circle's outer shore
		boolean jetty = Math.abs(u) <= 2 && v > 0 && v < LANDING + JETTY;
		if (d < LANDING - 1) {
			return Landing.DECK;
		}
		if (d < LANDING) {
			return jetty ? Landing.DECK : Landing.RAIL;
		}
		return jetty ? Landing.JETTY : Landing.NONE;
	}

	/** True where a plank road crosses the Fen's water: thin winding lines along a noise's contours. */
	public static boolean boardwalk(int x, int z) {
		return contour(x, z, 46.0, 5309, 0) || contour(x, z, 61.0, 7411, 0.25);
	}

	/**
	 * True within about a block and a half of a noise's contour line. Measured in blocks (the value over its slope), so the
	 * walk stays three planks wide even where the noise is nearly flat (a plain threshold spread it into wide decks there).
	 */
	private static boolean contour(int x, int z, double size, int seed, double level) {
		double n = InfernoGeometry.fbm(x / size, z / size, seed) - level;
		if (Math.abs(n) > 0.08) {
			return false;
		}
		double gx = (InfernoGeometry.fbm((x + 1) / size, z / size, seed) - InfernoGeometry.fbm((x - 1) / size, z / size, seed)) / 2;
		double gz = (InfernoGeometry.fbm(x / size, (z + 1) / size, seed) - InfernoGeometry.fbm(x / size, (z - 1) / size, seed)) / 2;
		double slope = Math.max(1e-4, Math.hypot(gx, gz));
		return Math.abs(n) / slope < 1.5;
	}
}
