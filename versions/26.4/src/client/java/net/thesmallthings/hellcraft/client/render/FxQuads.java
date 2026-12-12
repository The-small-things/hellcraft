package net.thesmallthings.hellcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.compat.Shaders;

/**
 * Hellcraft's flat coloured world effects (danger marks, the columns of light and heat, Lust's strands, Dis's glow, the
 * Colossus, the soul flocks, mob health bars), drawn so that shader packs see them too.
 *
 * <p>Without a shader pack they are vanilla's debug quads, as always: plain colour, unfogged. Iris draws debug quads with
 * a pack's "basic" program, which most packs write as solid, unlit geometry (marks turned into opaque squares, glows dark),
 * so while a pack is on they go through vanilla's {@code eyes} render type with a white texture instead: the emissive,
 * translucent entity layer every pack lights as a glow (spider eyes, the Enderman's), drawn fully bright.
 *
 * <p>Callers write {@code buffer.addVertex(pose, x, y, z).setColor(r, g, b, a)} for every vertex, as before; under a pack
 * the buffer here fills in what the entity format also needs (texture corner, overlay, light, normal).
 */
public final class FxQuads {
	private FxQuads() {
	}

	/** A plain white texture (tools/gen_textures.py, {@code fx_white}): the entity layer needs one to tint. */
	public static final Identifier WHITE = HellcraftMod.id("textures/misc/fx_white.png");
	private static final RenderType SHADER_SAFE = RenderTypes.eyes(WHITE);

	/** Submits quads drawn by {@code renderer}, the way that suits whether a shader pack is on. */
	public static void submit(SubmitNodeCollector collector, PoseStack poseStack, SubmitNodeCollector.CustomGeometryRenderer renderer) {
		if (Shaders.active()) {
			collector.submitCustomGeometry(poseStack, SHADER_SAFE, (pose, buffer) -> renderer.render(pose, new Filled(buffer)));
		} else {
			collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), renderer);
		}
	}

	/** Passes everything on, and completes each vertex as its colour is set. */
	private record Filled(VertexConsumer out) implements VertexConsumer {
		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			out.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			out.setColor(r, g, b, a);
			fill();
			return this;
		}

		@Override
		public VertexConsumer setColor(int color) {
			out.setColor(color);
			fill();
			return this;
		}

		private void fill() {
			out.setUv(0.5f, 0.5f);
			out.setOverlay(OverlayTexture.NO_OVERLAY);
			out.setLight(LightCoordsUtil.FULL_BRIGHT);
			out.setNormal(0, 1, 0);
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			out.setUv(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			out.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			out.setUv2(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv3(float u, float v) {
			out.setUv3(u, v);
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			out.setNormal(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setLineWidth(float width) {
			out.setLineWidth(width);
			return this;
		}
	}
}
