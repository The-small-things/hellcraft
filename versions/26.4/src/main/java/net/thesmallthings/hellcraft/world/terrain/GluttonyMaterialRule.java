package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:gluttony}: Gluttony's ground from {@link GluttonyTerrain#material}, so it follows the ground's
 * shape (soft mud in the hollows, firm packed mud and roots on the rims between them, packed-mud skins on the blisters, the
 * rain's layers in every sinkhole wall and mudflow front) instead of noise patches. Gives nothing (the next rule decides)
 * outside the recipe and deep underground.
 */
public enum GluttonyMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<GluttonyMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<GluttonyMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = GluttonyTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 7701) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			GluttonyTerrain.Column c = GluttonyTerrain.cached(x, z);
			return state(GluttonyTerrain.material(x, y, z, Math.max(0, depth), GluttonyTerrain.slope(x, z), c));
		};
	}

	static BlockState state(GluttonyTerrain.Material m) {
		return switch (m) {
			case MUD -> Blocks.MUD.defaultBlockState();
			case PACKED_MUD -> Blocks.PACKED_MUD.defaultBlockState();
			case ROOTS -> Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState();
			case COARSE_DIRT -> Blocks.COARSE_DIRT.defaultBlockState();
			case ROOTED_DIRT -> Blocks.ROOTED_DIRT.defaultBlockState();
			case CLAY -> Blocks.CLAY.defaultBlockState();
			case BONE -> Blocks.BONE_BLOCK.defaultBlockState();
		};
	}
}
