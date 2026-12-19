package net.thesmallthings.hellcraft.world;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.command.Tree;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.feature.PilgrimRoadFeature;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Open sky over the Pilgrim Roads (3.7): once a chunk the roads cross is made, everything above the paving is cleared
 * away (an overhanging tree, a rock lip from a hollow, a set piece leaning in from the next chunk), and trees and other
 * growth are cleared off the ground for {@link #PADDING} blocks either side, so nothing hangs over the road. The walls
 * (the Gate of Hell and the Walls of Dis, where the roads pass through their gates), the Noble Castle (the east road runs
 * through its seven gates) and the Rests beside the roads are left alone. The set pieces themselves keep
 * {@link InfernoGeometry#ROAD_PADDING} blocks off the road as they're placed.
 *
 * <p>This runs the first time a chunk is loaded in full, not inside the road's own feature, because a tree or set piece
 * from the next chunk can be placed after this chunk's road was paved; by the time a chunk is loaded in full, every
 * neighbour that could reach into it has placed its features. The chunk is only noted while it loads (asking the level for
 * blocks then would wait on that very chunk) and cleared on a following tick; HellState.roadsCleared remembers it, so it is
 * never cleared again (player builds over the road stay) and one that unloads before its turn is cleared when it next loads.
 * Worlds made before this (wind layout 1) are never cleared.
 */
public final class RoadClearance {
	private RoadClearance() {
	}

	/** How far either side of the paving trees and growth are cleared off the ground. */
	public static final int PADDING = 3;
	/** Chunks cleared per tick at most (a few blocks each; the rest wait for the next tick). */
	private static final int PER_TICK = 16;
	/** Rests keep this much room round their altar (they stand ShrineSites.ROAD_OFFSET beside the road). */
	private static final double REST_ROOM = 9;

	private static final Set<Long> PENDING = ConcurrentHashMap.newKeySet();

	public static void register() {
		ServerChunkEvents.CHUNK_LOAD.register(Replay.chunk((level, chunk, generated) -> {
			if (!InfernoGeometry.roads() || level.dimension() != Level.OVERWORLD || !HellWorldgen.isInferno(level) || !touchesRoad(chunk.getPos())) {
				return;
			}
			HellState state = HellState.get(level.getServer());
			long key = key(chunk.getPos().x(), chunk.getPos().z());
			// only in worlds made since the roads were cleared (their wind is layout 2 too): older worlds may have builds there
			if (state.windVersion >= 2 && !state.roadsCleared.contains(key)) {
				PENDING.add(key);
			}
		}));
		ServerTickEvents.END_SERVER_TICK.register(Replay.tick(server -> {
			if (!PENDING.isEmpty()) {
				tick(server.overworld());
			}
		}));
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
	}

	private static long key(int cx, int cz) {
		return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
	}

	/** The roads run along the axes: only chunks within reach of one need looking at. */
	private static boolean touchesRoad(ChunkPos cp) {
		int x0 = cp.getMinBlockX();
		int z0 = cp.getMinBlockZ();
		int reach = (int) Math.ceil(InfernoGeometry.ROAD_HALF_WIDTH) + PADDING + 1;
		boolean nearX = x0 <= reach && x0 + 15 >= -reach;
		boolean nearZ = z0 <= reach && z0 + 15 >= -reach;
		return nearX || nearZ;
	}

	private static void tick(ServerLevel level) {
		Deque<Long> ready = new ArrayDeque<>();
		for (long packed : PENDING) {
			ready.add(packed);
			if (ready.size() >= PER_TICK) {
				break;
			}
		}
		HellState state = HellState.get(level.getServer());
		for (long packed : ready) {
			PENDING.remove(packed);
			int cx = (int) (packed >> 32);
			int cz = (int) packed;
			// a chunk gone again before its turn is noted the next time it loads in full
			if (level.hasChunk(cx, cz)) {
				clear(level, cx, cz);
				state.roadsCleared.add(packed);
				state.setDirty();
			}
		}
	}

	/** True where the road passes through something built that must stand: the walls' gates, the castle, a Rest. */
	static boolean keep(double x, double z) {
		double r = Math.sqrt(x * x + z * z);
		if (InfernoGeometry.nearGateWall(r, 10) || InfernoGeometry.nearDisWall(r, 10)) {
			return true;
		}
		if (NobleCastle.distance(x, z) < NobleCastle.GREEN + 10) {
			return true;
		}
		for (ShrineSites.Site s : ShrineSites.all()) {
			if (Math.abs(s.x() - x) < REST_ROOM + 12 && Math.abs(s.z() - z) < REST_ROOM + 12 && Math.hypot(s.x() - x, s.z() - z) < REST_ROOM) {
				return true;
			}
		}
		return false;
	}

	/** Clears one chunk's stretch of road and its padding. Returns how many blocks went. */
	static int clear(ServerLevel level, int cx, int cz) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int cleared = 0;
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = (cx << 4) + dx;
				int z = (cz << 4) + dz;
				boolean road = InfernoGeometry.onRoad(x + 0.5, z + 0.5);
				if (!road && !InfernoGeometry.nearRoad(x + 0.5, z + 0.5, PADDING) || keep(x + 0.5, z + 0.5)) {
					continue;
				}
				// (the world surface heightmap: cobwebs and the like hang above the motion-blocking one)
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				int ground = road ? PilgrimRoadFeature.surface(level, x, z) : -1;
				if (road && ground == Integer.MIN_VALUE) {
					continue;
				}
				int from = road ? ground + 1 : Math.max(level.getMinY(), (int) Math.floor(InfernoGeometry.baseHeight(x, z)) - 8);
				for (int y = from; y < top; y++) {
					BlockState state = level.getBlockState(pos.set(x, y, z));
					if (state.isAir() || !state.getFluidState().isEmpty()) {
						continue;
					}
					// on the road, everything over the paving goes (but the stair the road sets where it climbs two blocks);
					// beside it, only trees and growth
					boolean goes = road ? !(y == ground + 1 && state.getBlock() instanceof StairBlock) : PilgrimRoadFeature.overgrowth(state)
							&& !state.canBeReplaced() && !state.is(BlockTags.FLOWERS);
					if (goes) {
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
						cleared++;
					}
				}
			}
		}
		return cleared;
	}

	/**
	 * For the smoke test: every column of the east road in the loaded chunks has open sky over its paving (nothing solid
	 * within 24 blocks above it), the walls, castle and Rests aside.
	 */
	public static String selfTest(ServerLevel level) {
		if (!InfernoGeometry.roads()) {
			return "Road test: the roads are switched off (InfernoGeometry.roads()), nothing to check, covered=0";
		}
		int columns = 0;
		int covered = 0;
		String first = null;
		java.util.Map<String, Integer> kinds = new java.util.TreeMap<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int from = (int) InfernoGeometry.roadInnerRadius();
		int to = (int) InfernoGeometry.roadOuterRadius();
		for (int x = from; x < to; x++) {
			if (!level.hasChunk(x >> 4, 0)) {
				continue;
			}
			// (only the chunk row at z 0..15 is loaded: the smoke test forceloads chunks on the axis)
			for (int z = 0; z <= 2; z++) {
				if (!InfernoGeometry.onRoad(x + 0.5, z + 0.5) || keep(x + 0.5, z + 0.5)) {
					continue;
				}
				int ground = PilgrimRoadFeature.surface(level, x, z);
				if (ground == Integer.MIN_VALUE) {
					continue;
				}
				columns++;
				for (int y = ground + 2; y <= ground + 24; y++) {
					BlockState s = level.getBlockState(pos.set(x, y, z));
					if (!s.isAir() && s.getFluidState().isEmpty()) {
						covered++;
						kinds.merge(s.getBlock().getName().getString(), 1, Integer::sum);
						if (first == null) {
							first = x + " " + y + " " + z + " (" + s.getBlock().getName().getString() + ")";
						}
						break;
					}
				}
			}
		}
		return "Road test: " + columns + " columns of road checked, covered=" + covered + (first == null ? "" : ", first at " + first + ", by " + kinds);
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.literal("road").executes(ctx -> {
				String result = selfTest(ctx.getSource().getServer().overworld());
				ctx.getSource().sendSuccess(() -> Component.literal(result), false);
				return result.contains("covered=0") ? 1 : 0;
			}), "debug", "test"));
		dispatcher.register(Tree.under(Commands.literal("roads").executes(ctx -> {
				// clears the road round you again (for a stretch made before, or after a test)
				BlockPos at = BlockPos.containing(ctx.getSource().getPosition());
				ServerLevel level = ctx.getSource().getServer().overworld();
				int n = 0;
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						if (level.hasChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz)) {
							n += clear(level, (at.getX() >> 4) + dx, (at.getZ() >> 4) + dz);
						}
					}
				}
				int cleared = n;
				HellcraftMod.LOGGER.info("Road clearance: {} blocks cleared by command", cleared);
				ctx.getSource().sendSuccess(() -> Component.literal("Cleared " + cleared + " blocks over the road around you."), true);
				return 1;
			}), "build"));
	}
}
