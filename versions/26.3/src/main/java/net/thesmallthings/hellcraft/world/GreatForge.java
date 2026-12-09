package net.thesmallthings.hellcraft.world;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.util.Inscriptions;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Great Forge of Dis: Vulcan's smithy, a domed blackstone hall carved into the Nether at its centre
 * (0, 70, 0). The Hellforge stands in it (an anvil on magma: infernal hell weapons, see Hellforge) and Vulcan's Anvil
 * (blood armour: forged infernal, trimmed, mended; blood/VulcanAnvil), and Vulcan wakes when someone enters
 * (GuardianManager). Built the first time a player comes near. Vulcan's other forges throughout the Nether are the same
 * hall ({@link #hall}), generated with the Nether (feature/VulcanForgeFeature; world/VulcanForges).
 */
public final class GreatForge {
	private GreatForge() {
	}

	public static final int FLOOR_Y = 70;
	private static final int RADIUS = 20;
	private static final int HEIGHT = 20;
	private static final int BUILD_RANGE = 160;
	private static int ticks;

	/** Where Vulcan stands: the middle of the hall's floor. */
	public static BlockPos center() {
		return new BlockPos(0, FLOOR_Y, 0);
	}

	/** The Hellforge in the hall (an anvil on magma). */
	public static BlockPos hellforge() {
		return new BlockPos(0, FLOOR_Y, -12);
	}

	@Nullable
	public static ServerLevel nether(MinecraftServer server) {
		return server.getLevel(Level.NETHER);
	}

	public static boolean built(MinecraftServer server) {
		return HellState.get(server).forgeBuilt;
	}

	public static void tick(MinecraftServer server) {
		if (++ticks % 40 != 0) {
			return;
		}
		ServerLevel level = nether(server);
		if (level == null) {
			return;
		}
		if (built(server)) {
			// a Great Forge built before 3.7 gets Vulcan's Anvil the next time its middle is loaded
			HellState state = HellState.get(server);
			if (!state.vulcanForges.contains(ANVIL_KEY) && level.hasChunk(0, 0)) {
				vulcanAnvil(level, center(), true);
				state.vulcanForges.add(ANVIL_KEY);
				state.setDirty();
			}
			return;
		}
		for (ServerPlayer p : level.players()) {
			if (p.getX() * p.getX() + p.getZ() * p.getZ() < BUILD_RANGE * BUILD_RANGE && level.hasChunk(0, 0)) {
				build(server);
				return;
			}
		}
	}

	private static final String ANVIL_KEY = "great:anvil";

	/** Carves and furnishes the hall (once per world). */
	public static void build(MinecraftServer server) {
		ServerLevel level = nether(server);
		HellState state = HellState.get(server);
		if (level == null || state.forgeBuilt) {
			return;
		}
		for (int cx = -6; cx <= 5; cx++) {
			for (int cz = -6; cz <= 5; cz++) {
				level.getChunk(cx, cz);
			}
		}
		hall(level, center(), false);
		// and on, down the mesa's sides to the Slag Sea's causeways (in a world with the Forge of Dis)
		if (HellWorldgen.isInferno(server.overworld())) {
			for (Direction d : Direction.Plane.HORIZONTAL) {
				stairway(level, d);
			}
		}
		// the Hellforge: an anvil on magma between two cauldrons of lava, and what it does
		BlockPos forge = hellforge();
		set(level, forge.getX(), forge.getY() - 1, forge.getZ(), Blocks.MAGMA_BLOCK.defaultBlockState());
		set(level, forge.getX(), forge.getY(), forge.getZ(), Blocks.ANVIL.defaultBlockState());
		set(level, forge.getX() - 1, forge.getY(), forge.getZ(), Blocks.LAVA_CAULDRON.defaultBlockState());
		set(level, forge.getX() + 1, forge.getY(), forge.getZ(), Blocks.LAVA_CAULDRON.defaultBlockState());
		set(level, forge.getX() - 2, forge.getY(), forge.getZ(), Blocks.BLAST_FURNACE.defaultBlockState());
		set(level, forge.getX() + 2, forge.getY(), forge.getZ(), Blocks.SMITHING_TABLE.defaultBlockState());
		Inscriptions.carve(level, forge.offset(0, 0, 2), List.of(
				Component.literal("THE HELLFORGE").withStyle(ChatFormatting.BOLD),
				Component.literal("Use a hell weapon on the anvil with"),
				Component.literal("netherite and Blood Fragments")));
		vulcanAnvil(level, center(), true);
		state.vulcanForges.add(ANVIL_KEY);
		state.forgeBuilt = true;
		state.setDirty();
		HellcraftMod.LOGGER.info("The Great Forge of Dis at {}", center().toShortString());
	}

	/** Where Vulcan's Anvil stands in a hall centred on {@code c}: across the hall from the Hellforge. */
	public static BlockPos anvil(BlockPos c) {
		return c.offset(0, 0, 12);
	}

	/**
	 * Where a hall's blocks go: the live level, or one chunk of a generating region (feature/VulcanForgeFeature, which
	 * builds only what falls inside its own chunk, so a forge joins up across chunks).
	 */
	public interface Mason {
		void set(int x, int y, int z, BlockState state);

		BlockState get(int x, int y, int z);
	}

	/** A mason working straight on the level (blocks placed with flag 2: no neighbour updates, sent to clients). */
	public static Mason mason(LevelAccessor level) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		return new Mason() {
			@Override
			public void set(int x, int y, int z, BlockState state) {
				level.setBlock(pos.set(x, y, z), state, 2);
			}

			@Override
			public BlockState get(int x, int y, int z) {
				return level.getBlockState(pos.set(x, y, z));
			}
		};
	}

	/**
	 * Vulcan's Anvil (block/VulcanAnvilBlock), found only in Vulcan's forges: where blood armour is forged infernal, trimmed
	 * and mended. It stands on a plinth of magma with braziers either side, and words over it say what it does.
	 */
	static void vulcanAnvil(ServerLevel level, BlockPos c, boolean great) {
		vulcanAnvil(mason(level), c);
		anvilWords(level, c, great);
	}

	/** Vulcan's Anvil's blocks in the hall centred on {@code c}. */
	public static void vulcanAnvil(Mason m, BlockPos c) {
		BlockPos at = anvil(c);
		m.set(at.getX(), at.getY() - 1, at.getZ(), Blocks.MAGMA_BLOCK.defaultBlockState());
		m.set(at.getX(), at.getY(), at.getZ(), HellBlocks.VULCAN_ANVIL.defaultBlockState());
		for (int side : new int[]{-2, 2}) {
			m.set(at.getX() + side, at.getY(), at.getZ(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
			m.set(at.getX() + side, at.getY() + 1, at.getZ(), Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
		}
	}

	/**
	 * The words over Vulcan's Anvil, set flat above it facing into the hall (they work in world generation too: the
	 * chunk that holds the anvil puts them up).
	 */
	public static void anvilWords(ServerLevelAccessor level, BlockPos c, boolean great) {
		BlockPos at = anvil(c);
		Inscriptions.fixed(level, at.getX() + 0.5, at.getY() + 2.4, at.getZ() + 0.5, 180.0f, 1.0f, List.of(
				Component.literal("VULCAN'S ANVIL").withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD),
				Component.literal("Right-click it to forge blood armour infernal,"),
				Component.literal(great ? "trim it, or mend it" : "trim it, or mend it (found only in Vulcan's forges)")));
	}

	/**
	 * Carves and furnishes one of Vulcan's halls, centred on {@code c} (its floor): a dome of blackstone bricks over a floor
	 * seamed with magma, eight basalt pillars, chains and lanterns from the vault, and four doors with tunnels out. With
	 * {@code foundation}, the rock under the floor is filled in down to the lava sea (a hall out in the Nether may stand
	 * over a lava river or the Chainlands' abyss), under the tunnels too.
	 */
	static void hall(ServerLevel level, BlockPos c, boolean foundation) {
		hall(mason(level), c, foundation);
	}

	/** How far a hall reaches from its centre, tunnels and all (for features working out which chunks it touches). */
	public static final int HALL_REACH = RADIUS + 15;

	public static void hall(Mason m, BlockPos c, boolean foundation) {
		int ox = c.getX();
		int oz = c.getZ();
		int floorY = c.getY();
		BlockState bricks = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int x = -RADIUS - 1; x <= RADIUS + 1; x++) {
			for (int z = -RADIUS - 1; z <= RADIUS + 1; z++) {
				double r = Math.sqrt(x * x + z * z);
				if (r > RADIUS + 1.5) {
					continue;
				}
				// the dome: highest in the middle
				int roof = floorY + (int) Math.round(HEIGHT - (r * r) / (RADIUS * 2.2));
				boolean wall = r > RADIUS - 0.5;
				for (int d = 1; d <= 4; d++) {
					m.set(ox + x, floorY - d, oz + z, d == 1 ? floorBlock(x, z) : Blocks.BLACKSTONE.defaultBlockState());
				}
				if (foundation) {
					fill(m, ox + x, floorY - 5, oz + z);
				}
				for (int y = floorY; y <= roof + 1; y++) {
					if (wall || y == roof + 1) {
						m.set(ox + x, y, oz + z, Math.floorMod(x * 7 + y * 3 + z * 5, 11) == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : bricks);
					} else {
						m.set(ox + x, y, oz + z, air);
					}
				}
			}
		}
		// eight basalt pillars, with chains from the vault
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4;
			int px = (int) Math.round(Math.cos(a) * 14);
			int pz = (int) Math.round(Math.sin(a) * 14);
			int roof = floorY + (int) Math.round(HEIGHT - (14.0 * 14.0) / (RADIUS * 2.2));
			for (int y = floorY; y <= roof; y++) {
				m.set(ox + px, y, oz + pz, Blocks.POLISHED_BASALT.defaultBlockState());
			}
			m.set(ox + px, floorY + 3, oz + pz, Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
			double b = a + Math.PI / 8;
			int chx = (int) Math.round(Math.cos(b) * 9);
			int chz = (int) Math.round(Math.sin(b) * 9);
			int top = floorY + (int) Math.round(HEIGHT - (9.0 * 9.0) / (RADIUS * 2.2));
			for (int y = top; y > top - 7; y--) {
				m.set(ox + chx, y, oz + chz, Blocks.IRON_CHAIN.defaultBlockState());
			}
			m.set(ox + chx, top - 7, oz + chz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
		// four doors, and tunnels out into the Nether
		for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			for (int step = RADIUS - 2; step <= RADIUS + 14; step++) {
				for (int w = -1; w <= 1; w++) {
					int x = ox + d[0] * step + d[1] * w;
					int z = oz + d[1] * step + d[0] * w;
					m.set(x, floorY - 1, z, bricks);
					if (foundation) {
						fill(m, x, floorY - 2, z);
					}
					for (int y = floorY; y <= floorY + 3; y++) {
						m.set(x, y, z, air);
					}
				}
			}
		}
	}

	/** Fills air and lava with blackstone from {@code top} down to the bottom of the lava sea. */
	private static void fill(Mason m, int x, int top, int z) {
		for (int y = top; y >= ForgeGeometry.LAVA - 8; y--) {
			BlockState at = m.get(x, y, z);
			if (at.isAir() || !at.getFluidState().isEmpty()) {
				m.set(x, y, z, Blocks.BLACKSTONE.defaultBlockState());
			}
		}
	}

	/**
	 * A stairway from a door of the hall down the mesa's side to the crust causeway below it: a path across the mesa's
	 * top, then a flight of stairs one block down for each block out, on a solid ramp with a curb and a wall each side.
	 */
	private static void stairway(ServerLevel level, Direction d) {
		BlockState bricks = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState wall = Blocks.POLISHED_BLACKSTONE_BRICK_WALL.defaultBlockState();
		BlockState stair = Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d.getOpposite());
		int edge = (int) ForgeGeometry.MESA_RADIUS;
		int drop = FLOOR_Y - ForgeGeometry.LAVA;
		for (int step = RADIUS + 15; step <= edge + drop; step++) {
			int t = Math.max(0, step - edge);
			int top = FLOOR_Y - 1 - t;
			for (int w = -2; w <= 2; w++) {
				int x = d.getStepX() * step + d.getStepZ() * w;
				int z = d.getStepZ() * step + d.getStepX() * w;
				boolean side = Math.abs(w) == 2;
				set(level, x, top, z, side || t == 0 ? bricks : stair);
				// the ramp under it, down into the slag
				for (int y = top - 1; y >= ForgeGeometry.LAVA - 6; y--) {
					set(level, x, y, z, Blocks.BLACKSTONE.defaultBlockState());
				}
				for (int y = top + 1; y <= top + 4; y++) {
					set(level, x, y, z, side && y == top + 1 ? wall : air);
				}
			}
		}
	}

	/** The floor: blackstone bricks with glowing seams of magma radiating from the middle. */
	private static BlockState floorBlock(int x, int z) {
		boolean seam = x == 0 || z == 0 || x == z || x == -z;
		return seam && (Math.abs(x) + Math.abs(z)) % 3 == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState()
				: Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
	}

	private static void set(ServerLevel level, int x, int y, int z, BlockState state) {
		level.setBlock(new BlockPos(x, y, z), state, 2);
	}
}
