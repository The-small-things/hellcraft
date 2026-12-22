package net.thesmallthings.hellcraft.mixin.guest;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.thesmallthings.hellcraft.guest.GuestEntities;
import net.thesmallthings.hellcraft.guest.Guests;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/** A guest starts seeing a creature: its stand-in's size and name. */
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {
	@Shadow
	@Final
	private Entity entity;

	/** Before anything about it is sent (a creature is seen before Fabric's load event for it): which values a guest may have. */
	@Inject(method = "sendPairingData", at = @At("HEAD"))
	private void hellcraft$remember(ServerPlayer player, Consumer<Packet<ClientGamePacketListener>> broadcast, CallbackInfo ci) {
		if (Guests.is(player)) {
			GuestEntities.remember(entity);
		}
	}

	@Inject(method = "sendPairingData", at = @At("TAIL"))
	private void hellcraft$dress(ServerPlayer player, Consumer<Packet<ClientGamePacketListener>> broadcast, CallbackInfo ci) {
		if (Guests.is(player)) {
			GuestEntities.dress(entity, broadcast);
		}
	}
}
