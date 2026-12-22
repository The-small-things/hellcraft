package net.thesmallthings.hellcraft.hazard.guardian;

import net.minecraft.ChatFormatting;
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
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.Sins;
import net.thesmallthings.hellcraft.cutscene.Cutscene;
import net.thesmallthings.hellcraft.cutscene.Cutscenes;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.entity.boss.MinosEntity;
import net.thesmallthings.hellcraft.entity.boss.gen.MinosAnim;
import net.thesmallthings.hellcraft.hazard.BossFx;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Feedback;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Minos (Inferno V), who judges each soul and wraps his tail around himself once for every circle it must descend.
 * He never leaves his coils, and every blow speaks the danger language (hazard/Danger):
 * <ul>
 *     <li><b>The Claw</b> (white): he raises a claw and flashes white, and the ground before him shows where it will
 *     fall. Block it with a shield as it lands and he reels: open to blows, his armour gone, for two seconds.</li>
 *     <li><b>Tail of Judgement</b> (purple): his tail sweeps a full circle round him along the ground. It can't be
 *     blocked: jump it as it passes, or stand off past its tip.</li>
 *     <li><b>Sentence</b> (red): he points out a soul and names its circle; a red circle follows them, stops, and
 *     the hurricane of Lust tears up the ground there. Keep moving.</li>
 *     <li><b>The Coil</b> (a red line): his tail lunges along the line and closes on whoever is still in it, and
 *     squeezes until the others hurt him enough to make him let go.</li>
 * </ul>
 * The exam (docs/BOSS_DESIGN.md): the first guardian, so it teaches the danger language one colour at a time and then
 * mixes them. Act I: one blow at a time, long pauses, and his tail's sweep leaves him open. Act II (two thirds of his
 * health): he rises in fury, sentences every soul at once, the Coil joins, and his claw strikes in strings (claw, claw;
 * claw, then the tail). Act III (a third): <b>the Verdict</b>: he calls three colours aloud, then strikes them in that
 * order, and his tail sweeps twice. Keep away and he reaches across the lair with the Coil or a sentence.
 * <p>
 * Before he fights he judges (blood/Sins): every soul that walks into his lair for the first time, or whose worst sin
 * has changed since, watches his tail wrap round him once for every circle and hears its verdict. He can't be hurt
 * while he judges.
 */
final class MinosFight extends GuardianFight {
	private static final DustParticleOptions JUDGEMENT = new DustParticleOptions(0x6A2A9A, 1.6f);
	private static final double CLAW_REACH = 7.5;
	private static final double CLAW_ARC = Math.toRadians(40);
	private static final float CLAW_DAMAGE = 9.0f;
	/** The ring the tail sweeps, from his coils to its tip. */
	private static final double TAIL_INNER = 2.5;
	private static final double TAIL_OUTER = 9.5;
	private static final float TAIL_DAMAGE = 8.0f;
	/** The tail's turn during the sweep, in degrees from straight behind him (as art/minos.bbmodel animates it). */
	private static final double SWEEP_FROM = -50;
	private static final double SWEEP_TO = 330;
	private static final double SENTENCE_RADIUS = 3.0;
	private static final float SENTENCE_DAMAGE = 7.0f;
	private static final double COIL_REACH = 11.0;
	private static final double COIL_WIDTH = 1.6;
	/** How hard the others must hit him to free a coiled soul, and how long he holds on otherwise. */
	private static final float COIL_BREAK = 15.0f;
	private static final int COIL_TICKS = 80;

	private int cycle;
	private boolean enraged;
	/** Until this tick he keeps the direction he chose (a telegraphed blow doesn't turn to follow you). */
	/** Until this tick he is judging: nothing hurries him. */
	private int judgingUntil;
	private int staggerUntil = -1;
	@Nullable
	private UUID coiled;
	private int coilTicks;
	private float coilDamage;
	/** Souls in the lair now (each walk-in is judged once), and the verdicts still to pronounce, in arrival order. */
	private final Set<UUID> present = new HashSet<>();
	private final Map<UUID, Sins.Judged> toPronounce = new java.util.LinkedHashMap<>();
	/** Marks a soul that has watched the tail go round (kept with the cutscenes it has seen). */
	private static final String SEEN_JUDGEMENT = "minos_judgement";

