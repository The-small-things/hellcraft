package net.thesmallthings.hellcraft.client.nav;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.thesmallthings.hellcraft.blood.HellItems;
import net.thesmallthings.hellcraft.client.DashKey;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.client.hud.Minimap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The Journal's second tab, Virgil's Help: every command a soul can use, in plain words, sorted by what it is for, and on each
 * page the things to do as buttons (with boxes for a name or a number where the command needs one), so nobody has to remember
 * the syntax. A button sends the same command a player would type (so the server checks it the same way, permissions and
 * all), and what the server answers in the next few seconds is shown at the foot of the page ({@link #heard}), since the chat
 * is hidden under the book. The last page holds this computer's own settings, changed directly.
 */
public final class JournalHelp {
	private JournalHelp() {
	}

	/** What a box holds, which decides how it goes into the command. */
	public enum Kind {
		/** One word (spaces taken out). */
		WORD,
		/** A player's name: one word; Tab in the box runs through the souls online. */
		PLAYER,
		/** A whole number. */
		NUMBER,
		/** Words, quoted for the command (a name with spaces where more follows). */
		QUOTED,
		/** The rest of the line, as typed. */
		TEXT
	}

	/** A box to fill in: its key in the command ({@code {key}}), its hint, what it holds, and its share of the row's width. */
	public record Field(String key, String hint, Kind kind, float share) {
	}

	/**
	 * Something to do: a button. {@code command} (without the slash, with {@code {key}} for each box) is sent to the server;
	 * or {@code local} runs on this computer instead. {@code confirm}: it takes a second click (for what can't be undone).
	 */
	public record Action(Supplier<String> label, @Nullable String command, @Nullable Runnable local, boolean confirm, List<Field> fields) {
		public String text() {
			return label.get();
		}
	}

	/** A page of Virgil's Help: its section, title and picture, what it's about, its commands (syntax, then what it does), what to do. */
	public record Topic(String section, String title, ItemStack icon, List<String> about, List<String[]> commands, List<Action> actions) {
	}

	private static Action button(String label, String command) {
		return new Action(() -> label, command, null, false, List.of());
	}

	private static Action sure(String label, String command) {
		return new Action(() -> label, command, null, true, List.of());
	}

	private static Action form(String label, String command, boolean confirm, Field... fields) {
		return new Action(() -> label, command, null, confirm, List.of(fields));
	}

	private static Action local(Supplier<String> label, Runnable run) {
		return new Action(label, null, run, false, List.of());
	}

	private static Field field(String key, String hint, Kind kind, float share) {
		return new Field(key, hint, kind, share);
	}

	private static String[] cmd(String syntax, String what) {
		return new String[]{syntax, what};
	}

	private static String key(KeyMapping key) {
		return key.getTranslatedKeyMessage().getString();
	}

	private static List<Topic> topics;
	/** Whether the world had roads when the pages were written (a world option: they're written again for another world). */
	private static boolean builtWithRoads;

	/** Builds the pages afresh (the Journal does on opening the tab), so the keys' names follow any change in Controls. */
	static void refresh() {
		topics = build();
	}

	/** The number of the page with this title, or 0 (for the client tests). */
	public static int indexOf(String title) {
		List<Topic> all = topics();
		for (int i = 0; i < all.size(); i++) {
			if (all.get(i).title().equals(title)) {
				return i;
			}
		}
		return 0;
	}

	/** Every page, in order. */
	public static List<Topic> topics() {
		boolean roads = net.thesmallthings.hellcraft.world.InfernoGeometry.roads();
		if (topics == null || builtWithRoads != roads) {
			builtWithRoads = roads;
			topics = build();
		}
		return topics;
	}

	private static List<Topic> build() {
		List<Topic> t = new ArrayList<>();
		String about = "GETTING ABOUT";
		t.add(new Topic(about, "Virgil's Rests", new ItemStack(Items.RESPAWN_ANCHOR), List.of(
				(net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "Virgil's Rests are safe rings of soul fire beside the roads, eight to a circle. No monster or torment comes into one." : "Virgil's Rests are safe rings of soul fire, eight to a circle. No monster or torment comes into one."),
				"Step into a Rest's ring once and you remember it: from then on any Blood Altar can take you back there.",
				"Name a Rest while you stand in it, so you know it again in the travel menu and on the Map of Hell (only you see your names)."),
				List.of(cmd("/rest name <name>", "names the Rest you stand in (no name clears it)"),
						cmd("/rest list", "lists the Rests you have found, with your names"),
						cmd("/circle", "where you are, and what this circle does to you")),
				List.of(button("My Rests", "rest list"), button("Where am I?", "circle"),
						form("Name this Rest", "rest name {name}", false, field("name", "a name for it", Kind.TEXT, 1f)))));
		t.add(new Topic(about, "Steeds", new ItemStack(Items.SADDLE), List.of(
				"Hell is wide. At any Virgil's Rest you can hire a skeleton steed for a few Blood Fragments: fast, sure-footed and yours alone.",
				"It lasts a while, then goes back to the stables; so does a steed left without its rider, or whose rider leaves the game. "
						+ "Hiring another sends the first away."),
				List.of(cmd("/steed", "hires a steed (stand in a Rest)"), cmd("/steed dismiss", "sends your steed back")),
				List.of(button("Hire a steed", "steed"), button("Send it back", "steed dismiss"))));
		t.add(new Topic(about, "Blood Wards", new ItemStack(HellItems.VIGIL_CANDLE), List.of(
				"There are no claims in Hell, but a Blood Ward warns you, wherever you are, when another soul comes near the spot where you set it.",
				"It costs Blood Hearts and lasts some days; it keeps nobody out, it only tells you who came and to which ward. "
						+ "Setting a ward again where it stands renews it."),
				List.of(cmd("/ward", "lists your wards"), cmd("/ward set <name>", "sets a ward where you stand"),
						cmd("/ward remove <name>", "takes one of your wards away")),
				List.of(button("My wards", "ward"),
						form("Set a ward here", "ward set {name}", true, field("name", "the ward's name", Kind.TEXT, 1f)),
						form("Remove", "ward remove {name}", true, field("name", "which ward", Kind.TEXT, 1f)))));

		String hearts = "HEARTS AND GHOSTS";
		t.add(new Topic(hearts, "Your Hearts", new ItemStack(HellItems.BLOOD_HEART), List.of(
				"Your hearts are your life and your wealth: killing a soul takes one of theirs, dying gives one away. "
						+ "At your last heart you become a ghost.",
				"You can take hearts out of yourself as Blood Heart items, to trade, to pay for things, or to keep safe in a chest."),
				List.of(cmd("/hearts [player]", "how many hearts you (or someone) have"),
						cmd("/withdraw [amount]", "turns some of your own hearts into Blood Heart items")),
				List.of(button("My hearts", "hearts"),
						form("Look up", "hearts {player}", false, field("player", "player", Kind.PLAYER, 1f)),
						form("Withdraw", "withdraw {amount}", true, field("amount", "how many", Kind.NUMBER, 0.5f)))));
		t.add(new Topic(hearts, "Reviving and Mercy", new ItemStack(Items.TOTEM_OF_UNDYING), List.of(
				"A ghost can be raised at a Blood Altar: one soul pays Blood Hearts for it, or three souls each give one of their own hearts "
						+ "(mercy). Pledges of mercy wait a few minutes for the rest; if too few come, everyone gets their heart back.",
				"Stand by a Blood Altar to do either."),
				List.of(cmd("/revive", "how reviving works, and who is a ghost now"), cmd("/revive <name>", "raises a ghost (at an altar)"),
						cmd("/mercy <name>", "gives one of your hearts toward raising a ghost (at an altar)")),
				List.of(button("How it works", "revive"),
						form("Revive", "revive {name}", true, field("name", "the ghost's name", Kind.PLAYER, 1f)),
						form("Give mercy", "mercy {name}", true, field("name", "the ghost's name", Kind.PLAYER, 1f)))));
		t.add(new Topic(hearts, "Ghost Powers", new ItemStack(Items.SOUL_LANTERN), List.of(
				"As a ghost you can still help (or haunt): mark what you look at so it glows for everyone, slow the one who killed you, "
						+ "or raise a pillar of fire so your friends can find you and raise you."),
				List.of(cmd("/ghost mark", "makes what you look at glow"), cmd("/ghost haunt", "slows your killer"),
						cmd("/ghost beacon", "a pillar of fire over you")),
				List.of(button("Mark", "ghost mark"), button("Haunt my killer", "ghost haunt"), button("Beacon", "ghost beacon"))));

		String souls = "OTHER SOULS";
		t.add(new Topic(souls, "Companies", new ItemStack(Items.SHIELD), List.of(
				"A company is a band of souls: its tag goes before its members' names in the tab list, they can't hurt each other, "
						+ "and they can talk among themselves.",
				"Found one with a name and a tag of 2 to 4 letters, or join one whose leader has invited you (the invitation lasts a few minutes)."),
				List.of(cmd("/company", "your company"), cmd("/company list", "every company"),
						cmd("/company create \"<name>\" <tag>", "founds a company"), cmd("/company join <name>", "joins one that invited you"),
						cmd("/company leave", "leaves yours"), cmd("/cc <message>", "talks to your company alone")),
				List.of(button("My company", "company"), button("All companies", "company list"), sure("Leave", "company leave"),
						form("Found", "company create {name} {tag}", true, field("name", "company name", Kind.QUOTED, 0.65f),
								field("tag", "tag", Kind.WORD, 0.35f)),
						form("Join", "company join {name}", false, field("name", "company name", Kind.TEXT, 1f)),
						form("Say", "cc {message}", false, field("message", "to your company", Kind.TEXT, 1f)))));
		t.add(new Topic(souls, "Leading a Company", new ItemStack(Items.GOLDEN_HELMET), List.of(
				"The leader invites souls in, can send them away, hand the lead to another member, or end the company."),
				List.of(cmd("/company invite <player>", "invites a soul"), cmd("/company kick <player>", "sends a member away"),
						cmd("/company leader <player>", "hands over the lead"), cmd("/company disband", "ends the company")),
				List.of(sure("Disband", "company disband"),
						form("Invite", "company invite {player}", false, field("player", "player", Kind.PLAYER, 1f)),
						form("Kick", "company kick {player}", true, field("player", "member", Kind.PLAYER, 1f)),
						form("Make leader", "company leader {player}", true, field("player", "member", Kind.PLAYER, 1f)))));
		t.add(new Topic(souls, "Company Rests", new ItemStack(Items.CRYING_OBSIDIAN), List.of(
				"A company can raise a Rest of its own anywhere in Hell, away from other Rests: its leader stands by a Blood Altar "
						+ "(a respawn anchor on 3x3 crying obsidian) and offers Blood Hearts for it.",
				"Every member can then travel there from any altar, and monsters and torments keep away from it. It doesn't stop other "
						+ "players: break the altar and the Rest falls."),
				List.of(cmd("/company rest", "your company's Rests"), cmd("/company rest found <name>", "raises one at the altar you stand by"),
						cmd("/company rest remove <name>", "gives one up")),
				List.of(button("Our Rests", "company rest"),
						form("Found here", "company rest found {name}", true, field("name", "the Rest's name", Kind.TEXT, 1f)),
						form("Remove", "company rest remove {name}", true, field("name", "which Rest", Kind.TEXT, 1f)))));
		t.add(new Topic(souls, "Guelphs and Ghibellines", new ItemStack(Items.IRON_SWORD), List.of(
				"Every soul may take a side, and change it only now and then. Killing souls of the other side and slaying guardians win your "
						+ "side influence in that circle; the side with the most holds the circle.",
				"Holding a circle changes no fighting rules, it brings perks: travel to its Rests without the altar's wait, no tithe at the "
						+ "Bazaar for holders of Fraud, and a daily tribute of Blood Fragments for each circle held."),
				List.of(cmd("/side", "who holds what"), cmd("/side join guelph", "joins the Guelphs"),
						cmd("/side join ghibelline", "joins the Ghibellines")),
				List.of(button("Who holds what", "side"), sure("Join the Guelphs", "side join guelph"),
						sure("Join the Ghibellines", "side join ghibelline"))));
		t.add(new Topic(souls, "Contracts", new ItemStack(Items.PAPER), List.of(
				"Put Blood Hearts on another soul's head; anyone who takes the contract and then takes that soul's heart is paid them. "
						+ "Unclaimed contracts go back to whoever posted them.",
				"Hunters see roughly where their quarry is, and the hunted see who hunts them, at the top left of the screen. "
						+ "The Hunter's Mark shows the quarry's exact place for a while, for Blood Fragments."),
				List.of(cmd("/contract", "the board"), cmd("/contract post <player> <hearts>", "puts hearts on a soul's head"),
						cmd("/contract take <name>", "takes a contract"), cmd("/contract drop <name>", "gives one up"),
						cmd("/contract mark <name>", "the Hunter's Mark"), cmd("/contract cancel <name>", "takes back your own")),
				List.of(button("The board", "contract"),
						form("Post", "contract post {player} {hearts}", true, field("player", "player", Kind.PLAYER, 0.65f),
								field("hearts", "hearts", Kind.NUMBER, 0.35f)),
						form("Take", "contract take {name}", false, field("name", "quarry", Kind.PLAYER, 1f)),
						form("Drop", "contract drop {name}", false, field("name", "quarry", Kind.PLAYER, 1f)),
						form("Mark", "contract mark {name}", true, field("name", "quarry", Kind.PLAYER, 1f)))));
		t.add(new Topic(souls, "Duels", new ItemStack(Items.IRON_SWORD), List.of(
				"A duel is a fair fight where nobody loses a heart or an item: challenge a soul near you, and when they accept a ring is "
						+ "drawn round you both. The first brought down, or who leaves the ring, loses; both are healed after.",
				"Each soul has a duel rating; the board shows the best."),
				List.of(cmd("/duel <player>", "challenges a soul near you"), cmd("/duel accept", "accepts a challenge"),
						cmd("/duel decline", "declines it"), cmd("/duel top", "the ratings")),
				List.of(button("Accept", "duel accept"), button("Decline", "duel decline"), button("Ratings", "duel top"),
						form("Challenge", "duel {player}", false, field("player", "player", Kind.PLAYER, 1f)))));
		t.add(new Topic(souls, "The Bazaar of Simony", new ItemStack(HellItems.BLOOD_FRAGMENT), List.of(
				"Malebolge's third ditch is a market. Stand by a single chest there holding what you sell, and set your price: the chest "
						+ "becomes your stall, its price glowing over it.",
				"Others who open it are offered the lot for Blood Fragments, which go into the chest less a small tithe. Only you can open "
						+ "or break your stall."),
				List.of(cmd("/bazaar", "every stall"), cmd("/bazaar sell <count> <price>", "sells count of what you hold, for price fragments"),
						cmd("/bazaar remove", "closes your stall")),
				List.of(button("All stalls", "bazaar"), sure("Close my stall", "bazaar remove"),
						form("Sell what I hold", "bazaar sell {count} {price}", false, field("count", "how many", Kind.NUMBER, 0.5f),
								field("price", "fragments", Kind.NUMBER, 0.5f)))));

		String journey = "THE JOURNEY";
		t.add(new Topic(journey, "The Pilgrimage", new ItemStack(HellItems.PILGRIM_SHELL), List.of(
				"The Pilgrimage is a run on one life from the Gate of Hell to Purgatory, with no travel between altars. Die and it ends. "
						+ "The fastest pilgrims and those who fell deepest are written on the Pilgrim's Stone by the Hall."),
				List.of(cmd("/pilgrimage", "how your pilgrimage stands"), cmd("/pilgrimage start", "begins one"),
						cmd("/pilgrimage abandon", "gives it up")),
				List.of(button("My pilgrimage", "pilgrimage"), sure("Start", "pilgrimage start"), sure("Abandon", "pilgrimage abandon"))));
		t.add(new Topic(journey, "Judgement and Records", new ItemStack(Items.WRITABLE_BOOK), List.of(
				"Minos judges every soul by its worst sin, worked out from how you have played; your title shows in the tab list.",
				"The first soul to reach each circle or slay each guardian is named for good. The Chronicle keeps all of Hell's news."),
				List.of(cmd("/judge", "your judgement"), cmd("/chronicle firsts", "who was first"), cmd("/chronicle [page]", "Hell's news"),
						cmd("/lucifer reward", "claims your reward for beating Lucifer")),
				List.of(button("My judgement", "judge"), button("Firsts", "chronicle firsts"), button("Chronicle", "chronicle"),
						button("Lucifer's reward", "lucifer reward"),
						form("Chronicle page", "chronicle {page}", false, field("page", "page", Kind.NUMBER, 0.4f)))));
		t.add(new Topic(journey, "Guides and Lessons", new ItemStack(Items.BOOK), List.of(
				"The Journal's first tab holds the Pilgrim's Guide: how hearts, blood, reviving, the circles, the weapons and Lucifer work, "
						+ "with this server's own numbers. Codex pages fill in as you meet each boss.",
				"Virgil also teaches you one thing at a time as you play. You can hear the last lesson again, or stop them."),
				List.of(cmd("/guide", "opens this Journal"), cmd("/lessons", "how many lessons you have had"),
						cmd("/lessons again", "repeats the last"), cmd("/lessons off", "stops them"), cmd("/lessons on", "starts them again")),
				List.of(local(() -> "Open the Guide", () -> JournalScreen.openGuide()), button("Last lesson again", "lessons again"),
						button("Lessons so far", "lessons"), button("Lessons off", "lessons off"), button("Lessons on", "lessons on"))));

		t.add(new Topic("THIS COMPUTER", "Keys and Settings", new ItemStack(Items.COMPASS), List.of(
				"These change only your own game, and are kept between sessions.",
				"Keys (change them in Options, Controls, Hellcraft):"),
				List.of(cmd("@" + key(NavKeys.MAP), "the Map of Hell"), cmd("@" + key(NavKeys.JOURNAL), "this Journal"),
						cmd("@" + key(DashKey.DASH), "dash (roll) out of a blow"), cmd("@" + key(DashKey.BLOOD_ART), "your hell weapon's Blood Art"),
						cmd("@" + key(Minimap.ZOOM_IN) + " / " + key(Minimap.ZOOM_OUT), "zoom the minimap in and out"),
						cmd("@" + key(Minimap.MARK), "a waymark where you stand"), cmd("@" + key(Minimap.SETTINGS), "the minimap's settings"),
						cmd("/hellcraft-client minimap on|off|settings", "the minimap"),
						cmd("/hellcraft-client animations on|off", "Hellcraft's player animations"),
						cmd("/hellcraft-client sounds on|off", "Hellcraft's own sounds and music"),
						cmd("/hellcraft-client healthbars above|side|off", "health bars over hurt monsters"),
						cmd("/hellcraft-client holidays on|off", "the monsters' holiday hats")),
				List.of(local(() -> "Minimap: " + (Settings.minimap().on ? "on" : "off"), () -> {
							Settings.minimap().on = !Settings.minimap().on;
							Settings.save();
						}), local(() -> "Minimap settings", JournalScreen::openMinimapSettings),
						local(() -> "Sounds", JournalScreen::openSoundSettings),
						local(() -> "Animations: " + (Settings.smoothAnimations() ? "on" : "off"),
								() -> Settings.setSmoothAnimations(!Settings.smoothAnimations())),
						local(() -> "Health bars: " + Settings.healthBars().name().toLowerCase(Locale.ROOT), () -> {
							Settings.HealthBars[] all = Settings.HealthBars.values();
							Settings.setHealthBars(all[(Settings.healthBars().ordinal() + 1) % all.length]);
						}))));
		return t;
	}

	// ------------------------------------------------------------------ running a command, and the answers

	/** How long after a button is pressed the server's messages count as its answer (ms). */
	private static final long LISTEN = 5000;
	private static final int KEPT = 12;
	private static final Deque<Component> ANSWERS = new ArrayDeque<>();
	private static long askedAt = Long.MIN_VALUE / 2;

	/** Listens for the server's messages (chat; the message box calls {@link #heard} itself). */
	public static void register() {
		net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> heard(message));
	}

	/** A message from the server (chat or Hellcraft's message box): kept for the page if a button was pressed just now. */
	public static void heard(Component message) {
		if (Util.getMillis() - askedAt > LISTEN || message.getString().isBlank()) {
			return;
		}
		ANSWERS.addLast(message);
		while (ANSWERS.size() > KEPT) {
			ANSWERS.removeFirst();
		}
	}

	/** The answers so far, oldest first. */
	public static List<Component> answers() {
		return new ArrayList<>(ANSWERS);
	}

	/** Notes an answer of the Journal's own (a box left empty). */
	static void note(String text) {
		ANSWERS.addLast(Component.literal(text).withColor(JournalScreen.DIM));
		while (ANSWERS.size() > KEPT) {
			ANSWERS.removeFirst();
		}
	}

	/**
	 * The command an action sends, its boxes filled in, or null (with a note why) when a box is empty or wrong.
	 */
	@Nullable
	static String command(Action action, Map<String, String> values) {
		String out = action.command();
		if (out == null) {
			return null;
		}
		for (Field f : action.fields()) {
			String raw = values.getOrDefault(f.key(), "").trim();
			String v = switch (f.kind()) {
				case WORD, PLAYER -> raw.replaceAll("\\s+", "");
				case NUMBER -> raw.matches("\\d{1,7}") ? raw : "";
				case QUOTED -> raw.isEmpty() ? "" : "\"" + raw.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
				case TEXT -> raw.replaceAll("[\\r\\n]+", " ");
			};
			if (v.isEmpty()) {
				note(f.kind() == Kind.NUMBER && !raw.isEmpty() ? "\"" + raw + "\" isn't a number." : "Fill in " + f.hint() + " first.");
				return null;
			}
			out = out.replace("{" + f.key() + "}", v);
		}
		return out;
	}

	/** Sends an action's command (as if typed) or runs it here; returns whether it went. */
	static boolean run(Minecraft mc, Action action, Map<String, String> values) {
		if (action.local() != null) {
			action.local().run();
			return true;
		}
		String command = command(action, values);
		if (command == null || mc.player == null || mc.getConnection() == null) {
			return false;
		}
		askedAt = Util.getMillis();
		ANSWERS.addLast(Component.literal("/" + command).withColor(JournalScreen.HEADING));
		mc.getConnection().sendCommand(command);
		return true;
	}

	/** The names of the souls online, for Tab in a player's box. */
	static List<String> online(Minecraft mc) {
		List<String> names = new ArrayList<>();
		if (mc.getConnection() != null) {
			mc.getConnection().getOnlinePlayers().forEach(p -> names.add(p.getProfile().name()));
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		return names;
	}
}
