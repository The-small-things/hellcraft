package net.thesmallthings.hellcraft.blood;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.StringArgument;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Feedback;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Blood Wards (3.7): on an anarchy server there are no claims, but a soul can pay Blood Hearts (wardCostHearts, from Blood
 * Hearts carried first, then their own hearts) to set a ward where they stand (/ward set name), up to {@link #MAX_EACH}. For
 * wardDays it warns them, wherever they are, when another soul comes within wardRadius: who, and which ward. It keeps no
 * one out; it only tells. Setting it again where it stands renews it.
 */
public final class Wards {
	private Wards() {
	}

	public static final int MAX_EACH = 2;
	public static final int MAX_NAME = 24;
	/** A ward warns about the same soul at most this often. */
	private static final long QUIET_MILLIS = 120_000L;
	/** Hearts a soul keeps: a ward can't be paid with the last of them. */
	private static final int KEEP_HEARTS = 3;

	/** When each ward last warned about each soul ("owner:name:intruder"), so a visitor isn't announced every few seconds. */
	private static final Map<String, Long> WARNED = new HashMap<>();
	private static int ticks;

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
	}

	/** Every 2 s: wards past their time fade; others feel who is near. */
	public static void tick(MinecraftServer server) {
		if (++ticks % 40 != 0) {
			return;
		}
		HellState state = HellState.get(server);
		if (state.wards.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (state.wards.removeIf(w -> w.expires() <= now)) {
			state.setDirty();
		}
		WARNED.values().removeIf(t -> now - t > QUIET_MILLIS);
		double r = HellConfig.get().wardRadius;
		for (HellState.Ward w : state.wards) {
			ServerLevel level = server.getLevel(w.at().dimension());
			if (level == null) {
				continue;
			}
			ServerPlayer owner = server.getPlayerList().getPlayer(w.owner());
			if (owner == null) {
				continue;
			}
			for (ServerPlayer p : level.players()) {
				if (p.getUUID().equals(w.owner()) || p.isSpectator() || p instanceof FakePlayer
						|| p.distanceToSqr(w.at().pos().getX() + 0.5, w.at().pos().getY(), w.at().pos().getZ() + 0.5) > r * r) {
					continue;
				}
				String key = w.owner() + ":" + w.name() + ":" + p.getUUID();
				if (WARNED.containsKey(key)) {
					continue;
				}
				WARNED.put(key, now);
				Dialogue.notice(owner, Component.literal("Your Blood Ward \"" + w.name() + "\" felt " + p.getGameProfile().name()
						+ " come near (" + Math.round(Math.sqrt(p.distanceToSqr(w.at().pos().getX() + 0.5, w.at().pos().getY(), w.at().pos().getZ() + 0.5)))
						+ " blocks from it).").withStyle(ChatFormatting.DARK_RED));
				Feedback.sound(owner, HellSounds.UI_BOUNTY.value(), SoundSource.MASTER, 0.6f, 1.3f);
			}
		}
	}

	static String set(ServerPlayer player, String rawName) {
		HellConfig config = HellConfig.get();
		if (config.wardCostHearts <= 0) {
			return "Blood Wards are off on this server.";
		}
		String name = rawName.replaceAll("§.?", "").strip();
		if (name.isEmpty()) {
			return "Give the ward a name: /ward set <name>.";
		}
		if (name.length() > MAX_NAME) {
			name = name.substring(0, MAX_NAME).strip();
		}
		MinecraftServer server = player.level().getServer();
		HellState state = HellState.get(server);
		HellState.GlobalSpot here = new HellState.GlobalSpot(player.level().dimension(), player.blockPosition());
		long until = System.currentTimeMillis() + config.wardDays * 86_400_000L;
		// renewing one: same name
		HellState.Ward old = null;
		for (HellState.Ward w : state.wards) {
			if (w.owner().equals(player.getUUID()) && w.name().equalsIgnoreCase(name)) {
				old = w;
			}
		}
		if (old == null && state.wards.stream().filter(w -> w.owner().equals(player.getUUID())).count() >= MAX_EACH) {
			return "You have " + MAX_EACH + " Blood Wards already: /ward remove one, or set one of the same name again to move and renew it.";
		}
		int cost = config.wardCostHearts;
		int items = BloodItems.countHearts(player);
		int fromSelf = Math.max(0, cost - items);
		if (fromSelf > 0 && Hearts.soul(player).hearts - fromSelf < KEEP_HEARTS) {
			return "A Blood Ward costs " + cost + " Blood Hearts (items, or your own hearts while you keep " + KEEP_HEARTS + ").";
		}
		BloodItems.takeHearts(player, cost - fromSelf);
		if (fromSelf > 0) {
			Hearts.add(player, -fromSelf);
		}
		if (old != null) {
			state.wards.remove(old);
		}
		state.wards.add(new HellState.Ward(player.getUUID(), player.getGameProfile().name(), name, here, until));
		state.setDirty();
		BloodAltar.ritual(player.level(), player.blockPosition(), 20);
		HellcraftMod.LOGGER.info("Blood Ward \"{}\" set by {} at {}", name, player.getGameProfile().name(), here.pos().toShortString());
		return "Your Blood Ward \"" + name + "\" stands here for " + config.wardDays + " days: whenever another soul comes within "
				+ config.wardRadius + " blocks you'll be told who, wherever you are. It keeps no one out.";
	}

	static String remove(ServerPlayer player, String name) {
		HellState state = HellState.get(player.level().getServer());
		boolean removed = state.wards.removeIf(w -> w.owner().equals(player.getUUID()) && w.name().equalsIgnoreCase(name));
		if (!removed) {
			return "You have no Blood Ward called \"" + name + "\".";
		}
		state.setDirty();
		return "Your Blood Ward \"" + name + "\" is gone.";
	}

	static List<Component> list(ServerPlayer player) {
		HellState state = HellState.get(player.level().getServer());
		List<Component> out = new ArrayList<>();
		long now = System.currentTimeMillis();
		for (HellState.Ward w : state.wards) {
			if (w.owner().equals(player.getUUID())) {
				long hours = Math.max(0, (w.expires() - now) / 3_600_000L);
				out.add(Component.literal(String.format(Locale.ROOT, "  %s at %d %d %d (%s), %s left", w.name(), w.at().pos().getX(), w.at().pos().getY(),
						w.at().pos().getZ(), w.at().dimension().identifier().getPath(), hours >= 48 ? (hours / 24) + " days" : hours + " h"))
						.withStyle(ChatFormatting.GRAY));
			}
		}
		if (out.isEmpty()) {
			out.add(Component.literal("You have no Blood Wards. /ward set <name> sets one where you stand for " + HellConfig.get().wardCostHearts
					+ " Blood Hearts: it tells you whenever someone comes near.").withStyle(ChatFormatting.GRAY));
		} else {
			out.addFirst(Component.literal("Your Blood Wards:").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
		}
		return out;
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("ward")
				.executes(ctx -> {
					list(ctx.getSource().getPlayerOrException()).forEach(line -> ctx.getSource().sendSuccess(() -> line, false));
					return 1;
				})
				.then(Commands.literal("set")
						.then(Commands.argument("name", StringArgument.greedyString())
								.executes(ctx -> reply(ctx.getSource(), set(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name"))))))
				.then(Commands.literal("remove")
						.then(Commands.argument("name", StringArgument.greedyString())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> {
									if (ctx.getSource().entity() == null) {
										return builder.buildFuture();
									}
									UUID me = ctx.getSource().entity().getUUID();
									return SuggestionContext.suggest(HellState.get(server).wards.stream()
											.filter(w -> w.owner().equals(me)).map(HellState.Ward::name), builder);
								}))
								.executes(ctx -> reply(ctx.getSource(), remove(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name")))))));
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}
}
