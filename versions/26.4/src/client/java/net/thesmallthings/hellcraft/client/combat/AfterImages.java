package net.thesmallthings.hellcraft.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.client.render.FxQuads;

import java.util.ArrayList;
import java.util.List;

/**
 * What a rush leaves behind it: pale ghosts of the player in the poses they passed through, fading one after another, and a
 * ring of wind where they broke away. A blow slipped mid-roll leaves one ghost too. For every player seen to rush, drawn by
 * each client; nobody sees their own ghosts from inside in first person, only the ring.
 */
public final class AfterImages {
	private AfterImages() {
	}

	/** Ticks a ghost lasts, and a ring. */
	private static final int LIFE = 11;
	private static final int RING_LIFE = 9;
	private static final int MOST = 40;

	private static final class Ghost {
		final AvatarRenderState state;
		final Vec3 at;
		int age;

		Ghost(AvatarRenderState state, Vec3 at) {
			this.state = state;
			this.at = at;
		}
	}

	private static final class Ring {
		final Vec3 at;
		final Vec3 way;
		int age;

		Ring(Vec3 at, Vec3 way) {
			this.at = at;
			this.way = way;
		}
	}

	private static final class Rusher {
		final AbstractClientPlayer player;
		int left;

		Rusher(AbstractClientPlayer player, int left) {
			this.player = player;
			this.left = left;
		}
	}

	private static final List<Ghost> GHOSTS = new ArrayList<>();
	private static final List<Ring> RINGS = new ArrayList<>();
	private static final List<Rusher> RUSHERS = new ArrayList<>();

	public static int ghosts() {
		return GHOSTS.size();
	}

	/** A player sets off on a rush of so many ticks, that way over the ground. */
	public static void rush(AbstractClientPlayer player, int ticks, double x, double z) {
		RUSHERS.add(new Rusher(player, ticks));
		double d = Math.max(1.0e-3, Math.hypot(x, z));
		Vec3 way = new Vec3(x / d, 0, z / d);
		Vec3 at = player.position().add(way.scale(1.3)).add(0, 0.95, 0);
		RINGS.add(new Ring(at, way));
		RandomSource random = player.getRandom();
		Vec3 side = new Vec3(-way.z, 0, way.x);
		for (int i = 0; i < 26; i++) {
			double a = i * Math.PI * 2 / 26;
			Vec3 out = side.scale(Math.cos(a)).add(0, Math.sin(a), 0);
			Vec3 p = at.add(out.scale(0.9));
			Vec3 v = out.scale(0.10 + random.nextDouble() * 0.06).subtract(way.scale(0.08));
			player.level().addParticle(i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.CLOUD, p.x, p.y, p.z, v.x, v.y, v.z);
		}
	}

	/** One ghost of a player as they are now. */
	public static void leave(AbstractClientPlayer player) {
		Minecraft mc = Minecraft.getInstance();
		if (player.isInvisible() || player == mc.player && mc.options.getCameraType().isFirstPerson()) {
			return;
		}
		if (mc.getEntityRenderDispatcher().extractEntity(player, 1.0f) instanceof AvatarRenderState state) {
			if (GHOSTS.size() >= MOST) {
				GHOSTS.removeFirst();
			}
			GHOSTS.add(new Ghost(state, player.position()));
		}
	}

	public static void clear() {
		GHOSTS.clear();
		RINGS.clear();
		RUSHERS.clear();
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null) {
			clear();
			return;
		}
		GHOSTS.removeIf(g -> ++g.age >= LIFE);
		RINGS.removeIf(r -> ++r.age >= RING_LIFE);
		RUSHERS.removeIf(r -> {
			if (r.player.isRemoved()) {
				return true;
			}
			leave(r.player);
			return --r.left <= 0;
		});
	}

	public static void render(LevelSubmitContext context) {
		if (GHOSTS.isEmpty() && RINGS.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float partial = context.levelState().worldPartialTicks;
		PoseStack poses = context.poseStack();
		for (Ghost g : GHOSTS) {
			float left = 1 - (g.age + partial) / LIFE;
			// one right in front of the camera would fill the view: it thins out there
			float near = (float) Math.clamp((camera.distanceTo(g.at.add(0, 1, 0)) - 1.6) / 3.0, 0.0, 1.0);
			int alpha = (int) (150 * left * left * near);
			if (alpha < 4) {
				continue;
			}
			AvatarRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(g.state);
			PlayerModel model = renderer.getModel();
			poses.pushPose();
			poses.translate(g.at.x - camera.x, g.at.y - camera.y, g.at.z - camera.z);
			// as the player renderer stands its model (LivingEntityRenderer.submit)
			poses.rotate(new org.joml.Quaternionf().rotationY((float) Math.toRadians(180 - g.state.bodyRot)));
			poses.scale(-0.9375f, -0.9375f, 0.9375f);
			poses.translate(0, -1.501f, 0);
			// white-hot nearest the player, cooling to a dull ember behind
			int heat = (int) (90 * (1 - left));
			int tint = alpha << 24 | 255 << 16 | Math.max(0, 238 - heat) << 8 | Math.max(0, 224 - heat * 3 / 2);
			context.submitNodeCollector().submitModel(model, g.state, poses, RenderTypes.entityTranslucentEmissive(FxQuads.WHITE), LightCoordsUtil.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, tint, null, 0);
			poses.popPose();
		}
		if (!RINGS.isEmpty()) {
			List<Ring> rings = List.copyOf(RINGS);
			FxQuads.submit(context.submitNodeCollector(), poses, (pose, buffer) -> {
				for (Ring r : rings) {
					float t = (r.age + partial) / RING_LIFE;
					double radius = 0.5 + 2.1 * Math.sqrt(t);
					double thick = 0.34 * (1 - t) + 0.03;
					band(buffer, pose, r, camera, radius, radius + thick, (int) (190 * (1 - t) * (1 - t)));
					band(buffer, pose, r, camera, radius * 0.72, radius * 0.72 + thick * 0.4, (int) (120 * (1 - t) * (1 - t)));
				}
			});
		}
	}

	/** A flat ring standing across the way of the rush. */
	private static void band(VertexConsumer buffer, PoseStack.Pose pose, Ring r, Vec3 camera, double in, double out, int alpha) {
		int parts = 36;
		for (int i = 0; i < parts; i++) {
			double a = i * Math.PI * 2 / parts;
			double b = (i + 1) * Math.PI * 2 / parts;
			point(buffer, pose, r, camera, a, in, alpha / 4);
			point(buffer, pose, r, camera, a, out, alpha);
			point(buffer, pose, r, camera, b, out, alpha);
			point(buffer, pose, r, camera, b, in, alpha / 4);
		}
	}

	private static void point(VertexConsumer buffer, PoseStack.Pose pose, Ring r, Vec3 camera, double a, double radius, int alpha) {
		double side = Math.cos(a) * radius;
		buffer.addVertex(pose, (float) (r.at.x - r.way.z * side - camera.x), (float) (r.at.y + Math.sin(a) * radius - camera.y),
				(float) (r.at.z + r.way.x * side - camera.z)).setColor(255, 240, 224, alpha);
	}
}
