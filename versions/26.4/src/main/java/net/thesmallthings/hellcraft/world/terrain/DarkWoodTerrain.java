package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.MapMemo;
import net.thesmallthings.hellcraft.world.Zone;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.cell;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.fbm;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.grain;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.perlin;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.ridged;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.smoothstep;

/**
 * The Dark Wood, where the pilgrim wakes lost: "a wood savage and harsh and strong". Pure math (no Minecraft), like
 * {@link GreedTerrain}, so the offline preview and the game agree block for block.
 * <ul>
 * <li>knolls and spurs, cut by gloomy dells;</li>
 * <li>ravines winding through the trees, their walls of bedded rock stepping down in mossy ledges, each ledge
 * overhanging the wall under it, their floors choked with boulders;</li>
 * <li>fins of rock leaning out of the hillsides;</li>
 * <li>mossy boulders everywhere;</li>
 * <li>at the rim, the mountains (the hill the pilgrim cannot climb): crags in cliffs and benches, scree at their feet.</li>
 * </ul>
 * The Gate of Hell's wall, the spawn and the roads keep the old gentle ground ({@link InfernoGeometry#levelling}).
 */
public final class DarkWoodTerrain {
	private DarkWoodTerrain() {
	}

	private static double OUTER;
	private static double INNER;
	private static double GATE;
	/** Where the mountains at the rim begin (InfernoGeometry's own). */
	private static double MOUNTAINS;
	private static final double BLEND = 12.0;
	private static final int SEED = 1301;

	private static final double FIN_CELL = 56.0;
	private static final double BOULDER_CELL = 17.0;

	/** Spawn, 24 blocks outside the Gate on the east road, with the Hall and the Pilgrim Stone beside it. */
	private static volatile double spawnX = Double.NaN;

