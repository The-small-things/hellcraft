package net.thesmallthings.hellcraft.client.danger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.hazard.BlowStyle;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.DangerPayload;

/**
 * Every boss's own look for a blow that lands (BlowStyle): Plutus's burst into coins, Cerberus's snap shut like jaws, the
 * Emperor's drive ice up out of the floor. Each is one drawing that fits any shape of mark, because it is laid out by
 * {@link #at}: how far across the blow (u) and how far out along it (f), whatever its shape is. One of these is made for each
 * blow each frame.
 */
final class StyledShapes {
	private final VertexConsumer buffer;
	private final PoseStack.Pose pose;
	private final Vec3 camera;
	private final BlowShapes.Shape shape;
	private final DangerPayload p;
	private final Danger.Shape kind;
	/** Ticks since it landed. */
	private final float age;
	/** How far through its time it is, 0 to 1. */
	private final float t;
	private final RandomSource random;
	/** The mark's own colour, for the heart of the blow: white, or the red or violet of the warning. */
	private final int warned;

	StyledShapes(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, BlowShapes.Shape shape, float age) {
		this.buffer = buffer;
		this.pose = pose;
		this.camera = camera;
		this.shape = shape;
		this.p = shape.mark;
		this.kind = Danger.Shape.values()[p.shape()];
		this.age = age;
		this.t = Math.min(1, age / life(shape.style));
		this.random = RandomSource.create(shape.seed);
		this.warned = switch (p.colour()) {
			case 0 -> 0xFF5A20;
			case 1 -> 0xFFFFFF;
			default -> 0xB858FF;
		};
	}

	/** How long a style's shape stays (ticks). */
	static int life(BlowStyle style) {
		return switch (style) {
			case TALON, STAR -> 10;
			case BEAST -> 12;
			case JUDGE, BULL, SERPENT -> 15;
			case WATER, WINGS, ROCK -> 17;
			case HERESY, FORGE -> 20;
			case GOLD, ICE -> 26;
			default -> 9;
		};
	}

