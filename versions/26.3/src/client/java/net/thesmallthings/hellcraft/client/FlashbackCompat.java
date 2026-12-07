package net.thesmallthings.hellcraft.client;

import net.minecraft.client.Minecraft;
import net.thesmallthings.hellcraft.util.Replay;

/**
 * Flashback (the replay mod) plays a recording back by sending this client every packet it got at the time, Hellcraft's
 * own included. A boss's intro cutscene would play again on the replay: it took over the camera, froze the keys and
 * the mouse (so Flashback's free camera couldn't move or turn) and hid the HUD, every time the timeline passed or
 * jumped over it. While a replay plays, cutscenes are ignored and the camera is left to Flashback: no shakes, kicks or
 * sway either, so keyframed camera paths come out smooth. The server side stays out of replays too (util.Replay).
 */
public final class FlashbackCompat {
	private FlashbackCompat() {
	}

	/** Whether this client is watching a Flashback replay (Flashback plays it through a server of its own). */
	public static boolean watching() {
		return Replay.is(Minecraft.getInstance().getSingleplayerServer());
	}
}
