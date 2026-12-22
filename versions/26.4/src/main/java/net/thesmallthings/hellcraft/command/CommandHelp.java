package net.thesmallthings.hellcraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * /hellcraft help [topic]: every /hellcraft command by topic, each with one line on what it does, showing only what the asker may use.
 * {@code /hellcraft debug test commands} checks every top word of the tree has a line here and every line names a command that exists.
 */
public final class CommandHelp {
	private CommandHelp() {
	}

	/** One command: its topic, the path of words its staff level is kept under, how to type it, and what it does. */
	record Entry(String topic, String path, String usage, String text) {
	}

	record Topic(String id, String title) {
	}

	static final List<Topic> TOPICS = List.of(
			new Topic("players", "a player's hearts, prestige and unlocks; ghosts"),
			new Topic("give", "hearts, Bane, fragments, gear and kits"),
			new Topic("bosses", "the guardians, Vulcan, the Seraph and Lucifer"),
			new Topic("spawn", "Hell's people and monsters where you stand"),
			new Topic("goto", "teleports anywhere in Hell, Purgatory, the Forge and Paradiso"),
			new Topic("build", "landmarks built or put right now"),
			new Topic("world", "events and records: bounty, hunts, holidays, wind, keys"),
			new Topic("server", "settings, staff levels, timings"),
			new Topic("debug", "self-checks and tools for tests and CI"));

