package net.thesmallthings.hellcraft.world.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Material rule {@code hellcraft:lust}: Lust's rock from {@link LustTerrain#material}, so it follows the ground's shape
 * (the same layers through every ridge, hoodoo and arch, dark caps of crying obsidian on the hoodoos, tuff and gravel on
 * the floor) instead of noise patches. Gives nothing (the next rule decides) outside the recipe and deep underground.
 */
public enum LustMaterialRule implements MaterialRule {
	INSTANCE;

	public static final MapCodec<LustMaterialRule> CODEC = MapCodec.unit(INSTANCE);
	/** Below this many blocks of rock the old rules carry on. */
	private static final int DEEPEST = 24;

	@Override
	public MapCodec<LustMaterialRule> codec() {
		return CODEC;
	}

	@Override
	public RuleEvaluator compile(MaterialRuleContext context) {
		return (x, y, z) -> {
			double b = LustTerrain.blend(x, z);
			// the seam with the old ground ragged, block by block
			if (b <= 0 || b < 1 && InfernoGeometry.hash01(x, z, 6701) >= b) {
				return null;
			}
			int depth = context.stoneDepthAbove() - 1;
			if (depth > DEEPEST) {
				return null;
			}
			LustTerrain.Column c = LustTerrain.cached(x, z);
			return state(LustTerrain.material(x, y, z, Math.max(0, depth), LustTerrain.slope(x, z), c));
		};
	}

	static BlockState state(LustTerrain.Material m) {
		return switch (m) {
			case TUFF -> Blocks.TUFF.defaultBlockState();
			case CALCITE -> Blocks.CALCITE.defaultBlockState();
			case DEEPSLATE -> Blocks.DEEPSLATE.defaultBlockState();
			case AMETHYST -> Blocks.AMETHYST_BLOCK.defaultBlockState();
			case CRYING_OBSIDIAN -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
			case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
			case SMOOTH_BASALT -> Blocks.SMOOTH_BASALT.defaultBlockState();
		};
	}
}
