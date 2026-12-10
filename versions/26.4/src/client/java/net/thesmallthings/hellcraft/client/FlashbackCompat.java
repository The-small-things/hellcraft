package net.thesmallthings.hellcraft.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.util.Replay;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Flashback (the replay mod) plays a recording back by sending this client every packet it got at the time, Hellcraft's
 * own included. A boss's intro cutscene would play again on the replay: it took over the camera, froze the keys and
 * the mouse (so Flashback's free camera couldn't move or turn) and hid the HUD, every time the timeline passed or
 * jumped over it. While a replay plays, cutscenes are ignored and the camera is left to Flashback: no shakes, kicks or
 * sway either, so keyframed camera paths come out smooth. Hellcraft's HUD (minimap, compass, style panel, message box,
 * stamina, the blood aura, the screen effects) and the mob health bars are hidden too: they would describe the replay's
 * free camera, not the recorded player, and clutter the footage. The server side stays out of replays too (util.Replay).
 */
public final class FlashbackCompat {
	private FlashbackCompat() {
	}

	/** Flashback's own answer, {@code com.moulberry.flashback.Flashback.isInReplay()}, when Flashback is installed. */
	@Nullable
	private static final MethodHandle IN_REPLAY = inReplayHandle();
	private static boolean told;

	@Nullable
	private static MethodHandle inReplayHandle() {
		if (!FabricLoader.getInstance().isModLoaded("flashback")) {
			return null;
		}
		try {
			Class<?> flashback = Class.forName("com.moulberry.flashback.Flashback");
			return MethodHandles.publicLookup().findStatic(flashback, "isInReplay", MethodType.methodType(boolean.class));
		} catch (ReflectiveOperationException | LinkageError e) {
			HellcraftMod.LOGGER.warn("Flashback is installed but its isInReplay() wasn't found; telling replays by their server instead", e);
			return null;
		}
	}

	/** Whether this client is watching a Flashback replay (Flashback plays it through a server of its own). */
	public static boolean watching() {
		boolean replay = Replay.is(Minecraft.getInstance().getSingleplayerServer());
		if (!replay && IN_REPLAY != null) {
			try {
				replay = (boolean) IN_REPLAY.invokeExact();
			} catch (Throwable e) {
				replay = false;
			}
		}
		if (replay && !told) {
			told = true;
			HellcraftMod.LOGGER.info("Watching a Flashback replay: Hellcraft's HUD, cutscenes and camera shakes are off");
		} else if (!replay) {
			told = false;
		}
		return replay;
	}

	/** A HUD element that draws nothing while a replay plays (every Hellcraft HUD element is registered through this). */
	public static HudElement hud(HudElement element) {
		return new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				element.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics) {
				if (!watching()) {
					element.extractRenderState(graphics);
				}
			}
		};
	}
}
