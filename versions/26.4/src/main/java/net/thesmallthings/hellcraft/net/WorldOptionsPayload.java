package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.world.WorldOptions;

/** The world's {@link WorldOptions}, sent on joining (net/WindSync), so the client's map, compass and Journal match it. */
public record WorldOptionsPayload(int flags, int ground, int wind, double circleSize) implements CustomPacketPayload {
	private static final int ROADS = 1;
	private static final int ALTAR_RUINS = 2;
	private static final int SECRET_WAYS = 4;
	private static final int TOMB_FIRE = 8;
	private static final int WALL_ROOMS = 16;

	public static final Type<WorldOptionsPayload> TYPE = new Type<>(HellcraftMod.id("world_options"));
	public static final StreamCodec<ByteBuf, WorldOptionsPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, WorldOptionsPayload::flags,
			ByteBufCodecs.VAR_INT, WorldOptionsPayload::ground,
			ByteBufCodecs.VAR_INT, WorldOptionsPayload::wind,
			ByteBufCodecs.DOUBLE, WorldOptionsPayload::circleSize,
			WorldOptionsPayload::new);

	public static WorldOptionsPayload of(WorldOptions o) {
		int flags = (o.roads() ? ROADS : 0) | (o.altarRuins() ? ALTAR_RUINS : 0) | (o.secretWays() ? SECRET_WAYS : 0)
				| (o.tombFire() ? TOMB_FIRE : 0) | (o.wallRooms() ? WALL_ROOMS : 0);
		return new WorldOptionsPayload(flags, o.ground().ordinal(), o.wind().ordinal(), o.circleSize());
	}

	public WorldOptions options() {
		WorldOptions.Ground[] grounds = WorldOptions.Ground.values();
		WorldOptions.Wind[] winds = WorldOptions.Wind.values();
		return new WorldOptions((flags & ROADS) != 0, grounds[Math.floorMod(ground, grounds.length)], (flags & ALTAR_RUINS) != 0,
				winds[Math.floorMod(wind, winds.length)], circleSize, (flags & SECRET_WAYS) != 0, (flags & TOMB_FIRE) != 0, (flags & WALL_ROOMS) != 0);
	}

	@Override
	public Type<WorldOptionsPayload> type() {
		return TYPE;
	}
}
