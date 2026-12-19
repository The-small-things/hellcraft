package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.FraudSites;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Zone;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.cell;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.clamp;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.fbm;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.grain;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.perlin;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.ridged;
import static net.thesmallthings.hellcraft.world.terrain.TerrainNoise.smoothstep;

/**
 * Circle VIII, Malebolge: ten ditches of iron-grey stone round the well, crossed by bridges of rock. Pure math (no
 * Minecraft), like {@link GreedTerrain}, so the offline preview and the game agree block for block.
 *
 * <p>The ditches keep their places ({@link InfernoGeometry#ditchTrough}: the caches and fake Rests of {@code FraudSites}
 * stand on the ridges between them, the bridges lie on the twelve ways down), but they are deep now:
 * <ul>
 * <li>walls: steep, in layers, the harder bands of tuff standing out as ledges over the softer rock, the foot undercut
 * in places and buried under scree in others;</li>
 * <li>ridges: narrow causeways between the ditches, crags standing up along their edges (never on the path down the
 * middle, nor near a bridge or a fake Rest);</li>
 * <li>bridges: stone arches from ridge to ridge, a little higher at the crown, a ragged lip of rock along each side;
 * over the sixth ditch every bridge but the roads' has fallen, a heap of rubble in the gap (Inferno XXI and XXIII);</li>
 * <li>the floors, by ditch: plain ditches (I, IV, VII, X) dry and strewn with scree, a runnel down the middle; the pitch
 * ditches (II, V, VIII) a basin of black pitch ({@code MalebolgePitchFeature} pours it: water the biome turns black)
 * boiling over magma; the blighted ditches (III, VI, IX) under sculk, their floor and walls pierced with round holes
 * all of one size (Inferno XIX), fire at the bottom of each.</li>
 * </ul>
 * Near the roads, the Rests, lairs and secret ways the ground keeps the old shape ({@link InfernoGeometry#levelling}).
 */
public final class MalebolgeTerrain {
	private MalebolgeTerrain() {
	}

	private static double OUTER;
	private static double INNER;
	/** One ditch and its share of the ridges either side (blocks). */
	private static double WIDTH;
	private static double HALF;
	private static final double BLEND = 6.0;
	private static final int SEED = 8101;
	/** The sixth ditch, whose bridges fell. */
	private static final int BROKEN_DITCH = 5;
	/** Half the gap in a fallen bridge (blocks, along it). */
	private static final double GAP = 7.0;

	public enum Kind {PLAIN, PITCH, BLIGHT}

