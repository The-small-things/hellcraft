package net.thesmallthings.hellcraft.blood;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.AltarActionPayload;
import net.thesmallthings.hellcraft.net.AltarScreenPayload;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.ShrineSites;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * A Blood Altar's own screen (3.7): players with the mod get a real screen (client nav/AltarScreen: the altar's offers,
 * travel with a search and the places grouped by circle, the ghosts) in place of the chest menus, which stay for anyone
 * without it and when config {@code altarScreen} is off. The server sends {@link AltarScreenPayload}; clicks come back as
 * {@link AltarActionPayload} and run the same code the chest menus do (BloodAltar, Prestige, TravelMenu), checked again here.
 */
public final class AltarScreens {
	private AltarScreens() {
	}

	private static final String SEP = AltarScreenPayload.SEP;

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(AltarScreenPayload.TYPE, AltarScreenPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AltarActionPayload.TYPE, AltarActionPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(AltarActionPayload.TYPE, (payload, context) -> act(context.player(), payload));
	}

	/** Opens the altar's own screen for this player, if their game can show it. False: use the chest menu. */
	public static boolean offer(ServerPlayer player, ServerLevel level, BlockPos altar) {
		if (!HellConfig.get().altarScreen || !ServerPlayNetworking.canSend(player, AltarScreenPayload.TYPE)) {
			return false;
		}
		ServerPlayNetworking.send(player, build(player, level, altar, true, ""));
		return true;
	}

	private static void act(ServerPlayer player, AltarActionPayload click) {
		ServerLevel level = player.level();
		BlockPos altar = click.altar();
		if (!BloodAltar.isAltar(level, altar) || player.distanceToSqr(altar.getX() + 0.5, altar.getY() + 0.5, altar.getZ() + 0.5) > 64) {
			return;
		}
		HellConfig config = HellConfig.get();
		String note = "";
		switch (click.action()) {
			case "ward" -> note = BloodAltar.ward(player, level, altar)
					? "Blood Ward: circle hazards can't hurt you for " + config.wardMinutes + " minutes."
					: "!A Ward costs 1 Blood Heart, and you have none.";
			case "bind" -> note = BloodAltar.bind(player, level, altar)
					? "Respawn set: you'll come back at this altar when you die."
					: "!Setting your respawn here costs " + config.bindCostHearts + " Blood Heart" + (config.bindCostHearts == 1 ? "" : "s") + ".";
			case "prestige" -> {
				int before = Hearts.soul(player).prestige;
				if (config.prestige) {
					Prestige.ascend(player, level, altar);
				}
				HellState.Soul soul = Hearts.soul(player);
				note = soul.prestige > before ? "Prestige " + soul.prestige + " of " + Prestige.MAX + ": max hearts now " + Hearts.cap(soul) + "."
						: "!You need max hearts to prestige (" + soul.hearts + " / " + Hearts.cap(soul) + ").";
			}
			case "revive" -> {
				UUID ghost;
				try {
					ghost = UUID.fromString(click.arg());
				} catch (IllegalArgumentException e) {
					return;
				}
				HellState.Soul target = HellState.get(level.getServer()).existing(ghost);
				String name = target == null ? "them" : target.name;
				note = BloodAltar.revive(player, level, altar, ghost) ? "You brought " + name + " back to life."
						: "!Reviving " + name + " costs " + config.reviveCostHearts + " Blood Hearts (you carry " + BloodItems.countHearts(player) + ").";
			}
			case "travel" -> {
				if (!config.travel) {
					return;
				}
				TravelMenu.Destination to = TravelMenu.find(level.getServer(), Hearts.soul(player), click.arg());
				if (to == null) {
					note = "!You can't travel there.";
				} else {
					String result = TravelMenu.travel(player, to, false);
					if (result.startsWith("Sent ")) {
						// the client has closed its screen; the arrival says the rest
						return;
					}
					note = "!" + result;
				}
			}
			case "refresh" -> {
			}
			default -> {
				return;
			}
		}
		ServerPlayNetworking.send(player, build(player, level, altar, false, note));
	}

