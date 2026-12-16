package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Fills the three rivers of Hell (Acheron, Styx, Phlegethon) up to their level, column by column
 * across the chunk being decorated. The terrain around each river rises above its level, so the
 * pools stay put.
 */
public record RingFluidFeature() implements Feature {
	public static final RingFluidFeature INSTANCE = new RingFluidFeature();
	public static final MapCodec<RingFluidFeature> CODEC = MapCodec.unit(INSTANCE);

	@Override
	public MapCodec<RingFluidFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int x0 = origin.getX() & ~15;
		int z0 = origin.getZ() & ~15;
		double r = Math.sqrt((x0 + 8.0) * (x0 + 8.0) + (z0 + 8.0) * (z0 + 8.0));
		if (!InfernoGeometry.nearRiver(r, 16)) {
			return false;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean placed = false;
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = x0 + dx;
				int z = z0 + dz;
				InfernoGeometry.Fluid fluid = InfernoGeometry.fluidAt(x, z);
				if (fluid == InfernoGeometry.Fluid.NONE) {
					continue;
				}
				int surface = InfernoGeometry.fluidLevel(x, z);
				BlockState state = fluid == InfernoGeometry.Fluid.WATER ? Blocks.WATER.defaultBlockState() : Blocks.LAVA.defaultBlockState();
				// down from the surface to the bed, so a ledge or a stack leaning out over the river still has fluid under it
				int floor = level.getMinY();
				for (int y = surface - 1; y >= floor; y--) {
					pos.set(x, y, z);
					BlockState existing = level.getBlockState(pos);
					if (!existing.isAir() && !existing.canBeReplaced()) {
						break;
					}
					level.setBlock(pos, state, 2);
					placed = true;
				}
			}
		}
		return placed;
	}
}
