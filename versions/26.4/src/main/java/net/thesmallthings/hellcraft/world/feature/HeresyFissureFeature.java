package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.thesmallthings.hellcraft.world.terrain.HeresyTerrain;

/**
 * Heresy's fissures (HeresyTerrain carves them where the city's plates pulled apart; this finishes them): fire at the
 * bottom, the lava standing {@link HeresyTerrain#FISSURE_LAVA} blocks deep. Runs once a chunk and touches only its own
 * columns.
 */
public record HeresyFissureFeature() implements Feature {
	public static final HeresyFissureFeature INSTANCE = new HeresyFissureFeature();
	public static final MapCodec<HeresyFissureFeature> CODEC = MapCodec.unit(INSTANCE);

	@Override
	public MapCodec<HeresyFissureFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int x0 = origin.getX() & ~15;
		int z0 = origin.getZ() & ~15;
		if (!HeresyTerrain.inside(x0 + 8, z0 + 8) && !HeresyTerrain.inside(x0, z0) && !HeresyTerrain.inside(x0 + 15, z0 + 15)) {
			return false;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean placed = false;
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = x0 + dx;
				int z = z0 + dz;
				double floor = HeresyTerrain.fissureFloor(x, z);
				if (Double.isNaN(floor)) {
					continue;
				}
				int top = (int) Math.floor(floor) + HeresyTerrain.FISSURE_LAVA;
				// from the floor up: fill the air (the walls bell out, so some columns are open only below)
				for (int y = (int) Math.floor(floor) - 1; y <= top; y++) {
					if (level.getBlockState(pos.set(x, y, z)).isAir()) {
						level.setBlock(pos, Blocks.LAVA.defaultBlockState(), 2);
						placed = true;
					}
				}
			}
		}
		return placed;
	}
}
