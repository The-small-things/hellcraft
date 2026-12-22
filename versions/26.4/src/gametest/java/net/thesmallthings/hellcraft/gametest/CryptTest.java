package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.OldRooms;
import net.thesmallthings.hellcraft.world.feature.BloodCryptFeature;

import java.util.Locale;
import java.util.Properties;
import java.util.function.Predicate;

/**
 * The Blood Crypts, on a dedicated server in an Inferno world: everything in one stands on something and its skulls look
 * into their room (crypt_new_*); one built on its side, as they all were before 3.7.1, is set right as its ground loads
 * again (crypt_old_* before, crypt_mended_* after); and so is a mess table with a candle hanging over its pressure plate.
 */
public class CryptTest implements FabricClientGameTest {
	/** Where the camera stands and looks, from the middle of the hall's floor: the hall twice, then each of the four rooms. */
	private static final double[][] VIEWS = {{5, 3.5, 4.5, -3, 0.5, -3}, {-5, 2.5, 2, 4, 1.5, -1}, {14.5, 2.5, 0.5, 20, 2, 0.5},
			{0.5, 2.5, 14.5, 0.5, 2, 20}, {-13.5, 2.5, 0.5, -20, 2, 0.5}, {0.5, 2.5, -13.5, 0.5, 2, -20}};

