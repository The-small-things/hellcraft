package net.thesmallthings.hellcraft.client.hud;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.thesmallthings.hellcraft.HellcraftMod;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Heads for the minimap, as Xaero's shows them: each creature's own head seen from the front, drawn from its model and its
 * texture. The model's head part (by name) is looked at once at rest: every cube face turned toward the viewer, placed where it
 * sits, nearer faces over farther ones (so a player's hat layer covers the face and a pig's snout sits on it). Each model's
 * faces are worked out once; which texture a creature wears (its variant, a player's skin) is asked of its renderer, again
 * every two seconds. A creature whose model has no head gets no head (the minimap keeps its dot).
 * <p>
 * Texel perfect, like the ground under them: each face is measured in its texture's texels and snapped to whole texels (a
 * grown layer such as the hat lies exactly over the face it covers), and the head is drawn on the screen's own pixel grid with
 * every texel the same whole number of screen pixels.
 */
final class MobHeads {
	private MobHeads() {
	}

	/** One face of the head as measured: where it sits (model units) and its texture's corners (0 to 1). */
	private record Face(float x0, float y0, float x1, float y1, float u0, float u1, float v0, float v1, float z) {
	}

	/** One face snapped to whole texels (the head's top left at 0, 0) and its texture's corners. */
	private record Texels(int x0, int y0, int x1, int y1, float u0, float u1, float v0, float v1) {
	}

	/** A head's faces, nearest last, and its size in texels. */
	private record Head(List<Texels> faces, int w, int h) {
	}

	private record Seen(Identifier texture, Head head, int at) {
	}

	/** Head parts by name, most likely first (Cerberus shows his middle head, the lovers the first soul's). */
	private static final String[] NAMES = {"head", "Head", "head_mid", "soul_a_head", "skull"};
	private static final Map<Object, Head> HEADS = new IdentityHashMap<>();
	private static final Map<Integer, Seen> SEEN = new HashMap<>();
	private static boolean broken;
	/** For the client test: each kind of creature's head size in texels, as last drawn ("8x8"). */
	static final Map<String, String> SIZES = new HashMap<>();

	static void clear() {
		HEADS.clear();
		SEEN.clear();
	}

	/** Forgets creatures not drawn for a while. */
	static void tidy(int now) {
		for (Iterator<Seen> it = SEEN.values().iterator(); it.hasNext(); ) {
			if (now - it.next().at > 200) {
				it.remove();
			}
		}
	}

	/**
	 * Draws {@code e}'s head centred on (cx, cy) in GUI pixels, at most {@code size} GUI pixels across, on a dark backing; false
	 * if it has none (the caller draws a dot instead). {@code guiScale} is the screen pixels per GUI pixel: the head is drawn on
	 * the screen's pixel grid, each texel a whole number of screen pixels.
	 */
	static boolean draw(GuiGraphicsExtractor g, LivingEntity e, float cx, float cy, int size, int guiScale, float partial, int now,
			int backing) {
		Seen seen = SEEN.get(e.getId());
		if (seen == null || now - seen.at > 40) {
			Seen fresh = look(e, partial, now);
			if (fresh == null && seen != null && now - seen.at <= 200) {
				fresh = seen;
			}
			if (fresh == null) {
				return false;
			}
			seen = fresh;
			SEEN.put(e.getId(), seen);
		}
		Head head = seen.head;
		SIZES.put(net.minecraft.world.entity.EntityType.getKey(e.getType()).getPath(), head.w + "x" + head.h);
		int k = texelSize(head, size, guiScale);
		int w = head.w * k;
		int h = head.h * k;
		int left = Math.round(cx * guiScale) - w / 2;
		int top = Math.round(cy * guiScale) - h / 2;
		int rim = Math.max(1, guiScale / 2);
		g.pose().pushMatrix();
		g.pose().scale(1f / guiScale, 1f / guiScale);
		g.fill(left - rim, top - rim, left + w + rim, top + h + rim, backing);
		for (Texels f : head.faces) {
			g.blit(seen.texture, left + f.x0 * k, top + f.y0 * k, left + f.x1 * k, top + f.y1 * k, f.u0, f.u1, f.v0, f.v1);
		}
		g.pose().popMatrix();
		return true;
	}

