package net.thesmallthings.hellcraft.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Interval;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.thesmallthings.hellcraft.world.terrain.GreedTerrain;

/**
 * Density function type {@code hellcraft:inferno}. Exposes {@link InfernoGeometry} to the noise
 * router so the vanilla noise chunk generator can build the funnel. Every mode is a plain function
 * of the column; the data pack combines them with the surface detail noise the same way
 * {@link InfernoGeometry#surfaceHeight} does:
 * <pre>height = base + detail_amplitude * noise + ridge_amplitude * (1 - |noise|)^3</pre>
 * Circles with a recipe of their own ({@link GreedTerrain}) give their height as {@code base} with no noise, and the
 * final density is {@code keep * (the shared terrain) + recipe}, the recipe sampled per block.
 */
public record InfernoDensity(Mode mode) implements DensityFunction {
	public static final MapCodec<InfernoDensity> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Mode.CODEC.fieldOf("mode").forGetter(InfernoDensity::mode)
	).apply(instance, InfernoDensity::new));

	/** The last column asked for, per thread: generation samples each column many times in a row. */
	private static final ThreadLocal<double[]> LAST = ThreadLocal.withInitial(() -> new double[]{Double.NaN, Double.NaN, 0, 0, 0, 0, 0});

	static double value(Mode mode, int x, int z) {
		double[] last = LAST.get();
		if (last[0] != x || last[1] != z) {
			double[] rough = InfernoGeometry.roughness(x, z);
			double base = InfernoGeometry.baseHeight(x, z);
			// a circle with its own recipe takes over from the shared noise, faded in from its cliffs
			double b = GreedTerrain.blend(x, z);
			last[0] = x;
			last[1] = z;
			last[2] = b > 0 ? base + b * (GreedTerrain.cached(x, z).height - base) : base;
			last[3] = rough[0] * (1 - b);
			last[4] = rough[1] * (1 - b);
			last[5] = rough[2] * (1 - b);
			last[6] = b;
		}
		return switch (mode) {
			case BASE -> last[2];
			case DETAIL_AMPLITUDE -> last[3];
			case RIDGE_AMPLITUDE -> last[4];
			case JAGGED -> last[5];
			case KEEP -> 1 - last[6];
			case RECIPE -> throw new IllegalStateException("recipe is per block");
		};
	}

	/**
	 * The recipe's own density for one block, already weighted by how far it has taken over: about an eighth of the
	 * blocks to its surface, like the rest of the funnel's density, sampled per block so its terraces, benches and
	 * galleries keep their sharp edges (the shared terrain is sampled in 4 by 8 block cells).
	 */
	static double recipe(int x, int y, int z) {
		double b = GreedTerrain.blend(x, z);
		if (b <= 0) {
			return 0;
		}
		return b * 0.125 * GreedTerrain.density(x, y, z, GreedTerrain.cached(x, z));
	}

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		Mode mode = this.mode;
		return new DensitySampler() {
			@Override
			public float sampleValue(SamplerContext sampler, int x, int y, int z) {
				return (float) (mode == Mode.RECIPE ? recipe(x, y, z) : value(mode, x, z));
			}

			@Override
			public void sampleVolume(SamplerContext sampler, DensityBuffer buffer, DensityVolume volume) {
				DensitySampler.sampleVolumeNaive(sampler, buffer, volume, this);
			}
		};
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		return this;
	}

	@Override
	public Interval range() {
		return switch (mode) {
			case BASE -> Interval.of(-96.0f, 384.0f);
			case KEEP -> Interval.of(0.0f, 1.0f);
			case RECIPE -> Interval.of(-64.0f, 64.0f);
			default -> Interval.of(0.0f, 64.0f);
		};
	}

	@Override
	public int domainAxes() {
		// constant along Y (but the recipe): the generator may evaluate it once per column
		return mode == Mode.RECIPE ? ALL_AXES : AXIS_X | AXIS_Z;
	}

	@Override
	public MapCodec<? extends DensityFunction> codec() {
		return MAP_CODEC;
	}

	public enum Mode implements StringRepresentable {
		BASE("base"),
		DETAIL_AMPLITUDE("detail_amplitude"),
		RIDGE_AMPLITUDE("ridge_amplitude"),
		JAGGED("jagged"),
		/** 1 where the shared terrain stands, fading to 0 where a circle's own recipe takes over. */
		KEEP("keep"),
		/** The recipe's density, per block (see {@link #recipe}). */
		RECIPE("recipe");

		public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);
		private final String name;

		Mode(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}
}
