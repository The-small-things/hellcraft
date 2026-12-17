package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Zone;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.bump;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.cell;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.fbm;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.grain;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.perlin;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.smoothstep;

/**
 * The Vestibule, where the souls who never took a side run for ever after a banner, stung by wasps and hornets. Pure
 * math (no Minecraft), like {@link GreedTerrain}, so the offline preview and the game agree block for block.
 * <ul>
 * <li>a dreary plain, trampled into ruts that circle the ring, braiding and parting, with low banks between them;</li>
 * <li>pans of trodden mud;</li>
 * <li>the hornets' mounds: knobbly earthen spires in clusters, ringed like a wasp's nest, some hollow, the comb showing
 * through the holes in their sides.</li>
 * </ul>
 * The roads keep their level ground ({@link InfernoGeometry#levelling}); the cliffs at either edge keep their shape.
 */
public final class VestibuleTerrain {
	private VestibuleTerrain() {
	}

	private static final double OUTER = InfernoGeometry.outerRadius(Zone.VESTIBULE);
	private static final double INNER = InfernoGeometry.outerRadius(Zone.ACHERON);
	private static final double BLEND = 10.0;
	private static final int SEED = 1401;

	private static final double PAN_CELL = 70.0;
	private static final double MOUND_CELL = 26.0;

	public enum Material {
		COARSE_DIRT, DIRT, GRASS, GRAVEL, TUFF, ANDESITE, MUD, PACKED_MUD, TERRACOTTA, HONEYCOMB
	}

	public static boolean inside(double x, double z) {
		return InfernoGeometry.zoneAt(x, z) == Zone.VESTIBULE;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, Math.min(re - INNER, OUTER - re));
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(VestibuleTerrain::column);

	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** True where the ground is open plain (set pieces keep to it). */
	public static boolean openGround(int x, int z) {
		Column c = cached(x, z);
		return c.w <= 0 || c.moundCount == 0 && c.pan <= 0 && slope(x, z) < 1;
	}

	static double weight(double x, double z, double re) {
		double w = smoothstep(0, 40, re - INNER) * smoothstep(0, 30, OUTER - re);
		return w <= 0 ? 0 : w * (1.0 - InfernoGeometry.levelling(x, z));
	}

	public static final class Column {
		public double base;
		public double height;
		public double w;
		public double ground;
		/** How deep the ruts are here, and how much of a pan this is (0 to 1). */
		double rut;
		double pan;
		double[][] mounds;
		int moundCount;
	}

	/** The plain before ruts and pans (a gentle swell). */
	private static double plain(double x, double z) {
		return 4 * fbm(x, z, 220, 3, SEED + 1) + 0.5 * fbm(x, z, 26, 2, SEED + 2);
	}

	public static Column column(double x, double z) {
		Column c = new Column();
		double re = InfernoGeometry.effectiveRadius(x, z);
		c.base = InfernoGeometry.baseHeight(x, z);
		c.w = weight(x, z, re);
		c.height = c.base;
		c.ground = c.base;
		if (c.w <= 0) {
			return c;
		}
		double h = plain(x, z);
		c.rut = ruts(x, z, re);
		h -= c.rut;
		// pans of trodden mud: level floors a block or two down
		double[] p = pan(x, z);
		if (p != null) {
			double q = Math.hypot((x + 0.5 - p[0]) / p[2], (z + 0.5 - p[1]) / p[3]) + 0.25 * perlin(x / 9, z / 9, SEED + 3);
			c.pan = smoothstep(1.0, 0.8, q);
			if (c.pan > 0) {
				h = h + (Math.min(h, p[4]) - h) * c.pan;
				c.rut *= 1 - c.pan;
			}
		}
		c.ground = c.base + c.w * h;
		c.height = c.ground;
		mounds(x, z, c);
		for (int n = 0; n < c.moundCount; n++) {
			c.height = Math.max(c.height, moundTop(c.mounds[n], x, z));
		}
		return c;
	}

	// ------------------------------------------------------------------ ruts

