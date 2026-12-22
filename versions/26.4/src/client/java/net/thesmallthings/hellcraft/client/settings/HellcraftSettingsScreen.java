package net.thesmallthings.hellcraft.client.settings;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.thesmallthings.hellcraft.client.combat.anim.PlayerAnimator;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.client.hud.MinimapScreen;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Hellcraft's own settings for this player's game (config/hellcraft-client.json, {@link Settings}): the animations, mob
 * health bars, holiday accessories, screen shake, Limbo's grey, the minimap and
 * the sounds (the last two with screens of their own). Opened by
 * Mod Menu's config button ({@code compat/ModMenuEntry}) and by /hellcraft-client settings. Each change is saved at once.
 */
public final class HellcraftSettingsScreen extends Screen {
	private static final int COLUMN = 170;
	private static final int GAP = 8;

	@Nullable
	private final Screen parent;
	private static boolean openNextTick;

	public HellcraftSettingsScreen(@Nullable Screen parent) {
		super(Component.literal("Hellcraft Settings"));
		this.parent = parent;
	}

	/** Opens the screen on the next tick (a chat command closes the chat screen after it runs). */
	public static void openSoon() {
		openNextTick = true;
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (openNextTick) {
				openNextTick = false;
				client.gui.setScreen(new HellcraftSettingsScreen(client.gui.screen()));
			}
		});
	}

	@Override
	protected void init() {
		List<CycleButton<?>> buttons = new ArrayList<>();
		buttons.add(CycleButton.booleanBuilder(Component.literal("Hellcraft's"), Component.literal("Vanilla"), Settings.smoothAnimations())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"How players walk, run, jump, land and use bows, shields and food. Combat moves always play.")))
				.create(0, 0, COLUMN, 20, Component.literal("Animations"), (b, on) -> {
					Settings.setSmoothAnimations(on);
					PlayerAnimator.clear();
				}));
		buttons.add(CycleButton.builder((Settings.HealthBars h) -> Component.literal(switch (h) {
							case ABOVE -> "Above";
							case SIDE -> "Beside";
							case OFF -> "Off";
						}), Settings.healthBars())
				.withValues(List.of(Settings.HealthBars.values()))
				.withTooltip(h -> Tooltip.create(Component.literal(
						"A bar showing a mob's health once it is hurt, or while you look at it: over its head, beside it, or none.")))
				.create(0, 0, COLUMN, 20, Component.literal("Mob health"), (b, h) -> Settings.setHealthBars(h)));
		buttons.add(CycleButton.onOffBuilder(Settings.holidays())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Hats and trimmings on Hell's monsters and bosses around holidays. Only how they look.")))
				.create(0, 0, COLUMN, 20, Component.literal("Holiday hats"), (b, on) -> Settings.setHolidays(on)));
		buttons.add(CycleButton.onOffBuilder(Settings.screenShake())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Boss blows landing nearby, Lucifer's wingbeat and your own hits shake or kick the view. Turn it off if it makes you queasy.")))
				.create(0, 0, COLUMN, 20, Component.literal("Screen shake"), (b, on) -> Settings.setScreenShake(on)));
		buttons.add(CycleButton.onOffBuilder(Settings.limboGrey())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Limbo, the first circle, drains the world of colour as you walk in.")))
				.create(0, 0, COLUMN, 20, Component.literal("Grey Limbo"), (b, on) -> Settings.setLimboGrey(on)));
		buttons.add(CycleButton.booleanBuilder(Component.literal("Behind you"), Component.literal("As it is"), Settings.lockOnBehind())
				.withTooltip(on -> Tooltip.create(Component.literal(
						"Where you see from while locked on to a foe (key V): over your shoulder, or whichever view you were using.")))
				.create(0, 0, COLUMN, 20, Component.literal("Lock-on view"), (b, on) -> Settings.setLockOnBehind(on)));
		buttons.add(CycleButton.booleanBuilder(Component.literal("Shown"), Component.literal("Hidden"), Settings.minimap().on)
				.withTooltip(on -> Tooltip.create(Component.literal("The minimap in the corner of the screen (key Y for its settings).")))
				.create(0, 0, COLUMN, 20, Component.literal("Minimap"), (b, on) -> {
					Settings.minimap().on = on;
					Settings.save();
				}));

		int left = width / 2 - COLUMN - GAP / 2;
		int top = top();
		for (int i = 0; i < buttons.size(); i++) {
			CycleButton<?> b = buttons.get(i);
			b.setPosition(left + (i % 2) * (COLUMN + GAP), top + (i / 2) * 24);
			addRenderableWidget(b);
		}
		int below = top + ((buttons.size() + 1) / 2) * 24 + 8;
		addRenderableWidget(Button.builder(Component.literal("Minimap Settings..."), b -> minecraft.gui.setScreen(new MinimapScreen(this)))
				.bounds(left, below, COLUMN, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Sounds..."), b -> minecraft.gui.setScreen(new SoundSettingsScreen(this)))
				.tooltip(Tooltip.create(Component.literal("Turn off Hellcraft's sounds, all of them or by kind: music, the damned, bosses and more.")))
				.bounds(left + COLUMN + GAP, below, COLUMN, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(width / 2 - COLUMN / 2, below + 28, COLUMN, 20).build());
	}

	private int top() {
		return Math.max(36, height / 2 - 64);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		g.centeredText(font, title.getString(), width / 2, top() - 22, 0xFFFFFFFF);
		g.centeredText(font, "Only for your own game. Hover over a setting to see what it does.", width / 2, height - 20, 0xFFA0A0A0);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	/** True while this screen is open (for tests). */
	public static boolean open() {
		return Minecraft.getInstance().gui.screen() instanceof HellcraftSettingsScreen;
	}
}
