package net.thesmallthings.hellcraft.world;

import net.thesmallthings.hellcraft.hazard.LowerMonsters;
import net.thesmallthings.hellcraft.world.terrain.DarkWoodTerrain;
import net.thesmallthings.hellcraft.world.terrain.GluttonyTerrain;
import net.thesmallthings.hellcraft.world.terrain.GreedTerrain;
import net.thesmallthings.hellcraft.world.terrain.HeresyTerrain;
import net.thesmallthings.hellcraft.world.terrain.LimboTerrain;
import net.thesmallthings.hellcraft.world.terrain.LustTerrain;
import net.thesmallthings.hellcraft.world.terrain.MalebolgeTerrain;
import net.thesmallthings.hellcraft.world.terrain.StyxTerrain;
import net.thesmallthings.hellcraft.world.terrain.TreacheryTerrain;
import net.thesmallthings.hellcraft.world.terrain.VestibuleTerrain;
import net.thesmallthings.hellcraft.world.terrain.ViolenceTerrain;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The size of the circles, per world (the create-world screen's "Circle size", {@link WorldOptions#circleSize}): how many
 * times its first size (radius 3,500) the map is drawn, {@link InfernoGeometry#SCALE}. Everything worked out from the map's
 * size when a class loads is worked out again here, in order, when a world of another size is played: each such class has a
 * {@code rescale()}, and the places and caches worked out the first time they're needed are forgotten. The unit test
 * {@code MapScaleTest} checks that every value after a change is the one a fresh start at that size gives.
 */
public final class MapScale {
	private MapScale() {
	}

	/**
	 * The smallest and largest sizes a world may have, and the step between (the create-world screen's slider). Below 1.5 the
	 * lairs and secret ways have no room; above 3.0 the compass's way down and Lust's wind were not made for it (unit tests
	 * at 1.0, 1.25, 3.5 and 4.0 failed; at every step tried from 1.5 to 3.0 they pass).
	 */
	public static final double MIN = 1.5;
	public static final double MAX = 3.0;
	public static final double STEP = 0.05;
	/** The sizes with names, smallest first, and what each is called on the create-world screen. */
	public static final double[] SIZES = {1.5, 2.0, 2.5, 3.0};
	public static final String[] NAMES = {"Small", "Medium", "Large", "Huge"};
	/** A new world's size (since 2026-12-07, when the owner asked for wider circles). */
	public static final double DEFAULT = 2.5;

	private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

	/** The size in use. */
	public static double current() {
		return InfernoGeometry.SCALE;
	}

	/** The radius of the whole map at a size (the world border). */
	public static int radius(double size) {
		return (int) Math.round(3500 * size);
	}

	/** The name of a size ("Large"), or "Custom" if it isn't one of {@link #SIZES}. */
	public static String name(double size) {
		for (int i = 0; i < SIZES.length; i++) {
			if (Math.abs(SIZES[i] - size) < 1e-6) {
				return NAMES[i];
			}
		}
		return "Custom";
	}

	/** A size as its name, with its number if it has no name ("Large", "Custom 2.35x"). */
	public static String label(double size) {
		String n = name(size);
		return n.equals("Custom") ? n + " " + number(size) : n;
	}

	/** A size as a number ("2.35x"). */
	public static String number(double size) {
		String s = String.format(Locale.ROOT, "%.2f", size);
		if (s.endsWith("0")) {
			s = s.substring(0, s.length() - 1);
		}
		return s + "x";
	}

	/** A size brought into {@link #MIN}..{@link #MAX} and onto a {@link #STEP} (a hand-edited level.dat, an old client). */
	public static double clamp(double size) {
		double c = Math.max(MIN, Math.min(MAX, size));
		return Math.round(c * 20) / 20.0; // STEP 0.05, kept exact for the sizes with names
	}

	/** Also told when the size changes (the client's map and minimap caches). */
	public static void onChange(Runnable listener) {
		LISTENERS.add(listener);
	}

	/** Puts a size in use (the server as the overworld loads, before any chunk is made; a client as the server says). */
	public static synchronized void use(double size) {
		if (!(size > 0) || Math.abs(size - InfernoGeometry.SCALE) < 1e-9) {
			return;
		}
		InfernoGeometry.SCALE = size;
		InfernoGeometry.rescale();
		SpineLine.rescale();
		Spine.rescale();
		Navigation.rescale();
		NobleCastle.rescale();
		ShrineSites.rescale();
		ShrineSites.forget();
		ForgeGeometry.rescale();
		DarkWoodTerrain.rescale();
		VestibuleTerrain.rescale();
		LimboTerrain.rescale();
		LustTerrain.rescale();
		GluttonyTerrain.rescale();
		GreedTerrain.rescale();
		StyxTerrain.rescale();
		HeresyTerrain.rescale();
		ViolenceTerrain.rescale();
		MalebolgeTerrain.rescale();
		TreacheryTerrain.rescale();
		SecretWays.forget();
		WindStreams.forget();
		Gatehouses.forget();
		Labyrinth.forget();
		FraudSites.forget();
		LowerMonsters.forget();
		forgetCaches();
		for (Runnable r : LISTENERS) {
			r.run();
		}
	}

	/** Forgets every cache of worked-out ground (also when the world's options change). */
	public static void forgetCaches() {
		MapMemo.forgetAll();
		Tombs.forget();
	}
}