	public enum Material {
		DEEPSLATE, COBBLED_DEEPSLATE, TUFF, DRIPSTONE, GRAVEL, BLACKSTONE, BASALT, MAGMA, SCULK, SMOOTH_BASALT
	}

	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		return InfernoGeometry.zoneAt(x, z).circle() == Zone.MALEBOLGE.circle() && InfernoGeometry.effectiveRadius(x, z) <= OUTER
				&& InfernoGeometry.effectiveRadius(x, z) >= INNER;
	}

	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		double re = InfernoGeometry.effectiveRadius(x, z);
		return smoothstep(0, BLEND, Math.min(re - INNER, OUTER - re));
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(MalebolgeTerrain::column);

	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/** The pitch's surface over this column (the feature fills the air up to it), or NaN where there is none. */
	public static double pitchLevel(int x, int z) {
		if (blend(x, z) < 0.5) {
			return Double.NaN;
		}
		return cached(x, z).pitch;
	}

	/** True where the ground is a ditch's open floor, off the pitch, the holes and the bridges (boulders keep to it). */
	public static boolean openGround(int x, int z) {
		Column c = cached(x, z);
		if (c.w <= 0) {
			return true;
		}
		return c.a < c.foot - 2 && Double.isNaN(c.pitch) && c.hole <= 0 && c.bridge >= 6 && slope(x, z) < 1;
	}

	static double weight(double x, double z, double re) {
		double w = smoothstep(0, 4, OUTER - re) * smoothstep(0, 4, re - INNER);
		if (w <= 0) {
			return 0;
		}
		var rest = net.thesmallthings.hellcraft.world.ShrineSites.nearest(x, z);
		if (rest != null) {
			w *= smoothstep(30, 55, Math.hypot(rest.x() - x, rest.z() - z));
		}
		return w <= 0 ? 0 : w * (1.0 - InfernoGeometry.levelling(x, z));
	}

	public static final class Column {
		public double base;
		/** The top of the column: the ridge, a bridge's deck, or the ditch's floor. */
		public double height;
		public double w;
		/** Which ditch (0 outermost) and its kind. */
		int ditch;
		public Kind kind = Kind.PLAIN;
		/** Distance from the ditch's middle line (blocks; minus toward the outer wall), and its size. */
		double s, a;
		/** The ridges' level, the ditch's floor and depth. */
		public double ridge, floor;
		double depth;
		/** Half the ditch's width at the top of its walls and at their foot (before ledges, flutes and undercuts). */
		double top, foot;
		/** The walls' flutes, ledges (how far they stand out, and their phase) and undercut here. */
		double flute, ledge, phase, undercut;
		/** The floor as it lies here (basin, scree, runnel, holes) and the depth of a hole in it. */
		double ground, hole;
		/** The ridge's top here (its path, or a crag). */
		double crest;
		/** Distance from the nearest bridge's middle line (blocks of arc), its deck, the arch's underside, its width. */
		double bridge = 1e9, deck, under, wide;
		/** Over a fallen bridge's gap (no deck), and the top of the rubble heap there (or -1e9). */
		boolean gap;
		double rubble = -1e9;
		/** The pitch's level over this column, or NaN. */
		double pitch = Double.NaN;
		/** Blighted walls: the distance along the wall to the nearest column of holes, and which column. */
		double holeArc = 1e9;
		int holeColumn;
	}

	// ------------------------------------------------------------------ columns

	public static Column column(double x, double z) {
		Column c = new Column();
		double re = InfernoGeometry.effectiveRadius(x, z);
		c.base = InfernoGeometry.baseHeight(x, z);
		c.height = c.base;
		c.ridge = c.base;
		c.floor = c.base;
		c.w = weight(x, z, re);
		if (c.w <= 0) {
			return c;
		}
		double theta = Math.atan2(z, x);
		double u = (OUTER - re) / WIDTH;
		c.ditch = (int) clamp(Math.floor(u), 0, InfernoGeometry.MALEBOLGE_DITCHES - 1);
		c.kind = switch (c.ditch % 3) {
			case 1 -> Kind.PITCH;
			case 2 -> Kind.BLIGHT;
			default -> Kind.PLAIN;
		};
		c.s = (u - c.ditch - 0.5) * WIDTH;
		c.a = Math.abs(c.s);
		int side = c.s < 0 ? 0 : 1;
		c.ridge = c.base + InfernoGeometry.DITCH_DEPTH * InfernoGeometry.ditchTrough(re, theta);
		c.depth = (c.kind == Kind.PITCH ? 24 : 22) + 2 * perlin(x / 150, z / 150, SEED);
		c.floor = c.ridge - c.depth;

		// the walls
		double rest = fakeRestDistance(x, z);
		c.top = HALF - (3.0 + 2.2 * (0.5 + 0.5 * perlin(x / 45, z / 45, SEED + 1 + side)));
		// a fake Rest's platform needs a broad ridge
		c.top = Math.min(c.top, c.top + (HALF - 7 - c.top) * smoothstep(20, 10, rest));
		c.foot = c.top - (4.5 + 2.5 * (0.5 + 0.5 * perlin(x / 30, z / 30, SEED + 3 + side)));
		c.flute = 1.1 * perlin(x / 5.5, z / 5.5, SEED + 5) + 0.6 * perlin(x / 2.5, z / 2.5, SEED + 6);
		c.ledge = smoothstep(-0.25, 0.35, perlin(x / 35, z / 35, SEED + 7));
		c.phase = 1.5 * perlin(x / 60, z / 60, SEED + 8);
		c.undercut = smoothstep(-0.3, 0.3, perlin(x / 26, z / 26, SEED + 9));

		// the floor
		c.ground = c.floor + 0.6 * fbm(x, z, 12, 2, SEED + 10);
		double fans = smoothstep(-0.05, 0.45, perlin(x / 40, z / 40, SEED + 11)) * (c.kind == Kind.PLAIN ? 1.0 : c.kind == Kind.PITCH ? 0.8 : 0.6);
		c.ground += fans * clamp((c.a - (c.foot - 8)) * 0.8, 0, 8) * (0.85 + 0.3 * perlin(x / 6, z / 6, SEED + 12));
		switch (c.kind) {
			case PLAIN -> {
				double mid = 9 * perlin(x / 70, z / 70, SEED + 13);
				c.ground -= 1.6 * smoothstep(2.8, 0.8, Math.abs(c.s - mid));
			}
			case PITCH -> {
				double basin = smoothstep(c.foot - 3, c.foot - 13, c.a) * smoothstep(0.9, 1.0, c.w);
				c.ground -= basin * (4.0 - 1.3 * ridged(x, z, 10, 2, SEED + 14));
				if (basin > 0) {
					c.pitch = c.floor - 0.5;
				}
			}
			case BLIGHT -> {
				// round holes all of one size, a little apart, over the open floor
				int gi = Math.floorDiv((int) Math.floor(x), 8), gj = Math.floorDiv((int) Math.floor(z), 8);
				if (cell(gi, gj, SEED + 15) < 0.6) {
					double hx = gi * 8 + 2.5 + 3 * cell(gi, gj, SEED + 16), hz = gj * 8 + 2.5 + 3 * cell(gi, gj, SEED + 17);
					double r = Math.hypot(x + 0.5 - hx, z + 0.5 - hz);
					if (r < 1.8 && c.a < c.foot - 4 && fans * clamp((c.a - (c.foot - 8)) * 0.8, 0, 8) < 0.5) {
						c.hole = 3.2 * Math.sqrt(1 - (r / 1.8) * (r / 1.8));
						c.ground -= c.hole;
					}
				}
				holes(c, re, theta, side);
			}
		}

		// the ridge: a path down the middle, crags along its edges
		ridge(c, x, z, u, re, theta, rest);

		// the bridges
		bridge(c, x, z, re, theta);

		if (c.a > c.top - 0.5) {
			c.height = c.crest;
		} else if (c.bridge < c.wide && !c.gap) {
			c.height = c.deck;
		} else {
			c.height = Math.max(c.ground, c.rubble);
		}
		c.height = c.w * c.height + (1 - c.w) * c.base;
		return c;
	}

	/** The fake Rests' places, copied once (FraudSites hands its list out under a lock). */
	private static volatile int[][] fakes;

	private static double fakeRestDistance(double x, double z) {
		int[][] spots = fakes;
		if (spots == null) {
			spots = FraudSites.fakeRests().stream().map(f -> new int[]{f.x(), f.z()}).toArray(int[][]::new);
			fakes = spots;
		}
		double best = 1e9;
		for (int[] f : spots) {
			double dx = f[0] - x, dz = f[1] - z;
			if (Math.abs(dx) < 40 && Math.abs(dz) < 40) {
				best = Math.min(best, Math.hypot(dx, dz));
			}
		}
		return best;
	}

	private static void ridge(Column c, double x, double z, double u, double re, double theta, double rest) {
		c.crest = c.ridge + 0.45 * fbm(x, z, 7, 2, SEED + 20);
		int id = (int) Math.round(u);
		if (id <= 0 || id >= InfernoGeometry.MALEBOLGE_DITCHES || rest < 16 || nearSpoke(theta, re) < 12) {
			return;
		}
		double lateral = (u - id) * WIDTH;
		double radius = OUTER - id * WIDTH;
		int n = (int) Math.round(2 * Math.PI * radius / 26);
		double t = (theta + Math.PI) / (2 * Math.PI) * n;
		double step = 2 * Math.PI * radius / n;
		int i0 = (int) Math.floor(t);
		for (int i = i0 - 1; i <= i0 + 1; i++) {
			int k = Math.floorMod(i, n);
			if (cell(k, id, SEED + 21) > 0.55) {
				continue;
			}
			double centre = i + 0.2 + 0.6 * cell(k, id, SEED + 22);
			double side = cell(k, id, SEED + 23) < 0.5 ? -1 : 1;
			double off = side * (3.2 + 1.3 * cell(k, id, SEED + 24));
			double size = Math.min(1.8 + 1.8 * cell(k, id, SEED + 25), Math.abs(off) - 1.4);
			double tall = 4 + 6 * cell(k, id, SEED + 26);
			double d = Math.hypot((t - centre) * step, lateral - off);
			if (d < size) {
				double top = c.ridge + tall * Math.pow(1 - d / size, 0.6) + 0.8 * perlin(x / 1.7, z / 1.7, SEED + 27);
				c.crest = Math.max(c.crest, top);
			}
		}
	}

	private static double nearSpoke(double theta, double re) {
		double best = 1e9;
		for (int k = 0; k < InfernoGeometry.MALEBOLGE_SPOKES; k++) {
			best = Math.min(best, InfernoGeometry.angularDistance(theta, InfernoGeometry.spokeAngle(k)) * re);
		}
		return best;
	}

	private static void bridge(Column c, double x, double z, double re, double theta) {
		int spoke = 0;
		double best = 1e9;
		for (int k = 0; k < InfernoGeometry.MALEBOLGE_SPOKES; k++) {
			double d = InfernoGeometry.angularDistance(theta, InfernoGeometry.spokeAngle(k)) * re;
			if (d < best) {
				best = d;
				spoke = k;
			}
		}
		c.bridge = best;
		boolean fallen = c.ditch == BROKEN_DITCH && spoke % 3 != 0;
		if (best > (fallen ? 32 : 6)) {
			return;
		}
		c.wide = 3.2 + 0.4 * perlin(x / 4, z / 4, SEED + 30);
		double crown = c.a < c.top ? 2.5 * (1 - (c.a / c.top) * (c.a / c.top)) : 0;
		c.deck = c.ridge + crown;
		// a ragged lip of rock along each side
		if (best > c.wide - 1.1 && perlin(x / 3, z / 3, SEED + 31) > -0.35) {
			c.deck += 1;
		}
		double spring = c.floor + 0.5 * c.depth;
		double span = c.foot + (c.top - c.foot) * 0.5 + 1;
		double apex = c.ridge + 2.5 - 3.2;
		c.under = c.a < span ? spring + (apex - spring) * Math.sqrt(1 - (c.a / span) * (c.a / span)) : c.floor - 1;
		if (fallen) {
			double end = GAP + 1.2 * perlin(x / 2, z / 2, SEED + 32);
			c.gap = c.a < end;
			double deckAt = c.ridge + 2.5 * (1 - (c.a / c.top) * (c.a / c.top));
			// a steep heap under the gap: the stubs' arches stand clear of it either side
			c.rubble = deckAt - 0.9 - 1.6 * Math.max(0, 1 - c.a / GAP) - 2.2 * Math.max(0, c.a - GAP) - 1.5 * Math.max(0, best - 2.5)
					+ 0.6 * perlin(x / 3, z / 3, SEED + 33);
		}
	}

	/** Blighted walls: the nearest column of holes along this column's wall. */
	private static void holes(Column c, double re, double theta, int side) {
		double radius = OUTER - (c.ditch + 0.5) * WIDTH + (side == 0 ? c.top : -c.top);
		int n = (int) Math.round(2 * Math.PI * radius / 9);
		double t = (theta + Math.PI) / (2 * Math.PI) * n;
		double step = 2 * Math.PI * radius / n;
		int i = (int) Math.round(t);
		c.holeArc = Math.abs(t - i) * step;
		c.holeColumn = Math.floorMod(i, n);
	}

	// ------------------------------------------------------------------ density

	/** Half the ditch's width at height y: the walls' batter, flutes, ledges and the undercut at their foot. */
	private static double half(Column c, double y) {
		double t = clamp((y - c.floor) / c.depth, 0, 1);
		double h = c.foot + (c.top - c.foot) * t * Math.sqrt(t) + c.flute;
		double layer = (y + c.phase) / 5.0;
		if (layer - Math.floor(layer) < 0.3) {
			h -= 1.7 * c.ledge * smoothstep(0.1, 0.25, t) * smoothstep(0.98, 0.8, t);
		}
		h += 2.4 * c.undercut * smoothstep(c.floor + 4.5, c.floor + 1, y);
		return h;
	}

	/** Blighted walls: the distance from the nearest hole's middle (about 1.5 at its edge), or a large number. */
	private static double wallHole(Column c, double y) {
		if (c.kind != Kind.BLIGHT || c.holeArc >= 2.4 || y <= c.floor + 2 || y >= c.ridge - 2) {
			return 1e9;
		}
		double best = 1e9;
		for (int j = 0; j < 4; j++) {
			double yc = c.floor + 4 + 5.5 * j + 1.5 * (cell(c.holeColumn, j + 8 * c.ditch, SEED + 40) - 0.5);
			if (yc > c.ridge - 3) {
				break;
			}
			if (Math.abs(y - yc) > 2.4 || cell(c.holeColumn * 7 + j, c.ditch, SEED + 41) > 0.5) {
				continue;
			}
			double into = c.a - (half(c, yc) + 0.4);
			best = Math.min(best, Math.sqrt(c.holeArc * c.holeArc + (y - yc) * (y - yc) + into * into));
		}
		return best;
	}

	public static double density(double x, double y, double z, Column c) {
		if (c.w <= 0) {
			return c.height - y;
		}
		double m = Math.max(c.ground, c.rubble) - y;
		m = Math.max(m, Math.min(c.a - half(c, Math.min(y, c.ridge)), c.crest - y));
		if (c.bridge < c.wide + 1 && !c.gap) {
			m = Math.max(m, Math.min(c.wide - c.bridge, Math.min(c.deck - y, y - c.under)));
		}
		// the walls pierced like the floor: rows of round holes
		m = Math.min(m, wallHole(c, y) - 1.5);
		m = clamp(m, -6, 6);
		return c.w * m + (1 - c.w) * (c.base - y);
	}

	// ------------------------------------------------------------------ blocks

	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, SEED + 60);
		if (c.w <= 0) {
			return depth == 0 && g < 0.3 ? Material.BLACKSTONE : Material.DEEPSLATE;
		}
		boolean onBridge = c.bridge < c.wide + 0.5 && !c.gap && y > c.under - 0.5 && c.a < c.top + 1;
		if (onBridge) {
			if (depth == 0) {
				return g < 0.55 ? Material.COBBLED_DEEPSLATE : g < 0.8 ? Material.TUFF : Material.DEEPSLATE;
			}
			return strata(x, y, z, g, c);
		}
		boolean floor = y <= Math.max(c.ground, c.rubble) + 0.5 && c.a < c.top;
		if (floor && y < c.ridge - 3) {
			return floor(x, y, z, depth, g, c);
		}
		if (y >= c.ridge - 0.5 && depth == 0 && slope < 1.5) {
			// the ridge's path
			double patch = fbm(x, z, 8, 2, SEED + 61) * 0.5 + (g - 0.5) * 0.4;
			return patch < -0.22 ? Material.GRAVEL : patch > 0.3 ? Material.BLACKSTONE : g < 0.35 ? Material.TUFF : Material.COBBLED_DEEPSLATE;
		}
		if (c.kind == Kind.PITCH && y < c.floor + 3) {
			// scorched where the pitch boils
			return g < 0.5 ? Material.BLACKSTONE : Material.BASALT;
		}
		if (c.kind == Kind.BLIGHT && c.holeArc < 2.4 && c.a > c.top - 12 && wallHole(c, y) < 2.4) {
			// the flames at the back of each hole in the walls
			return Material.MAGMA;
		}
		if (c.kind == Kind.BLIGHT && depth == 0 && perlin(x / 7.0 + y / 9.0, z / 7.0 - y / 11.0, SEED + 62) > 0.3) {
			return Material.SCULK;
		}
		return strata(x, y, z, g, c);
	}

	private static Material floor(int x, int y, int z, int depth, double g, Column c) {
		if (c.rubble > c.ground && y > c.ground) {
			// the fallen bridge's rubble, fresh
			if (c.kind == Kind.BLIGHT && depth == 0) {
				// the sculk has grown over it, the stone showing only in whole patches
				return fbm(x, z, 5, 2, SEED + 65) < -0.3 ? Material.COBBLED_DEEPSLATE : Material.SCULK;
			}
			return g < 0.45 ? Material.COBBLED_DEEPSLATE : g < 0.7 ? Material.TUFF : g < 0.92 ? Material.DEEPSLATE : Material.SCULK;
		}
		boolean scree = c.ground - c.floor > 1.2;
		switch (c.kind) {
			case PITCH -> {
				if (depth == 0) {
					if (!Double.isNaN(c.pitch) && y < c.pitch) {
						// the pitch's bed: it boils over the magma
						return fbm(x, z, 6, 2, SEED + 63) > 0.3 ? Material.MAGMA : g < 0.7 ? Material.BLACKSTONE : Material.BASALT;
					}
					return g < 0.15 ? Material.MAGMA : g < 0.6 ? Material.BLACKSTONE : Material.BASALT;
				}
				return depth < 3 ? Material.BLACKSTONE : Material.BASALT;
			}
			case BLIGHT -> {
				if (c.hole > 0 && depth == 0 && y <= c.ground + 0.5) {
					// the flames at the bottom of each hole
					return c.hole > 2.2 ? Material.MAGMA : Material.DEEPSLATE;
				}
				if (depth == 0) {
					// sculk all over, the stone showing through only in whole patches (no sprinkle of single blocks)
					return fbm(x, z, 7, 2, SEED + 66) < (scree ? -0.15 : -0.35) ? Material.COBBLED_DEEPSLATE : Material.SCULK;
				}
				return depth < 2 && g < 0.3 ? Material.SCULK : Material.DEEPSLATE;
			}
			default -> {
				if (depth == 0) {
					if (scree) {
						return g < 0.4 ? Material.GRAVEL : g < 0.75 ? Material.COBBLED_DEEPSLATE : Material.TUFF;
					}
					double patch = fbm(x, z, 10, 2, SEED + 64) * 0.5 + (g - 0.5) * 0.4;
					return patch < -0.2 ? Material.GRAVEL : patch > 0.25 ? Material.TUFF : Material.COBBLED_DEEPSLATE;
				}
				return depth < 3 && scree ? Material.GRAVEL : Material.DEEPSLATE;
			}
		}
	}

	/** The rock of the walls: deepslate, its harder bands of tuff (the ledges), a rusty seam now and then. */
	private static Material strata(int x, int y, int z, double g, Column c) {
		double layer = (y + c.phase) / 5.0;
		double f = layer - Math.floor(layer);
		if (f < 0.3) {
			return g < 0.12 ? Material.COBBLED_DEEPSLATE : Material.TUFF;
		}
		int band = Math.floorMod((int) Math.floor(layer), 7);
		if (band == 3 && f > 0.75) {
			return g < 0.7 ? Material.DRIPSTONE : Material.TUFF;
		}
		if (band == 5 && f > 0.55) {
			return Material.SMOOTH_BASALT;
		}
		return g < 0.08 ? Material.COBBLED_DEEPSLATE : Material.DEEPSLATE;
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		OUTER = InfernoGeometry.outerRadius(Zone.MALEBOLGE);
		INNER = InfernoGeometry.outerRadius(Zone.WELL_OF_GIANTS);
		WIDTH = (OUTER - INNER) / InfernoGeometry.MALEBOLGE_DITCHES;
		HALF = WIDTH / 2;
		fakes = null;
	}

	static {
		rescale();
	}
}