	MinosFight(GuardianContext ctx) {
		super(ctx);
	}

	@Override
	protected Mob createBody() {
		MinosEntity body = HellEntities.MINOS.create(level, EntitySpawnReason.EVENT);
		if (body == null) {
			throw new IllegalStateException("could not create Minos");
		}
		return body;
	}

	private static MinosEntity minos(Mob body) {
		return (MinosEntity) body;
	}

	@Override
	public List<String> attacks() {
		return List.of("strike", "tail", "sentence", "coil", "verdict", "rend");
	}

	@Override
	protected String introLine() {
		return "O thou who comest to the dolorous hospice, beware how thou enterest, and in whom thou trustest!";
	}

	@Override
	protected String deathLine() {
		return "Judged... by the judged. Go down, then. The circles are waiting.";
	}

	@Override
	protected Cutscene introCutscene() {
		return Cutscenes.MINOS_INTRO;
	}

	@Override
	protected int intro(Mob body) {
		// he rises facing whoever woke him
		LivingEntity first = nearest(body, targets());
		if (first != null) {
			face(body, first);
		}
		minos(body).play(MinosAnim.INTRO);
		schedule(MinosAnim.INTRO.at("rise"), () -> level.playSound(null, body.blockPosition(), HellSounds.MINOS_RISE.value(), SoundSource.HOSTILE, 2.0f, 0.93f));
		schedule(MinosAnim.INTRO.at("roar"), () -> level.playSound(null, body.blockPosition(), HellSounds.MINOS_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.9f));
		return MinosAnim.INTRO.ticks;
	}

	// ------------------------------------------------------------------ choosing

	@Override
	protected int nextAttack(Mob body, List<LivingEntity> targets) {
		if (!toPronounce.isEmpty() && coiled == null) {
			int judging = judge(body);
			if (judging > 0) {
				return judging;
			}
		}
		LivingEntity nearest = nearest(body, targets);
		double reach = nearest == null ? Double.MAX_VALUE : nearest.distanceTo(body);
		boolean close = reach <= CLAW_REACH + 1.5;
		String attack;
		if (coiled != null) {
			attack = pick("sentence", 1, "strike", close ? 1 : 0);
		} else if (act() == 3 && close && cycle++ % 2 == 0) {
			return verdict(body, nearest);
		} else if (act() == 1) {
			// act I: one colour at a time
			attack = pick("strike", close ? 3 : 0, "rend", close ? 2 : 0, "tail", close ? 2 : 1, "sentence", 2);
		} else {
			attack = pick("strike", close ? 2 : 0, "rend", close ? 4 : 0, "tail", close ? 2 : 1, "sentence", 2, "coil", reach <= COIL_REACH ? 2 : 0);
			if (attack.equals("strike")) {
				// a string: a second claw, or the claw and then the tail (block, then jump)
				if (level.getRandom().nextBoolean()) {
					chain(MinosAnim.STRIKE.ticks + 4, "strike");
				} else {
					chain(MinosAnim.STRIKE.ticks + 6, "tail");
				}
			}
		}
		LivingEntity target = attack.equals("sentence") ? targets.get(level.getRandom().nextInt(targets.size())) : nearest;
		int cooldown = perform(attack, body, target == null ? targets.get(0) : target);
		return enraged ? Math.max(cooldown * 7 / 10, 30) : cooldown;
	}