	void draw() {
		if (kind == Danger.Shape.CLEAR) {
			return;
		}
		switch (shape.style) {
			case JUDGE -> rings();
			case BEAST -> fangs();
			case GOLD -> coins();
			case WATER -> wave();
			case TALON -> scratches();
			case HERESY -> flames();
			case BULL -> furrows();
			case SERPENT -> coil();
			case FORGE -> sparks();
			case WINGS -> feathers();
			case ROCK -> slabs();
			case STAR -> cuts();
			case ICE -> spikes();
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ where things are

	private boolean round() {
		return kind == Danger.Shape.CIRCLE || kind == Danger.Shape.RING;
	}

	/** A point of the blow: u across it (0 to 1; all the way round a circle), f out along it (0 to 1), h above the floor. */
	private Vec3 at(double u, double f, double h) {
		double y = p.y() + h;
		switch (kind) {
			case LINE -> {
				double across = (u * 2 - 1) * p.width();
				double far = f * p.size();
				double c = Math.cos(p.angle());
				double s = Math.sin(p.angle());
				return new Vec3(shape.x + c * far - s * across, y, shape.z + s * far + c * across);
			}
			case CONE -> {
				double a = p.angle() + (u * 2 - 1) * p.width();
				double r = f * p.size();
				return new Vec3(shape.x + Math.cos(a) * r, y, shape.z + Math.sin(a) * r);
			}
			default -> {
				double a = u * Math.PI * 2 + p.angle();
				double r = kind == Danger.Shape.RING ? Mth.lerp(f, p.width(), p.size()) : f * p.size();
				return new Vec3(shape.x + Math.cos(a) * r, y, shape.z + Math.sin(a) * r);
			}
		}
	}

	/** Which way is outward at a point of the blow, level. */
	private Vec3 out(double u) {
		double a = switch (kind) {
			case LINE -> p.angle();
			case CONE -> p.angle() + (u * 2 - 1) * p.width();
			default -> u * Math.PI * 2 + p.angle();
		};
		return new Vec3(Math.cos(a), 0, Math.sin(a));
	}

	/** How wide the blow is at f, in blocks. */
	private double span(double f) {
		return switch (kind) {
			case LINE -> p.width() * 2;
			case CONE -> f * p.size() * p.width() * 2;
			case RING -> Mth.lerp(f, p.width(), p.size()) * Math.PI * 2;
			default -> f * p.size() * Math.PI * 2;
		};
	}

	/** How many pieces, one every `every` blocks across the blow at f. */
	private int count(double f, double every, int least, int most) {
		return Math.clamp((int) Math.round(span(f) / every), least, most);
	}

	private double dice(double from, double to) {
		return from + random.nextDouble() * (to - from);
	}

	/** Rises from 0 to 1 between two ages. */
	private float rise(float from, float ticks) {
		return Math.clamp((age - from) / ticks, 0f, 1f);
	}

	private static float eased(float x) {
		return 1 - (1 - x) * (1 - x) * (1 - x);
	}

	/** Fades out over the last part of its life. */
	private float fade(float from) {
		return Math.clamp((1 - t) / (1 - from), 0f, 1f);
	}

	// ------------------------------------------------------------------ the styles

	/** Minos: bands of gold at three heights that close in on the middle one after another, like his tail round a soul. */
	private void rings() {
		for (int i = 0; i < 3; i++) {
			float k = rise(i * 2.2f, 7);
			if (age < i * 2.2f || k >= 1) {
				continue;
			}
			double f = Mth.lerp(eased(k), 1.0, 0.3);
			double h = 0.25 + i * 0.75;
			int alpha = (int) (240 * Math.min(1, (1 - k) * 2.2f));
			int parts = round() ? 40 : 18;
			for (int j = 0; j < parts; j++) {
				double a = j / (double) parts;
				double b = (j + 1) / (double) parts;
				quad(at(a, f, h), at(b, f, h), at(b, f, h + 0.34), at(a, f, h + 0.34), 0xE8B84A, alpha, alpha / 2);
				quad(at(a, f, h + 0.3), at(b, f, h + 0.3), at(b, f, h + 0.4), at(a, f, h + 0.4), 0xFFF6D0, alpha, alpha);
				// the light each drags behind it over the floor
				quad(at(a, f, 0.07), at(b, f, 0.07), at(b, Math.min(1, f + 0.22), 0.07), at(a, Math.min(1, f + 0.22), 0.07), warned, alpha / 2, 0);
			}
		}
	}

	/** Cerberus: two rows of fangs that snap shut across the blow; a stamping paw rakes three claws through the floor instead. */
	private void fangs() {
		if (kind == Danger.Shape.CIRCLE) {
			float open = eased(rise(0, 3.5f));
			int alpha = (int) (245 * fade(0.35f));
			double way = shape.lean > 0 ? 0.7 : -0.5;
			for (int i = -1; i <= 1; i++) {
				Vec3 along = new Vec3(Math.cos(way), 0, Math.sin(way));
				Vec3 side = new Vec3(-along.z, 0, along.x).scale(i * p.size() * 0.42);
				Vec3 from = new Vec3(shape.x, p.y() + 0.1, shape.z).add(side).add(along.scale(-p.size() * 0.95));
				Vec3 to = from.add(along.scale(p.size() * 1.9 * open));
				blade(from, to, new Vec3(-along.z, 0, along.x), 0.34, 0xD8201A, alpha);
				blade(from.add(0, 0.03, 0), to.add(0, 0.03, 0), new Vec3(-along.z, 0, along.x), 0.12, 0xFFE8D8, alpha);
			}
			return;
		}
		float shut = rise(0, 2.6f);
		shut *= shut;
		int alpha = (int) (250 * fade(0.4f));
		for (int row = 0; row < 2; row++) {
			double f = row == 0 ? 0.78 : 0.62;
			int teeth = count(f, 0.72, 4, 26);
			for (int side = 0; side < 2; side++) {
				double gum = side == 0 ? Mth.lerp(shut, 3.1, 2.05) : Mth.lerp(shut, -0.6, 0.12);
				double tip = side == 0 ? gum - 1.05 : gum + 1.05;
				for (int i = 0; i < teeth; i++) {
					// the lower row stands between the upper
					double a = (i + (side == 0 ? 0 : 0.5) + 0.08) / (teeth + 0.5);
					double b = a + 0.84 / (teeth + 0.5);
					double long_ = i % 3 == 1 ? 1.25 : 0.9;
					double point = gum + (tip - gum) * long_;
					Vec3 end = at((a + b) / 2, f + 0.02, point);
					quad(at(a, f, gum), at(b, f, gum), end, end, 0xFFF4E2, alpha, alpha);
					quad(at(a, f + 0.01, gum + (side == 0 ? 0.24 : -0.24)), at(b, f + 0.01, gum + (side == 0 ? 0.24 : -0.24)), at(b, f, gum), at(a, f, gum), 0xB01818,
							alpha, alpha);
				}
			}
		}
	}

	/** Plutus: a fountain of coins that spin, fall and bounce, and a thin ring of gold. */
	private void coins() {
		float open = eased(rise(0, 6));
		int glow = (int) (200 * Math.clamp(1 - age / 9, 0f, 1f));
		band(open, 0.08, 0.12, 0xFFD24A, glow);
		int coins = Math.clamp((int) (6 + p.size() * 4), 10, 34);
		for (int i = 0; i < coins; i++) {
			double u = random.nextDouble();
			Vec3 from = at(u, 0.15 + 0.55 * random.nextDouble(), 0.2);
			Vec3 way = out(u).scale(dice(0.03, 0.14));
			double up = dice(0.32, 0.66);
			double spin = dice(0.35, 0.9);
			double turn = dice(0, 6.28);
			double size = dice(0.13, 0.22);
			// up and down again, and one bounce
			double time = age;
			double g = 0.062;
			double first = 2 * up / g;
			double h;
			if (time < first) {
				h = up * time - g * time * time / 2;
			} else {
				double again = Math.min(time - first, up * 0.8 / g);
				h = up * 0.4 * again - g * again * again / 2;
				spin *= 0.6;
			}
			Vec3 c = from.add(way.x * time, Math.max(0, h), way.z * time);
			int alpha = (int) (255 * fade(0.75f));
			double a = turn + time * spin;
			Vec3 flat = new Vec3(Math.cos(turn * 3), 0, Math.sin(turn * 3));
			Vec3 tilt = new Vec3(-flat.z * Math.cos(a), Math.sin(a), flat.x * Math.cos(a));
			// it flashes as its face turns to the light
			coin(c, flat.scale(size), tilt.scale(size), Math.abs(Math.sin(a)) > 0.85 ? 0xFFFBD0 : 0xF0B428, alpha);
			coin(c.add(0, 0.004, 0), flat.scale(size * 0.62), tilt.scale(size * 0.62), 0xC07E10, alpha);
		}
	}

	private void coin(Vec3 c, Vec3 a, Vec3 b, int rgb, int alpha) {
		Vec3[] rim = new Vec3[8];
		for (int i = 0; i < 8; i++) {
			double w = i * Math.PI / 4 + 0.39;
			rim[i] = c.add(a.scale(Math.cos(w))).add(b.scale(Math.sin(w)));
		}
		quad(rim[0], rim[1], rim[2], rim[3], rgb, alpha, alpha);
		quad(rim[0], rim[3], rim[4], rim[7], rgb, alpha, alpha);
		quad(rim[4], rim[5], rim[6], rim[7], rgb, alpha, alpha);
	}

	/** Phlegyas: a wave that runs out, curls over at its crest and breaks into foam. */
	private void wave() {
		float run = eased(rise(0, 12));
		double f = Mth.lerp(run, 0.25, kind == Danger.Shape.LINE ? 1.0 : 0.92);
		float stand = Math.clamp(age / 2.5f, 0f, 1f) * (1 - rise(8, 9));
		double high = Math.min(2.3, 1.0 + p.size() * 0.17) * stand;
		double curl = 1.1 * stand / Math.max(1, p.size());
		int alpha = (int) (225 * fade(0.5f));
		int across = round() ? 64 : count(f, 0.25, 16, 48);
		double[][] rib = new double[7][];
		for (int k = 0; k < 7; k++) {
			// up its back, over the crest, down inside the curl
			double a = k / 6.0 * 3.9;
			rib[k] = new double[]{-Math.cos(a) * (k < 4 ? 0.75 : 0.55) + (k < 4 ? 0 : -0.1), Math.max(0, Math.sin(Math.min(a, 1.57)) * (k < 3 ? 0.9 : 1) - Math.max(0, k - 3) * 0.2)};
		}
		for (int i = 0; i < across; i++) {
			double a = i / (double) across;
			double b = (i + 1) / (double) across;
			double ha = high * swell(a);
			double hb = high * swell(b);
			for (int k = 0; k < 6; k++) {
				double[] p0 = rib[k];
				double[] p1 = rib[k + 1];
				int rgb = k == 0 ? 0x1F6A66 : k == 1 ? 0x2E8F86 : k == 2 ? 0x58BDB0 : k == 3 ? 0xB8EEE4 : 0xF6FFFD;
				quad(at(a, f + p0[0] * curl, p0[1] * ha + 0.05), at(b, f + p0[0] * curl, p0[1] * hb + 0.05), at(b, f + p1[0] * curl, p1[1] * hb + 0.05),
						at(a, f + p1[0] * curl, p1[1] * ha + 0.05), rgb, alpha * (k < 2 ? 5 : 8) / 10, alpha * (k < 2 ? 6 : 9) / 10);
			}
			// foam left on the floor behind it, in broken patches
			double lace = 0.06 + 0.16 * Math.abs(Math.sin(i * 0.9 + shape.seed % 5));
			quad(at(a, Math.max(0, f - lace - 0.12), 0.07), at(b, Math.max(0, f - lace - 0.12), 0.07), at(b, f, 0.07), at(a, f, 0.07), 0xDFF8F2, alpha / 8, alpha * 3 / 4);
		}
	}

	/** The wave's crest: a long swell and a short one that run along it. */
	private double swell(double u) {
		double turn = Math.PI * 2 * u;
		return (0.84 + 0.1 * Math.sin(turn * (round() ? 3 : 1.3) + shape.seed % 7 + age * 0.35) + 0.06 * Math.sin(turn * (round() ? 11 : 5) - age * 0.6)) * edge(u);
	}

	/** Lower toward the two ends of a wedge or a line; a circle has none. */
	private double edge(double u) {
		return round() ? 1 : 0.45 + 0.55 * Math.sin(Math.PI * Math.clamp(u, 0.0, 1.0));
	}

	/** The Furies: three thin cuts one after another, slanting across the blow; over a circle they cross it like a slashed page. */
	private void scratches() {
		for (int i = 0; i < 3; i++) {
			float k = rise(i * 1.1f, 2.4f);
			if (k <= 0) {
				continue;
			}
			int alpha = (int) (255 * Math.clamp(1 - (age - i * 1.1f) / 7.5f, 0f, 1f));
			double side = Math.signum(shape.lean);
			if (kind == Danger.Shape.LINE) {
				double u = 0.2 + i * 0.3;
				streak(at(u, 0.02, 0.5 + i * 0.35), at(u + 0.1 * side, k, 0.25 + i * 0.3), 0.13, 0xFF4030, 0xFFE0D0, alpha);
				continue;
			}
			if (kind == Danger.Shape.CIRCLE) {
				double a = shape.seed % 6 + i * 0.32;
				Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a)).scale(p.size());
				Vec3 mid = new Vec3(shape.x, p.y(), shape.z).add(new Vec3(-d.z, 0, d.x).scale((i - 1) * 0.3));
				streak(mid.subtract(d).add(0, 1.9, 0), mid.subtract(d).add(0, 1.9, 0).lerp(mid.add(d).add(0, 0.15, 0), k), 0.16, 0xFF4030, 0xFFE0D0, alpha);
				continue;
			}
			int parts = 16;
			double f = 0.95 - i * 0.06;
			for (int j = 0; j < parts * k; j++) {
				double a = j / (double) parts;
				double b = (j + 1) / (double) parts;
				double ua = side > 0 ? a : 1 - a;
				double ub = side > 0 ? b : 1 - b;
				double wa = 0.13 * Math.sin(Math.PI * a);
				double wb = 0.13 * Math.sin(Math.PI * b);
				double ha = 2.5 - i * 0.55 - a * 1.1;
				double hb = 2.5 - i * 0.55 - b * 1.1;
				quad(at(ua, f, ha - wa), at(ub, f, hb - wb), at(ub, f, hb + wb), at(ua, f, ha + wa), 0xFF4030, alpha, alpha);
				quad(at(ua, f + 0.01, ha - wa * 0.35), at(ub, f + 0.01, hb - wb * 0.35), at(ub, f + 0.01, hb + wb * 0.35), at(ua, f + 0.01, ha + wa * 0.35), 0xFFE0D0, alpha,
						alpha);
			}
		}
	}

