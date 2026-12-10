package net.thesmallthings.hellcraft.blood;

import net.thesmallthings.hellcraft.command.Perms;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.ContractsPayload;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.util.Replay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The contracts board (3.7, for a server of 50 to 100): a soul puts Blood Hearts on another's head with /contract post
 * (paid from Blood Heart items first, then from their own hearts, keeping {@link #KEEP_HEARTS}); others take it with
 * /contract take, and whoever of them takes the target's heart (a kill that costs it a heart: not a newcomer, not a far weaker
 * soul, not one killed twice within repeatKillHours) is paid the hearts as Blood Heart items. Unclaimed after contractHours,
 * the hearts go back to the poster. Hunters see their quarry's rough whereabouts and the hunted see who hunts them, in the
 * hunt's mark at the top left of the screen (client hud/ContractHud, from {@link ContractsPayload}).
 */
public final class Contracts {
	private Contracts() {
	}

	/** Contracts one soul can have posted at once. */
	public static final int MAX_POSTED = 3;
	/** Souls one hunter can hunt at once. */
	public static final int MAX_HUNTING = 2;
	/** Hearts a poster keeps: a contract can't be paid with the last of them. */
	public static final int KEEP_HEARTS = 3;
	/** The poster of Hell's own contracts: the bounty (Bounty), posted by the server on the strongest soul. */
	public static final UUID HELL = UUID.nameUUIDFromBytes("hellcraft-hell-contract".getBytes());

	/** True for a contract Hell posted itself (the bounty): it pays whoever takes the heart, taken or not. */
	public static boolean byHell(HellState.Contract c) {
		return HELL.equals(c.poster);
	}
	/** How far to round a quarry's whereabouts, in blocks. */
	private static final int ROUND = 50;

	/** The players last sent a mark that wasn't empty, so they get an empty one once they're out of every contract. */
	private static final Set<UUID> SHOWN = new HashSet<>();
	/** The Hunter's Mark: "hunter:quarry" to when it fades (millis). Kept in memory; a restart ends it. */
	private static final Map<String, Long> MARKED = new HashMap<>();
	private static int ticks;

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(ContractsPayload.TYPE, ContractsPayload.CODEC);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		ServerPlayConnectionEvents.JOIN.register(Replay.join((handler, sender, server) -> send(server, handler.getPlayer())));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SHOWN.remove(handler.getPlayer().getUUID()));
	}

	/** Every 5 s: contracts past their time pay back their posters, and everyone in a contract gets their mark. */
	public static void tick(MinecraftServer server) {
		++ticks;
		if (!MARKED.isEmpty() && ticks % 20 == 0) {
			long now = System.currentTimeMillis();
			Set<UUID> hunters = new HashSet<>();
			MARKED.entrySet().removeIf(e -> {
				UUID hunter = UUID.fromString(e.getKey().substring(0, e.getKey().indexOf(':')));
				hunters.add(hunter);
				return e.getValue() <= now;
			});
			if (ticks % 100 != 0) {
				for (UUID h : hunters) {
					ServerPlayer p = server.getPlayerList().getPlayer(h);
					if (p != null) {
						send(server, p);
					}
				}
			}
		}
		if (ticks % 100 != 0) {
			return;
		}
		HellState state = HellState.get(server);
		long now = System.currentTimeMillis();
		for (HellState.Contract c : new ArrayList<>(state.contracts)) {
			if (c.expires <= now) {
				state.contracts.remove(c);
				state.setDirty();
				if (byHell(c)) {
					News.announce(server, Component.literal("The bounty on " + c.targetName + " ran out: nobody took their heart.")
							.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
					continue;
				}
				refund(server, c.poster, c.hearts);
				ServerPlayer poster = server.getPlayerList().getPlayer(c.poster);
				if (poster != null) {
					Dialogue.notice(poster, Component.literal("Nobody took " + c.targetName + "'s heart in time: your contract ran out and its "
							+ c.hearts + " hearts came back to you.").withStyle(ChatFormatting.GOLD));
				}
			}
		}
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			send(server, p);
		}
	}

	// ------------------------------------------------------------------ the board

	static String post(ServerPlayer poster, ServerPlayer target, int hearts) {
		HellConfig config = HellConfig.get();
		if (!config.contracts) {
			return "The contracts board is closed on this server.";
		}
		if (poster == target) {
			return "You can't put a contract on yourself.";
		}
		if (hearts < 1 || hearts > config.contractMaxHearts) {
			return "A contract pays 1 to " + config.contractMaxHearts + " Blood Hearts.";
		}
		MinecraftServer server = poster.level().getServer();
		HellState state = HellState.get(server);
		if (Hearts.soul(target).graceTicks > 0) {
			return target.getGameProfile().name() + " is new here and protected: no contracts on them for now.";
		}
		long posted = state.contracts.stream().filter(c -> c.poster.equals(poster.getUUID())).count();
		if (posted >= MAX_POSTED) {
			return "You have " + MAX_POSTED + " contracts posted already: wait for one to be claimed or run out.";
		}
		if (state.contracts.stream().anyMatch(c -> c.poster.equals(poster.getUUID()) && c.target.equals(target.getUUID()))) {
			return "You have a contract on " + target.getGameProfile().name() + " already.";
		}
		int items = BloodItems.countHearts(poster);
		int fromSelf = Math.max(0, hearts - items);
		if (fromSelf > 0 && Hearts.soul(poster).hearts - fromSelf < KEEP_HEARTS) {
			return "You'd need " + hearts + " Blood Hearts (items, or your own hearts while you keep " + KEEP_HEARTS + "): you have "
					+ items + " in your pack and " + Hearts.soul(poster).hearts + " hearts.";
		}
		BloodItems.takeHearts(poster, hearts - fromSelf);
		if (fromSelf > 0) {
			Hearts.add(poster, -fromSelf);
		}
		long expires = System.currentTimeMillis() + config.contractHours * 3_600_000L;
		HellState.Contract c = new HellState.Contract(state.nextContract++, poster.getUUID(), poster.getGameProfile().name(),
				target.getUUID(), target.getGameProfile().name(), hearts, expires);
		state.contracts.add(c);
		state.setDirty();
		News.announce(server, Component.literal("☠ A contract on " + c.targetName + ": " + hearts + " Blood Hearts to whoever takes their heart. ")
				.withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
				.append(Component.literal("Type /contract take " + c.targetName + " to hunt them.").withStyle(ChatFormatting.RED)));
		Dialogue.notice(target, Component.literal("Someone put " + hearts + " Blood Hearts on your head. The top left of your screen shows who hunts you.")
				.withStyle(ChatFormatting.DARK_RED));
		HellcraftMod.LOGGER.info("Contract {} on {} by {} ({} hearts)", c.id, c.targetName, c.posterName, hearts);
		send(server, target);
		return "Your contract on " + c.targetName + " is posted (" + hearts + " hearts, for " + config.contractHours + " h). "
				+ (fromSelf > 0 ? fromSelf + " of them came from your own hearts." : "");
	}

	static String take(ServerPlayer hunter, String targetName) {
		HellState state = HellState.get(hunter.level().getServer());
		List<HellState.Contract> on = on(state, targetName);
		if (on.isEmpty()) {
			return "There's no contract on " + targetName + " (/contract lists them).";
		}
		HellState.Contract first = on.getFirst();
		if (first.target.equals(hunter.getUUID())) {
			return "You can't hunt yourself.";
		}
		if (on.stream().allMatch(c -> c.poster.equals(hunter.getUUID()))) {
			return "You can't take your own contract.";
		}
		if (on.stream().anyMatch(c -> c.hunters.contains(hunter.getUUID()))) {
			return "You're hunting " + first.targetName + " already.";
		}
		if (hunting(state, hunter.getUUID()).size() >= MAX_HUNTING) {
			return "You hunt " + MAX_HUNTING + " souls already: /contract drop one first.";
		}
		int pays = 0;
		for (HellState.Contract c : on) {
			if (!c.poster.equals(hunter.getUUID())) {
				c.hunters.add(hunter.getUUID());
				pays += c.hearts;
			}
		}
		state.setDirty();
		MinecraftServer server = hunter.level().getServer();
		ServerPlayer target = server.getPlayerList().getPlayer(first.target);
		if (target != null) {
			Dialogue.notice(target, Component.literal(hunter.getGameProfile().name() + " has taken the contract on you.").withStyle(ChatFormatting.DARK_RED));
			send(server, target);
		}
		send(server, hunter);
		return "You hunt " + first.targetName + " now: take their heart for " + pays + " Blood Hearts. The top left of your screen shows roughly where they are.";
	}

	static String drop(ServerPlayer hunter, String targetName) {
		HellState state = HellState.get(hunter.level().getServer());
		boolean dropped = false;
		for (HellState.Contract c : on(state, targetName)) {
			dropped |= c.hunters.remove(hunter.getUUID());
		}
		if (!dropped) {
			return "You aren't hunting " + targetName + ".";
		}
		state.setDirty();
		send(hunter.level().getServer(), hunter);
		return "You've stopped hunting " + targetName + ".";
	}

	static String cancel(ServerPlayer poster, String targetName) {
		MinecraftServer server = poster.level().getServer();
		HellState state = HellState.get(server);
		for (HellState.Contract c : on(state, targetName)) {
			if (c.poster.equals(poster.getUUID())) {
				if (!c.hunters.isEmpty()) {
					return "Someone has taken your contract on " + c.targetName + ": it stands until it's claimed or runs out.";
				}
				state.contracts.remove(c);
				state.setDirty();
				refund(server, c.poster, c.hearts);
				return "Your contract on " + c.targetName + " is withdrawn and its " + c.hearts + " hearts are back with you.";
			}
		}
		return "You have no contract on " + targetName + ".";
	}

	/**
	 * A player took another's heart (DeathHandler): if the killer was hunting them, every contract they took on the dead pays
	 * out, and those contracts close.
	 */
	public static void onKill(ServerPlayer dead, ServerPlayer killer) {
		MinecraftServer server = dead.level().getServer();
		HellState state = HellState.get(server);
		int paid = pay(state, dead.getUUID(), killer.getUUID());
		if (paid <= 0) {
			return;
		}
		BloodItems.give(killer, BloodItems.heart(paid));
		net.thesmallthings.hellcraft.util.Journey.award(killer, "journey/contract");
		News.announce(server, Component.literal(killer.getGameProfile().name() + " claimed the contract on " + dead.getGameProfile().name()
				+ " (" + paid + " Blood Hearts).").withStyle(ChatFormatting.GOLD));
		send(server, dead);
		send(server, killer);
	}

	/** Closes the contracts on the dead that the killer had taken; returns the hearts they pay. */
	static int pay(HellState state, UUID dead, UUID killer) {
		int paid = 0;
		for (HellState.Contract c : new ArrayList<>(state.contracts)) {
			if (c.target.equals(dead) && (c.hunters.contains(killer) || byHell(c))) {
				paid += c.hearts;
				state.contracts.remove(c);
				state.setDirty();
			}
		}
		return paid;
	}

	/** Hearts back to a poster: into their own hearts up to their limit, the rest as Blood Heart items (or lost if they're offline). */
	private static void refund(MinecraftServer server, UUID poster, int hearts) {
		ServerPlayer p = server.getPlayerList().getPlayer(poster);
		HellState state = HellState.get(server);
		if (p != null) {
			int added = Hearts.add(p, hearts);
			if (hearts - added > 0) {
				BloodItems.give(p, BloodItems.heart(hearts - added));
			}
			return;
		}
		HellState.Soul soul = state.existing(poster);
		if (soul != null) {
			soul.hearts = Math.min(Hearts.cap(soul), soul.hearts + hearts);
			state.setDirty();
		}
	}

	private static List<HellState.Contract> on(HellState state, String targetName) {
		List<HellState.Contract> out = new ArrayList<>();
		for (HellState.Contract c : state.contracts) {
			if (c.targetName.equalsIgnoreCase(targetName)) {
				out.add(c);
			}
		}
		return out;
	}

	/** The souls this one hunts (their UUIDs, each once). */
	static Set<UUID> hunting(HellState state, UUID hunter) {
		Set<UUID> out = new LinkedHashSet<>();
		for (HellState.Contract c : state.contracts) {
			if (c.hunters.contains(hunter)) {
				out.add(c.target);
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ the hunt's mark

	/** Sends a player their mark: whom they hunt and roughly where, and who hunts them. */
	static void send(MinecraftServer server, ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, ContractsPayload.TYPE)) {
			return;
		}
		ContractsPayload payload = mark(server, player);
		boolean empty = payload.hunting().isEmpty() && payload.huntedBy().isEmpty();
		if (empty && !SHOWN.remove(player.getUUID())) {
			return;
		}
		if (!empty) {
			SHOWN.add(player.getUUID());
		}
		ServerPlayNetworking.send(player, payload);
	}

	static ContractsPayload mark(MinecraftServer server, ServerPlayer player) {
		HellState state = HellState.get(server);
		List<String> hunting = new ArrayList<>();
		for (UUID target : hunting(state, player.getUUID())) {
			int hearts = 0;
			String name = "";
			for (HellState.Contract c : state.contracts) {
				if (c.target.equals(target) && c.hunters.contains(player.getUUID())) {
					hearts += c.hearts;
					name = c.targetName;
				}
			}
			ServerPlayer quarry = server.getPlayerList().getPlayer(target);
			hunting.add(name + "  " + hearts + " ❤  " + (marked(player.getUUID(), target) ? exactly(player, quarry) : whereabouts(player, quarry)));
		}
		Set<String> hunters = new LinkedHashSet<>();
		for (HellState.Contract c : state.contracts) {
			if (c.target.equals(player.getUUID())) {
				for (UUID h : c.hunters) {
					HellState.Soul soul = state.existing(h);
					hunters.add(soul != null && !soul.name.isEmpty() ? soul.name : "someone");
				}
			}
		}
		List<String> huntedBy = new ArrayList<>(hunters);
		if (huntedBy.size() > 5) {
			int more = huntedBy.size() - 4;
			huntedBy = new ArrayList<>(huntedBy.subList(0, 4));
			huntedBy.add("and " + more + " more");
		}
		return new ContractsPayload(hunting, huntedBy);
	}

	static boolean marked(UUID hunter, UUID quarry) {
		Long until = MARKED.get(hunter + ":" + quarry);
		return until != null && until > System.currentTimeMillis();
	}

	/** Under the Hunter's Mark: "312 m northeast, at 1234 -567", or where the quarry is when not beside the hunter. */
	static String exactly(ServerPlayer hunter, ServerPlayer quarry) {
		if (quarry == null || quarry.level() != hunter.level()) {
			return whereabouts(hunter, quarry);
		}
		return exactly(quarry.getX() - hunter.getX(), quarry.getZ() - hunter.getZ(), quarry.getBlockX(), quarry.getBlockZ());
	}

	static String exactly(double dx, double dz, int x, int z) {
		String[] ways = {"north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"};
		int way = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0), 8);
		return Math.round(Math.hypot(dx, dz)) + " m " + ways[way] + ", at " + x + " " + z;
	}

	/**
	 * The Hunter's Mark (/contract mark name): huntersMarkFragments Blood Fragments for huntersMarkSeconds of the quarry's exact
	 * place in the hunt's mark, sent every second. The quarry is told.
	 */
	static String mark(ServerPlayer hunter, String targetName) {
		MinecraftServer server = hunter.level().getServer();
		HellState state = HellState.get(server);
		List<HellState.Contract> on = on(state, targetName);
		if (on.isEmpty() || on.stream().noneMatch(c -> c.hunters.contains(hunter.getUUID()))) {
			return "You don't hunt " + targetName + ": /contract take " + targetName + " first.";
		}
		HellState.Contract first = on.getFirst();
		ServerPlayer quarry = server.getPlayerList().getPlayer(first.target);
		if (quarry == null) {
			return first.targetName + " is offline: the mark would find nothing.";
		}
		if (marked(hunter.getUUID(), first.target)) {
			return "Your mark on " + first.targetName + " still holds.";
		}
		int cost = HellConfig.get().huntersMarkFragments;
		if (!BloodItems.takeFragments(hunter, cost)) {
			return "The Hunter's Mark takes " + cost + " Blood Fragments; you carry " + BloodItems.countFragments(hunter) + ".";
		}
		int seconds = HellConfig.get().huntersMarkSeconds;
		MARKED.put(hunter.getUUID() + ":" + first.target, System.currentTimeMillis() + seconds * 1000L);
		Dialogue.notice(quarry, Component.literal("A hunter has marked you: for " + seconds + " seconds they know exactly where you are. Keep moving.")
				.withStyle(ChatFormatting.DARK_RED));
		send(server, hunter);
		return "Marked: for " + seconds + " seconds the top left of your screen shows exactly where " + first.targetName + " is.";
	}

	/** "about 350 m northeast", "close by", "in the Nether", "offline". */
	static String whereabouts(ServerPlayer hunter, ServerPlayer quarry) {
		if (quarry == null) {
			return "offline";
		}
		if (quarry.level() != hunter.level()) {
			return quarry.level().dimension() == Level.NETHER ? "in the Nether" : quarry.level().dimension() == Level.OVERWORLD ? "in Hell" : "in another realm";
		}
		return whereabouts(quarry.getX() - hunter.getX(), quarry.getZ() - hunter.getZ());
	}

	static String whereabouts(double dx, double dz) {
		double d = Math.hypot(dx, dz);
		if (d < ROUND) {
			return "close by";
		}
		long rounded = Math.round(d / ROUND) * ROUND;
		String[] ways = {"north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"};
		int way = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0), 8);
		return "about " + rounded + " m " + ways[way];
	}

	// ------------------------------------------------------------------ commands

	static List<Component> board(HellState state, long now) {
		List<Component> out = new ArrayList<>();
		if (state.contracts.isEmpty()) {
			out.add(Component.literal("No contracts are posted. /contract post <player> <hearts> puts Blood Hearts on someone's head.")
					.withStyle(ChatFormatting.GRAY));
			return out;
		}
		out.add(Component.literal("Contracts (/contract take <name> to hunt):").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
		for (HellState.Contract c : state.contracts) {
			long hours = Math.max(0, (c.expires - now + 3_599_999L) / 3_600_000L);
			long minutes = Math.max(0, (c.expires - now + 59_999L) / 60_000L);
			out.add(Component.literal("  " + c.targetName).withStyle(ChatFormatting.RED)
					.append(byHell(c)
							? Component.literal(String.format(Locale.ROOT, "  %d ❤, the bounty: pays anyone, %d min left", c.hearts, minutes))
									.withStyle(ChatFormatting.GOLD)
							: Component.literal(String.format(Locale.ROOT, "  %d ❤, %d hunting, %d h left", c.hearts, c.hunters.size(), hours))
									.withStyle(ChatFormatting.GRAY)));
		}
		return out;
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("contract")
				.executes(ctx -> {
					board(HellState.get(ctx.getSource().getServer()), System.currentTimeMillis()).forEach(line -> ctx.getSource().sendSuccess(() -> line, false));
					return 1;
				})
				.then(Commands.literal("post")
						.then(Commands.argument("player", EntityArgument.player())
								.then(Commands.argument("hearts", IntegerArgument.integer(1, 64))
										.executes(ctx -> reply(ctx.getSource(), post(ctx.getSource().getPlayerOrException(),
												EntityArgument.getPlayer(ctx, "player"), IntegerArgument.getInteger(ctx, "hearts")))))))
				.then(Commands.literal("take")
						.then(Commands.argument("name", StringArgument.word()).suggests(SuggestionProviders.serverOnly(Contracts::suggestTargets))
								.executes(ctx -> reply(ctx.getSource(), take(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name"))))))
				.then(Commands.literal("drop")
						.then(Commands.argument("name", StringArgument.word()).suggests(SuggestionProviders.serverOnly(Contracts::suggestTargets))
								.executes(ctx -> reply(ctx.getSource(), drop(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name"))))))
				.then(Commands.literal("mark")
						.then(Commands.argument("name", StringArgument.word()).suggests(SuggestionProviders.serverOnly(Contracts::suggestTargets))
								.executes(ctx -> reply(ctx.getSource(), mark(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name"))))))
				.then(Commands.literal("cancel")
						.then(Commands.argument("name", StringArgument.word()).suggests(SuggestionProviders.serverOnly(Contracts::suggestTargets))
								.executes(ctx -> reply(ctx.getSource(), cancel(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name")))))));
		dispatcher.register(Commands.literal("hellcraft")
				.requires(Perms.GAMEMASTER)
				.then(Commands.literal("contracts")
						.then(Commands.literal("test").executes(ctx -> reply(ctx.getSource(), selfTest(ctx.getSource().getServer()))))));
	}

	private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestTargets(MinecraftServer server,
			com.mojang.brigadier.context.CommandContext<? extends SuggestionContext> ctx, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
		return SuggestionContext.suggest(HellState.get(server).contracts.stream().map(c -> c.targetName).distinct(), builder);
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static final UUID PREVIEW_POSTER = UUID.nameUUIDFromBytes("hellcraft-contract-preview-poster".getBytes());
	private static final UUID PREVIEW_HUNTER = UUID.nameUUIDFromBytes("hellcraft-contract-preview-hunter".getBytes());
	private static final UUID PREVIEW_QUARRY = UUID.nameUUIDFromBytes("hellcraft-contract-preview-quarry".getBytes());

	/**
	 * For the client test (HudTest): a contract on this player that Malacoda has taken, and one this player hunts on
	 * Farfarello (offline); or, with {@code on} false, takes them away again.
	 */
	public static void preview(ServerPlayer player, boolean on) {
		MinecraftServer server = player.level().getServer();
		HellState state = HellState.get(server);
		state.contracts.removeIf(c -> c.poster.equals(PREVIEW_POSTER));
		if (on) {
			state.soul(PREVIEW_HUNTER, "Malacoda");
			state.soul(PREVIEW_QUARRY, "Farfarello");
			long until = System.currentTimeMillis() + 600_000L;
			HellState.Contract onPlayer = new HellState.Contract(-2, PREVIEW_POSTER, "Barbariccia", player.getUUID(), player.getGameProfile().name(), 5, until);
			onPlayer.hunters.add(PREVIEW_HUNTER);
			HellState.Contract onQuarry = new HellState.Contract(-3, PREVIEW_POSTER, "Barbariccia", PREVIEW_QUARRY, "Farfarello", 3, until);
			onQuarry.hunters.add(player.getUUID());
			state.contracts.add(onPlayer);
			state.contracts.add(onQuarry);
		} else {
			state.forget(PREVIEW_HUNTER);
			state.forget(PREVIEW_QUARRY);
		}
		send(server, player);
	}

	/** For the smoke test: a contract taken and paid only to its hunter, and the whereabouts as hunters see them. */
	public static String selfTest(MinecraftServer server) {
		HellState state = HellState.get(server);
		UUID poster = UUID.nameUUIDFromBytes("hellcraft-contract-poster".getBytes());
		UUID target = UUID.nameUUIDFromBytes("hellcraft-contract-target".getBytes());
		UUID hunter = UUID.nameUUIDFromBytes("hellcraft-contract-hunter".getBytes());
		UUID stranger = UUID.nameUUIDFromBytes("hellcraft-contract-stranger".getBytes());
		HellState.Contract c = new HellState.Contract(-1, poster, "Poster", target, "Target", 4, System.currentTimeMillis() + 60_000L);
		c.hunters.add(hunter);
		state.contracts.add(c);
		int toStranger;
		int toHunter;
		try {
			toStranger = pay(state, target, stranger);
			toHunter = pay(state, target, hunter);
		} finally {
			state.contracts.remove(c);
		}
		HellState.Contract bounty = new HellState.Contract(-4, HELL, "Hell", target, "Target", 3, System.currentTimeMillis() + 60_000L);
		state.contracts.add(bounty);
		int bountyToStranger;
		try {
			bountyToStranger = pay(state, target, stranger);
		} finally {
			state.contracts.remove(bounty);
		}
		return "Contracts test: stranger paid " + toStranger + ", hunter paid " + toHunter + ", open after " + state.contracts.contains(c)
				+ "; bounty pays a stranger " + bountyToStranger
				+ "; " + whereabouts(240, -250) + "; " + whereabouts(10, 20) + "; " + exactly(240, -250, 1234, -567);
	}
}
