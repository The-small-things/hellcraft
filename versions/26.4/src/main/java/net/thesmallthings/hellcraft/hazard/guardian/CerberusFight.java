package net.thesmallthings.hellcraft.hazard.guardian;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.cutscene.Cutscene;
import net.thesmallthings.hellcraft.cutscene.Cutscenes;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.BossAnim;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.entity.boss.CerberusEntity;
import net.thesmallthings.hellcraft.entity.boss.gen.CerberusAnim;
import net.thesmallthings.hellcraft.hazard.BossFx;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Cerberus (Inferno VI), the great worm of the third circle, who barks with three throats over the gluttons in the
 * rain. He hunts his prey round the lair (and the mire's mud takes whoever stands still), and every blow speaks the
 * danger language (hazard/Danger):
 * <ul>
 *     <li><b>Bite</b> (white): one head draws back and flashes white, and the ground before it shows where it will
 *     snap. Block it with a shield as it lands and he reels, open to blows, for two seconds.</li>
 *     <li><b>Three Maws</b> (a red cone): all three heads draw back together, then bite one after another in front of
 *     him. Get behind him.</li>
 *     <li><b>Filth</b> (red circles): the middle head retches the mire over the ground; the puddles slow and sicken
 *     whoever stands in them. Keep off them.</li>
 *     <li><b>Howl</b> (a purple ring): three throats at once. It can't be blocked: be out of the ring when it sounds,
 *     or be stunned.</li>
 * </ul>
 * The exam (docs/BOSS_DESIGN.md) is the roll: a starving beast whose heads never agree. Act I: one blow at a time; keep
 * away and he charges along a red line (a charge that hits nobody leaves him skidding, open). Act II (two thirds of his
 * health): he rears up and slams down (a red ring), and the heads strike in strings, <b>Three Heads</b>: two quick snaps
 * (red, from either side) and then the white bite, the dangerous one; roll through the snaps without spending all your
 * stamina, then parry the bite, or roll through it too and he overreaches, open. Act III (a third): <b>the mire rises</b>:
 * his filth lies twice as long, his charges leave a trail of it, and every blow he lands heals him.
 */
final class CerberusFight extends GuardianFight {
	private static final DustParticleOptions FILTH = new DustParticleOptions(0x3A2E14, 1.8f);
	private static final double BITE_REACH = 6.5;
	private static final double BITE_ARC = Math.toRadians(32);
	private static final float BITE_DAMAGE = 9.0f;
	/** How far to the side the side heads bite (radians from where he faces). */
	private static final double SIDE_HEAD = Math.toRadians(30);
	private static final double MAWS_REACH = 7.5;
	private static final double MAWS_ARC = Math.toRadians(55);
	private static final float MAW_DAMAGE = 5.0f;
	private static final double PUDDLE_RADIUS = 2.5;
	private static final int PUDDLE_TICKS = 140;
	private static final double HOWL_RADIUS = 9.0;
	private static final float HOWL_DAMAGE = 4.0f;
	private static final double SLAM_RADIUS = 8.0;
	private static final float SLAM_DAMAGE = 7.0f;
	private static final double CHARGE_REACH = 16.0;
	private static final double CHARGE_WIDTH = 2.0;
	private static final float CHARGE_DAMAGE = 9.0f;
	private static final int CHARGE_WARN = 22;
	/** He stalks his prey until it is this close. */
	private static final double CLOSE = 5.0;
	private static final double LASH_REACH = 9.0;
	/** Three Heads: ticks between its blows, and a snap's damage. */
	private static final int SNAP_GAP = 17;
	private static final float SNAP_DAMAGE = 5.0f;
	/** One head's snap in the Feeding: how far, half its wedge, and how far to its own side (radians). */
	private static final double SNAP_REACH = 6.8;
	private static final double SNAP_ARC = 0.42;
	private static final double SNAP_SIDE = 0.62;
	/** The share of his health each blow he lands heals in his last stand. */
	private static final float DEVOUR = 0.02f;

	private boolean enraged;
	/** Until this tick he keeps the direction he chose (a telegraphed blow doesn't turn to follow you). */
	private int staggerUntil = -1;
	private final List<Puddle> puddles = new ArrayList<>();
	/** A charge under way: its direction, and the tick it ends. */
	private Vec3 chargeDir;
	private int chargeUntil = -1;
	private final Set<UUID> trampled = new HashSet<>();
	/** Three Heads: which side snaps next, whether the next bite ends a string, and the tick that bite landed. */
	private boolean snapRight;
	private boolean finalBite;
	private int lastBiteAt = -1;

	private record Puddle(Vec3 at, int until) {
	}

	CerberusFight(GuardianContext ctx) {
		super(ctx);
	}

	@Override
	protected Mob createBody() {
		CerberusEntity body = HellEntities.CERBERUS.create(level, EntitySpawnReason.EVENT);
		if (body == null) {
			throw new IllegalStateException("could not create Cerberus");
		}
		return body;
	}

	private static CerberusEntity cerberus(Mob body) {
		return (CerberusEntity) body;
	}

	@Override
	public List<String> attacks() {
		return List.of("bite", "maws", "filth", "howl", "charge", "heads", "pounce", "maul", "lash");
	}

	@Override
	protected String introLine() {
		return "*Three throats bay at once over the drowned and the rain* GRRRAAAAH!";
	}

	@Override
	protected String deathLine() {
		return "*The great worm falls, and its three mouths are stopped with earth.*";
	}

	@Override
	protected Cutscene introCutscene() {
		return Cutscenes.CERBERUS_INTRO;
	}

	@Override
	protected int intro(Mob body) {
		LivingEntity first = nearest(body, targets());
		if (first != null) {
			face(body, first);
		}
		cerberus(body).play(CerberusAnim.INTRO);
		lockedUntil = tick + CerberusAnim.INTRO.ticks;
		BlockParticleOption mud = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState());
		schedule(CerberusAnim.INTRO.at("rise"), () -> {
			level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_EMERGE.value(), SoundSource.HOSTILE, 2.0f, 0.9f);
			BossFx.send(level, mud, body.getX(), body.getY() + 0.5, body.getZ(), 200, 2.5, 0.5, 2.5, 0.2);
		});
		schedule(CerberusAnim.INTRO.at("roar"), () -> level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.88f));
		return CerberusAnim.INTRO.ticks;
	}

	// ------------------------------------------------------------------ choosing

	@Override
	protected int nextAttack(Mob body, List<LivingEntity> targets) {
		LivingEntity nearest = nearest(body, targets);
		double reach = nearest == null ? Double.MAX_VALUE : nearest.distanceTo(body);
		boolean close = reach <= BITE_REACH + 1.5;
		String attack;
		if (anyBehind(body, targets, LASH_REACH)) {
			attack = pick("lash", 5, "howl", 1);
		} else if (!enraged) {
			attack = pick("bite", close ? 3 : 0, "maul", close ? 3 : 0, "pounce", close ? 0 : 3, "maws", reach <= MAWS_REACH + 1 ? 2 : 0, "filth", 2, "howl", close ? 1 : 0);
		} else {
			attack = pick("heads", close ? 3 : 0, "maul", close ? 3 : 0, "pounce", close ? 1 : 3, "bite", close ? 1 : 0, "maws", reach <= MAWS_REACH + 1 ? 2 : 0, "filth", 2, "howl", close ? 2 : 0,
					"charge", close ? 1 : 3);
			if (attack.equals("maws")) {
				// a branch to read: after the maws, the howl or a charge
				chain(CerberusAnim.MAWS.ticks + 6, level.getRandom().nextBoolean() ? "howl" : "charge");
			}
		}
		int cooldown = perform(attack, body, nearest == null ? targets.get(0) : nearest);
		return enraged ? Math.max(cooldown * 7 / 10, 25) : cooldown;
	}

	/** Gluttony: in his last stand every blow he lands feeds him. */
	@Override
	protected void onLanded(Mob body, ServerPlayer victim, float dealt) {
		if (desperate() && dealt > 0) {
			body.heal(body.getMaxHealth() * DEVOUR);
			BossFx.send(level, ParticleTypes.HEART, body.getX(), body.getY() + body.getBbHeight(), body.getZ(), 4, 1.0, 0.5, 1.0, 0.0);
		}
	}

	@Override
	protected String lastStandTip() {
		return "The mire rises: his filth lies twice as long, his charges leave a trail of it, and every blow he lands heals him. Keep clear ground under you.";
	}

	@Override
	protected String gapCloser() {
		return "charge";
	}

	@Override
	protected void onDodged(Mob body, ServerPlayer player) {
		if (lastBiteAt >= 0 && tick - lastBiteAt <= 3 && staggerUntil < 0) {
			// rolled through the last bite of the string: he overreaches
			lastBiteAt = -1;
			CerberusEntity cerberus = cerberus(body);
			stop(body);
			cerberus.play(CerberusAnim.STAGGER);
			lockedUntil = tick + CerberusAnim.STAGGER.ticks;
			delayNextAttack(CerberusAnim.STAGGER.ticks + 10);
			open(body, CerberusAnim.STAGGER.ticks);
			Dialogue.status(player, Component.literal("Rolled through the bite: Cerberus overreached. Hit him now!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		}
	}

	@Override
	protected void kneel(Mob body) {
		super.kneel(body);
		chargeUntil = -1;
		cerberus(body).play(CerberusAnim.STAGGER);
	}

	@Override
	protected String finishLine() {
		return "*All three heads sink into the mud, whimpering*";
	}

	@Override
	protected String lastStandLine() {
		return "More... MORE! I will gorge on you all!";
	}

	@Override
	protected BossAnim hop() {
		return CerberusAnim.HOP;
	}

	@Override
	protected int perform(String attack, Mob body, LivingEntity target) {
		return switch (attack) {
			case "bite" -> bite(body, target);
			case "maws" -> maws(body, target);
			case "filth" -> filth(body, target);
			case "howl" -> howl(body);
			case "charge" -> charge(body, target);
			case "heads" -> heads(body, target);
			case "snap" -> snap(body, target);
			case "pounce" -> pounce(body, target);
			case "maul" -> maul(body, target);
			case "lash" -> lash(body, target);
			default -> -1;
		};
	}

	// ------------------------------------------------------------------ the attacks

	/** Bite: white. One head, the one nearest its prey; block it as it lands and he reels. */
	private int bite(Mob body, LivingEntity target) {
		CerberusEntity cerberus = cerberus(body);
		stop(body);
		face(body, target);
		// the head on the prey's side bites (a little to the left or right, or straight ahead)
		double facing = Danger.facing(body);
		Vec3 to = target.position().subtract(body.position());
		double off = wrap(Math.atan2(to.z, to.x) - facing);
		CerberusAnim anim = Math.abs(off) < SIDE_HEAD / 2 ? CerberusAnim.BITE_MID : off > 0 ? CerberusAnim.BITE_RIGHT : CerberusAnim.BITE_LEFT;
		double angle = facing + (anim == CerberusAnim.BITE_MID ? 0 : anim == CerberusAnim.BITE_RIGHT ? SIDE_HEAD : -SIDE_HEAD);
		Vec3 c = body.position();
		int flash = anim.at("flash");
		int bite = anim.at("bite");
		lockedUntil = tick + anim.ticks;
		cerberus.play(anim);
		level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_GROWL.value(), SoundSource.HOSTILE, 2.0f, 0.85f);
		schedule(flash, () -> {
			cerberus.warn(BossEntity.Warning.WHITE);
			openParry(bite - flash + 3);
			Danger.cone(level, Danger.Colour.WHITE, c, angle, BITE_REACH, BITE_ARC, bite - flash);
		});
		boolean last = finalBite;
		finalBite = false;
		schedule(bite, () -> {
			cerberus.warn(BossEntity.Warning.NONE);
			if (last) {
				lastBiteAt = tick;
			}
			level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_BITE.value(), SoundSource.HOSTILE, 2.0f, 0.9f);
			for (LivingEntity e : inCone(c, angle, BITE_REACH, BITE_ARC)) {
				if (e.hurtServer(level, level.damageSources().mobAttack(body), BITE_DAMAGE)) {
					fling(e, c, 0.9, 0.3);
				}
			}
		});
		return anim.ticks + 20;
	}

	/** He gathers himself and springs: get out of the red circle. */
	private int pounce(Mob body, LivingEntity target) {
		tip("He crouches to spring: get out of the red circle before he lands!");
		return flow(body, target, CerberusAnim.POUNCE, Blow.leap(1, 4.2, 9.0f, 13.0, HellSounds.CERBERUS_STOMP)) + 16;
	}

	/**
	 * The Feeding: six quick snaps, a head at a time, left, right, middle and again, each only over its own side, the last a
	 * long lunge. Weave from side to side, or parry one; then all three hang panting.
	 */
	private int maul(Mob body, LivingEntity target) {
		level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_GROWL.value(), SoundSource.HOSTILE, 2.0f, 0.95f);
		tip("One head after another snaps at its own side: weave away from each, or parry one. After the last they stop to pant.");
		return flow(body, target, CerberusAnim.MAUL,
				Blow.cut(1, SNAP_REACH, SNAP_ARC, SNAP_DAMAGE, 1.5, HellSounds.CERBERUS_BITE).aimed(-SNAP_SIDE),
				Blow.cut(2, SNAP_REACH, SNAP_ARC, SNAP_DAMAGE, 1.2, HellSounds.CERBERUS_BITE).aimed(SNAP_SIDE),
				Blow.cut(3, SNAP_REACH, SNAP_ARC, SNAP_DAMAGE, 1.2, HellSounds.CERBERUS_BITE),
				Blow.cut(4, SNAP_REACH, SNAP_ARC, SNAP_DAMAGE, 1.2, HellSounds.CERBERUS_BITE).aimed(-SNAP_SIDE),
				Blow.cut(5, SNAP_REACH, SNAP_ARC, SNAP_DAMAGE, 1.2, HellSounds.CERBERUS_BITE).aimed(SNAP_SIDE),
				Blow.cut(6, MAWS_REACH + 1, SNAP_ARC, BITE_DAMAGE, 4.5, HellSounds.CERBERUS_ROAR).throwing(1.0, 0.35).tiring(26)) + 18;
	}

	/** The serpent of his tail, for whoever stands behind him. */
	private int lash(Mob body, LivingEntity target) {
		tip("Red behind him: his tail lashes whoever stands at his back.");
		return flow(body, target, CerberusAnim.LASH, Blow.behind(1, LASH_REACH, 0.9, 7.0f, HellSounds.CERBERUS_GROWL)) + 12;
	}

	/**
	 * Three Heads (act II): a string of two quick snaps and then the white bite, the dangerous one. The snaps are red (a roll
	 * or a block takes them); the bite can be parried, or rolled through, and then he overreaches, open.
	 */
	private int heads(Mob body, LivingEntity target) {
		tip("Three Heads: two quick snaps (red), then the big bite (white). Roll through the snaps but keep stamina for the bite: parry it, or roll through it and he overreaches.");
		int cooldown = snap(body, target);
		chain(SNAP_GAP, "snap");
		chain(SNAP_GAP, "bite");
		finalBite = true;
		return cooldown;
	}

	/** One snap of Three Heads: a side head lunges, red, quick, and lighter than the bite. */
	private int snap(Mob body, LivingEntity target) {
		CerberusEntity cerberus = cerberus(body);
		stop(body);
		face(body, target);
		boolean right = snapRight = !snapRight;
		CerberusAnim anim = right ? CerberusAnim.BITE_RIGHT : CerberusAnim.BITE_LEFT;
		double angle = Danger.facing(body) + (right ? SIDE_HEAD : -SIDE_HEAD) * 0.5;
		Vec3 c = body.position();
		int bite = anim.at("bite");
		lockedUntil = tick + anim.ticks;
		cerberus.play(anim);
		level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_GROWL.value(), SoundSource.HOSTILE, 1.6f, 1.05f);
		Danger.cone(level, Danger.Colour.RED, c, angle, BITE_REACH, BITE_ARC, bite);
		schedule(bite, () -> {
			level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_BITE.value(), SoundSource.HOSTILE, 1.8f, 1.1f);
			for (LivingEntity e : inCone(c, angle, BITE_REACH, BITE_ARC)) {
				if (e.hurtServer(level, level.damageSources().mobAttack(body), SNAP_DAMAGE)) {
					fling(e, c, 0.5, 0.2);
				}
			}
		});
		return anim.ticks + 10;
	}

	/** Three Maws: a red cone. All three heads, one after another, in front of him: get behind him. */
	private int maws(Mob body, LivingEntity target) {
		CerberusEntity cerberus = cerberus(body);
		stop(body);
		face(body, target);
		double angle = Danger.facing(body);
		Vec3 c = body.position();
		lockedUntil = tick + CerberusAnim.MAWS.ticks;
		cerberus.play(CerberusAnim.MAWS);
		say("GRRR... GRRRR... GRRRRAH!");
		tip("Three Maws: all three heads bite in front of him. Get BEHIND him!");
		Danger.cone(level, Danger.Colour.RED, c, angle, MAWS_REACH, MAWS_ARC, CerberusAnim.MAWS.at("maw1"));
		for (String maw : new String[]{"maw1", "maw2", "maw3"}) {
			schedule(CerberusAnim.MAWS.at(maw), () -> {
				level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_BITE.value(), SoundSource.HOSTILE, 2.0f, 0.95f);
				for (LivingEntity e : inCone(c, angle, MAWS_REACH, MAWS_ARC)) {
					if (e.hurtServer(level, Danger.unblockable(level, body), MAW_DAMAGE)) {
						fling(e, c, 0.6, 0.25);
					}
				}
			});
		}
		return CerberusAnim.MAWS.ticks + 20;
	}

	/** Filth: red circles. The mire, retched over the ground: the puddles slow and sicken. */
	private int filth(Mob body, LivingEntity target) {
		CerberusEntity cerberus = cerberus(body);
		stop(body);
		face(body, target);
		lockedUntil = tick + CerberusAnim.FILTH.ticks;
		cerberus.play(CerberusAnim.FILTH);
		say("*The middle head retches up the filth of the circle*");
		tip("Filth! Get out of the red circles: the puddles slow and sicken you.");
		int land = CerberusAnim.FILTH.at("spew") + 12;
		List<Vec3> spots = new ArrayList<>();
		for (LivingEntity e : targets()) {
			spots.add(e.position());
		}
		for (int i = 0; i < 3 + (enraged ? 2 : 0); i++) {
			double a = level.getRandom().nextDouble() * Math.PI * 2;
			double r = 4 + level.getRandom().nextDouble() * 12;
			double x = lair.getX() + 0.5 + Math.cos(a) * r;
			double z = lair.getZ() + 0.5 + Math.sin(a) * r;
			spots.add(new Vec3(x, groundY(x, z), z));
		}
		for (Vec3 s : spots) {
			Danger.circle(level, Danger.Colour.RED, s, PUDDLE_RADIUS, land);
		}
		schedule(CerberusAnim.FILTH.at("spew"), () -> {
			level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_SPIT.value(), SoundSource.HOSTILE, 2.5f, 0.85f);
			Vec3 mouth = body.position().add(Math.cos(Danger.facing(body)) * 4, 2.5, Math.sin(Danger.facing(body)) * 4);
			BossFx.send(level, FILTH, mouth.x, mouth.y, mouth.z, 60, 0.6, 0.4, 0.6, 0.1);
		});
		schedule(land, () -> {
			for (Vec3 s : spots) {
				BossFx.send(level, ParticleTypes.ITEM_SLIME, s.x, s.y + 0.5, s.z, 30, 1.2, 0.3, 1.2, 0.1);
				level.playSound(null, s.x, s.y, s.z, HellSounds.CERBERUS_MUD.value(), SoundSource.HOSTILE, 1.5f, 0.9f);
				puddles.add(new Puddle(s, tick + (desperate() ? PUDDLE_TICKS * 2 : PUDDLE_TICKS)));
			}
		});
		return CerberusAnim.FILTH.ticks + 20;
	}

	/** Howl: a purple ring. Three throats at once: it can't be blocked, so be out of reach. */
	private int howl(Mob body) {
		CerberusEntity cerberus = cerberus(body);
		stop(body);
		Vec3 c = body.position();
		int howl = CerberusAnim.HOWL.at("howl");
		lockedUntil = tick + CerberusAnim.HOWL.ticks;
		cerberus.play(CerberusAnim.HOWL);
		cerberus.warn(BossEntity.Warning.PURPLE);
		tip("He's about to HOWL: get out of the purple ring, it can't be blocked!");
		Danger.ring(level, Danger.Colour.PURPLE, c, 0, HOWL_RADIUS, howl);
		schedule(CerberusAnim.HOWL.at("breath"), () -> level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_GROWL.value(), SoundSource.HOSTILE, 2.5f, 0.82f));
		schedule(howl, () -> {
			cerberus.warn(BossEntity.Warning.NONE);
			say("AROOOOOOOOO!");
			level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_HOWL.value(), SoundSource.HOSTILE, 4.0f, 0.85f);
			level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.9f);
			ringParticles(ParticleTypes.SONIC_BOOM, c, HOWL_RADIUS * 0.6, 10);
			for (LivingEntity e : victims(c, HOWL_RADIUS + 0.3)) {
				if (e.hurtServer(level, Danger.unblockable(level, body), HOWL_DAMAGE)) {
					e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 4));
					e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
					e.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80, 0));
					fling(e, c, 1.0, 0.35);
				}
			}
		});
		return CerberusAnim.HOWL.ticks + 20;
	}

	/** In his fury: a red line, then he charges along it, trampling whoever is still there. */
	private int charge(Mob body, LivingEntity target) {
		CerberusEntity cerberus = cerberus(body);
		stop(body);
		face(body, target);
		double angle = Danger.facing(body);
		Vec3 c = body.position();
		lockedUntil = tick + CHARGE_WARN + 20;
		say("*All three heads drop. He paws the mud.*");
		tip("A red line: he's about to charge along it. Step aside!");
		Danger.line(level, Danger.Colour.RED, c, angle, CHARGE_REACH, CHARGE_WIDTH, CHARGE_WARN);
		level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_STOMP.value(), SoundSource.HOSTILE, 2.0f, 0.88f);
		schedule(CHARGE_WARN, () -> {
			cerberus.play(CerberusAnim.CHARGE);
			level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_ROAR.value(), SoundSource.HOSTILE, 2.5f, 0.97f);
			chargeDir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
			chargeUntil = tick + 16;
			trampled.clear();
		});
		return CHARGE_WARN + 45;
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void everyTick(Mob body) {
		CerberusEntity cerberus = cerberus(body);
		if (!enraged && pastActTwo(body)) {
			rage(cerberus);
		}
		if (staggerUntil >= 0 && tick >= staggerUntil) {
			staggerUntil = -1;
			setBase(body, Attributes.ARMOR, 8.0);
		}
		if (chargeUntil >= 0) {
			charging(cerberus);
		} else if (tick >= lockedUntil && staggerUntil < 0) {
			// he stalks the nearest of his prey
			LivingEntity nearest = nearest(body, targets());
			if (nearest != null) {
				if (!hopClear(body, nearest)) {
					prowl(body, nearest, CLOSE);
				}
			}
		}
		puddles.removeIf(p -> p.until() < tick);
		if (tick % 5 == 0) {
			for (Puddle p : puddles) {
				BossFx.send(level, FILTH, p.at().x, p.at().y + 0.1, p.at().z, 8, PUDDLE_RADIUS * 0.5, 0.05, PUDDLE_RADIUS * 0.5, 0);
				for (LivingEntity e : victims(p.at(), PUDDLE_RADIUS)) {
					e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 2));
					e.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80, 0));
					if (tick % 20 == 0) {
						e.hurtServer(level, Danger.unblockable(level, body), 1.0f);
					}
				}
			}
		}
	}

	private void charging(CerberusEntity cerberus) {
		if (tick >= chargeUntil) {
			chargeUntil = -1;
			cerberus.setDeltaMovement(Vec3.ZERO);
			cerberus.play(CerberusAnim.IDLE);
			if (trampled.isEmpty()) {
				// he charged into nothing: skidding in the mud, open
				cerberus.play(CerberusAnim.STAGGER);
				lockedUntil = tick + CerberusAnim.STAGGER.ticks;
				delayNextAttack(CerberusAnim.STAGGER.ticks + 6);
				open(cerberus, CerberusAnim.STAGGER.ticks);
			}
			return;
		}
		if (desperate() && tick % 4 == 0) {
			// act III: the mire rises behind him
			Vec3 at = cerberus.position();
			puddles.add(new Puddle(new Vec3(at.x, groundY(at.x, at.z), at.z), tick + PUDDLE_TICKS));
		}
		cerberus.setDeltaMovement(chargeDir.x * 1.0, cerberus.getDeltaMovement().y, chargeDir.z * 1.0);
		for (LivingEntity e : victims(cerberus.position(), 3.0)) {
			if (trampled.add(e.getUUID()) && e.hurtServer(level, Danger.unblockable(level, cerberus), CHARGE_DAMAGE)) {
				fling(e, cerberus.position(), 1.4, 0.5);
			}
		}
		if (tick % 3 == 0) {
			BossFx.send(level, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), cerberus.getX(), cerberus.getY() + 0.2,
					cerberus.getZ(), 20, 1.5, 0.2, 1.5, 0.1);
		}
	}

	/** At half his health: he rears up, roars with all three throats and slams down (a red ring). */
	private void rage(CerberusEntity cerberus) {
		enraged = true;
		breakChain();
		phaseTwo();
		stop(cerberus);
		chargeUntil = -1;
		cerberus.warn(BossEntity.Warning.NONE);
		cerberus.play(CerberusAnim.PHASE);
		shield(cerberus, CerberusAnim.PHASE.ticks);
		delayNextAttack(CerberusAnim.PHASE.ticks + 10);
		lockedUntil = tick + CerberusAnim.PHASE.ticks;
		Vec3 c = cerberus.position();
		int roar = CerberusAnim.PHASE.at("roar");
		int slam = CerberusAnim.PHASE.at("slam");
		declare("*He rears up out of the mire, and all three throats roar at once*");
		tip("Cerberus is furious: his heads strike in strings now, two snaps and then the big bite. Save stamina for the last one.");
		schedule(roar, () -> {
			level.playSound(null, cerberus.blockPosition(), HellSounds.CERBERUS_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.85f);
			Danger.ring(level, Danger.Colour.RED, c, 0, SLAM_RADIUS, slam - roar);
		});
		schedule(slam, () -> {
			level.playSound(null, cerberus.blockPosition(), HellSounds.BOSS_BOOM.value(), SoundSource.HOSTILE, 2.0f, 0.9f);
			BossFx.send(level, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), c.x, c.y + 0.3, c.z, 200, SLAM_RADIUS * 0.5, 0.3,
					SLAM_RADIUS * 0.5, 0.2);
			for (LivingEntity e : victims(c, SLAM_RADIUS + 0.3)) {
				if (e.hurtServer(level, Danger.unblockable(level, cerberus), SLAM_DAMAGE)) {
					fling(e, c, 1.3, 0.6);
				}
			}
		});
	}

	/** Blocked in the white flash: the head that bit reels, and the beast with it, open to blows. */
	@Override
	protected void onParried(Mob body, ServerPlayer by) {
		CerberusEntity cerberus = cerberus(body);
		stop(body);
		cerberus.warn(BossEntity.Warning.NONE);
		cerberus.play(CerberusAnim.STAGGER);
		staggerUntil = tick + CerberusAnim.STAGGER.ticks;
		lockedUntil = staggerUntil;
		setBase(body, Attributes.ARMOR, 0.0);
		delayNextAttack(CerberusAnim.STAGGER.ticks + 15);
		level.playSound(null, body.blockPosition(), HellSounds.CERBERUS_HURT.value(), SoundSource.HOSTILE, 2.0f, 0.85f);
		BossFx.send(level, ParticleTypes.CRIT, body.getX(), body.getY() + 3, body.getZ(), 40, 1.5, 1.0, 1.5, 0.4);
		Dialogue.status(by, Component.literal("Parried! Cerberus reels: hit him now!").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
	}

	// ------------------------------------------------------------------ helpers

	private static void stop(Mob body) {
		body.getNavigation().stop();
	}

	/** Who stands in the cone from c toward angle (with a little leeway). */
	private List<LivingEntity> inCone(Vec3 c, double angle, double reach, double arc) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : victims(c, reach + 0.5)) {
			Vec3 d = e.position().subtract(c);
			if (d.x * d.x + d.z * d.z < 2.0 || Math.abs(wrap(Math.atan2(d.z, d.x) - angle)) <= arc + 0.15) {
				out.add(e);
			}
		}
		return out;
	}
}
