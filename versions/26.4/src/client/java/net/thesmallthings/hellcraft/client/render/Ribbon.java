package net.thesmallthings.hellcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The streak a blade, a horn or a fist leaves in the air: the strip its edge swept over the last few ticks, brightest
 * where it is now and at its tip, fading away behind it. Fed with where the edge is each frame (in the world); only what
 * moves fast leaves one, so a weapon at rest leaves nothing. Used by the bosses (BossRig) and by players' swings
 * (combat/Trails).
 */
public final class Ribbon {
	private record Edge(float age, double rootX, double rootY, double rootZ, double tipX, double tipY, double tipZ, float strength) {
	}

	/** Pieces drawn between two frames' edges, so a fast swing still bends smoothly. */
	private static final int BETWEEN = 4;

	private final List<Edge> edges = new ArrayList<>();
	private final int rgb;
	private final Form form;
	private final float life;
	/** Tip speeds (blocks a tick) at which it begins to show, and shows fully. */
	private final float from;
	private final float full;
	private final float opacity;

	/**
	 * How a streak looks: how many strands it is made of (a paw's claws leave three, a horn's blow two) and how much of its
	 * width they fill, the colour and width of the bright line along its tip, how ragged its trailing edge is (a flame, broken
	 * water), and how clear its body is (0: only the line).
	 */
	public record Form(int strands, float filled, int tip, float line, float ragged, float body) {
		/** One smooth sheet with a bright tip in the streak's own colour. */
		public static Form plain(int rgb) {
			return new Form(1, 1, pale(rgb), 0.18f, 0, 0.62f);
		}

		private static int pale(int rgb) {
			return ((rgb >> 16 & 0xFF) + 510) / 3 << 16 | ((rgb >> 8 & 0xFF) + 510) / 3 << 8 | ((rgb & 0xFF) + 510) / 3;
		}
	}

	public Ribbon(int rgb, float life, float from, float full, float opacity) {
		this(rgb, Form.plain(rgb), life, from, full, opacity);
	}

	public Ribbon(int rgb, Form form, float life, float from, float full, float opacity) {
		this.rgb = rgb;
		this.form = form;
		this.life = life;
		this.from = from;
		this.full = full;
		this.opacity = opacity;
	}

	public void clear() {
		edges.clear();
	}

	/** Nothing of it is left to see. */
	public boolean over(float age) {
		return edges.isEmpty() || Math.abs(age - edges.getLast().age) > life;
	}

	/** Where the edge is now: its root (nearest the hand) and its tip, in the world. Once a frame. */
	public void add(float age, double rx, double ry, double rz, double tx, double ty, double tz) {
		float strength = 0;
		if (!edges.isEmpty()) {
			Edge last = edges.getLast();
			float dt = age - last.age;
			if (dt <= 0) {
				return;
			}
			double d = Math.sqrt(sq(tx - last.tipX) + sq(ty - last.tipY) + sq(tz - last.tipZ));
			if (dt > 6 || d > 12) {
				// out of sight for a while, or it teleported
				edges.clear();
			} else {
				float now = Math.clamp((float) (d / dt - from) / Math.max(0.01f, full - from), 0, 1);
				strength = last.strength + (now - last.strength) * Math.min(1, dt * 1.2f);
			}
		}
		edges.add(new Edge(age, rx, ry, rz, tx, ty, tz, strength));
		edges.removeIf(e -> age - e.age > life);
	}

	private static double sq(double v) {
		return v * v;
	}

