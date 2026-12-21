package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.RegistryLayer;
import net.minecraft.tags.TagNetworkSerialization;
import net.thesmallthings.hellcraft.guest.Guests;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Map;

/** Tags are listed with the real numbers here; ClientboundUpdateTagsPacketMixin leaves ours out for a guest, so no stand-in joins a tag. */
@Mixin(TagNetworkSerialization.class)
public abstract class TagNetworkSerializationMixin {
	@WrapMethod(method = "serializeTagsToNetwork")
	private static Map<ResourceKey<? extends Registry<?>>, TagNetworkSerialization.NetworkPayload> hellcraft$realNumbers(
			LayeredRegistryAccess<RegistryLayer> registries, Operation<Map<ResourceKey<? extends Registry<?>>, TagNetworkSerialization.NetworkPayload>> original) {
		return Guests.writing() ? PacketContext.supplyWithoutContext(() -> original.call(registries)) : original.call(registries);
	}
}
