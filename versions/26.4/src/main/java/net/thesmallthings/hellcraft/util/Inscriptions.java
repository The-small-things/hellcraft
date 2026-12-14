package net.thesmallthings.hellcraft.util;

import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.mixin.DisplayAccess;
import net.thesmallthings.hellcraft.mixin.TextDisplayAccess;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * The words Hellcraft sets into the world at its landmarks (there are no signs any more): glowing letters that hang in
 * the air where a sign would have stood, turning to face whoever walks up, so they read from any side and from far
 * off. Each is a vanilla text display (no hit box: it can't be broken or knocked over), tagged {@link #TAG}, saved with
 * its chunk like any entity. The Gate of Hell's inscription is the one fixed to a wall (GateWallFeature, {@link #fixed}).
 *
 * The first line is the title, in glowing red unless it has its own colour; the rest are bone white unless coloured.
 */
public final class Inscriptions {
	private Inscriptions() {
	}

	/** Every inscription carries this tag, so it can be found again and rewritten (the Hall's standings, a stall). */
	public static final String TAG = "hellcraft_inscription";

	public static final int TITLE = 0xFF5040;
	public static final int BODY = 0xE8DCC8;

	/** How high over the block they stand on the words hang (their lowest line a little over a player's head). */
	private static final double HEIGHT = 1.9;
	private static final float SCALE = 1.25f;
	/** Text displays wrap at this many pixels (vanilla's default is 200); lines are written to fit it. */
	private static final int LINE_WIDTH = 240;

	/** Words over {@code pos} (the block where a sign would have stood), facing whoever comes, at the usual size. */
	public static Display.TextDisplay carve(ServerLevel level, BlockPos pos, List<Component> lines) {
		return carve(level, pos, HEIGHT, SCALE, lines);
	}

	/** Words over {@code pos}, their bottom {@code height} above the block's floor, at {@code scale}; the new words, or null. */
	@Nullable
	public static Display.TextDisplay carve(ServerLevel level, BlockPos pos, double height, float scale, List<Component> lines) {
		erase(level, pos);
		// an old world's sign on that spot gives way to its words
		if (level.getBlockState(pos).is(BlockTags.SIGNS)) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
		}
		Display.TextDisplay words = make(level, text(lines), Display.BillboardConstraints.VERTICAL, scale);
		if (words != null) {
			words.snapTo(pos.getX() + 0.5, pos.getY() + height, pos.getZ() + 0.5, 0.0f, 0.0f);
			level.addFreshEntity(words);
		}
		return words;
	}

	/**
	 * Words fixed flat in the world, their front toward {@code yaw} (as an entity's: 0 faces south, 90 west), for
	 * letters set into a wall. Works during world generation ({@code level} may be a generating region).
	 */
	public static void fixed(ServerLevelAccessor level, double x, double y, double z, float yaw, float scale, List<Component> lines) {
		Display.TextDisplay words = make(level.getLevel(), text(lines), Display.BillboardConstraints.FIXED, scale);
		if (words != null) {
			words.snapTo(x, y, z, yaw, 0.0f);
			level.addFreshEntity(words);
		}
	}

	/** Takes away the words standing over {@code pos}, if any (their entities must be loaded: a player nearby). */
	public static void erase(ServerLevel level, BlockPos pos) {
		AABB around = new AABB(pos).inflate(1.0, 4.0, 1.0);
		for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, around, e -> e.entityTags().contains(TAG))) {
			old.discard();
		}
	}

	/**
	 * Whether the words near {@code pos} can be rewritten now: someone is close enough that the entities there are
	 * loaded, so the old words are found and taken away instead of left standing under the new.
	 */
	public static boolean watched(ServerLevel level, BlockPos pos) {
		return level.getNearestPlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 48.0, false) != null;
	}

	/** The lines as one text: the title red, the rest bone, unless a line names its own colour. */
	public static Component text(List<Component> lines) {
		MutableComponent all = Component.empty();
		boolean first = true;
		for (Component line : lines) {
			if (line.getString().isEmpty()) {
				continue;
			}
			if (!first) {
				all.append("\n");
			}
			all.append(Component.empty().withStyle(Style.EMPTY.withColor(first ? TITLE : BODY)).append(line));
			first = false;
		}
		return all;
	}

	/**
	 * /hellcraft debug test inscriptions (and the smoke test): words are set up beside the Hall (or over the origin), set
	 * up again on the same spot, which takes the first away, then taken away.
	 */
	public static String selfTest(MinecraftServer server) {
		ServerLevel level = server.overworld();
		HellState.GlobalSpot hall = HellState.get(server).hall;
		BlockPos column = hall != null ? hall.pos().offset(0, 0, 4) : BlockPos.ZERO;
		level.getChunk(column.getX() >> 4, column.getZ() >> 4);
		BlockPos at = new BlockPos(column.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()), column.getZ());
		Display.TextDisplay first = carve(level, at, List.of(Component.literal("A TEST"), Component.literal("of Hellcraft's inscriptions")));
		if (first == null || !first.entityTags().contains(TAG)) {
			return "Inscriptions FAILED: no text display was made at " + at.toShortString();
		}
		Display.TextDisplay second = carve(level, at, List.of(Component.literal("A TEST"), Component.literal("written again")));
		if (second == null) {
			return "Inscriptions FAILED: the words could not be written again at " + at.toShortString();
		}
		// (right after a chunk loads its entities may not be visible yet, so the old words can't always be found)
		String replaced = first.isRemoved() ? "the old words went" : "the old words weren't loaded yet";
		erase(level, at);
		if (!first.isRemoved()) {
			first.discard();
		}
		if (!second.isRemoved()) {
			second.discard();
		}
		return "Inscriptions OK (" + at.toShortString() + ": written twice, " + replaced + ")";
	}

	/**
	 * A faint dark plate behind the letters and no drop shadow. With only a shadow (as before) the words read on dark
	 * ground but vanished against a bright sky, and under some shader packs the shadow was drawn over the letters, so
	 * they came out black. Behind a plate the light letters read on any sky, with or without a pack.
	 */
	public static final int PLATE = 0x6A140A08;

	private static void style(TextDisplayAccess t) {
		t.hellcraft$setBackgroundColor(PLATE);
		t.hellcraft$setFlags((byte) 0);
	}

	/** An inscription loaded from an older world takes the current style (ServerEntityEvents.ENTITY_LOAD). */
	public static void onLoad(Entity entity, ServerLevel level) {
		if (entity instanceof Display.TextDisplay words && words.entityTags().contains(TAG)) {
			style((TextDisplayAccess) words);
		}
	}

	@Nullable
	private static Display.TextDisplay make(ServerLevel level, Component text, Display.BillboardConstraints billboard, float scale) {
		Display.TextDisplay words = EntityTypes.TEXT_DISPLAY.create(level, EntitySpawnReason.STRUCTURE);
		if (words == null) {
			return null;
		}
		words.addTag(TAG);
		TextDisplayAccess t = (TextDisplayAccess) words;
		t.hellcraft$setText(text);
		t.hellcraft$setLineWidth(LINE_WIDTH);
		style(t);
		DisplayAccess d = (DisplayAccess) words;
		d.hellcraft$setBillboardConstraints(billboard);
		// they glow: readable at night, in the Wood's shade and in the Forge's smoke
		d.hellcraft$setBrightnessOverride(Brightness.FULL_BRIGHT);
		d.hellcraft$setViewRange(1.5f);
		d.hellcraft$setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
		return words;
	}
}
