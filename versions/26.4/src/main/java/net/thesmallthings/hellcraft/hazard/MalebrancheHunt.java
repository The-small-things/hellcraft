package net.thesmallthings.hellcraft.hazard;

import net.thesmallthings.hellcraft.command.Perms;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.BloodItems;
import net.thesmallthings.hellcraft.blood.Duels;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.monster.Malebranche;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Feedback;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Shrines;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Malebranche hunt (3.7, Inferno XXI-XXII): every malebrancheHuntMinutes, with enough souls online, Malacoda sends his
 * ten demons out after the soul holding the most hearts in Lower Hell (circles VI to IX). The server is told, and anyone can
 * join in on either side. The demons come up out of the ground near the quarry a few at a time, each by name, and keep after
 * them. The quarry wins (malebrancheRewardHearts Blood Hearts) by lasting {@link #SURVIVE_SECONDS} outside the Rests (time
 * inside a Rest doesn't count: the demons wait) or when all ten are slain; each demon slain pays its slayer
 * {@link #FRAGMENTS_PER_DEMON} Blood Fragments. A player who takes the quarry's heart during the hunt gets
 * {@link #THANKS_HEARTS} Blood Hearts from Malacoda. Leaving Lower Hell or logging out ends it ("fled"), with no reward.
 */
public final class MalebrancheHunt {
	private MalebrancheHunt() {
	}

	/** The ten of Inferno XXI, Barbariccia leading. */
	public static final List<String> TEN = List.of("Barbariccia", "Alichino", "Calcabrina", "Cagnazzo", "Libicocco", "Draghignazzo",
			"Ciriatto", "Graffiacane", "Farfarello", "Rubicante");
	public static final String TAG = "hellcraft_hunt";
	public static final int SURVIVE_SECONDS = 300;
	public static final int FRAGMENTS_PER_DEMON = 2;
	public static final int THANKS_HEARTS = 2;
	/** Demons up at the start, and the most at once. */
	private static final int FIRST = 4;
	private static final int MAX_ALIVE = 6;
	/** A fresh demon every this many ticks while fewer than MAX_ALIVE are up. */
	private static final int REINFORCE_TICKS = 30 * 20;

	private static final class Hunt {
		final UUID quarry;
		final String name;
		final List<Malebranche> up = new ArrayList<>();
		int next;
		int slain;
		int survivedTicks;
		long lastReinforce;

		Hunt(ServerPlayer quarry) {
			this.quarry = quarry.getUUID();
			this.name = quarry.getGameProfile().name();
		}
	}

	private static Hunt hunt;
	private static long nextHunt = -1;

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		// a hunt cut short by a restart leaves its demons saved: they go when loaded
		ServerEntityEvents.ENTITY_LOAD.register(Replay.load((entity, level) -> {
			if (entity instanceof Malebranche devil && devil.entityTags().contains(TAG) && (hunt == null || !hunt.up.contains(devil))) {
				devil.discard();
			}
		}));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (hunt == null || !(entity.level() instanceof ServerLevel level)) {
				return;
			}
			MinecraftServer server = level.getServer();
			if (entity instanceof Malebranche devil && hunt.up.remove(devil)) {
				hunt.slain++;
				if (source.getEntity() instanceof ServerPlayer slayer && !(slayer instanceof FakePlayer)) {
					BloodItems.give(slayer, BloodItems.fragment(FRAGMENTS_PER_DEMON));
					Dialogue.status(slayer, Component.literal("A Malebranche slain: " + FRAGMENTS_PER_DEMON + " Blood Fragments.").withStyle(ChatFormatting.GOLD));
				}
				if (hunt.slain >= TEN.size()) {
					end(server, true, "all ten of Malacoda's demons were slain");
				}
			} else if (entity instanceof ServerPlayer dead && dead.getUUID().equals(hunt.quarry)) {
				String by = source.getEntity() instanceof ServerPlayer killer && killer != dead ? killer.getGameProfile().name() : null;
				if (by != null) {
					BloodItems.give((ServerPlayer) source.getEntity(), BloodItems.heart(THANKS_HEARTS));
				}
				end(server, false, by != null ? "fell to " + by + ", who gets Malacoda's thanks (" + THANKS_HEARTS + " Blood Hearts)" : "was caught");
			}
		});
	}

	public static boolean active() {
		return hunt != null;
	}

	public static void tick(MinecraftServer server) {
		HellConfig config = HellConfig.get();
		ServerLevel level = server.overworld();
		long now = server.getTickCount();
		if (hunt == null) {
			if (!config.malebrancheHunt || now % 200 != 0 || !HellWorldgen.isInferno(level)) {
				return;
			}
			if (nextHunt < 0) {
				nextHunt = now + config.malebrancheHuntMinutes * 1200L;
			}
			if (now >= nextHunt) {
				nextHunt = now + config.malebrancheHuntMinutes * 1200L;
				if (server.getPlayerList().getPlayerCount() >= config.malebrancheMinPlayers) {
					ServerPlayer q = pick(server);
					if (q != null) {
						start(q);
					}
				}
			}
			return;
		}
		ServerPlayer q = server.getPlayerList().getPlayer(hunt.quarry);
		if (q == null) {
			end(server, false, "fled (logged out)");
			return;
		}
		if (!inLowerHell(q)) {
			end(server, false, "fled Lower Hell");
			return;
		}
		hunt.up.removeIf(d -> d.isRemoved() || !d.isAlive());
		boolean sheltered = Shrines.shelters(q);
		if (!sheltered) {
			hunt.survivedTicks++;
		}
		if (hunt.survivedTicks >= SURVIVE_SECONDS * 20) {
			end(server, true, "outlasted Malacoda's demons");
			return;
		}
		if (now % 20 == 0) {
			int left = SURVIVE_SECONDS - hunt.survivedTicks / 20;
			Dialogue.status(q, Component.literal("☠ The Malebranche hunt you: hold out " + left / 60 + ":" + String.format("%02d", left % 60)
					+ (sheltered ? " (the clock waits while you hide in a Rest)" : "") + ", or slay all ten (" + hunt.slain + " slain).")
					.withStyle(ChatFormatting.DARK_RED));
			for (Malebranche d : new ArrayList<>(hunt.up)) {
				if (d.level() != q.level() || d.distanceToSqr(q) > 64 * 64) {
					// left far behind: it sinks into the pitch and comes up again nearer
					hunt.up.remove(d);
					d.discard();
					hunt.next--;
					continue;
				}
				if (!sheltered && d.getTarget() != q && d.distanceToSqr(q) < 40 * 40) {
					d.setTarget(q);
				}
			}
			if (!sheltered && hunt.next < TEN.size() && hunt.up.size() < MAX_ALIVE
					&& (hunt.up.size() < FIRST && hunt.next < FIRST || now - hunt.lastReinforce >= REINFORCE_TICKS || hunt.up.isEmpty())) {
				if (summon(q)) {
					hunt.lastReinforce = now;
				}
			}
		}
	}

	static boolean inLowerHell(ServerPlayer p) {
		if (p.level().dimension() != Level.OVERWORLD || !HellWorldgen.isInferno(p.level())) {
			return false;
		}
		Circle c = InfernoGeometry.circleAt(p.getX(), p.getZ());
		return c != null && c.depth() >= Circle.HERESY.depth();
	}

	/** The soul with the most hearts in Lower Hell who can be hunted, or null. */
	static ServerPlayer pick(MinecraftServer server) {
		HellConfig config = HellConfig.get();
		ServerPlayer best = null;
		int most = config.malebrancheMinHearts - 1;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			HellState.Soul soul = HellState.get(server).existing(p.getUUID());
			if (soul == null || !huntable(p, soul)) {
				continue;
			}
			if (soul.hearts > most) {
				best = p;
				most = soul.hearts;
			}
		}
		return best;
	}

	private static boolean huntable(ServerPlayer p, HellState.Soul soul) {
		return !(p instanceof FakePlayer) && !soul.ghost && soul.graceTicks <= 0 && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
				&& !Duels.inDuel(p) && inLowerHell(p);
	}

	static void start(ServerPlayer q) {
		MinecraftServer server = q.level().getServer();
		hunt = new Hunt(q);
		hunt.lastReinforce = server.getTickCount();
		News.announce(server, Component.literal("☠ Malacoda has sent his ten demons out of Malebolge after " + hunt.name + " ("
				+ Hearts.soul(q).hearts + " ❤), " + where(q) + ". ").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
				.append(Component.literal("Help them, or help the demons: each demon slain pays 2 Blood Fragments, and whoever takes "
						+ hunt.name + "'s heart gets " + THANKS_HEARTS + " Blood Hearts.").withStyle(ChatFormatting.RED)));
		Dialogue.headline(q, "The Malebranche hunt you", ChatFormatting.DARK_RED, "Last " + SURVIVE_SECONDS / 60 + " minutes or slay all ten");
		Dialogue.notice(q, Component.literal("You hold the most hearts in Lower Hell, so Malacoda's ten demons are coming for you. Last "
				+ SURVIVE_SECONDS / 60 + " minutes outside a Rest, or slay all ten, and you win " + HellConfig.get().malebrancheRewardHearts
				+ " Blood Hearts. Leaving Lower Hell ends the hunt with nothing.").withStyle(ChatFormatting.RED));
		Feedback.sound(q, HellSounds.UI_BOUNTY.value(), SoundSource.MASTER, 1.0f, 0.7f);
		HellcraftMod.LOGGER.info("Malebranche hunt begun on {}", hunt.name);
	}

	private static String where(ServerPlayer p) {
		return "in " + InfernoGeometry.regionName(p.getX(), p.getZ()) + " near x " + Math.round(p.getX() / 50.0) * 50 + ", z " + Math.round(p.getZ() / 50.0) * 50;
	}

	/** One more of the ten comes up out of the ground near the quarry. */
	private static boolean summon(ServerPlayer q) {
		ServerLevel level = q.level();
		for (int tries = 0; tries < 10; tries++) {
			double a = level.getRandom().nextDouble() * Math.PI * 2;
			double d = 12 + level.getRandom().nextDouble() * 10;
			int x = (int) Math.floor(q.getX() + Math.cos(a) * d);
			int z = (int) Math.floor(q.getZ() + Math.sin(a) * d);
			if (!level.isLoaded(new BlockPos(x, 0, z))) {
				continue;
			}
			for (int y = q.getBlockY() + 4; y >= q.getBlockY() - 6; y--) {
				BlockPos feet = new BlockPos(x, y, z);
				if (!level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
						|| !level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir() || Shrines.near(level, feet)) {
					continue;
				}
				Malebranche devil = HellEntities.MALEBRANCHE.create(level, EntitySpawnReason.EVENT);
				if (devil == null) {
					return false;
				}
				devil.snapTo(x + 0.5, y, z + 0.5, level.getRandom().nextFloat() * 360, 0);
				if (!level.noCollision(devil)) {
					continue;
				}
				String name = TEN.get(hunt.next);
				devil.setCustomName(Component.literal(name).withStyle(ChatFormatting.DARK_RED));
				devil.setCustomNameVisible(true);
				devil.setPersistenceRequired();
				devil.addTag(TAG);
				var follow = devil.getAttribute(Attributes.FOLLOW_RANGE);
				if (follow != null) {
					follow.setBaseValue(48);
				}
				hunt.up.add(devil); // before it's added, so the load hook keeps it
				level.addFreshEntity(devil);
				devil.setTarget(q);
				hunt.next++;
				BossFx.send(level, net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, x + 0.5, y + 0.5, z + 0.5, 20, 0.4, 0.8, 0.4, 0.02);
				level.playSound(null, x + 0.5, y, z + 0.5, HellSounds.MALEBRANCHE_CHAIN.value(), SoundSource.HOSTILE, 1.4f, 0.8f);
				Dialogue.status(q, Component.literal(name + " comes up out of the pitch.").withStyle(ChatFormatting.DARK_RED));
				return true;
			}
		}
		return false;
	}

	/** Ends the hunt: the quarry won or not, and why (after their name). */
	static void end(MinecraftServer server, boolean won, String how) {
		Hunt h = hunt;
		if (h == null) {
			return;
		}
		hunt = null;
		for (Malebranche d : h.up) {
			d.discard();
		}
		for (Entity e : server.overworld().getEntities(HellEntities.MALEBRANCHE, e -> e.entityTags().contains(TAG))) {
			e.discard();
		}
		ServerPlayer q = server.getPlayerList().getPlayer(h.quarry);
		int reward = HellConfig.get().malebrancheRewardHearts;
		if (won && q != null) {
			BloodItems.give(q, BloodItems.heart(reward));
			net.thesmallthings.hellcraft.util.Journey.award(q, "journey/malebranche");
		}
		News.announce(server, Component.literal("☠ The Malebranche hunt is over: " + h.name + " " + how
				+ (won ? ", and wins " + reward + " Blood Hearts." : ".")).withStyle(won ? ChatFormatting.GOLD : ChatFormatting.DARK_RED));
		HellcraftMod.LOGGER.info("Malebranche hunt on {} over: {}", h.name, how);
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("hellcraft")
				.requires(Perms.GAMEMASTER)
				.then(Commands.literal("malebranche")
						.then(Commands.literal("start")
								.executes(ctx -> {
									ServerPlayer q = pick(ctx.getSource().getServer());
									return reply(ctx.getSource(), q == null ? "Nobody in Lower Hell can be hunted (it needs " + HellConfig.get().malebrancheMinHearts
											+ "+ hearts, survival, no newcomer grace)." : begin(q));
								})
								.then(Commands.argument("player", EntityArgument.player())
										.executes(ctx -> reply(ctx.getSource(), begin(EntityArgument.getPlayer(ctx, "player"))))))
						.then(Commands.literal("stop").executes(ctx -> {
							boolean was = hunt != null;
							end(ctx.getSource().getServer(), false, "was called off by an operator");
							return reply(ctx.getSource(), was ? "Called off." : "No hunt is on.");
						}))
						.then(Commands.literal("test").executes(ctx -> reply(ctx.getSource(), selfTest())))));
	}

	private static String begin(ServerPlayer q) {
		if (hunt != null) {
			return "A hunt is on already (on " + hunt.name + ").";
		}
		if (!inLowerHell(q)) {
			return q.getGameProfile().name() + " isn't in Lower Hell.";
		}
		start(q);
		return "The Malebranche hunt " + q.getGameProfile().name() + ".";
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	/** For the smoke test: the roster, and which circles count as Lower Hell. */
	static String selfTest() {
		StringBuilder lower = new StringBuilder();
		for (Circle c : Circle.values()) {
			if (c.depth() >= Circle.HERESY.depth()) {
				lower.append(lower.isEmpty() ? "" : ",").append(c.depth());
			}
		}
		return TEN.size() + " demons led by " + TEN.getFirst() + "; Lower Hell is circles " + lower + "; hunt on: " + (hunt != null);
	}
}
