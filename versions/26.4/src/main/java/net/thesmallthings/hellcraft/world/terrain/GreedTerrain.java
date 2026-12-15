package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Zone;

import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.bump;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.cell;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.clamp;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.fbm;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.grain;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.smoothstep;

/**
 * Circle IV, Greed: the hoarders' land. Pure math (no Minecraft), like {@link InfernoGeometry}, so the offline preview
 * and the game agree block for block.
 *
 * <p>Across the ring: a high spoil ridge under the cliff from Gluttony, a broad sunken field of hoards in the middle,
 * and a rim looking down on the Styx at the inner edge (warped so none of it runs round as a perfect circle).
 * On it:
 * <ul>
 * <li>hoard mounds: heaps piled in uneven terraces, gathered in clusters with open ground between (jittered sites,
 * thinned by a slow "wealth" pattern), summits of raw gold;</li>
 * <li>quarry pits: the hoards' source, dug in benches with galleries cut back under every bench (real overhangs), a
 * spoil ring round the rim and gold in the floor;</li>
 * <li>worn lanes where the hoarders push their weights, between neighbouring heaps.</li>
 * </ul>
 * Blocks follow the shape: gold on summits, gilded treads, dark rock layers on every steep face and cut wall, dust in
 * hollows, gravel on the lanes.
 */
public final class GreedTerrain {
	private GreedTerrain() {
	}

	private static final double OUTER = InfernoGeometry.outerRadius(Zone.GREED);
	private static final double INNER = InfernoGeometry.outerRadius(Zone.STYX);
	/** The recipe fades out this close to the cliffs, so the cliffs and the ways down stay as they are. */
	private static final double EDGE_FADE = 50.0;

	// hoard mounds
	private static final double MOUND_CELL = 64.0;
	private static final int MOUND_SEED = 4101;
	// small piles on the open ground
	private static final double PILE_CELL = 26.0;
	private static final int PILE_SEED = 4151;
	// quarry pits
	private static final double PIT_CELL = 300.0;
	private static final int PIT_SEED = 4201;
	private static final double BENCH = 6.0;
	private static final double BENCH_STEP = 5.0;
	private static final double GALLERY_HEIGHT = 3.0;
	private static final double GALLERY_DEPTH = 4.0;

	/** What the ground is made of; the game maps these to blocks (the hoard's gold is HellBlocks' cursed hoarded gold). */
	public enum Material {
		HOARDED_RAW_GOLD, HOARDED_GOLD, GILDED, BLACKSTONE, SMOOTH_BASALT, BASALT, DEEPSLATE, TUFF, GRAVEL, SOUL_SOIL
	}

