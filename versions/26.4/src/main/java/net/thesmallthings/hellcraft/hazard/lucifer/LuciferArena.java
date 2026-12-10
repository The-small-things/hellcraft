package net.thesmallthings.hellcraft.hazard.lucifer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

import java.util.HashMap;
import java.util.Map;

/**
 * The pit at 0,0 and the ring of ice that seals it during the fight. The pit can't be dug out by hand
 * (ever), and during a fight whatever explosions and the Emperor tear out of it freezes back.
 */
final class LuciferArena {
	private LuciferArena() {
	}

	/** Players and targets count as "in the arena" inside this horizontal radius (the pit's level floor and a little more). */
	static final double RADIUS = InfernoGeometry.PIT_FLAT + 2;
	private static final double WALL_INNER = RADIUS + 1;
	private static final double WALL_OUTER = RADIUS + 3;
	private static final int WALL_HEIGHT = 9;
	/** The protected cylinder: the pit, its seal and its ice pillars. */
	private static final double PROTECTED_RADIUS = InfernoGeometry.PIT_RADIUS + 2;
	private static final int PROTECTED_TOP = InfernoGeometry.PIT_FLOOR_Y + 24;
	/** The ice pillars to hide behind from his wingbeat: how many, how far out, how tall. */
	private static final int PILLARS = 6;
	private static final double PILLAR_RING = 27.0;
	private static final int PILLAR_HEIGHT = 7;

