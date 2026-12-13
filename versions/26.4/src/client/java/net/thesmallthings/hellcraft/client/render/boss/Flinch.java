package net.thesmallthings.hellcraft.client.render.boss;

import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.world.entity.LivingEntity;

/**
 * A boss flinches when it is struck: its own short "hurt" animation laid over whatever it is doing (keyframes add up), from
 * the moment its red flash starts. The server never has to name it, so a blow mid-swing still shows on the body.
 */
public final class Flinch {
	/** How much of the hurt animation shows over a blow in progress. */
	private static final float WEIGHT = 0.85f;

	private Flinch() {
	}

	/** Milliseconds since it was last struck, or -1 while it isn't flinching (or is dying). */
	public static long since(LivingEntity entity, float partialTick) {
		if (entity.hurtTime <= 0 || entity.deathTime > 0 || entity.hurtDuration <= 0) {
			return -1;
		}
		return (long) ((entity.hurtDuration - entity.hurtTime + partialTick) * 50f);
	}

	/** Lays the hurt animation over the pose, if it is flinching. */
	public static void apply(KeyframeAnimation hurt, long since) {
		if (hurt != null && since >= 0) {
			hurt.apply(since, WEIGHT);
		}
	}
}
