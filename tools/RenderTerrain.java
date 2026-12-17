import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.terrain.DarkWoodTerrain;
import net.thesmallthings.hellcraft.world.terrain.GluttonyTerrain;
import net.thesmallthings.hellcraft.world.terrain.GreedTerrain;
import net.thesmallthings.hellcraft.world.terrain.HeresyTerrain;
import net.thesmallthings.hellcraft.world.terrain.LimboTerrain;
import net.thesmallthings.hellcraft.world.terrain.LustTerrain;
import net.thesmallthings.hellcraft.world.terrain.MalebolgeTerrain;
import net.thesmallthings.hellcraft.world.terrain.StyxTerrain;
import net.thesmallthings.hellcraft.world.terrain.TreacheryTerrain;
import net.thesmallthings.hellcraft.world.terrain.VestibuleTerrain;
import net.thesmallthings.hellcraft.world.terrain.ViolenceTerrain;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Offline preview of a circle's terrain recipe ({@code world/terrain}): a voxel render (every block, overhangs and
 * galleries included, lit by a low sun with shadows), a top-down map and a cross-section, in a few seconds and with no
 * Minecraft.
 *
 * <pre>
 * javac --release 21 -d build/tools -sourcepath src/main/java:&lt;stub with org.jetbrains.annotations.Nullable&gt; \
 *     src/main/java/net/thesmallthings/hellcraft/world/terrain/GreedTerrain.java ../../tools/RenderTerrain.java
 * java -cp build/tools RenderTerrain greed|treachery|limbo|darkwood|vestibule|styx|malebolge|lust|gluttony|heresy|violence out/ [angle degrees] [radius] [size]
 * </pre>
 */
public class RenderTerrain {
	/** A circle's recipe for the preview: C is its column type. */
	interface Recipe<C> {
		C column(double x, double z);

		double height(C c);

		double density(double x, double y, double z, C c);

		int colour(int x, int y, int z, int depth, double slope, C c);
	}

	static final Recipe<GreedTerrain.Column> GREED = new Recipe<>() {
		public GreedTerrain.Column column(double x, double z) {
			return GreedTerrain.column(x, z);
		}

		public double height(GreedTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, GreedTerrain.Column c) {
			return GreedTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, GreedTerrain.Column c) {
			if (!GreedTerrain.inside(x, z)) {
				return 0x4a4440; // another circle: not this recipe's
			}
			return switch (GreedTerrain.material(x, y, z, depth, slope, c)) {
				case HOARDED_RAW_GOLD -> 0xd9a531;
				case HOARDED_GOLD -> 0xf6d84a;
				case GILDED -> 0x6a4c2c;
				case BLACKSTONE -> 0x2f2830;
				case SMOOTH_BASALT -> 0x4a4a52;
				case BASALT -> 0x4f4f57;
				case DEEPSLATE -> 0x46464c;
				case TUFF -> 0x6c6d66;
				case GRAVEL -> 0x837d7a;
				case SOUL_SOIL -> 0x4b3a2e;
				case GOLD_ORE -> 0x8a7a50;
			};
		}
	};

