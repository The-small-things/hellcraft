package net.thesmallthings.hellcraft.client.hud;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.Relics;
import net.thesmallthings.hellcraft.util.Maths;

/**
 * The Seraph Wings' rush of wind (sneak while gliding), shown as a thin pale-blue line over the food bar, like the oath meter
 * (HudLayout's ABOVE_FOOD, after the stamina bar and the oath): while the wings rest after a rush it fills back up from empty,
 * and when they are ready again it flashes once and fades. It shows while gliding in the wings, and while they rest.
 * <p>
 * The wait comes from the game's own item cooldown, which the server starts on the worn wings at each rush ({@code Relics})
 * and sends to the client, so the line and the server agree to the tick.
 */
public final class WingsMeter implements HudElement {
	public static final Identifier ID = HellcraftMod.id("wings");
	public static final int WIDTH = 81;
	public static final int HEIGHT = 4;
	private static final int SKY = 0x9FE6FF;

	private static float alpha;
	private static float lastAlpha;
	private static boolean cooling;
	/** Ticks since the wings were last ready again (a large number when that was long ago). */
	private static int sinceReady = 1000;
	private static int ticks;

	/** The worn wings, or an empty stack. */
	private static ItemStack wings(LocalPlayer player) {
		ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
		return Relics.of(chest) == Relics.Relic.SERAPH_WINGS ? chest : ItemStack.EMPTY;
	}

	/** How far the wings still have to rest, 1 just after a rush, 0 when ready. */
	public static float resting(float partial) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return 0f;
		}
		ItemStack wings = wings(player);
		return wings.isEmpty() ? 0f : player.getCooldowns().getCooldownPercent(wings, partial);
	}

	public static void tick(Minecraft mc) {
		if (mc.isPaused()) {
			return;
		}
		ticks++;
		LocalPlayer player = mc.player;
		boolean worn = player != null && !player.isSpectator() && !wings(player).isEmpty();
		boolean nowCooling = worn && resting(0f) > 0f;
		if (cooling && !nowCooling && worn) {
			sinceReady = 0;
		} else if (sinceReady < 1000) {
			sinceReady++;
		}
		cooling = nowCooling;
		boolean wanted = worn && (player.isFallFlying() || cooling || sinceReady < 40);
		lastAlpha = alpha;
		alpha = Maths.clamp(alpha + (wanted ? 0.2f : -0.08f), 0f, 1f);
	}

	public static void reset() {
		alpha = lastAlpha = 0;
		cooling = false;
		sinceReady = 1000;
	}

	/** For HudLayout: its size while it shows. */
	public static HudLayout.Size measure(Minecraft mc, int width, int height) {
		return alpha > 0.01f || lastAlpha > 0.01f ? new HudLayout.Size(WIDTH + 6, HEIGHT) : null;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		DeltaTracker delta = g.deltaTracker();
		Minecraft mc = Minecraft.getInstance();
		HudLayout.Box box = HudLayout.box(ID);
		float partial = delta.getGameTimeDeltaPartialTick(false);
		float a = Mth.lerp(partial, lastAlpha, alpha);
		if (box == null || a <= 0.01f || mc.gui.hud.isHidden()) {
			return;
		}
		int left = box.x() + 5;
		int right = left + WIDTH;
		int y = box.y() + 1;
		g.fill(left - 1, y - 1, right + 1, y + 3, ARGB.color(a * 0.7f, 0x060A10));
		g.fill(left, y, right, y + 2, ARGB.color(a * 0.8f, 0x142028));
		float rest = resting(partial);
		if (rest > 0f) {
			// resting: the line fills back up toward the right
			int to = left + Math.round(WIDTH * (1f - rest));
			if (to > left) {
				g.fill(left, y, to, y + 2, ARGB.color(a * 0.55f, 0x4C7C96));
				g.fill(Math.max(left, to - 1), y, to, y + 2, ARGB.color(a * 0.9f, SKY));
			}
		} else {
			// ready: full, flashing white for two seconds after the rest ends, then a calm sky blue
			float flash = Math.max(0f, 1f - sinceReady / 40f);
			int colour = ARGB.srgbLerp(flash, 0xFF6FB8DA, 0xFFFFFFFF);
			g.fill(left, y, right, y + 2, ARGB.multiplyAlpha(colour, a * (0.75f + 0.25f * flash)));
			if (mc.player != null && mc.player.isFallFlying()) {
				// a glint running along the full line while gliding: the rush is there for the taking (sneak)
				int glint = left + Math.floorMod(ticks * 2, WIDTH + 12) - 6;
				g.fill(Math.max(left, glint), y, Math.min(right, glint + 4), y + 1, ARGB.color(a * 0.8f, 0xFFFFFF));
			}
		}
		// a little wing at the left end marks the line as the wings' (not stamina, not the oath)
		int wing = ARGB.color(a, SKY);
		g.fill(left - 5, y - 1, left - 4, y, wing);
		g.fill(left - 4, y, left - 3, y + 1, wing);
		g.fill(left - 5, y + 1, left - 2, y + 2, wing);
		g.fill(left - 4, y + 2, left - 3, y + 3, wing);
	}
}
