package net.thesmallthings.hellcraft.client.nav;

import net.thesmallthings.hellcraft.util.Maths;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.thesmallthings.hellcraft.net.AltarActionPayload;
import net.thesmallthings.hellcraft.net.AltarScreenPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * A Blood Altar's own screen (3.7; the server side is blood/AltarScreens), drawn like the Journal: parchment in a leather
 * frame, with three tabs. "The altar": the Ward, the respawn and prestige, each with a button (hover for the details).
 * "Travel": every place this soul can travel to, grouped by circle, nearest first within each, with a search (Enter goes to
 * the first match). "Ghosts": who is waiting to be revived. How the last click went shows along the bottom.
 */
public class AltarScreen extends Screen {
	private static final int ROW = 20;
	private static final int CARD = 40;
	private static final int BUTTON_W = 62;
	private static final String[] DIRECTIONS = {"E", "SE", "S", "SW", "W", "NW", "N", "NE"};

	private enum Tab {
		ALTAR, TRAVEL, GHOSTS
	}

	/** The tab last open, kept between altars. */
	private static Tab tab = Tab.ALTAR;
	private static String query = "";

	private AltarScreenPayload state;
	private EditBox search;
	private int x0;
	private int y0;
	private int w;
	private int h;
	private int scroll;

	private record Action(String id, String title, boolean enabled, ItemStack icon, String button, String summary, List<String> details) {
	}

	private record Ghost(UUID id, String name, ItemStack head) {
	}

	private record Place(String id, String title, String place, int x, int y, int z, String dimension, String group, ItemStack icon) {
	}

	/** A row of the travel list: a group's heading, or a place. */
	private record Row(String heading, Place place) {
	}

	private final List<Action> actions = new ArrayList<>();
	private final List<Ghost> ghosts = new ArrayList<>();
	private final List<Place> places = new ArrayList<>();

	public AltarScreen(AltarScreenPayload state) {
		super(Component.literal("Blood Altar"));
		update(state);
	}

