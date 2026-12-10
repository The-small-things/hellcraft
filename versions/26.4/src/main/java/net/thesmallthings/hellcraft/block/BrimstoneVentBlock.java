package net.thesmallthings.hellcraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Feedback;

/**
 * The Brimstone Vent (3.7): a block of blackstone with a hot breath. Step on it (not sneaking) and the updraft throws you
 * about {@link #HEIGHT} blocks up, with a moment of Slow Falling so the landing doesn't hurt: lifts and jump pads for a
 * base, or a trap to toss someone off a ledge. Sneak to stand on it.
 */
public class BrimstoneVentBlock extends Block {
	/** Upward speed: about nine blocks. */
	public static final double LAUNCH = 1.35;
	public static final int HEIGHT = 9;

	public BrimstoneVentBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		super.stepOn(level, pos, state, entity);
		if (!(entity instanceof LivingEntity living) || entity.isShiftKeyDown() || entity.getDeltaMovement().y > 0.5) {
			return;
		}
		launch(living);
		if (level instanceof ServerLevel server) {
			server.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 10, 0.25, 0.1, 0.25, 0.06);
			server.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.04);
			server.playSound(null, pos, HellSounds.HAZARD_FLARE.value(), SoundSource.BLOCKS, 0.7f, 1.3f);
		}
	}

	/** Throws an entity up (on both sides: the client moves its own player at once). */
	public static void launch(LivingEntity entity) {
		Vec3 v = entity.getDeltaMovement();
		entity.setDeltaMovement(v.x, LAUNCH, v.z);
		entity.resetFallDistance();
		if (!entity.level().isClientSide()) {
			entity.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 70, 0, false, false, true));
			Feedback.syncMotion(entity);
		}
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(4) == 0) {
			level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.35 + random.nextDouble() * 0.3, pos.getY() + 1.02,
					pos.getZ() + 0.35 + random.nextDouble() * 0.3, 0, 0.06, 0);
		}
	}
}
