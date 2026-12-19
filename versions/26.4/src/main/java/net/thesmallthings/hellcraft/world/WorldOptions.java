package net.thesmallthings.hellcraft.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * How an Inferno world was asked to be made: chosen on the create-world screen's "Customize" button (client
 * {@code world/InfernoOptionsScreen}) and kept with the world, inside its overworld's biome source ({@code hellcraft:circles}
 * in level.dat, {@link InfernoBiomeSource}). The overworld loading puts them in use ({@code net/WindSync}, before any chunk
 * is made) and each player is told on joining ({@code net/WorldOptionsPayload}), so the client's map and compass agree.
 * <ul>
 *   <li>{@link #roads}: the four paved Pilgrim Roads from the Gate of Hell to the Well of Giants (off for new worlds since
 *   2026-12-17; worlds made before options existed keep them, so new chunks line up with old).</li>
 *   <li>{@link #ground}: each circle's own terrain ({@code world/terrain/Recipes}) or the classic shared rolling noise.</li>
 *   <li>{@link #altarRuins}: ruined Blood Altars (with their chests) scattered through the circles.</li>
 *   <li>{@link #wind}: Lust's wind streams drawn from the world's seed, or the first layout every world had before 3.4.</li>
 * </ul>
 */
public record WorldOptions(boolean roads, Ground ground, boolean altarRuins, Wind wind) {
	/** What a new world gets when nobody changes anything (and what the world preset writes). */
	public static final WorldOptions DEFAULT = new WorldOptions(false, Ground.OWN, true, Wind.OWN);
	/** A world made before these options existed: its roads stay, so new chunks meet old ones. */
	public static final WorldOptions OLDER = new WorldOptions(true, Ground.OWN, true, Wind.OWN);

	public static final Codec<WorldOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("roads", OLDER.roads).forGetter(WorldOptions::roads),
			Ground.CODEC.optionalFieldOf("ground", OLDER.ground).forGetter(WorldOptions::ground),
			Codec.BOOL.optionalFieldOf("altar_ruins", OLDER.altarRuins).forGetter(WorldOptions::altarRuins),
			Wind.CODEC.optionalFieldOf("wind", OLDER.wind).forGetter(WorldOptions::wind)
	).apply(instance, WorldOptions::new));

	public static final MapCodec<WorldOptions> FIELD = CODEC.optionalFieldOf("options", OLDER);

	/** The options of the world being played (or generated). Unit tests and tools see {@link #DEFAULT}. */
	private static volatile WorldOptions current = DEFAULT;

	public static WorldOptions current() {
		return current;
	}

	/** Puts a world's options in use: on the server as its overworld loads, on the client as the server says. */
	public static void use(WorldOptions options) {
		current = options == null ? DEFAULT : options;
	}

	public WorldOptions withRoads(boolean on) {
		return new WorldOptions(on, ground, altarRuins, wind);
	}

	public WorldOptions withGround(Ground g) {
		return new WorldOptions(roads, g, altarRuins, wind);
	}

	public WorldOptions withAltarRuins(boolean on) {
		return new WorldOptions(roads, ground, on, wind);
	}

	public WorldOptions withWind(Wind w) {
		return new WorldOptions(roads, ground, altarRuins, w);
	}

	/** One line for the log and /hellcraft where. */
	public String describe() {
		return "roads " + (roads ? "on" : "off") + ", ground " + ground.label() + ", ruined altars " + (altarRuins ? "on" : "off")
				+ ", Lust's wind " + wind.label();
	}

	/** Each circle's own ground, or the one rolling noise every circle shared before. */
	public enum Ground implements StringRepresentable {
		OWN("own"), CLASSIC("classic");

		public static final Codec<Ground> CODEC = StringRepresentable.fromEnum(Ground::values);
		private final String name;

		Ground(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}

		public String label() {
			return name.toLowerCase(Locale.ROOT);
		}
	}

	/** Lust's wind streams: this world's own (from its seed), or the first layout from before 3.4. */
	public enum Wind implements StringRepresentable {
		OWN("own"), CLASSIC("classic");

		public static final Codec<Wind> CODEC = StringRepresentable.fromEnum(Wind::values);
		private final String name;

		Wind(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}

		public String label() {
			return name.toLowerCase(Locale.ROOT);
		}
	}
}