	static AltarScreenPayload build(ServerPlayer player, ServerLevel level, BlockPos altar, boolean open, String note) {
		HellConfig config = HellConfig.get();
		MinecraftServer server = level.getServer();
		HellState.Soul soul = Hearts.soul(player);
		int carried = BloodItems.countHearts(player);
		int cap = Hearts.cap(soul);
		long wait = TravelMenu.cooldownLeft(player);
		List<Integer> numbers = List.of(open ? 1 : 0, carried, soul.hearts, cap, (int) wait, config.reviveCostHearts, config.reviveHearts,
				config.travel ? 1 : 0);

		List<String> actions = new ArrayList<>();
		long now = server.overworld().getGameTime();
		long wardLeft = Math.max(0, (soul.wardUntil - now) / 1200);
		actions.add(action("ward", "Blood Ward", carried >= 1, Items.SHIELD, "Buy",
				"1 Blood Heart: circle hazards can't hurt you for " + config.wardMinutes + " minutes"
						+ (soul.wardUntil > now ? " (yours has " + (wardLeft < 1 ? "under a minute" : wardLeft + " min") + " left; more adds on)" : ""),
				List.of("Also gives Regeneration II for 20 s", "and Absorption II for 2 minutes.",
						"Shortcut: right-click the altar holding a Blood Heart.")));
		boolean here = soul.altar != null && soul.altar.dimension() == level.dimension() && soul.altar.pos().equals(altar);
		int bindCost = config.bindCostHearts;
		actions.add(action("bind", here ? "Your respawn is here" : "Set your respawn here", !here && carried >= bindCost, Items.RESPAWN_ANCHOR,
				"Set", here ? "You come back at this altar when you die."
						: (bindCost == 0 ? "Free" : bindCost + " Blood Heart" + (bindCost == 1 ? "" : "s")) + ": when you die, you respawn at this altar",
				List.of("Beds explode in Hell, like in the Nether:", "a Blood Altar is the only way to set your respawn.",
						"Shortcut: sneak and right-click it holding a Blood Heart.")));
		if (config.prestige) {
			boolean max = soul.prestige >= Prestige.MAX;
			List<String> lines = new ArrayList<>();
			if (!max) {
				lines.add("At max hearts, prestige to trade them in:");
				lines.add("  your hearts drop to " + Math.min(config.prestigeResetHearts, cap + config.prestigeHeartBonus) + ",");
				lines.add("  your max goes up to " + Math.min(config.heartCeiling, cap + config.prestigeHeartBonus) + " for good,");
				lines.add("  and you get the next bonus.");
				lines.add("");
			}
			lines.addAll(Prestige.bonusList(soul));
			actions.add(action("prestige", max ? "Prestige (max: 7 of 7)" : "Prestige (rank " + (soul.prestige + 1) + " of " + Prestige.MAX + ")",
					!max && soul.hearts >= cap, max ? Items.NETHER_STAR : Items.FEATHER, "Prestige",
					max ? "You have every rank and every bonus." : soul.hearts >= cap ? "You're at max hearts: you can prestige now."
							: "You need max hearts first (" + soul.hearts + " / " + cap + ").", lines));
		}

		List<String> ghosts = new ArrayList<>();
		List<Map.Entry<UUID, HellState.Soul>> waiting = new ArrayList<>();
		for (Map.Entry<UUID, HellState.Soul> e : HellState.get(server).souls().entrySet()) {
			if (e.getValue().ghost) {
				waiting.add(e);
			}
		}
		waiting.sort(Comparator.comparing(e -> e.getValue().name.toLowerCase(Locale.ROOT)));
		for (Map.Entry<UUID, HellState.Soul> e : waiting) {
			ghosts.add(e.getKey() + SEP + e.getValue().name);
		}

		List<String> places = new ArrayList<>();
		if (config.travel) {
			for (TravelMenu.Destination d : TravelMenu.destinations(server, soul)) {
				places.add(place(d));
			}
		}
		return new AltarScreenPayload(altar.immutable(), numbers, actions, ghosts, places, note);
	}

	private static String action(String id, String title, boolean enabled, Item icon, String button, String summary, List<String> details) {
		return String.join(SEP, id, title, enabled ? "1" : "0", BuiltInRegistries.ITEM.getKey(icon).toString(), button, summary, String.join("\n", details));
	}

	/** A destination as the screen lists it, with the group it goes under. */
	static String place(TravelMenu.Destination d) {
		BlockPos p = d.altar().pos();
		return String.join(SEP, d.id(), d.title(), d.place() == null ? "" : d.place(), String.valueOf(p.getX()), String.valueOf(p.getY()),
				String.valueOf(p.getZ()), d.altar().dimension().identifier().toString(), group(d), BuiltInRegistries.ITEM.getKey(icon(d)).toString());
	}

	static String group(TravelMenu.Destination d) {
		if (d.id().equals("gate")) {
			return "The Gate of Hell";
		}
		if (d.id().startsWith("company:")) {
			return "Your company's Rests";
		}
		if (d.id().startsWith("altar:")) {
			return "Altars you found";
		}
		if (ShrineSites.byId(d.id()) != null && d.altar().dimension() == Level.OVERWORLD) {
			Circle c = InfernoGeometry.circleAt(d.altar().pos().getX(), d.altar().pos().getZ());
			if (c != null) {
				return c.title();
			}
		}
		return "Virgil's Rests";
	}

	private static Item icon(TravelMenu.Destination d) {
		return d.id().equals("gate") ? Items.RESPAWN_ANCHOR : d.id().startsWith("altar:") ? Items.CRYING_OBSIDIAN
				: d.id().startsWith("company:") ? Items.SOUL_CAMPFIRE : Items.LODESTONE;
	}

	/** For the smoke test: how places are grouped, and that an entry splits back into its fields. */
	public static String selfTest(MinecraftServer server) {
		TravelMenu.Destination gate = new TravelMenu.Destination("gate", "The Gate of Hell",
				new HellState.GlobalSpot(Level.OVERWORLD, BlockPos.ZERO), null);
		ShrineSites.Site site = ShrineSites.all().getFirst();
		TravelMenu.Destination rest = new TravelMenu.Destination(site.id(), "Virgil's Rest: " + site.label(),
				new HellState.GlobalSpot(Level.OVERWORLD, new BlockPos(site.x(), 64, site.z())), null);
		String entry = place(rest);
		return "Altar screen test: gate group=" + group(gate) + "; rest group=" + group(rest) + "; fields=" + entry.split(SEP, -1).length
				+ "; on=" + HellConfig.get().altarScreen;
	}
}
