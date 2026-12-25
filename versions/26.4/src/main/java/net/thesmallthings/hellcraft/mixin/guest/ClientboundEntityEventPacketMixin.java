package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.EntityEvent;
import net.thesmallthings.hellcraft.entity.monster.SoulMonster;
import net.thesmallthings.hellcraft.guest.Guests;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Hellcraft's own entity event ({@link SoulMonster#SPECIAL}) isn't a number vanilla has: a plain client ignores it, but Geyser
 * fails on the packet. A guest sees the stand-in's attack instead.
 */
@Mixin(ClientboundEntityEventPacket.class)
public abstract class ClientboundEntityEventPacketMixin {
	@ModifyExpressionValue(method = "write", at = @At(value = "FIELD", target = "Lnet/minecraft/network/protocol/game/ClientboundEntityEventPacket;eventId:B"))
	private byte hellcraft$vanillaEvent(byte event) {
		return event == SoulMonster.SPECIAL && Guests.writing() ? EntityEvent.START_ATTACKING : event;
	}
}
