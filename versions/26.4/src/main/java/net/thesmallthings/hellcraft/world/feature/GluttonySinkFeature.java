package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.terrain.GluttonyTerrain;

/**
 * Gluttony's sinkholes (GluttonyTerrain carves them; this finishes them): the bottom three blocks of each stand in the
 * circle's filthy water, so whoever drops through the mouth lands in it unhurt, and roots hang under the crust.
 * Runs once a chunk and touches only its own columns.
 */
public record GluttonySinkFeature() implements Feature {
	public static final GluttonySinkFeature INSTANCE = new GluttonySinkFeature();
	public static final MapCodec<GluttonySinkFeature> CODEC = MapCodec.unit(INSTANCE);
	/** How deep the water stands at the bottom. */
	private static final int WATER = 3;

	@Override
	public MapCodec<GluttonySinkFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int x0 = origin.getX() & ~15;
		int z0 = origin.getZ() & ~15;
		if (!GluttonyTerrain.inside(x0 + 8, z0 + 8) && !GluttonyTerrain.inside(x0, z0) && !GluttonyTerrain.inside(x0 + 15, z0 + 15)) {
			return false;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean placed = false;
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = x0 + dx;
				int z = z0 + dz;
				double[] sink = GluttonyTerrain.sinkholeAt(x, z);
				if (sink == null) {
					continue;
				}
				int floor = (int) Math.floor(sink[0]);
				// the first air up from the floor, then water to WATER above the floor's lowest point
				for (int y = floor; y < floor + WATER; y++) {
					if (level.getBlockState(pos.set(x, y, z)).isAir() && !level.getBlockState(pos.set(x, y - 1, z)).isAir()) {
						for (int w = y; w < floor + WATER; w++) {
							if (!level.getBlockState(pos.set(x, w, z)).isAir()) {
								break;
							}
							level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
							placed = true;
						}
						break;
					}
				}
				// roots hanging under the crust
				int under = (int) Math.floor(sink[1]) - 1;
				for (int y = under + 2; y >= under - 2; y--) {
					if (level.getBlockState(pos.set(x, y, z)).isAir() && level.getBlockState(pos.set(x, y + 1, z)).isSolid()) {
						if (InfernoGeometry.hash01(x, z, 7801) < 0.3) {
							level.setBlock(pos.set(x, y, z), Blocks.HANGING_ROOTS.defaultBlockState(), 2);
							placed = true;
						}
						break;
					}
				}
			}
		}
		return placed;
	}
}
