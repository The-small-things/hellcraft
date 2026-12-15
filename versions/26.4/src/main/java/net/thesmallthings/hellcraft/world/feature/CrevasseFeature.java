package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AbstractCrystalClusterBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.SecretWays;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.Spine;
import net.thesmallthings.hellcraft.world.Zone;
import net.thesmallthings.hellcraft.world.terrain.TreacheryTerrain;

/**
 * Cocytus's crevasses (26.4): a narrow cleft in the lake's ice, 4 to 9 deep, lidded with 26.4's brittle ice, which cracks
 * and gives way under whoever walks on it (players always; monsters only with mob griefing on). Icicles hang under the lid
 * (they fall when it goes), the floor is powder snow that swallows the fallen (no fall damage, but the cold of Cocytus and
 * the snow's own freezing together), and ice crystals glow down there, a faint light through the grey, cracked lid: the tell.
 * Kept off the roads, the Rests, the lairs, the braziers, the Spines, the secret ways and Lucifer's pit.
 */
public record CrevasseFeature() implements Feature {
	public static final CrevasseFeature INSTANCE = new CrevasseFeature();
	public static final MapCodec<CrevasseFeature> CODEC = MapCodec.unit(INSTANCE);

	private static final BlockState LID = Blocks.BRITTLE_ICE.defaultBlockState();
	private static final BlockState WALL = Blocks.PACKED_ICE.defaultBlockState();
	private static final BlockState SNOW = Blocks.POWDER_SNOW.defaultBlockState();
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	private static final BlockState CRYSTAL = Blocks.ICE_CRYSTAL.defaultBlockState().setValue(AbstractCrystalClusterBlock.FACING, Direction.UP);

	@Override
	public MapCodec<CrevasseFeature> codec() {
		return CODEC;
	}

