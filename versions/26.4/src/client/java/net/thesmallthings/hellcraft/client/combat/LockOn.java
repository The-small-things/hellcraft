package net.thesmallthings.hellcraft.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.client.DashKey;
import net.thesmallthings.hellcraft.client.FlashbackCompat;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.client.cutscene.CutscenePlayer;
import net.thesmallthings.hellcraft.client.render.FxQuads;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.entity.boss.EmperorEntity;
import net.thesmallthings.hellcraft.entity.boss.EmperorWeakPoint;
import net.thesmallthings.hellcraft.entity.boss.gen.EmperorAnim;
import net.thesmallthings.hellcraft.entity.monster.Mimic;
import net.thesmallthings.hellcraft.entity.npc.Damned;
import net.thesmallthings.hellcraft.entity.npc.Shade;
import net.thesmallthings.hellcraft.hazard.Cue;
import org.jetbrains.annotations.Nullable;

/**
 * Lock-on (key V): the view holds on one foe, a ring turning on its chest, so the player circles it, rolls any way and
 * strikes without steering. The view goes over the player's shoulder meanwhile (the player's own setting) and comes back
 * after. A flick of the mouse to one side takes the next foe that way; the key again, the foe's death (then the nearest
 * other, if one is close), {@link #LOSE} blocks or three seconds out of sight let go. With a foe locked and well off, Dash
 * and forward is a rush at it (RollControl.tryRush).
 *
 * <p>Only monsters and bosses can be locked on to, never players: it must not aim for anyone in a duel. While a bow,
 * crossbow or trident is drawn the mouse is the player's own again. All on this client: the server sees a player looking about.
 */
public final class LockOn {
	private LockOn() {
	}

	private static final double REACH = 32;
	private static final double BOSS_REACH = 48;
	private static final double LOSE = 56;
	/** Degrees off the crosshair within which the key finds a foe. */
	private static final double CONE = 50;
	/** Ticks out of sight before it lets go. */
	private static final int BLIND = 60;
	/** Mouse travel (its own units) within a moment that counts as a flick, and ticks between flicks. */
	private static final double FLICK = 260;
	private static final int FLICK_REST = 8;
	/** The view behind the shoulder: how far back, to the right and up. */
	private static final double BACK = 4.2;
	private static final double RIGHT = 1.55;
	private static final double UP = 0.55;

	@Nullable
	private static Entity target;
	private static int unseen;
	private static double flick;
	private static int flickRest;
	private static long lastFrame;
	/** The view this player used before, put back when the lock lets go (null: not changed). */
	@Nullable
	private static CameraType before;
	/** How far the view has moved to the shoulder (0 to 1), eased. */
	private static float framed;
	private static int age;
	private static int since;

	/** The foe locked on to, or null. */
	@Nullable
	public static Entity target() {
		return target;
	}

	/** The mouse isn't the player's to turn with now: a lock holds the view. */
	public static boolean holds() {
		return target != null && !aiming(Minecraft.getInstance().player);
	}

