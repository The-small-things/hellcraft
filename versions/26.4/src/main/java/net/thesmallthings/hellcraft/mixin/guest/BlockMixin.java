package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Function;

/** Block states written for a guest. */
@Mixin(Block.class)
public abstract class BlockMixin {
	@ModifyVariable(method = "getId", at = @At("HEAD"), argsOnly = true)
	private static BlockState hellcraft$standIn(BlockState state) {
		return state == null ? null : StandIns.state(state);
	}

	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/codec/ByteBufCodecs;idMapper(Ljava/util/function/IntFunction;Ljava/util/function/ToIntFunction;)Lnet/minecraft/network/codec/StreamCodec;"))
	private static StreamCodec<ByteBuf, BlockState> hellcraft$standInCodec(StreamCodec<ByteBuf, BlockState> codec) {
		return codec.map(Function.identity(), StandIns::state);
	}
}
