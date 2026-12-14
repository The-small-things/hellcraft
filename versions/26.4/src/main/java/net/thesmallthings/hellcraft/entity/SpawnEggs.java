package net.thesmallthings.hellcraft.entity;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Spawn eggs for Hellcraft's creatures that live on their own: the monsters of the circles and the Cyclops of the quarries.
 * The guardians, Lucifer and Vulcan are left out (a body without its fight would only stand there; /hellcraft goto arena takes
 * you to one), and so are the souls that only make sense where the mod puts them (the damned, the Shades, the angels,
 * Malacoda). Their art and names come from tools/gen_textures.py and tools/gen_models.py ({@code SPAWN_EGGS}: keep the list
 * in step). They go in the Hellcraft tab and in vanilla's Spawn Eggs tab.
 */
public final class SpawnEggs {
	private SpawnEggs() {
	}

	/** Each egg by its creature's id, in the creative tabs' order. */
	public static final Map<String, Item> EGGS = new LinkedHashMap<>();

	/** Registers the eggs; after HellEntities. */
	public static void register() {
		egg("hoarder", HellEntities.HOARDER);
		egg("lovers", HellEntities.LOVERS);
		egg("glutton", HellEntities.GLUTTON);
		egg("wrathful", HellEntities.WRATHFUL);
		egg("harpy", HellEntities.HARPY);
		egg("centaur", HellEntities.CENTAUR);
		egg("heretic", HellEntities.HERETIC);
		egg("mimic", HellEntities.MIMIC);
		egg("thief", HellEntities.THIEF);
		egg("malebranche", HellEntities.MALEBRANCHE);
		egg("cyclops", HellEntities.CYCLOPS);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> EGGS.values().forEach(egg -> output.accept(egg)));
		// (the smoke test looks for this line)
		HellcraftMod.LOGGER.info("Spawn eggs: {} creatures", EGGS.size());
	}

	private static void egg(String id, EntityType<? extends Mob> type) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, HellcraftMod.id(id + "_spawn_egg"));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, new SpawnEggItem(new Item.Properties().spawns(type).setId(key)));
		EGGS.put(id, item);
	}
}
