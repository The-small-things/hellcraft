package net.thesmallthings.hellcraft.client.world;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.world.InfernoBiomeSource;
import net.thesmallthings.hellcraft.world.MapScale;
import net.thesmallthings.hellcraft.world.WorldOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Inferno world type's "Customize" screen on the create-world screen: the {@link WorldOptions} a new world is made
 * with. Done puts a new overworld biome source carrying them into the world being created, so they are saved with it
 * (level.dat) and the server puts them in use as the world loads. Reached through {@code mixin/WorldCreationUiStateMixin},
 * since vanilla's list of preset editors is fixed.
 */
public final class InfernoOptionsScreen extends Screen {
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, HellcraftMod.id("inferno"));
	/** What the create-world screen's Customize button opens for the Inferno world type. */
	public static final PresetEditor EDITOR = InfernoOptionsScreen::new;

	/** The screen's width: the circle size slider across it, the other options in two columns under it. */
	private static final int WIDE = 310;
	private static final int COLUMN = (WIDE - 10) / 2;
	private static final int ROWS = 4;

	private final CreateWorldScreen parent;
	private WorldOptions options;

	private InfernoOptionsScreen(CreateWorldScreen parent, WorldCreationContext settings) {
		super(Component.literal("Customize Hell"));
		this.parent = parent;
		WorldOptions made = of(settings);
		this.options = made != null ? made : WorldOptions.DEFAULT;
	}

	private int top() {
		return Math.max(36, height / 2 - 92);
	}

	@Override
	protected void init() {
		int left = width / 2 - WIDE / 2;
		int top = top();
		double chosenSize = MapScale.clamp(options.circleSize() > 0 ? options.circleSize() : MapScale.DEFAULT);
		options = options.withCircleSize(chosenSize);
		addRenderableWidget(new SizeSlider(left, top, WIDE, chosenSize));
		top += 30;
		List<CycleButton<?>> toggles = new ArrayList<>();
		toggles.add(CycleButton.booleanBuilder(Component.literal("Built"), Component.literal("None"), options.roads())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"The four paved Pilgrim Roads from the Gate of Hell down to the Well of Giants, with lantern posts and stairs. "
								+ "Without them you find the ramps with the red arrow on your compass. The causeways over the rivers are there either way.")))
				.create(0, 0, COLUMN, 20, Component.literal("Pilgrim Roads"), (b, on) -> options = options.withRoads(on)));
		toggles.add(CycleButton.builder((WorldOptions.Ground g) -> Component.literal(g == WorldOptions.Ground.OWN ? "Own" : "Classic"),
						options.ground())
				.withValues(List.of(WorldOptions.Ground.values()))
				.withTooltip(g -> Tooltip.create(Component.literal(g == WorldOptions.Ground.OWN
						? "Every circle has ground of its own: Greed's gold pits, Lust's wind-carved rock, Malebolge's ditches, Cocytus's crevasses and the rest."
						: "Every circle shares one gently rolling ground, as Hell had before each got its own. Lighter on slower computers.")))
				.create(0, 0, COLUMN, 20, Component.literal("Ground"), (b, g) -> options = options.withGround(g)));
		toggles.add(CycleButton.onOffBuilder(options.altarRuins())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Ruined Blood Altars scattered through the circles, each with a chest. A found one is a safe camp and a place to travel to.")))
				.create(0, 0, COLUMN, 20, Component.literal("Ruined altars"), (b, on) -> options = options.withAltarRuins(on)));
		toggles.add(CycleButton.builder((WorldOptions.Wind w) -> Component.literal(w == WorldOptions.Wind.OWN ? "Own" : "Classic"),
						options.wind())
				.withValues(List.of(WorldOptions.Wind.values()))
				.withTooltip(w -> Tooltip.create(Component.literal(w == WorldOptions.Wind.OWN
						? "Lust's wind streams are drawn from the world's seed (72 of them, each blowing its own way)."
						: "Lust's wind streams are the first 36, the same in every world, as before 3.4.")))
				.create(0, 0, COLUMN, 20, Component.literal("Lust's wind"), (b, w) -> options = options.withWind(w)));
		toggles.add(CycleButton.onOffBuilder(options.secretWays())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"27 hidden shortcuts down, three in each circle from Limbo to Malebolge: a ruined well, a sinkhole, an open tomb and more. "
								+ "Drop in and you float down to the next circle. Off, the circles have none.")))
				.create(0, 0, COLUMN, 20, Component.literal("Secret ways"), (b, on) -> options = options.withSecretWays(on)));
		toggles.add(CycleButton.onOffBuilder(options.tombFire())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Heresy's open tombs blast fire in turn, with a red circle to warn which is next. Off, the tombs and their chests are "
								+ "still there but never blast: an easier Heresy.")))
				.create(0, 0, COLUMN, 20, Component.literal("Tomb fire"), (b, on) -> options = options.withTombFire(on)));
		toggles.add(CycleButton.onOffBuilder(options.wallRooms())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Rooms, stairs and watch towers inside the walls of the Gate of Hell and Dis, and two towers at every gate, built as "
								+ "players come near. Off, the walls stay solid.")))
				.create(0, 0, COLUMN, 20, Component.literal("Rooms in walls"), (b, on) -> options = options.withWallRooms(on)));
		for (int i = 0; i < toggles.size(); i++) {
			CycleButton<?> b = toggles.get(i);
			b.setPosition(left + (i / ROWS) * (COLUMN + 10), top + (i % ROWS) * 24);
			addRenderableWidget(b);
		}

		int buttonY = top + ROWS * 24 + 18;
		int buttonW = (WIDE - 10) / 2;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
			apply();
			onClose();
		}).bounds(left, buttonY, buttonW, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(left + WIDE - buttonW, buttonY, buttonW, 20).build());
	}

	/** The circle size: any size from MapScale.MIN to MAX in steps of MapScale.STEP, named where a size has a name. */
	private final class SizeSlider extends AbstractSliderButton {
		private static final int STEPS = (int) Math.round((MapScale.MAX - MapScale.MIN) / MapScale.STEP);

		SizeSlider(int x, int y, int w, double size) {
			super(x, y, w, 20, Component.empty(), fraction(size));
			updateMessage();
		}

		private static double fraction(double size) {
			return (size - MapScale.MIN) / (MapScale.MAX - MapScale.MIN);
		}

		private double size() {
			return MapScale.clamp(MapScale.MIN + value * (MapScale.MAX - MapScale.MIN));
		}

		@Override
		protected void setValue(double v) {
			// snap to a step, so the handle sits where the size is
			super.setValue(fraction(MapScale.clamp(MapScale.MIN + Math.clamp(v, 0.0, 1.0) * (MapScale.MAX - MapScale.MIN))));
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (canChangeValue && (event.isLeft() || event.isRight())) {
				setValue(value + (event.isLeft() ? -1.0 : 1.0) / STEPS);
				return true;
			}
			return super.keyPressed(event);
		}

		@Override
		protected void updateMessage() {
			double size = size();
			setMessage(Component.literal("Circle size: " + MapScale.label(size) + " (" + String.format(Locale.ROOT, "%,d", MapScale.radius(size)) + " to the pit)"));
			setTooltip(Tooltip.create(Component.literal(tip(size))));
		}

		@Override
		protected void applyValue() {
			options = options.withCircleSize(size());
		}
	}

	/** What a circle size means for play. */
	static String tip(double size) {
		String walk = "Walking from the Gate of Hell to Lucifer's pit is about " + String.format(Locale.ROOT, "%,d", (int) Math.round(3245 * size / 100) * 100)
				+ " blocks. ";
		if (size < 1.85) {
			return walk + "Tight circles: you meet other players often. Good for a few friends.";
		}
		if (size < 2.35) {
			return walk + "Room for a busy server without everyone in each other's way.";
		}
		if (size < 2.7) {
			return walk + "About the size Hellcraft is made for (Large, 2.5x): wide circles with room for a big server (50 to 100 players).";
		}
		return walk + "Very wide circles: long journeys between landmarks, a lot of ground to generate.";
	}

	/** Puts the options into the world being created. */
	private void apply() {
		parent.getUiState().updateDimensions(updater(options));
	}

	/** Gives the world being created a new overworld generator whose biome source carries these options. */
	public static WorldCreationContext.DimensionsUpdater updater(WorldOptions chosen) {
		return (registries, dimensions) -> {
			if (!(dimensions.overworld() instanceof NoiseBasedChunkGenerator noise)) {
				return dimensions;
			}
			HolderGetter<Biome> biomes = registries.lookupOrThrow(Registries.BIOME);
			return dimensions.replaceOverworldGenerator(registries,
					new NoiseBasedChunkGenerator(new InfernoBiomeSource(biomes, chosen), noise.generatorSettings()));
		};
	}

	/** The options a world being created will be made with (for tests): those its overworld's biome source carries. */
	public static WorldOptions of(WorldCreationContext settings) {
		return settings.selectedDimensions().overworld().getBiomeSource() instanceof InfernoBiomeSource inferno ? inferno.options() : null;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		int top = top();
		g.centeredText(font, title.getString(), width / 2, top - 24, 0xFFFFFFFF);
		g.centeredText(font, "Kept with the world. Hover over an option to see what it does.", width / 2, top + 30 + ROWS * 24 + 4, 0xFFA0A0A0);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