	/** Farinata: tongues of flame as tall as a man, that catch one after another along the blow and gutter out. */
	private void flames() {
		int tongues = Math.clamp((int) (p.size() * (kind == Danger.Shape.LINE ? 1.6 : 2.6)), 12, 38);
		for (int i = 0; i < tongues; i++) {
			double f = kind == Danger.Shape.LINE ? (i + 0.5) / tongues : Math.sqrt(random.nextDouble()) * 0.95;
			double u = random.nextDouble();
			double size = dice(0.75, 1.35);
			double beat = dice(0, 6);
			float up = rise((float) f * 5, 3);
			// a line's fire is lower and sooner gone: the next line's warning has to show through it
			boolean low = kind == Danger.Shape.LINE;
			float down = 1 - rise((float) f * 5 + (low ? 3 : 6) + (float) size * 3, low ? 3 : 5);
			if (up <= 0 || down <= 0) {
				continue;
			}
			Vec3 foot = at(u, f, 0.02);
			Vec3 side = facing(foot);
			double high = (low ? 1.8 : 2.5) * size * eased(up) * down * (0.9 + 0.1 * Math.sin(age * 1.7 + beat));
			int alpha = (int) (235 * down);
			tongue(foot, side, high, 0.42 * size, beat, 0xFF5A12, 0xD01808, alpha);
			tongue(foot.add(camera.subtract(foot).multiply(1, 0, 1).normalize().scale(0.12)), side, high * 0.6, 0.23 * size, beat, 0xFFF0A0, 0xFFA030, alpha);
		}
	}

