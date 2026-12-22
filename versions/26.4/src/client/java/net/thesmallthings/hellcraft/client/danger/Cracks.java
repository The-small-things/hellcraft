package net.thesmallthings.hellcraft.client.danger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.client.render.FxQuads;
import net.thesmallthings.hellcraft.hazard.BlowStyle;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.DangerPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * What a heavy blow does to the floor: jagged cracks run out from where it landed, glowing in the blow's colour and cooling
 * to black, and pieces of the floor are thrown up and fall back. Looks only: no block changes, and it is all gone in three
 * seconds. Made on the client from the danger mark that landed (Impacts); white blows (a blade's) leave the floor alone.
 */
public final class Cracks {
	private Cracks() {
	}

	/** A blow smaller than this (blocks) leaves no crack. */
	private static final double SMALLEST = 2.0;
	private static final int LIFE = 56;
	private static final int MOST = 14;
	private static final int MOST_PIECES = 90;
	private static final float STEP = 0.55f;
	private static final double GRAVITY = 0.055;
	private static final int[] GLOW = {0xFF6A1A, 0xFFFFFF, 0xC060FF};

	/** A stretch of crack from a to b, that opens when the crack has run as far as {@code at} (0 to 1). */
	private record Stretch(double ax, double ay, double az, double bx, double by, double bz, float widthA, float widthB, float at) {
	}

	private static final class Crack {
		final List<Stretch> stretches = new ArrayList<>();
		final int rgb;
		int age;

		Crack(int rgb) {
			this.rgb = rgb;
		}
	}

	private static final class Piece {
		final BlockState state;
		final Vec3 axis;
		final float scale;
		final float spin;
		double x;
		double y;
		double z;
		double ox;
		double oy;
		double oz;
		double vx;
		double vy;
		double vz;
		float turn;
		float oldTurn;
		int age;
		/** The tick it came to rest, or -1. */
		int rest = -1;

		Piece(BlockState state, double x, double y, double z, double vx, double vy, double vz, float scale, RandomSource random) {
			this.state = state;
			this.x = ox = x;
			this.y = oy = y;
			this.z = oz = z;
			this.vx = vx;
			this.vy = vy;
			this.vz = vz;
			this.scale = scale;
			axis = new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5).normalize();
			spin = 12 + random.nextFloat() * 22;
			turn = oldTurn = random.nextFloat() * 360;
		}
	}

	private static final List<Crack> CRACKS = new ArrayList<>();
	private static final List<Piece> PIECES = new ArrayList<>();

	/** How many cracks lie open now (for the client test). */
	public static int open() {
		return CRACKS.size();
	}

	/** What shines up out of the crack: the boss's own light, or the blow's colour. */
	private static int glow(BlowStyle style, int colour) {
		return switch (style) {
			case JUDGE, GOLD -> 0xFFC23A;
			case SERPENT -> 0x8CFF4A;
			case FORGE -> 0xFFD070;
			case WINGS -> 0xFFF0B0;
			case ICE -> 0x7FC8FF;
			case ROCK, BULL -> 0x6A3A20;
			default -> GLOW[Math.min(GLOW.length - 1, colour)];
		};
	}

	/** A mark's blow has landed at (x, z). */
	static void land(ClientLevel level, DangerPayload p, double x, double z) {
		Danger.Shape shape = Danger.Shape.values()[p.shape()];
		BlowStyle style = BlowStyle.of(p.style());
		if (p.colour() == 1 || p.size() < SMALLEST || shape == Danger.Shape.CLEAR || style == BlowStyle.WATER || style == BlowStyle.STAR) {
			// water runs off the floor, and starlight only cuts it
			return;
		}
		RandomSource random = level.getRandom();
		Crack crack = new Crack(glow(style, p.colour()));
		double size = p.size();
		switch (shape) {
			case CIRCLE -> {
				int arms = 5 + Math.min(5, (int) (size / 2));
				double first = random.nextDouble() * Math.PI * 2;
				for (int i = 0; i < arms; i++) {
					run(level, crack, random, x, p.y(), z, first + (i + random.nextDouble() * 0.6) * Math.PI * 2 / arms, size * (0.65 + random.nextDouble() * 0.4),
							0.10f + (float) Math.min(0.14, size * 0.018), 0, 2);
				}
			}
			case CONE -> {
				int arms = 3 + (int) (p.width() * 2.5);
				for (int i = 0; i < arms; i++) {
					double a = p.angle() + (arms == 1 ? 0 : (i / (arms - 1.0) * 2 - 1) * p.width() * 0.85) + (random.nextDouble() - 0.5) * 0.15;
					run(level, crack, random, x + Math.cos(a) * 0.8, p.y(), z + Math.sin(a) * 0.8, a, size * (0.7 + random.nextDouble() * 0.25), 0.14f, 0, 2);
				}
			}
			case LINE -> {
				run(level, crack, random, x, p.y(), z, p.angle(), size, 0.2f, 0, 4);
			}
			case RING -> {
				// a wave rolls over the floor: only pieces, where it passes
			}
			default -> {
			}
		}
		if (!crack.stretches.isEmpty()) {
			if (CRACKS.size() >= MOST) {
				CRACKS.removeFirst();
			}
			CRACKS.add(crack);
		}
		pieces(level, p, shape, x, z, size, random);
	}

	/** A crack that runs from (x, z) along an angle, wandering, narrowing, and forking a few times. */
	private static void run(ClientLevel level, Crack crack, RandomSource random, double x, double y, double z, double angle, double length, float width, float begun,
							int forks) {
		double heading = angle;
		double px = x;
		double pz = z;
		double py = DangerMarks.ground(level, Mth.floor(px), y, Mth.floor(pz));
		int steps = Math.max(2, (int) (length / STEP));
		for (int i = 0; i < steps; i++) {
			float along = i / (float) steps;
			float next = (i + 1) / (float) steps;
			// it kinks one way and the other, and always comes back to where it was going
			heading = angle + (random.nextDouble() - 0.5) * 1.3;
			double qx = px + Math.cos(heading) * STEP;
			double qz = pz + Math.sin(heading) * STEP;
			double qy = DangerMarks.ground(level, Mth.floor(qx), y, Mth.floor(qz));
			if (Math.abs(qy - py) < 0.3) {
				crack.stretches.add(new Stretch(px, py, pz, qx, qy, qz, width * (1 - along * 0.85f), width * (1 - next * 0.85f),
						begun + along * (1 - begun)));
			}
			if (forks > 0 && i > 0 && random.nextFloat() < 0.3f) {
				run(level, crack, random, qx, y, qz, heading + (random.nextBoolean() ? 1 : -1) * (0.5 + random.nextDouble() * 0.6), length * (1 - along) * 0.5,
						width * (1 - along * 0.85f) * 0.6f, begun + next * (1 - begun), 0);
				forks--;
			}
			px = qx;
			pz = qz;
			py = qy;
		}
	}

	/** Pieces of the floor thrown up and out by the blow. */
	private static void pieces(ClientLevel level, DangerPayload p, Danger.Shape shape, double x, double z, double size, RandomSource random) {
		int count = (int) Math.clamp(4 + size * 1.6, 6, 22);
		switch (BlowStyle.of(p.style())) {
			// his whole trade is stone
			case ROCK -> count = count * 3 / 2;
			case BULL, PLAIN -> {
			}
			// the others throw things of their own
			default -> count = count / 2;
		}
		for (int i = 0; i < count && PIECES.size() < MOST_PIECES; i++) {
			double out = 0.25 + 0.75 * Math.sqrt(random.nextDouble());
			double a = switch (shape) {
				case CONE -> p.angle() + (random.nextDouble() * 2 - 1) * p.width();
				case LINE -> p.angle();
				default -> random.nextDouble() * Math.PI * 2;
			};
			double r = shape == Danger.Shape.RING ? Mth.lerp(random.nextDouble(), p.width(), size) : out * size * (shape == Danger.Shape.CIRCLE ? 0.7 : 0.95);
			double side = shape == Danger.Shape.LINE ? (random.nextDouble() * 2 - 1) * p.width() : 0;
			double px = x + Math.cos(a) * r - Math.sin(a) * side;
			double pz = z + Math.sin(a) * r + Math.cos(a) * side;
			double top = DangerMarks.ground(level, Mth.floor(px), p.y(), Mth.floor(pz));
			BlockState state = level.getBlockState(BlockPos.containing(px, top - 0.5, pz));
			if (state.getRenderShape() != RenderShape.MODEL) {
				continue;
			}
			double away = shape == Danger.Shape.LINE ? a + Math.signum(side) * Math.PI / 2 : a;
			double push = 0.05 + random.nextDouble() * 0.12;
			PIECES.add(new Piece(state, px, top + 0.1, pz, Math.cos(away) * push, 0.32 + random.nextDouble() * 0.38, Math.sin(away) * push,
					0.22f + random.nextFloat() * 0.38f, random));
		}
	}

	static void tick(ClientLevel level) {
		CRACKS.removeIf(c -> ++c.age > LIFE);
		PIECES.removeIf(b -> {
			b.age++;
			b.ox = b.x;
			b.oy = b.y;
			b.oz = b.z;
			b.oldTurn = b.turn;
			if (b.rest >= 0) {
				return b.age - b.rest > 14;
			}
			b.vy -= GRAVITY;
			b.x += b.vx;
			b.y += b.vy;
			b.z += b.vz;
			b.turn += b.spin;
			if (b.vy < 0) {
				double floor = DangerMarks.ground(level, Mth.floor(b.x), b.oy, Mth.floor(b.z));
				if (b.y <= floor) {
					b.y = floor;
					b.rest = b.age;
				}
			}
			return b.age > 80;
		});
	}

	static void clear() {
		CRACKS.clear();
		PIECES.clear();
	}

	static void render(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || CRACKS.isEmpty() && PIECES.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float partial = context.levelState().worldPartialTicks;
		PoseStack poses = context.poseStack();
		if (!CRACKS.isEmpty()) {
			List<Crack> open = List.copyOf(CRACKS);
			FxQuads.submit(context.submitNodeCollector(), poses, (pose, buffer) -> {
				for (Crack c : open) {
					draw(buffer, pose, c, c.age + partial, camera);
				}
			});
		}
		for (Piece b : PIECES) {
			// a piece at rest sinks into the floor it came from
			float gone = b.rest < 0 ? 0 : Math.min(1, (b.age - b.rest + partial) / 14f);
			float s = b.scale * (1 - gone * gone);
			if (s < 0.02f) {
				continue;
			}
			double x = Mth.lerp(partial, b.ox, b.x);
			double y = Mth.lerp(partial, b.oy, b.y);
			double z = Mth.lerp(partial, b.oz, b.z);
			MovingBlockRenderState state = new MovingBlockRenderState();
			BlockPos at = BlockPos.containing(x, y + 0.6, z);
			state.randomSeedPos = at;
			state.blockPos = at;
			state.blockState = b.state;
			state.biome = level.getBiome(at);
			state.cardinalLighting = level.cardinalLighting();
			state.lightEngine = level.getLightEngine();
			poses.pushPose();
			poses.translate(x - camera.x, y + s * 0.4 - camera.y, z - camera.z);
			poses.rotate(Axis.of(b.axis.toVector3f()).rotationDegrees(Mth.lerp(partial, b.oldTurn, b.turn)));
			poses.scale(s, s, s);
			poses.translate(-0.5, -0.5, -0.5);
			context.submitNodeCollector().submitMovingBlock(poses, state, 0);
			poses.popPose();
		}
	}

	private static void draw(VertexConsumer buffer, PoseStack.Pose pose, Crack c, float age, Vec3 camera) {
		// it runs out in four ticks, glows hot, cools to a dark line and closes
		float run = age / 4f;
		float hot = Math.clamp(1.15f - age / (LIFE * 0.62f), 0f, 1f);
		float fade = Math.clamp((LIFE - age) / 16f, 0f, 1f);
		int r = c.rgb >> 16 & 0xFF;
		int g = c.rgb >> 8 & 0xFF;
		int b = c.rgb & 0xFF;
		for (Stretch s : c.stretches) {
			float opened = Math.clamp((run - s.at) * 4f, 0f, 1f);
			if (opened <= 0) {
				continue;
			}
			band(buffer, pose, s, camera, 2.6f * opened, 0.045f, r, g, b, (int) (70 * hot * fade));
			band(buffer, pose, s, camera, 1.0f * opened, 0.055f, 16, 8, 8, (int) (215 * fade));
			// white-hot at first, then its own colour
			int w = (int) (110 * Math.max(0, hot - 0.6f) / 0.4f);
			band(buffer, pose, s, camera, 0.55f * opened, 0.065f, Math.min(255, r + w), Math.min(255, g + w), Math.min(255, b + w), (int) (250 * hot * fade));
		}
	}

	private static void band(VertexConsumer buffer, PoseStack.Pose pose, Stretch s, Vec3 camera, float wide, float lift, int r, int g, int b, int alpha) {
		if (alpha < 3) {
			return;
		}
		double dx = s.bx - s.ax;
		double dz = s.bz - s.az;
		double d = Math.max(1.0e-4, Math.sqrt(dx * dx + dz * dz));
		double nx = -dz / d;
		double nz = dx / d;
		float wa = s.widthA * wide;
		float wb = s.widthB * wide;
		float ay = (float) (s.ay + lift - camera.y);
		float by = (float) (s.by + lift - camera.y);
		buffer.addVertex(pose, (float) (s.ax + nx * wa - camera.x), ay, (float) (s.az + nz * wa - camera.z)).setColor(r, g, b, alpha);
		buffer.addVertex(pose, (float) (s.bx + nx * wb - camera.x), by, (float) (s.bz + nz * wb - camera.z)).setColor(r, g, b, alpha);
		buffer.addVertex(pose, (float) (s.bx - nx * wb - camera.x), by, (float) (s.bz - nz * wb - camera.z)).setColor(r, g, b, alpha);
		buffer.addVertex(pose, (float) (s.ax - nx * wa - camera.x), ay, (float) (s.az - nz * wa - camera.z)).setColor(r, g, b, alpha);
	}
}
