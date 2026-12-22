package net.thesmallthings.hellcraft.blood;

import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.sound.HellSounds;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Hellcraft's own items. Their look comes from assets/hellcraft/items/&lt;id&gt;.json (tools/gen_models.py);
 * what they do when used is in {@link BloodEvents} and {@link BloodItems}.
 */
public final class HellItems {
	private HellItems() {
	}

	public static final Item BLOOD_HEART = register("blood_heart", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Blood Heart").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD))
			.component(DataComponents.LORE, lore(
					line("A heart you can carry, trade or spend.", ChatFormatting.GRAY),
					line("Right-click to gain a heart.", ChatFormatting.RED),
					line("Blood Altars spend them to revive, ward and more.", ChatFormatting.DARK_GRAY)))
			.rarity(Rarity.EPIC));
	/** Its lore names the number of fragments a heart takes, which is a setting: see {@link BloodItems#fragment}. */
	public static final Item BLOOD_FRAGMENT = register("blood_fragment", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Blood Fragment").withStyle(ChatFormatting.RED))
			.component(DataComponents.LORE, BloodItems.fragmentLore())
			.rarity(Rarity.UNCOMMON));
	public static final Item LUCIFERS_BANE = register("lucifers_bane", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Lucifer's Bane").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
			.component(DataComponents.LORE, lore(
					Component.literal("Lucifer's reward.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(true)),
					line("Right-click: your max hearts go up by 1, for good.", ChatFormatting.GOLD),
					line("Can be traded. Use as many as you like.", ChatFormatting.DARK_GRAY)))
			.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
			.rarity(Rarity.EPIC));
	public static final Item VIGIL_CANDLE = register("vigil_candle", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Vigil Candle").withStyle(ChatFormatting.AQUA))
			.component(DataComponents.LORE, lore(
					line("Right-click to light it where you stand.", ChatFormatting.GRAY),
					line("Next time you die, you respawn there (once).", ChatFormatting.GRAY)))
			.rarity(Rarity.UNCOMMON));
	public static final Item SOUL_ANCHOR = register("soul_anchor", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Soul Anchor").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
			.component(DataComponents.LORE, lore(
					line("Keep it in your inventory. If you die, you", ChatFormatting.GRAY),
					line("come back where you died, and it breaks.", ChatFormatting.GRAY)))
			.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
			.rarity(Rarity.RARE));
	/** The Blood Vial (3.7): three fragments in a bottle (blood_vial.json); drunk, it heals about five hearts over three seconds. */
	public static final Item BLOOD_VIAL = register("blood_vial", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Blood Vial").withStyle(ChatFormatting.RED))
			.component(DataComponents.LORE, lore(
					line("Right-click to drink: heals about 5 hearts", ChatFormatting.GRAY),
					line("over 3 seconds. Then 30 s until the next.", ChatFormatting.GRAY),
					line("A glass bottle and 3 Blood Fragments make one.", ChatFormatting.DARK_GRAY)))
			.stacksTo(16)
			.rarity(Rarity.UNCOMMON));
	/** The Warding Censer: held, it keeps lesser monsters off (Censer). */
	public static final Item WARDING_CENSER = register("warding_censer", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Warding Censer").withStyle(ChatFormatting.AQUA))
			.component(DataComponents.LORE, lore(
					line("Hold it in either hand: thieves and other", ChatFormatting.GRAY),
					line("lesser monsters keep away from you.", ChatFormatting.GRAY),
					line("Strike one and it comes for you all the same.", ChatFormatting.GOLD),
					line("Bosses and champions ignore it.", ChatFormatting.GOLD),
					line("Burns only while it keeps something off.", ChatFormatting.DARK_GRAY),
					line("Mend it with Blood Fragments at an anvil.", ChatFormatting.DARK_GRAY)))
			.durability(Censer.SECONDS)
			.repairable(BLOOD_FRAGMENT)
			.rarity(Rarity.UNCOMMON));
	/** The Pilgrimage's reward: given to whoever walks from the Gate of Hell to Purgatory without dying (Pilgrimage). */
	public static final Item PILGRIM_SHELL = register("pilgrim_shell", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Pilgrim's Shell").withStyle(ChatFormatting.GOLD))
			.component(DataComponents.LORE, lore(
					Component.literal("The pilgrim's scallop.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(true)),
					line("Given for walking from the Gate of Hell", ChatFormatting.GOLD),
					line("to Purgatory without dying once.", ChatFormatting.GOLD)))
			.stacksTo(1)
			.rarity(Rarity.EPIC));

	/** The Keys of Peter: one set on the server, from the angel at Purgatory's gate (KeysOfPeter). */
	public static final Item KEYS_OF_PETER = register("keys_of_peter", props -> new Item(props) {
		// never inside a bundle or a shulker box (and mixin/SlotMixin keeps them out of every chest and furnace)
		@Override
		public boolean canFitInsideContainerItems() {
			return false;
		}
	}, new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("The Keys of Peter").withStyle(ChatFormatting.GOLD))
			.component(DataComponents.LORE, lore(
					Component.literal("One of gold and one of silver.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(true)),
					line("There is only one set on the server.", ChatFormatting.GOLD),
					line("While you carry them: 2 more hearts, and a", ChatFormatting.YELLOW),
					line("Blood Altar takes you to any Virgil's Rest.", ChatFormatting.YELLOW),
					line("They can't be put away, and everyone is told", ChatFormatting.GRAY),
					line("who carries them. Die, and they fall.", ChatFormatting.GRAY)))
			.stacksTo(1)
			.fireResistant()
			.rarity(Rarity.EPIC));

	/** Ariadne's Thread: found at the heart of the Minotaur's Labyrinth (world/Labyrinth). */
	public static final Item ARIADNES_THREAD = register("ariadnes_thread", new Item.Properties()
			.component(DataComponents.ITEM_NAME, Component.literal("Ariadne's Thread").withStyle(ChatFormatting.RED))
			.component(DataComponents.LORE, lore(
					Component.literal("It led Theseus out of the Labyrinth.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(true)),
					line("Carry it into the Minotaur's fight: his charges", ChatFormatting.RED),
					line("end with him stunned against the wall, and", ChatFormatting.RED),
					line("your blows hit him harder. Used up when he falls.", ChatFormatting.RED)))
			.stacksTo(1)
			.rarity(Rarity.RARE));

	// ------------------------------------------------------------------ blood gear (real items since 3.0)

	/** Blood armour: diamond's protection, its own look (equipment asset hellcraft:blood). */
	public static final ArmorMaterial BLOOD_ARMOUR = new ArmorMaterial(33, defense(3, 6, 8, 3, 11), 10, HellSounds.ARMOUR_BLOOD, 2.0f, 0.0f,
			ItemTags.REPAIRS_DIAMOND_ARMOR, BloodArmour.ASSET);
	/** Infernal blood armour (the Hellforge): netherite's. */
	public static final ArmorMaterial INFERNAL_ARMOUR = new ArmorMaterial(37, defense(3, 6, 8, 3, 19), 15, HellSounds.ARMOUR_INFERNAL, 3.0f, 0.1f,
			ItemTags.REPAIRS_NETHERITE_ARMOR, BloodArmour.INFERNAL_ASSET);

	/** The Halo: worn as a helmet, a gold circlet (equipment asset hellcraft:halo); gold's protection. */
	public static final ArmorMaterial HALO_MATERIAL = new ArmorMaterial(7, defense(1, 3, 5, 2, 7), 25, HellSounds.ARMOUR_HALO, 0.0f, 0.0f,
			ItemTags.REPAIRS_GOLD_ARMOR, ResourceKey.create(EquipmentAssets.ROOT_ID, HellcraftMod.id("halo")));

	private static final Map<BloodArmour.Piece, Item> ARMOUR = new EnumMap<>(BloodArmour.Piece.class);
	private static final Map<BloodArmour.Piece, Item> INFERNAL_ARMOUR_ITEMS = new EnumMap<>(BloodArmour.Piece.class);
	private static final Map<HellWeapons.Weapon, Item> WEAPONS = new EnumMap<>(HellWeapons.Weapon.class);
	private static final Map<HellWeapons.Weapon, Item> INFERNAL_WEAPONS = new EnumMap<>(HellWeapons.Weapon.class);
	private static final Map<Relics.Relic, Item> RELICS = new EnumMap<>(Relics.Relic.class);

	static {
		for (BloodArmour.Piece piece : BloodArmour.Piece.values()) {
			ARMOUR.put(piece, register(piece.id, new Item.Properties().humanoidArmor(BLOOD_ARMOUR, piece.type)
					.component(DataComponents.LORE, BloodArmour.lore(false)).rarity(Rarity.EPIC)));
			INFERNAL_ARMOUR_ITEMS.put(piece, register("infernal_" + piece.id, new Item.Properties().humanoidArmor(INFERNAL_ARMOUR, piece.type)
					.component(DataComponents.LORE, BloodArmour.lore(true)).rarity(Rarity.EPIC).fireResistant()));
		}
		for (HellWeapons.Weapon weapon : HellWeapons.Weapon.values()) {
			WEAPONS.put(weapon, register(weapon.id, weaponProperties(weapon, false)));
			INFERNAL_WEAPONS.put(weapon, register("infernal_" + weapon.id, weaponProperties(weapon, true).fireResistant()));
		}
		for (Relics.Relic relic : Relics.Relic.values()) {
			RELICS.put(relic, register(relic.id, relicProperties(relic)));
		}
	}

	/** Paradiso's relics (real items since 3.0): what they do is in {@link Relics}. */
	private static Item.Properties relicProperties(Relics.Relic relic) {
		Item.Properties props = switch (relic) {
			case HALO -> new Item.Properties().humanoidArmor(HALO_MATERIAL, ArmorType.HELMET)
					.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			// elytra that never wear out, with their own wings (equipment asset hellcraft:seraph_wings)
			case SERAPH_WINGS -> new Item.Properties().component(DataComponents.GLIDER, Unit.INSTANCE)
					.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST).setEquipSound(HellSounds.ARMOUR_WINGS)
							.setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, HellcraftMod.id("seraph_wings"))).setDamageOnHurt(false).build());
			case BEATRICES_ROSE -> new Item.Properties();
		};
		if (relic != Relics.Relic.BEATRICES_ROSE) {
			props.component(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		}
		return props.stacksTo(1).component(DataComponents.ITEM_NAME, Relics.name(relic)).component(DataComponents.LORE, Relics.lore(relic))
				.rarity(Rarity.EPIC);
	}

