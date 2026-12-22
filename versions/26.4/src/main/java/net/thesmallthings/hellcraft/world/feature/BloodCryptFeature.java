package net.thesmallthings.hellcraft.world.feature;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.storage.loot.LootTable;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.BloodAltar;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * A Blood Crypt (3.7): a buried crypt of deepslate deep under the circles. A vaulted hall with a forgotten Blood Altar
 * in its middle (a real one: right-click it to remember it for travel), bone pillars and hanging soul lanterns; four
 * passages lead to four rooms, shuffled: a tomb (skulls in the wall niches, a chest), an ossuary (heaps of bone, a
 * chest), a skeleton spawner's room (a chest) and a vein room whose walls glitter with Blood Ore.
 *
 * <p>The whole crypt is built at once round the middle of its chunk ({@link #HALF} each way), inside the 3x3 chunks a
 * feature may touch. Where a cave already runs through a wall, the wall is often left open: that is how players find
 * the way in. Rare: about one chunk in {@code rarity} (gen_worldgen.py), and never under a lair or near the pit.
 */
public record BloodCryptFeature() implements Feature {
	public static final BloodCryptFeature INSTANCE = new BloodCryptFeature();
	public static final MapCodec<BloodCryptFeature> CODEC = MapCodec.unit(INSTANCE);
	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, HellcraftMod.id("chests/blood_crypt"));

	/** The crypt reaches this far from its middle (the side rooms' far walls). */
	public static final int HALF = 21;
	/** Rock left over the crypt's roof at the least. */
	private static final int COVER = 12;
	/** Kept above the depth where carvers flood open air with lava. */
	private static final int LOWEST_FLOOR = -46;

	private enum Room { TOMB, OSSUARY, SPAWNER, VEIN }

	/** The hall's four bone pillars. */
	private static final int[][] PILLARS = {{-3, -3}, {-3, 3}, {3, -3}, {3, 3}};

	/** What a crypt was built with (for the self-test). */
	public record Built(int altars, int spawners, int chests, int ores) {
	}

	@Override
	public MapCodec<BloodCryptFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int cx = (origin.getX() & ~15) + 8;
		int cz = (origin.getZ() & ~15) + 8;
		if (InfernoGeometry.nearLair(cx, cz, InfernoGeometry.LAIR_CLEARANCE + 80)) {
			return false;
		}
		double pit = InfernoGeometry.PIT_RADIUS + 60;
		if ((double) cx * cx + (double) cz * cz < pit * pit) {
			return false;
		}
		int surface = Integer.MAX_VALUE;
		for (int[] s : new int[][]{{0, 0}, {-HALF, -HALF}, {-HALF, HALF}, {HALF, -HALF}, {HALF, HALF}, {0, HALF}, {0, -HALF}, {HALF, 0}, {-HALF, 0}}) {
			surface = Math.min(surface, level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, cx + s[0], cz + s[1]));
		}
		int floor = Math.max(LOWEST_FLOOR, surface - 28 - random.nextInt(24));
		if (floor + 8 + COVER > surface) {
			return false;
		}
		build(level, random, new BlockPos(cx, floor, cz));
		return true;
	}

	/** Builds a crypt with its hall's floor centred on {@code at}. */
	public static Built build(WorldGenLevel level, RandomSource random, BlockPos at) {
		Ctx c = new Ctx(level, random, at);
		// the hall: 11x11 inside, a vaulted roof
		c.box(-6, 6, -6, 6, 0, 7, (x, z, y) -> hall(c, x, z, y));
		// the altar: a respawn anchor on crying obsidian, a Blood Altar like any other
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				c.set(dx, 0, dz, Blocks.CRYING_OBSIDIAN.defaultBlockState());
			}
		}
		c.set(0, 1, 0, Blocks.RESPAWN_ANCHOR.defaultBlockState());
		c.altars++;
		for (int[] p : PILLARS) {
			for (int y = 1; y <= 6; y++) {
				c.set(p[0], y, p[1], Blocks.BONE_BLOCK.defaultBlockState());
			}
			c.set(p[0] + Integer.signum(-p[0]), 1, p[1], candles(random));
		}
		for (int[] p : new int[][]{{0, -3}, {0, 3}, {-3, 0}, {3, 0}}) {
			c.set(p[0], 6, p[1], Blocks.IRON_CHAIN.defaultBlockState());
			c.set(p[0], 5, p[1], Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
		List<Room> rooms = new ArrayList<>(List.of(Room.values()));
		Collections.shuffle(rooms, new java.util.Random(random.nextLong()));
		Direction[] sides = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
		for (int i = 0; i < 4; i++) {
			passage(c, sides[i]);
			room(c, sides[i], rooms.get(i));
		}
		return new Built(c.altars, c.spawners, c.chests, c.ores);
	}

	/** The hall's own stone at a place in it: its floor, walls and vaulted roof (null inside it). */
	private static BlockState hall(Ctx c, int x, int z, int y) {
		int edge = Math.max(Math.abs(x), Math.abs(z));
		if (y == 0) {
			return c.floor();
		}
		return edge == 6 || y == 7 || edge == 5 && y == 6 ? c.wall() : null;
	}

	/** A passage 3 wide and 4 high from the hall's wall to the room's. */
	private static void passage(Ctx c, Direction side) {
		c.along(side, 6, 13, -2, 2, 0, 5, (a, b, y) -> {
			if (y == 0) {
				return c.floor();
			}
			if (Math.abs(b) == 2 || y == 5) {
				return c.wall();
			}
			return c.random.nextInt(14) == 0 && y == 4 ? Blocks.COBWEB.defaultBlockState() : null;
		});
	}

	/** A room 7x7 inside, centred 17 out from the middle. */
	private static void room(Ctx c, Direction side, Room kind) {
		c.along(side, 13, 21, -4, 4, 0, 6, (a, b, y) -> {
			int ra = a - 17;
			boolean wall = Math.abs(ra) == 4 || Math.abs(b) == 4;
			if (y == 0) {
				return kind == Room.OSSUARY && c.random.nextInt(3) == 0 ? Blocks.BONE_BLOCK.defaultBlockState() : c.floor();
			}
			if (y == 6) {
				return c.wall();
			}
			if (wall) {
				// the doorway from the passage
				if (ra == -4 && Math.abs(b) <= 1 && y <= 4) {
					return null;
				}
				if (kind == Room.VEIN && c.random.nextInt(3) == 0) {
					c.ores++;
					return c.y(y) < 0 ? HellBlocks.DEEPSLATE_BLOOD_ORE.defaultBlockState() : HellBlocks.BLOOD_ORE.defaultBlockState();
				}
				if (kind == Room.TOMB && niche(ra, b, y)) {
					backNiche(c, side, a, b, y);
					return Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, lookingInto(side, ra, b));
				}
				return c.wall();
			}
			if (kind == Room.OSSUARY && y == 1 && c.random.nextInt(5) == 0) {
				return Blocks.BONE_BLOCK.defaultBlockState();
			}
			if (y >= 4 && c.random.nextInt(kind == Room.TOMB ? 8 : 18) == 0) {
				return Blocks.COBWEB.defaultBlockState();
			}
			return null;
		});
		// what stands in it
		switch (kind) {
			case SPAWNER -> {
				BlockPos pos = c.at(side, 17, 0, 1);
				c.level.setBlock(pos, Blocks.SPAWNER.defaultBlockState(), 2);
				if (c.level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner) {
					spawner.setEntityId(EntityTypes.SKELETON, c.random);
					c.spawners++;
				}
				chest(c, side, 20, 2);
			}
			case TOMB -> chest(c, side, 20, 0);
			case OSSUARY -> chest(c, side, 20, -2);
			case VEIN -> {
				c.level.setBlock(c.at(side, 17, 0, 1), candles(c.random), 2);
				c.level.setBlock(c.at(side, 19, -2, 1), candles(c.random), 2);
			}
		}
		// a lantern over the doorway
		c.level.setBlock(c.at(side, 14, 0, 5), Blocks.IRON_CHAIN.defaultBlockState(), 2);
		c.level.setBlock(c.at(side, 14, 0, 4), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 2);
	}

	/** True where a tomb's wall has a skull in a niche: every other block of its two rows, but not the corners or the door's wall. */
	private static boolean niche(int ra, int b, int y) {
		return (y == 2 || y == 4) && ((ra + b) & 1) == 0 && ra != -4 && (ra == 4) != (Math.abs(b) == 4);
	}

	/** The way a skull in a tomb's wall looks: into the room. */
	private static int lookingInto(Direction side, int ra, int b) {
		Direction out = ra == 4 ? side : b > 0 ? side.getClockWise() : side.getCounterClockWise();
		// a skull looks the opposite way to its rotation, as one set down by a player looks back at them
		return RotationSegment.convertToSegment(out);
	}

	/** Stone under and behind a niche, where a cave had left the wall open: a skull never hangs in the air. */
	private static void backNiche(Ctx c, Direction side, int a, int b, int y) {
		BlockPos behind = a == 21 ? c.at(side, a + 1, b, y) : c.at(side, a, b + Integer.signum(b), y);
		for (BlockPos pos : new BlockPos[]{c.at(side, a, b, y - 1), behind}) {
			if (!c.level.getBlockState(pos).isSolidRender()) {
				c.level.setBlock(pos, c.wall(), 2);
			}
		}
	}

	private static void chest(Ctx c, Direction side, int a, int b) {
		BlockPos pos = c.at(side, a, b, 1);
		c.level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, side.getOpposite()), 2);
		RandomizableContainer.setBlockEntityLootTable(c.level, c.random, pos, LOOT);
		c.chests++;
	}

	private static BlockState candles(RandomSource random) {
		return Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + random.nextInt(4)).setValue(CandleBlock.LIT, true);
	}

	@FunctionalInterface
	private interface Shape {
		/** The block at this place, or null for open air. */
		BlockState at(int a, int b, int y);
	}

	private static final class Ctx {
		final WorldGenLevel level;
		final RandomSource random;
		final BlockPos origin;
		int altars;
		int spawners;
		int chests;
		int ores;

		Ctx(WorldGenLevel level, RandomSource random, BlockPos origin) {
			this.level = level;
			this.random = random;
			this.origin = origin;
		}

		int y(int dy) {
			return origin.getY() + dy;
		}

		BlockState floor() {
			int r = random.nextInt(10);
			return r < 6 ? Blocks.DEEPSLATE_TILES.defaultBlockState() : r < 9 ? Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState()
					: Blocks.POLISHED_DEEPSLATE.defaultBlockState();
		}

		BlockState wall() {
			int r = random.nextInt(12);
			return r < 7 ? Blocks.DEEPSLATE_BRICKS.defaultBlockState() : r < 10 ? Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState()
					: r < 11 ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Blocks.RED_NETHER_BRICKS.defaultBlockState();
		}

		void set(int dx, int dy, int dz, BlockState state) {
			level.setBlock(origin.offset(dx, dy, dz), state, 2);
		}

		/** The place {@code a} out from the middle toward {@code side}, {@code b} to its right, {@code dy} up. */
		BlockPos at(Direction side, int a, int b, int dy) {
			Direction right = side.getClockWise();
			return origin.offset(side.getStepX() * a + right.getStepX() * b, dy, side.getStepZ() * a + right.getStepZ() * b);
		}

		void box(int x0, int x1, int z0, int z1, int y0, int y1, Shape shape) {
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					for (int y = y0; y <= y1; y++) {
						put(origin.offset(x, y, z), shape.at(x, z, y), Math.max(Math.abs(x), Math.abs(z)) == Math.max(Math.abs(x0), Math.abs(z0)));
					}
				}
			}
		}

		void along(Direction side, int a0, int a1, int b0, int b1, int y0, int y1, Shape shape) {
			for (int a = a0; a <= a1; a++) {
				for (int b = b0; b <= b1; b++) {
					for (int y = y0; y <= y1; y++) {
						put(at(side, a, b, y), shape.at(a, b, y), Math.abs(b) == Math.max(Math.abs(b0), Math.abs(b1)) || a == a1);
					}
				}
			}
		}

		/**
		 * Sets one block of the crypt. An outer wall where a cave already runs is often left open (the way in); fluids
		 * are always walled off, so nothing floods.
		 */
		private void put(BlockPos pos, BlockState state, boolean outer) {
			BlockState was = level.getBlockState(pos);
			if (state == null) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
				return;
			}
			if (outer && was.isAir() && !state.is(Blocks.SKELETON_SKULL) && random.nextInt(5) < 3) {
				return;
			}
			if (was.is(Blocks.RESPAWN_ANCHOR) || was.is(Blocks.SPAWNER) || was.is(Blocks.CHEST)) {
				return;
			}
			level.setBlock(pos, state, 2);
		}
	}

	// ------------------------------------------------------------------ crypts built before 3.7.1

	/**
	 * True for a crypt whose hall was built on its side, its floor standing up as a wall through the middle and its pillars
	 * over a pit (every crypt before 3.7.1). {@code at} is its hall's floor under the altar.
	 */
	public static boolean onItsSide(BlockGetter level, BlockPos at) {
		if (!level.getBlockState(at.above()).is(Blocks.RESPAWN_ANCHOR)) {
			return false;
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (!level.getBlockState(at.offset(dx, 0, dz)).is(Blocks.CRYING_OBSIDIAN)) {
					return false;
				}
			}
		}
		for (int[] p : PILLARS) {
			if (level.getBlockState(at.offset(p[0], 1, p[1])).is(Blocks.BONE_BLOCK) && level.getBlockState(at.offset(p[0], 0, p[1])).isAir()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Sets such a crypt right where it stands: the hall gets its floor, walls and roof and loses the wall through its middle,
	 * and a tomb's skulls turn to look into the room. Only the crypt's own stone goes, and stone is only put where there is
	 * nothing, so whatever players left there stays. Its ground must be loaded {@link #HALF} + 1 round it.
	 */
	public static void setRight(ServerLevel level, BlockPos at) {
		Ctx c = new Ctx(level, level.getRandom(), at);
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, 0, -6), at.offset(6, 7, 6))) {
			int x = pos.getX() - at.getX();
			int y = pos.getY() - at.getY();
			int z = pos.getZ() - at.getZ();
			int edge = Math.max(Math.abs(x), Math.abs(z));
			// the passages' mouths are right already
			if (edge == 6 && Math.min(Math.abs(x), Math.abs(z)) <= 2 && y <= 5) {
				continue;
			}
			BlockState is = level.getBlockState(pos);
			BlockState should = hall(c, x, z, y);
			if (should == null) {
				if ((z == 0 || y == 6) && masonry(is)) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
				}
				continue;
			}
			if (!is.isAir()) {
				continue;
			}
			// a wall open to a cave: the east and west walls were built right, and the others may be a way in too
			boolean wall = edge == 6 && y > 0 && y < 7;
			if (wall && (Math.abs(x) == 6 || level.getBlockState(pos.offset(0, 0, Integer.signum(z))).isAir() && c.random.nextInt(5) < 3)) {
				continue;
			}
			level.setBlock(pos, should, 2);
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			for (int a = 14; a <= 21; a++) {
				for (int b = -4; b <= 4; b++) {
					for (int y = 2; y <= 4; y += 2) {
						BlockPos pos = c.at(side, a, b, y);
						BlockState is = level.getBlockState(pos);
						if (!is.is(Blocks.SKELETON_SKULL) || is.getValue(SkullBlock.ROTATION) != 0) {
							continue;
						}
						if (niche(a - 17, b, y)) {
							backNiche(c, side, a, b, y);
							level.setBlock(pos, is.setValue(SkullBlock.ROTATION, lookingInto(side, a - 17, b)), 2);
						} else if (a == 21 && Math.abs(b) == 4) {
							// one walled into a corner, where nobody could see it
							level.setBlock(pos, c.wall(), 2);
						}
					}
				}
			}
		}
	}

	/** The stone the crypts are built of. */
	private static boolean masonry(BlockState state) {
		return state.is(Blocks.DEEPSLATE_TILES) || state.is(Blocks.CRACKED_DEEPSLATE_TILES) || state.is(Blocks.POLISHED_DEEPSLATE)
				|| state.is(Blocks.DEEPSLATE_BRICKS) || state.is(Blocks.CRACKED_DEEPSLATE_BRICKS) || state.is(Blocks.CHISELED_DEEPSLATE)
				|| state.is(Blocks.RED_NETHER_BRICKS);
	}

	/** What is out of place in a crypt: things that don't stand on anything, and skulls that look at a wall (for the tests). */
	public static String outOfPlace(BlockGetter level, BlockPos at) {
		int loose = 0;
		int astray = 0;
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-HALF, 1, -HALF), at.offset(HALF, 6, HALF))) {
			BlockState is = level.getBlockState(pos);
			boolean skull = is.is(Blocks.SKELETON_SKULL);
			if (!skull && !is.is(Blocks.CANDLE) && !is.is(Blocks.BONE_BLOCK) && !is.is(Blocks.CHEST) && !is.is(Blocks.SPAWNER)) {
				continue;
			}
			if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
				loose++;
			}
			if (skull && RotationSegment.convertToDirection(is.getValue(SkullBlock.ROTATION))
					.map(d -> level.getBlockState(pos.relative(d)).isSolidRender()).orElse(true)) {
				astray++;
			}
		}
		return "loose=" + loose + " astray=" + astray;
	}

	/** For the smoke test: builds a crypt deep under the given column and checks what it holds. */
	public static String selfTest(ServerLevel level, int x, int z) {
		level.getChunk(x >> 4, z >> 4);
		int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
		BlockPos at = new BlockPos(x, Math.max(LOWEST_FLOOR, surface - 40), z);
		Built built = build(level, RandomSource.create(42L), at);
		boolean altar = BloodAltar.isAltar(level, at.above());
		return "Blood crypt test: at " + at.getX() + " " + at.getY() + " " + at.getZ() + "; altar=" + altar + " spawners=" + built.spawners()
				+ " chests=" + built.chests() + " ores=" + (built.ores() > 0)
				+ "; blood ore item=" + (HellBlocks.BLOOD_ORE.asItem() == net.thesmallthings.hellcraft.blood.HellItems.BLOOD_ORE) + "; " + outOfPlace(level, at);
	}
}
