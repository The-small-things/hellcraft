package net.thesmallthings.hellcraft.client.holiday;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.render.gen.HolidayFits;
import net.thesmallthings.hellcraft.holiday.Holiday;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * A holiday accessory on a Hell monster's head (holiday/Holiday; the server says which day it is, ClientHoliday holds it):
 * one of the day's accessories per monster, picked by its entity id, on every head the model has (HolidayFits: Cerberus wears
 * three). The accessory is posed with the head bone itself (the parent model posed for this monster, then the root and each
 * bone down to the head turned in), so it follows every animation; then moved to the top of the skull and scaled to it.
 * The art is tools/art/holiday.py (HolidayMesh, textures/entity/holiday.png and holiday_glow.png), the fits tools/gen_holidays.py.
 */
public class HolidayLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(HellcraftMod.id("holiday"), "main");
	private static final Identifier TEXTURE = HellcraftMod.id("textures/entity/holiday.png");
	private static final RenderType GLOW = RenderTypes.eyes(HellcraftMod.id("textures/entity/holiday_glow.png"));
	/** The entity's id, so each monster keeps the same accessory (set by the renderers' extractRenderState). */
	public static final RenderStateDataKey<Integer> SEED = RenderStateDataKey.create(() -> "hellcraft:holiday_seed");

	private final HolidayFits.Wearer wearer;
	private final Map<String, Accessory> accessories = new HashMap<>();
	/** Each head's bones from the root down, found in the parent model on first use. */
	@Nullable
	private ModelPart[][] chains;

	private HolidayLayer(RenderLayerParent<S, M> parent, EntityRendererProvider.Context context, HolidayFits.Wearer wearer) {
		super(parent);
		this.wearer = wearer;
		ModelPart root = context.bakeLayer(LAYER);
		for (String name : HolidayFits.ACCESSORIES) {
			accessories.put(name, new Accessory(root.getChild(name), name));
		}
	}

	/** The layer for the model `name` (art/name.bbmodel), or null if it wears nothing (the mimic, the coin). */
	@Nullable
	public static <S extends LivingEntityRenderState, M extends EntityModel<S>> HolidayLayer<S, M> of(RenderLayerParent<S, M> parent,
			EntityRendererProvider.Context context, String name) {
		HolidayFits.Wearer wearer = HolidayFits.WEARERS.get(name);
		return wearer == null ? null : new HolidayLayer<>(parent, context, wearer);
	}

	/** Called from each renderer's extractRenderState: remembers which monster this is. */
	public static void extract(Entity entity, EntityRenderState state) {
		state.setData(SEED, entity.getId());
	}

	/** Which of the day's accessories this monster wears. */
	public static String pick(Holiday holiday, @Nullable Integer seed) {
		int x = seed == null ? 0 : seed * 0x9E3779B9;
		x ^= x >>> 15;
		return holiday.accessories[Math.floorMod(x, holiday.accessories.length)];
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		Holiday holiday = ClientHoliday.current();
		if (holiday == null || state.isInvisible || (wearer.boss() && !ClientHoliday.bosses())) {
			return;
		}
		String name = pick(holiday, state.getData(SEED));
		Accessory accessory = accessories.get(name);
		if (accessory == null) {
			return;
		}
		M parent = getParentModel();
		if (chains == null) {
			chains = new ModelPart[wearer.heads().length][];
			for (int i = 0; i < chains.length; i++) {
				String[] path = wearer.heads()[i].path();
				ModelPart[] chain = new ModelPart[path.length];
				ModelPart p = parent.root();
				for (int j = 0; j < path.length; j++) {
					p = p.getChild(path[j]);
					chain[j] = p;
				}
				chains[i] = chain;
			}
		}
		// the parent model is drawn later; pose it for this monster now, so the head is where it will be drawn
		parent.setupAnim(state);
		boolean fitted = name.equals("pumpkin");
		boolean glows = fitted;
		for (int i = 0; i < chains.length; i++) {
			HolidayFits.Fit fit = wearer.heads()[i];
			if (!parent.root().visible || !allVisible(chains[i])) {
				continue;
			}
			poseStack.pushPose();
			parent.root().translateAndRotate(poseStack);
			for (ModelPart p : chains[i]) {
				p.translateAndRotate(poseStack);
			}
			poseStack.translate(fit.x(), fit.y(), fit.z());
			if (fitted) {
				poseStack.scale(fit.fitX(), fit.fitY(), fit.fitZ());
			} else {
				poseStack.scale(fit.scale(), fit.scale(), fit.scale());
			}
			collector.submitModel(accessory, state, poseStack, accessory.renderType(TEXTURE), light, OverlayTexture.NO_OVERLAY, -1, null,
					state.outlineColor);
			if (glows) {
				collector.submitModel(accessory, state, poseStack, GLOW, light, OverlayTexture.NO_OVERLAY, -1, null, 0);
			}
			poseStack.popPose();
		}
	}

	private static boolean allVisible(ModelPart[] chain) {
		for (ModelPart p : chain) {
			if (!p.visible) {
				return false;
			}
		}
		return true;
	}

	/** One accessory's bone as a model of its own (its pivot is the crown's top); the propeller turns. */
	static final class Accessory extends EntityModel<EntityRenderState> {
		@Nullable
		private final ModelPart propeller;

		Accessory(ModelPart part, String name) {
			super(part, RenderTypes::entityCutout);
			this.propeller = name.equals("propeller_cap") ? part.getChild("propeller") : null;
		}

		@Override
		public void setupAnim(EntityRenderState state) {
			super.setupAnim(state);
			if (propeller != null) {
				propeller.yRot = state.ageInTicks * 0.9f;
			}
		}
	}
}
