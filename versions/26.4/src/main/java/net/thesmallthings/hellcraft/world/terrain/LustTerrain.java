package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.Zone;

import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.bump;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.cell;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.fbm;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.grain;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.lerp;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.perlin;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.ridged;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.smoothstep;

/**
 * Circle II, Lust: the storm that never stops has carved the ground. Pure math (no Minecraft), like
 * {@link GreedTerrain}, so the offline preview and the game agree block for block.
 *
 * <p>The wind goes round and round the circle (the lovers whirled for ever), and everything is shaped by it:
 * <ul>
 * <li>yardangs: long streamlined ridges of layered rock running with the wind, of every height, stepped where their
 * layers weather out, leaning downwind so their lee faces overhang, and sand-blasted into a notch at the foot;</li>
 * <li>hoodoos in the corridors between them: pillars bulging and pinching layer by layer under a cap of dark rock
 * (crying obsidian: the tears);</li>
 * <li>natural arches here and there, standing across the wind's path;</li>
 * <li>deflated flats of tuff and gravel between, and a broken scarp under the cliff from Limbo.</li>
 * </ul>
 * Every face shows the layers: tuff, pale calcite, deepslate, with amethyst glinting in the calcite.
 */
public final class LustTerrain {
	private LustTerrain() {
	}

	private static double OUTER;
	private static double INNER;
	private static final double EDGE_FADE = 50.0;
	private static final double BLEND = 16.0;
	/** The arc is measured at this radius, so moving straight out never moves along the wind. */
	private static double ARC;
	/** How far (blocks downwind) a yardang's top leans out over its foot, per block of height. */
	private static final double SHEAR = 0.45;
	private static final int SEED = 6001;

	// hoodoos
	private static final double HOODOO_CELL = 22.0;
	// arches
	private static final double ARCH_CELL = 150.0;

