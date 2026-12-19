package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.SpineLine;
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
 * Circle IX, Treachery: Cocytus, the lake Lucifer's wings keep frozen, and Judecca at its heart. Pure math (no
 * Minecraft), like {@link GreedTerrain}, so the offline preview and the game agree block for block.
 *
 * <p>The ice creeps inward toward the pit, and that shapes it:
 * <ul>
 * <li>it steps down ring by ring (Caina, Antenora, Ptolomea, Judecca) in broken ice cliffs with wandering edges, softened
 * into slopes here and there and at the twelve ways down, so it can be walked;</li>
 * <li>above every step it cracks: crevasses run along the step in rows, lens-shaped, up to 16 deep, each with an ice shelf
 * overhanging it from the upper side and the wall undercut below (Antenora is the crevasse field);</li>
 * <li>below every step it has broken into seracs, leaning towers of blue ice fallen from the cliff;</li>
 * <li>where the lake's plates press together it has buckled into pressure ridges: a rubble bank crested with leaning
 * slabs (overhangs both ways), broken into lengths, thick in Caina and thinning toward the middle;</li>
 * <li>Lucifer's wind combs the snow into drifts that run out from the pit;</li>
 * <li>Judecca is still: glassy blue ice cracked into plates, with great shards heaved up round the pit when he fell,
 * leaning outward.</li>
 * </ul>
 * Lucifer's pit, the Spines, the Rests, the lairs and the secret ways keep their level ground.
 */
public final class TreacheryTerrain {
	private TreacheryTerrain() {
	}

	private static double OUTER;
	/** The recipe fades out this close to the cliff from the Well of Giants (its ways down and Antaeus's landing). */
	private static final double EDGE_FADE = 60.0;
	private static final double BLEND = 16.0;
	/** Air never opens below this: Minecraft floods open air under y = -54 with lava. */
	private static final double LOWEST_AIR = -52;

	/** Where the ice steps down: Caina to Antenora, Antenora to Ptolomea, Ptolomea to Judecca. */
	private static double[] STEPS;
	/** Each ring's ice above the funnel's own floor (Caina first, Judecca last). */
	private static final double[] LEVELS = {9, 5, 1.5, 0};
	private static final int STEP_SEED = 5001;

	// pressure ridges
	private static final double RIDGE_CELL = 120.0;
	private static final double[] RIDGE_CHANCE = {0.7, 0.4, 0.25, 0.0};
	private static final double[] RIDGE_SCALE = {1.0, 0.8, 0.65, 0.0};
	private static final double SLAB = 4.5;
	private static final int RIDGE_SEED = 5101;

	// crevasses, in rows above each step
	private static final int[] CREVASSE_ROWS = {3, 6, 3};
	private static final double CREVASSE_FIRST = 16.0;
	private static final double CREVASSE_ROW = 15.0;
	private static final double CREVASSE_SEG = 46.0;
	private static final double LIP = 3.0;
	private static final int CREVASSE_SEED = 5201;

	// seracs under each step
	private static final double SERAC_CELL = 8.0;
	private static final int SERAC_SEED = 5301;

	// Judecca's shards
	private static final double SHARD_CELL = 56.0;
	private static final int SHARD_SEED = 5401;

	/** What the ice is made of; the game maps these to blocks. */
	public enum Material {
		PACKED_ICE, BLUE_ICE, ICE, SNOW_BLOCK
	}

	/** True where this recipe shapes the ground. */
	public static boolean inside(double x, double z) {
		if (!Recipes.on()) {
			return false;
		}
		Zone zone = InfernoGeometry.zoneAt(x, z);
		return zone == Zone.COCYTUS || zone == Zone.JUDECCA;
	}

	/** How far the recipe takes over from the old terrain: 0 outside Treachery, 1 once {@link #BLEND} in from the cliff. */
	public static double blend(double x, double z) {
		if (!inside(x, z)) {
			return 0;
		}
		return smoothstep(0, BLEND, OUTER - InfernoGeometry.effectiveRadius(x, z));
	}

