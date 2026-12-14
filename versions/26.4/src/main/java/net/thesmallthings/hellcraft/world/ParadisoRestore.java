package net.thesmallthings.hellcraft.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.ParadisoGeometry.Sphere;
import net.thesmallthings.hellcraft.world.feature.ParadisoIslandFeature;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Paradiso mends itself (3.7). On a server where anyone may build, break and burn, the heavens are put back as they were
 * made, a sphere at a time, once nobody has been in that sphere for {@code paradisoRestoreMinutes}:
 * <ul>
 *     <li>Every block changed in Paradiso marks its chunk (and its sphere: Paradiso is stacked, a sphere is a band of
 *     height, {@link #band}) as changed ({@link #changed}, from mixin/LevelChunkMixin), and so does anything left lying
 *     about (an item, an armour stand, a boat, a monster from an egg: {@link #junk}). The marks are saved
 *     ({@code HellState.paradisoChanged}), so a restart forgets nothing.</li>
 *     <li>A sphere left empty that long is put back a few chunks a tick: each changed chunk is worked out afresh from
 *     ParadisoIslandFeature (run into a recording level, {@link #expected}) and only the blocks that differ are set back
 *     (what was built is taken away, what was broken comes back); junk in it goes. Mars's bout is called off. If anyone
 *     comes into the sphere meanwhile, the work stops and waits for it to be empty again.</li>
 *     <li>While people are there, the few things the climb can't do without are kept: the columns of light burn away
 *     whatever is put in them, and Beatrice's bell and the gates come back if broken ({@link #keep}).</li>
 * </ul>
 * The trials themselves keep nothing that can be spoiled: each player's lights are their own (ParadisoTrials).
 * {@code /hellcraft paradiso restore [sphere]}, {@code /hellcraft debug test mending}.
 */
public final class ParadisoRestore {
	private ParadisoRestore() {
	}

	/** True while this class sets blocks itself, so its own changes aren't marked. */
	private static boolean restoring;
	/** When each sphere was last seen with someone in it (game time). */
	private static final Map<Sphere, Long> LAST_SEEN = new EnumMap<>(Sphere.class);
	/** The sphere being put back now and the chunks still to do. */
	private static Sphere job;
	private static final Deque<Long> TODO = new ArrayDeque<>();
	private static int jobBlocks;
	private static int jobEntities;
	private static int ticks;
	/**
	 * Chunks put back while their entities weren't loaded (nobody near: the usual case), so junk lying there couldn't be
	 * seen: each is held loaded until its entities are, then swept ({@link #sweep}). Chunk -> {sphere, give up at, forced by us}.
	 */
	private static final Map<Long, long[]> SWEEP = new HashMap<>();
	private static final int SWEEP_TICKS = 600;

	public static void register() {
		ServerEntityEvents.ENTITY_LOAD.register(Replay.load((entity, level) -> {
			if (level.dimension() == Paradiso.LEVEL && junk(entity)) {
				mark(level, entity.blockPosition());
			}
		}));
	}

	// ------------------------------------------------------------------------------------------ what belongs to a sphere

	/** The heights that belong to a sphere: from halfway down to the sphere below to halfway up to the one above. */
	public static int[] band(ServerLevel level, Sphere s) {
		int top = ParadisoGeometry.topY(s);
		int lo = s.ordinal() == 0 ? level.getMinY() : top - ParadisoGeometry.STEP / 2;
		int hi = s.last() ? level.getMaxY() : top + ParadisoGeometry.STEP / 2 - 1;
		return new int[]{Math.max(level.getMinY(), lo), Math.min(level.getMaxY(), hi)};
	}

	/** The chunks a sphere's islands can reach (ParadisoIslandFeature builds nothing further out). */
	public static List<Long> chunks(Sphere s) {
		List<Long> out = new ArrayList<>();
		double[] c = ParadisoGeometry.centre(s);
		double reach = ParadisoIslandFeature.REACH + 2;
		for (int cx = (int) Math.floor((c[0] - reach) / 16); cx <= (int) Math.floor((c[0] + reach) / 16); cx++) {
			for (int cz = (int) Math.floor((c[1] - reach) / 16); cz <= (int) Math.floor((c[1] + reach) / 16); cz++) {
				double nx = Math.max(cx * 16, Math.min(cx * 16 + 16, c[0]));
				double nz = Math.max(cz * 16, Math.min(cz * 16 + 16, c[1]));
				if ((nx - c[0]) * (nx - c[0]) + (nz - c[1]) * (nz - c[1]) <= reach * reach) {
					out.add(ChunkPos.pack(cx, cz));
				}
			}
		}
		return out;
	}

	// ------------------------------------------------------------------------------------------ marking changes

	/** A block changed in Paradiso (mixin/LevelChunkMixin): its chunk in its sphere will be put back. */
	public static void changed(ServerLevel level, BlockPos pos) {
		if (!restoring) {
			mark(level, pos);
		}
	}

	private static void mark(ServerLevel level, BlockPos pos) {
		if (Replay.is(level.getServer())) {
			return;
		}
		Sphere s = ParadisoGeometry.sphereAtY(pos.getY());
		String key = s.ordinal() + ":" + (pos.getX() >> 4) + ":" + (pos.getZ() >> 4);
		HellState state = HellState.get(level.getServer());
		if (state.paradisoChanged.add(key)) {
			state.setDirty();
		}
	}

	/** Left lying about by players: dropped items, armour stands, frames, boats, carts, arrows, TNT, mobs from eggs. */
	public static boolean junk(Entity e) {
		if (e instanceof Player || e.entityTags().stream().anyMatch(t -> t.startsWith("hellcraft"))
				|| e.getType().builtInRegistryHolder().key().identifier().getNamespace().equals(HellcraftMod.MOD_ID)) {
			return false;
		}
		if (e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof ArmorStand || e instanceof BlockAttachedEntity
				|| e instanceof Projectile || e instanceof PrimedTnt || e instanceof FallingBlockEntity || e instanceof EndCrystal) {
			return true;
		}
		if (e instanceof VehicleEntity) {
			return e.getPassengers().isEmpty();
		}
		// a stray monster or beast, but never someone's pet or a named one
		return e instanceof Mob mob && !(mob instanceof OwnableEntity) && !mob.hasCustomName();
	}

	// ------------------------------------------------------------------------------------------ the clock

	public static void tick(MinecraftServer server) {
		ServerLevel level = Paradiso.level(server);
		if (level == null) {
			return;
		}
		ticks++;
		HellConfig cfg = HellConfig.get();
		long now = level.getGameTime();
		if (ticks % 20 == 0) {
			java.util.Set<Sphere> occupied = occupied(level);
			for (Sphere s : ParadisoGeometry.SPHERES) {
				if (occupied.contains(s)) {
					LAST_SEEN.put(s, now);
				} else {
					LAST_SEEN.putIfAbsent(s, now);
				}
			}
			if (job != null && occupied.contains(job)) {
				HellcraftMod.LOGGER.info("Paradiso: someone came into {}, its mending waits", job.id);
				job = null;
				TODO.clear();
			}
			if (job == null && cfg.paradisoRestore) {
				HellState state = HellState.get(server);
				for (Sphere s : ParadisoGeometry.SPHERES) {
					if (!occupied.contains(s) && now - LAST_SEEN.get(s) >= cfg.paradisoRestoreMinutes * 1200L && !changedChunks(state, s).isEmpty()) {
						start(s, changedChunks(state, s));
						break;
					}
				}
			}
			if (ticks % 40 == 0) {
				keep(level, occupied);
			}
		}
		sweep(level);
		if (job != null) {
			for (int i = 0; i < Math.max(1, cfg.paradisoRestoreChunksPerTick) && !TODO.isEmpty(); i++) {
				long c = TODO.poll();
				restoreChunk(level, job, ChunkPos.getX(c), ChunkPos.getZ(c));
			}
			if (TODO.isEmpty()) {
				finish(level);
			}
		}
	}

	/** The spheres someone is in (spectators don't count: they change nothing and see it all anyway). */
	private static java.util.Set<Sphere> occupied(ServerLevel level) {
		java.util.Set<Sphere> out = java.util.EnumSet.noneOf(Sphere.class);
		for (ServerPlayer p : level.players()) {
			if (!p.isSpectator()) {
				out.add(ParadisoGeometry.sphereAtY(p.getY()));
			}
		}
		return out;
	}

	private static List<Long> changedChunks(HellState state, Sphere s) {
		List<Long> out = new ArrayList<>();
		String prefix = s.ordinal() + ":";
		for (String k : state.paradisoChanged) {
			if (k.startsWith(prefix)) {
				String[] p = k.split(":");
				out.add(ChunkPos.pack(Integer.parseInt(p[1]), Integer.parseInt(p[2])));
			}
		}
		return out;
	}

	private static void start(Sphere s, List<Long> chunks) {
		job = s;
		TODO.clear();
		TODO.addAll(chunks);
		jobBlocks = 0;
		jobEntities = 0;
		HellcraftMod.LOGGER.info("Paradiso: mending {} ({} changed chunks), nobody has been there for a while", s.id, chunks.size());
	}

	private static void finish(ServerLevel level) {
		Sphere s = job;
		job = null;
		HellState state = HellState.get(level.getServer());
		state.paradisoChanged.removeIf(k -> k.startsWith(s.ordinal() + ":"));
		state.setDirty();
		if (s == Sphere.MARS) {
			ParadisoTrials.resetMars(level);
		}
		HellcraftMod.LOGGER.info("Paradiso: {} is as it was made again ({} blocks set back, {} things cleared)", s.id, jobBlocks, jobEntities);
	}

	// ------------------------------------------------------------------------------------------ putting a chunk back

	/**
	 * Puts one chunk of a sphere back as ParadisoIslandFeature made it: only blocks that differ are set, so a chunk nobody
	 * touched costs one look. Returns how many blocks were set back.
	 */
	public static int restoreChunk(ServerLevel level, Sphere s, int cx, int cz) {
		Map<Long, BlockState> want = expected(level, s, cx, cz);
		LevelChunk chunk = level.getChunk(cx, cz);
		int[] band = band(level, s);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockState air = Blocks.AIR.defaultBlockState();
		int set = 0;
		restoring = true;
		try {
			for (int x = cx * 16; x < cx * 16 + 16; x++) {
				for (int z = cz * 16; z < cz * 16 + 16; z++) {
					for (int y = band[0]; y <= band[1]; y++) {
						pos.set(x, y, z);
						BlockState live = chunk.getBlockState(pos);
						BlockState should = want.getOrDefault(pos.asLong(), air);
						if (live.isAir() && should.isAir()) {
							continue;
						}
						FluidState fluid = live.getFluidState();
						if (live.is(should.getBlock()) && (fluid.isEmpty() || !should.getFluidState().isEmpty())) {
							continue;
						}
						level.setBlock(pos, should, 2 | 16);
						set++;
					}
				}
			}
		} finally {
			restoring = false;
		}
		long chunkKey = ChunkPos.pack(cx, cz);
		if (level.isPositionEntityTicking(new BlockPos(cx * 16, band[0], cz * 16))) {
			clearJunk(level, s, cx, cz);
		} else if (!SWEEP.containsKey(chunkKey)) {
			// its entities aren't loaded, so what lies there can't be seen yet: hold it loaded and sweep it once they are
			boolean forced = level.setChunkForced(cx, cz, true);
			SWEEP.put(chunkKey, new long[]{s.ordinal(), level.getGameTime() + SWEEP_TICKS, forced ? 1 : 0});
		}
		jobBlocks += set;
		return set;
	}

	private static int clearJunk(ServerLevel level, Sphere s, int cx, int cz) {
		int[] band = band(level, s);
		AABB box = new AABB(cx * 16, band[0], cz * 16, cx * 16 + 16, band[1] + 1, cz * 16 + 16);
		int n = 0;
		for (Entity e : level.getEntities((Entity) null, box, ParadisoRestore::junk)) {
			e.discard();
			n++;
		}
		jobEntities += n;
		return n;
	}

	/** Chunks put back unseen: once their entities are loaded, the junk in them goes and the chunk is let go. */
	private static void sweep(ServerLevel level) {
		if (SWEEP.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		var it = SWEEP.entrySet().iterator();
		while (it.hasNext()) {
			var entry = it.next();
			int cx = ChunkPos.getX(entry.getKey());
			int cz = ChunkPos.getZ(entry.getKey());
			long[] v = entry.getValue();
			Sphere s = ParadisoGeometry.SPHERES[(int) v[0]];
			boolean ready = level.isPositionEntityTicking(new BlockPos(cx * 16, band(level, s)[0], cz * 16));
			if (!ready && now < v[1]) {
				continue;
			}
			if (ready) {
				int n = clearJunk(level, s, cx, cz);
				if (n > 0) {
					HellcraftMod.LOGGER.info("Paradiso: cleared {} things left lying in {} ({}, {})", n, s.id, cx, cz);
				}
			}
			if (v[2] == 1) {
				level.setChunkForced(cx, cz, false);
			}
			it.remove();
		}
	}

	/**
	 * What a chunk of a sphere should hold, by position: ParadisoIslandFeature run into a level that records instead of
	 * building (the chunk itself and, for Venus's cherry trees, which a chunk grows whole into its neighbours, the chunks
	 * round it). Only the sphere's band is kept.
	 */
	public static Map<Long, BlockState> expected(ServerLevel level, Sphere s, int cx, int cz) {
		Map<Long, BlockState> writes = new HashMap<>();
		WorldGenLevel recorder = recorder(level, writes);
		var generator = level.getChunkSource().getGenerator();
		int around = s == Sphere.VENUS ? 1 : 0;
		for (int dx = -around; dx <= around; dx++) {
			for (int dz = -around; dz <= around; dz++) {
				if (dx == 0 && dz == 0) {
					continue;
				}
				place(recorder, generator, cx + dx, cz + dz);
			}
		}
		place(recorder, generator, cx, cz);
		int[] band = band(level, s);
		writes.keySet().removeIf(k -> {
			int y = BlockPos.getY(k);
			return y < band[0] || y > band[1] || BlockPos.getX(k) >> 4 != cx || BlockPos.getZ(k) >> 4 != cz;
		});
		return writes;
	}

	private static void place(WorldGenLevel recorder, net.minecraft.world.level.chunk.ChunkGenerator generator, int cx, int cz) {
		// a fixed random per chunk, so a restored cherry tree is the same each time
		RandomSource random = RandomSource.create(ChunkPos.pack(cx, cz) * 0x9E3779B97F4A7C15L + 0x5EED);
		try {
			ParadisoIslandFeature.INSTANCE.place(recorder, generator, random, new BlockPos(cx * 16, 0, cz * 16));
		} catch (RuntimeException e) {
			HellcraftMod.LOGGER.warn("Paradiso: couldn't work out chunk {} {} afresh: {}", cx, cz, e.toString());
		}
	}

	/** A WorldGenLevel that keeps what is set in a map, reads back from it (air elsewhere) and asks the real level the rest. */
	@SuppressWarnings("unchecked")
	private static WorldGenLevel recorder(ServerLevel level, Map<Long, BlockState> writes) {
		BlockState air = Blocks.AIR.defaultBlockState();
		return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, (proxy, m, args) -> {
			switch (m.getName()) {
				case "setBlock" -> {
					writes.put(((BlockPos) args[0]).asLong(), (BlockState) args[1]);
					return true;
				}
				case "removeBlock", "destroyBlock" -> {
					writes.put(((BlockPos) args[0]).asLong(), air);
					return true;
				}
				case "getBlockState" -> {
					return writes.getOrDefault(((BlockPos) args[0]).asLong(), air);
				}
				case "getFluidState" -> {
					return writes.getOrDefault(((BlockPos) args[0]).asLong(), air).getFluidState();
				}
				case "isStateAtPosition" -> {
					return ((Predicate<BlockState>) args[1]).test(writes.getOrDefault(((BlockPos) args[0]).asLong(), air));
				}
				case "isFluidAtPosition" -> {
					return ((Predicate<FluidState>) args[1]).test(writes.getOrDefault(((BlockPos) args[0]).asLong(), air).getFluidState());
				}
				case "getBlockEntity" -> {
					return null;
				}
				case "hashCode" -> {
					return System.identityHashCode(proxy);
				}
				case "equals" -> {
					return proxy == args[0];
				}
				case "toString" -> {
					return "ParadisoRestore recorder";
				}
				default -> {
					try {
						return m.invoke(level, args);
					} catch (InvocationTargetException e) {
						throw e.getCause();
					}
				}
			}
		});
	}

	// ------------------------------------------------------------------------------------------ kept while people are there

	/**
	 * While a sphere has people in it: its columns of light burn away whatever is put in them (they'd stop the climb), and
	 * Beatrice's bell and the gates come back if broken. Only where the chunks are loaded.
	 */
	public static void keep(ServerLevel level, java.util.Set<Sphere> occupied) {
		for (Sphere s : occupied) {
			int[] band = band(level, s);
			for (Sphere t : new Sphere[]{s, s.ordinal() > 0 ? ParadisoGeometry.SPHERES[s.ordinal() - 1] : null}) {
				double[] d = t == null ? null : ParadisoGeometry.departure(t);
				if (d == null) {
					continue;
				}
				int lo = Math.max(band[0], ParadisoGeometry.topY(t) + 1);
				int hi = Math.min(band[1], ParadisoGeometry.topY(ParadisoGeometry.SPHERES[t.ordinal() + 1]) + 1);
				int bx = (int) Math.floor(d[0]);
				int bz = (int) Math.floor(d[1]);
				if (!level.isLoaded(new BlockPos(bx, lo, bz))) {
					continue;
				}
				BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
				for (int x = bx - 1; x <= bx + 1; x++) {
					for (int z = bz - 1; z <= bz + 1; z++) {
						for (int y = lo; y <= hi; y++) {
							if (!level.getBlockState(pos.set(x, y, z)).isAir()) {
								level.destroyBlock(pos, true);
								for (ServerPlayer p : level.players()) {
									if (p.blockPosition().distSqr(pos) < 24 * 24) {
										Dialogue.status(p, Component.literal("The column of light burns away whatever is put in it.")
												.withStyle(ChatFormatting.GOLD));
									}
								}
							}
						}
					}
				}
			}
			if (s.last()) {
				BlockPos bell = Paradiso.bell();
				mend(level, bell.below(), Blocks.QUARTZ_PILLAR.defaultBlockState());
				mend(level, bell, Blocks.BELL.defaultBlockState());
				int[] h = ParadisoIslandFeature.homeGate();
				mend(level, new BlockPos(h[0], h[1], h[2]), Blocks.END_GATEWAY.defaultBlockState());
			}
			if (s == Sphere.MOON) {
				double[] moon = ParadisoGeometry.arrival(Sphere.MOON);
				mend(level, BlockPos.containing(moon[0], ParadisoGeometry.topY(Sphere.MOON) + 1, moon[1]), Blocks.END_GATEWAY.defaultBlockState());
			}
		}
	}

	private static void mend(ServerLevel level, BlockPos pos, BlockState state) {
		if (level.isLoaded(pos) && !level.getBlockState(pos).is(state.getBlock())) {
			level.setBlock(pos, state, 3);
		}
	}

	// ------------------------------------------------------------------------------------------ commands and the test

	/** /hellcraft paradiso restore &lt;sphere&gt;: puts a whole sphere back now, every chunk of it, people there or not. */
	public static String restoreNow(ServerLevel level, Sphere s) {
		int blocks = 0;
		jobEntities = 0;
		for (long c : chunks(s)) {
			blocks += restoreChunk(level, s, ChunkPos.getX(c), ChunkPos.getZ(c));
		}
		HellState state = HellState.get(level.getServer());
		state.paradisoChanged.removeIf(k -> k.startsWith(s.ordinal() + ":"));
		state.setDirty();
		if (s == Sphere.MARS) {
			ParadisoTrials.resetMars(level);
		}
		return s.title + " put back: " + blocks + " blocks set back, " + jobEntities + " things cleared";
	}

	/** For /hellcraft paradiso restore (no sphere): what is waiting to be put back. */
	public static String status(MinecraftServer server) {
		HellState state = HellState.get(server);
		StringBuilder out = new StringBuilder("Paradiso mending: ").append(HellConfig.get().paradisoRestore ? "on, after "
				+ HellConfig.get().paradisoRestoreMinutes + " min empty" : "off");
		for (Sphere s : ParadisoGeometry.SPHERES) {
			int n = changedChunks(state, s).size();
			if (n > 0) {
				out.append("\n").append(s.title).append(": ").append(n).append(" changed chunks");
			}
		}
		if (job != null) {
			out.append("\nmending ").append(job.title).append(" now, ").append(TODO.size()).append(" chunks to go");
		}
		return out.toString();
	}

	/**
	 * /hellcraft debug test mending (smoke test): on the Moon's great island, breaks a block of the island, builds a
	 * block in the air over it and drops an item; checks all three were marked, then puts the chunk back and checks the
	 * island is whole, the air clear and the item gone.
	 */
	public static String selfTest(MinecraftServer server) {
		ServerLevel level = Paradiso.level(server);
		if (level == null) {
			return "Paradiso restore test FAILED: no Paradiso dimension";
		}
		Sphere s = Sphere.MOON;
		double[] c = ParadisoGeometry.centre(s);
		int top = ParadisoGeometry.topY(s);
		BlockPos ground = BlockPos.containing(c[0] + 3, top, c[1] + 4);
		BlockPos air = ground.above(9);
		int cx = ground.getX() >> 4;
		int cz = ground.getZ() >> 4;
		level.getChunk(cx, cz);
		List<String> wrong = new ArrayList<>();
		BlockState was = level.getBlockState(ground);
		if (was.isAir()) {
			return "Paradiso restore test FAILED: no island at " + ground.toShortString();
		}
		HellState state = HellState.get(server);
		String key = s.ordinal() + ":" + cx + ":" + cz;
		state.paradisoChanged.remove(key);
		level.setBlock(ground, Blocks.AIR.defaultBlockState(), 3);
		level.setBlock(air, Blocks.COBBLESTONE.defaultBlockState(), 3);
		ItemEntity item = new ItemEntity(level, air.getX() + 0.5, air.getY() + 1.5, air.getZ() + 0.5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT));
		item.setNoGravity(true);
		level.addFreshEntity(item);
		if (!state.paradisoChanged.contains(key)) {
			wrong.add("the changes weren't marked");
		}
		int set = restoreChunk(level, s, cx, cz);
		state.paradisoChanged.remove(key);
		if (!level.getBlockState(ground).is(was.getBlock())) {
			wrong.add("the island wasn't mended (" + level.getBlockState(ground) + ")");
		}
		if (!level.getBlockState(air).isAir()) {
			wrong.add("the built block is still there");
		}
		// with nobody near, the chunk's entities aren't loaded: the item is swept once they are (held loaded meanwhile)
		boolean swept = !item.isAlive();
		boolean waiting = SWEEP.containsKey(ChunkPos.pack(cx, cz));
		if (!swept && !waiting) {
			item.discard();
			wrong.add("the dropped item is still there and no sweep waits for it");
		}
		if (set < 2) {
			wrong.add("only " + set + " blocks set back");
		}
		// a chunk nobody touched is left as it is
		int again = restoreChunk(level, s, cx, cz);
		if (again != 0) {
			wrong.add(again + " blocks set back in a chunk just put back (the work-out differs from the world)");
		}
		return wrong.isEmpty() ? "Paradiso restore test OK: " + set + " blocks set back, a second pass found nothing, the item "
				+ (swept ? "cleared" : "left for the sweep")
				: "Paradiso restore test FAILED: " + String.join("; ", wrong);
	}
}
