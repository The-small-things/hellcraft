package net.thesmallthings.hellcraft.net;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.command.Perms;
import net.thesmallthings.hellcraft.util.Discord;
import net.thesmallthings.hellcraft.util.Replay;

import java.util.List;

/**
 * The server's news: everything the whole server is told in chat (a guardian slain, Lucifer beaten, a bounty, a ghost, a
 * pilgrimage's record, the Keys of Peter changing hands) goes through {@link #announce}, which says it in chat, writes it in
 * the Chronicle (kept with the world, the last {@link #KEEP} lines, read with /chronicle) and posts it to Discord if the
 * server has a webhook (discordWebhook).
 */
public final class News {
	private News() {
	}

	/** How many lines the Chronicle keeps. */
	public static final int KEEP = 300;
	/** Lines per page of /chronicle. */
	private static final int PAGE = 8;

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		ServerLifecycleEvents.SERVER_STARTED.register(Replay.started(server -> Discord.post("The gates of Hell are open (the server has started).")));
	}

	/** Tells the whole server, writes it in the Chronicle and posts it to Discord. */
	public static void announce(MinecraftServer server, Component message) {
		server.getPlayerList().broadcastSystemMessage(message, false);
		record(server, message.getString());
	}

	/** Writes a line in the Chronicle (and Discord) without saying it in chat. */
	public static void record(MinecraftServer server, String text) {
		HellState state = HellState.get(server);
		state.chronicle.add(new HellState.Chronicled(System.currentTimeMillis(), text));
		while (state.chronicle.size() > KEEP) {
			state.chronicle.removeFirst();
		}
		state.setDirty();
		Discord.post(text);
	}

	/** A page of the Chronicle, newest first (page 1 is the latest). */
	static List<Component> page(HellState state, int page, long now) {
		List<HellState.Chronicled> all = state.chronicle;
		int pages = Math.max(1, (all.size() + PAGE - 1) / PAGE);
		int p = Math.max(1, Math.min(pages, page));
		List<Component> out = new java.util.ArrayList<>();
		out.add(Component.literal("The Chronicle" + (all.isEmpty() ? ": nothing has happened yet." : ", page " + p + " of " + pages
				+ (p < pages ? " (/chronicle " + (p + 1) + " for older news)" : ""))).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		for (int i = all.size() - 1 - (p - 1) * PAGE, n = 0; i >= 0 && n < PAGE; i--, n++) {
			HellState.Chronicled c = all.get(i);
			out.add(Component.literal(ago(now - c.millis()) + "  ").withStyle(ChatFormatting.DARK_GRAY)
					.append(Component.literal(c.text()).withStyle(ChatFormatting.GRAY)));
		}
		return out;
	}

	/** "5 min ago", "3 h ago", "2 days ago". */
	static String ago(long millis) {
		long min = Math.max(0, millis / 60_000);
		if (min < 1) {
			return "just now";
		}
		if (min < 60) {
			return min + " min ago";
		}
		long h = min / 60;
		if (h < 48) {
			return h + " h ago";
		}
		return (h / 24) + " days ago";
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("chronicle")
				.executes(ctx -> show(ctx.getSource(), 1))
				.then(Commands.argument("page", IntegerArgument.integer(1))
						.executes(ctx -> show(ctx.getSource(), IntegerArgument.getInteger(ctx, "page")))));
		dispatcher.register(Commands.literal("hellcraft")
				.requires(Perms.GAMEMASTER)
				.then(Commands.literal("discord")
						.then(Commands.literal("check").executes(ctx -> {
							String result = Discord.selfTest();
							ctx.getSource().sendSuccess(() -> Component.literal(result), false);
							return 1;
						}))
						.then(Commands.literal("test").executes(ctx -> {
							String result = Discord.test();
							ctx.getSource().sendSuccess(() -> Component.literal(result), false);
							return 1;
						}))));
	}

	private static int show(CommandSourceStack source, int page) {
		page(HellState.get(source.getServer()), page, System.currentTimeMillis()).forEach(line -> source.sendSuccess(() -> line, false));
		return 1;
	}
}
