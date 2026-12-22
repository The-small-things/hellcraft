package net.thesmallthings.hellcraft.hazard;


/**
 * Whose blow it is. A mark's colour says what to do about it and is the same for every boss (hazard/Danger); its style says
 * who struck, and is each boss's own: the shape the blow leaves in the air and on the floor, its sparks and its sound
 * (client/danger/BlowShapes, Impacts, Cracks). Sent with every mark a boss makes inside {@link Danger#styled}.
 */
public enum BlowStyle {
	/** Hell's lesser monsters and anything without a style of its own. */
	PLAIN,
	/** Minos: rings of gold that close one after another, like his tail round a soul. */
	JUDGE,
	/** Cerberus: rows of fangs that snap shut, and three rakes of a paw. */
	BEAST,
	/** Plutus: a burst of coins. */
	GOLD,
	/** Phlegyas: a wave that curls over and breaks. */
	WATER,
	/** The Furies: three thin talon cuts. */
	TALON,
	/** Farinata: tongues of flame as tall as a man. */
	HERESY,
	/** The Minotaur: two furrows side by side, torn earth and dust. */
	BULL,
	/** Geryon: a writhing, venomous S. */
	SERPENT,
	/** Vulcan: white-hot sparks off an anvil, falling and cooling. */
	FORGE,
	/** The Seraph: long feathers of light. */
	WINGS,
	/** The Cyclops: broken rock and dust. */
	ROCK,
	/** The Fallen Seraph: hair-thin cuts of cold light, and stars. */
	STAR,
	/** The Emperor of Dis: spikes of ice. */
	ICE;

	private static final BlowStyle[] ALL = values();

	/** The style a mark was sent with. */
	public static BlowStyle of(int ordinal) {
		return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : PLAIN;
	}
}
