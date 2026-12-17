package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:dark_wood}: the Dark Wood's ground from {@link DarkWoodTerrain#material} (grass, podzol and moss
 * under the trees, bedded rock down the ravines and fins, mossy boulders, crags at the rim). Gives nothing (the next rule
 * decides) outside the recipe and deep underground.
 */
public enum DarkWoodMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<DarkWoodMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<DarkWoodMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = DarkWoodTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 1702) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			DarkWoodTerrain.Column c = DarkWoodTerrain.cached(x, z);
			return state(DarkWoodTerrain.material(x, y, z, Math.max(0, depth), DarkWoodTerrain.slope(x, z), c));
		};
	}

	static BlockState state(DarkWoodTerrain.Material m) {
		return switch (m) {
			case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
			case PODZOL -> Blocks.PODZOL.defaultBlockState();
			case COARSE_DIRT -> Blocks.COARSE_DIRT.defaultBlockState();
			case DIRT -> Blocks.DIRT.defaultBlockState();
			case ROOTED_DIRT -> Blocks.ROOTED_DIRT.defaultBlockState();
			case MOSS -> Blocks.MOSS_BLOCK.defaultBlockState();
			case STONE -> Blocks.STONE.defaultBlockState();
			case ANDESITE -> Blocks.ANDESITE.defaultBlockState();
			case TUFF -> Blocks.TUFF.defaultBlockState();
			case COBBLE -> Blocks.COBBLESTONE.defaultBlockState();
			case MOSSY_COBBLE -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
			case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
		};
	}
}
