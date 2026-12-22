package net.thesmallthings.hellcraft.client.danger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.client.render.FxQuads;
import net.thesmallthings.hellcraft.hazard.BlowStyle;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.DangerPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * The clean shape of a blow as it lands (Impacts). Every boss's is its own (BlowStyle, drawn in StyledShapes: coins, fangs,
 * feathers, ice). Hell's lesser monsters share the plain ones here: a white blow is a crescent of light that sweeps across its
 * wedge at chest height, a red one a low wall of ember that rolls out from where it struck, a purple one the same in violet.
 * Drawn flat and gone in a moment, so the boss stays in plain sight behind its own blow.
 */
public final class BlowShapes {
	private BlowShapes() {
	}

	private static final int LIFE = 9;
	private static final int[] COLOURS = {0xFF7A2A, 0xFFFFFF, 0xB858FF};

	static final class Shape {
		final DangerPayload mark;
		final BlowStyle style;
		final double x;
		final double z;
		/** Every other crescent leans the other way, as a second cut would. */
		final float lean;
		/** Its own dice, the same every frame. */
		final long seed;
		int age;

		Shape(DangerPayload mark, double x, double z, float lean) {
			this.mark = mark;
			this.x = x;
			this.z = z;
			this.lean = lean;
			style = BlowStyle.of(mark.style());
			seed = (long) (Math.random() * 1.0e9);
		}
	}

	private static final List<Shape> SHAPES = new ArrayList<>();
	private static boolean other;

	static void land(DangerPayload p, double x, double z) {
		other = !other;
		SHAPES.add(new Shape(p, x, z, other ? 0.22f : -0.22f));
	}

	/** How many blows of this style show now (for the client test). */
	public static int showing(BlowStyle style) {
		return (int) SHAPES.stream().filter(s -> s.style == style).count();
	}

	static void tick() {
		SHAPES.removeIf(s -> ++s.age >= (s.style == BlowStyle.PLAIN ? LIFE : StyledShapes.life(s.style)));
	}

	static void clear() {
		SHAPES.clear();
	}

