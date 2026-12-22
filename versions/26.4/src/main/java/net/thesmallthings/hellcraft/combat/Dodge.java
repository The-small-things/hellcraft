package net.thesmallthings.hellcraft.combat;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.blood.LayerEnchants;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.entity.boss.gen.PlayerMovesAnim;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.FeelPayload;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Replay;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The dodge roll (the Dash key, for everyone while Hellcraft's combat is on): a tumble the way you're moving that costs
 * stamina, and for a few ticks in the middle of it blows pass through you. The client moves its own player (a player's
 * movement is the client's to decide) and plays the roll at once; the server takes the stamina, keeps the time between
 * rolls and decides which blows miss. Sidestep leggings make it cheaper, longer and safer (blood/LayerEnchants).
 */
public final class Dodge {
	private Dodge() {
	}

	/** The roll's length in ticks, as animated. */
	public static final int TICKS = PlayerMovesAnim.ROLL.ticks;
	/** The tick into the roll at which blows start to miss. */
	private static final int EVADE_FROM = 1;

	/** A rush: when it began and how long the client takes over it. */
	private record Rush(long started, int ticks) {
	}

	/** How far off a foe may be to rush at (blocks), the longest a rush lasts, and what it costs in rolls. */
	public static final double RUSH_REACH = 26;
	public static final int RUSH_TICKS = 12;
	public static final float RUSH_COST = 1.25f;
	/** Blows miss for the first ticks of a rush, fewer than a roll's: it is for closing in, not for slipping blows. */
	private static final int RUSH_EVADES = 5;

	private static final Map<UUID, Rush> RUSHES = new HashMap<>();
	private static final Map<UUID, Long> STARTED = new HashMap<>();
	/** The last blow that passed through each roller, so one blow counts once. */
	private static final Map<UUID, Long> PRAISED = new HashMap<>();

	static void register() {
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Replay.tick(server -> RollShape.tick(false)));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player && evading(player) && dodgeable(source)) {
				passedThrough(player);
				return false;
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			STARTED.remove(entity.getUUID());
			RUSHES.remove(entity.getUUID());
			PRAISED.remove(entity.getUUID());
		});
	}

	static void forget(ServerPlayer player) {
		STARTED.remove(player.getUUID());
		RUSHES.remove(player.getUUID());
		PRAISED.remove(player.getUUID());
	}

	/** What a roll costs this player. */
	public static float cost(ServerPlayer player) {
		return cost(HellConfig.get().dodgeCost, LayerEnchants.level(player, LayerEnchants.SIDESTEP));
	}

	static float cost(float base, int sidestep) {
		return base * Math.max(0.4f, 1.0f - 0.2f * sidestep);
	}

	public static int invulnerableTicks(int base, int sidestep) {
		return Math.min(TICKS - EVADE_FROM, base + 2 * sidestep);
	}

	/**
	 * The client rolled (it has already begun to move). Returns false if the server won't have it: then the roll is only a
	 * stumble, with no blows missing.
	 */
	public static boolean roll(ServerPlayer player, float x, float z) {
		if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.isFallFlying() || player.isSwimming()
				|| player.isUsingItem() && !Guard.guarding(player)) {
			return false;
		}
		long now = player.level().getGameTime();
		if (!rested(player, now)) {
			return false;
		}
		if (!Stamina.spend(player, cost(player))) {
			return false;
		}
		if (player.isUsingItem()) {
			player.stopUsingItem();
		}
		Swing.cancel(player);
		RUSHES.remove(player.getUUID());
		STARTED.put(player.getUUID(), now);
		RollShape.start(player);
		Vec3 dir = new Vec3(x, 0, z);
		if (dir.lengthSqr() < 1.0e-4) {
			double yaw = Math.toRadians(player.getYRot());
			dir = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw));
		}
		dir = dir.normalize();
		Combat.show(player, PlayerMovesAnim.ROLL, (float) dir.x, (float) dir.z, 1.0f, false);
		ServerLevel level = player.level();
		level.playSound(null, player.blockPosition(), HellSounds.COMBAT_ROLL.value(), SoundSource.PLAYERS, 0.5f, 1.12f);
		level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 0.15, player.getZ(), 6, 0.25, 0.05, 0.25, 0.01);
		return true;
	}

	/** Long enough since the last roll or rush for another. */
	private static boolean rested(ServerPlayer player, long now) {
		Long last = STARTED.get(player.getUUID());
		Rush rush = RUSHES.get(player.getUUID());
		int wait = HellConfig.get().dodgeCooldownTicks;
		return (last == null || now - last >= wait) && (rush == null || now - rush.started >= wait);
	}

	/**
	 * The client rushes at the foe it has locked on to (client/combat/LockOn, RollControl.tryRush): it carries itself there;
	 * here the stamina is taken, the first ticks let blows pass, and everyone sees it. Never at a player: a lock can't be
	 * put on one, so nobody is run down by a key press.
	 */
	public static boolean rush(ServerPlayer player, int target, int ticks) {
		if (!Combat.armed(player) || !player.isAlive() || player.isSpectator() || player.isPassenger() || player.isFallFlying() || player.isSwimming()
				|| player.isUsingItem() && !Guard.guarding(player)) {
			return false;
		}
		net.minecraft.world.entity.Entity foe = player.level().getEntity(target);
		if (foe == null || foe instanceof net.minecraft.world.entity.player.Player || !foe.isAlive()
				|| foe.getBoundingBox().distanceToSqr(player.position()) > (RUSH_REACH + 4) * (RUSH_REACH + 4)) {
			return false;
		}
		long now = player.level().getGameTime();
		if (!rested(player, now) || !Stamina.spend(player, cost(player) * RUSH_COST)) {
			return false;
		}
		if (player.isUsingItem()) {
			player.stopUsingItem();
		}
		Swing.cancel(player);
		int length = Math.max(4, Math.min(RUSH_TICKS, ticks));
		RUSHES.put(player.getUUID(), new Rush(now, length));
		Combat.show(player, PlayerMovesAnim.RUSH, 0, 0, PlayerMovesAnim.RUSH.ticks / (float) length, false);
		player.level().playSound(null, player.blockPosition(), net.thesmallthings.hellcraft.hazard.Cue.RUSH.sound().value(), SoundSource.PLAYERS, 0.8f, 1.0f);
		return true;
	}

	/** Mid-roll at all (stamina waits, guards drop), or on the way in a rush. */
	public static boolean rolling(ServerPlayer player) {
		Rush rush = RUSHES.get(player.getUUID());
		if (rush != null && player.level().getGameTime() - rush.started < rush.ticks - 2) {
			return true;
		}
		Long started = STARTED.get(player.getUUID());
		return started != null && player.level().getGameTime() - started < TICKS;
	}

	/** The earliest tick into a roll from which a guard may cut it short: its "recover", up off the ground. */
	public static final int GUARD_FROM = PlayerMovesAnim.ROLL.at("recover");

	/**
	 * The tick into a roll from which a guard may cut it short: its "recover", and never while blows still pass through
	 * (Sidestep and the dodgeInvulnerableTicks setting make that part longer). The client asks the same (RollControl), with
	 * the safe ticks the server sent, so it never raises a guard the server won't.
	 */
	public static int guardFrom(int invulnerableBase, int sidestep) {
		return Math.max(GUARD_FROM, EVADE_FROM + invulnerableTicks(invulnerableBase, sidestep));
	}

	/** Whether a guard may go up now: not rolling, or past the part of the roll where blows pass through. */
	public static boolean mayGuard(ServerPlayer player) {
		Long started = STARTED.get(player.getUUID());
		if (started == null || !rolling(player)) {
			return !evading(player);
		}
		int from = guardFrom(HellConfig.get().dodgeInvulnerableTicks, LayerEnchants.level(player, LayerEnchants.SIDESTEP));
		return player.level().getGameTime() - started >= from && !evading(player);
	}

	/** In the part of a roll where blows pass through. */
	public static boolean evading(ServerPlayer player) {
		Rush rush = RUSHES.get(player.getUUID());
		if (rush != null) {
			long into = player.level().getGameTime() - rush.started;
			if (into >= EVADE_FROM && into < EVADE_FROM + RUSH_EVADES) {
				return true;
			}
		}
		Long started = STARTED.get(player.getUUID());
		if (started == null) {
			return false;
		}
		long into = player.level().getGameTime() - started;
		int ticks = invulnerableTicks(HellConfig.get().dodgeInvulnerableTicks, LayerEnchants.level(player, LayerEnchants.SIDESTEP));
		return into >= EVADE_FROM && into < EVADE_FROM + ticks;
	}

	/** What a roll can slip: blows and shots from someone or something, a boss's marks, blasts. Not fire, falls, drowning or magic. */
	static boolean dodgeable(DamageSource source) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		return source.getEntity() != null || source.getDirectEntity() != null || source.is(Danger.JUDGEMENT) || source.is(DamageTypeTags.IS_EXPLOSION);
	}

	private static void passedThrough(ServerPlayer player) {
		long now = player.level().getGameTime();
		Long last = PRAISED.get(player.getUUID());
		if (last != null && now - last < TICKS) {
			return;
		}
		PRAISED.put(player.getUUID(), now);
		// a blow slipped: a breath of stamina back, and the player hears and feels it
		Stamina.restore(player, 8);
		Combat.feel(player, FeelPayload.Kind.DODGED, 1.0f);
		ServerLevel level = player.level();
		net.thesmallthings.hellcraft.hazard.Cue.DODGE.play(level, player.getX(), player.getY() + 1, player.getZ(), 1.0f, 1.0f);
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.9, player.getZ(), 5, 0.3, 0.4, 0.3, 0.01);
		net.thesmallthings.hellcraft.hazard.guardian.GuardianManager.dodged(player);
		net.thesmallthings.hellcraft.hazard.lucifer.LuciferManager.dodged(player);
	}

	static String selfTest() {
		if (cost(30, 0) != 30 || cost(30, 2) >= cost(30, 1) || cost(30, 9) <= 0) {
			return "a roll's cost should fall with Sidestep and never reach nothing";
		}
		if (invulnerableTicks(8, 0) != 8 || invulnerableTicks(8, 3) > TICKS) {
			return "a roll's safe ticks should fit inside the roll";
		}
		if (guardFrom(8, 0) != GUARD_FROM || guardFrom(8, 1) <= GUARD_FROM || guardFrom(8, 1) < EVADE_FROM + invulnerableTicks(8, 1)) {
			return "a guard should cut a roll short at its recover, and never while blows still pass through";
		}
		return "";
	}
}
