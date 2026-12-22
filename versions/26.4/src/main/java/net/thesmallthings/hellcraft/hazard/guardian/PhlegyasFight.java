package net.thesmallthings.hellcraft.hazard.guardian;

import net.minecraft.ChatFormatting;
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
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.cutscene.Cutscene;
import net.thesmallthings.hellcraft.cutscene.Cutscenes;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.entity.boss.PhlegyasEntity;
import net.thesmallthings.hellcraft.entity.boss.gen.PhlegyasAnim;
import net.thesmallthings.hellcraft.hazard.BossFx;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Feedback;
import net.thesmallthings.hellcraft.world.Fen;
import net.thesmallthings.hellcraft.world.Ferries;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Phlegyas (Inferno VIII), the ferryman of the Styx, who thinks every soul he carries is one more of the wrathful. The
 * east watchtower's twin beacons call him (Fen); he rises from the pool at the heart of his landing and fights from the
 * water, and every blow speaks the danger language (hazard/Danger):
 * <ul>
 *     <li><b>The Oar</b> (a white line): raised high, it flashes white, and the deck shows where it will fall. Block
 *     it with a shield as it lands and he reels, slumped over the deck, open to blows, for two seconds.</li>
 *     <li><b>The Sweep</b> (a purple ring): his oar skims round over the deck. It can't be blocked: jump it.</li>
 *     <li><b>The Wave</b> (a red ring round the deck's outer part): he beats the water and a wave washes over the
 *     landing's edge, throwing whoever is there into the Styx. Get in close to him.</li>
 *     <li><b>The Grab</b> (a red circle that follows a soul): he reaches for it and hurls it out into the marsh, where
 *     the sullen lurk. Keep moving.</li>
 * </ul>
 * The exam (docs/BOSS_DESIGN.md) is where to stand: in close or out by the rail, read from the water. Act I: one blow at
 * a time; an oar that strikes only planks sticks there a moment, open. Act II (two thirds of his health): he roars at the
 * burning city, the sullen's hands burst up through the deck (red circles), the oar comes in strings (the oar, then the
 * sweep: block, then jump), and the water has two moves to read: the <b>Wave</b> washes the outer deck (get in close)
 * and the <b>Backwash</b> drags the water in round him (get out), each with its own words, sound and mark. Act III (a
 * third): <b>the Tide</b>: every blow he strikes is followed by a wave or a backwash, so in or out is never settled. Beaten, he sinks, and his ferry is free to carry pilgrims to Dis.
 */
final class PhlegyasFight extends GuardianFight {
	private static final double OAR_REACH = 18.0;
	private static final double OAR_WIDTH = 1.6;
	private static final double FLURRY_REACH = 12.0;
	private static final float OAR_DAMAGE = 11.0f;
	private static final double SWEEP_INNER = Fen.POOL;
	/** The oar's reach, held out at arm's length (art/phlegyas.bbmodel): the purple ring is exactly what it sweeps. */
	private static final double SWEEP_OUTER = 10.5;
	private static final float SWEEP_DAMAGE = 8.0f;
	private static final double WAVE_INNER = 10.0;
	private static final float WAVE_DAMAGE = 4.0f;
	private static final double GRAB_RADIUS = 2.5;
	private static final float GRAB_DAMAGE = 5.0f;
	/** The backwash's disc round him (inside the wave's ring, which starts at WAVE_INNER). */
	private static final double BACKWASH_RADIUS = 8.5;
	private static final double HANDS_RADIUS = 2.0;
	private static final float HANDS_DAMAGE = 5.0f;

	private boolean enraged;
	private int staggerUntil = -1;

	PhlegyasFight(GuardianContext ctx) {
		super(ctx);
	}

	@Override
	protected Mob createBody() {
		PhlegyasEntity body = HellEntities.PHLEGYAS.create(level, EntitySpawnReason.EVENT);
		if (body == null) {
			throw new IllegalStateException("could not create Phlegyas");
		}
		return body;
	}

