package net.thesmallthings.hellcraft.client.render.block;

import java.util.ArrayList;
import java.util.List;

/**
 * Which crack tile each face of a hoarded gold block shows, and turned which way (pure math, no Minecraft, so the
 * offline preview uses it too). Every edge of the world's block grid is cracked or not, by a hash of where it is, so
 * the two faces that share an edge (side by side, or round a block's corner) agree, and a crack leaving one face always
 * enters the next. Each tile has its ports at the middle of its edges ({@code tools/gen_textures.py} HOARD_TILES); a
 * face takes a tile with ports exactly where its edges are cracked, turned or mirrored to fit, picked at random among
 * those that fit.
 */
public final class HoardCrackTiles {
	private HoardCrackTiles() {
	}

	/** The tiles' names (their ports, by the canonical left, top, right, bottom), as gen_textures.py draws them. */
	public static final String[] TILES = {"none", "l", "lt", "lr", "ltr", "ltrb"};
	public static final int VARIANTS = 2;
	/** How many of the grid's edges are cracked. */
	static final double CRACKED = 0.34;
	/** How often a face with no cracked edge shows a stray hairline (variant 1 of "none"). */
	static final double HAIRLINE = 0.12;

	// edge bits: L = the face's ta = 0 edge, T = tb = 0, R = ta = 1, B = tb = 1
	static final int L = 1, T = 2, R = 4, B = 8;
	private static final int[] TILE_MASKS = {0, L, L | T, L | R, L | T | R, L | T | R | B};
	/** For every face mask, every (tile, transform) whose ports land exactly on it. */
	private static final int[][][] FITS = fits();

	/** One of the square's eight symmetries, taking a face's (ta, tb) to the tile's (u, v). */
	public static float[] uv(int transform, float ta, float tb) {
		float u = ta, v = tb;
		if ((transform & 4) != 0) {
			float s = u;
			u = v;
			v = s;
		}
		if ((transform & 1) != 0) {
			u = 1 - u;
		}
		if ((transform & 2) != 0) {
			v = 1 - v;
		}
		return new float[]{u, v};
	}

	private static int edgeOf(float u, float v) {
		if (u < 0.01f) {
			return L;
		}
		if (u > 0.99f) {
			return R;
		}
		return v < 0.01f ? T : B;
	}

	private static int[][][] fits() {
		float[][] mids = {{0, 0.5f}, {0.5f, 0}, {1, 0.5f}, {0.5f, 1}};
		int[] bits = {L, T, R, B};
		List<List<int[]>> out = new ArrayList<>();
		for (int m = 0; m < 16; m++) {
			out.add(new ArrayList<>());
		}
		for (int tile = 0; tile < TILE_MASKS.length; tile++) {
			for (int g = 0; g < 8; g++) {
				int mask = 0;
				for (int e = 0; e < 4; e++) {
					float[] p = uv(g, mids[e][0], mids[e][1]);
					if ((TILE_MASKS[tile] & edgeOf(p[0], p[1])) != 0) {
						mask |= bits[e];
					}
				}
				out.get(mask).add(new int[]{tile, g});
			}
		}
		int[][][] table = new int[16][][];
		for (int m = 0; m < 16; m++) {
			table[m] = out.get(m).toArray(new int[0][]);
		}
		return table;
	}

	private static long mix(long h) {
		h ^= h >>> 33;
		h *= 0xff51afd7ed558ccdL;
		h ^= h >>> 33;
		h *= 0xc4ceb9fe1a85ec53L;
		return h ^ (h >>> 33);
	}

	private static double hash01(long a, long b, long c, long d) {
		long h = mix(a * 0x9E3779B97F4A7C15L ^ mix(b * 0xC2B2AE3D27D4EB4FL ^ mix(c * 0x165667B19E3779F9L ^ mix(d + 0x5bd1e995L))));
		return (h >>> 11) * 0x1.0p-53;
	}

	/** Whether the grid edge starting at (x, y, z) and running one block along {@code axis} (0 x, 1 y, 2 z) is cracked. */
	static boolean cracked(int axis, int x, int y, int z) {
		return hash01(axis, x, y, z) < CRACKED;
	}

	/**
	 * The tile for one face of the block at (x, y, z): {@code axis} is the face's normal axis, {@code positive} whether it
	 * faces along it. Returns {tile, variant, transform}, or null for a face with nothing on it.
	 */
	public static int[] choose(int x, int y, int z, int axis, boolean positive) {
		int a = axis == 0 ? 1 : 0;
		int b = axis == 2 ? 1 : 2;
		int[] base = {x, y, z};
		base[axis] += positive ? 1 : 0;
		int mask = 0;
		int[] p = base.clone();
		if (cracked(b, p[0], p[1], p[2])) {
			mask |= L; // ta = 0: the edge along b at a's low side
		}
		p = base.clone();
		p[a] += 1;
		if (cracked(b, p[0], p[1], p[2])) {
			mask |= R;
		}
		p = base.clone();
		if (cracked(a, p[0], p[1], p[2])) {
			mask |= T; // tb = 0
		}
		p = base.clone();
		p[b] += 1;
		if (cracked(a, p[0], p[1], p[2])) {
			mask |= B;
		}
		double pick = hash01(x * 6 + axis * 2 + (positive ? 1 : 0), y, z, 77);
		if (mask == 0) {
			if (pick >= HAIRLINE) {
				return null;
			}
			return new int[]{0, 1, (int) (pick / HAIRLINE * 8)};
		}
		int[][] fits = FITS[mask];
		int[] fit = fits[(int) (pick * fits.length)];
		int variant = hash01(x, y * 3 + axis, z, 91) < 0.5 ? 0 : 1;
		return new int[]{fit[0], variant, fit[1]};
	}

	/** The face's two in-plane axes, in the order choose() reads them: (ta, tb). */
	public static int[] tangents(int axis) {
		return new int[]{axis == 0 ? 1 : 0, axis == 2 ? 1 : 2};
	}
}
