package net.thesmallthings.hellcraft.client.render.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.thesmallthings.hellcraft.client.render.Ribbon;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What hangs from a boss and what it swings, on top of its keyframes: cloaks, tails, beards, robes and snakes lag behind
 * the body and swing on past it (a damped spring each, driven by how its joint really moves through the world, so they
 * answer the boss's steps, leaps and turns as well as its animations), and horns, fists and blades leave a streak where
 * they pass fast (Ribbon).
 *
 * <p>One per model (it holds the model's joints); each entity's own springs and streaks are in its PoseFlow.
 */
public final class BossRig {
	/** A hanging part: the chain of parts down to it, which way it hangs, how freely (degrees per block a tick). */
	private record Loose(ModelPart[] chain, Vector3f hangs, float gain, float stiffness, float damping, float limit) {
	}

	/** A part that leaves a streak: the chain down to it, and the edge it sweeps, in its own space. */
	private record Edge(ModelPart[] chain, Vector3f root, Vector3f tip) {
	}

	/** One entity's springs and streaks. */
	static final class Motion {
		private float age = Float.NaN;
		private Vector3f[] joints = new Vector3f[0];
		private Vector3f[] turn = new Vector3f[0];
		private Vector3f[] spin = new Vector3f[0];
		private Ribbon[] ribbons = new Ribbon[0];
		private double originX;
		private double originY;
		private double originZ;
	}

	private final List<Loose> loose = new ArrayList<>();
	private final List<Edge> edges = new ArrayList<>();
	private final float scale;
	private int colour = 0xFFFFFF;
	private Ribbon.Form form = Ribbon.Form.plain(0xFFFFFF);
	private float life = 6;
	private float opacity = 0.75f;

	private BossRig(float scale) {
		this.scale = scale;
	}

	/** The rig of this model, drawn at `scale`; a model with nothing loose and nothing to swing gets an empty one. */
	public static BossRig of(String name, ModelPart root, float scale) {
		BossRig rig = new BossRig(scale);
		switch (name) {
			case "minos" -> rig.streak(0xD9B45A, 9f, 0.7f, new Ribbon.Form(1, 1, 0xFFF3C4, 0.08f, 0, 0.7f)) /* a broad smooth sheet of gold */
					.sway(root, "waist/torso/mantle", 60, 0.16f, 0.24f).sway(root, "waist/torso/mantle/mantle_hem", 70, 0.12f, 0.2f)
					.sway(root, "waist/torso/head/jaw/beard", 40, 0.2f, 0.28f).sway(root, "waist/torso/head/jaw/beard/beard_tip", 60, 0.14f, 0.22f)
					.edge(root, "waist/torso/arm_l/forearm_l/hand_l").edge(root, "waist/torso/arm_r/forearm_r/hand_r")
					.edge(root, "coils/tail_1/tail_2/tail_3/tail_4/tail_5/tail_6/tail_7/tail_8");
			case "cerberus" -> rig.streak(0xE04A2A, 4.5f, 0.85f, new Ribbon.Form(3, 0.45f, 0xFFE6D0, 0.4f, 0, 0.8f)) /* three claws */
					.sway(root, "body/tail_1/tail_2", 26, 0.14f, 0.22f).sway(root, "body/tail_1/tail_2/tail_3/tail_4", 34, 0.12f, 0.2f)
					.sway(root, "body/tail_1/tail_2/tail_3/tail_4/tail_5/tail_6", 40, 0.1f, 0.18f)
					.sway(root, "body/neck_left/neck2_left", 14, 0.22f, 0.32f).sway(root, "body/neck_right/neck2_right", 14, 0.22f, 0.32f)
					.edge(root, "body/front_leg_l/front_paw_l").edge(root, "body/front_leg_r/front_paw_r")
					.edge(root, "body/neck_left/neck2_left/head_left/jaw_left").edge(root, "body/neck_mid/neck2_mid/head_mid/jaw_mid")
					.edge(root, "body/neck_right/neck2_right/head_right/jaw_right")
					.edge(root, "body/tail_1/tail_2/tail_3/tail_4/tail_5/tail_6");
			case "plutus" -> rig.streak(0xFFC94A, 5f, 0.8f, new Ribbon.Form(1, 1, 0xFFF6B0, 0.45f, 0, 0.5f)) /* thick and short */
					.sway(root, "body/cloak", 55, 0.14f, 0.22f).sway(root, "body/cloak/cloak_hem", 70, 0.1f, 0.18f).sway(root, "body/belly", 14, 0.3f, 0.2f)
					.edge(root, "body/arm_l/forearm_l/hand_l").edge(root, "body/arm_r/forearm_r/hand_r");
			case "phlegyas" -> rig.streak(0x8FD0B0, 10f, 0.6f, new Ribbon.Form(1, 1, 0xF2FFFF, 0.22f, 0.9f, 0.8f)) /* water that breaks up behind the oar */
					.sway(root, "hips/torso/cloak", 55, 0.14f, 0.22f).sway(root, "hips/torso/cloak/cloak_hem", 70, 0.1f, 0.18f)
					.sway(root, "hips/torso/head/jaw/beard", 40, 0.18f, 0.24f)
					.edge(root, "hips/torso/arm_r/forearm_r/hand_r/oar");
			case "fury" -> {
				rig.streak(0xFF5A3C, 5.5f, 0.9f, new Ribbon.Form(3, 0.2f, 0xFFD0B8, 0.6f, 0, 0.9f)) /* thin scratches */ .sway(root, "body/hem", 60, 0.12f, 0.2f).sway(root, "body/leg_l", 45, 0.14f, 0.22f).sway(root, "body/leg_r", 45, 0.14f, 0.22f)
						.edge(root, "body/torso/arm_l/forearm_l/hand_l").edge(root, "body/torso/arm_r/forearm_r/hand_r");
				for (int i = 0; i < 8; i++) {
					String snake = "body/torso/head/snake_" + i;
					rig.sway(root, snake, 40, 0.16f, 0.2f).sway(root, snake + "/" + "snake_" + i + "_b", 60, 0.12f, 0.16f);
				}
			}
			case "minotaur" -> rig.streak(0xFF7A3A, 6f, 0.8f, new Ribbon.Form(2, 0.55f, 0xFFD9A0, 0.25f, 0.3f, 0.7f)) /* two bands, like a pair of horns */
					.sway(root, "hips/tail", 60, 0.12f, 0.18f).sway(root, "hips/torso/head/right_ear", 40, 0.2f, 0.22f)
					.sway(root, "hips/torso/head/left_ear", 40, 0.2f, 0.22f)
					.edge(root, "hips/torso/head/right_horn").edge(root, "hips/torso/head/left_horn")
					.edge(root, "hips/torso/right_arm/right_forearm").edge(root, "hips/torso/left_arm/left_forearm");
			case "geryon" -> rig.streak(0xC96AE0, 11f, 0.65f, new Ribbon.Form(2, 0.7f, 0xB8FF7A, 0.2f, 0.5f, 0.7f)) /* violet with venom along it */
					.sway(root, "root/chest/seg1/seg2/seg3", 16, 0.14f, 0.24f).sway(root, "root/chest/seg1/seg2/seg3/seg4/tail", 26, 0.12f, 0.2f)
					.edge(root, "root/chest/seg1/seg2/seg3/seg4/tail/sting").edge(root, "root/chest/right_paw").edge(root, "root/chest/left_paw");
			case "vulcan" -> rig.streak(0xFF9A2E, 5f, 0.95f, new Ribbon.Form(1, 1, 0xFFFFFF, 0.3f, 0.5f, 0.8f)) /* white-hot at the edge */
					.sway(root, "hips/torso/left_arm/left_forearm/chain", 70, 0.1f, 0.14f)
					.edge(root, "hips/torso/right_arm/right_forearm/hammer").edge(root, "hips/torso/left_arm/left_forearm/chain");
			case "seraph" -> {
				rig.streak(0xFFE9A0, 9f, 0.65f, new Ribbon.Form(5, 0.75f, 0xFFFFFF, 0.25f, 0, 0.7f)) /* a wing: five feathers */ .sway(root, "root/body/right_foot_wing", 24, 0.14f, 0.2f).sway(root, "root/body/left_foot_wing", 24, 0.14f, 0.2f)
						.sway(root, "root/body/chest/right_wing/right_wing_tip", 22, 0.14f, 0.2f)
						.sway(root, "root/body/chest/left_wing/left_wing_tip", 22, 0.14f, 0.2f)
						.edge(root, "root/body/chest/right_wing/right_wing_tip").edge(root, "root/body/chest/left_wing/left_wing_tip")
						.edge(root, "root/body/chest/right_arm/right_forearm").edge(root, "root/body/chest/left_arm/left_forearm");
			}
			case "fallen_seraph" -> {
				rig.streak(0xBFE0FF, 7f, 1f, new Ribbon.Form(1, 1, 0xFFFFFF, 0.07f, 0, 0.16f)) /* a hair-thin cut */ .edge(root, "root/body/torso/blade");
				for (int i = 0; i < 3; i++) {
					rig.sway(root, "root/body/torso/right_wing" + i, 20, 0.14f, 0.22f).sway(root, "root/body/torso/left_wing" + i, 20, 0.14f, 0.22f);
				}
			}
			case "emperor" -> rig.streak(0xA8D8FF, 8f, 0.7f, new Ribbon.Form(4, 0.6f, 0xFFFFFF, 0.3f, 1, 0.6f)) /* shards of ice */ .edge(root, "root/upper/right_arm").edge(root, "root/upper/left_arm");
			case "cyclops" -> rig.streak(0xB89878, 7f, 0.45f, new Ribbon.Form(1, 1, 0xE8D8C0, 0.05f, 1, 0.9f)) /* dust */ .edge(root, "hips/torso/right_arm/right_forearm/maul");
			case "farinata" -> rig.streak(0xFF8A3C, 9f, 0.85f, new Ribbon.Form(1, 1, 0xFFF08A, 0.12f, 1, 0.9f)) /* a sheet of torn flame */ .edge(root, "body/torso/right_arm/right_forearm").edge(root, "body/torso/left_arm/left_forearm");
			default -> {
			}
		}
		return rig;
	}

	/** How its streaks look (Ribbon.Form), how long they last (ticks) and how solid they are: every boss has its own. */
	private BossRig streak(int rgb, float life, float opacity, Ribbon.Form form) {
		this.colour = rgb;
		this.life = life;
		this.opacity = opacity;
		this.form = form;
		return this;
	}

	private static ModelPart[] chain(ModelPart root, String path) {
		String[] names = path.split("/");
		ModelPart[] out = new ModelPart[names.length + 1];
		out[0] = root;
		for (int i = 0; i < names.length; i++) {
			// throws with the part's name if a model was remade without it: the client test loads every renderer
			out[i + 1] = out[i].getChild(names[i]);
		}
		return out;
	}

	private BossRig sway(ModelPart root, String path, float degrees, float stiffness, float damping) {
		ModelPart[] chain = chain(root, path);
		Vector3f middle = middle(chain[chain.length - 1]);
		if (middle.length() > 0.01f) {
			loose.add(new Loose(chain, middle.normalize(), degrees * Mth.DEG_TO_RAD, stiffness, damping, Math.min(0.9f, degrees * Mth.DEG_TO_RAD)));
		}
		return this;
	}

	/** Which way a part reaches from its joint: the middle of its boxes (and of the parts it carries). */
	private static Vector3f middle(ModelPart part) {
		Vector3f sum = new Vector3f();
		int[] n = {0};
		PoseStack at = new PoseStack();
		// from the part's own joint, whatever its resting turn
		float[] was = {part.x, part.y, part.z, part.xRot, part.yRot, part.zRot};
		part.setPos(0, 0, 0);
		part.setRotation(0, 0, 0);
		part.visit(at, (pose, path, index, cube) -> {
			sum.add(pose.pose().transformPosition((cube.minX + cube.maxX) / 32, (cube.minY + cube.maxY) / 32, (cube.minZ + cube.maxZ) / 32, new Vector3f()));
			n[0]++;
		});
		part.setPos(was[0], was[1], was[2]);
		part.setRotation(was[3], was[4], was[5]);
		return n[0] == 0 ? sum : sum.div(n[0]);
	}

	/** The far end of a part's boxes leaves a streak, from there halfway back to its joint. */
	private BossRig edge(ModelPart root, String path) {
		ModelPart[] chain = chain(root, path);
		ModelPart part = chain[chain.length - 1];
		List<Vector3f> corners = new ArrayList<>();
		float[] was = {part.x, part.y, part.z, part.xRot, part.yRot, part.zRot};
		part.setPos(0, 0, 0);
		part.setRotation(0, 0, 0);
		part.visit(new PoseStack(), (pose, p, index, cube) -> {
			for (int i = 0; i < 8; i++) {
				corners.add(pose.pose().transformPosition(((i & 1) == 0 ? cube.minX : cube.maxX) / 16, ((i & 2) == 0 ? cube.minY : cube.maxY) / 16,
						((i & 4) == 0 ? cube.minZ : cube.maxZ) / 16, new Vector3f()));
			}
		});
		part.setPos(was[0], was[1], was[2]);
		part.setRotation(was[3], was[4], was[5]);
		float far = 0;
		for (Vector3f c : corners) {
			far = Math.max(far, c.length());
		}
		Vector3f tip = new Vector3f();
		int n = 0;
		for (Vector3f c : corners) {
			if (c.length() > far * 0.9f) {
				tip.add(c);
				n++;
			}
		}
		if (n > 0) {
			tip.div(n);
			edges.add(new Edge(chain, new Vector3f(tip).mul(0.35f), tip));
		}
		return this;
	}

	// ------------------------------------------------------------------ every frame

	/** Call after the pose is set and blended: hangs the loose parts and marks where the edges are. */
	void apply(FlowingRenderState state) {
		if (loose.isEmpty() && edges.isEmpty()) {
			return;
		}
		Motion m = state.flow.motion;
		float dt = state.ageInTicks - m.age;
		boolean fresh = Float.isNaN(m.age) || dt < 0 || dt > 6 || m.joints.length != loose.size() || m.ribbons.length != edges.size();
		if (fresh) {
			m.joints = new Vector3f[loose.size()];
			m.turn = vectors(loose.size());
			m.spin = vectors(loose.size());
			m.ribbons = new Ribbon[edges.size()];
			for (int i = 0; i < m.ribbons.length; i++) {
				m.ribbons[i] = new Ribbon(colour, form, life, 0.38f, 1.1f, opacity);
			}
			m.originX = state.x;
			m.originY = state.y;
			m.originZ = state.z;
		}
		boolean step = fresh || dt > 0;
		Matrix4f body = step ? body(state, m) : null;
		for (int i = 0; i < loose.size(); i++) {
			Loose l = loose.get(i);
			ModelPart part = l.chain[l.chain.length - 1];
			if (step) {
				Matrix4f parent = down(new Matrix4f(body), l.chain, l.chain.length - 1);
				Vector3f joint = parent.transformPosition(part.x / 16, part.y / 16, part.z / 16, new Vector3f());
				if (m.joints[i] != null && dt > 0) {
					Vector3f move = new Vector3f(joint).sub(m.joints[i]).div(dt);
					if (move.length() > 3) {
						// a teleport
						move.zero();
					}
					// how the air drags it, in the parent's own space, turned into a turn about its joint
					parent.invert(new Matrix4f()).transformDirection(move).mul(-scaleOf(parent) * l.gain);
					Vector3f want = new Vector3f(l.hangs).cross(move);
					limit(want, l.limit);
					spring(m.turn[i], m.spin[i], want, l, dt);
				}
				m.joints[i] = joint;
			}
			part.xRot += m.turn[i].x;
			part.yRot += m.turn[i].y;
			part.zRot += m.turn[i].z;
		}
		if (step) {
			for (int i = 0; i < edges.size(); i++) {
				Edge e = edges.get(i);
				Matrix4f at = down(new Matrix4f(body), e.chain, e.chain.length);
				Vector3f root = at.transformPosition(e.root, new Vector3f());
				Vector3f tip = at.transformPosition(e.tip, new Vector3f());
				m.ribbons[i].add(state.ageInTicks, m.originX + root.x, m.originY + root.y, m.originZ + root.z, m.originX + tip.x, m.originY + tip.y,
						m.originZ + tip.z);
			}
			m.age = state.ageInTicks;
		}
	}

	private static float scaleOf(Matrix4f m) {
		return m.getColumn(1, new org.joml.Vector4f()).length();
	}

	/** The spring over dt ticks, in small steps so a slow frame can't blow it up. */
	private static void spring(Vector3f at, Vector3f speed, Vector3f want, Loose l, float dt) {
		int steps = Mth.ceil(dt / 0.25f);
		float h = dt / steps;
		for (int s = 0; s < steps; s++) {
			Vector3f pull = new Vector3f(want).sub(at).mul(l.stiffness).sub(new Vector3f(speed).mul(l.damping));
			speed.add(pull.mul(h));
			at.add(new Vector3f(speed).mul(h));
		}
		limit(at, l.limit * 1.3f);
	}

	private static void limit(Vector3f v, float most) {
		float len = v.length();
		if (len > most) {
			v.mul(most / len);
		}
	}

	private static Vector3f[] vectors(int n) {
		Vector3f[] out = new Vector3f[n];
		for (int i = 0; i < n; i++) {
			out[i] = new Vector3f();
		}
		return out;
	}

	private static Matrix4f down(Matrix4f m, ModelPart[] chain, int count) {
		for (int i = 0; i < count; i++) {
			ModelPart p = chain[i];
			m.translate(p.x / 16, p.y / 16, p.z / 16).rotateZYX(p.zRot, p.yRot, p.xRot).scale(p.xScale, p.yScale, p.zScale);
		}
		return m;
	}

	/** From the model's space to the world (from the entity's first spot), as LivingEntityRenderer places it. */
	private Matrix4f body(FlowingRenderState state, Motion m) {
		Matrix4f at = new Matrix4f().translate((float) (state.x - m.originX), (float) (state.y - m.originY), (float) (state.z - m.originZ));
		at.scale(state.scale).rotateY((180 - state.bodyRot) * Mth.DEG_TO_RAD).scale(-1, -1, 1);
		return at.rotateX(state.flow.pitch() * Mth.DEG_TO_RAD).rotateZ(state.flow.bank() * Mth.DEG_TO_RAD).scale(scale).translate(0, -1.501f, 0);
	}

	/** Leans the whole body into its movement: call from the renderer's scale(), before scaling. */
	static void lean(FlowingRenderState state, PoseStack poseStack) {
		if (state.flow != null) {
			poseStack.rotateDegrees(Axis.XP, state.flow.pitch());
			poseStack.rotateDegrees(Axis.ZP, state.flow.bank());
		}
	}

	/** Draws the streaks: call from the renderer's submit(), with the pose stack at the entity. */
	static void submit(FlowingRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
		if (state.flow == null || state.isInvisible) {
			return;
		}
		for (Ribbon r : state.flow.motion.ribbons) {
			r.submit(collector, poseStack, state.x, state.y, state.z, state.ageInTicks);
		}
	}
}
