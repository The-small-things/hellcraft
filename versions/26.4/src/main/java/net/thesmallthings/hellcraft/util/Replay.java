package net.thesmallthings.hellcraft.util;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * Flashback (the replay mod) plays a recording back through a server of its own, a ReplayServer inside the client,
 * with the recorded players as fake ServerPlayers and the viewer's camera as another. Hellcraft's server side must
 * stay out of it: a recorded player walking past a lair would wake its guardian again and play its intro to the
 * camera, the damned and onlookers would come out, landmarks would be built into the replay's world. Every
 * Hellcraft tick, join, entity-load, chunk-load, start-up and shut-down handler is registered through these wrappers,
 * which skip it on a replay server. Shutting down matters too: Flashback stops its ReplayServer when the replay
 * closes, which fires SERVER_STOPPING on a server that has no overworld, so a handler that reaches for the overworld
 * or HellState would throw there. The recording itself already holds everything Hellcraft sent at the time.
 * (The client keeps the recorded cutscenes and camera shakes off Flashback's camera: client.FlashbackCompat.)
 */
public final class Replay {
	private Replay() {
	}

	private static final String REPLAY_SERVER = "com.moulberry.flashback.playback.ReplayServer";

	@Nullable
	private static MinecraftServer last;
	private static boolean lastIs;

	/** Whether this server is Flashback playing a recording back. */
	public static boolean is(@Nullable MinecraftServer server) {
		if (server == null) {
			return false;
		}
		if (server == last) {
			return lastIs;
		}
		boolean is = false;
		for (Class<?> c = server.getClass(); c != null; c = c.getSuperclass()) {
			if (c.getName().equals(REPLAY_SERVER)) {
				is = true;
				break;
			}
		}
		last = server;
		lastIs = is;
		return is;
	}

	public static ServerTickEvents.EndTick tick(ServerTickEvents.EndTick handler) {
		return server -> {
			if (!is(server)) {
				handler.onEndTick(server);
			}
		};
	}

	public static ServerPlayConnectionEvents.Join join(ServerPlayConnectionEvents.Join handler) {
		return (listener, sender, server) -> {
			if (!is(server)) {
				handler.onPlayReady(listener, sender, server);
			}
		};
	}

	public static ServerPlayerEvents.Join playerJoin(ServerPlayerEvents.Join handler) {
		return player -> {
			if (!is(player.level().getServer())) {
				handler.onJoin(player);
			}
		};
	}

	public static ServerEntityEvents.Load load(ServerEntityEvents.Load handler) {
		return (entity, level) -> {
			if (!is(level.getServer())) {
				handler.onLoad(entity, level);
			}
		};
	}

	public static ServerLifecycleEvents.ServerStarted started(ServerLifecycleEvents.ServerStarted handler) {
		return server -> {
			if (!is(server)) {
				handler.onServerStarted(server);
			}
		};
	}

	public static ServerLifecycleEvents.ServerStopping stopping(ServerLifecycleEvents.ServerStopping handler) {
		return server -> {
			if (!is(server)) {
				handler.onServerStopping(server);
			}
		};
	}

	public static ServerChunkEvents.Load chunk(ServerChunkEvents.Load handler) {
		return (level, chunk, generated) -> {
			if (!is(level.getServer())) {
				handler.onChunkLoad(level, chunk, generated);
			}
		};
	}

	public static ServerLevelEvents.Load level(ServerLevelEvents.Load handler) {
		return (server, level) -> {
			if (!is(server)) {
				handler.onLevelLoad(server, level);
			}
		};
	}
}
