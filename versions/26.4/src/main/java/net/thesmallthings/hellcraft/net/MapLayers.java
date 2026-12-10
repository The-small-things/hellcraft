package net.thesmallthings.hellcraft.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.blood.Companies;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.blood.Sides;
import net.thesmallthings.hellcraft.util.Replay;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Map of Hell's live layers (3.7): who holds each circle (blood/Sides), the Rests of the player's own company
 * (blood/FoundingRests) and the Bazaar of Simony's stalls (blood/Bazaar), sent as {@link MapLayersPayload} on joining and
 * every 30 seconds after.
 */
public final class MapLayers {
	private MapLayers() {
	}

	/** At most this many stalls go to each player's map. */
	public static final int MAX_STALLS = 200;

	private static int ticks;

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(MapLayersPayload.TYPE, MapLayersPayload.CODEC);
		ServerPlayConnectionEvents.JOIN.register(Replay.join((handler, sender, server) -> send(server, handler.getPlayer())));
	}

	public static void tick(MinecraftServer server) {
		if (++ticks % 600 != 0) {
			return;
		}
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			send(server, p);
		}
	}

	public static void send(MinecraftServer server, ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, MapLayersPayload.TYPE)) {
			ServerPlayNetworking.send(player, build(server, player));
		}
	}

	static MapLayersPayload build(MinecraftServer server, ServerPlayer player) {
		HellState state = HellState.get(server);
		List<String> holds = new ArrayList<>();
		for (int circle = 1; circle <= 9; circle++) {
			Sides.Side s = Sides.holderOf(server, circle);
			holds.add(s == null ? "" : s.id);
		}
		Sides.Side mine = Sides.of(player);
		List<String> places = new ArrayList<>();
		HellState.Company company = Companies.of(server, player.getUUID());
		if (company != null) {
			for (HellState.CompanyRest r : state.companyRests) {
				if (r.company().equals(company.name) && r.altar().dimension() == Level.OVERWORLD) {
					places.add(place("rest", r.altar().pos().getX(), r.altar().pos().getZ(), r.name(), company.name));
				}
			}
		}
		int stalls = 0;
		for (HellState.Stall st : state.stalls) {
			if (st.at().dimension() != Level.OVERWORLD || stalls++ >= MAX_STALLS) {
				continue;
			}
			places.add(place("stall", st.at().pos().getX(), st.at().pos().getZ(), st.ownerName() + "'s stall",
					st.count() + " " + itemName(st.item()) + " for " + st.price() + " Blood Fragments"));
		}
		return new MapLayersPayload(holds, mine == null ? "" : mine.id, places);
	}

	private static String place(String kind, int x, int z, String label, String detail) {
		return kind + "|" + x + "|" + z + "|" + label.replace('|', '/') + "|" + detail.replace('|', '/');
	}

	/** "minecraft:golden_apple" to "golden apple". */
	static String itemName(String id) {
		String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		return path.replace('_', ' ').toLowerCase(Locale.ROOT);
	}

	/** For the smoke test: a payload for nobody in particular has nine holds, and item names read plainly. */
	public static String selfTest() {
		return "Map layers test: " + itemName("minecraft:golden_apple") + "; " + place("stall", 1, -2, "A|B", "c");
	}
}