	private static final ColumnCache<Column> CACHE = new ColumnCache<>(TreacheryTerrain::column);

	/** {@link #column} for a block column, remembered per thread. */
	public static Column cached(int x, int z) {
		return CACHE.get(x, z);
	}

	/** The surface's steepness at a column: blocks of rise per block, from its four neighbours. */
	public static double slope(int x, int z) {
		double dx = cached(x + 1, z).height - cached(x - 1, z).height;
		double dz = cached(x, z + 1).height - cached(x, z - 1).height;
		return Math.max(Math.abs(dx), Math.abs(dz)) / 2;
	}

	/**
	 * True where the ice is open and level enough to build on: no ridge, serac, shard, crevasse or ice cliff within a few
	 * blocks (the braziers and the small lidded crevasses keep to it).
	 */
	public static boolean openIce(int x, int z) {
		for (int dx = -3; dx <= 3; dx += 3) {
			for (int dz = -3; dz <= 3; dz += 3) {
				Column c = cached(x + dx, z + dz);
				if (c.w > 0 && (c.rough || slope(x + dx, z + dz) > 0.8)) {
					return false;
				}
			}
		}
		return true;
	}

	/** 0 at the cliff and wherever the ground must stay level (the pit, the Spines, the Rests, ...), 1 elsewhere. */
	static double weight(double x, double z, double re, double r) {
		double w = smoothstep(0, EDGE_FADE, OUTER - re) * smoothstep(InfernoGeometry.PIT_RADIUS + 30, InfernoGeometry.PIT_RADIUS + 70, r);
		if (w <= 0) {
			return 0;
		}
		w *= smoothstep(8, 22, SpineLine.sideways(x, z, SpineLine.END - 4, SpineLine.START + 10));
		ShrineSites.Site rest = ShrineSites.nearest(x, z);
		if (rest != null) {
			double d = Math.hypot(rest.x() - x, rest.z() - z);
			w *= smoothstep(30, 55, d);
		}
		return w <= 0 ? 0 : w * (1.0 - InfernoGeometry.levelling(x, z));
	}

	/** How far out step i's edge lies at a column: wandering in lobes, ragged block by block. */
	private static double stepEdge(int i, double x, double z) {
		return STEPS[i] + 26 * fbm(x, z, 210, 3, STEP_SEED + i) + 2.5 * fbm(x, z, 11, 2, STEP_SEED + 10 + i);
	}

	/** 1 where step i is a slope to walk down (a slow pattern, and the twelve ways down), 0 where it is a cliff. */
	private static double ramp(int i, double x, double z, double re) {
		double r = smoothstep(0.3, 0.55, fbm(x, z, 260, 2, STEP_SEED + 20 + i));
		double theta = Math.atan2(z, x);
		for (int k = 0; k < 12; k++) {
			double arc = Math.abs(Math.IEEEremainder(theta - InfernoGeometry.wayDownAngle(k), Math.PI * 2)) * re;
			r = Math.max(r, smoothstep(40, 16, arc));
		}
		return r;
	}

	public static final class Column {
		public double base;
		public double height;
		/** How far the recipe shapes this column (see {@link #weight}). */
		public double w;
		/** 0 Caina, 1 Antenora, 2 Ptolomea, 3 Judecca. */
		public int ring;
		/** The column's distance outside each step's edge (negative: below the step). */
		final double[] u = new double[3];
		final double[] ramp = new double[3];
		/** The drifts, about 0 in the troughs and 1 on the crests. */
		double drift;
		/** True near anything that isn't open ice. */
		boolean rough;
		/** The lake's surface here before any ridge's rubble. */
		double ground;

		// the pressure ridge, if any: across (signed) and along its line, its height and which line it is
		double ridgeE, ridgeS, ridgeH, ridgeBase;
		long ridgeKey;

		// the crevasse, if any
		boolean crevasse;
		double crevAcross, crevHalf, crevDepth, crevShelf;

