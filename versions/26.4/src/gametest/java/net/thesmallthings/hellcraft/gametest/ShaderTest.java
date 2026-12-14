package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.thesmallthings.hellcraft.client.compat.Shaders;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Zone;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/**
 * Hellcraft under a shader pack (opt-in: Iris and Sodium given with HELLCRAFT_EXTRA_MODS, a pack's zip with
 * HELLCRAFT_SHADERPACK; does nothing otherwise, so CI skips it). In the Inferno at its eternal dusk, on a slab of rock in
 * Limbo with Hellcraft's blocks on it (thorns, glowing slag, a brimstone vent, a lit brazier, Blood Ore, Vulcan's Anvil,
 * the Judgement Bell) and a boss's danger marks: filmed without the pack (shader_off_*), then with it (shader_on_*).
 */
public class ShaderTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		String pack = System.getenv("HELLCRAFT_SHADERPACK");
		if (pack == null || pack.isBlank() || !FabricLoader.getInstance().isModLoaded("iris")) {
			return;
		}
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(MapTest::inferno).create()) {
			world.getConnection().waitForChunksRender();
			// Greed (Limbo would be grey, Lust windy)
			double mid = (InfernoGeometry.outerRadius(Zone.GREED) + InfernoGeometry.outerRadius(Zone.STYX)) / 2;
			int x = 40;
			int z = (int) Math.round(mid);
			int y = 230;
			run(world, "gamemode creative Player0");
			run(world, String.format(Locale.ROOT, "tp Player0 %d %d %d 0 25", x, y + 1, z));
			context.waitTicks(40);
			world.getConnection().waitForChunksRender();
			run(world, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:blackstone", x - 7, y - 1, z - 2, x + 7, y - 1, z + 12));
			String[][] blocks = {
					{"-4", "4", "hellcraft:thorns"}, {"-3", "4", "hellcraft:thorns"}, {"-4", "5", "hellcraft:thorns"},
					{"-1", "5", "hellcraft:vigil_brazier[lit=true]"}, {"1", "5", "hellcraft:brimstone_vent"},
					{"3", "4", "hellcraft:vulcan_anvil"}, {"4", "6", "hellcraft:judgement_bell"},
			};
			for (String[] b : blocks) {
				run(world, String.format(Locale.ROOT, "setblock %d %d %d %s", x + Integer.parseInt(b[0]), y, z + Integer.parseInt(b[1]), b[2]));
			}
			run(world, String.format(Locale.ROOT, "fill %d %d %d %d %d %d hellcraft:slag_crust[stage=3]", x - 2, y - 1, z + 8, x + 2, y - 1, z + 10));
			run(world, String.format(Locale.ROOT, "fill %d %d %d %d %d %d hellcraft:blood_ore", x + 4, y - 1, z + 8, x + 6, y - 1, z + 10));
			run(world, String.format(Locale.ROOT, "tp Player0 %d %d %d 0 25", x, y, z));
			context.runOnClient(client -> {
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			context.waitTicks(40);
			world.getConnection().waitForChunksRender();
			context.takeScreenshot("shader_off_blocks");
			run(world, "execute as Player0 at @s run hellcraft debug danger");
			context.waitTicks(25);
			context.takeScreenshot("shader_off_marks");
			context.waitTicks(40);

			context.runOnClient(client -> enable(client.gameDirectory.toPath(), Path.of(pack)));
			context.waitTicks(60);
			if (!context.computeOnClient(client -> Shaders.active())) {
				throw new AssertionError("Iris reports no shader pack in use after loading " + pack);
			}
			world.getConnection().waitForChunksRender();
			context.waitTicks(40);
			context.takeScreenshot("shader_on_blocks");
			run(world, "execute as Player0 at @s run hellcraft debug danger");
			context.waitTicks(25);
			context.takeScreenshot("shader_on_marks");
			context.waitTicks(40);
			run(world, String.format(Locale.ROOT, "tp Player0 %d %d %d 180 10", x, y + 3, z + 14));
			context.waitTicks(40);
			context.takeScreenshot("shader_on_back");
			// Hell's dusk and the inscriptions against the sky (util/Inscriptions): the words must read light on the bright sky
			// (they came out black under some packs). The left one is carved the way the mod does; the right one is the old style
			// (no panel, a shadow), for comparison.
			int iy = y + 1;
			world.getServer().runOnServer(server -> net.thesmallthings.hellcraft.util.Inscriptions.carve(server.overworld(),
					new net.minecraft.core.BlockPos(x - 2, iy, z + 6), java.util.List.of(net.minecraft.network.chat.Component.literal("VIRGIL'S REST"),
							net.minecraft.network.chat.Component.literal("Rest here; the altar heals you"))));
			run(world, String.format(Locale.ROOT, "summon minecraft:text_display %d %.1f %d {billboard:\"vertical\",background:0,shadow:1b,"
					+ "brightness:{sky:15,block:15},line_width:240,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
					+ "translation:[0f,0f,0f],scale:[1.25f,1.25f,1.25f]},text:{text:\"OLD STYLE\",color:\"#FF5040\",extra:[{text:\"\\nno panel, shadow\","
					+ "color:\"#E8DCC8\"}]}}", x + 2, iy + 1.9 + 0.0, z + 6));
			run(world, String.format(Locale.ROOT, "tp Player0 %d %d %d 0 -25", x, y, z + 1));
			context.waitTicks(60);
			context.takeScreenshot("shader_on_sky");
			run(world, String.format(Locale.ROOT, "tp Player0 %d %d %d 0 -5", x, y + 2, z - 30));
			context.waitTicks(60);
			context.takeScreenshot("shader_on_dusk");
		}
	}

	private static void run(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	/** Puts the pack in shaderpacks/, names it in Iris's config and reloads Iris (all through reflection). */
	private static void enable(Path gameDir, Path pack) {
		try {
			Path packs = gameDir.resolve("shaderpacks");
			Files.createDirectories(packs);
			Files.copy(pack, packs.resolve(pack.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
			Object config = iris.getMethod("getIrisConfig").invoke(null);
			Class<?> type = config.getClass();
			type.getMethod("setShaderPackName", String.class).invoke(config, pack.getFileName().toString());
			type.getMethod("setShadersEnabled", boolean.class).invoke(config, true);
			type.getMethod("save").invoke(config);
			Method reload = iris.getMethod("reload");
			reload.invoke(null);
		} catch (Exception e) {
			throw new AssertionError("couldn't turn the shader pack on", e);
		}
	}
}