	public enum Material {
		GRASS, PODZOL, COARSE_DIRT, DIRT, ROOTED_DIRT, MOSS, STONE, ANDESITE, TUFF, COBBLE, MOSSY_COBBLE, GRAVEL
	}

	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		return InfernoGeometry.zoneAt(x, z) == Zone.DARK_WOOD;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, re - INNER);
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(DarkWoodTerrain::column);

	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** True where the ground is open forest floor (set pieces keep to it). */
	public static boolean openGround(int x, int z) {
		Column c = cached(x, z);
		return c.w <= 0 || c.ravine <= 0 && c.finCount == 0 && c.boulderCount == 0 && c.crag < 0.3 && slope(x, z) < 1.2;
	}

	private static double spawnX() {
		double s = spawnX;
		if (Double.isNaN(s)) {
			s = InfernoGeometry.gateX() + 24;
			spawnX = s;
		}
		return s;
	}

	static double weight(double x, double z, double re) {
		double w = smoothstep(0, 40, re - INNER) * smoothstep(14, 45, Math.abs(re - GATE));
		if (w <= 0) {
			return 0;
		}
		w *= smoothstep(45, 80, Math.hypot(x - spawnX(), z));
		return w <= 0 ? 0 : w * (1.0 - InfernoGeometry.levelling(x, z));
	}

	public static final class Column {
		public double base;
		public double height;
		public double w;
		/** The forest floor (or the crags), before the ravine is cut. */
		public double ground;
		/** How much of the mountains' crags this is (0 to 1). */
		double crag;
		/** The ravine here: how deep (0 for none), its rim and floor, the half-width at the rim and floor, how far off its line. */
		double ravine;
		double rim;
		double floor;
		double rimHalf;
		double floorHalf;
		double off;
		double phase;
		double[][] fins;
		int finCount;
		double[][] boulders;
		int boulderCount;
	}

	// ------------------------------------------------------------------ the ground

	/** The forest floor or the crags at a column, before ravines and set pieces: {height, crag}. */
	private static double ground(double x, double z, double re, double base) {
		double wx = x + 45 * perlin(x / 220, z / 220, SEED + 1), wz = z + 45 * perlin(x / 220 + 3.7, z / 220, SEED + 2);
		double h = 11 * fbm(wx, wz, 170, 3, SEED + 3) + 11 * (ridged(wx, wz, 240, 3, SEED + 4) - 0.3) + 1.6 * fbm(x, z, 22, 2, SEED + 5);
		// dells: sunken hollows under the trees
		h -= 7 * smoothstep(0.2, 0.55, fbm(x, z, 120, 2, SEED + 6));
		double m = crag(re);
		if (m > 0) {
			// the mountains: sharp crests, in cliffs and benches
			double c = h + 26 * m * ridged(wx, wz, 130, 4, SEED + 7);
			double steps = c / 6.0;
			double whole = Math.floor(steps);
			double benched = 6 * (whole + smoothstep(0.62, 0.95, steps - whole));
			h = c + (benched - c) * 0.8 * m * smoothstep(-0.3, 0.2, perlin(x / 90, z / 90, SEED + 8));
		}
		return h;
	}

	private static double crag(double re) {
		return smoothstep(MOUNTAINS - 40, MOUNTAINS + 50, re);
	}

	/** The ravines' line: a warped noise's zero, and its gradient's length (so value / gradient is the distance off it). */
	private static double ravineNoise(double x, double z) {
		double wx = x + 30 * perlin(x / 150, z / 150, SEED + 9), wz = z + 30 * perlin(x / 150 + 8.3, z / 150, SEED + 10);
		return perlin(wx / 250, wz / 250, SEED + 11) + 0.3 * perlin(wx / 90, wz / 90, SEED + 12);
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
		c.crag = crag(re);
		c.ground = c.base + c.w * ground(x, z, re, c.base);
		c.height = c.ground;
		ravine(x, z, re, c);
		if (c.ravine > 0) {
			c.height = ravineFloorAt(c);
		}
		fins(x, z, c);
		for (int n = 0; n < c.finCount; n++) {
			c.height = Math.max(c.height, finTop(c.fins[n], x, z));
		}
		boulders(x, z, c);
		for (int n = 0; n < c.boulderCount; n++) {
			c.height = Math.max(c.height, boulderTop(c.boulders[n], x, z));
		}
		return c;
	}

	// ------------------------------------------------------------------ ravines

	private static void ravine(double x, double z, double re, Column c) {
		double where = smoothstep(-0.6, -0.2, perlin(x / 780, z / 780, SEED + 13)) * (1 - c.crag);
		if (where <= 0) {
			return;
		}
		double n = ravineNoise(x, z);
		if (Math.abs(n) > 0.25) {
			return;
		}
		double gx = (ravineNoise(x + 2, z) - ravineNoise(x - 2, z)) / 4, gz = (ravineNoise(x, z + 2) - ravineNoise(x, z - 2)) / 4;
		double off = Math.abs(n) / Math.max(Math.hypot(gx, gz), 1e-4);
		double rimHalf = (6 + 4 * (0.5 + 0.5 * perlin(x / 140, z / 140, SEED + 14))) * where;
		if (off >= rimHalf + 3) {
			return;
		}
		double depth = (10 + 7 * (0.5 + 0.5 * perlin(x / 200, z / 200, SEED + 15))) * where * c.w;
		if (depth < 1.5) {
			return;
		}
		c.ravine = depth;
		c.rimHalf = rimHalf;
		c.floorHalf = 1.3 + 1.6 * (0.5 + 0.5 * perlin(x / 60, z / 60, SEED + 16));
		c.off = off;
		// the floor keeps nearer an even fall than the knolls it cuts through: deep under a knoll, shallow through a dell
		c.rim = c.ground;
		c.floor = Math.min(c.base + c.w * 0.35 * (c.ground - c.base) / Math.max(c.w, 1e-6) - depth, c.rim - 3);
		c.phase = perlin(x / 31, z / 31, SEED + 17);
		// the ground eases down to the lip
		double lip = smoothstep(rimHalf + 3, rimHalf, off);
		c.ground -= 1.2 * lip;
	}

	/** The ravine's half-width at height y: steep walls stepping out in ledges, each ledge's lip overhanging the wall below. */
	private static double ravineHalf(Column c, double y) {
		double t = (y - c.floor) / Math.max(1, c.rim - c.floor);
		if (t <= 0) {
			return c.floorHalf;
		}
		double half = c.floorHalf + (c.rimHalf - c.floorHalf) * Math.pow(Math.min(t, 1.2), 1.4);
		// ledges every few blocks: the wall is cut back under each lip
		double step = (y - c.floor + 2 * c.phase) / 4.5;
		double f = step - Math.floor(step);
		half += 1.4 * smoothstep(0.15, 0.6, f) * smoothstep(1.0, 0.75, f) * Math.min(1, t * 3);
		return half + 0.8 * c.phase;
	}

	private static boolean inRavine(Column c, double y) {
		return c.ravine > 0 && y > c.floor && y <= c.ground + 1 && c.off < ravineHalf(c, y);
	}

	private static double ravineFloorAt(Column c) {
		for (double y = Math.floor(c.ground); y > c.floor; y -= 1) {
			if (!inRavine(c, y)) {
				return y;
			}
		}
		return c.floor;
	}

	// ------------------------------------------------------------------ fins of rock

	private static final double[] NONE = new double[0];
	private static final MapMemo<java.util.HashMap<Long, double[]>> FINS = MapMemo.of(java.util.HashMap::new);
	private static final MapMemo<java.util.HashMap<Long, double[]>> BOULDERS = MapMemo.of(java.util.HashMap::new);

	private static double[] memo(MapMemo<java.util.HashMap<Long, double[]>> memo, int i, int j, boolean fin) {
		java.util.HashMap<Long, double[]> map = memo.get();
		long key = (long) i << 32 ^ (j & 0xffffffffL);
		double[] v = map.get(key);
		if (v == null) {
			if (map.size() > 8192) {
				map.clear();
			}
			v = fin ? finAt(i, j) : boulderAt(i, j);
			map.put(key, v);
		}
		return v;
	}

	/** The forest floor at a set piece's centre (ravines included), worked out from the geometry alone. */
	private static double groundAt(double x, double z) {
		double re = InfernoGeometry.effectiveRadius(x, z);
		double base = InfernoGeometry.baseHeight(x, z);
		double w = weight(x, z, re);
		Column c = new Column();
		c.base = base;
		c.w = w;
		c.crag = crag(re);
		c.ground = base + w * ground(x, z, re, base);
		if (w > 0) {
			ravine(x, z, re, c);
			if (c.ravine > 0) {
				return ravineFloorAt(c);
			}
		}
		return c.ground;
	}

	private static void fins(double x, double z, Column c) {
		int ci = (int) Math.floor(x / FIN_CELL), cj = (int) Math.floor(z / FIN_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double[] f = memo(FINS, i, j, true);
				if (f.length == 0 || Math.abs(x - f[0]) > f[3] + 8 || Math.abs(z - f[1]) > f[3] + 8) {
					continue;
				}
				if (c.fins == null) {
					c.fins = new double[9][];
				}
				c.fins[c.finCount++] = f;
			}
		}
	}

	/** A fin: {x, z, angle, half-length, half-width, height, lean, foot, phase}. */
	private static double[] finAt(int i, int j) {
		if (cell(i, j, SEED + 30) > 0.5) {
			return NONE;
		}
		double fx = (i + 0.2 + 0.6 * cell(i, j, SEED + 31)) * FIN_CELL;
		double fz = (j + 0.2 + 0.6 * cell(i, j, SEED + 32)) * FIN_CELL;
		if (InfernoGeometry.zoneAt(fx, fz) != Zone.DARK_WOOD) {
			return NONE;
		}
		double angle = cell(i, j, SEED + 33) * Math.PI;
		double len = 7 + 8 * cell(i, j, SEED + 34);
		double ca = Math.cos(angle), sa = Math.sin(angle);
		double foot = Double.MAX_VALUE;
		for (int k = -2; k <= 2; k++) {
			double px = fx + ca * len * k / 2, pz = fz + sa * len * k / 2;
			for (int s = -1; s <= 1; s += 2) {
				double qx = px - sa * 6 * s, qz = pz + ca * 6 * s;
				if (weight(qx, qz, InfernoGeometry.effectiveRadius(qx, qz)) < 0.95) {
					return NONE;
				}
			}
			foot = Math.min(foot, groundAt(px, pz));
		}
		double half = 1.8 + 1.6 * cell(i, j, SEED + 35);
		double height = 5 + 7 * cell(i, j, SEED + 36);
		double lean = (cell(i, j, SEED + 37) - 0.5) * 0.9;
		return new double[]{fx, fz, angle, len, half, height, lean, foot - 2, cell(i, j, SEED + 38) * 9};
	}

	private static boolean finAt(double[] f, double x, double y, double z) {
		double up = y - f[7];
		if (up < 0 || up > f[5] + 3) {
			return false;
		}
		double dx = x + 0.5 - f[0], dz = z + 0.5 - f[1];
		double ca = Math.cos(f[2]), sa = Math.sin(f[2]);
		double u = dx * ca + dz * sa, v = -dx * sa + dz * ca;
		double along = u / f[3];
		if (Math.abs(along) >= 1) {
			return false;
		}
		// a jagged crest, highest in the middle
		double top = f[5] * Math.sqrt(1 - along * along) + 1.6 * perlin(u / 3 + f[8], f[8], SEED + 39);
		if (up > top) {
			return false;
		}
		// leaning: the fin's middle line moves sideways as it rises, so one face overhangs
		double mid = f[6] * up;
		double half = f[4] * (1 - 0.45 * up / Math.max(1, f[5])) + 0.5 * perlin(u / 4 + f[8], y / 3, SEED + 40);
		return Math.abs(v - mid) < half;
	}

	private static double finTop(double[] f, double x, double z) {
		for (double y = f[7] + f[5] + 3; y >= f[7]; y -= 1) {
			if (finAt(f, x, y, z)) {
				return y;
			}
		}
		return -1e9;
	}

	// ------------------------------------------------------------------ boulders

	private static void boulders(double x, double z, Column c) {
		int ci = (int) Math.floor(x / BOULDER_CELL), cj = (int) Math.floor(z / BOULDER_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double[] b = memo(BOULDERS, i, j, false);
				if (b.length == 0 || Math.abs(x - b[0]) > b[2] + 1 || Math.abs(z - b[1]) > b[2] + 1) {
					continue;
				}
				if (c.boulders == null) {
					c.boulders = new double[9][];
				}
				c.boulders[c.boulderCount++] = b;
			}
		}
	}

	/** A boulder: {x, z, radius, height radius, centre y, turn, squash}. More of them in the ravines. */
	private static double[] boulderAt(int i, int j) {
		double bx = (i + 0.15 + 0.7 * cell(i, j, SEED + 50)) * BOULDER_CELL;
		double bz = (j + 0.15 + 0.7 * cell(i, j, SEED + 51)) * BOULDER_CELL;
		if (InfernoGeometry.zoneAt(bx, bz) != Zone.DARK_WOOD) {
			return NONE;
		}
		double re = InfernoGeometry.effectiveRadius(bx, bz);
		double w = weight(bx, bz, re);
		if (w < 0.9) {
			return NONE;
		}
		Column c = new Column();
		c.base = InfernoGeometry.baseHeight(bx, bz);
		c.w = w;
		c.crag = crag(re);
		c.ground = c.base + w * ground(bx, bz, re, c.base);
		ravine(bx, bz, re, c);
		boolean inRavine = c.ravine > 0 && c.off < c.rimHalf;
		if (cell(i, j, SEED + 52) > (inRavine ? 0.8 : 0.3)) {
			return NONE;
		}
		double foot = inRavine ? ravineFloorAt(c) : c.ground;
		double r = 1.6 + 1.8 * cell(i, j, SEED + 53) + (inRavine ? 0.8 : 0);
		double ry = r * (0.6 + 0.3 * cell(i, j, SEED + 54));
		return new double[]{bx, bz, r, ry, foot + ry * 0.35, cell(i, j, SEED + 55) * Math.PI, 0.65 + 0.35 * cell(i, j, SEED + 56)};
	}

	private static boolean boulderAt(double[] b, double x, double y, double z) {
		double dx = x + 0.5 - b[0], dz = z + 0.5 - b[1], dy = y + 0.5 - b[4];
		double cs = Math.cos(b[5]), sn = Math.sin(b[5]);
		double u = (dx * cs + dz * sn) / b[2], v = (-dx * sn + dz * cs) / (b[2] * b[6]), w = dy / b[3];
		return u * u * u * u + v * v * v * v + w * w < 1;
	}

	private static double boulderTop(double[] b, double x, double z) {
		double dx = x + 0.5 - b[0], dz = z + 0.5 - b[1];
		double cs = Math.cos(b[5]), sn = Math.sin(b[5]);
		double u = (dx * cs + dz * sn) / b[2], v = (-dx * sn + dz * cs) / (b[2] * b[6]);
		double q = 1 - u * u * u * u - v * v * v * v;
		return q > 0 ? b[4] + b[3] * Math.sqrt(q) - 0.5 : -1e9;
	}

	// ------------------------------------------------------------------ density

	private static boolean feature(Column c, double x, double y, double z) {
		for (int n = 0; n < c.boulderCount; n++) {
			if (boulderAt(c.boulders[n], x, y, z)) {
				return true;
			}
		}
		for (int n = 0; n < c.finCount; n++) {
			if (finAt(c.fins[n], x, y, z)) {
				return true;
			}
		}
		return false;
	}

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.height - y;
		}
		// well above everything here, or under the ravine's floor and the set pieces' feet: plain ground
		if (y > Math.max(c.height, c.ground) + 3 || y < Math.min(c.ground, c.ravine > 0 ? c.floor : c.ground) - 6) {
			return c.ground - y;
		}
		if ((c.boulderCount > 0 || c.finCount > 0) && y > c.floor - 2 && feature(c, x, y, z)) {
			return 1;
		}
		if (inRavine(c, y)) {
			return -1;
		}
		return c.ground - y;
	}

	// ------------------------------------------------------------------ blocks

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		for (int n = 0; n < c.boulderCount; n++) {
			if (boulderAt(c.boulders[n], x, y, z)) {
				if (depth == 0 && g < 0.75) {
					return Material.MOSS;
				}
				return g < 0.55 ? Material.MOSSY_COBBLE : g < 0.8 ? Material.COBBLE : Material.ANDESITE;
			}
		}
		for (int n = 0; n < c.finCount; n++) {
			if (finAt(c.fins[n], x, y, z)) {
				if (depth == 0 && slope < 1.5 && g < 0.6) {
					return Material.MOSS;
				}
				return strata(x, y, z, g);
			}
		}
		boolean inCut = c.ravine > 0 && y < c.ground - 1.5;
		if (inCut) {
			if (y <= c.floor + 0.5) {
				// the ravine's floor: gravel, soil and fallen stone
				double f = fbm(x, z, 7, 2, SEED + 61);
				return depth > 0 ? Material.GRAVEL : f < -0.2 ? Material.MOSSY_COBBLE : f < 0.2 ? Material.COARSE_DIRT : Material.GRAVEL;
			}
			if (depth == 0 && fbm(x, z, 6, 2, SEED + 65) + 0.25 * (g - 0.5) > -0.05) {
				// a ledge: moss in patches, bare rock between
				return Material.MOSS;
			}
			return strata(x, y, z, g);
		}
		if (c.crag > 0.3) {
			if (depth == 0) {
				if (slope < 0.8) {
					return fbm(x, z, 18, 2, SEED + 62) < -0.25 ? Material.COARSE_DIRT : Material.GRASS;
				}
				if (slope < 1.8 && fbm(x, z, 11, 2, SEED + 63) > -0.1) {
					return Material.GRAVEL;
				}
				return strata(x, y, z, g);
			}
			return slope < 1.1 && depth < 3 ? Material.DIRT : strata(x, y, z, g);
		}
		if (slope > 1.7) {
			return depth == 0 && g < 0.35 ? Material.MOSS : strata(x, y, z, g);
		}
		if (depth == 0) {
			if (slope > 1.1) {
				return g < 0.5 ? Material.COARSE_DIRT : Material.ROOTED_DIRT;
			}
			double p = fbm(x, z, 26, 2, SEED + 64);
			double dell = fbm(x, z, 120, 2, SEED + 6);
			if (p + 0.6 * dell + 0.3 * (g - 0.5) > 0.45) {
				return Material.PODZOL;
			}
			if (p + 0.3 * (g - 0.5) < -0.5) {
				return Material.COARSE_DIRT;
			}
			if (p > 0.2 && g < 0.25) {
				return Material.MOSS;
			}
			return Material.GRASS;
		}
		if (depth < 4) {
			return g < 0.2 ? Material.ROOTED_DIRT : Material.DIRT;
		}
		return strata(x, y, z, g);
	}

	/** The rock: grey stone in thick beds, andesite and tuff partings. */
	private static Material strata(int x, int y, int z, double g) {
		double layer = y + 1.5 * fbm(x, z, 90, 2, SEED + 70);
		int band = Math.floorMod((int) Math.floor(layer / 2.0), 6);
		return switch (band) {
			case 1 -> g < 0.6 ? Material.ANDESITE : Material.STONE;
			case 4 -> Material.TUFF;
			default -> g < 0.08 ? Material.ANDESITE : Material.STONE;
		};
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		OUTER = InfernoGeometry.BORDER_RADIUS;
		INNER = InfernoGeometry.outerRadius(Zone.VESTIBULE);
		GATE = InfernoGeometry.GATE_WALL_RADIUS;
		MOUNTAINS = InfernoGeometry.BORDER_RADIUS - 100;
		spawnX = Double.NaN;
	}

	static {
		rescale();
	}
}
