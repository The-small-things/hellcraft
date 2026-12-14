package net.thesmallthings.hellcraft.holiday;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.command.Tree;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.HolidayPayload;
import net.thesmallthings.hellcraft.util.Replay;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;

/**
 * Which holiday it is on the server (by its own date: every player sees the same one), told to each player on joining and
 * whenever it changes (HolidayPayload); the client dresses Hell's monsters for it. Looks only: nothing in play changes.
 * Config `holidayAccessories` (off: no holidays) and `holidayBosses` (the guardians and Lucifer dress up too). An operator
 * can pin a holiday until the server restarts: /hellcraft holiday <name> | auto | none | test.
 */
public final class Holidays {
	private Holidays() {
	}

	/** An operator's choice until the server restarts: null for the date's own, "none", or a holiday's id. */
	@Nullable
	private static String pinned;
	/** What players were last told (null before the first). */
	@Nullable
	private static HolidayPayload told;

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(HolidayPayload.TYPE, HolidayPayload.CODEC);
		ServerPlayConnectionEvents.JOIN.register(Replay.join((handler, sender, server) -> send(handler.getPlayer(), payload())));
		ServerTickEvents.END_SERVER_TICK.register(Replay.tick(server -> {
			// the date turns over at midnight, and the config can change live: look again every half minute
			if (server.getTickCount() % 600 == 0) {
				update(server);
			}
		}));
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
	}

	/** Today's holiday as players see it, or null (none today, or holidays turned off). */
	@Nullable
	public static Holiday current() {
		if (!HellConfig.get().holidayAccessories) {
			return null;
		}
		if (pinned != null) {
			return pinned.equals("none") ? null : Holiday.byId(pinned);
		}
		return Holiday.of(LocalDate.now());
	}

	private static HolidayPayload payload() {
		Holiday h = current();
		return new HolidayPayload(h == null ? "" : h.id(), HellConfig.get().holidayBosses);
	}

	private static void send(ServerPlayer player, HolidayPayload payload) {
		if (ServerPlayNetworking.canSend(player, HolidayPayload.TYPE)) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/** Tells every player if the holiday (or the bosses' choice) changed since they were last told. */
	private static void update(MinecraftServer server) {
		HolidayPayload now = payload();
		if (now.equals(told)) {
			return;
		}
		if (told != null || !now.holiday().isEmpty()) {
			Holiday h = current();
			HellcraftMod.LOGGER.info("Holiday: {}", h == null ? "none" : h.title + " (Hell's monsters wear " + String.join(", ", h.accessories) + ")");
		}
		told = now;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			send(p, now);
		}
	}

	// ------------------------------------------------------------------ /hellcraft holiday

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.literal("holiday").executes(ctx -> reply(ctx.getSource(), status()))));
		dispatcher.register(Tree.under(Commands.literal("holiday").executes(ctx -> {
				String result = Holiday.selfTest();
				ctx.getSource().sendSuccess(() -> Component.literal(result), false);
				return result.startsWith("Holiday test OK") ? 1 : 0;
			}), "debug", "test"));
		dispatcher.register(Tree.under(Commands.literal("auto").executes(ctx -> pin(ctx.getSource(), null)), "holiday"));
		dispatcher.register(Tree.under(Commands.literal("none").executes(ctx -> pin(ctx.getSource(), "none")), "holiday"));
		dispatcher.register(Tree.under(Commands.argument("name", StringArgument.word())
					.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(ids(), builder)))
					.executes(ctx -> {
						String name = StringArgument.getString(ctx, "name");
						if (Holiday.byId(name) == null) {
							return reply(ctx.getSource(), "No holiday called " + name + ". " + names());
						}
						return pin(ctx.getSource(), Holiday.byId(name).id());
					}), "holiday"));
	}

	private static int pin(CommandSourceStack source, @Nullable String id) {
		pinned = id;
		update(source.getServer());
		String after = !HellConfig.get().holidayAccessories
				? " (holidayAccessories is off, so nobody dresses up: turn it on with /hellcraft config holidayAccessories true)" : "";
		return reply(source, (id == null ? "Back to the calendar. " : id.equals("none") ? "No holiday until the server restarts. "
				: "Pinned until the server restarts (/hellcraft holiday auto to go back to the calendar). ") + status() + after);
	}

	private static String[] ids() {
		Holiday[] all = Holiday.values();
		String[] ids = new String[all.length];
		for (int i = 0; i < all.length; i++) {
			ids[i] = all[i].id();
		}
		return ids;
	}

	private static String names() {
		StringBuilder out = new StringBuilder("The holidays:");
		for (Holiday h : Holiday.values()) {
			out.append(' ').append(h.id()).append(" (").append(h.when).append(')').append(h.ordinal() < Holiday.values().length - 1 ? "," : ".");
		}
		return out.toString();
	}

	private static String status() {
		Holiday h = current();
		String today = h == null ? "No holiday today: Hell's monsters wear nothing special."
				: "It's " + h.title + ": Hell's monsters wear " + String.join(" or ", java.util.Arrays.stream(h.accessories).distinct()
				.map(a -> a.replace('_', ' ')).toList()) + (HellConfig.get().holidayBosses ? ", the bosses too." : " (not the bosses).");
		return today + " /hellcraft holiday <name> pins one for a test, auto goes back to the calendar, none turns them off. " + names();
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), true);
		return 1;
	}
}
