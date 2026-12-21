package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.network.protocol.configuration.ServerboundSelectKnownPacks;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.thesmallthings.hellcraft.guest.Guests;
import org.spongepowered.asm.mixin.Mixin;

/** The world's data (biomes name our sounds) is written as it is sent off: say whose it is. */
@Mixin(ServerConfigurationPacketListenerImpl.class)
public abstract class ServerConfigurationPacketListenerImplMixin {
	@WrapMethod(method = "handleSelectKnownPacks")
	private void hellcraft$forGuest(ServerboundSelectKnownPacks packet, Operation<Void> original) {
		ServerConfigurationPacketListenerImpl self = (ServerConfigurationPacketListenerImpl) (Object) this;
		if (Guests.admit(self)) {
			PacketContext.runWithContext(self, () -> original.call(packet));
		} else {
			original.call(packet);
		}
	}
}
