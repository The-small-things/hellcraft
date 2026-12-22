package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

/**
 * The client pressed Dash: which way, flat in the world (combat/Dodge, blood/LayerEnchants). A rush at a locked foe names
 * it ({@code target}, -1 for a roll or a dash) and how many ticks the client will take to reach it.
 */
public record DashPayload(float x, float z, int target, int ticks) implements CustomPacketPayload {
	public static final Type<DashPayload> TYPE = new Type<>(HellcraftMod.id("dash"));
	public static final StreamCodec<ByteBuf, DashPayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, DashPayload::x, ByteBufCodecs.FLOAT,
			DashPayload::z, ByteBufCodecs.INT, DashPayload::target, ByteBufCodecs.VAR_INT, DashPayload::ticks, DashPayload::new);

	public DashPayload(float x, float z) {
		this(x, z, -1, 0);
	}

	@Override
	public Type<DashPayload> type() {
		return TYPE;
	}
}
