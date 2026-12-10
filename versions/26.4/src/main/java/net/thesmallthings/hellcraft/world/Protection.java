package net.thesmallthings.hellcraft.world;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.hazard.guardian.Guardian;
import net.thesmallthings.hellcraft.net.Dialogue;
import org.jetbrains.annotations.Nullable;

/**
 * Landmark protection (3.7): even on an anarchy server, the places everyone needs can't be broken or built over. Players
 * can't break blocks of, or place blocks, fluids or fire in: Virgil's Rests (12 blocks round the altar), the Gate of Hell
 * and the Walls of Dis (their walls, towers and gates, and the gatehouses beside each gate), the guardians' lair arenas, the
 * Noble Castle and the Hall of the Damned. Chests, doors and altars there still work. Creative players and operators
 * (gamemaster level) build freely; config {@code protectLandmarks} turns it off.
 */
public final class Protection {
	private Protection() {
	}

	/** How far round a Rest's altar, and how far above or below its floor, the Rest is protected. */
	public static final int REST_RADIUS = 12;
	private static final int REST_HEIGHT = 16;
	/** Round each gate's centre: the gate and its two gatehouses. */
	private static final int GATE_RADIUS = 16;
	private static final double LAIR_RADIUS = 26;
	private static final int HALL_RADIUS = 18;

