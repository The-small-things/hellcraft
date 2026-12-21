package net.thesmallthings.hellcraft.blood;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.entity.monster.Malacoda;
import net.thesmallthings.hellcraft.entity.monster.Mimic;
import net.thesmallthings.hellcraft.entity.npc.Angel;
import net.thesmallthings.hellcraft.hazard.Champions;
import net.thesmallthings.hellcraft.hazard.guardian.GuardianManager;
import net.thesmallthings.hellcraft.hazard.lucifer.LuciferManager;
import net.thesmallthings.hellcraft.net.Dialogue;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Warding Censer: held in either hand, its smoke keeps lesser monsters (Malebolge's thieves above all) censerRadius
 * blocks away: inside that ring they won't go for its holder (mixin/MobMixin asks {@link #wards}) and back off. It is for
 * getting past things, not for fighting them: a monster its holder struck in the last ten seconds comes on all the same, and
 * bosses, champions, Malacoda and anything born with more than censerMaxHealth health ignore it, as does everything in a
 * boss's fight. It burns (a point of durability a second) only while it is keeping something off; Blood Fragments mend it at
 * an anvil.
 */
public final class Censer {
	private Censer() {
	}

	/** Seconds of keeping monsters off in a full censer. */
	public static final int SECONDS = 600;
	/** A monster the holder struck this recently (ticks) isn't kept off. */
	private static final int PROVOKED = 200;
	private static final int EVERY = 5;

	@Nullable
	private static EquipmentSlot held(LivingEntity holder) {
		if (holder.getMainHandItem().is(HellItems.WARDING_CENSER)) {
			return EquipmentSlot.MAINHAND;
		}
		return holder.getOffhandItem().is(HellItems.WARDING_CENSER) ? EquipmentSlot.OFFHAND : null;
	}

	/** Is {@code mob} kept from going for {@code target} by a censer in its hand? */
	public static boolean wards(LivingEntity target, Mob mob) {
		if (!(target instanceof ServerPlayer player) || held(player) == null) {
			return false;
		}
		double r = HellConfig.get().censerRadius;
		return mob.distanceToSqr(player) <= r * r && !provoked(mob, player) && lesser(mob) && !Lessons.inFight(player);
	}

	private static boolean provoked(Mob mob, ServerPlayer player) {
		return mob.getLastHurtByMob() == player && mob.tickCount - mob.getLastHurtByMobTimestamp() < PROVOKED;
	}

	/** The monsters a censer works on. */
	public static boolean lesser(Mob mob) {
		return mob instanceof Enemy && !(mob instanceof BossEntity || mob instanceof Angel || mob instanceof Malacoda)
				&& !(mob instanceof Mimic mimic && mimic.dormant()) && !Champions.isChampion(mob)
				&& !GuardianManager.isGuardian(mob) && !LuciferManager.isLucifer(mob)
				&& mob.getAttributeBaseValue(Attributes.MAX_HEALTH) <= HellConfig.get().censerMaxHealth;
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % EVERY != 0 || HellConfig.get().censerRadius <= 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			EquipmentSlot slot = held(player);
			if (slot == null || player.isSpectator() || player.isCreative() || !player.isAlive()) {
				continue;
			}
			boolean kept = false;
			for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(HellConfig.get().censerRadius),
					m -> m.isAlive() && !m.isNoAi() && wards(player, m))) {
				repel(mob, player);
				kept = true;
			}
			if (kept && server.getTickCount() % 20 == 0) {
				burn(player, slot);
			}
		}
	}

	/** Sends a monster away: it forgets the holder and walks off; anything close is pushed, flyers too. */
	private static void repel(Mob mob, ServerPlayer player) {
		// (its target is only cleared if it was this soul: someone else's fight goes on)
		if (mob.getTarget() == null) {
			mob.setTarget(null);
		}
		Vec3 away = mob.position().subtract(player.position()).multiply(1, 0, 1);
		away = away.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : away.normalize();
		if (mob instanceof PathfinderMob && mob.getTarget() == null && mob.tickCount % 20 < EVERY) {
			Vec3 to = mob.position().add(away.scale(8));
			mob.getNavigation().moveTo(to.x, to.y, to.z, 1.2);
		}
		if (mob.distanceToSqr(player) < 4 * 4) {
			mob.push(away.x * 0.25, 0.02, away.z * 0.25);
		}
	}

	private static void burn(ServerPlayer player, EquipmentSlot slot) {
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 0.7, player.getZ(), 6, 0.7, 0.2, 0.7, 0.01);
		level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 0.5, player.getZ(), 1, 0.5, 0.1, 0.5, 0.01);
		ItemStack stack = player.getItemBySlot(slot);
		int left = stack.getMaxDamage() - stack.getDamageValue();
		if (left == 60) {
			Dialogue.status(player, Component.literal("Your censer has a minute of smoke left. Mend it with Blood Fragments at an anvil.")
					.withStyle(ChatFormatting.GOLD));
		} else if (left == 1) {
			Dialogue.status(player, Component.literal("Your censer has burned out.").withStyle(ChatFormatting.RED));
		}
		stack.hurtAndBreak(1, player, slot);
	}

	/** For the smoke test: which kinds a censer keeps off. */
	public static String selfTest(ServerLevel level) {
		StringBuilder out = new StringBuilder("Censer test:");
		for (var type : List.of(net.thesmallthings.hellcraft.entity.HellEntities.THIEF, net.thesmallthings.hellcraft.entity.HellEntities.HARPY,
				net.minecraft.world.entity.EntityTypes.ZOMBIE, net.thesmallthings.hellcraft.entity.HellEntities.MALACODA,
				net.minecraft.world.entity.EntityTypes.WARDEN, net.minecraft.world.entity.EntityTypes.COW)) {
			var made = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			out.append(' ').append(net.minecraft.world.entity.EntityType.getKey(type).getPath()).append('=').append(made instanceof Mob mob && lesser(mob));
		}
		return out.toString();
	}
}
