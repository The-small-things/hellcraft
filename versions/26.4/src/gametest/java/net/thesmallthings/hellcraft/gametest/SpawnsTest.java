package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.entity.Ferry;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.monster.Harpy;
import net.thesmallthings.hellcraft.entity.monster.Heretic;
import net.thesmallthings.hellcraft.world.Ferries;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Zone;

import java.util.Locale;
import java.util.Properties;

/**
 * The 3.7 beta's playtest bugs, on a dedicated server in an Inferno world: Phlegyas's ferry from his landing must set its
 * rider down on the ground inside the Walls of Dis (it once set them 200 blocks off, in unloaded ground, at the bottom of
 * the world: spawns_ferry_*); heretics must come out in Heresy and harpies roost over the Wood of the Suicides on their own
 * (spawns_heretic, spawns_harpy), and a walk through the Wood's thorns must not slow a soul down.
 */
public class SpawnsTest implements FabricClientGameTest {
	/** Off the roads (0, 90, 180, 270) and the lairs (45 and round): where the soul stands in each circle. */
	private static final double ANGLE = Math.toRadians(20);

	@Override
	public void runTest(ClientGameTestContext context) {
		Properties properties = new Properties();
		properties.setProperty("view-distance", "6");
		properties.setProperty("simulation-distance", "4");
		properties.setProperty("difficulty", "normal");
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(properties);
			 TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForChunksRender();
			ferry(context, server, connection);
			heretics(context, server, connection);
			harpiesAndThorns(context, server, connection);
		}
	}

	private static void ferry(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		Vec3 land = Ferries.landingLand(0);
		int lx = net.thesmallthings.hellcraft.world.Fen.landing(0)[0];
		int lz = net.thesmallthings.hellcraft.world.Fen.landing(0)[1];
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", lx - 40, lz - 40, lx + 40, lz + 40));
		// creative, so Phlegyas sleeps on through it (he wakes for a soul in survival on his landing)
		server.runCommand("gamemode creative Player0");
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d 90 %d", lx, lz));
		context.waitTicks(20);
		connection.waitForChunksRender();
		// the dock's chunk may still be loading on a slow machine: a ferry put there is lost, so call it until it stays
		for (int tries = 0; tries < 10; tries++) {
			boolean there = server.computeOnServer(s -> {
				if (s.overworld().getEntities(HellEntities.FERRY, f -> true).isEmpty()) {
					Ferries.dockAtLanding(s.overworld(), 0);
				}
				return !s.overworld().getEntities(HellEntities.FERRY, f -> true).isEmpty();
			});
			context.waitTicks(20);
			if (there && server.computeOnServer(s -> !s.overworld().getEntities(HellEntities.FERRY, f -> true).isEmpty())) {
				break;
			}
		}
		boolean boarded = server.computeOnServer(s -> {
			Ferry ferry = s.overworld().getEntities(HellEntities.FERRY, f -> true).getFirst();
			ServerPlayer player = s.getPlayerList().getPlayerByName("Player0");
			player.teleportTo(ferry.getX(), ferry.getY() + 1, ferry.getZ());
			return ferry.interact(player, InteractionHand.MAIN_HAND, ferry.position()).consumesAction();
		});
		if (!boarded) {
			throw new AssertionError("could not board the ferry at Phlegyas's landing");
		}
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(200);
		connection.waitForChunksRender();
		context.takeScreenshot("spawns_ferry_ride");
		context.waitFor(client -> !client.player.isPassenger(), 2400);
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		context.waitTicks(60);
		connection.waitForChunksRender();
		context.waitTicks(20);
		String where = server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayerByName("Player0");
			int ground = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ());
			return String.format(Locale.ROOT, "%.1f %.1f %.1f ground %d, %s", p.getX(), p.getY(), p.getZ(), ground,
					InfernoGeometry.zoneAt(p.getX(), p.getZ()));
		});
		System.out.println("SPAWNSTEST ferry set down at " + where + " (meant " + land + ")");
		double[] at = server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayerByName("Player0");
			int ground = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ());
			return new double[]{p.getX(), p.getY(), p.getZ(), ground, s.overworld().getMinY(), InfernoGeometry.baseHeight(p.getX(), p.getZ())};
		});
		context.takeScreenshot("spawns_ferry_arrived");
		// on open ground near where it was meant (within the 24 blocks it may look round), not under the world or on a roof
		if (Math.hypot(at[0] - land.x, at[2] - land.z) > 26 || at[1] < at[3] - 1.5 || at[1] < at[4] + 20 || at[1] > at[5] + 4) {
			throw new AssertionError("the ferry set its rider down at " + where + ", not on the ground at " + land);
		}
		server.runCommand("effect clear Player0");
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d %d %d", lx - 40, lz - 40, lx + 40, lz + 40));
	}

	/** Stands a soul in a circle and waits until one of those monsters is within 48 blocks of it (up to a minute and a half). */
	private static <T extends net.minecraft.world.entity.Entity> void await(ClientGameTestContext context, TestDedicatedServerContext server,
			TestDedicatedServerConnection connection, Zone zone, Class<T> kind, String shot, java.util.function.Predicate<T> test) {
		double r = (InfernoGeometry.outerRadius(zone) + inner(zone)) / 2;
		int x = (int) Math.round(Math.cos(ANGLE) * r);
		int z = (int) Math.round(Math.sin(ANGLE) * r);
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d", x, z));
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
		server.runCommand("gamemode survival Player0");
		server.runCommand("effect give Player0 minecraft:resistance 300 4 true");
		server.runCommand("effect give Player0 minecraft:regeneration 300 4 true");
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d 0 10", x, ground + 1, z));
		context.waitTicks(10);
		connection.waitForChunksRender();
		int waited = 0;
		while (waited < 1800) {
			context.waitTicks(100);
			waited += 100;
			boolean found = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayerByName("Player0");
				return !s.overworld().getEntitiesOfClass(kind, p.getBoundingBox().inflate(48), test).isEmpty();
			});
			if (found) {
				break;
			}
		}
		String seen = server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayerByName("Player0");
			StringBuilder out = new StringBuilder();
			for (T e : s.overworld().getEntitiesOfClass(kind, p.getBoundingBox().inflate(48), test)) {
				out.append(String.format(Locale.ROOT, " %.0f,%.0f,%.0f", e.getX(), e.getY(), e.getZ()));
			}
			return out.toString();
		});
		System.out.println("SPAWNSTEST " + kind.getSimpleName() + " in " + zone + " after " + waited + " ticks:" + seen);
		if (seen.isEmpty()) {
			throw new AssertionError("no " + kind.getSimpleName() + " came out in " + zone + " in " + waited / 20 + " s");
		}
		// look at the first one
		server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayerByName("Player0");
			T e = s.overworld().getEntitiesOfClass(kind, p.getBoundingBox().inflate(48), test).getFirst();
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, e.position().add(0, 1, 0));
			return null;
		});
		context.waitTicks(10);
		context.takeScreenshot(shot);
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d", x, z));
	}

	private static void heretics(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		await(context, server, connection, Zone.HERESY, Heretic.class, "spawns_heretic", h -> true);
	}

	private static void harpiesAndThorns(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		// sneaking, so the trees stay quiet: only the roosting harpies may come
		context.runOnClient(client -> client.options.keyShift.setDown(true));
		await(context, server, connection, Zone.WOOD_OF_SUICIDES, Harpy.class, "spawns_harpy", Harpy::roosting);
		context.runOnClient(client -> client.options.keyShift.setDown(false));
		// thorns: a walk along a strip of them is as quick as a walk along bare stone (no stuck-in-block slowdown)
		server.runCommand("gamemode creative Player0");
		BlockPos at = server.computeOnServer(s -> s.getPlayerList().getPlayerByName("Player0").blockPosition().above(30));
		int x = at.getX();
		int y = at.getY();
		int z = at.getZ();
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", x - 1, y - 1, z - 14, x + 1, y - 1, z + 14));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x - 1, y, z - 14, x + 1, y + 3, z + 14));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d hellcraft:thorns", x - 1, y, z + 1, x + 1, y, z + 14));
		double bare = walk(context, server, x, y, z, 180);
		double thorny = walk(context, server, x, y, z, 0);
		System.out.println("SPAWNSTEST walked " + bare + " blocks on stone and " + thorny + " through thorns in 12 ticks");
		if (thorny < bare * 0.9) {
			throw new AssertionError("thorns still slow a walker: " + thorny + " blocks against " + bare + " on stone");
		}
	}

	/** How far the player walks in 12 ticks from (x, y, z), facing yaw (0 = south, +z). */
	private static double walk(ClientGameTestContext context, TestDedicatedServerContext server, int x, int y, int z, float yaw) {
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d.5 %d %d.5 %.0f 0", x, y, z, yaw));
		context.waitTicks(10);
		Vec3 before = context.computeOnClient(client -> client.player.position());
		context.runOnClient(client -> client.options.keyUp.setDown(true));
		context.waitTicks(12);
		context.runOnClient(client -> client.options.keyUp.setDown(false));
		Vec3 after = context.computeOnClient(client -> client.player.position());
		return Math.hypot(after.x - before.x, after.z - before.z);
	}

	private static double inner(Zone zone) {
		double outer = InfernoGeometry.outerRadius(zone);
		double inner = 0;
		for (Zone other : Zone.values()) {
			try {
				double o = InfernoGeometry.outerRadius(other);
				if (o < outer && o > inner) {
					inner = o;
				}
			} catch (IllegalArgumentException e) {
				// not a band
			}
		}
		return inner;
	}
}
