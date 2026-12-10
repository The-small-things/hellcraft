package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.util.List;

/**
 * The contracts a player is part of (blood/Contracts), for the hunt's mark at the top left of their screen: one line per
 * soul they hunt ("Ann  4 ❤  about 350 m northeast") and the names of those hunting them. Both empty: nothing to show.
 */
public record ContractsPayload(List<String> hunting, List<String> huntedBy) implements CustomPacketPayload {
	public static final Type<ContractsPayload> TYPE = new Type<>(HellcraftMod.id("contracts"));
	public static final StreamCodec<ByteBuf, ContractsPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ContractsPayload::hunting,
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ContractsPayload::huntedBy,
			ContractsPayload::new);

	@Override
	public Type<ContractsPayload> type() {
		return TYPE;
	}
}
