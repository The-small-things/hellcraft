package net.thesmallthings.hellcraft.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.client.FlashbackCompat;
import net.thesmallthings.hellcraft.client.combat.HitFeel;
import net.thesmallthings.hellcraft.client.combat.LockOn;
import net.thesmallthings.hellcraft.client.cutscene.CutscenePlayer;
import net.thesmallthings.hellcraft.client.danger.Impacts;
import net.thesmallthings.hellcraft.client.layer.CameraSway;
import net.thesmallthings.hellcraft.client.layer.WingbeatFx;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * During a cutscene the camera follows its path (CutscenePlayer), seeing the player from outside; a wingbeat shakes it, and
 * Lust's storm and the rides tilt it (CameraSway). Locked on to a foe, it holds on it from behind the shoulder (combat/LockOn).
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	public abstract Vec3 position();

	@Shadow
	public abstract Quaternionf rotation();

	@Shadow
	@Final
	private Vector3f up;

	@Shadow
	@Final
	private Vector3f left;

	@Shadow
	public abstract float yRot();

	@Shadow
	public abstract float xRot();

	/** Locked on to a foe, the player turns to it before the camera follows them (combat/LockOn). */
	@Inject(method = "alignWithEntity", at = @At("HEAD"))
	private void hellcraft$lockOn(float partialTicks, CallbackInfo ci) {
		if (!FlashbackCompat.watching() && !CutscenePlayer.active()) {
			LockOn.turn(partialTicks);
		}
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void hellcraft$cutscene(float partialTicks, CallbackInfo ci) {
		if (FlashbackCompat.watching()) {
			// a Flashback replay: its camera (free or keyframed) is the editor's, untouched
			return;
		}
		CutscenePlayer.Frame frame = CutscenePlayer.frame(partialTicks, position(), yRot(), xRot());
		if (frame != null) {
			setPosition(frame.pos());
			setRotation(frame.yaw(), frame.pitch());
			if (frame.roll() != 0) {
				// turned over (the climb out of Hell, past the centre of the earth)
				rotation().rotateZ((float) Math.toRadians(frame.roll()));
				new Vector3f(0, 1, 0).rotate(rotation(), up);
				new Vector3f(-1, 0, 0).rotate(rotation(), left);
			}
			detached = true;
			return;
		}
		// locked on to a foe: over the shoulder, the foe in the picture (combat/LockOn)
		double[] lock = LockOn.frame(partialTicks, position(), yRot(), xRot());
		if (lock != null) {
			setRotation((float) lock[3], (float) lock[4]);
			setPosition(new Vec3(lock[0], lock[1], lock[2]));
		}
		// Lucifer's wingbeat throws the view about for a moment (the player's own aim is untouched)
		// (unless the player turned screen shake off in Hellcraft's settings)
		boolean shakes = net.thesmallthings.hellcraft.client.combat.anim.Settings.screenShake();
		float[] shake = shakes ? WingbeatFx.shake(partialTicks) : new float[2];
		// and so does a boss's blow landing close by
		float[] blow = shakes ? Impacts.shake(partialTicks) : new float[2];
		if (shake[0] != 0 || shake[1] != 0 || blow[0] != 0 || blow[1] != 0) {
			setRotation(yRot() + shake[0] + blow[0], xRot() + shake[1] + blow[1]);
		}
		// a blow landing, a parry, a roll: the view kicks and settles (combat/HitFeel)
		float[] feel = shakes ? HitFeel.camera(partialTicks) : new float[3];
		if (feel[0] != 0 || feel[1] != 0) {
			setRotation(yRot() + feel[1], xRot() + feel[0]);
		}
		// Lust's storm rocks the view, and a ride leans into its turns (CameraSway)
		float roll = CameraSway.roll(partialTicks) + feel[2];
		if (roll != 0) {
			rotation().rotateZ((float) Math.toRadians(roll));
			new Vector3f(0, 1, 0).rotate(rotation(), up);
			new Vector3f(-1, 0, 0).rotate(rotation(), left);
		}
	}
}
