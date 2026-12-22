package net.thesmallthings.hellcraft.blood;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.thesmallthings.hellcraft.block.BlockUses;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Replay;

import java.util.ArrayList;
import java.util.List;

/** Wires lifesteal into Fabric's events: deaths, respawns, joins and right-clicks. */
public final class BloodEvents {
	private BloodEvents() {
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> DeathHandler.beforeDeath(entity, source));
		ServerLivingEntityEvents.AFTER_DEATH.register(DeathHandler::afterDeath);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> onRespawn(newPlayer, alive));
		ServerPlayerEvents.JOIN.register(Replay.playerJoin(BloodEvents::onJoin));
		ServerTickEvents.END_SERVER_TICK.register(Replay.tick(server -> {
			Respawns.tick(server);
			if (server.getTickCount() % 100 == 0) {
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					BloodItems.refresh(player);
				}
			}
		}));

		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!level.isClientSide() && player instanceof ServerPlayer sp && hand == InteractionHand.MAIN_HAND) {
				InteractionResult weapon = HellWeapons.use(sp, stack);
				if (weapon != InteractionResult.PASS) {
					return weapon;
				}
			}
			if (level.isClientSide() || !(player instanceof ServerPlayer sp) || !BloodItems.isBlood(stack)) {
				return InteractionResult.PASS;
			}
			return use(sp, stack);
		});

		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player.isSpectator()) {
				return InteractionResult.PASS;
			}
			boolean altar = BloodAltar.isAltar(level, hit.getBlockPos()) && BloodAltar.takesClick(player);
			if (level.isClientSide()) {
				// taken on the client too: otherwise it places the block or uses the item in hand by itself
				return altar && hand == InteractionHand.MAIN_HAND ? InteractionResult.SUCCESS : InteractionResult.PASS;
			}
			if (!(player instanceof ServerPlayer sp)) {
				return InteractionResult.PASS;
			}
			if (altar) {
				return BloodAltar.use(sp, (ServerLevel) level, hand, hit.getBlockPos());
			}
			ItemStack stack = player.getItemInHand(hand);
			if (hand == InteractionHand.MAIN_HAND && player.isShiftKeyDown() && HellWeapons.of(stack) != null) {
				// a Blood Oath can be sworn at the ground too (sneaking only, so axes still strip logs)
				return HellWeapons.use(sp, stack);
			}
			if (BlockUses.takesClick(player, level.getBlockState(hit.getBlockPos()))) {
				// the brazier's (fragments are its fuel, not clotted into a heart) or the bell's
				return InteractionResult.PASS;
			}
			if (BloodItems.isBlood(stack)) {
				// never let blood be used as dye or planted; treat it like using it in the air
				return use(sp, stack);
			}
			return InteractionResult.PASS;
		});

		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				!level.isClientSide() && BloodItems.isBlood(player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	/**
	 * Uses a Hellcraft item, then puts that item on a short cooldown (the grey sweep on the hotbar). One right-click on a
	 * block reaches the server twice, as a use on the block and then a use in the air, so without it one click could spend
	 * two Vigil Candles or drink two Blood Hearts.
	 */
	private static InteractionResult use(ServerPlayer player, ItemStack stack) {
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		// the cooldown is keyed by the item, so remember it before a use empties the stack
		ItemStack kind = stack.copyWithCount(1);
		if (!consume(player, stack)) {
			return InteractionResult.FAIL;
		}
		player.getCooldowns().addCooldown(kind, cooldownTicks(kind));
		return InteractionResult.SUCCESS;
	}

	/** How long after one use the next can come: a moment for most, a second for a candle or the Bane. */
	static int cooldownTicks(ItemStack stack) {
		if (BloodItems.isVial(stack)) {
			return Math.max(10, HellConfig.get().bloodVialCooldownSeconds * 20);
		}
		return BloodItems.isVigil(stack) || BloodItems.isBane(stack) ? 20 : 10;
	}

	/** Right-clicking blood: hearts are drunk, fragments clot. Returns true if something happened. */
	private static boolean consume(ServerPlayer player, ItemStack stack) {
		HellConfig config = HellConfig.get();
		if (BloodItems.isHeart(stack)) {
			if (Hearts.soul(player).hearts >= Hearts.cap(Hearts.soul(player))) {
				Dialogue.status(player, Component.literal("You're already at max hearts.").withStyle(ChatFormatting.RED));
				return false;
			}
			stack.shrink(1);
			Hearts.add(player, 1);
			player.heal(2.0f);
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(), HellSounds.BLOOD_DRINK.value(), SoundSource.PLAYERS, 1.0f, 0.9f);
			Dialogue.status(player, Component.literal("+1 ❤  (" + Hearts.soul(player).hearts + ")").withStyle(ChatFormatting.DARK_RED));
			return true;
		}
		if (BloodItems.isBane(stack)) {
			HellState.Soul soul = Hearts.soul(player);
			if (Hearts.atCeiling(soul)) {
				Dialogue.status(player, Component.literal("Your max hearts is already as high as it can go (" + Hearts.cap(soul) + " hearts).")
						.withStyle(ChatFormatting.GOLD));
				return false;
			}
			stack.shrink(1);
			soul.maxBonus += config.luciferMaxHeartBonus;
			HellState.get(player.level().getServer()).setDirty();
			Hearts.apply(player);
			player.level().playSound(null, player.blockPosition(), HellSounds.BLOOD_HEART_SURGE.value(), SoundSource.PLAYERS, 1.0f, 0.9f);
			Dialogue.notice(player, Component.literal("Lucifer's Bane: your max hearts is now " + Hearts.cap(soul) + ".")
					.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			return true;
		}
		if (BloodItems.isVigil(stack)) {
			return Respawns.lightVigil(player, stack);
		}
		if (BloodItems.isVial(stack)) {
			if (player.getHealth() >= player.getMaxHealth()) {
				Dialogue.status(player, Component.literal("You're not hurt: keep the vial for when you are.").withStyle(ChatFormatting.GRAY));
				return false;
			}
			stack.shrink(1);
			player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 60, 3));
			BloodItems.give(player, new ItemStack(Items.GLASS_BOTTLE));
			player.level().playSound(null, player.blockPosition(), HellSounds.BLOOD_DRINK.value(), SoundSource.PLAYERS, 0.8f, 1.1f);
			return true;
		}
		if (BloodItems.isAnchor(stack)) {
			Dialogue.status(player, Component.literal("Keep it in your inventory: if you die, you come back where you died.").withStyle(ChatFormatting.AQUA));
			return false;
		}
		if (BloodItems.isFragment(stack)) {
			int needed = config.fragmentsPerHeart;
			if (stack.getCount() < needed) {
				Dialogue.status(player, Component.literal("You need " + needed + " Blood Fragments in one stack to make a Blood Heart.").withStyle(ChatFormatting.RED));
				return false;
			}
			stack.shrink(needed);
			BloodItems.give(player, BloodItems.heart(1));
			player.level().playSound(null, player.blockPosition(), HellSounds.BLOOD_SQUELCH.value(), SoundSource.PLAYERS, 1.0f, 0.88f);
			Dialogue.status(player, Component.literal("Made a Blood Heart.").withStyle(ChatFormatting.DARK_RED));
			return true;
		}
		return false;
	}

	private static void onJoin(ServerPlayer player) {
		boolean firstJoin = HellState.get(player.level().getServer()).existing(player.getUUID()) == null;
		HellState.Soul soul = Hearts.soul(player);
		Hearts.apply(player);
		BloodItems.refresh(player);
		Lessons.onJoin(player, firstJoin);
		if (firstJoin) {
			// something to eat on the long walk down, and where to read up
			BloodItems.give(player, new ItemStack(Items.BREAD, 5));
			Fairness.welcome(player, soul);
			// the rest Virgil teaches as the soul plays (Lessons); the Journal's key is in the chat for anyone who wants it now
			player.sendSystemMessage(Component.literal("Welcome to Hell. Virgil will show you the way as you go; "
							+ (net.thesmallthings.hellcraft.guest.Guests.is(player) ? "type " : "press ")).withStyle(ChatFormatting.GOLD)
					.append((net.thesmallthings.hellcraft.guest.Guests.is(player) ? Component.literal("/guide") : Component.keybind("key.hellcraft.journal")).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
					.append(Component.literal(" for the Pilgrim's Journal at any time.").withStyle(ChatFormatting.GOLD)));
		}
		if (soul.kit < 1 && !soul.ghost) {
			// a way back for the first falls (players from older versions get theirs once, too)
			BloodItems.give(player, BloodItems.vigil(2));
			soul.kit = 1;
			HellState.get(player.level().getServer()).setDirty();
		}
		// the hell weapons' and blood armour's recipes, in everyone's recipe book
		MinecraftServer server = player.level().getServer();
		List<String> recipes = new ArrayList<>();
		for (HellWeapons.Weapon weapon : HellWeapons.Weapon.values()) {
			recipes.add(weapon.id);
		}
		for (BloodArmour.Piece piece : BloodArmour.Piece.values()) {
			recipes.add(piece.id);
		}
		for (String recipe : recipes) {
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
					"recipe give " + player.getGameProfile().name() + " hellcraft:" + recipe);
		}
		if (soul.reviveAt != null) {
			Ghosts.finishRevive(player, soul, soul.reviveAt);
			return;
		}
		if (soul.ghost) {
			Ghosts.makeGhost(player);
		} else if (player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR && soul.deathSpot != null && !player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			// was a ghost, got revived by an admin command while offline
			player.setGameMode(GameType.SURVIVAL);
		}
	}

	private static void onRespawn(ServerPlayer player, boolean alive) {
		HellState.Soul soul = Hearts.soul(player);
		Hearts.apply(player);
		if (alive) {
			return;
		}
		player.setHealth(player.getMaxHealth());
		if (soul.ghost) {
			Ghosts.makeGhost(player);
			return;
		}
		if (Respawns.respawn(player, soul)) {
			return;
		}
		if (soul.altar != null) {
			ServerLevel level = player.level().getServer().getLevel(soul.altar.dimension());
			if (level != null && BloodAltar.isAltar(level, soul.altar.pos())) {
				Ghosts.teleport(player, new HellState.GlobalSpot(soul.altar.dimension(), soul.altar.pos().above()));
				return;
			}
			soul.altar = null;
			HellState.get(player.level().getServer()).setDirty();
			Dialogue.notice(player, Component.literal("Your Blood Altar was destroyed, so your respawn point is gone.").withStyle(ChatFormatting.RED));
		}
	}
}
