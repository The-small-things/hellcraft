package net.thesmallthings.hellcraft.client.settings;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.client.sound.HellMute;
import net.thesmallthings.hellcraft.sound.SoundGroup;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Hellcraft's sounds on or off, apart from Minecraft's: one switch for all of them, and one for each kind
 * ({@link SoundGroup}). Opened from {@link HellcraftSettingsScreen} and the Journal. Each change is heard and saved at once.
 */
public final class SoundSettingsScreen extends Screen {
	private static final int COLUMN = 170;
	private static final int GAP = 8;

	@Nullable
	private final Screen parent;

	public SoundSettingsScreen(@Nullable Screen parent) {
		super(Component.literal("Hellcraft Sounds"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int left = width / 2 - COLUMN - GAP / 2;
		int top = top();
		List<CycleButton<Boolean>> kinds = new ArrayList<>();
		addRenderableWidget(CycleButton.onOffBuilder(Settings.sounds())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Every sound and all the music Hellcraft adds. Minecraft's own sounds still play when this is off.")))
				.create(left, top, 2 * COLUMN + GAP, 20, Component.literal("All Hellcraft sounds"), (b, on) -> {
					HellMute.setAll(on);
					kinds.forEach(k -> k.active = on);
				}));
		for (SoundGroup group : SoundGroup.values()) {
			int i = kinds.size();
			CycleButton<Boolean> b = CycleButton.onOffBuilder(Settings.sounds(group))
					.withTooltip(on -> Tooltip.create(Component.literal(group.about)))
					.create(left + (i % 2) * (COLUMN + GAP), top + 28 + (i / 2) * 24, COLUMN, 20, Component.literal(group.title),
							(button, on) -> HellMute.set(group, on));
			b.active = Settings.sounds();
			kinds.add(addRenderableWidget(b));
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(width / 2 - COLUMN / 2, top + 28 + ((kinds.size() + 1) / 2) * 24 + 4, COLUMN, 20).build());
	}

	private int top() {
		return Math.max(32, height / 2 - 76);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		g.centeredText(font, title.getString(), width / 2, top() - 20, 0xFFFFFFFF);
		g.centeredText(font, "Minecraft's volume sliders still apply to whatever is on.", width / 2, height - 20, 0xFFA0A0A0);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
