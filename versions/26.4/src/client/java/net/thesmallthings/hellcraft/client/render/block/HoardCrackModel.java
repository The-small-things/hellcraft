package net.thesmallthings.hellcraft.client.render.block;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.thesmallthings.hellcraft.block.HellBlocks;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * Hoarded gold in the world: the vanilla gold (or raw gold) block with cracks laid over it that run on from one block
 * into the next. Which crack tile each face shows, and turned which way, comes from {@link HoardCrackTiles} by the
 * block's position, so neighbouring faces agree at their shared edges. The block's own model (gen_models.py) is the
 * plain vanilla texture; the item keeps a fixed crack in its own model.
 */
public final class HoardCrackModel implements BlockStateModel {
	private final BlockStateModel base;
	/** [tile][variant]. */
	private final Material.Baked[][] cracks;

	private HoardCrackModel(BlockStateModel base, Material.Baked[][] cracks) {
		this.base = base;
		this.cracks = cracks;
	}

	public static void register() {
		ModelLoadingPlugin.register(plugin -> plugin.modifyBlockModelAfterBake().register((model, context) -> {
			BlockState state = context.state();
			if (!state.is(HellBlocks.HOARDED_GOLD) && !state.is(HellBlocks.HOARDED_RAW_GOLD)) {
				return model;
			}
			return new HoardCrackModel(model, sprites(context.baker().materials()));
		}));
	}

	private static Material.Baked[][] sprites(MaterialBaker materials) {
		Material.Baked[][] out = new Material.Baked[HoardCrackTiles.TILES.length][HoardCrackTiles.VARIANTS];
		for (int t = 0; t < out.length; t++) {
			for (int v = 0; v < HoardCrackTiles.VARIANTS; v++) {
				Identifier id = Identifier.fromNamespaceAndPath("hellcraft", "block/hoard_crack_" + HoardCrackTiles.TILES[t] + "_" + v);
				out[t][v] = materials.get(new Material(id), () -> "hellcraft:hoard_cracks");
			}
		}
		return out;
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
		base.collectParts(random, parts);
	}

	@Override
	public Material.Baked particleMaterial() {
		return base.particleMaterial();
	}

	@Override
	public int materialFlags() {
		return base.materialFlags();
	}

	@Override
	public @Nullable Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null; // the cracks differ block by block
	}

	@Override
	public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
			Predicate<@Nullable Direction> cullTest) {
		base.emitQuads(emitter, level, pos, state, random, cullTest);
		for (Direction dir : Direction.values()) {
			if (cullTest.test(dir)) {
				continue;
			}
			int axis = dir.getAxis().ordinal();
			int[] pick = HoardCrackTiles.choose(pos.getX(), pos.getY(), pos.getZ(), axis, dir.getAxisDirection() == Direction.AxisDirection.POSITIVE);
			if (pick == null || pick[0] == 0 && pick[1] == 0) {
				continue;
			}
			int[] t = HoardCrackTiles.tangents(axis);
			emitter.square(dir, 0, 0, 1, 1, 0);
			for (int i = 0; i < 4; i++) {
				float[] p = {emitter.x(i), emitter.y(i), emitter.z(i)};
				float[] uv = HoardCrackTiles.uv(pick[2], p[t[0]], p[t[1]]);
				emitter.uv(i, uv[0], uv[1]);
			}
			emitter.materialBake(cracks[pick[0]][pick[1]], MutableQuadView.BAKE_NORMALIZED);
			emitter.chunkLayer(ChunkSectionLayer.TRANSLUCENT);
			emitter.color(-1, -1, -1, -1);
			emitter.emit();
		}
	}
}
