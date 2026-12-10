package net.thesmallthings.hellcraft.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.nav.MapTiles;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * What the minimap shows of the ground: every loaded chunk near the player looked over a few at a time (nearest first, the
 * nearest again every second or so), each column's colour kept per chunk. On the surface a column is its top block's map
 * colour, lit by its slope against the column to the north and darkened by water's depth, as a map draws it; in the cave
 * view it is the floor under the player's height (the first block with a colour below a gap, darker the deeper it lies), a
 * wall where rock stands at the player's height, and black where there is no floor near. The cave view is kept for one band of
 * heights and looked over again as the player climbs or drops.
 * <p>
 * Preloading, so the map is already drawn wherever the player looks or goes: past the minimap's own reach, every chunk the
 * game has loaded (out to the render distance) is looked over too, after the near ones, as time allows (a tick spends at most
 * {@link #TIME_BUDGET} on it, and always does the first {@link #BUDGET}), so zooming out, turning, riding or a short teleport
 * finds the ground there already. What is seen is kept per dimension while connected (back from the Nether, the overworld is
 * still drawn), and the surface is saved per world and dimension under {@code <game dir>/hellcraft/minimap/<world>/} (the Map
 * of Hell's world key), so on joining again the minimap starts with everything seen before; those chunks are looked over
 * again once the game loads them, in case the ground changed.
 */
public final class MinimapScan {
	private MinimapScan() {
	}

	/** Chunks looked over per tick. */
	private static final int BUDGET = 8;
	/** How old (ticks) a chunk's colours may get before it is looked over again: near the player, and further off. */
	private static final int NEAR_AGE = 30;
	private static final int FAR_AGE = 200;
	/** The cave view's band of heights: looked over again when the player moves this far up or down. */
	private static final int BAND = 3;
	/** How far down the cave view looks for a floor. */
	private static final int CAVE_DEPTH = 48;
	/** A column not known yet. */
	public static final int UNKNOWN = 0;

	/** A chunk's columns as last seen, with two smaller copies for zoomed-out maps (each cell the average of 2x2 and 4x4 columns). */
	private record Scanned(int cx, int cz, int[] colours, int[] half, int[] quarter, int at, boolean cave, int band) {
	}

	private static Map<Long, Scanned> CHUNKS = new HashMap<>();
	/** What was seen in the other dimensions this session, by dimension. */
	private static final Map<String, Map<Long, Scanned>> OTHER_DIMENSIONS = new HashMap<>();
	private static ClientLevel level;
	/** The dimension {@link #CHUNKS} belongs to, and this world's folder for the saved minimap (null until a level is seen). */
	@Nullable
	private static String dimension;
	@Nullable
	private static Path folder;
	private static int clock;
	private static boolean cave;
	private static int band;
	private static int changes;

	/** Past the first {@link #BUDGET} chunks, a tick looks over more only while it has spent less than this (nanoseconds). */
	private static final long TIME_BUDGET = 2_000_000L;
	/** And never more than this many in one tick. */
	private static final int MOST_PER_TICK = 48;
	/** How many chunks are kept (and saved) per dimension: the furthest are forgotten past this. */
	private static final int KEEP = 6144;
	/** How often (ticks) the surface seen is saved, besides on leaving a dimension or the world. */
	private static final int SAVE_EVERY = 6000;
	private static final int FILE_VERSION = 1;
	/** Saved chunks read on the file thread, waiting to be added: their dimension, and the chunks. */
	private record Loaded(String dimension, List<Scanned> chunks) {
	}

	private static final ConcurrentLinkedQueue<Loaded> LOADED = new ConcurrentLinkedQueue<>();
	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Hellcraft minimap files");
		t.setDaemon(true);
		return t;
	});

	/** The colour of column (x, z) as last seen (ARGB), or {@link #UNKNOWN}. */
	public static int colour(int x, int z) {
		Scanned s = CHUNKS.get(ChunkPos.pack(x >> 4, z >> 4));
		return s == null ? UNKNOWN : s.colours[(z & 15) * 16 + (x & 15)];
	}

	/**
	 * Copies what is known into {@code grid} (row-major, {@code w} by {@code h} cells), its first cell at cell (gx0, gz0); a
	 * cell is {@code cell} columns square (1, 2 or 4: 2 and 4 are the averaged copies). Unknown cells are {@link #UNKNOWN}.
	 * Chunk by chunk, so it is cheap however large the grid.
	 */
	public static void fill(int[] grid, int gx0, int gz0, int w, int h, int cell) {
		java.util.Arrays.fill(grid, 0, w * h, UNKNOWN);
		int per = 16 / cell;
		int c0x = Math.floorDiv(gx0, per);
		int c0z = Math.floorDiv(gz0, per);
		int c1x = Math.floorDiv(gx0 + w - 1, per);
		int c1z = Math.floorDiv(gz0 + h - 1, per);
		for (int cz = c0z; cz <= c1z; cz++) {
			for (int cx = c0x; cx <= c1x; cx++) {
				Scanned s = CHUNKS.get(ChunkPos.pack(cx, cz));
				if (s == null) {
					continue;
				}
				int[] src = cell == 1 ? s.colours : cell == 2 ? s.half : s.quarter;
				int bx = cx * per - gx0;
				int bz = cz * per - gz0;
				int ix0 = Math.max(0, -bx);
				int ix1 = Math.min(per, w - bx);
				for (int iz = Math.max(0, -bz); iz < Math.min(per, h - bz); iz++) {
					System.arraycopy(src, iz * per + ix0, grid, (bz + iz) * w + bx + ix0, ix1 - ix0);
				}
			}
		}
	}

	/** Goes up each time any chunk's colours change, so the minimap knows to draw again. */
	public static int changes() {
		return changes;
	}

	/** On leaving the world: saves what was seen, then forgets it all. */
	public static void clear() {
		save(dimension, CHUNKS);
		OTHER_DIMENSIONS.forEach(MinimapScan::save);
		OTHER_DIMENSIONS.clear();
		CHUNKS = new HashMap<>();
		LOADED.clear();
		level = null;
		dimension = null;
		folder = null;
		changes++;
	}

	/** How many chunks are known now (for the client test). */
	public static int known() {
		return CHUNKS.size();
	}

	/** On arriving in a level: puts away the last dimension's chunks, and takes up this one's (kept, or saved on disk). */
	private static void arrive(ClientLevel now) {
		if (dimension != null) {
			save(dimension, CHUNKS);
			OTHER_DIMENSIONS.put(dimension, CHUNKS);
		}
		Minecraft mc = Minecraft.getInstance();
		if (folder == null) {
			try {
				folder = mc.gameDirectory.toPath().resolve("hellcraft").resolve("minimap").resolve(MapTiles.worldKey(mc));
			} catch (RuntimeException e) {
				folder = null;
			}
		}
		level = now;
		dimension = now.dimension().identifier().toString();
		Map<Long, Scanned> kept = OTHER_DIMENSIONS.remove(dimension);
		CHUNKS = kept != null ? kept : new HashMap<>();
		if (kept == null && folder != null) {
			Path file = file(folder, dimension);
			String dim = dimension;
			IO.execute(() -> {
				List<Scanned> chunks = read(file);
				if (!chunks.isEmpty()) {
					LOADED.add(new Loaded(dim, chunks));
				}
			});
		}
		changes++;
	}

	private static Path file(Path folder, String dimension) {
		return folder.resolve(dimension.replaceAll("[^A-Za-z0-9._-]", "_") + ".bin");
	}

	/** Saves a dimension's surface chunks on the file thread (cave views are left out: they hold one band of heights). */
	private static void save(@Nullable String dim, Map<Long, Scanned> chunks) {
		Path dir = folder;
		if (dim == null || dir == null || chunks.isEmpty()) {
			return;
		}
		// the arrays are never changed once made, so the file thread can read them as they are
		List<Scanned> surface = new ArrayList<>();
		for (Scanned s : chunks.values()) {
			if (!s.cave) {
				surface.add(s);
			}
		}
		if (surface.isEmpty()) {
			return;
		}
		Path to = file(dir, dim);
		IO.execute(() -> write(dir, to, surface));
	}

	private static void write(Path dir, Path to, List<Scanned> chunks) {
		try {
			Files.createDirectories(dir);
			Path tmp = to.resolveSibling(to.getFileName() + ".tmp");
			try (OutputStream raw = Files.newOutputStream(tmp);
					DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(raw)))) {
				out.writeInt(FILE_VERSION);
				out.writeInt(chunks.size());
				for (Scanned s : chunks) {
					out.writeInt(s.cx);
					out.writeInt(s.cz);
					for (int c : s.colours) {
						out.writeInt(c);
					}
				}
			}
			Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			HellcraftMod.LOGGER.warn("Couldn't save the minimap: " + e);
		}
	}

	private static List<Scanned> read(Path file) {
		List<Scanned> chunks = new ArrayList<>();
		if (!Files.isRegularFile(file)) {
			return chunks;
		}
		try (InputStream raw = Files.newInputStream(file);
				DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
			if (in.readInt() != FILE_VERSION) {
				return chunks;
			}
			int n = Math.min(in.readInt(), KEEP * 2);
			for (int i = 0; i < n; i++) {
				int cx = in.readInt();
				int cz = in.readInt();
				int[] colours = new int[256];
				for (int j = 0; j < 256; j++) {
					colours[j] = in.readInt();
				}
				int[] half = shrink(colours, 16);
				// seen long ago: shown at once, looked over again when the game loads the chunk
				chunks.add(new Scanned(cx, cz, colours, half, shrink(half, 8), Integer.MIN_VALUE / 2, false, 0));
			}
		} catch (IOException e) {
			HellcraftMod.LOGGER.warn("Couldn't read the saved minimap " + file.getFileName() + ": " + e);
		}
		return chunks;
	}

	/** Is the minimap in its cave view now? */
	public static boolean cave() {
		return cave;
	}

	/**
	 * Every client tick while the minimap shows: looks over the chunks within {@code radius} blocks, most needed first.
	 * {@code caveView}: draw the floor under the player rather than the surface.
	 */
	public static void tick(ClientLevel now, LocalPlayer player, int radius, boolean caveView) {
		long started = System.nanoTime();
		clock++;
		MinimapColours.tick();
		if (now != level) {
			arrive(now);
		}
		for (Loaded loaded; (loaded = LOADED.poll()) != null; ) {
			if (!loaded.dimension.equals(dimension)) {
				continue;
			}
			for (Scanned s : loaded.chunks) {
				// what has been looked over since joining wins over the file
				CHUNKS.putIfAbsent(ChunkPos.pack(s.cx, s.cz), s);
			}
			changes++;
		}
		int newBand = Math.floorDiv(player.getBlockY(), BAND);
		if (caveView != cave || caveView && newBand != band) {
			cave = caveView;
			band = newBand;
			changes++;
		}
		int pcx = player.getBlockX() >> 4;
		int pcz = player.getBlockZ() >> 4;
		int reach = Math.max(1, (radius >> 4) + 1);
		// preloading: every chunk the game may have loaded, out to the render distance
		int preload = Math.max(reach, Minecraft.getInstance().options.renderDistance().get() + 1);
		// what wants looking at, the most urgent first: within the minimap's reach never seen, then the wrong view, then stale;
		// then past it never seen, then a stale surface; nearest first within each
		List<long[]> wanted = new ArrayList<>();
		for (int dz = -preload; dz <= preload; dz++) {
			for (int dx = -preload; dx <= preload; dx++) {
				int d = dx * dx + dz * dz;
				boolean near = d <= (reach + 1) * (reach + 1);
				if (!near && d > preload * preload) {
					continue;
				}
				long key = ChunkPos.pack(pcx + dx, pcz + dz);
				Scanned s = CHUNKS.get(key);
				int urgency;
				if (near) {
					if (s == null) {
						urgency = 0;
					} else if (s.cave != cave || cave && s.band != band) {
						urgency = 1;
					} else if (clock - s.at > (d <= 2 ? NEAR_AGE : FAR_AGE)) {
						urgency = 2;
					} else {
						continue;
					}
				} else if (s == null) {
					urgency = 3;
				} else if (!cave && !s.cave && clock - s.at > FAR_AGE * 3) {
					// (in the cave view the far chunks are left as they are: its band moves with every climb)
					urgency = 4;
				} else {
					continue;
				}
				wanted.add(new long[] {urgency * 100000L + d, pcx + dx, pcz + dz});
			}
		}
		wanted.sort((a, b) -> Long.compare(a[0], b[0]));
		int done = 0;
		for (long[] w : wanted) {
			if (done >= MOST_PER_TICK || done >= BUDGET && System.nanoTime() - started > TIME_BUDGET) {
				break;
			}
			LevelChunk chunk = now.getChunkSource().getChunk((int) w[1], (int) w[2], false);
			if (chunk == null || chunk.isEmpty()) {
				continue;
			}
			scan(now, chunk, player.getBlockY());
			done++;
		}
		// forget the furthest once there are too many, and save now and then
		if (clock % 100 == 0 && CHUNKS.size() > KEEP) {
			List<Scanned> all = new ArrayList<>(CHUNKS.values());
			all.sort((a, b) -> Long.compare(far(a, pcx, pcz), far(b, pcx, pcz)));
			for (int i = KEEP * 3 / 4; i < all.size(); i++) {
				CHUNKS.remove(ChunkPos.pack(all.get(i).cx, all.get(i).cz));
			}
		}
		if (clock % SAVE_EVERY == 0) {
			save(dimension, CHUNKS);
		}
	}

	private static long far(Scanned s, int pcx, int pcz) {
		long dx = s.cx - pcx;
		long dz = s.cz - pcz;
		return dx * dx + dz * dz;
	}

	/** Should the minimap be in its cave view, for the AUTO setting? Under a roof (the Forge of Dis), or with no sky above. */
	public static boolean underground(ClientLevel level, LocalPlayer player) {
		if (level.dimension() == net.minecraft.world.level.Level.NETHER) {
			return true;
		}
		BlockPos eye = BlockPos.containing(player.getEyePosition());
		return level.getBrightness(LightLayer.SKY, eye) <= 3 && level.getHeight(Heightmap.Types.WORLD_SURFACE, eye.getX(), eye.getZ()) > eye.getY() + 2;
	}

	private static void scan(ClientLevel level, LevelChunk chunk, int playerY) {
		int x0 = chunk.getPos().getMinBlockX();
		int z0 = chunk.getPos().getMinBlockZ();
		int[] colours = new int[256];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		if (cave) {
			for (int dz = 0; dz < 16; dz++) {
				for (int dx = 0; dx < 16; dx++) {
					colours[dz * 16 + dx] = caveColumn(level, chunk, pos, x0 + dx, z0 + dz, playerY);
				}
			}
		} else {
			// the heights along the chunk's north and west edges, for the relief of its first row and column
			int[] north = new int[16];
			int[] west = new int[16];
			LevelChunk northChunk = level.getChunkSource().getChunk(chunk.getPos().x(), chunk.getPos().z() - 1, false);
			LevelChunk westChunk = level.getChunkSource().getChunk(chunk.getPos().x() - 1, chunk.getPos().z(), false);
			boolean northless = northChunk == null || northChunk.isEmpty();
			boolean westless = westChunk == null || westChunk.isEmpty();
			for (int i = 0; i < 16; i++) {
				north[i] = northless ? Integer.MIN_VALUE : top(level, northChunk, pos, x0 + i, z0 - 1);
				west[i] = westless ? Integer.MIN_VALUE : top(level, westChunk, pos, x0 - 1, z0 + i);
			}
			for (int dz = 0; dz < 16; dz++) {
				int westY = west[dz];
				for (int dx = 0; dx < 16; dx++) {
					int[] out = new int[1];
					colours[dz * 16 + dx] = surfaceColumn(level, chunk, pos, x0 + dx, z0 + dz, north, dx, westY, out);
					westY = out[0];
				}
			}
		}
		long key = chunk.getPos().pack();
		Scanned before = CHUNKS.get(key);
		CHUNKS.put(key, new Scanned(chunk.getPos().x(), chunk.getPos().z(), colours, shrink(colours, 16), shrink(shrink(colours, 16), 8), clock,
				cave, band));
		if (before == null || !java.util.Arrays.equals(before.colours, colours)) {
			changes++;
		}
	}

	/** The top of a column as a map sees it: the highest block with a colour. Leaves {@code pos} on it; returns its height. */
	private static int top(ClientLevel level, LevelChunk chunk, BlockPos.MutableBlockPos pos, int x, int z) {
		int minY = level.getMinY();
		int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1;
		if (y <= minY) {
			pos.set(x, minY, z);
			return minY;
		}
		BlockState state;
		do {
			pos.set(x, --y, z);
			state = chunk.getBlockState(pos);
		} while (state.getMapColor(level, pos) == MapColor.NONE && y > minY);
		return y;
	}

	/** Halves a square of colours (side {@code n}): each new cell the average of four, unknown cells left out. */
	private static int[] shrink(int[] c, int n) {
		int m = n / 2;
		int[] out = new int[m * m];
		for (int z = 0; z < m; z++) {
			for (int x = 0; x < m; x++) {
				int r = 0;
				int g = 0;
				int b = 0;
				int k = 0;
				for (int i = 0; i < 4; i++) {
					int v = c[(z * 2 + i / 2) * n + x * 2 + i % 2];
					if (v != UNKNOWN) {
						r += (v >> 16) & 255;
						g += (v >> 8) & 255;
						b += v & 255;
						k++;
					}
				}
				out[z * m + x] = k == 0 ? UNKNOWN : 0xFF000000 | (r / k) << 16 | (g / k) << 8 | b / k;
			}
		}
		return out;
	}

	private static int surfaceColumn(ClientLevel level, LevelChunk chunk, BlockPos.MutableBlockPos pos, int x, int z, int[] north, int dx,
			int westHeight, int[] height) {
		int minY = level.getMinY();
		int y = top(level, chunk, pos, x, z);
		int northY = north[dx] == Integer.MIN_VALUE ? y : north[dx];
		int westY = westHeight == Integer.MIN_VALUE ? y : westHeight;
		north[dx] = y;
		height[0] = y;
		if (y <= minY) {
			return 0xFF000000;
		}
		BlockState state = chunk.getBlockState(pos);
		MapColor colour = state.getMapColor(level, pos);
		BlockState shown = state;
		float light;
		if (!state.getFluidState().isEmpty()) {
			// how deep the water (or lava) is, for its shading
			int depth = 0;
			BlockPos.MutableBlockPos below = pos.mutable();
			BlockState under;
			int sy = y - 1;
			do {
				below.setY(sy--);
				under = chunk.getBlockState(below);
				depth++;
			} while (sy > minY && !under.getFluidState().isEmpty() && depth < 16);
			if (!state.isFaceSturdy(level, pos, Direction.UP)) {
				shown = state.getFluidState().createLegacyBlock();
				colour = shown.getMapColor(level, pos);
			}
			light = 1.05f - Math.min(depth, 12) * 0.035f;
		} else {
			// lit from the north-west: a slope facing the light is bright, one turned away dark, a cliff's foot in shadow
			float rise = (y - northY) + (y - westY) * 0.6f;
			light = 1.0f + Math.max(-0.36f, Math.min(0.3f, rise * 0.08f));
		}
		if (colour == MapColor.NONE) {
			colour = MapColor.STONE;
		}
		return shade(rgb(level, shown, pos, colour), light);
	}

	/** The colour a block shows on the map: its own top texture, tinted (MinimapColours), else its map colour. */
	private static int rgb(ClientLevel level, BlockState state, BlockPos pos, MapColor fallback) {
		int c = MinimapColours.top(level, state, pos);
		return c != 0 ? c : fallback.col;
	}

	private static int caveColumn(ClientLevel level, LevelChunk chunk, BlockPos.MutableBlockPos pos, int x, int z, int playerY) {
		int minY = level.getMinY();
		int start = Math.min(level.getMaxY(), playerY + 1);
		pos.set(x, start, z);
		BlockState head = chunk.getBlockState(pos);
		pos.set(x, start - 1, z);
		BlockState feet = chunk.getBlockState(pos);
		if (solid(level, head, pos.setY(start)) && solid(level, feet, pos.setY(start - 1))) {
			// rock at the player's height: a wall, dark
			pos.setY(start);
			MapColor c = head.getMapColor(level, pos);
			return shade(rgb(level, head, pos, c == MapColor.NONE ? MapColor.STONE : c), 0.38f);
		}
		boolean open = false;
		for (int y = start; y > Math.max(minY, start - CAVE_DEPTH); y--) {
			pos.set(x, y, z);
			BlockState state = chunk.getBlockState(pos);
			MapColor c = state.getMapColor(level, pos);
			if (c == MapColor.NONE) {
				open = true;
				continue;
			}
			if (!open && y >= start - 1) {
				continue;
			}
			// the floor: darker the further it lies under the player
			float light = 1.0f - Math.min(0.6f, Math.max(0, playerY - 1 - y) * 0.035f);
			if (!state.getFluidState().isEmpty()) {
				light *= 0.9f;
			}
			return shade(rgb(level, state, pos, c), light);
		}
		return 0xFF0A0606;
	}

	private static boolean solid(ClientLevel level, BlockState state, BlockPos pos) {
		return state.getMapColor(level, pos) != MapColor.NONE && state.getFluidState().isEmpty();
	}

	private static int shade(int rgb, float light) {
		int r = Math.min(255, Math.round(((rgb >> 16) & 255) * light));
		int g = Math.min(255, Math.round(((rgb >> 8) & 255) * light));
		int b = Math.min(255, Math.round((rgb & 255) * light));
		return 0xFF000000 | r << 16 | g << 8 | b;
	}
}
