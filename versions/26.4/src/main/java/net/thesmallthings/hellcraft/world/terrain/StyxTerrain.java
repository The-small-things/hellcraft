package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.Zone;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.bump;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.cell;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.clamp;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.fbm;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.grain;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.perlin;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.smoothstep;

/**
 * Circle V, Wrath: the Marsh of Styx. Pure math (no Minecraft), like {@link GreedTerrain}, so the offline preview, the
 * server and the client (the sullen's bubbles) agree block for block.
 *
 * <ul>
 * <li>a fen of peat islands and winding channels in the outer half, the islands flat-topped and tufted, with peat hags
 * (tall eroded banks) here and there;</li>
 * <li>undercut banks: the black water has eaten back under every island's edge, so its turf hangs out over the channel;</li>
 * <li>quaking mats: rafts of roots floating flush with the water just off the shores, with the water going on beneath;</li>
 * <li>the sullen's wells: round holes in open water, deep and wider below, floored with soul sand;</li>
 * <li>open black water toward Dis, deepening to a mere under its walls, with a few drowned islands awash.</li>
 * </ul>
 * The ferries' lanes, the watchtowers and Phlegyas's landings stay open water.
 */
public final class StyxTerrain {
	private StyxTerrain() {
	}

	private static double OUTER;
	private static double INNER;
	private static final double EDGE_FADE = 30.0;
	private static final double BLEND = 16.0;
	private static final int SEED = 5501;
	/** The water's surface: the Styx's fluid level (water fills below it). */
	public static final int WATER = 55;
	/** The sullen's wells. */
	private static final double WELL_CELL = 84.0;
	private static final double ISLET_CELL = 34.0;
	/** Open water kept round the watchtowers and along the ferries' lanes (half width, then a fade). */
	private static final double LANE = 9.0;
	private static final double LANE_FADE = 10.0;

