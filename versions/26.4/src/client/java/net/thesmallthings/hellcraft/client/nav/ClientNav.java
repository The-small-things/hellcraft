package net.thesmallthings.hellcraft.client.nav;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.FlashbackCompat;
import net.thesmallthings.hellcraft.blood.Guide;
import net.thesmallthings.hellcraft.codex.Codex;
import net.thesmallthings.hellcraft.net.JournalPayload;
import net.thesmallthings.hellcraft.net.MapPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What the client knows for finding the way: whether this world is the Inferno, the Rests this player has
 * found, the bosses they have beaten (MapPayload) and the Guide's pages (JournalPayload). Everything else
 * (circles, roads, ways down) comes from the same geometry the server builds the terrain from.
 */
public final class ClientNav {
	private ClientNav() {
	}

	private static volatile boolean inferno;
	private static volatile boolean cards;
	private static volatile Set<String> visited = Set.of();
	private static volatile Set<String> beaten = Set.of();
	private static volatile Set<String> codex = Set.of();
	private static volatile List<Guide.Page> pages = List.of();
	private static volatile int spheres;
	/** The names this player gave Rests (Rest id to name; world/RestNames). */
	private static volatile java.util.Map<String, String> restNames = java.util.Map.of();
	/** The Blood Altars outside the Rests this player has found, in the overworld (world/FoundAltars). */
	private static volatile List<Altar> altars = List.of();

	/** The Map of Hell's live layers (net/MapLayers): who holds circles I to IX ("guelph", "ghibelline", ""), and places. */
	private static volatile List<String> holds = List.of();
	private static volatile String side = "";
	private static volatile List<Place> places = List.of();

	/** A live place on the map: {@code kind} "rest" (a Rest of this player's company) or "stall" (the Bazaar's). */
	public record Place(String kind, int x, int z, String label, String detail) {
	}

	public static void layers(net.thesmallthings.hellcraft.net.MapLayersPayload payload) {
		holds = List.copyOf(payload.holds());
		side = payload.side();
		List<Place> out = new ArrayList<>();
		for (String p : payload.places()) {
			String[] f = p.split("\\|", 5);
			if (f.length == 5) {
				try {
					out.add(new Place(f[0], Integer.parseInt(f[1]), Integer.parseInt(f[2]), f[3], f[4]));
				} catch (NumberFormatException ignored) {
					// a malformed entry is left off the map
				}
			}
		}
		places = List.copyOf(out);
	}

	/** Who holds a circle (depth 1 to 9): "guelph", "ghibelline" or "". */
	public static String holder(int depth) {
		List<String> h = holds;
		return depth >= 1 && depth <= h.size() ? h.get(depth - 1) : "";
	}

	/** This player's side ("" for none). */
	public static String side() {
		return side;
	}

	public static List<Place> places() {
		return places;
	}

	/** A found altar: where it stands and the name the player knows it by. */
	public record Altar(int x, int y, int z, String name) {
	}

	public static void map(MapPayload payload) {
		inferno = payload.inferno();
		cards = payload.cards();
		visited = Set.copyOf(payload.visited());
		beaten = Set.copyOf(payload.beaten());
		codex = Set.copyOf(payload.codex());
		spheres = payload.spheres();
	}

	public static void restNames(net.thesmallthings.hellcraft.net.RestNamesPayload payload) {
		java.util.Map<String, String> names = new java.util.HashMap<>();
		for (int i = 0; i < Math.min(payload.ids().size(), payload.names().size()); i++) {
			names.put(payload.ids().get(i), payload.names().get(i));
		}
		restNames = java.util.Map.copyOf(names);
	}

	public static void altars(net.thesmallthings.hellcraft.net.FoundAltarsPayload payload) {
		List<Altar> out = new java.util.ArrayList<>();
		for (int i = 0; i < payload.positions().size(); i++) {
			if (!"minecraft:overworld".equals(payload.dimensions().get(i))) {
				continue;
			}
			net.minecraft.core.BlockPos p = net.minecraft.core.BlockPos.of(payload.positions().get(i));
			out.add(new Altar(p.getX(), p.getY(), p.getZ(), payload.names().get(i)));
		}
		altars = List.copyOf(out);
	}

	/** The overworld Blood Altars this player has found (not the Rests' or the Gate's). */
	public static List<Altar> altars() {
		return altars;
	}

	/** The name this player gave a Rest, or null. */
	@org.jetbrains.annotations.Nullable
	public static String restName(String id) {
		return restNames.get(id);
	}

	public static void journal(JournalPayload payload) {
		pages = List.copyOf(payload.pages());
	}

