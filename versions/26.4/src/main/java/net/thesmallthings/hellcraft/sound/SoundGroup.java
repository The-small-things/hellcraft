package net.thesmallthings.hellcraft.sound;

import java.util.Locale;
import java.util.Set;

/**
 * The kinds of sound Hellcraft makes, each of which a player can turn off for themselves (client sound/HellMute). A sound
 * belongs to a group by the first word of its event's name ({@code minos.roar} is a boss's); a new first word in sounds.json
 * needs a place here (SoundGroupTest checks).
 */
public enum SoundGroup {
	MUSIC("Music", "The music of each circle, Purgatory, Paradiso and every boss fight.",
			"music"),
	AMBIENCE("Ambience", "Each circle's background: wind, rain, creaking trees, distant heartbeats and whispers.",
			"ambient", "mood", "spine"),
	DAMNED("The damned", "The screams, sighs and lashes of the damned, the shades and ghosts.",
			"entity", "damned", "shade", "ghost"),
	MONSTERS("Monsters", "Hell's monsters, champions, Cyclopes and Paradiso's angels.",
			"glutton", "mimic", "heretic", "malebranche", "malacoda", "centaur", "wrathful", "harpy", "lovers", "thief",
			"champion", "cyclops", "angel"),
	BOSSES("Bosses", "The guardians' and Lucifer's roars, blows and impacts. Their warnings and music have their own switches.",
			"boss", "minos", "cerberus", "plutus", "phlegyas", "furies", "medusa", "farinata", "minotaur", "geryon", "vulcan",
			"antaeus", "seraph", "lucifer", "fallen", "emperor", "impact"),
	WARNINGS("Fight warnings", "The sounds that tell you a blow is coming and when to parry or dodge. Fights are harder without them.",
			"cue"),
	COMBAT("Combat and gear", "Your own fighting: swings, guards, parries, rolls, hell weapons, blood armour and relics.",
			"combat", "weapon", "armour", "relic"),
	WORLD("Altars and world", "Blood Altars, travel, lifts, ferries, traps, hazards and the chimes of rewards.",
			"blood", "travel", "ui", "world", "ferry", "slag", "hazard", "rules", "wingbeat");

	/** Lucifer's three tracks are named after him rather than under music. */
	private static final Set<String> LUCIFERS_MUSIC = Set.of("lucifer.duel", "lucifer.enraged", "lucifer.true_form");

	public final String title;
	public final String about;
	private final Set<String> words;

	SoundGroup(String title, String about, String... words) {
		this.title = title;
		this.about = about;
		this.words = Set.of(words);
	}

	/** Its name in commands and in the settings file. */
	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** The group of one of Hellcraft's sound events, by its path ({@code minos.roar}); null if its first word has no group. */
	public static SoundGroup of(String event) {
		if (LUCIFERS_MUSIC.contains(event)) {
			return MUSIC;
		}
		int dot = event.indexOf('.');
		String word = dot < 0 ? event : event.substring(0, dot);
		for (SoundGroup group : values()) {
			if (group.words.contains(word)) {
				return group;
			}
		}
		return null;
	}
}
