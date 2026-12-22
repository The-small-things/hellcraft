package net.thesmallthings.hellcraft.client.mixin;

import net.minecraft.client.MouseHandler;
import net.thesmallthings.hellcraft.client.combat.LockOn;
import net.thesmallthings.hellcraft.client.cutscene.CutscenePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The mouse doesn't turn the player while a cutscene plays (the movement is dropped, not saved up), nor while locked on to a foe. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX;

	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void hellcraft$holdLook(double mousea, CallbackInfo ci) {
		if (CutscenePlayer.active()) {
			ci.cancel();
		} else if (LockOn.holds()) {
			// locked on to a foe: the mouse picks foes instead (a flick to the side takes the next one)
			LockOn.mouse(accumulatedDX);
			ci.cancel();
		}
	}
}
