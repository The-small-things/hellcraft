package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.world.WorldOptions;

/** The world's {@link WorldOptions}, sent on joining (net/WindSync), so the client's map, compass and Journal match it. */
public record WorldOptionsPayload(boolean roads, int ground, boolean altarRuins, int wind, double circleSize) implements CustomPacketPayload {
	public static final Type<WorldOptionsPayload> TYPE = new Type<>(HellcraftMod.id("world_options"));
	public static final StreamCodec<ByteBuf, WorldOptionsPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, WorldOptionsPayload::roads,
			ByteBufCodecs.VAR_INT, WorldOptionsPayload::ground,
			ByteBufCodecs.BOOL, WorldOptionsPayload::altarRuins,
			ByteBufCodecs.VAR_INT, WorldOptionsPayload::wind,
			ByteBufCodecs.DOUBLE, WorldOptionsPayload::circleSize,
			WorldOptionsPayload::new);

	public static WorldOptionsPayload of(WorldOptions o) {
		return new WorldOptionsPayload(o.roads(), o.ground().ordinal(), o.altarRuins(), o.wind().ordinal(), o.circleSize());
	}

	public WorldOptions options() {
		WorldOptions.Ground[] grounds = WorldOptions.Ground.values();
		WorldOptions.Wind[] winds = WorldOptions.Wind.values();
		return new WorldOptions(roads, grounds[Math.floorMod(ground, grounds.length)], altarRuins, winds[Math.floorMod(wind, winds.length)], circleSize);
	}

	@Override
	public Type<WorldOptionsPayload> type() {
		return TYPE;
	}
}
