package net.thesmallthings.hellcraft.guest;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.VersionPayload;
import net.thesmallthings.hellcraft.util.Replay;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;

/**
 * Guests: players who join without Hellcraft on their side. Bedrock players can't ever have it (Geyser joins the server for
 * them as a plain Java client), so this is what Bedrock crossplay stands on. Off unless the config's {@code guests} says so:
 * {@code off}, {@code bedrock} (only players Floodgate vouches for) or {@code all} (any plain Java client too).
 *
 * A guest's game knows nothing of Hellcraft's blocks, items, creatures and sounds, and would be thrown out by the first one it
 * heard of. So as packets are written for a guest's connection (and only a guest's), each is swapped for a vanilla one
 * ({@link StandIns}, {@link GuestEntities}, the mixins in mixin/guest), and the danger marks are drawn with particles
 * ({@link GuestMarks}). Players with the mod get exactly the packets they always did. The plan is docs/BEDROCK.md.
 */
public final class Guests {
	private Guests() {
	}

	public static final String OFF = "off";
	public static final String BEDROCK = "bedrock";
	public static final String ALL = "all";

	private static final PacketContext.Key<Boolean> GUEST = PacketContext.key(HellcraftMod.id("guest"));

	public static void register() {
		GuestEntities.register();
		GuestMarks.register();
		ServerPlayConnectionEvents.JOIN.register(Replay.join((handler, sender, server) -> {
			if (is(handler.getPlayer())) {
				HellcraftMod.LOGGER.info("{} joined as a guest (without Hellcraft)", handler.getPlayer().getGameProfile().name());
				Dialogue.notice(handler.getPlayer(), Component.literal("You joined without the Hellcraft mod, so its creatures, blocks and "
						+ "items look like ordinary Minecraft ones. Coloured outlines on the ground show where a boss will strike: get out of "
						+ "red, block white with a shield, dodge purple.").withStyle(ChatFormatting.GOLD));
			}
		}));
	}

	/** The config's setting, made one of the three. */
	public static String setting(String guests) {
		String s = guests == null ? OFF : guests.trim().toLowerCase(Locale.ROOT);
		return s.equals(BEDROCK) || s.equals(ALL) ? s : OFF;
	}

	/**
	 * While a player joins: may they play without the mod? Decided once per connection and remembered on it (Fabric's registry
	 * sync and JoinCheck both ask, in either order).
	 */
	public static boolean admit(ServerConfigurationPacketListenerImpl handler) {
		PacketContext context = handler.getPacketContext();
		Boolean known = context.get(GUEST);
		if (known == null) {
			known = !ServerConfigurationNetworking.canSend(handler, VersionPayload.TYPE) && welcome(handler.getOwner());
			context.set(GUEST, known);
		}
		return known;
	}

	private static boolean welcome(GameProfile profile) {
		return switch (setting(HellConfig.get().guests)) {
			case ALL -> true;
			case BEDROCK -> fromBedrock(profile.id());
			default -> false;
		};
	}

	public static boolean is(ServerPlayer player) {
		return player.connection != null && Boolean.TRUE.equals(player.connection.getPacketContext().get(GUEST));
	}

	/** Is this thread writing a packet for a guest right now? */
	public static boolean writing() {
		PacketContext context = PacketContext.get();
		return context != null && Boolean.TRUE.equals(context.get(GUEST));
	}

	// ------------------------------------------------------------------ Floodgate (optional, so found by reflection)

	private static boolean looked;
	private static Method floodgate;
	private static Method isBedrock;

	/** Did this player come through Geyser? Only Floodgate can say (a name or a UUID could be made up). */
	public static synchronized boolean fromBedrock(UUID id) {
		if (!looked) {
			looked = true;
			if (FabricLoader.getInstance().isModLoaded("floodgate")) {
				try {
					Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
					floodgate = api.getMethod("getInstance");
					isBedrock = api.getMethod("isFloodgatePlayer", UUID.class);
				} catch (ReflectiveOperationException e) {
					floodgate = null;
					HellcraftMod.LOGGER.error("Floodgate is installed, but Hellcraft can't ask it who plays on Bedrock", e);
				}
			}
		}
		if (floodgate == null) {
			return false;
		}
		try {
			return (Boolean) isBedrock.invoke(floodgate.invoke(null), id);
		} catch (ReflectiveOperationException e) {
			HellcraftMod.LOGGER.error("Floodgate couldn't say whether {} plays on Bedrock", id, e);
			return false;
		}
	}

	/** /hellcraft debug test guests (the smoke test). */
	public static String selfTest(net.minecraft.server.level.ServerLevel level) {
		String problem = StandIns.check();
		if (problem == null) {
			problem = GuestEntities.check(level);
		}
		return problem == null ? "Guests OK (setting: " + setting(HellConfig.get().guests) + "; " + StandIns.describe() + ")" : "Guests FAILED: " + problem;
	}
}