	private static PhlegyasEntity phlegyas(Mob body) {
		return (PhlegyasEntity) body;
	}

	@Override
	public List<String> attacks() {
		return List.of("oar", "sweep", "wave", "grab", "hands", "backwash", "flurry");
	}

	@Override
	protected String introLine() {
		return "Now art thou arrived, fell soul!";
	}

	@Override
	protected String deathLine() {
		return "*The ferryman sinks into the mire, and his ferry drifts free.*";
	}

	@Override
	protected Cutscene introCutscene() {
		return Cutscenes.PHLEGYAS_INTRO;
	}

	@Override
	protected int intro(Mob body) {
		LivingEntity first = nearest(body, targets());
		if (first != null) {
			face(body, first);
		}
		phlegyas(body).play(PhlegyasAnim.INTRO);
		lockedUntil = tick + PhlegyasAnim.INTRO.ticks;
		schedule(PhlegyasAnim.INTRO.at("rise"), () -> {
			level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_INTRO.value(), SoundSource.HOSTILE, 2.0f, 0.88f);
			BossFx.send(level, ParticleTypes.SPLASH, body.getX(), body.getY() + 3, body.getZ(), 300, 2.5, 1, 2.5, 0.3);
		});
		schedule(PhlegyasAnim.INTRO.at("roar"), () -> level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.85f));
		return PhlegyasAnim.INTRO.ticks;
	}

	// ------------------------------------------------------------------ choosing

	@Override
	protected int nextAttack(Mob body, List<LivingEntity> targets) {
		LivingEntity nearest = nearest(body, targets);
		String attack;
		if (!enraged) {
			attack = pick("oar", 2, "flurry", nearest != null && nearest.distanceTo(body) <= FLURRY_REACH + 1 ? 3 : 0, "sweep", 2, "grab", 2, "wave", 2);
		} else {
			attack = pick("oar", 2, "flurry", nearest != null && nearest.distanceTo(body) <= FLURRY_REACH + 1 ? 3 : 0, "sweep", 2, "grab", 2, "hands", 2, "wave", 2, "backwash", 2);
			if (attack.equals("oar") && level.getRandom().nextBoolean()) {
				// a string: the oar, then the sweep (block, then jump)
				chain(PhlegyasAnim.OAR.ticks + 2, "sweep");
			}
		}
		if (desperate() && !attack.equals("wave") && !attack.equals("backwash")) {
			// the Tide: every blow is followed by the water, in or out
			int after = switch (attack) {
				case "oar" -> PhlegyasAnim.OAR.ticks + 4;
				case "sweep" -> PhlegyasAnim.SWEEP.ticks + 4;
				case "grab" -> PhlegyasAnim.GRAB.ticks + 4;
				case "flurry" -> PhlegyasAnim.FLURRY.ticks + 4;
				default -> PhlegyasAnim.HANDS.ticks + 4;
			};
			if (!chaining()) {
				chain(after, level.getRandom().nextBoolean() ? "wave" : "backwash");
			}
		}
		LivingEntity target = attack.equals("grab") ? targets.get(level.getRandom().nextInt(targets.size())) : nearest;
		int cooldown = perform(attack, body, target == null ? targets.get(0) : target);
		return enraged ? Math.max(cooldown * 7 / 10, 25) : cooldown;
	}


	@Override
	protected String lastStandTip() {
		return "The Tide: every blow he strikes is followed by the water. A wave (get in close) or a backwash (get out): watch which.";
	}

	@Override
	protected String gapCloser() {
		return "grab";
	}

	@Override
	protected double gapRange() {
		return WAVE_INNER + 2;
	}

	@Override
	protected void kneel(Mob body) {
		super.kneel(body);
		phlegyas(body).play(PhlegyasAnim.STAGGER);
	}

	@Override
	protected String finishLine() {
		return "Ngh... row thyself across, then... if thou canst...";
	}

	@Override
	protected String lastStandLine() {
		return "Rise, all ye sullen! Drag them into the mire!";
	}

	@Override
	protected int perform(String attack, Mob body, LivingEntity target) {
		return switch (attack) {
			case "oar" -> oar(body, target);
			case "sweep" -> sweep(body);
			case "wave" -> wave(body);
			case "grab" -> grab(body, target);
			case "hands" -> hands(body);
			case "backwash" -> backwash(body);
			case "flurry" -> flurry(body, target);
			default -> -1;
		};
	}

	// ------------------------------------------------------------------ the attacks

	/** The Oar: a white line. Block it as it lands and he reels over the deck. */
	private int oar(Mob body, LivingEntity target) {
		PhlegyasEntity phlegyas = phlegyas(body);
		face(body, target);
		double angle = Danger.facing(body);
		Vec3 c = body.position();
		int flash = PhlegyasAnim.OAR.at("flash");
		int hit = PhlegyasAnim.OAR.at("hit");
		lockedUntil = tick + PhlegyasAnim.OAR.ticks;
		phlegyas.play(PhlegyasAnim.OAR);
		say("Into the mire with thee!");
		schedule(flash, () -> {
			phlegyas.warn(BossEntity.Warning.WHITE);
			openParry(hit - flash + 3);
			Danger.line(level, Danger.Colour.WHITE, c, angle, OAR_REACH, OAR_WIDTH, hit - flash);
		});
		schedule(hit, () -> {
			phlegyas.warn(BossEntity.Warning.NONE);
			level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_OAR_STRIKE.value(), SoundSource.HOSTILE, 2.5f, 0.88f);
			boolean struck = false;
			for (LivingEntity e : inLine(c, angle, OAR_REACH, OAR_WIDTH)) {
				struck = true;
				if (e.hurtServer(level, level.damageSources().mobAttack(body), OAR_DAMAGE)) {
					fling(e, c, 0.8, 0.4);
				}
			}
			if (!struck && !chaining()) {
				// it struck only planks: stuck there a moment
				lockedUntil = Math.max(lockedUntil, tick + 24);
				delayNextAttack(30);
				open(body, 24);
			}
			for (double r = 4; r <= OAR_REACH; r += 2) {
				BossFx.send(level, ParticleTypes.SPLASH, c.x + Math.cos(angle) * r, c.y + 3, c.z + Math.sin(angle) * r, 20, 0.6, 0.2, 0.6, 0.2);
			}
		});
		return PhlegyasAnim.OAR.ticks + 25;
	}

	/**
	 * The Boathook: a long thrust of the oar (white, block it or step aside), then he hooks whoever stands there and hauls
	 * them in (white, a guard holds you where you are), and brings the blade down on whoever he landed (red).
	 */
	private int flurry(Mob body, LivingEntity target) {
		say("Dost thou think to swim?");
		tip("A thrust, then he hooks you in with the oar: block it, or it drags you under the red circle!");
		return flow(body, target, PhlegyasAnim.FLURRY,
				Blow.line(Danger.Colour.WHITE, 1, FLURRY_REACH + 1.5, 1.1, 7.0f, HellSounds.PHLEGYAS_OAR_STRIKE),
				Blow.cut(2, FLURRY_REACH, 0.8, 4.0f, 0, HellSounds.PHLEGYAS_OAR_SWEEP).throwing(-1.5, 0.3),
				Blow.slam(3, 3.4, 6.0, 12.0f, 0, HellSounds.PHLEGYAS_SPLASH).tiring(30)) + 22;
	}

	@Override
	protected void onBlow(Blow blow, Vec3 at, double angle) {
		Vec3 front = blow.shape() == Reach.SLAM ? at : at.add(Math.cos(angle) * 8, 0, Math.sin(angle) * 8);
		BossFx.send(level, ParticleTypes.SPLASH, front.x, front.y + 1, front.z, 60, 2.0, 0.4, 2.0, 0.2);
	}

	/** The Sweep: a purple ring. His oar skims round over the deck: jump it as it passes. */
	private int sweep(Mob body) {
		PhlegyasEntity phlegyas = phlegyas(body);
		Vec3 c = body.position();
		int sweep = PhlegyasAnim.SWEEP.at("sweep");
		int swept = PhlegyasAnim.SWEEP.at("swept");
		lockedUntil = tick + PhlegyasAnim.SWEEP.ticks;
		phlegyas.play(PhlegyasAnim.SWEEP);
		phlegyas.warn(BossEntity.Warning.PURPLE);
		say("Row, row, ye wrathful!");
		tip("His oar sweeps the deck: JUMP as it reaches you!");
		Danger.ring(level, Danger.Colour.PURPLE, c, SWEEP_INNER, SWEEP_OUTER, sweep);
		double start = Danger.facing(body);
		Set<UUID> passed = new HashSet<>();
		for (int t = sweep; t <= swept; t++) {
			// how far round the oar has turned by the end of the tick before, and of this one
			double before = 2 * Math.PI * Math.max(0, t - 1 - sweep) / (swept - sweep);
			double now = 2 * Math.PI * (t - sweep) / (swept - sweep);
			boolean first = t == sweep;
			schedule(t, () -> {
				for (LivingEntity e : victims(c, SWEEP_OUTER + 0.5)) {
					Vec3 d = e.position().subtract(c);
					double r = Math.sqrt(d.x * d.x + d.z * d.z);
					if (r < SWEEP_INNER - 0.5 || passed.contains(e.getUUID())) {
						continue;
					}
					// the oar turns from where he faces, clockwise seen from above: it reaches this soul once it has
					// turned as far as the soul lies round from his front
					double needed = wrapPositive(start - Math.atan2(d.z, d.x));
					if ((first || needed > before) && needed <= now + 1e-6) {
						passed.add(e.getUUID());
						if (e.onGround() && e.hurtServer(level, Danger.unblockable(level, body), SWEEP_DAMAGE)) {
							fling(e, c, 1.1, 0.4);
						}
					}
				}
			});
		}
		schedule(sweep, () -> level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_OAR_SWEEP.value(), SoundSource.HOSTILE, 2.5f, 0.88f));
		schedule(swept + 2, () -> phlegyas.warn(BossEntity.Warning.NONE));
		return PhlegyasAnim.SWEEP.ticks + 25;
	}

	/** The Wave: a red ring over the deck's outer part. Get in close to him, or be thrown into the Styx. */
	private int wave(Mob body) {
		PhlegyasEntity phlegyas = phlegyas(body);
		Vec3 c = body.position();
		int slam = PhlegyasAnim.WAVE.at("slam");
		lockedUntil = tick + PhlegyasAnim.WAVE.ticks;
		phlegyas.play(PhlegyasAnim.WAVE);
		say("Drown in thy wrath!");
		tip("A wave will wash over the red ring: get in CLOSE to him!");
		Danger.ring(level, Danger.Colour.RED, c, WAVE_INNER, Fen.LANDING + 1, slam + 6);
		schedule(slam, () -> level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_SPLASH.value(), SoundSource.HOSTILE, 3.0f, 0.85f));
		schedule(slam + 6, () -> {
			level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_OAR_SWEEP.value(), SoundSource.HOSTILE, 3.0f, 0.9f);
			for (int i = 0; i < 24; i++) {
				double a = i * Math.PI / 12;
				double r = (WAVE_INNER + Fen.LANDING) / 2;
				BossFx.send(level, ParticleTypes.SPLASH, c.x + Math.cos(a) * r, c.y + 3, c.z + Math.sin(a) * r, 30, 2, 0.5, 2, 0.3);
			}
			for (LivingEntity e : victims(c, Fen.LANDING + 1.5)) {
				Vec3 d = e.position().subtract(c);
				if (Math.sqrt(d.x * d.x + d.z * d.z) >= WAVE_INNER - 0.3 && e.hurtServer(level, Danger.unblockable(level, body), WAVE_DAMAGE)) {
					// thrown out over the rail
					fling(e, c, 1.8, 0.6);
				}
			}
		});
		return PhlegyasAnim.WAVE.ticks + 25;
	}

	/** The Grab: a red circle follows a soul; he reaches for it and hurls it out into the marsh. */
	/**
	 * The Backwash (act II): the opposite of the wave. He dips his oar and drags the Styx in round him: a red disc round
	 * him, so get OUT, toward the rail. Its own words, a low draw of water, and a disc where the wave's mark is a ring.
	 */
	private int backwash(Mob body) {
		PhlegyasEntity phlegyas = phlegyas(body);
		Vec3 c = body.position();
		int slam = PhlegyasAnim.WAVE.at("slam");
		lockedUntil = tick + PhlegyasAnim.WAVE.ticks;
		phlegyas.play(PhlegyasAnim.WAVE);
		say("Back, back into the mud!");
		tip("Backwash: the water drags IN round him. Get OUT of the red, toward the rail (the wave is the other way round).");
		Danger.circle(level, Danger.Colour.RED, c, BACKWASH_RADIUS, slam + 6);
		level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_SPLASH.value(), SoundSource.HOSTILE, 2.0f, 0.6f);
		for (int t = 0; t < slam; t += 4) {
			schedule(t, () -> BossFx.send(level, ParticleTypes.BUBBLE_POP, c.x, lair.getY() + 0.2, c.z, 30, BACKWASH_RADIUS * 0.4, 0.1,
					BACKWASH_RADIUS * 0.4, 0.05));
		}
		schedule(slam + 6, () -> {
			level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_OAR_SWEEP.value(), SoundSource.HOSTILE, 3.0f, 0.7f);
			BossFx.send(level, ParticleTypes.SPLASH, c.x, c.y + 2, c.z, 200, BACKWASH_RADIUS * 0.5, 0.5, BACKWASH_RADIUS * 0.5, 0.3);
			for (LivingEntity e : victims(c, BACKWASH_RADIUS + 0.3)) {
				if (e.hurtServer(level, Danger.unblockable(level, body), WAVE_DAMAGE + 2)) {
					// dragged under for a moment
					e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 2));
					fling(e, c, 0.6, 0.2);
				}
			}
		});
		return PhlegyasAnim.WAVE.ticks + 25;
	}

	private int grab(Mob body, LivingEntity target) {
		PhlegyasEntity phlegyas = phlegyas(body);
		face(body, target);
		int grab = PhlegyasAnim.GRAB.at("grab");
		int throwAt = PhlegyasAnim.GRAB.at("throw");
		lockedUntil = tick + PhlegyasAnim.GRAB.ticks;
		phlegyas.play(PhlegyasAnim.GRAB);
		say("Thou! Thou art one of them!");
		Danger.follow(level, Danger.Colour.RED, target, GRAB_RADIUS, grab - 6, grab);
		if (target instanceof ServerPlayer p) {
			Dialogue.status(p, Component.literal("Phlegyas is reaching for you: get out of the red circle!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		}
		Vec3[] at = new Vec3[1];
		schedule(grab - 6, () -> at[0] = target.position());
		List<LivingEntity> held = new ArrayList<>();
		schedule(grab, () -> {
			if (at[0] == null) {
				return;
			}
			for (LivingEntity e : victims(at[0], GRAB_RADIUS + 0.3)) {
				if (e.hurtServer(level, Danger.unblockable(level, body), GRAB_DAMAGE)) {
					held.add(e);
				}
			}
		});
		schedule(throwAt, () -> {
			// out over the rail, away from the road
			double a = Danger.facing(body) + Math.PI * (level.getRandom().nextBoolean() ? 0.6 : -0.6);
			for (LivingEntity e : held) {
				if (!e.isAlive()) {
					continue;
				}
				e.setDeltaMovement(Math.cos(a) * 2.2, 0.9, Math.sin(a) * 2.2);
				Feedback.syncMotion(e);
				level.playSound(null, e.blockPosition(), HellSounds.PHLEGYAS_SHOVE.value(), SoundSource.HOSTILE, 2.0f, 0.9f);
				if (e instanceof ServerPlayer p) {
					Dialogue.status(p, Component.literal("Thrown into the Styx! Swim clear of the bubbles and get back on the planks.")
							.withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD));
				}
			}
		});
		return PhlegyasAnim.GRAB.ticks + 20;
	}

	/** In his fury: the sullen's hands burst up through the deck in red circles. */
	private int hands(Mob body) {
		if (!enraged) {
			return sweep(body);
		}
		PhlegyasEntity phlegyas = phlegyas(body);
		PhlegyasAnim anim = PhlegyasAnim.HANDS;
		lockedUntil = tick + anim.ticks;
		phlegyas.play(anim);
		say("Rise, ye sullen! Take them down!");
		tip("He drives his oar into the marsh and raises his hand: hands are coming up through the red circles, get out of them!");
		List<Vec3> spots = new ArrayList<>();
		for (LivingEntity e : targets()) {
			spots.add(e.position());
		}
		for (int i = 0; i < 4; i++) {
			double a = level.getRandom().nextDouble() * Math.PI * 2;
			double r = Fen.POOL + 2 + level.getRandom().nextDouble() * (Fen.LANDING - Fen.POOL - 3);
			double x = lair.getX() + 0.5 + Math.cos(a) * r;
			double z = lair.getZ() + 0.5 + Math.sin(a) * r;
			spots.add(new Vec3(x, groundY(x, z), z));
		}
		int erupt = anim.at("rise");
		for (Vec3 s : spots) {
			Danger.circle(level, Danger.Colour.RED, s, HANDS_RADIUS, erupt);
		}
		// the oar strikes the marsh and the water boils where the hands will come up
		schedule(anim.at("plant"), () -> {
			level.playSound(null, body.blockPosition(), HellSounds.PHLEGYAS_SPLASH.value(), SoundSource.HOSTILE, 2.5f, 0.9f);
			for (Vec3 s : spots) {
				BossFx.send(level, ParticleTypes.BUBBLE_POP, s.x, s.y + 0.3, s.z, 16, HANDS_RADIUS * 0.6, 0.1, HANDS_RADIUS * 0.6, 0.02);
				BossFx.send(level, ParticleTypes.SPLASH, s.x, s.y + 0.4, s.z, 20, HANDS_RADIUS * 0.6, 0.1, HANDS_RADIUS * 0.6, 0.1);
			}
		});
		schedule(erupt, () -> {
			for (Vec3 s : spots) {
				level.playSound(null, s.x, s.y, s.z, HellSounds.RULES_SULLEN.value(), SoundSource.HOSTILE, 1.5f, 0.88f);
				BossFx.send(level, ParticleTypes.BUBBLE, s.x, s.y + 0.5, s.z, 30, 0.6, 0.6, 0.6, 0.1);
				for (LivingEntity e : victims(s, HANDS_RADIUS + 0.3)) {
					if (e.hurtServer(level, Danger.unblockable(level, body), HANDS_DAMAGE)) {
						e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 3));
					}
				}
			}
		});
		return Math.max(erupt + 30, anim.ticks);
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void everyTick(Mob body) {
		PhlegyasEntity phlegyas = phlegyas(body);
		if (!enraged && pastActTwo(body)) {
			rage(phlegyas);
		}
		if (staggerUntil >= 0 && tick >= staggerUntil) {
			staggerUntil = -1;
			setBase(body, Attributes.ARMOR, 10.0);
		}
		if (tick >= lockedUntil && staggerUntil < 0) {
			LivingEntity nearest = nearest(body, targets());
			if (nearest != null) {
				turnToward(body, nearest, 4.0f);
			}
		}
		if (tick % 20 == 0) {
			BossFx.send(level, ParticleTypes.BUBBLE_POP, body.getX(), lair.getY() + 0.1, body.getZ(), 12, 2, 0, 2, 0);
		}
	}

	/** At half his health: he roars at the burning city and beats the water. */
	private void rage(PhlegyasEntity phlegyas) {
		enraged = true;
		breakChain();
		phaseTwo();
		phlegyas.warn(BossEntity.Warning.NONE);
		phlegyas.play(PhlegyasAnim.PHASE);
		shield(phlegyas, PhlegyasAnim.PHASE.ticks);
		delayNextAttack(PhlegyasAnim.PHASE.ticks + 10);
		lockedUntil = tick + PhlegyasAnim.PHASE.ticks;
		declare("Dis! DIS! Thy gates shall never open for these!");
		tip("Phlegyas is furious: the sullen's hands burst up through the deck in red circles, and the water moves both ways now. Wave: get in close. Backwash: get out.");
		schedule(PhlegyasAnim.PHASE.at("roar"), () -> level.playSound(null, phlegyas.blockPosition(), HellSounds.PHLEGYAS_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.85f));
		schedule(PhlegyasAnim.PHASE.at("slam"), () -> {
			level.playSound(null, phlegyas.blockPosition(), HellSounds.PHLEGYAS_SPLASH.value(), SoundSource.HOSTILE, 3.0f, 0.85f);
			BossFx.send(level, ParticleTypes.SPLASH, phlegyas.getX(), lair.getY() + 1, phlegyas.getZ(), 300, 6, 1, 6, 0.4);
		});
	}

	/** Blocked in the white flash: he reels, slumped over the deck. */
	@Override
	protected void onParried(Mob body, ServerPlayer by) {
		PhlegyasEntity phlegyas = phlegyas(body);
		phlegyas.warn(BossEntity.Warning.NONE);
		phlegyas.play(PhlegyasAnim.STAGGER);
		staggerUntil = tick + PhlegyasAnim.STAGGER.ticks;
		lockedUntil = staggerUntil;
		setBase(body, Attributes.ARMOR, 0.0);
		delayNextAttack(PhlegyasAnim.STAGGER.ticks + 15);
		level.playSound(null, body.blockPosition(), HellSounds.BOSS_FALL.value(), SoundSource.HOSTILE, 1.5f, 0.88f);
		BossFx.send(level, ParticleTypes.CRIT, body.getX(), body.getY() + 6, body.getZ(), 40, 1.5, 1.5, 1.5, 0.4);
		say("Ngh... a pilgrim, then?");
		Dialogue.status(by, Component.literal("Parried! Phlegyas reels: hit him now!").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
	}

	/** The beacons go out; beaten, his ferry is left at the landing, free to carry pilgrims to Dis. */
	@Override
	protected void onEnd(boolean won) {
		Fen.douse(level, lairIndex);
		if (won) {
			Ferries.dockAtLanding(level, lairIndex);
		}
	}

	// ------------------------------------------------------------------ helpers

	private List<LivingEntity> inLine(Vec3 c, double angle, double reach, double halfWidth) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : victims(c, reach + 1)) {
			Vec3 d = e.position().subtract(c);
			double along = d.x * Math.cos(angle) + d.z * Math.sin(angle);
			double across = Math.abs(-d.x * Math.sin(angle) + d.z * Math.cos(angle));
			if (along > 0 && along <= reach && across <= halfWidth + 0.4) {
				out.add(e);
			}
		}
		return out;
	}

	/** An angle in [0, 2 PI). */
	private static double wrapPositive(double a) {
		double w = a % (2 * Math.PI);
		return w < 0 ? w + 2 * Math.PI : w;
	}
}
