package net.thesmallthings.hellcraft.mixin.guest;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.ClassTreeIdRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How many synched values each entity class has (guest/GuestEntities). */
@Mixin(SynchedEntityData.class)
public interface SynchedEntityDataAccess {
	@Accessor("ID_REGISTRY")
	static ClassTreeIdRegistry hellcraft$ids() {
		throw new AssertionError();
	}
}
