package net.thesmallthings.hellcraft.hazard;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.blood.BloodAltar;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.entity.monster.Harpy;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Shrines;
import net.thesmallthings.hellcraft.world.Spine;
import net.thesmallthings.hellcraft.world.Tombs;
import net.thesmallthings.hellcraft.world.WorldOptions;
import net.thesmallthings.hellcraft.world.Zone;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The lower circles' rules (P3: each punishment turned into something you play with), on the server side:
 * <ul>
 *     <li><b>Heresy: the tombs blast fire in turn.</b> Every open tomb (Tombs) warns with a red circle, then blasts a
 *     column of fire for a moment; they go in diagonal waves, so watch the rhythm and cross between blasts.</li>
 *     <li><b>Violence, the Wood of the Suicides: sneak.</b> The wood is a thicket of gnarled trees and black thorns
 *     (SuicideTreeFeature, ThornsBlock). Running off the road, or walking through the branches and thorns without sneaking, makes
 *     noise; too much and the trees scream, and the harpies come. Breaking a branch, a thorn or a bush makes a tree scream
 *     at once. The thorns also tear whoever doesn't sneak.</li>
 *     <li><b>Violence, the Burning Sands: fire falls in waves.</b> The sky reddens and a countdown warns, then fire
 *     rains on the open sand for a few seconds. Get under one of the rock arches (or into water) until it passes.</li>
 * </ul>
 * A Blood Ward, a Virgil's Rest and the Spines shelter you, as from every torment.
 */
public final class LowerRules {
	private LowerRules() {
	}

	static final int HINT_TOMBS = 32;
	static final int HINT_SANDS = 33;
	static final int HINT_WOOD = 34;

	/** How near a player a tomb must be for its rhythm to run (blocks). */
	private static final int TOMB_RANGE = 28;

	/** The Burning Sands' rhythm (ticks of game time): calm, then a warning, then the fire falls. */
	public static final int SANDS_PERIOD = 480;
	public static final int SANDS_WARN_AT = 280;
	public static final int SANDS_FIRE_AT = 360;

	/**
	 * The Wood's noise (counted every half second): a warning at WOOD_WARN, the scream at WOOD_SCREAM; walking and running
	 * add no noise for WOOD_CALM ticks after (breaking a branch screams regardless).
	 */
	public static final int WOOD_WARN = 4;
	public static final int WOOD_SCREAM = 8;
	private static final int WOOD_CALM = 400;
	/** How far round a player brushing past branches counts (blocks). */
	private static final int BRUSH = 2;
	/** A scream calls no more harpies while this many are within HARPY_RANGE of the player already. */
	private static final int HARPIES_NEAR = 6;
	private static final double HARPY_RANGE = 48;
	private static final Map<UUID, Integer> NOISE = new HashMap<>();
	private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
	private static final Map<UUID, Long> CALM_UNTIL = new HashMap<>();

