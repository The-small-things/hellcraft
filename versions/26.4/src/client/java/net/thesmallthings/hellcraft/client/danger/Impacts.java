package net.thesmallthings.hellcraft.client.danger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.hazard.BlowStyle;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.DangerPayload;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Maths;

/**
 * The moment a boss's blow lands (a danger mark fills, DangerMarks): it lands in its colour, so a blow reads
 * from across the arena and the boss stays in plain sight. A boss's blow lands in its own way (BlowStyle: its shape, its sparks, its
 * sound). For the rest the blow's clean shape sweeps or rolls out (BlowShapes), red
 * bursts into fire and flying earth and cracks the floor (Cracks), white throws a few sparks, purple tears open in violet; a
 * circle sends a column up from its heart, and the view shakes for whoever stands close. Drawn on the client, from the mark alone.
 */
public final class Impacts {
	private Impacts() {
	}

	private static final int[][] DUST = {{0xFF2A10, 0xFF8A1E, 0x5A0A05}, {0xFFFFFF, 0xFFF2B0, 0xBFE8FF}, {0xB040FF, 0xE070FF, 0x4A1080}};
	/**
	 * A boss's own blow (BlowStyle): the colours of its dust, the two particles it throws, and the sound it adds under the
	 * impact. The impact of its colour is still heard, softer, since it says how hard it was.
	 */
	private record Own(int[] dust, ParticleOptions first, ParticleOptions second, Holder<SoundEvent> sound, float volume, float pitch) {
	}

	private static Own own(BlowStyle style) {
		return switch (style) {
			case PLAIN -> null;
			case JUDGE -> new Own(new int[]{0xE8B84A, 0xFFF0B8, 0x6A4310}, ParticleTypes.END_ROD, ParticleTypes.ENCHANTED_HIT, HellSounds.WORLD_CHIME, 0.7f, 0.55f);
			case BEAST -> new Own(new int[]{0xB01818, 0xE8D8C8, 0x4A2A18}, ParticleTypes.CRIT, ParticleTypes.CRIMSON_SPORE, HellSounds.CERBERUS_GROWL, 0.5f, 1.2f);
			case GOLD -> new Own(new int[]{0xFFD24A, 0xFFF2A0, 0xB07A10}, ParticleTypes.WAX_ON, ParticleTypes.CRIT, HellSounds.RULES_COINS, 0.9f, 1.0f);
			case WATER -> new Own(new int[]{0x7FD0C4, 0xEFFFFC, 0x205F58}, ParticleTypes.SPLASH, ParticleTypes.FALLING_WATER, HellSounds.PHLEGYAS_SPLASH, 0.6f, 1.15f);
			case TALON -> new Own(new int[]{0xFF4030, 0x8A1010, 0xFFC0A8}, ParticleTypes.DAMAGE_INDICATOR, ParticleTypes.CRIT, HellSounds.FURIES_DASH, 0.7f, 1.25f);
			case HERESY -> new Own(new int[]{0xFF7A1E, 0xFFD060, 0x601008}, ParticleTypes.FLAME, ParticleTypes.LAVA, HellSounds.HAZARD_FLARE, 0.7f, 0.9f);
			case BULL -> new Own(new int[]{0x8A5A38, 0xC88A50, 0x3A1C10}, ParticleTypes.CAMPFIRE_COSY_SMOKE, ParticleTypes.CRIT, HellSounds.MINOTAUR_STOMP, 0.8f, 0.95f);
			case SERPENT -> new Own(new int[]{0x9A3AD8, 0x9CFF5A, 0x2A5A10}, ParticleTypes.WITCH, ParticleTypes.ITEM_SLIME, HellSounds.SLAG_HISS, 0.8f, 1.15f);
			case FORGE -> new Own(new int[]{0xFFC040, 0xFFFFFF, 0xFF5A10}, ParticleTypes.LAVA, ParticleTypes.ELECTRIC_SPARK, HellSounds.SLAG_POP, 0.9f, 0.9f);
			case WINGS -> new Own(new int[]{0xFFE9A0, 0xFFFFFF, 0xFFC86A}, ParticleTypes.END_ROD, ParticleTypes.WAX_OFF, HellSounds.WORLD_CHIME, 0.7f, 1.25f);
			case ROCK -> new Own(new int[]{0xC8B090, 0x8A7864, 0x5A4A3C}, ParticleTypes.POOF, ParticleTypes.CAMPFIRE_COSY_SMOKE, HellSounds.WORLD_STONE_GRIND, 0.7f, 1.1f);
			case STAR -> new Own(new int[]{0xFFFFFF, 0xBFE0FF, 0x6FA8FF}, ParticleTypes.ELECTRIC_SPARK, ParticleTypes.END_ROD, HellSounds.FALLEN_STAR, 0.45f, 1.3f);
			case ICE -> new Own(new int[]{0xE8F6FF, 0xA8D8FF, 0x5A90D0}, ParticleTypes.SNOWFLAKE, ParticleTypes.WHITE_ASH, HellSounds.EMPEROR_ICICLE, 0.8f, 0.85f);
		};
	}

