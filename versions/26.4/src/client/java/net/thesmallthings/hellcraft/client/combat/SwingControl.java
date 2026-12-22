package net.thesmallthings.hellcraft.client.combat;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.client.combat.anim.PlayerAnimator;
import net.thesmallthings.hellcraft.combat.Combat;
import net.thesmallthings.hellcraft.combat.Moveset;
import net.thesmallthings.hellcraft.combat.Swing;
import net.thesmallthings.hellcraft.combat.WeaponClass;
import net.thesmallthings.hellcraft.entity.boss.BossPart;
import net.thesmallthings.hellcraft.entity.boss.EmperorWeakPoint;
import net.thesmallthings.hellcraft.net.SwingPayload;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Maths;
import org.jetbrains.annotations.Nullable;

/**
 * This client's own swings (combat/Swing on the server, combat/Moveset for what each weapon does). With a weapon that
 * has moves in hand, the attack key no longer pokes at whatever is under the crosshair: it swings.
 *
 * <ul>
 *     <li><b>A click</b> (the key let go within {@link Swing#CHARGE_AT} ticks) starts the next light move of the chain the
 *     moment the key comes up, its wind-up left out (Moveset.Move.lead): the blow lands on the very next tick, here and on
 *     the server.</li>
 *     <li><b>Clicking again</b> during a move queues the next, which begins the moment this one frees it: a combo.</li>
 *     <li><b>Holding</b> the key {@link Swing#CHARGE_AT} ticks starts the heavy move straight away, with no light blow first
 *     (if there is stamina for it): it keeps its whole wind-up and hits harder. With no stamina a press is a light move at
 *     once, and holding just keeps the chain going.</li>
 *     <li>Looking at a block with nothing to fight in front of you, the key mines as it always did.</li>
 * </ul>
 */
public final class SwingControl {
	private SwingControl() {
	}

	@Nullable
	private static Moveset.Move current;
	@Nullable
	private static Moveset set;
	private static ItemStack weapon = ItemStack.EMPTY;
	/** Ticks into the move, on the move's own clock (a faster weapon's pass sooner). */
	private static float time;
	private static float pace = 1;
	/** A click made mid-move, before the move freed the next: it swings the moment it does. */
	private static boolean pressed;
	/** Ticks the key has stayed down since that queued click. */
	private static int pressHeld;
	/** The key came up since the queued click. */
	private static boolean pressUp;
	/**
	 * A press still held, not yet told apart: let go before {@link Swing#CHARGE_AT} ticks it is this light move, held that
	 * long it is the heavy. Nothing swings meanwhile, so a heavy never begins with a light blow.
	 */
	@Nullable
	private static Moveset.Move primed;
	@Nullable
	private static Moveset primedSet;
	private static float primedBlend;
	/**
	 * The heavy's wind-up already playing (only here) while a held press is told apart, so a held press moves at once: let
	 * go, the light move takes over from that pose; held on, the heavy carries on from where its wind-up got to.
	 */
	private static boolean previewing;
	private static int primedHeld;
	/** Ticks a heavy move left behind by a press still has to run: the server takes no heavy until it ends. */
	private static int heavyLeft;
	/** After a heavy move the key must come up before holding it does anything again. */
	private static boolean spent;
	@Nullable
	private static Moveset.Move last;
	private static int sinceLast = 1000;

	/** A move is playing or a press is queued: the attack key isn't vanilla's for now (no mining what's behind the target). */
	public static boolean busy() {
		return current != null || pressed || primed != null || RollControl.rushing();
	}

	/** Winding up: before the blow has gone forward. */
	public static boolean windingUp() {
		return current != null && time < current.hitTick();
	}

	/**
	 * A heavy weapon's blow has gone forward: committed to the recovery, no guard until the move ends (combat/Swing.committed,
	 * which the server checks; a guard pressed now is raised when it ends).
	 */
	public static boolean committed() {
		if (current == null || time < current.hitTick()) {
			return false;
		}
		WeaponClass kind = WeaponClass.of(weapon);
		return kind != null && kind.heavy;
	}