	static final List<Entry> ENTRIES = List.of(
			new Entry("players", "player", "player <name>", "everything about a player: hearts, side, company, marks, spoils"),
			new Entry("players", "player hearts", "player <name> hearts <n>", "sets their hearts"),
			new Entry("players", "player bonus", "player <name> bonus <n>", "sets the extra hearts Lucifer's Bane gave them"),
			new Entry("players", "player prestige", "player <name> prestige [set <n>]", "shows (or sets) the P's they have burned"),
			new Entry("players", "player reset", "player <name> reset", "starts their soul over"),
			new Entry("players", "player strip", "player <name> strip", "takes their Hellcraft items"),
			new Entry("players", "player judge", "player <name> judge", "Minos's judgement of them, read afresh"),
			new Entry("players", "player unlock", "player <name> unlock rests <rest|all> | spheres <n> | lucifer",
					"marks Rests found, Paradiso's spheres open, or Lucifer beaten"),
			new Entry("players", "player whiteroom", "player <name> whiteroom [release]", "shuts them in the white room (or lets them out)"),
			new Entry("players", "revive", "revive [name]", "lists the ghosts, or brings one back where they fell"),
			new Entry("give", "give", "give <players> heart|bane|fragment [count]", "Blood Hearts, Lucifer's Bane or Blood Fragments"),
			new Entry("give", "give", "give <players> armour | weapon <weapon> | item <item>", "blood armour, a hell weapon, a candle, anchor or relic"),
			new Entry("give", "give", "give <players> kit [kit]", "a journey kit (upper, lower, lucifer, paradiso: about what you'd have by then) or full"),
			new Entry("give", "give", "give <players> charge", "fills their Blood Art charge"),
			new Entry("bosses", "boss", "boss list", "which bosses are resting, and for how long"),
			new Entry("bosses", "boss", "boss respawn <boss|all|lucifer>", "wakes a beaten boss now instead of after its rest"),
			new Entry("bosses", "boss", "boss <guardian> summon [unbound] | slay | stop | status", "a guardian's fight, in the lair nearest you"),
			new Entry("bosses", "boss", "boss <guardian> attack <attack>", "makes a guardian use one attack"),
			new Entry("bosses", "boss lucifer", "boss lucifer summon|stop|status|skip|posture|burrow|attack <a>", "Lucifer's fight"),
			new Entry("spawn", "spawn", "spawn champion [circle] [affixes]", "a champion of the circle"),
			new Entry("spawn", "spawn", "spawn damned <punishment> | onlooker [player] | cyclops", "one of the damned, an onlooker or a Cyclops"),
			new Entry("spawn", "spawn", "spawn angels | host", "the Angelic Guard here, or the host round Paradiso's spheres"),
			new Entry("goto", "goto", "goto <zone>", "the surface of any part of Hell"),
			new Entry("goto", "goto", "goto gate | spine [way] | purgatory | forge | vulcan", "the Gate, a Spine, Purgatory's shore, the Great Forge, Vulcan's nearest forge"),
			new Entry("goto", "goto", "goto sphere <sphere> | secret <id> [landing]", "a sphere of Paradiso, a secret way down"),
			new Entry("goto", "goto", "goto arena <boss> [lair] [players]", "the edge of a boss's arena"),
			new Entry("goto", "goto", "goto send <player> <rest|gate>", "sends a player as the Blood Altars' travel would"),
			new Entry("build", "build", "build rests [circle] | hall | forge | ascent | crypt", "Virgil's Rests, the Hall, the Great Forge, Paradiso's Ascent, a Blood Crypt under you"),
			new Entry("build", "build", "build gatehouse | wallrooms | labyrinth | roads", "the nearest gatehouse, wall bay or Labyrinth; clears the road round you"),
			new Entry("build", "build", "build purgatory", "puts back Purgatory's stairs, garden and Ascent where they are missing"),
			new Entry("world", "bounty", "bounty [now|clear]", "who carries the bounty; mark someone now, or clear it"),
			new Entry("world", "malebranche", "malebranche start [player] | stop", "the Malebranche's hunt in Lower Hell"),
			new Entry("world", "holiday", "holiday [<name>|auto|none]", "today's holiday looks, or pins one"),
			new Entry("world", "wind", "wind list|near|reverse|from|to|bend|height|add|remove|reroll|reset", "Lust's wind streams"),
			new Entry("world", "keys", "keys [give <player> | return]", "where the Keys of Peter are; give or take them back"),
			new Entry("world", "hall", "hall", "the Hall of the Damned's standings"),
			new Entry("world", "rests", "rests", "every Virgil's Rest and whether it is built"),
			new Entry("world", "champions", "champions", "the champions walking now"),
			new Entry("world", "paradiso", "paradiso", "who is in which sphere"),
			new Entry("world", "paradiso", "paradiso restore [sphere]", "what waits to be mended in Paradiso, or puts a sphere back as it was made now"),
			new Entry("world", "whiteroom", "whiteroom", "who is in the white room"),
			new Entry("world", "wingbeat", "wingbeat", "Lucifer beats his wings now"),
			new Entry("server", "help", "help [topic]", "this list"),
			new Entry("server", "staff", "staff", "who may use what (commandLevels in the config changes it)"),
			new Entry("server", "config", "config <key> [value]", "reads or sets a setting live"),
			new Entry("server", "reload", "reload", "reads the config file again"),
			new Entry("server", "perf", "perf [reset]", "how long Hellcraft takes each tick"),
			new Entry("server", "where", "where", "the map's geometry where you stand"),
			new Entry("server", "protect", "protect here", "whether the landmark here is protected"),
			new Entry("server", "discord", "discord check", "whether the Discord link is set up"),
			new Entry("debug", "debug", "debug test <system>", "runs one self-check (tab completes the list)"),
			new Entry("debug", "debug bots", "debug bots <count> | stop | status", "stand-in players for load tests"),
			new Entry("debug", "debug", "debug danger [style] | altarscreen | farm", "shows every danger mark (or one boss's own blows), the altar screen, the farm decay here"),
			new Entry("debug", "debug", "debug parry <guardian> | cyclops <attack>", "a parry against a guardian, a Cyclops's attack"),
			new Entry("debug", "debug", "debug secrets list | find <player> <id> | forget <player>", "the secret ways down"),
			new Entry("debug", "debug", "debug lessons reset|give | pilgrimage start|abandon | ruins | discord",
					"Virgil's lessons, a Pilgrimage, the ruined altars loaded, a test message to Discord"));

	/** Every path with a line, for /hellcraft staff. */
	static Set<String> paths() {
		Set<String> out = new LinkedHashSet<>();
		for (Entry e : ENTRIES) {
			out.add(e.path());
		}
		return out;
	}

