package net.thesmallthings.hellcraft.blood;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Named by the first (3.7): the first soul to reach each circle, to slay each guardian, to beat Lucifer, to reach Purgatory
 * and the Empyrean and to finish the Pilgrimage is named for it for good. The whole server hears it (and the Chronicle keeps
 * it), /chronicle firsts lists them, and the first to slay a guardian is named in glowing words at the lair they slew it in.
 */
public final class Firsts {
	private Firsts() {
	}

	private static int ticks;

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
	}

	/** Once a second: the first soul into each circle of Hell. */
	public static void tick(MinecraftServer server) {
		if (++ticks % 20 != 0) {
			return;
		}
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level)) {
			return;
		}
		HellState state = HellState.get(server);
		for (ServerPlayer p : level.players()) {
			if (p.isSpectator() || p.isCreative() || p instanceof net.fabricmc.fabric.api.entity.FakePlayer) {
				continue;
			}
			Circle circle = InfernoGeometry.circleAt(p.getX(), p.getZ());
			if (circle.depth() < 1) {
				continue;
			}
			String key = "circle:" + circle.name().toLowerCase(java.util.Locale.ROOT);
			if (!state.firsts.containsKey(key)) {
				claim(server, key, List.of(p.getGameProfile().name()), "the first soul to reach " + circle.title());
			}
		}
	}

	/**
	 * Names whoever did a deed first, if nobody has before: tells everyone ("Ann is the first soul to ...") and keeps it.
	 * Returns true if this was the first time.
	 */
	public static boolean claim(MinecraftServer server, String key, List<String> names, String deed) {
		HellState state = HellState.get(server);
		if (names.isEmpty() || state.firsts.containsKey(key)) {
			return false;
		}
		state.firsts.put(key, String.join(", ", names) + "\t" + System.currentTimeMillis());
		state.setDirty();
		String who = names.size() == 1 ? names.getFirst() + " is " : String.join(", ", names) + " are ";
		News.announce(server, Component.literal("✦ " + who + deed.replaceFirst("^the first soul", names.size() == 1 ? "the first soul" : "the first souls")
				+ ". Hell will remember the name" + (names.size() == 1 ? "." : "s.")).withStyle(ChatFormatting.LIGHT_PURPLE));
		HellcraftMod.LOGGER.info("First: {} by {}", key, String.join(", ", names));
		return true;
	}

	/** Who did it first and when ("Ann, 3 Dec 2026"), or null. */
	public static String who(HellState state, String key) {
		String v = state.firsts.get(key);
		if (v == null) {
			return null;
		}
		String[] parts = v.split("\t", 2);
		return parts.length < 2 ? parts[0] : parts[0] + ", " + date(Long.parseLong(parts[1]));
	}

	static String date(long millis) {
		return DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ROOT).format(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC));
	}

	/** The firsts in the order they happened. */
	static List<Component> list(HellState state) {
		List<Component> out = new ArrayList<>();
		if (state.firsts.isEmpty()) {
			out.add(Component.literal("Nobody has been first to anything yet: the first soul into each circle, the first to slay each guardian, "
					+ "and more, are named here for good.").withStyle(ChatFormatting.GRAY));
			return out;
		}
		out.add(Component.literal("Named by the first:").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
		for (Map.Entry<String, String> e : state.firsts.entrySet()) {
			out.add(Component.literal("  " + describe(e.getKey()) + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(who(state, e.getKey())).withStyle(ChatFormatting.WHITE)));
		}
		return out;
	}

	/** "Into Circle II — Lust", "Slew Minos". */
	static String describe(String key) {
		String[] parts = key.split(":", 2);
		String what = parts.length > 1 ? parts[1] : "";
		return switch (parts[0]) {
			case "circle" -> {
				try {
					yield "Into " + Circle.valueOf(what.toUpperCase(java.util.Locale.ROOT)).title();
				} catch (IllegalArgumentException e) {
					yield "Into " + what;
				}
			}
			case "guardian" -> {
				net.thesmallthings.hellcraft.hazard.guardian.Guardian g = net.thesmallthings.hellcraft.hazard.guardian.Guardian.byId(what);
				yield "Slew " + (g != null ? g.title : what);
			}
			case "lucifer" -> "Beat Lucifer";
			case "purgatory" -> "Climbed out to Purgatory";
			case "empyrean" -> "Reached the Empyrean";
			case "pilgrim" -> "Finished the Pilgrimage";
			default -> key;
		};
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("chronicle").then(Commands.literal("firsts").executes(ctx -> {
			list(HellState.get(ctx.getSource().getServer())).forEach(line -> ctx.getSource().sendSuccess(() -> line, false));
			return 1;
		})));
	}
}
