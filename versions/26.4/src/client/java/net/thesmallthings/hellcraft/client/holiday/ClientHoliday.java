package net.thesmallthings.hellcraft.client.holiday;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.holiday.Holiday;
import net.thesmallthings.hellcraft.net.HolidayPayload;
import org.jetbrains.annotations.Nullable;

/**
 * The holiday the server says it is (holiday/Holidays, HolidayPayload), for HolidayLayer. Each player may turn the
 * accessories off for themselves: /hellcraft-client holidays on|off (`holidays` in config/hellcraft-client.json).
 */
public final class ClientHoliday {
	private ClientHoliday() {
	}

	@Nullable
	private static Holiday holiday;
	private static boolean bosses = true;

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(HolidayPayload.TYPE, (payload, context) -> {
			holiday = payload.holiday().isEmpty() ? null : Holiday.byId(payload.holiday());
			bosses = payload.bosses();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> holiday = null);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
				ClientCommands.literal("hellcraft-client").then(ClientCommands.literal("holidays")
						.executes(ctx -> holidays(ctx.getSource(), null))
						.then(ClientCommands.literal("on").executes(ctx -> holidays(ctx.getSource(), true)))
						.then(ClientCommands.literal("off").executes(ctx -> holidays(ctx.getSource(), false))))));
	}

	/** Today's holiday as this player sees it: null for none, or if they turned the accessories off. */
	@Nullable
	public static Holiday current() {
		return Settings.holidays() ? holiday : null;
	}

	/** Whether the bosses dress up too (the server's holidayBosses). */
	public static boolean bosses() {
		return bosses;
	}

	/** For tests: as if the server had said so. */
	public static void set(@Nullable Holiday h, boolean withBosses) {
		holiday = h;
		bosses = withBosses;
	}

	private static int holidays(FabricClientCommandSource source, @Nullable Boolean on) {
		if (on != null) {
			Settings.setHolidays(on);
		}
		String today = holiday == null ? "There's no holiday on the server today." : "It's " + holiday.title + " on the server.";
		source.sendFeedback(Component.literal(Settings.holidays()
				? today + " On holidays Hell's monsters wear something for the day. Hide it with /hellcraft-client holidays off."
				: today + " You've hidden the holiday accessories. Show them again with /hellcraft-client holidays on."));
		return 1;
	}
}
