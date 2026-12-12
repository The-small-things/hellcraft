package net.thesmallthings.hellcraft.client.compat.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.state.BlockState;
import net.thesmallthings.hellcraft.client.compat.ShaderLookAlikes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Iris (optional; nothing happens without it): after a shader pack's block.properties are read into block ids, gives
 * Hellcraft's blocks the id of the vanilla block each looks like (ShaderLookAlikes), so packs wave the thorns, light the
 * slag and braziers and shine the anvil without knowing Hellcraft. A pack that names our blocks itself keeps its own ids.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.materialmap.BlockMaterialMapping", remap = false)
public abstract class IrisBlockIdsMixin {
	@Inject(method = "createBlockStateIdMap", at = @At("RETURN"), remap = false, require = 0)
	private static void hellcraft$lookAlikes(Int2ObjectLinkedOpenHashMap<?> blocks, Int2ObjectLinkedOpenHashMap<?> tags,
			CallbackInfoReturnable<Object2IntMap<BlockState>> cir) {
		ShaderLookAlikes.apply(cir.getReturnValue());
	}
}
