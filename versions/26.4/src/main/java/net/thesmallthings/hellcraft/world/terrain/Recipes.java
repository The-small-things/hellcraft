package net.thesmallthings.hellcraft.world.terrain;

import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.MapMemo;
import net.thesmallthings.hellcraft.world.WorldOptions;
import net.thesmallthings.hellcraft.world.Zone;

/**
 * The circles with a terrain recipe of their own, picked by zone: {@link DarkWoodTerrain} (the Dark Wood), {@link VestibuleTerrain} (the Vestibule), {@link LimboTerrain} (Limbo), {@link LustTerrain} (Lust), {@link GluttonyTerrain} (Gluttony), {@link GreedTerrain} (Greed), {@link HeresyTerrain} (Heresy), {@link ViolenceTerrain} (Phlegethon, the Wood and the Sands), {@link MalebolgeTerrain} (Malebolge) and
 * {@link TreacheryTerrain} (Cocytus and Judecca). {@code InfernoDensity} asks here.
 */
public final class Recipes {
	private Recipes() {
	}

	/**
	 * Whether this world uses the circles' own ground at all (the world option {@code ground}: "classic" leaves every circle
	 * on the shared rolling noise). Each recipe's {@code inside} asks, so its terrain, materials and the features that follow
	 * it all step aside together.
	 */
	public static boolean on() {
		return WorldOptions.current().ground() == WorldOptions.Ground.OWN;
	}

	private enum Which {NONE, DARK_WOOD, VESTIBULE, LIMBO, LUST, GLUTTONY, GREED, STYX, HERESY, VIOLENCE, MALEBOLGE, TREACHERY}

	private static Which which(double x, double z) {
		Zone zone = InfernoGeometry.zoneAt(x, z);
		return switch (zone) {
			case DARK_WOOD -> Which.DARK_WOOD;
			case VESTIBULE -> Which.VESTIBULE;
			case LIMBO -> Which.LIMBO;
			case LUST -> Which.LUST;
			case GLUTTONY -> Which.GLUTTONY;
			case GREED -> Which.GREED;
			case STYX -> Which.STYX;
			case PHLEGETHON, WOOD_OF_SUICIDES, BURNING_SANDS -> Which.VIOLENCE;
			case HERESY -> ViolenceTerrain.inside(x, z) ? Which.VIOLENCE : Which.HERESY;
			case MALEBOLGE, MALEBOLGE_PITCH, MALEBOLGE_BLIGHT -> Which.MALEBOLGE;
			case COCYTUS, JUDECCA -> Which.TREACHERY;
			default -> Which.NONE;
		};
	}

	/** How far a recipe takes over from the shared terrain at a column: 0 to 1. */
	public static double blend(int x, int z) {
		return switch (which(x, z)) {
			case DARK_WOOD -> DarkWoodTerrain.blend(x, z);
			case VESTIBULE -> VestibuleTerrain.blend(x, z);
			case LIMBO -> LimboTerrain.blend(x, z);
			case LUST -> LustTerrain.blend(x, z);
			case GLUTTONY -> GluttonyTerrain.blend(x, z);
			case GREED -> GreedTerrain.blend(x, z);
			case STYX -> StyxTerrain.blend(x, z);
			case HERESY -> HeresyTerrain.blend(x, z);
			case VIOLENCE -> ViolenceTerrain.blend(x, z);
			case MALEBOLGE -> MalebolgeTerrain.blend(x, z);
			case TREACHERY -> TreacheryTerrain.blend(x, z);
			case NONE -> 0;
		};
	}

