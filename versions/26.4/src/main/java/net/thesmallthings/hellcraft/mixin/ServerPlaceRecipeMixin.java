package net.thesmallthings.hellcraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.thesmallthings.hellcraft.blood.WornTools;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clicking a Hellcraft recipe in the book lays it out with a worn, enchanted or renamed tool when there's no plain one (WornTools). */
@Mixin(ServerPlaceRecipe.class)
public class ServerPlaceRecipeMixin {
	/** Whether the recipe being laid out is one of Hellcraft's. */
	@Unique
	private boolean hellcraft$ours;

	@Inject(method = "placeRecipe(Lnet/minecraft/world/item/crafting/RecipeHolder;Lnet/minecraft/world/entity/player/StackedItemContents;)V", at = @At("HEAD"))
	private void hellcraft$whose(RecipeHolder<?> recipe, StackedItemContents available, CallbackInfo ci) {
		hellcraft$ours = WornTools.welcome(recipe.value().placementInfo().ingredients());
	}

	@WrapOperation(method = "moveItemToGrid", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Inventory;findSlotMatchingCraftingIngredient(Lnet/minecraft/core/Holder;Lnet/minecraft/world/item/ItemStack;)I"))
	private int hellcraft$findWorn(Inventory inventory, Holder<Item> item, ItemStack existing, Operation<Integer> original) {
		int slot = original.call(inventory, item, existing);
		return slot == -1 && hellcraft$ours ? WornTools.find(inventory, item, existing) : slot;
	}
}