	public enum Material {
		TUFF, CALCITE, DEEPSLATE, AMETHYST, CRYING_OBSIDIAN, GRAVEL, SMOOTH_BASALT
	}

	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		return InfernoGeometry.zoneAt(x, z) == Zone.LUST;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, Math.min(re - INNER, OUTER - re));
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(LustTerrain::column);

	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** True where the ground is open and level enough to build on (set pieces keep to it). */
	public static boolean openGround(int x, int z) {
		Column c = cached(x, z);
		return c.w <= 0 || c.height - c.flat < 1.5 && c.hoodooCount == 0 && c.arch == null && slope(x, z) < 1;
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
		/** The deflated floor between the ridges. */
		public double flat;
		/** 0 at the outer cliff, 1 at the inner. */
		double t;
		// the two polar frames (seams on opposite sides) and how much of the first to take
		double arcA, arcB, radial, k;
		/** The tallest a yardang can stand here (above the floor), for skipping air quickly. */
		double cap;
		/** The yardang's height here, upright (the column's surface). */
		double fin;
		double[][] hoodoos;
		int hoodooCount;
		double[] arch;
	}

	public static Column column(double x, double z) {
		Column c = new Column();
		double base = InfernoGeometry.baseHeight(x, z);
		double re = InfernoGeometry.effectiveRadius(x, z);
		double r = Math.sqrt(x * x + z * z);
		c.base = base;
		c.height = base;
		c.flat = base;
		c.w = weight(x, z, re);
		c.t = (OUTER - re) / (OUTER - INNER);
		c.radial = r;
		c.arcA = Math.atan2(z, x) * ARC;
		c.arcB = Math.atan2(-z, -x) * ARC + 9973;
		c.k = smoothstep(-0.4, 0.4, x / Math.max(r, 1));
		if (c.w <= 0) {
			return c;
		}
		// across the ring: a broken scarp under Limbo's cliff, the yardang field, a lower basin toward Gluttony
		double t = c.t + 0.06 * fbm(x, z, 400, 2, SEED);
		double profile = 7 * smoothstep(0.16, 0.04, t) * (0.5 + 0.5 * ridged(x, z, 90, 2, SEED + 1))
				- 3 * bump(t, 0.85, 0.2);
		double floor = 1.2 * fbm(x, z, 60, 2, SEED + 2);
		c.flat = base + c.w * (profile + floor);
		c.cap = c.w * capAt(x, z, t);
		c.fin = c.cap > 0.5 ? yardang(c, 0) : 0;
		c.height = c.flat + c.fin;
		hoodoos(x, z, c);
		arch(x, z, c);
		return c;
	}

	/** The tallest the yardangs grow here: in fields with lanes of open ground between, tallest mid-ring. */
	private static double capAt(double x, double z, double t) {
		double field = smoothstep(-0.3, 0.15, fbm(x, z, 520, 2, SEED + 3));
		double tall = 8 + 22 * smoothstep(-0.3, 0.6, fbm(x, z, 260, 2, SEED + 4));
		return tall * field * smoothstep(0.03, 0.15, t) * smoothstep(0.98, 0.8, t);
	}

	/**
	 * The yardang's height (above the floor) at this column, sampled {@code shift} blocks upwind: long crests stretched
	 * five to one along the wind, terraced where their layers weather out.
	 */
	private static double yardang(Column c, double shift) {
		double a = fin(c.arcA - shift, c.radial);
		double b = fin(c.arcB - shift, c.radial);
		double f = lerp(b, a, c.k);
		double h = f * c.cap;
		// stepped: ledges every 3 blocks
		double steps = h / 3;
		double whole = Math.floor(steps);
		return 3 * (whole + smoothstep(0.55, 1, steps - whole));
	}

	private static double fin(double arc, double radial) {
		double warp = 14 * perlin(arc / 300, radial / 120, SEED + 5);
		double n = ridged(arc * 0.2, radial + warp, 26, 3, SEED + 6);
		double f = Math.max(0, n - 0.38) / 0.62;
		return Math.pow(f, 0.6);
	}

	// ------------------------------------------------------------------ hoodoos

	private static void hoodoos(double x, double z, Column c) {
		int ci = (int) Math.floor(x / HOODOO_CELL), cj = (int) Math.floor(z / HOODOO_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				if (cell(i, j, SEED + 20) > 0.45) {
					continue;
				}
				double hx = (i + 0.2 + 0.6 * cell(i, j, SEED + 21)) * HOODOO_CELL;
				double hz = (j + 0.2 + 0.6 * cell(i, j, SEED + 22)) * HOODOO_CELL;
				double rb = 1.6 + 1.6 * cell(i, j, SEED + 23);
				if (Math.abs(x - hx) > rb + 4 || Math.abs(z - hz) > rb + 4) {
					continue;
				}
				double hre = InfernoGeometry.effectiveRadius(hx, hz);
				double hw = weight(hx, hz, hre);
				if (hw < 0.7) {
					continue;
				}
				// only in the corridors between the ridges, where the field is
				double ht = (OUTER - hre) / (OUTER - INNER);
				double cap = capAt(hx, hz, ht);
				Column at = new Column();
				at.radial = Math.hypot(hx, hz);
				at.arcA = Math.atan2(hz, hx) * ARC;
				at.arcB = Math.atan2(-hz, -hx) * ARC + 9973;
				at.k = smoothstep(-0.4, 0.4, hx / Math.max(at.radial, 1));
				at.cap = cap;
				if (cap < 6 || yardang(at, 0) > 1.5) {
					continue;
				}
				double height = 7 + 13 * cell(i, j, SEED + 24) * (cap / 24 + 0.3);
				double ground = InfernoGeometry.baseHeight(hx, hz) - 2;
				if (c.hoodoos == null) {
					c.hoodoos = new double[9][];
				}
				c.hoodoos[c.hoodooCount++] = new double[]{hx, hz, rb, ground, ground + 2 + height, cell(i, j, SEED + 25) * 6.28,
						(cell(i, j, SEED + 26) - 0.5) * 0.12, (cell(i, j, SEED + 27) - 0.5) * 0.12};
			}
		}
	}

	/** 0 off every hoodoo, 1 in a shaft, 2 in a caprock. */
	private static int hoodoo(Column c, double x, double y, double z) {
		for (int n = 0; n < c.hoodooCount; n++) {
			double[] h = c.hoodoos[n];
			if (y < h[3] || y > h[4] + 2) {
				continue;
			}
			double up = y - h[3];
			double dx = x + 0.5 - h[0] - h[6] * up, dz = z + 0.5 - h[1] - h[7] * up;
			double d = Math.sqrt(dx * dx + dz * dz);
			if (y > h[4]) {
				// the cap: wider than the shaft, ragged at its rim
				double rim = h[2] + 1.4 + 0.7 * Math.sin(Math.atan2(dz, dx) * 3 + h[5]);
				if (d < rim) {
					return 2;
				}
				continue;
			}
			// bulging and pinching layer by layer, thinnest just under the cap
			double layer = Math.floor(y / 2);
			double rad = h[2] * (0.72 + 0.3 * Math.sin(layer * 1.3 + h[5])) * (1 - 0.35 * smoothstep(h[4] - 4, h[4], y))
					+ 0.9 * smoothstep(h[3] + 3, h[3], y);
			if (d < rad) {
				return 1;
			}
		}
		return 0;
	}

	// ------------------------------------------------------------------ arches

	private static void arch(double x, double z, Column c) {
		int ci = (int) Math.floor(x / ARCH_CELL), cj = (int) Math.floor(z / ARCH_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				if (cell(i, j, SEED + 40) > 0.55) {
					continue;
				}
				double ax = (i + 0.2 + 0.6 * cell(i, j, SEED + 41)) * ARCH_CELL;
				double az = (j + 0.2 + 0.6 * cell(i, j, SEED + 42)) * ARCH_CELL;
				double radius = 9 + 8 * cell(i, j, SEED + 43);
				if (Math.abs(x - ax) > radius + 6 || Math.abs(z - az) > radius + 6) {
					continue;
				}
				double are = InfernoGeometry.effectiveRadius(ax, az);
				if (weight(ax, az, are) < 0.8 || !inside(ax, az)) {
					continue;
				}
				// it spans the wind's path: its legs stand either side, across the wind
				double ar = Math.hypot(ax, az);
				double rx = ax / ar, rz = az / ar;
				c.arch = new double[]{ax, az, rx, rz, radius, 1.8 + 1.2 * cell(i, j, SEED + 44), 2.2 + 1.2 * cell(i, j, SEED + 45),
						InfernoGeometry.baseHeight(ax, az) - radius * 0.25};
				return;
			}
		}
	}

	private static boolean archAt(Column c, double x, double y, double z) {
		double[] a = c.arch;
		if (a == null) {
			return false;
		}
		double dx = x + 0.5 - a[0], dz = z + 0.5 - a[1];
		double across = dx * a[2] + dz * a[3];
		double along = -dx * a[3] + dz * a[2];
		double v = y - a[7];
		if (v < 0) {
			return false;
		}
		double ring = Math.abs(Math.sqrt(across * across + v * v) - a[4]);
		double legs = 1 + 0.5 * smoothstep(a[4] * 0.6, 0, v);
		return ring < a[5] * legs && Math.abs(along) < a[6] * legs;
	}

	// ------------------------------------------------------------------ density

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.height - y;
		}
		double up = y - c.flat;
		if (up <= 0) {
			return -up;
		}
		if (c.cap > 0.5 && up <= c.cap + 1) {
			// the ridge leans downwind (its top sampled upwind), and the sand has cut a notch at its foot
			double h = yardang(c, SHEAR * up);
			double notch = h > 6 ? 2.2 * bump(up, 1.6, 1.8) : 0;
			if (h - notch > up) {
				return 1;
			}
		}
		if (c.hoodooCount > 0 && hoodoo(c, x, y, z) > 0 || archAt(c, x, y, z)) {
			return 1;
		}
		return -1;
	}

	// ------------------------------------------------------------------ blocks

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		if (c.hoodooCount > 0 && y > c.flat - 0.5) {
			int h = hoodoo(c, x, y, z);
			if (h == 2) {
				return g < 0.6 ? Material.CRYING_OBSIDIAN : Material.DEEPSLATE;
			}
		}
		if (depth == 0 && slope < 1.2 && y <= c.flat + 1.5) {
			// the deflated floor: tuff, gravel in the hollows, pale dust blown off the ridges
			double patch = fbm(x, z, 8, 2, SEED + 61) * 0.4 + (g - 0.5) * 0.3;
			if (patch < -0.22) {
				return Material.GRAVEL;
			}
			if (patch > 0.3) {
				return Material.CALCITE;
			}
			return Material.TUFF;
		}
		if (depth == 0 && slope < 1.0) {
			// a ledge or the top of a ridge: the layer it stands on (a seam of crying obsidian weathers to deepslate)
			Material m = strata(x, y, z, g);
			return m == Material.CRYING_OBSIDIAN || m == Material.AMETHYST ? Material.TUFF : m;
		}
		return strata(x, y, z, g);
	}

	/** Layers, gently tilted, the same across the whole circle so every ridge, hoodoo and arch shows them in line. */
	private static Material strata(int x, int y, int z, double g) {
		double layer = y + 1.5 * fbm(x, z, 120, 2, SEED + 70) + 0.015 * x;
		int band = Math.floorMod((int) Math.floor(layer / 2.0), 9);
		return switch (band) {
			case 2 -> g < 0.12 ? Material.AMETHYST : Material.CALCITE;
			case 4 -> g < 0.04 ? Material.CRYING_OBSIDIAN : Material.DEEPSLATE;
			case 7 -> Material.SMOOTH_BASALT;
			default -> Material.TUFF;
		};
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		OUTER = InfernoGeometry.outerRadius(Zone.LUST);
		INNER = InfernoGeometry.outerRadius(Zone.GLUTTONY);
		ARC = (OUTER + INNER) / 2;
	}

	static {
		rescale();
	}
}