	private static Item.Properties weaponProperties(HellWeapons.Weapon weapon, boolean infernal) {
		ToolMaterial diamond = infernal ? ToolMaterial.NETHERITE : ToolMaterial.DIAMOND;
		Item.Properties props = switch (weapon) {
			case BLOODLETTER -> new Item.Properties().sword(infernal ? ToolMaterial.NETHERITE : ToolMaterial.IRON, 3.0f, -2.4f);
			// a scythe, not a garden tool: heavy and slow
			case REAPER -> new Item.Properties().hoe(diamond, 4.0f, -3.0f);
			case TITHE_AXE -> new Item.Properties().axe(diamond, 5.0f, -3.0f);
			case BLOOD_PICKAXE -> new Item.Properties().pickaxe(diamond, 1.0f, -2.8f);
		};
		return props.component(DataComponents.LORE, HellWeapons.lore(weapon, infernal)).rarity(infernal ? Rarity.EPIC : weapon.rarity);
	}

	private static Map<ArmorType, Integer> defense(int boots, int legs, int chest, int helm, int body) {
		Map<ArmorType, Integer> map = new EnumMap<>(ArmorType.class);
		map.put(ArmorType.BOOTS, boots);
		map.put(ArmorType.LEGGINGS, legs);
		map.put(ArmorType.CHESTPLATE, chest);
		map.put(ArmorType.HELMET, helm);
		map.put(ArmorType.BODY, body);
		return map;
	}

