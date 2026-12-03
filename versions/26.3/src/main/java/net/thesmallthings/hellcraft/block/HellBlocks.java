package net.thesmallthings.hellcraft.block;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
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
					.sound(SoundType.BASALT)
					.lightLevel(SlagCrustBlock::light)
					.emissiveRendering(state -> state.getValue(SlagCrustBlock.STAGE) > 0)
					.isValidSpawn((state, level, pos, type) -> type.fireImmune())
					.pushReaction(PushReaction.IMMOVEABLE)
					.noLootTable());

	/** The Wood of the Suicides' black thorns: slow anything inside, tear a player who doesn't sneak (ThornsBlock). */
	public static final Block THORNS = Blocks.register(ResourceKey.create(Registries.BLOCK, HellcraftMod.id("thorns")), ThornsBlock::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_BLACK)
					.noCollision()
					.strength(0.4f)
					.sound(SoundType.SWEET_BERRY_BUSH)
					.offsetType(BlockBehaviour.OffsetType.XZ)
					.ignitedByLava()
					.pushReaction(PushReaction.POPPED)
					.noLootTable());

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
					.sound(SoundType.DEEPSLATE)
					.lightLevel(state -> 3));

	/** Loads the class (the blocks register as it does). */
	public static void register() {
	}
}