	private void tongue(Vec3 foot, Vec3 side, double high, double wide, double beat, int low, int top, int alpha) {
		int parts = 5;
		Vec3 left = null;
		Vec3 right = null;
		for (int k = 0; k <= parts; k++) {
			double a = k / (double) parts;
			double w = wide * (k == 0 ? 0.6 : Math.sin(Math.PI * (0.28 + 0.72 * a)));
			Vec3 c = foot.add(side.scale(Math.sin(age * 0.9 + beat + a * 3.4) * 0.26 * a)).add(0, high * a, 0);
			Vec3 l = c.subtract(side.scale(w));
			Vec3 r = c.add(side.scale(w));
			if (left != null) {
				quad(left, right, r, l, blend(low, top, (float) a), alpha, (int) (alpha * (1 - a * 0.45)));
			}
			left = l;
			right = r;
		}
	}

	/** The Minotaur: his two horns, driven through and hooked up at the end, earth thrown aside; under a stamp, a broken hoofprint. */
	private void furrows() {
		float drive = eased(rise(0, 4));
		int alpha = (int) (240 * fade(0.45f));
		if (round()) {
			// two halves of a hoof, and the ground rolling away from it
			for (int half = 0; half < 2; half++) {
				for (int j = 0; j < 12; j++) {
					double a = half * 0.5 + 0.04 + 0.42 * j / 12;
					double b = half * 0.5 + 0.04 + 0.42 * (j + 1) / 12;
					quad(at(a, 0.28, 0.09), at(b, 0.28, 0.09), at(b, 0.62 * drive, 0.09), at(a, 0.62 * drive, 0.09), 0x3A1408, alpha, alpha);
					quad(at(a, 0.60 * drive, 0.1), at(b, 0.60 * drive, 0.1), at(b, 0.70 * drive, 0.1), at(a, 0.70 * drive, 0.1), warned, alpha, 0);
				}
			}
			dust(0x8A5A38, 0.9, alpha * 3 / 4);
			return;
		}
		Vec3 ahead = out(0.5);
		Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
		Vec3 from = new Vec3(shape.x, p.y(), shape.z);
		double length = p.size() * drive;
		double apart = kind == Danger.Shape.LINE ? p.width() * 0.6 : 0.95;
		int parts = 12;
		for (int horn = -1; horn <= 1; horn += 2) {
			for (int j = 0; j < parts; j++) {
				double a = j / (double) parts;
				double b = (j + 1) / (double) parts;
				Vec3 pa = horn(from, ahead, side.scale(horn), length, apart, a);
				Vec3 pb = horn(from, ahead, side.scale(horn), length, apart, b);
				double wa = 0.34 * (1 - a * 0.92);
				double wb = 0.34 * (1 - b * 0.92);
				quad(pa.add(0, -wa, 0), pb.add(0, -wb, 0), pb.add(0, wb, 0), pa.add(0, wa, 0), blend(0xB8511E, 0xFFF0D0, (float) b), alpha, alpha);
				quad(pa.subtract(side.scale(wa)), pb.subtract(side.scale(wb)), pb.add(side.scale(wb)), pa.add(side.scale(wa)), blend(0x8A3410, 0xFFD9A0, (float) b), alpha, alpha);
				// earth thrown up beside each furrow
				Vec3 ea = from.add(ahead.scale(length * a)).add(side.scale(horn * apart));
				Vec3 eb = from.add(ahead.scale(length * b)).add(side.scale(horn * apart));
				Vec3 lift = side.scale(horn * 0.55 * t).add(0, 0.55 * Math.sin(Math.PI * Math.min(1, t * 1.3)) * (0.6 + 0.4 * Math.sin(j * 2.3)), 0);
				quad(ea.add(0, 0.05, 0), eb.add(0, 0.05, 0), eb.add(lift).add(0, 0.05, 0), ea.add(lift).add(0, 0.05, 0), 0x7A4A2C, alpha * 3 / 4, 0);
			}
		}
	}

