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
import net.thesmallthings.hellcraft.cutscene.Cutscene;
import net.thesmallthings.hellcraft.cutscene.Cutscenes;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.BossAnim;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.entity.boss.PlutusEntity;
import net.thesmallthings.hellcraft.entity.boss.RollingCoin;
import net.thesmallthings.hellcraft.entity.boss.gen.PlutusAnim;
import net.thesmallthings.hellcraft.hazard.BossFx;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.hazard.Hoarders;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Plutus (Inferno VII), the great enemy, swollen with the gold of the fourth circle, who shrieks "Pape Satàn, pape
 * Satàn aleppe!" He waddles after his prey, and every blow speaks the danger language (hazard/Danger):
 * <ul>
 *     <li><b>The Fist</b> (white): raised high, it flashes white, and the ground before him shows where it will fall.
 *     Block it with a shield as it lands and he reels, his guard down, for two seconds.</li>
 *     <li><b>Weight of Gold</b> (red circles): he flings gold into the air and it comes down on the circles, harder on
 *     whoever carries more gold (Hoarders.weight). Leave your gold behind before you face him.</li>
 *     <li><b>The Lunge</b> (a red line): he hurls his bulk along it. Step aside.</li>
 *     <li><b>Pape Satàn</b> (a purple ring): a shriek that can't be blocked; it scatters and sickens. Keep away.</li>
 * </ul>
 * The exam (docs/BOSS_DESIGN.md) is greed, the player's: when to commit to a heavy blow. Act I: one blow at a time; his
 * Lunge carries him across the lair (and answers anyone keeping away), and leaves him stuck where he lands, open. Act II
 * (two thirds of his health): he beats his belly and the Mint opens (great coins roll along red lines), and his hide
 * turns to <b>gold</b>: light blows glance off it, and three heavy blows (or a finisher, or a Blood Art) crack it, which
 * leaves him open and bare for a while. His fist strikes in strings, the last a lunge. Act III (a third): <b>the
 * Scramble</b>: he flings his hoard across the lair and waddles after it; every pile he scoops up heals him and gilds
 * him again. Stand on the piles first to scatter them.
 */
final class PlutusFight extends GuardianFight {
	private static final DustParticleOptions GOLD = new DustParticleOptions(0xE8B923, 1.6f);
	private static final double FIST_REACH = 7.0;
	private static final double FIST_ARC = Math.toRadians(35);
	private static final float FIST_DAMAGE = 10.0f;
	private static final double RAIN_RADIUS = 2.5;
	private static final float RAIN_DAMAGE = 5.0f;
	private static final double LUNGE_REACH = 14.0;
	private static final double LUNGE_WIDTH = 2.0;
	private static final float LUNGE_DAMAGE = 9.0f;
	private static final double PAPE_RADIUS = 9.0;
	private static final float PAPE_DAMAGE = 4.0f;
	/** The great coins: how far from the lair's heart their lines start, and how long they roll. */
	private static final double COIN_FROM = 22.0;
	private static final int COIN_WARN = 30;
	private static final int COIN_TICKS = 75;
	private static final double CLOSE = 5.0;
	private static final double BACKHAND_REACH = 6.5;
	/** The gilded hide: what a light blow does through it, heavy blows to crack it, how long it stays bare. */
	private static final float GLANCE = 0.4f;
	private static final int CRACKS = 3;
	private static final int GILD_AGAIN = 360;
	/** The Scramble: how many piles he flings, how near counts as on one, and what a pile heals him. */
	private static final int PILES = 5;
	private static final double PILE_REACH = 1.6;
	private static final float PILE_HEAL = 0.03f;

	private boolean enraged;
	/** Act II's gilded hide: on until three heavy blows crack it (it comes back GILD_AGAIN ticks later). */
	private boolean gilded;
	private int cracks;
	private int regildAt = -1;
	private int glanceTold = -1000;
	/** Act III's scattered hoard: piles of gold he waddles to scoop up (and souls scatter by standing on them). */
	private final List<Vec3> piles = new ArrayList<>();
	private int nextScatter;
	private int staggerUntil = -1;

	PlutusFight(GuardianContext ctx) {
		super(ctx);
	}

	@Override
	protected Mob createBody() {
		PlutusEntity body = HellEntities.PLUTUS.create(level, EntitySpawnReason.EVENT);
		if (body == null) {
			throw new IllegalStateException("could not create Plutus");
		}
		return body;
	}

