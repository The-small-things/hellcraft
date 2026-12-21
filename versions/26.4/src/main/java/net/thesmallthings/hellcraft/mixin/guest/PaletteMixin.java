package net.thesmallthings.hellcraft.mixin.guest;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.SingleValuePalette;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Chunks written for a guest: the block states a section's palette lists. */
@Mixin({LinearPalette.class, HashMapPalette.class, SingleValuePalette.class})
public abstract class PaletteMixin {
	@ModifyArg(method = {"write", "getSerializedSize"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/IdMap;getId(Ljava/lang/Object;)I"))
	private Object hellcraft$standIn(Object value) {
		return value instanceof BlockState state ? StandIns.state(state) : value;
	}
}
