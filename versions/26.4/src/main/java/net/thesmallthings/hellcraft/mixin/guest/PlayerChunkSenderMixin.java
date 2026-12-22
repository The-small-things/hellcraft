package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import net.thesmallthings.hellcraft.guest.Guests;
import org.spongepowered.asm.mixin.Mixin;

/** A chunk is written out as its packet is made, before any connection is known: say whose it is. */
@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderMixin {
	@WrapMethod(method = "sendChunk")
	private static void hellcraft$forGuest(ServerGamePacketListenerImpl connection, ServerLevel level, LevelChunk chunk, Operation<Void> original) {
		if (Guests.is(connection.player)) {
			PacketContext.runWithContext(connection, () -> original.call(connection, level, chunk));
		} else {
			original.call(connection, level, chunk);
		}
	}
}
