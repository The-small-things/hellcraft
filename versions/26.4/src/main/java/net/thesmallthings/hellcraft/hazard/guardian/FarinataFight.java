package net.thesmallthings.hellcraft.hazard.guardian;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.cutscene.Cutscene;
import net.thesmallthings.hellcraft.cutscene.Cutscenes;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.entity.boss.FarinataEntity;
import net.thesmallthings.hellcraft.entity.boss.gen.FarinataAnim;
import net.thesmallthings.hellcraft.hazard.BossFx;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;

import java.util.ArrayList;
import java.util.List;

/**
 * Farinata degli Uberti (Inferno X), the proud Ghibelline, risen in his burning tomb in the middle of the Iron City
 * "as if he held Hell in great disdain". He never leaves his tomb; eight more tombs stand round him, and they fire at
 * his command. In the danger language (hazard/Danger):
 * <ul>
 *     <li><b>Disdain</b> (a white line): his fist comes down on his tomb's rim and fire runs along the ground at you.
 *     Block it and he sinks back into his tomb, open to blows.</li>
 *     <li><b>The Pyres</b> (red circles on the tombs): he points and the tombs round him blast fire, in patterns:
 *     every other one, then the rest; one after another round the ring; or all but one.</li>
 *     <li><b>Exile</b> (a purple ring round him): the air round his tomb blasts outward. It can't be blocked: keep out
 *     of the ring.</li>
 * </ul>
 * The exam (docs/BOSS_DESIGN.md) is memory, then reaction: learn the tombs' patterns, then find the gap he hides in them.
 * Act I: one command at a time, three patterns; an Exile that catches nobody leaves his fire low a moment, open. Act II
 * (two thirds of his health): he rises higher out of the fire and bellows at the city that exiled him; the tombs fire
 * twice for every command, a fourth pattern chases you round the ring, and the pyres can come with Disdain running at you
 * through them. Act III (a third): <b>he sees what will be, not what is</b> (Inferno X: the damned know the future, not
 * the present): his Disdain and his new Prophecy strike where you are going, not where you are. Stop, or turn.
 */
final class FarinataFight extends GuardianFight {
	private static final int TOMBS = 8;
	private static final double RING = 11.0;
	private static final double PYRE_RADIUS = 3.8;
	private static final float PYRE_DAMAGE = 8.0f;
	private static final double DISDAIN_REACH = 20.0;
	private static final double DISDAIN_WIDTH = 1.5;
	private static final float DISDAIN_DAMAGE = 10.0f;
	private static final double EXILE_INNER = 2.5;
	private static final double EXILE_OUTER = 8.5;
	private static final float EXILE_DAMAGE = 8.0f;
	/** Act III's Prophecy: its circles, their warning, and how far back his foresight looks (ticks). */
	private static final double PROPHECY_RADIUS = 2.8;
	private static final int PROPHECY_WARN = 14;
	private static final int TRAIL = 6;

	private int pattern;
	/** Where each soul stood TRAIL ticks ago (for foresee()). */
	private final java.util.Map<java.util.UUID, java.util.ArrayDeque<Vec3>> trail = new java.util.HashMap<>();
	private boolean enraged;
	private int staggerUntil = -1;

	FarinataFight(GuardianContext ctx) {
		super(ctx);
	}

	@Override
	protected Mob createBody() {
		FarinataEntity body = HellEntities.FARINATA.create(level, EntitySpawnReason.EVENT);
		if (body == null) {
			throw new IllegalStateException("could not create Farinata");
		}
		buildTombs();
		return body;
	}

	private static FarinataEntity farinata(Mob body) {
		return (FarinataEntity) body;
	}

	@Override
	public List<String> attacks() {
		return List.of("disdain", "pyres", "exile", "prophecy", "scorn");
	}

	@Override
	protected String introLine() {
		return "Who were thine ancestors?";
	}

