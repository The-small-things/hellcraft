package net.thesmallthings.hellcraft.client.world;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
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

import java.util.List;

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

	private static final int WIDE = 260;

	private final CreateWorldScreen parent;
	private WorldOptions options;

	private InfernoOptionsScreen(CreateWorldScreen parent, WorldCreationContext settings) {
		super(Component.literal("Customize Hell"));
		this.parent = parent;
		WorldOptions made = of(settings);
		this.options = made != null ? made : WorldOptions.DEFAULT;
	}

	@Override
	protected void init() {
		int left = width / 2 - WIDE / 2;
		int top = Math.max(36, height / 2 - 82);
		List<Double> sizes = new java.util.ArrayList<>();
		for (double size : MapScale.SIZES) {
			sizes.add(size);
		}
		double chosenSize = options.circleSize() > 0 ? options.circleSize() : MapScale.DEFAULT;
		if (!sizes.contains(chosenSize)) {
			sizes.add(chosenSize);
		}
		addRenderableWidget(CycleButton.builder((Double size) -> Component.literal(MapScale.name(size) + " (" + String.format(java.util.Locale.ROOT, "%,d", MapScale.radius(size)) + " to the pit)"),
						chosenSize)
				.withValues(sizes)
				.withTooltip(size -> Tooltip.create(Component.literal(tip(size))))
				.create(left, top, WIDE, 20, Component.literal("Circle size"), (b, size) -> options = options.withCircleSize(size)));
		top += 24;
		addRenderableWidget(CycleButton.booleanBuilder(Component.literal("Built"), Component.literal("None"), options.roads())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"The four paved Pilgrim Roads from the Gate of Hell down to the Well of Giants, with lantern posts and stairs. "
								+ "Without them you find the ramps with the red arrow on your compass. The causeways over the rivers are there either way.")))
				.create(left, top, WIDE, 20, Component.literal("Pilgrim Roads"), (b, on) -> options = options.withRoads(on)));
		addRenderableWidget(CycleButton.builder((WorldOptions.Ground g) -> Component.literal(g == WorldOptions.Ground.OWN ? "Each circle its own" : "Classic"),
						options.ground())
				.withValues(List.of(WorldOptions.Ground.values()))
				.withTooltip(g -> Tooltip.create(Component.literal(g == WorldOptions.Ground.OWN
						? "Every circle has ground of its own: Greed's gold pits, Lust's wind-carved rock, Malebolge's ditches, Cocytus's crevasses and the rest."
						: "Every circle shares one gently rolling ground, as Hell had before each got its own. Lighter on slower computers.")))
				.create(left, top + 24, WIDE, 20, Component.literal("Ground"), (b, g) -> options = options.withGround(g)));
		addRenderableWidget(CycleButton.onOffBuilder(options.altarRuins())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Ruined Blood Altars scattered through the circles, each with a chest. A found one is a safe camp and a place to travel to.")))
				.create(left, top + 48, WIDE, 20, Component.literal("Ruined altars"), (b, on) -> options = options.withAltarRuins(on)));
		addRenderableWidget(CycleButton.builder((WorldOptions.Wind w) -> Component.literal(w == WorldOptions.Wind.OWN ? "This world's own" : "Classic"),
						options.wind())
				.withValues(List.of(WorldOptions.Wind.values()))
				.withTooltip(w -> Tooltip.create(Component.literal(w == WorldOptions.Wind.OWN
						? "Lust's wind streams are drawn from the world's seed (72 of them, each blowing its own way)."
						: "Lust's wind streams are the first 36, the same in every world, as before 3.4.")))
				.create(left, top + 72, WIDE, 20, Component.literal("Lust's wind"), (b, w) -> options = options.withWind(w)));

		int buttonW = (WIDE - 8) / 2;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
			apply();
			onClose();
		}).bounds(left, top + 112, buttonW, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(left + WIDE - buttonW, top + 112, buttonW, 20).build());
	}

	/** What a circle size means for play. */
	static String tip(double size) {
		String walk = "Walking from the Gate of Hell to Lucifer's pit is about " + String.format(java.util.Locale.ROOT, "%,d", (int) Math.round(3245 * size / 100) * 100)
				+ " blocks. ";
		if (size < 2) {
			return walk + "Tight circles: you meet other players often. Good for a few friends.";
		}
		if (size < 2.5) {
			return walk + "Room for a busy server without everyone in each other's way.";
		}
		if (size < 3) {
			return walk + "The size Hellcraft is made for: wide circles with room for a big server (50 to 100 players).";
		}
		return walk + "The widest circles: long journeys between landmarks, a lot of ground to generate.";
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
		int top = Math.max(36, height / 2 - 82);
		g.centeredText(font, title.getString(), width / 2, top - 24, 0xFFFFFFFF);
		g.centeredText(font, "Kept with the world. Hover over an option to see what it does.", width / 2, top + 120, 0xFFA0A0A0);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
