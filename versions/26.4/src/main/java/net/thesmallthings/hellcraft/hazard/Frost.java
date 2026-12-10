package net.thesmallthings.hellcraft.hazard;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Treachery's cold in 26.4's own terms: the Freezing effect (vanilla's, from the Frostbite: it builds the frost a tick
 * at a time and shows on the HUD, and leather keeps it off like the cold), icicle shards and falling icicles.
 */
public final class Frost {
	private Frost() {
	}

	/** The icicle's falling tip, as it hangs. */
	public static final BlockState ICICLE_TIP = Blocks.ICICLE.defaultBlockState()
			.setValue(SpeleothemBlock.TIP_DIRECTION, Direction.DOWN)
			.setValue(SpeleothemBlock.THICKNESS, SpeleothemThickness.TIP);

	/** Gives Freezing for {@code ticks} (keeping a longer one), unless the entity can't freeze (leather, strays...). */
	public static void chill(LivingEntity entity, int ticks) {
		if (!entity.canFreeze()) {
			return;
		}
		MobEffectInstance now = entity.getEffect(MobEffects.FREEZING);
		if (now == null || now.getDuration() < ticks) {
			entity.addEffect(new MobEffectInstance(MobEffects.FREEZING, ticks, 0, false, true, true));
		}
	}

	/** Shards of ice and frost bursting where an icicle broke (or a blow of ice landed). */
	public static void shards(ServerLevel level, double x, double y, double z, int count) {
		BossFx.send(level, new BlockParticleOption(ParticleTypes.BLOCK, ICICLE_TIP), x, y + 0.3, z, count, 0.5, 0.3, 0.5, 0.15);
		BossFx.send(level, ParticleTypes.FREEZING, x, y + 0.6, z, Math.max(4, count / 2), 0.6, 0.5, 0.6, 0.02);
		level.playSound(null, x, y, z, SoundEvents.ICICLE_LAND, SoundSource.HOSTILE, 1.2f, 0.9f + level.getRandom().nextFloat() * 0.2f);
	}

	/**
	 * An icicle seen falling onto {@code ground}, landing about {@code ticks} later (at least 6): a falling block that hurts no
	 * one and drops nothing (the blow itself is dealt by whoever drops it). The caller takes it away as it lands
	 * ({@link #land}). Null if the air it would start in isn't free.
	 */
	@Nullable
	public static FallingBlockEntity dropIcicle(ServerLevel level, Vec3 ground, int ticks) {
		int t = Math.max(6, ticks);
		// falling from rest under the game's gravity (0.04 a tick, 2% drag): about 0.02 t^2 blocks in t ticks
		double height = Math.min(24, 0.02 * t * t);
		BlockPos from = BlockPos.containing(ground.x, ground.y + height, ground.z);
		if (!level.isLoaded(from) || !level.getBlockState(from).isAir()) {
			return null;
		}
		FallingBlockEntity icicle = FallingBlockEntity.fall(level, from, ICICLE_TIP);
		icicle.disableDrop();
		return icicle;
	}

	/** The icicle dropped by {@link #dropIcicle} has landed: it shatters (whether or not it was still falling). */
	public static void land(ServerLevel level, @Nullable FallingBlockEntity icicle, Vec3 ground) {
		if (icicle != null && icicle.isAlive()) {
			icicle.discard();
		}
		shards(level, ground.x, ground.y, ground.z, 16);
	}
}