	/** Screen pixels per texel: the most whole pixels that keep the head within {@code size} GUI pixels, at least one. */
	private static int texelSize(Head head, int size, int guiScale) {
		return Math.max(1, size * guiScale / Math.max(1, Math.max(head.w, head.h)));
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	@Nullable
	private static Seen look(LivingEntity e, float partial, int now) {
		if (broken) {
			return null;
		}
		try {
			EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
			if (!(renderer instanceof LivingEntityRenderer living)) {
				return null;
			}
			Model model = living.getModel();
			Head head;
			if (HEADS.containsKey(model)) {
				head = HEADS.get(model);
			} else {
				head = build(model);
				HEADS.put(model, head);
			}
			if (head == null) {
				return null;
			}
			EntityRenderState state = renderer.createRenderState(e, partial);
			Identifier texture = living.getTextureLocation((LivingEntityRenderState) state);
			return texture == null ? null : new Seen(texture, head, now);
		} catch (RuntimeException | LinkageError ex) {
			HellcraftMod.LOGGER.warn("Minimap: heads are off ({})", ex.toString());
			broken = true;
			return null;
		}
	}

	/** The head of a model seen from the front, at rest; null if it has no head part. */
	@Nullable
	private static Head build(Model<?> model) {
		ModelPart root = model.root();
		ModelPart part = null;
		Function<String, ModelPart> lookup = root.createPartLookup();
		for (String name : NAMES) {
			try {
				part = lookup.apply(name);
			} catch (RuntimeException ignored) {
				part = null;
			}
			if (part != null) {
				break;
			}
		}
		if (part == null) {
			return null;
		}
		// look at it at rest, then put every part back exactly as the renderer left it
		List<ModelPart> all = root.getAllParts();
		List<PartPose> poses = new ArrayList<>(all.size());
		for (ModelPart p : all) {
			poses.add(p.storePose());
		}
		List<Face> faces = new ArrayList<>();
		try {
			for (ModelPart p : all) {
				p.resetPose();
			}
			part.visit(new PoseStack(), (pose, path, index, cube) -> {
				for (ModelPart.Polygon polygon : cube.polygons) {
					if (polygon.normal().z() > -0.7f) {
						continue;
					}
					ModelPart.Vertex[] vs = polygon.vertices();
					float[] px = new float[vs.length];
					float[] py = new float[vs.length];
					float z = 0;
					for (int i = 0; i < vs.length; i++) {
						Vector3f at = pose.pose().transformPosition(new Vector3f(vs[i].worldX(), vs[i].worldY(), vs[i].worldZ()));
						px[i] = at.x;
						py[i] = at.y;
						z += at.z / vs.length;
					}
					int lo = 0;
					int hi = 0;
					for (int i = 1; i < vs.length; i++) {
						if (px[i] + py[i] < px[lo] + py[lo]) {
							lo = i;
						}
						if (px[i] + py[i] > px[hi] + py[hi]) {
							hi = i;
						}
					}
					float x0 = Math.min(px[lo], px[hi]);
					float x1 = Math.max(px[lo], px[hi]);
					float y0 = Math.min(py[lo], py[hi]);
					float y1 = Math.max(py[lo], py[hi]);
					if (x1 - x0 < 1e-4f || y1 - y0 < 1e-4f) {
						continue;
					}
					faces.add(new Face(x0, y0, x1, y1, vs[lo].u(), vs[hi].u(), vs[lo].v(), vs[hi].v(), z));
				}
			});
		} finally {
			for (int i = 0; i < all.size(); i++) {
				all.get(i).loadPose(poses.get(i));
			}
		}
		if (faces.isEmpty()) {
			return null;
		}
		return snap(faces);
	}

	/**
	 * Measures the faces in texels and snaps them to whole texels. The texture's size in model units is the smallest any face
	 * implies (a grown cube, like a hat layer, stretches its texels; an ordinary one doesn't), so a face's texel count is its
	 * share of the texture times that. Each face keeps its centre and takes its texel count as its size, on the texel grid.
	 */
	@Nullable
	private static Head snap(List<Face> faces) {
		float texW = Float.MAX_VALUE;
		float texH = Float.MAX_VALUE;
		for (Face f : faces) {
			float du = Math.abs(f.u1 - f.u0);
			float dv = Math.abs(f.v1 - f.v0);
			if (du > 1e-6f) {
				texW = Math.min(texW, (f.x1 - f.x0) / du);
			}
			if (dv > 1e-6f) {
				texH = Math.min(texH, (f.y1 - f.y0) / dv);
			}
		}
		if (texW == Float.MAX_VALUE || texH == Float.MAX_VALUE) {
			return null;
		}
		// the model's units may be blocks (a sixteenth of a block to a model pixel): no head is under 3 model pixels or over
		// 3 blocks across
		float wide = 0;
		for (Face f : faces) {
			wide = Math.max(wide, f.x1 - f.x0);
		}
		float unit = wide < 3 ? 16 : 1;
		texW *= unit;
		texH *= unit;
		List<Face> sorted = new ArrayList<>(faces);
		// farthest first, so nearer faces (a hat, a snout, eyes) land on top
		sorted.sort(Comparator.comparingDouble(Face::z).reversed());
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		List<int[]> rects = new ArrayList<>(sorted.size());
		for (Face f : sorted) {
			int tw = Math.max(1, Math.round(Math.abs(f.u1 - f.u0) * texW));
			int th = Math.max(1, Math.round(Math.abs(f.v1 - f.v0) * texH));
			// in texels: model units are texels for an ordinary cube
			float cx = (f.x0 + f.x1) / 2 * unit;
			float cy = (f.y0 + f.y1) / 2 * unit;
			int x0 = Math.round(cx - tw / 2f);
			int y0 = Math.round(cy - th / 2f);
			rects.add(new int[] {x0, y0, x0 + tw, y0 + th});
			minX = Math.min(minX, x0);
			minY = Math.min(minY, y0);
			maxX = Math.max(maxX, x0 + tw);
			maxY = Math.max(maxY, y0 + th);
		}
		List<Texels> placed = new ArrayList<>(sorted.size());
		for (int i = 0; i < sorted.size(); i++) {
			Face f = sorted.get(i);
			int[] r = rects.get(i);
			placed.add(new Texels(r[0] - minX, r[1] - minY, r[2] - minX, r[3] - minY, f.u0, f.u1, f.v0, f.v1));
		}
		return new Head(List.copyOf(placed), maxX - minX, maxY - minY);
	}
}
