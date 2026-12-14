package net.thesmallthings.hellcraft.client.layer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.client.nav.ClientNav;
import net.thesmallthings.hellcraft.client.render.FxQuads;
import net.thesmallthings.hellcraft.net.TrialPayload;
import net.thesmallthings.hellcraft.world.ParadisoGeometry.Sphere;
import net.thesmallthings.hellcraft.world.ParadisoGeometry;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The lights of Paradiso's trials, as the server tells them (world/ParadisoTrials, net/TrialPayload): each light still to
 * take is a glowing orb in its sphere's colour with a beam of light rising over it, seen from across the island, and
 * sparkles round it; Jupiter's out of turn are small and dim. Venus's circle the island: they are moved here from the
 * game time, the same way the server catches them (ParadisoGeometry.venusLight). The compass points at the nearest
 * ({@link #nearest}) and shows {@link #label}.
 */
public final class TrialLights {
	private TrialLights() {
	}

	/** How tall a light's beam is (blocks). */
	private static final float BEAM = 28;

	private static volatile TrialPayload now = TrialPayload.NONE;

	public static void receive(TrialPayload payload) {
		now = payload;
	}

	public static void reset() {
		now = TrialPayload.NONE;
	}

	/** The trial's sphere, or null when there is nothing to show (out of Paradiso, or in another sphere than the one sent). */
	@Nullable
	public static Sphere sphere(Vec3 pos) {
		TrialPayload p = now;
		if (p.sphere() < 0 || p.sphere() >= ParadisoGeometry.SPHERES.length) {
			return null;
		}
		Sphere s = ParadisoGeometry.SPHERES[p.sphere()];
		return ParadisoGeometry.sphereAtY(pos.y) == s ? s : null;
	}

	/** The plain line for the compass: what the trial asks now (empty when nothing). */
	public static String label(Vec3 pos) {
		return sphere(pos) == null ? "" : now.label();
	}

	/** The nearest light to take, {x, y, z}, or null. */
	@Nullable
	public static double[] nearest(Vec3 pos, double ticks) {
		if (sphere(pos) == null) {
			return null;
		}
		double[] best = null;
		double bestD = Double.MAX_VALUE;
		List<Double> t = now.targets();
		for (int i = 0; i + 3 < t.size(); i += 4) {
			int kind = (int) Math.round(t.get(i + 3));
			if (kind == TrialPayload.DIM) {
				continue;
			}
			double[] at = at(t, i, kind, ticks);
			double d = (at[0] - pos.x) * (at[0] - pos.x) + (at[2] - pos.z) * (at[2] - pos.z);
			if (d < bestD) {
				bestD = d;
				best = at;
			}
		}
		return best;
	}

	private static double[] at(List<Double> t, int i, int kind, double ticks) {
		if (kind >= TrialPayload.VENUS) {
			return ParadisoGeometry.venusLight(kind - TrialPayload.VENUS, ticks);
		}
		return new double[]{t.get(i), t.get(i + 1), t.get(i + 2)};
	}

	/** Sparkles round each light, a few a tick. */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.isPaused() || !ClientNav.inParadiso(mc)) {
			return;
		}
		Sphere s = sphere(mc.player.position());
		if (s == null) {
			return;
		}
		List<Double> t = now.targets();
		var random = mc.level.getRandom();
		DustParticleOptions dust = new DustParticleOptions(s.colour, 1.4f);
		for (int i = 0; i + 3 < t.size(); i += 4) {
			int kind = (int) Math.round(t.get(i + 3));
			if (kind == TrialPayload.DIM && random.nextInt(4) != 0) {
				continue;
			}
			double[] at = at(t, i, kind, mc.level.getGameTime());
			mc.level.addParticle(kind == TrialPayload.DIM ? ParticleTypes.WHITE_ASH : ParticleTypes.END_ROD,
					at[0] + (random.nextDouble() - 0.5) * 0.8, at[1] + (random.nextDouble() - 0.5) * 0.8, at[2] + (random.nextDouble() - 0.5) * 0.8,
					0, 0.02, 0);
			if (kind != TrialPayload.DIM) {
				mc.level.addParticle(dust, at[0], at[1] + random.nextDouble() * BEAM * 0.6, at[2], 0, 0, 0);
			}
		}
	}

	public static void render(LevelSubmitContext context) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || !ClientNav.inParadiso(mc)) {
			return;
		}
		Sphere s = sphere(mc.player.position());
		List<Double> t = now.targets();
		if (s == null || t.isEmpty()) {
			return;
		}
		Vec3 cam = context.levelState().cameraRenderState.pos;
		double ticks = mc.level.getGameTime() + context.levelState().worldPartialTicks;
		// a pale sphere (the Moon, Jupiter, the Empyrean) gets golden lights, or they'd vanish against its white sky
		int colour = (s.colour >> 16 & 255) + (s.colour >> 8 & 255) + (s.colour & 255) > 700 ? 0xF0B030 : s.colour;
		int r = colour >> 16 & 255;
		int g = colour >> 8 & 255;
		int b = colour & 255;
		FxQuads.submit(context.submitNodeCollector(), context.poseStack(), (pose, buffer) -> {
			for (int i = 0; i + 3 < t.size(); i += 4) {
				int kind = (int) Math.round(t.get(i + 3));
				double[] at = at(t, i, kind, ticks);
				float x = (float) (at[0] - cam.x);
				float y = (float) (at[1] - cam.y);
				float z = (float) (at[2] - cam.z);
				float pulse = (float) (0.5 + 0.5 * Math.sin(ticks * 0.15 + i));
				if (kind == TrialPayload.DIM) {
					box(buffer, pose, x, y - 0.12f, z, 0.12f, 0.24f, 150, 150, 160);
					continue;
				}
				// the orb: a white heart in a shell of the sphere's colour, breathing
				float shell = 0.32f + 0.06f * pulse;
				box(buffer, pose, x, y - shell, z, shell, shell * 2, r, g, b);
				box(buffer, pose, x, y - 0.18f, z, 0.18f, 0.36f, 255, 255, 255);
				// the beam over it, so it can be seen from anywhere on the island
				box(buffer, pose, x, y + shell, z, 0.1f, BEAM, Math.round(r * 0.85f), Math.round(g * 0.85f), Math.round(b * 0.85f));
				box(buffer, pose, x, y + shell, z, 0.04f, BEAM, 255, 255, 240);
			}
		});
	}

	/** A box centred on (x, z), half a side wide, from y up by a height, all six sides in one colour. */
	private static void box(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float half, float height, int r, int g, int b) {
		float a0 = x - half;
		float a1 = x + half;
		float b0 = z - half;
		float b1 = z + half;
		float y0 = y;
		float y1 = y + height;
		quad(buffer, pose, a0, y0, b0, a1, y0, b0, a1, y1, b0, a0, y1, b0, r, g, b);
		quad(buffer, pose, a1, y0, b1, a0, y0, b1, a0, y1, b1, a1, y1, b1, r, g, b);
		quad(buffer, pose, a0, y0, b1, a0, y0, b0, a0, y1, b0, a0, y1, b1, r, g, b);
		quad(buffer, pose, a1, y0, b0, a1, y0, b1, a1, y1, b1, a1, y1, b0, r, g, b);
		quad(buffer, pose, a0, y1, b0, a1, y1, b0, a1, y1, b1, a0, y1, b1, r, g, b);
		quad(buffer, pose, a0, y0, b1, a1, y0, b1, a1, y0, b0, a0, y0, b0, r, g, b);
	}

	private static void quad(VertexConsumer buffer, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1,
							 float x2, float y2, float z2, float x3, float y3, float z3, int r, int g, int b) {
		buffer.addVertex(pose, x0, y0, z0).setColor(r, g, b, 255);
		buffer.addVertex(pose, x1, y1, z1).setColor(r, g, b, 255);
		buffer.addVertex(pose, x2, y2, z2).setColor(r, g, b, 255);
		buffer.addVertex(pose, x3, y3, z3).setColor(r, g, b, 255);
	}
}
