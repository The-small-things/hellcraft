package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

/** Item stacks written for a guest. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@ModifyReturnValue(method = "createOptionalStreamCodec", at = @At("RETURN"))
	private static StreamCodec<RegistryFriendlyByteBuf, ItemStack> hellcraft$standIn(StreamCodec<RegistryFriendlyByteBuf, ItemStack> codec) {
		return codec.map(Function.identity(), StandIns::stack);
	}
}
