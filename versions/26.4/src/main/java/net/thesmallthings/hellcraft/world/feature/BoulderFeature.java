package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.terrain.MalebolgeTerrain;
import net.thesmallthings.hellcraft.world.terrain.VestibuleTerrain;

/** A rough half-buried boulder of any block (the "great weights" of Greed, ice in Cocytus, ...). */
public record BoulderFeature(BlockState state) implements Feature {
	/** How far a boulder keeps from a brazier: its own reach (up to 3) and the brazier's plinth (1) with room to spare. */
	static final int BRAZIER_CLEARANCE = 7;

	public static final MapCodec<BoulderFeature> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			BlockState.CODEC.fieldOf("state").forGetter(BoulderFeature::state)
	).apply(instance, BoulderFeature::new));

	@Override
	public MapCodec<BoulderFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		// not in a guardian's arena, nor on one of Cocytus's braziers
		if (InfernoGeometry.nearLair(origin.getX(), origin.getZ(), InfernoGeometry.LAIR_CLEARANCE)
				|| InfernoGeometry.nearRoad(origin.getX(), origin.getZ(), InfernoGeometry.ROAD_PADDING + 3)
				|| BrazierFeature.near(origin.getX(), origin.getZ(), BRAZIER_CLEARANCE)
				// Malebolge's boulders lie on the ditches' floors, never on a ridge's path or a bridge
				|| MalebolgeTerrain.inside(origin.getX(), origin.getZ()) && !MalebolgeTerrain.openGround(origin.getX(), origin.getZ())
				// nor on the Vestibule's hornet mounds or in its mud
				|| VestibuleTerrain.inside(origin.getX(), origin.getZ()) && !VestibuleTerrain.openGround(origin.getX(), origin.getZ())) {
			return false;
		}
		BlockPos center = origin.below(1);
		if (!level.getBlockState(center.below()).isSolid()) {
			return false;
		}
		float radius = 1.2f + random.nextFloat() * 1.8f;
		int r = (int) Math.ceil(radius);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					float d = (float) Math.sqrt(dx * dx + dy * dy * 1.3f + dz * dz);
					if (d <= radius + random.nextFloat() * 0.4f) {
						pos.setWithOffset(center, dx, dy, dz);
						level.setBlock(pos, state, 2);
					}
				}
			}
		}
		return true;
	}
}
