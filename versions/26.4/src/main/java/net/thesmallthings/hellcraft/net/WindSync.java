package net.thesmallthings.hellcraft.net;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.command.Tree;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoBiomeSource;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.MapScale;
import net.thesmallthings.hellcraft.world.WindStreams;
import net.thesmallthings.hellcraft.world.WorldOptions;
import net.thesmallthings.hellcraft.world.Zone;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Picks this world's wind streams as the overworld loads (before any of Lust is generated, since their pads level the
 * ground): a new world draws its own from its seed and keeps them in HellState; a world made before 3.4 keeps the
 * first layout. Each player is told on joining (WindPayload), so their game blows the same streams. It also puts the
 * world's options in use first (WorldOptions, the circles' size among them: a world made before that option keeps the size
 * it was made at, HellState.mapScale) and tells each player (WorldOptionsPayload).
 */
public final class WindSync {
	private WindSync() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(WindPayload.TYPE, WindPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(WorldOptionsPayload.TYPE, WorldOptionsPayload.CODEC);
		ServerLevelEvents.LOAD.register(Replay.level((server, level) -> {
			if (level.dimension() == Level.OVERWORLD) {
				choose(level);
			}
		}));
		ServerPlayConnectionEvents.JOIN.register(Replay.join((handler, sender, server) -> {
			send(handler.getPlayer());
		}));
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
	}

	/** The options this world was made with (kept in its overworld's biome source), or the defaults for a world that isn't Hell. */
	public static WorldOptions optionsOf(ServerLevel overworld) {
		return overworld.getChunkSource().getGenerator().getBiomeSource() instanceof InfernoBiomeSource inferno
				? inferno.options() : WorldOptions.DEFAULT;
	}

	private static void choose(ServerLevel overworld) {
		// the world's own options first: everything below (and every chunk) is made with them
		HellState state = HellState.get(overworld.getServer());
		WorldOptions options = settle(optionsOf(overworld), state);
		WorldOptions.use(options);
		boolean inferno = HellWorldgen.isInferno(overworld);
		if (inferno) {
			HellcraftMod.LOGGER.info("Inferno world options: {}", options.describe());
		}
		if (!state.windChosen) {
			boolean classic = options.wind() == WorldOptions.Wind.CLASSIC;
			state.windSeed = classic ? WindStreams.LEGACY : WindStreams.seedFor(overworld.getSeed());
			state.windChosen = true;
			state.windVersion = classic ? 1 : WindStreams.VERSION;
			state.setDirty();
		}
		if (inferno && Math.abs(state.mapScale - InfernoGeometry.SCALE) > 1e-9) {
			state.mapScale = InfernoGeometry.SCALE;
			state.setDirty();
		}
		HellcraftMod.LOGGER.info("Map of Hell: circles {} ({} times its first size), border radius {}", MapScale.label(InfernoGeometry.SCALE),
				InfernoGeometry.SCALE, InfernoGeometry.BORDER_RADIUS);
		apply(state);
		HellcraftMod.LOGGER.info("Lust's wind: {} streams ({}{})", WindStreams.all().size(),
				state.windSeed == WindStreams.LEGACY ? "the first layout, from before 3.4" : "this world's own",
				state.windEdits != null ? ", changed by an operator" : state.windVersion >= 2 ? ", each blowing its own way" : "");
	}

	/**
	 * A world's options with its circle size settled: a world made before the size was an option (0) keeps the size it was
	 * made at (HellState.mapScale, kept since 3.7; 1.5 before that), and a brand-new one without it gets the default.
	 */
	static WorldOptions settle(WorldOptions options, HellState state) {
		if (options.circleSize() > 0) {
			return options.withCircleSize(MapScale.clamp(options.circleSize()));
		}
		return options.withCircleSize(state.windChosen && state.mapScale > 0 ? state.mapScale : MapScale.DEFAULT);
	}

	private static void apply(HellState state) {
		WindStreams.use(state.windSeed, state.windVersion, state.windEdits == null ? null : WindStreams.Plan.unflatten(state.windEdits));
	}

	private static WindPayload payload() {
		return new WindPayload(WindStreams.seed(), WindStreams.version(), WindStreams.edited(),
				WindStreams.edited() ? WindStreams.Plan.flatten(WindStreams.plans()) : List.of());
	}

