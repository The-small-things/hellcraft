package net.thesmallthings.hellcraft.block;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.thesmallthings.hellcraft.HellcraftMod;

/** Hellcraft's own blocks (3.0). Their blockstates, models and textures come from tools/gen_models.py and gen_textures.py. */
public final class HellBlocks {
	private HellBlocks() {
	}

	/** The Slag Sea's cooling crust: cracks under you and melts (SlagCrustBlock). It drops nothing. */
	public static final Block SLAG_CRUST = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("slag_crust")), SlagCrustBlock::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_ORANGE)
					.strength(0.6f)
					.sound(BlockSoundSets.BASALT)
					.lightLevel(SlagCrustBlock::light)
					.emissiveRendering(state -> state.getValue(SlagCrustBlock.STAGE) > 0)
					.isValidSpawn((state, level, pos, type) -> type.fireImmune())
					.pushReaction(PushReaction.IMMOVEABLE)
					.noLootTable());

	/**
	 * The Wood of the Suicides' black thorns: tear a player who doesn't sneak (ThornsBlock). They drop
	 * themselves (HellItems.THORNS, loot table from tools/gen_loot.py); breaking one in the Wood makes a tree scream.
	 */
	public static final Block THORNS = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("thorns")), ThornsBlock::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_BLACK)
					.noCollision()
					.strength(0.4f)
					.sound(BlockSoundSets.SWEET_BERRY_BUSH)
					.offsetType(BlockBehaviour.OffsetType.XZ)
					.ignitedByLava()
					.pushReaction(PushReaction.POPPED));

	/**
	 * Blood Ore (3.7): veins of crystallised blood in the rock, about as rare as diamonds (richest under the river of
	 * blood, Phlegethon). Needs an iron pickaxe; drops Blood Fragments (more with Fortune), itself with Silk Touch. A faint
	 * red glow gives it away in the dark. Its loot tables are from tools/gen_loot.py, its art from gen_textures/gen_models.
	 */
	public static final Block BLOOD_ORE = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("blood_ore")),
			p -> new DropExperienceBlock(UniformInt.of(3, 7), p),
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.STONE)
					.requiresCorrectToolForDrops()
					.strength(3.0f, 3.0f)
					.lightLevel(state -> 3));

	public static final Block DEEPSLATE_BLOOD_ORE = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("deepslate_blood_ore")),
			p -> new DropExperienceBlock(UniformInt.of(3, 7), p),
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.DEEPSLATE)
					.requiresCorrectToolForDrops()
					.strength(4.5f, 3.0f)
					.sound(BlockSoundSets.DEEPSLATE)
					.lightLevel(state -> 3));

	/** The Vigil Brazier (3.7, VigilBrazierBlock): fed fragments, it keeps monsters from appearing round it. */
	public static final Block VIGIL_BRAZIER = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("vigil_brazier")), VigilBrazierBlock::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.METAL)
					.requiresCorrectToolForDrops()
					.strength(3.5f, 6.0f)
					.sound(BlockSoundSets.LANTERN)
					.noOcclusion()
					.lightLevel(state -> state.getValue(VigilBrazierBlock.LIT) ? 15 : 0));

	/** The Brimstone Vent (3.7, BrimstoneVentBlock): throws whoever steps on it up into the air. */
	public static final Block BRIMSTONE_VENT = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("brimstone_vent")), BrimstoneVentBlock::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_BLACK)
					.requiresCorrectToolForDrops()
					.strength(1.5f, 6.0f)
					.sound(BlockSoundSets.BASALT)
					.lightLevel(state -> 4));

	/** Malebolge's Snare (3.7, SnareBlock): a trap that holds whoever walks into it. */
	public static final Block SNARE = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("snare")), SnareBlock::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_RED)
					.noCollision()
					.noOcclusion()
					.strength(0.2f)
					.sound(BlockSoundSets.WOOL)
					.pushReaction(PushReaction.POPPED));

	/** The Bell of Judgement (3.7, JudgementBellBlock): shows the invisible round it. */
	public static final Block JUDGEMENT_BELL = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("judgement_bell")), JudgementBellBlock::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.GOLD)
					.requiresCorrectToolForDrops()
					.strength(5.0f)
					.sound(BlockSoundSets.ANVIL)
					.noOcclusion()
					.pushReaction(PushReaction.POPPED));

	/**
	 * Vulcan's Anvil (3.7, VulcanAnvilBlock, blood/VulcanAnvil): found only in Vulcan's forges in the Nether (world/VulcanForges,
	 * the Great Forge), where blood armour is forged infernal, trimmed and mended. It can't be broken or carried away.
	 */
	public static final Block VULCAN_ANVIL = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("vulcan_anvil")), VulcanAnvilBlock::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.METAL)
					.strength(-1.0f, 3600000.0f)
					.sound(BlockSoundSets.ANVIL)
					.noOcclusion()
					.lightLevel(state -> 11)
					.pushReaction(PushReaction.IMMOVEABLE)
					.noLootTable());

	/**
	 * Hoarded gold (the terrain redesign, world/terrain/GreedTerrain): what Greed's heaps are made of. It looks like gold
	 * and raw gold, but the hoard is cursed: mined, a block gives only a nugget or two (itself with Silk Touch), so the
	 * heaps shine without flooding the server with gold. Loot from tools/gen_loot.py, art from gen_textures/gen_models.
	 */
	public static final Block HOARDED_GOLD = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("hoarded_gold")), Block::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.GOLD)
					.requiresCorrectToolForDrops()
					.strength(3.0f, 6.0f)
					.sound(BlockSoundSets.METAL));

	public static final Block HOARDED_RAW_GOLD = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("hoarded_raw_gold")), Block::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.GOLD)
					.requiresCorrectToolForDrops()
					.strength(5.0f, 6.0f));

	/** Loads the class (the blocks register as it does). */
	public static void register() {
	}
}