	/** Along one horn: level from the brow, bowing outward, then hooked up at its tip. */
	private static Vec3 horn(Vec3 from, Vec3 ahead, Vec3 side, double length, double apart, double a) {
		double bow = apart * (0.75 + 0.6 * Math.sin(Math.PI * a) - 0.35 * a);
		return from.add(ahead.scale(length * a * (1 - 0.12 * a * a))).add(side.scale(bow)).add(0, 0.95 + 1.5 * a * a * a * a, 0);
	}

	/** Geryon: two strands, violet and venom green, that writhe round each other out along the blow. */
	private void coil() {
		float run = eased(rise(0, 6));
		int alpha = (int) (240 * fade(0.4f));
		int parts = round() ? 130 : 44;
		for (int strand = 0; strand < 2; strand++) {
			int rgb = strand == 0 ? 0x9A3AD8 : 0x9CFF5A;
			Vec3 last = null;
			double lastWide = 0;
			for (int j = 0; j <= parts * (round() ? 1 : run); j++) {
				double a = j / (double) parts;
				double turn = a * (round() ? Math.PI * 2 * 7 : 13) - age * 0.55 + strand * Math.PI;
				double h = 0.75 + 0.5 * Math.cos(turn);
				Vec3 now = round() ? at(a, (0.86 + 0.13 * Math.sin(turn)) * run, h) : at(0.5 + 0.4 * Math.sin(turn) * (kind == Danger.Shape.LINE ? 1 : 0.4 + 0.6 * a), a, h);
				double wide = 0.2 * (round() ? 1 : 1.15 - a) * (1 - t * 0.6);
				if (last != null) {
					stroke(last, now, lastWide, wide, rgb, alpha, alpha);
					stroke(last.add(0, 0.05, 0), now.add(0, 0.05, 0), lastWide * 0.3, wide * 0.3, 0xFFFFFF, alpha * 2 / 3, alpha * 2 / 3);
				}
				last = now;
				lastWide = wide;
			}
		}
	}

