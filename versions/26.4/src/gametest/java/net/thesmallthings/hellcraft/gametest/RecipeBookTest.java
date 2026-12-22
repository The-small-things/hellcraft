package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import java.util.ArrayList;
import java.util.List;

/**
 * The recipe book beside a crafting table knows a soul has what a hell weapon or a piece of blood armour takes when its tool is
 * worn, enchanted or renamed, and lays the recipe out with it (recipe_book_worn), the plainest tool first. Vanilla's own recipes
 * still leave such tools alone.
 */
public class RecipeBookTest implements FabricClientGameTest {
	private static final String[][] RECIPES = {
			{"bloodletter", "minecraft:iron_sword"}, {"reaper_of_minos", "minecraft:diamond_hoe"}, {"tithe_axe", "minecraft:diamond_axe"},
			{"blood_pickaxe", "minecraft:diamond_pickaxe"}, {"blood_chestplate", "minecraft:diamond_chestplate"}};
	private static final String[][] STATES = {{"new", ""}, {"worn", "[damage=20]"}, {"enchanted", "[enchantments={\"minecraft:unbreaking\":1}]"},
			{"renamed", "[custom_name=\"Old Faithful\"]"}};

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			run(world, "gamemode survival Player0");
			run(world, "difficulty peaceful");
			run(world, "recipe give Player0 *");
			run(world, "execute at Player0 run setblock ~ ~2 ~ minecraft:crafting_table");
			context.waitTicks(10);
			List<String> wrong = new ArrayList<>();
			for (String[] recipe : RECIPES) {
				for (String[] state : STATES) {
					stock(world, recipe[1] + state[1]);
					check(context, world, "hellcraft:" + recipe[0], state[0], true, wrong);
				}
			}
			// nothing to make it from: still not craftable
			stock(world, "minecraft:stick");
			check(context, world, "hellcraft:bloodletter", "missing", false, wrong);
			// a vanilla recipe leaves a worn tool alone, as ever
			stock(world, "minecraft:bow[damage=20]");
			run(world, "give Player0 minecraft:cobblestone 7");
			run(world, "give Player0 minecraft:redstone 1");
			check(context, world, "minecraft:dispenser", "worn bow", false, wrong);

			// a new sword goes before a worn one, and a worn one before an enchanted one
			stock(world, "minecraft:iron_sword[enchantments={\"minecraft:sharpness\":5}]");
			run(world, "give Player0 minecraft:iron_sword[damage=20]");
			check(context, world, "hellcraft:bloodletter", "worn before enchanted", true, wrong);
			expectLeft(world, true, false, wrong);
			run(world, "clear Player0");
			stock(world, "minecraft:iron_sword[damage=20]");
			run(world, "give Player0 minecraft:iron_sword");
			check(context, world, "hellcraft:bloodletter", "new before worn", true, wrong);
			expectLeft(world, false, true, wrong);

			// what the player sees: the book set to show only what can be made
			stock(world, "minecraft:iron_sword[damage=20]");
			context.runOnClient(client -> {
				client.player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, true);
				client.player.getRecipeBook().setFiltering(RecipeBookType.CRAFTING, true);
			});
			open(context, world);
			context.takeScreenshot("recipe_book_worn");
			context.runOnClient(client -> client.player.closeContainer());
			if (!wrong.isEmpty()) {
				throw new AssertionError("the recipe book is wrong about: " + String.join("; ", wrong));
			}
		}
	}

	/** An inventory of just this tool and plenty of hearts and fragments. */
	private static void stock(TestSingleplayerContext world, String tool) {
		run(world, "clear Player0");
		run(world, "give Player0 " + tool);
		run(world, "give Player0 hellcraft:blood_heart 4");
		run(world, "give Player0 hellcraft:blood_fragment 16");
	}

	private static void open(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(s -> {
			ServerPlayer p = player(s);
			BlockPos table = p.blockPosition().above(2);
			p.openMenu(new SimpleMenuProvider((id, inventory, who) -> new CraftingMenu(id, inventory, ContainerLevelAccess.create(p.level(), table)),
					Component.literal("Crafting")));
		});
		context.waitTicks(5);
	}

	/** Asks the client's book whether the recipe can be made, then clicks it and looks at what the server laid out. */
	private static void check(ClientGameTestContext context, TestSingleplayerContext world, String result, String state, boolean expected, List<String> wrong) {
		open(context, world);
		boolean shown = context.computeOnClient(client -> {
			StackedItemContents contents = new StackedItemContents();
			client.player.getInventory().fillStackedContents(contents);
			for (RecipeCollection collection : client.player.getRecipeBook().getCollections()) {
				for (RecipeDisplayEntry entry : collection.getRecipes()) {
					if (entry.display() instanceof ShapedCraftingRecipeDisplay && entry.resultItems(SlotDisplayContext.fromLevel(client.level)).stream().anyMatch(i -> i.typeHolder().getRegisteredName().equals(result))) {
						client.gameMode.handlePlaceRecipe(client.player.containerMenu.containerId, entry.id(), false);
						return entry.canCraft(contents);
					}
				}
			}
			throw new AssertionError(result + " is not in the recipe book");
		});
		context.waitTicks(5);
		String made = world.getServer().computeOnServer(s -> ((CraftingMenu) player(s).containerMenu).getResultSlot().getItem().typeHolder().getRegisteredName());
		System.out.println("RECIPEBOOKTEST " + result + ", " + state + ": shown " + shown + ", laid out " + made);
		if (shown != expected || made.equals(result) != expected) {
			wrong.add(result + " (" + state + "): shown " + shown + ", laid out " + made);
		}
		if (!state.contains("before")) {
			context.runOnClient(client -> client.player.closeContainer());
			context.waitTicks(2);
		}
	}

	/** Which sword the recipe left in the inventory. */
	private static void expectLeft(TestSingleplayerContext world, boolean enchanted, boolean damaged, List<String> wrong) {
		String left = world.getServer().computeOnServer(s -> {
			for (ItemStack stack : player(s).getInventory().getNonEquipmentItems()) {
				if (stack.typeHolder().getRegisteredName().equals("minecraft:iron_sword")) {
					return "enchanted " + stack.isEnchanted() + ", damaged " + stack.isDamaged();
				}
			}
			return "none";
		});
		if (!left.equals("enchanted " + enchanted + ", damaged " + damaged)) {
			wrong.add("the wrong sword was used; left: " + left);
		}
		world.getServer().runOnServer(s -> player(s).closeContainer());
	}

	private static void run(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayerByName("Player0");
	}
}
