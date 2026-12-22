package net.thesmallthings.hellcraft.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.thesmallthings.hellcraft.blood.WornTools;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * The recipe book counts worn, enchanted and renamed tools for Hellcraft's own recipes (WornTools). Vanilla leaves them out of its
 * count; here they go into a second count of everything, asked only when a Hellcraft recipe can't be made from the first.
 */
@Mixin(StackedItemContents.class)
public class StackedItemContentsMixin {
	@Unique
	private final StackedContents<Holder<Item>> hellcraft$everything = new StackedContents<>();

	@Inject(method = "accountSimpleStack", at = @At("HEAD"))
	private void hellcraft$countWorn(ItemStack stack, CallbackInfo ci) {
		if (!stack.isEmpty() && !Inventory.isUsableForCrafting(stack)) {
			hellcraft$everything.account(stack.typeHolder(), stack.getCount());
		}
	}

	@Inject(method = "accountStack(Lnet/minecraft/world/item/ItemStack;I)V", at = @At("HEAD"))
	private void hellcraft$countPlain(ItemStack stack, int maxCount, CallbackInfo ci) {
		if (!stack.isEmpty()) {
			hellcraft$everything.account(stack.typeHolder(), Math.min(maxCount, stack.getCount()));
		}
	}

	@Inject(method = "canCraft(Ljava/util/List;ILnet/minecraft/world/entity/player/StackedContents$Output;)Z", at = @At("RETURN"), cancellable = true)
	private void hellcraft$canCraftWithWorn(List<? extends StackedContents.IngredientInfo<Holder<Item>>> ingredients, int amount,
			StackedContents.Output<Holder<Item>> output, CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValueZ() && WornTools.welcome(ingredients)) {
			cir.setReturnValue(hellcraft$everything.tryPick(ingredients, amount, output));
		}
	}

	@Inject(method = "getBiggestCraftableStack(Lnet/minecraft/world/item/crafting/Recipe;ILnet/minecraft/world/entity/player/StackedContents$Output;)I",
			at = @At("RETURN"), cancellable = true)
	private void hellcraft$biggestWithWorn(Recipe<?> recipe, int maxSize, StackedContents.Output<Holder<Item>> output, CallbackInfoReturnable<Integer> cir) {
		if (cir.getReturnValueI() == 0 && WornTools.welcome(recipe.placementInfo().ingredients())) {
			cir.setReturnValue(hellcraft$everything.tryPickAll(recipe.placementInfo().ingredients(), maxSize, output));
		}
	}

	@Inject(method = "clear", at = @At("HEAD"))
	private void hellcraft$clearWorn(CallbackInfo ci) {
		hellcraft$everything.clear();
	}
}
