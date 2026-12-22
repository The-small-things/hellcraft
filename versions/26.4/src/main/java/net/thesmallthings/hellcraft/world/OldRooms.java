package net.thesmallthings.hellcraft.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.feature.BloodCryptFeature;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sets right what worlds made before 3.7.1 hold wrong: the Blood Crypts, whose halls were built on their side
 * ({@link BloodCryptFeature#onItsSide}), and the candles that hung over the tables of the mess rooms in the walls and
 * gatehouses ({@link Rooms#candleOverPlate}). Each chunk is looked over as it loads, going by what stands there, so nothing
 * needs remembering: once set right it no longer matches. It is only noted then (asking the level for blocks while a chunk
 * loads would wait on that very chunk) and mended on a following tick, a crypt once all the ground it covers is loaded.
 */
public final class OldRooms {
	private OldRooms() {
	}

	/** The rooms of the walls and gatehouses lie within this of their wall's middle (to a chunk's centre). */
	private static final double WALL_REACH = 40;

	private static final Set<BlockPos> CRYPTS = ConcurrentHashMap.newKeySet();
	private static final Set<BlockPos> CANDLES = ConcurrentHashMap.newKeySet();

	public static void register() {
		ServerChunkEvents.CHUNK_LOAD.register(Replay.chunk((level, chunk, generated) -> {
			if (level.dimension() == Level.OVERWORLD && HellWorldgen.isInferno(level)) {
				scan(chunk);
			}
		}));
		// one that goes again before its turn is noted the next time it loads
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			if (!CRYPTS.isEmpty() && level.dimension() == Level.OVERWORLD) {
				CRYPTS.removeIf(at -> ChunkPos.containing(at).equals(chunk.getPos()));
			}
		});
		// a world closed in single player leaves nothing behind for the next
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			CRYPTS.clear();
			CANDLES.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(Replay.tick(server -> {
			if (!CRYPTS.isEmpty() || !CANDLES.isEmpty()) {
				mend(server.overworld());
			}
		}));
	}

	/** Notes what is wrong in a chunk. */
	public static void scan(LevelChunk chunk) {
		int x0 = chunk.getPos().getMinBlockX();
		int z0 = chunk.getPos().getMinBlockZ();
		double r = Math.hypot(x0 + 8, z0 + 8);
		boolean walls = InfernoGeometry.nearGateWall(r, WALL_REACH) || InfernoGeometry.nearDisWall(r, WALL_REACH);
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			if (sections[i].hasOnlyAir()) {
				continue;
			}
			int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
			// a crypt's altar stands in the middle of its chunk, and its whole hall lies in that chunk
			if (sections[i].maybeHas(s -> s.is(Blocks.RESPAWN_ANCHOR))) {
				for (int y = y0; y < y0 + 16; y++) {
					BlockPos floor = new BlockPos(x0 + 8, y - 1, z0 + 8);
					if (BloodCryptFeature.onItsSide(chunk, floor)) {
						CRYPTS.add(floor);
					}
				}
			}
			if (walls && sections[i].maybeHas(s -> s.is(Blocks.CANDLE))) {
				for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x0 + 15, y0 + 15, z0 + 15)) {
					if (Rooms.candleOverPlate(chunk, pos)) {
						CANDLES.add(pos.immutable());
					}
				}
			}
		}
	}

	/** Sets right what was noted, where its ground is loaded. */
	public static void mend(ServerLevel level) {
		for (BlockPos candle : List.copyOf(CANDLES)) {
			CANDLES.remove(candle);
			if (level.hasChunk(candle.getX() >> 4, candle.getZ() >> 4) && Rooms.candleOverPlate(level, candle)) {
				Rooms.standCandle(level, candle);
			}
		}
		for (BlockPos crypt : List.copyOf(CRYPTS)) {
			if (loadedAround(level, crypt)) {
				CRYPTS.remove(crypt);
				if (BloodCryptFeature.onItsSide(level, crypt)) {
					BloodCryptFeature.setRight(level, crypt);
					HellcraftMod.LOGGER.info("Blood Crypt at {} set right: its hall was built on its side", crypt.toShortString());
				}
			}
		}
	}

	private static boolean loadedAround(ServerLevel level, BlockPos at) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (!level.hasChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz)) {
					return false;
				}
			}
		}
		return true;
	}
}
