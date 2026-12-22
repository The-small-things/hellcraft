package net.thesmallthings.hellcraft.client.nav;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.blood.Guide;
import net.thesmallthings.hellcraft.codex.Codex;
import net.thesmallthings.hellcraft.hazard.guardian.Guardian;
import net.thesmallthings.hellcraft.util.Maths;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Navigation;
import net.thesmallthings.hellcraft.world.ShrineSites;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Pilgrim's Journal (J), drawn as an open book: a leather cover and two parchment pages. The left page is the table of
 * contents ("Here and now", then the Codex entries met so far, then the Pilgrim's Guide with this server's numbers,
 * JournalPayload), a red ribbon marking the open page; the right page is that page, in ink, with a scrollbar and arrows to
 * turn to the next. Every page has an icon in the contents and its pictures, large, under its title (JournalIcons). Left and
 * right turn the pages, up and down (or the wheel) scroll, J closes it.
 * <p>
 * Two bookmarks stand up from the top of the cover: the Journal itself, and Virgil's Help ({@link JournalHelp}): every
 * command by what it is for, with buttons and boxes on each page to run them, and the server's answers at the foot of the page.
 */
public class JournalScreen extends Screen {
	// ink on parchment
	static final int TITLE = 0xFF6E0E08;
	static final int HEADING = 0xFF6E0E08;
	static final int TEXT = 0xFF3A2414;
	static final int DIM = 0xFF8A7458;
	static final int PARCHMENT = 0xFFEADFC3;
	static final int PARCHMENT_DARK = 0xFFD6C49C;
	static final int LEATHER = 0xFF551810;
	static final int LEATHER_DARK = 0xFF2A0A06;
	static final int GOLD = 0xFFC09040;
	static final int RIBBON = 0xFFA82418;
	private static final int ROW = 18;
	private static final int LINE = 10;
	private static final String[] DIRECTIONS = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};

	/** The open page: 0 is "Where you are", then the Codex entries, then the Guide's pages. Kept between openings. */
	private static int selected;

	/** The bookmarks: the Journal's pages, or Virgil's Help. Kept between openings. */
	public enum Tab {
		JOURNAL("Journal"), HELP("Virgil's Help");

		final String label;

		Tab(String label) {
			this.label = label;
		}
	}

	private static Tab tab = Tab.JOURNAL;
	/** The open page of Virgil's Help (a topic). Kept between openings. */
	private static int topic;
	private static final int TAB_H = 14;

	/** Virgil's Help: the open topic's buttons and boxes, the button pressed once of one that asks to be sure, and where the text starts. */
	private final java.util.Map<JournalHelp.Action, net.minecraft.client.gui.components.Button> buttons = new java.util.LinkedHashMap<>();
	private final java.util.Map<JournalHelp.Action, java.util.Map<String, EditBox>> boxes = new java.util.LinkedHashMap<>();
	private final java.util.Map<EditBox, JournalHelp.Field> boxFields = new java.util.HashMap<>();
	private JournalHelp.Action armed;
	private long armedAt;
	private int panelBottom;

	private int bookX;
	private int bookY;
	private int bookW;
	private int bookH;
	private int listScroll;
	private int textScroll;
	/** The search over the contents (3.7): page titles and every word on the pages. Kept between openings. */
	private static String query = "";
	private EditBox search;

	/** A line of the open page, already wrapped. */
	private record Line(FormattedCharSequence text, int colour) {
	}

	/** A row of the table of contents: a section's heading, or a page (its number in the Journal) with its icon. */
	private record Row(String text, int page, boolean heading, ItemStack icon) {
	}

	public JournalScreen() {
		super(Component.literal("Pilgrim's Journal"));
	}

	/** Opens the Journal with a search typed in (for the client tests). */
	public static JournalScreen searching(String text) {
		tab = Tab.JOURNAL;
		query = text;
		return new JournalScreen();
	}

	/** Opens the Journal at a page (for the client tests). */
	public static JournalScreen at(int page) {
		tab = Tab.JOURNAL;
		selected = page;
		return new JournalScreen();
	}

	/** Opens Virgil's Help at a topic (for the client tests). */
	public static JournalScreen help(int page) {
		tab = Tab.HELP;
		topic = page;
		return new JournalScreen();
	}

	/** For the client tests: the open topic's buttons' labels, in order. */
	public List<String> helpButtons() {
		List<String> out = new ArrayList<>();
		buttons.values().forEach(b -> out.add(b.getMessage().getString()));
		return out;
	}

	/** For the client tests: presses the open topic's button with this label (as a click would); whether there was one. */
	public boolean pressHelp(String label) {
		for (JournalHelp.Action action : buttons.keySet()) {
			if (action.text().equals(label)) {
				press(action);
				return true;
			}
		}
		return false;
	}

	/** Turns to the Pilgrim's Guide (its first page), from Virgil's Help. */
	static void openGuide() {
		tab = Tab.JOURNAL;
		selected = Math.min(1 + ClientNav.codex().size(), Math.max(0, ClientNav.codex().size() + ClientNav.pages().size()));
		net.minecraft.client.Minecraft.getInstance().gui.setScreen(new JournalScreen());
	}

	/** The minimap's settings, coming back to the Journal when they close. */
	static void openSoundSettings() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		mc.gui.setScreen(new net.thesmallthings.hellcraft.client.settings.SoundSettingsScreen(mc.gui.screen()));
	}

	static void openMinimapSettings() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		mc.gui.setScreen(new net.thesmallthings.hellcraft.client.hud.MinimapScreen(mc.gui.screen()));
	}

	@Override
	protected void init() {
		bookW = Math.min(width - 12, 760);
		// room above the cover for the bookmarks
		bookH = Math.min(height - 12 - TAB_H, 460);
		bookX = (width - bookW) / 2;
		bookY = (height - bookH + TAB_H) / 2;
		selected = Maths.clamp(selected, 0, pageCount() - 1);
		buttons.clear();
		boxes.clear();
		boxFields.clear();
		search = null;
		if (tab == Tab.HELP) {
			initHelp();
			return;
		}
		search = new EditBox(font, leftPageX() + 14, pageTop() + 27, spine() - 26 - (leftPageX() + 14), 14, Component.literal("Search"));
		search.setMaxLength(40);
		search.setValue(query);
		search.setHint(Component.literal("Search the Journal").withColor(DIM));
		search.setResponder(text -> {
			query = text;
			listScroll = 0;
		});
		addRenderableWidget(search);
		reveal();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int pageCount() {
		return 1 + ClientNav.codex().size() + ClientNav.pages().size();
	}

	/** The table of contents, in sections, narrowed by the search: a section whose pages all miss is left out. */
	private List<Row> index() {
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) {
			return allRows();
		}
		List<Row> out = new ArrayList<>();
		Row heading = null;
		for (Row row : allRows()) {
			if (row.heading) {
				heading = row;
			} else if (row.text.toLowerCase(Locale.ROOT).contains(q) || pageText(row.page).contains(q)) {
				if (heading != null) {
					out.add(heading);
					heading = null;
				}
				out.add(row);
			}
		}
		if (out.isEmpty()) {
			out.add(new Row("Nothing matches \"" + query.trim() + "\"", -1, true, ItemStack.EMPTY));
		}
		return out;
	}

	/** A page's words, lower case, for the search. */
	private static String pageText(int page) {
		StringBuilder out = new StringBuilder();
		List<Codex.Entry> codex = ClientNav.codex();
		if (page >= 1 && page <= codex.size()) {
			Codex.Entry e = codex.get(page - 1);
			out.append(e.title()).append(' ').append(e.subtitle()).append(' ').append(String.join(" ", e.who())).append(' ')
					.append(String.join(" ", e.fight())).append(' ').append(e.quote());
		} else if (page > codex.size()) {
			int guide = page - 1 - codex.size();
			if (guide < ClientNav.pages().size()) {
				Guide.Page p = ClientNav.pages().get(guide);
				out.append(p.title()).append(' ').append(String.join(" ", p.lines()));
			}
		}
		return out.toString().toLowerCase(Locale.ROOT);
	}

	private List<Row> allRows() {
		List<Row> rows = new ArrayList<>();
		rows.add(new Row("HERE AND NOW", -1, true, ItemStack.EMPTY));
		rows.add(new Row("Where you are", 0, false, first(icons(0))));
		List<Codex.Entry> codex = ClientNav.codex();
		if (!codex.isEmpty()) {
			rows.add(new Row("THE CODEX", -1, true, ItemStack.EMPTY));
			for (int i = 0; i < codex.size(); i++) {
				rows.add(new Row(capitalised(codex.get(i).title()), 1 + i, false, first(icons(1 + i))));
			}
		}
		List<Guide.Page> pages = ClientNav.pages();
		if (!pages.isEmpty()) {
			rows.add(new Row("THE PILGRIM'S GUIDE", -1, true, ItemStack.EMPTY));
			for (int i = 0; i < pages.size(); i++) {
				rows.add(new Row(capitalised(pages.get(i).title()), 1 + codex.size() + i, false, first(icons(1 + codex.size() + i))));
			}
		}
		return rows;
	}

	/** A page's pictures (JournalIcons): the items it's about, or something to know a Codex entry by. */
	private static List<ItemStack> icons(int page) {
		if (page == 0) {
			return JournalIcons.page("WHERE YOU ARE");
		}
		List<Codex.Entry> codex = ClientNav.codex();
		if (page <= codex.size()) {
			return JournalIcons.codex(codex.get(page - 1).id());
		}
		int guide = page - 1 - codex.size();
		return guide < ClientNav.pages().size() ? JournalIcons.page(ClientNav.pages().get(guide).title()) : List.of();
	}

	private static ItemStack first(List<ItemStack> icons) {
		return icons.isEmpty() ? ItemStack.EMPTY : icons.getFirst();
	}

	/** The open page's name, for the top of the right-hand page. */
	private String pageTitle() {
		if (selected == 0) {
			return "Where You Are";
		}
		List<Codex.Entry> codex = ClientNav.codex();
		if (selected <= codex.size()) {
			return capitalised(codex.get(selected - 1).title());
		}
		return capitalised(ClientNav.pages().get(selected - 1 - codex.size()).title());
	}

	// ------------------------------------------------------------------ the book's shape

	private int spine() {
		return bookX + bookW / 2;
	}

	private int pageTop() {
		return bookY + 10;
	}

	private int pageBottom() {
		return bookY + bookH - 10;
	}

	private int leftPageX() {
		return bookX + 12;
	}

	private int rightPageEnd() {
		return bookX + bookW - 12;
	}

	/** Where the right-hand page's text starts, and how wide it may be. */
	private int textX() {
		return spine() + 16;
	}

	private int textWidth() {
		return rightPageEnd() - 14 - textX();
	}

	private int listTop() {
		return pageTop() + 46;
	}

	private int listRows() {
		return (pageBottom() - 22 - listTop()) / ROW;
	}

	/** The plate of pictures under the right-hand page's title. */
	private int plateTop() {
		return pageTop() + 27;
	}

	private static final int PLATE_H = 42;

	private int textTop() {
		return pageTop() + 30 + (icons(selected).isEmpty() ? 0 : PLATE_H + 4);
	}

	private int textRows() {
		return (pageBottom() - 22 - textTop()) / LINE;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int mouseX = g.mouseX();
		int mouseY = g.mouseY();
		float a = g.partialTicks();
		book(g);
		tabs(g, mouseX, mouseY);
		if (tab == Tab.HELP) {
			renderHelp(g, mouseX, mouseY, a);
			return;
		}
		// the search box goes on the page
		super.extractRenderState(g);

		// the left page: the table of contents
		int lx = leftPageX();
		int lw = spine() - 8 - lx;
		centred(g, Component.literal("The Pilgrim's Journal").withStyle(ChatFormatting.BOLD), lx + lw / 2, pageTop() + 8, TITLE);
		rule(g, lx + 14, spine() - 22, pageTop() + 20);
		drawList(g, index(), selected, mouseX, mouseY);
		centred(g, Component.literal(search != null && search.isFocused() ? "Enter opens the first match   Esc closes" : "← → turn the page   J closes"), lx + lw / 2, pageBottom() - 12, DIM);

		// the right page: the open page
		int rx = spine() + 8;
		int rw = rightPageEnd() - rx;
		centred(g, Component.literal(font.plainSubstrByWidth(pageTitle(), rw - 30)).withStyle(ChatFormatting.BOLD), rx + rw / 2, pageTop() + 8, TITLE);
		rule(g, rx + 22, rightPageEnd() - 14, pageTop() + 20);
		plate(g, icons(selected), rx + rw / 2, mouseX, mouseY);
		List<Line> lines = lines();
		int textRows = textRows();
		textScroll = Maths.clamp(textScroll, 0, Math.max(0, lines.size() - textRows));
		for (int i = 0; i < textRows && textScroll + i < lines.size(); i++) {
			Line line = lines.get(textScroll + i);
			g.text(font, line.text, textX(), textTop() + 1 + i * LINE, line.colour, false);
		}
		scrollbar(g, rightPageEnd() - 8, textTop(), textRows * LINE, textScroll, textRows, lines.size());

		// turning the page
		int fy = pageBottom() - 12;
		String page = "page " + (selected + 1) + " of " + pageCount();
		centred(g, Component.literal(page), rx + rw / 2, fy, DIM);
		if (selected > 0) {
			boolean over = overPrev(mouseX, mouseY);
			g.text(font, "‹ Back", textX(), fy, over ? TITLE : TEXT, false);
		}
		if (selected < pageCount() - 1) {
			boolean over = overNext(mouseX, mouseY);
			String next = "Next ›";
			g.text(font, next, rightPageEnd() - 14 - font.width(next), fy, over ? TITLE : TEXT, false);
		}
	}

	/** The cover, the two pages and the shadow down the spine. */
	private void book(GuiGraphicsExtractor g) {
		int x0 = bookX;
		int y0 = bookY;
		int x1 = bookX + bookW;
		int y1 = bookY + bookH;
		// the leather cover, with a gold line round it and gold corners
		g.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, LEATHER_DARK);
		g.fill(x0, y0, x1, y1, LEATHER);
		g.outline(x0 + 3, y0 + 3, bookW - 6, bookH - 6, 0xFF7A4A20);
		for (int[] c : new int[][]{{x0 + 2, y0 + 2}, {x1 - 8, y0 + 2}, {x0 + 2, y1 - 8}, {x1 - 8, y1 - 8}}) {
			g.fill(c[0], c[1], c[0] + 6, c[1] + 6, GOLD);
			g.fill(c[0] + 1, c[1] + 1, c[0] + 5, c[1] + 5, 0xFF8A6020);
			g.fill(c[0] + 2, c[1] + 2, c[0] + 4, c[1] + 4, GOLD);
		}
		// the stack of pages under the open ones
		int px0 = leftPageX();
		int px1 = rightPageEnd();
		for (int k = 3; k >= 1; k--) {
			g.fill(px0 - k, pageTop() + k, px1 + k, pageBottom() + k, k % 2 == 0 ? 0xFFC8B48A : 0xFFE0D2B0);
		}
		// the two pages
		g.fill(px0, pageTop(), spine() - 1, pageBottom(), PARCHMENT);
		g.fill(spine() + 1, pageTop(), px1, pageBottom(), PARCHMENT);
		g.fill(spine() - 1, pageTop(), spine() + 1, pageBottom(), 0xFF8A7050);
		// the shadow where the pages curve into the spine, and their worn outer edges
		for (int i = 0; i < 12; i++) {
			int alpha = (int) (70 * Math.pow(1 - i / 12.0, 2));
			g.fill(spine() - 2 - i, pageTop(), spine() - 1 - i, pageBottom(), alpha << 24 | 0x5A3A18);
			g.fill(spine() + 1 + i, pageTop(), spine() + 2 + i, pageBottom(), alpha << 24 | 0x5A3A18);
		}
		for (int i = 0; i < 4; i++) {
			int alpha = 40 - i * 10;
			g.fill(px0 + i, pageTop(), px0 + i + 1, pageBottom(), alpha << 24 | 0x6A4A20);
			g.fill(px1 - i - 1, pageTop(), px1 - i, pageBottom(), alpha << 24 | 0x6A4A20);
			g.fill(px0, pageTop() + i, px1, pageTop() + i + 1, alpha << 24 | 0x6A4A20);
			g.fill(px0, pageBottom() - i - 1, px1, pageBottom() - i, alpha << 24 | 0x6A4A20);
		}
		// age: a few faint stains, always in the same places
		for (int k = 0; k < 18; k++) {
			long h = (k + 1) * 0x9E3779B97F4A7C15L;
			int sx = px0 + 6 + (int) Math.floorMod(h >>> 13, (long) Math.max(1, px1 - px0 - 12));
			int sy = pageTop() + 6 + (int) Math.floorMod(h >>> 37, (long) Math.max(1, pageBottom() - pageTop() - 12));
			int r = 2 + (int) Math.floorMod(h >>> 51, 4L);
			g.fill(sx - r, sy - r / 2, sx + r, sy + r / 2, 0x0C6A4A20);
			g.fill(sx - r / 2, sy - r, sx + r / 2, sy + r, 0x0C6A4A20);
		}
		g.fill(px0, pageBottom() - 1, px1, pageBottom(), PARCHMENT_DARK);
	}

	/** The page's pictures, drawn large on a darker inset of the page, centred on x; hover one for its tooltip. */
	private void plate(GuiGraphicsExtractor g, List<ItemStack> icons, int x, int mouseX, int mouseY) {
		if (icons.isEmpty()) {
			return;
		}
		int step = 40;
		int w = icons.size() * step + 8;
		int x0 = x - w / 2;
		int y0 = plateTop();
		g.fill(x0, y0, x0 + w, y0 + PLATE_H, 0x40A88A58);
		g.outline(x0, y0, w, PLATE_H, 0x808E6A40);
		g.outline(x0 + 2, y0 + 2, w - 4, PLATE_H - 4, 0x408E6A40);
		ItemStack hovered = null;
		for (int i = 0; i < icons.size(); i++) {
			int ix = x0 + 8 + i * step;
			int iy = y0 + 5;
			// a faint shadow under each, as if drawn on the page
			g.fill(ix + 4, iy + 29, ix + 28, iy + 31, 0x206A4A20);
			g.pose().pushMatrix();
			g.pose().translate(ix, iy);
			g.pose().scale(2, 2);
			g.item(icons.get(i), 0, 0);
			g.pose().popMatrix();
			if (mouseX >= ix && mouseX < ix + 32 && mouseY >= iy && mouseY < iy + 32) {
				hovered = icons.get(i);
			}
		}
		if (hovered != null) {
			g.setTooltipForNextFrame(font, hovered, mouseX, mouseY);
		}
	}

	/** Text centred on x, in ink: no drop shadow, which smudges dark text on parchment. */
	private void centred(GuiGraphicsExtractor g, Component text, int x, int y, int colour) {
		g.text(font, text, x - font.width(text) / 2, y, colour, false);
	}

	/** A thin red rule with a diamond in the middle, under a page's title. */
	static void rule(GuiGraphicsExtractor g, int x0, int x1, int y) {
		int mid = (x0 + x1) / 2;
		g.fill(x0, y, mid - 4, y + 1, 0xA08E1C12);
		g.fill(mid + 5, y, x1, y + 1, 0xA08E1C12);
		CompassHud.diamond(g, mid, y, HEADING);
	}

	/** A slim scrollbar, when there's more than fits. */
	static void scrollbar(GuiGraphicsExtractor g, int x, int y, int height, int scroll, int visible, int total) {
		if (total <= visible) {
			return;
		}
		g.fill(x, y, x + 2, y + height, 0x306A4A20);
		int thumb = Math.max(8, height * visible / total);
		int at = y + (height - thumb) * scroll / Math.max(1, total - visible);
		g.fill(x, at, x + 2, at + thumb, 0xC08E1C12);
	}

	private boolean overPrev(double mouseX, double mouseY) {
		int fy = pageBottom() - 12;
		return selected > 0 && mouseX >= textX() - 2 && mouseX < textX() + font.width("‹ Back") + 2 && mouseY >= fy - 2 && mouseY < fy + 10;
	}

	private boolean overNext(double mouseX, double mouseY) {
		int fy = pageBottom() - 12;
		int w = font.width("Next ›");
		int x = rightPageEnd() - 14 - w;
		return selected < pageCount() - 1 && mouseX >= x - 2 && mouseX < x + w + 2 && mouseY >= fy - 2 && mouseY < fy + 10;
	}

	private void turn(int page) {
		int to = Maths.clamp(page, 0, pageCount() - 1);
		if (to != selected) {
			selected = to;
			textScroll = 0;
			reveal();
		}
	}

	/** Scrolls the table of contents so the open page's row is in view. */
	private void reveal() {
		List<Row> rows = index();
		for (int i = 0; i < rows.size(); i++) {
			if (rows.get(i).page == selected) {
				if (i < listScroll) {
					listScroll = i;
				} else if (i >= listScroll + listRows()) {
					listScroll = i - listRows() + 1;
				}
			}
		}
	}

	private List<Line> lines() {
		List<Line> out = new ArrayList<>();
		if (selected == 0) {
			for (Line line : now()) {
				out.add(line);
			}
			return out;
		}
		List<Codex.Entry> codex = ClientNav.codex();
		if (selected <= codex.size()) {
			codexPage(out, codex.get(selected - 1));
			return out;
		}
		Guide.Page page = ClientNav.pages().get(selected - 1 - codex.size());
		for (String line : page.lines()) {
			wrap(out, line, TEXT);
		}
		return out;
	}

	/** A Codex entry: who it is, how to fight it, and Dante's words. */
	private void codexPage(List<Line> out, Codex.Entry entry) {
		wrap(out, entry.subtitle().toUpperCase(java.util.Locale.ROOT), HEADING);
		out.add(new Line(FormattedCharSequence.EMPTY, TEXT));
		for (String line : entry.who()) {
			wrap(out, line, TEXT);
		}
		if (entry == Codex.EMPEROR || entry.id().equals(Codex.EMPEROR.id())) {
			// the Emperor's page fills in, one piece for each guardian beaten (L1)
			int known = 0;
			for (Codex.Rumour r : Codex.RUMOURS) {
				out.add(new Line(FormattedCharSequence.EMPTY, TEXT));
				if (ClientNav.beaten(r.guardian())) {
					wrap(out, r.piece(), TEXT);
					known++;
				} else {
					wrap(out, "· Beat " + guardianTitle(r.guardian()) + " to learn what they know of him.", DIM);
				}
			}
			out.add(new Line(FormattedCharSequence.EMPTY, TEXT));
			wrap(out, known + " of " + Codex.RUMOURS.size() + " pieces.", DIM);
			wrap(out, "\"" + entry.quote() + "\"", DIM);
			wrap(out, "  (" + entry.source() + ")", DIM);
			return;
		}
		out.add(new Line(FormattedCharSequence.EMPTY, TEXT));
		wrap(out, "HOW TO FIGHT", HEADING);
		for (String line : entry.fight()) {
			wrap(out, "· " + line, TEXT);
		}
		out.add(new Line(FormattedCharSequence.EMPTY, TEXT));
		wrap(out, "\"" + entry.quote() + "\"", DIM);
		wrap(out, "  (" + entry.source() + ")", DIM);
	}

	private static String guardianTitle(String id) {
		net.thesmallthings.hellcraft.hazard.guardian.Guardian g = net.thesmallthings.hellcraft.hazard.guardian.Guardian.byId(id);
		return g == null ? id : g.title;
	}

	/** "THE CIRCLES" -> "The Circles" (small words stay small). */
	private static String capitalised(String title) {
		StringBuilder out = new StringBuilder();
		String[] words = title.toLowerCase(java.util.Locale.ROOT).split(" ");
		for (int i = 0; i < words.length; i++) {
			String w = words[i];
			boolean small = i > 0 && List.of("of", "the", "a", "an", "and", "in", "to", "on", "at").contains(w);
			out.append(i > 0 ? " " : "").append(w.isEmpty() || small ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1));
		}
		return out.toString();
	}

	private void wrap(List<Line> out, String text, int colour) {
		if (text.isEmpty()) {
			out.add(new Line(FormattedCharSequence.EMPTY, colour));
			return;
		}
		Style style = colour == HEADING ? Style.EMPTY.withBold(true) : Style.EMPTY;
		for (FormattedCharSequence part : font.split(FormattedText.of(text, style), textWidth())) {
			out.add(new Line(part, colour));
		}
	}

	/** "Where you are": the place, the goal, the next step, the nearest Rest and the guardians. */
	private List<Line> now() {
		List<Line> out = new ArrayList<>();
		LocalPlayer player = minecraft.player;
		if (player == null) {
			return out;
		}
		double x = player.getX();
		double z = player.getZ();
		if (!ClientNav.inferno()) {
			wrap(out, "WHERE YOU ARE", HEADING);
			wrap(out, "This world isn't the Inferno, so there is no way down to follow. The Guide's pages still apply.", TEXT);
			return out;
		}
		wrap(out, "WHERE YOU ARE", HEADING);
		if (ClientNav.inHell(minecraft)) {
			Circle circle = InfernoGeometry.circleAt(x, z);
			String depth = circle.depth() > 0 ? " (circle " + circle.depth() + " of 9)" : "";
			wrap(out, InfernoGeometry.regionName(x, z) + depth, TEXT);
			wrap(out, circle.rule(), DIM);
			wrap(out, "Bring: " + circle.gear(), DIM);
		} else if (minecraft.level.dimension() == Level.NETHER) {
			wrap(out, "The Forge of Dis (the Nether). The compass and the Map of Hell work back in Hell itself.", TEXT);
		} else if (minecraft.level.dimension() == Level.END) {
			wrap(out, "Paradiso (the End). The compass and the Map of Hell work back in Hell itself.", TEXT);
		} else {
			wrap(out, "Somewhere outside Hell.", TEXT);
		}
		out.add(new Line(FormattedCharSequence.EMPTY, TEXT));

		wrap(out, "YOUR GOAL", HEADING);
		wrap(out, ClientNav.beaten("lucifer")
				? "Lucifer is beaten. Climb out of Hell and rise to Paradiso (see THE CLIMB OUT)."
				: "Go down through the nine circles to the pit at the centre of the world (0, 0), and defeat Lucifer.", TEXT);
		out.add(new Line(FormattedCharSequence.EMPTY, TEXT));

		if (ClientNav.inHell(minecraft)) {
			wrap(out, "NEXT STEP", HEADING);
			Navigation.Target next = Navigation.wayDown(x, z);
			wrap(out, step(next, x, z), TEXT);
			wrap(out, (net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "The red arrow on your compass points there. The roads (north, south, east and west) lead all the way down." : "The red arrow on your compass points there."), DIM);
			out.add(new Line(FormattedCharSequence.EMPTY, TEXT));

			ShrineSites.Site rest = ShrineSites.nearest(x, z);
			if (rest != null) {
				wrap(out, "NEAREST VIRGIL'S REST", HEADING);
				boolean found = ClientNav.found(rest.id());
				wrap(out, (ClientNav.restName(rest.id()) != null ? ClientNav.restName(rest.id()) : rest.label()) + ": " + away(x, z, rest.x() + 0.5, rest.z() + 0.5) + ". "
						+ (found ? "Found: you can travel back to it from any Blood Altar." : "Not found yet: step into its ring to remember it."), TEXT);
				wrap(out, ClientNav.foundCount() + " of " + ShrineSites.all().size() + " Rests found. Press M for the Map of Hell.", DIM);
				out.add(new Line(FormattedCharSequence.EMPTY, TEXT));
			}
		}

		String pilgrimage = net.thesmallthings.hellcraft.client.PilgrimHud.summary();
		if (pilgrimage != null) {
			wrap(out, "YOUR PILGRIMAGE", HEADING);
			wrap(out, pilgrimage + ". Reach Purgatory without dying. /pilgrimage abandon gives it up.", TEXT);
			out.add(new Line(FormattedCharSequence.EMPTY, TEXT));
		}
		wrap(out, "SECRET WAYS", HEADING);
		wrap(out, "Secret ways found: " + SecretMarks.count() + " of " + net.thesmallthings.hellcraft.world.SecretWays.count()
				+ (net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? ". Hidden shortcuts off the roads, one circle down each; found ones are on the Map of Hell." : ". Hidden shortcuts, one circle down each; found ones are on the Map of Hell."), SecretMarks.count() > 0 ? TEXT : DIM);
		out.add(new Line(FormattedCharSequence.EMPTY, TEXT));

		wrap(out, "GUARDIANS", HEADING);
		wrap(out, "Each has four lairs in its circle, one in each quarter of Hell: fight it in whichever is nearest (the Map of Hell shows "
				+ "them). None of them blocks the way down.", DIM);
		for (Guardian guardian : Guardian.values()) {
			boolean beaten = ClientNav.beaten(guardian.id());
			wrap(out, (beaten ? "✔ " : "· ") + guardian.title + ", " + guardian.subtitle + (beaten ? ": beaten" : ""), beaten ? DIM : TEXT);
		}
		return out;
	}

	/** One plain sentence: which way, how far, and what you'll find there. */
	static String step(Navigation.Target next, double x, double z) {
		String away = away(x, z, next.x(), next.z());
		return switch (next.label()) {
			case "Lucifer's pit" -> "Lucifer's pit is " + away + ". This is the bottom of Hell.";
			case "Gate of Hell" -> "Go " + away + (net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? " to the nearest Gate of Hell, then follow the road to the shore of Acheron." : " to the nearest Gate of Hell, then on to the shore of Acheron.");
			case "Gate of Dis" -> "Go " + away + (net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? " to a gate in the Walls of Dis. The causeways on the roads cross the marsh." : " to a gate in the Walls of Dis. The causeways due east, south, west and north cross the marsh.");
			case "The Spine" -> "Go " + away + " to the top of a Spine: a long stair down to the ice.";
			default -> "Go " + away + " to the nearest way down: a ramp into " + below(next) + ".";
		};
	}

	/** The region just below a way down. */
	private static String below(Navigation.Target way) {
		double r = Math.sqrt(way.x() * way.x() + way.z() * way.z());
		double f = Math.max(0, r - 80) / Math.max(1, r);
		return InfernoGeometry.regionName(way.x() * f, way.z() * f);
	}

	/** "340 m north-east" (or "here"). */
	static String away(double fromX, double fromZ, double x, double z) {
		double dx = x - fromX;
		double dz = z - fromZ;
		double d = Math.sqrt(dx * dx + dz * dz);
		if (d < 8) {
			return "right here";
		}
		int octant = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dz, dx)) / 45), 8);
		return (d < 1000 ? (int) d + " m " : String.format("%.1f km ", d / 1000)) + DIRECTIONS[octant];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		Tab clicked = tabAt(event.x(), event.y());
		if (clicked != null) {
			if (clicked != tab) {
				tab = clicked;
				textScroll = 0;
				listScroll = 0;
				rebuildWidgets();
			}
			return true;
		}
		if (tab == Tab.HELP) {
			return helpClicked(event, doubleClick);
		}
		if (overPrev(event.x(), event.y())) {
			turn(selected - 1);
			return true;
		}
		if (overNext(event.x(), event.y())) {
			turn(selected + 1);
			return true;
		}
		if (event.x() >= leftPageX() && event.x() < spine() - 12 && event.y() >= listTop()) {
			int row = (int) ((event.y() - listTop()) / ROW);
			List<Row> rows = index();
			int index = listScroll + row;
			if (row < listRows() && index < rows.size() && !rows.get(index).heading) {
				selected = rows.get(index).page;
				textScroll = 0;
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (tab == Tab.HELP && mouseX < spine()) {
			listScroll -= (int) Math.signum(scrollY);
			return true;
		}
		if (mouseX < spine()) {
			listScroll -= (int) Math.signum(scrollY);
		} else {
			textScroll -= (int) Math.signum(scrollY) * 3;
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (tab == Tab.HELP) {
			return helpKey(event);
		}
		if (search != null && search.isFocused()) {
			if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
				for (Row row : index()) {
					if (!row.heading) {
						turn(row.page);
						break;
					}
				}
				search.setFocused(false);
				setFocused(null);
				return true;
			}
			if (event.key() != InputConstants.KEY_ESCAPE) {
				return search.keyPressed(event) || super.keyPressed(event);
			}
		}
		if (NavKeys.JOURNAL.matches(event)) {
			onClose();
			return true;
		}
		if (event.isLeft()) {
			turn(selected - 1);
			return true;
		}
		if (event.isRight()) {
			turn(selected + 1);
			return true;
		}
		if (event.isUp() || event.isDown()) {
			textScroll += event.isUp() ? -1 : 1;
			return true;
		}
		if (event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN) {
			textScroll += (event.key() == InputConstants.KEY_PAGEUP ? -1 : 1) * Math.max(1, textRows() - 2);
			return true;
		}
		return super.keyPressed(event);
	}

	// ------------------------------------------------------------------ the bookmarks

	/** A bookmark's box: x, y, width (they stand on the cover's top edge, over the left page). */
	private int[] tabBox(Tab t) {
		int x = leftPageX() + 8;
		for (Tab o : Tab.values()) {
			int w = font.width(o.label) + 16;
			if (o == t) {
				return new int[]{x, bookY - TAB_H, w};
			}
			x += w + 4;
		}
		return new int[]{x, bookY - TAB_H, 0};
	}

	private Tab tabAt(double mx, double my) {
		for (Tab t : Tab.values()) {
			int[] b = tabBox(t);
			if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + TAB_H + 2) {
				return t;
			}
		}
		return null;
	}

	/** The bookmarks: leather tabs, the open one parchment-coloured and joined to the page. */
	private void tabs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		for (Tab t : Tab.values()) {
			int[] b = tabBox(t);
			boolean open = t == tab;
			boolean hover = !open && tabAt(mouseX, mouseY) == t;
			int y0 = b[1] + (open ? 0 : 2);
			g.fill(b[0] - 1, y0 - 1, b[0] + b[2] + 1, bookY + 2, LEATHER_DARK);
			g.fill(b[0], y0, b[0] + b[2], bookY + 2, open ? RIBBON : hover ? 0xFF7A2418 : LEATHER);
			g.fill(b[0] + 2, y0 + 2, b[0] + b[2] - 2, y0 + 3, open ? 0x60FFFFFF : 0x30FFFFFF);
			g.text(font, t.label, b[0] + 8, y0 + 4, open ? 0xFFF4E4C0 : 0xFFD8B890, false);
		}
	}

	// ------------------------------------------------------------------ Virgil's Help

	private List<Row> helpRows() {
		List<Row> rows = new ArrayList<>();
		String section = null;
		List<JournalHelp.Topic> topics = JournalHelp.topics();
		for (int i = 0; i < topics.size(); i++) {
			JournalHelp.Topic t = topics.get(i);
			if (!t.section().equals(section)) {
				section = t.section();
				rows.add(new Row(section, -1, true, ItemStack.EMPTY));
			}
			rows.add(new Row(t.title(), i, false, t.icon()));
		}
		return rows;
	}

	private JournalHelp.Topic currentTopic() {
		List<JournalHelp.Topic> topics = JournalHelp.topics();
		topic = Maths.clamp(topic, 0, topics.size() - 1);
		return topics.get(topic);
	}

	/** The open topic's buttons (in a flow) and its rows of boxes, each row's button at its right. */
	private void initHelp() {
		JournalHelp.refresh();
		armed = null;
		JournalHelp.Topic t = currentTopic();
		int x0 = textX();
		int x1 = textX() + textWidth();
		int y = pageTop() + 30;
		int x = x0;
		boolean flow = false;
		for (JournalHelp.Action action : t.actions()) {
			if (!action.fields().isEmpty()) {
				continue;
			}
			int w = Math.min(textWidth(), font.width(action.text()) + 14);
			if (x + w > x1 && x > x0) {
				x = x0;
				y += 19;
			}
			net.minecraft.client.gui.components.Button b = net.minecraft.client.gui.components.Button.builder(Component.literal(action.text()),
					btn -> press(action)).bounds(x, y, w, 16).build();
			buttons.put(action, addRenderableWidget(b));
			x += w + 3;
			flow = true;
		}
		if (flow) {
			y += 20;
		}
		for (JournalHelp.Action action : t.actions()) {
			if (action.fields().isEmpty()) {
				continue;
			}
			int bw = Math.max(52, font.width(action.text()) + 14);
			int room = x1 - x0 - bw - 3 * action.fields().size();
			int bx = x0;
			java.util.Map<String, EditBox> mine = new java.util.LinkedHashMap<>();
			for (JournalHelp.Field f : action.fields()) {
				int w = Math.max(24, Math.round(room * f.share()));
				EditBox box = new EditBox(font, bx, y + 1, w, 14, Component.literal(f.hint()));
				box.setMaxLength(f.kind() == JournalHelp.Kind.TEXT ? 200 : f.kind() == JournalHelp.Kind.NUMBER ? 7 : 40);
				box.setHint(Component.literal(f.hint() + (f.kind() == JournalHelp.Kind.PLAYER ? " (Tab)" : "")).withColor(DIM));
				if (f.kind() == JournalHelp.Kind.NUMBER) {
					// numbers only: anything else typed is taken straight back out
					box.setResponder(v -> {
						if (!v.matches("\\d*")) {
							box.setValue(v.replaceAll("\\D", ""));
						}
					});
				}
				mine.put(f.key(), addRenderableWidget(box));
				boxFields.put(box, f);
				bx += w + 3;
			}
			boxes.put(action, mine);
			net.minecraft.client.gui.components.Button b = net.minecraft.client.gui.components.Button.builder(Component.literal(action.text()),
					btn -> press(action)).bounds(x1 - bw, y, bw, 16).build();
			buttons.put(action, addRenderableWidget(b));
			y += 20;
		}
		panelBottom = y;
	}

	/** A button pressed: once more if it asks to be sure, then the command goes (or the setting changes). */
	private void press(JournalHelp.Action action) {
		long now = net.minecraft.util.Util.getMillis();
		if (action.confirm() && (armed != action || now - armedAt > 3000)) {
			armed = action;
			armedAt = now;
			net.minecraft.client.gui.components.Button b = buttons.get(action);
			if (b != null) {
				b.setMessage(Component.literal("Sure?").withColor(0xFFFF6050));
			}
			return;
		}
		armed = null;
		java.util.Map<String, String> values = new java.util.HashMap<>();
		boxes.getOrDefault(action, java.util.Map.of()).forEach((k, box) -> values.put(k, box.getValue()));
		if (JournalHelp.run(minecraft, action, values)) {
			boxes.getOrDefault(action, java.util.Map.of()).values().forEach(box -> box.setValue(""));
		}
	}

	private void renderHelp(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		long now = net.minecraft.util.Util.getMillis();
		if (armed != null && now - armedAt > 3000) {
			armed = null;
		}
		// labels can change (the settings show their state); an armed button keeps asking
		buttons.forEach((action, b) -> {
			if (action != armed) {
				b.setMessage(Component.literal(action.text()));
			}
		});
		super.extractRenderState(g);

		// the left page: the topics
		int lx = leftPageX();
		int lw = spine() - 8 - lx;
		centred(g, Component.literal("Virgil's Help").withStyle(ChatFormatting.BOLD), lx + lw / 2, pageTop() + 8, TITLE);
		rule(g, lx + 14, spine() - 22, pageTop() + 20);
		centred(g, Component.literal("Every command, and buttons to use them"), lx + lw / 2, pageTop() + 30, DIM);
		List<Row> rows = helpRows();
		drawList(g, rows, topic, mouseX, mouseY);
		centred(g, Component.literal("← → change the topic   J closes"), lx + lw / 2, pageBottom() - 12, DIM);

		// the right page: the topic
		JournalHelp.Topic t = currentTopic();
		int rx = spine() + 8;
		int rw = rightPageEnd() - rx;
		centred(g, Component.literal(font.plainSubstrByWidth(t.title(), rw - 30)).withStyle(ChatFormatting.BOLD), rx + rw / 2, pageTop() + 8, TITLE);
		rule(g, rx + 22, rightPageEnd() - 14, pageTop() + 20);

		// the server's answers at the foot of the page (the chat is under the book)
		List<Line> answers = new ArrayList<>();
		List<Component> heard = JournalHelp.answers();
		for (Component c : heard) {
			for (FormattedCharSequence part : font.split(FormattedText.of(c.getString()), textWidth())) {
				answers.add(new Line(part, TEXT));
			}
		}
		int shown = Math.min(answers.size(), 4);
		int footer = pageBottom() - 22;
		int answersTop = shown == 0 ? footer : footer - 12 - shown * LINE;
		if (shown > 0) {
			g.fill(textX() - 4, answersTop - 2, textX() + textWidth() + 4, footer, 0x30A88A58);
			g.text(font, Component.literal("THE ANSWER").withStyle(ChatFormatting.BOLD), textX(), answersTop + 1, HEADING, false);
			for (int i = 0; i < shown; i++) {
				Line line = answers.get(answers.size() - shown + i);
				g.text(font, line.text, textX(), answersTop + 12 + i * LINE, line.colour, false);
			}
		}

		// what it is, and its commands, scrolling between the buttons and the answers
		List<Line> lines = helpLines(t);
		int top = panelBottom + 4;
		int rowsFit = Math.max(1, (answersTop - 4 - top) / LINE);
		textScroll = Maths.clamp(textScroll, 0, Math.max(0, lines.size() - rowsFit));
		for (int i = 0; i < rowsFit && textScroll + i < lines.size(); i++) {
			Line line = lines.get(textScroll + i);
			g.text(font, line.text, textX(), top + 1 + i * LINE, line.colour, false);
		}
		scrollbar(g, rightPageEnd() - 8, top, rowsFit * LINE, textScroll, rowsFit, lines.size());
		centred(g, Component.literal("topic " + (topic + 1) + " of " + JournalHelp.topics().size()), rx + rw / 2, pageBottom() - 12, DIM);
	}

	private List<Line> helpLines(JournalHelp.Topic t) {
		List<Line> out = new ArrayList<>();
		for (String p : t.about()) {
			wrap(out, p, TEXT);
		}
		out.add(new Line(FormattedCharSequence.EMPTY, TEXT));
		wrap(out, t.commands().stream().anyMatch(c -> c[0].startsWith("/")) ? "COMMANDS" : "KEYS", HEADING);
		for (String[] c : t.commands()) {
			String syntax = c[0].startsWith("@") ? c[0].substring(1) : c[0];
			Component line = Component.literal(syntax).withColor(HEADING).append(Component.literal(": " + c[1]).withColor(TEXT));
			for (FormattedCharSequence part : font.split(line, textWidth())) {
				out.add(new Line(part, TEXT));
			}
		}
		return out;
	}

	/** The table of contents' rows (the Journal's or the Help's), the open one marked with the ribbon. */
	private void drawList(GuiGraphicsExtractor g, List<Row> rows, int current, int mouseX, int mouseY) {
		int lx = leftPageX();
		int visible = listRows();
		listScroll = Maths.clamp(listScroll, 0, Math.max(0, rows.size() - visible));
		for (int i = 0; i < visible && listScroll + i < rows.size(); i++) {
			Row row = rows.get(listScroll + i);
			int y = listTop() + i * ROW;
			if (row.heading) {
				Component heading = Component.literal(row.text).withStyle(ChatFormatting.BOLD);
				g.text(font, heading, lx + 10, y + 6, HEADING, false);
				g.fill(lx + 10, y + 15, lx + 10 + font.width(heading), y + 16, 0x606E0E08);
				continue;
			}
			boolean open = row.page == current;
			boolean hover = mouseX >= lx + 6 && mouseX < spine() - 12 && mouseY >= y && mouseY < y + ROW;
			if (open) {
				g.fill(bookX + 2, y, lx + 14, y + ROW, RIBBON);
				g.fill(bookX + 2, y + 3, bookX + 5, y + ROW - 3, LEATHER_DARK);
				g.fill(lx + 14, y, spine() - 12, y + ROW, 0x30A82418);
			} else if (hover) {
				g.fill(lx + 14, y, spine() - 12, y + ROW, 0x228A5A30);
			}
			if (!row.icon.isEmpty()) {
				g.item(row.icon, lx + 17, y + 1);
			}
			String text = font.plainSubstrByWidth(row.text, spine() - 30 - (lx + 38));
			g.text(font, text, lx + 38, y + 5, open ? TITLE : TEXT, false);
		}
		scrollbar(g, spine() - 12, listTop(), visible * ROW, listScroll, visible, rows.size());
	}

	private void turnTopic(int to) {
		int t = Maths.clamp(to, 0, JournalHelp.topics().size() - 1);
		if (t != topic) {
			topic = t;
			textScroll = 0;
			armed = null;
			rebuildWidgets();
		}
	}

	private boolean helpClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.x() >= leftPageX() && event.x() < spine() - 12 && event.y() >= listTop()) {
			int row = (int) ((event.y() - listTop()) / ROW);
			List<Row> rows = helpRows();
			int index = listScroll + row;
			if (row < listRows() && index < rows.size() && !rows.get(index).heading) {
				turnTopic(rows.get(index).page);
				return true;
			}
		}
		// a click on the page takes the cursor out of a box
		setFocused(null);
		return false;
	}

	private boolean helpKey(KeyEvent event) {
		if (getFocused() instanceof EditBox box) {
			JournalHelp.Field field = boxFields.get(box);
			if (event.key() == InputConstants.KEY_TAB && field != null && field.kind() == JournalHelp.Kind.PLAYER) {
				// Tab runs through the souls online, starting from what is typed
				List<String> names = JournalHelp.online(minecraft);
				if (!names.isEmpty()) {
					String typed = box.getValue();
					int at = names.indexOf(typed);
					String next = null;
					if (at >= 0) {
						next = names.get((at + 1) % names.size());
					} else {
						for (String n : names) {
							if (n.toLowerCase(Locale.ROOT).startsWith(typed.toLowerCase(Locale.ROOT))) {
								next = n;
								break;
							}
						}
					}
					box.setValue(next != null ? next : names.getFirst());
				}
				return true;
			}
			if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
				boxes.forEach((action, mine) -> {
					if (mine.containsValue(box)) {
						press(action);
					}
				});
				return true;
			}
			if (event.key() != InputConstants.KEY_ESCAPE) {
				return box.keyPressed(event) || super.keyPressed(event);
			}
			setFocused(null);
			return true;
		}
		if (NavKeys.JOURNAL.matches(event)) {
			onClose();
			return true;
		}
		if (event.isLeft() || event.isRight()) {
			turnTopic(topic + (event.isLeft() ? -1 : 1));
			return true;
		}
		if (event.isUp() || event.isDown()) {
			textScroll += event.isUp() ? -1 : 1;
			return true;
		}
		return super.keyPressed(event);
	}
}