	/** Vulcan: a hammered star on the floor, and a spray of white-hot sparks that arc over, redden and die. */
	private void sparks() {
		boolean line = kind == Danger.Shape.LINE;
		Vec3 heart = kind == Danger.Shape.CONE ? at(0.5, 0.62, 0.15) : at(0.5, 0, 0.15);
		if (round()) {
			heart = new Vec3(shape.x, p.y() + 0.15, shape.z);
		}
		if (line) {
			// slag that ran out along the line, cooling
			float run = eased(rise(0, 5));
			int alpha = (int) (235 * fade(0.3f));
			for (int j = 0; j < 14 * run; j++) {
				double a = j / 14.0;
				double b = (j + 1) / 14.0;
				double wa = 0.32 + 0.12 * Math.sin(j * 1.9 + shape.seed % 9);
				double wb = 0.32 + 0.12 * Math.sin((j + 1) * 1.9 + shape.seed % 9);
				int hot = blend(0xFFE070, 0x9A1C06, t);
				quad(at(0.5 - wa, a, 0.09), at(0.5 + wa, a, 0.09), at(0.5 + wb, b, 0.09), at(0.5 - wb, b, 0.09), hot, alpha, alpha);
				quad(at(0.5 - wa * 0.4, a, 0.11), at(0.5 + wa * 0.4, a, 0.11), at(0.5 + wb * 0.4, b, 0.11), at(0.5 - wb * 0.4, b, 0.11), blend(0xFFFFFF, 0xFF7A1A, t), alpha, alpha);
			}
		} else {
			float flash = 1 - rise(0, 6);
			for (int i = 0; i < 8; i++) {
				double a = i * Math.PI / 4 + shape.seed % 5;
				double reach = (i % 2 == 0 ? 2.6 : 1.5) * (0.6 + 0.4 * eased(rise(0, 3)));
				Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
				Vec3 n = new Vec3(-d.z, 0, d.x).scale(0.24);
				Vec3 tip = heart.add(d.scale(reach));
				quad(heart.subtract(n), heart.add(n), tip, tip, 0xFFF6D8, (int) (250 * flash), (int) (120 * flash));
			}
		}
		int sparks = 48;
		for (int i = 0; i < sparks; i++) {
			double u = random.nextDouble();
			Vec3 from = line ? at(0.5, random.nextDouble(), 0.1) : heart;
			double a = random.nextDouble() * Math.PI * 2;
			double push = dice(0.08, 0.42);
			double up = dice(0.12, 0.62);
			double lasts = dice(9, 19);
			float late = line ? (float) (u * 4) : 0;
			double time = age - late;
			if (time <= 0 || time > lasts) {
				continue;
			}
			double before = Math.max(0, time - 1.4);
			Vec3 now = spark(from, a, push, up, time);
			Vec3 was = spark(from, a, push, up, before);
			if (now.y < p.y()) {
				continue;
			}
			float cool = (float) (time / lasts);
			int rgb = cool < 0.35f ? blend(0xFFFFFF, 0xFFC040, cool / 0.35f) : blend(0xFFC040, 0xB01C08, (cool - 0.35f) / 0.65f);
			stroke(was, now, 0.008, 0.036, rgb, 60, (int) (255 * (1 - cool * 0.6f)));
		}
	}

	private static Vec3 spark(Vec3 from, double angle, double push, double up, double time) {
		return from.add(Math.cos(angle) * push * time, up * time - 0.03 * time * time, Math.sin(angle) * push * time);
	}

	/** The Seraph: long feathers of light that fan open across the blow; round it, a wheel of them lifts like a flower. */
	private void feathers() {
		float open = eased(rise(0, 6));
		int alpha = (int) (215 * fade(0.4f));
		if (kind == Danger.Shape.LINE) {
			// a wing on either side of the way it passed
			int pairs = Math.clamp((int) (p.size() * 1.5), 6, 18);
			for (int i = 0; i < pairs; i++) {
				double f = (i + 0.5) / pairs;
				float k = eased(rise((float) f * 4, 5));
				if (k <= 0) {
					continue;
				}
				Vec3 ahead = out(0.5);
				for (int side = -1; side <= 1; side += 2) {
					Vec3 root = at(0.5, f, 0.9);
					Vec3 d = new Vec3(-ahead.z, 0, ahead.x).scale(side).add(ahead.scale(-0.9)).add(0, 0.55, 0).normalize();
					feather(root, d, 2.3 * k * (1 - 0.4 * Math.abs(f - 0.5)), 0.2, alpha);
				}
			}
			return;
		}
		int n = count(0.7, 1.0, 9, 28);
		for (int i = 0; i < n; i++) {
			double u = (i + 0.5) / n;
			double spread = round() ? u : 0.5 + (u - 0.5) * open;
			Vec3 d = out(spread).add(0, i % 2 == 0 ? 0.32 : 0.12, 0).scale(1);
			Vec3 root = new Vec3(shape.x, p.y() + 0.9, shape.z).add(out(spread).scale(p.size() * 0.16));
			if (round()) {
				d = out(u).add(0, 1.5 * (1 - open) + (i % 2 == 0 ? 0.45 : 0.2), 0);
			}
			feather(root, d.normalize(), p.size() * (i % 2 == 0 ? 0.92 : 0.74) * (0.35 + 0.65 * open), 0.3 + p.size() * 0.03, alpha);
		}
	}

	private void feather(Vec3 root, Vec3 d, double length, double wide, int alpha) {
		Vec3 n = new Vec3(-d.z, 0, d.x).normalize();
		Vec3 w = n.scale(wide);
		Vec3 wideAt = root.add(d.scale(length * 0.62));
		Vec3 tip = root.add(d.scale(length)).add(0, -length * 0.07, 0);
		quad(root, root, wideAt.add(w), wideAt.subtract(w), 0xFFE08A, alpha / 3, alpha * 3 / 4);
		quad(wideAt.subtract(w), wideAt.add(w), tip, tip, 0xFFF3C8, alpha * 3 / 4, alpha);
		// the quill
		quad(root.add(0, 0.02, 0).subtract(w.scale(0.08)), root.add(0, 0.02, 0).add(w.scale(0.08)), tip.add(0, 0.02, 0), tip.add(0, 0.02, 0), 0xFFFFFF, alpha, alpha);
	}