	private static PlutusEntity plutus(Mob body) {
		return (PlutusEntity) body;
	}

	@Override
	public List<String> attacks() {
		return List.of("fist", "gold", "lunge", "pape", "coins", "pummel", "backhand");
	}

	@Override
	protected String introLine() {
		return "Pape Satàn, pape Satàn aleppe!";
	}

	@Override
	protected String deathLine() {
		return "*As sails swollen by the wind fall in a heap when the mast breaks, so the cruel beast falls to earth.*";
	}

	@Override
	protected Cutscene introCutscene() {
		return Cutscenes.PLUTUS_INTRO;
	}

	@Override
	protected int intro(Mob body) {
		LivingEntity first = nearest(body, targets());
		if (first != null) {
			face(body, first);
		}
		plutus(body).play(PlutusAnim.INTRO);
		lockedUntil = tick + PlutusAnim.INTRO.ticks;
		schedule(PlutusAnim.INTRO.at("rise"), () -> level.playSound(null, body.blockPosition(), HellSounds.PLUTUS_COINS.value(), SoundSource.HOSTILE, 3.0f, 0.85f));
		schedule(PlutusAnim.INTRO.at("roar"), () -> level.playSound(null, body.blockPosition(), HellSounds.PLUTUS_ROAR.value(), SoundSource.HOSTILE, 3.0f, 0.85f));
		return PlutusAnim.INTRO.ticks;
	}

	// ------------------------------------------------------------------ choosing

	@Override
	protected int nextAttack(Mob body, List<LivingEntity> targets) {
		LivingEntity nearest = nearest(body, targets);
		double reach = nearest == null ? Double.MAX_VALUE : nearest.distanceTo(body);
		boolean close = reach <= FIST_REACH + 1.5;
		String attack;
		if (anyBehind(body, targets, BACKHAND_REACH)) {
			attack = pick("backhand", 5, "pape", 1);
		} else if (!enraged) {
			attack = pick("fist", close ? 2 : 0, "pummel", close ? 3 : 0, "gold", 2, "lunge", reach < LUNGE_REACH ? 2 : 0, "pape", close ? 1 : 0);
		} else {
			attack = pick("fist", close ? 2 : 0, "pummel", close ? 4 : 0, "coins", 2, "gold", 2, "lunge", reach < LUNGE_REACH ? 1 : 0, "pape", close ? 2 : 0);
			if (attack.equals("fist")) {
				// a string: the fist, again, then he hurls himself after you (the dangerous one)
				chain(PlutusAnim.FIST.ticks + 2, "fist");
				chain(PlutusAnim.FIST.ticks + 4, "lunge");
			}
		}
		int cooldown = perform(attack, body, nearest == null ? targets.get(0) : nearest);
		return enraged ? Math.max(cooldown * 7 / 10, 25) : cooldown;
	}


	@Override
	protected String lastStandTip() {
		return "The Scramble: Plutus flings his hoard across the lair and waddles after it. Every pile he scoops up heals him and gilds him again: stand on the piles first to scatter them.";
	}

	// ------------------------------------------------------------------ the gilded hide (act II) and the Scramble (act III)

	/** His hide turns to gold: light blows glance off until three heavy blows crack it. */
	private void gild(PlutusEntity plutus) {
		gilded = true;
		cracks = 0;
		regildAt = -1;
		level.playSound(null, plutus.blockPosition(), HellSounds.PLUTUS_COINS.value(), SoundSource.HOSTILE, 2.5f, 0.7f);
		BossFx.send(level, GOLD, plutus.getX(), plutus.getY() + 2, plutus.getZ(), 120, 1.5, 2, 1.5, 0.1);
		tip("Plutus's hide has turned to gold: light blows glance off it. Crack it with three heavy blows (hold attack), a finisher or a Blood Art.");
	}

