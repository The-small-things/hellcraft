package net.thesmallthings.hellcraft.client.compat;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.block.SlagCrustBlock;
import net.thesmallthings.hellcraft.block.VigilBrazierBlock;

import java.util.function.Function;

/**
 * Shader packs give blocks their effects (waving, glowing, metal shine, subsurface light) by block id, from the pack's own
 * block.properties, which only ever lists vanilla blocks. So each of Hellcraft's blocks borrows the id of the vanilla
 * block it looks like: the Wood's thorns sway like grass, glowing slag and brimstone glow like magma, a lit brazier burns
 * like a campfire, Blood Ore glints like redstone ore, Vulcan's Anvil and the Judgement Bell shine like metal.
 */
public final class ShaderLookAlikes {
	private ShaderLookAlikes() {
	}

	/** Fills in ids for our block states the pack left unmapped. */
	public static void apply(Object2IntMap<BlockState> ids) {
		if (ids == null) {
			return;
		}
		int before = ids.size();
		like(ids, HellBlocks.THORNS, state -> Blocks.SHORT_GRASS.defaultBlockState());
		like(ids, HellBlocks.SLAG_CRUST, state -> state.getValue(SlagCrustBlock.STAGE) > 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : null);
		like(ids, HellBlocks.BRIMSTONE_VENT, state -> Blocks.MAGMA_BLOCK.defaultBlockState());
		like(ids, HellBlocks.BLOOD_ORE, state -> Blocks.REDSTONE_ORE.defaultBlockState());
		like(ids, HellBlocks.DEEPSLATE_BLOOD_ORE, state -> Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState());
		like(ids, HellBlocks.VIGIL_BRAZIER, state -> state.getValue(VigilBrazierBlock.LIT)
				? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true)
				: Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
		like(ids, HellBlocks.HOARDED_GOLD, state -> Blocks.GOLD_BLOCK.defaultBlockState());
		like(ids, HellBlocks.HOARDED_RAW_GOLD, state -> Blocks.RAW_GOLD_BLOCK.defaultBlockState());
		like(ids, HellBlocks.VULCAN_ANVIL, state -> Blocks.ANVIL.defaultBlockState());
		like(ids, HellBlocks.JUDGEMENT_BELL, state -> Blocks.BELL.defaultBlockState());
		HellcraftMod.LOGGER.info("Shader pack block ids: {} of Hellcraft's block states borrow a vanilla look-alike's", ids.size() - before);
	}

	private static void like(Object2IntMap<BlockState> ids, Block block, Function<BlockState, BlockState> lookAlike) {
		for (BlockState state : block.getStateDefinition().getPossibleStates()) {
			if (ids.containsKey(state)) {
				continue;
			}
			BlockState like = lookAlike.apply(state);
			if (like != null && ids.containsKey(like)) {
				ids.put(state, ids.getInt(like));
			}
		}
	}
}
