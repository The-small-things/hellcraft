package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.util.List;

/**
 * What a player's Paradiso trial asks of them now (world/ParadisoTrials), for the client to show (client layer/TrialLights and
 * the compass): the sphere ({@code -1}: none, out of Paradiso), its targets as four numbers each, {x, y, z, kind} (kind
 * {@link #BRIGHT}: take this one; {@link #DIM}: one for later, Jupiter's out of turn; {@code VENUS + i}: Venus's light i,
 * which the client moves itself from the game time), and one plain line saying what to do.
 */
public record TrialPayload(int sphere, List<Double> targets, String label) implements CustomPacketPayload {
	public static final Type<TrialPayload> TYPE = new Type<>(HellcraftMod.id("trial"));
	public static final StreamCodec<ByteBuf, TrialPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TrialPayload::sphere,
			ByteBufCodecs.DOUBLE.apply(ByteBufCodecs.list()), TrialPayload::targets,
			ByteBufCodecs.STRING_UTF8, TrialPayload::label,
			TrialPayload::new);

	public static final int BRIGHT = 0;
	public static final int DIM = 1;
	public static final int VENUS = 2;

	public static final TrialPayload NONE = new TrialPayload(-1, List.of(), "");

	@Override
	public Type<TrialPayload> type() {
		return TYPE;
	}
}
