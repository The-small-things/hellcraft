package net.thesmallthings.hellcraft.blood;

import net.thesmallthings.hellcraft.command.Perms;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Guelphs and Ghibellines (3.7; Dante's Florence was torn between them, Inferno X): every soul may take a side (/side join),
 * and change it once every sideSwitchDays. Deeds win a side influence in the circle where they're done: a soul of the other
 * side killed ({@link #KILL_POINTS}), a guardian slain ({@link #GUARDIAN_POINTS} for each side among its slayers). Over the
 * last {@link #WINDOW_DAYS} days, the side with the most influence in a circle (at least holdMinPoints) holds it, and the
 * server is told when a hold changes hands. A hold changes no PvP rules; it brings perks to the holding side: travel to the
 * Rests of a held circle skips the Blood Altar cooldown, holders of Fraud pay no tithe at the Bazaar, and every day each
 * soul of a side gets one Blood Fragment for every circle it holds (the tribute). /sides shows who holds what.
 */
public final class Sides {
	private Sides() {
	}

	public enum Side {
		GUELPH("guelph", "Guelphs", "Guelph", "⚜", ChatFormatting.GOLD),
		GHIBELLINE("ghibelline", "Ghibellines", "Ghibelline", "✠", ChatFormatting.DARK_RED);

		public final String id;
		public final String plural;
		public final String singular;
		public final String mark;
		public final ChatFormatting colour;

		Side(String id, String plural, String singular, String mark, ChatFormatting colour) {
			this.id = id;
			this.plural = plural;
			this.singular = singular;
			this.mark = mark;
			this.colour = colour;
		}

		public Side other() {
			return this == GUELPH ? GHIBELLINE : GUELPH;
		}

		public static Side byId(String id) {
			for (Side s : values()) {
				if (s.id.equals(id)) {
					return s;
				}
			}
			return null;
		}
	}

	public static final int KILL_POINTS = 3;
	public static final int GUARDIAN_POINTS = 5;
	public static final int WINDOW_DAYS = 7;
	private static final long DAY = 86_400_000L;

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer dead && source.getEntity() instanceof ServerPlayer killer && killer != dead
					&& !(killer instanceof FakePlayer) && !Duels.inDuel(killer)) {
				Side ks = of(killer);
				Side ds = of(dead);
				if (ks != null && ds == ks.other()) {
					deed(killer.level().getServer(), ks, circleOf(dead), KILL_POINTS);
				}
			}
		});
	}

	public static Side of(ServerPlayer p) {
		HellState.Soul soul = HellState.get(p.level().getServer()).existing(p.getUUID());
		return soul == null ? null : Side.byId(soul.side);
	}

	/** The circle (1 to 9) a soul stands in, or 0 outside the nine. */
	static int circleOf(ServerPlayer p) {
		if (p.level().dimension() != Level.OVERWORLD || !HellWorldgen.isInferno(p.level())) {
			return 0;
		}
		Circle c = InfernoGeometry.circleAt(p.getX(), p.getZ());
		return c == null ? 0 : c.depth();
	}

	static void deed(MinecraftServer server, Side side, int circle, int points) {
		if (!HellConfig.get().sides || circle < 1 || circle > 9) {
			return;
		}
		HellState state = HellState.get(server);
		state.sideDeeds.add(new HellState.SideDeed(side.id, circle, points, System.currentTimeMillis()));
		state.setDirty();
		update(server);
	}

	/** From GuardianFight's victory: each side among the slayers gains influence in the guardian's circle. */
	public static void guardianSlain(MinecraftServer server, List<ServerPlayer> slayers, double x, double z) {
		Circle c = InfernoGeometry.circleAt(x, z);
		int circle = c == null ? 0 : c.depth();
		java.util.EnumSet<Side> sides = java.util.EnumSet.noneOf(Side.class);
		for (ServerPlayer p : slayers) {
			Side s = of(p);
			if (s != null) {
				sides.add(s);
			}
		}
		for (Side s : sides) {
			deed(server, s, circle, GUARDIAN_POINTS);
		}
	}

	/** Influence per side and circle over the window: [side ordinal][circle]. */
	static int[][] influence(HellState state, long now) {
		int[][] out = new int[2][10];
		for (HellState.SideDeed d : state.sideDeeds) {
			Side s = Side.byId(d.side());
			if (s != null && now - d.millis() < WINDOW_DAYS * DAY && d.circle() >= 1 && d.circle() <= 9) {
				out[s.ordinal()][d.circle()] += d.points();
			}
		}
		return out;
	}

	/** Who holds a circle, from influence alone. */
	static Side holder(int[][] influence, int circle, int minPoints) {
		int g = influence[0][circle];
		int h = influence[1][circle];
		if (Math.max(g, h) < minPoints || g == h) {
			return null;
		}
		return g > h ? Side.GUELPH : Side.GHIBELLINE;
	}

	/** Who holds a circle now (from the last update), or null. */
	public static Side holderOf(MinecraftServer server, int circle) {
		if (circle < 1 || circle > 9) {
			return null;
		}
		String id = HellState.get(server).sideHolds.getOrDefault(String.valueOf(circle), "");
		return Side.byId(id);
	}

	/** True if this player's side holds the circle (for the perks). */
	public static boolean holds(ServerPlayer p, int circle) {
		Side s = of(p);
		return s != null && HellConfig.get().sides && s == holderOf(p.level().getServer(), circle);
	}

	/** Works out the holds again; tells the server of each that changed hands. */
	static void update(MinecraftServer server) {
		HellState state = HellState.get(server);
		long now = System.currentTimeMillis();
		if (state.sideDeeds.removeIf(d -> now - d.millis() >= WINDOW_DAYS * DAY)) {
			state.setDirty();
		}
		int[][] inf = influence(state, now);
		for (int circle = 1; circle <= 9; circle++) {
			Side now1 = holder(inf, circle, HellConfig.get().holdMinPoints);
			String key = String.valueOf(circle);
			Side was = Side.byId(state.sideHolds.getOrDefault(key, ""));
			if (now1 == was) {
				continue;
			}
			if (now1 == null) {
				state.sideHolds.remove(key);
			} else {
				state.sideHolds.put(key, now1.id);
			}
			state.setDirty();
			String title = circleTitle(circle);
			News.announce(server, now1 == null
					? Component.literal(title + " is held by neither side any more.").withStyle(ChatFormatting.GRAY)
					: Component.literal(now1.mark + " The " + now1.plural + " now hold " + title + (was != null ? ", taken from the " + was.plural : "") + ".")
							.withStyle(now1.colour, ChatFormatting.BOLD));
		}
	}

	static String circleTitle(int depth) {
		for (Circle c : Circle.values()) {
			if (c.depth() == depth && depth > 0) {
				return c.title();
			}
		}
		return "Circle " + depth;
	}

	private static int ticks;

	/** Every minute: holds recomputed (deeds age out); the day's tribute for whoever is online. */
	public static void tick(MinecraftServer server) {
		if (++ticks % 1200 != 0 || !HellConfig.get().sides) {
			return;
		}
		update(server);
		HellState state = HellState.get(server);
		long now = System.currentTimeMillis();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			HellState.Soul soul = state.existing(p.getUUID());
			Side s = soul == null ? null : Side.byId(soul.side);
			if (s == null || p instanceof FakePlayer || now - soul.sideTribute < DAY) {
				continue;
			}
			int held = 0;
			for (int c = 1; c <= 9; c++) {
				if (s == holderOf(server, c)) {
					held++;
				}
			}
			soul.sideTribute = now;
			state.setDirty();
			if (held > 0) {
				BloodItems.give(p, BloodItems.fragment(held));
				Dialogue.notice(p, Component.literal("The " + s.plural + "' tribute: " + held + " Blood Fragment" + (held == 1 ? "" : "s")
						+ ", one for each circle your side holds.").withStyle(s.colour));
			}
		}
	}

	static String join(ServerPlayer p, Side side) {
		if (!HellConfig.get().sides) {
			return "The sides are off on this server.";
		}
		HellState state = HellState.get(p.level().getServer());
		HellState.Soul soul = Hearts.soul(p);
		Side was = Side.byId(soul.side);
		if (was == side) {
			return "You're a " + side.singular + " already.";
		}
		long now = System.currentTimeMillis();
		long wait = soul.sideChanged + HellConfig.get().sideSwitchDays * DAY - now;
		if (was != null && wait > 0) {
			long hours = (wait + 3_599_999L) / 3_600_000L;
			return "You changed sides less than " + HellConfig.get().sideSwitchDays + " days ago: you can change again in "
					+ (hours >= 48 ? hours / 24 + " days." : hours + " hours.");
		}
		soul.side = side.id;
		soul.sideChanged = now;
		state.setDirty();
		Sins.refreshTab(p);
		News.announce(p.level().getServer(), Component.literal(side.mark + " " + p.getGameProfile().name()
				+ (was == null ? " sided with the " : " left the " + was.plural + " for the ") + side.plural + ".").withStyle(side.colour));
		HellcraftMod.LOGGER.info("{} joined the {}", p.getGameProfile().name(), side.plural);
		return "You're a " + side.singular + " now. Kill " + side.other().plural + " and slay guardians to win your side the circles. "
				+ "You can change sides again in " + HellConfig.get().sideSwitchDays + " days.";
	}

	static List<Component> board(MinecraftServer server, ServerPlayer me) {
		List<Component> out = new ArrayList<>();
		HellState state = HellState.get(server);
		int[][] inf = influence(state, System.currentTimeMillis());
		out.add(Component.literal("Guelphs and Ghibellines: who holds Hell (deeds of the last " + WINDOW_DAYS + " days)").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		for (int c = 1; c <= 9; c++) {
			Side h = holderOf(server, c);
			MutableComponent line = Component.literal("  " + circleTitle(c) + ": ").withStyle(ChatFormatting.GRAY);
			line.append(h == null ? Component.literal("nobody").withStyle(ChatFormatting.DARK_GRAY) : Component.literal(h.mark + " " + h.plural).withStyle(h.colour));
			line.append(Component.literal("  (" + inf[0][c] + " to " + inf[1][c] + ")").withStyle(ChatFormatting.DARK_GRAY));
			out.add(line);
		}
		int[] souls = new int[2];
		for (HellState.Soul s : state.souls().values()) {
			Side side = Side.byId(s.side);
			if (side != null) {
				souls[side.ordinal()]++;
			}
		}
		out.add(Component.literal("Guelphs " + souls[0] + ", Ghibellines " + souls[1] + ". Influence: a kill of the other side "
				+ KILL_POINTS + ", a guardian slain " + GUARDIAN_POINTS + "; a hold needs " + HellConfig.get().holdMinPoints + ".").withStyle(ChatFormatting.GRAY));
		Side mine = me == null ? null : of(me);
		out.add(Component.literal(mine == null ? "You're on neither side: /side join guelph or /side join ghibelline."
				: "You're a " + mine.singular + ".").withStyle(mine == null ? ChatFormatting.GRAY : mine.colour));
		return out;
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("sides").executes(ctx -> lines(ctx.getSource(), board(ctx.getSource().getServer(), ctx.getSource().getPlayer()))));
		var join = Commands.literal("join");
		for (Side s : Side.values()) {
			join.then(Commands.literal(s.id).executes(ctx -> reply(ctx.getSource(), join(ctx.getSource().getPlayerOrException(), s))));
		}
		dispatcher.register(Commands.literal("side")
				.executes(ctx -> lines(ctx.getSource(), board(ctx.getSource().getServer(), ctx.getSource().getPlayer())))
				.then(join));
		dispatcher.register(Commands.literal("hellcraft")
				.requires(Perms.GAMEMASTER)
				.then(Commands.literal("sides")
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

	/** For the smoke test: holds worked out from made-up influence. */
	static String selfTest() {
		int[][] inf = new int[2][10];
		inf[0][3] = 12;
		inf[1][3] = 6;
		inf[0][5] = 4;
		inf[1][7] = 15;
		inf[0][7] = 15;
		StringBuilder b = new StringBuilder("holds");
		for (int c : new int[] {3, 5, 7}) {
			Side h = holder(inf, c, 10);
			b.append(' ').append(c).append('=').append(h == null ? "none" : h.id.toLowerCase(Locale.ROOT));
		}
		return b.toString();
	}
}
