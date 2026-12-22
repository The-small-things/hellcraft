package net.thesmallthings.hellcraft.blood;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Worn, enchanted and renamed tools in the recipe book. Vanilla's book acts as if a player didn't have them (so nobody crafts a good
 * tool away by accident), but a hell weapon is forged from the sword or axe a soul has been fighting with, and the crafting table
 * takes it all the same. For recipes that ask for Blood Fragments or Hearts the book counts them too, and
 * lays out the plainest one: new, then worn, then enchanted or renamed. Used by the mixins StackedItemContentsMixin (both sides) and
 * ServerPlaceRecipeMixin; RecipeBookTest checks it.
 */
public final class WornTools {
	private WornTools() {
	}

	/** Whether a recipe with these ingredients is one of Hellcraft's: it takes Blood Fragments or Hearts. */
	public static boolean welcome(List<? extends StackedContents.IngredientInfo<Holder<Item>>> ingredients) {
		return ingredients.stream().anyMatch(i -> i.acceptsItem(HellItems.BLOOD_FRAGMENT.builtInRegistryHolder())
				|| i.acceptsItem(HellItems.BLOOD_HEART.builtInRegistryHolder()));
	}

	/** The slot of the plainest of these items that vanilla's book passed over, or -1. */
	public static int find(Inventory inventory, Holder<Item> item, ItemStack existing) {
		int enchanted = -1;
		List<ItemStack> items = inventory.getNonEquipmentItems();
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			if (stack.isEmpty() || !stack.is(item) || !existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) {
				continue;
			}
			if (!stack.isEnchanted() && !stack.has(DataComponents.CUSTOM_NAME)) {
				return i;
			}
			if (enchanted == -1) {
				enchanted = i;
			}
		}
		return enchanted;
	}
}