	/** The Inferno preset's overworld dimension type (data/hellcraft/dimension_type/inferno.json). */
	private static final ResourceKey<DimensionType> INFERNO_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, HellcraftMod.id("inferno"));

	/**
	 * Whether this world is the Inferno. The server says so on join (MapPayload), but a Flashback replay only holds what
	 * was sent while it recorded, and that was sent before: without this the replay's client thought it was in an
	 * ordinary world and never drew the sleeping Emperor in the pit (Colossus), Hell's sky or its circles' effects. So in
	 * a replay the world's own shape answers: the Inferno's overworld has its own dimension type, and Purgatory and
	 * Paradiso exist only in an Inferno world. Once known it holds until the replay closes (reset), the Nether included.
	 */
	private static boolean known(Minecraft mc) {
		if (inferno || mc.level == null) {
			return inferno;
		}
		var dim = mc.level.dimension();
		boolean infernoShaped = mc.level.dimensionTypeRegistration().is(INFERNO_TYPE)
				|| dim == net.thesmallthings.hellcraft.world.Purgatory.LEVEL || dim == net.thesmallthings.hellcraft.world.Paradiso.LEVEL;
		if (infernoShaped && FlashbackCompat.watching()) {
			inferno = true;
		}
		return inferno;
	}

	public static void reset() {
		inferno = false;
		cards = false;
		visited = Set.of();
		beaten = Set.of();
		codex = Set.of();
		pages = List.of();
		restNames = java.util.Map.of();
		altars = List.of();
		holds = List.of();
		side = "";
		places = List.of();
	}

	/**
	 * Which realm this player is in, for the maps: null in the overworld (the Map of Hell's own ground), else a short name
	 * for the minimap's tag and a longer one for the Map of Hell's banner.
	 */
	public record Realm(String tag, String title, boolean nether) {
	}

	@org.jetbrains.annotations.Nullable
	public static Realm realm(Minecraft mc) {
		if (mc.level == null) {
			return null;
		}
		var dim = mc.level.dimension();
		if (dim == Level.OVERWORLD) {
			return null;
		}
		if (dim == Level.NETHER) {
			return known(mc) ? new Realm("Nether", "the Nether: the Forge of Dis", true) : new Realm("Nether", "the Nether", true);
		}
		if (dim == Level.END) {
			return new Realm("The End", "the End", false);
		}
		if (dim == net.thesmallthings.hellcraft.world.Purgatory.LEVEL) {
			return new Realm("Purgatory", "Purgatory", false);
		}
		if (dim == net.thesmallthings.hellcraft.world.Paradiso.LEVEL) {
			return new Realm("Paradiso", "Paradiso", false);
		}
		String path = dim.identifier().getPath().replace('_', ' ');
		return new Realm(path, path, false);
	}

	/** True in the overworld of an Inferno world: the compass, cards and map apply. */
	public static boolean inHell(Minecraft mc) {
		return mc.level != null && mc.player != null && known(mc) && mc.level.dimension() == Level.OVERWORLD;
	}

	/** In the Forge of Dis: the Nether of an Inferno world (Phase 6), where the compass points to the Great Forge. */
	/** In Paradiso (its own dimension). */
	public static boolean inParadiso(Minecraft mc) {
		return mc.level != null && mc.player != null && mc.level.dimension() == net.thesmallthings.hellcraft.world.Paradiso.LEVEL;
	}

	/** Has this player passed a sphere's trial (MapSync sends them)? */
	public static boolean passed(net.thesmallthings.hellcraft.world.ParadisoGeometry.Sphere s) {
		return (spheres >> s.ordinal() & 1) != 0;
	}

	public static boolean inForge(Minecraft mc) {
		return mc.level != null && mc.player != null && known(mc) && mc.level.dimension() == Level.NETHER;
	}

	public static boolean inferno() {
		return known(Minecraft.getInstance());
	}

	public static boolean cards() {
		return cards;
	}

	public static boolean found(String restId) {
		return visited.contains(restId);
	}

	public static int foundCount() {
		return visited.size();
	}

	public static boolean beaten(String boss) {
		return beaten.contains(boss);
	}

	/** The Codex entries this player has opened, in the Codex's order. */
	public static List<Codex.Entry> codex() {
		List<Codex.Entry> out = new ArrayList<>();
		for (Codex.Entry e : Codex.ALL) {
			if (codex.contains(e.id())) {
				out.add(e);
			}
		}
		return out;
	}

	public static List<Guide.Page> pages() {
		return pages;
	}
}
