package net.thesmallthings.hellcraft.world;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.thesmallthings.hellcraft.blood.BloodItems;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.hazard.guardian.Guardian;
import net.thesmallthings.hellcraft.hazard.guardian.GuardianManager;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.MapSync;
import net.thesmallthings.hellcraft.net.TrialPayload;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Feedback;
import net.thesmallthings.hellcraft.world.ParadisoGeometry.Sphere;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Paradiso's trials (Phase 7): a short one in each sphere, passed once per soul (HellState.Soul.spheres); passing it
 * opens that sphere's column of light. Most are lights to gather, which only you can see until you take them (the Moon,
 * the Sun, the Fixed Stars; Mercury's against the clock; Venus's circling; Jupiter's in order; Saturn's one at the top
 * of Jacob's Ladder). Mars's is a bout with the Angelic Guard; the Primum Mobile's is the Seraph. Each gives a blessing
 * (healed, three levels, a Blood Fragment). (Saturn's gave Seraph Wings before 3.7; now only the Seraph gives them, see
 * SeraphFight.onVictors.)
 * <p>
 * What each trial asks goes to the player's client twice a second ({@link #guide}, net/TrialPayload): the lights still to
 * take, drawn as glowing orbs with a beam of light over them (client layer/TrialLights), the compass pointing at the nearest,
 * and one plain line (how many taken, Mercury's seconds left, Mars's wave). Whoever makes no progress for a while is told the
 * trial again ({@link #REMIND_TICKS}).
 */
public final class ParadisoTrials {
	private ParadisoTrials() {
	}

	/** Mercury's lights must all be taken within this long of the first. */
	public static final int MERCURY_TICKS = 60 * 20;
	private static final String[] EAGLE = {"the tail", "the left wing", "the right wing", "the heart", "the eye"};
	private static final String MARS_TAG = "hellcraft_mars_trial";
	private static final int MARS_WAVES = 2;
	/** Venus's lights move: they are caught from a little further off than the still ones. */
	private static final double CATCH = 1.3;
	private static final double VENUS_CATCH = 1.9;
	/** Someone who has taken nothing in a sphere for this long is told its trial again. */
	public static final int REMIND_TICKS = 45 * 20;

	/** Lights each player has taken in each sphere (bit i for light i), until the trial is passed or they log out. */
	private static final Map<UUID, Map<Sphere, Integer>> TAKEN = new HashMap<>();
	private static final Map<UUID, Long> MERCURY_START = new HashMap<>();
	/** Mars's bout: who is in it, which wave, and when it was last seen fought. */
	private static final Set<UUID> MARS_FIGHTERS = new HashSet<>();
	private static int marsWave;
	private static long marsSeen;
	private static int ticks;
	/** What each player's client was last told (TrialPayload), so it is only sent again when it changes. */
	private static final Map<UUID, TrialPayload> GUIDED = new HashMap<>();
	/** When each player last made progress (or came into a sphere), for the reminder: {sphere, game time}. */
	private static final Map<UUID, long[]> PROGRESS = new HashMap<>();

	public static void register() {
		net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(TrialPayload.TYPE, TrialPayload.CODEC);
	}

	public static void tick(MinecraftServer server) {
		if (++ticks % 2 != 0) {
			return;
		}
		ServerLevel level = Paradiso.level(server);
		if (level == null) {
			return;
		}
		// whoever has left Paradiso: their client stops showing the trial
		for (UUID id : new ArrayList<>(GUIDED.keySet())) {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p == null || p.level() != level) {
				GUIDED.remove(id);
				PROGRESS.remove(id);
				if (p != null && ServerPlayNetworking.canSend(p, TrialPayload.TYPE)) {
					ServerPlayNetworking.send(p, TrialPayload.NONE);
				}
			}
		}
		for (ServerPlayer player : new ArrayList<>(level.players())) {
			if (player.isSpectator()) {
				continue;
			}
			HellState.Soul soul = Hearts.soul(player);
			Sphere s = ParadisoGeometry.sphereAtY(player.getY());
			if (ticks % 10 == 0) {
				guide(level, player, soul, s);
			}
			if (Paradiso.passed(soul, s)) {
				continue;
			}
			remind(level, player, s);
			switch (s) {
				case MOON, SUN, SATURN, FIXED_STARS -> gather(level, player, s, ParadisoGeometry.lights(s), false);
				case JUPITER -> gather(level, player, s, ParadisoGeometry.lights(s), true);
				case VENUS -> gather(level, player, s, venusLights(level), false);
				case MERCURY -> mercury(level, player);
				case MARS -> marsStart(level, player);
				default -> {
				}
			}
		}
		mars(level);
	}

	/** The lights of a gathering trial: shown to this player alone until taken; in order, only the next one counts. */
	private static void gather(ServerLevel level, ServerPlayer player, Sphere s, List<double[]> lights, boolean inOrder) {
		int taken = TAKEN.computeIfAbsent(player.getUUID(), k -> new EnumMap<>(Sphere.class)).getOrDefault(s, 0);
		int next = Integer.numberOfTrailingZeros(~taken);
		double reach = s == Sphere.VENUS ? VENUS_CATCH : CATCH;
		DustParticleOptions dust = new DustParticleOptions(s.colour, 2.0f);
		for (int i = 0; i < lights.size(); i++) {
			if ((taken >> i & 1) != 0) {
				continue;
			}
			double[] l = lights.get(i);
			boolean counts = !inOrder || i == next;
			// (the lights themselves are drawn by the client, from guide())
			if (!counts || Math.abs(player.getX() - l[0]) > reach || Math.abs(player.getZ() - l[2]) > reach || Math.abs(player.getY() + 0.9 - l[1]) > 1.6) {
				continue;
			}
			taken |= 1 << i;
			TAKEN.get(player.getUUID()).put(s, taken);
			progressed(level, player, s);
			int count = Integer.bitCount(taken);
			Feedback.sound(player, HellSounds.WORLD_CHIME.value(), SoundSource.PLAYERS, 1.0f, 0.9f + 0.05f * count);
			level.sendParticles(player, ParticleTypes.END_ROD, true, true, l[0], l[1], l[2], 20, 0.3, 0.3, 0.3, 0.08);
			level.sendParticles(player, dust, true, true, l[0], l[1], l[2], 12, 0.4, 0.4, 0.4, 0);
			if (count >= lights.size()) {
				pass(player, s);
				return;
			}
			String more = inOrder && count < EAGLE.length ? " Next: " + EAGLE[count] + "." : "";
			Dialogue.status(player, Component.literal("Light " + count + " of " + lights.size() + "." + more).withStyle(ChatFormatting.GOLD));
			guide(level, player, Hearts.soul(player), s);
		}
	}

	/** Venus's four lights now (they circle the island). */
	private static List<double[]> venusLights(ServerLevel level) {
		List<double[]> lights = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			lights.add(ParadisoGeometry.venusLight(i, level.getGameTime()));
		}
		return lights;
	}

	// -------------------------------------------------------------------------------------------- telling the player

	/**
	 * Tells this player's client what the trial of the sphere they're in asks now: the lights still to take (or the place
	 * to go), and one plain line. Sent only when it changes.
	 */
	public static void guide(ServerLevel level, ServerPlayer player, HellState.Soul soul, Sphere s) {
		TrialPayload now = payload(level, player, soul, s);
		if (now.equals(GUIDED.get(player.getUUID()))) {
			return;
		}
		GUIDED.put(player.getUUID(), now);
		if (ServerPlayNetworking.canSend(player, TrialPayload.TYPE)) {
			ServerPlayNetworking.send(player, now);
		}
	}

	/** What the trial of sphere s asks of this player now (see TrialPayload). */
	public static TrialPayload payload(ServerLevel level, ServerPlayer player, HellState.Soul soul, Sphere s) {
		List<Double> out = new ArrayList<>();
		String label;
		if (s.last()) {
			if (soul.rose) {
				label = "";
			} else {
				BlockPos bell = Paradiso.bell();
				target(out, bell.getX() + 0.5, bell.getY() + 1.2, bell.getZ() + 0.5, TrialPayload.BRIGHT);
				label = "Ring the bell in the middle of the Rose";
			}
			return new TrialPayload(s.ordinal(), out, label);
		}
		if (Paradiso.passed(soul, s)) {
			Sphere next = ParadisoGeometry.SPHERES[s.ordinal() + 1];
			return new TrialPayload(s.ordinal(), out, "Passed: the column of light lifts you up");
		}
		int taken = TAKEN.getOrDefault(player.getUUID(), Map.of()).getOrDefault(s, 0);
		switch (s) {
			case MOON, MERCURY, SUN, JUPITER, SATURN, FIXED_STARS -> {
				List<double[]> lights = ParadisoGeometry.lights(s);
				int next = Integer.numberOfTrailingZeros(~taken);
				for (int i = 0; i < lights.size(); i++) {
					if ((taken >> i & 1) == 0) {
						double[] l = lights.get(i);
						target(out, l[0], l[1], l[2], s == Sphere.JUPITER && i != next ? TrialPayload.DIM : TrialPayload.BRIGHT);
					}
				}
				int count = Integer.bitCount(taken);
				if (s == Sphere.SATURN) {
					label = "Climb the ladder to the light on top";
				} else if (s == Sphere.JUPITER) {
					label = count + " of 5. Next: " + EAGLE[Math.min(count, EAGLE.length - 1)];
				} else {
					label = count + " of " + lights.size() + " lights";
					Long start = MERCURY_START.get(player.getUUID());
					if (s == Sphere.MERCURY) {
						label += start == null ? ", a minute from the first" : ", " + Math.max(0, (MERCURY_TICKS - (level.getGameTime() - start)) / 20) + " s left";
					}
				}
			}
			case VENUS -> {
				double[] c = ParadisoGeometry.centre(s);
				for (int i = 0; i < 4; i++) {
					if ((taken >> i & 1) == 0) {
						target(out, c[0], ParadisoGeometry.topY(s) + 1.5, c[1], TrialPayload.VENUS + i);
					}
				}
				label = Integer.bitCount(taken) + " of 4: wait on the pink ring";
			}
			case MARS -> {
				if (marsWave == 0) {
					BlockPos heart = marsHeart();
					target(out, heart.getX() + 0.5, heart.getY() + 0.5, heart.getZ() + 0.5, TrialPayload.BRIGHT);
					label = "Step onto the glowing cross";
				} else {
					label = "Wave " + marsWave + " of " + MARS_WAVES + ": " + marsAlive(level) + " of the Guard left";
				}
			}
			case PRIMUM_MOBILE -> {
				BlockPos lair = GuardianManager.lair(level, Guardian.SERAPH, 0);
				if (GuardianManager.awake(Guardian.SERAPH)) {
					label = "Beat the Seraph";
				} else if (GuardianManager.resting(level, Guardian.SERAPH, 0)) {
					long until = HellState.get(level.getServer()).guardianNext.getOrDefault(Guardian.SERAPH.id() + "#0", 0L);
					label = "The Seraph rests: back in about " + Math.max(1, (until - level.getGameTime() + 1199) / 1200) + " min";
				} else {
					target(out, lair.getX() + 0.5, lair.getY() + 1.5, lair.getZ() + 0.5, TrialPayload.BRIGHT);
					label = "Walk into the ring of light";
				}
			}
			default -> label = s.trial;
		}
		return new TrialPayload(s.ordinal(), out, label);
	}

	private static void target(List<Double> out, double x, double y, double z, int kind) {
		out.add(x);
		out.add(y);
		out.add(z);
		out.add((double) kind);
	}

	/** Something done towards the trial (or a new sphere): the reminder waits again. */
	private static void progressed(ServerLevel level, ServerPlayer player, Sphere s) {
		PROGRESS.put(player.getUUID(), new long[]{s.ordinal(), level.getGameTime()});
	}

	/** Whoever has done nothing towards a trial for a while is told it again, in one line. */
	private static void remind(ServerLevel level, ServerPlayer player, Sphere s) {
		long[] p = PROGRESS.get(player.getUUID());
		long now = level.getGameTime();
		if (p == null || p[0] != s.ordinal()) {
			progressed(level, player, s);
			return;
		}
		if (now - p[1] < REMIND_TICKS || s == Sphere.MARS && marsWave > 0 || s == Sphere.PRIMUM_MOBILE && GuardianManager.awake(Guardian.SERAPH)) {
			return;
		}
		p[1] = now;
		Dialogue.status(player, Component.literal(s.title + ": " + s.trial + " Your compass points the way.").withStyle(ChatFormatting.GOLD));
	}

	/** Mercury: the six lights within a minute of the first. */
	private static void mercury(ServerLevel level, ServerPlayer player) {
		Long start = MERCURY_START.get(player.getUUID());
		long now = level.getGameTime();
		if (start != null && now - start > MERCURY_TICKS) {
			MERCURY_START.remove(player.getUUID());
			TAKEN.computeIfAbsent(player.getUUID(), k -> new EnumMap<>(Sphere.class)).remove(Sphere.MERCURY);
			Dialogue.notice(player, Component.literal("Too slow: Mercury's lights came back. Take all six within a minute of the first.")
					.withStyle(ChatFormatting.GOLD));
			return;
		}
		int before = TAKEN.getOrDefault(player.getUUID(), Map.of()).getOrDefault(Sphere.MERCURY, 0);
		gather(level, player, Sphere.MERCURY, ParadisoGeometry.lights(Sphere.MERCURY), false);
		int after = TAKEN.getOrDefault(player.getUUID(), Map.of()).getOrDefault(Sphere.MERCURY, 0);
		if (before == 0 && after != 0) {
			MERCURY_START.put(player.getUUID(), now);
		}
		if (start != null && after != 0 && ticks % 20 == 0) {
			long left = (MERCURY_TICKS - (now - start)) / 20;
			Dialogue.status(player, Component.literal(Integer.bitCount(after) + " of 6 lights, " + left + " s left").withStyle(ChatFormatting.AQUA));
		}
	}

	// -------------------------------------------------------------------------------------------- Mars

	/** The heart of Mars's cross, where the bout starts. */
	public static BlockPos marsHeart() {
		double[] c = ParadisoGeometry.centre(Sphere.MARS);
		return BlockPos.containing(c[0], ParadisoGeometry.topY(Sphere.MARS) + 1, c[1]);
	}

	/** Is this player standing on Mars's cross of light (either arm, anywhere along it)? */
	public static boolean onCross(ServerPlayer player) {
		BlockPos heart = marsHeart();
		double dx = Math.abs(player.getX() - (heart.getX() + 0.5));
		double dz = Math.abs(player.getZ() - (heart.getZ() + 0.5));
		return (dx < 2 && dz < 14 || dz < 2 && dx < 14) && Math.abs(player.getY() - heart.getY()) < 3;
	}

	private static void marsStart(ServerLevel level, ServerPlayer player) {
		BlockPos heart = marsHeart();
		if (marsWave > 0) {
			if (player.blockPosition().distSqr(heart) < 30 * 30) {
				MARS_FIGHTERS.add(player.getUUID());
			}
			return;
		}
		// the Guard comes for whoever steps onto the cross (it used to wait for its very heart, which nobody found)
		if (player.isCreative() || !onCross(player)) {
			return;
		}
		MARS_FIGHTERS.clear();
		MARS_FIGHTERS.add(player.getUUID());
		marsWave = 1;
		marsSeen = level.getGameTime();
		Heaven.angels(level, heart, 2, MARS_TAG);
		for (ServerPlayer p : level.players()) {
			if (p.blockPosition().distSqr(heart) < 40 * 40) {
				Dialogue.notice(p, Component.literal("The warriors of Mars test your arm: the Angelic Guard is coming down. Beat both waves.")
						.withStyle(ChatFormatting.GOLD));
				guide(level, p, Hearts.soul(p), Sphere.MARS);
			}
		}
	}

	/** The bout goes on while anyone fights it; each wave cleared brings the next; the last cleared passes everyone in it. */
	private static void mars(ServerLevel level) {
		if (marsWave == 0) {
			return;
		}
		BlockPos heart = marsHeart();
		long now = level.getGameTime();
		boolean anyone = level.players().stream().anyMatch(p -> !p.isSpectator() && p.isAlive() && MARS_FIGHTERS.contains(p.getUUID())
				&& p.blockPosition().distSqr(heart) < 40 * 40);
		if (anyone) {
			marsSeen = now;
		} else if (now - marsSeen > 30 * 20) {
			endMars(level);
			return;
		}
		boolean clear = level.getEntities(net.thesmallthings.hellcraft.entity.HellEntities.ANGEL, e -> e.isAlive() && e.entityTags().contains(MARS_TAG)).isEmpty();
		if (!clear) {
			return;
		}
		if (marsWave < MARS_WAVES) {
			marsWave++;
			Heaven.angels(level, heart, 3, MARS_TAG);
			for (UUID id : MARS_FIGHTERS) {
				if (level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p) {
					Dialogue.status(p, Component.literal("Wave " + marsWave + " of " + MARS_WAVES).withStyle(ChatFormatting.GOLD));
				}
			}
			return;
		}
		for (UUID id : new ArrayList<>(MARS_FIGHTERS)) {
			if (level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p && p.level() == level && p.isAlive()
					&& p.blockPosition().distSqr(heart) < 40 * 40) {
				pass(p, Sphere.MARS);
			}
		}
		endMars(level);
	}

	private static void endMars(ServerLevel level) {
		for (Entity e : level.getEntities(net.thesmallthings.hellcraft.entity.HellEntities.ANGEL, e -> e.entityTags().contains(MARS_TAG))) {
			e.discard();
		}
		marsWave = 0;
		MARS_FIGHTERS.clear();
	}

	private static int marsAlive(ServerLevel level) {
		return level.getEntities(net.thesmallthings.hellcraft.entity.HellEntities.ANGEL, e -> e.isAlive() && e.entityTags().contains(MARS_TAG)).size();
	}

	/** Mars's bout is over (or never started): its Guard goes back up. ParadisoRestore calls this when Mars is put back. */
	public static void resetMars(ServerLevel level) {
		if (marsWave > 0) {
			endMars(level);
		}
	}

	/** For /hellcraft debug test paradiso and the client test: is Mars's bout running, and how many of its angels are alive? */
	public static String marsStatus(ServerLevel level) {
		int alive = marsAlive(level);
		return marsWave == 0 ? "Mars: no bout" : "Mars: wave " + marsWave + ", " + alive + " angels, " + MARS_FIGHTERS.size() + " fighting";
	}

	// -------------------------------------------------------------------------------------------- passing

	/** Passes a sphere's trial for a player: its column opens, and a blessing. */
	public static void pass(ServerPlayer player, Sphere s) {
		HellState.Soul soul = Hearts.soul(player);
		if (Paradiso.passed(soul, s)) {
			return;
		}
		soul.spheres |= 1 << s.ordinal();
		HellState.get(player.level().getServer()).setDirty();
		Map<Sphere, Integer> taken = TAKEN.get(player.getUUID());
		if (taken != null) {
			taken.remove(s);
		}
		MERCURY_START.remove(player.getUUID());
		MapSync.send(player);
		player.heal(player.getMaxHealth());
		player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
		player.giveExperienceLevels(3);
		BloodItems.give(player, BloodItems.fragment(1));
		Feedback.sound(player, HellSounds.UI_TRIUMPH.value(), SoundSource.MASTER, 1.0f, 1.07f);
		Sphere next = s.last() ? null : ParadisoGeometry.SPHERES[s.ordinal() + 1];
		Dialogue.headline(player, "Trial passed: " + s.title, ChatFormatting.GOLD, "Healed, 3 levels and a Blood Fragment."
				+ (next == null ? "" : " The column of light now lifts you to " + next.title + "."));
		if (s == Sphere.SATURN && !soul.seraphWings) {
			Dialogue.notice(player, Component.literal("At the top of the ladder a white feather drifts past and is gone. Seraph Wings "
					+ "are the Seraph's to give, in the Primum Mobile: one pair each time it falls, to whoever fights it best (rank S or better).")
					.withStyle(ChatFormatting.AQUA));
		}
	}

	public static void forget(ServerPlayer player) {
		TAKEN.remove(player.getUUID());
		MERCURY_START.remove(player.getUUID());
		GUIDED.remove(player.getUUID());
		PROGRESS.remove(player.getUUID());
	}
}
