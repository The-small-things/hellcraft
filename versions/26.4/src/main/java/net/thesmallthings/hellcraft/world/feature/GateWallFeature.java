package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.util.Inscriptions;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

import java.util.List;

/**
 * The Gate of Hell: a black ring wall around the Vestibule and Acheron, crowned with towers of soul
 * fire and pierced by twelve gates, each bearing Dante's inscription. Placed in the last decoration
 * step so it cuts through the Dark Wood's trees rather than being swallowed by them.
 */
public record GateWallFeature() implements Feature {
	public static final GateWallFeature INSTANCE = new GateWallFeature();
	public static final MapCodec<GateWallFeature> CODEC = MapCodec.unit(INSTANCE);

	@Override
	public MapCodec<GateWallFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int x0 = origin.getX() & ~15;
		int z0 = origin.getZ() & ~15;
		double r = Math.sqrt((x0 + 8.0) * (x0 + 8.0) + (z0 + 8.0) * (z0 + 8.0));
		if (!InfernoGeometry.nearGateWall(r, 16)) {
			return false;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean placed = false;
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = x0 + dx;
				int z = z0 + dz;
				InfernoGeometry.WallPart part = InfernoGeometry.gateWallAt(x, z);
				if (part == InfernoGeometry.WallPart.NONE) {
					continue;
				}
				int ground = groundAt(level, x, z);
				int top = ground + (part == InfernoGeometry.WallPart.TOWER ? InfernoGeometry.GATE_TOWER_HEIGHT : InfernoGeometry.GATE_WALL_HEIGHT);
				for (int y = ground - 3; y <= top; y++) {
					pos.set(x, y, z);
					if (part == InfernoGeometry.WallPart.GATE) {
						if (y == ground - 1) {
							level.setBlock(pos, Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 2);
							continue;
						}
						if (y >= ground && y < ground + InfernoGeometry.GATE_OPENING_HEIGHT) {
							level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
							continue;
						}
						if (y == ground + InfernoGeometry.GATE_OPENING_HEIGHT) {
							level.setBlock(pos, Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState(), 2);
							continue;
						}
					}
					level.setBlock(pos, stone(random), 2);
				}
				if (part == InfernoGeometry.WallPart.TOWER) {
					pos.set(x, top, z);
					level.setBlock(pos, Blocks.SOUL_SOIL.defaultBlockState(), 2);
					pos.set(x, top + 1, z);
					level.setBlock(pos, Blocks.SOUL_FIRE.defaultBlockState(), 2);
				} else if (part == InfernoGeometry.WallPart.WALL && ((x + z) & 1) == 0) {
					pos.set(x, top + 1, z);
					level.setBlock(pos, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
				}
				clearTreesAbove(level, pos, x, z, top + 2);
				placed = true;
			}
		}
		for (int k = 0; k < InfernoGeometry.GATE_COUNT; k++) {
			try {
				int[] spot = InfernoGeometry.gateSignSpot(k);
				if (spot[0] >> 4 == x0 >> 4 && spot[1] >> 4 == z0 >> 4) {
					placeLanterns(level, spot[0], spot[1], InfernoGeometry.gateAngle(k));
				}
				double[] words = InfernoGeometry.gateInscriptionSpot(k);
				if ((int) Math.floor(words[0]) >> 4 == x0 >> 4 && (int) Math.floor(words[1]) >> 4 == z0 >> 4) {
					placeInscription(level, words);
				}
				placeSkulls(level, words, x0, z0);
			} catch (RuntimeException e) {
				// decoration must never break chunk generation
				HellcraftMod.LOGGER.warn("Could not place the inscription at gate {}", k, e);
			}
		}
		return placed;
	}

	/** Solid ground under any trees or giant mushrooms. */
	private static int groundAt(WorldGenLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
		while (pos.getY() > level.getMinY() + 5) {
			BlockState state = level.getBlockState(pos);
			boolean plant = state.isAir() || state.canBeReplaced() || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
					|| state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.RED_MUSHROOM_BLOCK);
			if (!plant) {
				break;
			}
			pos.move(0, -1, 0);
		}
		return pos.getY() + 1;
	}

	private static void clearTreesAbove(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int from) {
		for (int y = from; y < from + 30; y++) {
			pos.set(x, y, z);
			BlockState state = level.getBlockState(pos);
			if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			}
		}
	}

	/** Two soul lanterns either side of the way up to gate k, just outside it. */
	private static void placeLanterns(WorldGenLevel level, int x, int z, double angle) {
		for (int side = -1; side <= 1; side += 2) {
			double tx = -Math.sin(angle) * side * 2;
			double tz = Math.cos(angle) * side * 2;
			BlockPos lamp = new BlockPos((int) Math.round(x + tx), groundAt(level, (int) Math.round(x + tx), (int) Math.round(z + tz)),
					(int) Math.round(z + tz));
			level.setBlock(lamp, Blocks.POLISHED_BLACKSTONE_BRICK_WALL.defaultBlockState(), 2);
			level.setBlock(lamp.above(), Blocks.SOUL_LANTERN.defaultBlockState(), 2);
		}
	}

	/** The words' colours: old blood for the opening lines, fresh for the warning, ash for what it means. */
	private static final int OLD_BLOOD = 0x8A2416;
	private static final int FRESH_BLOOD = 0xD0180E;
	private static final int ASH = 0xA89C92;

	/**
	 * Dante's inscription over a gate (Inferno III), set flat on the wall's outer face above the opening in glowing
	 * letters, for everyone walking up from the Dark Wood: the poem's opening lines small and dark at the top, the warning
	 * large in fresh red, and under it, just over the lintel, what it says. Everything stays within four blocks of the
	 * centre line, between the gatehouse towers (`Gatehouses`, which stand out from the face from five blocks either
	 * side), so no line runs into their stone. Heights: the lintel's top is {@code GATE_OPENING_HEIGHT + 1} over the
	 * ground, the wall's top {@code GATE_WALL_HEIGHT}; a text display's position is the bottom middle of its text.
	 */
	private static void placeInscription(WorldGenLevel level, double[] spot) {
		double x = spot[0];
		double z = spot[1];
		float yaw = (float) spot[2];
		int ground = groundAt(level, (int) Math.floor(x), (int) Math.floor(z));
		double lintelTop = ground + InfernoGeometry.GATE_OPENING_HEIGHT + 1;
		// about 7 pixels a bold capital, 6 a small letter, 10 a line; a pixel is 1/40 of a block at scale 1
		Inscriptions.fixed(level, x, lintelTop + 0.2, z, yaw, 1.4f, List.of(
				Component.literal("Abandon all hope,").withStyle(s -> s.withColor(ASH).withItalic(true)),
				Component.literal("ye who enter here.").withStyle(s -> s.withColor(ASH).withItalic(true))));
		Inscriptions.fixed(level, x, lintelTop + 1.2, z, yaw, 2.9f, List.of(
				Component.literal("LASCIATE OGNE").withStyle(s -> s.withColor(FRESH_BLOOD).withBold(true)),
				Component.literal("SPERANZA,").withStyle(s -> s.withColor(FRESH_BLOOD).withBold(true)),
				Component.literal("VOI CH'INTRATE").withStyle(s -> s.withColor(FRESH_BLOOD).withBold(true))));
		Inscriptions.fixed(level, x, lintelTop + 3.75, z, yaw, 1.15f, List.of(
				Component.literal("PER ME SI VA NE LA CITTÀ DOLENTE,").withStyle(s -> s.withColor(OLD_BLOOD)),
				Component.literal("PER ME SI VA NE L'ETTERNO DOLORE,").withStyle(s -> s.withColor(OLD_BLOOD)),
				Component.literal("PER ME SI VA TRA LA PERDUTA GENTE.").withStyle(s -> s.withColor(OLD_BLOOD))));
	}

	/**
	 * A row of wither skulls hung on the lintel's outer face, staring down at whoever walks in under the words: each in
	 * the open column just in front of the stone, the stone worked out from the geometry (the same corner rule the wall is
	 * built by), so it holds whichever of the two chunks is made first. Only the skulls in this chunk are set.
	 */
	private static void placeSkulls(WorldGenLevel level, double[] spot, int x0, int z0) {
		double yaw = Math.toRadians(spot[2]);
		double nx = -Math.sin(yaw);
		double nz = Math.cos(yaw);
		Direction out = Direction.getApproximateNearest(nx, 0, nz);
		int ground = Integer.MIN_VALUE;
		for (double t = -3.0; t <= 3.01; t += 2.0) {
			int bx = (int) Math.floor(spot[0] - nz * t);
			int bz = (int) Math.floor(spot[1] + nx * t);
			// step in until the next column in is stone, out while this one is
			for (int tries = 0; tries < 3; tries++) {
				if (InfernoGeometry.gateWallAt(bx, bz) != InfernoGeometry.WallPart.NONE) {
					bx += out.getStepX();
					bz += out.getStepZ();
				} else if (InfernoGeometry.gateWallAt(bx - out.getStepX(), bz - out.getStepZ()) == InfernoGeometry.WallPart.NONE) {
					bx -= out.getStepX();
					bz -= out.getStepZ();
				} else {
					break;
				}
			}
			if (bx >> 4 != x0 >> 4 || bz >> 4 != z0 >> 4 || InfernoGeometry.gateWallAt(bx, bz) != InfernoGeometry.WallPart.NONE
					|| InfernoGeometry.gateWallAt(bx - out.getStepX(), bz - out.getStepZ()) == InfernoGeometry.WallPart.NONE) {
				continue;
			}
			if (ground == Integer.MIN_VALUE) {
				ground = groundAt(level, (int) Math.floor(spot[0]), (int) Math.floor(spot[1]));
			}
			BlockPos at = new BlockPos(bx, ground + InfernoGeometry.GATE_OPENING_HEIGHT, bz);
			if (level.getBlockState(at).isAir()) {
				level.setBlock(at, Blocks.WITHER_SKELETON_WALL_SKULL.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out), 2);
			}
		}
	}

	private static BlockState stone(RandomSource random) {
		int roll = random.nextInt(20);
		if (roll < 2) {
			return Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		}
		if (roll < 5) {
			return Blocks.DEEPSLATE_TILES.defaultBlockState();
		}
		if (roll == 5) {
			return Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState();
		}
		return Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
	}
}