		// seracs whose footprint may reach this column: {x, z, cos, sin, half x, half z, top, lean x, lean z} each
		double[][] seracs;
		int seracCount;

		// a shard whose footprint may reach this column: {x, z, out x, out z, sin lean, cos lean, half width, half thickness, length, root y}
		double[] shard;

		/** Judecca's cracks: distance to the nearest crack between its plates. */
		double crack = 99;
	}

	/** The column's shape: its height, and every 3D piece that may stand in it. */
	public static Column column(double x, double z) {
		Column c = new Column();
		double base = InfernoGeometry.baseHeight(x, z);
		double re = InfernoGeometry.effectiveRadius(x, z);
		double r = Math.sqrt(x * x + z * z);
		c.base = base;
		c.height = base;
		c.w = weight(x, z, re, r);
		c.ring = 0;
		for (int i = 0; i < 3; i++) {
			c.u[i] = re - stepEdge(i, x, z);
			if (c.u[i] < 0) {
				c.ring = i + 1;
			}
		}
		c.drift = drift(x, z, r);
		if (c.w <= 0) {
			return c;
		}
		double lift = LEVELS[3];
		for (int i = 0; i < 3; i++) {
			c.ramp[i] = Math.abs(c.u[i]) < 120 ? ramp(i, x, z, re) : 0;
			double face = lerp(2.5, 18, c.ramp[i]);
			lift += (LEVELS[i] - LEVELS[i + 1]) * smoothstep(-face, face, c.u[i]);
			if (Math.abs(c.u[i]) < 4 && c.ramp[i] < 0.5) {
				c.rough = true;
			}
		}
		double[] driftAmp = {0.9, 0.8, 0.5, 0.2};
		c.ground = base + c.w * (lift + driftAmp[c.ring] * (c.drift - 0.35));
		double rubble = ridge(x, z, c);
		c.height = c.ground + c.w * rubble;
		crevasse(x, z, re, c);
		seracs(x, z, c);
		if (c.ring == 3 || c.u[2] < 30) {
			shards(x, z, c);
			// Judecca's plates of ice, each heaved a little and tilted its own way, cracks between them
			double[] plate = plates(x, z);
			c.crack = plate[0];
			double judecca = smoothstep(10, -10, c.u[2]);
			c.height += c.w * judecca * plate[1];
			c.ground += c.w * judecca * plate[1];
		}
		return c;
	}

	// ------------------------------------------------------------------ drifts

	/**
	 * Snow combed by Lucifer's wind into drifts that run out from the pit: ridged noise stretched along the radius. Worked
	 * in two polar frames whose seams lie on opposite sides, cross-faded, so no seam shows.
	 */
	private static double drift(double x, double z, double r) {
		// arc measured at a fixed radius, so moving straight out from the pit never moves along the arc
		double theta = Math.atan2(z, x);
		double a = streaks(r, theta * DRIFT_ARC);
		double back = Math.atan2(-z, -x);
		double b = streaks(r, back * DRIFT_ARC + 7777);
		double k = smoothstep(-0.4, 0.4, x / Math.max(r, 1));
		return lerp(b, a, k);
	}

	private static final double DRIFT_ARC = 600;

	private static double streaks(double radial, double arc) {
		return ridged(radial * 0.3 + 9 * perlin(arc / 40, radial / 40, 5021), arc, 14, 2, 5022);
	}

	// ------------------------------------------------------------------ pressure ridges

