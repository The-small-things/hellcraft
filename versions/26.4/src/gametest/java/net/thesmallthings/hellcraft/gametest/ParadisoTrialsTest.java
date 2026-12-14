package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.thesmallthings.hellcraft.client.layer.TrialLights;
import net.thesmallthings.hellcraft.world.Paradiso;
import net.thesmallthings.hellcraft.world.ParadisoGeometry.Sphere;
import net.thesmallthings.hellcraft.world.ParadisoGeometry;
import net.thesmallthings.hellcraft.world.ParadisoTrials;

import java.util.Locale;
import java.util.Properties;

/**
 * Paradiso's trials made plain (3.7) and Paradiso mending itself, played by a survival player (screenshots trial_*):
 * <ul>
 *     <li>the Moon: the client is told the lights still to take (orbs with beams, the compass on the nearest, a line of
 *     progress);</li>
 *     <li>Venus: the pink ring the lights circle over, and a light caught by standing on it;</li>
 *     <li>Mars: stepping onto an arm of the cross calls the Angelic Guard, which strikes within a few seconds;</li>
 *     <li>mending: blocks built and broken in an empty sphere are put back once it has been empty long enough, not in the
 *     sphere the player is in; and a block put in a column of light burns away even with people there.</li>
 * </ul>
 */
