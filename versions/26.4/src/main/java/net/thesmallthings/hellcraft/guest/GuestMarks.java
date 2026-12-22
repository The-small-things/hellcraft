package net.thesmallthings.hellcraft.guest;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.hazard.Danger;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The danger marks (hazard/Danger) for guests ({@link Guests}): their game can't draw Hellcraft's marks, so the outline is
 * traced in coloured dust until the blow lands, with a second outline that grows from the middle to show how soon.
 */
public final class GuestMarks {
	private GuestMarks() {
	}

	/** Ticks between two tracings (dust fades slowly enough to look steady). */
	private static final int EVERY = 4;
	private static final double SPACING = 0.7;
	/** The most dust in one line of an outline, so a pit-wide ring doesn't flood a phone. */
	private static final int MOST = 90;
	private static final DustParticleOptions[] DUST = {new DustParticleOptions(0xFF2010, 1.6f), new DustParticleOptions(0xFFFFFF, 1.6f),
			new DustParticleOptions(0xB030FF, 1.6f)};

	private static final class Mark {
		final int id;
		final ServerLevel level;
		final Danger.Colour colour;
		final Danger.Shape shape;
		final double size;
		final double width;
		final double angle;
		final int warnTicks;
		@Nullable
		final Entity follow;
		final int followTicks;
		final List<ServerPlayer> viewers;
		Vec3 at;
		int age;

		Mark(int id, ServerLevel level, Danger.Colour colour, Danger.Shape shape, Vec3 at, double size, double width, double angle, int warnTicks,
			@Nullable Entity follow, int followTicks, List<ServerPlayer> viewers) {
			this.id = id;
			this.level = level;
			this.colour = colour;
			this.shape = shape;
			this.at = at;
			this.size = size;
			this.width = width;
			this.angle = angle;
			this.warnTicks = warnTicks;
			this.follow = follow;
			this.followTicks = followTicks;
			this.viewers = viewers;
		}
	}

	private static final List<Mark> MARKS = new ArrayList<>();

	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> tick());
	}

	public static void show(int id, ServerLevel level, Danger.Colour colour, Danger.Shape shape, Vec3 at, double size, double width, double angle,
							int warnTicks, @Nullable Entity follow, int followTicks, List<ServerPlayer> viewers) {
		if (!viewers.isEmpty() && shape != Danger.Shape.CLEAR) {
			MARKS.add(new Mark(id, level, colour, shape, at, size, width, angle, warnTicks, follow, followTicks, viewers));
		}
	}

	public static void clear(int id) {
		MARKS.removeIf(m -> m.id == id);
	}

	private static void tick() {
		for (Iterator<Mark> it = MARKS.iterator(); it.hasNext(); ) {
			Mark m = it.next();
			if (m.age > m.warnTicks) {
				it.remove();
				continue;
			}
			if (m.follow != null && m.age < m.followTicks && !m.follow.isRemoved()) {
				m.at = m.follow.position();
			}
			if (m.age % EVERY == 0) {
				m.viewers.removeIf(p -> p.hasDisconnected() || p.level() != m.level);
				List<Vec3> dust = new ArrayList<>();
				outline(m, 1, dust);
				double filled = m.warnTicks <= 0 ? 1 : (double) m.age / m.warnTicks;
				if (filled > 0.15 && filled < 0.95) {
					outline(m, filled, dust);
				}
				DustParticleOptions colour = DUST[m.colour.ordinal()];
				for (ServerPlayer viewer : m.viewers) {
					for (Vec3 p : dust) {
						m.level.sendParticles(viewer, colour, true, true, p.x, p.y, p.z, 1, 0, 0, 0, 0);
					}
				}
			}
			m.age++;
		}
	}

	/** The mark's outline, `share` of the way out from where it fills from. */
	private static void outline(Mark m, double share, List<Vec3> dust) {
		Vec3 at = m.at.add(0, 0.2, 0);
		switch (m.shape) {
			case CIRCLE -> arc(at, m.size * share, 0, Math.PI * 2, dust);
			case RING -> {
				arc(at, m.width + (m.size - m.width) * share, 0, Math.PI * 2, dust);
				if (share == 1 && m.width > 0) {
					arc(at, m.width, 0, Math.PI * 2, dust);
				}
			}
			case LINE -> {
				Vec3 along = new Vec3(Math.cos(m.angle), 0, Math.sin(m.angle));
				Vec3 side = new Vec3(-along.z, 0, along.x).scale(m.width);
				Vec3 end = at.add(along.scale(m.size * share));
				segment(end.add(side), end.subtract(side), dust);
				if (share == 1) {
					segment(at.add(side), end.add(side), dust);
					segment(at.subtract(side), end.subtract(side), dust);
				}
			}
			case CONE -> {
				arc(at, m.size * share, m.angle - m.width, m.angle + m.width, dust);
				if (share == 1) {
					for (int s = -1; s <= 1; s += 2) {
						double a = m.angle + s * m.width;
						segment(at, at.add(Math.cos(a) * m.size, 0, Math.sin(a) * m.size), dust);
					}
				}
			}
			default -> {
			}
		}
	}

	private static void arc(Vec3 centre, double radius, double from, double to, List<Vec3> dust) {
		int n = Math.clamp((int) Math.ceil(radius * (to - from) / SPACING), 6, MOST);
		for (int i = 0; i <= n; i++) {
			double a = from + (to - from) * i / n;
			dust.add(centre.add(Math.cos(a) * radius, 0, Math.sin(a) * radius));
		}
	}

	private static void segment(Vec3 from, Vec3 to, List<Vec3> dust) {
		int n = Math.clamp((int) Math.ceil(from.distanceTo(to) / SPACING), 1, MOST);
		for (int i = 0; i <= n; i++) {
			dust.add(from.lerp(to, (double) i / n));
		}
	}
}
