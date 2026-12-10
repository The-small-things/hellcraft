package net.thesmallthings.hellcraft.world;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.util.Inscriptions;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Vulcan's forges out in the Nether (3.7): a structure that generates throughout the Nether however far it goes
 * (feature/VulcanForgeFeature builds each chunk's part as the chunk generates; the places are ForgeGeometry.vulcanForgeAt,
 * one to a cell of the Nether, none near the Great Forge). Each is one of Vulcan's lairs (GuardianManager wakes him in
 * whichever someone walks into, each on its own) with Vulcan's Anvil in it. Lair 0 is the Great Forge; a forge's lair
 * number names its cell (ForgeGeometry.vulcanLair).
 *
 * <p>Ground generated before this version has no forges in it: a forge whose place was already explored is built the
 * first time someone comes near it ({@link #tick}), and a command that sends someone to one builds it if it's missing
 * ({@link #ensure}).
 */
public final class VulcanForges {
	private VulcanForges() {
	}

	private static final int BUILD_RANGE = 96;
	private static int ticks;

	/** Whether this generator makes the Forge of Dis (an Inferno world's Nether) rather than a plain Nether. */
	public static boolean forgeOfDis(ChunkGenerator generator) {
		return generator.getBiomeSource() instanceof ForgeBiomeSource;
	}

	/** The floor of the forge at (x, z): the Forge of Dis's ground there, or a fixed height in a plain Nether. */
	public static int floor(ChunkGenerator generator, int x, int z) {
		return forgeOfDis(generator) ? ForgeGeometry.vulcanForgeFloor(x, z) : ForgeGeometry.PLAIN_FORGE_FLOOR;
	}

	/** Vulcan's lair k's centre, on its floor (lair 0 is the Great Forge), or null if there is no such forge. */
	@Nullable
	public static BlockPos centre(ServerLevel nether, int k) {
		if (k == 0) {
			return GreatForge.center();
		}
		int[] c = ForgeGeometry.vulcanForge(k);
		if (c == null) {
			return null;
		}
		return new BlockPos(c[0], floor(nether.getChunkSource().getGenerator(), c[0], c[1]), c[1]);
	}

	/**
	 * True when Vulcan's lair k stands: the Great Forge's own flag for lair 0; for a forge out in the Nether, its anvil
	 * there (it can't be broken), which needs its chunk loaded.
	 */
	public static boolean stands(ServerLevel nether, int k) {
		if (k == 0) {
			return HellState.get(nether.getServer()).forgeBuilt;
		}
		BlockPos c = centre(nether, k);
		if (c == null) {
			return false;
		}
		BlockPos anvil = GreatForge.anvil(c);
		return nether.hasChunk(anvil.getX() >> 4, anvil.getZ() >> 4) && nether.getBlockState(anvil).is(HellBlocks.VULCAN_ANVIL);
	}

	/** A forge's name for messages: "the Great Forge" or "Vulcan's forge at x, y, z". */
	public static String describe(ServerLevel nether, int k) {
		BlockPos c = centre(nether, k);
		return k == 0 ? "the Great Forge" : c == null ? "no forge" : "Vulcan's forge at " + c.toShortString();
	}

	/**
	 * Builds forges whose places were explored before they existed, as someone comes near (a forge's chunks generated in
	 * this version already hold it).
	 */
	public static void tick(MinecraftServer server) {
		if (++ticks % 40 != 7) {
			return;
		}
		ServerLevel level = GreatForge.nether(server);
		if (level == null || level.players().isEmpty()) {
			return;
		}
		for (ServerPlayer p : level.players()) {
			int k = ForgeGeometry.nearestOuterForge(p.getX(), p.getZ());
			BlockPos c = k > 0 ? centre(level, k) : null;
			if (c == null) {
				continue;
			}
			double dx = p.getX() - c.getX();
			double dz = p.getZ() - c.getZ();
			BlockPos anvil = GreatForge.anvil(c);
			if (dx * dx + dz * dz < BUILD_RANGE * BUILD_RANGE && level.hasChunk(anvil.getX() >> 4, anvil.getZ() >> 4) && !stands(level, k)) {
				build(level, k, c);
				return;
			}
		}
	}

	/**
	 * Makes sure Vulcan's lair k stands (for commands): loads its chunks, which generates it on new ground, and builds it
	 * if they were generated before it existed. Lair 0 builds the Great Forge. Returns its centre, or null.
	 */
	@Nullable
	public static BlockPos ensure(MinecraftServer server, int k) {
		if (k == 0) {
			GreatForge.build(server);
			return GreatForge.center();
		}
		ServerLevel level = GreatForge.nether(server);
		BlockPos c = level == null ? null : centre(level, k);
		if (c == null) {
			return null;
		}
		int reach = GreatForge.HALL_REACH;
		for (int cx = (c.getX() - reach) >> 4; cx <= (c.getX() + reach) >> 4; cx++) {
			for (int cz = (c.getZ() - reach) >> 4; cz <= (c.getZ() + reach) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		if (stands(level, k)) {
			HellcraftMod.LOGGER.info("Vulcan's forge {} at {} (generated)", k, c.toShortString());
		} else {
			build(level, k, c);
		}
		return c;
	}

	/** Builds forge k whole on ground that was generated without it. */
	private static void build(ServerLevel level, int k, BlockPos c) {
		GreatForge.Mason m = GreatForge.mason(level);
		GreatForge.hall(m, c, true);
		GreatForge.vulcanAnvil(m, c);
		words(level, c);
		HellcraftMod.LOGGER.info("Vulcan's forge {} at {} (built on ground explored before it)", k, c.toShortString());
	}

	/** The words in a forge: its name over the north door's end of the hall, and the anvil's (also in world generation). */
	public static void words(ServerLevelAccessor level, BlockPos c) {
		GreatForge.anvilWords(level, c, false);
		Inscriptions.fixed(level, c.getX() + 0.5, c.getY() + 3.0, c.getZ() - 11.5, 0.0f, 1.2f, List.of(
				Component.literal("A FORGE OF VULCAN").withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD),
				Component.literal("Walk to the middle to wake Vulcan. Beaten, he sleeps here a while."),
				Component.literal("Vulcan's Anvil, across the hall, works blood armour.")));
	}

	/**
	 * The forges' places, checked by the geometry alone over the cells near the middle: none near the Great Forge, every two
	 * well apart, lair numbers that lead back to their cells, and (in the Forge of Dis) every floor over the lava and under
	 * the roof.
	 */
	public static List<String> check() {
		List<String> wrong = new ArrayList<>();
		int span = 6;
		int sites = 0;
		for (int i = -span; i <= span; i++) {
			for (int j = -span; j <= span; j++) {
				int[] c = ForgeGeometry.vulcanForgeAt(i, j);
				if (c == null) {
					continue;
				}
				sites++;
				int k = ForgeGeometry.vulcanLair(i, j);
				int[] back = ForgeGeometry.vulcanCell(k);
				if (back[0] != i || back[1] != j) {
					wrong.add("forge of cell " + i + "," + j + " numbered " + k + " leads back to " + back[0] + "," + back[1]);
				}
				if (ForgeGeometry.nearestVulcanForge(c[0], c[1]) != k) {
					wrong.add("forge of cell " + i + "," + j + " isn't the nearest to its own middle");
				}
				if (Math.hypot(c[0], c[1]) < ForgeGeometry.SEA_OUTER + 60) {
					wrong.add("forge of cell " + i + "," + j + " in the Slag Sea");
				}
				int floor = ForgeGeometry.vulcanForgeFloor(c[0], c[1]);
				if (floor <= ForgeGeometry.LAVA || floor + 22 > 127) {
					wrong.add("forge of cell " + i + "," + j + " floor at " + floor);
				}
				for (int[] n : new int[][]{{i + 1, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j - 1}}) {
					int[] o = ForgeGeometry.vulcanForgeAt(n[0], n[1]);
					if (o != null && Math.hypot(o[0] - c[0], o[1] - c[1]) < 150) {
						wrong.add("forges of cells " + i + "," + j + " and " + n[0] + "," + n[1] + " too close");
					}
				}
			}
		}
		if (sites < 100) {
			wrong.add("only " + sites + " forges near the middle");
		}
		return wrong;
	}
}
