package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:violence}: the seventh circle's ground from {@link ViolenceTerrain#material}, so it follows
 * the shape (banded rock through both walls of the gorge and every stack, magma on the banks where the blood splashes,
 * root mats over the Wood's gullies and soul soil in them, crests of pale sand on the dunes and banded buttes) instead of
 * noise patches. Gives nothing (the next rule decides) outside the recipe and deep underground.
 */
public enum ViolenceMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<ViolenceMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<ViolenceMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = ViolenceTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 9701) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			ViolenceTerrain.Column c = ViolenceTerrain.cached(x, z);
			return state(ViolenceTerrain.material(x, y, z, Math.max(0, depth), ViolenceTerrain.slope(x, z), c));
		};
	}

	static BlockState state(ViolenceTerrain.Material m) {
		return switch (m) {
			case NETHERRACK -> Blocks.NETHERRACK.defaultBlockState();
			case BLACKSTONE -> Blocks.BLACKSTONE.defaultBlockState();
			case BASALT -> Blocks.BASALT.defaultBlockState();
			case SMOOTH_BASALT -> Blocks.SMOOTH_BASALT.defaultBlockState();
			case MAGMA -> Blocks.MAGMA_BLOCK.defaultBlockState();
			case NYLIUM -> Blocks.CRIMSON_NYLIUM.defaultBlockState();
			case COARSE_DIRT -> Blocks.COARSE_DIRT.defaultBlockState();
			case ROOTED_DIRT -> Blocks.ROOTED_DIRT.defaultBlockState();
			case PODZOL -> Blocks.PODZOL.defaultBlockState();
			case DIRT -> Blocks.DIRT.defaultBlockState();
			case SOUL_SOIL -> Blocks.SOUL_SOIL.defaultBlockState();
			case TUFF -> Blocks.TUFF.defaultBlockState();
			case RED_SAND -> Blocks.RED_SAND.defaultBlockState();
			case SAND -> Blocks.SAND.defaultBlockState();
			case RED_SANDSTONE -> Blocks.RED_SANDSTONE.defaultBlockState();
			case SMOOTH_RED_SANDSTONE -> Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState();
			case TERRACOTTA -> Blocks.TERRACOTTA.defaultBlockState();
			case RED_TERRACOTTA -> Blocks.DYED_TERRACOTTA.pick(DyeColor.RED).defaultBlockState();
			case ORANGE_TERRACOTTA -> Blocks.DYED_TERRACOTTA.pick(DyeColor.ORANGE).defaultBlockState();
		};
	}
}
