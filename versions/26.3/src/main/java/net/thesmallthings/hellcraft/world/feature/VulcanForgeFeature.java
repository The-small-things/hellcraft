package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.thesmallthings.hellcraft.world.ForgeGeometry;
import net.thesmallthings.hellcraft.world.GreatForge;
import net.thesmallthings.hellcraft.world.VulcanForges;

/**
 * Vulcan's forges out in the Nether (3.7): a structure throughout the Nether, one to each cell of
 * ForgeGeometry.vulcanForgeAt, in the Forge of Dis and in a plain Nether alike. Each chunk builds the part of any forge
 * that falls inside it (GreatForge.hall through a mason that keeps to the chunk), all worked out from the geometry, so a
 * forge joins up across chunks; the chunk holding a forge's anvil puts up its words.
 */
public record VulcanForgeFeature() implements Feature {
	public static final VulcanForgeFeature INSTANCE = new VulcanForgeFeature();
	public static final MapCodec<VulcanForgeFeature> CODEC = MapCodec.unit(INSTANCE);

	@Override
	public MapCodec<VulcanForgeFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int x0 = origin.getX() & ~15;
		int z0 = origin.getZ() & ~15;
		int reach = GreatForge.HALL_REACH + 1;
		boolean placed = false;
		for (int i = Math.floorDiv(x0 - reach, ForgeGeometry.FORGE_CELL); i <= Math.floorDiv(x0 + 15 + reach, ForgeGeometry.FORGE_CELL); i++) {
			for (int j = Math.floorDiv(z0 - reach, ForgeGeometry.FORGE_CELL); j <= Math.floorDiv(z0 + 15 + reach, ForgeGeometry.FORGE_CELL); j++) {
				int[] c = ForgeGeometry.vulcanForgeAt(i, j);
				if (c == null || c[0] + reach < x0 || c[0] - reach > x0 + 15 || c[1] + reach < z0 || c[1] - reach > z0 + 15) {
					continue;
				}
				BlockPos centre = new BlockPos(c[0], VulcanForges.floor(generator, c[0], c[1]), c[1]);
				GreatForge.Mason m = clipped(level, x0, z0);
				GreatForge.hall(m, centre, true);
				GreatForge.vulcanAnvil(m, centre);
				BlockPos anvil = GreatForge.anvil(centre);
				if ((anvil.getX() & ~15) == x0 && (anvil.getZ() & ~15) == z0) {
					VulcanForges.words(level, centre);
				}
				placed = true;
			}
		}
		return placed;
	}

	/** A mason that places only inside the chunk at (x0, z0), so each chunk builds its own part. */
	private static GreatForge.Mason clipped(WorldGenLevel level, int x0, int z0) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		return new GreatForge.Mason() {
			@Override
			public void set(int x, int y, int z, BlockState state) {
				if (x >= x0 && x < x0 + 16 && z >= z0 && z < z0 + 16 && y >= level.getMinY() && y <= level.getMaxY()) {
					level.setBlock(pos.set(x, y, z), state, 2);
				}
			}

			@Override
			public BlockState get(int x, int y, int z) {
				// outside the chunk nothing is placed, so nothing there needs reading (and it may not be loaded)
				if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) {
					return Blocks.STONE.defaultBlockState();
				}
				return level.getBlockState(pos.set(x, y, z));
			}
		};
	}
}
