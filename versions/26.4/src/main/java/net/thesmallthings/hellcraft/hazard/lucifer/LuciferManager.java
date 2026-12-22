package net.thesmallthings.hellcraft.hazard.lucifer;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Spine;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * At the very bottom of Judecca waits the Emperor of the kingdom dolorous. Reach his pit and the ice
 * closes behind you. See {@link LuciferFight} for the fight itself.
 */
public final class LuciferManager {
	private LuciferManager() {
	}

	static final String TAG = "hellcraft_lucifer";
	/** Anyone down on the pit's flat floor starts the ready check. */
	private static final double TRIGGER_RADIUS = InfernoGeometry.PIT_FLAT;

	@Nullable
	private static LuciferFight fight;
	private static final List<Entity> strays = new ArrayList<>();
	private static int ticks;

	/** True while a fight is on (the Spine's whispers keep quiet). */
	/** A blow passed through this player's dodge roll (combat/Dodge). */
	public static void dodged(net.minecraft.server.level.ServerPlayer player) {
		if (fight != null) {
			fight.dodged(player);
		}
	}

	public static boolean fighting() {
		return fight != null;
	}

	/** Down in Lucifer's pit (overworld of an Inferno world), where no candle or anchor holds. */
	public static boolean inPit(ServerLevel level, BlockPos pos) {
		return level.dimension() == Level.OVERWORLD && HellWorldgen.isInferno(level) && LuciferArena.inProtectedArea(pos);
	}

	/** How much of a player's blow a form of Lucifer takes (the Fallen Seraph's guard, SeraphAttacks.guard). */
	public static float bossDamageTaken(LivingEntity victim, Player by, float amount) {
		return fight == null ? amount : fight.damageTaken(victim, by, amount);
	}

