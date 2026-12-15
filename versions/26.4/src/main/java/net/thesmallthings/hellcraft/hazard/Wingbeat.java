package net.thesmallthings.hellcraft.hazard;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.hazard.lucifer.LuciferManager;
import net.thesmallthings.hellcraft.net.WingbeatPayload;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;

/**
 * Lucifer's wingbeat (L1): every few minutes, all over Hell at once, the ground shudders and a cold wind blows from the
 * centre: the screen shakes, a great slow flap is heard, and frost creeps in at the screen's edges, stronger the deeper
 * you are (client/layer/Wingbeat). In Cocytus it chills you too, and a gust pours out of his pit for a few seconds,
 * shoving whoever stands at its mouth away from him ({@link #gust}). The first time, a plain tip says what it was. During
 * his fight his own wingbeats come from the fight instead.
 */
public final class Wingbeat {
	private Wingbeat() {
	}

	/** Hint bit: the first wingbeat someone feels. */
	private static final int HINT = 41;
	private static long next = -1;

	/** The gust at the mouth of Lucifer's pit: it blows outward for this many ticks after each beat. */
	private static final int GUST_TICKS = 50;
	/** It reaches from inside the rim out to here (blocks from the centre), strongest at the rim. */
	private static final double GUST_INNER = InfernoGeometry.PIT_RADIUS - 8;
	private static final double GUST_OUTER = InfernoGeometry.PIT_RADIUS + 70;
	private static int gust;

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(WingbeatPayload.TYPE, WingbeatPayload.CODEC);
	}

	public static void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level) || HellConfig.get().wingbeatMinutes <= 0) {
			return;
		}
		if (gust > 0) {
			gust(level);
		}
		long now = level.getGameTime();
		if (next < 0) {
			next = now + schedule(level);
			return;
		}
		if (now < next) {
			return;
		}
		next = now + schedule(level);
		if (LuciferManager.fighting()) {
			return;
		}
		int felt = 0;
		for (ServerPlayer p : level.players()) {
			beat(p, strengthAt(p.getX(), p.getZ()));
			felt++;
		}
		gust = GUST_TICKS;
		HellcraftMod.LOGGER.info("Lucifer's wings beat ({} felt it); a gust blows out of his pit", felt);
	}

	/**
	 * One tick of the gust out of Lucifer's pit: a wall of wind and snow pouring up over the rim and outward, shoving
	 * everyone at the mouth of the pit (on the rim, the ice round it, the foot of the Spines' stairs) away from him,
	 * hardest at the rim and as the gust first hits. Crouching braces against it.
	 */
	private static void gust(ServerLevel level) {
		double force = 0.16 * Math.sin(Math.PI * gust / (double) GUST_TICKS) + 0.04;
		gust--;
		int pushed = 0;
		for (ServerPlayer p : level.players()) {
			double r = Math.sqrt(p.getX() * p.getX() + p.getZ() * p.getZ());
			if (r < GUST_INNER || r > GUST_OUTER || p.isSpectator() || p.getAbilities().flying || r < 1) {
				continue;
			}
			double near = 1 - (r - GUST_INNER) / (GUST_OUTER - GUST_INNER);
			double push = force * near * (p.isShiftKeyDown() ? 0.35 : 1.0);
			p.push(p.getX() / r * push, p.onGround() ? 0.02 * near : 0, p.getZ() / r * push);
			net.thesmallthings.hellcraft.util.Feedback.syncMotion(p);
			pushed++;
		}
		// the wind made visible: snow and cloud streaming outward over the rim, all round (seen from anywhere near)
		if (gust % 2 == 0) {
			net.minecraft.util.RandomSource random = level.getRandom();
			for (int i = 0; i < 24; i++) {
				double a = random.nextDouble() * Math.PI * 2;
				double r = InfernoGeometry.PIT_RADIUS - 4 + random.nextDouble() * 30;
				double y = InfernoGeometry.PIT_FLOOR_Y + 8 + random.nextDouble() * 18;
				double speed = 0.6 + random.nextDouble() * 0.6;
				net.minecraft.core.particles.ParticleOptions kind = i % 3 == 0 ? net.minecraft.core.particles.ParticleTypes.CLOUD
						: net.minecraft.core.particles.ParticleTypes.SNOWFLAKE;
				// count 0: the offsets are the particle's velocity
				level.sendParticles(kind, true, true, Math.cos(a) * r, y, Math.sin(a) * r, 0, Math.cos(a), 0.12, Math.sin(a), speed);
			}
		}
		if (gust == GUST_TICKS - 1 && pushed > 0) {
			HellcraftMod.LOGGER.info("The gust out of Lucifer's pit caught {} at its mouth", pushed);
		}
	}

	/** Ticks to the next beat: the configured minutes, give or take a third. */
	private static long schedule(ServerLevel level) {
		double minutes = HellConfig.get().wingbeatMinutes;
		return Math.max(200, Math.round(minutes * 1200 * (0.67 + 0.66 * level.getRandom().nextDouble())));
	}

	/** How hard the beat is felt here: faint at the rim, overwhelming at the bottom. */
	public static float strengthAt(double x, double z) {
		double depth = 1.0 - Math.min(1.0, Math.sqrt(x * x + z * z) / InfernoGeometry.outerRadius(net.thesmallthings.hellcraft.world.Zone.DARK_WOOD));
		return (float) (0.15 + 0.85 * Math.pow(depth, 2.5));
	}

	/** One beat felt by one player (also used by the Emperor's own wingbeat, at full strength). */
	public static void beat(ServerPlayer player, float strength) {
		if (ServerPlayNetworking.canSend(player, WingbeatPayload.TYPE)) {
			ServerPlayNetworking.send(player, new WingbeatPayload(strength));
		}
		if (InfernoGeometry.zoneAt(player.getX(), player.getZ()).circle() == Circle.TREACHERY && player.canFreeze()) {
			// the wind that froze Cocytus: a sudden chill
			player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() + 40, player.getTicksFrozen() + Math.round(60 * strength)));
			if (strength > 0.5f) {
				Frost.chill(player, Math.round(60 * strength));
			}
		}
		CircleHazards.hintOnce(player, HINT, "That was Lucifer's wings. The deeper you go, the harder they push.");
	}

	/** Only the shake and the boom (a slammed hand, nearby): no frost, no tip. */
	public static void shake(ServerPlayer player, float strength) {
		if (ServerPlayNetworking.canSend(player, WingbeatPayload.TYPE)) {
			ServerPlayNetworking.send(player, new WingbeatPayload(-strength));
		}
	}

	/** /hellcraft wingbeat: one beat now, for everyone. */
	public static String now(MinecraftServer server) {
		next = 0;
		tick(server);
		return "Lucifer's wings beat.";
	}
}
