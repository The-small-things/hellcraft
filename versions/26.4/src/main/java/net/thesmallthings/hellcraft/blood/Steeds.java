package net.thesmallthings.hellcraft.blood;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.command.Perms;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.Shrines;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Nessus's fare (3.7): Hell is 14,000 blocks across now, so at any Rest a soul can hire a skeleton steed for
 * steedFragments Blood Fragments (/steed). It is theirs alone (anyone else who mounts it is thrown off), fast and sure-footed,
 * and lasts steedMinutes; left without its rider for {@link #IDLE_SECONDS}, or when its rider logs out, it goes back to the
 * stables. One at a time: hiring another sends the first away. Steeds are never saved (a restart sends them all home).
 */
public final class Steeds {
	private Steeds() {
	}

	public static final String TAG = "hellcraft_steed";
	private static final int IDLE_SECONDS = 120;
	private static final double SPEED = 0.30;
	private static final double JUMP = 0.75;

	private static final class Hired {
		final Mob horse;
		final long until;
		long lastRidden;

		Hired(Mob horse, long until, long now) {
			this.horse = horse;
			this.until = until;
			this.lastRidden = now;
		}
	}

	private static final Map<UUID, Hired> HIRED = new HashMap<>();

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> dismiss(handler.getPlayer().getUUID()));
		ServerEntityEvents.ENTITY_LOAD.register(Replay.load((entity, level) -> {
			if (entity.getType() == EntityTypes.SKELETON_HORSE && entity.entityTags().contains(TAG) && HIRED.values().stream().noneMatch(h -> h.horse == entity)) {
				entity.discard();
			}
		}));
	}

	public static void tick(MinecraftServer server) {
		if (HIRED.isEmpty() || server.getTickCount() % 20 != 0) {
			return;
		}
		long now = System.currentTimeMillis();
		for (Map.Entry<UUID, Hired> e : Map.copyOf(HIRED).entrySet()) {
			Hired h = e.getValue();
			ServerPlayer owner = server.getPlayerList().getPlayer(e.getKey());
			if (h.horse.isRemoved() || !h.horse.isAlive() || owner == null) {
				dismiss(e.getKey());
				continue;
			}
			for (Entity rider : h.horse.getPassengers()) {
				if (rider != owner) {
					rider.stopRiding();
					if (rider instanceof ServerPlayer p) {
						Dialogue.status(p, Component.literal("That steed is " + owner.getGameProfile().name() + "'s: it throws you off.").withStyle(ChatFormatting.GRAY));
					}
				}
			}
			if (h.horse.hasPassenger(owner)) {
				h.lastRidden = now;
			}
			if (now >= h.until) {
				dismiss(e.getKey());
				Dialogue.notice(owner, Component.literal("Your steed's hire is up and it goes back to the stables. /steed at any Rest hires another.")
						.withStyle(ChatFormatting.GRAY));
			} else if (now - h.lastRidden > IDLE_SECONDS * 1000L) {
				dismiss(e.getKey());
				Dialogue.notice(owner, Component.literal("Left alone, your steed went back to the stables.").withStyle(ChatFormatting.GRAY));
			}
		}
	}

	private static void dismiss(UUID owner) {
		Hired h = HIRED.remove(owner);
		if (h != null && !h.horse.isRemoved()) {
			if (h.horse.level() instanceof ServerLevel level) {
				level.sendParticles(ParticleTypes.SOUL, h.horse.getX(), h.horse.getY() + 1, h.horse.getZ(), 12, 0.4, 0.6, 0.4, 0.02);
			}
			h.horse.ejectPassengers();
			h.horse.discard();
		}
	}

	static String hire(ServerPlayer player) {
		HellConfig config = HellConfig.get();
		if (config.steedFragments < 0) {
			return "Steeds are off on this server.";
		}
		if (!Shrines.shelters(player)) {
			return "Steeds are hired at a Rest (or a ruined altar's ring): go to one and type /steed.";
		}
		if (player.isPassenger()) {
			return "Get down first.";
		}
		if (!BloodItems.takeFragments(player, config.steedFragments)) {
			return "A steed costs " + config.steedFragments + " Blood Fragments; you carry " + BloodItems.countFragments(player) + ".";
		}
		dismiss(player.getUUID());
		ServerLevel level = player.level();
		var horse = EntityTypes.SKELETON_HORSE.create(level, EntitySpawnReason.EVENT);
		if (horse == null) {
			BloodItems.give(player, BloodItems.fragment(config.steedFragments));
			return "No steed came. Your fragments are back.";
		}
		horse.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
		horse.tameWithName(player);
		horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		horse.setCustomName(Component.literal(player.getGameProfile().name() + "'s steed").withStyle(ChatFormatting.GRAY));
		horse.addTag(TAG);
		var speed = horse.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.setBaseValue(SPEED);
		}
		var jump = horse.getAttribute(Attributes.JUMP_STRENGTH);
		if (jump != null) {
			jump.setBaseValue(JUMP);
		}
		long now = System.currentTimeMillis();
		HIRED.put(player.getUUID(), new Hired(horse, now + config.steedMinutes * 60_000L, now));
		level.addFreshEntity(horse);
		player.startRiding(horse);
		level.sendParticles(ParticleTypes.SOUL, horse.getX(), horse.getY() + 1, horse.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
		HellcraftMod.LOGGER.info("Steed hired by {}", player.getGameProfile().name());
		return "Nessus's kin lend you a steed for " + config.steedMinutes + " minutes. It's yours alone; left alone for "
				+ IDLE_SECONDS / 60 + " minutes it goes home.";
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("steed")
				.executes(ctx -> reply(ctx.getSource(), hire(ctx.getSource().getPlayerOrException())))
				.then(Commands.literal("dismiss").executes(ctx -> {
					boolean had = HIRED.containsKey(ctx.getSource().getPlayerOrException().getUUID());
					dismiss(ctx.getSource().getPlayerOrException().getUUID());
					return reply(ctx.getSource(), had ? "Your steed goes back to the stables." : "You have no steed.");
				})));
		dispatcher.register(Commands.literal("hellcraft")
				.requires(Perms.GAMEMASTER)
				.then(Commands.literal("steeds")
						.then(Commands.literal("test").executes(ctx -> reply(ctx.getSource(), "steeds cost " + HellConfig.get().steedFragments
								+ " fragments for " + HellConfig.get().steedMinutes + " min; hired now: " + HIRED.size())))));
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}
}