	/** The Cyclops: jagged slabs of the floor heave up, and dust rolls away. */
	private void slabs() {
		float up = eased(rise(0, 3));
		float down = 1 - rise(9, 8);
		int alpha = (int) (255 * Math.min(1, down * 1.6f));
		int n = count(0.75, 1.0, 6, 22);
		for (int i = 0; i < n; i++) {
			double u = (i + dice(0.2, 0.8)) / n;
			double f = kind == Danger.Shape.LINE ? random.nextDouble() : dice(0.45, 0.9);
			shard(at(u, f, -0.1), out(u), dice(0.7, 1.5) * up * down, dice(0.35, 0.65), dice(0.25, 0.7), 0x6E5C4C, 0x94806A, 0x4A3C32, alpha);
		}
		dust(0xC8B090, 1.3, (int) (190 * fade(0.2f)));
	}

	/** A broken roll of dust that runs outward and settles. */
	private void dust(int rgb, double height, int alpha) {
		float run = eased(t);
		double f = 0.35 + 0.8 * run;
		int parts = round() ? 40 : 16;
		for (int i = 0; i < parts; i++) {
			double a = i / (double) parts;
			double b = (i + 1) / (double) parts;
			double ha = height * (1 - t * 0.55) * (0.55 + 0.45 * Math.sin(i * 2.1 + shape.seed % 11) * Math.sin(i * 0.9));
			double hb = height * (1 - t * 0.55) * (0.55 + 0.45 * Math.sin((i + 1) * 2.1 + shape.seed % 11) * Math.sin((i + 1) * 0.9));
			quad(at(a, f, 0.04), at(b, f, 0.04), at(b, f + 0.1, hb), at(a, f + 0.1, ha), rgb, alpha, 0);
			quad(at(a, f - 0.28 * (1 - t), 0.05), at(b, f - 0.28 * (1 - t), 0.05), at(b, f, 0.05), at(a, f, 0.05), rgb, 0, alpha * 2 / 3);
		}
	}

	/** The Fallen Seraph: cuts as thin as a hair, dead straight, there in one tick; and stars where they end. */
	private void cuts() {
		if (round()) {
			float open = eased(rise(0, 3));
			star(new Vec3(shape.x, p.y() + 1.0, shape.z), Math.min(4.2, p.size() * 0.9) * open, 0.14, (int) (255 * fade(0.2f)));
			band(open, 0.02, 0.05, 0xE8F4FF, (int) (230 * fade(0.3f)));
			return;
		}
		int n = kind == Danger.Shape.LINE ? 2 : 3;
		for (int i = 0; i < n; i++) {
			float since = age - i * 1.3f;
			if (since <= 0) {
				continue;
			}
			float left = Math.clamp(1 - since / 7f, 0f, 1f);
			Vec3 from;
			Vec3 to;
			if (kind == Danger.Shape.LINE) {
				from = at(0.5, 0, 1.0 + i * 0.25);
				to = at(0.5, 1.03, 1.0 + i * 0.25);
			} else {
				// chords of the wedge, each crossing the last
				double side = (i % 2 == 0 ? 1 : -1) * Math.signum(shape.lean);
				from = at(0.5 - side * 0.56, 1.02 - i * 0.1, 1.9 - i * 0.35);
				to = at(0.5 + side * 0.56, 0.86 + i * 0.05, 0.45 + i * 0.4);
			}
			Vec3 now = from.lerp(to, Math.min(1, since / 1.2));
			stroke(from, now, 0.13 * left, 0.13 * left, 0x7FB4FF, (int) (150 * left), (int) (190 * left));
			stroke(from, now, 0.035, 0.035, 0xFFFFFF, (int) (255 * left), 255);
			star(now, 0.9 * left, 0.05, (int) (255 * left));
		}
	}

	/** A four-pointed star that faces the eye. */
	private void star(Vec3 c, double size, double thick, int alpha) {
		Vec3 side = facing(c);
		Vec3 up = side.cross(camera.subtract(c).normalize()).normalize();
		for (int i = 0; i < 4; i++) {
			Vec3 d = (i % 2 == 0 ? up : side).scale(i < 2 ? 1 : -1);
			Vec3 n = (i % 2 == 0 ? side : up).scale(thick);
			Vec3 tip = c.add(d.scale(size * (i % 2 == 0 ? 1.25 : 0.8)));
			quad(c.subtract(n), c.add(n), tip, tip, 0xFFFFFF, alpha, alpha / 3);
			quad(c.subtract(n.scale(2.6)), c.add(n.scale(2.6)), c.add(d.scale(size * 0.6)), c.add(d.scale(size * 0.6)), 0x8FC0FF, alpha / 3, 0);
		}
	}