	/** At most this many points of a mark erupt (big marks are sampled more thinly). */
	private static final int MAX_POINTS = 90;
	private static final int SHAKE = 14;

	private static float shake;
	private static int shakeAge = -1;

	/** A mark's blow has landed: make it erupt. */
	static void land(DangerPayload p, double x, double z) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		RandomSource random = level.getRandom();
		int colour = Math.min(DUST.length - 1, p.colour());
		Own own = own(BlowStyle.of(p.style()));
		Danger.Shape shape = Danger.Shape.values()[p.shape()];
		double size = Math.max(1, p.size());
		// the inside: points spread over the mark, each a burst of dust, the colour's own fire and the ground's crumbs
		double area = switch (shape) {
			case CIRCLE -> Math.PI * size * size;
			case RING -> Math.PI * (size * size - p.width() * p.width());
			case LINE -> size * p.width() * 2;
			case CONE -> size * size * p.width();
			case CLEAR -> 0;
		};
		// a blade's blow throws little; the shape of it (BlowShapes) is what shows
		int points = colour == 1 || own != null ? Maths.clamp((int) (area * 0.18), 5, 22) : Maths.clamp((int) (area * 0.5), 10, MAX_POINTS);
		for (int i = 0; i < points; i++) {
			Vec3 at = inside(p, shape, x, z, size, random);
			if (at == null) {
				continue;
			}
			burst(level, colour, own, at, random, 1.0);
		}
		BlowShapes.land(p, x, z);
		if (own == null && shape == Danger.Shape.CIRCLE && colour != 1) {
			column(level, colour, x, ground(level, x, p.y(), z), z, Math.min(7, 2 + size * 0.7), random);
		}
		Cracks.land(level, p, x, z);
		sound(level, colour, own, x, p.y(), z, size, random);
		// close by, the ground jumps under you
		if (mc.player != null) {
			double near = Math.sqrt(mc.player.distanceToSqr(x, p.y(), z)) - size;
			float strength = (float) Maths.clamp(1.0 - near / 14.0, 0, 1) * (float) Maths.clamp(size / 6.0, 0.35, 1.0);
			if (strength > shake * (1f - Math.max(0, shakeAge) / (float) SHAKE)) {
				shake = strength;
				shakeAge = 0;
			}
		}
	}

	/** A random point inside the mark at ground height, or null. */
	private static Vec3 inside(DangerPayload p, Danger.Shape shape, double x, double z, double size, RandomSource random) {
		ClientLevel level = Minecraft.getInstance().level;
		double px;
		double pz;
		switch (shape) {
			case CIRCLE -> {
				double r = size * Math.sqrt(random.nextDouble());
				double a = random.nextDouble() * Math.PI * 2;
				px = x + Math.cos(a) * r;
				pz = z + Math.sin(a) * r;
			}
			case RING -> {
				double r = Mth.lerp(Math.sqrt(random.nextDouble()), p.width(), size);
				double a = random.nextDouble() * Math.PI * 2;
				px = x + Math.cos(a) * r;
				pz = z + Math.sin(a) * r;
			}
			case LINE -> {
				double along = random.nextDouble() * size;
				double across = (random.nextDouble() * 2 - 1) * p.width();
				px = x + Math.cos(p.angle()) * along - Math.sin(p.angle()) * across;
				pz = z + Math.sin(p.angle()) * along + Math.cos(p.angle()) * across;
			}
			case CONE -> {
				double r = size * Math.sqrt(random.nextDouble());
				double a = p.angle() + (random.nextDouble() * 2 - 1) * p.width();
				px = x + Math.cos(a) * r;
				pz = z + Math.sin(a) * r;
			}
			default -> {
				return null;
			}
		}
		return new Vec3(px, ground(level, px, p.y(), pz), pz);
	}

	/** One point of the eruption: big dust thrown up, the colour's own fire or light, and crumbs of the ground. */
	private static void burst(ClientLevel level, int colour, Own style, Vec3 at, RandomSource random, double force) {
		int[] dust = style == null ? DUST[colour] : style.dust;
		add(level, new DustParticleOptions(dust[random.nextInt(dust.length)], 1.0f + random.nextFloat() * 1.0f), at.x, at.y + 0.2, at.z,
				(random.nextDouble() - 0.5) * 0.2, 0.15 + random.nextDouble() * 0.35 * force, (random.nextDouble() - 0.5) * 0.2);
		ParticleOptions own = style != null ? random.nextInt(3) == 0 ? style.second : style.first : switch (colour) {
			case 0 -> random.nextInt(3) == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME;
			case 1 -> random.nextBoolean() ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK;
			default -> random.nextBoolean() ? ParticleTypes.WITCH : ParticleTypes.REVERSE_PORTAL;
		};
		add(level, own, at.x, at.y + 0.3, at.z, (random.nextDouble() - 0.5) * 0.25, 0.25 + random.nextDouble() * 0.5 * force, (random.nextDouble() - 0.5) * 0.25);
		if (random.nextInt(3) == 0) {
			BlockState ground = level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
			if (!ground.isAir()) {
				for (int k = 0; k < 3; k++) {
					add(level, new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.2, at.z,
							(random.nextDouble() - 0.5) * 0.5, 0.4 + random.nextDouble() * 0.5 * force, (random.nextDouble() - 0.5) * 0.5);
				}
			}
		}
		if (style == null && colour == 0 && random.nextInt(4) == 0) {
			add(level, ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.5, at.z, 0, 0.12, 0);
		}
	}

	/** A column of the colour's fire or light rising from the heart of a circle. */
	private static void column(ClientLevel level, int colour, double x, double y, double z, double height, RandomSource random) {
		add(level, ColorParticleOption.create(ParticleTypes.FLASH, DUST[colour][0]), x, y + 1, z, 0, 0, 0);
		for (int i = 0; i < 22; i++) {
			double h = random.nextDouble() * height;
			ParticleOptions own = switch (colour) {
				case 0 -> ParticleTypes.FLAME;
				case 1 -> ParticleTypes.END_ROD;
				default -> ParticleTypes.WITCH;
			};
			add(level, own, x + (random.nextDouble() - 0.5) * 0.8, y + h, z + (random.nextDouble() - 0.5) * 0.8, 0, 0.15 + random.nextDouble() * 0.3, 0);
			add(level, new DustParticleOptions(DUST[colour][random.nextInt(3)], 1.8f), x + (random.nextDouble() - 0.5), y + h, z + (random.nextDouble() - 0.5),
					0, 0.1, 0);
		}
		if (colour == 0) {
			for (int i = 0; i < 2; i++) {
				add(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, x + (random.nextDouble() - 0.5) * 2, y + 0.5, z + (random.nextDouble() - 0.5) * 2, 0, 0.08, 0);
			}
		}
	}

	private static void sound(ClientLevel level, int colour, Own own, double x, double y, double z, double size, RandomSource random) {
		SoundEvent sound = switch (colour) {
			case 0 -> HellSounds.IMPACT_BOOM.value();
			case 1 -> HellSounds.IMPACT_SMASH.value();
			default -> HellSounds.IMPACT_BURST.value();
		};
		float volume = (float) Maths.clamp(0.5 + size / 10, 0.6, 1.6);
		level.playLocalSound(x, y, z, sound, SoundSource.HOSTILE, own == null ? volume : volume * 0.5f, 0.75f + random.nextFloat() * 0.2f, false);
		if (own != null) {
			level.playLocalSound(x, y, z, own.sound.value(), SoundSource.HOSTILE, volume * own.volume, own.pitch * (0.95f + random.nextFloat() * 0.1f), false);
		}
	}

	private static void add(ClientLevel level, ParticleOptions particle, double x, double y, double z, double vx, double vy, double vz) {
		// none right in front of the eyes: a blow that lands on the player would fill the view with one spark
		Minecraft mc = Minecraft.getInstance();
		Vec3 eye = mc.player == null || !mc.options.getCameraType().isFirstPerson() ? null : mc.player.getEyePosition();
		if (eye != null && particle.getType() != ParticleTypes.FLASH && Math.hypot(x - eye.x, z - eye.z) < 1.4 && Math.abs(y - eye.y) < 3) {
			return;
		}
		level.addAlwaysVisibleParticle(particle, true, x, y, z, vx, vy, vz);
	}

	private static double ground(ClientLevel level, double x, double y, double z) {
		return DangerMarks.ground(level, Mth.floor(x), y, Mth.floor(z));
	}

	public static void tick() {
		if (shakeAge >= 0 && ++shakeAge > SHAKE) {
			shakeAge = -1;
		}
	}

	/** How far a nearby impact throws the view this frame (degrees of yaw and pitch), or zeros. */
	public static float[] shake(float partialTicks) {
		if (shakeAge < 0) {
			return new float[]{0, 0};
		}
		float t = shakeAge + partialTicks;
		float k = shake * 1.4f * (1f - t / SHAKE);
		return new float[]{k * (Mth.sin(t * 3.1f) * 1.1f + Mth.sin(t * 7.3f) * 0.4f), k * (Mth.cos(t * 3.7f) * 1.2f + Mth.sin(t * 8.9f) * 0.3f)};
	}
}
