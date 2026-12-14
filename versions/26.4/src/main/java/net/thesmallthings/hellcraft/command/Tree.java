package net.thesmallthings.hellcraft.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;

import java.util.function.Function;

/**
 * Where Hellcraft's modules hang their /hellcraft commands (3.7 tidy-up). The tree is grouped by topic: {@code player},
 * {@code give}, {@code boss}, {@code spawn}, {@code goto}, {@code build}, the world's own words ({@code wind}, {@code holiday},
 * ...) and {@code debug} for everything only tests and CI use. A module registers a node under a path with {@link #under};
 * Brigadier merges every module's nodes into one tree, and {@link Staff} puts each path's staff level on it afterwards.
 * Every path needs a line in {@link CommandHelp} ({@code /hellcraft debug test commands} checks).
 */
public final class Tree {
	private Tree() {
	}

	/** {@code node} at /hellcraft {@code path...} node. */
	public static LiteralArgumentBuilder<CommandSourceStack> under(ArgumentBuilder<CommandSourceStack, ?> node, String... path) {
		ArgumentBuilder<CommandSourceStack, ?> inner = node;
		for (int i = path.length - 1; i >= 0; i--) {
			inner = Commands.literal(path[i]).then(inner);
		}
		return Commands.literal("hellcraft").requires(Perms.GAMEMASTER).then(inner);
	}

	/** {@code node} at /hellcraft player <player> {@code path...} node (read the player with {@code EntityArgument.getPlayer(ctx, "player")}). */
	public static LiteralArgumentBuilder<CommandSourceStack> player(ArgumentBuilder<CommandSourceStack, ?> node, String... path) {
		ArgumentBuilder<CommandSourceStack, ?> inner = node;
		for (int i = path.length - 1; i >= 0; i--) {
			inner = Commands.literal(path[i]).then(inner);
		}
		return under(Commands.argument("player", EntityArgument.player()).then(inner), "player");
	}

	/** {@code /hellcraft debug test <name>}: a self-check that answers in one line (the smoke test greps it). */
	public static LiteralArgumentBuilder<CommandSourceStack> test(String name, Function<CommandSourceStack, String> check) {
		return under(Commands.literal(name).executes(say(check)), "debug", "test");
	}

	/** {@code /hellcraft build <name>}. */
	public static LiteralArgumentBuilder<CommandSourceStack> build(String name, Function<CommandSourceStack, String> build) {
		return under(Commands.literal(name).executes(say(build)), "build");
	}

	/** Runs {@code f} and says its answer to the source. */
	public static Command<CommandSourceStack> say(Function<CommandSourceStack, String> f) {
		return ctx -> {
			String out = f.apply(ctx.getSource());
			ctx.getSource().sendSuccess(() -> Component.literal(out), false);
			return 1;
		};
	}
}