	/**
	 * Ticks until the server, whose swing a guard cut short after its blow landed, takes a fresh one (Swing.mayBegin: a new
	 * chain only from the old move's combo window). A click before then waits for it, instead of a swing only this client sees.
	 */
	private static int fresh;
	/** A click came while {@link #fresh} counted down: it swings the moment that ends. */
	private static boolean freshQueued;

	public static void reset() {
		current = null;
		last = null;
		pressed = false;
		primed = null;
		previewing = false;
		heavyLeft = 0;
		sinceLast = 1000;
		spent = false;
		fresh = 0;
		freshQueued = false;
	}

	/** A roll or a raised guard takes over. */
	public static void cancel() {
		pressed = false;
		primed = null;
		stopPreview();
		if (current != null) {
			// past its blow, the server keeps the move until its combo window (cut in the wind-up, it lets it go at once)
			fresh = time >= current.hitTick() ? Math.max(0, Mth.ceil((current.window() - 2 - time) / pace)) : 0;
			freshQueued = false;
			last = null;
			current = null;
			sinceLast = 1000;
		}
	}

	/**
	 * The attack key was clicked (mixin/MinecraftMixin, before vanilla's own attack). Returns true if the click was a
	 * swing's: vanilla then does nothing with it.
	 */
	public static boolean click(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || !Combat.rules(true).on() || player.isSpectator() || player.isHandsBusy() || player.isUsingItem()
				|| RollControl.busy() || !ClientPlayNetworking.canSend(SwingPayload.TYPE)) {
			return false;
		}
		Moveset moves = Moveset.of(player.getMainHandItem());
		if (moves == null) {
			return false;
		}
		if (RollControl.rushing()) {
			// on the way to a locked foe: the cut comes as the player arrives
			RollControl.cutOnArrival();
			return true;
		}
		if (current == null) {
			if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK && !somethingToFight(player, moves.light.get(0))) {
				// a block in front and nothing to fight: mine it, as ever
				return false;
			}
			if (fresh > 0) {
				freshQueued = true;
				return true;
			}
			Moveset.Move next = last != null && sinceLast <= Swing.CHAIN_GRACE ? moves.after(last) : moves.light.get(0);
			light(mc, moves, next, 2.0f, 0, !mc.options.keyAttack.isDown());
			return true;
		}
		if (!current.heavy() && time >= current.window()) {
			// the move has freed the next: it begins now
			light(mc, moves, moves.after(current), 3.0f, 0, !mc.options.keyAttack.isDown());
			return true;
		}
		// mid-move: it waits for the move to free the next
		pressed = true;
		pressHeld = 0;
		pressUp = !mc.options.keyAttack.isDown();
		return true;
	}

	/**
	 * A press for the next light move. Let go already (or with no heavy to be had) it begins now, its blow on the very next
	 * tick; still held, it waits ({@link #primed}) to see whether it is a click or the heavy.
	 */
	private static void light(Minecraft mc, Moveset moves, Moveset.Move move, float blendIn, int held, boolean up) {
		pressed = false;
		LocalPlayer player = mc.player;
		if (up || spent || !canHeavy(player)) {
			begin(mc, moves, move, blendIn);
			return;
		}
		if (current != null) {
			// the move playing has freed the next: it finishes on its own while the press is told apart
			if (current.heavy()) {
				heavyLeft = Math.max(0, Mth.ceil((current.ticks() - time) / pace));
			}
			last = current.heavy() ? null : current;
			sinceLast = 0;
			current = null;
		}
		primed = move;
		primedSet = moves;
		primedBlend = blendIn;
		primedHeld = held;
		if (held >= Swing.CHARGE_AT && heavyLeft <= 0) {
			heavy(mc, moves);
		} else if (heavyLeft <= 0) {
			// the heavy's wind-up starts now: the press shows at once, whatever it turns out to be
			previewing = true;
			PlayerAnimator.of(player).play(moves.heavy.anim(), moves.pace(player), Float.NaN, 2.0f, 4.0f, held * moves.pace(player));
		}
	}

	private static void heavy(Minecraft mc, Moveset moves) {
		if (!mc.player.hasInfiniteMaterials()) {
			StaminaHud.predict(Combat.rules(true).heavyCost());
		}
		spent = true;
		primed = null;
		if (previewing) {
			// its wind-up has run since the press: it goes on from there, and the server counts its clock from then too
			previewing = false;
			Moveset.Move move = moves.heavy;
			LocalPlayer player = mc.player;
			set = moves;
			current = move;
			weapon = player.getMainHandItem();
			pace = moves.pace(player);
			int skip = Math.min(primedHeld, Math.min(Swing.HEAVY_SKIP, Math.max(0, move.swingTick() - 1)));
			time = skip * pace;
			ClientPlayNetworking.send(new SwingPayload(move.anim().ordinal(), skip));
			player.resetAttackStrengthTicker();
			if (mc.gameMode != null) {
				mc.gameMode.stopDestroyBlock();
			}
			return;
		}
		begin(mc, moves, moves.heavy, 3.0f);
	}

	/** A held press that came to nothing: the heavy's wind-up it showed fades away. */
	private static void stopPreview() {
		if (previewing) {
			previewing = false;
			LocalPlayer player = Minecraft.getInstance().player;
			if (player != null) {
				PlayerAnimator.of(player).cut(3.0f);
			}
		}
	}

	private static boolean canHeavy(LocalPlayer player) {
		return player.hasInfiniteMaterials() || StaminaHud.stamina() >= Combat.rules(true).heavyCost();
	}

	private static void begin(Minecraft mc, Moveset moves, Moveset.Move move, float blendIn) {
		previewing = false;
		LocalPlayer player = mc.player;
		set = moves;
		current = move;
		weapon = player.getMainHandItem();
		pace = moves.pace(player);
		float lead = move.lead(pace);
		time = lead;
		PlayerAnimator.of(player).play(move.anim(), pace, Float.NaN, lead > 0 ? Math.min(blendIn, 1.5f) : blendIn, 4.0f, lead);
		ClientPlayNetworking.send(new SwingPayload(move.anim().ordinal(), 0));
		player.resetAttackStrengthTicker();
		if (mc.gameMode != null) {
			mc.gameMode.stopDestroyBlock();
		}
		if (time >= move.swingTick()) {
			// the wind-up was left out: the swish and the step into the blow come with the click
			swish(player, move);
		}
	}

	/** The weapon starts forward: the swish, and the step into the blow. */
	private static void swish(LocalPlayer player, Moveset.Move move) {
		player.playSound(move.heavy() ? HellSounds.COMBAT_SWING_HEAVY.value() : HellSounds.COMBAT_SWING_LIGHT.value(), move.heavy() ? 0.8f : 0.55f,
				0.95f + player.getRandom().nextFloat() * 0.1f);
		if (move.lunge() > 0 && player.onGround() && !player.isShiftKeyDown() && !LockOn.atArmsLength()) {
			float yaw = player.getYRot() * Mth.DEG_TO_RAD;
			Vec3 v = player.getDeltaMovement();
			player.setDeltaMovement(v.x - Mth.sin(yaw) * move.lunge(), v.y, v.z + Mth.cos(yaw) * move.lunge());
		}
	}

	public static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		boolean down = mc.options.keyAttack.isDown();
		if (!down) {
			spent = false;
		}
		if (pressed) {
			if (down && !pressUp) {
				pressHeld++;
			} else {
				pressUp = true;
			}
		}
		if (heavyLeft > 0) {
			heavyLeft--;
		}
		if (primed != null) {
			Moveset moves = player == null ? null : Moveset.of(player.getMainHandItem());
			if (moves != primedSet || !player.isAlive() || player.isUsingItem() || RollControl.busy() || !Combat.rules(true).on()) {
				primed = null;
				stopPreview();
				return;
			}
			if (!down) {
				// let go in time: a click, the light move
				Moveset.Move move = primed;
				primed = null;
				begin(mc, moves, move, primedBlend);
			} else if (++primedHeld >= Swing.CHARGE_AT && heavyLeft <= 0) {
				// held: the heavy, with nothing before it (or the light move after all, if the stamina has gone meanwhile)
				Moveset.Move move = primed;
				primed = null;
				if (canHeavy(player)) {
					heavy(mc, moves);
				} else {
					begin(mc, moves, move, primedBlend);
				}
			}
			return;
		}
		if (current == null) {
			if (sinceLast < 1000) {
				sinceLast++;
			}
			if (fresh > 0 && --fresh == 0 && freshQueued) {
				freshQueued = false;
				click(mc);
			}
			if (pressed) {
				Moveset moves = player == null ? null : Moveset.of(player.getMainHandItem());
				if (moves == null || !player.isAlive() || player.isUsingItem() || RollControl.busy() || !Combat.rules(true).on()) {
					pressed = false;
					return;
				}
				Moveset.Move next = last != null && sinceLast <= Swing.CHAIN_GRACE ? moves.after(last) : moves.light.get(0);
				light(mc, moves, next, 2.0f, pressHeld, pressUp);
			}
			return;
		}
		if (player == null || !player.isAlive() || !ItemStack.isSameItem(player.getMainHandItem(), weapon) || player.isUsingItem() || RollControl.busy()) {
			cancel();
			return;
		}
		float before = time;
		time += pace;
		if (before < current.swingTick() && time >= current.swingTick()) {
			swish(player, current);
		}
		// the blow lands: feel it now, as the animation shows it, not a round trip later when the server says so
		if (before < current.hitTick() && time >= current.hitTick() && (aimedAtSomething(mc) || somethingToFight(player, current))) {
			HitFeel.predict(current.heavy());
		}
		if (time >= current.window()) {
			if (pressed) {
				// a click queued mid-move: the next light move (held, it may yet become the heavy)
				light(mc, set, set.after(current), 3.0f, pressHeld, pressUp);
				return;
			}
			if (down && !spent && !current.heavy()) {
				// the key held with no stamina for a heavy: the chain goes on
				light(mc, set, set.after(current), 3.0f, 0, true);
				return;
			}
		}
		if (time >= current.ticks()) {
			last = current.heavy() ? null : current;
			sinceLast = 0;
			current = null;
		}
	}

	/** The crosshair is on something that can be struck (an animal too: a swing strikes what it is aimed at). */
	private static boolean aimedAtSomething(Minecraft mc) {
		return mc.hitResult instanceof EntityHitResult hit && hit.getEntity().isAttackable() && hit.getEntity().isAlive();
	}

	/** Whether anything that fights back stands in the move's arc, within reach: then a click swings even with a block under the crosshair. */
	private static boolean somethingToFight(LocalPlayer player, Moveset.Move move) {
		double reach = player.entityInteractionRange() + move.reach() + 0.5;
		Vec3 eye = player.getEyePosition();
		float yaw = player.getYRot();
		for (Entity entity : player.level().getEntities(player, player.getBoundingBox().inflate(reach + 4), e -> e.isAlive()
				&& (e instanceof LivingEntity || e instanceof BossPart || e instanceof EmperorWeakPoint))) {
			// a boss's far-reaching parts (Cerberus's heads) and the Emperor's open hands and faces count as the boss
			boolean bossBit = entity instanceof BossPart || entity instanceof EmperorWeakPoint;
			if (!bossBit && (!(entity instanceof Enemy) && !(entity instanceof Player) || entity instanceof OwnableEntity owned && owned.getOwner() == player)) {
				continue;
			}
			AABB box = entity.getBoundingBox();
			Vec3 nearest = new Vec3(Maths.clamp(eye.x, box.minX, box.maxX), Maths.clamp(eye.y, box.minY, box.maxY), Maths.clamp(eye.z, box.minZ, box.maxZ));
			if (nearest.distanceTo(eye) > reach) {
				continue;
			}
			Vec3 to = box.getCenter().subtract(eye);
			float bearing = Mth.wrapDegrees((float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG) - yaw);
			if (Math.abs(bearing) <= move.halfAngle()) {
				return true;
			}
		}
		return false;
	}
}