	static void render(LevelSubmitContext context) {
		if (SHAPES.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float partial = context.levelState().worldPartialTicks;
		PoseStack poses = context.poseStack();
		List<Shape> now = List.copyOf(SHAPES);
		FxQuads.submit(context.submitNodeCollector(), poses, (pose, buffer) -> {
			for (Shape s : now) {
				if (s.style == BlowStyle.PLAIN) {
					draw(new Pen(buffer, pose, camera, COLOURS[Math.min(COLOURS.length - 1, s.mark.colour())]), s, s.age + partial);
				} else {
					new StyledShapes(buffer, pose, camera, s, s.age + partial).draw();
				}
			}
		});
	}

	private static void draw(Pen pen, Shape s, float age) {
		DangerPayload p = s.mark;
		float fade = Math.clamp(1 - age / LIFE, 0f, 1f);
		switch (Danger.Shape.values()[p.shape()]) {
			case CONE -> {
				if (p.colour() == 0) {
					// a red wedge: the wall of ember, only that way
					wall(pen, s, age, p.angle() - p.width(), p.angle() + p.width(), fade);
				} else {
					crescent(pen, s, age, fade);
				}
			}
			case CIRCLE, RING -> wall(pen, s, age, 0, Math.PI * 2, fade);
			case LINE -> line(pen, s, age, fade);
			default -> {
			}
		}
	}

	/** A crescent that opens across the wedge in three ticks, widest in its middle, its leading edge brightest. */
	private static void crescent(Pen pen, Shape s, float age, float fade) {
		DangerPayload p = s.mark;
		int parts = 26;
		float swept = Math.min(1, (age + 0.6f) / 3f);
		double way = Math.signum(s.lean);
		for (int i = 0; i < parts; i++) {
			float a = i / (float) parts;
			float b = (i + 1) / (float) parts;
			if (a > swept) {
				break;
			}
			// brighter the nearer the blade's front
			float trail = Math.clamp(1 - (swept - b) * 0.75f, 0f, 1f);
			int alpha = (int) (235 * fade * fade * trail);
			double ra = p.angle() + way * (a * 2 - 1) * p.width();
			double rb = p.angle() + way * (Math.min(b, swept) * 2 - 1) * p.width();
			crescentPart(pen, s, ra, rb, a, b, 0.0f, 0.82f, alpha / 12, alpha / 2);
			crescentPart(pen, s, ra, rb, a, b, 0.82f, 1.0f, alpha, alpha);
		}
	}

	private static void crescentPart(Pen pen, Shape s, double ra, double rb, float a, float b, float in, float out, int alphaIn, int alphaOut) {
		double size = s.mark.size() * 0.96;
		double thickA = size * 0.42 * Math.sin(Math.PI * Math.clamp(a, 0.02f, 0.98f));
		double thickB = size * 0.42 * Math.sin(Math.PI * Math.clamp(b, 0.02f, 0.98f));
		double y = s.mark.y() + 1.25;
		pen.at(s.x, y + lean(s, a), s.z, ra, size - thickA * (1 - in), alphaIn);
		pen.at(s.x, y + lean(s, a), s.z, ra, size - thickA * (1 - out), alphaOut);
		pen.at(s.x, y + lean(s, b), s.z, rb, size - thickB * (1 - out), alphaOut);
		pen.at(s.x, y + lean(s, b), s.z, rb, size - thickB * (1 - in), alphaIn);
	}

	private static double lean(Shape s, float along) {
		return (along * 2 - 1) * Math.abs(s.lean) * s.mark.size() * 0.6;
	}

	/** A low wall that rolls outward from the heart of a circle (or along the band of a ring) and sinks as it goes. */
	private static void wall(Pen pen, Shape s, float age, double from, double to, float fade) {
		DangerPayload p = s.mark;
		boolean ring = Danger.Shape.values()[p.shape()] == Danger.Shape.RING;
		float t = Math.min(1, age / (LIFE - 1f));
		double run = 1 - (1 - t) * (1 - t);
		double start = ring ? p.width() : p.size() * 0.35;
		double radius = start + (p.size() * 1.08 - start) * run;
		double high = (0.5 + Math.min(1.3, p.size() * 0.16)) * (1 - t * 0.75);
		int alpha = (int) (210 * fade);
		int parts = (int) Math.ceil(44 * (to - from) / (Math.PI * 2));
		for (int i = 0; i < parts; i++) {
			double a = from + (to - from) * i / parts;
			double b = from + (to - from) * (i + 1) / parts;
			double y = p.y() + 0.06;
			// the wall, bright at its foot and gone at its top, leaning outward
			pen.at(s.x, y, s.z, a, radius, alpha);
			pen.at(s.x, y + high, s.z, a, radius + high * 0.45, 0);
			pen.at(s.x, y + high, s.z, b, radius + high * 0.45, 0);
			pen.at(s.x, y, s.z, b, radius, alpha);
			// and the light it throws on the floor behind it
			double behind = Math.max(0, radius - p.size() * 0.3 * (1 - t) - 0.15);
			pen.at(s.x, y, s.z, a, behind, 0);
			pen.at(s.x, y, s.z, a, radius, alpha * 2 / 3);
			pen.at(s.x, y, s.z, b, radius, alpha * 2 / 3);
			pen.at(s.x, y, s.z, b, behind, 0);
		}
	}

	/** Along a line: two low walls that part from its middle, and a bright seam between them. */
	private static void line(Pen pen, Shape s, float age, float fade) {
		DangerPayload p = s.mark;
		double run = Math.min(1, (age + 1) / 3.5);
		double open = p.width() * Math.min(1, age / 5f);
		double seam = p.width() * 0.16 * fade;
		double length = p.size() * run;
		int alpha = (int) (215 * fade);
		double y = p.y() + 0.08;
		for (int side = -1; side <= 1; side += 2) {
			pen.along(s, p.angle(), 0, open * side, y, alpha);
			pen.along(s, p.angle(), 0, open * side * 1.25, y + 0.9 * fade, 0);
			pen.along(s, p.angle(), length, open * side * 1.25, y + 0.9 * fade, 0);
			pen.along(s, p.angle(), length, open * side, y, alpha);
		}
		pen.along(s, p.angle(), 0, -seam, y + 0.03, alpha);
		pen.along(s, p.angle(), 0, seam, y + 0.03, alpha);
		pen.along(s, p.angle(), length, seam, y + 0.03, alpha);
		pen.along(s, p.angle(), length, -seam, y + 0.03, alpha);
	}

	/** Writes vertices in one colour, placed in the world. */
	private record Pen(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, int rgb) {
		void at(double x, double y, double z, double angle, double radius, int alpha) {
			put(x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius, alpha);
		}

		void along(Shape s, double angle, double far, double across, double y, int alpha) {
			put(s.x + Math.cos(angle) * far - Math.sin(angle) * across, y, s.z + Math.sin(angle) * far + Math.cos(angle) * across, alpha);
		}

		private void put(double x, double y, double z, int alpha) {
			buffer.addVertex(pose, (float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z))
					.setColor(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, Math.clamp(alpha, 0, 255));
		}
	}
}
