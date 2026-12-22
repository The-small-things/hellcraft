package net.thesmallthings.hellcraft.hazard.guardian;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.thesmallthings.hellcraft.blood.HellItems;
import net.thesmallthings.hellcraft.cutscene.Cutscene;
import net.thesmallthings.hellcraft.cutscene.Cutscenes;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.BossAnim;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.entity.boss.MinotaurEntity;
import net.thesmallthings.hellcraft.entity.boss.gen.MinotaurAnim;
import net.thesmallthings.hellcraft.hazard.BossFx;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Minotaur (Inferno XII), the Infamy of Crete, in a clearing of the Wood of Suicides, in the seventh circle. He hunts
 * you round his lair, and every blow speaks the danger language (hazard/Danger):
 * <ul>
 *     <li><b>The Horns</b> (a white wedge): he draws his head back, flashes white, and thrusts. Block it as it comes
 *     and he reels onto one knee, open to blows.</li>
 *     <li><b>The Charge</b> (a red line): he paws the ground and charges along it. Step aside; if he hits rock at the
 *     end of it, he stuns himself.</li>
 *     <li><b>The Stomp</b> (a red circle round him): up on one hoof, then down. Get away from him.</li>
 *     <li><b>The Frenzy</b> (a purple ring round him): he whirls with his fists out. It can't be blocked: jump it, or
 *     keep out of the ring.</li>
 * </ul>
 * The exam (docs/BOSS_DESIGN.md) is the arena and the tool in hand: bait his charge into the rock (or carry Ariadne's
 * Thread, and he loses his way at the end of every charge), then punish the stun. Act I: one blow at a time; keep away
 * and he charges. Roll through a charge as it reaches you and he overshoots and stumbles, open. Act II (two thirds of his
 * health): he bites his own arm in his rage and bellows; he charges twice in a row, and the horns come with the hoof
 * (gore, then stomp). Act III (a third): <b>he can't stop</b>: he charges again and again until the rock, the Thread or a
 * roll stops him, and those are the only openings left.
 */
final class MinotaurFight extends GuardianFight {
	private static final double GORE_REACH = 6.5;
	private static final double GORE_ARC = 0.7;
	private static final float GORE_DAMAGE = 12.0f;
	private static final double CHARGE_REACH = 24.0;
	private static final double CHARGE_WIDTH = 1.8;
	private static final int CHARGE_WARN = 24;
	private static final float CHARGE_DAMAGE = 10.0f;
	private static final double KICK_REACH = 6.5;
	private static final double LEAP_REACH = 14.0;
	private static final double STOMP_RADIUS = 7.0;
	private static final float STOMP_DAMAGE = 9.0f;
	private static final double FRENZY_INNER = 1.5;
	private static final double FRENZY_OUTER = 6.5;
	private static final float FRENZY_DAMAGE = 9.0f;
	/** Act III: charges in a row before he runs out of fury (the rock, the Thread or a roll stops him sooner). */
	private static final int ENDLESS = 4;
	/** Close enough to gore: he stops walking. */
	private static final double CLOSE = 4.5;

	private boolean enraged;
	/** A roll took him past its mark this charge (onDodged). */
	private boolean overshot;
	private int staggerUntil = -1;
	private Vec3 chargeDir;
	private int chargeUntil = -1;
	private final Set<UUID> trampled = new HashSet<>();

	MinotaurFight(GuardianContext ctx) {
		super(ctx);
	}

	@Override
	protected Mob createBody() {
		MinotaurEntity body = HellEntities.MINOTAUR.create(level, EntitySpawnReason.EVENT);
		if (body == null) {
			throw new IllegalStateException("could not create the Minotaur");
		}
		return body;
	}

	private static MinotaurEntity minotaur(Mob body) {
		return (MinotaurEntity) body;
	}

	@Override
	public List<String> attacks() {
		return List.of("gore", "charge", "stomp", "frenzy", "rush", "kick", "leap");
	}

	@Override
	protected String introLine() {
		return "HRRRAAAGH!";
	}

