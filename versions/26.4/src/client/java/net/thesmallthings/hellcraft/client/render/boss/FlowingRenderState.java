package net.thesmallthings.hellcraft.client.render.boss;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** A render state whose model carries on from pose to pose (PoseFlow) and trails its cloak, tail and blade (BossRig). */
public class FlowingRenderState extends LivingEntityRenderState {
	/** This entity's own memory of its last poses, or null: the model is posed by its animations alone. */
	public PoseFlow flow;
	/** What it is doing (PoseFlow.key): a change of it is blended over. */
	public long doing;
	/** Busy with a blow or a stagger, rather than walking or breathing. */
	public boolean busy;
}
