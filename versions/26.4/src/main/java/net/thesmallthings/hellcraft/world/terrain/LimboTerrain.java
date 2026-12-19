package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.MapMemo;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.Zone;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.cell;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.fbm;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.grain;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.perlin;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.smoothstep;

/**
 * Circle I, Limbo: the grey downs where the virtuous unbaptised sigh for ever. Pure math (no Minecraft), like
 * {@link GreedTerrain}, so the offline preview and the game agree block for block.
 *
 * <p>Nothing here is torment; the land is only old and worn, like limestone country:
 * <ul>
 * <li>downs: long, smooth swells of turf over pale rock;</li>
 * <li>limestone pavements on the high ground: bare rock in low benches, cut by grikes (narrow joints a few blocks deep)
 * in two crossing sets;</li>
 * <li>dolines: round hollows where the rock has dissolved, some with a throat dropping into a cave chamber below;</li>
 * <li>tors: stacks of weathered boulders on the crests, each block of the stack overhanging the one under it.</li>
 * </ul>
 * The Noble Castle's green, the Rests, roads, lairs and secret ways keep the old level ground
 * ({@link InfernoGeometry#levelling}); near Acheron the ground stays above the river.
 */
public final class LimboTerrain {
	private LimboTerrain() {
	}

	private static double OUTER;
	private static double INNER;
	private static final double BLEND = 12.0;
	/** Acheron's water reaches this far into Limbo (InfernoGeometry's river margin): the ground keeps above it. */
	private static final double SHORE = 120.0;
	private static final double ACHERON = 125;
	private static final int SEED = 1101;
	/** How high the downs swell (blocks either way). */
	private static final double SWELL = 15.0;

	private static final double DOLINE_CELL = 78.0;
	private static final double TOR_CELL = 64.0;
	/** Grike joints, blocks apart. */
	private static final double JOINT = 5.0;

