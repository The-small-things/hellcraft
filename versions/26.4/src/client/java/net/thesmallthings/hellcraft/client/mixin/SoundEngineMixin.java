package net.thesmallthings.hellcraft.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundSource;
import net.thesmallthings.hellcraft.client.sound.HellMute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hellcraft's sounds a player has turned off ({@link HellMute}) have no volume and no subtitle. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
	/** As it starts: at no volume the game skips a short sound, and starts music and loops in silence. */
	@WrapOperation(method = "play", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"))
	private float hellcraft$startMuted(SoundEngine engine, float volume, SoundSource source, Operation<Float> original, SoundInstance instance) {
		return HellMute.muted(instance) ? 0.0f : original.call(engine, volume, source);
	}

	/** While it plays, each time its volume is worked out again. */
	@ModifyReturnValue(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"))
	private float hellcraft$muted(float volume, SoundInstance instance) {
		return HellMute.muted(instance) ? 0.0f : volume;
	}

	@Inject(method = "notifyListeners", at = @At("HEAD"), cancellable = true)
	private void hellcraft$noSubtitle(SoundInstance instance, WeighedSoundEvents event, float distance, CallbackInfo ci) {
		if (HellMute.muted(instance)) {
			ci.cancel();
		}
	}
}