	@Override
	protected String deathLine() {
		return "*The Infamy of Crete crashes down among the dead trees.*";
	}

	@Override
	protected Cutscene introCutscene() {
		return Cutscenes.MINOTAUR_INTRO;
	}

	@Override
	protected int intro(Mob body) {
		LivingEntity first = nearest(body, targets());
		if (first != null) {
			face(body, first);
		}
		minotaur(body).play(MinotaurAnim.INTRO);
		lockedUntil = tick + MinotaurAnim.INTRO.ticks;
		schedule(MinotaurAnim.INTRO.at("roar"), () -> level.playSound(null, body.blockPosition(), HellSounds.MINOTAUR_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.88f));
		return MinotaurAnim.INTRO.ticks;
	}

	// ------------------------------------------------------------------ choosing

	@Override
	protected int nextAttack(Mob body, List<LivingEntity> targets) {
		LivingEntity nearest = nearest(body, targets);
		if (nearest == null) {
			return 20;
		}
		String attack;
		boolean close = nearest.distanceTo(body) <= 9;
		if (!close) {
			// out of reach: he charges at them, or comes down on them
			attack = pick("charge", 2, "leap", nearest.distanceTo(body) <= LEAP_REACH + 2 ? 2 : 0);
		} else if (anyBehind(body, targets, KICK_REACH)) {
			// someone at his back: the hoof
			attack = pick("kick", 5, "frenzy", 2, "stomp", 1);
		} else if (!enraged) {
			attack = pick("gore", 3, "rush", 3, "stomp", 2, "frenzy", 2, "charge", 1, "leap", nearest.distanceTo(body) > 6 ? 2 : 0);
		} else {
			attack = pick("gore", 2, "rush", 4, "stomp", 2, "frenzy", 2, "charge", desperate() ? 4 : 2, "leap", 2);
			if (attack.equals("gore") && level.getRandom().nextBoolean()) {
				// the horns, then the hoof
				chain(MinotaurAnim.GORE.ticks + 2, "stomp");
			}
		}
		int cooldown = perform(attack, body, nearest);
		return enraged ? Math.max(cooldown * 3 / 4, 25) : cooldown;
	}


	@Override
	protected String lastStandTip() {
		return "He can't stop: he charges again and again until the rock, Ariadne's Thread or a roll at the last moment stops him. Those are your openings now.";
	}

	@Override
	protected String gapCloser() {
		return "charge";
	}

