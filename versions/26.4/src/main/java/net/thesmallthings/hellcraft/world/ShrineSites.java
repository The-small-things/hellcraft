package net.thesmallthings.hellcraft.world;


import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Where the Virgil's Rests stand, eight in each circle: beside each Pilgrim Road, a third of the way into each circle
 * (well inside it, so a Rest is plainly of its circle and not of the cliff above), on the first dry ground from there,
 * {@link #ROAD_OFFSET} blocks to the road's side so they never block it, on alternate sides of the road from circle to
 * circle; and between the roads, at the foot of the way down a twelfth of the way round from each road (not in
 * Malebolge, whose other bridges have Fraud's fake Rests: there only the road Rests are real). Pure geometry
 * (no world access), so the list is the same on every server and can be worked out offline.
 */
public final class ShrineSites {
	private ShrineSites() {
	}

	/**
	 * A Rest: {@code id} is unique ("limbo_1"), {@code tier} picks its supply chest (0 upper, 1 middle,
	 * 2 lower), {@code dry} is false when no dry ground was found and the Rest stands on a raised platform.
	 */
	public record Site(String id, Zone zone, String title, int tier, int x, int z, boolean dry) {
		/** Which of its circle's Rests this is: by a road ("east road") or between two ("southeast"). */
		public String place() {
			String where = id.substring(id.lastIndexOf('_') + 1);
			return where.length() <= 5 ? where + " road" : where;
		}

		/** The Rest's own name, which tells it from the other seven in its circle: "Circle II — Lust, east road". */
		public String label() {
			return title + ", " + place();
		}
	}

	/** Each circle's way in: the zone the Rest stands in, and its chest tier. */
	private record Entry(Zone into, String title, int tier) {
	}

	private static final Entry[] ENTRIES = {
			new Entry(Zone.LIMBO, "Circle I — Limbo", 0),
			new Entry(Zone.LUST, "Circle II — Lust", 0),
			new Entry(Zone.GLUTTONY, "Circle III — Gluttony", 0),
			new Entry(Zone.GREED, "Circle IV — Greed", 0),
			new Entry(Zone.STYX, "Circle V — Wrath", 1),
			new Entry(Zone.HERESY, "Circle VI — Heresy", 1),
			new Entry(Zone.WOOD_OF_SUICIDES, "The Wood of Suicides", 2),
			new Entry(Zone.BURNING_SANDS, "The Burning Sands", 2),
			new Entry(Zone.MALEBOLGE, "Circle VIII — Malebolge", 2),
			new Entry(Zone.WELL_OF_GIANTS, "The Well of Giants", 2),
	};

	/** How far beside the road (to its left, walking in) a Rest's altar stands. */
	public static final int ROAD_OFFSET = 10;
	/** Rests keep this far from a guardian's lair (they slide inward along the road). */
	private static final double LAIR_CLEARANCE = 56.0;
	/** All the guardians' lairs (x, z). */
	static int[][] LAIRS;
	/** The four roads, in the order of ROAD_ANGLES. */
	private static final String[] ROADS = {"east", "south", "west", "north"};
	/** The Rests between the roads, a twelfth of the way round from each road (on a way down), named by their quarter. */
	private static final String[] BETWEEN = {"southeast", "southwest", "northwest", "northeast"};
	/** How far round from its road a Rest between the roads stands: the next way down. */
	private static final double BETWEEN_ANGLE = InfernoGeometry.WAY_DOWN_STEP;

	private static List<Site> sites;

	/** The map's size changed ({@link MapScale}). */
	static synchronized void forget() {
		sites = null;
	}

	public static synchronized List<Site> all() {
		if (sites == null) {
			sites = compute();
		}
		return sites;
	}

	private static List<Site> compute() {
		List<Site> out = new ArrayList<>();
		for (int n = 0; n < ENTRIES.length; n++) {
			Entry e = ENTRIES[n];
			double outer = InfernoGeometry.outerRadius(e.into);
			double inner = InfernoGeometry.bandFor(e.into).inner();
			double from = outer - Math.max(10, (outer - inner) / 3);
			// to the left of the road walking in, in every other circle to the right
			double side = n % 2 == 0 ? ROAD_OFFSET : -ROAD_OFFSET;
			for (int j = 0; j < InfernoGeometry.ROAD_ANGLES.length * 2; j++) {
				int k = j % InfernoGeometry.ROAD_ANGLES.length;
				boolean road = j < InfernoGeometry.ROAD_ANGLES.length;
				if (!road && e.into == Zone.MALEBOLGE) {
					continue;
				}
				double a = InfernoGeometry.ROAD_ANGLES[k] + (road ? 0 : BETWEEN_ANGLE);
				double sideX = road ? Math.sin(a) * side : 0;
				double sideZ = road ? -Math.cos(a) * side : 0;
				int[] spot = null;
				// walk in from a third of the way into the circle to the first dry ground, clear of the lairs
				for (double r = from; r > inner + 12; r -= 3) {
					double x = Math.cos(a) * r + sideX;
					double z = Math.sin(a) * r + sideZ;
					if (InfernoGeometry.zoneAt(x, z) == e.into && dry(x, z) && clearOfLairs(x, z)) {
						spot = new int[]{(int) Math.round(x), (int) Math.round(z)};
						break;
					}
				}
				boolean dry = spot != null;
				if (!dry) {
					double r = from;
					spot = new int[]{(int) Math.round(Math.cos(a) * r + sideX), (int) Math.round(Math.sin(a) * r + sideZ)};
				}
				String id = e.into.name().toLowerCase(Locale.ROOT) + "_" + (road ? ROADS[k] : BETWEEN[k]);
				out.add(new Site(id, e.into, e.title, e.tier, spot[0], spot[1], dry));
			}
		}
		return List.copyOf(out);
	}

	private static boolean dry(double x, double z) {
		return InfernoGeometry.fluidAt(x, z) == InfernoGeometry.Fluid.NONE
				&& InfernoGeometry.fluidAt(x + 6, z + 6) == InfernoGeometry.Fluid.NONE
				&& InfernoGeometry.fluidAt(x - 6, z - 6) == InfernoGeometry.Fluid.NONE;
	}

	private static boolean clearOfLairs(double x, double z) {
		for (int[] lair : LAIRS) {
			double dx = x - lair[0];
			double dz = z - lair[1];
			if (dx * dx + dz * dz < LAIR_CLEARANCE * LAIR_CLEARANCE) {
				return false;
			}
		}
		return true;
	}

	/** The Rest with this id, or null. */
	public static Site byId(String id) {
		for (Site s : all()) {
			if (s.id().equals(id)) {
				return s;
			}
		}
		return null;
	}

	/** The Rest nearest to a point, or null if there are none. */
	public static Site nearest(double x, double z) {
		Site best = null;
		double bestD = Double.MAX_VALUE;
		for (Site s : all()) {
			double d = (s.x() - x) * (s.x() - x) + (s.z() - z) * (s.z() - z);
			if (d < bestD) {
				bestD = d;
				best = s;
			}
		}
		return best;
	}

	/** Prints the sites (for checking them offline: java ... ShrineSites). */
	public static void main(String[] args) {
		for (Site s : all()) {
			System.out.println(s);
		}
	}

	/** Works out everything here that depends on the map's size ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static void rescale() {
		LAIRS = InfernoGeometry.LAIRS;
	}

	static {
		rescale();
	}
}
