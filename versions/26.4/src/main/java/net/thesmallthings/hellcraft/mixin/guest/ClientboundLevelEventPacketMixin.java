package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A block broken or brushed away is told by number (events 2001 and 3008). */
@Mixin(ClientboundLevelEventPacket.class)
public abstract class ClientboundLevelEventPacketMixin {
	@Shadow
	@Final
	private int type;

	@ModifyExpressionValue(method = "write", at = @At(value = "FIELD", target = "Lnet/minecraft/network/protocol/game/ClientboundLevelEventPacket;data:I"))
	private int hellcraft$brokenBlock(int data) {
		return type == 2001 || type == 3008 ? StandIns.stateNumber(data) : data;
	}
}
