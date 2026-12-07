package net.thesmallthings.hellcraft.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.thesmallthings.hellcraft.util.Replay;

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

	/** Whether this client is watching a Flashback replay (Flashback plays it through a server of its own). */
	public static boolean watching() {
		return Replay.is(Minecraft.getInstance().getSingleplayerServer());
	}

	/** A HUD element that draws nothing while a replay plays (every Hellcraft HUD element is registered through this). */
	public static HudElement hud(HudElement element) {
		return new HudElement() {
			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
				if (!watching()) {
					element.extractRenderState(graphics, delta);
				}
			}
		};
	}
}
