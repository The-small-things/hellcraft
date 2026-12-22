package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

/** Names written for a guest (an item or a creature a chat line tells about): the stand-in's. */
@Mixin(Registry.class)
public interface RegistryMixin<T> {
	@ModifyReturnValue(method = "referenceHolderWithLifecycle", at = @At("RETURN"))
	private Codec<Holder.Reference<T>> hellcraft$standIn(Codec<Holder.Reference<T>> codec) {
		return codec.xmap(Function.identity(), holder -> (Holder.Reference<T>) StandIns.holder(holder));
	}
}
