package net.thesmallthings.hellcraft.client.render.boss;

import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * The danger language on a boss's own body: while it winds up a red blow (get out of the red) its whole model pulses red,
 * as it pulses purple for a blow that can't be blocked and flashes white for one to block (BossEntity.Warning).
 */
public final class BossTint {
	private BossTint() {
	}

	/** A slow red pulse: something red is coming down. */
	public static int red(float ageInTicks) {
		float t = 0.5f + 0.5f * Mth.sin(ageInTicks * 1.4f);
		return ARGB.colorFromFloat(1, 1.0f, 0.42f + 0.28f * t, 0.38f + 0.26f * t);
	}
}
