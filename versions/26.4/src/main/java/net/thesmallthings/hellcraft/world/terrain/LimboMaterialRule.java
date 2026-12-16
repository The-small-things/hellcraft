package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:limbo}: Limbo's ground from {@link LimboTerrain#material}, so it follows the downs (turf
 * over pale bedded rock, bare stone on the pavements and down the towers and valley walls, weathered boulders on the
 * tors). Gives nothing (the next rule decides) outside the recipe and deep underground.
 */
public enum LimboMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<LimboMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<LimboMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = LimboTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 1701) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			LimboTerrain.Column c = LimboTerrain.cached(x, z);
			return state(LimboTerrain.material(x, y, z, Math.max(0, depth), LimboTerrain.slope(x, z), c));
		};
	}

	static BlockState state(LimboTerrain.Material m) {
		return switch (m) {
			case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
			case DIRT -> Blocks.DIRT.defaultBlockState();
			case STONE -> Blocks.STONE.defaultBlockState();
			case CALCITE -> Blocks.CALCITE.defaultBlockState();
			case TUFF -> Blocks.TUFF.defaultBlockState();
			case ANDESITE -> Blocks.ANDESITE.defaultBlockState();
			case DIORITE -> Blocks.DIORITE.defaultBlockState();
			case COBBLE -> Blocks.COBBLESTONE.defaultBlockState();
			case MOSSY_COBBLE -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
			case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
		};
	}
}
