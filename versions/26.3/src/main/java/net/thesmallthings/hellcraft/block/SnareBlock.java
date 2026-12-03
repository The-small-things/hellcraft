package net.thesmallthings.hellcraft.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;

/**
 * Malebolge's Snare (3.7): a net of blood-stiffened cord laid flat on the ground, hard to see. Whoever walks into it without
 * sneaking is caught: Slowness IV for {@link #HOLD_TICKS} ticks and a glow that shows them through walls for a little
 * longer; the snare is spent (it drops nothing). Sneaking steps over it. Broken by hand, it drops itself.
 */
public class SnareBlock extends Block {
	public static final int HOLD_TICKS = 60;
	private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

	public SnareBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise) {
		if (level instanceof ServerLevel server && entity instanceof LivingEntity living && !entity.isShiftKeyDown() && living.isAlive()
				&& !(living instanceof ServerPlayer p && (p.isCreative() || p.isSpectator()))) {
			spring(server, pos, living);
		}
	}

	/** Catches whoever walked in, and the snare is spent. */
	public static void spring(ServerLevel level, BlockPos pos, LivingEntity caught) {
		caught.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, HOLD_TICKS, 3));
		caught.addEffect(new MobEffectInstance(MobEffects.GLOWING, HOLD_TICKS + 60, 0));
		level.sendParticles(ParticleTypes.CRIT, caught.getX(), caught.getY() + 0.3, caught.getZ(), 12, 0.3, 0.1, 0.3, 0.1);
		level.playSound(null, pos, HellSounds.RULES_THORNS.value(), SoundSource.BLOCKS, 0.9f, 1.2f);
		level.destroyBlock(pos, false);
		if (caught instanceof ServerPlayer player) {
			Dialogue.status(player, Component.literal("Caught in a snare: you can barely move for 3 s, and you glow. Sneak to step over snares.")
					.withStyle(ChatFormatting.RED));
		}
	}
}
