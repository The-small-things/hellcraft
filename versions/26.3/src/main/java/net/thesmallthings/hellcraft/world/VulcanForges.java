package net.thesmallthings.hellcraft.world;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.util.Inscriptions;

import java.util.ArrayList;
import java.util.List;

/**
 * Vulcan's forges out in the Nether (3.7): besides the Great Forge at the centre, a domed hall in each region near the
 * middle and another out toward the border (ForgeGeometry.vulcanForge), each one of Vulcan's lairs (GuardianManager wakes
 * him in whichever someone walks into, each on its own) with Vulcan's Anvil in it. Each is built the first time someone
 * comes near (kept in HellState.vulcanForges as "forge:k").
 */
public final class VulcanForges {
	private VulcanForges() {
	}

	private static final int BUILD_RANGE = 96;
	private static int ticks;

	/** Vulcan's lair k's centre, on its floor (lair 0 is the Great Forge). */
	public static BlockPos centre(int k) {
		int[] c = ForgeGeometry.vulcanForge(k);
		return new BlockPos(c[0], ForgeGeometry.vulcanForgeFloor(k), c[1]);
	}

	/** True once Vulcan's lair k is built (the Great Forge's own flag for lair 0). */
	public static boolean built(MinecraftServer server, int k) {
		HellState state = HellState.get(server);
		return k <= 0 ? state.forgeBuilt : state.vulcanForges.contains(key(k));
	}

	private static String key(int k) {
		return "forge:" + k;
	}

	public static void tick(MinecraftServer server) {
		if (++ticks % 40 != 7) {
			return;
		}
		ServerLevel level = GreatForge.nether(server);
		if (level == null || level.players().isEmpty() || !HellWorldgen.isInferno(server.overworld())) {
			return;
		}
		for (int k = 1; k < ForgeGeometry.vulcanLairs(); k++) {
			if (built(server, k)) {
				continue;
			}
			BlockPos c = centre(k);
			for (ServerPlayer p : level.players()) {
				double dx = p.getX() - c.getX();
				double dz = p.getZ() - c.getZ();
				if (dx * dx + dz * dz < BUILD_RANGE * BUILD_RANGE && level.hasChunk(c.getX() >> 4, c.getZ() >> 4)) {
					build(server, k);
					return;
				}
			}
		}
	}

	/** Builds Vulcan's lair k (1 and up; 0 builds the Great Forge), once. */
	public static void build(MinecraftServer server, int k) {
		if (k <= 0) {
			GreatForge.build(server);
			return;
		}
		ServerLevel level = GreatForge.nether(server);
		HellState state = HellState.get(server);
		if (level == null || state.vulcanForges.contains(key(k))) {
			return;
		}
		BlockPos c = centre(k);
		for (int cx = (c.getX() - 40) >> 4; cx <= (c.getX() + 40) >> 4; cx++) {
			for (int cz = (c.getZ() - 40) >> 4; cz <= (c.getZ() + 40) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		GreatForge.hall(level, c, true);
		GreatForge.vulcanAnvil(level, c, false);
		Inscriptions.carve(level, c.offset(0, 0, -12), List.of(
				Component.literal("A FORGE OF VULCAN").withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD),
				Component.literal(ForgeGeometry.regionAt(c.getX(), c.getZ()).title()),
				Component.literal("Walk to the middle to wake Vulcan. Beaten, he sleeps here a while.")));
		state.vulcanForges.add(key(k));
		state.setDirty();
		HellcraftMod.LOGGER.info("Vulcan's forge {} of {} at {}", k, ForgeGeometry.OUTER_FORGES, c.toShortString());
	}

	/**
	 * The forges' places, checked by the geometry alone: each inside the border with room for its tunnels, clear of the
	 * Great Forge's mesa and the Slag Sea, well apart from the others, with its floor over the lava and under the roof.
	 */
	public static List<String> check() {
		List<String> wrong = new ArrayList<>();
		for (int k = 1; k < ForgeGeometry.vulcanLairs(); k++) {
			int[] c = ForgeGeometry.vulcanForge(k);
			double r = Math.hypot(c[0], c[1]);
			if (r + 40 > ForgeGeometry.BORDER) {
				wrong.add("forge " + k + " too near the border");
			}
			if (r < ForgeGeometry.SEA_OUTER + 40) {
				wrong.add("forge " + k + " in the Slag Sea");
			}
			int floor = ForgeGeometry.vulcanForgeFloor(k);
			if (floor <= ForgeGeometry.LAVA || floor + 22 > 127) {
				wrong.add("forge " + k + " floor at " + floor);
			}
			for (int j = 1; j < k; j++) {
				int[] o = ForgeGeometry.vulcanForge(j);
				if (Math.hypot(o[0] - c[0], o[1] - c[1]) < 150) {
					wrong.add("forges " + j + " and " + k + " too close");
				}
			}
		}
		return wrong;
	}
}
