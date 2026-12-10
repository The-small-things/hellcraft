package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.util.List;

/**
 * The Map of Hell's live layers (3.7, net/MapLayers): who holds each circle ({@code holds}, nine entries for circles I to IX:
 * "guelph", "ghibelline" or ""), this player's side ("" for none) and places, each "kind|x|z|label|detail": {@code rest} a Rest
 * of this player's company, {@code stall} a stall of the Bazaar of Simony.
 */
public record MapLayersPayload(List<String> holds, String side, List<String> places) implements CustomPacketPayload {
	public static final Type<MapLayersPayload> TYPE = new Type<>(HellcraftMod.id("map_layers"));
	public static final StreamCodec<ByteBuf, MapLayersPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), MapLayersPayload::holds,
			ByteBufCodecs.STRING_UTF8, MapLayersPayload::side,
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), MapLayersPayload::places,
			MapLayersPayload::new);

	@Override
	public Type<MapLayersPayload> type() {
		return TYPE;
	}
}
