package net.thesmallthings.hellcraft.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.feature.PilgrimRoadFeature;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * The ground the landmarks beside the spawn stand on (the Hall of the Damned, the Pilgrims' Stone, the Blood Altar, the
 * spawn itself). The heightmap they used to be set down by counts tree trunks and the caps of huge mushrooms, and the
 * spawn lies in the Dark Wood, so in some worlds they were built up in the trees. {@link #floor} looks through growth to
 * the earth; {@link #settle} finds the ones an older version left in the air and sets them down, once somebody is near.
 */
public final class SpawnGround {
	private SpawnGround() {
	}

	/** How far a tree cut for a landmark is followed sideways from the footprint. */
	private static final int TREE_REACH = 8;
	/** How deep the footing under a landmark's floor may go to meet falling ground. */
	private static final int FOOTING = 12;

	private static boolean settled;

	/** A landmark's footprint (inclusive), its floor's height (where feet stand) and how many layers of floor lie under it. */
	record Plot(int x0, int z0, int x1, int z1, int y, int deep) {
		Plot at(int newY) {
			return new Plot(x0, z0, x1, z1, newY, deep);
		}

		boolean over(double x, double z, double margin) {
			return x >= x0 - margin && x <= x1 + 1 + margin && z >= z0 - margin && z <= z1 + 1 + margin;
		}
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(Replay.started(server -> settled = false));
		ServerTickEvents.END_SERVER_TICK.register(Replay.tick(server -> {
			if (!settled && server.getTickCount() % 40 == 20) {
				settled = settle(server);
			}
		}));
	}

	/** Air, plants, leaves, trunks and mushrooms: what a landmark must not be stood on. Water and lava count as ground. */
	private static boolean growth(BlockState state) {
		if (state.liquid()) {
			return false;
		}
		return state.isAir() || PilgrimRoadFeature.overgrowth(state) || state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
	}

	/** The first free block over the earth at a column, whatever grows there. */
	public static int floor(ServerLevel level, int x, int z) {
		level.getChunk(x >> 4, z >> 4);
		return floorUnder(level, x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
	}

	/** The same, looking down from {@code y}. */
	private static int floorUnder(ServerLevel level, int x, int y, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		while (y > level.getMinY() + 1 && growth(level.getBlockState(pos.set(x, y - 1, z)))) {
			y--;
		}
		return y;
	}

	/**
	 * Where a landmark that hangs in the air belongs: the highest earth under its floor. Its own height if it stands on
	 * the ground anywhere (so what players have shored up is left alone).
	 */
	static int under(ServerLevel level, Plot plot) {
		int best = Integer.MIN_VALUE;
		for (int x = plot.x0; x <= plot.x1; x++) {
			for (int z = plot.z0; z <= plot.z1; z++) {
				best = Math.max(best, floorUnder(level, x, plot.y - plot.deep, z));
			}
		}
		return best >= plot.y - plot.deep ? plot.y : best;
	}

	/** Takes a landmark's own blocks away (top down, so nothing drops off what held it up); anything else stays. */
	static void raze(ServerLevel level, Plot plot, int height, Set<Block> own) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = plot.y + height; y >= plot.y - plot.deep; y--) {
			for (int x = plot.x0; x <= plot.x1; x++) {
				for (int z = plot.z0; z <= plot.z1; z++) {
					if (own.contains(level.getBlockState(pos.set(x, y, z)).getBlock())) {
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
		}
	}

	/**
	 * Readies the ground for a landmark: the trees standing on its footprint are cut whole (their leaves wither by
	 * themselves), what grows over it goes, and a footing fills the gap where the ground falls away under its floor.
	 */
	static void prepare(ServerLevel level, Plot plot, BlockState footing) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		Deque<BlockPos> wood = new ArrayDeque<>();
		for (int x = plot.x0; x <= plot.x1; x++) {
			for (int z = plot.z0; z <= plot.z1; z++) {
				level.getChunk(x >> 4, z >> 4);
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				for (int y = plot.y - plot.deep; y < top; y++) {
					BlockState state = level.getBlockState(pos.set(x, y, z));
					if (!state.isAir() && state.getFluidState().isEmpty() && PilgrimRoadFeature.overgrowth(state)) {
						if (wood(state)) {
							wood.add(pos.immutable());
						}
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
					}
				}
				for (int y = plot.y - plot.deep - 1; y >= plot.y - plot.deep - FOOTING && growth(level.getBlockState(pos.set(x, y, z))); y--) {
					level.setBlock(pos, footing, 3);
				}
			}
		}
		// the rest of each tree: up and sideways from the trunk, never down
		while (!wood.isEmpty()) {
			BlockPos from = wood.poll();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = 0; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos next = from.offset(dx, dy, dz);
						if (plot.over(next.getX() + 0.5, next.getZ() + 0.5, TREE_REACH) && wood(level.getBlockState(next))) {
							level.setBlock(next, Blocks.AIR.defaultBlockState(), 3);
							wood.add(next);
						}
					}
				}
			}
		}
	}

	private static boolean wood(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.RED_MUSHROOM_BLOCK);
	}

	// ------------------------------------------------------------------ worlds made before

	/** Every chunk under a plot is loaded, its entities too (so the old words are found and taken away). */
	private static boolean ready(ServerLevel level, Plot plot) {
		for (int cx = plot.x0 >> 4; cx <= plot.x1 >> 4; cx++) {
			for (int cz = plot.z0 >> 4; cz <= plot.z1 >> 4; cz++) {
				if (!level.hasChunk(cx, cz) || !level.areEntitiesLoaded(ChunkPos.pack(cx, cz))) {
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * Whether a landmark can be moved to {@code to} without harm: nobody has put a chest or the like where it goes (its own
	 * lectern, campfires and heads aside, where the old place and the new overlap).
	 */
	private static boolean free(ServerLevel level, Plot to, Set<Block> own, String name) {
		for (int x = to.x0; x <= to.x1; x++) {
			for (int z = to.z0; z <= to.z1; z++) {
				for (int y = to.y - to.deep; y <= to.y + 5; y++) {
					BlockPos pos = new BlockPos(x, y, z);
					if (level.getBlockEntity(pos) != null && !own.contains(level.getBlockState(pos).getBlock())) {
						HellcraftMod.LOGGER.warn("{} hangs in the air, but somebody has built under it (at {}), so it stays where it is.", name, pos.toShortString());
						return false;
					}
				}
			}
		}
		return true;
	}

	/** Whoever stands on a landmark as it goes floats down; whoever stands where it lands is lifted onto its floor. */
	private static void mind(ServerLevel level, Plot from, int to) {
		for (ServerPlayer player : level.players()) {
			if (!from.over(player.getX(), player.getZ(), 1.0)) {
				continue;
			}
			if (player.getY() >= from.y - 1 && player.getY() < from.y + 8) {
				player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, true, false));
			} else if (player.getY() < to && player.getY() > to - 6) {
				player.teleportTo(player.getX(), to, player.getZ());
			}
		}
	}

	/** Moves a landmark if it hangs in the air; {@code move} is given its new height. False when it can't be looked at yet. */
	private static boolean settle(ServerLevel level, String name, Plot plot, Set<Block> own, IntConsumer move) {
		if (!ready(level, plot)) {
			return false;
		}
		int y = under(level, plot);
		if (y != plot.y && free(level, plot.at(y), own, name)) {
			mind(level, plot, y);
			move.accept(y);
			HellcraftMod.LOGGER.info("{} hung in the air at y {}: set down on the ground at y {}", name, plot.y, y);
		}
		return true;
	}

	/** Sets down whatever hangs in the air beside the spawn. True once everything there has been looked at. */
	static boolean settle(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level)) {
			return true;
		}
		HellState state = HellState.get(server);
		boolean done = true;
		if (state.hall != null) {
			done &= settle(level, "The Hall of the Damned", HallOfTheDamned.plot(state.hall.pos()), HallOfTheDamned.OWN, y -> HallOfTheDamned.move(server, y));
		}
		if (state.pilgrimStone != null) {
			done &= settle(level, "The Pilgrims' Stone", PilgrimStone.plot(state.pilgrimStone.pos()), PilgrimStone.OWN, y -> PilgrimStone.move(server, y));
		}
		if (state.starterAltar != null) {
			BlockPos altar = state.starterAltar.pos();
			// (an altar somebody has broken isn't raised again)
			done &= settle(level, "The Gate's Blood Altar", Landmarks.altarPlot(altar), Landmarks.ALTAR, y -> {
				if (level.getBlockState(altar).is(Blocks.RESPAWN_ANCHOR)) {
					Landmarks.moveAltar(level, y);
				}
			});
		}
		return done & settleSpawn(level);
	}

	/** The world's spawn point, if it is still the one Landmarks chose and hangs in the air. */
	private static boolean settleSpawn(ServerLevel level) {
		LevelData.RespawnData data = level.getRespawnData();
		BlockPos spawn = data.pos();
		if (data.dimension() != level.dimension() || spawn.getX() != InfernoGeometry.gateX() + 24 || spawn.getZ() != 0) {
			return true;
		}
		if (!level.isLoaded(spawn)) {
			return false;
		}
		int y = floorUnder(level, spawn.getX(), spawn.getY(), spawn.getZ());
		if (y < spawn.getY() - 1) {
			level.setRespawnData(LevelData.RespawnData.of(level.dimension(), new BlockPos(spawn.getX(), y, spawn.getZ()), data.yaw(), data.pitch()));
			HellcraftMod.LOGGER.info("The spawn hung in the air at y {}: moved to the ground at y {}", spawn.getY(), y);
		}
		return true;
	}

	// ------------------------------------------------------------------ the self-test

	/**
	 * /hellcraft debug test spawnground (and the smoke test): plants a trunk under a mushroom cap where each landmark is
	 * measured and builds it afresh (it must stand on the earth), then hangs each in the air as older versions did and
	 * settles them (each must come back down, the altar with the respawns set at it).
	 */
	public static String selfTest(MinecraftServer server) {
		ServerLevel level = server.overworld();
		HellState state = HellState.get(server);
		if (state.hall == null || state.pilgrimStone == null || state.starterAltar == null) {
			return "Spawn ground test FAILED: a landmark is missing";
		}
		settle(server);
		int hall = state.hall.pos().getY();
		int stone = state.pilgrimStone.pos().getY();
		int altar = state.starterAltar.pos().getY();
		List<String> wrong = new ArrayList<>();
		// a tree in the way of a fresh build
		tree(level, state.hall.pos());
		tree(level, state.pilgrimStone.pos().offset(1, 0, -1));
		state.hall = null;
		state.pilgrimStone = null;
		check(wrong, "the Hall built under a tree", hall, HallOfTheDamned.build(server).getY());
		check(wrong, "the Stone built under a tree", stone, PilgrimStone.build(server).getY());
		// left in the air by an older version
		int up = 9;
		HallOfTheDamned.buildAt(server, hall + up);
		PilgrimStone.buildAt(server, stone + up);
		UUID id = new UUID(0L, 0x5EA7L);
		HellState.Soul soul = state.soul(id, "SpawnGroundTest");
		soul.altar = state.starterAltar;
		Landmarks.moveAltar(level, altar + up);
		// (the earth its floor had replaced)
		Plot bed = Landmarks.altarPlot(state.starterAltar.pos()).at(altar);
		for (BlockPos pos : BlockPos.betweenClosed(bed.x0, altar - 1, bed.z0, bed.x1, altar - 1, bed.z1)) {
			level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 3);
		}
		// (and no footing reaches down from them: older versions built none)
		gap(level, HallOfTheDamned.plot(state.hall.pos()), hall);
		gap(level, PilgrimStone.plot(state.pilgrimStone.pos()), stone);
		gap(level, Landmarks.altarPlot(state.starterAltar.pos()), altar);
		check(wrong, "the altar hung up", altar + up, soul.altar.pos().getY());
		if (!settle(server)) {
			wrong.add("the chunks round the spawn (or their entities) aren't loaded");
		}
		check(wrong, "the Hall set down", hall, state.hall.pos().getY());
		check(wrong, "the Stone set down", stone, state.pilgrimStone.pos().getY());
		check(wrong, "the altar set down", altar, state.starterAltar.pos().getY());
		check(wrong, "a respawn set at the altar", altar, soul.altar.pos().getY());
		state.souls().remove(id);
		state.setDirty();
		// nothing of them may be left up there
		Set<Block> left = new HashSet<>();
		for (Plot p : List.of(HallOfTheDamned.plot(state.hall.pos()), PilgrimStone.plot(state.pilgrimStone.pos()), Landmarks.altarPlot(state.starterAltar.pos()))) {
			for (BlockPos pos : BlockPos.betweenClosed(p.x0, p.y + 5, p.z0, p.x1, p.y + up + 4, p.z1)) {
				if (!level.getBlockState(pos).isAir()) {
					left.add(level.getBlockState(pos).getBlock());
				}
			}
		}
		if (!left.isEmpty()) {
			wrong.add("left in the air: " + left);
		}
		return wrong.isEmpty() ? "Spawn ground OK (the Hall at y " + hall + ", the Stone at y " + stone + ", the altar at y " + altar + ")"
				: "Spawn ground test FAILED: " + String.join("; ", wrong);
	}

	/** Clears what lies under a hung landmark's floor, down to {@code from}. */
	private static void gap(ServerLevel level, Plot plot, int from) {
		for (BlockPos pos : BlockPos.betweenClosed(plot.x0, from, plot.z0, plot.x1, plot.y - plot.deep - 1, plot.z1)) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
		}
	}

	private static void check(List<String> wrong, String what, int want, int got) {
		if (want != got) {
			wrong.add(what + " is at y " + got + ", not " + want);
		}
	}

	private static void tree(ServerLevel level, BlockPos foot) {
		for (int dy = 0; dy < 7; dy++) {
			level.setBlock(foot.above(dy), Blocks.DARK_OAK_LOG.defaultBlockState(), 3);
		}
		for (BlockPos pos : BlockPos.betweenClosed(foot.offset(-2, 7, -2), foot.offset(2, 7, 2))) {
			level.setBlock(pos, Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState(), 3);
		}
	}
}
