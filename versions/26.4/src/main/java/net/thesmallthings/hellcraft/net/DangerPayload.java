package net.thesmallthings.hellcraft.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.thesmallthings.hellcraft.HellcraftMod;

/**
 * A danger mark on the ground (see Danger): its colour and shape, where it is, how it is sized and turned, how long
 * it fills before the blow lands, the entity it follows for a while (or -1), and whether it is quiet (its boss plays a tell
 * of its own instead of the colour's cue), and whose blow it is (hazard/BlowStyle).
 */
public record DangerPayload(int id, int colour, int shape, double x, double y, double z, float size, float width, float angle,
							int warnTicks, int follow, int followTicks, boolean quiet, int style) implements CustomPacketPayload {
	public static final Type<DangerPayload> TYPE = new Type<>(HellcraftMod.id("danger"));
	public static final StreamCodec<ByteBuf, DangerPayload> CODEC = StreamCodec.of((buf, p) -> {
		buf.writeInt(p.id);
		buf.writeByte(p.colour);
		buf.writeByte(p.shape);
		buf.writeDouble(p.x);
		buf.writeDouble(p.y);
		buf.writeDouble(p.z);
		buf.writeFloat(p.size);
		buf.writeFloat(p.width);
		buf.writeFloat(p.angle);
		buf.writeInt(p.warnTicks);
		buf.writeInt(p.follow);
		buf.writeInt(p.followTicks);
		buf.writeBoolean(p.quiet);
		buf.writeByte(p.style);
	}, buf -> new DangerPayload(buf.readInt(), buf.readByte(), buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
			buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean(), buf.readByte()));

	@Override
	public Type<DangerPayload> type() {
		return TYPE;
	}
}
