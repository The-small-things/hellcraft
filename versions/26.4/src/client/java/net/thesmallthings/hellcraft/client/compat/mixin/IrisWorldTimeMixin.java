package net.thesmallthings.hellcraft.client.compat.mixin;

import net.minecraft.client.Minecraft;
import net.thesmallthings.hellcraft.client.nav.ClientNav;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Iris (optional): Hell's clock stands at 13400, after sunset, and packs that tell day from night by the {@code worldTime}
 * uniform (rather than by the sun, which hellcraft:hell_light already holds low over the horizon) drew it as a black night.
 * In the Inferno they are told the hour the sun is held at instead: a low, red dusk with light to see by.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.WorldTimeUniforms", remap = false)
public abstract class IrisWorldTimeMixin {
	/** The hour (ticks) whose sun hellcraft:hell_light holds through the night (tools/gen_worldgen.py HELL_SUN). */
	private static final int HELD_DUSK = 11750;

	@Inject(method = "getWorldDayTime", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
	private static void hellcraft$dusk(CallbackInfoReturnable<Integer> cir) {
		int time = cir.getReturnValueI();
		if (time > HELD_DUSK && time < 23500 && ClientNav.inHell(Minecraft.getInstance())) {
			cir.setReturnValue(HELD_DUSK);
		}
	}
}
