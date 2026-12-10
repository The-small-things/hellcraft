package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

/**
 * A click on a Blood Altar's own screen (3.7, blood/AltarScreens): {@code action} is ward, bind, prestige, revive (arg: the
 * ghost's uuid), travel (arg: the destination's id) or refresh.
 */
public record AltarActionPayload(BlockPos altar, String action, String arg) implements CustomPacketPayload {
	public static final Type<AltarActionPayload> TYPE = new Type<>(HellcraftMod.id("altar_action"));
	public static final StreamCodec<ByteBuf, AltarActionPayload> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, AltarActionPayload::altar,
			ByteBufCodecs.STRING_UTF8, AltarActionPayload::action,
			ByteBufCodecs.STRING_UTF8, AltarActionPayload::arg,
			AltarActionPayload::new);

	@Override
	public Type<AltarActionPayload> type() {
		return TYPE;
	}
}
