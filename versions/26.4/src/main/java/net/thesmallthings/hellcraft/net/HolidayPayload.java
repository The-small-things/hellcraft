package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

/**
 * Today's holiday on the server (holiday/Holidays): its id ("christmas"; empty for none, or accessories turned off) and
 * whether the bosses dress up too.
 */
public record HolidayPayload(String holiday, boolean bosses) implements CustomPacketPayload {
	public static final Type<HolidayPayload> TYPE = new Type<>(HellcraftMod.id("holiday"));
	public static final StreamCodec<ByteBuf, HolidayPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, HolidayPayload::holiday,
			ByteBufCodecs.BOOL, HolidayPayload::bosses,
			HolidayPayload::new);

	@Override
	public Type<HolidayPayload> type() {
		return TYPE;
	}
}