	/**
	 * The pressure ridge this column lies on, if any (a line between two of the lake's plates: the edges of warped
	 * Voronoi cells). Fills the column's ridge fields and returns the rubble bank's height here.
	 */
	private static double ridge(double x, double z, Column c) {
		double chance = RIDGE_CHANCE[c.ring];
		if (chance <= 0) {
			return 0;
		}
		double wx = x + 28 * fbm(x, z, 150, 2, RIDGE_SEED + 1);
		double wz = z + 28 * fbm(x, z, 150, 2, RIDGE_SEED + 2);
		int ci = (int) Math.floor(wx / RIDGE_CELL);
		int cj = (int) Math.floor(wz / RIDGE_CELL);
		double d1 = Double.MAX_VALUE, d2 = Double.MAX_VALUE;
		double p1x = 0, p1z = 0, p2x = 0, p2z = 0;
		long id1 = 0, id2 = 0;
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double px = (i + 0.15 + 0.7 * cell(i, j, RIDGE_SEED + 3)) * RIDGE_CELL;
				double pz = (j + 0.15 + 0.7 * cell(i, j, RIDGE_SEED + 4)) * RIDGE_CELL;
				double d = (px - wx) * (px - wx) + (pz - wz) * (pz - wz);
				long id = ((long) i << 32) ^ (j & 0xffffffffL);
				if (d < d1) {
					d2 = d1;
					p2x = p1x;
					p2z = p1z;
					id2 = id1;
					d1 = d;
					p1x = px;
					p1z = pz;
					id1 = id;
				} else if (d < d2) {
					d2 = d;
					p2x = px;
					p2z = pz;
					id2 = id;
				}
			}
		}
		// the line between the two plates, seen the same way from both sides
		boolean swap = id1 > id2;
		double ax = swap ? p2x : p1x, az = swap ? p2z : p1z, bx = swap ? p1x : p2x, bz = swap ? p1z : p2z;
		double len = Math.hypot(bx - ax, bz - az);
		double nx = (bx - ax) / len, nz = (bz - az) / len;
		double mx = (ax + bx) / 2, mz = (az + bz) / 2;
		double e = (wx - mx) * nx + (wz - mz) * nz;
		double s = -(wx - mx) * nz + (wz - mz) * nx;
		long key = (swap ? id2 : id1) * 31 + (swap ? id1 : id2);
		int ka = (int) key, kb = (int) (key >>> 32);
		if (cell(ka, kb, RIDGE_SEED + 5) >= chance) {
			return 0;
		}
		double h = (5 + 7 * cell(ka, kb, RIDGE_SEED + 6)) * RIDGE_SCALE[c.ring];
		// broken into lengths, gaps between them to walk through
		h *= smoothstep(-0.15, 0.35, perlin(s / 70, (ka & 1023) * 1.7 + (kb & 1023) * 0.37, RIDGE_SEED + 7));
		if (h < 1) {
			return 0;
		}
		double wbase = 0.9 * h + 2;
		if (Math.abs(e) > wbase + 14) {
			return 0;
		}
		c.ridgeE = e;
		c.ridgeS = s;
		c.ridgeH = h;
		c.ridgeBase = wbase;
		c.ridgeKey = key;
		if (Math.abs(e) < wbase + 2) {
			c.rough = true;
		}
		double t = Math.max(0, 1 - Math.abs(e) / wbase);
		return 0.45 * h * Math.pow(t, 1.3);
	}

	/** Which slab of the ridge (by its hash) stands at y here, or -1: leaning slabs crest the rubble, broken every few blocks. */
	private static int slab(Column c, double y) {
		if (c.ridgeH <= 0) {
			return -1;
		}
		int k = (int) Math.floor(c.ridgeS / SLAB);
		int ka = (int) (c.ridgeKey * 7 + k), kb = (int) (c.ridgeKey >>> 29);
		if (cell(ka, kb, RIDGE_SEED + 10) > 0.9) {
			return -1;
		}
		double tilt = Math.toRadians((cell(ka, kb, RIDGE_SEED + 11) - 0.5) * 110);
		double e0 = (cell(ka, kb, RIDGE_SEED + 12) - 0.5) * 3;
		double length = c.ridgeH * (0.6 + 0.6 * cell(ka, kb, RIDGE_SEED + 13)) + 3;
		double half = 1.0 + 0.8 * cell(ka, kb, RIDGE_SEED + 14);
		double de = c.ridgeE - e0;
		double dy = y - (c.ground - 3);
		double along = de * Math.sin(tilt) + dy * Math.cos(tilt);
		double across = de * Math.cos(tilt) - dy * Math.sin(tilt);
		if (along < 0 || along > length || Math.abs(across) > half) {
			return -1;
		}
		return (int) (cell(ka, kb, RIDGE_SEED + 15) * 100);
	}

	// ------------------------------------------------------------------ crevasses

	private static void crevasse(double x, double z, double re, Column c) {
		double theta = Math.atan2(z, x) + Math.PI;
		for (int i = 0; i < 3; i++) {
			int rows = CREVASSE_ROWS[i];
			double ui = c.u[i];
			if (ui < CREVASSE_FIRST - 8 || ui > CREVASSE_FIRST + CREVASSE_ROW * (rows - 1) + 10 || c.ramp[i] > 0.3) {
				continue;
			}
			int k = (int) clamp(Math.round((ui - CREVASSE_FIRST) / CREVASSE_ROW), 0, rows - 1);
			// segments that tile the whole circle, staggered row to row
			double circ = Math.PI * 2 * STEPS[i];
			int count = (int) Math.round(circ / CREVASSE_SEG);
			double seg = circ / count;
			double arc = (theta * STEPS[i] + k * 17.3) % circ;
			int n = (int) Math.floor(arc / seg);
			double frac = arc / seg - n;
			int ka = i * 16 + k;
			if (cell(ka, n, CREVASSE_SEED) > 0.62) {
				continue;
			}
			double taper = Math.sin(Math.PI * frac);
			if (taper < 0.15) {
				continue;
			}
			double centre = CREVASSE_FIRST + CREVASSE_ROW * k + (cell(ka, n, CREVASSE_SEED + 1) - 0.5) * 6
					+ 3 * perlin(arc / 30, ka * 3.1, CREVASSE_SEED + 2);
			double across = ui - centre;
			double half = (1.5 + 2.5 * cell(ka, n, CREVASSE_SEED + 3)) * Math.sqrt(taper) * c.w;
			if (half < 0.8) {
				continue;
			}
			double shelf = Math.min(half * 0.75, 1 + 1.6 * cell(ka, n, CREVASSE_SEED + 4));
			if (Math.abs(across) < half + 4) {
				c.rough = true;
			}
			if (Math.abs(across) < half + shelf + 1) {
				c.crevasse = true;
				c.crevAcross = across;
				c.crevHalf = half;
				c.crevShelf = shelf;
				c.crevDepth = (8 + 8 * cell(ka, n, CREVASSE_SEED + 5)) * Math.pow(taper, 0.7);
				return;
			}
		}
	}

	/** True where the crevasse is open at y: narrowing to its floor, a shelf overhanging from the upper side, undercut below. */
	private static boolean crevasseAir(Column c, double y) {
		if (!c.crevasse) {
			return false;
		}
		double top = c.height;
		double dd = top - y;
		if (dd < -0.5 || y <= Math.max(top - c.crevDepth, LOWEST_AIR)) {
			return false;
		}
		double narrowing = 1 - 0.85 * Math.pow(Math.max(0, dd) / c.crevDepth, 2);
		double lo = -c.crevHalf * narrowing;
		double hi = dd < LIP ? c.crevHalf - c.crevShelf : c.crevHalf * narrowing + (dd < c.crevDepth * 0.6 ? c.crevShelf * 0.7 : 0);
		return c.crevAcross > lo && c.crevAcross < hi;
	}

	// ------------------------------------------------------------------ seracs

	private static void seracs(double x, double z, Column c) {
		int step = -1;
		for (int i = 0; i < 3; i++) {
			if (c.u[i] > -26 && c.u[i] < 8 && c.ramp[i] < 0.5) {
				step = i;
			}
		}
		if (step < 0) {
			return;
		}
		int ci = (int) Math.floor(x / SERAC_CELL);
		int cj = (int) Math.floor(z / SERAC_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				if (cell(i, j, SERAC_SEED) > 0.7) {
					continue;
				}
				double sx = (i + 0.25 + 0.5 * cell(i, j, SERAC_SEED + 1)) * SERAC_CELL;
				double sz = (j + 0.25 + 0.5 * cell(i, j, SERAC_SEED + 2)) * SERAC_CELL;
				double sre = InfernoGeometry.effectiveRadius(sx, sz);
				double us = sre - stepEdge(step, sx, sz);
				if (us < -15 || us > 0.5 || ramp(step, sx, sz, sre) > 0.3) {
					continue;
				}
				double ws = weight(sx, sz, sre, Math.hypot(sx, sz));
				if (ws < 0.6) {
					continue;
				}
				double yaw = cell(i, j, SERAC_SEED + 3) * Math.PI;
				double hx = 1.5 + 1.6 * cell(i, j, SERAC_SEED + 4);
				double hz = 1.5 + 1.6 * cell(i, j, SERAC_SEED + 5);
				double top = InfernoGeometry.baseHeight(sx, sz) + ws * (LEVELS[step] + 1 + 5 * cell(i, j, SERAC_SEED + 6));
				double leanAt = cell(i, j, SERAC_SEED + 7) * Math.PI * 2;
				double lean = 0.35 * cell(i, j, SERAC_SEED + 8);
				double reach = Math.max(hx, hz) * 1.5 + lean * 12;
				if (Math.abs(x - sx) > reach || Math.abs(z - sz) > reach) {
					continue;
				}
				if (c.seracs == null) {
					c.seracs = new double[9][];
				}
				c.seracs[c.seracCount++] = new double[]{sx, sz, Math.cos(yaw), Math.sin(yaw), hx, hz, top,
						lean * Math.cos(leanAt), lean * Math.sin(leanAt)};
				c.rough = true;
			}
		}
	}

	/** The serac standing at (x, y, z), or -1. Each leans as it rises, so its far side overhangs. */
	private static int serac(Column c, double x, double y, double z) {
		for (int n = 0; n < c.seracCount; n++) {
			double[] s = c.seracs[n];
			double up = y - (s[6] - 12);
			if (y > s[6]) {
				continue;
			}
			double dx = x + 0.5 - s[0] - s[7] * up;
			double dz = z + 0.5 - s[1] - s[8] * up;
			double a = dx * s[2] + dz * s[3];
			double b = -dx * s[3] + dz * s[2];
			// the top broken off at a slant
			double slant = (a / s[4]) * 0.8;
			if (Math.abs(a) <= s[4] && Math.abs(b) <= s[5] && y <= s[6] + slant) {
				return n;
			}
		}
		return -1;
	}

	// ------------------------------------------------------------------ Judecca's shards

	private static void shards(double x, double z, Column c) {
		int ci = (int) Math.floor(x / SHARD_CELL);
		int cj = (int) Math.floor(z / SHARD_CELL);
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				if (cell(i, j, SHARD_SEED) > 0.7) {
					continue;
				}
				double sx = (i + 0.2 + 0.6 * cell(i, j, SHARD_SEED + 1)) * SHARD_CELL;
				double sz = (j + 0.2 + 0.6 * cell(i, j, SHARD_SEED + 2)) * SHARD_CELL;
				double sr = Math.hypot(sx, sz);
				if (sr < InfernoGeometry.PIT_RADIUS + 50 || sr > STEPS[2] - 20) {
					continue;
				}
				double length = 14 + 12 * cell(i, j, SHARD_SEED + 3);
				double reach = length + 8;
				if (Math.abs(x - sx) > reach || Math.abs(z - sz) > reach) {
					continue;
				}
				if (weight(sx, sz, InfernoGeometry.effectiveRadius(sx, sz), sr) < 0.8
						|| SpineLine.sideways(sx, sz, SpineLine.END - 4, SpineLine.START) < 34) {
					continue;
				}
				// leaning outward, away from where he fell
				double yaw = Math.atan2(sz, sx) + (cell(i, j, SHARD_SEED + 4) - 0.5) * 0.8;
				double lean = Math.toRadians(25 + 30 * cell(i, j, SHARD_SEED + 5));
				double half = 4 + 4 * cell(i, j, SHARD_SEED + 6);
				double thick = 1.3 + 0.8 * cell(i, j, SHARD_SEED + 7);
				double root = InfernoGeometry.baseHeight(sx, sz) - 4;
				c.shard = new double[]{sx, sz, Math.cos(yaw), Math.sin(yaw), Math.sin(lean), Math.cos(lean), half, thick, length, root};
				double dx = x - sx, dz = z - sz;
				double a = dx * c.shard[2] + dz * c.shard[3];
				double b = -dx * c.shard[3] + dz * c.shard[2];
				if (a > -thick - 3 && a < length * c.shard[4] + thick + 3 && Math.abs(b) < half + 3) {
					c.rough = true;
				}
				return;
			}
		}
	}

	/** How far along the shard (0 root, 1 tip) the block at (x, y, z) lies, or -1 off it. Narrowing to a broken tip. */
	private static double shard(Column c, double x, double y, double z) {
		double[] s = c.shard;
		if (s == null) {
			return -1;
		}
		double dx = x + 0.5 - s[0], dz = z + 0.5 - s[1];
		double a = dx * s[2] + dz * s[3];
		double b = -dx * s[3] + dz * s[2];
		double dy = y - s[9];
		double along = a * s[4] + dy * s[5];
		double across = a * s[5] - dy * s[4];
		if (along < 0) {
			return -1;
		}
		double t = along / s[8];
		double tip = 1 - 0.18 * Math.abs(Math.sin(b * 1.7 + s[0]));
		if (t > tip || Math.abs(b) > s[6] * (1 - 0.4 * t) || Math.abs(across) > s[7] * (1 - 0.35 * t)) {
			return -1;
		}
		return t;
	}

	/**
	 * Judecca's plates of ice (warped Voronoi cells 23 blocks across): {distance to the nearest crack between them, how
	 * far this plate is heaved up here (tilted, so one edge stands proud of its neighbour)}.
	 */
	private static double[] plates(double x, double z) {
		double wx = x + 6 * fbm(x, z, 40, 2, 5451);
		double wz = z + 6 * fbm(x, z, 40, 2, 5452);
		int ci = (int) Math.floor(wx / 23), cj = (int) Math.floor(wz / 23);
		double d1 = Double.MAX_VALUE, d2 = Double.MAX_VALUE;
		int bi = 0, bj = 0;
		double bx = 0, bz = 0;
		for (int i = ci - 1; i <= ci + 1; i++) {
			for (int j = cj - 1; j <= cj + 1; j++) {
				double px = (i + cell(i, j, 5453)) * 23, pz = (j + cell(i, j, 5454)) * 23;
				double d = Math.hypot(px - wx, pz - wz);
				if (d < d1) {
					d2 = d1;
					d1 = d;
					bi = i;
					bj = j;
					bx = px;
					bz = pz;
				} else if (d < d2) {
					d2 = d;
				}
			}
		}
		double tiltAt = cell(bi, bj, 5455) * Math.PI * 2;
		double tilt = 0.09 * cell(bi, bj, 5456);
		double lift = (cell(bi, bj, 5457) - 0.4) * 1.6 + tilt * ((wx - bx) * Math.cos(tiltAt) + (wz - bz) * Math.sin(tiltAt));
		return new double[]{(d2 - d1) / 2, lift};
	}

	// ------------------------------------------------------------------ density

	/** Solid or air for one block: positive solid, negative air, about the distance in blocks to the surface. */
	public static double density(double x, double y, double z, Column c) {
		double d = c.height - y;
		if (c.w <= 0) {
			return d;
		}
		if (crevasseAir(c, y)) {
			return -1;
		}
		if (d > 0) {
			return d;
		}
		if (slab(c, y) >= 0 || c.seracCount > 0 && serac(c, x, y, z) >= 0 || shard(c, x, y, z) >= 0) {
			return 1;
		}
		return d;
	}

	// ------------------------------------------------------------------ blocks

	/**
	 * The block at a solid position. {@code depth} is how many solid blocks lie above it (0 = the surface),
	 * {@code slope} the steepness of the surface around it (blocks of rise per block).
	 */
	public static Material material(int x, int y, int z, int depth, double slope, Column c) {
		double g = grain(x, y, z, 5501);
		if (y > c.height - 0.5) {
			// a piece standing above the lake: a ridge's slab, a serac, a shard
			int slab = slab(c, y);
			if (slab >= 0) {
				return depth == 0 && g < 0.4 ? Material.SNOW_BLOCK : slab < 35 ? Material.BLUE_ICE : slab < 80 ? Material.PACKED_ICE : Material.ICE;
			}
			if (c.seracCount > 0 && serac(c, x, y, z) >= 0) {
				return depth == 0 ? Material.SNOW_BLOCK : g < 0.25 ? Material.PACKED_ICE : Material.BLUE_ICE;
			}
			double t = shard(c, x, y, z);
			if (t >= 0) {
				return t > 0.72 ? Material.ICE : g < 0.12 ? Material.PACKED_ICE : Material.BLUE_ICE;
			}
		}
		if (y < c.height - 3) {
			// down in a crevasse: its floor snow, its walls the lake's layers
			if (depth == 0) {
				return g < 0.25 ? Material.PACKED_ICE : Material.SNOW_BLOCK;
			}
			return firn(x, y, z);
		}
		if (depth == 0) {
			if (slope > 1.3) {
				return firn(x, y, z);
			}
			double patch = fbm(x, z, 7, 2, 5502) * 0.35 + (g - 0.5) * 0.3;
			if (c.ring == 3) {
				// Judecca: glassy blue ice cracked into plates
				if (c.crack < 0.6 + patch) {
					return patch < 0 ? Material.PACKED_ICE : Material.ICE;
				}
				return patch > 0.28 ? Material.PACKED_ICE : Material.BLUE_ICE;
			}
			if (c.ridgeH > 0 && Math.abs(c.ridgeE) < c.ridgeBase) {
				// the rubble in chunks, a block of ice to each slab's length and a few blocks across
				int k = (int) Math.floor(c.ridgeS / SLAB);
				double chunk = cell((int) (c.ridgeKey * 7 + k), (int) Math.floor(c.ridgeE / 3), RIDGE_SEED + 20);
				return chunk < 0.3 ? Material.SNOW_BLOCK : chunk < 0.8 ? Material.PACKED_ICE : Material.BLUE_ICE;
			}
			// the drifts: snow on their crests, ice swept bare between (more glaze toward the middle)
			double snow = 0.62 - 0.12 * (2 - c.ring) * 0.5;
			if (c.drift > snow + patch * 0.5) {
				return Material.SNOW_BLOCK;
			}
			if (c.drift < 0.12 + 0.06 * c.ring + patch * 0.4) {
				return c.ring >= 2 && patch < 0 ? Material.BLUE_ICE : Material.ICE;
			}
			return Material.PACKED_ICE;
		}
		if (depth < 2 && slope < 1.3 && c.drift > 0.6) {
			return Material.SNOW_BLOCK;
		}
		return firn(x, y, z);
	}

	/** The lake's layers, gently tilted and bent, so every crevasse wall and ice cliff shows its years. */
	private static Material firn(int x, int y, int z) {
		double layer = y + 2 * fbm(x, z, 70, 2, 5601) + 0.03 * x;
		int band = Math.floorMod((int) Math.floor(layer / 2.0), 6);
		return switch (band) {
			case 1, 5 -> Material.BLUE_ICE;
			case 4 -> Material.SNOW_BLOCK;
			default -> Material.PACKED_ICE;
		};
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		OUTER = InfernoGeometry.outerRadius(Zone.COCYTUS);
		STEPS = new double[]{InfernoGeometry.scaled(320), InfernoGeometry.scaled(215), InfernoGeometry.outerRadius(Zone.JUDECCA)};
	}

	static {
		rescale();
	}
}
