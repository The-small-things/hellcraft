package net.thesmallthings.hellcraft.blood;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.command.Perms;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.News;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The duel pits of the Styx (3.7): an opt-in fight between two souls where nobody loses a heart or an item. /duel name
 * challenges a soul within {@link #REACH} blocks; they answer /duel accept. A ring {@link #RADIUS} blocks across is drawn
 * round the spot between them (red dust, seen by all), and after a count of three they fight. The first brought to nothing
 * loses (they don't die: both are healed), and so does whoever leaves the ring or logs out; after {@link #LIMIT_SECONDS} it is
 * a draw. Nobody else can hurt them, nor they anyone else, and the sanctuary and newcomer grace don't stop a duel. Each soul has
 * a rating (Elo, from {@link #START}); /duel top is the board. A pair's duels count towards ratings {@link #RATED_PER_DAY} times a
 * day. Off with the config's {@code duels}.
 */
public final class Duels {
	private Duels() {
	}

	public static final int START = 1000;
	private static final int K = 32;
	/** How near a challenged soul must be, in blocks. */
	public static final int REACH = 32;
	/** The ring's radius, in blocks. */
	public static final double RADIUS = 12;
	public static final int LIMIT_SECONDS = 180;
	private static final int CHALLENGE_SECONDS = 60;
	private static final int COUNT_TICKS = 60;
	private static final int RATED_PER_DAY = 3;
	private static final DustParticleOptions RING = new DustParticleOptions(0xB01515, 1.5f);

	private record Challenge(UUID from, String fromName, long until) {
	}

	private static final class Duel {
		final UUID a;
		final UUID b;
		final String aName;
		final String bName;
		final ServerLevel level;
		final Vec3 centre;
		final long start;
		boolean over;

		Duel(ServerPlayer a, ServerPlayer b, long now) {
			this.a = a.getUUID();
			this.b = b.getUUID();
			this.aName = a.getGameProfile().name();
			this.bName = b.getGameProfile().name();
			this.level = a.level();
			this.centre = a.position().add(b.position()).scale(0.5);
			this.start = now;
		}

		boolean has(UUID id) {
			return a.equals(id) || b.equals(id);
		}

		UUID other(UUID id) {
			return a.equals(id) ? b : a;
		}

		String name(UUID id) {
			return a.equals(id) ? aName : bName;
		}

		boolean fighting(long now) {
			return now - start >= COUNT_TICKS;
		}
	}

	/** Challenges waiting, by the challenged soul. */
	private static final Map<UUID, Challenge> CHALLENGES = new HashMap<>();
	private static final List<Duel> DUELS = new ArrayList<>();
	/** Rated duels per pair ("lo:hi") today, and when the count started (ms). */
	private static final Map<String, long[]> RATED = new HashMap<>();

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer victim)) {
				return true;
			}
			Duel d = of(victim.getUUID());
			ServerPlayer attacker = source.getEntity() instanceof ServerPlayer p ? p : null;
			Duel ad = attacker == null ? null : of(attacker.getUUID());
			if (d == null && ad == null) {
				return true;
			}
			if (attacker == null) {
				return true;
			}
			if (d != null && d == ad && attacker != victim) {
				return d.fighting(victim.level().getServer().getTickCount());
			}
			if (attacker != victim) {
				Dialogue.status(attacker, Component.literal(ad != null ? "You're in a duel: you can only fight your opponent."
						: "They're in a duel: leave them to it.").withStyle(ChatFormatting.GOLD));
				return false;
			}
			return true;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			Duel d = of(handler.getPlayer().getUUID());
			if (d != null) {
				finish(server, d, d.other(handler.getPlayer().getUUID()), "logged out");
			}
			CHALLENGES.remove(handler.getPlayer().getUUID());
		});
	}

	/** True if these two are in a duel with each other: Fairness lets them fight anywhere, and no combat tag is set. */
	public static boolean paired(ServerPlayer x, ServerPlayer y) {
		Duel d = of(x.getUUID());
		return d != null && d.has(y.getUUID());
	}

	public static boolean inDuel(ServerPlayer player) {
		return of(player.getUUID()) != null;
	}

	/**
	 * From DeathHandler, before anything else: a dueller brought to nothing doesn't die. Their opponent wins, both are
	 * healed. True if the death was spared.
	 */
	public static boolean spare(ServerPlayer player) {
		Duel d = of(player.getUUID());
		if (d == null) {
			return false;
		}
		player.setHealth(1);
		finish(player.level().getServer(), d, d.other(player.getUUID()), "was beaten");
		return true;
	}

	private static Duel of(UUID id) {
		for (Duel d : DUELS) {
			if (!d.over && d.has(id)) {
				return d;
			}
		}
		return null;
	}

	public static void tick(MinecraftServer server) {
		long now = server.getTickCount();
		if (now % 20 == 0 && !CHALLENGES.isEmpty()) {
			long ms = System.currentTimeMillis();
			CHALLENGES.values().removeIf(c -> c.until() <= ms);
		}
		for (Duel d : new ArrayList<>(DUELS)) {
			if (d.over) {
				DUELS.remove(d);
				continue;
			}
			long age = now - d.start;
			ServerPlayer a = server.getPlayerList().getPlayer(d.a);
			ServerPlayer b = server.getPlayerList().getPlayer(d.b);
			if (a == null || b == null) {
				finish(server, d, a == null ? d.b : d.a, "left");
				continue;
			}
			if (age < COUNT_TICKS && age % 20 == 0) {
				String n = String.valueOf(3 - age / 20);
				Dialogue.headline(a, n, ChatFormatting.RED, "Duel with " + d.bName);
				Dialogue.headline(b, n, ChatFormatting.RED, "Duel with " + d.aName);
			} else if (age == COUNT_TICKS) {
				Dialogue.headline(a, "Fight!", ChatFormatting.DARK_RED, "Stay inside the ring");
				Dialogue.headline(b, "Fight!", ChatFormatting.DARK_RED, "Stay inside the ring");
			}
			for (ServerPlayer p : new ServerPlayer[] {a, b}) {
				if (outside(d, p)) {
					finish(server, d, d.other(p.getUUID()), "left the ring");
					break;
				}
			}
			if (d.over) {
				continue;
			}
			if (age >= COUNT_TICKS + LIMIT_SECONDS * 20L) {
				finish(server, d, null, "ran out of time");
				continue;
			}
			if (age % 10 == 0) {
				for (int i = 0; i < 48; i++) {
					double t = i * Math.PI * 2 / 48;
					d.level.sendParticles(RING, d.centre.x + Math.cos(t) * RADIUS, d.centre.y + 0.2, d.centre.z + Math.sin(t) * RADIUS, 1, 0, 0.1, 0, 0);
				}
			}
		}
	}

	private static boolean outside(Duel d, ServerPlayer p) {
		if (p.level() != d.level || p.isSpectator()) {
			return true;
		}
		double dx = p.getX() - d.centre.x;
		double dz = p.getZ() - d.centre.z;
		return dx * dx + dz * dz > (RADIUS + 0.5) * (RADIUS + 0.5) || Math.abs(p.getY() - d.centre.y) > 24;
	}

	/** Ends a duel: winner null for a draw. */
	private static void finish(MinecraftServer server, Duel d, UUID winner, String how) {
		if (d.over) {
			return;
		}
		d.over = true;
		HellState state = HellState.get(server);
		ServerPlayer a = server.getPlayerList().getPlayer(d.a);
		ServerPlayer b = server.getPlayerList().getPlayer(d.b);
		for (ServerPlayer p : new ServerPlayer[] {a, b}) {
			if (p != null && p.isAlive()) {
				p.setHealth(p.getMaxHealth());
				p.clearFire();
				p.removeAllEffects();
				p.getFoodData().setFoodLevel(Math.max(p.getFoodData().getFoodLevel(), 14));
			}
		}
		String text;
		if (winner == null) {
			text = "The duel between " + d.aName + " and " + d.bName + " is a draw (it " + how + ").";
		} else {
			UUID loser = d.other(winner);
			HellState.Soul w = state.soul(winner, d.name(winner));
			HellState.Soul l = state.soul(loser, d.name(loser));
			int change = rated(winner, loser) ? change(w.duelRating, l.duelRating) : 0;
			w.duelRating += change;
			l.duelRating -= change;
			w.duelWins++;
			l.duelLosses++;
			ServerPlayer victor = server.getPlayerList().getPlayer(winner);
			if (victor != null) {
				net.thesmallthings.hellcraft.util.Journey.award(victor, "journey/duel");
			}
			state.setDirty();
			String loserWhy = how.equals("was beaten") ? "" : " (" + d.name(loser) + " " + how + ")";
			text = d.name(winner) + " won a duel against " + d.name(loser) + loserWhy + ". "
					+ (change > 0 ? "Ratings: " + d.name(winner) + " " + w.duelRating + " (+" + change + "), " + d.name(loser) + " " + l.duelRating + "."
							: "It didn't count towards their ratings (they've fought " + RATED_PER_DAY + " rated duels today).");
		}
		HellcraftMod.LOGGER.info("Duel: {}", text);
		// The pair and whoever watched hear it; the Chronicle keeps it.
		Component line = Component.literal("⚔ " + text).withStyle(ChatFormatting.GOLD);
		for (ServerPlayer p : d.level.players()) {
			if (p.distanceToSqr(d.centre) < 64 * 64 || d.has(p.getUUID())) {
				p.sendSystemMessage(line);
			}
		}
		for (ServerPlayer p : new ServerPlayer[] {a, b}) {
			if (p != null && p.level() != d.level) {
				p.sendSystemMessage(line);
			}
		}
		News.record(server, "⚔ " + text);
	}

	/** Elo: what the winner gains and the loser loses (at least 1). */
	static int change(int winner, int loser) {
		double expected = 1.0 / (1.0 + Math.pow(10, (loser - winner) / 400.0));
		return Math.max(1, (int) Math.round(K * (1 - expected)));
	}

	private static boolean rated(UUID x, UUID y) {
		String key = x.compareTo(y) < 0 ? x + ":" + y : y + ":" + x;
		long now = System.currentTimeMillis();
		long[] c = RATED.computeIfAbsent(key, k -> new long[] {now, 0});
		if (now - c[0] > 86_400_000L) {
			c[0] = now;
			c[1] = 0;
		}
		return ++c[1] <= RATED_PER_DAY;
	}

	static String challenge(ServerPlayer from, ServerPlayer to) {
		if (!HellConfig.get().duels) {
			return "Duels are off on this server.";
		}
		if (from == to) {
			return "You can't duel yourself.";
		}
		String no = cantDuel(from, "You");
		if (no == null) {
			no = cantDuel(to, to.getGameProfile().name());
		}
		if (no != null) {
			return no;
		}
		if (from.level() != to.level() || from.distanceToSqr(to) > REACH * REACH) {
			return "Stand within " + REACH + " blocks of " + to.getGameProfile().name() + " to challenge them.";
		}
		CHALLENGES.put(to.getUUID(), new Challenge(from.getUUID(), from.getGameProfile().name(), System.currentTimeMillis() + CHALLENGE_SECONDS * 1000L));
		to.sendSystemMessage(Component.literal("⚔ " + from.getGameProfile().name() + " challenges you to a duel: nobody loses a heart or an item. ")
				.withStyle(ChatFormatting.GOLD)
				.append(Component.literal("[Accept]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
						.withClickEvent(new ClickEvent.RunCommand("/duel accept"))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("Fight inside a ring; the first brought to nothing loses")))))
				.append(Component.literal(" "))
				.append(Component.literal("[Decline]").withStyle(s -> s.withColor(ChatFormatting.GRAY)
						.withClickEvent(new ClickEvent.RunCommand("/duel decline")))));
		return "You challenged " + to.getGameProfile().name() + " to a duel. They have " + CHALLENGE_SECONDS + " seconds to accept.";
	}

	private static String cantDuel(ServerPlayer p, String who) {
		boolean you = who.equals("You");
		if (inDuel(p)) {
			return you ? "You're in a duel already." : who + " is in a duel already.";
		}
		if (Fairness.inCombat(p)) {
			return you ? "Not while you're in combat." : who + " is in combat.";
		}
		if (Hearts.soul(p).ghost || p.gameMode.getGameModeForPlayer() != GameType.SURVIVAL && p.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) {
			return you ? "Only the living can duel." : who + " can't duel now.";
		}
		return null;
	}

	static String accept(ServerPlayer to) {
		Challenge c = CHALLENGES.remove(to.getUUID());
		if (c == null || c.until() <= System.currentTimeMillis()) {
			return "Nobody has challenged you (or the challenge ran out).";
		}
		MinecraftServer server = to.level().getServer();
		ServerPlayer from = server.getPlayerList().getPlayer(c.from());
		if (from == null) {
			return c.fromName() + " has left.";
		}
		String no = cantDuel(from, from.getGameProfile().name());
		if (no == null) {
			no = cantDuel(to, "You");
		}
		if (no != null) {
			return no;
		}
		if (from.level() != to.level() || from.distanceToSqr(to) > REACH * REACH) {
			return "You're too far from " + c.fromName() + ": stand within " + REACH + " blocks.";
		}
		start(server, from, to);
		return "Duel accepted.";
	}

	static void start(MinecraftServer server, ServerPlayer a, ServerPlayer b) {
		Duel d = new Duel(a, b, server.getTickCount());
		DUELS.add(d);
		for (ServerPlayer p : new ServerPlayer[] {a, b}) {
			p.setHealth(p.getMaxHealth());
			Dialogue.notice(p, Component.literal("A duel: stay inside the red ring. Brought to nothing, you lose but don't die; leaving the ring or logging out loses too.")
					.withStyle(ChatFormatting.GOLD));
		}
		HellcraftMod.LOGGER.info("Duel begun: {} and {}", d.aName, d.bName);
	}

	static List<Component> board(HellState state, ServerPlayer me) {
		List<Component> out = new ArrayList<>();
		List<HellState.Soul> ranked = state.souls().values().stream().filter(s -> s.duelWins + s.duelLosses > 0)
				.sorted(Comparator.comparingInt((HellState.Soul s) -> -s.duelRating)).toList();
		if (ranked.isEmpty()) {
			out.add(Component.literal("Nobody has fought a duel yet. /duel <player> challenges someone near you.").withStyle(ChatFormatting.GRAY));
		} else {
			out.add(Component.literal("The duel pits of the Styx:").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
			for (int i = 0; i < Math.min(10, ranked.size()); i++) {
				HellState.Soul s = ranked.get(i);
				out.add(Component.literal("  " + (i + 1) + ". " + s.name + "  " + s.duelRating + "  (" + s.duelWins + " won, " + s.duelLosses + " lost)")
						.withStyle(i == 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
			}
		}
		if (me != null) {
			HellState.Soul s = Hearts.soul(me);
			out.add(Component.literal("You: " + s.duelRating + " (" + s.duelWins + " won, " + s.duelLosses + " lost). /duel <player> to challenge.")
					.withStyle(ChatFormatting.GRAY));
		}
		return out;
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("duel")
				.executes(ctx -> {
					board(HellState.get(ctx.getSource().getServer()), ctx.getSource().getPlayer()).forEach(l -> ctx.getSource().sendSuccess(() -> l, false));
					return 1;
				})
				.then(Commands.literal("top").executes(ctx -> {
					board(HellState.get(ctx.getSource().getServer()), ctx.getSource().getPlayer()).forEach(l -> ctx.getSource().sendSuccess(() -> l, false));
					return 1;
				}))
				.then(Commands.literal("accept").executes(ctx -> reply(ctx.getSource(), accept(ctx.getSource().getPlayerOrException()))))
				.then(Commands.literal("decline").executes(ctx -> {
					Challenge c = CHALLENGES.remove(ctx.getSource().getPlayerOrException().getUUID());
					if (c != null) {
						ServerPlayer from = ctx.getSource().getServer().getPlayerList().getPlayer(c.from());
						if (from != null) {
							Dialogue.notice(from, Component.literal(ctx.getSource().getTextName() + " declined your duel.").withStyle(ChatFormatting.GRAY));
						}
					}
					return reply(ctx.getSource(), c == null ? "Nobody has challenged you." : "Declined.");
				}))
				.then(Commands.argument("player", EntityArgument.player())
						.executes(ctx -> reply(ctx.getSource(), challenge(ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "player"))))));
		dispatcher.register(Commands.literal("hellcraft")
				.requires(Perms.GAMEMASTER)
				.then(Commands.literal("duels")
						.then(Commands.literal("test").executes(ctx -> reply(ctx.getSource(), selfTest())))));
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	/** For the smoke test: Elo between equals, for the favourite and for the underdog; a pair rated three times a day. */
	static String selfTest() {
		UUID x = UUID.nameUUIDFromBytes("duel-test-x".getBytes());
		UUID y = UUID.nameUUIDFromBytes("duel-test-y".getBytes());
		RATED.clear();
		StringBuilder rated = new StringBuilder();
		for (int i = 0; i < 4; i++) {
			rated.append(rated(x, y) ? 'y' : 'n');
		}
		RATED.clear();
		return "even +" + change(1000, 1000) + ", favourite +" + change(1200, 1000) + ", underdog +" + change(1000, 1200) + "; rated " + rated;
	}
}
