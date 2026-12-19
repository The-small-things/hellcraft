package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.Zone;

import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.cell;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.clamp;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.fbm;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.grain;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.lerp;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.perlin;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.ridged;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.smoothstep;

/**
 * Circle VII, Violence, three rings in one recipe. Pure math (no Minecraft), like {@link GreedTerrain}, so the offline
 * preview and the game agree block for block.
 *
 * <ul>
 * <li>Phlegethon, the river of blood, runs in a gorge: sheer walls of banded rock (Heresy's above, the Wood's below), their
 * tops lolling out over a narrow bank a block above the blood where the centaurs run, and stacks of basalt standing up
 * out of the river;</li>
 * <li>the Wood of the Suicides: ground heaved by roots into hummocks, cut by winding gullies whose banks are undercut, a mat
 * of roots hanging over the drop;</li>
 * <li>the Burning Sands: dunes driven round the ring by the hot wind, gentle on the windward side and steep in the lee,
 * with flats of bare sand between the fields and here and there a butte of banded red sandstone, undercut at its foot.</li>
 * </ul>
 * The fords, the roads' causeways, the Rests and the guardians' arenas keep the old level ground
 * ({@link InfernoGeometry#levelling}), and the great cliff down to Malebolge is left as it was.
 */
public final class ViolenceTerrain {
	private ViolenceTerrain() {
	}

	/** Phlegethon's outer edge (the foot of Heresy's cliff), the Wood's outer edge, the Sands' and Malebolge's. */
	private static double P_OUT;
	private static double P_IN;
	private static double W_IN;
	private static double S_IN;
	/** The recipe reaches this far up Heresy's cliff (Heresy's tombs keep 16 blocks off it). */
	private static double HERESY_REACH;
	/** The blood's surface, and the banks a block above it. */
	private static final double BLOOD = 26;
	private static final double BANK = 27;
	private static final int SEED = 9001;

	public enum Material {
		// the gorge
		NETHERRACK, BLACKSTONE, BASALT, SMOOTH_BASALT, MAGMA, NYLIUM,
		// the Wood
		COARSE_DIRT, ROOTED_DIRT, PODZOL, DIRT, SOUL_SOIL, TUFF,
		// the Sands
		RED_SAND, SAND, RED_SANDSTONE, SMOOTH_RED_SANDSTONE, TERRACOTTA, RED_TERRACOTTA, ORANGE_TERRACOTTA
	}