	/** The server's dispatcher, kept for /hellcraft help debug's list of self-checks. */
	private static CommandDispatcher<CommandSourceStack> dispatcher;

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		CommandHelp.dispatcher = dispatcher;
		dispatcher.register(Commands.literal("hellcraft").requires(Perms.GAMEMASTER).executes(ctx -> overview(ctx.getSource())));
		dispatcher.register(Tree.under(Commands.literal("help")
				.executes(ctx -> overview(ctx.getSource()))
				.then(Commands.argument("topic", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(TOPICS.stream().map(Topic::id), builder)))
						.executes(ctx -> topic(ctx.getSource(), StringArgument.getString(ctx, "topic"))))));
	}

	private static int overview(CommandSourceStack source) {
		source.sendSuccess(() -> Component.literal("Hellcraft's staff commands, by topic (click one, or /hellcraft help <topic>):")
				.withStyle(ChatFormatting.GOLD), false);
		for (Topic t : TOPICS) {
			long usable = ENTRIES.stream().filter(e -> e.topic().equals(t.id()) && Staff.allowed(source, e.path())).count();
			if (usable == 0) {
				continue;
			}
			MutableComponent line = Component.literal("  " + t.id()).withStyle(s -> s.withColor(ChatFormatting.RED)
					.withClickEvent(new ClickEvent.RunCommand("/hellcraft help " + t.id()))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("/hellcraft help " + t.id()))));
			line.append(Component.literal(": " + t.title()).withStyle(ChatFormatting.GRAY));
			source.sendSuccess(() -> line, false);
		}
		return 1;
	}

	private static int topic(CommandSourceStack source, String id) {
		Topic topic = TOPICS.stream().filter(t -> t.id().equalsIgnoreCase(id)).findFirst().orElse(null);
		if (topic == null) {
			source.sendFailure(Component.literal("No such topic. Try: " + String.join(", ", TOPICS.stream().map(Topic::id).toList())));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("/hellcraft " + topic.id() + ": " + topic.title()).withStyle(ChatFormatting.GOLD), false);
		int shown = 0;
		for (Entry e : ENTRIES) {
			if (!e.topic().equals(topic.id()) || !Staff.allowed(source, e.path())) {
				continue;
			}
			String typed = "/hellcraft " + e.usage();
			MutableComponent line = Component.literal("  " + typed).withStyle(s -> s.withColor(ChatFormatting.RED)
					.withClickEvent(new ClickEvent.SuggestCommand(typed.replaceAll("[ ]?[<\\[|].*", " ")))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to type it"))));
			line.append(Component.literal(": " + e.text()).withStyle(ChatFormatting.GRAY));
			source.sendSuccess(() -> line, false);
			shown++;
		}
		if (topic.id().equals("debug")) {
			if (TESTS.isEmpty()) {
				if (dispatcher != null) {
					selfTest(dispatcher);
				}
			}
			source.sendSuccess(() -> Component.literal("  Self-checks: " + String.join(", ", TESTS)).withStyle(ChatFormatting.DARK_GRAY), false);
		}
		if (shown == 0) {
			source.sendSuccess(() -> Component.literal("  (none you may use)").withStyle(ChatFormatting.GRAY), false);
		}
		return shown;
	}

	/** The names under /hellcraft debug test, filled in by {@link #selfTest}'s walk (and by the first /hellcraft help debug). */
	private static final Set<String> TESTS = new TreeSet<>();

	/** For the smoke test: every top word of /hellcraft has a help line, and every line's first word is a command. */
	public static String selfTest(CommandDispatcher<CommandSourceStack> dispatcher) {
		CommandNode<CommandSourceStack> top = dispatcher.getRoot().getChild("hellcraft");
		if (top == null) {
			return "Commands test FAILED: no /hellcraft";
		}
		Set<String> words = new TreeSet<>();
		for (CommandNode<CommandSourceStack> c : top.getChildren()) {
			words.add(c.getName());
		}
		CommandNode<CommandSourceStack> debug = top.getChild("debug");
		CommandNode<CommandSourceStack> test = debug == null ? null : debug.getChild("test");
		if (test != null) {
			for (CommandNode<CommandSourceStack> c : test.getChildren()) {
				TESTS.add(c.getName());
			}
		}
		Set<String> helped = new TreeSet<>();
		for (Entry e : ENTRIES) {
			helped.add(e.usage().split(" ")[0]);
		}
		List<String> wrong = new ArrayList<>();
		for (String w : words) {
			if (!helped.contains(w)) {
				wrong.add("no help for " + w);
			}
		}
		for (String h : helped) {
			if (!words.contains(h)) {
				wrong.add("help for missing " + h);
			}
		}
		for (CommandNode<CommandSourceStack> c : top.getChildren()) {
			if (c instanceof LiteralCommandNode && c.getRequirement() == null) {
				wrong.add(c.getName() + " has no level");
			}
		}
		return wrong.isEmpty() ? "Commands test OK: " + words.size() + " words, " + TESTS.size() + " self-checks under debug test"
				: "Commands test FAILED: " + String.join(", ", wrong).toLowerCase(Locale.ROOT);
	}
}
