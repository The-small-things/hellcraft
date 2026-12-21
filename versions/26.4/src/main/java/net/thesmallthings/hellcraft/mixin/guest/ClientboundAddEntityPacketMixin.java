package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A falling block tells which block it is by number. */
@Mixin(ClientboundAddEntityPacket.class)
public abstract class ClientboundAddEntityPacketMixin {
	@Shadow
	@Final
	private EntityType<?> type;

	@ModifyExpressionValue(method = "write", at = @At(value = "FIELD", target = "Lnet/minecraft/network/protocol/game/ClientboundAddEntityPacket;data:I"))
	private int hellcraft$fallingBlock(int data) {
		return type == EntityTypes.FALLING_BLOCK ? StandIns.stateNumber(data) : data;
	}
}