	@Override
	protected String deathLine() {
		return "*Farinata sinks back into his fire, as proud as ever.*";
	}

	@Override
	protected Cutscene introCutscene() {
		return Cutscenes.FARINATA_INTRO;
	}

	@Override
	protected int intro(Mob body) {
		LivingEntity first = nearest(body, targets());
		if (first != null) {
			face(body, first);
		}
		farinata(body).play(FarinataAnim.INTRO);
		lockedUntil = tick + FarinataAnim.INTRO.ticks;
		schedule(FarinataAnim.INTRO.at("rise"), () -> {
			level.playSound(null, body.blockPosition(), HellSounds.FARINATA_FLAME.value(), SoundSource.HOSTILE, 2.5f, 0.85f);
			BossFx.send(level, ParticleTypes.FLAME, body.getX(), body.getY() + 1, body.getZ(), 150, 1.2, 1.5, 1.2, 0.05);
		});
		return FarinataAnim.INTRO.ticks;
	}

	// ------------------------------------------------------------------ the tombs

	/** The tomb he stands in and the eight round it (built for the fight, kept after it). */
	private void buildTombs() {
		int y = lair.getY();
		BlockState wall = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState fuel = Blocks.NETHERRACK.defaultBlockState();
		// his own: walls two high round a fire, an opening on no side
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
				BlockPos p = lair.offset(dx, 0, dz);
				level.setBlock(p.below(), edge ? wall : fuel, 3);
				level.setBlock(p, edge ? wall : (dx == 0 && dz == 0 ? Blocks.AIR.defaultBlockState() : Blocks.FIRE.defaultBlockState()), 3);
				level.setBlock(p.above(), edge ? wall : Blocks.AIR.defaultBlockState(), 3);
			}
		}
		for (Vec3 t : tombs()) {
			BlockPos c = BlockPos.containing(t.x, y, t.z);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					boolean edge = Math.abs(dx) == 1 || Math.abs(dz) == 1;
					BlockPos p = c.offset(dx, 0, dz);
					level.setBlock(p.below(), edge ? wall : fuel, 3);
					level.setBlock(p, edge ? wall : Blocks.FIRE.defaultBlockState(), 3);
				}
			}
		}
	}

	private List<Vec3> tombs() {
		List<Vec3> out = new ArrayList<>();
		for (int i = 0; i < TOMBS; i++) {
			double a = i * Math.PI * 2 / TOMBS;
			double x = lair.getX() + 0.5 + Math.cos(a) * RING;
			double z = lair.getZ() + 0.5 + Math.sin(a) * RING;
			out.add(new Vec3(x, lair.getY(), z));
		}
		return out;
	}

	// ------------------------------------------------------------------ choosing

	@Override
	protected int nextAttack(Mob body, List<LivingEntity> targets) {
		LivingEntity nearest = nearest(body, targets);
		double reach = nearest == null ? Double.MAX_VALUE : nearest.distanceTo(body);
		String attack;
		if (!enraged) {
			attack = pick("disdain", 2, "scorn", 3, "pyres", 3, "exile", reach <= EXILE_OUTER + 2 ? 2 : 0);
		} else {
			attack = pick("disdain", 2, "scorn", 3, "pyres", 3, "exile", reach <= EXILE_OUTER + 2 ? 2 : 0, "prophecy", desperate() ? 3 : 0);
			if (attack.equals("pyres") && level.getRandom().nextBoolean()) {
				// the tombs blast, and his disdain runs at you through them
				chain(FarinataAnim.COMMAND.ticks + 8, "disdain");
			}
		}
		int cooldown = perform(attack, body, nearest == null ? targets.get(0) : nearest);
		return enraged ? Math.max(cooldown * 3 / 4, 25) : cooldown;
	}


	@Override
	protected String lastStandTip() {
		return "He sees what will be, not what is: his Disdain and his Prophecy strike where you're GOING. Stop, or change direction, as they come. The tombs blast three rounds now.";
	}

	@Override
	protected String lastStandLine() {
		return "Who were thine ancestors? Burn, all of you, as I burn!";
	}

	@Override
	protected int perform(String attack, Mob body, LivingEntity target) {
		return switch (attack) {
			case "disdain" -> disdain(body, target);
			case "pyres" -> pyres(body);
			case "exile" -> exile(body);
			case "prophecy" -> prophecy(body);
			case "scorn" -> scorn(body, target);
			default -> -1;
		};
	}

	// ------------------------------------------------------------------ the attacks

	/** Disdain: a white line. Block it and he sinks back into his tomb. */
	private int disdain(Mob body, LivingEntity target) {
		FarinataEntity farinata = farinata(body);
		int flash = FarinataAnim.DISDAIN.at("flash");
		int hit = FarinataAnim.DISDAIN.at("hit");
		Vec3 c = body.position();
		double angle;
		if (desperate()) {
			// he sees where you will be when it lands
			Vec3 will = foresee(target, hit);
			angle = Math.atan2(will.z - c.z, will.x - c.x);
			body.setYRot((float) Math.toDegrees(angle) - 90.0f);
			body.setYHeadRot(body.getYRot());
			body.yBodyRot = body.getYRot();
		} else {
			face(body, target);
			angle = Danger.facing(body);
		}
		lockedUntil = tick + FarinataAnim.DISDAIN.ticks;
		farinata.play(FarinataAnim.DISDAIN);
		say(level.getRandom().nextBoolean() ? "Thy people learned not that art well!" : "I scattered thy fathers twice!");
		schedule(flash, () -> {
			farinata.warn(BossEntity.Warning.WHITE);
			openParry(hit - flash + 3);
			Danger.line(level, Danger.Colour.WHITE, c, angle, DISDAIN_REACH, DISDAIN_WIDTH, hit - flash);
		});
		schedule(hit, () -> {
			farinata.warn(BossEntity.Warning.NONE);
			level.playSound(null, body.blockPosition(), HellSounds.FARINATA_FLAME.value(), SoundSource.HOSTILE, 2.5f, 0.9f);
			for (double r = 2; r <= DISDAIN_REACH; r += 1.0) {
				BossFx.send(level, ParticleTypes.FLAME, c.x + Math.cos(angle) * r, c.y + 0.3, c.z + Math.sin(angle) * r, 6, 0.3, 0.2, 0.3, 0.02);
			}
			for (LivingEntity e : inBand(c, angle, DISDAIN_REACH, DISDAIN_WIDTH)) {
				if (e.hurtServer(level, level.damageSources().mobAttack(body), DISDAIN_DAMAGE)) {
					e.igniteForSeconds(4);
				}
			}
		});
		return FarinataAnim.DISDAIN.ticks + 20;
	}

	/** His Scorn: a wave of fire from one hand, from the other, and from both, each at where you stand by then. */
	private int scorn(Mob body, LivingEntity target) {
		say("Who were thy ancestors?");
		tip("Three waves of fire, one after another, each aimed anew: step aside each time, or block them.");
		return flow(body, target, FarinataAnim.SCORN,
				Blow.line(1, DISDAIN_REACH, DISDAIN_WIDTH, 6.0f, HellSounds.FARINATA_FLAME),
				Blow.line(2, DISDAIN_REACH, DISDAIN_WIDTH, 6.0f, HellSounds.FARINATA_FLAME),
				Blow.line(3, DISDAIN_REACH, DISDAIN_WIDTH * 1.6, DISDAIN_DAMAGE, HellSounds.FARINATA_FLAME)) + 20;
	}

	@Override
	protected void onBlow(Blow blow, Vec3 at, double angle) {
		for (double r = 2; r <= DISDAIN_REACH; r += 1.0) {
			BossFx.send(level, ParticleTypes.FLAME, at.x + Math.cos(angle) * r, at.y + 0.3, at.z + Math.sin(angle) * r, 6, blow.arc() * 0.25, 0.2,
					blow.arc() * 0.25, 0.02);
		}
	}

	/** The Pyres: he points, and the tombs round him blast in a pattern (twice in his fury). */
	private int pyres(Mob body) {
		FarinataEntity farinata = farinata(body);
		int fire = FarinataAnim.COMMAND.at("fire");
		lockedUntil = tick + FarinataAnim.COMMAND.ticks;
		farinata.play(FarinataAnim.COMMAND);
		tip("The tombs round him will blast where the red circles are: keep clear of them!");
		List<int[]> waves = pattern(pattern++ % (enraged ? 4 : 3));
		int t = fire;
		for (int round = 0; round < (desperate() ? 3 : enraged ? 2 : 1); round++) {
			for (int[] wave : waves) {
				blast(body, wave, t);
				t += 24;
			}
		}
		return t + 30;
	}

	/** The waves of a pattern: which tombs fire together, wave after wave. */
	private List<int[]> pattern(int which) {
		List<int[]> waves = new ArrayList<>();
		switch (which) {
			case 0 -> {
				// every other one, then the rest
				waves.add(new int[]{0, 2, 4, 6});
				waves.add(new int[]{1, 3, 5, 7});
			}
			case 1 -> {
				// one after another round the ring, two at a time
				int start = level.getRandom().nextInt(TOMBS);
				for (int i = 0; i < TOMBS; i += 2) {
					waves.add(new int[]{(start + i) % TOMBS, (start + i + 1) % TOMBS});
				}
			}
			case 3 -> {
				// act II: the fire chases round the ring, three at a time, the way the nearest soul would run
				int start = level.getRandom().nextInt(TOMBS);
				int dir = level.getRandom().nextBoolean() ? 1 : TOMBS - 1;
				for (int i = 0; i < TOMBS; i++) {
					int k = (start + i * dir) % TOMBS;
					waves.add(new int[]{k, (k + dir) % TOMBS, (k + 2 * dir) % TOMBS});
				}
			}
			default -> {
				// all but one: find the gap
				int gap = level.getRandom().nextInt(TOMBS);
				int[] all = new int[TOMBS - 1];
				for (int i = 0, k = 0; i < TOMBS; i++) {
					if (i != gap) {
						all[k++] = i;
					}
				}
				waves.add(all);
			}
		}
		return waves;
	}

	/** These tombs warn (red circles), then blast `at` ticks from now. */
	private void blast(Mob body, int[] which, int at) {
		List<Vec3> all = tombs();
		int warn = 18;
		schedule(at - warn, () -> {
			for (int i : which) {
				Danger.circle(level, Danger.Colour.RED, all.get(i), PYRE_RADIUS, warn);
			}
		});
		schedule(at, () -> {
			for (int i : which) {
				Vec3 c = all.get(i);
				level.playSound(null, BlockPos.containing(c), HellSounds.FARINATA_FLAME.value(), SoundSource.HOSTILE, 1.5f, 0.88f);
				for (int k = 0; k < 30; k++) {
					double ox = (level.getRandom().nextDouble() - 0.5) * 2;
					double oz = (level.getRandom().nextDouble() - 0.5) * 2;
					level.sendParticles(ParticleTypes.FLAME, true, false, c.x + ox, c.y + 0.5, c.z + oz, 0, ox * 0.05, 0.6 + level.getRandom().nextDouble() * 0.4,
							oz * 0.05, 1.0);
				}
				for (LivingEntity e : victims(c, PYRE_RADIUS + 0.3)) {
					if (e.hurtServer(level, Danger.unblockable(level, body), PYRE_DAMAGE)) {
						e.igniteForSeconds(4);
					}
				}
			}
		});
	}

	/** Exile: a purple ring. The air round his tomb blasts outward: keep out of the ring. */
	private int exile(Mob body) {
		FarinataEntity farinata = farinata(body);
		Vec3 c = body.position();
		int blast = FarinataAnim.EXILE.at("blast");
		lockedUntil = tick + FarinataAnim.EXILE.ticks;
		farinata.play(FarinataAnim.EXILE);
		farinata.warn(BossEntity.Warning.PURPLE);
		say("Exile! As they exiled me!");
		tip("The air round his tomb will blast outward: get out of the purple ring!");
		Danger.ring(level, Danger.Colour.PURPLE, c, EXILE_INNER, EXILE_OUTER, blast);
		schedule(blast, () -> {
			farinata.warn(BossEntity.Warning.NONE);
			level.playSound(null, body.blockPosition(), HellSounds.BOSS_BOOM.value(), SoundSource.HOSTILE, 2.5f, 0.9f);
			BossFx.send(level, ParticleTypes.EXPLOSION, c.x, c.y + 1, c.z, 6, 3, 0.5, 3, 0);
			boolean struck = false;
			for (LivingEntity e : inRing(c, EXILE_INNER, EXILE_OUTER)) {
				struck = true;
				if (e.hurtServer(level, Danger.unblockable(level, body), EXILE_DAMAGE)) {
					fling(e, c, 1.6, 0.6);
				}
			}
			if (!struck && !chaining()) {
				// the blast spent his fire: a moment low in his tomb
				farinata.play(FarinataAnim.STAGGER);
				lockedUntil = tick + FarinataAnim.STAGGER.ticks;
				delayNextAttack(FarinataAnim.STAGGER.ticks);
				open(body, FarinataAnim.STAGGER.ticks - 8);
			}
		});
		return FarinataAnim.EXILE.ticks + 25;
	}

	/**
	 * Act III, Prophecy: red circles where each soul will be when they fall, not where it is. Stop, or turn: running on in
	 * a straight line runs into it.
	 */
	private int prophecy(Mob body) {
		FarinataEntity farinata = farinata(body);
		int fire = FarinataAnim.COMMAND.at("fire") + PROPHECY_WARN;
		lockedUntil = tick + FarinataAnim.COMMAND.ticks;
		farinata.play(FarinataAnim.COMMAND);
		say("I see thee... where thou wilt be. Not where thou art.");
		tip("Prophecy: Farinata sees where you're going, not where you are. The red circles land ahead of you: stop or turn.");
		List<Vec3> marks = new ArrayList<>();
		for (LivingEntity t : targets()) {
			marks.add(foresee(t, fire));
		}
		for (Vec3 m : marks) {
			Danger.circle(level, Danger.Colour.RED, m, PROPHECY_RADIUS, fire);
		}
		schedule(fire, () -> {
			for (Vec3 m : marks) {
				level.playSound(null, BlockPos.containing(m), HellSounds.FARINATA_FLAME.value(), SoundSource.HOSTILE, 2.0f, 0.8f);
				BossFx.send(level, ParticleTypes.FLAME, m.x, m.y + 0.5, m.z, 50, 1.2, 1.0, 1.2, 0.08);
				for (LivingEntity e : victims(m, PROPHECY_RADIUS + 0.3)) {
					if (e.hurtServer(level, Danger.unblockable(level, body), PYRE_DAMAGE)) {
						e.igniteForSeconds(4);
					}
				}
			}
		});
		return fire + 25;
	}

	/** Where this soul will be in this many ticks, if it goes on as it is going (from where it was a few ticks ago). */
	private Vec3 foresee(LivingEntity e, int ticks) {
		java.util.ArrayDeque<Vec3> seen = trail.get(e.getUUID());
		Vec3 per = seen == null || seen.size() < 2 ? Vec3.ZERO : e.position().subtract(seen.peekFirst()).scale(1.0 / (seen.size() - 1));
		Vec3 will = e.position().add(per.x * ticks, 0, per.z * ticks);
		// never past the lair's edge
		double dx = will.x - (lair.getX() + 0.5);
		double dz = will.z - (lair.getZ() + 0.5);
		double r = Math.hypot(dx, dz);
		if (r > ARENA - 2) {
			will = new Vec3(lair.getX() + 0.5 + dx / r * (ARENA - 2), will.y, lair.getZ() + 0.5 + dz / r * (ARENA - 2));
		}
		return new Vec3(will.x, groundY(will.x, will.z), will.z);
	}

	@Override
	protected String gapCloser() {
		return "disdain";
	}

	@Override
	protected double gapRange() {
		return RING + 3;
	}

	@Override
	protected void kneel(Mob body) {
		super.kneel(body);
		farinata(body).play(FarinataAnim.STAGGER);
	}

	@Override
	protected String finishLine() {
		return "Strike, then. I will not bow my head to thee.";
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void everyTick(Mob body) {
		FarinataEntity farinata = farinata(body);
		if (!enraged && pastActTwo(body)) {
			rage(farinata);
		}
		// where each soul has been these last few ticks (his prophecy reads where it is going)
		for (LivingEntity e : targets()) {
			java.util.ArrayDeque<Vec3> seen = trail.computeIfAbsent(e.getUUID(), id -> new java.util.ArrayDeque<>());
			seen.addLast(e.position());
			while (seen.size() > TRAIL + 1) {
				seen.removeFirst();
			}
		}
		if (staggerUntil >= 0 && tick >= staggerUntil) {
			staggerUntil = -1;
			setBase(body, Attributes.ARMOR, 12.0);
		}
		if (tick >= lockedUntil && staggerUntil < 0) {
			LivingEntity nearest = nearest(body, targets());
			if (nearest != null) {
				turnToward(body, nearest, 3.0f);
			}
		}
		// his tomb's fire flickers round him
		if (tick % 4 == 0) {
			BossFx.send(level, ParticleTypes.FLAME, body.getX(), body.getY() + 0.3, body.getZ(), 4, 1.0, 0.2, 1.0, 0.01);
		}
	}

	private void rage(FarinataEntity farinata) {
		enraged = true;
		breakChain();
		phaseTwo();
		farinata.warn(BossEntity.Warning.NONE);
		farinata.play(FarinataAnim.PHASE);
		shield(farinata, FarinataAnim.PHASE.ticks);
		delayNextAttack(FarinataAnim.PHASE.ticks + 10);
		lockedUntil = tick + FarinataAnim.PHASE.ticks;
		declare("Florence! Thou shalt not have me twice!");
		tip("Farinata is furious: the tombs fire twice for every command now, and the fire can chase you round the ring.");
		schedule(FarinataAnim.PHASE.at("roar"), () -> level.playSound(null, farinata.blockPosition(), HellSounds.FARINATA_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.85f));
	}

	@Override
	protected void onParried(Mob body, ServerPlayer by) {
		FarinataEntity farinata = farinata(body);
		farinata.warn(BossEntity.Warning.NONE);
		farinata.play(FarinataAnim.STAGGER);
		staggerUntil = tick + FarinataAnim.STAGGER.ticks;
		lockedUntil = staggerUntil;
		setBase(body, Attributes.ARMOR, 0.0);
		delayNextAttack(FarinataAnim.STAGGER.ticks + 15);
		level.playSound(null, body.blockPosition(), HellSounds.BOSS_FALL.value(), SoundSource.HOSTILE, 1.5f, 0.88f);
		BossFx.send(level, ParticleTypes.CRIT, body.getX(), body.getY() + 2, body.getZ(), 40, 1.0, 1.0, 1.0, 0.4);
		say("Hm. Thou art not without breeding.");
		Dialogue.status(by, Component.literal("Parried! Farinata sinks into his tomb: hit him now!").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
	}
}
