package net.thesmallthings.hellcraft.command;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Load-test bots for a big server ({@code /hellcraft debug bots <n>}): fake players (Fabric's FakePlayer) put into the overworld
 * so that everything Hellcraft does near players (the damned, Hell's monsters, wall rooms, guardians waking, chunks
 * loading and generating) runs for them too, and {@code /hellcraft perf} shows what it costs. Real game clients can't
 * stand in, since joining needs the client mod. Each bot walks between places on its own ring of Hell at a walking pace,
 * along the ground. Bots are never saved: they leave with {@code /hellcraft debug bots stop} or when the server stops, and
 * their souls are forgotten.
 */
public final class Bots {
	private Bots() {
	}

	/** Walking pace, blocks a tick (vanilla walks at about 4.3 blocks a second). */
	private static final double PACE = 0.22;

	private static final class Bot {
		final FakePlayer player;
		final double ring;
		double angle;
		double targetAngle;

		Bot(FakePlayer player, double ring, double angle) {
			this.player = player;
			this.ring = ring;
			this.angle = angle;
			this.targetAngle = angle;
		}
	}

	private static final List<Bot> BOTS = new ArrayList<>();
	private static int ticks;

	public static void register() {
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Replay.tick(server ->
				net.thesmallthings.hellcraft.util.Perf.time("Bots", Bots::tick, server)));
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(Replay.stopping(Bots::stop));
	}

	/** Puts n more bots into the overworld, spread over the circles from the Dark Wood to Cocytus. */
	public static String start(MinecraftServer server, int n) {
		ServerLevel level = server.overworld();
		for (int i = 0; i < n; i++) {
			int k = BOTS.size();
			String name = "hc_bot_" + k;
			UUID id = UUID.nameUUIDFromBytes(("hellcraft-bot:" + k).getBytes(StandardCharsets.UTF_8));
			FakePlayer player = FakePlayer.get(level, new GameProfile(id, name));
			// rings from just inside the Gate of Hell to Cocytus, the bots spread evenly over them and round the map
			double ring = InfernoGeometry.scaled(3000 - (k * 337 % 2600));
			double angle = k * 2.399963; // the golden angle: no two bots start together
			Bot bot = new Bot(player, ring, angle);
			place(level, bot);
			level.addNewPlayer(player);
			BOTS.add(bot);
		}
		HellcraftMod.LOGGER.info("Load-test bots: {} walking", BOTS.size());
		return BOTS.size() + " bots walking in the overworld (/hellcraft perf for the cost, /hellcraft debug bots stop to send them away)";
	}

	public static String stop(MinecraftServer server) {
		int n = BOTS.size();
		if (n == 0) {
			return "No bots to send away";
		}
		HellState state = HellState.get(server);
		for (Bot bot : BOTS) {
			ServerPlayer p = bot.player;
			if (p.level() instanceof ServerLevel level) {
				level.removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
			}
			state.forget(p.getUUID());
		}
		BOTS.clear();
		return n + " bots sent away";
	}

	/** For the smoke test: the bots are in the overworld's player list, where Hellcraft's systems look for players. */
	public static String test(MinecraftServer server) {
		ServerLevel level = server.overworld();
		long seen = BOTS.stream().filter(b -> level.players().contains(b.player)).count();
		return "Bots test: " + BOTS.size() + " walking, " + seen + " seen by the overworld";
	}

	private static void tick(MinecraftServer server) {
		if (BOTS.isEmpty()) {
			return;
		}
		ticks++;
		ServerLevel level = server.overworld();
		for (Bot bot : BOTS) {
			double step = PACE / bot.ring;
			double left = bot.targetAngle - bot.angle;
			if (Math.abs(left) <= step) {
				// somewhere new along the ring, up to a few hundred blocks away
				bot.targetAngle = bot.angle + (level.getRandom().nextDouble() - 0.5) * (600.0 / bot.ring);
			} else {
				bot.angle += Math.signum(left) * step;
			}
			if (ticks % 2 == 0) {
				place(level, bot);
			}
		}
	}

	private static void place(ServerLevel level, Bot bot) {
		double x = Math.cos(bot.angle) * bot.ring;
		double z = Math.sin(bot.angle) * bot.ring;
		int bx = (int) Math.floor(x);
		int bz = (int) Math.floor(z);
		// only stand on ground already there: a chunk not yet loaded gives height at the bottom of the world
		double y = level.isLoaded(new net.minecraft.core.BlockPos(bx, 0, bz))
				? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) : bot.player.getY();
		bot.player.setPos(x, y, z);
		bot.player.setYRot((float) Math.toDegrees(bot.angle) + 180.0f);
		if (bot.player.level() == level && level.players().contains(bot.player)) {
			level.getChunkSource().move(bot.player);
		}
	}
}
