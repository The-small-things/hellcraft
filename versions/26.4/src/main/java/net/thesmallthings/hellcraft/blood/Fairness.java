package net.thesmallthings.hellcraft.blood;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Fair play between players (the plan's F1-F3):
 * <ul>
 *     <li><b>Sanctuary.</b> No fighting other players in the Dark Wood, on the Shore or in Limbo
 *     (sanctuaryNoPvp).</li>
 *     <li><b>Newcomer grace.</b> For a new soul's first hours of play (newcomerGraceMinutes) other players can't
 *     take its hearts, and everyone can see it: "(new)" after its name. Attacking a player ends it early.</li>
 *     <li><b>Cain's Mark.</b> Killing a soul with less than half your hearts takes nothing from it, and marks you:
 *     you glow, and whoever kills you while it lasts (cainMarkMinutes) is paid Blood Hearts (cainBountyHearts).</li>
 *     <li><b>No farming.</b> Killing a soul whose heart you took less than repeatKillHours ago takes none.</li>
 *     <li><b>Combat tag.</b> Hitting or being hit by a player keeps both in combat for combatTagSeconds: logging out then
 *     counts as a death to the one fighting you, and Blood Altars won't carry you.</li>
 * </ul>
 */
public final class Fairness {
	private Fairness() {
	}

	public static final String NEWCOMER_TEAM = "hellcraft_newcomer";

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer victim) || !(source.getEntity() instanceof ServerPlayer attacker) || attacker == victim) {
				return true;
			}
			if (Duels.inDuel(victim) || Duels.inDuel(attacker)) {
				return true; // Duels decides: duellists fight anywhere, untagged, and nobody else joins in
			}
			if (HellConfig.get().sanctuaryNoPvp && (inSanctuary(victim) || inSanctuary(attacker))) {
				Dialogue.status(attacker, Component.literal("No fighting other players in the Dark Wood, on the Shore or in Limbo.")
						.withStyle(ChatFormatting.AQUA));
				return false;
			}
			tag(attacker, victim);
			HellState.Soul soul = Hearts.soul(attacker);
			if (soul.graceTicks > 0) {
				soul.graceTicks = 0;
				HellState.get(attacker.level().getServer()).setDirty();
				Dialogue.notice(attacker, Component.literal("You attacked a player, so your newcomer protection has ended: other players can take your hearts now.")
						.withStyle(ChatFormatting.GOLD));
				updateTeam(attacker, false);
			}
			return true;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> loggedOut(handler.getPlayer(), server));
	}

	/** Who each player in combat is fighting, and until which server tick. */
	private record Fight(UUID foe, long until) {
	}

	private static final Map<UUID, Fight> COMBAT = new HashMap<>();
	/** The foe of a player dying because they logged out in a fight, while that death is handled. */
	@Nullable
	private static ServerPlayer loggedOutFrom;

	private static void tag(ServerPlayer attacker, ServerPlayer victim) {
		int seconds = HellConfig.get().combatTagSeconds;
		if (seconds <= 0) {
			return;
		}
		long until = attacker.level().getServer().getTickCount() + seconds * 20L;
		for (ServerPlayer[] pair : new ServerPlayer[][] {{attacker, victim}, {victim, attacker}}) {
			if (!inCombat(pair[0])) {
				Dialogue.status(pair[0], Component.literal("In combat: logging out now counts as a death.").withStyle(ChatFormatting.RED));
			}
			COMBAT.put(pair[0].getUUID(), new Fight(pair[1].getUUID(), until));
		}
	}

	/** True while a player is in combat with another player. */
	public static boolean inCombat(ServerPlayer player) {
		Fight f = COMBAT.get(player.getUUID());
		return f != null && f.until > player.level().getServer().getTickCount();
	}

	/** Seconds of combat left (0 if none). */
	public static int combatSeconds(ServerPlayer player) {
		Fight f = COMBAT.get(player.getUUID());
		return f == null ? 0 : (int) Math.max(0, (f.until - player.level().getServer().getTickCount() + 19) / 20);
	}

	/** A player in combat logs out: they die, to the one fighting them if that one is still here. */
	static void loggedOut(ServerPlayer player, MinecraftServer server) {
		boolean fighting = inCombat(player);
		Fight fight = COMBAT.remove(player.getUUID());
		if (!fighting || !server.isRunning() || !player.isAlive() || player.isCreative() || player.isSpectator()) {
			return;
		}
		ServerPlayer foe = server.getPlayerList().getPlayer(fight.foe);
		if (foe == player) {
			foe = null;
		}
		HellcraftMod.LOGGER.info("{} logged out in combat{} and dies", player.getGameProfile().name(), foe != null ? " with " + foe.getGameProfile().name() : "");
		loggedOutFrom = foe;
		try {
			ServerLevel level = player.level();
			player.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.GENERIC_KILL), foe), Float.MAX_VALUE);
		} finally {
			loggedOutFrom = null;
		}
		News.announce(server, Component.literal(player.getGameProfile().name() + " logged out in the middle of a fight, and died for it.")
				.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}

	/** The killer of a player dying because they logged out in combat, if their foe is still here. */
	@Nullable
	static ServerPlayer loggedOutFrom() {
		return loggedOutFrom;
	}

	/** True if this killer took the dead soul's heart within repeatKillHours. */
	static boolean repeatKill(UUID dead, HellState.Soul killer, long nowMillis) {
		double hours = HellConfig.get().repeatKillHours;
		Long at = killer.takenFrom.get(dead.toString());
		return hours > 0 && at != null && nowMillis - at < hours * 3_600_000L;
	}

	/** A killer took the dead soul's heart: remembered for the repeat-kill rule. */
	static void tookHeart(ServerPlayer killer, ServerPlayer dead) {
		Hearts.soul(killer).takenFrom.put(dead.getUUID().toString(), System.currentTimeMillis());
		HellState.get(killer.level().getServer()).setDirty();
	}

	/** A new soul's protection starts (first join only). */
	public static void welcome(ServerPlayer player, HellState.Soul soul) {
		int minutes = HellConfig.get().newcomerGraceMinutes;
		if (minutes <= 0) {
			return;
		}
		soul.graceTicks = minutes * 1200;
		HellState.get(player.level().getServer()).setDirty();
		Dialogue.notice(player, Component.literal("For your first " + hours(minutes) + " of play, other players can't take your hearts "
				+ "(\"new\" shows after your name). Attack a player and the protection ends.").withStyle(ChatFormatting.GOLD));
		updateTeam(player, true);
	}

	/** Once a second: newcomer time runs down while online, and Cain's Mark keeps its marked glowing until it fades. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		long now = server.overworld().getGameTime();
		HellState state = HellState.get(server);
		COMBAT.entrySet().removeIf(e -> {
			if (e.getValue().until > server.getTickCount()) {
				return false;
			}
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p != null) {
				Dialogue.status(p, Component.literal("Out of combat.").withStyle(ChatFormatting.GRAY));
			}
			return true;
		});
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (inCombat(p)) {
				Dialogue.status(p, Component.literal("In combat: " + combatSeconds(p) + " s (logging out now counts as a death)").withStyle(ChatFormatting.RED));
			}
			HellState.Soul soul = state.existing(p.getUUID());
			if (soul == null) {
				continue;
			}
			if (soul.graceTicks > 0) {
				soul.graceTicks = Math.max(0, soul.graceTicks - 20);
				state.setDirty();
				if (soul.graceTicks == 0) {
					Dialogue.notice(p, Component.literal("Your newcomer protection has ended: from now on, other players can take your hearts.")
							.withStyle(ChatFormatting.GOLD));
				}
			}
			updateTeam(p, soul.graceTicks > 0);
			if (soul.cainUntil > now) {
				p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, true));
			} else if (soul.cainUntil != 0) {
				soul.cainUntil = 0;
				state.setDirty();
				Dialogue.notice(p, Component.literal("Cain's Mark has faded.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
			}
		}
	}

	/** Where players can't fight each other: the Dark Wood, the Shore (Vestibule and Acheron) and Limbo. */
	public static boolean inSanctuary(ServerPlayer p) {
		if (p.level().dimension() != Level.OVERWORLD || !HellWorldgen.isInferno(p.level())) {
			return false;
		}
		return sanctuary(InfernoGeometry.circleAt(p.getX(), p.getZ()));
	}

	static boolean sanctuary(Circle circle) {
		return circle == Circle.DARK_WOOD || circle == Circle.VESTIBULE || circle == Circle.LIMBO;
	}

	/** Killing a soul with less than half your hearts. */
	static boolean bullying(int victimHearts, int killerHearts) {
		return victimHearts * 2 < killerHearts;
	}

	/**
	 * Heavy hearts: how many hearts a death costs a soul holding {@code hearts}. Above {@code heavyHeartsAbove} it is
	 * two (the second is lost to Hell, not passed on), so staying on top is a risk.
	 */
	public static int heartsLost(int hearts) {
		int above = HellConfig.get().heavyHeartsAbove;
		return Math.min(hearts, above > 0 && hearts > above ? 2 : 1);
	}

	/**
	 * Diminishing returns: Blood Fragments a killer holding {@code hearts} gets instead of a whole heart, or 0 for a
	 * whole heart as usual. Above {@code slowGainAbove} a kill pays half a heart in fragments.
	 */
	public static int slowGainFragments(int hearts) {
		HellConfig config = HellConfig.get();
		return config.slowGainAbove > 0 && hearts > config.slowGainAbove ? Math.max(1, config.fragmentsPerHeart / 2) : 0;
	}

	/** Giant-killer: true when the dead soul had at least {@code giantKillerRatio} times the killer's hearts. */
	public static boolean giantKill(int victimHearts, int killerHearts) {
		double ratio = HellConfig.get().giantKillerRatio;
		return ratio > 0 && HellConfig.get().giantKillerHearts > 0 && victimHearts >= ratio * Math.max(1, killerHearts);
	}

	/**
	 * Whether this death costs the dead their heart: never during newcomer grace, never when the killer had more than
	 * twice their hearts, and for deaths to monsters only if the server says so.
	 */
	public static boolean heartAtStake(ServerPlayer dead, @Nullable ServerPlayer killer) {
		HellState.Soul soul = Hearts.soul(dead);
		if (soul.graceTicks > 0) {
			return false;
		}
		if (killer == null) {
			return HellConfig.get().pveDeathsCostHearts;
		}
		HellState.Soul killerSoul = Hearts.soul(killer);
		return !bullying(soul.hearts, killerSoul.hearts) && !repeatKill(dead.getUUID(), killerSoul, System.currentTimeMillis());
	}

	/**
	 * A player killed a player: explains why no heart changed hands (grace, or Cain's Mark for bullying), and pays
	 * whoever killed a marked soul. Returns true if the heart changes hands as usual.
	 */
	public static boolean onKill(ServerPlayer dead, ServerPlayer killer) {
		MinecraftServer server = dead.level().getServer();
		HellState state = HellState.get(server);
		HellState.Soul deadSoul = Hearts.soul(dead);
		HellState.Soul killerSoul = Hearts.soul(killer);
		long now = server.overworld().getGameTime();
		if (deadSoul.cainUntil > now) {
			deadSoul.cainUntil = 0;
			state.setDirty();
			int reward = HellConfig.get().cainBountyHearts;
			BloodItems.give(killer, BloodItems.heart(reward));
			News.announce(server, Component.literal(killer.getGameProfile().name() + " struck down " + dead.getGameProfile().name()
					+ ", who bore Cain's Mark (" + reward + " Blood Hearts).").withStyle(ChatFormatting.GOLD));
		}
		if (deadSoul.graceTicks > 0) {
			Dialogue.notice(dead, Component.literal("You're new here, so you kept your hearts (newcomer protection: " + minutesLeft(deadSoul) + " min left).")
					.withStyle(ChatFormatting.GOLD));
			Dialogue.notice(killer, Component.literal(dead.getGameProfile().name() + " is new here and protected: you took no heart.")
					.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
			return false;
		}
		if (bullying(deadSoul.hearts, killerSoul.hearts)) {
			int minutes = HellConfig.get().cainMarkMinutes;
			killerSoul.cainUntil = now + minutes * 1200L;
			state.setDirty();
			killer.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, true));
			Dialogue.notice(dead, Component.literal("Your killer had more than twice your hearts, so you kept yours.").withStyle(ChatFormatting.GOLD));
			Dialogue.notice(killer, Component.literal("Killing a soul with less than half your hearts takes nothing, and marks you: Cain's Mark. For "
					+ minutes + " min you glow, and whoever kills you gets " + HellConfig.get().cainBountyHearts + " Blood Hearts.")
					.withStyle(ChatFormatting.DARK_RED));
			News.announce(server, Component.literal("☠ " + killer.getGameProfile().name() + " killed a far weaker soul and bears Cain's Mark: ")
					.withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
					.append(Component.literal("they glow for " + minutes + " min, and whoever kills them gets " + HellConfig.get().cainBountyHearts
							+ " Blood Hearts.").withStyle(ChatFormatting.RED)));
			HellcraftMod.LOGGER.info("Cain's Mark on {} for killing {}", killer.getGameProfile().name(), dead.getGameProfile().name());
			return false;
		}
		if (repeatKill(dead.getUUID(), killerSoul, System.currentTimeMillis())) {
			String hours = hours((int) Math.round(HellConfig.get().repeatKillHours * 60));
			Dialogue.notice(dead, Component.literal(killer.getGameProfile().name() + " took a heart from you less than " + hours + " ago, so you kept this one.")
					.withStyle(ChatFormatting.GOLD));
			Dialogue.notice(killer, Component.literal("You took a heart from " + dead.getGameProfile().name() + " less than " + hours
					+ " ago: killing them again takes none.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
			return false;
		}
		return true;
	}

	public static int minutesLeft(HellState.Soul soul) {
		return (soul.graceTicks + 1199) / 1200;
	}

	/** "(new)" after a protected newcomer's name, in the tab list and over their head (unless they're on another team). */
	private static void updateTeam(ServerPlayer player, boolean newcomer) {
		Scoreboard board = player.level().getServer().getScoreboard();
		String name = player.getScoreboardName();
		PlayerTeam current = board.getPlayersTeam(name);
		if (newcomer) {
			if (current != null) {
				return;
			}
			PlayerTeam team = board.getPlayerTeam(NEWCOMER_TEAM);
			if (team == null) {
				team = board.addPlayerTeam(NEWCOMER_TEAM);
				team.setPlayerSuffix(Component.literal(" (new)").withStyle(ChatFormatting.GREEN));
			}
			board.addPlayerToTeam(name, team);
		} else if (current != null && current.getName().equals(NEWCOMER_TEAM)) {
			board.removePlayerFromTeam(name, current);
		}
	}

	private static String hours(int minutes) {
		return minutes % 60 == 0 ? (minutes / 60) + (minutes == 60 ? " hour" : " hours") : minutes + " minutes";
	}

	/** For the smoke test: the sanctuary circles, the half-your-hearts rule, the repeat-kill rule and the snowball rules. */
	public static String selfTest() {
		UUID dead = UUID.nameUUIDFromBytes("hellcraft-fairness-dead".getBytes());
		HellState.Soul killer = new HellState.Soul();
		long now = System.currentTimeMillis();
		boolean fresh = repeatKill(dead, killer, now);
		killer.takenFrom.put(dead.toString(), now - 60_000L);
		boolean again = repeatKill(dead, killer, now);
		killer.takenFrom.put(dead.toString(), now - (long) (HellConfig.get().repeatKillHours * 3_600_000L) - 60_000L);
		boolean later = repeatKill(dead, killer, now);
		return "Fairness test: sanctuary dark_wood=" + sanctuary(Circle.DARK_WOOD) + " limbo=" + sanctuary(Circle.LIMBO)
				+ " lust=" + sanctuary(Circle.LUST) + "; 10 vs 25 bullying=" + bullying(10, 25) + ", 15 vs 25 bullying=" + bullying(15, 25)
				+ "; repeat first=" + fresh + " again=" + again + " later=" + later
				+ "; lost at 15=" + heartsLost(15) + " at 16=" + heartsLost(16) + " at 1=" + heartsLost(1)
				+ "; gain at 15=" + slowGainFragments(15) + " at 16=" + slowGainFragments(16)
				+ "; giant 10 vs 15=" + giantKill(15, 10) + " 10 vs 14=" + giantKill(14, 10);
	}
}
