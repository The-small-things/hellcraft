package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * The circles' terrain toolkit (pure math, no Minecraft): gradient noise, fractal sums, domain warping and jittered
 * site grids. Every function takes its own seed, so each circle's recipe draws on patterns of its own and the same
 * block always gives the same answer, whatever generates first.
 */
public final class TerrainNoise {
	private TerrainNoise() {
	}

	private static final double[] GX = {1, -1, 1, -1, 0.7071, -0.7071, 0.7071, -0.7071};
	private static final double[] GZ = {0, 0, 1, -1, 0.7071, 0.7071, -0.7071, -0.7071};

	private static int hash(int x, int z, int seed) {
		int h = x * 0x27d4eb2d ^ z * 0x165667b1 ^ seed * 0x5bd1e995;
		h ^= h >>> 15;
		h *= 0x2c1b3c6d;
		h ^= h >>> 12;
		h *= 0x297a2d39;
		return h ^ (h >>> 15);
	}

	private static double fade(double t) {
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	private static double corner(int x, int z, int seed, double dx, double dz) {
		int g = hash(x, z, seed) & 7;
		return GX[g] * dx + GZ[g] * dz;
	}

	/** Gradient (Perlin) noise with features about one unit across, in roughly [-1, 1]. */
	public static double perlin(double x, double z, int seed) {
		int x0 = (int) Math.floor(x);
		int z0 = (int) Math.floor(z);
		double fx = x - x0;
		double fz = z - z0;
		double u = fade(fx);
		double v = fade(fz);
		double a = lerp(corner(x0, z0, seed, fx, fz), corner(x0 + 1, z0, seed, fx - 1, fz), u);
		double b = lerp(corner(x0, z0 + 1, seed, fx, fz - 1), corner(x0 + 1, z0 + 1, seed, fx - 1, fz - 1), u);
		return lerp(a, b, v) * 1.4;
	}

	/** Fractal sum of {@code octaves} gradient noises, the first {@code size} blocks across, in roughly [-1, 1]. */
	public static double fbm(double x, double z, double size, int octaves, int seed) {
		double sum = 0;
		double amp = 1;
		double norm = 0;
		double f = 1.0 / size;
		for (int i = 0; i < octaves; i++) {
			sum += amp * perlin(x * f, z * f, seed + i * 131);
			norm += amp;
			amp *= 0.5;
			f *= 2.03;
		}
		return sum / norm;
	}

	/**
	 * Ridged multifractal: sharp crests that branch, each octave weighted by the one before, so crests rise to different
	 * heights instead of all reaching the same one. 0 in the valleys, about 1 on the highest crests.
	 */
	public static double ridged(double x, double z, double size, int octaves, int seed) {
		double sum = 0;
		double weight = 1;
		double amp = 1;
		double norm = 0;
		double f = 1.0 / size;
		for (int i = 0; i < octaves; i++) {
			double n = 1 - Math.abs(perlin(x * f, z * f, seed + i * 131));
			n *= n;
			n *= weight;
			weight = clamp(n * 1.8, 0, 1);
			sum += n * amp;
			norm += amp;
			amp *= 0.5;
			f *= 2.07;
		}
		return sum / norm;
	}

	/** A uniform number in [0, 1) for a grid cell. */
	public static double cell(int x, int z, int seed) {
		return InfernoGeometry.hash01(x, z, seed);
	}

	/** A uniform number in [0, 1) for a block, for dithering one block between two. */
	public static double grain(int x, int y, int z, int seed) {
		return InfernoGeometry.hash01(x * 31 + y, z * 17 - y * 7, seed);
	}

	public static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : v > hi ? hi : v;
	}

	public static double lerp(double a, double b, double t) {
		return a + (b - a) * t;
	}

	public static double smoothstep(double lo, double hi, double v) {
		double t = clamp((v - lo) / (hi - lo), 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** A bump 1 at {@code centre}, falling smoothly to 0 at {@code half} either side. */
	public static double bump(double v, double centre, double half) {
		double t = 1 - Math.abs(v - centre) / half;
		return t <= 0 ? 0 : t * t * (3 - 2 * t);
	}
}