	/** The Emperor: spikes of ice break up through the floor in a rush outward, stand a moment, and sink. */
	private void spikes() {
		int n = Math.clamp((int) (p.size() * (kind == Danger.Shape.LINE ? 2.2 : 3.4)), 12, 46);
		for (int i = 0; i < n; i++) {
			double f = kind == Danger.Shape.LINE ? (i + random.nextDouble()) / n : kind == Danger.Shape.RING ? random.nextDouble() : 0.25 + 0.72 * Math.sqrt(random.nextDouble());
			double u = random.nextDouble();
			double high = dice(0.9, 2.3) * (0.7 + 0.3 * f);
			double wide = dice(0.16, 0.34);
			double lean = dice(0.15, 0.5);
			float up = eased(rise((float) f * 4, 2.2f));
			float down = 1 - rise(17 + (float) f * 3, 6);
			if (up > 0 && down > 0) {
				shard(at(u, f, -0.05), out(u), high * up * down, wide, lean, 0xCFEBFF, 0xFFFFFF, 0x6FA8E0, (int) (225 * Math.min(1, down * 1.5f)));
			}
		}
	}

	/** A four-sided splinter standing on the floor, leaning outward: one side lit, one in shade. */
	private void shard(Vec3 foot, Vec3 out, double high, double wide, double lean, int rgb, int lit, int shade, int alpha) {
		Vec3 side = new Vec3(-out.z, 0, out.x).scale(wide);
		Vec3 deep = out.scale(wide);
		Vec3 tip = foot.add(out.scale(high * lean)).add(0, high, 0);
		Vec3 a = foot.subtract(side);
		Vec3 b = foot.subtract(deep);
		Vec3 c = foot.add(side);
		Vec3 d = foot.add(deep);
		quad(a, b, tip, tip, lit, alpha, alpha);
		quad(b, c, tip, tip, rgb, alpha, alpha);
		quad(c, d, tip, tip, shade, alpha, alpha);
		quad(d, a, tip, tip, rgb, alpha, alpha);
	}

	// ------------------------------------------------------------------ strokes and quads

	/** A flat band on the floor across the blow at f. */
	private void band(double f, double wide, double lift, int rgb, int alpha) {
		if (alpha < 3) {
			return;
		}
		int parts = round() ? 44 : 18;
		for (int i = 0; i < parts; i++) {
			double a = i / (double) parts;
			double b = (i + 1) / (double) parts;
			quad(at(a, f - wide, lift), at(b, f - wide, lift), at(b, f, lift), at(a, f, lift), rgb, alpha / 5, alpha);
		}
	}

	/** A long lens on the floor or in the air, pointed at both ends, its width along n. */
	private void blade(Vec3 from, Vec3 to, Vec3 n, double wide, int rgb, int alpha) {
		Vec3 mid = from.lerp(to, 0.45);
		Vec3 w = n.scale(wide);
		quad(from, from, mid.add(w), mid.subtract(w), rgb, alpha, alpha);
		quad(mid.subtract(w), mid.add(w), to, to, rgb, alpha, alpha);
	}

	private void streak(Vec3 from, Vec3 to, double wide, int rgb, int heart, int alpha) {
		Vec3 n = across(from, to);
		blade(from, to, n, wide, rgb, alpha);
		blade(from, to, n, wide * 0.35, heart, alpha);
	}

	/** A strip from a to b that faces the eye. */
	private void stroke(Vec3 a, Vec3 b, double wideA, double wideB, int rgb, int alphaA, int alphaB) {
		Vec3 n = across(a, b);
		quad(a.subtract(n.scale(wideA)), a.add(n.scale(wideA)), b.add(n.scale(wideB)), b.subtract(n.scale(wideB)), rgb, alphaA, alphaB);
	}

	private Vec3 across(Vec3 a, Vec3 b) {
		Vec3 n = b.subtract(a).cross(camera.subtract(a));
		return n.lengthSqr() < 1.0e-8 ? new Vec3(0, 1, 0) : n.normalize();
	}

	/** Level, and square to the line from the eye to here. */
	private Vec3 facing(Vec3 at) {
		Vec3 to = at.subtract(camera);
		double d = Math.max(1.0e-4, Math.hypot(to.x, to.z));
		return new Vec3(-to.z / d, 0, to.x / d);
	}

	private static int blend(int a, int b, float k) {
		int r = (int) Mth.lerp(k, a >> 16 & 0xFF, b >> 16 & 0xFF);
		int g = (int) Mth.lerp(k, a >> 8 & 0xFF, b >> 8 & 0xFF);
		return r << 16 | g << 8 | (int) Mth.lerp(k, a & 0xFF, b & 0xFF);
	}

	/** Four corners in order; the first two with one alpha, the last two with the other. */
	private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, int near, int far) {
		if (near < 2 && far < 2) {
			return;
		}
		put(a, rgb, near);
		put(b, rgb, near);
		put(c, rgb, far);
		put(d, rgb, far);
	}

	private void put(Vec3 v, int rgb, int alpha) {
		buffer.addVertex(pose, (float) (v.x - camera.x), (float) (v.y - camera.y), (float) (v.z - camera.z))
				.setColor(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, Math.clamp(alpha, 0, 255));
	}
}
