package net.thesmallthings.hellcraft.client.hud;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.net.ContractsPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * The hunt's mark (blood/Contracts): at the top left (HudLayout, under the minimap and the pilgrim's mark), a line for each
 * soul this player hunts with the hearts it pays and roughly where it is, and who hunts this player. Hidden when they're in
 * no contract.
 */
public final class ContractHud implements HudElement {
	public static final Identifier ID = HellcraftMod.id("contracts");
	private static final int HUNT = 0xFFFF6A50;
	private static final int HUNTED = 0xFFF0C060;

	private static volatile List<String> hunting = List.of();
	private static volatile List<String> huntedBy = List.of();

	public static void receive(ContractsPayload payload) {
		hunting = List.copyOf(payload.hunting());
		huntedBy = List.copyOf(payload.huntedBy());
	}

	public static void reset() {
		hunting = List.of();
		huntedBy = List.of();
	}

	/** For tests: what the mark says, line by line. */
	public static List<String> lines() {
		List<String> out = new ArrayList<>();
		for (String h : hunting) {
			out.add("Hunting " + h);
		}
		if (!huntedBy.isEmpty()) {
			out.add("Hunted by " + String.join(", ", huntedBy));
		}
		return out;
	}

	public static HudLayout.Size measure(Minecraft mc, int width, int height) {
		List<String> lines = lines();
		if (lines.isEmpty()) {
			return null;
		}
		int w = 0;
		for (String line : lines) {
			w = Math.max(w, mc.font.width(line));
		}
		return new HudLayout.Size(w + 8, lines.size() * 10 + 4);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		DeltaTracker delta = g.deltaTracker();
		List<String> lines = lines();
		HudLayout.Box box = HudLayout.box(ID);
		if (lines.isEmpty() || box == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		g.fill(box.x(), box.y(), box.x() + box.w(), box.y() + box.h(), ARGB.black(110));
		int y = box.y() + 3;
		int hunts = hunting.size();
		for (int i = 0; i < lines.size(); i++) {
			g.text(mc.font, lines.get(i), box.x() + 4, y, i < hunts ? HUNT : HUNTED);
			y += 10;
		}
	}
}
