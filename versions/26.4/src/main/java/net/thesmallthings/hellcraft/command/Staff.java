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
import net.thesmallthings.hellcraft.blood.Admin;
import net.thesmallthings.hellcraft.blood.Companies;
import net.thesmallthings.hellcraft.blood.Fairness;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.blood.Sides;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.world.Protection;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Staff levels for /hellcraft (3.7): every /hellcraft command needs one of four ranks, the server's own op levels.
 * <ul>
 * <li>moderator (op level 1): looking only. {@code help}, {@code staff}, {@code perf}, {@code where}, {@code player <name>}
 * (hearts, side, company, combat and marks), {@code protect here}, {@code hall}, {@code bounty} (its status).</li>
 * <li>gamemaster (2): bosses, spawns, teleports, building, the world's events and {@code debug}.</li>
 * <li>admin (3): what changes players or the server: {@code give}, {@code revive}, a player's hearts, resets, live settings,
 * load-test bots.</li>
 * </ul>
 * A rank belongs to a path of words ({@code "give"}, {@code "player hearts"}, {@code "debug bots"}); a path not listed has its
 * parent's. The config's {@code commandLevels} moves any path. Modules hang their commands on the tree ({@link Tree}); once all
 * have, the merged /hellcraft node is rebuilt with each path's level (registered last, see HellcraftMod).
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

	/** Hellcraft's own levels, by path; everything else under /hellcraft is gamemaster. */
	static final Map<String, Rank> DEFAULTS = new LinkedHashMap<>();

	static {
		for (String path : List.of("help", "staff", "perf", "where", "player", "protect", "hall", "bounty")) {
			DEFAULTS.put(path, Rank.MODERATOR);
		}
		for (String path : List.of("perf reset", "protect test", "bounty now", "bounty clear", "player unlock", "player whiteroom", "player judge")) {
			DEFAULTS.put(path, Rank.GAMEMASTER);
		}
		for (String path : List.of("give", "revive", "config", "reload", "discord", "malebranche", "keys", "player hearts", "player bonus",
				"player reset", "player strip", "player prestige", "debug bots")) {
			DEFAULTS.put(path, Rank.ADMIN);
		}
	}

	/** The rank a /hellcraft path of words needs ("give", "player hearts"). */
	public static Rank rankOf(String path) {
		String set = HellConfig.get().commandLevels.get(path);
		Rank own = DEFAULTS.get(path);
		if (set != null) {
			return Rank.byName(set, own != null ? own : parentRank(path));
		}
		return own != null ? own : parentRank(path);
	}

	private static Rank parentRank(String path) {
		int cut = path.lastIndexOf(' ');
		return cut < 0 ? Rank.GAMEMASTER : rankOf(path.substring(0, cut));
	}

	/** Whether a path has a level of its own (so its node gets a check of its own). */
	private static boolean ownLevel(String path) {
		return DEFAULTS.containsKey(path) || HellConfig.get().commandLevels.containsKey(path) || path.indexOf(' ') < 0;
	}

	static boolean allowed(CommandSourceStack source, String path) {
		return source.permissions().hasPermission(rankOf(path).permission);
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Tree.under(Commands.argument("player", EntityArgument.player())
					.executes(ctx -> {
						ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
						whois(ctx.getSource(), p).forEach(l -> ctx.getSource().sendSuccess(() -> l, false));
						if (allowed(ctx.getSource(), "player hearts")) {
							Admin.inspect(p).forEach(l -> ctx.getSource().sendSuccess(() -> l, false));
						}
						return 1;
					}), "player"));
			dispatcher.register(Tree.under(Commands.literal("here").executes(ctx -> {
				ServerPlayer p = ctx.getSource().getPlayerOrException();
				String what = Protection.landmark(p.level(), p.blockPosition());
				ctx.getSource().sendSuccess(() -> Component.literal(what == null ? "Nothing is protected here."
						: what + " is protected here." + (HellConfig.get().protectLandmarks ? "" : " (protectLandmarks is off.)")), false);
				return 1;
			}), "protect"));
			dispatcher.register(Tree.test("protect", s -> Protection.selfTest()));
			dispatcher.register(Tree.test("staff", s -> selfTest()));
			dispatcher.register(Tree.test("commands", s -> CommandHelp.selfTest(dispatcher)));
			dispatcher.register(Tree.under(Commands.literal("staff").executes(Tree.say(s -> describe()))));
			CommandHelp.register(dispatcher);
			rebuild(dispatcher);
		});
	}

	/** Puts each path's rank on its node: the /hellcraft node is rebuilt, its tree carried over. */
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
		for (CommandNode<CommandSourceStack> word : literal.getChildren()) {
			top.then(copy(word, word.getName()));
		}
		dispatcher.register(top);
	}

	/**
	 * A node and its children again, a literal at a path with a level of its own checked for it. 26.4: a node's requirement must be
	 * a vanilla permission check, so the rank is read from the config when the commands are built (at start-up and on /reload).
	 */
	private static CommandNode<CommandSourceStack> copy(CommandNode<CommandSourceStack> node, String path) {
		ArgumentBuilder<CommandSourceStack, ?> b = node.createBuilder();
		if (node instanceof LiteralCommandNode && ownLevel(path)) {
			b.requires(Perms.of(rankOf(path).permission));
		}
		if (node.getRedirect() == null) {
			for (CommandNode<CommandSourceStack> child : node.getChildren()) {
				b.then(copy(child, child instanceof LiteralCommandNode ? path + " " + child.getName() : path));
			}
		}
		return b.build();
	}

	/** The levels in force, for /hellcraft staff. */
	static String describe() {
		StringBuilder out = new StringBuilder("Staff levels for /hellcraft (op levels; change any with commandLevels in the config, "
				+ "by its words, e.g. \"give\" or \"player hearts\"):");
		for (Rank r : Rank.values()) {
			StringBuilder words = new StringBuilder();
			for (String w : CommandHelp.paths()) {
				if (rankOf(w) == r) {
					words.append(words.isEmpty() ? "" : ", ").append(w);
				}
			}
			out.append("\n").append(r.name().toLowerCase(Locale.ROOT)).append(": ").append(words.isEmpty() ? "-" : words);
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

	/** For the smoke test: the default ranks of a few paths. */
	public static String selfTest() {
		return "Staff test: perf=" + rankOf("perf") + " goto=" + rankOf("goto") + " give=" + rankOf("give") + " player hearts=" + rankOf("player hearts")
				+ " debug test=" + rankOf("debug test");
	}
}
