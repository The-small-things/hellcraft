package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.MapMemo;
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
 * Circle III, Gluttony: the ground has drunk the foul rain for ever and sags under it. Pure math (no Minecraft), like
 * {@link GreedTerrain}, so the offline preview and the game agree block for block.
 *
 * <ul>
 * <li>sagging hollows: the whole circle is quilted into soft bowls of mud, each sunk a few blocks, with firm rims of packed
 * mud and roots between them (the mud swallows whoever stands still, so the rims are the ways across);</li>
 * <li>mudflows: tongues of mud crawling down toward Greed, thick and round-fronted, their lips lolling over their fronts;</li>
 * <li>blisters: hollow domes of packed mud swollen out of the hollows, some burst at the top or torn open at the side;</li>
 * <li>sinkholes: a narrow mouth in a hollow's floor opening into a bell-shaped hole beneath, its floor deep in mud;</li>
 * <li>a slumped edge under the cliff from Lust: blocks of ground slid down and tipped back toward the cliff.</li>
 * </ul>
 */
public final class GluttonyTerrain {
	private GluttonyTerrain() {
	}

	private static double OUTER;
	private static double INNER;
	private static final double EDGE_FADE = 40.0;
	private static final double BLEND = 16.0;
	private static final int SEED = 7001;

	/** The hollows' cell size (blocks). */
	private static final double HOLLOW = 58.0;
	private static final double LOBE_CELL = 80.0;
	/** Blisters and sinkholes share one grid: a cell holds one, the other or neither. */
	private static final double POCK_CELL = 52.0;
	/** Sinkhole floors stay above this (well clear of the sea and its aquifers). */
	private static final double LOWEST_FLOOR = 66;