	public static Item armour(BloodArmour.Piece piece, boolean infernal) {
		return (infernal ? INFERNAL_ARMOUR_ITEMS : ARMOUR).get(piece);
	}

	public static Item weapon(HellWeapons.Weapon weapon, boolean infernal) {
		return (infernal ? INFERNAL_WEAPONS : WEAPONS).get(weapon);
	}

	public static Item relic(Relics.Relic relic) {
		return RELICS.get(relic);
	}

	/** The relic this item is, if it's one. */
	@Nullable
	static Relics.Relic relicOf(Item item) {
		for (Map.Entry<Relics.Relic, Item> e : RELICS.entrySet()) {
			if (e.getValue() == item) {
				return e.getKey();
			}
		}
		return null;
	}

	/** The piece this item is, if it's blood armour (either form). */
	@Nullable
	static BloodArmour.Piece pieceOf(Item item) {
		for (BloodArmour.Piece piece : BloodArmour.Piece.values()) {
			if (ARMOUR.get(piece) == item || INFERNAL_ARMOUR_ITEMS.get(piece) == item) {
				return piece;
			}
		}
		return null;
	}

	/** The weapon this item is, if it's a hell weapon (either form). */
	@Nullable
	static HellWeapons.Weapon weaponOf(Item item) {
		for (HellWeapons.Weapon weapon : HellWeapons.Weapon.values()) {
			if (WEAPONS.get(weapon) == item || INFERNAL_WEAPONS.get(weapon) == item) {
				return weapon;
			}
		}
		return null;
	}

