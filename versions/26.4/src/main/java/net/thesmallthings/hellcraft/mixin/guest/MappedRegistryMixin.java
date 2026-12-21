package net.thesmallthings.hellcraft.mixin.guest;

import net.minecraft.core.MappedRegistry;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Numbers written for a guest: the stand-in's. */
@Mixin(MappedRegistry.class)
public abstract class MappedRegistryMixin<T> {
	@ModifyVariable(method = "getId(Ljava/lang/Object;)I", at = @At("HEAD"), argsOnly = true)
	private T hellcraft$standIn(T thing) {
		return StandIns.entry(thing);
	}
}