	public static void send(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, WorldOptionsPayload.TYPE)) {
			ServerPlayNetworking.send(player, WorldOptionsPayload.of(WorldOptions.current()));
		}
		if (ServerPlayNetworking.canSend(player, WindPayload.TYPE)) {
			ServerPlayNetworking.send(player, payload());
		}
	}

	/**
	 * {@code /hellcraft debug test worldoptions}: the options this world was made with, that they're in use, and that they
	 * survive being saved (and that a world saved before options existed reads back with its roads).
	 */
	static String optionsTest(ServerLevel overworld) {
		WorldOptions made = settle(optionsOf(overworld), HellState.get(overworld.getServer()));
		boolean inUse = made.equals(WorldOptions.current());
		boolean roundTrip = true;
		for (WorldOptions o : List.of(WorldOptions.DEFAULT, WorldOptions.OLDER,
				new WorldOptions(true, WorldOptions.Ground.CLASSIC, false, WorldOptions.Wind.CLASSIC, 2.35, false, false, false))) {
			var json = WorldOptions.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, o).getOrThrow();
			roundTrip &= WorldOptions.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow().equals(o);
			roundTrip &= WorldOptionsPayload.of(o).options().equals(o);
		}
		WorldOptions older = WorldOptions.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonObject()).getOrThrow();
		boolean sized = Math.abs(InfernoGeometry.SCALE - made.circleSize()) < 1e-9
				&& InfernoGeometry.BORDER_RADIUS == MapScale.radius(made.circleSize());
		boolean everything = older.secretWays() && older.tombFire() && older.wallRooms() && older.altarRuins();
		boolean ok = inUse && roundTrip && older.roads() && everything && older.circleSize() == 0 && sized && InfernoGeometry.roads() == made.roads();
		return (ok ? "World options test OK" : "World options test FAILED") + ": " + made.describe() + " (in use=" + inUse
				+ ", saved and read back=" + roundTrip + ", an older world keeps its roads=" + older.roads() + ", the rest=" + everything + " and size="
				+ (older.circleSize() == 0) + ", map at that size=" + sized + ")";
	}

	// ------------------------------------------------------------------ /hellcraft wind

	/** Keeps an operator's streams, uses them and tells every player. */
	private static void edit(MinecraftServer server, List<WindStreams.Plan> plans) {
		HellState state = HellState.get(server);
		state.windEdits = plans == null ? null : WindStreams.Plan.flatten(plans);
		state.setDirty();
		apply(state);
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			send(p);
		}
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.literal("wind").executes(ctx -> reply(ctx.getSource(), help()))));
		dispatcher.register(Tree.under(Commands.literal("list").executes(ctx -> reply(ctx.getSource(), list())), "wind"));
		dispatcher.register(Tree.under(Commands.literal("near").executes(ctx -> near(ctx.getSource())), "wind"));
		dispatcher.register(Tree.under(Commands.literal("reverse").then(index()
					.executes(ctx -> change(ctx, p -> p.reversed(), "now blows the other way"))), "wind"));
		dispatcher.register(Tree.under(Commands.literal("from").then(index()
					.executes(ctx -> moveEnd(ctx, true, ctx.getSource().getPosition().x, ctx.getSource().getPosition().z))
					.then(Commands.argument("x", DoubleArgument.doubleArg()).then(Commands.argument("z", DoubleArgument.doubleArg())
							.executes(ctx -> moveEnd(ctx, true, DoubleArgument.getDouble(ctx, "x"), DoubleArgument.getDouble(ctx, "z")))))), "wind"));
		dispatcher.register(Tree.under(Commands.literal("to").then(index()
					.executes(ctx -> moveEnd(ctx, false, ctx.getSource().getPosition().x, ctx.getSource().getPosition().z))
					.then(Commands.argument("x", DoubleArgument.doubleArg()).then(Commands.argument("z", DoubleArgument.doubleArg())
							.executes(ctx -> moveEnd(ctx, false, DoubleArgument.getDouble(ctx, "x"), DoubleArgument.getDouble(ctx, "z")))))), "wind"));
		dispatcher.register(Tree.under(Commands.literal("bend").then(index().then(Commands.argument("blocks", DoubleArgument.doubleArg(-200, 200))
					.executes(ctx -> bend(ctx, 1))
					.then(Commands.argument("swings", IntegerArgument.integer(1, 6)).executes(ctx -> bend(ctx, IntegerArgument.getInteger(ctx, "swings")))))), "wind"));
		dispatcher.register(Tree.under(Commands.literal("height").then(index().then(Commands.argument("blocks", DoubleArgument.doubleArg(4, 120))
					.executes(ctx -> change(ctx, p -> p.withCruise(DoubleArgument.getDouble(ctx, "blocks")),
							"now flies " + (int) DoubleArgument.getDouble(ctx, "blocks") + " blocks over the ground")))), "wind"));
		dispatcher.register(Tree.under(Commands.literal("add").then(Commands.argument("x", DoubleArgument.doubleArg()).then(Commands.argument("z", DoubleArgument.doubleArg())
					.executes(ctx -> add(ctx.getSource(), DoubleArgument.getDouble(ctx, "x"), DoubleArgument.getDouble(ctx, "z"))))), "wind"));
		dispatcher.register(Tree.under(Commands.literal("remove").then(index().executes(ctx -> {
				int i = IntegerArgument.getInteger(ctx, "stream");
				if (!valid(ctx.getSource(), i)) {
					return 0;
				}
				List<WindStreams.Plan> plans = new ArrayList<>(WindStreams.plans());
				plans.remove(i);
				edit(ctx.getSource().getServer(), plans);
				return reply(ctx.getSource(), "Stream " + i + " is gone; the ones after it moved up a number (" + plans.size() + " left).");
			})), "wind"));
		dispatcher.register(Tree.test("worldoptions", source -> optionsTest(source.getServer().overworld())));
		dispatcher.register(Tree.under(Commands.literal("reroll")
					.executes(ctx -> reroll(ctx.getSource(), ctx.getSource().getLevel().getRandom().nextLong()))
					.then(Commands.argument("seed", LongArgument.longArg()).executes(ctx -> reroll(ctx.getSource(), LongArgument.getLong(ctx, "seed")))), "wind"));
		dispatcher.register(Tree.under(Commands.literal("reset").executes(ctx -> {
				edit(ctx.getSource().getServer(), null);
				return reply(ctx.getSource(), "Lust's wind is back to this world's own " + WindStreams.all().size() + " streams.");
			}), "wind"));
		dispatcher.register(Tree.under(Commands.literal("wind").executes(ctx -> {
				String result = selfTest();
				ctx.getSource().sendSuccess(() -> Component.literal(result), false);
				return result.startsWith("Wind edit test OK") ? 1 : 0;
			}), "debug", "test"));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Integer> index() {
		return Commands.argument("stream", IntegerArgument.integer(0));
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), true);
		return 1;
	}

	private static String help() {
		return "Lust's wind (" + WindStreams.all().size() + " streams" + (WindStreams.edited() ? ", changed by an operator" : "") + "). "
				+ "/hellcraft wind list | near (the stream by you and its number) | reverse <n> (blow the other way) | from <n> [x z] and "
				+ "to <n> [x z] (move where it starts or lands; your spot if no x z) | bend <n> <blocks> [swings] | height <n> <blocks> | "
				+ "add <x> <z> (a new stream from your spot to x z) | remove <n> | reroll [seed] (a whole new set) | reset (this world's own).";
	}

	private static String describe(int i, WindStreams.Plan p) {
		double[] a = p.start();
		double[] b = p.end();
		return "#" + i + " from " + (int) a[0] + " " + (int) a[1] + " to " + (int) b[0] + " " + (int) b[1] + ", blowing "
				+ (p.inward() ? "in" : "out") + ", " + (p.clockwise() ? "clockwise" : "anticlockwise");
	}

	private static String list() {
		List<WindStreams.Plan> plans = WindStreams.plans();
		StringBuilder out = new StringBuilder(plans.size() + " streams in Lust:");
		for (int i = 0; i < plans.size(); i++) {
			out.append(i == 0 ? " " : "; ").append(describe(i, plans.get(i)));
		}
		return out.toString();
	}

	private static int near(CommandSourceStack source) {
		double x = source.getPosition().x;
		double z = source.getPosition().z;
		List<WindStreams.Stream> streams = WindStreams.all();
		int best = -1;
		double bestD = Double.MAX_VALUE;
		for (WindStreams.Stream s : streams) {
			for (int i = 0; i < s.size(); i++) {
				double d = Math.hypot(s.x()[i] - x, s.z()[i] - z);
				if (d < bestD) {
					bestD = d;
					best = s.index();
				}
			}
		}
		if (best < 0) {
			return reply(source, "There are no wind streams.");
		}
		return reply(source, "Nearest stream, " + (int) bestD + " blocks away: " + describe(best, WindStreams.plans().get(best)) + ".");
	}

	private static boolean valid(CommandSourceStack source, int i) {
		if (i >= WindStreams.plans().size()) {
			source.sendFailure(Component.literal("There's no stream " + i + ": they're numbered 0 to " + (WindStreams.plans().size() - 1)
					+ ". /hellcraft wind near tells you the number of the one by you."));
			return false;
		}
		return true;
	}

	private static boolean inLust(CommandSourceStack source, double x, double z) {
		if (InfernoGeometry.zoneAt(x, z) != Zone.LUST) {
			source.sendFailure(Component.literal("That spot (" + (int) x + " " + (int) z + ") isn't in Lust: the wind only blows in the second circle."));
			return false;
		}
		return true;
	}

	private static int change(CommandContext<CommandSourceStack> ctx, UnaryOperator<WindStreams.Plan> how, String what) {
		int i = IntegerArgument.getInteger(ctx, "stream");
		if (!valid(ctx.getSource(), i)) {
			return 0;
		}
		List<WindStreams.Plan> plans = new ArrayList<>(WindStreams.plans());
		WindStreams.Plan p = how.apply(plans.get(i));
		plans.set(i, p);
		edit(ctx.getSource().getServer(), plans);
		return reply(ctx.getSource(), "Stream " + i + " " + what + ": " + describe(i, p) + "." + outsideWarning(p));
	}

	private static String outsideWarning(WindStreams.Plan p) {
		return WindStreams.staysInLust(p) ? "" : " It swings out of Lust somewhere along the way; a smaller bend or a pad further from the edge keeps it in.";
	}

	private static int moveEnd(CommandContext<CommandSourceStack> ctx, boolean start, double x, double z) {
		if (!inLust(ctx.getSource(), x, z)) {
			return 0;
		}
		return change(ctx, p -> start ? p.from(x, z) : p.to(x, z), start ? "now starts at " + (int) x + " " + (int) z : "now lands at " + (int) x + " " + (int) z);
	}

	private static int bend(CommandContext<CommandSourceStack> ctx, int swings) {
		double blocks = DoubleArgument.getDouble(ctx, "blocks");
		return change(ctx, p -> p.withBend(blocks, swings), "now swings " + (int) blocks + " blocks out and in, " + swings + " time" + (swings == 1 ? "" : "s"));
	}

	private static int add(CommandSourceStack source, double x1, double z1) {
		double x0 = source.getPosition().x;
		double z0 = source.getPosition().z;
		if (!inLust(source, x0, z0) || !inLust(source, x1, z1)) {
			return 0;
		}
		if (Math.hypot(x1 - x0, z1 - z0) < 16) {
			source.sendFailure(Component.literal("That's too short to ride: make the stream at least 16 blocks long."));
			return 0;
		}
		List<WindStreams.Plan> plans = new ArrayList<>(WindStreams.plans());
		WindStreams.Plan p = WindStreams.Plan.between(x0, z0, x1, z1);
		plans.add(p);
		edit(source.getServer(), plans);
		return reply(source, "Added stream " + (plans.size() - 1) + ": " + describe(plans.size() - 1, p) + "." + outsideWarning(p));
	}

	private static int reroll(CommandSourceStack source, long seed) {
		long s = seed == WindStreams.LEGACY ? 1L : seed;
		edit(source.getServer(), WindStreams.thrown(s, WindStreams.VERSION));
		return reply(source, "Threw a new set of " + WindStreams.all().size() + " streams (seed " + s + "). /hellcraft wind reset brings back this world's own.");
	}

	/** For the smoke test: reverses, moves and adds streams on a copy and checks they come out as asked, then puts them back. */
	public static String selfTest() {
		long seed = WindStreams.seed();
		int version = WindStreams.version();
		List<WindStreams.Plan> before = WindStreams.edited() ? List.copyOf(WindStreams.plans()) : null;
		try {
			List<WindStreams.Plan> plans = new ArrayList<>(WindStreams.thrown(WindStreams.seedFor(42L), WindStreams.VERSION));
			int in = 0;
			int cw = 0;
			for (WindStreams.Plan p : plans) {
				in += p.inward() ? 1 : 0;
				cw += p.clockwise() ? 1 : 0;
			}
			boolean mixed = in > 0 && in < plans.size() && cw > 0 && cw < plans.size();
			WindStreams.Plan first = plans.getFirst();
			WindStreams.Plan back = first.reversed();
			boolean reversed = close(back.start(), first.end()) && close(back.end(), first.start()) && back.inward() != first.inward();
			double[] spot = first.end();
			WindStreams.Plan moved = first.from(spot[0] * 0.99, spot[1] * 0.99);
			boolean movedOk = close(moved.start(), new double[]{spot[0] * 0.99, spot[1] * 0.99}) && close(moved.end(), first.end());
			plans.set(0, back);
			WindStreams.use(seed, version, plans);
			WindStreams.Stream s = WindStreams.all().getFirst();
			boolean blows = Math.hypot(s.x()[0] - back.start()[0], s.z()[0] - back.start()[1]) < 2.5
					&& Math.hypot(s.x()[s.size() - 1] - back.end()[0], s.z()[s.size() - 1] - back.end()[1]) < 2.5;
			boolean sent = WindStreams.Plan.unflatten(WindStreams.Plan.flatten(plans)).equals(plans);
			boolean ok = mixed && reversed && movedOk && blows && sent;
			return (ok ? "Wind edit test OK" : "Wind edit test FAILED") + ": directions mixed=" + mixed + " (" + in + "/" + plans.size() + " in, " + cw
					+ " clockwise), reversed=" + reversed + ", moved=" + movedOk + ", blows the new way=" + blows + ", sent intact=" + sent;
		} finally {
			WindStreams.use(seed, version, before);
		}
	}

	private static boolean close(double[] a, double[] b) {
		return Math.hypot(a[0] - b[0], a[1] - b[1]) < 1e-6;
	}
}
