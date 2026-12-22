package net.thesmallthings.hellcraft.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.blood.HellWeapons;
import net.thesmallthings.hellcraft.client.combat.anim.Bone;
import net.thesmallthings.hellcraft.client.combat.anim.PlayerAnimator;
import net.thesmallthings.hellcraft.client.combat.anim.RigPose;
import net.thesmallthings.hellcraft.client.render.Ribbon;
import net.thesmallthings.hellcraft.combat.Moveset;
import net.thesmallthings.hellcraft.entity.boss.gen.PlayerMovesAnim;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * What a swing leaves in the air. A blade seen from outside draws a streak behind it, smooth from frame to frame: pale for
 * steel, blood red for a hell weapon, ember once forged infernal, with drops of blood (or embers) off its tip.
 * The blade's place is worked out from the same pose the body is drawn with, so the trail sits on the blade. Not drawn
 * for your own swings in first person, where the blade is in front of your eyes instead.
 */
public final class Trails {
	private Trails() {
	}

	private static final DustParticleOptions BLOOD = new DustParticleOptions(0xB01018, 0.9f);
	private static final DustParticleOptions DARK_BLOOD = new DustParticleOptions(0x5C060A, 1.1f);
	private static final Vector3f HIPS = new Vector3f(0, 12, 0);
	private static final RigPose scratch = new RigPose();

	/** Once a tick for each player mid-move (PlayerAnimator). */
	public static void tick(Player player, PlayerAnimator animator, PlayerMovesAnim move, float before, float now) {
		Moveset set = Moveset.of(player.getMainHandItem());
		Moveset.Move data = set == null ? null : set.find(move.ordinal());
		if (data == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		boolean own = player == mc.player && mc.options.getCameraType().isFirstPerson();
		Level level = player.level();
		// the cut itself, in first person: a sweep in front as the blow lands, for the wide moves (seen from outside, the
		// blade's own streak shows it: render)
		if (own && before < data.hitTick() && now >= data.hitTick() && data.halfAngle() >= 50) {
			float yaw = player.getYRot() * Mth.DEG_TO_RAD;
			double reach = 1.6 + data.reach();
			level.addParticle(ParticleTypes.SWEEP_ATTACK, player.getX() - Mth.sin(yaw) * reach, player.getY(0.55), player.getZ() + Mth.cos(yaw) * reach,
					0, 0, 0);
		}
		ItemStack weapon = player.getMainHandItem();
		if (own || HellWeapons.of(weapon) == null || now < data.swingTick() || before > data.hitTick() + 3) {
			return;
		}
		boolean infernal = HellWeapons.infernal(weapon);
		Vector3f hand = new Vector3f();
		Vector3f tip = new Vector3f();
		for (float partial : new float[]{0.5f, 1.0f}) {
			if (!animator.sample(partial, scratch) || !blade(scratch, player, 1.0f, hand, tip)) {
				continue;
			}
			for (int i = 3; i <= 4; i++) {
				float f = i / 4.0f;
				double x = Mth.lerp(f, hand.x, tip.x);
				double y = Mth.lerp(f, hand.y, tip.y);
				double z = Mth.lerp(f, hand.z, tip.z);
				level.addParticle(i == 4 ? BLOOD : DARK_BLOOD, x, y, z, 0, 0, 0);
				if (infernal && i >= 3) {
					level.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0, 0.01, 0);
				}
			}
		}
	}

	/** The streaks in the air now, by player. */
	private static final Map<Integer, Ribbon> RIBBONS = new HashMap<>();

	public static void clear() {
		RIBBONS.clear();
	}