	/** Draws it; the pose stack stands at the world point (x, y, z). */
	public void submit(SubmitNodeCollector collector, PoseStack poseStack, double x, double y, double z, float age) {
		int n = edges.size();
		if (n < 2) {
			return;
		}
		boolean any = false;
		for (Edge e : edges) {
			any |= e.strength > 0.02f;
		}
		if (!any) {
			return;
		}
		List<float[]> strip = new ArrayList<>(n * BETWEEN);
		for (int i = 0; i + 1 < n; i++) {
			Edge a = edges.get(Math.max(0, i - 1));
			Edge b = edges.get(i);
			Edge c = edges.get(i + 1);
			Edge d = edges.get(Math.min(n - 1, i + 2));
			for (int k = 0; k < BETWEEN; k++) {
				strip.add(point(a, b, c, d, k / (float) BETWEEN, x, y, z, age));
			}
		}
		Edge last = edges.getLast();
		strip.add(point(last, last, last, last, 0, x, y, z, age));
		int r = rgb >> 16 & 0xFF;
		int g = rgb >> 8 & 0xFF;
		int bl = rgb & 0xFF;
		FxQuads.submit(collector, poseStack, (pose, buffer) -> {
			for (int i = 0; i + 1 < strip.size(); i++) {
				float[] p = strip.get(i);
				float[] q = strip.get(i + 1);
				if (p[6] < 0.01f && q[6] < 0.01f) {
					continue;
				}
				// each strand is two bands: its body, and a bright line along its outer edge
				for (int k = 0; k < form.strands; k++) {
					float in = k / (float) form.strands;
					float out = in + form.filled / form.strands;
					float edge = out - (out - in) * form.line;
					// a ragged one is torn along its trailing side, more the older it is
					float torn = form.ragged * (edge - in);
					if (form.body > 0) {
						band(buffer, pose, p, q, in + torn * p[7], in + torn * q[7], edge, r, g, bl, 0.0f, form.body);
					}
					band(buffer, pose, p, q, edge, edge, out, form.tip >> 16 & 0xFF, form.tip >> 8 & 0xFF, form.tip & 0xFF, 0.9f, 1.0f);
				}
			}
		});
	}

	private void band(VertexConsumer buffer, PoseStack.Pose pose, float[] p, float[] q, float inP, float inQ, float out, int r, int g, int b, float innerAlpha,
					  float outerAlpha) {
		int p0 = (int) (255 * p[6] * innerAlpha * opacity);
		int p1 = (int) (255 * p[6] * outerAlpha * opacity);
		int q0 = (int) (255 * q[6] * innerAlpha * opacity);
		int q1 = (int) (255 * q[6] * outerAlpha * opacity);
		vertex(buffer, pose, p, inP, r, g, b, p0);
		vertex(buffer, pose, p, out, r, g, b, p1);
		vertex(buffer, pose, q, out, r, g, b, q1);
		vertex(buffer, pose, q, inQ, r, g, b, q0);
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float[] p, float f, int r, int g, int b, int a) {
		Vector3f v = pose.pose().transformPosition(Mth.lerp(f, p[0], p[3]), Mth.lerp(f, p[1], p[4]), Mth.lerp(f, p[2], p[5]), new Vector3f());
		buffer.addVertex(v.x, v.y, v.z).setColor(r, g, b, a);
	}

	private float[] point(Edge a, Edge b, Edge c, Edge d, float t, double x, double y, double z, float age) {
		float when = Mth.lerp(t, b.age, c.age);
		float left = Math.clamp(1 - (age - when) / life, 0, 1);
		return new float[]{
				(float) (curve(a.rootX, b.rootX, c.rootX, d.rootX, t) - x), (float) (curve(a.rootY, b.rootY, c.rootY, d.rootY, t) - y),
				(float) (curve(a.rootZ, b.rootZ, c.rootZ, d.rootZ, t) - z), (float) (curve(a.tipX, b.tipX, c.tipX, d.tipX, t) - x),
				(float) (curve(a.tipY, b.tipY, c.tipY, d.tipY, t) - y), (float) (curve(a.tipZ, b.tipZ, c.tipZ, d.tipZ, t) - z),
				Mth.lerp(t, b.strength, c.strength) * left * left,
				// how far it is torn just here: fixed to the moment it was made, so the tears stay where they are
				(1 - left) * (0.5f + 0.5f * Mth.sin(when * 5.3f) * Mth.cos(when * 2.1f))};
	}

	/** Catmull-Rom from b to c. */
	private static double curve(double a, double b, double c, double d, double t) {
		return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
	}
}
