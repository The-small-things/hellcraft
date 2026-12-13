package net.thesmallthings.hellcraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.Permissions;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.Companies;
import net.thesmallthings.hellcraft.blood.Fairness;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.blood.Sides;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.world.Protection;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Staff levels for /hellcraft (3.7): every /hellcraft command needs one of four ranks, the server's own op levels.
 * <ul>
 * <li>moderator (op level 1): looking only. {@code perf}, {@code whois} (a player's hearts, side, company, combat and marks),
 * {@code protect here}, {@code hall}, {@code bounty} (its status), {@code where}.</li>
 * <li>gamemaster (2): the tests and teleports, as before.</li>
 * <li>admin (3): what changes players or the server: hearts and items given or taken, resets, live settings, stand-in bots.</li>
 * </ul>
 * The config's {@code commandLevels} moves any command by its first word. Every module registers its own /hellcraft words;
 * once all have, the merged /hellcraft node is rebuilt with each word's level (registered last, see HellcraftMod).
 */
public final class Staff {
	private Staff() {
	}

	public enum Rank {
		MODERATOR(Permissions.COMMANDS_MODERATOR), GAMEMASTER(Permissions.COMMANDS_GAMEMASTER), ADMIN(Permissions.COMMANDS_ADMIN),
		OWNER(Permissions.COMMANDS_OWNER);

		final Permission permission;

		Rank(Permission permission) {
			this.permission = permission;
		}

		static Rank byName(String name, Rank otherwise) {
			for (Rank r : values()) {
				if (r.name().equalsIgnoreCase(name)) {
					return r;
				}
			}
			return otherwise;
		}
	}

	static final List<String> MODERATOR = List.of("perf", "whois", "protect", "hall", "bounty", "where");
	static final List<String> ADMIN = List.of("sethearts", "giveheart", "givebane", "givearmour", "giveitem", "giveweapon", "givefragment",
			"setbonus", "reset", "strip", "config", "bots", "loadout", "charge", "revive", "reload", "discord", "malebranche", "prestige");

	/** The rank a /hellcraft word needs. */
	public static Rank rankOf(String word) {
		String set = HellConfig.get().commandLevels.get(word);
		Rank fallback = MODERATOR.contains(word) ? Rank.MODERATOR : ADMIN.contains(word) ? Rank.ADMIN : Rank.GAMEMASTER;
		return set == null ? fallback : Rank.byName(set, fallback);
	}

	static boolean allowed(CommandSourceStack source, String word) {
		return source.permissions().hasPermission(rankOf(word).permission);
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("hellcraft")
					.then(Commands.literal("whois")
							.then(Commands.argument("player", EntityArgument.player())
									.executes(ctx -> {
										whois(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")).forEach(l -> ctx.getSource().sendSuccess(() -> l, false));
										return 1;
									})))
					.then(Commands.literal("protect")
							.then(Commands.literal("here").executes(ctx -> {
								ServerPlayer p = ctx.getSource().getPlayerOrException();
								String what = Protection.landmark(p.level(), p.blockPosition());
								ctx.getSource().sendSuccess(() -> Component.literal(what == null ? "Nothing is protected here."
										: what + " is protected here." + (HellConfig.get().protectLandmarks ? "" : " (protectLandmarks is off.)")), false);
								return 1;
							}))
							.then(Commands.literal("test").executes(ctx -> {
								ctx.getSource().sendSuccess(() -> Component.literal(Protection.selfTest()), false);
								return 1;
							})))
					.then(Commands.literal("staff")
							.executes(ctx -> {
								ctx.getSource().sendSuccess(() -> Component.literal(describe()), false);
								return 1;
							})));
			rebuild(dispatcher);
		});
	}

	/** Puts each /hellcraft word's rank on its node: the /hellcraft node is rebuilt, its words carried over. */
	@SuppressWarnings("unchecked")
	static void rebuild(CommandDispatcher<CommandSourceStack> dispatcher) {
		CommandNode<CommandSourceStack> root = dispatcher.getRoot();
		CommandNode<CommandSourceStack> old = root.getChild("hellcraft");
		if (!(old instanceof LiteralCommandNode<CommandSourceStack> literal)) {
			return;
		}
		try {
			for (String name : new String[]{"children", "literals"}) {
				Field f = CommandNode.class.getDeclaredField(name);
				f.setAccessible(true);
				((Map<String, ?>) f.get(root)).remove("hellcraft");
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			HellcraftMod.LOGGER.warn("Could not set staff levels on /hellcraft; it keeps the gamemaster level", e);
			return;
		}
		LiteralArgumentBuilder<CommandSourceStack> top = Commands.literal("hellcraft")
				.requires(Perms.of(Rank.MODERATOR.permission));
		if (literal.getCommand() != null) {
			top.executes(literal.getCommand());
		}
		Collection<CommandNode<CommandSourceStack>> words = literal.getChildren();
		for (CommandNode<CommandSourceStack> word : words) {
			ArgumentBuilder<CommandSourceStack, ?> b = word.createBuilder();
			String name = word.getName();
			// 26.4: a node's requirement must be a vanilla permission check, so the rank is read from the config when the
			// commands are built (at start-up and on /reload), not on every use
			b.requires(Perms.of(rankOf(name).permission));
			if (word.getRedirect() == null) {
				for (CommandNode<CommandSourceStack> child : word.getChildren()) {
					b.then(child);
				}
			}
			top.then(b);
		}
		dispatcher.register(top);
	}

	/** The levels in force, for /hellcraft staff. */
	static String describe() {
		StringBuilder out = new StringBuilder("Staff levels for /hellcraft (op levels; change any with commandLevels in the config):");
		for (Rank r : Rank.values()) {
			out.append("\n").append(r.name().toLowerCase(Locale.ROOT)).append(": ");
			StringBuilder words = new StringBuilder();
			for (String w : List.of("perf", "whois", "protect", "hall", "bounty", "where", "goto", "arena", "boss", "sethearts", "giveheart", "config", "bots", "reset", "strip")) {
				if (rankOf(w) == r) {
					words.append(words.isEmpty() ? "" : ", ").append(w);
				}
			}
			out.append(words.isEmpty() ? "-" : words + (r == Rank.GAMEMASTER ? " and the tests" : ""));
		}
		return out.toString();
	}

	/** What a moderator needs to know about a player. */
	static List<Component> whois(CommandSourceStack source, ServerPlayer p) {
		HellState.Soul soul = Hearts.soul(p);
		HellState.Company company = Companies.of(source.getServer(), p.getUUID());
		Sides.Side side = Sides.of(p);
		long now = source.getServer().overworld().getGameTime();
		return List.of(
				Hearts.describe(p.getGameProfile().name(), soul),
				Component.literal("  Side: " + (side == null ? "none" : side.plural) + "; company: " + (company == null ? "none" : company.name + " [" + company.tag + "]"))
						.withStyle(ChatFormatting.GRAY),
				Component.literal("  Deaths " + soul.deaths + (soul.ghost ? ", a ghost" : "") + (soul.graceTicks > 0 ? ", newcomer (" + Fairness.minutesLeft(soul) + " min left)" : "")
						+ (soul.cainUntil > now ? ", bears Cain's Mark" : "") + (Fairness.inCombat(p) ? ", in combat" : "")).withStyle(ChatFormatting.GRAY),
				Component.literal("  At " + p.blockPosition().toShortString() + " in " + p.level().dimension().identifier()).withStyle(ChatFormatting.GRAY));
	}

	/** For the smoke test: the default ranks of a few words. */
	public static String selfTest() {
		return "Staff test: perf=" + rankOf("perf") + " goto=" + rankOf("goto") + " sethearts=" + rankOf("sethearts");
	}
}
