package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:malebolge}: Malebolge's ground from {@link MalebolgeTerrain#material}, so it follows the
 * ditches (deepslate walls with ledges of tuff, scree at their feet, gravel and cobbles on the ridges and bridges, the pitch
 * ditches' blackstone and magma, the blighted ditches' sculk and the fire in their holes). Gives nothing (the next rule
 * decides) outside the recipe and deep underground.
 */
public enum MalebolgeMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<MalebolgeMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<MalebolgeMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = MalebolgeTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 8801) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			MalebolgeTerrain.Column c = MalebolgeTerrain.cached(x, z);
			return state(MalebolgeTerrain.material(x, y, z, Math.max(0, depth), MalebolgeTerrain.slope(x, z), c));
		};
	}

	static BlockState state(MalebolgeTerrain.Material m) {
		return switch (m) {
			case DEEPSLATE -> Blocks.DEEPSLATE.defaultBlockState();
			case COBBLED_DEEPSLATE -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
			case TUFF -> Blocks.TUFF.defaultBlockState();
			case DRIPSTONE -> Blocks.DRIPSTONE_BLOCK.defaultBlockState();
			case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
			case BLACKSTONE -> Blocks.BLACKSTONE.defaultBlockState();
			case BASALT -> Blocks.BASALT.defaultBlockState();
			case MAGMA -> Blocks.MAGMA_BLOCK.defaultBlockState();
			case SCULK -> Blocks.SCULK.defaultBlockState();
			case SMOOTH_BASALT -> Blocks.SMOOTH_BASALT.defaultBlockState();
		};
	}
}