	/**
	 * The pit's floor: the most common ground height round the centre, so one hole (a cave, something dug) can't put
	 * Lucifer down a shaft.
	 */
	static int floorY(ServerLevel level) {
		Map<Integer, Integer> counts = new HashMap<>();
		for (int x = -12; x <= 12; x += 4) {
			for (int z = -12; z <= 12; z += 4) {
				counts.merge(groundY(level, x, z), 1, Integer::sum);
			}
		}
		int best = InfernoGeometry.PIT_FLOOR_Y;
		int most = 0;
		for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
			if (e.getValue() > most || e.getValue() == most && e.getKey() > best) {
				best = e.getKey();
				most = e.getValue();
			}
		}
		return best;
	}

	/**
	 * Fills every hole in the pit's floor with ice (inside the arena), so nothing and nobody can hide down one. Returns
	 * how many blocks it filled.
	 */
	static int fillHoles(ServerLevel level, int floorY) {
		int r = (int) RADIUS;
		int filled = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				if (!inside(x + 0.5, z + 0.5)) {
					continue;
				}
				for (int y = floorY - 6; y < floorY; y++) {
					pos.set(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (state.isAir() || state.canBeReplaced() || !state.getFluidState().isEmpty()) {
						level.setBlock(pos, Blocks.PACKED_ICE.defaultBlockState(), 3);
						filled++;
					}
				}
			}
		}
		if (filled > 0) {
			HellcraftMod.LOGGER.info("Filled {} holes in Lucifer's pit", filled);
		}
		return filled;
	}

	/**
	 * The first free block above the pit's ground at a column. The heightmap can't be used here: the
	 * Mountain of Purgatory floats over the pit, so the scan starts just above the pit's rim.
	 */
	static int groundY(ServerLevel level, int x, int z) {
		level.getChunk(x >> 4, z >> 4);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = InfernoGeometry.PIT_FLOOR_Y + 32; y > level.getMinY(); y--) {
			pos.set(x, y, z);
			if (level.getBlockState(pos).isSolid()) {
				return y + 1;
			}
		}
		return InfernoGeometry.PIT_FLOOR_Y;
	}

	static boolean inside(double x, double z) {
		return x * x + z * z < RADIUS * RADIUS;
	}

	private static boolean wallColumn(int x, int z) {
		double d = Math.sqrt((x + 0.5) * (x + 0.5) + (z + 0.5) * (z + 0.5));
		return d >= WALL_INNER && d < WALL_OUTER;
	}

	static void seal(ServerLevel level) {
		int r = (int) WALL_OUTER + 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				if (!wallColumn(x, z)) {
					continue;
				}
				int ground = groundY(level, x, z);
				for (int y = ground; y < ground + WALL_HEIGHT; y++) {
					pos.set(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (state.isAir() || state.canBeReplaced()) {
						level.setBlock(pos, Blocks.ICE.defaultBlockState(), 3);
					}
				}
			}
		}
		HellState state = HellState.get(level.getServer());
		state.arenaSealed = true;
		state.setDirty();
	}

	static void unseal(ServerLevel level) {
		int r = (int) WALL_OUTER + 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				if (!wallColumn(x, z)) {
					continue;
				}
				level.getChunk(x >> 4, z >> 4);
				for (int y = level.getMinY() + 5; y < 40; y++) {
					pos.set(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (state.is(Blocks.ICE) || state.is(Blocks.WATER)) {
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
		}
		HellState state = HellState.get(level.getServer());
		state.arenaSealed = false;
		state.setDirty();
		HellcraftMod.LOGGER.info("Arena unsealed");
	}

	/**
	 * Keeps (or stops keeping) the pit's chunks loaded. While he fights, Lucifer must never unload,
	 * e.g. when every player has died and respawned at the rim thousands of blocks away.
	 */
	static void forceLoad(ServerLevel level, boolean forced) {
		int c = ((int) WALL_OUTER >> 4) + 1;
		for (int cx = -c; cx < c; cx++) {
			for (int cz = -c; cz < c; cz++) {
				level.setChunkForced(cx, cz, forced);
			}
		}
	}

	/** True for the ice of the seal while a fight is on (it can't be broken). */
	static boolean isSealBlock(ServerLevel level, BlockPos pos) {
		return HellState.get(level.getServer()).arenaSealed && wallColumn(pos.getX(), pos.getZ()) && level.getBlockState(pos).is(Blocks.ICE);
	}

	/**
	 * The pit's own ice (floor, seal and pillars) can't be broken by hand (creative players excepted).
	 * Anything players build down there they can still take away again.
	 */
	static boolean isProtected(ServerLevel level, BlockPos pos) {
		if (!inProtectedArea(pos)) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		return state.is(Blocks.ICE) || pillarIce(state);
	}

	static boolean inProtectedArea(BlockPos pos) {
		double x = pos.getX() + 0.5;
		double z = pos.getZ() + 0.5;
		return x * x + z * z <= PROTECTED_RADIUS * PROTECTED_RADIUS && pos.getY() <= PROTECTED_TOP;
	}

	/** Where pillar k stands (x, z). */
	static int[] pillar(int k) {
		double a = Math.PI / 6 + k * Math.PI * 2 / PILLARS;
		return new int[]{(int) Math.round(Math.cos(a) * PILLAR_RING), (int) Math.round(Math.sin(a) * PILLAR_RING)};
	}

	/**
	 * A pillar's block: blue ice at its heart, packed-ice bricks round it (26.4), banded with carved ice every fourth course
	 * and at its crown.
	 */
	private static BlockState pillarBlock(int dx, int dz, int course, int top) {
		if (dx == 0 && dz == 0) {
			return Blocks.BLUE_ICE.defaultBlockState();
		}
		return course % 4 == 3 || course == top - 1 ? Blocks.CHISELED_PACKED_ICE.defaultBlockState() : Blocks.PACKED_ICE_BRICKS.defaultBlockState();
	}

	/** True for any block the pillars are made of (old pillars were packed ice). */
	private static boolean pillarIce(BlockState state) {
		return state.is(Blocks.BLUE_ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.PACKED_ICE_BRICKS) || state.is(Blocks.CHISELED_PACKED_ICE);
	}

	/** Raises the ice pillars round the ring (3 by 3, blue ice inside packed-ice bricks). */
	static void raisePillars(ServerLevel level, int floorY) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int k = 0; k < PILLARS; k++) {
			int[] p = pillar(k);
			int top = PILLAR_HEIGHT - (k % 2);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					for (int y = floorY; y < floorY + top; y++) {
						pos.set(p[0] + dx, y, p[1] + dz);
						if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty()) {
							continue;
						}
						level.setBlock(pos, pillarBlock(dx, dz, y - floorY, top), 3);
					}
				}
			}
		}
	}

	/** Takes the pillars away again (the fight is over). */
	static void lowerPillars(ServerLevel level, int floorY) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int k = 0; k < PILLARS; k++) {
			int[] p = pillar(k);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					for (int y = floorY; y < floorY + PILLAR_HEIGHT; y++) {
						pos.set(p[0] + dx, y, p[1] + dz);
						BlockState state = level.getBlockState(pos);
						if (pillarIce(state)) {
							level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
						}
					}
				}
			}
		}
	}

	/** Remembers every solid block of the pit so that {@link #heal} can put back what the fight destroys. */
	static Map<Long, BlockState> snapshot(ServerLevel level) {
		Map<Long, BlockState> blocks = new HashMap<>();
		int r = (int) PROTECTED_RADIUS;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				pos.set(x, PROTECTED_TOP, z);
				if (!inProtectedArea(pos)) {
					continue;
				}
				for (int y = InfernoGeometry.PIT_FLOOR_Y - 8; y <= PROTECTED_TOP; y++) {
					pos.set(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (!state.isAir() && !state.canBeReplaced()) {
						blocks.put(pos.asLong(), state);
					}
				}
			}
		}
		return blocks;
	}

	/** Refreezes every remembered block that was blown or broken away. Returns how many came back. */
	static int heal(ServerLevel level, Map<Long, BlockState> blocks) {
		int healed = 0;
		for (Map.Entry<Long, BlockState> e : blocks.entrySet()) {
			BlockPos pos = BlockPos.of(e.getKey());
			BlockState now = level.getBlockState(pos);
			if (now == e.getValue() || !(now.isAir() || now.canBeReplaced())) {
				continue;
			}
			if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty()) {
				// never freeze anyone inside a block; try again next time
				continue;
			}
			level.setBlock(pos, e.getValue(), 3);
			if (healed++ < 24) {
				level.sendParticles(ParticleTypes.SNOWFLAKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0.0);
			}
		}
		return healed;
	}
}
