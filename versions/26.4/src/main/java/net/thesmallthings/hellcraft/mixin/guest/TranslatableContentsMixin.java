package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.MapCodec;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.guest.Guests;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

/** A guest has no Hellcraft language file: the English goes along with the key. */
@Mixin(TranslatableContents.class)
public abstract class TranslatableContentsMixin {
	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Lcom/mojang/serialization/codecs/RecordCodecBuilder;mapCodec(Ljava/util/function/Function;)Lcom/mojang/serialization/MapCodec;"))
	private static MapCodec<TranslatableContents> hellcraft$words(MapCodec<TranslatableContents> codec) {
		return codec.xmap(Function.identity(), text -> {
			if (text.getFallback() != null || !text.getKey().contains(HellcraftMod.MOD_ID) || !Guests.writing()) {
				return text;
			}
			return new TranslatableContents(text.getKey(), Language.getInstance().getOrDefault(text.getKey()), text.getArgs());
		});
	}
}
