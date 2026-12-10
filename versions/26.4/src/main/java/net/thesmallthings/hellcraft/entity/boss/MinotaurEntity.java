package net.thesmallthings.hellcraft.entity.boss;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.entity.boss.gen.MinotaurAnim;

/**
 * The Minotaur, the Infamy of Crete: the body of his fight (MinotaurFight), modelled in tools/art/minotaur.py. He hunts
 * like Cerberus: the fight walks him after his prey between blows and sends him charging. Cobwebs don't hold him (his
 * Labyrinth is full of them): he tears through like a spider.
 */
public class MinotaurEntity extends AnimatedBoss {
	public MinotaurEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level, MinotaurAnim.values());
	}

	public static AttributeSupplier.Builder attributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 400.0)
				.add(Attributes.ARMOR, 10.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.MOVEMENT_SPEED, 0.3)
				.add(Attributes.STEP_HEIGHT, 1.5)
				.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	/** Cobwebs don't slow him, as they don't slow a spider. */
	@Override
	public void makeStuckInBlock(BlockState state, Vec3 speedMultiplier) {
		if (!state.is(Blocks.COBWEB)) {
			super.makeStuckInBlock(state, speedMultiplier);
		}
	}

	@Override
	protected void registerGoals() {
		// none: the fight moves him
	}
}
