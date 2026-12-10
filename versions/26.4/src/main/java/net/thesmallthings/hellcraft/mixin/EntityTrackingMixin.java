package net.thesmallthings.hellcraft.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.thesmallthings.hellcraft.hazard.Onlookers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An onlooker (hazard/Onlookers) is sent only to the player it watches: nobody else ever sees it (3.7). */
@Mixin(Entity.class)
public abstract class EntityTrackingMixin {
	@Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
	private void hellcraft$onlookerForOne(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
		if (Onlookers.hiddenFrom((Entity) (Object) this, player)) {
			cir.setReturnValue(false);
		}
	}
}