	/** What the server sent: opens the screen, or refreshes the one open. */
	public static void receive(AltarScreenPayload payload) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof AltarScreen open) {
			open.update(payload);
		} else if (payload.number(0) == 1) {
			mc.gui.setScreen(new AltarScreen(payload));
		}
	}

	private void update(AltarScreenPayload payload) {
		state = payload;
		actions.clear();
		for (String entry : payload.actions()) {
			String[] f = entry.split(AltarScreenPayload.SEP, -1);
			if (f.length >= 7) {
				actions.add(new Action(f[0], f[1], f[2].equals("1"), icon(f[3]), f[4], f[5], f[6].isEmpty() ? List.of() : List.of(f[6].split("\n", -1))));
			}
		}
		ghosts.clear();
		for (String entry : payload.ghosts()) {
			String[] f = entry.split(AltarScreenPayload.SEP, -1);
			if (f.length >= 2) {
				try {
					UUID id = UUID.fromString(f[0]);
					ItemStack head = new ItemStack(Items.PLAYER_HEAD);
					head.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(id));
					ghosts.add(new Ghost(id, f[1], head));
				} catch (IllegalArgumentException ignored) {
					// not a uuid: leave it out
				}
			}
		}
		places.clear();
		for (String entry : payload.places()) {
			String[] f = entry.split(AltarScreenPayload.SEP, -1);
			if (f.length >= 9) {
				try {
					places.add(new Place(f[0], f[1], f[2], Integer.parseInt(f[3]), Integer.parseInt(f[4]), Integer.parseInt(f[5]), f[6], f[7], icon(f[8])));
				} catch (NumberFormatException ignored) {
					// a broken entry: leave it out
				}
			}
		}
		if (!travelOn() && tab == Tab.TRAVEL) {
			tab = Tab.ALTAR;
		}
	}

	private static ItemStack icon(String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(key));
	}

	private boolean travelOn() {
		return state.number(7) == 1;
	}

	@Override
	protected void init() {
		w = Math.min(width - 12, 460);
		h = Math.min(height - 12, 320);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		search = new EditBox(font, x0 + 20, contentTop(), w - 40, 14, Component.literal("Search"));
		search.setMaxLength(40);
		search.setValue(query);
		search.setHint(Component.literal("Search places (Enter goes to the first)").withColor(JournalScreen.DIM));
		search.setResponder(text -> {
			query = text;
			scroll = 0;
		});
		search.visible = tab == Tab.TRAVEL;
		addRenderableWidget(search);
		if (tab == Tab.TRAVEL) {
			setInitialFocus(search);
		}
	}

	/** Opens on a tab (0 the altar, 1 travel, 2 ghosts), for the client tests. */
	public static AltarScreen at(AltarScreenPayload payload, int page) {
		tab = Tab.values()[Maths.clamp(page, 0, 2)];
		query = "";
		return new AltarScreen(payload);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ------------------------------------------------------------------ the shape

	private int pageX0() {
		return x0 + 10;
	}

	private int pageX1() {
		return x0 + w - 10;
	}

	private int pageTop() {
		return y0 + 10;
	}

	private int pageBottom() {
		return y0 + h - 10;
	}

	private int tabsTop() {
		return pageTop() + 36;
	}

	private int contentTop() {
		return pageTop() + 58;
	}

	private int listTop() {
		return tab == Tab.TRAVEL ? contentTop() + 20 + (state.number(4) > 0 ? 11 : 0) : contentTop();
	}

	private int listBottom() {
		return pageBottom() - 20;
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int mouseX = g.mouseX();
		int mouseY = g.mouseY();
		float a = g.partialTicks();
		frame(g);
		search.visible = tab == Tab.TRAVEL;
		super.extractRenderState(g);

		int mid = (pageX0() + pageX1()) / 2;
		centred(g, Component.literal("Blood Altar").withStyle(ChatFormatting.BOLD), mid, pageTop() + 8, JournalScreen.TITLE);
		JournalScreen.rule(g, pageX0() + 40, pageX1() - 40, pageTop() + 20);
		int carried = state.number(1);
		centred(g, Component.literal("You carry " + carried + " Blood Heart" + (carried == 1 ? "" : "s") + "   ·   your hearts: "
				+ state.number(2) + " of " + state.number(3)), mid, pageTop() + 25, JournalScreen.DIM);

		tabs(g, mouseX, mouseY);
		List<Component> tooltip = switch (tab) {
			case ALTAR -> altar(g, mouseX, mouseY);
			case TRAVEL -> travel(g, mouseX, mouseY);
			case GHOSTS -> ghosts(g, mouseX, mouseY);
		};

		String note = state.note();
		if (!note.isEmpty()) {
			boolean refused = note.startsWith("!");
			String text = font.plainSubstrByWidth(refused ? note.substring(1) : note, pageX1() - pageX0() - 20);
			centred(g, Component.literal(text), mid, pageBottom() - 13, refused ? 0xFFB01810 : 0xFF2F6A1A);
		} else {
			centred(g, Component.literal(tab == Tab.TRAVEL ? "Click a place to travel there   Esc closes" : "Tab switches pages   Esc closes"),
					mid, pageBottom() - 13, JournalScreen.DIM);
		}
		if (tooltip != null && !tooltip.isEmpty()) {
			g.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
		}
	}

	/** The leather frame and the page, like the Journal's cover. */
	private void frame(GuiGraphicsExtractor g) {
		int x1 = x0 + w;
		int y1 = y0 + h;
		g.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, JournalScreen.LEATHER_DARK);
		g.fill(x0, y0, x1, y1, JournalScreen.LEATHER);
		g.outline(x0 + 3, y0 + 3, w - 6, h - 6, 0xFF7A4A20);
		for (int[] c : new int[][]{{x0 + 2, y0 + 2}, {x1 - 8, y0 + 2}, {x0 + 2, y1 - 8}, {x1 - 8, y1 - 8}}) {
			g.fill(c[0], c[1], c[0] + 6, c[1] + 6, JournalScreen.GOLD);
			g.fill(c[0] + 1, c[1] + 1, c[0] + 5, c[1] + 5, 0xFF8A6020);
			g.fill(c[0] + 2, c[1] + 2, c[0] + 4, c[1] + 4, JournalScreen.GOLD);
		}
		for (int k = 3; k >= 1; k--) {
			g.fill(pageX0() - k, pageTop() + k, pageX1() + k, pageBottom() + k, k % 2 == 0 ? 0xFFC8B48A : 0xFFE0D2B0);
		}
		g.fill(pageX0(), pageTop(), pageX1(), pageBottom(), JournalScreen.PARCHMENT);
		for (int i = 0; i < 4; i++) {
			int alpha = 40 - i * 10;
			g.fill(pageX0() + i, pageTop(), pageX0() + i + 1, pageBottom(), alpha << 24 | 0x6A4A20);
			g.fill(pageX1() - i - 1, pageTop(), pageX1() - i, pageBottom(), alpha << 24 | 0x6A4A20);
			g.fill(pageX0(), pageTop() + i, pageX1(), pageTop() + i + 1, alpha << 24 | 0x6A4A20);
			g.fill(pageX0(), pageBottom() - i - 1, pageX1(), pageBottom() - i, alpha << 24 | 0x6A4A20);
		}
		// a faint stain of blood in one corner
		int sx = pageX1() - 34;
		int sy = pageTop() + 16;
		g.fill(sx - 7, sy - 3, sx + 7, sy + 3, 0x146E0E08);
		g.fill(sx - 3, sy - 7, sx + 3, sy + 7, 0x146E0E08);
	}

	private List<Tab> shownTabs() {
		return travelOn() ? List.of(Tab.ALTAR, Tab.TRAVEL, Tab.GHOSTS) : List.of(Tab.ALTAR, Tab.GHOSTS);
	}

	private String tabName(Tab t) {
		return switch (t) {
			case ALTAR -> "The altar";
			case TRAVEL -> "Travel (" + places.size() + ")";
			case GHOSTS -> "Ghosts (" + ghosts.size() + ")";
		};
	}

	/** The tabs: ribbons along the top of the page, the open one red. */
	private void tabs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		List<Tab> shown = shownTabs();
		int tw = (pageX1() - pageX0() - 40) / shown.size();
		for (int i = 0; i < shown.size(); i++) {
			Tab t = shown.get(i);
			int tx = pageX0() + 20 + i * tw;
			boolean open = t == tab;
			boolean hover = mouseX >= tx && mouseX < tx + tw - 4 && mouseY >= tabsTop() && mouseY < tabsTop() + 16;
			g.fill(tx, tabsTop(), tx + tw - 4, tabsTop() + 16, open ? JournalScreen.RIBBON : hover ? 0x408A5A30 : 0x208A5A30);
			if (!open) {
				g.outline(tx, tabsTop(), tw - 4, 16, 0x808E6A40);
			}
			centred(g, Component.literal(tabName(t)).withStyle(open ? ChatFormatting.BOLD : ChatFormatting.RESET), tx + (tw - 4) / 2, tabsTop() + 4,
					open ? JournalScreen.PARCHMENT : JournalScreen.TEXT);
		}
		g.fill(pageX0() + 20, tabsTop() + 16, pageX1() - 20, tabsTop() + 17, JournalScreen.RIBBON);
	}

	/** The Ward, the respawn and prestige: a card each with its button. Returns the tooltip, if any. */
	private List<Component> altar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int visible = (listBottom() - listTop()) / CARD;
		scroll = Maths.clamp(scroll, 0, Math.max(0, actions.size() - visible));
		List<Component> tooltip = null;
		for (int i = 0; i < visible && scroll + i < actions.size(); i++) {
			Action act = actions.get(scroll + i);
			int y = listTop() + i * CARD;
			int cx0 = pageX0() + 16;
			int cx1 = pageX1() - 16;
			boolean hover = mouseX >= cx0 && mouseX < cx1 && mouseY >= y && mouseY < y + CARD - 4;
			g.fill(cx0, y, cx1, y + CARD - 4, hover ? 0x40A88A58 : 0x24A88A58);
			g.outline(cx0, y, cx1 - cx0, CARD - 4, 0x808E6A40);
			// the icon, large
			g.pose().pushMatrix();
			g.pose().translate(cx0 + 6, y + 3);
			g.pose().scale(1.875f, 1.875f);
			g.item(act.icon, 0, 0);
			g.pose().popMatrix();
			int tx = cx0 + 44;
			int textW = cx1 - BUTTON_W - 10 - tx;
			g.text(font, Component.literal(font.plainSubstrByWidth(act.title, textW)).withStyle(ChatFormatting.BOLD), tx, y + 7, JournalScreen.TITLE, false);
			g.text(font, font.plainSubstrByWidth(act.summary, textW), tx, y + 20, JournalScreen.TEXT, false);
			boolean overButton = button(g, cx1 - BUTTON_W - 6, y + 10, act.button, act.enabled, mouseX, mouseY);
			if (hover && !overButton) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal(act.title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
				tooltip.add(Component.literal(act.summary).withStyle(ChatFormatting.GRAY));
				for (String line : act.details) {
					tooltip.add(Component.literal(line).withStyle(line.startsWith("✔") ? ChatFormatting.GREEN : line.startsWith("·") ? ChatFormatting.DARK_GRAY
							: ChatFormatting.GRAY));
				}
			}
		}
		JournalScreen.scrollbar(g, pageX1() - 10, listTop(), visible * CARD, scroll, visible, actions.size());
		return tooltip;
	}

	/** A button drawn on the page; true while the mouse is over it. */
	private boolean button(GuiGraphicsExtractor g, int x, int y, String label, boolean enabled, int mouseX, int mouseY) {
		boolean over = mouseX >= x && mouseX < x + BUTTON_W && mouseY >= y && mouseY < y + 16;
		int fill = !enabled ? 0x30806A50 : over ? 0xFFB02A1C : 0xFF8E1C12;
		g.fill(x, y, x + BUTTON_W, y + 16, fill);
		g.outline(x, y, BUTTON_W, 16, enabled ? 0xFF4A0A06 : 0x60806A50);
		if (enabled) {
			g.fill(x + 1, y + 1, x + BUTTON_W - 1, y + 2, 0x40FFFFFF);
		}
		centred(g, Component.literal(label), x + BUTTON_W / 2, y + 4, enabled ? JournalScreen.PARCHMENT : JournalScreen.DIM);
		return over;
	}

	/** The places, grouped (in the server's order, the rim inward), nearest first in each group, narrowed by the search. */
	private List<Row> rows() {
		String q = query.trim().toLowerCase(Locale.ROOT);
		List<String> groups = new ArrayList<>();
		for (Place p : places) {
			if (!groups.contains(p.group)) {
				groups.add(p.group);
			}
		}
		List<Row> out = new ArrayList<>();
		for (String group : groups) {
			List<Place> in = new ArrayList<>();
			for (Place p : places) {
				if (p.group.equals(group) && (q.isEmpty() || (p.title + " " + p.place + " " + p.group).toLowerCase(Locale.ROOT).contains(q))) {
					in.add(p);
				}
			}
			if (in.isEmpty()) {
				continue;
			}
			in.sort((a, b) -> Double.compare(distance(a), distance(b)));
			out.add(new Row(group, null));
			for (Place p : in) {
				out.add(new Row(null, p));
			}
		}
		return out;
	}

	/** How far away a place is, or infinity in another realm. */
	private double distance(Place p) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || !player.level().dimension().identifier().toString().equals(p.dimension)) {
			return Double.POSITIVE_INFINITY;
		}
		double dx = p.x + 0.5 - player.getX();
		double dz = p.z + 0.5 - player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	private String away(Place p) {
		double d = distance(p);
		if (Double.isInfinite(d)) {
			return "another realm";
		}
		LocalPlayer player = Minecraft.getInstance().player;
		int octant = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(p.z + 0.5 - player.getZ(), p.x + 0.5 - player.getX())) / 45), 8);
		return (d < 1000 ? (int) d + " m " : String.format(Locale.ROOT, "%.1f km ", d / 1000)) + DIRECTIONS[octant];
	}

	private List<Component> travel(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int wait = state.number(4);
		if (wait > 0) {
			centred(g, Component.literal("You can travel again in " + wait + " s (the Rests of a circle your side holds are free)"),
					(pageX0() + pageX1()) / 2, contentTop() + 18, 0xFFB01810);
		}
		List<Row> rows = rows();
		int visible = (listBottom() - listTop()) / ROW;
		scroll = Maths.clamp(scroll, 0, Math.max(0, rows.size() - visible));
		if (rows.isEmpty()) {
			centred(g, Component.literal(places.isEmpty() ? "You haven't found anywhere to travel to yet." : "No place matches \"" + query.trim() + "\"."),
					(pageX0() + pageX1()) / 2, listTop() + 14, JournalScreen.DIM);
			if (places.size() <= 1) {
				centred(g, Component.literal("Find a Virgil's Rest (the safe camp where the ramp comes down into each circle)"),
						(pageX0() + pageX1()) / 2, listTop() + 30, JournalScreen.DIM);
				centred(g, Component.literal("to unlock travelling there from any Blood Altar."), (pageX0() + pageX1()) / 2, listTop() + 41, JournalScreen.DIM);
			}
			return null;
		}
		List<Component> tooltip = null;
		int rx0 = pageX0() + 16;
		int rx1 = pageX1() - 16;
		for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
			Row row = rows.get(scroll + i);
			int y = listTop() + i * ROW;
			if (row.heading != null) {
				Component heading = Component.literal(row.heading.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD);
				g.text(font, heading, rx0 + 2, y + 8, JournalScreen.HEADING, false);
				g.fill(rx0 + 2, y + 17, rx0 + 2 + font.width(heading), y + 18, 0x606E0E08);
				continue;
			}
			Place p = row.place;
			boolean hover = mouseX >= rx0 && mouseX < rx1 && mouseY >= y && mouseY < y + ROW;
			if (hover) {
				g.fill(rx0, y, rx1, y + ROW, 0x30A82418);
			}
			g.item(p.icon, rx0 + 4, y + 2);
			String far = away(p);
			int farW = font.width(far);
			int textW = rx1 - 8 - farW - (rx0 + 26) - 8;
			String title = p.place.isEmpty() ? p.title : p.title + "  (" + p.place + ")";
			g.text(font, font.plainSubstrByWidth(title, textW), rx0 + 26, y + 6, hover ? JournalScreen.TITLE : JournalScreen.TEXT, false);
			g.text(font, far, rx1 - 8 - farW, y + 6, JournalScreen.DIM, false);
			if (hover) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal(p.title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
				if (!p.place.isEmpty()) {
					tooltip.add(Component.literal(p.place).withStyle(ChatFormatting.DARK_AQUA));
				}
				tooltip.add(Component.literal(p.x + ", " + p.y + ", " + p.z + "  (" + far + ")").withStyle(ChatFormatting.GRAY));
				tooltip.add(wait > 0 ? Component.literal("You can travel again in " + wait + " s").withStyle(ChatFormatting.RED)
						: Component.literal("Click to travel").withStyle(ChatFormatting.YELLOW));
			}
		}
		JournalScreen.scrollbar(g, pageX1() - 10, listTop(), visible * ROW, scroll, visible, rows.size());
		return tooltip;
	}

	private List<Component> ghosts(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int mid = (pageX0() + pageX1()) / 2;
		int cost = state.number(5);
		if (ghosts.isEmpty()) {
			centred(g, Component.literal("No ghosts are waiting to be revived."), mid, listTop() + 14, JournalScreen.TEXT);
			centred(g, Component.literal("Players who lose their last heart become ghosts. Bring one back"), mid, listTop() + 32, JournalScreen.DIM);
			centred(g, Component.literal("here for " + cost + " Blood Hearts: they return on this altar with " + state.number(6) + " hearts."),
					mid, listTop() + 43, JournalScreen.DIM);
			return null;
		}
		centred(g, Component.literal("Reviving costs " + cost + " Blood Hearts; they return on this altar with " + state.number(6) + " hearts."),
				mid, listTop() + 2, JournalScreen.DIM);
		int top = listTop() + 14;
		int step = ROW + 4;
		int visible = (listBottom() - top) / step;
		scroll = Maths.clamp(scroll, 0, Math.max(0, ghosts.size() - visible));
		boolean afford = state.number(1) >= cost;
		List<Component> tooltip = null;
		int rx0 = pageX0() + 16;
		int rx1 = pageX1() - 16;
		for (int i = 0; i < visible && scroll + i < ghosts.size(); i++) {
			Ghost ghost = ghosts.get(scroll + i);
			int y = top + i * step;
			g.fill(rx0, y, rx1, y + ROW, 0x24A88A58);
			g.item(ghost.head, rx0 + 4, y + 2);
			g.text(font, ghost.name, rx0 + 26, y + 6, JournalScreen.TEXT, false);
			if (button(g, rx1 - BUTTON_W - 4, y + 2, "Revive", afford, mouseX, mouseY) && !afford) {
				tooltip = List.of(Component.literal("You need " + cost + " Blood Hearts (you carry " + state.number(1) + ")").withStyle(ChatFormatting.RED),
						Component.literal("Get them with /withdraw, by combining Blood Fragments, or from kills.").withStyle(ChatFormatting.GRAY));
			}
		}
		JournalScreen.scrollbar(g, pageX1() - 10, top, visible * step, scroll, visible, ghosts.size());
		return tooltip;
	}

	private void centred(GuiGraphicsExtractor g, Component text, int x, int y, int colour) {
		g.text(font, text, x - font.width(text) / 2, y, colour, false);
	}

	// ------------------------------------------------------------------ input

	private void send(String action, String arg) {
		ClientPlayNetworking.send(new AltarActionPayload(state.altar(), action, arg));
	}

	private void open(Tab t) {
		if (t != tab) {
			tab = t;
			scroll = 0;
			search.visible = t == Tab.TRAVEL;
			if (t == Tab.TRAVEL) {
				setFocused(search);
			} else {
				search.setFocused(false);
				setFocused(null);
			}
		}
	}

	/** Turns to a tab (0 the altar, 1 travel, 2 ghosts), for the client tests. */
	public void showTab(int page) {
		open(Tab.values()[Maths.clamp(page, 0, 2)]);
	}

	private void travelTo(Place p) {
		send("travel", p.id);
		onClose();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		List<Tab> shown = shownTabs();
		int tw = (pageX1() - pageX0() - 40) / shown.size();
		if (my >= tabsTop() && my < tabsTop() + 16) {
			for (int i = 0; i < shown.size(); i++) {
				int tx = pageX0() + 20 + i * tw;
				if (mx >= tx && mx < tx + tw - 4) {
					open(shown.get(i));
					return true;
				}
			}
		}
		int rx1 = pageX1() - 16;
		switch (tab) {
			case ALTAR -> {
				int i = (int) ((my - listTop()) / CARD);
				int bx = rx1 - BUTTON_W - 6;
				if (my >= listTop() && i >= 0 && scroll + i < actions.size()) {
					int by = listTop() + i * CARD + 10;
					Action act = actions.get(scroll + i);
					if (act.enabled && mx >= bx && mx < bx + BUTTON_W && my >= by && my < by + 16) {
						send(act.id, "");
						return true;
					}
				}
			}
			case TRAVEL -> {
				if (my >= listTop() && my < listBottom() && mx >= pageX0() + 16 && mx < rx1) {
					int i = (int) ((my - listTop()) / ROW);
					List<Row> rows = rows();
					if (scroll + i < rows.size() && rows.get(scroll + i).place != null) {
						travelTo(rows.get(scroll + i).place);
						return true;
					}
				}
			}
			case GHOSTS -> {
				int top = listTop() + 14;
				int step = ROW + 4;
				int i = (int) ((my - top) / step);
				int bx = rx1 - BUTTON_W - 4;
				if (my >= top && i >= 0 && scroll + i < ghosts.size() && state.number(1) >= state.number(5)) {
					int by = top + i * step + 2;
					if (mx >= bx && mx < bx + BUTTON_W && my >= by && my < by + 16) {
						send("revive", ghosts.get(scroll + i).id.toString());
						return true;
					}
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll -= (int) Math.signum(scrollY) * (tab == Tab.TRAVEL ? 3 : 1);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_TAB) {
			List<Tab> shown = shownTabs();
			open(shown.get((shown.indexOf(tab) + 1) % shown.size()));
			return true;
		}
		if (tab == Tab.TRAVEL && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
			for (Row row : rows()) {
				if (row.place != null) {
					travelTo(row.place);
					return true;
				}
			}
			return true;
		}
		if (search.isFocused() && event.key() != InputConstants.KEY_ESCAPE) {
			return search.keyPressed(event) || super.keyPressed(event);
		}
		if (event.isUp() || event.isDown()) {
			scroll += event.isUp() ? -1 : 1;
			return true;
		}
		return super.keyPressed(event);
	}
}
