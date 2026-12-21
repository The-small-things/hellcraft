package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagNetworkSerialization;
import net.thesmallthings.hellcraft.guest.Guests;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

/** Tags written for a guest leave out what its game doesn't have. */
@Mixin(ClientboundUpdateTagsPacket.class)
public abstract class ClientboundUpdateTagsPacketMixin {
	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/codec/StreamCodec;composite(Lnet/minecraft/network/codec/StreamCodec;Ljava/util/function/Function;Ljava/util/function/Function;)Lnet/minecraft/network/codec/StreamCodec;"))
	private static StreamCodec<ByteBuf, ClientboundUpdateTagsPacket> hellcraft$withoutOurs(StreamCodec<ByteBuf, ClientboundUpdateTagsPacket> codec) {
		return codec.map(Function.identity(), packet -> {
			if (!Guests.writing()) {
				return packet;
			}
			Map<ResourceKey<? extends Registry<?>>, TagNetworkSerialization.NetworkPayload> plain = new IdentityHashMap<>();
			packet.tags().forEach((registry, payload) -> {
				Map<Identifier, IntList> tags = new HashMap<>();
				payload.tags().forEach((tag, ids) -> tags.put(tag, new IntArrayList(ids.intStream().filter(id -> StandIns.known(registry, id)).toArray())));
				plain.put(registry, new TagNetworkSerialization.NetworkPayload(tags));
			});
			return new ClientboundUpdateTagsPacket(plain);
		});
	}
}
