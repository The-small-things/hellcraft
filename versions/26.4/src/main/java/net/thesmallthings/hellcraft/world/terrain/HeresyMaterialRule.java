package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:heresy}: Heresy's ground from {@link HeresyTerrain#material}, so it follows the plates
 * (soul soil on their floors, ash on the ramps, layered basalt and blackstone with the buried city's courses in every
 * scarp, scorched rock down the fissures, brick-lined barrow chambers). Gives nothing (the next rule decides) outside the
 * recipe and deep underground.
 */
public enum HeresyMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<HeresyMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<HeresyMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = HeresyTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 7701) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			HeresyTerrain.Column c = HeresyTerrain.cached(x, z);
			return state(HeresyTerrain.material(x, y, z, Math.max(0, depth), HeresyTerrain.slope(x, z), c));
		};
	}

	static BlockState state(HeresyTerrain.Material m) {
		return switch (m) {
			case SOUL_SOIL -> Blocks.SOUL_SOIL.defaultBlockState();
			case SOUL_SAND -> Blocks.SOUL_SAND.defaultBlockState();
			case BASALT -> Blocks.BASALT.defaultBlockState();
			case SMOOTH_BASALT -> Blocks.SMOOTH_BASALT.defaultBlockState();
			case BLACKSTONE -> Blocks.BLACKSTONE.defaultBlockState();
			case BRICKS -> Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
			case CRACKED_BRICKS -> Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
			case MAGMA -> Blocks.MAGMA_BLOCK.defaultBlockState();
			case GILDED -> Blocks.GILDED_BLACKSTONE.defaultBlockState();
		};
	}
}
