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
 * Circle VI, Heresy: the burning cemetery inside the walls of Dis. Pure math (no Minecraft), like {@link GreedTerrain},
 * so the offline preview and the game agree block for block.
 *
 * <p>The fire under the city has broken its ground:
 * <ul>
 * <li>plates: the plain is cracked into slabs a hundred blocks across, each heaved up or sunk to its own level and tipped
 * a little, so the cemetery lies in flat terraces (the tombs stand on them, in rows);</li>
 * <li>scarps between the plates, sheer, the higher plate's edge often hanging over the lower; where the plain broke, the
 * faults show the buried courses of an older city in their walls;</li>
 * <li>ash ramps banked against the scarps here and there, the ways up from one plate to the next;</li>
 * <li>fissures: some faults have pulled apart into narrow chasms, wider at depth than at the lip, with fire at the
 * bottom ({@code HeresyFissureFeature} pours the lava);</li>
 * <li>barrows: long burial mounds on the plates, hollow, a passage at one end into a brick-lined chamber.</li>
 * </ul>
 * Near the Walls of Dis, the Rests, roads, lairs and secret ways the ground keeps the old level
 * ({@link InfernoGeometry#levelling}); the cliff down to Phlegethon belongs to {@link ViolenceTerrain}.
 */
public final class HeresyTerrain {
	private HeresyTerrain() {
	}

	private static double OUTER;
	private static double INNER;
	/** Where Violence's gorge wall ends (ViolenceTerrain.HERESY_REACH) and this recipe may begin to fade in. */
	private static double GORGE_TOP;
	private static final double BLEND = 12.0;
	private static final int SEED = 7001;

	/** The plates' size (blocks, in warped space). */
	private static final double PLATE = 78.0;
	/** Barrows: at most one per cell this many blocks across. */
	private static final double BARROW_CELL = 120.0;
	/** Fissures: how deep below the lower plate, and their lava (blocks above the floor). */
	public static final int FISSURE_LAVA = 2;
	/** The floor of every fissure: the fire under the whole city (below the lowest, most sunken plate). */
	private static final int FIRE = 18;

	public enum Material {
		SOUL_SOIL, SOUL_SAND, BASALT, SMOOTH_BASALT, BLACKSTONE, BRICKS, CRACKED_BRICKS, MAGMA, GILDED
	}

	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		return InfernoGeometry.zoneAt(x, z) == Zone.HERESY && InfernoGeometry.effectiveRadius(x, z) >= GORGE_TOP;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, Math.min(re - GORGE_TOP, OUTER - re));
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(HeresyTerrain::column);

	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** True where the ground is a plate's open floor (set pieces and tombs keep to it). */
	public static boolean openGround(int x, int z) {
		Column c = cached(x, z);
		if (c.w <= 0) {
			return true;
		}
		return c.edge > 3.5 && c.barrow == null && c.lip <= 0 && slope(x, z) < 1;
	}

	/** True where a tomb of this footprint may stand: one plate, clear of its edges, barrows and fissures. */
	public static boolean tombGround(int x, int z, int spanX, int spanZ) {
		if (blend(x, z) <= 0) {
			return true;
		}
		Column first = column(x, z);
		for (int[] p : new int[][]{{x, z}, {x + spanX, z}, {x, z + spanZ}, {x + spanX, z + spanZ}, {x + spanX / 2, z + spanZ / 2}}) {
			Column c = column(p[0], p[1]);
			if (c.w > 0 && (c.plate != first.plate || c.edge < 4.5 || c.barrow != null || c.ramp > 0.2)) {
				return false;
			}
		}
		return true;
	}

	/** The floor of a fissure at this column (its lava goes on top), or NaN where there is none. */
	public static double fissureFloor(int x, int z) {
		if (blend(x, z) < 0.5) {
			return Double.NaN;
		}
		Column c = cached(x, z);
		return c.fissure > 0 && c.edge < c.fissure + 1.6 ? c.floor : Double.NaN;
	}

	static double weight(double x, double z, double re) {
		double w = smoothstep(0, 40, OUTER - re) * smoothstep(GORGE_TOP + 20, GORGE_TOP + 70, re);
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
		/** The top of the column (the plate, a ramp, a lip hanging over it, a barrow, or the floor of a fissure). */
		public double height;
		public double w;
		/** This column's plate surface (with any ramp on it). */
		public double ground;
		/** Which plate, and the distance to its nearest edge (blocks). */
		long plate;
		public double edge;
		/** The neighbouring plate's surface here. */
		double other;
		/** Ash banked against the scarp here (blocks). */
		double ramp;
		/** The top of the higher plate's edge where it hangs over this column, or 0. */
		double lip;
		/** Half the width of a fissure along this edge (0 where the fault is closed), its lip and its floor. */
		double fissure, top, floor;
		/** Whether the fault's walls show the buried city. */
		boolean buried;
		/** The barrow over this column: {x, z, cos, sin, half length, half width, height, ground}. */
		double[] barrow;
	}

	// ------------------------------------------------------------------ plates

	private static double warpX(double x, double z) {
		return x + 22 * perlin(x / 90, z / 90, SEED + 2) + 4 * perlin(x / 15, z / 15, SEED + 8);
	}

	private static double warpZ(double x, double z) {
		return z + 22 * perlin(x / 90 + 7.3, z / 90, SEED + 3) + 4 * perlin(x / 15 + 3.1, z / 15, SEED + 9);
	}

	/** A plate's level above the band: most within a few blocks, some heaved, some sunk into courts. */
	private static double plateOffset(int i, int j) {
		double r = cell(i, j, SEED + 6);
		if (r < 0.15) {
			return -9 - 3 * cell(i, j, SEED + 7);
		}
		if (r > 0.88) {
			return 9 + 4 * cell(i, j, SEED + 7);
		}
		return -5 + 12 * cell(i, j, SEED + 7);
	}

	/** The plate's surface at (x, z): its level and its tip. */
	private static double plateHeight(int i, int j, double x, double z, double base, double w) {
		double tx = (cell(i, j, SEED + 10) - 0.5) * 0.1, tz = (cell(i, j, SEED + 11) - 0.5) * 0.1;
		double sx = (i + 0.5) * PLATE, sz = (j + 0.5) * PLATE;
		double tip = Math.max(-5, Math.min(5, tx * (x - sx) + tz * (z - sz)));
		return base + w * (plateOffset(i, j) + tip + 0.5 * fbm(x, z, 14, 2, SEED + 12));
	}

	public static Column column(double x, double z) {
		Column c = new Column();
		double re = InfernoGeometry.effectiveRadius(x, z);
		c.base = InfernoGeometry.baseHeight(x, z);
		c.w = weight(x, z, re);
		c.height = c.base;
		c.ground = c.base;
		c.edge = 1e9;
		if (c.w <= 0) {
			return c;
		}
		double gx = warpX(x, z) / PLATE, gz = warpZ(x, z) / PLATE;
		int ci = (int) Math.floor(gx), cj = (int) Math.floor(gz);
		double f1 = 1e9, f2 = 1e9;
		int bi = 0, bj = 0, si = 0, sj = 0;
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double px = i + 0.15 + 0.7 * cell(i, j, SEED + 4), pz = j + 0.15 + 0.7 * cell(i, j, SEED + 5);
				double d = Math.hypot(gx - px, gz - pz);
				if (d < f1) {
					f2 = f1;
					si = bi;
					sj = bj;
					f1 = d;
					bi = i;
					bj = j;
				} else if (d < f2) {
					f2 = d;
					si = i;
					sj = j;
				}
			}
		}
		c.plate = (long) bi << 32 ^ (bj & 0xffffffffL);
		c.edge = (f2 - f1) * 0.5 * PLATE;
		double own = plateHeight(bi, bj, x, z, c.base, c.w);
		c.other = plateHeight(si, sj, x, z, c.base, c.w);
		// the fault between these two plates: some pulled apart into fissures, some showing the old city in their walls
		long a = (long) bi * 7919 + bj, b = (long) si * 7919 + sj;
		int lo = (int) Math.min(a, b), hi = (int) Math.max(a, b);
		double fault = cell(lo, hi, SEED + 30);
		c.buried = cell(lo, hi, SEED + 31) < 0.6;
		// a plate stands higher than its neighbour: its broken edge is shoved up, the slab tipped at the crack
		double drop = own - c.other;
		if (drop > 2) {
			own += Math.min(3.5, 0.45 * drop) * smoothstep(9, 0, c.edge) * (0.6 + 0.4 * perlin(x / 19, z / 19, SEED + 13));
		}
		double rise = c.other - own;
		if (fault < 0.33 && c.w > 0.6) {
			c.fissure = c.w * (1.0 + 1.6 * (0.5 + 0.5 * perlin(x / 34, z / 34, SEED + 32)));
			c.top = Math.min(own, c.other);
			// every fissure goes down to the same fire, so its lava lies level and meets the next fissure's at a junction
			c.floor = FIRE;
		} else if (rise > 1.2 && c.edge < rise * 1.2 + 2) {
			// ash banked against the higher plate's scarp in places (the ways up); elsewhere its edge hangs over
			double bank = smoothstep(0.0, 0.25, perlin(x / 30, z / 30, SEED + 40) - 0.12);
			double r = (rise - c.edge * 0.75) * bank;
			if (r > 0) {
				c.ramp = r;
				own += r;
			}
			if (bank < 0.05 && c.edge < 1.0 + 1.8 * (0.5 + 0.5 * perlin(x / 11, z / 11, SEED + 41)) && rise > 3) {
				c.lip = c.other;
			}
		}
		c.ground = own;
		c.height = Math.max(own, c.lip);
		if (c.fissure > 0 && c.edge < c.fissure) {
			c.height = c.floor;
		}
		barrow(x, z, c);
		if (c.barrow != null) {
			c.height = Math.max(c.height, barrowTop(c.barrow, x, z));
		}
		return c;
	}

	// ------------------------------------------------------------------ barrows

	private static final double[] NONE = new double[0];
	private static final MapMemo<java.util.HashMap<Long, double[]>> BARROWS = MapMemo.of(java.util.HashMap::new);

	private static void barrow(double x, double z, Column c) {
		int ci = (int) Math.floor(x / BARROW_CELL), cj = (int) Math.floor(z / BARROW_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				java.util.HashMap<Long, double[]> map = BARROWS.get();
				long key = (long) i << 32 ^ (j & 0xffffffffL);
				double[] v = map.get(key);
				if (v == null) {
					if (map.size() > 4096) {
						map.clear();
					}
					v = barrowAt(i, j);
					map.put(key, v);
				}
				if (v.length == 0 || Math.abs(x - v[0]) > v[4] + 2 || Math.abs(z - v[1]) > v[4] + 2) {
					continue;
				}
				if (barrowTop(v, x, z) > v[7]) {
					c.barrow = v;
					return;
				}
			}
		}
	}

	private static double[] barrowAt(int i, int j) {
		if (cell(i, j, SEED + 50) > 0.5) {
			return NONE;
		}
		double bx = (i + 0.2 + 0.6 * cell(i, j, SEED + 51)) * BARROW_CELL;
		double bz = (j + 0.2 + 0.6 * cell(i, j, SEED + 52)) * BARROW_CELL;
		double half = 11 + 6 * cell(i, j, SEED + 53);
		double wide = 7.5 + 3 * cell(i, j, SEED + 54);
		double height = 7 + 3 * cell(i, j, SEED + 55);
		if (InfernoGeometry.zoneAt(bx, bz) != Zone.HERESY) {
			return NONE;
		}
		double re = InfernoGeometry.effectiveRadius(bx, bz);
		Column at = column0(bx, bz, re);
		// on one plate, well clear of its edges and of anything levelled
		if (at == null || at.w < 0.95 || at.edge < half + 6 || at.ramp > 0) {
			return NONE;
		}
		double ang = cell(i, j, SEED + 56) * Math.PI;
		return new double[]{bx, bz, Math.cos(ang), Math.sin(ang), half, wide, height, at.ground - 0.5};
	}

	/** A column without barrows (for placing them). */
	private static Column column0(double x, double z, double re) {
		if (InfernoGeometry.zoneAt(x, z) != Zone.HERESY || re < GORGE_TOP) {
			return null;
		}
		Column c = new Column();
		c.base = InfernoGeometry.baseHeight(x, z);
		c.w = weight(x, z, re);
		if (c.w <= 0) {
			return c;
		}
		double gx = warpX(x, z) / PLATE, gz = warpZ(x, z) / PLATE;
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
		c.edge = (f2 - f1) * 0.5 * PLATE;
		c.ground = plateHeight(bi, bj, x, z, c.base, c.w);
		return c;
	}

	private static double barrowTop(double[] v, double x, double z) {
		double dx = x + 0.5 - v[0], dz = z + 0.5 - v[1];
		double u = (dx * v[2] + dz * v[3]) / v[4], s = (-dx * v[3] + dz * v[2]) / v[5];
		double q = 1 - u * u - s * s;
		return q <= 0 ? -1e9 : v[7] + v[6] * Math.pow(q, 0.7);
	}

	/** Inside the barrow's chamber or its passage (air). */
	private static boolean chamber(double[] v, double x, double y, double z) {
		double dx = x + 0.5 - v[0], dz = z + 0.5 - v[1];
		double u = dx * v[2] + dz * v[3], s = -dx * v[3] + dz * v[2];
		double up = y - v[7] - 0.5;
		if (up < 0) {
			return false;
		}
		double cl = v[4] - 4, cw = v[5] - 3, ch = v[6] - 2.5;
		double e = (u / cl) * (u / cl) + (s / cw) * (s / cw) + (up / ch) * (up / ch);
		if (e < 1) {
			return true;
		}
		// the passage in from the barrow's foot at its +u end
		return u > 0 && Math.abs(s) < 1.3 && up < 3;
	}

	private static double chamberShell(double[] v, double x, double y, double z) {
		double dx = x + 0.5 - v[0], dz = z + 0.5 - v[1];
		double u = dx * v[2] + dz * v[3], s = -dx * v[3] + dz * v[2];
		double up = y - v[7] - 0.5;
		double cl = v[4] - 4, cw = v[5] - 3, ch = v[6] - 2.5;
		double e = (u / cl) * (u / cl) + (s / cw) * (s / cw) + (Math.max(0, up) / ch) * (Math.max(0, up) / ch);
		boolean passage = u > 0 && Math.abs(s) < 2.4 && up < 4;
		return passage ? 1.0 : e;
	}

	// ------------------------------------------------------------------ density

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.height - y;
		}
		if (c.barrow != null && y > c.barrow[7] - 0.5) {
			if (chamber(c.barrow, x, y, z)) {
				return -1;
			}
			if (y < barrowTop(c.barrow, x, z)) {
				return 1;
			}
		}
		if (c.fissure > 0 && c.edge < c.fissure + 1.6) {
			if (y <= c.floor) {
				return 1;
			}
			if (y <= c.ground) {
				// wider below the lip than at it, narrowing again at the floor
				double half = c.fissure + Math.min(1.6, 0.2 * (c.top - y)) * smoothstep(c.floor, c.floor + 3, y);
				return c.edge < half ? -1 : 1;
			}
			return c.ground - y;
		}
		if (c.lip > 0 && y > c.lip - 2.4 && y <= c.lip) {
			return 1;
		}
		return c.ground - y;
	}

	// ------------------------------------------------------------------ blocks

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		if (c.barrow != null && y >= c.barrow[7] - 1) {
			double shell = chamberShell(c.barrow, x, y, z);
			if (shell < 1.35 && depth > 0) {
				// the chamber's lining (and the passage's)
				return g < 0.25 ? Material.CRACKED_BRICKS : Material.BRICKS;
			}
			if (depth == 0) {
				return g < 0.2 ? Material.SOUL_SAND : Material.SOUL_SOIL;
			}
			return depth < 3 ? Material.SOUL_SOIL : Material.BASALT;
		}
		if (c.fissure > 0 && c.edge < c.fissure + 3 && y < c.ground - 1) {
			// the fissure's walls: scorched near the fire
			if (y < c.floor + FISSURE_LAVA + 3 && y > c.floor - 3) {
				return g < 0.55 ? Material.MAGMA : Material.BLACKSTONE;
			}
			return strata(x, y, z, g, c);
		}
		if (depth == 0 && slope < 1.3) {
			if (c.ramp > 0.4) {
				return Material.SOUL_SAND;
			}
			double patch = fbm(x, z, 9, 2, SEED + 61) * 0.45 + (g - 0.5) * 0.3;
			if (patch < -0.25) {
				return Material.SOUL_SAND;
			}
			if (patch > 0.32) {
				return Material.BASALT;
			}
			return Material.SOUL_SOIL;
		}
		if (depth <= 2 && slope < 1.3) {
			return c.ramp > 0.4 ? Material.SOUL_SAND : Material.SOUL_SOIL;
		}
		return strata(x, y, z, g, c);
	}

	/** The rock the faults cut: basalt and blackstone in layers, with the buried city's courses where it lay. */
	private static Material strata(int x, int y, int z, double g, Column c) {
		double layer = y + 1.2 * fbm(x, z, 90, 2, SEED + 70);
		int band = Math.floorMod((int) Math.floor(layer / 2.0), 8);
		return switch (band) {
			case 1 -> Material.BLACKSTONE;
			case 3 -> c.buried ? (g < 0.3 ? Material.CRACKED_BRICKS : g < 0.33 ? Material.GILDED : Material.BRICKS) : Material.BLACKSTONE;
			case 5 -> Material.SMOOTH_BASALT;
			case 6 -> g < 0.5 ? Material.BLACKSTONE : Material.BASALT;
			default -> Material.BASALT;
		};
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		OUTER = InfernoGeometry.outerRadius(Zone.HERESY);
		INNER = InfernoGeometry.outerRadius(Zone.PHLEGETHON);
		GORGE_TOP = INNER + 14;
	}

	static {
		rescale();
	}
}
