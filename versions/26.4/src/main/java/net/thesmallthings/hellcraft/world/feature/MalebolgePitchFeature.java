package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.thesmallthings.hellcraft.world.terrain.MalebolgeTerrain;

/**
 * The pitch of Malebolge's pitch ditches (MalebolgeTerrain sinks a basin in their floors; this fills it): water, which
 * the pitch biome turns black, boiling over the magma on its bed (bubble columns that drag down). Runs once a chunk and
 * touches only its own columns.
 */
public record MalebolgePitchFeature() implements Feature {
	public static final MalebolgePitchFeature INSTANCE = new MalebolgePitchFeature();
	public static final MapCodec<MalebolgePitchFeature> CODEC = MapCodec.unit(INSTANCE);

	@Override
	public MapCodec<MalebolgePitchFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int x0 = origin.getX() & ~15;
		int z0 = origin.getZ() & ~15;
		if (!MalebolgeTerrain.inside(x0 + 8, z0 + 8) && !MalebolgeTerrain.inside(x0, z0) && !MalebolgeTerrain.inside(x0 + 15, z0 + 15)) {
			return false;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean placed = false;
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = x0 + dx;
				int z = z0 + dz;
				double level0 = MalebolgeTerrain.pitchLevel(x, z);
				if (Double.isNaN(level0)) {
					continue;
				}
				// down from the pitch's surface through the air to the bed
				int top = (int) Math.floor(level0);
				int bed = top;
				while (bed > top - 12 && level.getBlockState(pos.set(x, bed, z)).isAir()) {
					bed--;
				}
				if (bed == top) {
					continue;
				}
				// over the magma it boils: a column of bubbles dragging down
				BlockState fill = level.getBlockState(pos.set(x, bed, z)).is(Blocks.MAGMA_BLOCK)
						? Blocks.BUBBLE_COLUMN.defaultBlockState().setValue(BubbleColumnBlock.DRAG_DOWN, true)
						: Blocks.WATER.defaultBlockState();
				for (int y = bed + 1; y <= top; y++) {
					level.setBlock(pos.set(x, y, z), fill, 2);
				}
				placed = true;
			}
		}
		return placed;
	}
}
