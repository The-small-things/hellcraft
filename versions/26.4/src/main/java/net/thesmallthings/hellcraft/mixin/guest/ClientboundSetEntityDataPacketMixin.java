package net.thesmallthings.hellcraft.mixin.guest;

import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.thesmallthings.hellcraft.guest.GuestEntities;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;

/** A creature's values written for a guest: only those its stand-in has too. */
@Mixin(ClientboundSetEntityDataPacket.class)
public abstract class ClientboundSetEntityDataPacketMixin {
	@Shadow
	@Final
	private int id;

	@ModifyArg(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientboundSetEntityDataPacket;pack(Ljava/util/List;Lnet/minecraft/network/RegistryFriendlyByteBuf;)V"), index = 0)
	private List<SynchedEntityData.DataValue<?>> hellcraft$shared(List<SynchedEntityData.DataValue<?>> values) {
		return GuestEntities.values(id, values);
	}
}
