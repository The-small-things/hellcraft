package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.util.List;

/**
 * A Blood Altar's own screen (3.7, blood/AltarScreens), for clients with the mod: everything the altar offers this player.
 * {@code numbers}: open (1 opens the screen, 0 only refreshes one already open), Blood Hearts carried, hearts, max hearts,
 * seconds until travel, revive cost, hearts a revived ghost gets, travel on (1/0). Entries are fields joined by
 * {@link #SEP}: {@code actions} "id, title, enabled 1/0, icon item id, button, summary, details (lines joined by \n)";
 * {@code ghosts} "uuid, name"; {@code places} "id, title, own name or empty, x, y, z, dimension, group, icon item id".
 * {@code note} says how the last action went ("" for none; a leading "!" marks a refusal).
 */
public record AltarScreenPayload(BlockPos altar, List<Integer> numbers, List<String> actions, List<String> ghosts, List<String> places,
		String note) implements CustomPacketPayload {
	public static final String SEP = "\u001f";
	public static final Type<AltarScreenPayload> TYPE = new Type<>(HellcraftMod.id("altar_screen"));
	public static final StreamCodec<ByteBuf, AltarScreenPayload> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, AltarScreenPayload::altar,
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), AltarScreenPayload::numbers,
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), AltarScreenPayload::actions,
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), AltarScreenPayload::ghosts,
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), AltarScreenPayload::places,
			ByteBufCodecs.STRING_UTF8, AltarScreenPayload::note,
			AltarScreenPayload::new);

	public int number(int i) {
		return i < numbers.size() ? numbers.get(i) : 0;
	}

	@Override
	public Type<AltarScreenPayload> type() {
		return TYPE;
	}
}