	public static void register() {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (level instanceof ServerLevel server && refuse(server, player, pos)) {
				return false;
			}
			return true;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(level instanceof ServerLevel server)) {
				return InteractionResult.PASS;
			}
			ItemStack held = player.getItemInHand(hand);
			if (!(held.getItem() instanceof BlockItem || held.getItem() instanceof BucketItem || held.is(Items.FLINT_AND_STEEL)
					|| held.is(Items.FIRE_CHARGE) || held.is(Items.END_CRYSTAL))) {
				return InteractionResult.PASS;
			}
			// the block would go beside the one clicked (or into it, when that one can be replaced)
			BlockPos target = level.getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
			return refuse(server, player, target) ? InteractionResult.FAIL : InteractionResult.PASS;
		});
	}

	/** True (and the player told why) when this player may not change the block here. */
	private static boolean refuse(ServerLevel level, Player player, BlockPos pos) {
		if (!HellConfig.get().protectLandmarks || player.isCreative() || player.isSpectator()) {
			return false;
		}
		if (player instanceof ServerPlayer sp && sp.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			return false;
		}
		String what = landmark(level, pos);
		if (what == null) {
			return false;
		}
		if (player instanceof ServerPlayer sp) {
			Dialogue.status(sp, Component.literal(what + " is a landmark: it can't be broken or built on.").withStyle(ChatFormatting.GOLD));
		}
		return true;
	}

	/** The landmark this block belongs to ("A Virgil's Rest", "The Gate of Hell"...), or null. */
	@Nullable
	public static String landmark(ServerLevel level, BlockPos pos) {
		if (level.dimension() == Level.NETHER && HellWorldgen.isInferno(level.getServer().overworld())) {
			// the Great Forge and Vulcan's forges out in the Nether (3.7), where they stand: their halls and tunnels
			int k = ForgeGeometry.nearestVulcanForge(pos.getX() + 0.5, pos.getZ() + 0.5);
			BlockPos c = VulcanForges.centre(level, k);
			if (c != null) {
				double dx = c.getX() + 0.5 - (pos.getX() + 0.5);
				double dz = c.getZ() + 0.5 - (pos.getZ() + 0.5);
				if (dx * dx + dz * dz < 23.0 * 23.0 && pos.getY() >= c.getY() - 5 && pos.getY() <= c.getY() + 22
						&& VulcanForges.stands(level, k)) {
					return k == 0 ? "The Great Forge of Dis" : "Vulcan's forge";
				}
			}
			return null;
		}
		if (level.dimension() != Level.OVERWORLD || !HellWorldgen.isInferno(level)) {
			return null;
		}
		MinecraftServer server = level.getServer();
		double x = pos.getX() + 0.5;
		double z = pos.getZ() + 0.5;
		ShrineSites.Site site = ShrineSites.nearest(x, z);
		if (site != null) {
			Integer floor = HellState.get(server).shrines.get(site.id());
			double dx = site.x() + 0.5 - x;
			double dz = site.z() + 0.5 - z;
			if (floor != null && dx * dx + dz * dz <= REST_RADIUS * REST_RADIUS && Math.abs(pos.getY() - floor) < REST_HEIGHT) {
				return "A Virgil's Rest";
			}
		}
		HellState.GlobalSpot hall = HellState.get(server).hall;
		if (hall != null && hall.dimension() == Level.OVERWORLD && hall.pos().distSqr(pos) <= (double) HALL_RADIUS * HALL_RADIUS) {
			return "The Hall of the Damned";
		}
		return geometry(x, pos.getY(), z);
	}

	/** The landmarks that come from the map's shape alone (walls, gates, lairs, the castle), or null. */
	@Nullable
	static String geometry(double x, int y, double z) {
		double ground = InfernoGeometry.surfaceHeight(x, z, 0);
		if (y < ground - 8) {
			// underground (a crypt, a mine) is anyone's
			return null;
		}
		double r = Math.sqrt(x * x + z * z);
		if (InfernoGeometry.nearGateWall(r, GATE_RADIUS)) {
			if (InfernoGeometry.gateWallAt(x, z) != InfernoGeometry.WallPart.NONE) {
				return "The Gate of Hell";
			}
			for (int k = 0; k < InfernoGeometry.GATE_COUNT; k++) {
				if (near(x, z, InfernoGeometry.GATE_WALL_RADIUS, InfernoGeometry.gateAngle(k), GATE_RADIUS)) {
					return "The Gate of Hell";
				}
			}
		}
		if (InfernoGeometry.nearDisWall(r, GATE_RADIUS)) {
			if (InfernoGeometry.disWallAt(x, z) != InfernoGeometry.WallPart.NONE) {
				return "The Walls of Dis";
			}
			for (double angle : InfernoGeometry.DIS_GATE_ANGLES) {
				if (near(x, z, InfernoGeometry.DIS_WALL_RADIUS, angle, GATE_RADIUS)) {
					return "The Walls of Dis";
				}
			}
		}
		if (InfernoGeometry.nearLair(x, z, LAIR_RADIUS)) {
			for (Guardian g : Guardian.values()) {
				for (int k = 0; !g.offMap() && k < g.lairs(); k++) {
					BlockPos c = g.lairColumn(k);
					double dx = c.getX() + 0.5 - x;
					double dz = c.getZ() + 0.5 - z;
					if (dx * dx + dz * dz < LAIR_RADIUS * LAIR_RADIUS) {
						return g.title + "'s lair";
					}
				}
			}
			return "A guardian's lair";
		}
		if (NobleCastle.distance(x, z) < NobleCastle.STREAM_INNER) {
			return "The Noble Castle";
		}
		return null;
	}

	private static boolean near(double x, double z, double radius, double angle, double within) {
		double dx = Math.cos(angle) * radius - x;
		double dz = Math.sin(angle) * radius - z;
		return dx * dx + dz * dz < within * within;
	}

	/** For the smoke test: which of a few places are landmarks, from the geometry alone. */
	public static String selfTest() {
		double gate = InfernoGeometry.GATE_WALL_RADIUS;
		double dis = InfernoGeometry.DIS_WALL_RADIUS;
		BlockPos lair = Guardian.values()[0].lairColumn(0);
		int gy = (int) InfernoGeometry.surfaceHeight(gate, 0, 0) + 2;
		int dy = (int) InfernoGeometry.surfaceHeight(dis, 0, 0) + 2;
		int ly = (int) InfernoGeometry.surfaceHeight(lair.getX(), lair.getZ(), 0) + 1;
		return "Protection test: gate=" + (geometry(gate, gy, 0) != null) + " gate deep=" + (geometry(gate, gy - 40, 0) != null)
				+ " dis=" + (geometry(dis, dy, 0) != null) + " lair=" + (geometry(lair.getX() + 0.5, ly, lair.getZ() + 0.5) != null)
				+ " castle=" + (geometry(NobleCastle.X + 0.5, (int) InfernoGeometry.surfaceHeight(NobleCastle.X, NobleCastle.Z, 0) + 3, NobleCastle.Z + 0.5) != null)
				+ " wilds=" + (geometry(gate - 300, 200, 40) != null);
	}
}
