package net.thesmallthings.hellcraft.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.thesmallthings.hellcraft.blood.Guide;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.codex.Codex;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.HellWorldgen;

import java.util.List;

/**
 * Keeps each player's compass, circle cards, Map of Hell and Journal up to date: on join, whenever they find a
 * Virgil's Rest, and whenever they beat a boss.
 */
public final class MapSync {
	private MapSync() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(MapPayload.TYPE, MapPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(JournalPayload.TYPE, JournalPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenJournalPayload.TYPE, OpenJournalPayload.CODEC);
		ServerPlayConnectionEvents.JOIN.register(Replay.join((handler, sender, server) -> {
			send(handler.getPlayer());
			sendJournal(handler.getPlayer());
		}));
	}

	/** Everything, to everyone: after the settings change (the cards can be turned off, the Guide's numbers move). */
	public static void sendAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			send(player);
			sendJournal(player);
		}
	}

	/** Opens a Codex entry for a player who has just met its boss, and tells them where to read it. */
	public static void unlockCodex(ServerPlayer player, String id) {
		Codex.Entry entry = Codex.byId(id);
		if (entry == null || !Hearts.soul(player).codex.add(id)) {
			return;
		}
		HellState.get(player.level().getServer()).setDirty();
		// a quick word, not a notice: it comes as a boss wakes, when there's no time to read
		Dialogue.status(player, Component.literal("Codex: " + entry.title().charAt(0) + entry.title().substring(1).toLowerCase(java.util.Locale.ROOT)
				+ " (").withStyle(ChatFormatting.GOLD)
				.append((net.thesmallthings.hellcraft.guest.Guests.is(player) ? Component.literal("/guide") : Component.keybind("key.hellcraft.journal")).withStyle(ChatFormatting.YELLOW))
				.append(Component.literal(")").withStyle(ChatFormatting.GOLD)));
		send(player);
	}

	/** Opens the Journal on the player's screen (/guide); for a guest, a book of the page asked for (or the contents). */
	public static void openJournal(ServerPlayer player, String page) {
		if (net.thesmallthings.hellcraft.guest.Guests.is(player)) {
			net.thesmallthings.hellcraft.guest.GuestJournal.open(player, page);
		} else if (ServerPlayNetworking.canSend(player, OpenJournalPayload.TYPE)) {
			ServerPlayNetworking.send(player, OpenJournalPayload.INSTANCE);
		} else {
			player.sendSystemMessage(Component.literal("The Journal needs Hellcraft on your side too: install it, then press J."));
		}
	}

	/** The Guide's pages, with this player's own page of Minos's judgement (Sins). */
	public static void sendJournal(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, JournalPayload.TYPE)) {
			ServerPlayNetworking.send(player, new JournalPayload(net.thesmallthings.hellcraft.blood.Sins.withJudgement(player,
					Guide.pages(player.level().getServer()))));
		}
	}

	/** The map state: call when the player finds a Rest or beats a boss. */
	public static void send(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, MapPayload.TYPE)) {
			return;
		}
		HellState.Soul soul = HellState.get(player.level().getServer()).existing(player.getUUID());
		List<String> visited = soul == null ? List.of() : List.copyOf(soul.visited);
		List<String> beaten = soul == null ? List.of() : List.copyOf(soul.guardianSpoils.keySet());
		List<String> codex = soul == null ? List.of() : List.copyOf(soul.codex);
		boolean inferno = HellWorldgen.isInferno(player.level().getServer().overworld());
		ServerPlayNetworking.send(player, new MapPayload(inferno, HellConfig.get().circleTitles, visited, beaten, codex,
				soul == null ? 0 : soul.spheres));
	}
}
