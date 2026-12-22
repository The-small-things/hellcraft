package net.thesmallthings.hellcraft.guest;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.block.SlagCrustBlock;
import net.thesmallthings.hellcraft.block.VigilBrazierBlock;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * What a guest ({@link Guests}) sees in place of each of Hellcraft's blocks, items and sounds (creatures: {@link GuestEntities}).
 * Everything the mod registers must have one: {@link #check} fails when something doesn't, so add new blocks here. Items
 * without an entry of their own become paper with their real name and lore; sounds are picked by the words in
 * their names.
 *
 * Vanilla's own entries keep the numbers they have in a plain game, because every mod registers after them; so only the
 * mod's own numbers need changing.
 *
 * The mixins reach this class while the game's own blocks and items are still being made, so it may hold none in a static field.
 */
public final class StandIns {
	private StandIns() {
	}

	/** The crimson of blood armour, on leather. */
	private static final int BLOOD = 0x8A0A12;

	@Nullable
	private static volatile Tables tables;

	private record Tables(Map<BlockState, BlockState> states, Map<Block, Block> blocks, Map<Item, Item> items,
						Map<Identifier, SoundEvent> sounds, int vanillaStates) {
	}

	private static Tables tables() {
		Tables t = tables;
		if (t == null) {
			synchronized (StandIns.class) {
				t = tables;
				if (t == null) {
					tables = t = build();
				}
			}
		}
		return t;
	}

	static boolean ours(@Nullable Identifier id) {
		return id != null && id.getNamespace().equals(HellcraftMod.MOD_ID);
	}

	private static Tables build() {
		Map<BlockState, BlockState> states = new IdentityHashMap<>();
		Map<Block, Block> blocks = new IdentityHashMap<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			if (ours(BuiltInRegistries.BLOCK.getKey(block))) {
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					states.put(state, pick(state));
				}
				blocks.put(block, pick(block.defaultBlockState()).getBlock());
			}
		}
		Map<Item, Item> items = new IdentityHashMap<>();
		for (Item item : BuiltInRegistries.ITEM) {
			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			if (ours(id)) {
				items.put(item, pick(item, id.getPath()));
			}
		}
		Map<Identifier, SoundEvent> sounds = new HashMap<>();
		for (SoundEvent sound : BuiltInRegistries.SOUND_EVENT) {
			Identifier id = BuiltInRegistries.SOUND_EVENT.getKey(sound);
			if (ours(id)) {
				sounds.put(id, pickSound(id.getPath()));
			}
		}
		int vanillaStates = 0;
		for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
			if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft")) {
				vanillaStates++;
			}
		}
		return new Tables(states, blocks, items, sounds, vanillaStates);
	}

	// ------------------------------------------------------------------ blocks

	/** The look-alike, with the same solidity wherever vanilla has one (a guest's own game works out where they can walk). */
	private static BlockState pick(BlockState state) {
		Block block = state.getBlock();
		if (block == HellBlocks.THORNS) {
			return Blocks.DEAD_BUSH.defaultBlockState();
		} else if (block == HellBlocks.SLAG_CRUST) {
			int stage = state.getValue(SlagCrustBlock.STAGE);
			return (stage == SlagCrustBlock.MOLTEN ? Blocks.LAVA : stage > 0 ? Blocks.MAGMA_BLOCK : Blocks.BASALT).defaultBlockState();
		} else if (block == HellBlocks.BRIMSTONE_VENT) {
			return Blocks.MAGMA_BLOCK.defaultBlockState();
		} else if (block == HellBlocks.BLOOD_ORE) {
			return Blocks.REDSTONE_ORE.defaultBlockState();
		} else if (block == HellBlocks.DEEPSLATE_BLOOD_ORE) {
			return Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState();
		} else if (block == HellBlocks.VIGIL_BRAZIER) {
			return Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, state.getValue(VigilBrazierBlock.LIT));
		} else if (block == HellBlocks.SNARE) {
			return Blocks.CARPET.red().defaultBlockState();
		} else if (block == HellBlocks.JUDGEMENT_BELL) {
			return Blocks.BELL.defaultBlockState();
		} else if (block == HellBlocks.VULCAN_ANVIL) {
			return Blocks.ANVIL.defaultBlockState();
		} else if (block == HellBlocks.HOARDED_GOLD) {
			return Blocks.GOLD_BLOCK.defaultBlockState();
		} else if (block == HellBlocks.HOARDED_RAW_GOLD) {
			return Blocks.RAW_GOLD_BLOCK.defaultBlockState();
		}
		// none chosen (check() says so): plain stone keeps a guest in the game all the same
		return Blocks.STONE.defaultBlockState();
	}

	/** While writing for a guest: the state to write. */
	public static BlockState state(BlockState state) {
		if (!Guests.writing()) {
			return state;
		}
		return tables().states.getOrDefault(state, state);
	}

	/** While writing for a guest: a block state's number, for the few packets that carry the number alone. */
	public static int stateNumber(int id) {
		if (!Guests.writing()) {
			return id;
		}
		BlockState state = Block.BLOCK_STATE_REGISTRY.byId(id);
		return state == null ? id : Block.BLOCK_STATE_REGISTRY.getId(state(state));
	}

	/** How many bits a plain game gives a block state in a chunk section too varied for a palette of its own. */
	public static int vanillaStateBits() {
		return net.minecraft.util.Mth.ceillog2(tables().vanillaStates);
	}

	// ------------------------------------------------------------------ items

	private static Item pick(Item item, String path) {
		if (item instanceof SpawnEggItem) {
			return Items.ZOMBIE_SPAWN_EGG;
		}
		if (item instanceof BlockItem block) {
			Item look = pick(block.getBlock().defaultBlockState()).getBlock().asItem();
			return look == Items.AIR ? Items.PAPER : look;
		}
		boolean infernal = path.startsWith("infernal_");
		return switch (infernal ? path.substring("infernal_".length()) : path) {
			case "blood_heart", "lucifers_bane" -> Items.NETHER_STAR;
			case "blood_fragment" -> Items.REDSTONE;
			case "vigil_candle" -> Items.DYED_CANDLE.red();
			case "soul_anchor" -> Items.RECOVERY_COMPASS;
			case "blood_vial" -> Items.HONEY_BOTTLE;
			case "pilgrim_shell" -> Items.NAUTILUS_SHELL;
			case "keys_of_peter" -> Items.TRIAL_KEY;
			case "ariadnes_thread" -> Items.STRING;
			case "halo" -> Items.GOLDEN_HELMET;
			case "seraph_wings" -> Items.ELYTRA;
			case "beatrices_rose" -> Items.POPPY;
			case "bloodletter" -> infernal ? Items.NETHERITE_SWORD : Items.IRON_SWORD;
			case "reaper_of_minos" -> infernal ? Items.NETHERITE_HOE : Items.DIAMOND_HOE;
			case "tithe_axe" -> infernal ? Items.NETHERITE_AXE : Items.DIAMOND_AXE;
			case "blood_pickaxe" -> infernal ? Items.NETHERITE_PICKAXE : Items.DIAMOND_PICKAXE;
			case "blood_helmet" -> infernal ? Items.NETHERITE_HELMET : Items.LEATHER_HELMET;
			case "blood_chestplate" -> infernal ? Items.NETHERITE_CHESTPLATE : Items.LEATHER_CHESTPLATE;
			case "blood_leggings" -> infernal ? Items.NETHERITE_LEGGINGS : Items.LEATHER_LEGGINGS;
			case "blood_boots" -> infernal ? Items.NETHERITE_BOOTS : Items.LEATHER_BOOTS;
			default -> Items.PAPER;
		};
	}

	/**
	 * While writing for a guest: the stack to write. A stand-in carries everything the real item has (name, lore, damage,
	 * durability, what it does as a tool or armour) except how it looks in the hand and when worn.
	 */
	public static ItemStack stack(ItemStack stack) {
		if (stack.isEmpty() || !Guests.writing()) {
			return stack;
		}
		Item look = tables().items.get(stack.getItem());
		Identifier model = stack.get(DataComponents.ITEM_MODEL);
		if (look == null) {
			if (!ours(model)) {
				return stack;
			}
			// a vanilla item wearing one of our models (gear from before 3.0, boss displays)
			ItemStack out = stack.copy();
			out.set(DataComponents.ITEM_MODEL, stack.getItem().components().get(DataComponents.ITEM_MODEL));
			return out;
		}
		ItemStack out = new ItemStack(look, stack.getCount());
		DataComponentMap own = look.components();
		DataComponentMap real = stack.getComponents();
		for (TypedDataComponent<?> component : real) {
			if (!looks(component.type())) {
				copy(out, own, component);
			}
		}
		for (DataComponentType<?> type : own.keySet()) {
			if (!looks(type) && !real.has(type)) {
				out.remove(type);
			}
		}
		if (look == Items.LEATHER_HELMET || look == Items.LEATHER_CHESTPLATE || look == Items.LEATHER_LEGGINGS || look == Items.LEATHER_BOOTS) {
			out.set(DataComponents.DYED_COLOR, new DyedItemColor(BLOOD));
		}
		return out;
	}

	private static boolean looks(DataComponentType<?> type) {
		return type == DataComponents.ITEM_MODEL || type == DataComponents.EQUIPPABLE;
	}

	private static <T> void copy(ItemStack out, DataComponentMap own, TypedDataComponent<T> component) {
		if (!component.value().equals(own.get(component.type()))) {
			out.set(component.type(), component.value());
		}
	}

	public static ItemStackTemplate template(ItemStackTemplate template) {
		if (!Guests.writing() || !tables().items.containsKey(template.item().value())) {
			return template;
		}
		return ItemStackTemplate.fromNonEmptyStack(stack(new ItemStack(template.item(), template.count(), template.components())));
	}

	// ------------------------------------------------------------------ sounds

	/** A vanilla sound of the same kind, by the words in ours: the last word says most about what is heard. */
	private static SoundEvent pickSound(String path) {
		if (path.startsWith("music.")) {
			return (path.contains("paradiso") || path.contains("empyrean") || path.contains("purgatory") || path.contains("seraph")
					? SoundEvents.MUSIC_BIOME_LUSH_CAVES
					: path.matches("music\\..*_[12]") ? SoundEvents.MUSIC_BIOME_BASALT_DELTAS
					: SoundEvents.MUSIC_BIOME_NETHER_WASTES).value();
		}
		if (path.startsWith("ambient.") || path.startsWith("mood.")) {
			return (path.endsWith(".loop") || path.endsWith(".bed") ? SoundEvents.AMBIENT_BASALT_DELTAS_LOOP
					: path.endsWith(".mood") || path.startsWith("mood.") ? SoundEvents.AMBIENT_BASALT_DELTAS_MOOD
					: SoundEvents.AMBIENT_BASALT_DELTAS_ADDITIONS).value();
		}
		String word = path.substring(path.lastIndexOf('.') + 1);
		if (has(word, "guard_block", "parry", "parried", "clang")) {
			return SoundEvents.SHIELD_BLOCK.value();
		} else if (has(word, "guard_break", "shatter", "ice_break", "wings_break", "icicle", "spikes", "crack")) {
			return vanilla("block.glass.break");
		} else if (has(word, "roar", "howl", "growl", "shout", "emerge", "awaken", "rise")) {
			return SoundEvents.RAVAGER_ROAR;
		} else if (has(word, "hurt")) {
			return SoundEvents.RAVAGER_HURT;
		} else if (has(word, "death", "fall")) {
			return SoundEvents.WITHER_DEATH;
		} else if (has(word, "scream", "wail", "screech", "cry", "sigh", "groan", "whisper")) {
			return SoundEvents.GHAST_SCREAM;
		} else if (has(word, "slam", "boom", "smash", "burst", "shockwave", "crash", "blast", "stomp", "hammer")) {
			return SoundEvents.GENERIC_EXPLODE.value();
		} else if (has(word, "flame", "flare", "blaze", "breath", "lava", "hiss", "pop")) {
			return SoundEvents.BLAZE_SHOOT.value();
		} else if (has(word, "swing", "slash", "swipe", "sweep", "dash", "lunge", "swoop", "gust", "roll", "cleave", "reap", "spin", "swat", "lash")) {
			return SoundEvents.PLAYER_ATTACK_SWEEP;
		} else if (has(word, "flap", "wings", "wingbeat")) {
			return SoundEvents.ENDER_DRAGON_FLAP;
		} else if (has(word, "bell", "toll", "judgement", "warn")) {
			return SoundEvents.BELL_BLOCK;
		} else if (has(word, "splash", "mud", "squelch", "paddle", "sullen")) {
			return SoundEvents.GENERIC_SPLASH;
		} else if (has(word, "coins", "coin_roll", "chain")) {
			return vanilla("block.chain.place");
		} else if (has(word, "depart", "arrive", "blink", "lift", "banish")) {
			return SoundEvents.ENDERMAN_TELEPORT;
		} else if (has(word, "triumph", "prestige", "lesson", "revive", "sphere_open")) {
			return SoundEvents.PLAYER_LEVELUP;
		}
		return SoundEvents.AMETHYST_BLOCK_CHIME;
	}

	private static SoundEvent vanilla(String id) {
		return BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace(id));
	}

	private static boolean has(String word, String... parts) {
		for (String part : parts) {
			if (word.contains(part)) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ any registry's entries

	/** While writing for a guest: the entry whose number or name to write in place of this one. */
	@SuppressWarnings("unchecked")
	public static <T> T entry(T value) {
		if (value == null || !Guests.writing()) {
			return value;
		}
		return (T) switch (value) {
			case Item item -> tables().items.getOrDefault(item, item);
			case Block block -> tables().blocks.getOrDefault(block, block);
			case EntityType<?> type -> GuestEntities.type(type);
			case SoundEvent sound -> tables().sounds.getOrDefault(sound.location(), sound);
			default -> value;
		};
	}

	/** The same for a holder (only the kinds above are ever looked at). */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static <T> Holder<T> holder(Holder<T> holder) {
		if (!Guests.writing() || !holder.unwrapKey().map(ResourceKey::identifier).filter(StandIns::ours).isPresent()) {
			return holder;
		}
		T value = holder.value();
		T other = entry(value);
		if (other == value) {
			return holder;
		}
		Registry registry = switch (value) {
			case Item ignored -> BuiltInRegistries.ITEM;
			case Block ignored -> BuiltInRegistries.BLOCK;
			case SoundEvent ignored -> BuiltInRegistries.SOUND_EVENT;
			default -> BuiltInRegistries.ENTITY_TYPE;
		};
		return registry.wrapAsHolder(other);
	}

	/** The entries of a built-in registry a guest's game has too: tags sent to one leave out the rest. */
	public static boolean known(ResourceKey<? extends Registry<?>> registryKey, int id) {
		Registry<?> registry = BuiltInRegistries.REGISTRY.getValue(registryKey.identifier());
		if (registry == null) {
			return true;
		}
		return registry.get(id).map(h -> !ours(h.key().identifier())).orElse(true);
	}

	// ------------------------------------------------------------------ checks

	/** What is wrong, or null: every block has a look-alike, and vanilla's numbers are a plain game's. */
	@Nullable
	static String check() {
		Tables t = tables();
		for (Map.Entry<BlockState, BlockState> e : t.states.entrySet()) {
			if (e.getValue().is(Blocks.STONE)) {
				return "no vanilla stand-in for " + e.getKey() + " (guest/StandIns.pick)";
			}
		}
		for (Registry<?> registry : new Registry<?>[]{BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM, BuiltInRegistries.ENTITY_TYPE, BuiltInRegistries.SOUND_EVENT}) {
			boolean modded = false;
			for (int id = 0; id < registry.size(); id++) {
				boolean vanilla = registry.get(id).map(h -> h.key().identifier().getNamespace().equals("minecraft")).orElse(false);
				if (vanilla && modded) {
					return "vanilla's entries of " + registry.key().identifier() + " don't all come first";
				}
				modded |= !vanilla;
			}
		}
		for (int id = 0; id < t.vanillaStates; id++) {
			if (t.states.containsKey(Block.BLOCK_STATE_REGISTRY.byId(id))) {
				return "vanilla's block states don't all come first";
			}
		}
		return null;
	}

	static String describe() {
		Tables t = tables();
		return t.blocks.size() + " blocks, " + t.items.size() + " items, " + t.sounds.size() + " sounds and " + GuestEntities.count() + " creatures have a vanilla stand-in";
	}
}
