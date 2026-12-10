package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.thesmallthings.hellcraft.client.holiday.ClientHoliday;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.holiday.Holiday;

import java.util.List;
import java.util.Locale;

/**
 * Holiday accessories (holiday/Holidays, client holiday/HolidayLayer): a row of Hell's monsters, still, facing the camera,
 * filmed in every holiday's accessories (holiday_<id>), then Minos in two of them (holiday_minos_<id>); and with no holiday,
 * and with holidayAccessories off, nobody wears anything (holiday_none). /hellcraft holiday pins each one, the way an operator
 * tests them.
 */
public class HolidayTest implements FabricClientGameTest {
	private static final List<String> ROW = List.of("glutton", "wrathful", "heretic", "thief", "malebranche", "malacoda", "hoarder", "centaur",
			"damned", "shade");
	private static final double GAP = 2.0;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("gamemode spectator Player0");
			world.getServer().runCommand("execute at Player0 run tp Player0 ~ ~ ~ 0 0");
			context.runOnClient(client -> {
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			for (int i = 0; i < ROW.size(); i++) {
				double x = (i - (ROW.size() - 1) / 2.0) * GAP;
				world.getServer().runCommand(String.format(Locale.ROOT,
						"execute at Player0 run summon hellcraft:%s ~%.1f ~ ~7 {NoAI:1b,Invulnerable:1b,Rotation:[180f,0f],Silent:1b,Tags:[\"holiday\"]}",
						ROW.get(i), x));
			}
			context.waitTicks(20);
			// a little above, looking down the row from in front
			world.getServer().runCommand("execute at Player0 run tp Player0 ~ ~1.6 ~-2 0 8");
			context.waitTicks(20);
			for (Holiday h : Holiday.values()) {
				pin(context, world, h);
				context.takeScreenshot("holiday_" + h.id());
			}
			world.getServer().runCommand("hellcraft holiday none");
			context.waitFor(client -> ClientHoliday.current() == null, 100);
			context.waitTicks(5);
			context.takeScreenshot("holiday_none");
			// turned off in the config: even a pinned holiday dresses nobody
			world.getServer().runCommand("hellcraft config holidayAccessories false");
			world.getServer().runCommand("hellcraft holiday christmas");
			context.waitTicks(20);
			if (context.computeOnClient(client -> ClientHoliday.current()) != null) {
				throw new AssertionError("holidayAccessories is off, but the client still dresses the monsters up");
			}
			world.getServer().runCommand("hellcraft config holidayAccessories true");
			// gathered first: discarding while the level walks its entities can throw
			world.getServer().runOnServer(server -> {
				java.util.List<net.minecraft.world.entity.Entity> dressed = new java.util.ArrayList<>();
				server.overworld().getAllEntities().forEach(e -> {
					if (e.entityTags().contains("holiday")) {
						dressed.add(e);
					}
				});
				dressed.forEach(net.minecraft.world.entity.Entity::discard);
			});

			// a guardian dresses up too (holidayBosses)
			world.getServer().runCommand("execute at Player0 run summon hellcraft:minos ~ ~-1.6 ~16 {Rotation:[180f,0f],Silent:1b}");
			world.getConnection().waitForClientboundEntityUpdates(HellEntities.MINOS);
			world.getServer().runCommand("execute at Player0 run tp Player0 ~ ~4 ~ 0 5");
			context.waitTicks(40);
			for (Holiday h : List.of(Holiday.CHRISTMAS, Holiday.HALLOWEEN)) {
				pin(context, world, h);
				context.takeScreenshot("holiday_minos_" + h.id());
			}
			world.getServer().runCommand("hellcraft holiday auto");
		}
	}

	private static void pin(ClientGameTestContext context, TestSingleplayerContext world, Holiday h) {
		world.getServer().runCommand("hellcraft holiday " + h.id());
		context.waitFor(client -> ClientHoliday.current() == h, 100);
		context.waitTicks(10);
	}
}
