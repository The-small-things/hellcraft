package net.thesmallthings.hellcraft.client.render.monster;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.holiday.HolidayLayer;
import net.thesmallthings.hellcraft.entity.monster.Hoarder;

/** Draws a hoarder: its gold-greedy eyes lit in the dark (hoarder_glow.png); it plays its own death. */
public class HoarderRenderer extends MobRenderer<Hoarder, HoarderRenderState, HoarderModel> {
	private static final Identifier TEXTURE = HellcraftMod.id("textures/entity/hoarder.png");
	private static final RenderType GLOW = RenderTypes.eyes(HellcraftMod.id("textures/entity/hoarder_glow.png"));

	public HoarderRenderer(EntityRendererProvider.Context context) {
		super(context, new HoarderModel(context.bakeLayer(HoarderModel.LAYER)), 0.6f);
		// on holidays, something for the day on its head
		var holiday = HolidayLayer.of(this, context, "hoarder");
		if (holiday != null) {
			addLayer(holiday);
		}
		addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return GLOW;
			}
		});
	}

	/** The model is built at twice the detail (two model pixels to a game pixel) and drawn at half size. */
	@Override
	protected void scale(HoarderRenderState state, PoseStack poseStack) {
		poseStack.scale(0.5f, 0.5f, 0.5f);
	}

	@Override
	public HoarderRenderState createRenderState() {
		return new HoarderRenderState();
	}

	@Override
	public void extractRenderState(Hoarder hoarder, HoarderRenderState state, float partialTick) {
		super.extractRenderState(hoarder, state, partialTick);
		HolidayLayer.extract(hoarder, state);
		state.idle.copyFrom(hoarder.idle);
		state.attack.copyFrom(hoarder.attack);
		state.hurt.copyFrom(hoarder.hurt);
		state.death.copyFrom(hoarder.death);
	}

	@Override
	protected float getFlipDegrees() {
		return 0;
	}

	@Override
	public Identifier getTextureLocation(HoarderRenderState state) {
		return TEXTURE;
	}
}