	/**
	 * How deep the trampled ruts are at a column: two sets of tracks running round the ring, each wandering, braiding with
	 * the other, starting and stopping; a low bank thrown up either side.
	 */
	private static double ruts(double x, double z, double re) {
		double trampled = smoothstep(-0.6, -0.15, fbm(x, z, 260, 2, SEED + 4));
		if (trampled <= 0) {
			return 0;
		}
		double theta = Math.atan2(z, x);
		double arc = theta * re;
		double total = 0;
		for (int set = 0; set < 2; set++) {
			double spacing = set == 0 ? 13 : 9;
			double u = re + (set == 0 ? 10 : 15) * perlin(x / (set == 0 ? 260 : 170), z / (set == 0 ? 260 : 170), SEED + 5 + set);
			double k = Math.floor(u / spacing);
			double f = u / spacing - k;
			// each track comes and goes along its length
			double on = smoothstep(-0.35, 0.05, perlin(arc / 70, k * 1.7 + set * 31, SEED + 7));
			double deep = (set == 0 ? 2.5 : 1.7) * (0.7 + 0.3 * perlin(arc / 25, k * 1.3, SEED + 8));
			double rut = deep * bump(f, 0.5, set == 0 ? 0.24 : 0.2) - 0.7 * (bump(f, 0.22, 0.09) + bump(f, 0.78, 0.09));
			total = set == 0 ? rut * on : Math.max(total, rut * on) + Math.min(0, rut * on) * 0.5;
		}
		return total * trampled;
	}

	// ------------------------------------------------------------------ pans

	private static final double[] NONE = new double[0];
	private static final ThreadLocal<java.util.HashMap<Long, double[]>> PANS = ThreadLocal.withInitial(java.util.HashMap::new);
	private static final ThreadLocal<java.util.HashMap<Long, double[]>> MOUNDS = ThreadLocal.withInitial(java.util.HashMap::new);

	private static double[] memo(ThreadLocal<java.util.HashMap<Long, double[]>> memo, int i, int j, boolean pan) {
		java.util.HashMap<Long, double[]> map = memo.get();
		long key = (long) i << 32 ^ (j & 0xffffffffL);
		double[] v = map.get(key);
		if (v == null) {
			if (map.size() > 8192) {
				map.clear();
			}
			v = pan ? panAt(i, j) : moundAt(i, j);
			map.put(key, v);
		}
		return v;
	}