	static final Recipe<TreacheryTerrain.Column> TREACHERY = new Recipe<>() {
		public TreacheryTerrain.Column column(double x, double z) {
			return TreacheryTerrain.column(x, z);
		}

		public double height(TreacheryTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, TreacheryTerrain.Column c) {
			return TreacheryTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, TreacheryTerrain.Column c) {
			if (!TreacheryTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (TreacheryTerrain.material(x, y, z, depth, slope, c)) {
				case PACKED_ICE -> 0x8db4e8;
				case BLUE_ICE -> 0x74a8f4;
				case ICE -> 0x9ec0f6;
				case SNOW_BLOCK -> 0xf0f6f8;
			};
		}
	};

	static final Recipe<LustTerrain.Column> LUST = new Recipe<>() {
		public LustTerrain.Column column(double x, double z) {
			return LustTerrain.column(x, z);
		}

		public double height(LustTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, LustTerrain.Column c) {
			return LustTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, LustTerrain.Column c) {
			if (!LustTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (LustTerrain.material(x, y, z, depth, slope, c)) {
				case TUFF -> 0x6c6d66;
				case CALCITE -> 0xdcdcd8;
				case DEEPSLATE -> 0x46464c;
				case AMETHYST -> 0x8a62c8;
				case CRYING_OBSIDIAN -> 0x2a0e48;
				case GRAVEL -> 0x837d7a;
				case SMOOTH_BASALT -> 0x4a4a52;
			};
		}
	};

	static final Recipe<GluttonyTerrain.Column> GLUTTONY = new Recipe<>() {
		public GluttonyTerrain.Column column(double x, double z) {
			return GluttonyTerrain.column(x, z);
		}

		public double height(GluttonyTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, GluttonyTerrain.Column c) {
			return GluttonyTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, GluttonyTerrain.Column c) {
			if (!GluttonyTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (GluttonyTerrain.material(x, y, z, depth, slope, c)) {
				case MUD -> 0x3c3837;
				case PACKED_MUD -> 0x8e6b50;
				case ROOTS -> 0x4a3c2c;
				case COARSE_DIRT -> 0x77553b;
				case ROOTED_DIRT -> 0x90684c;
				case CLAY -> 0xa0a6b2;
				case BONE -> 0xe0dcc8;
			};
		}
	};

	static final Recipe<DarkWoodTerrain.Column> DARK_WOOD = new Recipe<>() {
		public DarkWoodTerrain.Column column(double x, double z) {
			return DarkWoodTerrain.column(x, z);
		}

		public double height(DarkWoodTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, DarkWoodTerrain.Column c) {
			return DarkWoodTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, DarkWoodTerrain.Column c) {
			if (!DarkWoodTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (DarkWoodTerrain.material(x, y, z, depth, slope, c)) {
				case GRASS -> 0x3e5a2c;
				case PODZOL -> 0x5c4024;
				case COARSE_DIRT -> 0x76553a;
				case DIRT -> 0x86603e;
				case ROOTED_DIRT -> 0x8a6448;
				case MOSS -> 0x5a7030;
				case STONE -> 0x7e7e7e;
				case ANDESITE -> 0x888889;
				case TUFF -> 0x6c6d66;
				case COBBLE -> 0x7a7a7a;
				case MOSSY_COBBLE -> 0x6e7a5e;
				case GRAVEL -> 0x837d7a;
			};
		}
	};

	static final Recipe<VestibuleTerrain.Column> VESTIBULE = new Recipe<>() {
		public VestibuleTerrain.Column column(double x, double z) {
			return VestibuleTerrain.column(x, z);
		}

		public double height(VestibuleTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, VestibuleTerrain.Column c) {
			return VestibuleTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, VestibuleTerrain.Column c) {
			if (!VestibuleTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (VestibuleTerrain.material(x, y, z, depth, slope, c)) {
				case COARSE_DIRT -> 0x76553a;
				case DIRT -> 0x86603e;
				case GRASS -> 0x7a7a60;
				case GRAVEL -> 0x837d7a;
				case TUFF -> 0x6c6d66;
				case ANDESITE -> 0x888889;
				case MUD -> 0x3c393c;
				case PACKED_MUD -> 0x8e6b50;
				case TERRACOTTA -> 0x985e43;
				case HONEYCOMB -> 0xe5941e;
			};
		}
	};

	static final Recipe<LimboTerrain.Column> LIMBO = new Recipe<>() {
		public LimboTerrain.Column column(double x, double z) {
			return LimboTerrain.column(x, z);
		}

		public double height(LimboTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, LimboTerrain.Column c) {
			return LimboTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, LimboTerrain.Column c) {
			if (!LimboTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (LimboTerrain.material(x, y, z, depth, slope, c)) {
				case GRASS -> 0x8e928a;
				case DIRT -> 0x86603e;
				case STONE -> 0x7e7e7e;
				case CALCITE -> 0xdcdcd8;
				case TUFF -> 0x6c6d66;
				case ANDESITE -> 0x888889;
				case DIORITE -> 0xbcbcbc;
				case COBBLE -> 0x7a7a7a;
				case MOSSY_COBBLE -> 0x6e7a5e;
				case GRAVEL -> 0x837d7a;
			};
		}
	};

	static final Recipe<HeresyTerrain.Column> HERESY = new Recipe<>() {
		public HeresyTerrain.Column column(double x, double z) {
			return HeresyTerrain.column(x, z);
		}

		public double height(HeresyTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, HeresyTerrain.Column c) {
			return HeresyTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, HeresyTerrain.Column c) {
			if (!HeresyTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (HeresyTerrain.material(x, y, z, depth, slope, c)) {
				case SOUL_SOIL -> 0x4b3a2e;
				case SOUL_SAND -> 0x5e4838;
				case BASALT -> 0x505058;
				case SMOOTH_BASALT -> 0x48484e;
				case BLACKSTONE -> 0x2a2428;
				case BRICKS -> 0x3a3238;
				case CRACKED_BRICKS -> 0x332c30;
				case MAGMA -> 0xa04018;
				case GILDED -> 0x7a5a20;
			};
		}
	};

	static final Recipe<ViolenceTerrain.Column> VIOLENCE = new Recipe<>() {
		public ViolenceTerrain.Column column(double x, double z) {
			return ViolenceTerrain.column(x, z);
		}

		public double height(ViolenceTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, ViolenceTerrain.Column c) {
			return ViolenceTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, ViolenceTerrain.Column c) {
			if (!ViolenceTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (ViolenceTerrain.material(x, y, z, depth, slope, c)) {
				case NETHERRACK -> 0x6e2a2a;
				case BLACKSTONE -> 0x2a2428;
				case BASALT -> 0x505058;
				case SMOOTH_BASALT -> 0x48484e;
				case MAGMA -> 0xa04018;
				case NYLIUM -> 0x8a1c1c;
				case COARSE_DIRT -> 0x77553b;
				case ROOTED_DIRT -> 0x90684c;
				case PODZOL -> 0x5c3f1c;
				case DIRT -> 0x86603e;
				case SOUL_SOIL -> 0x4b3a2e;
				case TUFF -> 0x6c6d66;
				case RED_SAND -> 0xbe6621;
				case SAND -> 0xdbcf9e;
				case RED_SANDSTONE -> 0xb5621f;
				case SMOOTH_RED_SANDSTONE -> 0xb8652a;
				case TERRACOTTA -> 0x985e43;
				case RED_TERRACOTTA -> 0x8f3d2e;
				case ORANGE_TERRACOTTA -> 0xa15325;
			};
		}
	};

	static final Recipe<StyxTerrain.Column> STYX = new Recipe<>() {
		public StyxTerrain.Column column(double x, double z) {
			return StyxTerrain.column(x, z);
		}

		public double height(StyxTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, StyxTerrain.Column c) {
			return StyxTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, StyxTerrain.Column c) {
			if (!StyxTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (StyxTerrain.material(x, y, z, depth, slope, c)) {
				case MUD -> 0x3c3837;
				case PACKED_MUD -> 0x8e6b50;
				case ROOTS -> 0x4a3c2c;
				case COARSE_DIRT -> 0x77553b;
				case ROOTED_DIRT -> 0x90684c;
				case PODZOL -> 0x4a3a1c;
				case MOSS -> 0x4a5e26;
				case SOUL_SOIL -> 0x4b3a2e;
				case SOUL_SAND -> 0x5e4838;
				case CLAY -> 0xa0a6b2;
				case BOG_OAK -> 0x3a2a18;
				case GRAVEL -> 0x837d7a;
			};
		}
	};

	static final Recipe<MalebolgeTerrain.Column> MALEBOLGE = new Recipe<>() {
		public MalebolgeTerrain.Column column(double x, double z) {
			return MalebolgeTerrain.column(x, z);
		}

		public double height(MalebolgeTerrain.Column c) {
			return c.height;
		}

		public double density(double x, double y, double z, MalebolgeTerrain.Column c) {
			return MalebolgeTerrain.density(x, y, z, c);
		}

		public int colour(int x, int y, int z, int depth, double slope, MalebolgeTerrain.Column c) {
			if (!MalebolgeTerrain.inside(x, z)) {
				return 0x46464c; // another circle: not this recipe's
			}
			return switch (MalebolgeTerrain.material(x, y, z, depth, slope, c)) {
				case DEEPSLATE -> 0x4d4d52;
				case COBBLED_DEEPSLATE -> 0x58585c;
				case TUFF -> 0x6c6d66;
				case DRIPSTONE -> 0x866b5c;
				case GRAVEL -> 0x837d7a;
				case BLACKSTONE -> 0x2a2429;
				case BASALT -> 0x50505a;
				case MAGMA -> 0x9a4a1e;
				case SCULK -> 0x0f2a33;
				case SMOOTH_BASALT -> 0x48484e;
			};
		}
	};

	static final int WATER = 0x2c4c8c;
	static final int LAVA = 0xc8401a;

	static final class Volume {
		final int n, y0, h;
		final double ox, oz;
		final int[] colour; // 0 = air
		final double[] height;

		Volume(int n, int y0, int h, double ox, double oz) {
			this.n = n;
			this.y0 = y0;
			this.h = h;
			this.ox = ox;
			this.oz = oz;
			colour = new int[n * n * h];
			height = new double[n * n];
		}

		int at(int x, int y, int z) {
			if (x < 0 || z < 0 || y < 0 || x >= n || z >= n || y >= h) {
				return 0;
			}
			return colour[(x * n + z) * h + y];
		}
	}

	/** Builds every block of a square n blocks across centred on (cx, cz). */
	static <C> Volume build(Recipe<C> r, int n, double cx, double cz) {
		@SuppressWarnings("unchecked")
		C[] cols = (C[]) new Object[n * n];
		double lo = 1e9, hi = -1e9;
		double ox = Math.floor(cx - n / 2.0), oz = Math.floor(cz - n / 2.0);
		for (int i = 0; i < n; i++) {
			for (int k = 0; k < n; k++) {
				C c = r.column(ox + i, oz + k);
				cols[i * n + k] = c;
				lo = Math.min(lo, r.height(c));
				hi = Math.max(hi, r.height(c));
			}
		}
		int y0 = Math.max(-64, (int) Math.floor(lo) - 75);
		int h = (int) Math.ceil(hi) - y0 + 24;
		Volume v = new Volume(n, y0, h, ox, oz);
		for (int i = 0; i < n; i++) {
			for (int k = 0; k < n; k++) {
				v.height[i * n + k] = r.height(cols[i * n + k]);
			}
		}
		for (int i = 0; i < n; i++) {
			for (int k = 0; k < n; k++) {
				C c = cols[i * n + k];
				double hx = v.height[Math.min(n - 1, i + 1) * n + k] - v.height[Math.max(0, i - 1) * n + k];
				double hz = v.height[i * n + Math.min(n - 1, k + 1)] - v.height[i * n + Math.max(0, k - 1)];
				double slope = Math.max(Math.abs(hx), Math.abs(hz)) / 2;
				int depth = 0;
				int x = (int) (ox + i), z = (int) (oz + k);
				InfernoGeometry.Fluid kind = InfernoGeometry.fluidAt(x, z);
				int fluid = kind == InfernoGeometry.Fluid.NONE ? Integer.MIN_VALUE : InfernoGeometry.fluidLevel(x, z) - 1;
				int fluidColour = kind == InfernoGeometry.Fluid.LAVA ? LAVA : WATER;
				double pitch = MalebolgeTerrain.pitchLevel(x, z);
				if (!Double.isNaN(pitch)) {
					fluid = (int) Math.floor(pitch);
					fluidColour = 0x141012;
				}
				double fissure = HeresyTerrain.fissureFloor(x, z);
				if (!Double.isNaN(fissure)) {
					fluid = (int) Math.floor(fissure) + HeresyTerrain.FISSURE_LAVA;
					fluidColour = LAVA;
				}
				for (int y = h - 1; y >= 0; y--) {
					int wy = y0 + y;
					boolean solid = r.density(x, wy, z, c) > 0;
					int idx = (i * n + k) * h + y;
					if (solid) {
						v.colour[idx] = r.colour(x, wy, z, depth, depth == 0 ? slope : 0, c) | 0xff000000;
						depth++;
					} else {
						v.colour[idx] = wy <= fluid ? fluidColour | 0xfe000000 : 0;
						depth = 0;
					}
				}
			}
		}
		return v;
	}

	static int shade(int rgb, double k) {
		int r = (int) Math.min(255, Math.max(0, ((rgb >> 16) & 255) * k));
		int g = (int) Math.min(255, Math.max(0, ((rgb >> 8) & 255) * k));
		int b = (int) Math.min(255, Math.max(0, (rgb & 255) * k));
		return (r << 16) | (g << 8) | b;
	}

	/** First solid block along a ray (grid DDA); returns {colour, face axis 0/1/2, sign} or null. */
	static int[] march(Volume v, double px, double py, double pz, double dx, double dy, double dz, int maxSteps, boolean shadow) {
		int x = (int) Math.floor(px), y = (int) Math.floor(py), z = (int) Math.floor(pz);
		int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		double tx = dx != 0 ? ((sx > 0 ? x + 1 - px : px - x) / Math.abs(dx)) : 1e30;
		double ty = dy != 0 ? ((sy > 0 ? y + 1 - py : py - y) / Math.abs(dy)) : 1e30;
		double tz = dz != 0 ? ((sz > 0 ? z + 1 - pz : pz - z) / Math.abs(dz)) : 1e30;
		double ddx = dx != 0 ? 1 / Math.abs(dx) : 1e30, ddy = dy != 0 ? 1 / Math.abs(dy) : 1e30, ddz = dz != 0 ? 1 / Math.abs(dz) : 1e30;
		int axis = 1;
		for (int s = 0; s < maxSteps; s++) {
			int c = v.at(x, y, z);
			if (c != 0 && !(shadow && (c >>> 24) == 0xfe)) {
				return new int[]{c, axis, axis == 0 ? -sx : axis == 1 ? -sy : -sz};
			}
			if (tx < ty && tx < tz) {
				x += sx;
				tx += ddx;
				axis = 0;
			} else if (ty < tz) {
				y += sy;
				ty += ddy;
				axis = 1;
			} else {
				z += sz;
				tz += ddz;
				axis = 2;
			}
			if (y >= v.h && dy > 0) {
				return null;
			}
			if (y < -1 || x < -2 || z < -2 || x > v.n + 1 || z > v.n + 1) {
				if (shadow || s > 10) {
					return null;
				}
			}
		}
		return null;
	}

	/** Orthographic voxel render from azimuth {@code az} and elevation {@code el} (degrees), sun from the west-northwest. */
	static void voxels(Volume v, File file, int w, int hgt, double az, double el, double zoom) throws Exception {
		BufferedImage img = new BufferedImage(w, hgt, BufferedImage.TYPE_INT_RGB);
		double a = Math.toRadians(az), e = Math.toRadians(el);
		double dx = Math.cos(e) * Math.cos(a), dz = Math.cos(e) * Math.sin(a), dy = -Math.sin(e);
		double rx = -Math.sin(a), rz = Math.cos(a);
		double ux = -dy * Math.cos(a), uy = Math.cos(e), uz = -dy * Math.sin(a);
		double sun = Math.toRadians(200), sunEl = Math.toRadians(32);
		double lx = Math.cos(sunEl) * Math.cos(sun), ly = Math.sin(sunEl), lz = Math.cos(sunEl) * Math.sin(sun);
		double mean = 0;
		for (double hh : v.height) {
			mean += hh;
		}
		double cx = v.n / 2.0, cy = mean / v.height.length - v.y0 + 4, cz = v.n / 2.0;
		double far = v.n * 2.0;
		for (int py = 0; py < hgt; py++) {
			for (int px = 0; px < w; px++) {
				double u = (px - w / 2.0) / zoom, vv = (hgt / 2.0 - py) / zoom;
				double ox = cx + rx * u + ux * vv - dx * far, oy = cy + uy * vv - dy * far, oz = cz + rz * u + uz * vv - dz * far;
				// step the origin to the top of the volume so the march starts close
				double t0 = Math.max(0, (oy - v.h) / -dy);
				ox += dx * t0;
				oy += dy * t0;
				oz += dz * t0;
				int[] hit = march(v, ox, oy, oz, dx, dy, dz, 4000, false);
				int col = 0x18101a;
				if (hit != null) {
					// recover the hit point to cast a shadow ray from the face
					double k = hit[1] == 1 ? (hit[2] > 0 ? 1.0 : 0.62) : hit[1] == 0 ? (hit[2] > 0 ? 0.8 : 0.7) : (hit[2] > 0 ? 0.85 : 0.66);
					double[] p = point(v, ox, oy, oz, dx, dy, dz);
					if (p != null) {
						double nx = hit[1] == 0 ? hit[2] : 0, ny = hit[1] == 1 ? hit[2] : 0, nz = hit[1] == 2 ? hit[2] : 0;
						double lit = nx * lx + ny * ly + nz * lz;
						boolean shadowed = lit <= 0 || march(v, p[0] + nx * 0.01 + lx * 0.02, p[1] + ny * 0.01 + ly * 0.02, p[2] + nz * 0.01 + lz * 0.02, lx, ly, lz, 600, true) != null;
						k *= shadowed ? 0.55 : 0.75 + 0.45 * lit;
					}
					col = shade(hit[0] & 0xffffff, k);
				}
				img.setRGB(px, py, col);
			}
		}
		ImageIO.write(img, "png", file);
	}

	/** The exact point where a ray first enters a solid block. */
	static double[] point(Volume v, double px, double py, double pz, double dx, double dy, double dz) {
		double t = 0;
		int x = (int) Math.floor(px), y = (int) Math.floor(py), z = (int) Math.floor(pz);
		int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		double tx = dx != 0 ? ((sx > 0 ? x + 1 - px : px - x) / Math.abs(dx)) : 1e30;
		double ty = dy != 0 ? ((sy > 0 ? y + 1 - py : py - y) / Math.abs(dy)) : 1e30;
		double tz = dz != 0 ? ((sz > 0 ? z + 1 - pz : pz - z) / Math.abs(dz)) : 1e30;
		double ddx = 1 / Math.abs(dx), ddy = 1 / Math.abs(dy), ddz = dz != 0 ? 1 / Math.abs(dz) : 1e30;
		for (int s = 0; s < 4000; s++) {
			if (v.at(x, y, z) != 0) {
				return new double[]{px + dx * t, py + dy * t, pz + dz * t};
			}
			if (tx < ty && tx < tz) {
				x += sx;
				t = tx;
				tx += ddx;
			} else if (ty < tz) {
				y += sy;
				t = ty;
				ty += ddy;
			} else {
				z += sz;
				t = tz;
				tz += ddz;
			}
		}
		return null;
	}

	/** Top-down map: the top block's colour, shaded by slope. */
	static void topDown(Volume v, File file) throws Exception {
		BufferedImage img = new BufferedImage(v.n, v.n, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < v.n; i++) {
			for (int k = 0; k < v.n; k++) {
				int col = 0;
				int top = 0;
				for (int y = v.h - 1; y >= 0; y--) {
					if (v.at(i, y, k) != 0) {
						col = v.at(i, y, k);
						top = y;
						break;
					}
				}
				int west = topOf(v, Math.max(0, i - 1), k), north = topOf(v, i, Math.max(0, k - 1));
				double s = 1.0 + Math.max(-0.5, Math.min(0.5, ((top - west) + (top - north)) * 0.18));
				img.setRGB(i, k, shade(col & 0xffffff, s));
			}
		}
		ImageIO.write(img, "png", file);
	}

	static int topOf(Volume v, int i, int k) {
		for (int y = v.h - 1; y >= 0; y--) {
			if (v.at(i, y, k) != 0) {
				return y;
			}
		}
		return 0;
	}

	/** A vertical slice along x at row k: the ground's profile with its layers, galleries and overhangs. */
	static void slice(Volume v, File file, int k, int px) throws Exception {
		BufferedImage img = new BufferedImage(v.n * px, v.h * px, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < v.n; i++) {
			for (int y = 0; y < v.h; y++) {
				int c = v.at(i, y, k);
				int col = c == 0 ? 0x18101a : c & 0xffffff;
				for (int a = 0; a < px; a++) {
					for (int b = 0; b < px; b++) {
						img.setRGB(i * px + a, (v.h - 1 - y) * px + b, col);
					}
				}
			}
		}
		ImageIO.write(img, "png", file);
	}

	public static void main(String[] args) throws Exception {
		File out = new File(args.length > 1 ? args[1] : "out");
		out.mkdirs();
		double angle = Math.toRadians(args.length > 2 ? Double.parseDouble(args[2]) : 20);
		double radius = args.length > 3 ? Double.parseDouble(args[3]) : 4500;
		int n = args.length > 4 ? Integer.parseInt(args[4]) : 256;
		double cx = Math.cos(angle) * radius, cz = Math.sin(angle) * radius;
		Volume v = switch (args[0]) {
			case "treachery" -> build(TREACHERY, n, cx, cz);
			case "lust" -> build(LUST, n, cx, cz);
			case "gluttony" -> build(GLUTTONY, n, cx, cz);
			case "violence" -> build(VIOLENCE, n, cx, cz);
			case "heresy" -> build(HERESY, n, cx, cz);
			case "limbo" -> build(LIMBO, n, cx, cz);
			case "darkwood" -> build(DARK_WOOD, n, cx, cz);
			case "vestibule" -> build(VESTIBULE, n, cx, cz);
			case "styx" -> build(STYX, n, cx, cz);
			case "malebolge" -> build(MALEBOLGE, n, cx, cz);
			default -> build(GREED, n, cx, cz);
		};
		String tag = args[0] + "_" + (int) Math.round(Math.toDegrees(angle)) + "_" + (int) radius;
		double el = args.length > 5 ? Double.parseDouble(args[5]) : 38;
		double az = args.length > 6 ? Double.parseDouble(args[6]) : 35;
		voxels(v, new File(out, tag + "_3d.png"), 1400, 900, az, el, 1400.0 / n * (args.length > 7 ? Double.parseDouble(args[7]) : 0.8));
		topDown(v, new File(out, tag + "_top.png"));
		slice(v, new File(out, tag + "_slice.png"), n / 2, 3);
		System.out.println("Wrote " + tag + " (" + n + " blocks, y " + v.y0 + ".." + (v.y0 + v.h) + ")");
	}
}
