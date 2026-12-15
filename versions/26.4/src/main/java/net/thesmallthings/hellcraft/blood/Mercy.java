package net.thesmallthings.hellcraft.blood;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Replay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A ghost's mercy (3.7): besides the lone revive for Blood Hearts, mercyGivers players (3) can each give one of their own
 * hearts at a Blood Altar to raise a ghost (/mercy name). The pledges wait {@link #WAIT_MINUTES} minutes for the rest; if
 * too few come, each giver gets their heart back. The ghost rises on the altar where the last heart was given.
 */
public final class Mercy {
	private Mercy() {
	}

	public static final int WAIT_MINUTES = 10;
	/** Hearts a giver keeps: the last of them can't be given. */
	public static final int KEEP = 2;

	private static final class Pledge {
		final List<UUID> givers = new ArrayList<>();
		long until;
	}

	/** Pledges waiting, by ghost. Kept in memory: a restart gives every pledged heart back. */
	private static final Map<UUID, Pledge> PLEDGES = new HashMap<>();
	private static int ticks;

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		ServerLifecycleEvents.SERVER_STOPPING.register(Replay.stopping(server -> {
			for (Pledge p : PLEDGES.values()) {
				p.givers.forEach(g -> giveBack(server, g));
			}
			PLEDGES.clear();
		}));
	}

	/** Once a second: pledges past their time give their hearts back. */
	public static void tick(MinecraftServer server) {
		if (++ticks % 20 != 0 || PLEDGES.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		HellState state = HellState.get(server);
		PLEDGES.entrySet().removeIf(e -> {
			HellState.Soul ghost = state.existing(e.getKey());
			boolean stillGhost = ghost != null && ghost.ghost;
			if (e.getValue().until > now && stillGhost) {
				return false;
			}
			for (UUID g : e.getValue().givers) {
				giveBack(server, g);
				ServerPlayer p = server.getPlayerList().getPlayer(g);
				if (p != null) {
					Dialogue.notice(p, Component.literal(stillGhost ? "Too few gave a heart for " + ghost.name + " in time: yours came back to you."
							: "Your pledged heart came back to you.").withStyle(ChatFormatting.GOLD));
				}
			}
			return true;
		});
	}

	static String give(ServerPlayer giver, String ghostName) {
		int needed = HellConfig.get().mercyGivers;
		if (needed <= 0) {
			return "A ghost's mercy is off on this server: revive ghosts at a Blood Altar with Blood Hearts (/revive).";
		}
		MinecraftServer server = giver.level().getServer();
		HellState state = HellState.get(server);
		Map.Entry<UUID, HellState.Soul> target = state.findByName(ghostName);
		if (target == null || !target.getValue().ghost) {
			return ghostName + " is not a ghost. /revive lists who is.";
		}
		HellState.Soul me = Hearts.soul(giver);
		if (me.ghost || target.getKey().equals(giver.getUUID())) {
			return "Only the living can give a heart.";
		}
		BlockPos altar = BloodAltar.near(giver, 5);
		if (altar == null) {
			return "Stand next to a Blood Altar (a respawn anchor on 3x3 crying obsidian) to give a heart.";
		}
		Pledge pledge = PLEDGES.computeIfAbsent(target.getKey(), k -> new Pledge());
		if (pledge.givers.contains(giver.getUUID())) {
			return "You've given a heart for " + target.getValue().name + " already: " + (needed - pledge.givers.size()) + " more must give one.";
		}
		if (me.hearts - 1 < KEEP) {
			return "You need more than " + KEEP + " hearts to give one.";
		}
		Hearts.add(giver, -1);
		pledge.givers.add(giver.getUUID());
		net.thesmallthings.hellcraft.util.Journey.award(giver, "journey/mercy");
		pledge.until = System.currentTimeMillis() + WAIT_MINUTES * 60_000L;
		ServerLevel level = giver.level();
		BloodAltar.ritual(level, altar, 20);
		level.playSound(null, altar, HellSounds.BLOOD_ALTAR_OFFER.value(), SoundSource.BLOCKS, 0.8f, 1.05f);
		String name = target.getValue().name;
		if (pledge.givers.size() >= needed) {
			PLEDGES.remove(target.getKey());
			List<String> givers = new ArrayList<>();
			for (UUID g : pledge.givers) {
				HellState.Soul s = state.existing(g);
				givers.add(s != null ? s.name : "someone");
			}
			Ghosts.revive(server, target.getKey(), new HellState.GlobalSpot(level.dimension(), altar.above()));
			BloodAltar.ritual(level, altar, 60);
			News.announce(server, Component.literal(String.join(", ", givers) + " each gave a heart to raise " + name + ".")
					.withStyle(ChatFormatting.GOLD));
			HellcraftMod.LOGGER.info("Mercy: {} raised by {}", name, String.join(", ", givers));
			return "Yours was the last heart: " + name + " rises.";
		}
		int more = needed - pledge.givers.size();
		News.announce(server, Component.literal(giver.getGameProfile().name() + " gave a heart to raise " + name + ": " + more + " more "
				+ (more == 1 ? "soul" : "souls") + " must give one at a Blood Altar within " + WAIT_MINUTES + " min (/mercy " + name + ").")
				.withStyle(ChatFormatting.GOLD));
		return "You gave a heart for " + name + ". If " + more + " more give one within " + WAIT_MINUTES + " min, they rise; if not, yours comes back.";
	}

	private static void giveBack(MinecraftServer server, UUID giver) {
		ServerPlayer p = server.getPlayerList().getPlayer(giver);
		if (p != null) {
			if (Hearts.add(p, 1) == 0) {
				BloodItems.give(p, BloodItems.heart(1));
			}
			return;
		}
		HellState state = HellState.get(server);
		HellState.Soul soul = state.existing(giver);
		if (soul != null) {
			soul.hearts = Math.min(Hearts.cap(soul), soul.hearts + 1);
			state.setDirty();
		}
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("mercy")
				.then(Commands.argument("name", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(HellState.get(server).souls().values().stream()
								.filter(s -> s.ghost).map(s -> s.name), builder)))
						.executes(ctx -> {
							String result = give(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name"));
							ctx.getSource().sendSuccess(() -> Component.literal(result), false);
							return 1;
						})));
	}
}
