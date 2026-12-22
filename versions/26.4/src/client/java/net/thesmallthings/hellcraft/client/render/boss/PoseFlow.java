package net.thesmallthings.hellcraft.client.render.boss;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Keeps a body with keyframe animations moving as one body: whenever it changes what it is doing (a blow after a blow, a
 * blow after its walk, a stagger, back to breathing), the new animation starts from the pose the body is in, and from the
 * speed its limbs are moving at, and settles into its own keys over a few ticks. Without it every change is a jump cut.
 *
 * <p>It is "inertialization": at a change, the difference between the pose on screen and the new animation's pose is kept,
 * with how fast it was changing, and let die away along a fifth-degree curve that starts at that speed and ends at rest.
 * The new animation runs on time underneath, so blows still land on their events.
 *
 * <p>One is kept per entity (client side). {@link #turn} smooths the body's turning the same way (the server turns a boss
 * at once when it picks a target) and leans it into its movement.
 */
public final class PoseFlow {
	private static final Map<Entity, PoseFlow> ALL = new WeakHashMap<>();
	private static final int CHANNELS = 9;
	/** How long a change takes to die away, in ticks: into a blow, and back to walking or breathing. */
	private static final float INTO_ACT = 5.0f;
	private static final float INTO_REST = 9.0f;
	/** A gap in the drawing longer than this (it was out of sight): start afresh. */
	private static final float LOST = 6.0f;
	/** How fast the drawn body catches up with where the server turned it, per tick (the share left over). */
	private static final float TURN_LAG = 0.42f;

	private long key;
	private float age = Float.NaN;
	private float agePrior = Float.NaN;
	/** Frames drawn since it started afresh, and the ticks between the last two (for how fast its limbs move). */
	private int frames;
	private float gap = 1;
	/** The pose drawn now and the one drawn before it. */
	private float[] now = new float[0];
	private float[] before = new float[0];
	/** What is left of the last change: where it began and how fast it moved. */
	private float[] offset = new float[0];
	private float[] speed = new float[0];
	private float changedAt;
	private float fade;
	private boolean fading;

	private float turnAge = Float.NaN;
	private float yaw;
	private float pitch;
	private float bank;
	private double lastX;
	private double lastZ;
	/** Its hanging parts and the streaks of what it swings (BossRig). */
	final BossRig.Motion motion = new BossRig.Motion();

	private PoseFlow() {
	}

	/** This entity's own. */
	public static PoseFlow of(Entity entity) {
		return ALL.computeIfAbsent(entity, e -> new PoseFlow());
	}

	/**
	 * Call in extractRenderState: gives the state its flow, and says what the body is doing. `hurt`, `idle` and `walk` are
	 * those animations' places in `states` (-1: it has none): they lie under its blows, or over them.
	 */
	public static void extract(LivingEntity entity, FlowingRenderState state, AnimationState[] states, int hurt, int idle, int walk, boolean turns) {
		state.flow = of(entity);
		state.busy = false;
		long key = entity.walkAnimation.speed() > 0.05f ? 7 : 3;
		for (int i = 0; i < states.length; i++) {
			if (i == hurt || !states[i].isStarted()) {
				continue;
			}
			state.busy |= i != idle && i != walk;
			key = mix(key, i, states[i], state.ageInTicks);
		}
		state.doing = key;
		if (turns) {
			state.flow.turn(state);
		}
	}

	/** Adds one running animation to what it is doing: the tick it started on tells one swing from the next of its kind. */
	public static long mix(long key, int i, AnimationState state, float age) {
		long started = Math.round(age - state.getTimeInMillis(age) / 50.0);
		return key * 1_000_003L + (i + 1) * 8191L + started;
	}

	/** Call last in setupAnim: carries the pose on from the last one, then hangs what is loose on it. */
	public static void settle(FlowingRenderState state, List<ModelPart> parts, @Nullable BossRig rig) {
		if (state.flow == null) {
			return;
		}
		state.flow.blend(parts, state.ageInTicks, state.doing, state.busy);
		if (rig != null) {
			rig.apply(state);
		}
	}

	/**
	 * Call last in setupAnim, with the model's parts posed by its animations: moves each part from there to the pose that
	 * carries on from what was drawn before. Safe to call many times for one frame (each layer poses the model again).
	 */
	public void blend(List<ModelPart> parts, float ageInTicks, long doing, boolean acting) {
		int n = parts.size() * CHANNELS;
		float dt = ageInTicks - age;
		boolean fresh = now.length != n || Float.isNaN(age) || dt < 0 || dt > LOST;
		if (fresh) {
			now = new float[n];
			before = new float[n];
			offset = new float[n];
			speed = new float[n];
			fading = false;
			key = doing;
			agePrior = Float.NaN;
			frames = 1;
		} else if (dt > 0) {
			float[] swap = before;
			before = now;
			now = swap;
			gap = Math.max(0.05f, age - agePrior);
			agePrior = age;
			frames++;
		}
		if (!fresh && dt > 0 && doing != key) {
			key = doing;
			change(parts, ageInTicks, acting ? INTO_ACT : INTO_REST);
		}
		age = ageInTicks;
		float t = ageInTicks - changedAt;
		if (fading && t >= fade) {
			fading = false;
		}
		for (int p = 0; p < parts.size(); p++) {
			ModelPart part = parts.get(p);
			int o = p * CHANNELS;
			if (fading) {
				part.x += left(o, t);
				part.y += left(o + 1, t);
				part.z += left(o + 2, t);
				part.xRot += left(o + 3, t);
				part.yRot += left(o + 4, t);
				part.zRot += left(o + 5, t);
				part.xScale += left(o + 6, t);
				part.yScale += left(o + 7, t);
				part.zScale += left(o + 8, t);
			}
			read(part, now, o);
		}
	}