	public enum Material {
		MUD, PACKED_MUD, ROOTS, COARSE_DIRT, ROOTED_DIRT, CLAY, BONE
	}

	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		return InfernoGeometry.zoneAt(x, z) == Zone.GLUTTONY;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, Math.min(re - INNER, OUTER - re));
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(GluttonyTerrain::column);

	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** True where the ground is open and level enough to build on (set pieces keep to it): off blisters, sinkholes and mudflows. */
	public static boolean openGround(int x, int z) {
		Column c = cached(x, z);
		return c.w <= 0 || c.lobe < 0.5 && c.pockCount == 0 && slope(x, z) < 1;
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
		public double height;
		public double w;
		/** The ground under any mudflow, blister or sinkhole. */
		public double flat;
		/** Distance to the nearest rim between hollows (blocks). */
		double edge;
		/** How sunk the hollow is here, 0 on a rim to 1 at its middle. */
		double sag;
		/** Thickness of a mudflow here, upright. */
		double lobe;
		/** Nearby mudflows: {headX, headZ, inX, inZ, length, width, thickness, lip, wobble seed}. */
		double[][] lobes;
		int lobeCount;
		/** Nearby blisters and sinkholes: {kind (0 blister, 1 sinkhole), x, z, ...}. */
		double[][] pocks;
		int pockCount;
	}

	// ------------------------------------------------------------------ the floor

	/** The floor at a column, without mudflows, blisters or sinkholes: {height, edge, sag}. */
	static double[] floor(double x, double z, double w) {
		double base = InfernoGeometry.baseHeight(x, z);
		if (w <= 0) {
			return new double[]{base, 99, 0};
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		double t = (OUTER - re) / (OUTER - INNER);
		// the slumped edge under Lust's cliff: three blocks of ground slid down, each tipped back toward the cliff
		double slump = 0;
		double tt = t + 0.02 * fbm(x, z, 140, 2, SEED + 1);
		for (int k = 0; k < 3; k++) {
			double into = (tt - 0.025 - k * 0.035) / 0.035;
			if (into >= 0 && into < 1) {
				slump = -(3 - k) * 1.2 - 1.8 + 2.0 * into; // low at its back, against the scarp; higher at its toe
			}
		}
		slump *= smoothstep(0.0, 0.02, tt);
		// the hollows: warped cells, each sunk to its own depth, with raised rims between
		double gx = warpX(x, z) / HOLLOW, gz = warpZ(x, z) / HOLLOW;
		int ci = (int) Math.floor(gx), cj = (int) Math.floor(gz);
		double f1 = 1e9, f2 = 1e9;
		int bi = 0, bj = 0;
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double px = i + 0.15 + 0.7 * cell(i, j, SEED + 4), pz = j + 0.15 + 0.7 * cell(i, j, SEED + 5);
				double d = Math.hypot(gx - px, gz - pz);
				if (d < f1) {
					f2 = f1;
					f1 = d;
					bi = i;
					bj = j;
				} else if (d < f2) {
					f2 = d;
				}
			}
		}
		double edge = (f2 - f1) * 0.5 * HOLLOW;
		double sag = smoothstep(0, 16, edge);
		double depth = 2.5 + 5.5 * cell(bi, bj, SEED + 6);
		double rim = (1.2 + 1.8 * smoothstep(-0.4, 0.5, perlin(x / 40, z / 40, SEED + 10))) * bump(edge, 0, 4);
		double hummock = 0.7 * fbm(x, z, 11, 2, SEED + 7);
		// softer and deeper toward Greed, where the filth drains
		double soak = 0.75 + 0.5 * t;
		// and the whole sodden plain swells and sags in long bellies under the quilt
		double swell = 7 * fbm(x, z, 260, 2, SEED + 11) * smoothstep(0.1, 0.3, t);
		double h = base + w * (slump + swell + rim - depth * sag * soak + hummock * sag);
		return new double[]{h, edge, sag};
	}

	private static double warpX(double x, double z) {
		return x + 18 * perlin(x / 70, z / 70, SEED + 2) + 5 * perlin(x / 17, z / 17, SEED + 8);
	}

	private static double warpZ(double x, double z) {
		return z + 18 * perlin(x / 70 + 7.3, z / 70, SEED + 3) + 5 * perlin(x / 17 + 3.1, z / 17, SEED + 9);
	}

	/** A hollow's middle (its site, from warped space back to the world). */
	private static double[] site(int i, int j) {
		double sx = (i + 0.15 + 0.7 * cell(i, j, SEED + 4)) * HOLLOW, sz = (j + 0.15 + 0.7 * cell(i, j, SEED + 5)) * HOLLOW;
		double x = sx, z = sz;
		for (int k = 0; k < 4; k++) {
			x += sx - warpX(x, z);
			z += sz - warpZ(x, z);
		}
		return new double[]{x, z};
	}

	public static Column column(double x, double z) {
		Column c = new Column();
		double re = InfernoGeometry.effectiveRadius(x, z);
		c.w = weight(x, z, re);
		double[] f = floor(x, z, c.w);
		c.base = InfernoGeometry.baseHeight(x, z);
		c.flat = f[0];
		c.edge = f[1];
		c.sag = f[2];
		c.height = c.flat;
		if (c.w <= 0) {
			return c;
		}
		lobes(x, z, c);
		if (c.lobeCount > 0) {
			c.lobe = c.w * lobeThickness(c, x, z, 0);
			c.height = c.flat + c.lobe;
		}
		pocks(x, z, c);
		for (int n = 0; n < c.pockCount; n++) {
			double[] p = c.pocks[n];
			if (p[0] == 0) {
				// a blister's top
				double dx = x + 0.5 - p[1], dz = z + 0.5 - p[2];
				double q = 1 - (dx * dx + dz * dz) / (p[4] * p[4]);
				if (q > 0) {
					c.height = Math.max(c.height, p[3] + p[5] * Math.sqrt(q));
				}
			}
		}
		return c;
	}

	// ------------------------------------------------------------------ mudflows

	private static final double[] NONE = new double[0];
	/** Each thread's mudflows and pocks worked out so far, by cell (they're asked for again by every column near them). */
	private static final MapMemo<java.util.HashMap<Long, double[]>> LOBE_MEMO = MapMemo.of(java.util.HashMap::new);
	private static final MapMemo<java.util.HashMap<Long, double[]>> POCK_MEMO = MapMemo.of(java.util.HashMap::new);

	private static double[] memo(MapMemo<java.util.HashMap<Long, double[]>> memo, int i, int j, boolean pock) {
		java.util.HashMap<Long, double[]> map = memo.get();
		long key = (long) i << 32 ^ (j & 0xffffffffL);
		double[] v = map.get(key);
		if (v == null) {
			if (map.size() > 8192) {
				map.clear();
			}
			v = pock ? pockAt(i, j) : lobeAt(i, j);
			map.put(key, v);
		}
		return v;
	}

	private static void lobes(double x, double z, Column c) {
		int ci = (int) Math.floor(x / LOBE_CELL), cj = (int) Math.floor(z / LOBE_CELL);
		for (int i = ci - 2; i <= ci + 2; i++) {
			for (int j = cj - 2; j <= cj + 2; j++) {
				double[] l = memo(LOBE_MEMO, i, j, false);
				if (l == NONE) {
					continue;
				}
				double reach = l[4] + l[5] + 4;
				if (Math.abs(x - l[0]) > reach || Math.abs(z - l[1]) > reach) {
					continue;
				}
				if (c.lobes == null) {
					c.lobes = new double[25][];
				}
				c.lobes[c.lobeCount++] = l;
			}
		}
	}

	/** The mudflow of a cell: {headX, headZ, inX, inZ, length, width, thickness, lip, wobble seed}, or NONE. */
	private static double[] lobeAt(int i, int j) {
		if (cell(i, j, SEED + 20) > 0.5) {
			return NONE;
		}
		double hx = (i + 0.1 + 0.8 * cell(i, j, SEED + 21)) * LOBE_CELL;
		double hz = (j + 0.1 + 0.8 * cell(i, j, SEED + 22)) * LOBE_CELL;
		if (!inside(hx, hz)) {
			return NONE;
		}
		double length = 45 + 70 * cell(i, j, SEED + 23);
		double width = 7 + 7 * cell(i, j, SEED + 24);
		double hr = Math.hypot(hx, hz);
		double hre = InfernoGeometry.effectiveRadius(hx, hz);
		double t = (OUTER - hre) / (OUTER - INNER);
		// more of them under the slope from Lust, fewer by Greed; none whose head is in the seam
		if (t < 0.12 || t > 0.9 || cell(i, j, SEED + 25) > 1.2 - t || weight(hx, hz, hre) < 0.7) {
			return NONE;
		}
		// it flows inward (downhill), turned a little off straight
		double turn = (cell(i, j, SEED + 26) - 0.5) * 0.9;
		double ix = -hx / hr, iz = -hz / hr;
		double cs = Math.cos(turn), sn = Math.sin(turn);
		return new double[]{hx, hz, ix * cs - iz * sn, ix * sn + iz * cs, length, width, 3 + 4 * cell(i, j, SEED + 27),
				1.2 + 1.6 * cell(i, j, SEED + 28), i * 31 + j * 17};
	}

	/**
	 * A mudflow's thickness at a column, its front pushed {@code reach} blocks further on (the upper layers loll forward
	 * over the front): rounded at its head, thinning and narrowing up its tail, its edges lobed.
	 */
	private static double lobeThickness(Column c, double x, double z, double reachShare) {
		double best = 0;
		for (int n = 0; n < c.lobeCount; n++) {
			double[] l = c.lobes[n];
			double reach = reachShare * l[7];
			double dx = x + 0.5 - l[0], dz = z + 0.5 - l[1];
			double u = dx * l[2] + dz * l[3] - reach; // past the head is positive
			double v = -dx * l[3] + dz * l[2];
			double len = l[4], wid = l[5];
			if (u > wid || u < -len - wid) {
				continue;
			}
			// distance from the centre line (head-wid to head-len), the width tapering up the tail
			double s = clamp(-(u + wid) / (len - wid), 0, 1);
			double along = u + wid > 0 ? u + wid : (u < -len ? u + len : 0);
			double d = Math.hypot(along, v);
			double halfWidth = wid * (1 - 0.45 * s);
			double wobble = 1.6 * perlin(u / 9, v / 9, (int) l[8] + SEED);
			double inside = halfWidth + wobble - d;
			if (inside <= 0) {
				continue;
			}
			double h = l[6] * (1 - 0.6 * s) * (0.6 * smoothstep(0, 2.5, inside) + 0.4 * Math.min(1, inside / halfWidth));
			best = Math.max(best, h);
		}
		return best;
	}

	// ------------------------------------------------------------------ blisters and sinkholes

	private static void pocks(double x, double z, Column c) {
		// one to a hollow, at its middle: a blister, a sinkhole or neither
		int ci = (int) Math.floor(x / HOLLOW), cj = (int) Math.floor(z / HOLLOW);
		for (int i = ci - 2; i <= ci + 2; i++) {
			for (int j = cj - 2; j <= cj + 2; j++) {
				double[] p = memo(POCK_MEMO, i, j, true);
				if (p == NONE || Math.abs(x - p[1]) > 18 || Math.abs(z - p[2]) > 18) {
					continue;
				}
				if (c.pocks == null) {
					c.pocks = new double[25][];
				}
				c.pocks[c.pockCount++] = p;
			}
		}
	}

	/** The blister or sinkhole in a hollow's middle, or NONE. */
	private static double[] pockAt(int i, int j) {
		double roll = cell(i, j, SEED + 40);
		if (roll > 0.5) {
			return NONE;
		}
		boolean blister = roll < 0.32;
		double[] at0 = site(i, j);
		double px = at0[0], pz = at0[1];
		if (!inside(px, pz)) {
			return NONE;
		}
		double pw = weight(px, pz, InfernoGeometry.effectiveRadius(px, pz));
		if (pw < 0.85) {
			return NONE;
		}
		double[] f = floor(px, pz, pw);
		// in a hollow's middle, off the rims
		if (f[2] < 0.6) {
			return NONE;
		}
		Column at = new Column();
		lobes(px, pz, at);
		if (at.lobeCount > 0 && lobeThickness(at, px, pz, 0) > 0.2) {
			return NONE;
		}
		double a = cell(i, j, SEED + 43), b = cell(i, j, SEED + 44), k = cell(i, j, SEED + 45);
		if (blister) {
			double radius = 7 + 9 * a;
			// {0, x, z, ground, radius, height, shell, burst (0 none, 1 top, 2 side), tear angle}
			return new double[]{0, px, pz, f[0] - 1.5, radius, radius * (0.55 + 0.3 * b), 1.6 + 0.8 * b,
					k < 0.4 ? 1 : k < 0.75 ? 2 : 0, cell(i, j, SEED + 46) * 6.2832};
		}
		double mouth = 3 + 3 * a;
		double depth = Math.min(13 + 8 * b, f[0] - LOWEST_FLOOR);
		// {1, x, z, ground, mouth, cavern radius, floor, crust}
		return new double[]{1, px, pz, f[0], mouth, mouth + 5 + 5 * k, f[0] - depth, 3 + b};
	}

	/** +1 inside a blister's shell, -1 in its hollow (or torn away), 0 elsewhere. */
	private static int blister(double[] p, double x, double y, double z) {
		double dx = x + 0.5 - p[1], dz = z + 0.5 - p[2], dy = y - p[3];
		if (dy < 0) {
			return 0;
		}
		double r = p[4], h = p[5], shell = p[6];
		double outer = (dx * dx + dz * dz) / (r * r) + dy * dy / (h * h);
		if (outer > 1) {
			return 0;
		}
		double ri = r - shell, hi = h - shell;
		double inner = (dx * dx + dz * dz) / (ri * ri) + dy * dy / (hi * hi);
		if (p[7] == 1 && dy > h - shell - 1.5) {
			// burst at the top: a ragged hole
			double d = Math.sqrt(dx * dx + dz * dz);
			double hole = r * 0.45 + 1.2 * Math.sin(Math.atan2(dz, dx) * 5 + p[8]);
			if (d < hole) {
				return -1;
			}
		}
		if (p[7] == 2 && dy < h * 0.65) {
			// torn open at one side, low down: a way in
			double ang = Math.atan2(dz, dx) - p[8];
			ang = Math.atan2(Math.sin(ang), Math.cos(ang));
			if (Math.abs(ang) < 0.45 - 0.35 * dy / h) {
				return -1;
			}
		}
		return inner < 1 && dy > 0.5 ? -1 : 1;
	}

	/** True in a sinkhole's open space: its mouth through the crust, and the bell-shaped hole under it. */
	private static boolean sinkhole(double[] p, double x, double y, double z) {
		double ground = p[3], floor = p[6], crust = p[7];
		if (y < floor || y > ground + 3) {
			return false;
		}
		double dx = x + 0.5 - p[1], dz = z + 0.5 - p[2];
		double d = Math.sqrt(dx * dx + dz * dz);
		double ragged = 0.8 * Math.sin(Math.atan2(dz, dx) * 4 + p[1]) + 0.5 * Math.sin(Math.atan2(dz, dx) * 9 + p[2]);
		double top = ground - crust;
		if (y >= top) {
			// the mouth, widening a little toward the top where it has slumped in
			return d < p[4] + ragged + 0.6 * Math.max(0, y - ground + 1);
		}
		// the bell: widest a third of the way down from the crust, closing toward a rounded floor
		double s = (top - y) / (top - floor);
		double bell = p[5] * Math.sqrt(Math.max(0, Math.sin(Math.PI * Math.min(1, 0.15 + s * 0.95)))) ;
		return d < Math.max(p[4], bell) + ragged;
	}

	/**
	 * The sinkhole whose hole takes in this column, as {floor, underside of its crust}, or null: GluttonySinkFeature fills its
	 * floor with filthy water (deep enough to break a fall) and hangs roots under the crust.
	 */
	public static double[] sinkholeAt(int x, int z) {
		if (blend(x, z) < 1) {
			return null;
		}
		Column c = cached(x, z);
		for (int n = 0; n < c.pockCount; n++) {
			double[] p = c.pocks[n];
			if (p[0] == 1 && sinkhole(p, x, p[6] + 1, z)) {
				return new double[]{p[6], p[3] - p[7]};
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ density

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.height - y;
		}
		for (int n = 0; n < c.pockCount; n++) {
			double[] p = c.pocks[n];
			if (p[0] == 1 && sinkhole(p, x, y, z)) {
				return -1;
			}
		}
		for (int n = 0; n < c.pockCount; n++) {
			double[] p = c.pocks[n];
			if (p[0] == 0) {
				int b = blister(p, x, y, z);
				if (b != 0) {
					return b;
				}
			}
		}
		double up = y - c.flat;
		if (up <= 0) {
			return -up;
		}
		if (c.lobeCount > 0 && up < 9) {
			// each layer of the mudflow reaches a little further than the one under it: the lip lolls over the front
			double share = smoothstep(0, 1, up / 5.5);
			if (lobeThickness(c, x, z, share) * c.w > up) {
				return 1;
			}
		}
		return -1;
	}

	// ------------------------------------------------------------------ blocks

	/** 0 off every blister, 1 in a blister's shell. */
	private static boolean inBlister(Column c, double x, double y, double z) {
		for (int n = 0; n < c.pockCount; n++) {
			double[] p = c.pocks[n];
			if (p[0] == 0 && blister(p, x, y, z) == 1) {
				return true;
			}
		}
		return false;
	}

	private static boolean nearSinkhole(Column c, double y) {
		for (int n = 0; n < c.pockCount; n++) {
			double[] p = c.pocks[n];
			if (p[0] == 1 && y < p[3] + 1) {
				return true;
			}
		}
		return false;
	}

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		if (c.pockCount > 0 && y > c.flat - 2 && inBlister(c, x, y, z)) {
			// a blister's skin: packed mud veined with roots
			return g < 0.2 ? Material.ROOTS : Material.PACKED_MUD;
		}
		if (c.pockCount > 0 && y < c.flat - 2 && nearSinkhole(c, y)) {
			// a sinkhole's walls and floor
			if (depth == 0 && slope < 1.5) {
				return Material.MUD;
			}
			return strata(x, y, z, g);
		}
		boolean onLobe = y > c.flat + 0.5;
		if (depth == 0) {
			if (onLobe) {
				return slope > 1.4 ? strata(x, y, z, g) : g < 0.08 ? Material.ROOTED_DIRT : Material.MUD;
			}
			if (c.edge < 2.8 && slope < 1.6) {
				// the rims: firm ground, packed mud and mangrove roots (the mud can't take you down through them)
				return g < 0.55 ? Material.ROOTS : Material.PACKED_MUD;
			}
			if (slope > 1.5) {
				return strata(x, y, z, g);
			}
			// the hollows: soft mud, coarser at their shoulders
			double patch = fbm(x, z, 9, 2, SEED + 61) * 0.5 + (g - 0.5) * 0.3;
			if (c.sag < 0.45 && patch > 0.1) {
				return Material.COARSE_DIRT;
			}
			return patch < -0.35 ? Material.CLAY : Material.MUD;
		}
		if (depth < 3 && !onLobe) {
			return c.edge < 2.8 ? Material.PACKED_MUD : Material.MUD;
		}
		return strata(x, y, z, g);
	}

	/** Bands of mud, packed mud, clay and dirt laid down by the rain, with the gluttons' bones in one of them. */
	private static Material strata(int x, int y, int z, double g) {
		double layer = y + 1.2 * fbm(x, z, 70, 2, SEED + 70);
		int band = Math.floorMod((int) Math.floor(layer / 1.7), 7);
		return switch (band) {
			case 1 -> Material.CLAY;
			case 3 -> g < 0.05 ? Material.BONE : Material.COARSE_DIRT;
			case 5 -> Material.MUD;
			default -> Material.PACKED_MUD;
		};
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		OUTER = InfernoGeometry.outerRadius(Zone.GLUTTONY);
		INNER = InfernoGeometry.outerRadius(Zone.GREED);
	}

	static {
		rescale();
	}
}