	/**
	 * Act III, the Verdict: he calls three colours aloud, then strikes them in that order (the claw for white, the tail for
	 * purple, a sentence for red). The last is the dangerous one: purple is the double sweep.
	 */
	private int verdict(Mob body, LivingEntity target) {
		List<String> order = new ArrayList<>(List.of("strike", "sentence", "tail"));
		java.util.Collections.shuffle(order.subList(0, 2), new java.util.Random(level.getRandom().nextLong()));
		StringBuilder call = new StringBuilder();
		for (String a : order) {
			call.append(call.isEmpty() ? "" : "... ").append(switch (a) {
				case "strike" -> "WHITE";
				case "tail" -> "PURPLE";
				default -> "RED";
			});
		}
		declare("Hear thy verdict: " + call + "!");
		for (ServerPlayer p : audience()) {
			Dialogue.status(p, Component.literal("Verdict: " + call.toString().replace("... ", ", ") + ". Block the white, leave the red, jump the purple.")
					.withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
		}
		level.playSound(null, body.blockPosition(), HellSounds.MINOS_JUDGEMENT.value(), SoundSource.HOSTILE, 2.5f, 0.8f);
		// the call takes a breath; then the three blows, back to back
		int first = 24;
		chain(first, order.get(0));
		chain(gapAfter(order.get(0)), order.get(1));
		chain(gapAfter(order.get(1)), order.get(2));
		lastAttack = "verdict";
		return first;
	}

	/** His last stand: the tail comes round a second time. */
	private int doubleTail(Mob body) {
		int cooldown = tail(body);
		int again = MinosAnim.TAIL.ticks + 4;
		schedule(again, () -> {
			Mob b = body();
			if (b != null && coiled == null && !kneeling()) {
				tail(b);
				// the second sweep spends him
				schedule(MinosAnim.TAIL.at("swept") + 4, () -> open(body(), MinosAnim.TAIL.ticks - MinosAnim.TAIL.at("swept") + 18));
			}
		});
		return cooldown + again;
	}

	/** How long a blow of the Verdict takes before the next can begin. */
	private static int gapAfter(String attack) {
		return switch (attack) {
			case "strike" -> MinosAnim.STRIKE.ticks + 2;
			case "tail" -> MinosAnim.TAIL.ticks * 2 + 6;
			default -> MinosAnim.SENTENCE.at("hit") + 4;
		};
	}

	@Override
	protected boolean holdsBack() {
		// souls waiting to hear their verdict, or the tail going round: he judges before he hunts anyone down
		return super.holdsBack() || tick < judgingUntil || (!toPronounce.isEmpty() && coiled == null);
	}

	@Override
	protected String gapCloser() {
		return coiled != null ? null : act() >= 2 ? "coil" : "sentence";
	}

	@Override
	protected double gapRange() {
		return COIL_REACH - 1;
	}

	@Override
	protected void kneel(Mob body) {
		super.kneel(body);
		MinosEntity minos = minos(body);
		if (coiled != null && level.getEntity(coiled) instanceof LivingEntity victim) {
			letGo(minos, victim, true);
		}
		minos.play(MinosAnim.STAGGER);
	}

	@Override
	protected String finishLine() {
		return "The judge... judged? Strike, then. Pronounce it.";
	}

	@Override
	protected String lastStandTip() {
		return "The Verdict: Minos calls three colours, then strikes them in that order. Block the white, leave the red, jump the purple (his tail goes round twice now).";
	}

	@Override
	protected String lastStandLine() {
		return "Every soul... EVERY soul is weighed! None escapes the tail!";
	}

	@Override
	protected int perform(String attack, Mob body, LivingEntity target) {
		return switch (attack) {
			case "strike" -> strike(body, target);
			case "tail" -> desperate() ? doubleTail(body) : tail(body);
			case "sentence" -> sentence(body, target);
			case "coil" -> coil(body, target);
			case "verdict" -> verdict(body, target);
			case "rend" -> rend(body, target);
			default -> -1;
		};
	}

	// ------------------------------------------------------------------ the attacks

	/** The Claw: white. The one blow a shield can turn, and turning it in time staggers him. */
	private int strike(Mob body, LivingEntity target) {
		MinosEntity minos = minos(body);
		face(body, target);
		lockedUntil = tick + MinosAnim.STRIKE.ticks;
		double angle = Danger.facing(body);
		Vec3 c = body.position();
		int flash = MinosAnim.STRIKE.at("flash");
		int hit = MinosAnim.STRIKE.at("hit");
		minos.play(MinosAnim.STRIKE);
		say("Thy sentence is MINE to give!");
		schedule(flash, () -> {
			minos.warn(BossEntity.Warning.WHITE);
			openParry(hit - flash + 3);
			Danger.cone(level, Danger.Colour.WHITE, c, angle, CLAW_REACH, CLAW_ARC, hit - flash);
		});
		schedule(hit, () -> {
			minos.warn(BossEntity.Warning.NONE);
			level.playSound(null, body.blockPosition(), HellSounds.MINOS_SWIPE.value(), SoundSource.HOSTILE, 2.0f, 0.88f);
			for (LivingEntity e : victims(c, CLAW_REACH + 0.5)) {
				Vec3 d = e.position().subtract(c);
				double off = Math.abs(wrap(Math.atan2(d.z, d.x) - angle));
				if (off <= CLAW_ARC + 0.15 && e.hurtServer(level, level.damageSources().mobAttack(body), CLAW_DAMAGE)) {
					fling(e, c, 1.0, 0.35);
				}
			}
		});
		return MinosAnim.STRIKE.ticks + 30;
	}

	/**
	 * The Sentence, read out like a gavel falling, three slow and even blows and a different answer to each: a claw straight down
	 * (red, step off its line), his tail low round the floor (purple, jump), and both claws closing like a book (white, parry).
	 */
	private int rend(Mob body, LivingEntity target) {
		say("Guilty! Guilty! GUILTY!");
		tip("Three slow blows, three answers: step off the red line, JUMP the purple ring, then block or parry the white one.");
		return flow(body, target, MinosAnim.REND,
				Blow.line(Danger.Colour.RED, 1, COIL_REACH, 1.5, 9.0f, HellSounds.MINOS_LUNGE).throwing(0.7, 0.4),
				Blow.low(2, 1.5, CLAW_REACH + 1.5, TAIL_DAMAGE, HellSounds.MINOS_TAIL_SWEEP),
				Blow.cut(3, CLAW_REACH, 1.05, 10.0f, 0, HellSounds.MINOS_SWIPE).throwing(1.0, 0.35).tiring(24)) + 26;
	}

	/** Tail of Judgement: purple. A full circle along the ground; jump it as it passes. */
	private int tail(Mob body) {
		MinosEntity minos = minos(body);
		lockedUntil = tick + MinosAnim.TAIL.ticks;
		Vec3 c = body.position();
		int sweep = MinosAnim.TAIL.at("sweep");
		int swept = MinosAnim.TAIL.at("swept");
		minos.play(MinosAnim.TAIL);
		minos.warn(BossEntity.Warning.PURPLE);
		say("Stand for judgement!");
		tip("His tail sweeps the ground: JUMP as it reaches you!");
		Danger.ring(level, Danger.Colour.PURPLE, c, TAIL_INNER, TAIL_OUTER, sweep);
		// the tail points straight behind him at a turn of 0, and turns toward his right as the turn grows
		double behind = Danger.facing(body) + Math.PI;
		Set<UUID> passed = new HashSet<>();
		for (int t = sweep; t <= swept; t++) {
			double from = SWEEP_FROM + (SWEEP_TO - SWEEP_FROM) * (t - 1 - sweep) / (double) (swept - sweep);
			double to = SWEEP_FROM + (SWEEP_TO - SWEEP_FROM) * (t - sweep) / (double) (swept - sweep);
			schedule(t, () -> {
				for (LivingEntity e : victims(c, TAIL_OUTER + 0.5)) {
					Vec3 d = e.position().subtract(c);
					double r = Math.sqrt(d.x * d.x + d.z * d.z);
					if (r < TAIL_INNER - 0.5 || passed.contains(e.getUUID())) {
						continue;
					}
					// the turn at which the tail is over this soul
					double turn = Math.toDegrees(wrap(behind - Math.atan2(d.z, d.x)));
					while (turn < SWEEP_FROM) {
						turn += 360;
					}
					if (turn >= from && turn <= to) {
						passed.add(e.getUUID());
						if (e.onGround() && e.hurtServer(level, Danger.unblockable(level, body), TAIL_DAMAGE)) {
							fling(e, c, 1.2, 0.4);
						}
					}
				}
				double a = behind - Math.toRadians(to);
				for (double rr = TAIL_INNER; rr <= TAIL_OUTER; rr += 1.5) {
					double x = c.x + Math.cos(a) * rr;
					double z = c.z + Math.sin(a) * rr;
					BossFx.send(level, ParticleTypes.SWEEP_ATTACK, x, groundY(x, z) + 0.4, z, 1, 0, 0, 0, 0);
				}
			});
		}
		schedule(sweep, () -> level.playSound(null, body.blockPosition(), HellSounds.MINOS_TAIL_SWEEP.value(), SoundSource.HOSTILE, 2.5f, 0.9f));
		schedule(swept + 2, () -> minos.warn(BossEntity.Warning.NONE));
		// the big sweep spends him: a moment to punish (not mid-string, nor before the second sweep of his last stand)
		schedule(swept + 4, () -> {
			if (!chaining() && !desperate() && body() != null) {
				open(body(), MinosAnim.TAIL.ticks - swept + 14);
			}
		});
		return MinosAnim.TAIL.ticks + 25;
	}

	/** Sentence: red. A circle follows the condemned, stops, and the storm falls there. In his fury, on everyone. */
	private int sentence(Mob body, LivingEntity target) {
		MinosEntity minos = minos(body);
		face(body, target);
		minos.play(MinosAnim.SENTENCE);
		int lock = MinosAnim.SENTENCE.at("lock");
		int hit = MinosAnim.SENTENCE.at("hit");
		List<LivingEntity> condemned = enraged ? targets() : List.of(target);
		say(enraged ? "ALL of you! Down, down, DOWN!" : "Circle " + (2 + level.getRandom().nextInt(8)) + "! Down with thee!");
		Map<UUID, Vec3> where = new HashMap<>();
		for (LivingEntity e : condemned) {
			Danger.follow(level, Danger.Colour.RED, e, SENTENCE_RADIUS, lock, hit);
			if (e instanceof ServerPlayer p) {
				Dialogue.status(p, Component.literal("Minos sentenced you: get out of the red circle!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			}
			schedule(lock, () -> where.put(e.getUUID(), e.position()));
		}
		schedule(hit, () -> {
			for (Vec3 at : where.values()) {
				level.playSound(null, at.x, at.y, at.z, HellSounds.MINOS_TAIL_SWEEP.value(), SoundSource.HOSTILE, 3.0f, 0.88f);
				BossFx.send(level, ParticleTypes.CLOUD, at.x, at.y + 1, at.z, 80, 1.2, 2, 1.2, 0.2);
				for (LivingEntity e : victims(at, SENTENCE_RADIUS + 0.3)) {
					if (e.hurtServer(level, Danger.unblockable(level, body), SENTENCE_DAMAGE)) {
						e.push((level.getRandom().nextDouble() - 0.5) * 1.6, 1.2, (level.getRandom().nextDouble() - 0.5) * 1.6);
						Feedback.syncMotion(e);
					}
				}
			}
		});
		return MinosAnim.SENTENCE.ticks + 20;
	}

	/** The Coil: a red line. The tail lunges along it and closes on whoever is still there. */
	private int coil(Mob body, LivingEntity target) {
		MinosEntity minos = minos(body);
		face(body, target);
		lockedUntil = tick + MinosAnim.GRAB.ticks;
		double angle = Danger.facing(body);
		Vec3 c = body.position();
		int lunge = MinosAnim.GRAB.at("lunge");
		int caught = MinosAnim.GRAB.at("catch");
		minos.play(MinosAnim.GRAB);
		say("Around and around... how many circles for thee?");
		Danger.line(level, Danger.Colour.RED, c, angle, COIL_REACH, COIL_WIDTH, caught);
		schedule(lunge, () -> level.playSound(null, body.blockPosition(), HellSounds.MINOS_LUNGE.value(), SoundSource.HOSTILE, 2.0f, 0.88f));
		schedule(caught, () -> {
			LivingEntity victim = null;
			double best = Double.MAX_VALUE;
			for (LivingEntity e : victims(c, COIL_REACH + 1)) {
				Vec3 d = e.position().subtract(c);
				double along = d.x * Math.cos(angle) + d.z * Math.sin(angle);
				double across = Math.abs(-d.x * Math.sin(angle) + d.z * Math.cos(angle));
				if (along > 0 && along <= COIL_REACH && across <= COIL_WIDTH + 0.4 && along < best) {
					best = along;
					victim = e;
				}
			}
			if (victim == null) {
				minos.play(MinosAnim.RELEASE);
				return;
			}
			coiled = victim.getUUID();
			coilTicks = 0;
			coilDamage = 0;
			minos.play(MinosAnim.HOLD);
			tip(victim.getName().getString() + " is in Minos's coils! Hit him hard to make him let go.");
		});
		return MinosAnim.GRAB.ticks + 40;
	}

	// ------------------------------------------------------------------ the judgement (Inferno V)

	/** Who has walked in since the last look: judged at once, and queued to hear it if it's news to them. */
	private void watchArrivals() {
		Set<UUID> here = new HashSet<>();
		for (ServerPlayer p : level.players()) {
			if (p.isSpectator() || !p.isAlive() || !inArena(p)) {
				continue;
			}
			here.add(p.getUUID());
			if (!present.add(p.getUUID())) {
				continue;
			}
			Sins.Judged j = Sins.rejudge(p);
			if (j.changed() || !Hearts.soul(p).cutscenes.contains(SEEN_JUDGEMENT)) {
				toPronounce.put(p.getUUID(), j);
			}
		}
		present.retainAll(here);
	}

	/**
	 * He judges everyone waiting at once: the tail goes round once a turn, as many turns as the deepest sentence, and
	 * each soul hears its verdict on the turn of its circle. Returns how long it takes, or 0 if no one is left to judge.
	 */
	private int judge(Mob body) {
		MinosEntity minos = minos(body);
		List<ServerPlayer> souls = new ArrayList<>();
		Map<UUID, Sins.Judged> verdicts = new HashMap<>(toPronounce);
		for (UUID id : toPronounce.keySet()) {
			if (level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p && p.level() == level && p.isAlive() && inArena(p)) {
				souls.add(p);
			}
		}
		toPronounce.clear();
		if (souls.isEmpty()) {
			return 0;
		}
		int turns = 1;
		for (ServerPlayer p : souls) {
			turns = Math.max(turns, verdicts.get(p.getUUID()).verdict().sin().depth());
		}
		int turn = MinosAnim.JUDGE.ticks;
		int count = MinosAnim.JUDGE.at("count");
		int length = turns * turn;
		face(body, souls.get(0));
		lockedUntil = tick + length + 10;
		judgingUntil = tick + length + 30;
		minos.warn(BossEntity.Warning.NONE);
		shield(minos, length + 10);
		declare(souls.size() == 1 ? "Stand, " + souls.get(0).getGameProfile().name() + ". Confess thyself, and be judged." : "Stand, all of you. Be judged.");
		tip("Minos is judging: his tail wraps round him once for every circle. He can't be hurt until he has spoken.");
		for (int k = 1; k <= turns; k++) {
			int number = k;
			schedule((k - 1) * turn, () -> minos.play(MinosAnim.JUDGE));
			schedule((k - 1) * turn + count, () -> {
				level.playSound(null, minos.blockPosition(), HellSounds.MINOS_JUDGEMENT.value(), SoundSource.HOSTILE, 2.0f, 0.85f + 0.03f * number);
				BossFx.send(level, JUDGEMENT, minos.getX(), minos.getY() + 1.2, minos.getZ(), 30, 2.2, 0.4, 2.2, 0);
				for (ServerPlayer p : audience()) {
					Dialogue.status(p, Component.literal("The tail goes round: " + number).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
				}
				for (ServerPlayer p : souls) {
					Sins.Judged j = verdicts.get(p.getUUID());
					if (j.verdict().sin().depth() != number || p.isRemoved()) {
						continue;
					}
					Hearts.soul(p).cutscenes.add(SEEN_JUDGEMENT);
					Sins.pronounce(p, j, true);
					for (ServerPlayer other : audience()) {
						if (other != p) {
							Dialogue.say(other, kind.title, kind.color, p.getGameProfile().name() + "! " + j.verdict().sin().line);
						}
					}
				}
			});
		}
		return length + 30;
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void everyTick(Mob body) {
		MinosEntity minos = minos(body);
		if (tick % 20 == 0) {
			watchArrivals();
		}
		if (!enraged && pastActTwo(body)) {
			rage(minos);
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
		if (coiled == null) {
			return;
		}
		if (!(level.getEntity(coiled) instanceof LivingEntity victim) || !victim.isAlive() || victim.isSpectator()) {
			letGo(minos, null, false);
			return;
		}
		coilTicks++;
		// held in the hoop of his tail, in front of him and a little to his right
		double facing = Danger.facing(body);
		Vec3 hold = body.position().add(Math.cos(facing) * 3.4 + Math.cos(facing - Math.PI / 2) * 1.2, 1.0,
				Math.sin(facing) * 3.4 + Math.sin(facing - Math.PI / 2) * 1.2);
		victim.setDeltaMovement(hold.subtract(victim.position()).scale(0.35));
		Feedback.syncMotion(victim);
		victim.resetFallDistance();
		if (coilTicks % 10 == 0) {
			victim.hurtServer(level, Danger.unblockable(level, body), 2.0f);
			victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 3));
			BossFx.send(level, JUDGEMENT, victim.getX(), victim.getY() + 1, victim.getZ(), 16, 0.5, 0.6, 0.5, 0);
		}
		if (coilDamage >= COIL_BREAK) {
			letGo(minos, victim, true);
		} else if (coilTicks >= COIL_TICKS) {
			letGo(minos, victim, false);
		}
	}

	private void letGo(MinosEntity minos, @Nullable LivingEntity victim, boolean forced) {
		coiled = null;
		minos.play(MinosAnim.RELEASE);
		if (victim != null) {
			fling(victim, minos.position(), 1.3, 0.5);
			say(forced ? "AAH! Insolent!" : "Go, then. Thy circle awaits.");
		}
	}

	/** At half his health: he rises in fury. */
	private void rage(MinosEntity minos) {
		enraged = true;
		breakChain();
		phaseTwo();
		if (coiled != null && level.getEntity(coiled) instanceof LivingEntity victim) {
			letGo(minos, victim, true);
		}
		minos.warn(BossEntity.Warning.NONE);
		minos.play(MinosAnim.PHASE);
		shield(minos, MinosAnim.PHASE.ticks);
		delayNextAttack(MinosAnim.PHASE.ticks + 10);
		lockedUntil = tick + MinosAnim.PHASE.ticks;
		declare("ENOUGH! I have judged a thousand thousand souls. I will judge you ALL!");
		tip("Minos is furious: he sentences everyone at once now, his claw strikes twice or follows with the tail, and his tail lunges to coil you.");
		schedule(MinosAnim.PHASE.at("roar"), () -> {
			level.playSound(null, minos.blockPosition(), HellSounds.MINOS_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.88f);
			BossFx.send(level, JUDGEMENT, minos.getX(), minos.getY() + 4, minos.getZ(), 120, 2.5, 2.5, 2.5, 0.05);
		});
	}

	/** Blocked in the white flash: he reels, his guard down, open to blows. */
	@Override
	protected void onParried(Mob body, ServerPlayer by) {
		MinosEntity minos = minos(body);
		minos.warn(BossEntity.Warning.NONE);
		minos.play(MinosAnim.STAGGER);
		staggerUntil = tick + MinosAnim.STAGGER.ticks;
		lockedUntil = staggerUntil;
		setBase(body, Attributes.ARMOR, 0.0);
		delayNextAttack(MinosAnim.STAGGER.ticks + 15);
		level.playSound(null, body.blockPosition(), HellSounds.BOSS_FALL.value(), SoundSource.HOSTILE, 1.5f, 0.9f);
		BossFx.send(level, ParticleTypes.CRIT, body.getX(), body.getY() + 4, body.getZ(), 40, 1.0, 1.5, 1.0, 0.4);
		say("Thou... DARE?!");
		Dialogue.status(by, Component.literal("Parried! Minos is staggered: hit him now!").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
	}

	@Override
	protected void onHurt(float amount) {
		if (coiled != null) {
			coilDamage += amount;
		}
	}
}
