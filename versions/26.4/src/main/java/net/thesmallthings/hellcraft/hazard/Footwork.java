package net.thesmallthings.hellcraft.hazard;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * How a boss moves its feet: steps that carry it into a blow, leaps that come down where they mean to, hops out of reach,
 * and the slow circling between blows. The fight says where to and by when, on its own clock; the body is moved here once
 * a real tick, so a step is smooth whatever the fight's tempo. Nothing here goes through a wall or off a ledge: a step
 * stops at the last free ground on its way.
 */
public final class Footwork {
	/** The height of the ground at a column (each fight has its own idea: the Forge has a roof). */
	public interface Ground {
		double at(double x, double z);
	}

	/** The highest a step climbs or drops between two half blocks of its way. */
	private static final double LEDGE = 1.3;

	private final ServerLevel level;
	private final Ground ground;
	/** Where the body may go: a lair's floor, a pit's ring. */
	private final java.util.function.Predicate<Vec3> allowed;

	private double from;
	private double until = -1;
	@Nullable
	private Vec3 start;
	@Nullable
	private Vec3 end;
	private double height;
	private double strafeX;
	private double strafeZ;
	private double strafeUntil = -1;

	public Footwork(ServerLevel level, Ground ground, java.util.function.Predicate<Vec3> allowed) {
		this.level = level;
		this.ground = ground;
		this.allowed = allowed;
	}

	/** Moves it to `to` between two moments of the fight's clock: along the ground (height 0), or in an arc that high. */
	public void glide(Mob body, double begin, double finish, Vec3 to, double height) {
		body.getNavigation().stop();
		this.from = begin;
		this.until = Math.max(begin + 1, finish);
		this.start = null;
		this.end = to;
		this.height = height;
		this.strafeUntil = -1;
	}

	/** Drifts this way (blocks a real tick) until the fight's clock says so; for circling. */
	public void strafe(double x, double z, double until) {
		if (moving()) {
			return;
		}
		this.strafeX = x;
		this.strafeZ = z;
		this.strafeUntil = until;
	}

	public boolean moving() {
		return end != null;
	}

	/** Stops where it is. */
	public void stop() {
		end = null;
		strafeUntil = -1;
	}

	/** Once a real tick, with the fight's clock (fractions of a fight tick and all). */
	public void tick(Mob body, double now) {
		if (end != null) {
			if (now < from) {
				return;
			}
			if (start == null) {
				start = body.position();
			}
			double k = Math.min(1.0, (now - from) / (until - from));
			// a step is quick off the mark and settles; a leap keeps its speed
			double eased = height > 0.5 ? k + (Math.sin(k * Math.PI * 2) * -0.06) : 1 - (1 - k) * (1 - k);
			double x = start.x + (end.x - start.x) * eased;
			double z = start.z + (end.z - start.z) * eased;
			double y = height > 0.05 ? start.y + (end.y - start.y) * k + height * 4 * k * (1 - k) : ground.at(x, z);
			body.setPos(x, y, z);
			body.setDeltaMovement(Vec3.ZERO);
			body.resetFallDistance();
			if (k >= 1.0) {
				end = null;
			}
			return;
		}
		if (now < strafeUntil) {
			Vec3 next = body.position().add(strafeX * 6, 0, strafeZ * 6);
			if (!stands(body, body.position(), next)) {
				strafeUntil = -1;
				return;
			}
			body.setDeltaMovement(strafeX, body.getDeltaMovement().y, strafeZ);
		}
	}

	/** Whether the way it is drifting is open; false once it ran out of room (it should turn back). */
	public boolean strafing(double now) {
		return now < strafeUntil;
	}

	/** The furthest it can go from where it stands toward `to` along the ground. */
	public Vec3 reach(Mob body, Vec3 to) {
		Vec3 at = body.position();
		Vec3 way = to.subtract(at).multiply(1, 0, 1);
		double length = way.length();
		if (length < 0.05) {
			return at;
		}
		Vec3 step = way.scale(0.5 / length);
		Vec3 last = at;
		for (double d = 0.5; d <= length + 0.01; d += 0.5) {
			Vec3 next = last.add(step);
			next = new Vec3(next.x, ground.at(next.x, next.z), next.z);
			// one that already leans on something may step off it
			if (!stands(body, last, next) && !(d <= 1.5 && !free(body, at) && Math.abs(next.y - last.y) <= LEDGE)) {
				break;
			}
			last = next;
		}
		return last;
	}

	/** Where a leap toward `to` can come down: there, or the nearest free ground on the way back. */
	public Vec3 landing(Mob body, Vec3 to) {
		Vec3 back = body.position().subtract(to).multiply(1, 0, 1);
		double length = back.length();
		Vec3 step = length < 0.05 ? Vec3.ZERO : back.scale(1 / length);
		for (double d = 0; d <= length; d += 1) {
			Vec3 at = to.add(step.scale(d));
			at = new Vec3(at.x, ground.at(at.x, at.z), at.z);
			if (Math.abs(at.y - body.getY()) < 8 && free(body, at)) {
				return at;
			}
		}
		return body.position();
	}

	private boolean stands(Mob body, Vec3 from, Vec3 at) {
		double y = ground.at(at.x, at.z);
		return Math.abs(y - from.y) <= LEDGE && free(body, new Vec3(at.x, y, at.z));
	}

	private boolean free(Mob body, Vec3 at) {
		// (one that has strayed out of its ground may always step, so it can come back)
		if (!allowed.test(at) && allowed.test(body.position()) || !level.isLoaded(BlockPos.containing(at))) {
			return false;
		}
		// waist and up: the big ones brush past what stands about their feet, a brazier too
		double half = Math.min(1.2, body.getBbWidth() / 2 - 0.1);
		AABB box = new AABB(at.x - half, at.y + Math.max(1.1, Math.min(2.1, body.getBbHeight() * 0.6)), at.z - half, at.x + half, at.y + Math.max(2.2, body.getBbHeight() * 0.8), at.z + half);
		return level.noCollision(body, box);
	}
}