	@Override
	public void runTest(ClientGameTestContext context) {
		Properties properties = new Properties();
		properties.setProperty("view-distance", "5");
		properties.setProperty("simulation-distance", "4");
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(properties);
			 TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForChunksRender();
			server.runCommand("gamemode spectator Player0");
			server.runCommand("effect give Player0 minecraft:night_vision infinite 0 true");
			context.runOnClient(client -> client.gui.hud.toggle());
			crypts(context, server, connection);
			messTable(server);
			context.runOnClient(client -> client.gui.hud.toggle());
		}
	}

	private static void crypts(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		// in the middle of a chunk, as the world's own are
		BlockPos at = new BlockPos((5638 & ~15) + 8, 60, (2052 & ~15) + 8);
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d", at.getX(), at.getY() + 3, at.getZ()));
		context.waitTicks(20);
		connection.waitForChunksRender();
		server.computeOnServer(s -> BloodCryptFeature.build(s.overworld(), RandomSource.create(42L), at));
		check(server, at, "a new crypt");
		film(context, server, connection, at, "crypt_new");
		server.computeOnServer(s -> {
			layOnItsSide(s.overworld(), at);
			return true;
		});
		film(context, server, connection, at, "crypt_old");
		String wrong = server.computeOnServer(s -> BloodCryptFeature.outOfPlace(s.overworld(), at));
		if (wrong.contains("loose=0") || wrong.contains("astray=0")) {
			throw new AssertionError("a crypt built on its side looks right: " + wrong);
		}
		// as if its ground had just loaded (a chunk out of reach can take minutes to unload, so leaving and coming back is no test)
		server.computeOnServer(s -> {
			ServerChunkEvents.CHUNK_LOAD.invoker().onChunkLoad(s.overworld(), s.overworld().getChunkAt(at), false);
			return true;
		});
		until(context, server, s -> !BloodCryptFeature.onItsSide(s.overworld(), at),
				"the crypt wasn't set right as its ground loaded");
		check(server, at, "a mended crypt");
		film(context, server, connection, at, "crypt_mended");
	}

	private static void until(ClientGameTestContext context, TestDedicatedServerContext server, Predicate<MinecraftServer> done, String otherwise) {
		for (int waited = 0; waited < 200; waited += 20) {
			if (server.computeOnServer(done::test)) {
				return;
			}
			context.waitTicks(20);
		}
		throw new AssertionError(otherwise);
	}

	private static void check(TestDedicatedServerContext server, BlockPos at, String what) {
		String found = server.computeOnServer(s -> BloodCryptFeature.outOfPlace(s.overworld(), at) + " side=" + BloodCryptFeature.onItsSide(s.overworld(), at));
		System.out.println("CRYPTTEST " + what + ": " + found);
		if (!found.equals("loose=0 astray=0 side=false")) {
			throw new AssertionError(what + " has things out of place: " + found);
		}
		// the floor is whole, and a player can stand anywhere on it but the altar and the pillars
		boolean whole = server.computeOnServer(s -> {
			for (int x = -5; x <= 5; x++) {
				for (int z = -5; z <= 5; z++) {
					boolean pillar = Math.abs(x) == 3 && Math.abs(z) == 3;
					if (!s.overworld().getBlockState(at.offset(x, 0, z)).isSolidRender() || !s.overworld().getBlockState(at.offset(x, 7, z)).isSolidRender()
							|| !pillar && s.overworld().getBlockState(at.offset(x, 2, z)).isSolidRender()) {
						return false;
					}
				}
			}
			return true;
		});
		if (!whole) {
			throw new AssertionError(what + "'s hall isn't whole");
		}
	}

	/** Makes a crypt what it was before 3.7.1: its hall's height and depth the wrong way round, every skull facing north. */
	private static void layOnItsSide(ServerLevel level, BlockPos at) {
		BlockState wall = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
		for (int x = -6; x <= 6; x++) {
			for (int z = -6; z <= 6; z++) {
				for (int y = 0; y <= 7; y++) {
					BlockPos pos = at.offset(x, y, z);
					boolean mouth = Math.max(Math.abs(x), Math.abs(z)) == 6 && Math.min(Math.abs(x), Math.abs(z)) <= 2 && y <= 5;
					BlockState is = level.getBlockState(pos);
					if (mouth || is.is(Blocks.CRYING_OBSIDIAN) || is.is(Blocks.RESPAWN_ANCHOR) || is.is(Blocks.BONE_BLOCK) || is.is(Blocks.CANDLE)
							|| is.is(Blocks.IRON_CHAIN) || is.is(Blocks.SOUL_LANTERN)) {
						continue;
					}
					int edge = Math.max(Math.abs(x), y);
					boolean stone = z == 0 || edge == 6 || edge == 5 && z == 6;
					level.setBlock(pos, stone ? wall : Blocks.AIR.defaultBlockState(), 2 | 16);
				}
			}
		}
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-21, 1, -21), at.offset(21, 5, 21))) {
			if (level.getBlockState(pos).is(Blocks.SKELETON_SKULL)) {
				level.setBlock(pos, Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, 0), 2 | 16);
			}
		}
	}

	private static void messTable(TestDedicatedServerContext server) {
		BlockPos leg = new BlockPos((int) InfernoGeometry.GATE_WALL_RADIUS, 250, 40);
		String table = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			level.getChunkAt(leg);
			level.setBlock(leg, Blocks.DARK_OAK_FENCE.defaultBlockState(), 2);
			level.setBlock(leg.above(), Blocks.DARK_OAK_PRESSURE_PLATE.defaultBlockState(), 2);
			level.setBlock(leg.above(2), Blocks.CANDLE.defaultBlockState(), 2);
			OldRooms.scan(level.getChunkAt(leg));
			OldRooms.mend(level);
			return level.getBlockState(leg) + " " + level.getBlockState(leg.above()) + " " + level.getBlockState(leg.above(2));
		});
		System.out.println("CRYPTTEST mess table: " + table);
		if (!table.contains("dark_oak_slab") || !table.contains("type=top") || !table.contains("candle") || !table.endsWith("Block{minecraft:air}")) {
			throw new AssertionError("the candle over the mess table's plate wasn't set down: " + table);
		}
	}

	private static void film(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, BlockPos at,
			String name) {
		for (int i = 0; i < VIEWS.length; i++) {
			double[] v = VIEWS[i];
			server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %.1f %.1f facing %.1f %.1f %.1f", at.getX() + v[0], at.getY() + v[1] - 0.6,
					at.getZ() + v[2], at.getX() + v[3], at.getY() + v[4], at.getZ() + v[5]));
			context.waitTicks(15);
			connection.waitForChunksRender();
			context.waitTicks(5);
			context.takeScreenshot(name + "_" + i);
		}
	}
}
