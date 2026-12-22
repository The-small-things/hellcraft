package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

/** Sounds named in the world's data (a biome's music) written for a guest. */
@Mixin(SoundEvent.class)
public abstract class SoundEventMixin {
	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/registries/codec/RegistryCodecs;holder(Lnet/minecraft/resources/ResourceKey;Lcom/mojang/serialization/Codec;)Lcom/mojang/serialization/Codec;"))
	private static Codec<Holder<SoundEvent>> hellcraft$standIn(Codec<Holder<SoundEvent>> codec) {
		return codec.xmap(Function.identity(), StandIns::holder);
	}
}
