package net.thesmallthings.hellcraft.client.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.lang.reflect.Method;

/**
 * Whether a shader pack is drawing the world (Iris, through its public API, found by reflection so Hellcraft neither
 * needs Iris nor breaks when it is missing). Hellcraft's own world effects are drawn differently under a shader pack
 * (client/render/FxQuads), since packs only light the vanilla render types they know.
 */
public final class Shaders {
	private Shaders() {
	}

	private static boolean looked;
	private static Object api;
	private static Method inUse;
	private static boolean broken;

	/** Is a shader pack on right now? Cheap enough to ask every frame. */
	public static boolean active() {
		if (broken) {
			return false;
		}
		if (!looked) {
			looked = true;
			if (!FabricLoader.getInstance().isModLoaded("iris")) {
				broken = true;
				return false;
			}
			try {
				Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				api = type.getMethod("getInstance").invoke(null);
				inUse = type.getMethod("isShaderPackInUse");
			} catch (ReflectiveOperationException | LinkageError e) {
				HellcraftMod.LOGGER.warn("Iris is installed but its API didn't answer; drawing Hellcraft's effects the vanilla way", e);
				broken = true;
				return false;
			}
		}
		try {
			return (Boolean) inUse.invoke(api);
		} catch (ReflectiveOperationException | RuntimeException e) {
			broken = true;
			return false;
		}
	}
}
