package net.thesmallthings.hellcraft.blood;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.world.ShrineSites;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Founding Rests (3.7): a company raises a Rest of its own anywhere in Hell. Its leader stands by a Blood Altar (a respawn
 * anchor on 3x3 crying obsidian) and types /company rest found name, offering foundingRestHearts Blood Hearts (items first,
 * then their own, keeping {@link #KEEP_HEARTS}). From then on every member can travel there from any Blood Altar, a ring of
 * soul fire burns round it, and within {@link #RADIUS} blocks the circles hold back their monsters and torments as they do
 * in a Virgil's Rest (it doesn't stop other players). Up to companyRestsMax a company, none within {@link #APART} blocks of a
 * Virgil's Rest or another company's. Hell is anarchy: break the altar and the Rest falls, and the whole server hears who
 * razed it.
 */
public final class FoundingRests {
	private FoundingRests() {
	}

	public static final double RADIUS = 10;
	public static final int APART = 150;
	private static final int KEEP_HEARTS = 3;

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel server)) {
				return;
			}
			HellState hs = HellState.get(server.getServer());
			for (HellState.CompanyRest r : new ArrayList<>(hs.companyRests)) {
				if (r.altar().dimension() == level.dimension() && r.altar().pos().distManhattan(pos) <= 3 && !BloodAltar.isAltar(level, r.altar().pos())) {
					raze(server.getServer(), r, player.getGameProfile().name());
				}
			}
		});
	}

	/** True within the ring of a company's Rest in Hell (Shrines.inside asks, so monsters and torments keep off there). */
	public static boolean inside(MinecraftServer server, double x, double y, double z) {
		for (HellState.CompanyRest r : HellState.get(server).companyRests) {
			BlockPos p = r.altar().pos();
			if (r.altar().dimension() == Level.OVERWORLD && Math.abs(y - p.getY()) < 24) {
				double dx = x - (p.getX() + 0.5);
				double dz = z - (p.getZ() + 0.5);
				if (dx * dx + dz * dz <= RADIUS * RADIUS) {
					return true;
				}
			}
		}
		return false;
	}

	/** The Rests of this soul's company, as travel destinations. */
	static List<TravelMenu.Destination> destinations(MinecraftServer server, HellState.Soul soul) {
		List<TravelMenu.Destination> out = new ArrayList<>();
		HellState state = HellState.get(server);
		HellState.Company c = companyOf(state, soul);
		if (c == null) {
			return out;
		}
		for (HellState.CompanyRest r : state.companyRests) {
			if (r.company().equalsIgnoreCase(c.name)) {
				out.add(destination(c, r));
			}
		}
		return out;
	}

	static TravelMenu.Destination destination(HellState.Company c, HellState.CompanyRest r) {
		return new TravelMenu.Destination("company:" + key(r), "⚑ " + r.name(), r.altar(), c.name + " [" + c.tag + "]'s Rest");
	}

	static String key(HellState.CompanyRest r) {
		return r.company().toLowerCase(java.util.Locale.ROOT) + "/" + r.name().toLowerCase(java.util.Locale.ROOT);
	}

	static HellState.CompanyRest byKey(HellState state, String key) {
		for (HellState.CompanyRest r : state.companyRests) {
			if (key(r).equals(key)) {
				return r;
			}
		}
		return null;
	}

	private static HellState.Company companyOf(HellState state, HellState.Soul soul) {
		UUID id = null;
		for (Map.Entry<UUID, HellState.Soul> e : state.souls().entrySet()) {
			if (e.getValue() == soul) {
				id = e.getKey();
				break;
			}
		}
		if (id == null) {
			return null;
		}
		for (HellState.Company c : state.companies) {
			if (c.members.contains(id)) {
				return c;
			}
		}
		return null;
	}

	/** True if this soul may travel to that company Rest (it's their company's). */
	static boolean mayUse(HellState state, HellState.Soul soul, HellState.CompanyRest r) {
		HellState.Company c = companyOf(state, soul);
		return c != null && r.company().equalsIgnoreCase(c.name);
	}

	static void raze(MinecraftServer server, HellState.CompanyRest r, String by) {
		HellState state = HellState.get(server);
		if (!state.companyRests.remove(r)) {
			return;
		}
		state.setDirty();
		News.announce(server, Component.literal("⚑ " + (by != null ? by + " razed " : "") + r.company() + "'s Rest, " + r.name()
				+ (by != null ? "." : ", has fallen: its altar is gone.")).withStyle(ChatFormatting.DARK_RED));
		HellcraftMod.LOGGER.info("Company Rest {} of {} razed by {}", r.name(), r.company(), by);
	}

	/** Removes a company's Rests (it was disbanded). */
	static void forget(MinecraftServer server, String company) {
		HellState state = HellState.get(server);
		if (state.companyRests.removeIf(r -> r.company().equalsIgnoreCase(company))) {
			state.setDirty();
		}
	}

	static String found(ServerPlayer leader, String rawName) {
		MinecraftServer server = leader.level().getServer();
		HellState state = HellState.get(server);
		HellConfig config = HellConfig.get();
		HellState.Company c = Companies.of(server, leader.getUUID());
		if (c == null || !c.leader.equals(leader.getUUID())) {
			return "Only a company's leader can found a Rest.";
		}
		String name = rawName.replaceAll("§.?", "").strip();
		if (name.length() < 2 || name.length() > 24) {
			return "A Rest's name is 2 to 24 letters.";
		}
		long ours = state.companyRests.stream().filter(r -> r.company().equalsIgnoreCase(c.name)).count();
		if (ours >= config.companyRestsMax) {
			return c.name + " has " + config.companyRestsMax + " Rests already: /company rest remove one first.";
		}
		if (state.companyRests.stream().anyMatch(r -> r.company().equalsIgnoreCase(c.name) && r.name().equalsIgnoreCase(name))) {
			return c.name + " has a Rest called " + name + " already.";
		}
		ServerLevel level = leader.level();
		BlockPos altar = null;
		BlockPos at = leader.blockPosition();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 2, 4))) {
			if (BloodAltar.isAltar(level, p)) {
				altar = p.immutable();
				break;
			}
		}
		if (altar == null) {
			return "Stand beside a Blood Altar (a respawn anchor on 3x3 crying obsidian) to found a Rest there.";
		}
		if (level.dimension() == Level.OVERWORLD) {
			ShrineSites.Site site = ShrineSites.nearest(altar.getX(), altar.getZ());
			if (site != null && Math.hypot(site.x() - altar.getX(), site.z() - altar.getZ()) < APART) {
				return "Too near a Virgil's Rest: found yours at least " + APART + " blocks from one.";
			}
		}
		for (HellState.CompanyRest r : state.companyRests) {
			if (r.altar().dimension() == level.dimension() && Math.sqrt(r.altar().pos().distSqr(altar)) < APART) {
				return "Too near " + r.company() + "'s Rest, " + r.name() + ": keep " + APART + " blocks apart.";
			}
		}
		int cost = config.foundingRestHearts;
		int items = BloodItems.countHearts(leader);
		int fromSelf = Math.max(0, cost - items);
		if (fromSelf > 0 && Hearts.soul(leader).hearts - fromSelf < KEEP_HEARTS) {
			return "Founding a Rest takes an offering of " + cost + " Blood Hearts (items, or your own hearts while you keep " + KEEP_HEARTS + ").";
		}
		BloodItems.takeHearts(leader, cost - fromSelf);
		if (fromSelf > 0) {
			Hearts.add(leader, -fromSelf);
		}
		HellState.CompanyRest r = new HellState.CompanyRest(c.name, name, new HellState.GlobalSpot(level.dimension(), altar), System.currentTimeMillis());
		state.companyRests.add(r);
		state.setDirty();
		BloodAltar.ritual(level, altar, 60);
		net.thesmallthings.hellcraft.util.Journey.award(leader, "journey/founding_rest");
		News.announce(server, Component.literal("⚑ " + c.name + " [" + c.tag + "] founded a Rest of its own: " + name + ".").withStyle(ChatFormatting.DARK_AQUA));
		Companies.tell(server, c, Component.literal("Your company's Rest, " + name + ", is on every member's travel menu now. Guard its altar: if it's broken, the Rest falls.")
				.withStyle(ChatFormatting.AQUA));
		HellcraftMod.LOGGER.info("Company Rest {} founded by {} for {} at {}", name, leader.getGameProfile().name(), c.name, altar.toShortString());
		return "Founded.";
	}

	static String remove(ServerPlayer leader, String name) {
		MinecraftServer server = leader.level().getServer();
		HellState state = HellState.get(server);
		HellState.Company c = Companies.of(server, leader.getUUID());
		if (c == null || !c.leader.equals(leader.getUUID())) {
			return "Only a company's leader can give up a Rest.";
		}
		boolean removed = state.companyRests.removeIf(r -> r.company().equalsIgnoreCase(c.name) && r.name().equalsIgnoreCase(name));
		if (!removed) {
			return c.name + " has no Rest called " + name + ".";
		}
		state.setDirty();
		return "Given up. The altar is an ordinary Blood Altar again.";
	}

	/** Every 2 s: the ring of soul fire round each loaded company Rest; one whose altar is gone falls. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 40 != 0) {
			return;
		}
		HellState state = HellState.get(server);
		for (HellState.CompanyRest r : new ArrayList<>(state.companyRests)) {
			ServerLevel level = server.getLevel(r.altar().dimension());
			BlockPos p = r.altar().pos();
			if (level == null || !level.isLoaded(p)) {
				continue;
			}
			if (!BloodAltar.isAltar(level, p)) {
				raze(server, r, null);
				continue;
			}
			if (level.getNearestPlayer(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 48, false) == null) {
				continue;
			}
			for (int i = 0; i < 24; i++) {
				double a = i * Math.PI * 2 / 24;
				level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + 0.5 + Math.cos(a) * RADIUS, p.getY() + 0.3, p.getZ() + 0.5 + Math.sin(a) * RADIUS,
						1, 0.05, 0.1, 0.05, 0.005);
			}
		}
	}

	static List<Component> list(MinecraftServer server, ServerPlayer p) {
		List<Component> out = new ArrayList<>();
		HellState.Company c = p == null ? null : Companies.of(server, p.getUUID());
		if (c == null) {
			out.add(Component.literal("You're not in a company.").withStyle(ChatFormatting.GRAY));
			return out;
		}
		List<HellState.CompanyRest> ours = HellState.get(server).companyRests.stream().filter(r -> r.company().equalsIgnoreCase(c.name)).toList();
		if (ours.isEmpty()) {
			out.add(Component.literal(c.name + " has no Rest yet. Its leader can found one beside any Blood Altar: /company rest found <name> ("
					+ HellConfig.get().foundingRestHearts + " Blood Hearts).").withStyle(ChatFormatting.GRAY));
		}
		for (HellState.CompanyRest r : ours) {
			BlockPos b = r.altar().pos();
			out.add(Component.literal("  ⚑ " + r.name() + " at " + b.getX() + " " + b.getY() + " " + b.getZ()).withStyle(ChatFormatting.AQUA));
		}
		return out;
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("company")
				.then(Commands.literal("rest")
						.executes(ctx -> {
							list(ctx.getSource().getServer(), ctx.getSource().getPlayer()).forEach(l -> ctx.getSource().sendSuccess(() -> l, false));
							return 1;
						})
						.then(Commands.literal("found")
								.then(Commands.argument("name", StringArgumentType.greedyString())
										.executes(ctx -> reply(ctx.getSource(), found(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "name"))))))
						.then(Commands.literal("remove")
								.then(Commands.argument("name", StringArgumentType.greedyString())
										.executes(ctx -> reply(ctx.getSource(), remove(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "name"))))))));
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}
}
