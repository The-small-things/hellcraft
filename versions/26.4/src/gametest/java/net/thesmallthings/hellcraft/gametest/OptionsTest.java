package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.client.settings.HellcraftSettingsScreen;
import net.thesmallthings.hellcraft.client.settings.SoundSettingsScreen;
import net.thesmallthings.hellcraft.client.world.InfernoOptionsScreen;
import net.thesmallthings.hellcraft.net.WindSync;
import net.thesmallthings.hellcraft.sound.SoundGroup;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.WorldOptions;

import java.util.Locale;

/**
 * The Inferno world type's Customize screen (client world/InfernoOptionsScreen, screenshots {@code world_options_*}): it opens
 * from the create-world screen, its choices reach the world being created, a world made with them uses them (roads on,
 * classic ground, no ruined altars, the classic wind) and still does once saved and opened again. Then Hellcraft's settings
 * screen (client settings/HellcraftSettingsScreen, {@code settings_screen}) and a setting changed on it.
 */
public class OptionsTest implements FabricClientGameTest {
	private static final WorldOptions CHOSEN = new WorldOptions(true, WorldOptions.Ground.CLASSIC, false, WorldOptions.Wind.CLASSIC, 2.25,
			false, false, false);

	@Override
	public void runTest(ClientGameTestContext context) {
		customizeScreen(context);
		world(context);
		settingsScreen(context);
	}

