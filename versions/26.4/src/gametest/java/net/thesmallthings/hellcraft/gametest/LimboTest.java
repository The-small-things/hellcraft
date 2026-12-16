package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.resources.Identifier;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.NobleCastle;
import net.thesmallthings.hellcraft.world.Zone;

import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Limbo without colour (client/layer/LimboGrey): out on the grey meadow (screenshot limbo_grey, which must have the
 * deepest grey effect on) and on the Noble Castle's green, where the colour comes back (limbo_castle).
 */
public class LimboTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Properties properties = new Properties();
		properties.setProperty("view-distance", "6");
		properties.setProperty("simulation-distance", "4");
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(properties);
			 TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForChunksRender();
			server.runCommand("gamemode spectator Player0");
			double mid = (InfernoGeometry.outerRadius(Zone.LIMBO) + InfernoGeometry.outerRadius(Zone.LUST)) / 2;
			// an eighth of the way round from the castles (one stands on every road), out on the downs
			double diag = mid / Math.sqrt(2);
			server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %d %.1f 180 12", diag, 150, diag));
			context.waitTicks(20);
			connection.waitForChunksRender();
			context.waitTicks(20);
			List<Identifier> effects = context.computeOnClient(client -> List.copyOf(client.gameRenderer.getRequestedPostEffects()));
			if (!effects.contains(Identifier.fromNamespaceAndPath("hellcraft", "limbo_5"))) {
				throw new AssertionError("Limbo's grey is not on in the middle of Limbo: " + effects);
			}
			context.takeScreenshot("limbo_grey");
			// Limbo's soundscape (layer/Soundscape), and every circle's sounds known to the sound manager
			String scape = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.layer.Soundscape.where(client));
			if (!"limbo".equals(scape)) {
				throw new AssertionError("the soundscape in Limbo is " + scape);
			}
			List<String> missing = context.computeOnClient(client -> {
				java.util.Collection<Identifier> known = client.getSoundManager().getAvailableSounds();
				List<String> out = new java.util.ArrayList<>();
				for (String k : List.of("vestibule", "limbo", "lust", "gluttony", "greed", "styx", "heresy", "phlegethon", "suicides", "sands",
						"malebolge", "pitch", "giants", "cocytus", "judecca", "forge", "paradiso")) {
					if (!known.contains(Identifier.fromNamespaceAndPath("hellcraft", "ambient." + k + ".detail"))) {
						out.add(k + ".detail");
					}
				}
				for (String k : net.thesmallthings.hellcraft.client.layer.Soundscape.BEDS) {
					if (!known.contains(Identifier.fromNamespaceAndPath("hellcraft", "ambient." + k + ".bed"))) {
						out.add(k + ".bed");
					}
				}
				return out;
			});
			if (!missing.isEmpty()) {
				throw new AssertionError("circle sounds missing from sounds.json: " + missing);
			}
			server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d 90 15", NobleCastle.X + 30, 150, NobleCastle.Z));
			context.waitTicks(20);
			connection.waitForChunksRender();
			context.waitTicks(20);
			context.takeScreenshot("limbo_castle");
		}
	}
}