	/** The animation changed: keep how far, and how fast, the drawn pose is moving away from the new one. */
	private void change(List<ModelPart> parts, float ageInTicks, float ticks) {
		// `before` holds the last frame drawn; `now` is the one before that, about to be overwritten
		boolean moving = frames > 2;
		float[] raw = new float[CHANNELS];
		for (int p = 0; p < parts.size(); p++) {
			int o = p * CHANNELS;
			read(parts.get(p), raw, 0);
			for (int c = 0; c < CHANNELS; c++) {
				boolean angle = c >= 3 && c < 6;
				float d = before[o + c] - raw[c];
				float v = moving ? (before[o + c] - now[o + c]) / gap : 0;
				if (angle) {
					d = wrap(d);
					v = moving ? Math.clamp(wrap(before[o + c] - now[o + c]) / gap, -0.6f, 0.6f) : 0;
				}
				offset[o + c] = d;
				speed[o + c] = v;
			}
		}
		changedAt = ageInTicks;
		fade = ticks;
		fading = true;
	}

	private static float wrap(float a) {
		a %= Mth.TWO_PI;
		return a > Mth.PI ? a - Mth.TWO_PI : a < -Mth.PI ? a + Mth.TWO_PI : a;
	}

	private float left(int i, float t) {
		return decay(offset[i], speed[i], t, fade);
	}

	/**
	 * An offset x0 moving at v0 dying away to nothing, at rest, after t1: the fifth-degree curve that starts with both and
	 * never overshoots.
	 */
	static float decay(float x0, float v0, float t, float t1) {
		if (t <= 0) {
			return x0;
		}
		if (Math.abs(x0) < 1.0e-5f || t >= t1) {
			return 0;
		}
		float sign = x0 < 0 ? -1 : 1;
		x0 *= sign;
		// moving further away: start from rest instead, or the limb would swing off
		v0 = Math.min(0, v0 * sign);
		if (v0 < 0) {
			t1 = Math.min(t1, -5 * x0 / v0);
			if (t >= t1) {
				return 0;
			}
		}
		float a0 = Math.max(0, (-8 * v0 * t1 - 20 * x0) / (t1 * t1));
		float t2 = t1 * t1;
		float a = -(a0 * t2 + 6 * v0 * t1 + 12 * x0) / (2 * t2 * t2 * t1);
		float b = (3 * a0 * t2 + 16 * v0 * t1 + 30 * x0) / (2 * t2 * t2);
		float c = -(3 * a0 * t2 + 12 * v0 * t1 + 20 * x0) / (2 * t2 * t1);
		return sign * (((((a * t + b) * t + c) * t + a0 / 2) * t + v0) * t + x0);
	}

	private static void read(ModelPart part, float[] into, int o) {
		into[o] = part.x;
		into[o + 1] = part.y;
		into[o + 2] = part.z;
		into[o + 3] = part.xRot;
		into[o + 4] = part.yRot;
		into[o + 5] = part.zRot;
		into[o + 6] = part.xScale;
		into[o + 7] = part.yScale;
		into[o + 8] = part.zScale;
	}

	// ------------------------------------------------------------------ turning and leaning

	/**
	 * Call in extractRenderState: the drawn body swings round after where the server faced it instead of snapping there (its
	 * head gets there first), and leans into its steps and turns.
	 */
	public void turn(LivingEntityRenderState state) {
		if (state.deathTime > 0) {
			pitch = 0;
			bank = 0;
			return;
		}
		float dt = state.ageInTicks - turnAge;
		if (Float.isNaN(turnAge) || dt < 0 || dt > LOST) {
			yaw = state.bodyRot;
			pitch = 0;
			bank = 0;
		} else if (dt > 0) {
			float delta = Mth.wrapDegrees(state.bodyRot - yaw);
			float step = delta * (1 - (float) Math.pow(TURN_LAG, dt));
			yaw += step;
			double vx = (state.x - lastX) / dt;
			double vz = (state.z - lastZ) / dt;
			float rad = yaw * Mth.DEG_TO_RAD;
			// its own forward and left, from its yaw
			float forward = (float) (-Mth.sin(rad) * vx + Mth.cos(rad) * vz);
			float left = (float) (Mth.cos(rad) * vx + Mth.sin(rad) * vz);
			if (Math.abs(forward) > 3 || Math.abs(left) > 3) {
				// a teleport, not a step
				forward = 0;
				left = 0;
			}
			float ease = 1 - (float) Math.pow(0.8f, dt);
			pitch += (Math.clamp(forward * 22, -7, 11) - pitch) * ease;
			bank += (Math.clamp(left * 26 - step / dt * 0.5f, -8, 8) - bank) * ease;
		}
		turnAge = state.ageInTicks;
		lastX = state.x;
		lastZ = state.z;
		state.yRot = Math.clamp(Mth.wrapDegrees(state.yRot + Mth.wrapDegrees(state.bodyRot - yaw)), -85, 85);
		state.bodyRot = yaw;
	}

	/** Degrees it leans forward (into its steps). */
	public float pitch() {
		return pitch;
	}

	/** Degrees it leans to its left. */
	public float bank() {
		return bank;
	}
}
