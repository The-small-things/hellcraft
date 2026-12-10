package net.thesmallthings.hellcraft.blood;

import net.thesmallthings.hellcraft.command.Perms;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.StringArgument;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.News;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Companies (3.7): on a server of 50 to 100, souls band together. /company create name tag founds one (the tag, 2 to 4
 * letters, goes before its members' names in the tab list); its leader invites (/company invite), the invited join
 * (/company join name, within {@link #INVITE_MINUTES}), anyone can leave, the leader can kick, hand over the lead or disband.
 * At most companyMaxMembers. Members can't hurt each other (unless companyFriendlyFire), and /cc talks to the company alone.
 * Companies are what Founding Rests and the sides will build on.
 */
public final class Companies {
	private Companies() {
	}

	public static final int INVITE_MINUTES = 5;
	public static final int MAX_NAME = 24;

	private record Invite(String company, long until) {
	}

	/** Invitations by the invited soul. */
	private static final Map<UUID, List<Invite>> INVITES = new HashMap<>();

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (HellConfig.get().companyFriendlyFire || !(entity instanceof ServerPlayer victim) || !(source.getEntity() instanceof ServerPlayer attacker)
					|| attacker == victim || Duels.paired(attacker, victim)) {
				return true;
			}
			HellState.Company c = of(victim.level().getServer(), victim.getUUID());
			if (c != null && c.members.contains(attacker.getUUID())) {
				Dialogue.status(attacker, Component.literal(victim.getGameProfile().name() + " is in your company.").withStyle(ChatFormatting.DARK_AQUA));
				return false;
			}
			return true;
		});
	}

	public static HellState.Company of(MinecraftServer server, UUID id) {
		for (HellState.Company c : HellState.get(server).companies) {
			if (c.members.contains(id)) {
				return c;
			}
		}
		return null;
	}

	/** The tag of the player's company, or null. */
	public static String tagOf(ServerPlayer p) {
		HellState.Company c = of(p.level().getServer(), p.getUUID());
		return c == null ? null : c.tag;
	}

	public static boolean together(ServerPlayer a, ServerPlayer b) {
		HellState.Company c = of(a.level().getServer(), a.getUUID());
		return c != null && c.members.contains(b.getUUID());
	}

	static HellState.Company named(MinecraftServer server, String name) {
		for (HellState.Company c : HellState.get(server).companies) {
			if (c.name.equalsIgnoreCase(name)) {
				return c;
			}
		}
		return null;
	}

	private static String clean(String s) {
		return s.replaceAll("§.?", "").replaceAll("[\\[\\]]", "").strip();
	}

	static String create(ServerPlayer founder, String rawName, String rawTag) {
		MinecraftServer server = founder.level().getServer();
		if (of(server, founder.getUUID()) != null) {
			return "You're in a company already: /company leave first.";
		}
		String name = clean(rawName);
		String tag = clean(rawTag).toUpperCase(Locale.ROOT);
		if (name.length() < 3 || name.length() > MAX_NAME) {
			return "A company's name is 3 to " + MAX_NAME + " letters.";
		}
		if (!tag.matches("[A-Z0-9]{2,4}")) {
			return "A company's tag is 2 to 4 letters or digits, like HELL.";
		}
		HellState state = HellState.get(server);
		if (named(server, name) != null) {
			return "There's a company called " + name + " already.";
		}
		if (state.companies.stream().anyMatch(c -> c.tag.equals(tag))) {
			return "Another company has the tag " + tag + ".";
		}
		HellState.Company c = new HellState.Company(name, tag, founder.getUUID(), System.currentTimeMillis());
		state.companies.add(c);
		state.setDirty();
		Sins.refreshTab(founder);
		net.thesmallthings.hellcraft.util.Journey.award(founder, "journey/company");
		News.announce(server, Component.literal("⚑ " + founder.getGameProfile().name() + " founded a company: " + name + " [" + tag + "].")
				.withStyle(ChatFormatting.DARK_AQUA));
		HellcraftMod.LOGGER.info("Company {} [{}] founded by {}", name, tag, founder.getGameProfile().name());
		return "You lead " + name + ". /company invite <player> to bring others in (up to " + HellConfig.get().companyMaxMembers + ").";
	}

	static String invite(ServerPlayer leader, ServerPlayer who) {
		MinecraftServer server = leader.level().getServer();
		HellState.Company c = of(server, leader.getUUID());
		if (c == null || !c.leader.equals(leader.getUUID())) {
			return "Only a company's leader can invite.";
		}
		if (c.members.contains(who.getUUID())) {
			return who.getGameProfile().name() + " is in your company already.";
		}
		if (c.members.size() >= HellConfig.get().companyMaxMembers) {
			return c.name + " is full (" + HellConfig.get().companyMaxMembers + ").";
		}
		List<Invite> list = INVITES.computeIfAbsent(who.getUUID(), k -> new ArrayList<>());
		list.removeIf(i -> i.company().equalsIgnoreCase(c.name));
		list.add(new Invite(c.name, System.currentTimeMillis() + INVITE_MINUTES * 60_000L));
		who.sendSystemMessage(Component.literal("⚑ " + leader.getGameProfile().name() + " invites you into " + c.name + " [" + c.tag + "]. ")
				.withStyle(ChatFormatting.DARK_AQUA)
				.append(Component.literal("[Join]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
						.withClickEvent(new ClickEvent.RunCommand("/company join " + c.name)))));
		return "Invited " + who.getGameProfile().name() + " (they have " + INVITE_MINUTES + " minutes to join).";
	}

	static String join(ServerPlayer p, String name) {
		MinecraftServer server = p.level().getServer();
		if (of(server, p.getUUID()) != null) {
			return "You're in a company already: /company leave first.";
		}
		long now = System.currentTimeMillis();
		List<Invite> list = INVITES.getOrDefault(p.getUUID(), List.of());
		if (list.stream().noneMatch(i -> i.company().equalsIgnoreCase(name) && i.until() > now)) {
			return "You need an invitation from " + name + "'s leader.";
		}
		HellState.Company c = named(server, name);
		if (c == null) {
			return "There's no company called " + name + " any more.";
		}
		if (c.members.size() >= HellConfig.get().companyMaxMembers) {
			return c.name + " is full.";
		}
		INVITES.remove(p.getUUID());
		c.members.add(p.getUUID());
		HellState.get(server).setDirty();
		Sins.refreshTab(p);
		net.thesmallthings.hellcraft.util.Journey.award(p, "journey/company");
		tell(server, c, Component.literal(p.getGameProfile().name() + " joined " + c.name + ".").withStyle(ChatFormatting.DARK_AQUA));
		return "You're in " + c.name + " now. /cc <message> talks to the company alone.";
	}

	static String leave(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		HellState.Company c = of(server, p.getUUID());
		if (c == null) {
			return "You're not in a company.";
		}
		c.members.remove(p.getUUID());
		HellState state = HellState.get(server);
		if (c.members.isEmpty()) {
			state.companies.remove(c);
			FoundingRests.forget(server, c.name);
			News.announce(server, Component.literal("⚑ " + c.name + " [" + c.tag + "] is no more.").withStyle(ChatFormatting.DARK_AQUA));
		} else if (c.leader.equals(p.getUUID())) {
			c.leader = c.members.getFirst();
			tell(server, c, Component.literal(p.getGameProfile().name() + " left; " + name(state, c.leader) + " leads " + c.name + " now.")
					.withStyle(ChatFormatting.DARK_AQUA));
		} else {
			tell(server, c, Component.literal(p.getGameProfile().name() + " left " + c.name + ".").withStyle(ChatFormatting.DARK_AQUA));
		}
		state.setDirty();
		Sins.refreshTab(p);
		return "You left " + c.name + ".";
	}

	static String kick(ServerPlayer leader, String who) {
		MinecraftServer server = leader.level().getServer();
		HellState state = HellState.get(server);
		HellState.Company c = of(server, leader.getUUID());
		if (c == null || !c.leader.equals(leader.getUUID())) {
			return "Only a company's leader can send someone away.";
		}
		UUID id = member(state, c, who);
		if (id == null || id.equals(leader.getUUID())) {
			return who + " isn't someone you can send away.";
		}
		c.members.remove(id);
		state.setDirty();
		ServerPlayer gone = server.getPlayerList().getPlayer(id);
		if (gone != null) {
			Sins.refreshTab(gone);
			Dialogue.notice(gone, Component.literal("You were sent away from " + c.name + ".").withStyle(ChatFormatting.DARK_AQUA));
		}
		tell(server, c, Component.literal(name(state, id) + " was sent away from " + c.name + ".").withStyle(ChatFormatting.DARK_AQUA));
		return "Done.";
	}

	static String lead(ServerPlayer leader, String who) {
		MinecraftServer server = leader.level().getServer();
		HellState state = HellState.get(server);
		HellState.Company c = of(server, leader.getUUID());
		if (c == null || !c.leader.equals(leader.getUUID())) {
			return "Only the leader can hand over the lead.";
		}
		UUID id = member(state, c, who);
		if (id == null) {
			return who + " isn't in " + c.name + ".";
		}
		c.leader = id;
		state.setDirty();
		tell(server, c, Component.literal(name(state, id) + " leads " + c.name + " now.").withStyle(ChatFormatting.DARK_AQUA));
		return "Done.";
	}

	static String disband(ServerPlayer leader) {
		MinecraftServer server = leader.level().getServer();
		HellState state = HellState.get(server);
		HellState.Company c = of(server, leader.getUUID());
		if (c == null || !c.leader.equals(leader.getUUID())) {
			return "Only the leader can disband a company.";
		}
		state.companies.remove(c);
		FoundingRests.forget(server, c.name);
		state.setDirty();
		for (UUID m : c.members) {
			ServerPlayer p = server.getPlayerList().getPlayer(m);
			if (p != null) {
				Sins.refreshTab(p);
			}
		}
		News.announce(server, Component.literal("⚑ " + c.name + " [" + c.tag + "] was disbanded.").withStyle(ChatFormatting.DARK_AQUA));
		return "Disbanded.";
	}

	private static UUID member(HellState state, HellState.Company c, String who) {
		for (UUID m : c.members) {
			if (name(state, m).equalsIgnoreCase(who)) {
				return m;
			}
		}
		return null;
	}

	private static String name(HellState state, UUID id) {
		HellState.Soul s = state.existing(id);
		return s == null || s.name.isEmpty() ? "someone" : s.name;
	}

	static void tell(MinecraftServer server, HellState.Company c, Component line) {
		for (UUID m : c.members) {
			ServerPlayer p = server.getPlayerList().getPlayer(m);
			if (p != null) {
				p.sendSystemMessage(line);
			}
		}
	}

	static List<Component> info(MinecraftServer server, ServerPlayer p) {
		List<Component> out = new ArrayList<>();
		HellState state = HellState.get(server);
		HellState.Company c = p == null ? null : of(server, p.getUUID());
		if (c == null) {
			out.add(Component.literal("You're not in a company. /company create <name> <tag> founds one; /company list shows them all.")
					.withStyle(ChatFormatting.GRAY));
			return out;
		}
		out.add(Component.literal(c.name + " [" + c.tag + "], led by " + name(state, c.leader) + " (" + c.members.size() + " of "
				+ HellConfig.get().companyMaxMembers + "):").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD));
		for (UUID m : c.members) {
			boolean online = server.getPlayerList().getPlayer(m) != null;
			out.add(Component.literal("  " + name(state, m) + (online ? "" : " (offline)")).withStyle(online ? ChatFormatting.WHITE : ChatFormatting.GRAY));
		}
		return out;
	}

	static List<Component> list(MinecraftServer server) {
		List<Component> out = new ArrayList<>();
		List<HellState.Company> all = new ArrayList<>(HellState.get(server).companies);
		if (all.isEmpty()) {
			out.add(Component.literal("No companies yet. /company create <name> <tag> founds one.").withStyle(ChatFormatting.GRAY));
			return out;
		}
		all.sort((a, b) -> b.members.size() - a.members.size());
		out.add(Component.literal("The companies of Hell:").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD));
		for (HellState.Company c : all) {
			out.add(Component.literal("  [" + c.tag + "] " + c.name + ", " + c.members.size() + " souls").withStyle(ChatFormatting.GRAY));
		}
		return out;
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("company")
				.executes(ctx -> lines(ctx.getSource(), info(ctx.getSource().getServer(), ctx.getSource().getPlayer())))
				.then(Commands.literal("list").executes(ctx -> lines(ctx.getSource(), list(ctx.getSource().getServer()))))
				.then(Commands.literal("create")
						.then(Commands.argument("name", StringArgument.string())
								.then(Commands.argument("tag", StringArgument.word())
										.executes(ctx -> reply(ctx.getSource(), create(ctx.getSource().getPlayerOrException(),
												StringArgument.getString(ctx, "name"), StringArgument.getString(ctx, "tag")))))))
				.then(Commands.literal("invite")
						.then(Commands.argument("player", EntityArgument.player())
								.executes(ctx -> reply(ctx.getSource(), invite(ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "player"))))))
				.then(Commands.literal("join")
						.then(Commands.argument("name", StringArgument.greedyString())
								.suggests(SuggestionProviders.serverOnly((server, ctx, b) -> SuggestionContext.suggest(HellState.get(server).companies.stream().map(c -> c.name), b)))
								.executes(ctx -> reply(ctx.getSource(), join(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name"))))))
				.then(Commands.literal("leave").executes(ctx -> reply(ctx.getSource(), leave(ctx.getSource().getPlayerOrException()))))
				.then(Commands.literal("kick")
						.then(Commands.argument("player", StringArgument.word())
								.executes(ctx -> reply(ctx.getSource(), kick(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "player"))))))
				.then(Commands.literal("leader")
						.then(Commands.argument("player", StringArgument.word())
								.executes(ctx -> reply(ctx.getSource(), lead(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "player"))))))
				.then(Commands.literal("disband").executes(ctx -> reply(ctx.getSource(), disband(ctx.getSource().getPlayerOrException())))));
		dispatcher.register(Commands.literal("cc")
				.then(Commands.argument("message", StringArgument.greedyString())
						.executes(ctx -> {
							ServerPlayer p = ctx.getSource().getPlayerOrException();
							HellState.Company c = of(ctx.getSource().getServer(), p.getUUID());
							if (c == null) {
								return reply(ctx.getSource(), "You're not in a company.");
							}
							tell(ctx.getSource().getServer(), c, Component.literal("[" + c.tag + "] " + p.getGameProfile().name() + ": ").withStyle(ChatFormatting.DARK_AQUA)
									.append(Component.literal(StringArgument.getString(ctx, "message")).withStyle(ChatFormatting.AQUA)));
							return 1;
						})));
		dispatcher.register(Commands.literal("hellcraft")
				.requires(Perms.GAMEMASTER)
				.then(Commands.literal("companies")
						.then(Commands.literal("test").executes(ctx -> reply(ctx.getSource(), selfTest())))));
	}

	private static int lines(CommandSourceStack source, List<Component> lines) {
		lines.forEach(l -> source.sendSuccess(() -> l, false));
		return 1;
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	/** For the smoke test: which names and tags are accepted. */
	static String selfTest() {
		String[] tags = {"HELL", "ab", "A", "TOOLONG", "D1S"};
		StringBuilder b = new StringBuilder("tags");
		for (String t : tags) {
			b.append(' ').append(t).append('=').append(clean(t).toUpperCase(Locale.ROOT).matches("[A-Z0-9]{2,4}"));
		}
		return b.append("; a coloured, bracketed name -> '").append(clean("\u00a7c[Dis] ")).append("'").toString();
	}
}
