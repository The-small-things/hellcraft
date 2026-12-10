package net.thesmallthings.hellcraft.blood;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Feedback;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The bounty keeps the mighty in check (3.7: one of the contracts). Every so often, while no bounty is open, Hell posts a
 * contract of its own on the soul online holding the most blood (at least bountyMinHearts): the whole server is told
 * roughly where they are, they glow for a while, and whoever takes their heart is paid bountyRewardHearts Blood Hearts,
 * without having to take the contract first. It stands on the contracts board and lapses after three intervals.
 */
public final class Bounty {
	private Bounty() {
	}

	private static long nextMark;

	@Nullable
	private static HellState.Contract open(MinecraftServer server) {
		for (HellState.Contract c : HellState.get(server).contracts) {
			if (Contracts.byHell(c)) {
				return c;
			}
		}
		return null;
	}

	public static String status(MinecraftServer server) {
		HellConfig config = HellConfig.get();
		if (!config.bounty) {
			return "The bounty is off (set bounty to true).";
		}
		HellState.Contract c = open(server);
		long minutes = Math.max(0, (nextMark - server.overworld().getGameTime() + 1199) / 1200);
		return (c == null ? "Nobody carries a bounty." : c.targetName + " carries the bounty (" + c.hearts + " Blood Hearts).")
				+ " The next mark in " + minutes + " min (it needs " + config.bountyMinHearts + "+ hearts).";
	}

	public static void clear(MinecraftServer server) {
		HellState state = HellState.get(server);
		if (state.contracts.removeIf(Contracts::byHell)) {
			state.setDirty();
		}
	}

	/** Marks the strongest soul now (an operator's command) or on the timer. Returns who, or null. */
	@Nullable
	public static String markNow(MinecraftServer server) {
		HellConfig config = HellConfig.get();
		HellState state = HellState.get(server);
		ServerPlayer best = null;
		int bestHearts = config.bountyMinHearts - 1;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			HellState.Soul soul = state.existing(p.getUUID());
			if (soul == null || soul.ghost || soul.graceTicks > 0 || p.isSpectator() || p.isCreative() || state.captives.containsKey(p.getUUID())) {
				continue;
			}
			if (soul.hearts > bestHearts || (best != null && soul.hearts == bestHearts && soul.prestige > Hearts.soul(best).prestige)) {
				best = p;
				bestHearts = soul.hearts;
			}
		}
		nextMark = server.overworld().getGameTime() + config.bountyIntervalMinutes * 1200L;
		if (best == null) {
			return null;
		}
		clear(server);
		String name = best.getGameProfile().name();
		long expires = System.currentTimeMillis() + config.bountyIntervalMinutes * 3 * 60_000L;
		state.contracts.add(new HellState.Contract(state.nextContract++, Contracts.HELL, "Hell", best.getUUID(), name, config.bountyRewardHearts, expires));
		state.setDirty();
		best.addEffect(new MobEffectInstance(MobEffects.GLOWING, 45 * 20, 0, false, false, true));
		News.announce(server, Component.literal("☠ A bounty on " + name + " (" + bestHearts + " ❤): ")
				.withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
				.append(Component.literal("last seen " + where(best) + ". Take their heart for " + config.bountyRewardHearts
						+ " Blood Hearts (no need to take the contract). /contract shows the board.").withStyle(ChatFormatting.RED)));
		Dialogue.notice(best, Component.literal("You have the most hearts, so Hell has put a bounty on you and told everyone where you are.")
				.withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
		Feedback.sound(best, HellSounds.UI_BOUNTY.value(), SoundSource.MASTER, 0.8f, 0.9f);
		HellcraftMod.LOGGER.info("Bounty on {} ({} hearts)", name, bestHearts);
		return name;
	}

	/** Roughly where a soul is: the circle (or realm) and coordinates rounded to 50 blocks. */
	private static String where(ServerPlayer p) {
		ServerLevel level = p.level();
		String place;
		if (level.dimension() == Level.NETHER) {
			place = "in the Forge of Dis";
		} else if (level.dimension() == net.thesmallthings.hellcraft.world.Paradiso.LEVEL) {
			place = "in Paradiso";
		} else if (level.dimension() == net.thesmallthings.hellcraft.world.Purgatory.LEVEL) {
			place = "in Purgatory";
		} else if (level.dimension() == Level.END) {
			place = "in the End";
		} else if (HellWorldgen.isInferno(level)) {
			place = "in " + InfernoGeometry.regionName(p.getX(), p.getZ());
		} else {
			place = "in the overworld";
		}
		return String.format(Locale.ROOT, "%s, near x %d, z %d", place, Math.round(p.getX() / 50.0) * 50, Math.round(p.getZ() / 50.0) * 50);
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		HellConfig config = HellConfig.get();
		if (!config.bounty) {
			clear(server);
			return;
		}
		long now = server.overworld().getGameTime();
		if (nextMark == 0) {
			nextMark = now + config.bountyIntervalMinutes * 1200L;
		}
		if (now >= nextMark) {
			if (open(server) == null) {
				markNow(server);
			} else {
				nextMark = now + config.bountyIntervalMinutes * 1200L;
			}
		}
	}

	/** A player died: if they carried the bounty and a player killed them, the bounty pays that player (Contracts.pay). */
	public static void onDeath(ServerPlayer dead, @Nullable ServerPlayer killer) {
		MinecraftServer server = dead.level().getServer();
		HellState.Contract c = open(server);
		if (c == null || !c.target.equals(dead.getUUID()) || killer == null || killer == dead) {
			return;
		}
		HellState state = HellState.get(server);
		state.contracts.remove(c);
		state.setDirty();
		BloodItems.give(killer, BloodItems.heart(c.hearts));
		News.announce(server, Component.literal(killer.getGameProfile().name() + " collected the bounty on "
				+ c.targetName + " (" + c.hearts + " Blood Hearts).").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		HellcraftMod.LOGGER.info("Bounty on {} collected by {}", c.targetName, killer.getGameProfile().name());
	}
}