	public enum Ring {GORGE, WOOD, SANDS}

	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		Zone zone = InfernoGeometry.zoneAt(x, z);
		return zone == Zone.PHLEGETHON || zone == Zone.WOOD_OF_SUICIDES || zone == Zone.BURNING_SANDS
				|| zone == Zone.HERESY && InfernoGeometry.effectiveRadius(x, z) < HERESY_REACH;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, 6, HERESY_REACH - re) * smoothstep(S_IN + 30, S_IN + 46, re);
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(ViolenceTerrain::column);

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
		if (c.w <= 0) {
			return true;
		}
		return switch (c.ring) {
			case GORGE -> false;
			case WOOD -> c.gully == 0 && slope(x, z) < 1.2;
			case SANDS -> c.butte == null && slope(x, z) < 1;
		};
	}

	static double weight(double x, double z) {
		ShrineSites.Site rest = ShrineSites.nearest(x, z);
		double w = 1;
		if (rest != null) {
			w *= smoothstep(30, 55, Math.hypot(rest.x() - x, rest.z() - z));
		}
		return w <= 0 ? 0 : w * (1.0 - InfernoGeometry.levelling(x, z));
	}

	public static final class Column {
		public Ring ring;
		public double base;
		public double height;
		public double w;
		double re, r, arc;
		// the gorge: where its walls stand, how wide the banks under them are, how far their tops loll out
		double outerWall, innerWall, outerBank, innerBank, outerLip, innerLip, outerTop, innerTop;
		double[][] stacks;
		int stackCount;
		// the Wood: the ground between gullies, a gully's floor, how far into one (0 none, 1 its middle)
		double top, floor, gully, gullyG;
		// the Sands
		double[] butte;
	}

	public static Column column(double x, double z) {
		Column c = new Column();
		c.re = InfernoGeometry.effectiveRadius(x, z);
		c.r = Math.max(1, Math.sqrt(x * x + z * z));
		c.base = InfernoGeometry.baseHeight(x, z);
		c.height = c.base;
		c.ring = c.re > P_IN ? Ring.GORGE : c.re > W_IN ? Ring.WOOD : Ring.SANDS;
		if (!inside(x, z)) {
			return c;
		}
		c.w = weight(x, z);
		// the arc along the ring, in two frames whose seams lie on opposite sides; mixed by side
		c.arc = Math.atan2(z, x) * c.r;
		if (c.w <= 0) {
			return c;
		}
		switch (c.ring) {
			case GORGE -> gorge(x, z, c);
			case WOOD -> wood(x, z, c);
			case SANDS -> sands(x, z, c);
		}
		return c;
	}

	/** The surface height {@code d} blocks further out along the radius (to read the ground above a wall). */
	private static double baseOut(double x, double z, Column c, double d) {
		double k = (c.r + d) / c.r;
		return InfernoGeometry.baseHeight(x * k, z * k);
	}

	// ------------------------------------------------------------------ the gorge

	private static void gorge(double x, double z, Column c) {
		double ax = x / 23, az = z / 23;
		// Heresy's wall: a few blocks out from the old cliff's foot, wandering; the Wood's: just inside its edge
		c.outerWall = P_OUT + 5 + 3.5 * fbm(x, z, 45, 2, SEED + 1);
		c.innerWall = P_IN + 6 + 2.5 * fbm(x, z, 40, 2, SEED + 2);
		// the banks come and go: the centaurs' path is broken here and there where the wall drops straight into the blood
		c.outerBank = Math.max(0, 7 * smoothstep(-0.35, 0.4, perlin(ax / 3, az / 3, SEED + 3)) - 1.5);
		c.innerBank = Math.max(0, 7 * smoothstep(-0.35, 0.4, perlin(ax / 3 + 9.1, az / 3, SEED + 4)) - 1.5);
		c.outerLip = c.outerBank > 3.5 ? 1.5 + 2 * smoothstep(-0.3, 0.6, perlin(ax, az, SEED + 5)) : 0;
		c.innerLip = c.innerBank > 3.5 ? 1.2 + 1.8 * smoothstep(-0.3, 0.6, perlin(ax, az, SEED + 6)) : 0;
		c.outerTop = baseOut(x, z, c, HERESY_REACH + 2 - c.re);
		c.innerTop = baseOut(x, z, c, P_IN - 8 - c.re);
		c.height = lerp(c.base, gorgeHeight(c, c.re, 0), c.w);
		stacks(x, z, c);
		for (int n = 0; n < c.stackCount; n++) {
			double[] s = c.stacks[n];
			if (Math.hypot(x + 0.5 - s[0], z + 0.5 - s[1]) < s[2]) {
				c.height = Math.max(c.height, s[3]);
			}
		}
	}

	/** The gorge's ground across the ring, its walls drawn in by {@code lip} blocks (their tops loll out over the banks). */
	private static double gorgeHeight(Column c, double re, double y) {
		double outerLip = c.outerLip * smoothstep(BANK + 3, c.outerTop - 1, y);
		double innerLip = c.innerLip * smoothstep(BANK + 3, c.innerTop - 1, y);
		if (re >= c.outerWall - outerLip) {
			return c.outerTop;
		}
		if (re <= c.innerWall + innerLip) {
			return c.innerTop;
		}
		if (re >= c.outerWall - c.outerBank || re <= c.innerWall + c.innerBank) {
			return BANK;
		}
		return c.base;
	}

	private static final double STACK_CELL = 30.0;

	private static void stacks(double x, double z, Column c) {
		int ci = (int) Math.floor(x / STACK_CELL), cj = (int) Math.floor(z / STACK_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				if (cell(i, j, SEED + 10) > 0.55) {
					continue;
				}
				double sx = (i + 0.2 + 0.6 * cell(i, j, SEED + 11)) * STACK_CELL;
				double sz = (j + 0.2 + 0.6 * cell(i, j, SEED + 12)) * STACK_CELL;
				double radius = 1.8 + 3 * cell(i, j, SEED + 13);
				if (Math.abs(x - sx) > radius + 3 || Math.abs(z - sz) > radius + 3) {
					continue;
				}
				double sre = InfernoGeometry.effectiveRadius(sx, sz);
				// out in the river, clear of both banks and of the fords
				if (sre > P_OUT - 4 || sre < P_IN + 16 || weight(sx, sz) < 0.9) {
					continue;
				}
				if (c.stacks == null) {
					c.stacks = new double[9][];
				}
				double top = BLOOD + 4 + 26 * Math.pow(cell(i, j, SEED + 14), 1.4);
				c.stacks[c.stackCount++] = new double[]{sx, sz, radius, top, cell(i, j, SEED + 15) * 6.28,
						(cell(i, j, SEED + 16) - 0.5) * 0.16, (cell(i, j, SEED + 17) - 0.5) * 0.16};
			}
		}
	}

	/** True inside a stack: a column of basalt bulging and pinching by layer, leaning a little above the blood. */
	private static boolean stack(Column c, double x, double y, double z) {
		for (int n = 0; n < c.stackCount; n++) {
			double[] s = c.stacks[n];
			if (y > s[3]) {
				continue;
			}
			double lean = Math.max(0, y - BANK);
			double dx = x + 0.5 - s[0] - s[5] * lean, dz = z + 0.5 - s[1] - s[6] * lean;
			double layer = Math.floor(y / 3);
			double rad = s[2] * (0.8 + 0.22 * Math.sin(layer * 1.7 + s[4])) + 0.8 * smoothstep(BLOOD + 2, BLOOD - 2, y)
					- 0.8 * smoothstep(s[3] - 3, s[3], y);
			if (dx * dx + dz * dz < rad * rad) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ the Wood

	private static void wood(double x, double z, Column c) {
		// the Wood's own shape fades out toward the gorge's wall and the Sands
		double fade = smoothstep(P_IN, P_IN - 24, c.re) * smoothstep(W_IN, W_IN + 24, c.re);
		c.w *= fade;
		if (c.w <= 0) {
			return;
		}
		// heaved by roots: hummocks, and long low banks where the great roots run under the ground
		double hummock = 2.2 * fbm(x, z, 16, 2, SEED + 20) + 6 * ridged(x, z, 70, 2, SEED + 21) - 2.0;
		c.top = c.base + c.w * hummock;
		// winding gullies
		double wx = x + 30 * perlin(x / 150, z / 150, SEED + 22), wz = z + 30 * perlin(x / 150 + 4.4, z / 150, SEED + 23);
		double g = Math.abs(perlin(wx / 170, wz / 170, SEED + 24));
		c.gullyG = g;
		double gw = 0.13 * smoothstep(-0.5, 0.1, fbm(x, z, 300, 2, SEED + 25));
		c.floor = c.top;
		if (g < gw && c.w > 0.5) {
			c.gully = 1 - g / gw;
			double depth = (6 + 6 * smoothstep(-0.5, 0.5, fbm(x, z, 80, 2, SEED + 26))) * smoothstep(0, 0.3, c.gully) * c.w;
			// never down to the blood's level where it could reach under the bank
			c.floor = Math.max(c.re > P_IN - 90 ? BANK + 1 : 20, c.top - depth);
		}
		c.height = c.gully > 0.25 ? c.floor : c.top;
	}

	/** Open air in a gully at this height: narrower at the top, where the root mat hangs over (the banks undercut). */
	private static boolean gullyOpen(Column c, double y) {
		if (c.gully <= 0 || y <= c.floor) {
			return false;
		}
		double depth = c.top - c.floor;
		if (depth < 2) {
			return y > c.floor;
		}
		double up = clamp((y - c.floor) / depth, 0, 1);
		// wide at the floor, closing to a slot under the lip
		double width = 1.0 - 0.55 * smoothstep(0.5, 1.0, up);
		return c.gully > 1 - width;
	}

	// ------------------------------------------------------------------ the Sands

	private static final double DUNE = 62.0;
	private static final double BUTTE_CELL = 170.0;

	private static void sands(double x, double z, Column c) {
		double fade = smoothstep(W_IN, W_IN - 24, c.re) * smoothstep(S_IN + 30, S_IN + 70, c.re);
		c.w *= fade;
		if (c.w <= 0) {
			return;
		}
		double dune = lerp(dunes(c.arc + 4000, c.re, x, z), dunes(Math.atan2(-z, -x) * c.r + 9000, c.re, x, z),
				smoothstep(-0.4, 0.4, -x / c.r));
		double flat = 0.8 * fbm(x, z, 30, 2, SEED + 40);
		c.height = c.base + c.w * (dune + flat);
		butte(x, z, c);
		if (c.butte != null) {
			double d = Math.hypot(x + 0.5 - c.butte[0], z + 0.5 - c.butte[1]);
			if (d < c.butte[2] + 1.5) {
				c.height = Math.max(c.height, c.butte[3]);
			}
		}
	}

	/**
	 * Transverse dunes driven round the ring: crests across the wind, a long gentle windward slope and a steep lee, the
	 * crests wandering; in fields, with bare flats between.
	 */
	private static double dunes(double arc, double re, double x, double z) {
		double wander = 0.7 * perlin(re / 70, arc / 260, SEED + 41) + 0.25 * perlin(re / 23, arc / 90, SEED + 42);
		double p = arc / DUNE + wander;
		p -= Math.floor(p);
		// a long windward slope rising to the crest, then the slip face dropping fast
		double prof = p < 0.8 ? Math.pow(p / 0.8, 1.15) : 1 - smoothstep(0.8, 1, p);
		double field = smoothstep(-0.5, 0.05, fbm(x, z, 380, 2, SEED + 43));
		double tall = 4 + 9 * smoothstep(-0.4, 0.6, fbm(x, z, 160, 2, SEED + 44));
		return prof * tall * field;
	}

	private static void butte(double x, double z, Column c) {
		int ci = (int) Math.floor(x / BUTTE_CELL), cj = (int) Math.floor(z / BUTTE_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				if (cell(i, j, SEED + 50) > 0.45) {
					continue;
				}
				double bx = (i + 0.2 + 0.6 * cell(i, j, SEED + 51)) * BUTTE_CELL;
				double bz = (j + 0.2 + 0.6 * cell(i, j, SEED + 52)) * BUTTE_CELL;
				double radius = 8 + 10 * cell(i, j, SEED + 53);
				if (Math.abs(x - bx) > radius + 5 || Math.abs(z - bz) > radius + 5) {
					continue;
				}
				double bre = InfernoGeometry.effectiveRadius(bx, bz);
				if (bre > W_IN - 30 || bre < S_IN + 75 || weight(bx, bz) < 0.95) {
					continue;
				}
				double ground = InfernoGeometry.baseHeight(bx, bz);
				c.butte = new double[]{bx, bz, radius, ground + 9 + 9 * cell(i, j, SEED + 54), ground - 2, cell(i, j, SEED + 55) * 6.28};
				return;
			}
		}
	}

	/** True inside the butte: banded walls with a notch worn at the foot, a ragged rim under a harder cap. */
	private static boolean butteAt(Column c, double x, double y, double z) {
		double[] b = c.butte;
		if (b == null || y > b[3] || y < b[4]) {
			return false;
		}
		double dx = x + 0.5 - b[0], dz = z + 0.5 - b[1];
		double d = Math.sqrt(dx * dx + dz * dz);
		double ang = Math.atan2(dz, dx);
		double rim = b[2] * (1 + 0.18 * Math.sin(ang * 3 + b[5]) + 0.1 * Math.sin(ang * 7 + b[5] * 2));
		double ground = b[4] + 2;
		double notch = 1.6 * smoothstep(ground + 3.5, ground + 1, y) * smoothstep(ground - 0.5, ground + 1, y);
		double layer = Math.floor(y / 2);
		double bands = 0.6 * Math.sin(layer * 2.3 + b[5]);
		double cap = y > b[3] - 2.5 ? 1.0 : 0;
		return d < rim - notch + bands + cap - 0.04 * Math.max(0, b[3] - y);
	}

	// ------------------------------------------------------------------ density

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.base - y;
		}
		switch (c.ring) {
			case GORGE -> {
				if (c.stackCount > 0 && c.w > 0.9 && stack(c, x, y, z)) {
					return 1;
				}
				double h = c.w > 0.9 ? gorgeHeight(c, c.re, y) : c.height;
				return h - y > 0 ? 1 : -1;
			}
			case WOOD -> {
				if (gullyOpen(c, y)) {
					return -1;
				}
				return c.top - y > 0 ? 1 : -1;
			}
			default -> {
				if (c.butte != null && butteAt(c, x, y, z)) {
					return 1;
				}
				return c.height - y;
			}
		}
	}

	// ------------------------------------------------------------------ blocks

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		return switch (c.ring) {
			case GORGE -> gorgeMaterial(x, y, z, depth, slope, c, g);
			case WOOD -> woodMaterial(x, y, z, depth, slope, c, g);
			case SANDS -> sandsMaterial(x, y, z, depth, slope, c, g);
		};
	}

	private static Material gorgeMaterial(int x, int y, int z, int depth, double slope, Column c, double g) {
		if (c.stackCount > 0 && y > BLOOD - 4 && stack(c, x, y, z)) {
			// the stacks: basalt, ringed with magma at the blood's edge, a crust of red on top
			if (depth == 0 && slope < 1.2) {
				return Material.NYLIUM;
			}
			return y < BLOOD + 1.5 ? (g < 0.5 ? Material.MAGMA : Material.BASALT) : Material.BASALT;
		}
		if (depth == 0 && slope < 1.2) {
			// the banks and the tops: red growth and bare netherrack, magma where the blood has splashed
			if (Math.abs(y - BANK) < 0.6) {
				return g < 0.25 ? Material.MAGMA : Material.NETHERRACK;
			}
			return g < 0.6 ? Material.NYLIUM : Material.NETHERRACK;
		}
		return gorgeStrata(x, y, z, g);
	}

	/** Bands the same all round the gorge, so both walls and every stack show them in line. */
	private static Material gorgeStrata(int x, int y, int z, double g) {
		double layer = y + 1.4 * fbm(x, z, 90, 2, SEED + 70);
		int band = Math.floorMod((int) Math.floor(layer / 2.2), 8);
		return switch (band) {
			case 1, 5 -> Material.BLACKSTONE;
			case 3 -> Material.SMOOTH_BASALT;
			case 6 -> g < 0.3 ? Material.MAGMA : Material.BASALT;
			default -> Material.NETHERRACK;
		};
	}

	private static Material woodMaterial(int x, int y, int z, int depth, double slope, Column c, double g) {
		boolean inGully = c.gully > 0 && y < c.top - 0.5;
		if (depth == 0 && slope < 1.4) {
			if (inGully && y < c.floor + 1) {
				// the gullies' floors: soul soil, where the suicides' blood has soaked in
				return g < 0.6 ? Material.SOUL_SOIL : Material.COARSE_DIRT;
			}
			double patch = fbm(x, z, 7, 2, SEED + 61) * 0.5 + (g - 0.5) * 0.3;
			return patch < -0.15 ? Material.PODZOL : patch > 0.2 ? Material.ROOTED_DIRT : Material.COARSE_DIRT;
		}
		if (y > c.top - 3) {
			// the root mat
			return g < 0.6 ? Material.ROOTED_DIRT : Material.DIRT;
		}
		if (y > c.top - 6) {
			return g < 0.15 ? Material.ROOTED_DIRT : Material.DIRT;
		}
		return g < 0.5 ? Material.TUFF : Material.BLACKSTONE;
	}

	private static Material sandsMaterial(int x, int y, int z, int depth, double slope, Column c, double g) {
		if (c.butte != null && butteAt(c, x, y, z) && y > c.butte[4] + 1) {
			if (y > c.butte[3] - 2.5) {
				return Material.SMOOTH_RED_SANDSTONE;
			}
			double layer = y + 0.8 * fbm(x, z, 40, 2, SEED + 80);
			return switch (Math.floorMod((int) Math.floor(layer / 1.6), 6)) {
				case 0 -> Material.RED_TERRACOTTA;
				case 2 -> Material.ORANGE_TERRACOTTA;
				case 4 -> Material.TERRACOTTA;
				default -> Material.RED_SANDSTONE;
			};
		}
		if (depth < 3) {
			// bright streaks on the dunes' crests, where the wind sorts the sand
			double crest = c.height - c.base;
			if (depth == 0 && crest > 7 && g < 0.15 + 0.06 * (crest - 7)) {
				return Material.SAND;
			}
			return Material.RED_SAND;
		}
		return Material.RED_SANDSTONE;
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		P_OUT = InfernoGeometry.outerRadius(Zone.PHLEGETHON);
		P_IN = InfernoGeometry.outerRadius(Zone.WOOD_OF_SUICIDES);
		W_IN = InfernoGeometry.outerRadius(Zone.BURNING_SANDS);
		S_IN = InfernoGeometry.outerRadius(Zone.MALEBOLGE);
		HERESY_REACH = P_OUT + 14;
	}

	static {
		rescale();
	}
}