	/** The recipe's surface height at a column (where {@link #blend} is above 0). */
	public static double height(int x, int z) {
		return switch (which(x, z)) {
			case DARK_WOOD -> DarkWoodTerrain.cached(x, z).height;
			case VESTIBULE -> VestibuleTerrain.cached(x, z).height;
			case LIMBO -> LimboTerrain.cached(x, z).height;
			case LUST -> LustTerrain.cached(x, z).height;
			case GLUTTONY -> GluttonyTerrain.cached(x, z).height;
			case GREED -> GreedTerrain.cached(x, z).height;
			case STYX -> StyxTerrain.cached(x, z).height;
			case HERESY -> HeresyTerrain.cached(x, z).height;
			case VIOLENCE -> ViolenceTerrain.cached(x, z).height;
			case MALEBOLGE -> MalebolgeTerrain.cached(x, z).height;
			case TREACHERY -> TreacheryTerrain.cached(x, z).height;
			case NONE -> InfernoGeometry.baseHeight(x, z);
		};
	}

	/** The last column asked for, per thread: {x, z, which, blend} (generation asks for every block of a column in a row). */
	private static final MapMemo<double[]> LAST = MapMemo.of(() -> new double[]{Double.NaN, Double.NaN, 0, 0});

	/** The recipe's density for one block, already weighted by its blend (0 outside every recipe). */
	public static double density(int x, int y, int z) {
		double[] last = LAST.get();
		if (last[0] != x || last[1] != z) {
			Which w = which(x, z);
			last[0] = x;
			last[1] = z;
			last[2] = w.ordinal();
			last[3] = switch (w) {
				case DARK_WOOD -> DarkWoodTerrain.blend(x, z);
			case VESTIBULE -> VestibuleTerrain.blend(x, z);
			case LIMBO -> LimboTerrain.blend(x, z);
				case LUST -> LustTerrain.blend(x, z);
				case GLUTTONY -> GluttonyTerrain.blend(x, z);
				case GREED -> GreedTerrain.blend(x, z);
				case STYX -> StyxTerrain.blend(x, z);
				case HERESY -> HeresyTerrain.blend(x, z);
				case VIOLENCE -> ViolenceTerrain.blend(x, z);
				case MALEBOLGE -> MalebolgeTerrain.blend(x, z);
				case TREACHERY -> TreacheryTerrain.blend(x, z);
				case NONE -> 0;
			};
		}
		double b = last[3];
		if (b <= 0) {
			return 0;
		}
		if (last[2] == Which.VIOLENCE.ordinal()) {
			return b * ViolenceTerrain.density(x, y, z, ViolenceTerrain.cached(x, z));
		}
		if (last[2] == Which.GLUTTONY.ordinal()) {
			return b * GluttonyTerrain.density(x, y, z, GluttonyTerrain.cached(x, z));
		}
		if (last[2] == Which.DARK_WOOD.ordinal()) {
			return b * DarkWoodTerrain.density(x, y, z, DarkWoodTerrain.cached(x, z));
		}
		if (last[2] == Which.VESTIBULE.ordinal()) {
			return b * VestibuleTerrain.density(x, y, z, VestibuleTerrain.cached(x, z));
		}
		if (last[2] == Which.LIMBO.ordinal()) {
			return b * LimboTerrain.density(x, y, z, LimboTerrain.cached(x, z));
		}
		if (last[2] == Which.HERESY.ordinal()) {
			return b * HeresyTerrain.density(x, y, z, HeresyTerrain.cached(x, z));
		}
		if (last[2] == Which.STYX.ordinal()) {
			return b * StyxTerrain.density(x, y, z, StyxTerrain.cached(x, z));
		}
		if (last[2] == Which.MALEBOLGE.ordinal()) {
			return b * MalebolgeTerrain.density(x, y, z, MalebolgeTerrain.cached(x, z));
		}
		if (last[2] == Which.LUST.ordinal()) {
			return b * LustTerrain.density(x, y, z, LustTerrain.cached(x, z));
		}
		return last[2] == Which.GREED.ordinal()
				? b * GreedTerrain.density(x, y, z, GreedTerrain.cached(x, z))
				: b * TreacheryTerrain.density(x, y, z, TreacheryTerrain.cached(x, z));
	}
}