	@Override
	protected float taken(ServerPlayer player, boolean heavy, float amount) {
		if (!gilded) {
			return amount;
		}
		Mob body = body();
		if (!heavy) {
			if (tick - glanceTold > 100) {
				glanceTold = tick;
				Dialogue.status(player, Component.literal("It glances off his gold: crack it with heavy blows (hold attack).").withStyle(ChatFormatting.GOLD));
			}
			if (body != null) {
				BossFx.send(level, ParticleTypes.WAX_OFF, body.getX(), body.getY() + body.getBbHeight() * 0.6, body.getZ(), 6, 0.6, 0.6, 0.6, 0.2);
			}
			return amount * GLANCE;
		}
		if (++cracks >= CRACKS && body != null) {
			gilded = false;
			regildAt = tick + GILD_AGAIN;
			level.playSound(null, body.blockPosition(), HellSounds.BOSS_BOOM.value(), SoundSource.HOSTILE, 2.0f, 1.3f);
			BossFx.send(level, GOLD, body.getX(), body.getY() + 2, body.getZ(), 160, 2, 2, 2, 0.4);
			say("My gold! My beautiful GOLD!");
			breakChain();
			stop(body);
			plutus(body).play(PlutusAnim.STAGGER);
			staggerUntil = tick + PlutusAnim.STAGGER.ticks;
			lockedUntil = staggerUntil;
			delayNextAttack(PlutusAnim.STAGGER.ticks + 20);
			open(body, PlutusAnim.STAGGER.ticks + 30);
			Dialogue.status(player, Component.literal("You cracked his gold! He's bare: hit him now.").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		} else if (body != null) {
			level.playSound(null, body.blockPosition(), HellSounds.PLUTUS_SLAM.value(), SoundSource.HOSTILE, 1.5f, 1.4f);
			Dialogue.status(player, Component.literal("His gold cracks (" + cracks + "/" + CRACKS + ")").withStyle(ChatFormatting.GOLD));
		}
		return amount;
	}

	/** Act III: flings his hoard across the lair, then goes after it; souls on a pile scatter it first. */
	private void scramble(PlutusEntity plutus) {
		if (piles.isEmpty() && tick >= nextScatter) {
			nextScatter = tick + 400;
			plutus.play(PlutusAnim.GOLD);
			level.playSound(null, plutus.blockPosition(), HellSounds.PLUTUS_COINS.value(), SoundSource.HOSTILE, 3.0f, 0.8f);
			say("My hoard! MY HOARD! Nobody touches it!");
			for (int i = 0; i < PILES; i++) {
				double a = level.getRandom().nextDouble() * Math.PI * 2;
				double r = 6 + level.getRandom().nextDouble() * (ARENA - 10);
				double x = lair.getX() + 0.5 + Math.cos(a) * r;
				double z = lair.getZ() + 0.5 + Math.sin(a) * r;
				piles.add(new Vec3(x, groundY(x, z), z));
			}
			return;
		}
		if (tick % 6 == 0) {
			for (Vec3 p : piles) {
				BossFx.send(level, GOLD, p.x, p.y + 0.4, p.z, 8, 0.5, 0.3, 0.5, 0);
				BossFx.send(level, ParticleTypes.WAX_ON, p.x, p.y + 0.8, p.z, 2, 0.3, 0.3, 0.3, 0);
			}
		}
		java.util.Iterator<Vec3> it = piles.iterator();
		while (it.hasNext()) {
			Vec3 p = it.next();
			ServerPlayer on = null;
			for (LivingEntity e : targets()) {
				if (e instanceof ServerPlayer sp && Math.hypot(e.getX() - p.x, e.getZ() - p.z) < PILE_REACH) {
					on = sp;
				}
			}
			if (on != null) {
				it.remove();
				level.playSound(null, p.x, p.y, p.z, HellSounds.PLUTUS_COINS.value(), SoundSource.HOSTILE, 1.5f, 1.4f);
				BossFx.send(level, GOLD, p.x, p.y + 0.5, p.z, 40, 1.0, 0.5, 1.0, 0.2);
				Dialogue.status(on, Component.literal("You scattered a pile of his gold (" + piles.size() + " left).").withStyle(ChatFormatting.GOLD));
				continue;
			}
			if (Math.hypot(plutus.getX() - p.x, plutus.getZ() - p.z) < PILE_REACH + 1.2) {
				it.remove();
				plutus.heal(plutus.getMaxHealth() * PILE_HEAL);
				level.playSound(null, p.x, p.y, p.z, HellSounds.PLUTUS_COINS.value(), SoundSource.HOSTILE, 2.0f, 0.7f);
				BossFx.send(level, ParticleTypes.HEART, plutus.getX(), plutus.getY() + plutus.getBbHeight(), plutus.getZ(), 4, 1, 0.5, 1, 0);
				say("Mine again... MINE!");
				if (!gilded) {
					gild(plutus);
				}
			}
		}
		if (!piles.isEmpty() && tick >= lockedUntil && staggerUntil < 0) {
			// he waddles to the nearest pile, not to you
			Vec3 best = piles.get(0);
			for (Vec3 p : piles) {
				if (p.distanceToSqr(plutus.position()) < best.distanceToSqr(plutus.position())) {
					best = p;
				}
			}
			plutus.getNavigation().moveTo(best.x, best.y, best.z, 1.15);
		}
	}

	@Override
	protected String gapCloser() {
		return "lunge";
	}

	@Override
	protected double gapRange() {
		return LUNGE_REACH - 2;
	}

	@Override
	protected void kneel(Mob body) {
		super.kneel(body);
		piles.clear();
		plutus(body).play(PlutusAnim.STAGGER);
	}

	@Override
	protected String finishLine() {
		return "No... no, it's mine... it's all mine...";
	}

	@Override
	protected String lastStandLine() {
		return "MINE! All of it is MINE! Pape Satan, pape Satan aleppe!";
	}

	@Override
	protected BossAnim hop() {
		return PlutusAnim.HOP;
	}

	@Override
	protected int perform(String attack, Mob body, LivingEntity target) {
		return switch (attack) {
			case "fist" -> fist(body, target);
			case "gold" -> gold(body);
			case "lunge" -> lunge(body, target);
			case "pape" -> pape(body);
			case "coins" -> coins(body);
			case "pummel" -> pummel(body, target);
			case "backhand" -> backhand(body, target);
			default -> -1;
		};
	}

	// ------------------------------------------------------------------ the attacks

	/** The Fist: white. Block it as it lands and he reels. */
	private int fist(Mob body, LivingEntity target) {
		say("MINE!");
		return flow(body, target, PlutusAnim.FIST,
				Blow.single(FIST_REACH, FIST_ARC, FIST_DAMAGE, 2.5, 1.1, 0.4, HellSounds.PLUTUS_SLAM)) + 25;
	}

	/**
	 * Counting his Coin: fist after fist on the ground, coming forward and quicker every time, then all his weight on both.
	 * Keep backing off ahead of the beat (or roll round behind him), and hit him when he has worn himself out.
	 */
	private int pummel(Mob body, LivingEntity target) {
		say("One! Two! Three! Four! MINE!");
		tip("His fists drum faster and faster, coming at you: keep ahead of the red circles, then strike while he puffs.");
		return flow(body, target, PlutusAnim.PUMMEL,
				Blow.slam(1, 2.3, 4.0, 7.0f, 2.2, HellSounds.PLUTUS_SLAM),
				Blow.slam(2, 2.3, 4.0, 7.0f, 2.2, HellSounds.PLUTUS_SLAM),
				Blow.slam(3, 2.3, 4.0, 7.0f, 2.2, HellSounds.PLUTUS_SLAM),
				Blow.slam(4, 2.3, 4.0, 7.0f, 2.2, HellSounds.PLUTUS_SLAM),
				Blow.slam(5, 4.4, 4.2, 12.0f, 2.5, HellSounds.BOSS_BOOM).tiring(40)) + 14;
	}

	/** Whoever is at his back gets the back of his hand. */
	private int backhand(Mob body, LivingEntity target) {
		tip("Red behind him: he swings round at whoever stands at his back.");
		return flow(body, target, PlutusAnim.BACKHAND, Blow.behind(1, BACKHAND_REACH, 0.95, 8.0f, HellSounds.PLUTUS_SLAM)) + 14;
	}

	@Override
	protected void onBlow(Blow blow, Vec3 at, double angle) {
		Vec3 front = blow.shape() == Reach.SLAM ? at : at.add(Math.cos(angle) * 4, 0, Math.sin(angle) * 4);
		BossFx.send(level, GOLD, front.x, front.y + 0.4, front.z, 24, 1.2, 0.3, 1.2, 0.05);
	}

	/** Weight of Gold: red circles. Gold falls on them, harder on whoever carries more. */
	private int gold(Mob body) {
		PlutusEntity plutus = plutus(body);
		stop(body);
		lockedUntil = tick + PlutusAnim.GOLD.ticks;
		plutus.play(PlutusAnim.GOLD);
		say("All of it, MINE! Every last coin!");
		tip("Gold falls on the red circles: get out of them. It hits harder the more gold you carry.");
		int rain = PlutusAnim.GOLD.at("rain");
		List<Vec3> marks = new ArrayList<>();
		for (LivingEntity t : targets()) {
			marks.add(t.position());
			for (int k = 0; k < (desperate() ? 4 : enraged ? 2 : 1); k++) {
				double x = t.getX() + (level.getRandom().nextDouble() - 0.5) * 9;
				double z = t.getZ() + (level.getRandom().nextDouble() - 0.5) * 9;
				marks.add(new Vec3(x, groundY(x, z), z));
			}
		}
		for (Vec3 m : marks) {
			Danger.circle(level, Danger.Colour.RED, m, RAIN_RADIUS, rain);
		}
		schedule(PlutusAnim.GOLD.at("throw"), () -> {
			level.playSound(null, body.blockPosition(), HellSounds.PLUTUS_COINS.value(), SoundSource.HOSTILE, 2.5f, 0.88f);
			BossFx.send(level, GOLD, body.getX(), body.getY() + 8, body.getZ(), 80, 2, 2, 2, 0.1);
		});
		for (int t = rain - 10; t < rain; t += 3) {
			schedule(t, () -> {
				for (Vec3 m : marks) {
					BossFx.send(level, GOLD, m.x, m.y + 6, m.z, 6, 0.8, 0.8, 0.8, 0);
				}
			});
		}
		schedule(rain, () -> {
			level.playSound(null, body.blockPosition(), HellSounds.PLUTUS_SLAM.value(), SoundSource.HOSTILE, 1.5f, 1.1f);
			for (Vec3 m : marks) {
				BossFx.send(level, ParticleTypes.CRIT, m.x, m.y + 0.5, m.z, 20, 1, 0.3, 1, 0.2);
				for (LivingEntity e : victims(m, RAIN_RADIUS + 0.3)) {
					int weight = Hoarders.weight(e);
					if (e.hurtServer(level, Danger.unblockable(level, body), RAIN_DAMAGE + Math.min(8, weight / 12))) {
						e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, Math.min(4, 1 + weight / 32)));
						if (weight >= 12 && e instanceof ServerPlayer p) {
							Dialogue.status(p, Component.literal("The gold you carry made that hurt more!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
						}
					}
				}
			}
		});
		return PlutusAnim.GOLD.ticks + 20;
	}

	/** The Lunge: a red line, then he hurls himself along it. */
	private int lunge(Mob body, LivingEntity target) {
		PlutusEntity plutus = plutus(body);
		stop(body);
		face(body, target);
		double angle = Danger.facing(body);
		Vec3 from = body.position();
		Vec3 line = new Vec3(Math.cos(angle), 0, Math.sin(angle));
		int leap = PlutusAnim.LUNGE.at("leap");
		int land = PlutusAnim.LUNGE.at("land");
		lockedUntil = tick + PlutusAnim.LUNGE.ticks;
		plutus.play(PlutusAnim.LUNGE);
		say("Hoarders! Wasters! I'll have it back!");
		tip("A red line: he's about to hurl himself along it. Step aside!");
		Danger.line(level, Danger.Colour.RED, from, angle, LUNGE_REACH, LUNGE_WIDTH, leap);
		Set<UUID> hit = new HashSet<>();
		int steps = land - leap;
		schedule(leap, () -> {
			if (body() != null && staggerUntil < 0) {
				Vec3 end = from.add(line.scale(LUNGE_REACH));
				footwork.glide(body, now(), now() + steps + 1, new Vec3(end.x, groundY(end.x, end.z), end.z), 0);
			}
		});
		for (int step = 0; step <= steps; step++) {
			int s = step;
			schedule(leap + step, () -> {
				Mob b = body();
				if (b == null) {
					return;
				}
				Vec3 p = from.add(line.scale(LUNGE_REACH * (s + 1) / (steps + 1)));
				BossFx.send(level, GOLD, p.x, p.y + 0.5, p.z, 8, 0.6, 0.3, 0.6, 0.02);
				for (LivingEntity e : victims(p, 2.8)) {
					if (hit.add(e.getUUID()) && e.hurtServer(level, Danger.unblockable(level, b), LUNGE_DAMAGE)) {
						fling(e, p, 1.4, 0.5);
					}
				}
			});
		}
		schedule(land, () -> {
			level.playSound(null, body.blockPosition(), HellSounds.BOSS_BOOM.value(), SoundSource.HOSTILE, 1.5f, 0.93f);
			// all that bulk takes a moment to heave up again: punish it (not in the middle of a string)
			if (hit.isEmpty() && !chaining() && body() != null) {
				open(body(), PlutusAnim.LUNGE.ticks - land + 20);
				lockedUntil = Math.max(lockedUntil, tick + PlutusAnim.LUNGE.ticks - land + 20);
			}
		});
		return PlutusAnim.LUNGE.ticks + 25;
	}

	/** Pape Satàn: a purple ring. A shriek that can't be blocked: keep away. */
	private int pape(Mob body) {
		PlutusEntity plutus = plutus(body);
		stop(body);
		Vec3 c = body.position();
		int shriek = PlutusAnim.PAPE.at("shriek");
		lockedUntil = tick + PlutusAnim.PAPE.ticks;
		plutus.play(PlutusAnim.PAPE);
		plutus.warn(BossEntity.Warning.PURPLE);
		tip("He's about to shriek: get out of the purple ring, it can't be blocked!");
		Danger.ring(level, Danger.Colour.PURPLE, c, 0, PAPE_RADIUS, shriek);
		schedule(shriek, () -> {
			plutus.warn(BossEntity.Warning.NONE);
			say("PAPE SATÀN, PAPE SATÀN ALEPPE!");
			level.playSound(null, body.blockPosition(), HellSounds.PLUTUS_ROAR.value(), SoundSource.HOSTILE, 4.0f, 0.85f);
			ringParticles(ParticleTypes.SONIC_BOOM, c, PAPE_RADIUS * 0.6, 10);
			for (LivingEntity e : victims(c, PAPE_RADIUS + 0.3)) {
				if (e.hurtServer(level, Danger.unblockable(level, body), PAPE_DAMAGE)) {
					e.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0));
					fling(e, c, 1.6, 0.4);
					if (e instanceof ServerPlayer p) {
						Dialogue.status(p, Component.literal("His babbling makes you dizzy...").withStyle(ChatFormatting.GOLD));
					}
				}
			}
		});
		return PlutusAnim.PAPE.ticks + 20;
	}

	/** In his fury: red lines across the lair, and down them roll the great coins of the Mint. */
	private int coins(Mob body) {
		if (!enraged) {
			return gold(body);
		}
		PlutusEntity plutus = plutus(body);
		stop(body);
		PlutusAnim anim = PlutusAnim.COINS;
		lockedUntil = tick + anim.ticks;
		plutus.play(anim);
		int warn = Math.max(COIN_WARN, anim.at("roll"));
		say("Roll, wasters! Push, hoarders! Forever!");
		tip("He swings back to bowl: great coins roll along the red lines, get off them!");
		int count = 2 + level.getRandom().nextInt(2);
		double base = level.getRandom().nextDouble() * Math.PI * 2;
		for (int i = 0; i < count; i++) {
			// each line crosses the lair, offset a little from its heart
			double a = base + i * Math.PI / count + (level.getRandom().nextDouble() - 0.5) * 0.4;
			double offset = (level.getRandom().nextDouble() - 0.5) * 10;
			double sx = lair.getX() + 0.5 - Math.cos(a) * COIN_FROM - Math.sin(a) * offset;
			double sz = lair.getZ() + 0.5 - Math.sin(a) * COIN_FROM + Math.cos(a) * offset;
			Vec3 start = new Vec3(sx, groundY(sx, sz), sz);
			Danger.line(level, Danger.Colour.RED, start, a, COIN_FROM * 2, 1.4, warn);
			// gold glitters along the line it will roll
			for (int k = 0; k <= 8; k++) {
				double along = COIN_FROM * 2 * k / 8.0;
				BossFx.send(level, GOLD, start.x + Math.cos(a) * along, start.y + 0.4, start.z + Math.sin(a) * along, 3, 0.4, 0.1, 0.4, 0);
			}
			schedule(warn, () -> {
				RollingCoin coin = HellEntities.ROLLING_COIN.create(level, EntitySpawnReason.EVENT);
				if (coin == null) {
					return;
				}
				coin.snapTo(start.x, start.y, start.z, 0, 0);
				coin.launch(body(), a, COIN_TICKS);
				coin.addTag(TAG);
				level.addFreshEntity(coin);
			});
		}
		level.playSound(null, body.blockPosition(), HellSounds.PLUTUS_COINS.value(), SoundSource.HOSTILE, 3.0f, 0.82f);
		return Math.max(warn + 30, anim.ticks);
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void everyTick(Mob body) {
		PlutusEntity plutus = plutus(body);
		if (!enraged && pastActTwo(body)) {
			rage(plutus);
		}
		if (enraged && !gilded && regildAt >= 0 && tick >= regildAt) {
			gild(plutus);
		}
		if (gilded && tick % 8 == 0) {
			BossFx.send(level, GOLD, body.getX(), body.getY() + body.getBbHeight() * 0.5, body.getZ(), 6, body.getBbWidth() * 0.4, body.getBbHeight() * 0.3,
					body.getBbWidth() * 0.4, 0);
		}
		if (desperate()) {
			scramble(plutus);
			if (!piles.isEmpty() && tick >= lockedUntil && staggerUntil < 0) {
				return;
			}
		}
		if (staggerUntil >= 0 && tick >= staggerUntil) {
			staggerUntil = -1;
			setBase(body, Attributes.ARMOR, 10.0);
		}
		if (tick >= lockedUntil && staggerUntil < 0) {
			LivingEntity nearest = nearest(body, targets());
			if (nearest != null) {
				if (!hopClear(body, nearest)) {
					prowl(body, nearest, CLOSE);
				}
			}
		}
	}

	/** At half his health: he beats his belly, roars, and the Mint opens. */
	private void rage(PlutusEntity plutus) {
		enraged = true;
		breakChain();
		schedule(PlutusAnim.PHASE.ticks, () -> {
			Mob b = body();
			if (b != null) {
				gild((PlutusEntity) b);
			}
		});
		phaseTwo();
		stop(plutus);
		plutus.warn(BossEntity.Warning.NONE);
		plutus.play(PlutusAnim.PHASE);
		shield(plutus, PlutusAnim.PHASE.ticks);
		delayNextAttack(PlutusAnim.PHASE.ticks + 10);
		lockedUntil = tick + PlutusAnim.PHASE.ticks;
		declare("THIEVES! You'd take what is MINE? Then take ALL of it!");
		tip("Plutus is furious: great coins roll along red lines (get off them), and his hide is turning to gold.");
		schedule(PlutusAnim.PHASE.at("roar"), () -> level.playSound(null, plutus.blockPosition(), HellSounds.PLUTUS_ROAR.value(), SoundSource.HOSTILE, 4.0f, 0.82f));
		schedule(PlutusAnim.PHASE.at("mint"), () -> {
			level.playSound(null, plutus.blockPosition(), HellSounds.PLUTUS_SLAM.value(), SoundSource.HOSTILE, 3.0f, 0.82f);
			BossFx.send(level, GOLD, plutus.getX(), plutus.getY() + 3, plutus.getZ(), 200, 4, 3, 4, 0.2);
		});
	}

	/** Blocked in the white flash: he reels, his guard down. */
	@Override
	protected void onParried(Mob body, ServerPlayer by) {
		PlutusEntity plutus = plutus(body);
		stop(body);
		plutus.warn(BossEntity.Warning.NONE);
		plutus.play(PlutusAnim.STAGGER);
		staggerUntil = tick + PlutusAnim.STAGGER.ticks;
		lockedUntil = staggerUntil;
		setBase(body, Attributes.ARMOR, 0.0);
		delayNextAttack(PlutusAnim.STAGGER.ticks + 15);
		level.playSound(null, body.blockPosition(), HellSounds.BOSS_FALL.value(), SoundSource.HOSTILE, 1.5f, 0.9f);
		BossFx.send(level, ParticleTypes.CRIT, body.getX(), body.getY() + 4, body.getZ(), 40, 1.5, 1.5, 1.5, 0.4);
		say("My... my GOLD!");
		Dialogue.status(by, Component.literal("Parried! Plutus reels: hit him now!").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
	}

	private static void stop(Mob body) {
		body.getNavigation().stop();
	}
}