public class ParadisoTrialsTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Properties properties = new Properties();
		properties.setProperty("view-distance", "8");
		properties.setProperty("simulation-distance", "4");
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(properties);
			 TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForChunksRender();
			server.runCommand("gamemode survival Player0");
			server.runCommand("effect give Player0 minecraft:saturation 600 1 true");
			moon(context, server, connection);
			venus(context, server, connection);
			mars(context, server, connection);
			mending(context, server);
		}
	}

	private static void moon(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("hellcraft player Player0 unlock spheres 0");
		server.runCommand("execute as Player0 run hellcraft goto sphere moon");
		context.waitTicks(40);
		connection.waitForChunksRender();
		context.waitTicks(30);
		String label = context.computeOnClient(client -> TrialLights.label(client.player.position()));
		double[] nearest = context.computeOnClient(client -> TrialLights.nearest(client.player.position(), client.level.getGameTime()));
		System.out.println("Trial on the Moon: \"" + label + "\", nearest light " + (nearest == null ? "none" : String.format(Locale.ROOT, "%.1f %.1f %.1f",
				nearest[0], nearest[1], nearest[2])));
		if (!label.contains("0 of 5 lights") || nearest == null) {
			throw new AssertionError("the Moon's trial isn't shown: \"" + label + "\", nearest " + nearest);
		}
		double[] c = ParadisoGeometry.centre(Sphere.MOON);
		int y = ParadisoGeometry.topY(Sphere.MOON);
		look(context, server, c[0] + 7, y + 1, c[1] + 6, c[0], y + 2, c[1]);
		context.takeScreenshot("trial_moon");
		// a light taken by walking into it
		server.runCommand(String.format(Locale.ROOT, "execute in hellcraft:paradiso run tp Player0 %.2f %.2f %.2f", nearest[0], nearest[1] - 1.0, nearest[2]));
		context.waitTicks(20);
		String after = context.computeOnClient(client -> TrialLights.label(client.player.position()));
		if (!after.contains("1 of 5 lights")) {
			throw new AssertionError("walking into a light didn't take it: \"" + after + "\"");
		}
	}

	private static void venus(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("hellcraft player Player0 unlock spheres 2");
		server.runCommand("execute as Player0 run hellcraft goto sphere venus");
		context.waitTicks(30);
		connection.waitForChunksRender();
		double[] c = ParadisoGeometry.centre(Sphere.VENUS);
		int y = ParadisoGeometry.topY(Sphere.VENUS);
		BlockPos ring = BlockPos.containing(c[0] + ParadisoGeometry.VENUS_RING, y, c[1]);
		String ringBlock = server.computeOnServer(s -> Paradiso.level(s).getBlockState(ring).getBlock().toString());
		System.out.println("Venus's ring at " + ring.toShortString() + ": " + ringBlock);
		// stand on the ring a little ahead of light 0 (the lights go round anticlockwise as seen from above, +angle)
		long time = server.computeOnServer(s -> Paradiso.level(s).getGameTime());
		double ahead = 2 * Math.PI * 140 / ParadisoGeometry.VENUS_PERIOD;
		double[] at = ParadisoGeometry.venusLight(0, time + 140);
		double[] from = ParadisoGeometry.venusLight(0, time + 60);
		look(context, server, at[0], y + 1, at[2], from[0], y + 1.5, from[2]);
		context.waitTicks(40);
		context.takeScreenshot("trial_venus");
		String label = "";
		for (int i = 0; i < 15 && !label.contains("1 of 4"); i++) {
			context.waitTicks(20);
			label = context.computeOnClient(client -> TrialLights.label(client.player.position()));
		}
		System.out.println("Venus after standing on the ring (" + String.format(Locale.ROOT, "%.2f", ahead) + " rad ahead): \"" + label + "\"");
		if (!label.contains("1 of 4")) {
			throw new AssertionError("standing on Venus's ring caught no light: \"" + label + "\" (ring block " + ringBlock + ")");
		}
		if (!ringBlock.contains("pink_glazed_terracotta")) {
			throw new AssertionError("Venus has no pink ring: " + ringBlock);
		}
	}

	private static void mars(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("hellcraft player Player0 unlock spheres 4");
		server.runCommand("execute as Player0 run hellcraft goto sphere mars");
		context.waitTicks(30);
		connection.waitForChunksRender();
		BlockPos heart = ParadisoTrials.marsHeart();
		String before = server.computeOnServer(s -> ParadisoTrials.marsStatus(Paradiso.level(s)));
		if (!before.contains("no bout")) {
			throw new AssertionError("Mars's bout started before anyone stepped on the cross: " + before);
		}
		// onto an arm of the cross, nowhere near its heart
		server.runCommand(String.format(Locale.ROOT, "execute in hellcraft:paradiso run tp Player0 %.1f %d %.1f facing %.1f %d %.1f",
				heart.getX() + 9.5, heart.getY(), heart.getZ() + 0.5, heart.getX() + 0.5, heart.getY() + 3, heart.getZ() + 0.5));
		server.runCommand("effect give Player0 minecraft:regeneration 60 2 true");
		context.waitTicks(10);
		String status = server.computeOnServer(s -> ParadisoTrials.marsStatus(Paradiso.level(s)));
		System.out.println("Mars on the cross's arm: " + status);
		if (!status.contains("wave 1")) {
			throw new AssertionError("stepping onto the cross didn't call the Angelic Guard: " + status);
		}
		long start = server.computeOnServer(s -> Paradiso.level(s).getGameTime());
		context.takeScreenshot("trial_mars");
		long struck = -1;
		for (int i = 0; i < 40 && struck < 0; i++) {
			context.waitTicks(5);
			struck = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayerByName("Player0");
				return p.getLastHurtByMob() instanceof net.thesmallthings.hellcraft.entity.npc.Angel ? Paradiso.level(s).getGameTime() : -1L;
			});
		}
		System.out.println("Mars: the Guard struck " + (struck < 0 ? "never" : (struck - start) + " ticks after it was called"));
		if (struck < 0 || struck - start > 120) {
			throw new AssertionError("the Angelic Guard didn't strike within six seconds");
		}
		server.runCommand("execute in hellcraft:paradiso run kill @e[type=hellcraft:angel,tag=hellcraft_mars_trial]");
		context.waitTicks(40);
	}

	/** Paradiso mends an empty sphere (the Moon) but not the one the player is in (Mars), and keeps the columns clear. */
	private static void mending(ClientGameTestContext context, TestDedicatedServerContext server) {
		double[] mc = ParadisoGeometry.centre(Sphere.MOON);
		int moonTop = ParadisoGeometry.topY(Sphere.MOON);
		BlockPos moonGround = BlockPos.containing(mc[0] + 2, moonTop, mc[1] - 3);
		BlockPos moonBuilt = moonGround.above(6);
		double[] rc = ParadisoGeometry.centre(Sphere.MARS);
		int marsTop = ParadisoGeometry.topY(Sphere.MARS);
		BlockPos marsGround = BlockPos.containing(rc[0] - 5, marsTop, rc[1] + 6);
		double[] d = ParadisoGeometry.departure(Sphere.MARS);
		BlockPos inColumn = BlockPos.containing(d[0], marsTop + 3, d[1]);
		server.runCommand(String.format(Locale.ROOT, "execute in hellcraft:paradiso run tp Player0 %.1f %d %.1f", d[0] + 4, marsTop + 1, d[1] + 4));
		context.waitTicks(20);
		server.runCommand("hellcraft config paradisoRestoreMinutes 0");
		server.runOnServer(s -> {
			var level = Paradiso.level(s);
			level.getChunk(moonGround);
			level.setBlock(moonGround, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(moonBuilt, Blocks.NETHERRACK.defaultBlockState(), 3);
			level.setBlock(marsGround, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(inColumn, Blocks.OBSIDIAN.defaultBlockState(), 3);
		});
		String waiting = server.computeOnServer(net.thesmallthings.hellcraft.world.ParadisoRestore::status);
		System.out.println(waiting);
		if (!waiting.contains("I. The Moon") || !waiting.contains("V. Mars")) {
			throw new AssertionError("the changes weren't marked: " + waiting);
		}
		context.waitTicks(100);
		String result = server.computeOnServer(s -> {
			var level = Paradiso.level(s);
			return level.getBlockState(moonGround).getBlock() + " " + level.getBlockState(moonBuilt).getBlock() + " "
					+ level.getBlockState(marsGround).getBlock() + " " + level.getBlockState(inColumn).getBlock();
		});
		System.out.println("Paradiso mending: moon ground, moon built, mars ground, in mars's column: " + result);
		String[] parts = result.split(" ");
		if (parts[0].contains("air") || !parts[1].contains("air")) {
			throw new AssertionError("the empty Moon wasn't put back: " + result);
		}
		if (!parts[2].contains("air")) {
			throw new AssertionError("Mars was put back while the player was in it: " + result);
		}
		if (!parts[3].contains("air")) {
			throw new AssertionError("the block in Mars's column of light is still there: " + result);
		}
		server.runCommand("hellcraft config paradisoRestoreMinutes 10");
		String now = server.computeOnServer(s -> net.thesmallthings.hellcraft.world.ParadisoRestore.restoreNow(Paradiso.level(s), Sphere.MARS));
		System.out.println(now);
		String self = server.computeOnServer(net.thesmallthings.hellcraft.world.ParadisoRestore::selfTest);
		System.out.println(self);
		if (!self.contains("OK")) {
			throw new AssertionError(self);
		}
	}

	private static void look(ClientGameTestContext context, TestDedicatedServerContext server, double x, double y, double z, double lx, double ly, double lz) {
		server.runCommand(String.format(Locale.ROOT, "execute in hellcraft:paradiso run tp Player0 %.2f %.2f %.2f facing %.2f %.2f %.2f", x, y, z, lx, ly, lz));
		context.waitTicks(20);
	}
}
