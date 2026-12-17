package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:vestibule}: the Vestibule's ground from {@link VestibuleTerrain#material} (trampled dirt and
 * gravel in the ruts, mud in the pans, the hornets' mounds in banded earth with comb inside). Gives nothing (the next rule
 * decides) outside the recipe and deep underground.
 */
public enum VestibuleMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<VestibuleMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<VestibuleMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = VestibuleTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 1703) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			VestibuleTerrain.Column c = VestibuleTerrain.cached(x, z);
			return state(VestibuleTerrain.material(x, y, z, Math.max(0, depth), VestibuleTerrain.slope(x, z), c));
		};
	}

	static BlockState state(VestibuleTerrain.Material m) {
		return switch (m) {
			case COARSE_DIRT -> Blocks.COARSE_DIRT.defaultBlockState();
			case DIRT -> Blocks.DIRT.defaultBlockState();
			case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
			case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
			case TUFF -> Blocks.TUFF.defaultBlockState();
			case ANDESITE -> Blocks.ANDESITE.defaultBlockState();
			case MUD -> Blocks.MUD.defaultBlockState();
			case PACKED_MUD -> Blocks.PACKED_MUD.defaultBlockState();
			case TERRACOTTA -> Blocks.TERRACOTTA.defaultBlockState();
			case HONEYCOMB -> Blocks.HONEYCOMB_BLOCK.defaultBlockState();
		};
	}
}