	/** How far the recipe takes over from the old terrain: 0 outside Greed, 1 once {@link #BLEND} in from its cliffs. */
	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, Math.min(re - INNER, OUTER - re));
	}

	private static final double BLEND = 16.0;
	private static final int CACHE = 1024;
	/** Generation asks for the same columns over and over (every block of them, and their neighbours for slopes). */
	private static final ThreadLocal<Object[]> COLUMNS = ThreadLocal.withInitial(() -> new Object[CACHE]);
	private static final ThreadLocal<long[]> KEYS = ThreadLocal.withInitial(() -> {
		long[] keys = new long[CACHE];
		java.util.Arrays.fill(keys, Long.MIN_VALUE);
		return keys;
	});

	/** {@link #column} for a block column, remembered per thread. */
	public static Column cached(int x, int z) {
		long key = ((long) x << 32) ^ (z & 0xffffffffL);
		int slot = ((x & 31) << 5) | (z & 31);
		long[] keys = KEYS.get();
		Object[] columns = COLUMNS.get();
		if (keys[slot] != key) {
			columns[slot] = column(x, z);
			keys[slot] = key;
		}
		return (Column) columns[slot];
	}

	/** The surface's steepness at a column: blocks of rise per block, from its four neighbours. */
	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** True where this recipe shapes the ground. */
	public static boolean inside(double x, double z) {
		return InfernoGeometry.zoneAt(x, z) == Zone.GREED;
	}

	/** 0 at the cliffs, 1 a little way in, times 0 wherever the ground must stay level (roads, arenas, ...). */
	private static double weight(double x, double z, double re) {
		double edge = smoothstep(0, EDGE_FADE, Math.min(re - INNER, OUTER - re));
		return edge * (1.0 - InfernoGeometry.levelling(x, z));
	}

	/** The column's shape before the pits are dug: everything that is a plain height. */
	public static Column column(double x, double z) {
		double base = InfernoGeometry.baseHeight(x, z);
		double re = InfernoGeometry.effectiveRadius(x, z);
		double w = weight(x, z, re);
		Column c = new Column();
		c.base = base;
		if (w <= 0) {
			c.height = base;
			return c;
		}
		// across the ring: 0 at the outer cliff, 1 at the inner, bent so the ridge and rim wander
		double t = (OUTER - re) / (OUTER - INNER) + 0.07 * fbm(x, z, 420, 2, 4001);
		double profile = 9 * bump(t, 0.13, 0.13) * (0.6 + 0.4 * TerrainNoise.ridged(x, z, 160, 3, 4002))
				- 4 * bump(t, 0.52, 0.32)
				+ 6 * bump(t, 0.87, 0.09);
		double roll = 2.5 * fbm(x + 30 * fbm(x, z, 200, 2, 4003), z, 140, 3, 4004);
		c.roll = roll;

		mounds(x, z, c);
		double lane = c.lane * (1 - c.mound);
		c.height = base + w * (profile + roll + c.moundHeight - 1.5 * lane);
		c.lane *= w;
		c.mound *= w;
		c.pit = pit(x, z);
		if (c.pit != null) {
			// the spoil ring round a pit's rim
			double ring = bump(c.pit.d, c.pit.radius + 8, 9);
			c.height += w * 3.5 * ring;
		}
		return c;
	}

	/** Solid or air for one block: positive solid, negative air, about the distance in blocks to the surface. */
	public static double density(double x, double y, double z, Column c) {
		double d = c.height - y;
		if (c.pit != null && pitAir(c.pit, y)) {
			return -1;
		}
		return d;
	}

	public static final class Column {
		public double base;
		public double height;
		/** 1 on a heap's summit, 0 off any heap. */
		public double mound;
		public double moundHeight;
		/** The gentle roll of the open ground: below -1 is a hollow where dust settles. */
		public double roll;
		/** 1 on a lane's line. */
		public double lane;
		Pit pit;
	}

	// ------------------------------------------------------------------ hoard mounds

	private static void mounds(double x, double z, Column c) {
		// lanes wander: they are found from a bent copy of the position
		double lx = x + 14 * fbm(x, z, 70, 2, MOUND_SEED + 12);
		double lz = z + 14 * fbm(x, z, 70, 2, MOUND_SEED + 13);
		int cx = (int) Math.floor(x / MOUND_CELL);
		int cz = (int) Math.floor(z / MOUND_CELL);
		double best = 0;
		double share = 0;
		double near1 = 1e9;
		double near2 = 1e9;
		for (int i = -2; i <= 2; i++) {
			for (int j = -2; j <= 2; j++) {
				int gx = cx + i;
				int gz = cz + j;
				double sx = (gx + 0.1 + 0.8 * cell(gx, gz, MOUND_SEED)) * MOUND_CELL;
				double sz = (gz + 0.1 + 0.8 * cell(gx, gz, MOUND_SEED + 1)) * MOUND_CELL;
				// wealth gathers in places: heaps are kept where a slow pattern says so, so they cluster
				double wealth = fbm(sx, sz, 380, 2, MOUND_SEED + 2);
				if (cell(gx, gz, MOUND_SEED + 3) > 0.25 + 0.9 * wealth) {
					continue;
				}
				double dx = x - sx;
				double dz = z - sz;
				double dist = Math.hypot(lx - sx, lz - sz);
				if (dist < near1) {
					near2 = near1;
					near1 = dist;
				} else if (dist < near2) {
					near2 = dist;
				}
				// each heap is stretched along its own direction and has a lumpy outline
				double a = cell(gx, gz, MOUND_SEED + 4) * Math.PI;
				double stretch = 1.0 + 0.9 * cell(gx, gz, MOUND_SEED + 5);
				double u = (dx * Math.cos(a) + dz * Math.sin(a)) / stretch;
				double v = -dx * Math.sin(a) + dz * Math.cos(a);
				double radius = 16 + 26 * cell(gx, gz, MOUND_SEED + 6) * (0.7 + 0.6 * Math.max(0, wealth + 0.3));
				double lumpy = 1 + 0.22 * fbm(x, z, 14, 2, MOUND_SEED + 7);
				double q = Math.sqrt(u * u + v * v) / (radius * lumpy);
				if (q >= 1) {
					continue;
				}
				double peak = radius * (0.35 + 0.35 * cell(gx, gz, MOUND_SEED + 8));
				double p = Math.pow(1 - q * q, 1.6);
				double h = peak * p;
				// piled in uneven terraces: each heap its own tread height, risers soft at the foot
				double step = 2 + 2 * cell(gx, gz, MOUND_SEED + 9);
				double k = h / step;
				double fl = Math.floor(k);
				double fr = k - fl;
				double riser = 0.3;
				h = (fl + (fr < riser ? smoothstep(0, riser, fr) : 1)) * step * smoothstep(0, 0.25, p) + h * (1 - smoothstep(0, 0.25, p));
				if (h > best) {
					best = h;
					share = p;
				}
			}
		}
		// the open ground between the hoards is littered with small piles
		int px = (int) Math.floor(x / PILE_CELL);
		int pz = (int) Math.floor(z / PILE_CELL);
		for (int i = -1; i <= 1; i++) {
			for (int j = -1; j <= 1; j++) {
				int gx = px + i;
				int gz = pz + j;
				if (cell(gx, gz, PILE_SEED) > 0.4) {
					continue;
				}
				double sx = (gx + 0.15 + 0.7 * cell(gx, gz, PILE_SEED + 1)) * PILE_CELL;
				double sz = (gz + 0.15 + 0.7 * cell(gx, gz, PILE_SEED + 2)) * PILE_CELL;
				double radius = 2.5 + 7 * Math.pow(cell(gx, gz, PILE_SEED + 3), 2);
				double q = Math.hypot(x - sx, z - sz) / radius;
				if (q < 1) {
					double p = Math.pow(1 - q * q, 1.4);
					double h = (1.5 + 2.5 * cell(gx, gz, PILE_SEED + 4)) * p;
					if (h > best) {
						best = h;
						// only the bigger piles are topped with gold
						share = (0.2 + 0.45 * p) * (radius > 6 ? 1.3 : 1.0);
					}
				}
			}
		}
		c.moundHeight = best + 0.6 * best / 20 * fbm(x, z, 5, 2, MOUND_SEED + 10);
		c.mound = share;
		// lanes: along the line between the two nearest heaps, where both are close enough to need a path between
		double gap = near2 - near1;
		double width = 2.5 + 1.5 * fbm(x, z, 60, 2, MOUND_SEED + 11);
		c.lane = smoothstep(width + 2, width, gap) * smoothstep(110, 80, near2);
	}

	// ------------------------------------------------------------------ quarry pits

	static final class Pit {
		double cx, cz, d, radius, top;
		int benches;
		double angle;
		int seed;
	}

	private static Pit pit(double x, double z) {
		int cx = (int) Math.floor(x / PIT_CELL);
		int cz = (int) Math.floor(z / PIT_CELL);
		Pit found = null;
		for (int i = -1; i <= 1; i++) {
			for (int j = -1; j <= 1; j++) {
				int gx = cx + i;
				int gz = cz + j;
				if (cell(gx, gz, PIT_SEED) > 0.6) {
					continue;
				}
				double sx = (gx + 0.25 + 0.5 * cell(gx, gz, PIT_SEED + 1)) * PIT_CELL;
				double sz = (gz + 0.25 + 0.5 * cell(gx, gz, PIT_SEED + 2)) * PIT_CELL;
				double sre = InfernoGeometry.effectiveRadius(sx, sz);
				if (sre < INNER + 90 || sre > OUTER - 90 || InfernoGeometry.levelling(sx, sz) > 0
						|| InfernoGeometry.nearRoad(sx, sz, 60) || InfernoGeometry.nearLair(sx, sz, 80)) {
					continue;
				}
				double radius = 22 + 14 * cell(gx, gz, PIT_SEED + 3);
				double dx = x - sx;
				double dz = z - sz;
				double angle = Math.atan2(dz, dx);
				// a ragged outline: the pit's edge in and out by a sixth
				double ragged = 1 + 0.16 * TerrainNoise.perlin(Math.cos(angle) * 1.6 + gx * 7, Math.sin(angle) * 1.6 + gz * 7, PIT_SEED + 4);
				double d = Math.sqrt(dx * dx + dz * dz) / ragged;
				if (d > radius + 20) {
					continue;
				}
				Pit p = new Pit();
				p.cx = sx;
				p.cz = sz;
				p.d = d;
				p.radius = radius;
				p.angle = angle;
				p.benches = 3 + (int) (3 * cell(gx, gz, PIT_SEED + 5));
				p.top = InfernoGeometry.baseHeight(sx, sz) + 4;
				p.seed = gx * 92821 + gz;
				found = p;
			}
		}
		return found;
	}

	/** Bench j's floor height (0 = the rim) and the pit's open radius in the layer above it. */
	private static double level(Pit p, int j) {
		return p.top - j * BENCH;
	}

	private static double open(Pit p, int j) {
		return p.radius - j * BENCH_STEP;
	}

	private static boolean pitAir(Pit p, double y) {
		if (y > p.top + 8 || p.d > p.radius + GALLERY_DEPTH + 1) {
			return y > p.top && p.d < p.radius;
		}
		if (y > p.top) {
			return p.d < p.radius;
		}
		for (int j = 0; j < p.benches; j++) {
			double hi = level(p, j);
			double lo = level(p, j + 1);
			if (y > lo && y <= hi) {
				double r = open(p, j);
				if (p.d < r) {
					return true;
				}
				// galleries cut back under the bench above, in bays with pillars between
				if (j > 0 && y <= lo + GALLERY_HEIGHT && p.d < r + GALLERY_DEPTH) {
					double bays = Math.cos(p.angle * (6 + j * 2) + p.seed);
					return bays > -0.2;
				}
				return false;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ blocks

	/**
	 * The block at a solid position. {@code depth} is how many solid blocks lie above it (0 = the surface),
	 * {@code slope} the steepness of the surface around it (blocks of rise per block).
	 */
	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, 4301);
		if (c.pit != null && c.pit.d < c.pit.radius + GALLERY_DEPTH && y <= c.pit.top) {
			// the pit: its floor gravel and gold, its cut walls layered rock with seams of gold
			int deepest = c.pit.benches;
			if (depth == 0 && y <= level(c.pit, deepest) + 1) {
				return g < 0.12 ? Material.HOARDED_RAW_GOLD : g < 0.5 ? Material.GRAVEL : Material.TUFF;
			}
			return strata(x, y, z, g);
		}
		if (depth == 0) {
			if (slope > 1.4) {
				// a heap's risers are its dark bulk showing; elsewhere a steep face shows the layers
				return c.mound > 0.05 ? (g < 0.3 ? Material.SMOOTH_BASALT : Material.BLACKSTONE) : strata(x, y, z, g);
			}
			// patches a few blocks across, ragged at their edges, instead of per-block static
			double patch = fbm(x, z, 7, 2, 4302) * 0.35 + (g - 0.5) * 0.3;
			if (c.lane > 0.5 + patch * 0.4) {
				return patch < 0.05 ? Material.GRAVEL : Material.TUFF;
			}
			if (c.mound > 0.78 + patch * 0.2) {
				return g < 0.06 ? Material.HOARDED_GOLD : Material.HOARDED_RAW_GOLD;
			}
			if (c.mound > 0.2 + patch * 0.15) {
				double gilt = smoothstep(0.2, 0.75, c.mound);
				return patch < -0.25 + 0.6 * gilt ? Material.GILDED : Material.BLACKSTONE;
			}
			// the open ground: blackstone, dust settling in the hollows
			if (c.roll < -1.0 + patch * 1.5) {
				return patch < 0 ? Material.TUFF : Material.SOUL_SOIL;
			}
			return patch > 0.3 ? Material.BASALT : Material.BLACKSTONE;
		}
		if (depth < 3 && slope < 1.4 && c.mound > 0.2) {
			return Material.GILDED;
		}
		return strata(x, y, z, g);
	}

	/** Rock in layers, gently tilted and bent, so every cut face and steep side shows bands. */
	private static Material strata(int x, int y, int z, double g) {
		double layer = y + 3 * fbm(x, z, 90, 2, 4401) + 0.02 * x;
		int band = Math.floorMod((int) Math.floor(layer / 3.0), 7);
		return switch (band) {
			case 0, 4 -> Material.BLACKSTONE;
			case 1 -> Material.BASALT;
			case 2 -> Material.GILDED;
			case 3 -> Material.SMOOTH_BASALT;
			case 5 -> Material.DEEPSLATE;
			default -> Material.BASALT;
		};
	}
}
