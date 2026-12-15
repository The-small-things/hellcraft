package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootTable;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.terrain.GreedTerrain;

/**
 * The workings of Greed's quarry pits (GreedTerrain carves them; this furnishes them). In every gallery cut back under
 * a bench: timber frames across it every few blocks (posts at its mouth and back wall, a beam under the roof), hanging
 * lanterns, cobwebs in the back corners, and now and then a chest (chests/greed_mine). Pits that go deeper sink a
 * timbered shaft with a ladder from the floor into the cavern below, the ladder carried on down a post to the
 * cavern's floor, a fence round its mouth and a winch frame over it. In a flooded pit the Styx stands in the galleries,
 * the shaft and the cavern too (a drowned mine), and the chests hold what the water brought (chests/greed_mine_flooded).
 *
 * <p>Like the other set pieces worked out from geometry, each chunk builds only its own part, from where the pit is.
 */
public record GreedMineFeature() implements Feature {
	public static final GreedMineFeature INSTANCE = new GreedMineFeature();
	public static final MapCodec<GreedMineFeature> CODEC = MapCodec.unit(INSTANCE);
	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, HellcraftMod.id("chests/greed_mine"));
	public static final ResourceKey<LootTable> LOOT_FLOODED = ResourceKey.create(Registries.LOOT_TABLE, HellcraftMod.id("chests/greed_mine_flooded"));

	/** Blocks between the frames along a gallery. */
	private static final double FRAME_SPACING = 5.0;
	/** How deep the galleries are cut (GreedTerrain.GALLERY_DEPTH) and how tall. */
	private static final double GALLERY_DEPTH = 4.0;
	private static final int GALLERY_HEIGHT = 3;

	private static final BlockState POST = Blocks.DARK_OAK_FENCE.defaultBlockState();
	private static final BlockState BEAM = Blocks.DARK_OAK_PLANKS.defaultBlockState();
	private static final BlockState LOG = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);

	@Override
	public MapCodec<GreedMineFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int x0 = origin.getX() & ~15;
		int z0 = origin.getZ() & ~15;
		if (!GreedTerrain.inside(x0 + 8, z0 + 8) && !GreedTerrain.inside(x0, z0) && !GreedTerrain.inside(x0 + 15, z0 + 15)) {
			return false;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean placed = false;
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = x0 + dx;
				int z = z0 + dz;
				GreedTerrain.Pit p = GreedTerrain.pitAt(x, z);
				if (p == null || GreedTerrain.blend(x, z) < 1) {
					continue;
				}
				placed |= galleries(level, pos, p, x, z);
				if (p.cave) {
					placed |= shaft(level, pos, p, x, z);
				}
				if (p.flooded) {
					placed |= flood(level, pos, p, x, z);
				}
			}
		}
		return placed;
	}

	// ------------------------------------------------------------------ galleries

	private static boolean galleries(WorldGenLevel level, BlockPos.MutableBlockPos pos, GreedTerrain.Pit p, int x, int z) {
		boolean placed = false;
		for (int j = 1; j < p.benches; j++) {
			double r = p.openRadius(j);
			if (!p.gallery(j) || p.d < r || p.d >= r + GALLERY_DEPTH) {
				continue;
			}
			double lo = p.bench(j + 1);
			int floor = (int) Math.floor(lo) + 1;
			int roof = (int) Math.floor(lo + GALLERY_HEIGHT);
			double arc = p.angle * (r + 2);
			long frame = Math.round(arc / FRAME_SPACING);
			double off = arc - frame * FRAME_SPACING;
			double into = p.d - r;
			long seed = p.shaftX() * 31L + p.shaftZ() * 17L + j * 7L + frame;
			if (Math.abs(off) < 0.5) {
				boolean post = into < 1 || into >= GALLERY_DEPTH - 1;
				for (int y = floor; y <= roof; y++) {
					if (y < roof && !post) {
						continue;
					}
					placed |= put(level, pos.set(x, y, z), y == roof ? BEAM : POST, p);
				}
				// a lantern under the middle of some beams
				if (into >= 1.5 && into < 2.5 && chance(seed, 1) < 0.35) {
					placed |= put(level, pos.set(x, roof - 1, z), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), p);
				}
			} else if (off >= 1.5 && off < 2.5 && into >= GALLERY_DEPTH - 2 && into < GALLERY_DEPTH - 1 && chance(seed, 2) < 0.22) {
				// a chest against the back wall beside the frame, facing out into the pit
				Direction facing = Direction.getApproximateNearest(p.cx - x, 0, p.cz - z);
				if (facing.getAxis().isHorizontal() && put(level, pos.set(x, floor, z),
						Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), p)) {
					RandomizableContainer.setBlockEntityLootTable(level, RandomSource.create(seed), pos.immutable(), p.flooded ? LOOT_FLOODED : LOOT);
					placed = true;
				}
			} else if (!p.flooded && into >= GALLERY_DEPTH - 1 && chance(seed * 13 + (long) (off * 4), 3) < 0.12) {
				placed |= put(level, pos.set(x, roof, z), Blocks.COBWEB.defaultBlockState(), p);
			}
		}
		return placed;
	}

	// ------------------------------------------------------------------ the shaft down to the cavern

	private static boolean shaft(WorldGenLevel level, BlockPos.MutableBlockPos pos, GreedTerrain.Pit p, int x, int z) {
		int sx = x - p.shaftX();
		int sz = z - p.shaftZ();
		if (Math.abs(sx) > 2 || Math.abs(sz) > 2) {
			return false;
		}
		int top = p.floor();
		int bottom = (int) Math.floor(p.caveY() - 20);
		boolean placed = false;
		if (Math.abs(sx) == 1 && Math.abs(sz) == 1) {
			// the shaft's timbered corners
			for (int y = (int) Math.ceil(p.caveY()); y <= top; y++) {
				if (!p.inCavern(x, y, z)) {
					placed |= set(level, pos.set(x, y, z), LOG, p);
				}
			}
		} else if (sx == 0 && sz == 1) {
			// the ladder, on the south wall of the shaft and down the post below it in the cavern
			BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH);
			for (int y = bottom; y <= top; y++) {
				if (p.underground(x, y, z) && (p.underground(x, y, z + 1) || solidBehind(level, pos, x, y, z + 1))) {
					placed |= put(level, pos.set(x, y, z), ladder, p);
				}
			}
		} else if (sx == 0 && sz == 2) {
			// the post the ladder hangs on through the cavern, and the step out at the top
			for (int y = bottom; y < top; y++) {
				if (p.underground(x, y, z)) {
					placed |= set(level, pos.set(x, y, z), LOG, p);
				}
			}
		} else if (Math.abs(sx) == 2 || Math.abs(sz) == 2) {
			// a fence round the mouth (open by the ladder), and the two posts of a winch frame over it
			boolean frame = Math.abs(sx) == 2 && sz == -1;
			for (int y = top + 1; y <= top + (frame ? 4 : 1); y++) {
				placed |= put(level, pos.set(x, y, z), frame ? LOG : POST, p);
			}
		}
		if (sz == -1 && Math.abs(sx) < 2) {
			// the winch's beam, and its chain hanging into the shaft
			placed |= put(level, pos.set(x, top + 4, z), BEAM, p);
			if (sx == 0) {
				for (int y = top + 3; y >= top - 4; y--) {
					placed |= put(level, pos.set(x, y, z), Blocks.IRON_CHAIN.defaultBlockState(), p);
				}
			}
		}
		return placed;
	}

	private static boolean solidBehind(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
		return level.getBlockState(pos.set(x, y, z)).isSolid();
	}

	// ------------------------------------------------------------------ the drowned mine

	/** The Styx stands in a flooded pit's galleries, shaft and cavern up to its own level (RingFluidFeature fills the open pit). */
	private static boolean flood(WorldGenLevel level, BlockPos.MutableBlockPos pos, GreedTerrain.Pit p, int x, int z) {
		boolean placed = false;
		int bottom = (int) Math.floor(p.caveY() - 20);
		for (int y = Math.min(p.waterLevel - 1, (int) p.top); y >= bottom; y--) {
			BlockState here = level.getBlockState(pos.set(x, y, z));
			if (here.isAir()) {
				level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
				placed = true;
			} else if (here.hasProperty(BlockStateProperties.WATERLOGGED) && !here.getValue(BlockStateProperties.WATERLOGGED)) {
				level.setBlock(pos, here.setValue(BlockStateProperties.WATERLOGGED, true), 2);
			}
		}
		return placed;
	}

	// ------------------------------------------------------------------ helpers

	/** Places into air (or the pit's water) only, waterlogged where it stands in water. */
	private static boolean put(WorldGenLevel level, BlockPos pos, BlockState state, GreedTerrain.Pit p) {
		BlockState here = level.getBlockState(pos);
		boolean wet = here.getFluidState().is(Fluids.WATER) || p.flooded && pos.getY() < p.waterLevel;
		if (!here.isAir() && !wet) {
			return false;
		}
		if (wet && state.is(Blocks.COBWEB)) {
			return false;
		}
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			state = state.setValue(BlockStateProperties.WATERLOGGED, wet);
		}
		level.setBlock(pos, state, 2);
		return true;
	}

	/** Places whatever is there (rock or air): the shaft's timbers. */
	private static boolean set(WorldGenLevel level, BlockPos pos, BlockState state, GreedTerrain.Pit p) {
		level.setBlock(pos, state, 2);
		return true;
	}

	private static double chance(long seed, int salt) {
		return InfernoGeometry.hash01((int) seed, (int) (seed >> 32) ^ salt, 4601 + salt);
	}
}
