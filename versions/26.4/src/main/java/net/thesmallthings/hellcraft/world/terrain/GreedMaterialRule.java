package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:greed}: Greed's blocks from {@link GreedTerrain#material}, so they follow the ground's
 * shape (gold on the heaps' summits, layered rock in every cut face) instead of noise patches. Gives nothing (the
 * next rule decides) outside the recipe and deep under the surface.
 */
public enum GreedMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<GreedMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on (Greed's crust, deepslate, ...). */
	private static final int DEEPEST = 32;

	@Override
	public MapCodec<GreedMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = GreedTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 4501) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			GreedTerrain.Column c = GreedTerrain.cached(x, z);
			// the caverns under the pits are Greed's rock all through (their walls lie deep under the surface)
			boolean cavern = c.pit != null && c.pit.cave && y > c.pit.caveY() - 30;
			if (depth > DEEPEST && !cavern) {
				return null;
			}
			return state(GreedTerrain.material(x, y, z, Math.max(0, depth), GreedTerrain.slope(x, z), c));
		};
	}

	private static final BlockState BASALT = Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);

	static BlockState state(GreedTerrain.Material m) {
		return switch (m) {
			case HOARDED_RAW_GOLD -> HellBlocks.HOARDED_RAW_GOLD.defaultBlockState();
			case HOARDED_GOLD -> HellBlocks.HOARDED_GOLD.defaultBlockState();
			case GILDED -> Blocks.GILDED_BLACKSTONE.defaultBlockState();
			case BLACKSTONE -> Blocks.BLACKSTONE.defaultBlockState();
			case SMOOTH_BASALT -> Blocks.SMOOTH_BASALT.defaultBlockState();
			case BASALT -> BASALT;
			case DEEPSLATE -> Blocks.DEEPSLATE.defaultBlockState();
			case TUFF -> Blocks.TUFF.defaultBlockState();
			case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
			case SOUL_SOIL -> Blocks.SOUL_SOIL.defaultBlockState();
			case GOLD_ORE -> Blocks.GOLD_ORE.defaultBlockState();
		};
	}
}
