package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:styx}: the Marsh of Styx's ground from {@link StyxTerrain#material}, so it follows the
 * ground's shape (podzol and moss on the islands, peat in their undercut banks, mud on the bed, soul sand down the
 * sullen's wells, roots in the floating mats) instead of noise patches. Gives nothing (the next rule decides) outside the
 * recipe and deep underground.
 */
public enum StyxMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<StyxMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<StyxMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = StyxTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 5577) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			StyxTerrain.Column c = StyxTerrain.cached(x, z);
			return state(StyxTerrain.material(x, y, z, Math.max(0, depth), StyxTerrain.slope(x, z), c));
		};
	}

	static BlockState state(StyxTerrain.Material m) {
		return switch (m) {
			case MUD -> Blocks.MUD.defaultBlockState();
			case PACKED_MUD -> Blocks.PACKED_MUD.defaultBlockState();
			case ROOTS -> Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState();
			case COARSE_DIRT -> Blocks.COARSE_DIRT.defaultBlockState();
			case ROOTED_DIRT -> Blocks.ROOTED_DIRT.defaultBlockState();
			case PODZOL -> Blocks.PODZOL.defaultBlockState();
			case MOSS -> Blocks.MOSS_BLOCK.defaultBlockState();
			case SOUL_SOIL -> Blocks.SOUL_SOIL.defaultBlockState();
			case SOUL_SAND -> Blocks.SOUL_SAND.defaultBlockState();
			case CLAY -> Blocks.CLAY.defaultBlockState();
			case BOG_OAK -> Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState();
			case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
		};
	}
}
