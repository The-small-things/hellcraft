package net.thesmallthings.hellcraft.client.render.monster;

import net.thesmallthings.hellcraft.client.render.boss.FlowingRenderState;
import net.minecraft.world.entity.AnimationState;

public class SoulMonsterRenderState extends FlowingRenderState {
	public final AnimationState idle = new AnimationState();
	public final AnimationState attack = new AnimationState();
	public final AnimationState hurt = new AnimationState();
	public final AnimationState death = new AnimationState();
	public final AnimationState special = new AnimationState();
}