	public enum Material {
		GRASS, DIRT, STONE, CALCITE, TUFF, ANDESITE, DIORITE, COBBLE, MOSSY_COBBLE, GRAVEL
	}

	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		return InfernoGeometry.zoneAt(x, z) == Zone.LIMBO;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, Math.min(re - INNER, OUTER - re));
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(LimboTerrain::column);

	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** True where the ground is open turf (set pieces keep to it). */
	public static boolean openGround(int x, int z) {
		Column c = cached(x, z);
		return c.w <= 0 || c.pavement < 0.4 && c.doline == null && c.torCount == 0 && c.towerCount == 0 && slope(x, z) < 1.2;
	}

	static double weight(double x, double z, double re) {
		double w = smoothstep(0, 40, re - INNER) * smoothstep(0, 30, OUTER - re);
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
		/** The turf or rock surface before grikes. */
		public double ground;
		/** How much of a limestone pavement this is (0 to 1), and how deep its grike here (0 off the joints). */
		public double pavement;
		double grike;
		/** The doline over this column: {x, z, radius, depth, rim, throat radius (0 for none), chamber floor, chamber top}. */
		double[] doline;
		double[][] tors;
		int torCount;
		boolean shore;
		/** How far down a dry valley this column is (0 to 1). */
		double valley;
		/** Karst towers near this column: {x, z, radius, foot, top, phase}. */
		double[][] towers;
		int towerCount;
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
		c.shore = re > OUTER - SHORE;
		double wx = x + 30 * perlin(x / 160, z / 160, SEED + 1), wz = z + 30 * perlin(x / 160 + 5.1, z / 160, SEED + 2);
		double swellN = fbm(wx, wz, 300, 3, SEED + 3);
		double h = SWELL * swellN + 5 * fbm(x, z, 90, 2, SEED + 6) + 1.2 * fbm(x, z, 28, 2, SEED + 4);
		// dry valleys winding through the downs, walled in bare rock
		double vn = Math.abs(perlin(wx / 260, wz / 260, SEED + 7) + 0.35 * perlin(wx / 90, wz / 90, SEED + 8));
		double valley = smoothstep(0.075, 0.03, vn) * smoothstep(-0.55, -0.1, perlin(x / 700, z / 700, SEED + 9));
		c.valley = valley;
		h -= (9 + 7 * smoothstep(0, 0.4, swellN)) * valley + 3 * smoothstep(0.14, 0.075, vn) * smoothstep(-0.55, -0.1, perlin(x / 700, z / 700, SEED + 9));
		// pavements on the high ground, in low benches
		c.pavement = smoothstep(0.05, 0.35, fbm(x, z, 170, 2, SEED + 5) + 0.6 * swellN - 0.15);
		if (c.pavement > 0) {
			double steps = h / 2.0;
			double whole = Math.floor(steps);
			double benched = 2 * (whole + smoothstep(0.8, 1.0, steps - whole));
			h += (benched - h) * c.pavement;
			c.grike = c.pavement > 0.55 ? grike(x, z) : 0;
		}
		double ground = c.base + c.w * h;
		dolines(x, z, c, ground);
		if (c.doline != null) {
			double[] d = c.doline;
			double q = Math.hypot(x + 0.5 - d[0], z + 0.5 - d[1]) / d[2];
			if (q < 1) {
				double bowl = Math.pow(1 - q * q, 1.4);
				ground = Math.min(ground, d[4]) - d[3] * bowl * c.w + (ground - Math.min(ground, d[4])) * (1 - bowl);
				c.grike = 0;
			}
		}
		if (c.shore) {
			ground = Math.max(ground, ACHERON + 2 + (c.base - ACHERON - 2) * (1 - c.w));
		}
		c.ground = ground;
		c.height = ground - c.grike;
		if (c.doline != null && c.doline[5] > 0 && Math.hypot(x + 0.5 - c.doline[0], z + 0.5 - c.doline[1]) < c.doline[5]) {
			c.height = c.doline[6];
		}
		towers(x, z, c);
		for (int n = 0; n < c.towerCount; n++) {
			c.height = Math.max(c.height, towerTop(c.towers[n], x, z));
		}
		tors(x, z, c);
		for (int n = 0; n < c.torCount; n++) {
			double[] t = c.tors[n];
			c.height = Math.max(c.height, torTop(t, x, z));
		}
		return c;
	}

	/** Depth of the grike at this column: two crossing sets of joints, a block wide, two to four deep. */
	private static double grike(double x, double z) {
		double a = 0.35 + 0.2 * perlin(x / 400, z / 400, SEED + 10);
		double ca = Math.cos(a), sa = Math.sin(a);
		double u = (x * ca + z * sa) / JOINT + 0.25 * perlin(x / 23, z / 23, SEED + 11);
		double v = (-x * sa + z * ca) / (JOINT * 1.6) + 0.25 * perlin(x / 23 + 4.4, z / 23, SEED + 12);
		double du = Math.abs(u - Math.floor(u) - 0.5) * JOINT, dv = Math.abs(v - Math.floor(v) - 0.5) * JOINT * 1.6;
		// not every joint opens all the way along
		double open = smoothstep(-0.2, 0.15, perlin(x / 13, z / 13, SEED + 13));
		boolean in = (du > JOINT / 2 - 0.55) || (dv > JOINT * 0.8 - 0.55 && open > 0.5);
		return in && open > 0.1 ? 2 + Math.floor(2.5 * cell((int) Math.floor(x / 3), (int) Math.floor(z / 3), SEED + 14)) : 0;
	}

	// ------------------------------------------------------------------ dolines

	private static final double[] NONE = new double[0];
	private static final MapMemo<java.util.HashMap<Long, double[]>> DOLINES = MapMemo.of(java.util.HashMap::new);
	private static final MapMemo<java.util.HashMap<Long, double[]>> TORS = MapMemo.of(java.util.HashMap::new);

	private static double[] memo(MapMemo<java.util.HashMap<Long, double[]>> memo, int i, int j, boolean tor) {
		java.util.HashMap<Long, double[]> map = memo.get();
		long key = (long) i << 32 ^ (j & 0xffffffffL);
		double[] v = map.get(key);
		if (v == null) {
			if (map.size() > 8192) {
				map.clear();
			}
			v = tor ? torAt(i, j) : dolineAt(i, j);
			map.put(key, v);
		}
		return v;
	}

	private static void dolines(double x, double z, Column c, double ground) {
		int ci = (int) Math.floor(x / DOLINE_CELL), cj = (int) Math.floor(z / DOLINE_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double[] d = memo(DOLINES, i, j, false);
				if (d.length > 0 && Math.hypot(x + 0.5 - d[0], z + 0.5 - d[1]) < d[2] + 1) {
					c.doline = d;
					return;
				}
			}
		}
	}

	private static double[] dolineAt(int i, int j) {
		if (cell(i, j, SEED + 20) > 0.7) {
			return NONE;
		}
		double dx = (i + 0.2 + 0.6 * cell(i, j, SEED + 21)) * DOLINE_CELL;
		double dz = (j + 0.2 + 0.6 * cell(i, j, SEED + 22)) * DOLINE_CELL;
		if (InfernoGeometry.zoneAt(dx, dz) != Zone.LIMBO) {
			return NONE;
		}
		double re = InfernoGeometry.effectiveRadius(dx, dz);
		if (weight(dx, dz, re) < 0.9) {
			return NONE;
		}
		boolean shore = re > OUTER - SHORE - 25;
		double radius = 8 + 11 * cell(i, j, SEED + 23);
		double depth = radius * (0.35 + 0.2 * cell(i, j, SEED + 24));
		// the rim: the downs' height at the centre, before the hollow
		double base = InfernoGeometry.baseHeight(dx, dz);
		double wx = dx + 30 * perlin(dx / 160, dz / 160, SEED + 1), wz = dz + 30 * perlin(dx / 160 + 5.1, dz / 160, SEED + 2);
		double rim = base + SWELL * fbm(wx, wz, 300, 3, SEED + 3);
		if (shore) {
			depth = Math.min(depth, Math.max(0, rim - ACHERON - 3));
		}
		double throat = !shore && cell(i, j, SEED + 25) < 0.4 ? 2.5 + 1.5 * cell(i, j, SEED + 26) : 0;
		double chamberFloor = rim - depth - 16 - 8 * cell(i, j, SEED + 27);
		return new double[]{dx, dz, radius, depth, rim, throat, chamberFloor, chamberFloor + 6 + 3 * cell(i, j, SEED + 28),
				10 + 6 * cell(i, j, SEED + 29)};
	}

	/** Inside a doline's throat or the chamber under it (air). */
	private static boolean cave(double[] d, double x, double y, double z, double ground) {
		if (d[5] <= 0) {
			return false;
		}
		double dx = x + 0.5 - d[0], dz = z + 0.5 - d[1];
		double r = Math.hypot(dx, dz);
		if (y > d[6] && y <= ground && r < d[5] + 0.6 * perlin(y / 3, Math.atan2(dz, dx) * 2, SEED + 30)) {
			return true;
		}
		// the chamber: a flattened dome, its floor a little uneven
		double mid = (d[6] + d[7]) / 2, half = (d[7] - d[6]) / 2 + 1;
		double e = (r / d[8]) * (r / d[8]) + ((y - mid) / half) * ((y - mid) / half);
		return e < 1 && y > d[6] + 0.8 * perlin(x / 6, z / 6, SEED + 31);
	}

	// ------------------------------------------------------------------ towers

	private static final double TOWER_CELL = 44.0;
	private static final MapMemo<java.util.HashMap<Long, double[]>> TOWERS = MapMemo.of(java.util.HashMap::new);

	private static void towers(double x, double z, Column c) {
		int ci = (int) Math.floor(x / TOWER_CELL), cj = (int) Math.floor(z / TOWER_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				java.util.HashMap<Long, double[]> map = TOWERS.get();
				long key = (long) i << 32 ^ (j & 0xffffffffL);
				double[] t = map.get(key);
				if (t == null) {
					if (map.size() > 8192) {
						map.clear();
					}
					t = towerAt(i, j);
					map.put(key, t);
				}
				if (t.length == 0 || Math.abs(x - t[0]) > t[2] * 1.5 + 2 || Math.abs(z - t[1]) > t[2] * 1.5 + 2) {
					continue;
				}
				if (c.towers == null) {
					c.towers = new double[9][];
				}
				c.towers[c.towerCount++] = t;
			}
		}
	}

	/** A karst tower: steep limestone standing out of the turf, in clusters. */
	private static double[] towerAt(int i, int j) {
		double tx = (i + 0.2 + 0.6 * cell(i, j, SEED + 80)) * TOWER_CELL;
		double tz = (j + 0.2 + 0.6 * cell(i, j, SEED + 81)) * TOWER_CELL;
		double cluster = smoothstep(-0.1, 0.35, fbm(tx, tz, 520, 2, SEED + 82));
		if (cell(i, j, SEED + 83) > 0.08 + 0.72 * cluster) {
			return NONE;
		}
		if (InfernoGeometry.zoneAt(tx, tz) != Zone.LIMBO) {
			return NONE;
		}
		double re = InfernoGeometry.effectiveRadius(tx, tz);
		double radius = 5 + 7 * cell(i, j, SEED + 84);
		// clear of anything levelled, the cliffs and the shore, all the way round its foot
		for (int k = 0; k < 8; k++) {
			double a = k * Math.PI / 4;
			double px = tx + Math.cos(a) * (radius + 6), pz = tz + Math.sin(a) * (radius + 6);
			if (weight(px, pz, InfernoGeometry.effectiveRadius(px, pz)) < 0.95) {
				return NONE;
			}
		}
		if (re > OUTER - SHORE) {
			return NONE;
		}
		double wx = tx + 30 * perlin(tx / 160, tz / 160, SEED + 1), wz = tz + 30 * perlin(tx / 160 + 5.1, tz / 160, SEED + 2);
		double foot = InfernoGeometry.baseHeight(tx, tz) + SWELL * fbm(wx, wz, 300, 3, SEED + 3) - 4;
		double height = (18 + 30 * cell(i, j, SEED + 85)) * (0.65 + 0.55 * cluster);
		return new double[]{tx, tz, radius, foot, foot + 4 + height, cell(i, j, SEED + 86) * 6.28};
	}

	/** The tower's radius at height y in direction a: sheer sides, fluted, a notch at the foot, a dome on top. */
	private static double towerRadius(double[] t, double a, double y) {
		double up = y - t[3];
		double r = t[2] * (1 + 0.22 * perlin(a * 2.2 + t[5], y / 7, SEED + 87) + 0.12 * Math.sin(a * 5 + t[5]));
		// the dissolution notch round the foot, where the turf's water eats in
		r *= 1 - 0.28 * smoothstep(7, 4, Math.abs(up - 5.5)) - 0.0;
		// widening a little toward the top (the cap overhangs), then a dome
		r *= 1 + 0.08 * smoothstep(t[3] + 6, t[4], y);
		double dome = t[4] - y;
		double cap = t[2] * 0.5;
		if (dome < cap) {
			r *= Math.sqrt(Math.max(0, dome / cap));
		}
		return r;
	}

	private static boolean towerAt(double[] t, double x, double y, double z) {
		if (y < t[3] || y > t[4]) {
			return false;
		}
		double dx = x + 0.5 - t[0], dz = z + 0.5 - t[1];
		double d = Math.sqrt(dx * dx + dz * dz);
		return d < towerRadius(t, Math.atan2(dz, dx), y);
	}

	private static double towerTop(double[] t, double x, double z) {
		double dx = x + 0.5 - t[0], dz = z + 0.5 - t[1];
		double d = Math.sqrt(dx * dx + dz * dz);
		if (d > t[2] * 1.45) {
			return -1e9;
		}
		double a = Math.atan2(dz, dx);
		for (double y = t[4]; y >= t[3]; y -= 1) {
			if (d < towerRadius(t, a, y)) {
				return y;
			}
		}
		return -1e9;
	}

	// ------------------------------------------------------------------ tors

	private static void tors(double x, double z, Column c) {
		int ci = (int) Math.floor(x / TOR_CELL), cj = (int) Math.floor(z / TOR_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double[] t = memo(TORS, i, j, true);
				if (t.length == 0 || Math.abs(x - t[0]) > 16 || Math.abs(z - t[1]) > 16) {
					continue;
				}
				if (c.tors == null) {
					c.tors = new double[9][];
				}
				c.tors[c.torCount++] = t;
			}
		}
	}

	/** A tor: {x, z, ground, boulders, then per boulder: dx, dz, rx, ry, rz, centre y, turn}. */
	private static double[] torAt(int i, int j) {
		if (cell(i, j, SEED + 40) > 0.45) {
			return NONE;
		}
		double tx = (i + 0.25 + 0.5 * cell(i, j, SEED + 41)) * TOR_CELL;
		double tz = (j + 0.25 + 0.5 * cell(i, j, SEED + 42)) * TOR_CELL;
		if (InfernoGeometry.zoneAt(tx, tz) != Zone.LIMBO) {
			return NONE;
		}
		double re = InfernoGeometry.effectiveRadius(tx, tz);
		if (weight(tx, tz, re) < 0.95) {
			return NONE;
		}
		// on the crests only
		double wx = tx + 30 * perlin(tx / 160, tz / 160, SEED + 1), wz = tz + 30 * perlin(tx / 160 + 5.1, tz / 160, SEED + 2);
		double swellN = fbm(wx, wz, 300, 3, SEED + 3);
		if (swellN < 0.12) {
			return NONE;
		}
		double ground = InfernoGeometry.baseHeight(tx, tz) + SWELL * swellN - 1.5;
		int n = 3 + (int) Math.floor(3 * cell(i, j, SEED + 43));
		double[] t = new double[4 + 7 * n];
		t[0] = tx;
		t[1] = tz;
		t[2] = ground;
		t[3] = n;
		double y = ground;
		double ox = 0, oz = 0;
		for (int k = 0; k < n; k++) {
			double s = 1 - 0.18 * k;
			double rx = (4 + 3 * cell(i * 7 + k, j, SEED + 44)) * s, rz = (3.5 + 2.5 * cell(i, j * 7 + k, SEED + 45)) * s;
			double ry = 1.8 + 1.2 * cell(i + k, j - k, SEED + 46);
			y += k == 0 ? ry * 0.5 : ry * 1.6;
			int b = 4 + 7 * k;
			t[b] = ox;
			t[b + 1] = oz;
			t[b + 2] = rx;
			t[b + 3] = ry;
			t[b + 4] = rz;
			t[b + 5] = y;
			t[b + 6] = cell(i - k, j + k, SEED + 47) * Math.PI;
			y += ry * 0.6;
			// each boulder sits a little off the one below, so the stack leans and overhangs
			ox += (cell(i + 3 * k, j, SEED + 48) - 0.5) * 2.4;
			oz += (cell(i, j + 3 * k, SEED + 49) - 0.5) * 2.4;
		}
		return t;
	}

	private static boolean torAt(double[] t, double x, double y, double z) {
		int n = (int) t[3];
		for (int k = 0; k < n; k++) {
			int b = 4 + 7 * k;
			double dx = x + 0.5 - t[0] - t[b], dz = z + 0.5 - t[1] - t[b + 1], dy = y + 0.5 - t[b + 5];
			double cs = Math.cos(t[b + 6]), sn = Math.sin(t[b + 6]);
			double u = (dx * cs + dz * sn) / t[b + 2], v = (-dx * sn + dz * cs) / t[b + 4], w = dy / t[b + 3];
			// a squashed, cushion-like ellipsoid (weathered along its joints)
			if (u * u * u * u + v * v * v * v + w * w < 1) {
				return true;
			}
		}
		return false;
	}

	private static double torTop(double[] t, double x, double z) {
		int n = (int) t[3];
		double top = -1e9;
		for (int k = 0; k < n; k++) {
			int b = 4 + 7 * k;
			double dx = x + 0.5 - t[0] - t[b], dz = z + 0.5 - t[1] - t[b + 1];
			double cs = Math.cos(t[b + 6]), sn = Math.sin(t[b + 6]);
			double u = (dx * cs + dz * sn) / t[b + 2], v = (-dx * sn + dz * cs) / t[b + 4];
			double q = 1 - u * u * u * u - v * v * v * v;
			if (q > 0) {
				top = Math.max(top, t[b + 5] + t[b + 3] * Math.sqrt(q));
			}
		}
		return top;
	}

	// ------------------------------------------------------------------ density

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.height - y;
		}
		if (c.torCount > 0 && y > c.ground - 1) {
			for (int n = 0; n < c.torCount; n++) {
				if (torAt(c.tors[n], x, y, z)) {
					return 1;
				}
			}
		}
		for (int n = 0; n < c.towerCount; n++) {
			if (towerAt(c.towers[n], x, y, z)) {
				return 1;
			}
		}
		if (c.doline != null && cave(c.doline, x, y, z, c.ground)) {
			return -1;
		}
		return c.ground - c.grike - y;
	}

	// ------------------------------------------------------------------ blocks

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		if (c.torCount > 0 && y > c.ground) {
			for (int n = 0; n < c.torCount; n++) {
				if (torAt(c.tors[n], x, y, z)) {
					return g < 0.2 ? Material.MOSSY_COBBLE : g < 0.3 ? Material.DIORITE : Material.ANDESITE;
				}
			}
		}
		if (c.towerCount > 0 && y > c.ground + 0.5) {
			// a tower: turf and a few blocks of soil on its dome, bare rock down its sides
			if (depth == 0 && slope < 1.4) {
				return Material.GRASS;
			}
			return depth == 1 && y >= c.height - 1.5 ? Material.DIRT : strata(x, y, z, g);
		}
		boolean bare = c.pavement > 0.55 || slope > 0.95 || c.grike > 0 || y < c.ground - 3.5;
		if (!bare) {
			if (depth == 0) {
				return Material.GRASS;
			}
			if (depth < 3) {
				return Material.DIRT;
			}
		}
		if (depth == 0 && c.grike > 0 && y <= c.ground - c.grike + 0.5) {
			// the grike's floor: soil and fallen stone
			return g < 0.5 ? Material.DIRT : Material.GRAVEL;
		}
		if (depth == 0 && c.pavement > 0.55 && slope < 1.2) {
			return g < 0.04 ? Material.CALCITE : Material.STONE;
		}
		return strata(x, y, z, g);
	}

	/** The pale rock: grey stone in thick beds with thin pale and dark partings. */
	private static Material strata(int x, int y, int z, double g) {
		double layer = y + 1.0 * fbm(x, z, 110, 2, SEED + 70);
		int band = Math.floorMod((int) Math.floor(layer / 2.0), 7);
		return switch (band) {
			case 2 -> Material.CALCITE;
			case 5 -> g < 0.5 ? Material.TUFF : Material.ANDESITE;
			default -> g < 0.06 ? Material.DIORITE : Material.STONE;
		};
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		OUTER = InfernoGeometry.outerRadius(Zone.LIMBO);
		INNER = InfernoGeometry.outerRadius(Zone.LUST);
	}

	static {
		rescale();
	}
}
