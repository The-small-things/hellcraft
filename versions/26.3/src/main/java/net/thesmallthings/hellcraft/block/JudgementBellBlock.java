package net.thesmallthings.hellcraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Bell of Judgement (3.7): rung by hand (BlockUses), it shows everything hidden within {@code bellRadius} blocks for ten
 * seconds: players drinking Invisibility, Malebolge's unseen thieves and mimics, whatever is sneaking about. Each bell
 * rings once every {@code bellCooldownSeconds}.
 */
public class JudgementBellBlock extends Block {
	private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 14, 13);

	public JudgementBellBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}
}
