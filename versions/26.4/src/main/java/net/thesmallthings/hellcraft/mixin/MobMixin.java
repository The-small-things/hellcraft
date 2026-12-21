package net.thesmallthings.hellcraft.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.thesmallthings.hellcraft.blood.Censer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A Warding Censer keeps lesser monsters from going for whoever holds it (blood/Censer): every way a mob picks or keeps a target asks this. */
@Mixin(Mob.class)
public abstract class MobMixin {
	@Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
	private void hellcraft$censer(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
		if (Censer.wards(target, (Mob) (Object) this)) {
			cir.setReturnValue(false);
		}
	}
}
