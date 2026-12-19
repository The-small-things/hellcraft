package net.thesmallthings.hellcraft.hazard;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.monster.Centaur;
import net.thesmallthings.hellcraft.entity.monster.Harpy;
import net.thesmallthings.hellcraft.entity.monster.Heretic;
import net.thesmallthings.hellcraft.net.MapSync;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Shrines;
import net.thesmallthings.hellcraft.world.Zone;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Lower Hell's own monsters, brought out near the souls passing through: a centaur on each bank beside every ford of
 * the river of blood (they keep their posts), the heretics who climb out of the ground of Heresy and its burning tombs,
 * and the harpies that roost over the Wood and come when its trees scream (LowerRules calls those two). layerMonsters
 * turns them all off.
 */
public final class LowerMonsters {
	private LowerMonsters() {
	}

	/** A centaur's post: which ford, which bank, and where it stands. */
	public record Post(int ford, boolean outer, double x, double z) {
		String tag() {
			return "hellcraft_post_" + ford + (outer ? "o" : "i");
		}
	}

	private static List<Post> posts;
	/** How close a soul must come to a ford for its centaurs to take their posts. */
	private static final double POST_RANGE = 96;
	private static final int HERETICS_NEAR = 4;

	/** The posts beside each ford: on both banks, a little to one side of the crossing, on firm ground. */
	/** The map's size changed ({@link net.thesmallthings.hellcraft.world.MapScale}). */
	public static synchronized void forget() {
		posts = null;
	}

