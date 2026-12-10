package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.util.List;

/**
 * This world's wind streams in Lust (world/WindStreams), so the client blows the same ones as the server: the wind seed,
 * the layout version, and an operator's streams in place of the seed's own (edited; WindStreams.Plan.flatten'ed).
 */
public record WindPayload(long seed, int version, boolean edited, List<Double> plans) implements CustomPacketPayload {
	public static final Type<WindPayload> TYPE = new Type<>(HellcraftMod.id("wind"));
	public static final StreamCodec<ByteBuf, WindPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.LONG, WindPayload::seed,
			ByteBufCodecs.VAR_INT, WindPayload::version,
			ByteBufCodecs.BOOL, WindPayload::edited,
			ByteBufCodecs.DOUBLE.apply(ByteBufCodecs.list()), WindPayload::plans,
			WindPayload::new);

	@Override
	public Type<WindPayload> type() {
		return TYPE;
	}
}