	private static void customizeScreen(ClientGameTestContext context) {
		context.runOnClient(mc -> CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen())));
		context.waitForScreen(CreateWorldScreen.class);
		context.runOnClient(mc -> {
			CreateWorldScreen screen = (CreateWorldScreen) mc.gui.screen();
			MapTest.inferno(screen.getUiState());
			PresetEditor editor = screen.getUiState().getPresetEditor();
			if (editor == null) {
				throw new AssertionError("The Inferno world type has no Customize screen");
			}
			mc.gui.setScreen(editor.createEditScreen(screen, screen.getUiState().getSettings()));
		});
		context.waitForScreen(InfernoOptionsScreen.class);
		context.waitTicks(5);
		context.takeScreenshot("world_options_screen");
		// a click on the slider's middle: 2.25x, a size with no name
		context.runOnClient(mc -> {
			for (var child : mc.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.AbstractSliderButton slider) {
					slider.onClick(new net.minecraft.client.input.MouseButtonEvent(slider.getX() + slider.getWidth() / 2.0, slider.getY() + 10,
							new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
					slider.onRelease(new net.minecraft.client.input.MouseButtonEvent(slider.getX() + slider.getWidth() / 2.0, slider.getY() + 10,
							new net.minecraft.client.input.MouseButtonInfo(0, 0)));
					return;
				}
			}
			throw new AssertionError("The Customize screen has no circle size slider");
		});
		context.clickScreenButton("Pilgrim Roads");
		context.clickScreenButton("Ground");
		context.clickScreenButton("Ruined altars");
		context.clickScreenButton("Lust's wind");
		context.clickScreenButton("Secret ways");
		context.clickScreenButton("Tomb fire");
		context.clickScreenButton("Rooms in walls");
		context.waitTicks(2);
		context.takeScreenshot("world_options_changed");
		context.clickScreenButton("Done");
		context.waitForScreen(CreateWorldScreen.class);
		WorldOptions made = context.computeOnClient(mc -> InfernoOptionsScreen.of(((CreateWorldScreen) mc.gui.screen()).getUiState().getSettings()));
		if (!CHOSEN.equals(made)) {
			throw new AssertionError("The Customize screen's choices didn't reach the world being created: " + made);
		}
		context.setScreen(() -> new TitleScreen());
		context.waitForScreen(TitleScreen.class);
	}

	private static void world(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(ui -> {
			MapTest.inferno(ui);
			ui.updateDimensions(InfernoOptionsScreen.updater(CHOSEN));
		}).create()) {
			save = world.getWorldSave();
			check(world, "made");
			// the classic ground: Greed without its pits, shared rolling noise (an overview from above)
			world.getServer().runCommand("gamemode spectator @a");
			int x = (int) InfernoGeometry.scaled(1800);
			world.getServer().runCommand(String.format(Locale.ROOT, "tp @a %d 150 40 90 35", x));
			world.getConnection().waitForChunksRender();
			context.waitTicks(40);
			context.takeScreenshot("world_options_classic_greed");
		}
		try (TestSingleplayerContext world = save.open()) {
			check(world, "opened again");
		}
		// the tests after this one make worlds of the usual size, as a player would
		context.runOnClient(mc -> WorldOptions.use(WorldOptions.DEFAULT));
	}

	private static void check(TestSingleplayerContext world, String when) {
		String report = world.getServer().computeOnServer(server -> {
			WorldOptions kept = WindSync.optionsOf(server.overworld());
			return kept + " in use " + WorldOptions.current() + " roads " + InfernoGeometry.roads() + " border radius "
					+ InfernoGeometry.BORDER_RADIUS + " world border " + server.overworld().getWorldBorder().getSize();
		});
		boolean ok = world.getServer().computeOnServer(server -> CHOSEN.equals(WindSync.optionsOf(server.overworld()))
				&& CHOSEN.equals(WorldOptions.current()) && InfernoGeometry.roads() && InfernoGeometry.BORDER_RADIUS == 7875 && !net.thesmallthings.hellcraft.world.SecretWays.on()
				&& Math.abs(server.overworld().getWorldBorder().getSize() - 15750) < 1);
		System.out.println("OPTIONSTEST " + when + ": " + report);
		if (!ok) {
			throw new AssertionError("The world's options aren't kept or in use once " + when + ": " + report);
		}
	}

	/** With Mod Menu in the game (HELLCRAFT_EXTRA_MODS), Hellcraft's config button opens the settings screen. */
	private static void modMenu(ClientGameTestContext context) {
		if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("modmenu")) {
			System.out.println("OPTIONSTEST Mod Menu isn't in this game: its config button not checked");
			return;
		}
		String opened = context.computeOnClient(mc -> {
			for (var entry : net.fabricmc.loader.api.FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class)) {
				if (entry.getProvider().getMetadata().getId().equals("hellcraft")) {
					try {
					Object api = entry.getEntrypoint();
					Object factory = api.getClass().getMethod("getModConfigScreenFactory").invoke(api);
					java.lang.reflect.Method create = factory.getClass().getMethod("create", net.minecraft.client.gui.screens.Screen.class);
					create.setAccessible(true);
					Object screen = create.invoke(factory, mc.gui.screen());
					return screen == null ? "null" : screen.getClass().getSimpleName();
					} catch (ReflectiveOperationException e) {
						return e.toString();
					}
				}
			}
			return "no entry";
		});
		System.out.println("OPTIONSTEST Mod Menu's config button opens " + opened);
		if (!"HellcraftSettingsScreen".equals(opened)) {
			throw new AssertionError("Mod Menu's config button for Hellcraft opens " + opened);
		}
	}

	/** The sounds screen: a kind and then everything turned off and on again ({@code settings_sounds*}). */
	private static void soundsScreen(ClientGameTestContext context) {
		context.clickScreenButton("Sounds...");
		context.waitForScreen(SoundSettingsScreen.class);
		context.waitTicks(3);
		context.takeScreenshot("settings_sounds");
		context.clickScreenButton("The damned");
		boolean one = context.computeOnClient(mc -> Settings.sounds() && !Settings.sounds(SoundGroup.DAMNED) && Settings.sounds(SoundGroup.MUSIC));
		context.clickScreenButton("All Hellcraft sounds");
		context.waitTicks(3);
		context.takeScreenshot("settings_sounds_off");
		boolean all = context.computeOnClient(mc -> !Settings.sounds());
		context.clickScreenButton("All Hellcraft sounds");
		context.clickScreenButton("The damned");
		boolean back = context.computeOnClient(mc -> Settings.sounds() && Settings.sounds(SoundGroup.DAMNED));
		if (!one || !all || !back) {
			throw new AssertionError("The sounds screen's switches: the damned off " + one + ", all off " + all + ", back on " + back);
		}
		context.clickScreenButton("Done");
		context.waitForScreen(HellcraftSettingsScreen.class);
	}

	private static void settingsScreen(ClientGameTestContext context) {
		context.setScreen(() -> new HellcraftSettingsScreen(new TitleScreen()));
		context.waitForScreen(HellcraftSettingsScreen.class);
		context.waitTicks(5);
		context.takeScreenshot("settings_screen");
		boolean before = context.computeOnClient(mc -> Settings.screenShake());
		context.clickScreenButton("Screen shake");
		boolean after = context.computeOnClient(mc -> Settings.screenShake());
		context.clickScreenButton("Screen shake");
		if (before == after) {
			throw new AssertionError("Screen shake didn't change on the settings screen");
		}
		modMenu(context);
		soundsScreen(context);
		context.clickScreenButton("Minimap Settings...");
		context.waitTicks(3);
		context.takeScreenshot("settings_minimap");
		context.setScreen(() -> new TitleScreen());
	}
}