	private static double[] pan(double x, double z) {
		int ci = (int) Math.floor(x / PAN_CELL), cj = (int) Math.floor(z / PAN_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double[] p = memo(PANS, i, j, true);
				if (p.length > 0 && Math.abs(x - p[0]) < p[2] * 1.3 + 2 && Math.abs(z - p[1]) < p[3] * 1.3 + 2) {
					return p;
				}
			}
		}
		return null;
	}

	/** A pan: {x, z, x radius, z radius, floor (plain offset)}. */
	private static double[] panAt(int i, int j) {
		if (cell(i, j, SEED + 20) > 0.45) {
			return NONE;
		}
		double px = (i + 0.25 + 0.5 * cell(i, j, SEED + 21)) * PAN_CELL;
		double pz = (j + 0.25 + 0.5 * cell(i, j, SEED + 22)) * PAN_CELL;
		if (InfernoGeometry.zoneAt(px, pz) != Zone.VESTIBULE || weight(px, pz, InfernoGeometry.effectiveRadius(px, pz)) < 0.9) {
			return NONE;
		}
		double rx = 9 + 12 * cell(i, j, SEED + 23), rz = rx * (0.55 + 0.45 * cell(i, j, SEED + 24));
		return new double[]{px, pz, rx, rz, plain(px, pz) - 1.4};
	}

	// ------------------------------------------------------------------ the hornets' mounds

	private static void mounds(double x, double z, Column c) {
		int ci = (int) Math.floor(x / MOUND_CELL), cj = (int) Math.floor(z / MOUND_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double[] m = memo(MOUNDS, i, j, false);
				if (m.length == 0 || Math.abs(x - m[0]) > m[2] * 1.6 + 1 || Math.abs(z - m[1]) > m[2] * 1.6 + 1) {
					continue;
				}
				if (c.mounds == null) {
					c.mounds = new double[9][];
				}
				c.mounds[c.moundCount++] = m;
			}
		}
	}

	/** A mound: {x, z, radius, foot, height, phase, hollow (0/1), holes, hole angles...}. In clusters. */
	private static double[] moundAt(int i, int j) {
		double mx = (i + 0.2 + 0.6 * cell(i, j, SEED + 30)) * MOUND_CELL;
		double mz = (j + 0.2 + 0.6 * cell(i, j, SEED + 31)) * MOUND_CELL;
		double cluster = smoothstep(0.0, 0.4, fbm(mx, mz, 340, 2, SEED + 32));
		if (cell(i, j, SEED + 33) > 0.65 * cluster) {
			return NONE;
		}
		if (InfernoGeometry.zoneAt(mx, mz) != Zone.VESTIBULE) {
			return NONE;
		}
		double radius = 3.5 + 3.5 * cell(i, j, SEED + 34);
		for (int k = 0; k < 8; k++) {
			double a = k * Math.PI / 4;
			double px = mx + Math.cos(a) * (radius * 1.6 + 4), pz = mz + Math.sin(a) * (radius * 1.6 + 4);
			if (weight(px, pz, InfernoGeometry.effectiveRadius(px, pz)) < 0.95) {
				return NONE;
			}
		}
		double foot = InfernoGeometry.baseHeight(mx, mz) + plain(mx, mz) - 1.5;
		double height = (9 + 14 * cell(i, j, SEED + 35)) * (0.7 + 0.4 * cluster) * (0.6 + 0.4 * radius / 7);
		boolean hollow = radius > 4.2 && height >= 12 && cell(i, j, SEED + 36) < 0.6;
		int holes = hollow ? 2 + (int) Math.floor(2 * cell(i, j, SEED + 37)) : 0;
		double[] m = new double[8 + holes];
		m[0] = mx;
		m[1] = mz;
		m[2] = radius;
		m[3] = foot;
		m[4] = height;
		m[5] = cell(i, j, SEED + 38) * 6.28;
		m[6] = hollow ? 1 : 0;
		m[7] = holes;
		for (int h = 0; h < holes; h++) {
			m[8 + h] = (h + 0.3 * cell(i + h, j, SEED + 39)) * 2 * Math.PI / holes + m[5];
		}
		return m;
	}

	/** The mound's radius at height y in direction a: a knobbly cone flared at the foot, ringed like paper comb. */
	private static double moundRadius(double[] m, double a, double y) {
		double t = (y - m[3]) / m[4];
		if (t < 0 || t > 1) {
			return 0;
		}
		double r = m[2] * Math.pow(1 - t, 0.6);
		r *= 1 + 0.45 * smoothstep(2.5, 0, y - m[3]);
		r *= 1 + 0.2 * perlin(a * 2 + m[5], y / 2.5, SEED + 40) + 0.06 * Math.sin(y * 1.25 + m[5]);
		return r;
	}

	private static boolean moundAt(double[] m, double x, double y, double z) {
		double dx = x + 0.5 - m[0], dz = z + 0.5 - m[1];
		double d = Math.sqrt(dx * dx + dz * dz);
		if (d > m[2] * 1.6) {
			return false;
		}
		double a = Math.atan2(dz, dx);
		return d < moundRadius(m, a, y) && !hollowAt(m, dx, y, dz, d, a);
	}

	/** Inside the hollow nest or one of the holes bored into it. */
	private static boolean hollowAt(double[] m, double dx, double y, double dz, double d, double a) {
		if (m[6] == 0) {
			return false;
		}
		double cy = m[3] + 2.5 + m[4] * 0.22, ry = m[4] * 0.18 + 1;
		double rr = moundRadius(m, a, y) - 2.6;
		double e = (y - cy) / ry;
		if (rr > 0.8 && d * d / (rr * rr) + e * e < 1 && y > m[3] + 2.5) {
			return true;
		}
		for (int h = 0; h < (int) m[7]; h++) {
			double ha = m[8 + h];
			double u = dx * Math.cos(ha) + dz * Math.sin(ha), v = -dx * Math.sin(ha) + dz * Math.cos(ha);
			double hy = y - cy - 0.4 * u;
			if (u > 0 && y > m[3] + 2.5 && v * v + hy * hy < 1.25 * 1.25) {
				return true;
			}
		}
		return false;
	}

	private static double moundTop(double[] m, double x, double z) {
		double dx = x + 0.5 - m[0], dz = z + 0.5 - m[1];
		double d = Math.sqrt(dx * dx + dz * dz);
		if (d > m[2] * 1.6) {
			return -1e9;
		}
		double a = Math.atan2(dz, dx);
		for (double y = Math.floor(m[3] + m[4]); y >= m[3]; y -= 1) {
			if (d < moundRadius(m, a, y)) {
				return y;
			}
		}
		return -1e9;
	}

	// ------------------------------------------------------------------ density

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.height - y;
		}
		if (y > Math.max(c.height, c.ground) + 3 || y < c.ground - 6) {
			return c.ground - y;
		}
		for (int n = 0; n < c.moundCount; n++) {
			double[] m = c.mounds[n];
			if (y >= m[3] && y <= m[3] + m[4]) {
				double dx = x + 0.5 - m[0], dz = z + 0.5 - m[1];
				double d = Math.sqrt(dx * dx + dz * dz);
				double a = Math.atan2(dz, dx);
				if (hollowAt(m, dx, y, dz, d, a) && d < moundRadius(m, a, y) + 0.5) {
					return -1;
				}
				if (d < moundRadius(m, a, y)) {
					return 1;
				}
			}
		}
		return c.ground - y;
	}

	// ------------------------------------------------------------------ blocks

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		if (c.moundCount > 0 && y > c.ground - 1) {
			for (int n = 0; n < c.moundCount; n++) {
				double[] m = c.mounds[n];
				if (y < m[3] || y > m[3] + m[4]) {
					continue;
				}
				double dx = x + 0.5 - m[0], dz = z + 0.5 - m[1];
				double d = Math.sqrt(dx * dx + dz * dz);
				double a = Math.atan2(dz, dx);
				if (d < moundRadius(m, a, y) + 0.5) {
					// the comb inside: next to the nest's hollow
					if (m[6] > 0 && near(m, dx, y, dz)) {
						return Material.HONEYCOMB;
					}
					int ring = Math.floorMod((int) Math.floor(y + 0.6 * Math.sin(a * 3 + m[5])), 3);
					return ring == 0 ? Material.TERRACOTTA : Material.PACKED_MUD;
				}
			}
		}
		if (c.pan > 0.5) {
			return depth < 2 ? Material.MUD : depth < 4 ? Material.PACKED_MUD : strata(x, y, z, g);
		}
		if (depth == 0) {
			if (c.rut > 0.6) {
				return fbm(x, z, 9, 2, SEED + 61) > 0.05 ? Material.GRAVEL : g < 0.15 ? Material.MUD : Material.COARSE_DIRT;
			}
			double p = fbm(x, z, 30, 2, SEED + 62);
			if (p + 0.3 * (g - 0.5) > 0.42) {
				return Material.TUFF;
			}
			if (p + 0.3 * (g - 0.5) < -0.4 && c.rut < 0.1) {
				return Material.GRASS;
			}
			return g < 0.12 ? Material.GRAVEL : Material.COARSE_DIRT;
		}
		if (depth < 3) {
			return c.rut > 0.6 ? Material.GRAVEL : Material.DIRT;
		}
		return strata(x, y, z, g);
	}

	/** Within a block of the nest's hollow or a hole (the comb lining it). */
	private static boolean near(double[] m, double dx, double y, double dz) {
		for (double[] o : OFFSETS) {
			double ex = dx + o[0], ez = dz + o[2];
			double ed = Math.sqrt(ex * ex + ez * ez);
			if (hollowAt(m, ex, y + o[1], ez, ed, Math.atan2(ez, ex))) {
				return true;
			}
		}
		return false;
	}

	private static final double[][] OFFSETS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

	/** Grey tuff and andesite under the dust. */
	private static Material strata(int x, int y, int z, double g) {
		double layer = y + fbm(x, z, 80, 2, SEED + 70);
		return Math.floorMod((int) Math.floor(layer / 3.0), 3) == 1 ? Material.ANDESITE : Material.TUFF;
	}
}
