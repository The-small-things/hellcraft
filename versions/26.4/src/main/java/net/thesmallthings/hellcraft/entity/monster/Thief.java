package net.thesmallthings.hellcraft.entity.monster;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.blood.BloodItems;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.entity.boss.gen.ThiefAnim;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A thief (Malebolge's monster, tools/art/thief.py): a soul bound with serpents who sidles up, snatches something from
 * your pack and runs for it: a few of one thing (thiefStealMax), never gear nor anything else that doesn't stack. It keeps
 * what it took until it is killed, glowing all the while, and a sprinting soul can catch it. With its hands full it only
 * runs; empty-handed it comes back for more, but a soul just robbed is left alone a while (thiefGraceSeconds). A Warding
 * Censer keeps it off (blood/Censer).
 */
public class Thief extends SoulMonster implements InventoryCarrier {
	/** When each soul was last robbed (game time), by any thief. */
	private static final Map<UUID, Long> ROBBED = new HashMap<>();

	private final SimpleContainer loot = new SimpleContainer(4);

	/** How fast it runs with its hands full, on top of its speed: quicker than a walk, slower than a sprint. */
	private static final double FLEE = 1.13;

	public Thief(EntityType<? extends Monster> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder attributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 16.0)
				.add(Attributes.MOVEMENT_SPEED, 0.3)
				.add(Attributes.ATTACK_DAMAGE, 2.0)
				.add(Attributes.FOLLOW_RANGE, 16.0);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, false));
		goalSelector.addGoal(6, new RandomStrollGoal(this, 0.8));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0f));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public SimpleContainer getInventory() {
		return loot;
	}

	public boolean carrying() {
		return !loot.isEmpty();
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (!carrying()) {
			return;
		}
		// it glows while it has your things, so you can see where it went
		if (tickCount % 20 == 0) {
			addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
		}
		// off and away: keep its distance from everyone, a little slower than a sprint
		setTarget(null);
		Player near = level.getNearestPlayer(this, 20);
		if (near != null && (getNavigation().isDone() || tickCount % 20 == 0)) {
			Vec3 away = position().subtract(near.position()).multiply(1, 0, 1);
			away = away.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : away.normalize();
			Vec3 to = position().add(away.scale(12));
			getNavigation().moveTo(to.x, to.y, to.z, FLEE);
		}
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && !carrying() && target instanceof ServerPlayer player) {
			snatch(player);
		}
		return hit;
	}

	/** What a thief may take: things that stack, but no Blood Hearts, anchors, candles or other blood items (fragments, yes). */
	static boolean stealable(ItemStack stack) {
		return !stack.isEmpty() && stack.getMaxStackSize() > 1 && (!BloodItems.isBlood(stack) || BloodItems.isFragment(stack));
	}

	/** How many it takes of a stack this big: half, and never more than thiefStealMax. */
	static int share(int count) {
		return Math.max(1, Math.min(HellConfig.get().thiefStealMax, (count + 1) / 2));
	}

	/** Takes some of one stack from the pack (not the hand it holds, not the armour). */
	private void snatch(ServerPlayer player) {
		long now = player.level().getServer().overworld().getGameTime();
		Long last = ROBBED.get(player.getUUID());
		// (a clock behind the last theft is another world's)
		if (HellConfig.get().thiefStealMax <= 0 || last != null && now >= last && now - last < HellConfig.get().thiefGraceSeconds * 20L) {
			return;
		}
		Inventory inv = player.getInventory();
		List<Integer> slots = new ArrayList<>();
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			if (i != inv.getSelectedSlot() && stealable(inv.getItem(i))) {
				slots.add(i);
			}
		}
		if (slots.isEmpty()) {
			return;
		}
		int slot = slots.get(random.nextInt(slots.size()));
		ItemStack stolen = inv.removeItem(slot, share(inv.getItem(slot).getCount()));
		String what = (stolen.getCount() > 1 ? stolen.getCount() + " " : "") + stolen.getHoverName().getString();
		ROBBED.put(player.getUUID(), now);
		loot.addItem(stolen);
		inv.setChanged();
		playSpecial();
		playSound(HellSounds.THIEF_STEAL.value(), 1.0f, 0.9f);
		Dialogue.status(player, Component.literal("A thief snatched your " + what + "! It glows: catch it and kill it to get it back.")
				.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
		super.dropCustomDeathLoot(level, source, killedByPlayer);
		for (int i = 0; i < loot.getContainerSize(); i++) {
			ItemStack stack = loot.removeItemNoUpdate(i);
			if (!stack.isEmpty()) {
				spawnAtLocation(level, stack);
			}
		}
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return !carrying() && super.removeWhenFarAway(distance);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		writeInventoryToTag(output);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		readInventoryFromTag(input);
	}

	/** For the smoke test: what a thief may take, and how much of it. */
	public static String selfTest() {
		return "thief takes bread=" + stealable(new ItemStack(Items.BREAD)) + " sword=" + stealable(new ItemStack(Items.IRON_SWORD))
				+ " heart=" + stealable(BloodItems.heart(1)) + " fragment=" + stealable(BloodItems.fragment(1))
				+ " of64=" + share(64) + " of5=" + share(5) + " of1=" + share(1);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return HellSounds.THIEF_AMBIENT.value();
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return HellSounds.THIEF_HURT.value();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return HellSounds.THIEF_DEATH.value();
	}

	@Override
	protected int deathTicks() {
		return ThiefAnim.DEATH.ticks + 4;
	}
}
