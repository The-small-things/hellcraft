package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:treachery}: Cocytus's and Judecca's ice from {@link TreacheryTerrain#material}, so it
 * follows the ground's shape (snow on the drifts' crests and the seracs' caps, the lake's layers in every crevasse wall,
 * Judecca's glassy plates and the white cracks between them) instead of noise patches. Gives nothing (the next rule
 * decides) outside the recipe and deep under the ice.
 */
public enum TreacheryMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<TreacheryMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of ice the old rules carry on (the crevasses reach about 16 down). */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<TreacheryMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = TreacheryTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 5701) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			TreacheryTerrain.Column c = TreacheryTerrain.cached(x, z);
			return state(TreacheryTerrain.material(x, y, z, Math.max(0, depth), TreacheryTerrain.slope(x, z), c));
		};
	}

	static BlockState state(TreacheryTerrain.Material m) {
		return switch (m) {
			case PACKED_ICE -> Blocks.PACKED_ICE.defaultBlockState();
			case BLUE_ICE -> Blocks.BLUE_ICE.defaultBlockState();
			case ICE -> Blocks.ICE.defaultBlockState();
			case SNOW_BLOCK -> Blocks.SNOW_BLOCK.defaultBlockState();
		};
	}
}
