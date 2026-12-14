package net.thesmallthings.hellcraft.hazard;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.thesmallthings.hellcraft.blood.HellWeapons;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The rules that keep a boss fight a fight (2026-12-11 rebalance, after Lucifer fell to half health against iron gear;
 * the research behind them is in docs/BOSS_BALANCE.md):
 * <ul>
 *     <li><b>Wrath</b> (after Cataclysm's Maledictus): every blow a boss lands makes its next ones harder, a stack at a
 *     time (bossWrathPerHit each, at most bossWrathMax stacks). A parry or a broken posture calms it at once; otherwise a
 *     stack ebbs away every few seconds. Face-tanking feeds it; blocking, parrying and rolling starve it.</li>
 *     <li><b>Notches</b> (after Bosses of Mass Destruction): left alone a while, a boss heals, but only back to the top of
 *     the tenth of its bar it is in. Damage past a notch is kept, so a retreat costs a little and never the whole fight.</li>
 *     <li><b>Hit cap</b> (after Ignis): no single blow takes more than bossHitCap from a boss, so a mace dropped from the sky
 *     or a stack of potions can't skip the fight.</li>
 *     <li><b>Forged arms</b>: Lucifer, Vulcan and the Seraph take only luciferMortalWeapons of the damage of anything that
 *     isn't a Hell weapon (the Bloodletter, the Reaper of Minos, the Tithe Axe). Hellcraft's own weapons are the key.</li>
 *     <li><b>Hellfire</b>: Lucifer's blows burn through armour without toughness (iron, gold, chain, leather): up to
 *     luciferArmourPierce more. Diamond, netherite and blood armour keep it out.</li>
 * </ul>
 */
public final class BossBalance {
	private BossBalance() {
	}

	/** On bodies that only Hell weapons wound fully (Lucifer's forms, Vulcan, the Seraph). */
	public static final String FORGED_TAG = "hellcraft_forged_only";
	/** Game ticks without landing a blow before one stack of wrath ebbs away. */
	private static final int WRATH_EBB = 100;
	/** Full armour toughness: diamond's 8. Below it Lucifer's hellfire gets through. */
	private static final double FULL_TOUGHNESS = 8.0;
	/** Game ticks between a player's reminders about weak weapons or armour. */
	private static final int REMIND_EVERY = 600;

	private record Wrath(int stacks, long last) {
	}

	private static final Map<UUID, Wrath> WRATH = new HashMap<>();
	private static final Map<UUID, Long> WEAPON_TOLD = new HashMap<>();
	private static final Map<UUID, Long> ARMOUR_TOLD = new HashMap<>();

	// ------------------------------------------------------------------ wrath

	/** A boss's blow landed on a player: one more stack (returns the stacks it has now). */
	public static int landed(LivingEntity boss) {
		HellConfig config = HellConfig.get();
		if (!config.bossWrath || !(boss.level() instanceof ServerLevel level)) {
			return 0;
		}
		int now = Math.min(config.bossWrathMax, stacks(boss) + 1);
		WRATH.put(boss.getUUID(), new Wrath(now, level.getGameTime()));
		BossFx.send(level, ParticleTypes.ANGRY_VILLAGER, boss.getX(), boss.getY() + boss.getBbHeight() * 0.8, boss.getZ(),
				2 + now, boss.getBbWidth() * 0.4, 0.4, boss.getBbWidth() * 0.4, 0.0);
		return now;
	}

	/** A parry or a broken posture: its wrath is gone. */
	public static void calm(Entity boss) {
		if (WRATH.remove(boss.getUUID()) != null && boss.level() instanceof ServerLevel level) {
			BossFx.send(level, ParticleTypes.CLOUD, boss.getX(), boss.getY() + boss.getBbHeight() * 0.8, boss.getZ(), 12, 0.6, 0.4, 0.6, 0.02);
		}
	}

	/** The fight is over: nothing to remember. */
	public static void forget(UUID boss) {
		WRATH.remove(boss);
	}

	/** Its stacks now, after what has ebbed away since it last landed a blow. */
	public static int stacks(Entity boss) {
		Wrath w = WRATH.get(boss.getUUID());
		if (w == null) {
			return 0;
		}
		long since = boss.level().getGameTime() - w.last();
		int left = w.stacks() - (int) Math.max(0, since / WRATH_EBB);
		if (left <= 0) {
			WRATH.remove(boss.getUUID());
			return 0;
		}
		return left;
	}

	/** How much harder its blows land now. */
	public static float wrath(Entity boss) {
		HellConfig config = HellConfig.get();
		return config.bossWrath ? 1.0f + (float) config.bossWrathPerHit * stacks(boss) : 1.0f;
	}

	// ------------------------------------------------------------------ notches

	/**
	 * Called once a second while nobody has hurt the boss for a while: it heals 1% of its health, but never past the top of
	 * the tenth of its bar it is in (its health bar is notched in tenths).
	 */
	public static void recover(LivingEntity body) {
		if (!HellConfig.get().bossNotches || !body.isAlive()) {
			return;
		}
		float max = body.getMaxHealth();
		float top = notchTop(body.getHealth(), max);
		if (body.getHealth() < top) {
			body.setHealth(Math.min(top, body.getHealth() + max * 0.01f));
		}
	}

	/** The top of the tenth of the bar that this much health is in (a boss exactly on a notch is at its top). */
	static float notchTop(float health, float max) {
		float notch = max / 10.0f;
		return Math.min(max, (float) Math.ceil(health / notch - 1.0e-4) * notch);
	}

	/** How much more of a blow gets through armour of this toughness (Lucifer's hellfire). */
	static double pierce(double toughness, double share) {
		return 1.0 + share * Math.max(0.0, 1.0 - toughness / FULL_TOUGHNESS);
	}

	// ------------------------------------------------------------------ what a player's blow does to a boss

	/** True for the weapons Hell forged (not the Blood Pickaxe: a tool). */
	public static boolean hellWeapon(ItemStack stack) {
		HellWeapons.Weapon w = HellWeapons.of(stack);
		return w != null && w != HellWeapons.Weapon.BLOOD_PICKAXE;
	}

	/**
	 * A player's blow at a boss body: weakened if the boss only takes forged arms fully and this wasn't a Hell weapon's blow,
	 * then capped. Applied in BossRules.adjust after everything else.
	 */
	public static float playerBlow(LivingEntity boss, Player player, DamageSource source, float amount) {
		HellConfig config = HellConfig.get();
		if (boss.entityTags().contains(FORGED_TAG)) {
			boolean forged = source.getDirectEntity() == player && hellWeapon(player.getMainHandItem());
			if (!forged) {
				amount *= (float) config.luciferMortalWeapons;
				if (player instanceof ServerPlayer sp && config.luciferMortalWeapons < 1.0) {
					remind(sp, WEAPON_TOLD, Component.literal("That barely wounded " + name(boss) + ": only Hell weapons (the Bloodletter, the Reaper of Minos, "
							+ "the Tithe Axe) cut it fully. Anything else does " + Math.round(config.luciferMortalWeapons * 100) + "%.").withStyle(ChatFormatting.GOLD));
				}
			}
		}
		if (config.bossHitCap > 0 && amount > config.bossHitCap) {
			amount = (float) config.bossHitCap;
		}
		return amount;
	}

	/** Lucifer's blow at a player: hellfire burns through armour that has no toughness (iron and weaker). */
	public static float hellfire(Player victim, float amount) {
		HellConfig config = HellConfig.get();
		if (config.luciferArmourPierce <= 0) {
			return amount;
		}
		double toughness = victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
		double k = pierce(toughness, config.luciferArmourPierce);
		if (k <= 1.0) {
			return amount;
		}
		if (victim instanceof ServerPlayer sp && toughness < FULL_TOUGHNESS / 2) {
			remind(sp, ARMOUR_TOLD, Component.literal("Lucifer's hellfire burns through your armour: it has no toughness. Diamond, netherite or blood "
					+ "armour keeps most of it out.").withStyle(ChatFormatting.RED));
		}
		return amount * (float) k;
	}

	/**
	 * For the smoke test (/hellcraft debug test balance): the notches keep what was taken past them, hellfire hits iron harder than
	 * diamond, wrath is capped, the hit cap holds, and Lucifer's health grows with his party.
	 */
	public static String selfTest() {
		HellConfig c = HellConfig.get();
		java.util.List<String> bad = new java.util.ArrayList<>();
		if (notchTop(55.0f, 100.0f) != 60.0f || notchTop(60.0f, 100.0f) != 60.0f || notchTop(100.0f, 100.0f) != 100.0f) {
			bad.add("notches");
		}
		if (!(pierce(0.0, 0.4) > 1.39 && pierce(8.0, 0.4) == 1.0 && pierce(12.0, 0.4) == 1.0)) {
			bad.add("hellfire");
		}
		if (c.bossWrath && 1.0 + c.bossWrathPerHit * c.bossWrathMax > 2.0) {
			bad.add("wrath above double");
		}
		if (c.bossHitCap > 0 && c.bossHitCap < 10) {
			bad.add("hit cap too low");
		}
		double four = net.thesmallthings.hellcraft.hazard.guardian.GuardianFight.crowd(4);
		if (!(four > 2.0 && four < 3.0)) {
			bad.add("party health");
		}
		return (bad.isEmpty() ? "Boss balance test OK" : "Boss balance test FAILED: " + String.join(", ", bad))
				+ String.format(java.util.Locale.ROOT, ": iron lets %.0f%% more of Lucifer's blows through, a lone soul faces %.0f + %.0f hp, four souls %.0f + %.0f; "
						+ "non-Hell weapons do %.0f%% to him; wrath up to +%.0f%%; no blow past %.0f",
				(pierce(0.0, c.luciferArmourPierce) - 1) * 100, c.luciferAvatarHealth, c.luciferHealth, c.luciferAvatarHealth * four, c.luciferHealth * four,
				c.luciferMortalWeapons * 100, c.bossWrathPerHit * c.bossWrathMax * 100, c.bossHitCap);
	}

	private static String name(LivingEntity boss) {
		return boss.hasCustomName() && boss.getCustomName() != null ? boss.getCustomName().getString() : "it";
	}

	private static void remind(ServerPlayer player, Map<UUID, Long> told, Component text) {
		long now = player.level().getGameTime();
		Long last = told.get(player.getUUID());
		if (last != null && now - last < REMIND_EVERY && now >= last) {
			return;
		}
		told.put(player.getUUID(), now);
		Dialogue.status(player, text);
	}
}