	public static synchronized List<Post> posts() {
		if (posts != null) {
			return posts;
		}
		List<Post> out = new ArrayList<>();
		int ford = 0;
		for (int k = 0; k < 12; k++) {
			if (k % 3 == 0) {
				continue;
			}
			double a = InfernoGeometry.wayDownAngle(k);
			for (boolean outer : new boolean[]{true, false}) {
				// stand 9 blocks to one side of the ford, at the first dry ground back from the blood
				double side = 9.0 / InfernoGeometry.scaled(1065.0);
				double b = a + (outer ? side : -side);
				double r0 = InfernoGeometry.scaled(outer ? 1190 : 960);
				double step = outer ? -1 : 1;
				double bank = r0;
				for (double r = r0; outer ? r > InfernoGeometry.scaled(1000) : r < InfernoGeometry.scaled(1150); r += step) {
					if (InfernoGeometry.fluidAt(Math.cos(b) * r, Math.sin(b) * r) != InfernoGeometry.Fluid.NONE) {
						bank = r - step * 3;
						break;
					}
				}
				out.add(new Post(ford, outer, Math.cos(b) * bank, Math.sin(b) * bank));
			}
			ford++;
		}
		posts = out;
		return posts;
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 100 != 50 || !HellConfig.get().layerMonsters) {
			return;
		}
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level) || level.getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}
		roam(level);
		for (Post post : posts()) {
			ServerPlayer near = null;
			for (ServerPlayer p : level.players()) {
				if (!p.isSpectator() && Math.hypot(p.getX() - post.x(), p.getZ() - post.z()) < POST_RANGE) {
					near = p;
					break;
				}
			}
			if (near == null) {
				continue;
			}
			BlockPos at = BlockPos.containing(post.x(), 0, post.z());
			if (!level.isLoaded(at)) {
				continue;
			}
			boolean manned = !level.getEntitiesOfClass(Centaur.class, new AABB(post.x() - 48, -64, post.z() - 48, post.x() + 48, 320, post.z() + 48),
					c -> c.entityTags().contains(post.tag())).isEmpty();
			if (!manned) {
				man(level, post);
			}
			MapSync.unlockCodex(near, "centaur");
		}
	}

	private static void man(ServerLevel level, Post post) {
		Centaur centaur = HellEntities.CENTAUR.create(level, EntitySpawnReason.NATURAL);
		if (centaur == null) {
			return;
		}
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(post.x()), (int) Math.floor(post.z()));
		centaur.snapTo(post.x(), y, post.z(), level.getRandom().nextFloat() * 360, 0);
		centaur.addTag(post.tag());
		centaur.post(new Vec3(post.x(), y, post.z()));
		level.addFreshEntity(centaur);
	}

	/** How many roaming heretics, and roosting harpies, may be about one soul (within ROAM_RANGE). */
	private static final int HERETICS_ROAMING = 3;
	private static final int HARPIES_ROOSTING = 2;
	private static final double ROAM_RANGE = 48;

	/**
	 * Every five seconds, now and then: a heretic climbs out of the ground of Heresy, and a harpy settles over the Wood of
	 * the Suicides, near each soul in those circles (they came before only when a tomb blasted beside you, or the trees
	 * screamed, and playtesters never met them). Creative players see them too, so a builder can tell they're there.
	 */
	private static void roam(ServerLevel level) {
		for (ServerPlayer p : level.players()) {
			if (p.isSpectator()) {
				continue;
			}
			Zone zone = InfernoGeometry.zoneAt(p.getX(), p.getZ());
			AABB round = p.getBoundingBox().inflate(ROAM_RANGE);
			if (zone == Zone.HERESY && level.getRandom().nextFloat() < 0.4f
					&& level.getEntitiesOfClass(Heretic.class, round).size() < HERETICS_ROAMING) {
				BlockPos at = roamSpot(level, p, zone);
				if (at != null) {
					Heretic heretic = HellEntities.HERETIC.create(level, EntitySpawnReason.NATURAL);
					if (heretic != null) {
						heretic.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
						if (level.noCollision(heretic)) {
							level.addFreshEntity(heretic);
							heretic.rise();
							MapSync.unlockCodex(p, "heretic");
						}
					}
				}
			}
			if (zone == Zone.WOOD_OF_SUICIDES && level.getRandom().nextFloat() < 0.3f
					&& level.getEntitiesOfClass(Harpy.class, round, Harpy::roosting).size() < HARPIES_ROOSTING) {
				BlockPos at = roamSpot(level, p, zone);
				if (at != null) {
					Harpy harpy = HellEntities.HARPY.create(level, EntitySpawnReason.NATURAL);
					if (harpy != null) {
						Vec3 roost = new Vec3(at.getX() + 0.5, at.getY() + 10 + level.getRandom().nextInt(4), at.getZ() + 0.5);
						harpy.snapTo(roost.x, roost.y, roost.z, level.getRandom().nextFloat() * 360, 0);
						harpy.roost(roost);
						level.addFreshEntity(harpy);
						MapSync.unlockCodex(p, "harpy");
					}
				}
			}
		}
	}

	/** Ground in this circle 20 to 36 blocks from the soul, loaded, off the roads and out of the Rests; null if none found. */
	@Nullable
	private static BlockPos roamSpot(ServerLevel level, ServerPlayer p, Zone zone) {
		for (int tries = 0; tries < 6; tries++) {
			double a = level.getRandom().nextDouble() * Math.PI * 2;
			double d = 20 + level.getRandom().nextDouble() * 16;
			int x = (int) Math.floor(p.getX() + Math.cos(a) * d);
			int z = (int) Math.floor(p.getZ() + Math.sin(a) * d);
			if (InfernoGeometry.zoneAt(x, z) != zone || InfernoGeometry.onRoad(x, z) || !level.isLoaded(new BlockPos(x, 0, z))) {
				continue;
			}
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos at = new BlockPos(x, y, z);
			if (y <= level.getMinY() + 1 || Shrines.near(level, at) || !level.getFluidState(at.below()).isEmpty()
					|| !level.getFluidState(at).isEmpty()) {
				continue;
			}
			return at;
		}
		return null;
	}

	/** A heretic climbs out of a tomb that just blasted (now and then, and not too many at once). */
	public static void heretic(ServerLevel level, Vec3 tomb, ServerPlayer witness) {
		if (!HellConfig.get().layerMonsters || level.getDifficulty() == Difficulty.PEACEFUL || level.getRandom().nextFloat() > 0.25f) {
			return;
		}
		if (level.getEntitiesOfClass(Heretic.class, new AABB(BlockPos.containing(tomb)).inflate(32)).size() >= HERETICS_NEAR) {
			return;
		}
		Heretic heretic = HellEntities.HERETIC.create(level, EntitySpawnReason.EVENT);
		if (heretic == null) {
			return;
		}
		heretic.snapTo(tomb.x, tomb.y, tomb.z, level.getRandom().nextFloat() * 360, 0);
		level.addFreshEntity(heretic);
		heretic.rise();
		MapSync.unlockCodex(witness, "heretic");
	}

	/** The harpies come out of the canopy, crying, when the trees scream. */
	public static void harpies(ServerLevel level, ServerPlayer prey, int count) {
		if (!HellConfig.get().layerMonsters || level.getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}
		// the harpies roosting nearby answer first
		for (Harpy roosting : level.getEntitiesOfClass(Harpy.class, prey.getBoundingBox().inflate(ROAM_RANGE), Harpy::roosting)) {
			roosting.rouse(prey);
		}
		for (int i = 0; i < count; i++) {
			Harpy harpy = HellEntities.HARPY.create(level, EntitySpawnReason.EVENT);
			if (harpy == null) {
				return;
			}
			double a = level.getRandom().nextDouble() * Math.PI * 2;
			double d = 12 + level.getRandom().nextDouble() * 6;
			double x = prey.getX() + Math.cos(a) * d;
			double z = prey.getZ() + Math.sin(a) * d;
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
			harpy.snapTo(x, Math.max(ground, prey.getY()) + 8 + level.getRandom().nextInt(4), z, (float) Math.toDegrees(a) + 90, 0);
			harpy.setTarget(prey);
			level.addFreshEntity(harpy);
			harpy.shriek();
		}
		MapSync.unlockCodex(prey, "harpy");
	}

	/** For the smoke test: every ford has a post on each bank, on dry ground in Violence. */
	public static String selfTest() {
		List<Post> all = posts();
		boolean dry = all.stream().allMatch(p -> InfernoGeometry.fluidAt(p.x(), p.z()) == InfernoGeometry.Fluid.NONE);
		long inViolence = all.stream().filter(p -> InfernoGeometry.zoneAt(p.x(), p.z()).circle() == Zone.PHLEGETHON.circle()
				|| InfernoGeometry.zoneAt(p.x(), p.z()) == Zone.HERESY).count();
		return "Lower monsters test: " + all.size() + " centaur posts, all dry=" + dry + ", by the river=" + (inViolence == all.size());
	}
}