	/** True where no crevasse may open: what is built on the ice, and the ways across it. */
	static boolean keepOut(int x, int z) {
		double r = Math.sqrt((double) x * x + (double) z * z);
		Zone zone = InfernoGeometry.zoneAt(x, z);
		if (zone != Zone.COCYTUS && zone != Zone.JUDECCA || r < InfernoGeometry.PIT_RADIUS + 40
				|| r > InfernoGeometry.outerRadius(Zone.COCYTUS) - 20) {
			return true;
		}
		if (InfernoGeometry.nearLair(x, z, InfernoGeometry.LAIR_CLEARANCE + 10)
				|| InfernoGeometry.nearRoad(x, z, InfernoGeometry.ROAD_PADDING + 6)
				|| BrazierFeature.near(x, z, 8) || Spine.onSpine(x, z, 12) || SecretWays.near(x, z, 14) || !TreacheryTerrain.openIce(x, z)) {
			return true;
		}
		ShrineSites.Site rest = ShrineSites.nearest(x, z);
		return rest != null && (rest.x() - x) * (rest.x() - x) + (rest.z() - z) * (rest.z() - z) < 28 * 28;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int length = 8 + random.nextInt(9);
		double angle = random.nextDouble() * Math.PI;
		double dx = Math.cos(angle);
		double dz = Math.sin(angle);
		// the whole cleft, both ends and its middle, must be clear (a neighbouring chunk's road or brazier may come later)
		for (int k = -1; k <= 1; k++) {
			if (keepOut((int) Math.round(origin.getX() + dx * k * length / 2.0), (int) Math.round(origin.getZ() + dz * k * length / 2.0))) {
				return false;
			}
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean placed = false;
		// along the cleft: wider and deeper in the middle, closing to a crack at each end
		for (double s = -length / 2.0; s <= length / 2.0; s += 0.5) {
			double t = 1.0 - Math.abs(s) / (length / 2.0);
			double half = 0.4 + 1.1 * Math.sin(t * Math.PI / 2);
			int depth = 4 + (int) Math.round(5 * t);
			for (double w = -half; w <= half; w += 0.5) {
				int x = (int) Math.floor(origin.getX() + 0.5 + dx * s - dz * w);
				int z = (int) Math.floor(origin.getZ() + 0.5 + dz * s + dx * w);
				if (keepOut(x, z)) {
					continue; // the cleft closes before a brazier, a road or a Rest between the points checked above
				}
				placed |= column(level, random, pos, x, z, depth, Math.abs(w) > half - 0.6);
			}
		}
		return placed;
	}

	/** One column of the cleft: the lid at the surface, air beneath, powder snow at the bottom on packed ice. */
	private static boolean column(WorldGenLevel level, RandomSource random, BlockPos.MutableBlockPos pos, int x, int z, int depth, boolean edge) {
		int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
		BlockState surface = level.getBlockState(pos.set(x, top, z));
		// only the lake's own ice (a column already cut has its lid: left as it is)
		if (!(surface.is(Blocks.PACKED_ICE) || surface.is(Blocks.BLUE_ICE) || surface.is(Blocks.SNOW_BLOCK) || surface.is(Blocks.ICE))) {
			return false;
		}
		int floor = top - depth;
		level.setBlock(pos.set(x, top, z), LID, 2);
		for (int y = top - 1; y > floor; y--) {
			level.setBlock(pos.set(x, y, z), AIR, 2);
		}
		// the snow lies one or two deep, on packed ice that holds the walls up
		level.setBlock(pos.set(x, floor, z), SNOW, 2);
		if (depth >= 7) {
			level.setBlock(pos.set(x, floor - 1, z), SNOW, 2);
			level.setBlock(pos.set(x, floor - 2, z), WALL, 2);
		} else {
			level.setBlock(pos.set(x, floor - 1, z), WALL, 2);
		}
		if (edge) {
			// along the walls: a crystal on a ledge of ice above the snow
			if (random.nextInt(5) == 0 && depth >= 6) {
				level.setBlock(pos.set(x, floor, z), WALL, 2);
				level.setBlock(pos.set(x, floor + 1, z), CRYSTAL, 2);
			}
		} else if (random.nextInt(3) == 0 && depth >= 5) {
			// icicles under the lid, one or two long
			boolean two = depth >= 7 && random.nextBoolean();
			if (two) {
				level.setBlock(pos.set(x, top - 1, z), icicle(SpeleothemThickness.FRUSTUM), 2);
				level.setBlock(pos.set(x, top - 2, z), icicle(SpeleothemThickness.TIP), 2);
			} else {
				level.setBlock(pos.set(x, top - 1, z), icicle(SpeleothemThickness.TIP), 2);
			}
		}
		return true;
	}

	/**
	 * /hellcraft debug test crevasse: in the chunks round the braziers east of the pit (the brazier test generates them), the
	 * crevasses found have a brittle lid over open air and powder snow at the bottom, and none opened by a brazier.
	 */
	public static String selfTest(net.minecraft.server.level.ServerLevel level) {
		int lids = 0;
		int sound = 0;
		int byBrazier = 0;
		String where = "";
		java.util.Set<Long> seen = new java.util.HashSet<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int cx = Math.floorDiv((int) InfernoGeometry.scaled(150), BrazierFeature.CELL); cx <= Math.floorDiv((int) InfernoGeometry.scaled(380), BrazierFeature.CELL); cx++) {
			for (int cz = -2; cz <= 1; cz++) {
				int[] at = BrazierFeature.site(cx, cz);
				if (at == null || !seen.add(((long) (at[0] >> 4) << 32) ^ ((at[1] >> 4) & 0xFFFFFFFFL))) {
					continue;
				}
				level.getChunk(at[0] >> 4, at[1] >> 4);
				for (int x = at[0] & ~15; x <= (at[0] | 15); x++) {
					for (int z = at[1] & ~15; z <= (at[1] | 15); z++) {
						int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
						for (int dy = 0; dy >= -1; dy--) {
							if (!level.getBlockState(pos.set(x, top + dy, z)).is(Blocks.BRITTLE_ICE)) {
								continue;
							}
							lids++;
							if (BrazierFeature.near(x, z, 6)) {
								byBrazier++;
							}
							int y = top + dy - 1;
							while (y > top - 14 && !level.getBlockState(pos.set(x, y, z)).is(Blocks.POWDER_SNOW) && (level.getBlockState(pos).isAir()
									|| level.getBlockState(pos).is(Blocks.ICICLE))) {
								y--;
							}
							if (y < top + dy - 3 && level.getBlockState(pos.set(x, y, z)).is(Blocks.POWDER_SNOW)) {
								sound++;
								where = x + " " + (top + dy) + " " + z;
							}
							break;
						}
					}
				}
			}
		}
		boolean ok = lids > 0 && sound * 2 >= lids && byBrazier == 0;
		return (ok ? "Crevasse OK: " : "Crevasse FAILED: ") + lids + " brittle lids near the braziers, " + sound + " over a drop to powder snow, "
				+ byBrazier + " by a brazier" + (where.isEmpty() ? "" : " (one at " + where + ")");
	}

	private static BlockState icicle(SpeleothemThickness thickness) {
		return Blocks.ICICLE.defaultBlockState().setValue(SpeleothemBlock.TIP_DIRECTION, Direction.DOWN).setValue(SpeleothemBlock.THICKNESS, thickness);
	}
}
