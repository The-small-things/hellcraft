package net.thesmallthings.hellcraft.client.render.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.holiday.HolidayLayer;
import net.thesmallthings.hellcraft.entity.boss.AnimatedBoss;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;

import java.util.List;

/**
 * Draws an AnimatedBoss: its model at `scale` times its Blockbench size (textures/entity/name.png), its glowing parts
 * lit in the dark (name_glow.png, if it has one), a white flash while its blow can be blocked and a purple pulse
 * while it can't. It plays its own death.
 */
public class AnimatedBossRenderer<T extends AnimatedBoss> extends MobRenderer<T, AnimatedBossRenderState, AnimatedBossModel> {
	private final Identifier texture;
	private final float scale;
	private final int animations;
	/** The least block light it's drawn with, however dark its spot (the Fallen Seraph shines; the Emperor looms). */
	private int minLight;
	/** Its poses run into each other (PoseFlow); its body swings round and leans. Off for the giants whose riders and weak points follow their keys. */
	private boolean flows = true;
	private boolean turns = true;

	public AnimatedBossRenderer(EntityRendererProvider.Context context, String name, List<AnimationDefinition> anims, int walk, float scale,
								float shadow, float gaze, String... headPath) {
		super(context, new AnimatedBossModel(context.bakeLayer(layer(name)), anims, walk, gaze, headPath), shadow);
		// on holidays, something for the day on its head
		var holiday = HolidayLayer.of(this, context, name);
		if (holiday != null) {
			addLayer(holiday);
		}
		this.texture = HellcraftMod.id("textures/entity/" + name + ".png");
		this.scale = scale;
		this.animations = anims.size();
		getModel().rig(BossRig.of(name, getModel().root(), scale));
		Identifier glowTexture = HellcraftMod.id("textures/entity/" + name + "_glow.png");
		if (context.getResourceManager().getResource(glowTexture).isPresent()) {
			RenderType glow = RenderTypes.eyes(glowTexture);
			addLayer(new EyesLayer<>(this) {
				@Override
				public RenderType renderType() {
					return glow;
				}
			});
		}
	}

	/** It flinches with this animation (its "hurt") when struck. */
	public AnimatedBossRenderer<T> flinch(int hurt) {
		getModel().flinch(hurt);
		return this;
	}

	/** Its keyframes alone (Antaeus and Geryon as carriers: their riders sit where the keys say). */
	public AnimatedBossRenderer<T> still() {
		this.flows = false;
		return this;
	}

	/** Its poses flow, but its body is where the server turned it (the Emperor: his weak points ride on it). */
	public AnimatedBossRenderer<T> planted() {
		this.turns = false;
		return this;
	}

	/** Draws it at least this lit (block light 0 to 15). */
	public AnimatedBossRenderer<T> minLight(int light) {
		this.minLight = light;
		return this;
	}

	@Override
	protected int getBlockLightLevel(T boss, net.minecraft.core.BlockPos pos) {
		return Math.max(minLight, super.getBlockLightLevel(boss, pos));
	}

	public static ModelLayerLocation layer(String name) {
		return new ModelLayerLocation(HellcraftMod.id(name), "main");
	}

	@Override
	public AnimatedBossRenderState createRenderState() {
		return new AnimatedBossRenderState(animations);
	}

	@Override
	public void extractRenderState(T boss, AnimatedBossRenderState state, float partialTick) {
		super.extractRenderState(boss, state, partialTick);
		HolidayLayer.extract(boss, state);
		for (int i = 0; i < state.states.length; i++) {
			state.states[i].copyFrom(boss.states[i]);
			state.speeds[i] = boss.speed(i);
		}
		state.warning = boss.warning();
		state.acting = boss.acting();
		state.partHidden = boss.partHidden();
		state.hasRedOverlay = boss.hurtTime > 0;
		state.flinch = Flinch.since(boss, partialTick);
		state.flow = null;
		if (flows) {
			PoseFlow.extract(boss, state, state.states, boss.index("HURT"), boss.index("IDLE"), boss.walkIndex(), turns);
		}
	}

	@Override
	protected void scale(AnimatedBossRenderState state, PoseStack poseStack) {
		BossRig.lean(state, poseStack);
		poseStack.scale(scale, scale, scale);
	}

	/** Its body, then the streaks of what it swings. */
	@Override
	public void submit(AnimatedBossRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poseStack, collector, camera);
		BossRig.submit(state, poseStack, collector);
	}

	@Override
	protected float getFlipDegrees() {
		return 0;
	}

	/** A fast white pulse: block now. */
	@Override
	protected float getWhiteOverlayProgress(AnimatedBossRenderState state) {
		return state.warning == BossEntity.Warning.WHITE ? 0.18f + 0.16f * Mth.sin(state.ageInTicks * 1.6f) : 0;
	}

	/** A purple pulse: this one can't be blocked. */
	@Override
	protected int getModelTint(AnimatedBossRenderState state) {
		if (state.warning == BossEntity.Warning.RED) {
			return BossTint.red(state.ageInTicks);
		}
		if (state.warning != BossEntity.Warning.PURPLE) {
			return -1;
		}
		float t = 0.5f + 0.5f * Mth.sin(state.ageInTicks * 1.2f);
		return ARGB.colorFromFloat(1, 0.55f + 0.15f * t, 0.25f + 0.15f * t, 1);
	}

	@Override
	public Identifier getTextureLocation(AnimatedBossRenderState state) {
		return texture;
	}
}
