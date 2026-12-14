package net.thesmallthings.hellcraft.blood;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Farming blood thins it. A hostile mob's chance to drop a Blood Fragment (DeathHandler.onMobDeath) is multiplied by
 * how much killing this player has done lately, so a mob farm or an evening of grinding pays far less than going out
 * and fighting through the circles:
 * <ul>
 *     <li><b>Everywhere:</b> each kill adds one to the player's count, which ebbs away (two-thirds gone after
 *     farmMemoryMinutes). The chance is divided by 1 + count / farmKillsToHalve: an ordinary hunt hardly notices, a
 *     grinder's hundredth kill pays a quarter.</li>
 *     <li><b>In one spot:</b> kills in the same 24-block square count again, steeper (farmSpotKillsToHalve), since a
 *     farm brings the mobs to one place. Moving on starts that count afresh.</li>
 *     <li><b>Not by your hand:</b> a mob that died to the world (a fall, lava, drowning, a crush) with only your credit
 *     keeps farmIndirectShare of its chance.</li>
 * </ul>
 * Kept in memory only (logging out doesn't clear it; a restart does), which costs nothing. Bosses, champions, revenants and the like pay as
 * before; this only touches the common drop.
 */
public final class FarmDecay {
	private FarmDecay() {
	}

	/** The side of a spot, in blocks. */
	private static final int SPOT = 24;
	/** Below this share the player is told, at most once per TELL_EVERY. */
	private static final double TELL_BELOW = 0.4;
	private static final long TELL_EVERY = 10 * 60_000L;

	private static final class Count {
		double value;
		long at;

		double now(long millis, double tau) {
			if (millis > at) {
				value *= Math.exp(-(millis - at) / tau);
				at = millis;
			}
			return value;
		}
	}

	private static final class Ledger {
		final Count all = new Count();
		final Map<String, Count> spots = new HashMap<>();
		long told;
	}

	private static final Map<UUID, Ledger> LEDGERS = new HashMap<>();

	/**
	 * Records this kill and returns the share of the fragment chance it keeps (1 = untouched). Always 1 with
	 * farmDecay off.
	 */
	public static double share(ServerPlayer killer, ServerLevel level, LivingEntity dead, DamageSource source) {
		HellConfig config = HellConfig.get();
		if (!config.farmDecay) {
			return 1.0;
		}
		long millis = System.currentTimeMillis();
		double tau = config.farmMemoryMinutes * 60_000.0;
		Ledger ledger = LEDGERS.computeIfAbsent(killer.getUUID(), k -> new Ledger());
		String key = level.dimension().identifier() + ":" + Math.floorDiv(dead.getBlockX(), SPOT) + ":" + Math.floorDiv(dead.getBlockZ(), SPOT);
		Count spot = ledger.spots.computeIfAbsent(key, k -> new Count());

		double all = ledger.all.now(millis, tau);
		double here = spot.now(millis, tau);
		double share = 1.0 / (1.0 + all / config.farmKillsToHalve) / (1.0 + here / config.farmSpotKillsToHalve);
		if (source.getEntity() == null) {
			share *= config.farmIndirectShare;
		}
		ledger.all.value += 1;
		spot.value += 1;
		if (ledger.spots.size() > 48) {
			prune(ledger, millis, tau);
		}
		if (share < TELL_BELOW && millis - ledger.told > TELL_EVERY) {
			ledger.told = millis;
			Dialogue.notice(killer, Component.literal("Your blood is running thin: monsters you kill here rarely drop Blood Fragments now. "
					+ "Hunt somewhere new, or rest a while, and the drops come back.").withStyle(ChatFormatting.DARK_RED));
		}
		return share;
	}

	/** What share a kill here would keep right now, without counting one (for /hellcraft debug farm). */
	public static double peek(ServerPlayer player) {
		Ledger ledger = LEDGERS.get(player.getUUID());
		if (ledger == null || !HellConfig.get().farmDecay) {
			return 1.0;
		}
		HellConfig config = HellConfig.get();
		long millis = System.currentTimeMillis();
		double tau = config.farmMemoryMinutes * 60_000.0;
		String key = player.level().dimension().identifier() + ":" + Math.floorDiv(player.getBlockX(), SPOT) + ":"
				+ Math.floorDiv(player.getBlockZ(), SPOT);
		Count spot = ledger.spots.get(key);
		double here = spot == null ? 0 : spot.now(millis, tau);
		return 1.0 / (1.0 + ledger.all.now(millis, tau) / config.farmKillsToHalve) / (1.0 + here / config.farmSpotKillsToHalve);
	}

	private static void prune(Ledger ledger, long millis, double tau) {
		for (Iterator<Count> it = ledger.spots.values().iterator(); it.hasNext(); ) {
			if (it.next().now(millis, tau) < 0.05) {
				it.remove();
			}
		}
	}

	/** Offline check of the curve: a casual hunt keeps most of its chance, a farm very little. */
	public static String selfTest() {
		HellConfig c = HellConfig.get();
		// 10 kills spread out vs 100 in one spot, all within a minute
		double casual = 1.0 / (1.0 + 10 / c.farmKillsToHalve) / (1.0 + 1 / c.farmSpotKillsToHalve);
		double farm = 1.0 / (1.0 + 100 / c.farmKillsToHalve) / (1.0 + 100 / c.farmSpotKillsToHalve);
		boolean ok = casual > 0.6 && farm < 0.02;
		return (ok ? "Farm decay test OK" : "Farm decay test FAILED") + String.format(": a casual kill keeps %.2f of its chance, a farm's hundredth %.3f", casual, farm);
	}
}