	@Override
	protected void onDodged(Mob body, ServerPlayer player) {
		if (chargeUntil >= 0 && !overshot && player.distanceTo(body) < 4.0) {
			// rolled through him as he reached you: he overshoots, and stumbles a few strides on
			overshot = true;
			chargeUntil = Math.min(chargeUntil, tick + 4);
			schedule(5, () -> {
				Mob b = body();
				if (b instanceof MinotaurEntity m && staggerUntil < 0) {
					stagger(m, null);
				}
			});
			Dialogue.status(player, Component.literal("Olé! He overshot you: hit him while he stumbles!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		}
	}

	@Override
	protected void kneel(Mob body) {
		super.kneel(body);
		chargeUntil = -1;
		minotaur(body).play(MinotaurAnim.STAGGER);
	}

	@Override
	protected String finishLine() {
		return "*He sinks to one knee, bellowing, lost in his own wood*";
	}

	@Override
	protected String lastStandLine() {
		return "HRRAAAGH! Theseus is not here to save you!";
	}

	@Override
	protected BossAnim hop() {
		return MinotaurAnim.HOP;
	}

	@Override
	protected int perform(String attack, Mob body, LivingEntity target) {
		return switch (attack) {
			case "gore" -> gore(body, target);
			case "charge" -> charge(body, target, desperate() ? ENDLESS : enraged ? 1 : 0);
			case "stomp" -> stomp(body);
			case "frenzy" -> frenzy(body);
			case "rush" -> rush(body, target);
			case "kick" -> kick(body, target);
			case "leap" -> leap(body, target);
			default -> -1;
		};
	}

	// ------------------------------------------------------------------ the attacks

	/** The Horns: a white wedge. Block the thrust and he reels onto one knee. */
	private int gore(Mob body, LivingEntity target) {
		return flow(body, target, MinotaurAnim.GORE,
				Blow.single(GORE_REACH, GORE_ARC, GORE_DAMAGE, 3.0, 0.6, 0.9, HellSounds.MINOTAUR_GORE)) + 20;
	}

	/**
	 * The Bull's Rush: horns one way and straight back the other (white, quick), then he paws the ground and barges clean
	 * through (red), and as he goes by, a hoof for whoever let him pass (red, behind him). Step aside, then keep off his back.
	 */
	private int rush(Mob body, LivingEntity target) {
		tip("Two quick tosses of the horns, then he barges right through you and kicks out behind: step aside, and stay off his heels.");
		return flow(body, target, MinotaurAnim.RUSH,
				Blow.cut(1, 5.5, 0.95, 6.0f, 3.5, HellSounds.MINOTAUR_GORE).throwing(0.3, 0.2),
				Blow.cut(2, 5.5, 0.95, 6.0f, 1.5, HellSounds.MINOTAUR_SPIN).throwing(0.4, 0.45),
				Blow.pass(Danger.Colour.RED, 3, 3.5, 1.7, GORE_DAMAGE, HellSounds.MINOTAUR_SNORT).throwing(1.1, 0.6),
				Blow.behind(4, KICK_REACH, 0.8, 9.0f, HellSounds.MINOTAUR_STOMP).tiring(28)) + 18;
	}

	/** The Mule's Kick, for whoever stands behind him: a red wedge at his back. */
	private int kick(Mob body, LivingEntity target) {
		tip("Red behind him: he kicks like a mule. Don't stand at his back.");
		return flow(body, target, MinotaurAnim.KICK, Blow.behind(1, KICK_REACH, 0.75, 9.0f, HellSounds.MINOTAUR_STOMP)) + 12;
	}

	/** He springs at someone and comes down with both fists: get out of the red circle. */
	private int leap(Mob body, LivingEntity target) {
		tip("He crouches to spring: get out of the red circle before he lands!");
		return flow(body, target, MinotaurAnim.LEAP, Blow.leap(1, 4.2, 10.0f, LEAP_REACH, HellSounds.MINOTAUR_CRASH)) + 18;
	}

	/** The Charge: a red line, then he charges along it (twice in his fury). */
	private int charge(Mob body, LivingEntity target, int again) {
		MinotaurEntity minotaur = minotaur(body);
		stop(body);
		face(body, target);
		double angle = Danger.facing(body);
		Vec3 c = body.position();
		int go = MinotaurAnim.CHARGE.at("go");
		lockedUntil = tick + go + 24;
		minotaur.play(MinotaurAnim.CHARGE);
		say("HRRR!");
		tip("He paws the ground: a red line. Step aside before he charges!");
		Danger.line(level, Danger.Colour.RED, c, angle, CHARGE_REACH, CHARGE_WIDTH, go);
		schedule(go, () -> {
			level.playSound(null, body.blockPosition(), HellSounds.MINOTAUR_SNORT.value(), SoundSource.HOSTILE, 2.5f, 0.97f);
			chargeDir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
			chargeUntil = tick + 20;
			trampled.clear();
			overshot = false;
		});
		if (again > 0) {
			// in his fury he turns at the end of it and comes again (in his last stand, twice)
			schedule(go + 26, () -> {
				LivingEntity next = nearest(body, targets());
				if (next != null && staggerUntil < 0 && !kneeling()) {
					charge(body, next, again - 1);
				}
			});
		}
		return go + 40 + again * (go + 30);
	}

	/** The Stomp: a red circle round him. Get away from him before his hoof comes down. */
	private int stomp(Mob body) {
		MinotaurEntity minotaur = minotaur(body);
		stop(body);
		Vec3 c = body.position();
		int slam = MinotaurAnim.STOMP.at("slam");
		lockedUntil = tick + MinotaurAnim.STOMP.ticks;
		minotaur.play(MinotaurAnim.STOMP);
		tip("He rears onto one hoof: get out of the red circle!");
		Danger.circle(level, Danger.Colour.RED, c, STOMP_RADIUS, slam);
		schedule(slam, () -> {
			level.playSound(null, body.blockPosition(), HellSounds.MINOTAUR_CRASH.value(), SoundSource.HOSTILE, 2.0f, 0.88f);
			BossFx.send(level, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState()), c.x, c.y + 0.3, c.z, 200,
					STOMP_RADIUS * 0.5, 0.3, STOMP_RADIUS * 0.5, 0.2);
			for (LivingEntity e : victims(c, STOMP_RADIUS + 0.3)) {
				if (e.hurtServer(level, Danger.unblockable(level, body), STOMP_DAMAGE)) {
					fling(e, c, 1.0, 0.7);
				}
			}
		});
		return MinotaurAnim.STOMP.ticks + 20;
	}

	/** The Frenzy: a purple ring. He whirls with his fists out: jump them, or keep out of the ring. */
	private int frenzy(Mob body) {
		MinotaurEntity minotaur = minotaur(body);
		stop(body);
		Vec3 c = body.position();
		int spin = MinotaurAnim.FRENZY.at("spin");
		int spun = MinotaurAnim.FRENZY.at("spun");
		lockedUntil = tick + MinotaurAnim.FRENZY.ticks;
		minotaur.play(MinotaurAnim.FRENZY);
		minotaur.warn(BossEntity.Warning.PURPLE);
		tip("He whirls with his fists out: JUMP as they reach you, or keep out of the purple ring!");
		Danger.ring(level, Danger.Colour.PURPLE, c, FRENZY_INNER, FRENZY_OUTER, spin);
		sweepRound(c, Danger.facing(body), FRENZY_INNER, FRENZY_OUTER, spin, spun, true, e -> {
			if (e.hurtServer(level, Danger.unblockable(level, body), FRENZY_DAMAGE)) {
				fling(e, c, 1.2, 0.4);
			}
		});
		schedule(spin, () -> level.playSound(null, body.blockPosition(), HellSounds.MINOTAUR_SPIN.value(), SoundSource.HOSTILE, 2.5f, 0.88f));
		schedule(spun + 2, () -> minotaur.warn(BossEntity.Warning.NONE));
		return MinotaurAnim.FRENZY.ticks + 20;
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void everyTick(Mob body) {
		MinotaurEntity minotaur = minotaur(body);
		if (!enraged && pastActTwo(body)) {
			rage(minotaur);
		}
		if (staggerUntil >= 0 && tick >= staggerUntil) {
			staggerUntil = -1;
			setBase(body, Attributes.ARMOR, 10.0);
		}
		if (chargeUntil >= 0) {
			charging(minotaur);
		} else if (tick >= lockedUntil && staggerUntil < 0) {
			LivingEntity nearest = nearest(body, targets());
			if (nearest != null) {
				if (!hopClear(body, nearest)) {
					prowl(body, nearest, CLOSE);
				}
			}
		}
	}

	private void charging(MinotaurEntity minotaur) {
		if (tick >= chargeUntil) {
			chargeUntil = -1;
			minotaur.setDeltaMovement(Vec3.ZERO);
			if (threaded()) {
				// Ariadne's Thread: he loses his way and runs himself dizzy, as if he'd hit the wall
				level.playSound(null, minotaur.blockPosition(), HellSounds.MINOTAUR_STOMP.value(), SoundSource.HOSTILE, 2.0f, 0.85f);
				stagger(minotaur, null);
			}
			return;
		}
		minotaur.setDeltaMovement(chargeDir.x * 1.1, minotaur.getDeltaMovement().y, chargeDir.z * 1.1);
		for (LivingEntity e : victims(minotaur.position(), 2.6)) {
			if (trampled.add(e.getUUID()) && e.hurtServer(level, Danger.unblockable(level, minotaur), CHARGE_DAMAGE)) {
				fling(e, minotaur.position(), 1.5, 0.6);
			}
		}
		if (tick % 3 == 0) {
			BossFx.send(level, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState()), minotaur.getX(), minotaur.getY() + 0.2,
					minotaur.getZ(), 20, 1.2, 0.2, 1.2, 0.1);
		}
		// into the rock: he stuns himself
		if (minotaur.horizontalCollision && tick > chargeUntil - 18) {
			chargeUntil = -1;
			minotaur.setDeltaMovement(Vec3.ZERO);
			level.playSound(null, minotaur.blockPosition(), HellSounds.MINOTAUR_STOMP.value(), SoundSource.HOSTILE, 2.0f, 0.85f);
			stagger(minotaur, null);
		}
	}

	/** Whether anyone fighting him carries Ariadne's Thread (from the Labyrinth beside his lair). */
	private boolean threaded() {
		for (ServerPlayer p : audience()) {
			if (inArena(p) && p.getInventory().contains(new net.minecraft.world.item.ItemStack(HellItems.ARIADNES_THREAD))) {
				return true;
			}
		}
		return false;
	}

	/** Beaten: each victor's thread is spent. */
	@Override
	protected void onVictor(ServerPlayer player) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (player.getInventory().getItem(i).is(HellItems.ARIADNES_THREAD)) {
				player.getInventory().removeItem(i, 1);
				Dialogue.status(player, Component.literal("Ariadne's Thread is spent.").withStyle(ChatFormatting.RED));
				return;
			}
		}
	}

