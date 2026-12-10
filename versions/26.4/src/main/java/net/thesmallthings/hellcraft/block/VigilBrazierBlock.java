package net.thesmallthings.hellcraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Vigil Brazier (3.7): an iron bowl of soul fire. Fed Blood Fragments (right-click; BlockUses), it burns for
 * {@code brazierMinutes} a fragment, up to {@link #MAX_FUEL} at once, and while it burns no monster appears within
 * {@code brazierRadius} blocks: a camp or a base kept clear of spawns, on a server with no claims. Its fuel runs down on
 * scheduled ticks (saved with the chunk); random ticks put a lit brazier back in BlockUses's list after a restart.
 */
public class VigilBrazierBlock extends Block {
	public static final BooleanProperty LIT = BlockStateProperties.LIT;
	public static final IntegerProperty FUEL = IntegerProperty.create("fuel", 0, 4);
	public static final int MAX_FUEL = 4;
	private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 11, 14);

	public VigilBrazierBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LIT, false).setValue(FUEL, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LIT, FUEL);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return state.getValue(LIT);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		BlockUses.lit(level, pos);
	}

	/** A fragment's worth burnt: one less, and out at none. */
	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LIT)) {
			return;
		}
		int fuel = state.getValue(FUEL) - 1;
		if (fuel <= 0) {
			level.setBlock(pos, state.setValue(LIT, false).setValue(FUEL, 0), Block.UPDATE_ALL);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.01);
			BlockUses.out(level, pos);
			return;
		}
		level.setBlock(pos, state.setValue(FUEL, fuel), Block.UPDATE_ALL);
		level.scheduleTick(pos, this, BlockUses.fuelTicks());
		BlockUses.lit(level, pos);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (state.getValue(LIT) && random.nextInt(3) == 0) {
			level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 0.85,
					pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.03, 0);
		}
	}
}