	/** Every frame: each swinging player's blade adds to its streak, and the streaks are drawn. */
	public static void render(LevelSubmitContext context) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			RIBBONS.clear();
			return;
		}
		float partial = context.levelState().worldPartialTicks;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack poses = context.poseStack();
		Vector3f hand = new Vector3f();
		Vector3f tip = new Vector3f();
		for (Player player : mc.level.players()) {
			PlayerAnimator animator = PlayerAnimator.get(player.getId());
			Moveset set = Moveset.of(player.getMainHandItem());
			PlayerMovesAnim move = animator == null ? null : animator.move();
			Moveset.Move data = set == null || move == null ? null : set.find(move.ordinal());
			boolean own = player == mc.player && mc.options.getCameraType().isFirstPerson();
			Ribbon ribbon = RIBBONS.get(player.getId());
			float now = player.tickCount + partial;
			if (data != null && !own && !player.isInvisible() && animator.time() <= data.hitTick() + 5) {
				if (ribbon == null) {
					ribbon = new Ribbon(colour(player.getMainHandItem()), 6.0f, 0.22f, 0.75f, 0.7f);
					RIBBONS.put(player.getId(), ribbon);
				}
				if (animator.sample(partial, scratch) && blade(scratch, player, partial, hand, tip)) {
					// from a third of the way up the blade
					ribbon.add(now, Mth.lerp(0.3f, hand.x, tip.x), Mth.lerp(0.3f, hand.y, tip.y), Mth.lerp(0.3f, hand.z, tip.z), tip.x, tip.y, tip.z);
				}
			} else if (ribbon != null && ribbon.over(now)) {
				RIBBONS.remove(player.getId());
				continue;
			}
			if (ribbon != null) {
				ribbon.submit(context.submitNodeCollector(), poses, camera.x, camera.y, camera.z, now);
			}
		}
		if (!RIBBONS.isEmpty()) {
			RIBBONS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
		}
	}

	/** Blood for a hell weapon, ember for an infernal one, pale steel for the rest. */
	private static int colour(ItemStack weapon) {
		return HellWeapons.of(weapon) == null ? 0xDDE6F0 : HellWeapons.infernal(weapon) ? 0xFF7A2E : 0xE02634;
	}

	/**
	 * Where the sword hand and the blade's tip are in the world for this pose (the rig's own skeleton, as PlayerRig lays
	 * it on the model; the vanilla pose under it is left out, which a swing has taken over anyway).
	 */
	private static boolean blade(RigPose pose, Player player, float partial, Vector3f hand, Vector3f tip) {
		boolean left = player.getMainArm() == HumanoidArm.LEFT;
		if (left) {
			pose = new RigPose().set(pose).mirror();
		}
		Bone armBone = left ? Bone.LEFT_ARM : Bone.RIGHT_ARM;
		if (pose.weight(armBone) < 0.5f) {
			return false;
		}
		float side = left ? 1 : -1;
		Quaternionf rootRot = new Quaternionf().slerp(pose.rotation[Bone.ROOT.ordinal()], pose.weight(Bone.ROOT));
		Vector3f rootShift = new Vector3f(pose.position[Bone.ROOT.ordinal()]).mul(pose.weight(Bone.ROOT));
		Quaternionf bodyRot = new Quaternionf().slerp(pose.rotation[Bone.BODY.ordinal()], pose.weight(Bone.BODY));
		Matrix4f m = new Matrix4f().translate(rootShift).translate(HIPS).rotate(rootRot).rotate(bodyRot).translate(-HIPS.x, -HIPS.y, -HIPS.z);
		// the shoulder, then down the arm to the grip, then along the blade (which the item bone turns about the grip)
		m.translate(side * 5, 2, 0).rotate(pose.rotation[armBone.ordinal()]).translate(side, 9, 0);
		m.transformPosition(hand.set(0, 0, 0));
		Quaternionf grip = new Quaternionf().slerp(pose.rotation[Bone.ITEM.ordinal()], pose.weight(Bone.ITEM));
		Vector3f along = grip.transform(new Vector3f(0, 0.174f, -0.985f)).mul(15);
		m.transformPosition(tip.set(along));
		toWorld(player, partial, hand);
		toWorld(player, partial, tip);
		return true;
	}

	/** A point of the player model's space (1/16 blocks, y down from the shoulders) into the world, as the renderer places it. */
	private static void toWorld(Player player, float partial, Vector3f p) {
		float scale = 0.9375f / 16.0f;
		float x = -p.x * scale;
		float y = (24.0f - p.y) * scale + 0.001f;
		float z = p.z * scale;
		float turn = (180.0f - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)) * Mth.DEG_TO_RAD;
		float cos = Mth.cos(turn);
		float sin = Mth.sin(turn);
		Vec3 at = player.getPosition(partial);
		p.set((float) at.x + x * cos + z * sin, (float) at.y + y, (float) at.z - x * sin + z * cos);
	}
}
