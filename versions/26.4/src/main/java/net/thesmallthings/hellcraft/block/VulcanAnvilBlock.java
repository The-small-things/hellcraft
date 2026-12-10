package net.thesmallthings.hellcraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Vulcan's Anvil (3.7): a black iron anvil on a blackstone foot, its seams glowing. Right-clicked, it opens its menu
 * (blood/VulcanAnvil, through a UseBlockCallback): blood armour forged infernal, trimmed, or mended. It stands only in
 * Vulcan's forges and can't be broken.
 */
public class VulcanAnvilBlock extends Block {
	private static final VoxelShape SHAPE = Shapes.or(
			Block.box(2, 0, 2, 14, 4, 14),
			Block.box(5, 4, 4, 11, 9, 12),
			Block.box(0, 9, 3, 16, 16, 13));

	public VulcanAnvilBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(4) == 0) {
			level.addParticle(ParticleTypes.LAVA, pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + 1.0,
					pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0, 0);
		}
		if (random.nextInt(2) == 0) {
			level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + 0.1 + random.nextDouble() * 0.8, pos.getY() + 0.65,
					pos.getZ() + 0.25 + random.nextDouble() * 0.5, 0, 0.01, 0);
		}
	}
}