	/** At half his health: he bites his own arm in his rage, then bellows. */
	private void rage(MinotaurEntity minotaur) {
		enraged = true;
		breakChain();
		phaseTwo();
		stop(minotaur);
		chargeUntil = -1;
		minotaur.warn(BossEntity.Warning.NONE);
		minotaur.play(MinotaurAnim.PHASE);
		shield(minotaur, MinotaurAnim.PHASE.ticks);
		delayNextAttack(MinotaurAnim.PHASE.ticks + 10);
		lockedUntil = tick + MinotaurAnim.PHASE.ticks;
		declare("*He bit himself, like one whom anger inwardly consumes*");
		tip("The Minotaur is furious: he charges twice in a row now. Lead him into the rock, or roll through him as he reaches you.");
		schedule(MinotaurAnim.PHASE.at("roar"), () -> level.playSound(null, minotaur.blockPosition(), HellSounds.MINOTAUR_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.85f));
	}

	@Override
	protected void onParried(Mob body, ServerPlayer by) {
		stagger(minotaur(body), by);
	}

	/** Blocked, or charged into the rock: he goes down on one knee, shaking his head, open to blows. */
	private void stagger(MinotaurEntity minotaur, ServerPlayer by) {
		stop(minotaur);
		minotaur.warn(BossEntity.Warning.NONE);
		minotaur.play(MinotaurAnim.STAGGER);
		staggerUntil = tick + MinotaurAnim.STAGGER.ticks;
		lockedUntil = staggerUntil;
		setBase(minotaur, Attributes.ARMOR, 0.0);
		setNextAttack(MinotaurAnim.STAGGER.ticks + 15);
		minotaur.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, MinotaurAnim.STAGGER.ticks, 9, false, false));
		BossFx.send(level, ParticleTypes.CRIT, minotaur.getX(), minotaur.getY() + 3, minotaur.getZ(), 40, 1.5, 1.0, 1.5, 0.4);
		breakChain();
		if (by == null) {
			// stunned by the rock or the Thread (a parry opens him in GuardianFight)
			open(minotaur, MinotaurAnim.STAGGER.ticks);
		}
		if (by != null) {
			Dialogue.status(by, Component.literal("Parried! The Minotaur reels: hit him now!").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
		} else {
			tip("He ran into the rock and stunned himself: hit him now!");
		}
	}

	private static void stop(Mob body) {
		body.getNavigation().stop();
	}
}