	/** Mouse movement while the lock holds the view: a flick to one side takes the next foe there. */
	public static void mouse(double dx) {
		flick += dx;
		if (flickRest > 0 || Math.abs(flick) < FLICK) {
			return;
		}
		int side = flick > 0 ? 1 : -1;
		flick = 0;
		flickRest = FLICK_REST;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			Entity next = find(mc.player, target, side);
			if (next != null) {
				take(mc, next);
			}
		}
	}

	public static void release() {
		target = null;
		unseen = 0;
		flick = 0;
		if (before != null) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
				mc.options.setCameraType(before);
			}
			before = null;
		}
	}

	private static void take(Minecraft mc, Entity foe) {
		if (target == null && before == null && Settings.lockOnBehind() && mc.options.getCameraType().isFirstPerson()) {
			before = mc.options.getCameraType();
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			framed = 0;
		}
		target = foe;
		unseen = 0;
		since = 0;
		if (mc.player != null) {
			mc.player.playSound(Cue.LOCK.sound().value(), 0.35f, 1.0f);
		}
	}

	/** Locks on to this foe at once (for the client tests), or lets go (null). */
	public static void set(@Nullable Entity foe) {
		if (foe == null) {
			release();
		} else {
			take(Minecraft.getInstance(), foe);
		}
	}

	/** Whether the key could take this foe (for the client tests). */
	public static boolean canLock(Entity e) {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && lockable(e, player);
	}

	public static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		age++;
		since++;
		boolean pressed = false;
		while (DashKey.LOCK_ON.consumeClick()) {
			pressed = true;
		}
		if (player == null || mc.level == null || !player.isAlive() || player.isSpectator() || CutscenePlayer.active() || FlashbackCompat.watching()) {
			release();
			return;
		}
		flick *= 0.6;
		if (flickRest > 0) {
			flickRest--;
		}
		if (pressed && mc.gui.screen() == null) {
			if (target != null) {
				release();
				return;
			}
			Entity foe = find(player, null, 0);
			if (foe != null) {
				take(mc, foe);
			}
		}
		if (target == null) {
			return;
		}
		if (target.level() != player.level() || !lockable(target, player) || target.distanceToSqr(player) > LOSE * LOSE) {
			// fallen, or gone: the nearest other foe close by takes its place
			boolean fell = target.level() == player.level() && target.distanceToSqr(player) <= LOSE * LOSE;
			Entity next = fell ? nearest(player) : null;
			if (next != null) {
				take(mc, next);
			} else {
				release();
			}
			return;
		}
		unseen = sees(player, target) ? 0 : unseen + 1;
		if (unseen > (target instanceof BossEntity ? BLIND * 4 : BLIND)) {
			release();
		}
	}

	private static boolean lockable(Entity e, LocalPlayer player) {
		if (!e.isAlive() || e.isRemoved() || e.isInvisible() || e instanceof Player || e instanceof Damned || e instanceof Shade) {
			return false;
		}
		if (e instanceof EmperorEntity emperor && emperor.animation() == EmperorAnim.DORMANT.ordinal()) {
			// he sleeps in the ice while the Fallen Seraph fights
			return false;
		}
		if (e instanceof BossEntity || e instanceof EmperorWeakPoint) {
			return true;
		}
		return e instanceof LivingEntity && e instanceof Enemy && !(e instanceof OwnableEntity owned && owned.getOwner() == player)
				&& !(e instanceof Mimic m && m.dormant());
	}

	/**
	 * Right up against the foe: holding forward goes no further (mixin/KeyboardInputMixin). Bodies don't stop each other, so
	 * the player would walk through it and the view would swing right round.
	 */
	public static boolean atArmsLength() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || target == null || player.getY() > target.getY() + target.getBbHeight() || player.getEyeY() < target.getY()) {
			return false;
		}
		// far enough off that the last step's slide still stops short of its body
		return RollControl.gap(player, target) < 1.1;
	}

	/** The point looked at: the chest, eased between ticks. */
	private static Vec3 heart(Entity e, float partial) {
		return e.getPosition(partial).add(0, e.getBbHeight() * (e instanceof LivingEntity ? 0.62 : 0.5), 0);
	}

	private static boolean sees(LocalPlayer player, Entity e) {
		Vec3 eye = player.getEyePosition();
		// a big body is looked for at its sides too: a pillar in front of a colossus doesn't hide him
		double side = e.getBbWidth() > 2 ? e.getBbWidth() * 0.4 : 0;
		Vec3 across = new Vec3(eye.z - e.getZ(), 0, e.getX() - eye.x).normalize().scale(side);
		for (int i = 0; i < (side > 0 ? 9 : 3); i++) {
			double h = i % 3 == 0 ? 0.62 : i % 3 == 1 ? 0.95 : 0.3;
			Vec3 at = e.position().add(0, e.getBbHeight() * h, 0).add(across.scale(i / 3 == 0 ? 0 : i / 3 == 1 ? 1 : -1));
			if (player.level().clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The foe nearest the crosshair (a boss before its small fry); with a side (-1 left, 1 right), the next one that way from
	 * the one locked now.
	 */
	@Nullable
	private static Entity find(LocalPlayer player, @Nullable Entity not, int side) {
		Entity best = null;
		double least = Double.MAX_VALUE;
		Vec3 eye = player.getEyePosition();
		for (Entity e : player.level().getEntities(player, player.getBoundingBox().inflate(BOSS_REACH), e -> e != not && lockable(e, player))) {
			boolean boss = e instanceof BossEntity || e instanceof EmperorWeakPoint;
			double d = e.distanceTo(player);
			if (d > (boss ? BOSS_REACH : REACH)) {
				continue;
			}
			Vec3 to = heart(e, 1).subtract(eye);
			double yaw = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-to.x, to.z)) - player.getYRot());
			double pitch = -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))) - player.getXRot();
			double off = Math.hypot(yaw, pitch * 0.6);
			double score;
			if (side == 0) {
				if (off > CONE) {
					continue;
				}
				score = off + d * 0.6 - (boss ? 20 : 0);
			} else {
				if (yaw * side < 2 || Math.abs(yaw) > 100) {
					continue;
				}
				score = Math.abs(yaw) + d * 0.4;
			}
			if (score < least && sees(player, e)) {
				least = score;
				best = e;
			}
		}
		return best;
	}

	/** The nearest other foe within a dozen blocks, wherever the player looks. */
	@Nullable
	private static Entity nearest(LocalPlayer player) {
		Entity best = null;
		for (Entity e : player.level().getEntities(player, player.getBoundingBox().inflate(12), e -> e != target && lockable(e, player))) {
			if ((best == null || e.distanceToSqr(player) < best.distanceToSqr(player)) && sees(player, e)) {
				best = e;
			}
		}
		return best;
	}

	/** Drawing a bow, a crossbow or a trident, or looking through a spyglass: the player aims for themselves. */
	private static boolean aiming(@Nullable LocalPlayer player) {
		if (player == null || !player.isUsingItem()) {
			return false;
		}
		ItemUseAnimation use = player.getUseItem().getUseAnimation();
		return use == ItemUseAnimation.BOW || use == ItemUseAnimation.CROSSBOW || use == ItemUseAnimation.TRIDENT || use == ItemUseAnimation.SPYGLASS;
	}

	// ------------------------------------------------------------------ every frame

	/** Turns the player towards the foe, a share of the way each frame (mixin/CameraMixin, before the camera follows). */
	public static void turn(float partial) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1.0e9f);
		lastFrame = now;
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || Minecraft.getInstance().isPaused()) {
			return;
		}
		framed = Math.clamp(framed + (target != null ? dt : -dt) * 3.5f, 0, 1);
		if (!holds()) {
			return;
		}
		Vec3 to = heart(target, partial).subtract(player.getEyePosition(partial));
		double flat = Math.hypot(to.x, to.z);
		if (flat < 0.4) {
			return;
		}
		float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
		// a tall foe close by would tip the view to the sky: it stops short of that
		float pitch = Math.clamp((float) -Math.toDegrees(Math.atan2(to.y, flat)), -38, 55);
		float share = 1 - (float) Math.exp(-dt * (since < 8 ? 9 : 16));
		// Entity.turn takes mouse units: 0.15 degrees each
		player.turn(Mth.wrapDegrees(yaw - player.getYRot()) * share / 0.15, (pitch - player.getXRot()) * share / 0.15);
	}

	/** Where the camera stands and looks, behind the shoulder: {x, y, z, yaw, pitch}; or null to leave it be. */
	@Nullable
	public static double[] frame(float partial, Vec3 vanilla, float yaw, float pitch) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || target == null || framed <= 0 || mc.getCameraEntity() != player || mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK
				|| !Settings.lockOnBehind()) {
			return null;
		}
		float k = framed * framed * (3 - 2 * framed);
		Vec3 eye = player.getPosition(partial).add(0, 1.55, 0);
		Vec3 heart = heart(target, partial);
		double a = Math.toRadians(player.getYRot());
		Vec3 ahead = new Vec3(-Math.sin(a), 0, Math.cos(a));
		Vec3 right = new Vec3(-Math.cos(a), 0, -Math.sin(a));
		// a big foe needs room in the picture
		double back = BACK + Math.min(2.5, target.getBbHeight() * 0.35);
		Vec3 want = eye.add(right.scale(RIGHT)).add(ahead.scale(-back)).add(0, UP + back * 0.12, 0);
		want = eye.add(want.subtract(eye).scale(clear(player, eye, want)));
		Vec3 at = vanilla.lerp(want, k);
		// looking between the player and the foe's chest, nearer the chest, so both are in the picture
		Vec3 look = heart.subtract(at);
		double flat = Math.max(0.5, Math.hypot(look.x, look.z));
		float toYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
		float toPitch = Math.clamp((float) -Math.toDegrees(Math.atan2(look.y - 0.25, flat)), -30, 50);
		return new double[]{at.x, at.y, at.z, yaw + Mth.wrapDegrees(toYaw - yaw) * k, Mth.lerp(k, pitch, toPitch)};
	}

	/** The share of the way from the eye to the camera's place that is free of walls, for the whole of the lens, not just its middle. */
	private static double clear(LocalPlayer player, Vec3 eye, Vec3 want) {
		double free = 1;
		double length = want.distanceTo(eye);
		for (int i = 0; i < 8; i++) {
			Vec3 corner = new Vec3((i & 1) * 0.36 - 0.18, (i >> 1 & 1) * 0.36 - 0.18, (i >> 2 & 1) * 0.36 - 0.18);
			HitResult wall = player.level().clip(new ClipContext(eye.add(corner), want.add(corner), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
			if (wall.getType() != HitResult.Type.MISS) {
				free = Math.min(free, Math.max(0.25, wall.getLocation().distanceTo(eye.add(corner)) - 0.1) / length);
			}
		}
		return free;
	}

	/** The ring on its chest: a thin turning circle broken in four, a point at its heart, always the same size on screen. */
	public static void render(LevelSubmitContext context) {
		if (target == null || Minecraft.getInstance().gui.hud.isHidden() && !filming) {
			return;
		}
		float partial = context.levelState().worldPartialTicks;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		Vec3 heart = heart(target, partial);
		Vec3 toward = camera.subtract(heart);
		double far = toward.length();
		if (far < 0.5) {
			return;
		}
		Vec3 n = toward.scale(1 / far);
		// in front of its body, so it isn't buried in it
		double out = Math.min(far - 0.4, target.getBbWidth() * 0.62 + 0.25);
		Vec3 at = heart.add(n.scale(out));
		Vec3 right = new Vec3(0, 1, 0).cross(n).normalize();
		Vec3 up = n.cross(right);
		// it snaps shut on the foe, then turns slowly
		float t = Math.min(1, (since + partial) / 5f);
		float size = (float) ((far - out) * 0.030 * (1 + (1 - t) * (1 - t) * 2.2));
		float spin = (age + partial) * 0.045f;
		PoseStack poses = context.poseStack();
		FxQuads.submit(context.submitNodeCollector(), poses, (pose, buffer) -> {
			int parts = 32;
			for (int i = 0; i < parts; i++) {
				if (i % 8 == 7) {
					continue;
				}
				double a = spin + i * Math.PI * 2 / parts;
				double b = spin + (i + 1) * Math.PI * 2 / parts;
				arc(buffer, pose, at.subtract(camera), right, up, a, b, size * 0.80f, size, 255, 236, 214, (int) (225 * t));
				arc(buffer, pose, at.subtract(camera), right, up, a, b, size, size * 1.16f, 196, 24, 24, (int) (170 * t));
			}
			for (int i = 0; i < 4; i++) {
				arc(buffer, pose, at.subtract(camera), right, up, i * Math.PI / 2, (i + 1) * Math.PI / 2, 0, size * 0.17f, 255, 255, 255, (int) (240 * t));
			}
		});
	}

	/** The client tests film with the HUD hidden: they ask for the ring all the same. */
	public static boolean filming;

	private static void arc(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, Vec3 right, Vec3 up, double a, double b, float in, float out, int r, int g, int bl,
							int alpha) {
		corner(buffer, pose, at, right, up, a, in, r, g, bl, alpha);
		corner(buffer, pose, at, right, up, a, out, r, g, bl, alpha);
		corner(buffer, pose, at, right, up, b, out, r, g, bl, alpha);
		corner(buffer, pose, at, right, up, b, in, r, g, bl, alpha);
	}

	private static void corner(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, Vec3 right, Vec3 up, double a, float radius, int r, int g, int b, int alpha) {
		double c = Math.cos(a) * radius;
		double s = Math.sin(a) * radius;
		buffer.addVertex(pose, (float) (at.x + right.x * c + up.x * s), (float) (at.y + right.y * c + up.y * s), (float) (at.z + right.z * c + up.z * s))
				.setColor(r, g, b, alpha);
	}
}