	public static boolean isLucifer(Entity entity) {
		return entity.entityTags().contains(TAG);
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> fight == null || fight.allowDamage(entity));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (fight != null) {
				fight.afterDamage(entity, source, base, taken, blocked);
			}
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> fight == null || fight.allowDeath(entity, source));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (fight != null) {
				fight.onDeath(entity, source);
			}
		});
		// the pit (floor, seal and pillars) and the Emperor's Spine can't be dug out
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel serverLevel) || !HellWorldgen.isInferno(serverLevel)) {
				return true;
			}
			String refusal;
			if (LuciferArena.isSealBlock(serverLevel, pos)) {
				refusal = "The exit stays sealed until Lucifer is defeated.";
			} else if (player.isCreative()) {
				return true;
			} else if (LuciferArena.isProtected(serverLevel, pos)) {
				refusal = "Lucifer's pit can't be broken.";
			} else if (Spine.isProtected(serverLevel, pos)) {
				refusal = "The spines can't be broken.";
			} else {
				return true;
			}
			if (player instanceof ServerPlayer sp) {
				Dialogue.status(sp, Component.literal(refusal).withStyle(ChatFormatting.AQUA));
			}
			return false;
		});
		// no towers or walls in the pit while he fights (2026-12-11: no camping on a perch out of his reach)
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (world.isClientSide() || fight == null || !fight.underway() || player.isCreative() || !HellConfig.get().bossNoBuilding
					|| !(player.getItemInHand(hand).getItem() instanceof BlockItem)
					|| !LuciferArena.inside(hit.getBlockPos().getX() + 0.5, hit.getBlockPos().getZ() + 0.5)) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer sp) {
				Dialogue.status(sp, Component.literal("You can't build in Lucifer's pit while he fights.").withStyle(ChatFormatting.AQUA));
				sp.containerMenu.sendAllDataToRemote();
			}
			return InteractionResult.FAIL;
		});
		// leftovers from a fight interrupted by a restart
		// never more than one Lucifer: anything tagged as him that the current fight doesn't own goes
		// (ownership is checked a tick later: a freshly spawned body loads before the fight records its UUID)
		ServerEntityEvents.ENTITY_LOAD.register(Replay.load((entity, level) -> {
			if (isLucifer(entity)) {
				strays.add(entity);
			}
		}));
		ServerLifecycleEvents.SERVER_STARTED.register(Replay.started(server -> {
			ServerLevel level = server.overworld();
			if (HellWorldgen.isInferno(level) && HellState.get(server).arenaSealed) {
				// a fight was interrupted by a shutdown or crash
				LuciferArena.unseal(level);
				LuciferArena.forceLoad(level, false);
			}
		}));
		ServerLifecycleEvents.SERVER_STOPPING.register(Replay.stopping(server -> {
			if (fight != null) {
				fight.stop();
				fight = null;
			}
		}));
	}

	public static void tick(MinecraftServer server) {
		if (!strays.isEmpty()) {
			for (Entity entity : strays) {
				if (fight == null || !fight.owns(entity.getUUID())) {
					entity.discard();
				}
			}
			strays.clear();
		}
		if (fight != null) {
			fight.update();
			if (fight.done()) {
				fight = null;
			}
			return;
		}
		if (++ticks % 20 != 0 || !HellConfig.get().lucifer) {
			return;
		}
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level) || level.getGameTime() < HellState.get(server).luciferNextSpawn) {
			return;
		}
		for (ServerPlayer p : level.players()) {
			if (!p.isSpectator() && !p.isCreative() && p.getY() < InfernoGeometry.PIT_FLOOR_Y + 12
					&& p.getX() * p.getX() + p.getZ() * p.getZ() < TRIGGER_RADIUS * TRIGGER_RADIUS) {
				start(server, false);
				return;
			}
		}
	}

	/**
	 * Starts a fight: the ready check at the pit's edge when a player walks in, or straight away for
	 * {@code /hellcraft boss lucifer summon} (debug).
	 */
	public static String start(MinecraftServer server, boolean debug) {
		if (fight != null) {
			return "Lucifer is already fighting (" + fight.phaseName() + ").";
		}
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level)) {
			return "This world is not an Inferno world.";
		}
		fight = new LuciferFight(level, debug);
		if (debug) {
			fight.begin();
			return "Lucifer descends.";
		}
		fight.ready();
		return "The ready check has started.";
	}

	public static String skip() {
		if (fight == null) {
			return "No fight in progress.";
		}
		fight.skip();
		return "Lucifer phase: " + fight.phaseName();
	}

	public static String stop() {
		if (fight == null) {
			return "No fight in progress.";
		}
		ServerLevel level = fight.level();
		fight.stop();
		fight = null;
		// don't let the proximity trigger wake him again the very next second
		HellState state = HellState.get(level.getServer());
		state.luciferNextSpawn = level.getGameTime() + HellConfig.get().luciferRetryMinutes * 1200L;
		state.setDirty();
		return "The fight is over.";
	}

	/** Opens the way out to Purgatory where he was frozen (an operator's remedy, after a lost victory). */
	public static String openBurrow(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level)) {
			return "This is not an Inferno world.";
		}
		net.thesmallthings.hellcraft.world.Purgatory.openBurrow(level, LuciferFight.burrowAt(LuciferArena.floorY(level)));
		return "The burrow to Purgatory is open for five minutes.";
	}

	public static String status() {
		return fight == null ? "No fight in progress." : fight.status();
	}

	/** Test helper: breaks the Fallen Seraph's posture now. */
	public static String breakPosture() {
		if (fight == null) {
			return "No fight in progress.";
		}
		return fight.breakPosture() || fight.breakEmperorPosture() ? "His posture breaks." : "Neither of his forms is fighting now.";
	}

	/** Test helper: is a blow on him now a punish (his posture broken)? */
	public static boolean punishable() {
		return fight != null && fight.punishable();
	}

	public static String attack(String name) {
		if (fight == null) {
			return "No fight in progress.";
		}
		String upper = name.toUpperCase(Locale.ROOT);
		for (EmperorAttacks.Attack attack : EmperorAttacks.Attack.values()) {
			if (attack.name().equals(upper)) {
				return fight.forceEmperorAttack(attack) ? "The Emperor uses " + attack + "." : "The Emperor isn't here yet, or there is no target.";
			}
		}
		SeraphAttacks.Attack attack;
		try {
			attack = SeraphAttacks.Attack.valueOf(upper);
		} catch (IllegalArgumentException e) {
			return "Unknown attack: " + name + " (the Seraph: slash, sweep, stars, lunge, flurry, feint, dive, crescent, counter, blink, dance, rush; the Emperor: slam, bite, wingbeat, weep, both_hands, drag, breath, swat, clap, hammer)";
		}
		return fight.forceAttack(attack) ? "The Seraph uses " + attack + "." : "The Seraph isn't fighting now, or there is no target.";
	}
}
