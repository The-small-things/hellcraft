package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.fabric.impl.registry.sync.RegistrySyncManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.guest.Guests;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;

/** Fabric turns away a client that can't learn the mod's registries: a guest needs none of them, as long as Hellcraft is the only mod with content. */
@Mixin(RegistrySyncManager.class)
public abstract class RegistrySyncManagerMixin {
	@ModifyExpressionValue(method = "configureClient", at = @At(value = "INVOKE",
			target = "Lnet/fabricmc/fabric/impl/registry/sync/RegistrySyncManager;areAllRegistriesOptional(Ljava/util/Map;)Z"))
	private static boolean hellcraft$letGuestsIn(boolean optional, ServerConfigurationPacketListenerImpl handler, MinecraftServer server,
												@Local Map<Identifier, Object2IntMap<Identifier>> map) {
		return optional || Guests.admit(handler) && map.values().stream().flatMap(ids -> ids.keySet().stream())
				.allMatch(id -> id.getNamespace().equals("minecraft") || id.getNamespace().equals(HellcraftMod.MOD_ID));
	}
}
