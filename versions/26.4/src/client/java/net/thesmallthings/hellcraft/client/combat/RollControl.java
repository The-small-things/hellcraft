package net.thesmallthings.hellcraft.client.combat;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.blood.LayerEnchants;
import net.thesmallthings.hellcraft.client.combat.anim.PlayerAnimator;
import net.thesmallthings.hellcraft.combat.Combat;
import net.thesmallthings.hellcraft.combat.Dodge;
import net.thesmallthings.hellcraft.combat.Guard;
import net.thesmallthings.hellcraft.entity.boss.gen.PlayerMovesAnim;
import net.thesmallthings.hellcraft.net.CombatPayload;
import net.thesmallthings.hellcraft.net.DashPayload;

/**
 * This client's own dodge roll (combat/Dodge on the server). A player's movement is the client's to decide, so the roll
 * starts the moment the key goes down: the body tumbles (the ROLL clip) and for ten ticks the client carries the player
 * along the roll's line at a speed that rises fast and eases out, however the keys are held. The server is told, takes
 * the stamina and decides which blows miss.
 */
public final class RollControl {
	private RollControl() {
	}

	/** The share of the roll's distance covered in each of its moving ticks: quick off the mark, easing to a stop. */
	private static final float[] PACE = {1.0f, 1.25f, 1.3f, 1.25f, 1.15f, 1.0f, 0.85f, 0.65f, 0.45f, 0.25f};
	private static final float PACE_SUM;

	static {
		float sum = 0;
		for (float p : PACE) {
			sum += p;
		}
		PACE_SUM = sum;
	}

	/** Ticks into the roll's carry (-1: not carrying). Ends with PACE, or when a guard cuts it short. */
	private static int tick = -1;
	/** Ticks into the roll as the server counts it (combat/Dodge: Dodge.TICKS long, -1: not rolling); a guard doesn't end it. */
	private static int age = -1;
	private static double dirX;
	private static double dirZ;
	private static float distance;
	private static int cooldown;

	/** The rush at a locked foe: ticks into it (-1: none), how long it takes, whom at, and how far each tick goes. */
	private static int rushTick = -1;
	private static int rushTicks;
	private static int rushTarget = -1;
	private static double rushStep;
	/** The attack key was pressed on the way: the cut comes as the player arrives. */
	private static boolean rushCut;
	/** A rush stops this short of its foe's body (blocks): at a blade's reach. */
	private static final double RUSH_STOP = 1.7;
	/** Nearer than this there is nothing to rush: Dash rolls. */
	private static final double RUSH_LEAST = 5;

	public static boolean rushing() {
		return rushTick >= 0;
	}

	/** An attack pressed mid-rush: kept for the moment it arrives. */
	public static void cutOnArrival() {
		rushCut = true;
	}

	public static boolean rolling() {
		return tick >= 0;
	}

	/** Mid-roll as the server sees it (its last ticks too, after the carry stops): swings wait. */
	public static boolean busy() {
		return age >= 0;
	}

	/**
	 * A guard may cut the roll short from its "recover", once blows no longer pass through: the same tick the server
	 * allows (combat/Dodge.guardFrom, with the safe ticks it sent and this player's Sidestep).
	 */
	public static boolean guardReady() {
		if (age < 0) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		int sidestep = mc.player == null ? 0 : LayerEnchants.level(mc.player, LayerEnchants.SIDESTEP);
		return age >= net.thesmallthings.hellcraft.combat.Dodge.guardFrom(Combat.rules(true).dodgeInvulnerable(), sidestep);
	}

	/** The guard went up: the roll stops carrying the player. */
	public static void stop() {
		tick = -1;
		rushTick = -1;
		rushCut = false;
	}

	public static void reset() {
		tick = -1;
		rushTick = -1;
		rushCut = false;
		age = -1;
		cooldown = 0;
	}

	/** The Dash key, with Hellcraft's combat on: x, z is the way the keys point in the world (nothing: a hop back). */
	public static void tryRoll(Minecraft mc, double x, double z) {
		LocalPlayer player = mc.player;
		CombatPayload rules = Combat.rules(true);
		if (player == null || !player.isAlive() || player.isSpectator() || player.isPassenger() || player.isFallFlying() || player.isSwimming()
				|| rolling() || cooldown > 0) {
			return;
		}
		if (player.isUsingItem() && !Guard.guarding(player)) {
			return;
		}
		int sidestep = LayerEnchants.level(player, LayerEnchants.SIDESTEP);
		float cost = rules.dodgeCost() * Math.max(0.4f, 1.0f - 0.2f * sidestep);
		if (!player.hasInfiniteMaterials() && StaminaHud.stamina() < cost) {
			StaminaHud.refuse();
			return;
		}
		double len = Math.sqrt(x * x + z * z);
		if (len < 1.0e-4) {
			double yaw = Math.toRadians(player.getYRot());
			x = Math.sin(yaw);
			z = -Math.cos(yaw);
			len = 1;
		}
		dirX = x / len;
		dirZ = z / len;
		distance = rules.dodgeDistance() + 0.5f * sidestep;
		rushTick = -1;
		rushCut = false;
		tick = 0;
		age = 0;
		cooldown = rules.dodgeCooldown();
		if (!player.hasInfiniteMaterials()) {
			StaminaHud.predict(cost);
		}
		if (player.isUsingItem()) {
			mc.gameMode.releaseUsingItem(player);
		}
		player.setSprinting(false);
		SwingControl.cancel();
		float heading = (float) (Mth.atan2(-dirX, dirZ) * Mth.RAD_TO_DEG);
		PlayerAnimator.of(player).play(PlayerMovesAnim.ROLL, 1.0f, heading, 1.5f, 3.0f);
		net.thesmallthings.hellcraft.combat.RollShape.start(player);
		ClientPlayNetworking.send(new DashPayload((float) dirX, (float) dirZ));
		drive(player);
	}