	public enum Material {
		MUD, PACKED_MUD, ROOTS, COARSE_DIRT, ROOTED_DIRT, PODZOL, MOSS, SOUL_SOIL, SOUL_SAND, CLAY, BOG_OAK, GRAVEL
	}

	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		return InfernoGeometry.zoneAt(x, z) == Zone.STYX;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, Math.min(re - INNER, OUTER - re));
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(StyxTerrain::column);

	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** True where the column is dry land (an island's top, or a quaking mat), so no sullen lurks under it. */
	public static boolean dry(int x, int z) {
		if (!inside(x, z)) {
			return false;
		}
		Column c = column(x, z);
		return c.w > 0 && (c.height >= WATER || c.mat);
	}

	/** True on an island's level top, clear of its banks (set pieces keep to it). */
	public static boolean openGround(int x, int z) {
		Column c = cached(x, z);
		return c.w > 0 && c.height > WATER + 0.5 && c.isle > 0.05 && slope(x, z) < 1;
	}

	static double weight(double x, double z, double re) {
		double w = smoothstep(0, EDGE_FADE, Math.min(re - INNER, OUTER - re));
		if (w <= 0) {
			return 0;
		}
		ShrineSites.Site rest = ShrineSites.nearest(x, z);
		if (rest != null) {
			w *= smoothstep(30, 55, Math.hypot(rest.x() - x, rest.z() - z));
		}
		return w <= 0 ? 0 : w * (1.0 - InfernoGeometry.levelling(x, z));
	}

	public static final class Column {
		public double base;
		/** Top of the ground: an island's turf, or the bed under the water. */
		public double height;
		public double w;
		/** The bed under the water here (under an island too: the bank's foot). */
		public double bed;
		/** Above 0 on an island, below 0 in water (about a block of height for every 0.08). */
		double isle;
		/** How far the water has eaten back under this bank (in isle units), 0 off the banks. */
		double undercut;
		/** A raft of roots floating flush with the water. */
		boolean mat;
		/** A sullen's well here: its floor. */
		double well = Double.NaN;
	}

	// ------------------------------------------------------------------ the lanes kept open

	/** Watchtower k's centre (the same as world/Fen's), k by road. */
	public static int[] tower(int k) {
		double a = InfernoGeometry.ROAD_ANGLES[k];
		double sideX = -Math.sin(a) * 11;
		double sideZ = Math.cos(a) * 11;
		// the circles' edges wobble: step in until the whole tower stands in the Fen
		double r = OUTER - 14;
		while (r > OUTER - 120 && !inFen(Math.cos(a) * r + sideX, Math.sin(a) * r + sideZ)) {
			r -= 2;
		}
		return new int[]{(int) Math.floor(Math.cos(a) * r + sideX), (int) Math.floor(Math.sin(a) * r + sideZ)};
	}

	private static boolean inFen(double x, double z) {
		for (int dx = -5; dx <= 5; dx += 5) {
			for (int dz = -5; dz <= 5; dz += 5) {
				if (!inside(x + dx, z + dz)) {
					return false;
				}
			}
		}
		return true;
	}

	/** The ferries' lanes: from each watchtower to the water by its road's gate of Dis, and from each landing straight in. */
	private static double[][] LANES;

	private static double[][] lanes() {
		java.util.List<double[]> out = new java.util.ArrayList<>();
		double wall = INNER;
		for (int k = 0; k < InfernoGeometry.ROAD_ANGLES.length; k++) {
			int[] t = tower(k);
			double a = InfernoGeometry.ROAD_ANGLES[k];
			out.add(new double[]{t[0] + 0.5, t[1] + 0.5, Math.cos(a) * (wall + 10) - Math.sin(a) * 7, Math.sin(a) * (wall + 10) + Math.cos(a) * 7});
		}
		for (int[] lair : InfernoGeometry.LAIRS) {
			if (InfernoGeometry.zoneAt(lair[0], lair[1]) != Zone.STYX) {
				continue;
			}
			double a = Math.atan2(lair[1], lair[0]);
			// from beyond the jetty's end, in past the deck, to the water before Dis
			double r = Math.hypot(lair[0], lair[1]);
			out.add(new double[]{Math.cos(a) * (r + 70), Math.sin(a) * (r + 70), Math.cos(a) * (wall + 10), Math.sin(a) * (wall + 10)});
		}
		return out.toArray(new double[0][]);
	}

	/** 1 on a lane or round a tower, fading to 0 beyond. */
	public static double lane(double x, double z) {
		double best = Double.MAX_VALUE;
		for (double[] s : LANES) {
			double dx = s[2] - s[0], dz = s[3] - s[1];
			double t = clamp(((x - s[0]) * dx + (z - s[1]) * dz) / (dx * dx + dz * dz), 0, 1);
			double d = Math.hypot(x - s[0] - t * dx, z - s[1] - t * dz);
			// round the tower itself, wider
			if (t == 0) {
				d -= 6;
			}
			best = Math.min(best, d);
		}
		return 1 - smoothstep(LANE, LANE + LANE_FADE, best);
	}

	// ------------------------------------------------------------------ the fen

	private static double warpX(double x, double z) {
		return x + 30 * perlin(x / 140, z / 140, SEED + 2) + 8 * perlin(x / 31, z / 31, SEED + 8);
	}

	private static double warpZ(double x, double z) {
		return z + 30 * perlin(x / 140 + 7.3, z / 140, SEED + 3) + 8 * perlin(x / 31 + 3.1, z / 31, SEED + 9);
	}

	/** How far in from the Fen's outer shore (0) to the Walls of Dis (1). */
	private static double inward(double re) {
		return clamp((OUTER - re) / (OUTER - INNER), 0, 1);
	}

	/** The islands' shape before the lanes: patches of peat, cut by winding creeks, thinning toward Dis. */
	private static double rawIsle(double x, double z, double wx, double wz, double t) {
		double bias = 0.02 - 0.55 * smoothstep(0.3, 0.85, t);
		double isle = 0.8 * fbm(wx, wz, 85, 3, SEED + 10) + 0.3 * fbm(x, z, 30, 2, SEED + 11) + bias;
		// creeks: winding channels along a noise's zero line, a few blocks wide, cutting the islands up
		double creek = Math.abs(perlin(wx / 120, wz / 120, SEED + 18) + 0.35 * perlin(wx / 41, wz / 41, SEED + 19));
		return isle - 0.45 * (1 - smoothstep(0.03, 0.08, creek));
	}

	public static Column column(double x, double z) {
		Column c = new Column();
		double re = InfernoGeometry.effectiveRadius(x, z);
		c.w = weight(x, z, re);
		c.base = InfernoGeometry.baseHeight(x, z);
		c.height = c.base;
		c.bed = c.base;
		c.isle = -1;
		if (c.w <= 0) {
			return c;
		}
		double t = inward(re);
		double wx = warpX(x, z), wz = warpZ(x, z);
		// islands thick in the outer half, thinning to a few drowned ones in the open water before Dis
		double isle = rawIsle(x, z, wx, wz, t);
		isle -= 0.9 * lane(x, z);
		isle = isle * c.w - (1 - c.w) * 0.3;
		c.isle = isle;

		// the bed: shallow by the shores, deeper in the channels, a mere under Dis
		double open = smoothstep(0, 0.25, -isle);
		double mere = 8 * smoothstep(0.62, 0.95, t) * smoothstep(-0.04, -0.3, isle);
		double bedDepth = 1.6 + 2.4 * open + mere + 0.8 * fbm(x, z, 22, 2, SEED + 12);
		c.bed = c.base + (WATER - bedDepth - c.base) * c.w;

		if (isle > 0) {
			// an island: a bank a block or two out of the water, then a gently tufted top, now and then a tall peat hag
			double top = WATER + 1.3 + Math.min(2.2, isle * 8);
			double hag = smoothstep(0.2, 0.55, fbm(x, z, 70, 2, SEED + 13)) * smoothstep(0.08, 0.3, isle);
			top += hag * (3 + 3 * smoothstep(-0.2, 0.6, perlin(x / 9, z / 9, SEED + 14)));
			top += 0.7 * fbm(x, z, 7, 2, SEED + 15) * smoothstep(0, 0.1, isle);
			c.height = c.base + (top - c.base) * c.w;
			// the water eats back under the bank wherever it isn't shored up by roots
			double eaten = smoothstep(-0.3, 0.2, perlin(x / 23, z / 23, SEED + 16));
			c.undercut = 0.07 * eaten * c.w;
		} else {
			c.height = c.bed;
			// a quaking mat: roots floating just off the shore
			double matNoise = fbm(x, z, 14, 2, SEED + 17) + 0.4 * smoothstep(0.62, 0.3, inward(re));
			c.mat = isle > -0.07 && matNoise > 0.25 && c.w > 0.9 && lane(x, z) < 0.05;
			wells(x, z, c, t);
			if (Double.isNaN(c.well)) {
				islets(x, z, c, t);
			}
		}
		return c;
	}

	// ------------------------------------------------------------------ islets

	/** Tussocks of peat out in the open water, a few blocks across, thicker toward Dis where the big islands give out. */
	private static void islets(double x, double z, Column c, double t) {
		int i0 = (int) Math.floor(x / ISLET_CELL), j0 = (int) Math.floor(z / ISLET_CELL);
		double chance = 0.2 + 0.45 * smoothstep(0.35, 0.9, t);
		for (int i = i0 - 1; i <= i0 + 1; i++) {
			for (int j = j0 - 1; j <= j0 + 1; j++) {
				if (cell(i, j, SEED + 30) > chance) {
					continue;
				}
				double sx = (i + 0.15 + 0.7 * cell(i, j, SEED + 31)) * ISLET_CELL;
				double sz = (j + 0.15 + 0.7 * cell(i, j, SEED + 32)) * ISLET_CELL;
				double r = 2.5 + 4 * cell(i, j, SEED + 33);
				double dx = x + 0.5 - sx, dz = z + 0.5 - sz;
				// lumpy, not round
				double a = Math.atan2(dz, dx);
				double rr = r * (1 + 0.3 * Math.sin(3 * a + 6 * cell(i, j, SEED + 34)) + 0.15 * Math.sin(5 * a));
				double q = 1 - (dx * dx + dz * dz) / (rr * rr);
				if (q <= 0 || lane(sx, sz) > 0) {
					continue;
				}
				double top = WATER + 0.4 + 1.6 * Math.sqrt(q) * (0.6 + 0.6 * cell(i, j, SEED + 35));
				if (top > c.height) {
					c.height = c.base + (top - c.base) * c.w;
					c.isle = Math.max(c.isle, 0.01);
					c.mat = false;
				}
			}
		}
	}

	// ------------------------------------------------------------------ the sullen's wells

	private static void wells(double x, double z, Column c, double t) {
		int i0 = (int) Math.floor(x / WELL_CELL), j0 = (int) Math.floor(z / WELL_CELL);
		for (int i = i0 - 1; i <= i0 + 1; i++) {
			for (int j = j0 - 1; j <= j0 + 1; j++) {
				if (cell(i, j, SEED + 20) > 0.6) {
					continue;
				}
				double sx = (i + 0.2 + 0.6 * cell(i, j, SEED + 21)) * WELL_CELL;
				double sz = (j + 0.2 + 0.6 * cell(i, j, SEED + 22)) * WELL_CELL;
				double r = 4 + 4 * cell(i, j, SEED + 23);
				double d = Math.hypot(x + 0.5 - sx, z + 0.5 - sz);
				// wider below: the mouth is r, the hole beneath up to half again
				if (d > r * 1.5) {
					continue;
				}
				if (!wellSite(sx, sz)) {
					continue;
				}
				double floor = WATER - 14 - 8 * cell(i, j, SEED + 24);
				c.well = Double.isNaN(c.well) ? floor : Math.min(c.well, floor);
				if (d < r) {
					c.height = Math.min(c.height, floor);
				}
			}
		}
	}

	/** A well only opens in open water, off the lanes and clear of the islands. */
	private static boolean wellSite(double sx, double sz) {
		if (!inside(sx, sz)) {
			return false;
		}
		double re = InfernoGeometry.effectiveRadius(sx, sz);
		if (weight(sx, sz, re) < 1 || lane(sx, sz) > 0) {
			return false;
		}
		return rawIsle(sx, sz, warpX(sx, sz), warpZ(sx, sz), inward(re)) < -0.18;
	}

	/** The well's radius at height y: the mouth at the bed, swelling to half again below. */
	private static double wellRadius(int i, int j, double y, double bed, double floor) {
		double r = 4 + 4 * cell(i, j, SEED + 23);
		double depth = clamp((bed - y) / Math.max(1, bed - floor), 0, 1);
		return r * (1 + 0.5 * Math.sin(Math.PI * Math.min(1, depth * 1.3) / 2) - 0.25 * smoothstep(0.85, 1, depth));
	}

	private static boolean inWell(double x, double y, double z, Column c) {
		int i0 = (int) Math.floor(x / WELL_CELL), j0 = (int) Math.floor(z / WELL_CELL);
		for (int i = i0 - 1; i <= i0 + 1; i++) {
			for (int j = j0 - 1; j <= j0 + 1; j++) {
				if (cell(i, j, SEED + 20) > 0.6) {
					continue;
				}
				double sx = (i + 0.2 + 0.6 * cell(i, j, SEED + 21)) * WELL_CELL;
				double sz = (j + 0.2 + 0.6 * cell(i, j, SEED + 22)) * WELL_CELL;
				double floor = WATER - 14 - 8 * cell(i, j, SEED + 24);
				if (y < floor || y > c.bed + 1) {
					continue;
				}
				double d = Math.hypot(x + 0.5 - sx, z + 0.5 - sz);
				if (d < wellRadius(i, j, y, c.bed, floor) && wellSite(sx, sz)) {
					return true;
				}
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ density

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.height - y;
		}
		if (!Double.isNaN(c.well) && y < c.bed + 1 && y >= c.well) {
			if (inWell(x, y, z, c)) {
				return -1;
			}
		}
		if (y < c.bed) {
			return c.bed - y;
		}
		if (c.isle > 0) {
			if (y >= c.height) {
				return c.height - y;
			}
			// the bank eaten back at the waterline: the turf above hangs out over the channel
			double notch = c.undercut * bump(y, WATER - 0.6, 1.9);
			return c.isle - notch > 0 ? 1 : -1;
		}
		if (c.mat && y >= WATER - 1 && y < WATER) {
			return 1;
		}
		return c.bed - y;
	}

	// ------------------------------------------------------------------ blocks

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		if (c.mat && y >= WATER - 1) {
			// roots matted with mud (no moss: its bright green looked harsh against the dark roots)
			return g < 0.25 ? Material.MUD : Material.ROOTS;
		}
		if (!Double.isNaN(c.well) && y < c.bed - 1) {
			// a well's walls and floor: soul soil, soul sand at the bottom
			return y < c.well + 1.5 ? Material.SOUL_SAND : g < 0.3 ? Material.SOUL_SOIL : peat(x, y, z, g);
		}
		boolean island = c.isle > 0 && y > c.bed + 0.5;
		if (island) {
			if (depth == 0 && slope < 1.3 && y >= c.height - 1.5) {
				// the turf: dark podzol and mud, wetter mud by the water, now and then a patch of ash, a rare tuft of moss inland
				double patch = fbm(x, z, 11, 2, SEED + 61) + (g - 0.5) * 0.4;
				if (y < WATER + 2 && g < 0.45) {
					return Material.MUD;
				}
				if (y >= WATER + 2 && g < 0.03) {
					return Material.MOSS;
				}
				if (patch > 0.35) {
					return Material.SOUL_SOIL;
				}
				return patch < -0.15 ? Material.MUD : Material.PODZOL;
			}
			if (depth < 2 && y >= c.height - 2.5 && slope < 1.3) {
				return Material.ROOTED_DIRT;
			}
			// the bank's face: peat in its layers, roots hanging through the top
			if (y > c.height - 3 && g < 0.3) {
				return Material.ROOTS;
			}
			return peat(x, y, z, g);
		}
		// the bed under the water
		if (depth == 0) {
			double patch = fbm(x, z, 17, 2, SEED + 62) + (g - 0.5) * 0.3;
			return patch > 0.4 ? Material.CLAY : patch < -0.45 ? Material.GRAVEL : Material.MUD;
		}
		if (depth < 3) {
			return Material.MUD;
		}
		return peat(x, y, z, g);
	}

	/** Bands of peat laid down by the marsh, with a buried log of bog oak now and then. */
	private static Material peat(int x, int y, int z, double g) {
		double layer = y + 1.0 * fbm(x, z, 60, 2, SEED + 70);
		int band = Math.floorMod((int) Math.floor(layer / 1.6), 6);
		// peat is dark: mostly mud, a band of coarse dirt with bog oak in it, a thin seam of clay and one of packed mud
		return switch (band) {
			case 1 -> g < 0.05 ? Material.BOG_OAK : Material.COARSE_DIRT;
			case 3 -> g < 0.6 ? Material.CLAY : Material.MUD;
			case 5 -> Material.PACKED_MUD;
			default -> g < 0.12 ? Material.ROOTS : Material.MUD;
		};
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		OUTER = InfernoGeometry.outerRadius(Zone.STYX);
		INNER = InfernoGeometry.outerRadius(Zone.WALLS_OF_DIS);
		LANES = lanes();
	}

	static {
		rescale();
	}
}