	public static void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level) || !HellConfig.get().circleHazards) {
			return;
		}
		long now = level.getGameTime();
		Set<Tombs.Tomb> tombs = new HashSet<>();
		for (ServerPlayer p : level.players()) {
			if (p.isSpectator()) {
				continue;
			}
			Zone zone = InfernoGeometry.zoneAt(p.getX(), p.getZ());
			if (zone == Zone.HERESY && WorldOptions.current().tombFire()) {
				int x = (int) Math.floor(p.getX());
				int z = (int) Math.floor(p.getZ());
				tombs.addAll(Tombs.within(x - TOMB_RANGE, z - TOMB_RANGE, x + TOMB_RANGE, z + TOMB_RANGE));
			}
			if (zone == Zone.BURNING_SANDS) {
				sands(p, level, now);
			}
			if (now % 10 == 0) {
				wood(p, level, zone, now);
			}
		}
		for (Tombs.Tomb t : tombs) {
			tomb(level, t, now);
		}
	}

	static boolean exempt(ServerPlayer p) {
		return p.isSpectator() || p.isCreative() || CircleHazards.warded(p) || Spine.shelters(p) || Shrines.shelters(p);
	}

	// ------------------------------------------------------------------ Heresy: the tombs

	/** The top of a tomb's walls (its fire burns one block below). */
	private static double tombTop(ServerLevel level, Tombs.Tomb t) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(t.centreX()), (int) Math.floor(t.centreZ()));
	}

	private static void tomb(ServerLevel level, Tombs.Tomb t, long now) {
		if (!level.isLoaded(BlockPos.containing(t.centreX(), 64, t.centreZ()))) {
			return;
		}
		int phase = t.phase(now);
		double y = tombTop(level, t);
		Vec3 centre = new Vec3(t.centreX(), y, t.centreZ());
		if (phase == 0) {
			Danger.circle(level, Danger.Colour.RED, centre, Tombs.REACH, Tombs.WARN);
			level.playSound(null, BlockPos.containing(centre), HellSounds.RULES_TOMB_RUMBLE.value(), SoundSource.BLOCKS, 1.5f, 0.9f);
		} else if (phase < Tombs.WARN) {
			if (phase % 4 == 0) {
				level.sendParticles(ParticleTypes.LARGE_SMOKE, centre.x, y, centre.z, 3, 0.6, 0.1, 0.6, 0.02);
			}
		} else if (phase < Tombs.WARN + Tombs.BLAST) {
			if (phase == Tombs.WARN) {
				level.playSound(null, BlockPos.containing(centre), HellSounds.RULES_TOMB_BLAST.value(), SoundSource.BLOCKS, 2.0f, 0.88f);
				ServerPlayer witness = level.getNearestPlayer(centre.x, centre.y, centre.z, 20, false) instanceof ServerPlayer sp ? sp : null;
				if (witness != null && !exempt(witness)) {
					LowerMonsters.heretic(level, centre, witness);
				}
			}
			// a roaring column of fire: jets shot straight up out of the tomb, smoke and sparks over them
			for (int i = 0; i < 14; i++) {
				double ox = (level.getRandom().nextDouble() - 0.5) * 1.6;
				double oz = (level.getRandom().nextDouble() - 0.5) * 1.6;
				level.sendParticles(i % 3 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, true, false, centre.x + ox, y + 0.2, centre.z + oz, 0,
						ox * 0.05, 0.55 + level.getRandom().nextDouble() * 0.35, oz * 0.05, 1.0);
			}
			if (phase % 3 == 0) {
				level.sendParticles(ParticleTypes.LARGE_SMOKE, true, false, centre.x, y + 7, centre.z, 4, 0.6, 0.6, 0.6, 0.03);
				level.sendParticles(ParticleTypes.LAVA, centre.x, y + 1, centre.z, 2, 0.5, 0.2, 0.5, 0.0);
			}
			if (phase % 5 == 0) {
				burn(level, t, centre);
			}
		}
	}

	private static void burn(ServerLevel level, Tombs.Tomb t, Vec3 centre) {
		for (ServerPlayer p : level.players()) {
			if (exempt(p)) {
				continue;
			}
			double dy = p.getY() - centre.y;
			if (dy < -2 || dy > 8 || Math.hypot(p.getX() - centre.x, p.getZ() - centre.z) > Tombs.REACH) {
				continue;
			}
			p.igniteForSeconds(4.0f);
			p.hurtServer(level, level.damageSources().inFire(), 3.0f);
			// no hint from Virgil: the circle's card says the same as you come in
		}
	}

	// ------------------------------------------------------------------ Violence: the Wood of the Suicides

	private static void wood(ServerPlayer p, ServerLevel level, Zone zone, long now) {
		UUID id = p.getUUID();
		Vec3 last = LAST_POS.put(id, p.position());
		if (zone != Zone.WOOD_OF_SUICIDES || exempt(p)) {
			NOISE.remove(id);
			return;
		}
		double moved = last == null ? 0 : Math.hypot(p.getX() - last.x, p.getZ() - last.z);
		int noise = NOISE.getOrDefault(id, 0);
		boolean sneaking = p.isShiftKeyDown();
		boolean branches = moved > 0.8 && !sneaking && amongBranches(level, p);
		// running off the Pilgrim Road is loud, more so through the branches; walking only where you brush past them
		boolean running = moved > 0.8 && !sneaking && p.isSprinting() && !InfernoGeometry.onRoad(p.getX(), p.getZ());
		if (branches || running) {
			noise += running && branches ? 2 : 1;
		} else if (noise > 0 && (sneaking || moved < 0.2)) {
			noise--;
		}
		noise(p, level, noise, now);
	}

	/** What counts as a branch of the Wood: its trees (logs, leaves, roots), its thorns and any bush. */
	public static boolean branch(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(HellBlocks.THORNS) || state.is(Blocks.DEAD_BUSH)
				|| state.is(Blocks.MANGROVE_ROOTS);
	}

	/**
	 * Breaking a branch in the Wood (CircleHazards hears it): the tree cries out at once ("Why dost thou rend me?") and the
	 * harpies come, however recently they last came; HARPIES_NEAR keeps their number in check.
	 */
	public static void branchBroken(ServerPlayer p) {
		if (exempt(p)) {
			return;
		}
		CircleHazards.hintOnce(p, HINT_WOOD, "Sneak through the Wood of the Suicides and leave the branches be, or the trees scream and the harpies come.");
		scream(p, p.level(), p.level().getGameTime(), true);
	}

	private static void noise(ServerPlayer p, ServerLevel level, int noise, long now) {
		UUID id = p.getUUID();
		if (now < CALM_UNTIL.getOrDefault(id, 0L)) {
			NOISE.remove(id);
			return;
		}
		int before = NOISE.getOrDefault(id, 0);
		NOISE.put(id, noise);
		if (noise >= WOOD_SCREAM) {
			scream(p, level, now, false);
		} else if (noise >= WOOD_WARN && before < WOOD_WARN) {
			level.playSound(null, p.blockPosition(), HellSounds.RULES_THORNS.value(), SoundSource.BLOCKS, 1.0f, 0.9f);
			Dialogue.status(p, Component.literal("Branches crack and the trees groan... sneak, or they'll scream!").withStyle(ChatFormatting.GOLD));
			CircleHazards.hintOnce(p, HINT_WOOD, "Sneak through the Wood of the Suicides and leave the branches be, or the trees scream and the harpies come.");
		}
	}

	/** Branches or thorns close by (two blocks round, up to head height): brushing past them is what makes the noise. */
	private static boolean amongBranches(ServerLevel level, ServerPlayer p) {
		BlockPos feet = p.blockPosition();
		for (BlockPos b : BlockPos.betweenClosed(feet.offset(-BRUSH, 0, -BRUSH), feet.offset(BRUSH, 2, BRUSH))) {
			if (branch(level.getBlockState(b))) {
				return true;
			}
		}
		return false;
	}

	private static void scream(ServerPlayer p, ServerLevel level, long now, boolean broken) {
		NOISE.remove(p.getUUID());
		CALM_UNTIL.put(p.getUUID(), now + WOOD_CALM);
		level.playSound(null, p.blockPosition(), HellSounds.RULES_TREE_SCREAM.value(), SoundSource.HOSTILE, 2.0f, 0.88f);
		BlockPos feet = p.blockPosition();
		for (BlockPos b : BlockPos.betweenClosed(feet.offset(-5, -1, -5), feet.offset(5, 6, 5))) {
			if (level.getBlockState(b).is(BlockTags.LOGS) && level.getRandom().nextInt(6) == 0) {
				level.sendParticles(BloodAltar.BLOOD, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.0);
			}
		}
		int near = level.getEntitiesOfClass(Harpy.class, p.getBoundingBox().inflate(HARPY_RANGE)).size();
		int come = Math.min(2 + level.getRandom().nextInt(2), HARPIES_NEAR - near);
		String cry = broken ? "\"Why dost thou rend me?\" The tree screams" : "The trees scream";
		Dialogue.status(p, Component.literal(cry + (come > 0 ? ": the harpies are coming!" : ": the harpies are already on you!"))
				.withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
		if (come > 0) {
			LowerMonsters.harpies(level, p, come);
		}
	}

	// ------------------------------------------------------------------ Violence: the Burning Sands

	/** Where the Sands are in their rhythm (0..SANDS_PERIOD-1), the same for everyone. */
	public static int sandsPhase(long gameTime) {
		return (int) Math.floorMod(gameTime, (long) SANDS_PERIOD);
	}

	public static boolean fireFalling(long gameTime) {
		return sandsPhase(gameTime) >= SANDS_FIRE_AT;
	}

	/** Under a roof of any kind (a rock arch, a tunnel), in water, or proof against fire. */
	static boolean sheltered(ServerPlayer p, ServerLevel level) {
		return !level.canSeeSky(BlockPos.containing(p.getX(), p.getEyeY(), p.getZ())) || p.isInWater()
				|| p.hasEffect(MobEffects.FIRE_RESISTANCE);
	}

	private static void sands(ServerPlayer p, ServerLevel level, long now) {
		int phase = sandsPhase(now);
		if (phase < SANDS_WARN_AT) {
			return;
		}
		boolean safe = sheltered(p, level);
		if (phase < SANDS_FIRE_AT) {
			// the warning: the sky reddens, embers drift high above, and a countdown
			if (phase == SANDS_WARN_AT) {
				level.playSound(null, p.blockPosition(), HellSounds.RULES_SAND_BREATH.value(), SoundSource.AMBIENT, 1.5f, 0.85f);
			}
			if (phase % 4 == 0) {
				level.sendParticles(ParticleTypes.LAVA, true, false, p.getX(), p.getY() + 18, p.getZ(), 4, 10, 2, 10, 0.0);
			}
			if (phase % 20 == 0 && !exempt(p)) {
				int seconds = (SANDS_FIRE_AT - phase + 19) / 20;
				Dialogue.status(p, Component.literal(safe ? "Fire will fall in " + seconds + "... you're under cover. Stay there."
						: "Fire will fall in " + seconds + "... get under a rock!").withStyle(safe ? ChatFormatting.GOLD : ChatFormatting.RED, ChatFormatting.BOLD));
			}
			return;
		}
		// the fire falls: "dilated flakes of fire, falling slowly"
		if (phase % 2 == 0) {
			level.sendParticles(ParticleTypes.FLAME, true, false, p.getX(), p.getY() + 8, p.getZ(), 14, 9, 3, 9, 0.02);
			level.sendParticles(ParticleTypes.FALLING_LAVA, true, false, p.getX(), p.getY() + 10, p.getZ(), 10, 9, 2, 9, 0.0);
		}
		if (phase == SANDS_FIRE_AT) {
			level.playSound(null, p.blockPosition(), HellSounds.HAZARD_FLARE.value(), SoundSource.AMBIENT, 1.5f, 0.9f);
		}
		if (phase % 10 != 0 || exempt(p) || safe) {
			return;
		}
		p.igniteForSeconds(4.0f);
		p.hurtServer(level, level.damageSources().inFire(), 1.5f);
		Dialogue.status(p, Component.literal("Fire is falling: get under a rock!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		CircleHazards.hintOnce(p, HINT_SANDS, "On the Burning Sands fire falls in waves. When the countdown starts, get under a rock arch (or into water) until it passes.");
	}

	/** For the smoke test: the tombs and the Sands' rhythm. */
	public static String selfTest() {
		List<Tombs.Tomb> tombs = Tombs.within((int) InfernoGeometry.scaled(1150), -150, (int) InfernoGeometry.scaled(1350), 150);
		boolean inHeresy = !tombs.isEmpty() && tombs.stream().allMatch(t -> InfernoGeometry.zoneAt(t.centreX(), t.centreZ()) == Zone.HERESY);
		int[] slots = new int[Tombs.SLOTS];
		tombs.forEach(t -> slots[t.slot()]++);
		boolean everySlot = java.util.Arrays.stream(slots).allMatch(n -> n > 0);
		boolean noneOnRoad = tombs.stream().noneMatch(t -> InfernoGeometry.onRoad(t.centreX(), t.centreZ()));
		boolean rhythm = !fireFalling(SANDS_FIRE_AT - 1) && fireFalling(SANDS_FIRE_AT) && !fireFalling(SANDS_PERIOD);
		return "Lower rules test: " + tombs.size() + " tombs near the east road, in Heresy=" + inHeresy + ", every slot used=" + everySlot
				+ ", none on the road=" + noneOnRoad + "; sands rhythm=" + rhythm + "; circle " + Circle.HERESY.depth();
	}

	/**
	 * For the smoke test: the Wood of the Suicides is a thicket. Counts the trees' logs and the thorns in the chunk the
	 * smoke test loads beside the east road (the chunk holding x = scaled(970)) and the next one south, and checks the road
	 * through them is clear.
	 */
	public static String woodTest(ServerLevel level) {
		int logs = 0;
		int thorns = 0;
		boolean roadClear = true;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int x0 = ((int) Math.floor(InfernoGeometry.scaled(970))) & ~15;
		// the road's own chunk and the one beside it (since 3.7 the trees keep a few blocks back from the road, so the road's
		// chunk alone holds fewer); the second is generated here if need be
		level.getChunk(x0 >> 4, 1);
		for (int x = x0; x < x0 + 16; x++) {
			for (int z = 0; z < 32; z++) {
				boolean road = InfernoGeometry.onRoad(x + 0.5, z + 0.5);
				int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
				for (int y = ground - 3; y < ground + 12; y++) {
					BlockState state = level.getBlockState(pos.set(x, y, z));
					boolean branch = state.is(BlockTags.LOGS);
					boolean thorn = state.is(HellBlocks.THORNS);
					logs += branch ? 1 : 0;
					thorns += thorn ? 1 : 0;
					if (road && (branch || thorn) && y <= ground + 3) {
						roadClear = false;
					}
				}
			}
		}
		// the thorns are their own item (they drop themselves), and breaking a thorn, a bush or a tree counts as a branch
		boolean carried = HellBlocks.THORNS.asItem() != Items.AIR;
		boolean branches = branch(HellBlocks.THORNS.defaultBlockState()) && branch(Blocks.DEAD_BUSH.defaultBlockState())
				&& branch(Blocks.DARK_OAK_LOG.defaultBlockState()) && !branch(Blocks.STONE.defaultBlockState());
		return "Wood test: " + logs + " logs and " + thorns + " thorns by the east road, thicket=" + (logs >= 40 && thorns >= 4)
				+ ", road clear=" + roadClear + ", thorns carried=" + carried + ", branches=" + branches;
	}
}