	/**
	 * Dash with a foe locked on, well off, and the way forward held: instead of a roll, a rush that carries the player to
	 * within a blade's reach of it, afterimages behind. Returns false if there is nothing to rush at (then Dash rolls).
	 */
	public static boolean tryRush(Minecraft mc) {
		LocalPlayer player = mc.player;
		Entity foe = LockOn.target();
		if (player == null || foe == null || player.input.getMoveVector().y <= 0 || !player.isAlive() || player.isSpectator() || player.isPassenger()
				|| player.isFallFlying() || player.isSwimming() || player.isUsingItem() && !Guard.guarding(player)) {
			return false;
		}
		double gap = gap(player, foe);
		if (gap < RUSH_LEAST || gap > Dodge.RUSH_REACH) {
			return false;
		}
		if (rolling() || rushing() || cooldown > 0) {
			return true;
		}
		CombatPayload rules = Combat.rules(true);
		int sidestep = LayerEnchants.level(player, LayerEnchants.SIDESTEP);
		float cost = rules.dodgeCost() * Math.max(0.4f, 1.0f - 0.2f * sidestep) * Dodge.RUSH_COST;
		if (!player.hasInfiniteMaterials() && StaminaHud.stamina() < cost) {
			StaminaHud.refuse();
			return true;
		}
		if (!player.hasInfiniteMaterials()) {
			StaminaHud.predict(cost);
		}
		if (player.isUsingItem()) {
			mc.gameMode.releaseUsingItem(player);
		}
		double way = gap - RUSH_STOP;
		rushTicks = Math.clamp((int) Math.round(way / 1.75) + 2, 6, Dodge.RUSH_TICKS);
		// its pace: quick off the mark, a long level stretch, two ticks to pull up (the shares below add up to this)
		rushStep = Math.min(2.2, way / (rushTicks - 1.35));
		rushTick = 0;
		rushTarget = foe.getId();
		rushCut = false;
		cooldown = Math.max(rules.dodgeCooldown(), rushTicks);
		player.setSprinting(false);
		SwingControl.cancel();
		PlayerAnimator.of(player).play(PlayerMovesAnim.RUSH, PlayerMovesAnim.RUSH.ticks / (float) rushTicks, Float.NaN, 1.5f, 4.0f);
		AfterImages.rush(player, rushTicks, foe.getX() - player.getX(), foe.getZ() - player.getZ());
		ClientPlayNetworking.send(new DashPayload(0, 0, foe.getId(), rushTicks));
		rush(player, foe);
		return true;
	}

	/** The flat distance from the player to the nearest side of a foe's body. */
	private static double gap(LocalPlayer player, Entity foe) {
		return Math.hypot(foe.getX() - player.getX(), foe.getZ() - player.getZ()) - foe.getBbWidth() / 2 - player.getBbWidth() / 2;
	}

	private static void rush(LocalPlayer player, Entity foe) {
		double share = rushTick == 0 ? 0.65 : rushTick == rushTicks - 1 ? 0.35 : rushTick == rushTicks - 2 ? 0.65 : 1;
		double step = Math.min(rushStep * share, Math.max(0, gap(player, foe) - RUSH_STOP));
		double dx = foe.getX() - player.getX();
		double dz = foe.getZ() - player.getZ();
		double d = Math.max(1.0e-3, Math.hypot(dx, dz));
		double rise = player.getDeltaMovement().y;
		if (player.horizontalCollision && player.onGround() && step > 0.2) {
			// a step in the way: over it
			rise = 0.42;
		} else if (rise < 0) {
			// it skims over small gaps instead of dropping into them
			rise *= 0.4;
		}
		player.setDeltaMovement(dx / d * step, rise, dz / d * step);
	}

	public static void tick(Minecraft mc) {
		if (cooldown > 0) {
			cooldown--;
		}
		LocalPlayer player = mc.player;
		if (player == null || !player.isAlive()) {
			tick = -1;
			age = -1;
			rushTick = -1;
			return;
		}
		if (rushTick >= 0) {
			rushTick++;
			Entity foe = player.level().getEntity(rushTarget);
			if (rushTick >= rushTicks || foe == null || !foe.isAlive() || player.isPassenger() || player.isInWater() && rushTick > 3
					|| gap(player, foe) <= RUSH_STOP + 0.1) {
				rushTick = -1;
				player.setDeltaMovement(player.getDeltaMovement().multiply(0.3, 1, 0.3));
				if (rushCut) {
					rushCut = false;
					SwingControl.click(mc);
				}
			} else {
				rush(player, foe);
			}
		}
		if (age >= 0 && ++age >= net.thesmallthings.hellcraft.combat.Dodge.TICKS) {
			age = -1;
		}
		if (tick >= 0) {
			tick++;
			if (tick >= PACE.length || player.isPassenger() || player.isInWater() && tick > 2) {
				tick = -1;
			} else {
				drive(player);
			}
		}
	}

	private static void drive(LocalPlayer player) {
		double speed = distance * PACE[tick] / PACE_SUM;
		Vec3 v = player.getDeltaMovement();
		player.setDeltaMovement(dirX * speed, v.y, dirZ * speed);
	}
}
