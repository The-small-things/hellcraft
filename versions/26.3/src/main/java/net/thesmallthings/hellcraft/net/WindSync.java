package net.thesmallthings.hellcraft.net;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.WindStreams;

/**
 * Picks this world's wind streams as the overworld loads (before any of Lust is generated, since their pads level the
 * ground): a new world draws its own from its seed and keeps them in HellState; a world made before 3.4 keeps the
 * first layout. Each player is told on joining (WindPayload), so their game blows the same streams. It also records the
 * map's scale a new world is made at (HellState.mapScale) and warns when an older world was made at another one.
 */
public final class WindSync {
	private WindSync() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(WindPayload.TYPE, WindPayload.CODEC);
		ServerLevelEvents.LOAD.register(Replay.level((server, level) -> {
			if (level.dimension() == Level.OVERWORLD) {
				choose(level);
			}
		}));
		ServerPlayConnectionEvents.JOIN.register(Replay.join((handler, sender, server) -> {
			send(handler.getPlayer());
			warnScale(handler.getPlayer());
		}));
	}

	/** The scale this world was made at differs from this version's map: new chunks won't line up with the old. */
	public static boolean scaleMismatch(ServerLevel overworld) {
		HellState state = HellState.get(overworld.getServer());
		return HellWorldgen.isInferno(overworld) && Math.abs(state.mapScale - InfernoGeometry.SCALE) > 1e-6;
	}

	private static String scaleWarning(ServerLevel overworld) {
		HellState state = HellState.get(overworld.getServer());
		return "This world was made with Hell drawn " + state.mapScale + " times its first size, but this version of Hellcraft draws it "
				+ InfernoGeometry.SCALE + " times (radius " + InfernoGeometry.BORDER_RADIUS + "). New ground won't line up with the old: "
				+ "start a new world, or keep playing this one on the Hellcraft version it was made with.";
	}

	private static void warnScale(ServerPlayer player) {
		ServerLevel overworld = player.level().getServer().overworld();
		if (scaleMismatch(overworld) && player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
			Dialogue.notice(player, Component.literal(scaleWarning(overworld)).withStyle(ChatFormatting.RED));
		}
	}

	private static void choose(ServerLevel overworld) {
		HellState state = HellState.get(overworld.getServer());
		if (!state.windChosen) {
			state.windSeed = WindStreams.seedFor(overworld.getSeed());
			state.windChosen = true;
			state.mapScale = InfernoGeometry.SCALE;
			state.setDirty();
		}
		if (scaleMismatch(overworld)) {
			HellcraftMod.LOGGER.warn(scaleWarning(overworld));
		} else {
			HellcraftMod.LOGGER.info("Map of Hell: drawn {} times its first size, border radius {}", InfernoGeometry.SCALE, InfernoGeometry.BORDER_RADIUS);
		}
		WindStreams.use(state.windSeed);
		HellcraftMod.LOGGER.info("Lust's wind: {} streams ({})", WindStreams.all().size(),
				state.windSeed == WindStreams.LEGACY ? "the first layout, from before 3.4" : "this world's own");
	}

	public static void send(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, WindPayload.TYPE)) {
			ServerPlayNetworking.send(player, new WindPayload(WindStreams.seed()));
		}
	}
}