	/** Whether this item is the infernal form of a piece of blood gear. */
	static boolean infernalItem(Item item) {
		return INFERNAL_ARMOUR_ITEMS.containsValue(item) || INFERNAL_WEAPONS.containsValue(item);
	}

	/** Loads this class, registering the items, and adds the Hellcraft tab to the creative inventory. */
	public static void register() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, HellcraftMod.id("hellcraft"), FabricCreativeModeTab.builder()
				.title(Component.literal("Hellcraft"))
				.icon(() -> new ItemStack(BLOOD_HEART))
				.displayItems((parameters, tab) -> {
					java.util.Set<Item> shown = new java.util.HashSet<>();
					java.util.function.Consumer<ItemStack> output = stack -> {
						shown.add(stack.getItem());
						tab.accept(stack);
					};
					output.accept(BloodItems.heart(1));
					output.accept(BloodItems.fragment(1));
					output.accept(new ItemStack(BLOOD_VIAL));
					output.accept(new ItemStack(WARDING_CENSER));
					output.accept(new ItemStack(BLOOD_ORE));
					output.accept(new ItemStack(DEEPSLATE_BLOOD_ORE));
					output.accept(new ItemStack(HOARDED_GOLD));
					output.accept(new ItemStack(HOARDED_RAW_GOLD));
					output.accept(new ItemStack(VIGIL_BRAZIER));
					output.accept(new ItemStack(BRIMSTONE_VENT));
					output.accept(new ItemStack(SNARE));
					output.accept(new ItemStack(THORNS));
					output.accept(new ItemStack(JUDGEMENT_BELL));
					output.accept(new ItemStack(VULCAN_ANVIL));
					output.accept(new ItemStack(SLAG_CRUST));
					output.accept(BloodItems.bane(1));
					output.accept(BloodItems.vigil(1));
					output.accept(BloodItems.anchor(1));
					output.accept(new ItemStack(PILGRIM_SHELL));
					output.accept(new ItemStack(ARIADNES_THREAD));
					output.accept(new ItemStack(KEYS_OF_PETER));
					for (HellWeapons.Weapon weapon : HellWeapons.Weapon.values()) {
						output.accept(new ItemStack(weapon(weapon, false)));
					}
					for (BloodArmour.Piece piece : BloodArmour.Piece.values()) {
						output.accept(new ItemStack(armour(piece, false)));
					}
					for (HellWeapons.Weapon weapon : HellWeapons.Weapon.values()) {
						output.accept(new ItemStack(weapon(weapon, true)));
					}
					for (BloodArmour.Piece piece : BloodArmour.Piece.values()) {
						output.accept(new ItemStack(armour(piece, true)));
					}
					for (Relics.Relic relic : Relics.Relic.values()) {
						output.accept(new ItemStack(relic(relic)));
					}
					// the creatures' spawn eggs (registered after the entities, so read when the tab is filled)
					net.thesmallthings.hellcraft.entity.SpawnEggs.EGGS.values().forEach(egg -> output.accept(new ItemStack(egg)));
					// and anything of ours not named above, so a new item is never missing from the menu
					for (Item item : BuiltInRegistries.ITEM) {
						if (!shown.contains(item) && BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(HellcraftMod.MOD_ID)) {
							output.accept(new ItemStack(item));
						}
					}
				})
				.build());
	}

	/** Blood Ore as blocks to carry (Silk Touch), named in the lang file (gen_models.py). */
	public static final Item BLOOD_ORE = blockItem("blood_ore", HellBlocks.BLOOD_ORE);
	public static final Item DEEPSLATE_BLOOD_ORE = blockItem("deepslate_blood_ore", HellBlocks.DEEPSLATE_BLOOD_ORE);

	/** Greed's cursed hoard as blocks to carry (Silk Touch): they look like gold, they are worth a nugget. */
	public static final Item HOARDED_GOLD = blockItem("hoarded_gold", HellBlocks.HOARDED_GOLD);
	public static final Item HOARDED_RAW_GOLD = blockItem("hoarded_raw_gold", HellBlocks.HOARDED_RAW_GOLD);

	/** The 3.7 blocks with uses (block/BlockUses): what each does is on the item. */
	public static final Item VIGIL_BRAZIER = blockItem("vigil_brazier", HellBlocks.VIGIL_BRAZIER, new Item.Properties().component(DataComponents.LORE, lore(
			line("Feed it Blood Fragments (right-click): each burns", ChatFormatting.GRAY),
			line("20 minutes, up to four at once.", ChatFormatting.GRAY),
			line("While it burns, no monster appears within 24 blocks.", ChatFormatting.GOLD))));
	public static final Item BRIMSTONE_VENT = blockItem("brimstone_vent", HellBlocks.BRIMSTONE_VENT, new Item.Properties().component(DataComponents.LORE, lore(
			line("Step on it to be thrown about 9 blocks up,", ChatFormatting.GRAY),
			line("with Slow Falling to land softly.", ChatFormatting.GRAY),
			line("Sneak to stand on it.", ChatFormatting.GOLD))));
	public static final Item SNARE = blockItem("snare", HellBlocks.SNARE, new Item.Properties().component(DataComponents.LORE, lore(
			line("A trap laid flat on the ground. Whoever walks", ChatFormatting.GRAY),
			line("in without sneaking can barely move for 3 s", ChatFormatting.GRAY),
			line("and glows through walls. Spent once sprung.", ChatFormatting.GOLD))));
	public static final Item JUDGEMENT_BELL = blockItem("judgement_bell", HellBlocks.JUDGEMENT_BELL, new Item.Properties().component(DataComponents.LORE, lore(
			line("Ring it (right-click): everything invisible", ChatFormatting.GRAY),
			line("within 32 blocks glows for 10 s.", ChatFormatting.GRAY),
			line("Rings once every 30 s.", ChatFormatting.GOLD))));

	/** The Wood of the Suicides' thorns, carried (they drop themselves): plant them as a trap. */
	public static final Item THORNS = blockItem("thorns", HellBlocks.THORNS, new Item.Properties().component(DataComponents.LORE, lore(
			line("From the Wood of the Suicides. Slows anything", ChatFormatting.GRAY),
			line("inside, and tears a player who walks through", ChatFormatting.GRAY),
			line("without sneaking. Plant it on firm ground.", ChatFormatting.GOLD))));

	/** The two blocks found only in the Forge of Dis: they drop nothing, so these come from the creative menu alone. */
	public static final Item VULCAN_ANVIL = blockItem("vulcan_anvil", HellBlocks.VULCAN_ANVIL, new Item.Properties().component(DataComponents.LORE, lore(
			line("Right-click it to forge blood armour infernal,", ChatFormatting.GRAY),
			line("trim it or mend it.", ChatFormatting.GRAY),
			line("Only a player in creative can break it.", ChatFormatting.GOLD))));
	public static final Item SLAG_CRUST = blockItem("slag_crust", HellBlocks.SLAG_CRUST, new Item.Properties().component(DataComponents.LORE, lore(
			line("Stand on it and it cracks, then melts under you.", ChatFormatting.GRAY),
			line("It hardens again after half a minute.", ChatFormatting.GRAY))));

	private static Item blockItem(String name, Block block) {
		return blockItem(name, block, new Item.Properties());
	}

	private static Item blockItem(String name, Block block, Item.Properties properties) {
		Item item = register(name, p -> new BlockItem(block, p), properties);
		// as vanilla's own block items do, so the block knows its item (pick block, drops)
		((BlockItem) item).registerBlocks(Item.BY_BLOCK, item);
		return item;
	}

	private static Item register(String name, Item.Properties properties) {
		return register(name, Item::new, properties);
	}

	private static Item register(String name, java.util.function.Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, HellcraftMod.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	private static Component line(String text, ChatFormatting colour) {
		return Component.literal(text).withStyle(s -> s.withColor(colour).withItalic(false));
	}

	private static ItemLore lore(Component... lines) {
		return new ItemLore(List.of(lines));
	}
}
