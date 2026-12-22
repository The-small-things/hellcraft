package net.thesmallthings.hellcraft.hazard.guardian;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.BloodAltar;
import net.thesmallthings.hellcraft.blood.BloodItems;
import net.thesmallthings.hellcraft.blood.BossSpoils;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.blood.Judgement;
import net.thesmallthings.hellcraft.blood.LayerEnchants;
import net.thesmallthings.hellcraft.combat.Guard;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.cutscene.Cutscene;
import net.thesmallthings.hellcraft.cutscene.CutsceneManager;
import net.thesmallthings.hellcraft.entity.boss.BossAnim;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.hazard.BlowStyle;
import net.thesmallthings.hellcraft.hazard.BossBalance;
import net.thesmallthings.hellcraft.hazard.BossFx;
import net.thesmallthings.hellcraft.hazard.BossModel;
import net.thesmallthings.hellcraft.hazard.BossRules;
import net.thesmallthings.hellcraft.hazard.Cue;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.hazard.Footwork;
import net.thesmallthings.hellcraft.hazard.StyleMeter;
import net.thesmallthings.hellcraft.music.BossTheme;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.MapSync;
import net.thesmallthings.hellcraft.net.News;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Feedback;
import net.thesmallthings.hellcraft.util.Journey;
import net.thesmallthings.hellcraft.util.Maths;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * One fight against a circle guardian, from the moment someone walks into its lair to its death (or
 * until everyone leaves). Subclasses make the body and its attacks; this class does the rest: the
 * boss bar, the model, the leash to the lair, telegraph helpers, and the spoils.
 */
public abstract class GuardianFight {
	static final String TAG = "hellcraft_guardian";
	/** An Unbound guardian's health, and how much faster its fight runs (with BossRules.UNBOUND_DAMAGE on its blows). */
	static final double UNBOUND_HEALTH = 1.5;
	static final double UNBOUND_PACE = 1.25;
	/** Players inside this radius of the lair are in the fight. */
	static final double ARENA = 24.0;
	private static final double LEASH = 26.0;
	private static final double AUDIENCE = 48.0;
	private static final int GIVE_UP_TICKS = 600;
	/** Arrows from further away than this make the guardian pull the archer in. */
	private static final double ARCHER_RANGE = 8.0;
	/** Standing this many blocks above the guardian counts as a perch. */
	private static final double PERCH_HEIGHT = 6.0;
	/** Fight ticks without a fighter's blow before the body starts to heal back to the top of its notch. */
	private static final int RECOVER_AFTER = 200;
	/**
	 * The three acts of every guardian's fight (docs/BOSS_DESIGN.md): act I, its grammar, from full health; act II from two
	 * thirds, its old blows layered with new ones; act III, its last stand, from a third, where the rules change.
	 */
	protected static final float ACT_TWO = 2.0f / 3.0f;
	private static final float LAST_STAND = 1.0f / 3.0f;
	/** Act I is the testing ground: the pauses between its blows are this much longer. */
	private static final double ACT_ONE_PAUSE = 1.15;
	/** While open (after a parry or a big blow that missed), blows land this much harder; a heavy blow or a Blood Art more. */
	static final float OPEN_DAMAGE = 1.35f;
	static final float OPEN_HEAVY_DAMAGE = 1.7f;
	/** How long a parry leaves it open, on top of its own stagger. */
	private static final int PARRY_OPENING = 40;
	/** Fight ticks with every fighter beyond gapRange() before it answers with its gap-closer. */
	private static final int FAR_TICKS = 50;
	/** The finishing blow: how long it kneels at the last, and the share of its health it rises with if nobody strikes. */
	private static final int FINISH_TICKS = 100;
	private static final float RISE_SHARE = 0.12f;
	/** Stacks of wrath at which the fighters are told what it means. */
	private static final int WRATH_TIP_AT = 3;

	protected final ServerLevel level;
	protected final Guardian kind;
	/** The lair's centre, on the ground. */
	protected final BlockPos lair;
	/** Which of the guardian's lairs this is (Guardian.lairColumn(k); for Vulcan ForgeGeometry.vulcanForge(k), 0 the Great Forge; 0 for the Seraph). */
	protected final int lairIndex;
	private final boolean debug;
	private final ServerBossEvent bar;
	protected final BossModel model;
	/** The fight's music: {@code <id>_1}, then {@code <id>_2} from phaseTwo(). */
	private final BossTheme theme;
	private final List<Scheduled> scheduled = new ArrayList<>();
	private final Set<UUID> participants = new LinkedHashSet<>();
	/** Each fighter's style: its average over the fight decides their spoils (Judgement). */
	private final Map<UUID, StyleMeter> styles = new HashMap<>();
	@Nullable
	protected UUID bodyId;
	protected int tick;
	private int cooldown = 60;
	private double clock;
	private int emptyTicks;
	private int missingTicks;
	/** The most fighters seen in the arena at once, and the body's health for one fighter: health grows as a crowd gathers. */
	private int peakFighters = 1;
	private double soloHealth;
	private boolean done;
	private int nextPull;
	/** Until this tick, a shield block of the body's blow staggers it (the white flash). */
	private int parryUntil = -1;
	/** Woken Unbound: someone in the lair has beaten Lucifer (config unboundGuardians). Stronger, faster, pays more. */
	protected boolean unbound;
	/** Set before start() to wake it Unbound whoever is in the lair (the summon command, for tests). */
	boolean forceUnbound;
	/** The fight tick a fighter last hurt the body: left alone long enough, it heals back to the top of its notch (BossBalance). */
	private int lastHurt;
	/** Below a quarter of its health: its last stand (faster, and a blow of its own). */
	private boolean desperate;
	private boolean wrathTold;
	/** Until this fight tick it is open: blows land harder (OPEN_DAMAGE), and the style meter scores them as punishes. */
	private int openUntil = -1;
	private boolean openTold;
	/** The links of a string of blows still to come (chain()), each with the ticks between it and the one before. */
	private final java.util.ArrayDeque<Link> chain = new java.util.ArrayDeque<>();
	/** The last attack picked (pick() won't choose it twice running when it has another choice). */
	@Nullable
	protected String lastAttack;
	/** Fight ticks every fighter has kept beyond gapRange(); its gap-closer answers a retreat. */
	private int farTicks;
	/** Until this tick the next attack is held on purpose (an entrance, a stun, a speech): keeping away doesn't hurry it. */
	private int holdUntil;
	private boolean retreatTold;
	/** The finishing blow: it has knelt (once a fight), and until spentUntil it waits for the last blow. */
	private boolean knelt;
	private int spentUntil = -1;
	/** player -> ticks spent perched high above the guardian */
	private final Map<UUID, Integer> perched = new HashMap<>();
	/** player -> tick before which they aren't told again that they're out of reach */
	private final Map<UUID, Integer> warned = new HashMap<>();

	/** Until this fight tick the body is busy with a blow or a stagger: it doesn't walk or turn on its own. */
	protected int lockedUntil;
	/** Its steps, leaps and circling. */
	protected final Footwork footwork;
	/** Which string of blows its animation is in: a parry, a stagger or its rage moves it on, and what is left of it doesn't land. */
	private int flowing;
	/** How it circles between blows (-1, 0 or 1), until when, and when it may hop out of reach again. */
	private int side = 1;
	private int sideUntil;
	private int nextHop = 100;
	/** Fighters' blows on it lately: hemmed in, it hops clear. */
	private int pressure;
	private int pressedAt;
	/** Attacks picked since each was last used: the ones left out longest come up more (pick). */
	private final Map<String, Integer> waited = new HashMap<>();

	private record Scheduled(int at, Runnable action) {
	}

	private record Link(int gap, String attack) {
	}

	protected GuardianFight(GuardianContext ctx) {
		this.level = ctx.level();
		this.kind = ctx.kind();
		this.lair = ctx.lair();
		this.lairIndex = ctx.lairIndex();
		this.debug = ctx.debug();
		this.bar = new ServerBossEvent(UUID.randomUUID(), Component.literal(kind.title.toUpperCase(java.util.Locale.ROOT) + " — " + kind.subtitle)
				.withStyle(kind.color, ChatFormatting.BOLD), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
		this.model = new BossModel(level, TAG + "_model", TAG, Vec3.atBottomCenterOf(lair));
		this.theme = new BossTheme(level);
		this.footwork = new Footwork(level, this::groundY, at -> Math.hypot(at.x - lair.getX() - 0.5, at.z - lair.getZ() - 0.5) < ARENA - 1);
	}

	// ------------------------------------------------------------------ what each guardian provides

	/** Creates (not yet added) the guardian's body, standing at the lair. */
	protected abstract Mob createBody();

	/** Names of its attacks, for the test command. */
	public abstract List<String> attacks();

	/** Runs one attack at a target; returns the cooldown before the next, or -1 if it can't. */
	protected abstract int perform(String attack, Mob body, LivingEntity target);

	/** Picks and runs the next attack; returns the cooldown. */
	protected abstract int nextAttack(Mob body, List<LivingEntity> targets);

	protected abstract String introLine();

	protected abstract String deathLine();

	/** Every tick while alive (after the leash), for guardians with ongoing effects. */
	protected void everyTick(Mob body) {
	}

	/** A guardian that flies (Geryon) is fair game for arrows: full projectile damage, no pull, no perch rule. */
	protected boolean flies() {
		return false;
	}

	/** True once it has made its last stand (act III, below a third of its health). */
	protected boolean desperate() {
		return desperate;
	}

	/** Which act of the fight it is in: 1 from full health, 2 below two thirds, 3 (its last stand) below a third. */
	protected int act() {
		Mob body = body();
		if (desperate) {
			return 3;
		}
		return body != null && body.getHealth() <= body.getMaxHealth() * ACT_TWO ? 2 : 1;
	}

	/** True once its health has fallen to act II's share (each fight starts its act II, its rage, when this turns true). */
	protected static boolean pastActTwo(Mob body) {
		return body.getHealth() <= body.getMaxHealth() * ACT_TWO;
	}

	/**
	 * Its answer to a fighter who keeps away: an attack (one of attacks()) that closes the distance or reaches across the lair.
	 * Asked once every fighter has stayed beyond gapRange() for a few seconds; null for none.
	 */
	@Nullable
	protected String gapCloser() {
		return null;
	}

	/** Beyond this, a fighter is keeping away (see gapCloser()). */
	protected double gapRange() {
		return 12.0;
	}

	/** A fighter rolled through one of its blows (Dodge): for guardians whose blows a roll can turn into an opening. */
	protected void onDodged(Mob body, ServerPlayer player) {
	}

	/** It falls to its knees for the finishing blow (or reels from a broken guard): each body plays its stagger here. */
	protected void kneel(Mob body) {
		if (body instanceof BossEntity boss) {
			boss.warn(BossEntity.Warning.NONE);
		}
		body.getNavigation().stop();
		body.setDeltaMovement(Vec3.ZERO);
	}

	/**
	 * A string of blows: after this attack, the next link comes {@code gap} ticks after it starts (the links are run in
	 * order before anything else is chosen). A parry breaks the string.
	 */
	protected void chain(int gap, String attack) {
		chain.add(new Link(gap, attack));
	}

	/** Drops the rest of a string of blows (a parry, a stagger, its rage). */
	protected void breakChain() {
		chain.clear();
		flowing++;
		footwork.stop();
	}

	/** True while a string of blows is still to come. */
	protected boolean chaining() {
		return !chain.isEmpty();
	}

	/**
	 * Picks one of these attacks by weight ({@code "name", weight, "name", weight, ...}; a weight of 0 or less leaves it out),
	 * never the one it used last if there is another: the reaction layer over a fight's patterns.
	 */
	protected String pick(Object... namesAndWeights) {
		List<String> names = new ArrayList<>();
		List<Integer> weights = new ArrayList<>();
		for (int i = 0; i + 1 < namesAndWeights.length; i += 2) {
			int w = ((Number) namesAndWeights[i + 1]).intValue();
			if (w > 0) {
				names.add((String) namesAndWeights[i]);
				weights.add(w);
			}
		}
		if (names.isEmpty()) {
			throw new IllegalArgumentException("nothing to pick");
		}
		int total = 0;
		for (int k = 0; k < names.size(); k++) {
			if (names.size() == 1 || !names.get(k).equals(lastAttack)) {
				// one left out for a while comes up more: every attack gets its turn
				weights.set(k, weights.get(k) * (2 + Math.min(6, waited.getOrDefault(names.get(k), 0))));
				total += weights.get(k);
			}
		}
		int roll = level.getRandom().nextInt(Math.max(1, total));
		String chosen = names.get(0);
		for (int k = 0; k < names.size(); k++) {
			if (names.size() > 1 && names.get(k).equals(lastAttack)) {
				continue;
			}
			roll -= weights.get(k);
			if (roll < 0) {
				chosen = names.get(k);
				break;
			}
		}
		for (String n : names) {
			waited.merge(n, 1, Integer::sum);
		}
		waited.put(chosen, 0);
		lastAttack = chosen;
		return chosen;
	}

	/**
	 * It is open for this many ticks: blows land harder (a heavy blow or a Blood Art most), the style meter scores them as
	 * punishes, and gold sparks show it. A parry opens it; so does a big blow that missed, in the fights that say so.
	 */
	protected void open(Mob body, int ticks) {
		if (body == null) {
			return;
		}
		openUntil = Math.max(openUntil, tick + ticks);
		level.playSound(null, body.blockPosition(), HellSounds.BOSS_FALL.value(), SoundSource.HOSTILE, 1.2f, 1.25f);
		BossFx.send(level, ParticleTypes.WAX_ON, body.getX(), body.getY() + body.getBbHeight() * 0.6, body.getZ(), 30,
				body.getBbWidth() * 0.4, body.getBbHeight() * 0.3, body.getBbWidth() * 0.4, 0.4);
		if (!openTold) {
			openTold = true;
			tip(kind.title + " is open (the gold sparks): hit it now, your blows land harder. A heavy blow or a Blood Art lands hardest.");
		}
	}

	/** True while it is open (see open()). */
	protected boolean isOpen() {
		return tick <= openUntil;
	}

	/** How hard a fighter's blow lands on the body (GuardianManager.bossDamageTaken, from BossRules.adjust). */
	float damageTaken(LivingEntity victim, Player attacker, float amount) {
		if (!victim.getUUID().equals(bodyId) || !(attacker instanceof ServerPlayer player)) {
			return amount;
		}
		if (tick - pressedAt > 45) {
			pressure = 0;
		}
		pressure++;
		pressedAt = tick;
		boolean heavy = heavyBlow(player);
		amount = taken(player, heavy, amount);
		if (!isOpen()) {
			return amount;
		}
		return amount * (heavy ? OPEN_HEAVY_DAMAGE : OPEN_DAMAGE);
	}

	/** True while this player's blow is a heavy one: a heavy move, a weapon's finisher, or a Blood Art. */
	protected static boolean heavyBlow(ServerPlayer player) {
		if (net.thesmallthings.hellcraft.blood.HellWeapons.unleashing()) {
			return true;
		}
		if (!net.thesmallthings.hellcraft.combat.Swing.landing(player)) {
			return false;
		}
		net.thesmallthings.hellcraft.combat.Moveset.Move move = net.thesmallthings.hellcraft.combat.Swing.landingMove();
		net.thesmallthings.hellcraft.combat.Moveset set = net.thesmallthings.hellcraft.combat.Moveset.of(player.getMainHandItem());
		return move != null && (move.heavy() || set != null && move.finisher(set));
	}

	/** A fighter's blow at the body, before an opening adds to it: for guardians whose hide turns some blows (Plutus's gold). */
	protected float taken(ServerPlayer player, boolean heavy, float amount) {
		return amount;
	}

	/**
	 * What its last stand brings, said plainly to everyone in the lair as it begins (each guardian has its own; the blows
	 * themselves change in its fight where desperate() is asked).
	 */
	protected String lastStandTip() {
		return kind.title + " fights in desperation: it attacks faster.";
	}

	/**
	 * Its last stand begins (act III): for a guardian with something of its own to do first (Geryon's false death). Returns how
	 * long before the last stand is announced (0: at once).
	 */
	protected int onLastStand(Mob body) {
		return 0;
	}

	/** Its words as the last stand begins. */
	protected String lastStandLine() {
		return "Not yet... NOT YET!";
	}

	/** The fight's second phase (each guardian's rage at half health): its second track. */
	protected void phaseTwo() {
		theme.play(kind.id() + "_2", audience());
	}

	/** Called whenever the body is hurt. */
	protected void onHurt(float amount) {
	}

	/**
	 * A body with its own animations (BossEntity) plays its entrance here; returns how long it takes (the first
	 * attack waits for it, and the body can't be hurt meanwhile).
	 */
	protected int intro(Mob body) {
		return 0;
	}

	/** The cutscene everyone near the lair sees as this guardian wakes (filmed around its body), or null. */
	@Nullable
	protected Cutscene introCutscene() {
		return null;
	}

	/** A fighter blocked the body's blow while it flashed white: the boss reels (see {@link #openParry}). */
	protected void onParried(Mob body, ServerPlayer by) {
	}

	/** For the next few ticks, blocking the body's blow with a shield counts as a parry. */
	protected void openParry(int ticks) {
		parryUntil = tick + ticks;
	}

	/** The next attack comes in exactly this long (a string of charges cut short by a stun). */
	protected void setNextAttack(int ticks) {
		cooldown = ticks;
		holdUntil = Math.max(holdUntil, tick + ticks);
	}

	/** Holds off the next attack for at least this long. */
	protected void delayNextAttack(int ticks) {
		cooldown = Math.max(cooldown, ticks);
		holdUntil = Math.max(holdUntil, tick + ticks);
	}

	/**
	 * Whether the fight is holding its next attack on purpose (its entrance, a stun, a judgement): while it is, a fighter
	 * keeping away doesn't bring the gap-closer sooner. Fights add their own long moments.
	 */
	protected boolean holdsBack() {
		return tick < holdUntil;
	}

	/** Makes the body unhurtable for a while (an entrance, a roar). */
	protected void shield(Mob body, int ticks) {
		body.setPermanentlyInvulnerable(true);
		schedule(ticks, () -> {
			Mob b = body();
			if (b != null) {
				b.setPermanentlyInvulnerable(false);
			}
		});
	}

	private boolean animated(Mob body) {
		return body instanceof BossEntity;
	}

	// ------------------------------------------------------------------ lifecycle

	void start() {
		forceLoad(true);
		int players = Math.max(1, (int) level.players().stream().filter(p -> inArena(p) && !p.isSpectator()).count());
		unbound = forceUnbound || HellConfig.get().unboundGuardians && kind != Guardian.SERAPH && level.players().stream()
				.filter(p -> inArena(p) && !p.isSpectator()).anyMatch(p -> Hearts.soul(p).slewLucifer);
		Mob body = createBody();
		body.snapTo(lair.getX() + 0.5, lair.getY(), lair.getZ() + 0.5, 90.0f, 0.0f);
		body.addTag(TAG);
		body.addTag(TAG + "_body");
		if (!flies()) {
			body.addTag(BossRules.BODY_TAG);
		}
		body.setCustomName(Component.literal(unbound ? kind.title + " Unbound" : kind.title).withStyle(unbound ? ChatFormatting.DARK_RED : kind.color, ChatFormatting.BOLD));
		if (unbound) {
			body.addTag(BossRules.UNBOUND_TAG);
		}
		if (kind == Guardian.VULCAN || kind == Guardian.SERAPH) {
			// the bosses after Lucifer's pit (by the journey) take full damage only from Hell weapons
			body.addTag(BossBalance.FORGED_TAG);
		}
		body.setCustomNameVisible(true);
		body.setPersistenceRequired();
		soloHealth = kind.health * HellConfig.get().guardianHealthMultiplier * (unbound ? UNBOUND_HEALTH : 1.0);
		peakFighters = players;
		setBase(body, Attributes.MAX_HEALTH, soloHealth * crowd(players));
		setBase(body, Attributes.FOLLOW_RANGE, 48.0);
		setBase(body, Attributes.KNOCKBACK_RESISTANCE, 0.8);
		body.setHealth(body.getMaxHealth());
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			body.setDropChance(slot, 0.0f);
		}
		level.addFreshEntity(body);
		bodyId = body.getUUID();
		if (animated(body)) {
			int intro = intro(body);
			if (intro > 0) {
				shield(body, intro);
				cooldown = intro + 10;
				holdUntil = tick + intro + 10;
			}
		} else {
			model.attach(body, kind.model(), Math.max(kind.modelHeight, body.getBbHeight()));
			model.pose(body, BossModel.Pose.ROAR);
		}
		level.playSound(null, lair, HellSounds.BOSS_AWAKEN.value(), SoundSource.HOSTILE, 2.0f, 1.05f);
		theme.play(kind.id() + "_1", audience());
		BossFx.send(level, ParticleTypes.SOUL_FIRE_FLAME, body.getX(), body.getY() + 1, body.getZ(), 120, 1.5, 2, 1.5, 0.05);
		Cutscene cutscene = animated(body) ? introCutscene() : null;
		for (ServerPlayer p : audience()) {
			MapSync.unlockCodex(p, kind.id());
			if (cutscene != null) {
				// its name card is in the cutscene
				CutsceneManager.play(p, cutscene, body.position(), body.getYRot());
				continue;
			}
			Dialogue.headline(p, kind.title, kind.color, kind.subtitle);
		}
		declare(introLine());
		if (unbound) {
			BossFx.send(level, ParticleTypes.CRIMSON_SPORE, body.getX(), body.getY() + 1, body.getZ(), 200, 2, 2, 2, 0.02);
			bar.setName(Component.literal(kind.title.toUpperCase(java.util.Locale.ROOT) + " UNBOUND — " + kind.subtitle).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
			for (ServerPlayer p : audience()) {
				Dialogue.notice(p, Component.literal(kind.title + " wakes Unbound: tougher, faster and harder-hitting, with better spoils.").withStyle(ChatFormatting.DARK_RED));
			}
		}
		HellcraftMod.LOGGER.info("Guardian awakens: {}{}", kind.id(), unbound ? " (unbound)" : "");
	}

	/**
	 * The fight runs on its own clock at the bosses' tempo (config bossTempo): at 0.6, every wind-up, warning, parry
	 * window and pause between blows takes 1/0.6 as long as it was made, and the model's blows play as slowly
	 * (BossEntity.tempo), so there is time to read each blow and dodge or block it.
	 */
	void tick() {
		double tempo = pace();
		clock += tempo;
		while (clock >= 1.0 && !done) {
			clock -= 1.0;
			Danger.styled(style(), () -> Danger.stretched(1.0 / tempo, this::step));
		}
		Mob body = body();
		if (!done && body != null) {
			footwork.tick(body, now());
		}
	}

	/** What this guardian's blows look like. */
	private BlowStyle style() {
		return switch (kind) {
			case MINOS -> BlowStyle.JUDGE;
			case CERBERUS -> BlowStyle.BEAST;
			case PLUTUS -> BlowStyle.GOLD;
			case PHLEGYAS -> BlowStyle.WATER;
			case FURIES -> BlowStyle.TALON;
			case FARINATA -> BlowStyle.HERESY;
			case MINOTAUR -> BlowStyle.BULL;
			case GERYON -> BlowStyle.SERPENT;
			case VULCAN -> BlowStyle.FORGE;
			case SERAPH -> BlowStyle.WINGS;
		};
	}

	/** The fight's clock, fractions of a tick and all (Footwork moves the body by it once a real tick). */
	protected double now() {
		return tick + clock;
	}

	static double tempo() {
		return Math.max(0.2, Math.min(1.0, HellConfig.get().bossTempo));
	}

	/** This fight's pace: the bosses' tempo, a quarter faster for an Unbound guardian (never past full speed). */
	protected double pace() {
		return unbound ? Math.min(1.0, tempo() * UNBOUND_PACE) : tempo();
	}

	private void step() {
		tick++;
		runScheduled();
		if (done) {
			return;
		}
		if (tick % 100 == 0) {
			forceLoad(true);
		}
		if (tick % 10 == 0) {
			theme.tick(audience());
		}
		if (tick % 10 == 1) {
			// its body and whatever else it brought (sisters, Medusa, false copies) blow at the fight's pace
			float tempo = (float) pace();
			for (BossEntity b : level.getEntitiesOfClass(BossEntity.class, new AABB(lair).inflate(64))) {
				if (b.tempo() != tempo && !(b instanceof net.thesmallthings.hellcraft.entity.Carrier)) {
					b.tempo(tempo);
				}
			}
		}
		Mob body = body();
		if (body == null) {
			if (++missingTicks > 200) {
				HellcraftMod.LOGGER.warn("Guardian {} vanished without dying", kind.id());
				end(false);
			}
			return;
		}
		missingTicks = 0;
		if (tick % 20 == 0) {
			gather(body);
			if (tick - lastHurt > RECOVER_AFTER) {
				BossBalance.recover(body);
			}
		}
		if (!desperate && HellConfig.get().bossLastStand && body.getHealth() <= body.getMaxHealth() * LAST_STAND) {
			beginLastStand(body);
		}
		List<ServerPlayer> watchers = audience();
		model.tick(watchers);
		updateBar(body, watchers);
		leash(body);
		if (tick % 10 == 0) {
			watchPerches(body);
		}
		if (spentUntil < 0) {
			everyTick(body);
		}
		boolean anyone = false;
		for (ServerPlayer p : level.players()) {
			if (inArena(p) && p.isAlive() && !p.isSpectator() && !p.isCreative()) {
				if (participants.add(p.getUUID())) {
					// no tip here: the style ranks are taught before a first fight (Lessons "boss") and after it ("spoils")
					styles.put(p.getUUID(), new StyleMeter(p));
				}
				anyone = true;
			}
		}
		for (Map.Entry<UUID, StyleMeter> e : styles.entrySet()) {
			ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
			if (p != null) {
				e.getValue().tick(p, body);
			}
		}
		emptyTicks = anyone || debug ? 0 : emptyTicks + 1;
		if (emptyTicks > GIVE_UP_TICKS) {
			declare(kind.title + " went back to sleep (everyone left the lair).");
			end(false);
			return;
		}
		List<LivingEntity> targets = targets();
		if (spentUntil >= 0) {
			kneeling(body);
			return;
		}
		if (isOpen() && tick % 5 == 0) {
			BossFx.send(level, ParticleTypes.WAX_ON, body.getX(), body.getY() + body.getBbHeight() * 0.6, body.getZ(), 4,
					body.getBbWidth() * 0.4, body.getBbHeight() * 0.3, body.getBbWidth() * 0.4, 0.2);
		}
		watchRetreat(body, targets);
		if (--cooldown <= 0 && !targets.isEmpty()) {
			windUp(body);
			int[] chosen = new int[1];
			Link link = chain.poll();
			String closer = link == null && farTicks >= FAR_TICKS && !holdsBack() ? gapCloser() : null;
			LivingEntity nearest = nearest(body, targets);
			telegraph(body, Danger.watch(() -> {
				if (link != null) {
					// the next blow of a string
					lastAttack = link.attack();
					chosen[0] = perform(link.attack(), body, nearest == null ? targets.get(0) : nearest);
				} else if (closer != null) {
					// a fighter keeps away: it closes the gap
					farTicks = 0;
					lastAttack = closer;
					chosen[0] = perform(closer, body, nearest == null ? targets.get(0) : nearest);
				} else {
					chosen[0] = nextAttack(body, targets);
				}
			}));
			int next = chosen[0];
			if (next < 0) {
				chain.clear();
				next = 20;
			}
			if (!chain.isEmpty()) {
				// the string goes on: its next link comes on time, whatever the act
				cooldown = Math.max(6, chain.peek().gap());
				return;
			}
			if (desperate) {
				next = next * 4 / 5;
			} else if (act() == 1) {
				next = (int) (next * ACT_ONE_PAUSE);
			}
			cooldown = Math.max(20, unbound ? (int) (next * 0.8) : next);
		}
	}

	/** Every fighter keeping beyond gapRange() for a while: its gap-closer comes soon (see gapCloser()). */
	private void watchRetreat(Mob body, List<LivingEntity> targets) {
		if (targets.isEmpty() || gapCloser() == null) {
			farTicks = 0;
			return;
		}
		if (holdsBack()) {
			return;
		}
		double range = gapRange();
		for (LivingEntity e : targets) {
			if (e.distanceTo(body) <= range) {
				farTicks = 0;
				return;
			}
		}
		if (++farTicks == FAR_TICKS) {
			cooldown = Math.min(cooldown, 12);
			if (!retreatTold) {
				retreatTold = true;
				tip("Keeping away won't wear " + kind.title + " down: it closes the distance, and it heals when nobody hurts it. Fight up close.");
			}
		}
	}

	// ------------------------------------------------------------------ the finishing blow

	/**
	 * The fatal blow (GuardianManager, ALLOW_DEATH): the first time, it falls to its knees on its last sliver of health instead,
	 * and waits for a fighter to strike the finishing blow (any blow does it). Nobody does in time, and it rises with a little
	 * health back. Kills that ignore invulnerability (slay, /kill) and bodies without the rule go straight through.
	 */
	boolean allowDeath(LivingEntity entity, DamageSource source) {
		if (done || !entity.getUUID().equals(bodyId) || !(entity instanceof Mob body)) {
			return true;
		}
		if (spentUntil >= 0) {
			return true;
		}
		if (knelt || !HellConfig.get().bossFinishingBlow || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return true;
		}
		knelt = true;
		spentUntil = tick + FINISH_TICKS;
		body.setHealth(1.0f);
		breakChain();
		openUntil = -1;
		kneel(body);
		level.playSound(null, body.blockPosition(), HellSounds.BOSS_FALL.value(), SoundSource.HOSTILE, 2.5f, 0.75f);
		BossFx.send(level, ParticleTypes.SOUL, body.getX(), body.getY() + body.getBbHeight() * 0.5, body.getZ(), 60, 1.0, 1.0, 1.0, 0.05);
		declare(finishLine());
		for (ServerPlayer p : audience()) {
			Dialogue.headline(p, "FINISH IT", ChatFormatting.GOLD, kind.title + " is on its knees: strike the last blow!");
		}
		HellcraftMod.LOGGER.info("Guardian {} kneels for the finishing blow", kind.id());
		return false;
	}

	/** What it says as it falls to its knees for the finishing blow. */
	protected String finishLine() {
		return "*" + kind.title + " falls to its knees*";
	}

	/** Kneeling: no blows of its own, glowing, until the finishing blow or until it rises. */
	private void kneeling(Mob body) {
		body.getNavigation().stop();
		if (tick % 6 == 0) {
			BossFx.send(level, ParticleTypes.END_ROD, body.getX(), body.getY() + body.getBbHeight() * 0.7, body.getZ(), 6,
					body.getBbWidth() * 0.3, body.getBbHeight() * 0.3, body.getBbWidth() * 0.3, 0.02);
		}
		if (tick < spentUntil) {
			return;
		}
		// nobody struck: it rises, a little of its strength back, and its last stand goes on
		spentUntil = -1;
		body.setHealth(Math.max(2.0f, body.getMaxHealth() * RISE_SHARE));
		cooldown = 30;
		level.playSound(null, body.blockPosition(), HellSounds.BOSS_AWAKEN.value(), SoundSource.HOSTILE, 2.5f, 0.9f);
		for (ServerPlayer p : audience()) {
			Dialogue.notice(p, Component.literal(kind.title + " rose again: nobody struck the finishing blow in time. Next time, hit it while it kneels.")
					.withStyle(ChatFormatting.RED));
		}
	}

	/** True while it kneels for the finishing blow. */
	protected boolean kneeling() {
		return spentUntil >= 0;
	}

	boolean forceAttack(String attack) {
		Mob body = body();
		List<LivingEntity> targets = targets();
		if (body == null || targets.isEmpty() || !attacks().contains(attack)) {
			return false;
		}
		windUp(body);
		int[] result = new int[1];
		Danger.styled(style(), () -> Danger.stretched(1.0 / pace(), () -> telegraph(body, Danger.watch(() -> result[0] = perform(attack, body, targets.get(0))))));
		int next = result[0];
		if (next > 0) {
			cooldown = next;
		}
		return next >= 0;
	}

	/**
	 * The danger language on the body (P6): while a red blow winds up the boss's model pulses red, while a purple one does it
	 * pulses purple, until the first of them lands, so every blow reads from the boss itself as well as from the ground. An
	 * attack that sets its own warning (a white flash, a purple spin) keeps it.
	 */
	protected void telegraph(Mob body, @Nullable Danger.Watched blow) {
		if (blow == null || !(body instanceof BossEntity boss) || boss.warning() != BossEntity.Warning.NONE) {
			return;
		}
		BossEntity.Warning tint = blow.colour() == Danger.Colour.PURPLE ? BossEntity.Warning.PURPLE : BossEntity.Warning.RED;
		boss.warn(tint);
		schedule(blow.warnTicks(), () -> {
			if (boss.isAlive() && boss.warning() == tint) {
				boss.warn(BossEntity.Warning.NONE);
			}
		});
	}

	/** Each fighter when the guardian falls, after their spoils: for what a guardian gives besides (the Seraph's Halo). */
	protected void onVictor(ServerPlayer player) {
	}

	/** Once, after every fighter's {@link #onVictor}: for a prize only one of them takes (the Seraph's wings). */
	protected void onVictors(List<ServerPlayer> fighters) {
	}

	/** A fighter's style meter over this fight (null if they never fought it). */
	@org.jetbrains.annotations.Nullable
	protected StyleMeter styleOf(ServerPlayer player) {
		return styles.get(player.getUUID());
	}

	/** When the fight is over (won, or everyone left): for whatever the guardian leaves behind. */
	protected void onEnd(boolean won) {
	}

	/** Every attack: the model rears back, then lunges as the blow comes (most telegraphs last about a second). */
	private void windUp(Mob body) {
		if (animated(body)) {
			return;
		}
		model.pose(body, BossModel.Pose.WINDUP);
		schedule(14, () -> model.pose(body(), BossModel.Pose.STRIKE));
	}

	/** Kills the guardian outright (test helper). */
	void slay() {
		Mob body = body();
		if (body != null) {
			body.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
		}
	}

	/** Only souls inside the lair can hurt a guardian: no shooting it from beyond the braziers. */
	boolean allowDamage(LivingEntity entity, DamageSource source) {
		if (spentUntil >= 0 && entity instanceof Player && source.getEntity() != null && BossRules.fromBoss(source.getEntity()) && inArena(entity)) {
			// its blows still in the air when it knelt don't land
			return false;
		}
		if (!entity.getUUID().equals(bodyId) || !(source.getEntity() instanceof ServerPlayer player) || inArena(player)) {
			return true;
		}
		if (tick >= warned.getOrDefault(player.getUUID(), 0)) {
			warned.put(player.getUUID(), tick + 60);
			Dialogue.status(player, Component.literal(kind.title + " can only be hurt from inside the lair.").withStyle(ChatFormatting.AQUA));
		}
		return false;
	}

	void dodged(ServerPlayer player) {
		StyleMeter style = styles.get(player.getUUID());
		if (style != null && inArena(player)) {
			style.onDodge();
			Mob body = body();
			if (body != null && spentUntil < 0) {
				onDodged(body, player);
			}
		}
	}

	void afterDamage(LivingEntity entity, DamageSource source, float base, float dealt, boolean blocked) {
		// a fighter hurt in the lair by anything but another player loses style; a shield block earns it
		StyleMeter hurt = styles.get(entity.getUUID());
		if (hurt != null && inArena(entity) && !(source.getEntity() instanceof Player)) {
			if (blocked && source.getEntity() != null && BossRules.fromBoss(source.getEntity())) {
				// a parry (a weapon raised just in time, or a block on the white flash) is a feat; a guard held up scores less
				hurt.onParry(Guard.turnedWhole(entity) || tick <= parryUntil);
				if (tick <= parryUntil && source.getEntity().getUUID().equals(bodyId) && entity instanceof ServerPlayer player && body() != null) {
					parryUntil = -1;
					Cue.PARRY.play(level, player.getX(), player.getEyeY(), player.getZ(), 1.4f, 0.9f);
					// a parry pays more than letting the blow pass: the string it began is broken, and it is open
					breakChain();
					onParried(body(), player);
					open(body(), PARRY_OPENING);
					// then it strikes back, into the opening (once a tick: a weapon's parry has already countered), and calms its wrath
					Mob struck = body();
					if (struck != null) {
						Guard.counter(player, struck, base);
						BossBalance.calm(struck);
					}
				}
			} else if (dealt > 0) {
				hurt.onHurt(dealt / Math.max(1.0f, entity.getMaxHealth()));
				Mob body = body();
				if (body != null && source.getEntity() == body && entity instanceof ServerPlayer) {
					landed(body, (ServerPlayer) entity, dealt);
				}
			}
			return;
		}
		if (!entity.getUUID().equals(bodyId)) {
			return;
		}
		if (source.getEntity() instanceof Player) {
			lastHurt = tick;
		}
		onHurt(dealt);
		if (!(entity instanceof BossEntity)) {
			model.hurt(entity);
		}
		if (source.getEntity() instanceof ServerPlayer attacker && styles.containsKey(attacker.getUUID())) {
			styles.get(attacker.getUUID()).onHit(attacker, source, dealt, isOpen());
		}
		if (!flies() && HellConfig.get().bossPullsArchers && source.is(DamageTypeTags.IS_PROJECTILE) && source.getEntity() instanceof ServerPlayer archer
				&& archer.distanceTo(entity) > ARCHER_RANGE && tick >= nextPull) {
			nextPull = tick + 160;
			pullIn(archer);
		}
	}

	/** One of the body's blows landed on a fighter: its wrath grows (BossBalance), and some guardians feed on it. */
	private void landed(Mob body, ServerPlayer victim, float dealt) {
		int stacks = BossBalance.landed(body);
		if (stacks >= WRATH_TIP_AT && !wrathTold) {
			wrathTold = true;
			tip("Every blow " + kind.title + " lands makes it angrier and its blows harder (see the angry sparks). Block, parry or roll: a parry calms it at once.");
		}
		onLanded(body, victim, dealt);
	}

	/** A guardian's own answer to landing a blow (Cerberus feeds on it in his last stand). */
	protected void onLanded(Mob body, ServerPlayer victim, float dealt) {
	}

	/** Below a quarter of its health: faster, louder, and its own blow (each fight asks desperate()). */
	private void beginLastStand(Mob body) {
		desperate = true;
		level.playSound(null, body.blockPosition(), HellSounds.BOSS_AWAKEN.value(), SoundSource.HOSTILE, 2.5f, 0.8f);
		BossFx.send(level, ParticleTypes.FLAME, body.getX(), body.getY() + body.getBbHeight() * 0.6, body.getZ(), 120, 1.5, 1.5, 1.5, 0.08);
		ringParticles(ParticleTypes.SOUL_FIRE_FLAME, body.position(), 4.0, 32);
		breakChain();
		int delay = onLastStand(body);
		Runnable announce = () -> {
			declare(lastStandLine());
			for (ServerPlayer p : audience()) {
				Dialogue.notice(p, Component.literal("Last stand! " + lastStandTip()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			}
		};
		if (delay > 0) {
			schedule(delay, announce);
		} else {
			announce.run();
		}
		HellcraftMod.LOGGER.info("Guardian {} makes its last stand", kind.id());
	}

	/** An archer keeping their distance is dragged in, a second after a warning. */
	private void pullIn(ServerPlayer archer) {
		Dialogue.status(archer, Component.literal(kind.title + " is pulling you in for shooting from too far away!")
				.withStyle(kind.color, ChatFormatting.BOLD));
		Feedback.sound(archer, HellSounds.BOSS_WARN.value(), SoundSource.HOSTILE, 1.0f, 0.9f);
		for (int t = 0; t < 20; t += 4) {
			schedule(t, () -> BossFx.send(level, ParticleTypes.REVERSE_PORTAL, archer.getX(), archer.getY() + 1, archer.getZ(), 20, 0.4, 0.8, 0.4, 0.05));
		}
		schedule(20, () -> {
			Mob body = body();
			if (body == null || !archer.isAlive() || !inArena(archer)) {
				return;
			}
			Vec3 to = body.position().subtract(archer.position());
			double flat = Math.sqrt(to.x * to.x + to.z * to.z);
			if (flat < 4.0) {
				return;
			}
			double speed = Math.min(3.0, 0.4 + flat * 0.11);
			archer.setDeltaMovement(to.x / flat * speed, 0.45, to.z / flat * speed);
			Feedback.syncMotion(archer);
			Feedback.sound(archer, HellSounds.BOSS_PULL.value(), SoundSource.HOSTILE, 1.5f, 0.88f);
		});
	}

	/** Anyone standing high above the guardian (a tower, a tree) for three seconds is dragged down beside it. */
	private void watchPerches(Mob body) {
		if (flies() || !HellConfig.get().bossPullsArchers) {
			return;
		}
		for (LivingEntity e : targets()) {
			if (!(e instanceof ServerPlayer p)) {
				continue;
			}
			if (p.getY() < body.getY() + PERCH_HEIGHT) {
				perched.remove(p.getUUID());
				continue;
			}
			int ticks = perched.merge(p.getUUID(), 10, Integer::sum);
			if (ticks == 10) {
				Dialogue.status(p, Component.literal("You're too high up: come down, or " + kind.title + " will drag you down.")
						.withStyle(kind.color, ChatFormatting.BOLD));
			} else if (ticks >= 60) {
				perched.remove(p.getUUID());
				Vec3 side = p.position().subtract(body.position()).multiply(1, 0, 1);
				side = side.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : side.normalize();
				double x = body.getX() + side.x * 4.0;
				double z = body.getZ() + side.z * 4.0;
				BossFx.send(level, ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 40, 0.5, 1, 0.5, 0.1);
				p.teleportTo(x, groundY(x, z), z);
				p.resetFallDistance();
				Feedback.sound(p, HellSounds.BOSS_BANISH.value(), SoundSource.HOSTILE, 1.0f, 0.88f);
				Dialogue.status(p, Component.literal(kind.title + " dragged you down. Fight on the ground!").withStyle(kind.color, ChatFormatting.BOLD));
			}
		}
	}

	void onDeath(LivingEntity entity, DamageSource source) {
		if (done) {
			return;
		}
		StyleMeter fallen = styles.get(entity.getUUID());
		if (fallen != null) {
			fallen.onDeath();
			return;
		}
		if (!entity.getUUID().equals(bodyId)) {
			// one of the guardian's summons, killed by a fighter
			if (entity.entityTags().contains(TAG) && source.getEntity() != null && styles.containsKey(source.getEntity().getUUID())) {
				styles.get(source.getEntity().getUUID()).onCleanup();
			}
			return;
		}
		if (knelt && source.getEntity() instanceof ServerPlayer finisher && styles.containsKey(finisher.getUUID())) {
			// the last blow, struck while it knelt: a feat, and everyone hears who struck it
			styles.get(finisher.getUUID()).onFinishingBlow();
			for (ServerPlayer p : audience()) {
				Dialogue.notice(p, Component.literal(finisher.getGameProfile().name() + " struck the finishing blow.").withStyle(ChatFormatting.GOLD));
			}
		}
		declare(deathLine());
		String rumour = net.thesmallthings.hellcraft.codex.Codex.rumour(kind.id());
		if (rumour != null) {
			declare(rumour);
		}
		BossFx.send(level, BloodAltar.BLOOD, entity.getX(), entity.getY() + 1, entity.getZ(), 80, 1.0, 1.0, 1.0, 0.0);
		// the spoils are personal, and follow each fighter's style: see spoils()
		List<String> names = new ArrayList<>();
		List<ServerPlayer> fighters = new ArrayList<>();
		for (UUID id : participants) {
			ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
			if (p != null) {
				fighters.add(p);
			}
		}
		for (ServerPlayer p : fighters) {
			names.add(p.getGameProfile().name());
			HellState.Soul soul = Hearts.soul(p);
			soul.guardiansSlain++;
			spoils(p, soul);
			HellState.get(level.getServer()).setDirty();
			Journey.award(p, "journey/guardian_" + kind.id());
			if (unbound) {
				Journey.award(p, "journey/unbound");
			}
			onVictor(p);
			LairLifts.announce(p, kind);
			if (rumour != null) {
				MapSync.unlockCodex(p, "emperor");
				MapSync.send(p);
			}
		}
		String who = names.isEmpty() ? "Someone" : String.join(", ", names);
		News.announce(level.getServer(), Component.literal(who + " slew " + kind.title + (unbound ? " Unbound" : "") + ", " + kind.subtitle + ".")
				.withStyle(kind.color, ChatFormatting.BOLD));
		HellcraftMod.LOGGER.info("Guardian slain: {}", kind.id());
		onVictors(fighters);
		net.thesmallthings.hellcraft.blood.Sides.guardianSlain(level.getServer(), fighters, entity.getX(), entity.getZ());
		if (net.thesmallthings.hellcraft.blood.Firsts.claim(level.getServer(), "guardian:" + kind.id(), names, "the first soul to slay " + kind.title)) {
			GuardianManager.carveFirst(level, kind, lairIndex, names);
		}
		end(true);
	}

	/**
	 * One victor's share, straight into their inventory, by their style rank (StyleMeter, Judgement). Every
	 * victory pays fragments by rank, and S or better a treasure roll. Blood Hearts reward firsts and style,
	 * never repetition: the first victory (with a Soul Anchor), the first S and the first SSS against this
	 * guardian, and, once every few hours, a heart for a victory ranked S or better.
	 */
	private void spoils(ServerPlayer player, HellState.Soul soul) {
		HellConfig config = HellConfig.get();
		StyleMeter style = styles.computeIfAbsent(player.getUUID(), id -> new StyleMeter(player));
		Judgement.Grade grade = style.grade();
		BossSpoils.Claim claim = BossSpoils.peek(player, kind.id(), config.guardianSpoilsCooldownMinutes);
		List<String> got = new ArrayList<>();
		int fragments = grade.fragments;
		String note = "";
		if (claim == BossSpoils.Claim.FIRST) {
			BossSpoils.record(player, kind.id());
			fragments += 3;
			BloodItems.give(player, BloodItems.heart(config.guardianHearts));
			BloodItems.give(player, BloodItems.anchor(1));
			got.add(Judgement.hearts(config.guardianHearts, "your first victory"));
			got.add("a Soul Anchor");
		} else if (claim == BossSpoils.Claim.AGAIN && grade.atLeast(Judgement.Grade.S)) {
			BossSpoils.record(player, kind.id());
			BloodItems.give(player, BloodItems.heart(config.guardianRepeatHearts));
			got.add(Judgement.hearts(config.guardianRepeatHearts, "an S or better"));
		} else if (claim == BossSpoils.Claim.AGAIN) {
			note = kind.title + "'s Blood Heart is ready for you: win with an S or better to take it.";
		} else {
			note = kind.title + "'s Blood Heart returns for you in " + Math.max(1, BossSpoils.minutesLeft(player, kind.id(),
					config.guardianSpoilsCooldownMinutes)) + " min (for a victory ranked S or better).";
		}
		int marks = Judgement.marks(soul, kind.id(), grade);
		if (marks > 0) {
			BloodItems.give(player, BloodItems.heart(marks));
			got.add(Judgement.hearts(marks, Judgement.marksReason(grade, marks)));
		}
		BloodItems.give(player, BloodItems.fragment(fragments));
		got.add(0, fragments + " Blood Fragments");
		if (unbound) {
			// the Unbound pay more: twice the fragments, a Blood Heart for the first victory over each, and always a treasure
			String id = kind.id() + "_unbound";
			if (BossSpoils.peek(player, id, config.guardianSpoilsCooldownMinutes) == BossSpoils.Claim.FIRST) {
				BossSpoils.record(player, id);
				BloodItems.give(player, BloodItems.heart(1));
				got.add(Judgement.hearts(1, "your first victory over " + kind.title + " Unbound"));
			}
			BloodItems.give(player, BloodItems.fragment(fragments));
			got.set(0, fragments * 2 + " Blood Fragments");
		}
		if (unbound || grade.atLeast(Judgement.Grade.S) || claim == BossSpoils.Claim.FIRST) {
			Judgement.treasure(player);
			got.add(1, "a treasure roll");
		}
		ResourceKey<Enchantment> book = circleBook(kind);
		if (book != null && config.guardianCircleBooks && grade.atLeast(Judgement.Grade.B)) {
			ItemStack stack = LayerEnchants.book(level, book);
			if (!stack.isEmpty()) {
				BloodItems.give(player, stack);
				got.add("an enchanted book (" + stack.getHoverName().getString() + ")");
			}
		} else if (book != null && config.guardianCircleBooks) {
			note = (note.isEmpty() ? "" : note + " ") + "Win with a B or better and " + kind.title + " also gives you its circle's enchanted book.";
		}
		Judgement.report(player, kind.title, grade, style.summary(), got, style.advice(), note);
	}

	/**
	 * The enchantment of this guardian's circle (tools/gen_enchants.py), whose book every victory ranked B or better
	 * gives, so the books can be farmed; null for a guardian whose circle has none.
	 */
	@Nullable
	static ResourceKey<Enchantment> circleBook(Guardian g) {
		return switch (g) {
			case MINOS -> LayerEnchants.WINDSTEP;
			case PLUTUS -> LayerEnchants.QUICKENING;
			case PHLEGYAS -> LayerEnchants.SIDESTEP;
			case FARINATA -> LayerEnchants.STEADFAST;
			case MINOTAUR -> LayerEnchants.JUDGEMENT;
			default -> null;
		};
	}

	/** Ends the fight; a victory puts the guardian to sleep for a while. */
	void end(boolean won) {
		if (done) {
			return;
		}
		done = true;
		scheduled.clear();
		theme.stopAll();
		if (bodyId != null) {
			BossBalance.forget(bodyId);
		}
		bar.removeAllPlayers();
		styles.values().forEach(StyleMeter::finish);
		model.clear();
		Mob body = body();
		if (body != null && body.isAlive()) {
			body.discard();
		}
		for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(lair).inflate(64), e -> e.entityTags().contains(TAG) && e.isAlive())) {
			if (!(e instanceof LivingEntity le) || !le.isDeadOrDying()) {
				e.discard();
			}
		}
		onEnd(won);
		if (won) {
			HellState state = HellState.get(level.getServer());
			state.guardianNext.put(GuardianManager.restKey(kind, lairIndex), level.getGameTime() + HellConfig.get().guardianRespawnMinutes * 1200L);
			state.setDirty();
		}
		forceLoad(false);
	}

	boolean done() {
		return done;
	}

	boolean owns(UUID id) {
		return id.equals(bodyId) || model.owns(id);
	}

	String status() {
		Mob body = body();
		return kind.id() + ": " + (body == null ? "no body" : String.format(java.util.Locale.ROOT, "%.0f/%.0f hp", body.getHealth(), body.getMaxHealth()))
				+ " tick=" + tick + " participants=" + participants.size() + " lair=" + lair.toShortString();
	}

	// ------------------------------------------------------------------ helpers for the guardians

	@Nullable
	protected Mob body() {
		Entity e = bodyId == null ? null : level.getEntity(bodyId);
		return e instanceof Mob m && m.isAlive() ? m : null;
	}

	protected boolean inArena(Entity e) {
		return inArena(e.getX(), e.getY(), e.getZ());
	}

	boolean inArena(BlockPos pos) {
		return inArena(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
	}

	private boolean inArena(double x, double y, double z) {
		double dx = x - (lair.getX() + 0.5);
		double dz = z - (lair.getZ() + 0.5);
		return dx * dx + dz * dz < ARENA * ARENA && Math.abs(y - lair.getY()) < 24;
	}

	ServerLevel level() {
		return level;
	}

	/**
	 * How much health a guardian has for n fighters, times its own: half as much again for each of the second to fourth,
	 * a third for the fifth to eighth, a quarter for every one after (3.7: a crowd of twenty no longer makes it ten times
	 * as tough, and a guardian beaten by one soul isn't a sponge for the next).
	 */
	public static double crowd(int n) {
		double m = 1.0;
		for (int i = 2; i <= n; i++) {
			m += i <= 4 ? 0.5 : i <= 8 ? 0.35 : 0.25;
		}
		return m;
	}

	/** More fighters walked in than it woke for: its health grows to match, the share already lost kept. */
	private void gather(Mob body) {
		int n = (int) level.players().stream().filter(p -> inArena(p) && !p.isSpectator() && !p.isCreative()).count();
		if (n <= peakFighters || soloHealth <= 0) {
			return;
		}
		peakFighters = n;
		float share = body.getHealth() / body.getMaxHealth();
		setBase(body, Attributes.MAX_HEALTH, soloHealth * crowd(n));
		body.setHealth(share * body.getMaxHealth());
		HellcraftMod.LOGGER.info("Guardian {} gathers strength for {} fighters ({} hp)", kind.id(), n, Math.round(body.getMaxHealth()));
	}

	protected List<ServerPlayer> audience() {
		List<ServerPlayer> out = new ArrayList<>();
		for (ServerPlayer p : level.players()) {
			if (p.distanceToSqr(lair.getX() + 0.5, lair.getY(), lair.getZ() + 0.5) < AUDIENCE * AUDIENCE) {
				out.add(p);
			}
		}
		return out;
	}

	/** Players in the lair worth attacking; if none (tests), any other living thing there. */
	protected List<LivingEntity> targets() {
		List<LivingEntity> players = new ArrayList<>();
		for (ServerPlayer p : level.players()) {
			if (p.isAlive() && !p.isSpectator() && !p.isCreative() && inArena(p)) {
				players.add(p);
			}
		}
		if (!players.isEmpty()) {
			return players;
		}
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(lair).inflate(ARENA),
				e -> e.isAlive() && !e.entityTags().contains(TAG) && !(e instanceof Player) && inArena(e));
	}

	/** Everything near a point that the guardian can hurt (not itself, not its own). */
	protected List<LivingEntity> victims(Vec3 center, double radius) {
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius), e -> e.isAlive()
				&& !e.entityTags().contains(TAG)
				&& !e.isSpectator()
				&& !(e instanceof Player p && p.isCreative())
				&& e.position().distanceToSqr(center) <= radius * radius);
	}

	/** Who stands in the band from c toward angle (radians, atan2(z, x)), reach long, halfWidth either side. */
	protected List<LivingEntity> inBand(Vec3 c, double angle, double reach, double halfWidth) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : victims(c, reach + 1)) {
			Vec3 d = e.position().subtract(c);
			double along = d.x * Math.cos(angle) + d.z * Math.sin(angle);
			double across = Math.abs(-d.x * Math.sin(angle) + d.z * Math.cos(angle));
			if (along > -0.5 && along <= reach && across <= halfWidth + 0.4) {
				out.add(e);
			}
		}
		return out;
	}

	/** Who stands in the wedge from c toward angle, reach long, arc radians either side (anyone right at c too). */
	protected List<LivingEntity> inWedge(Vec3 c, double angle, double reach, double arc) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : victims(c, reach + 0.5)) {
			Vec3 d = e.position().subtract(c);
			if (d.x * d.x + d.z * d.z < 2.0 || Math.abs(wrap(Math.atan2(d.z, d.x) - angle)) <= arc + 0.15) {
				out.add(e);
			}
		}
		return out;
	}

	/** Who stands between two radii of c (measured flat). */
	protected List<LivingEntity> inRing(Vec3 c, double inner, double outer) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : victims(c, outer + 1)) {
			double r = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
			if (r >= inner - 0.3 && r <= outer + 0.3) {
				out.add(e);
			}
		}
		return out;
	}

	/**
	 * Something sweeps right round c (an oar, a tail, flailing arms) between ticks `from` and `to` from now, starting
	 * where `start` points (radians) and turning clockwise seen from above. Each soul between inner and outer is hit
	 * once, as it passes them; with `jumpable`, a soul in the air at that moment is missed.
	 */
	protected void sweepRound(Vec3 c, double start, double inner, double outer, int from, int to, boolean jumpable,
							  Consumer<LivingEntity> hit) {
		Set<UUID> passed = new HashSet<>();
		for (int t = from; t <= to; t++) {
			double before = 2 * Math.PI * Math.max(0, t - 1 - from) / (to - from);
			double now = 2 * Math.PI * (t - from) / (to - from);
			boolean first = t == from;
			schedule(t, () -> {
				for (LivingEntity e : victims(c, outer + 0.5)) {
					Vec3 d = e.position().subtract(c);
					double r = Math.sqrt(d.x * d.x + d.z * d.z);
					if (r < inner - 0.5 || passed.contains(e.getUUID())) {
						continue;
					}
					double needed = positive(start - Math.atan2(d.z, d.x));
					if ((first || needed > before) && needed <= now + 1e-6) {
						passed.add(e.getUUID());
						if (!jumpable || e.onGround()) {
							hit.accept(e);
						}
					}
				}
			});
		}
	}

	/** An angle in [0, 2 PI). */
	protected static double positive(double a) {
		double w = a % (2 * Math.PI);
		return w < 0 ? w + 2 * Math.PI : w;
	}

	protected void schedule(int delay, Runnable action) {
		scheduled.add(new Scheduled(tick + Math.max(0, delay), action));
	}

	private void runScheduled() {
		List<Scheduled> due = new ArrayList<>();
		for (Iterator<Scheduled> it = scheduled.iterator(); it.hasNext(); ) {
			Scheduled s = it.next();
			if (s.at() <= tick) {
				due.add(s);
				it.remove();
			}
		}
		for (Scheduled s : due) {
			try {
				s.action().run();
			} catch (RuntimeException e) {
				HellcraftMod.LOGGER.warn("Guardian action failed", e);
			}
		}
	}

	/** Keeps the guardian from talking over itself (hazard/BossChatter). */
	protected final net.thesmallthings.hellcraft.hazard.BossChatter chatter = new net.thesmallthings.hellcraft.hazard.BossChatter();

	/**
	 * A passing remark with a blow (in the dialogue box of everyone near the lair): only now and then (config
	 * bossChatterSeconds), never queued behind another line; dropped otherwise.
	 */
	protected void say(String line) {
		if (chatter.remark(level.getServer().getTickCount())) {
			speak(line);
		}
	}

	/** A line that always comes: its entrance, a turn of the fight, its fall, or one a mechanic needs read. */
	protected void declare(String line) {
		chatter.declared(level.getServer().getTickCount());
		speak(line);
	}

	private void speak(String line) {
		for (ServerPlayer p : audience()) {
			Dialogue.say(p, kind.title, kind.color, line);
		}
	}

	/** A quick word (the message box's status line) to everyone in the lair: each one once a fight (teach, then test). */
	protected void tip(String text) {
		if (!chatter.firstTime(text)) {
			return;
		}
		for (ServerPlayer p : audience()) {
			Dialogue.status(p, Component.literal(text).withStyle(ChatFormatting.AQUA));
		}
	}

	protected void sound(Holder<net.minecraft.sounds.SoundEvent> sound, float volume, float pitch) {
		for (ServerPlayer p : audience()) {
			Feedback.sound(p, sound, SoundSource.HOSTILE, volume, pitch);
		}
	}

	protected double groundY(double x, double z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
	}

	/** A ring of particles on the ground (a telegraph). */
	protected void ringParticles(ParticleOptions particle, Vec3 center, double radius, int points) {
		for (int i = 0; i < points; i++) {
			double a = i * 2 * Math.PI / points;
			double x = center.x + Math.cos(a) * radius;
			double z = center.z + Math.sin(a) * radius;
			BossFx.send(level, particle, x, groundY(x, z) + 0.15, z, 1, 0, 0, 0, 0);
		}
	}

	/**
	 * A shockwave that rolls out along the ground from {@code center}, one block a tick, up to
	 * {@code maxRadius}. Anyone standing on the ground as it passes is hit; jumping clears it.
	 */
	protected void shockwave(Mob body, Vec3 center, int maxRadius, float damage, ParticleOptions particle) {
		if (!animated(body)) {
			model.pose(body, BossModel.Pose.SLAM);
		}
		Set<UUID> hit = new HashSet<>();
		for (int r = 2; r <= maxRadius; r++) {
			int radius = r;
			schedule(r - 2, () -> {
				ringParticles(particle, center, radius, Math.max(10, (int) (radius * 5)));
				for (LivingEntity e : victims(center, radius + 6)) {
					double d = Math.sqrt((e.getX() - center.x) * (e.getX() - center.x) + (e.getZ() - center.z) * (e.getZ() - center.z));
					if (Math.abs(d - radius) < 0.9 && e.onGround() && hit.add(e.getUUID())) {
						e.hurt(level.damageSources().mobAttack(body), damage);
						e.push(0, 0.5, 0);
						Feedback.syncMotion(e);
					}
				}
			});
		}
	}

	/** Knocks an entity away from a point (players need their motion sent). */
	protected static void fling(LivingEntity e, Vec3 from, double strength, double up) {
		Vec3 away = e.position().subtract(from).multiply(1, 0, 1);
		away = away.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : away.normalize();
		e.push(away.x * strength, up, away.z * strength);
		Feedback.syncMotion(e);
	}

	protected static void setBase(LivingEntity entity, Holder<Attribute> attribute, double value) {
		AttributeInstance instance = entity.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	private void updateBar(Mob body, List<ServerPlayer> watchers) {
		for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) {
			if (!watchers.contains(p)) {
				bar.removePlayer(p);
			}
		}
		for (ServerPlayer p : watchers) {
			bar.addPlayer(p);
		}
		bar.setProgress(Math.max(0.0f, body.getHealth() / body.getMaxHealth()));
	}

	/** A guardian never strays far from its lair. */
	private void leash(Mob body) {
		double dx = body.getX() - (lair.getX() + 0.5);
		double dz = body.getZ() - (lair.getZ() + 0.5);
		if (dx * dx + dz * dz > LEASH * LEASH || body.getY() < lair.getY() - 16 || body.getY() > lair.getY() + 40) {
			BossFx.send(level, ParticleTypes.REVERSE_PORTAL, body.getX(), body.getY() + 1, body.getZ(), 40, 0.5, 1, 0.5, 0.1);
			body.teleportTo(lair.getX() + 0.5, lair.getY(), lair.getZ() + 0.5);
		}
	}

	private void forceLoad(boolean forced) {
		int cx = lair.getX() >> 4;
		int cz = lair.getZ() >> 4;
		for (int x = cx - 2; x <= cx + 2; x++) {
			for (int z = cz - 2; z <= cz + 2; z++) {
				level.setChunkForced(x, z, forced);
			}
		}
	}

	// ------------------------------------------------------------------ turning (real-bodied guardians)

	@Nullable
	protected static LivingEntity nearest(Mob body, List<LivingEntity> targets) {
		LivingEntity best = null;
		double bestD = Double.MAX_VALUE;
		for (LivingEntity e : targets) {
			double d = e.distanceToSqr(body);
			if (d < bestD) {
				bestD = d;
				best = e;
			}
		}
		return best;
	}

	/** Turns him to face someone at once. */
	protected static void face(Mob body, LivingEntity target) {
		float yaw = yawToward(body, target);
		body.setYRot(yaw);
		body.setYBodyRot(yaw);
		body.setYHeadRot(yaw);
	}

	/** Turns him toward someone, at most maxStep degrees this tick. */
	protected static void turnToward(Mob body, LivingEntity target, float maxStep) {
		float want = yawToward(body, target);
		float delta = Mth.wrapDegrees(want - body.getYRot());
		float yaw = body.getYRot() + Maths.clamp(delta, -maxStep, maxStep);
		body.setYRot(yaw);
		body.setYBodyRot(yaw);
		body.setYHeadRot(want);
	}

	protected static float yawToward(Mob body, LivingEntity target) {
		double dx = target.getX() - body.getX();
		double dz = target.getZ() - body.getZ();
		return (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	// ------------------------------------------------------------------ flowing strings of blows

	/** How one blow of a string reaches its victims. */
	protected enum Reach {
		/** A wedge in front of it. */
		CONE,
		/** A circle in front of it, `arc` blocks ahead: a slam. */
		SLAM,
		/** A circle right round it. */
		ROUND,
		/** A wedge behind it: a kick, a tail. It doesn't turn first. */
		BEHIND,
		/** A line in front of it, `arc` blocks to each side. */
		LINE,
		/** A band round it at ankle height, from `arc` out to `reach`: jump it. */
		LOW,
		/** It leaps: a circle where it comes down on someone. */
		LEAP,
		/** Straight lines from it, `fan` of them, `spread` radians apart: stand between them. */
		FAN,
		/** It goes right through whoever is ahead and out past them, `step` blocks beyond; `arc` blocks to each side. */
		PASS
	}

	/** How long a PASS takes to cross its line (ticks). */
	private static final int CROSSING = 7;

	/**
	 * One blow of a string: the events of its animation at which it shows itself and lands, what the danger language calls it,
	 * its reach and half angle (radians; see Reach for the others), its damage, how far it may step to land it, and how hard it
	 * throws whoever it hits (a push below 0 drags them in). `aim` turns it off to one side of its prey (radians, + to its own
	 * right); a `held` blow keeps the way of the one before instead of aiming anew; after its last blow it stands open for
	 * `tired` ticks if that one hit nobody.
	 */
	protected record Blow(Danger.Colour colour, Reach shape, String tell, String hit, double reach, double arc, float damage, double step, double push,
						  double lift, @Nullable Holder<net.minecraft.sounds.SoundEvent> sound, double aim, int fan, double spread, boolean held, int tired) {
		Blow(Danger.Colour colour, Reach shape, String tell, String hit, double reach, double arc, float damage, double step, double push, double lift,
			 @Nullable Holder<net.minecraft.sounds.SoundEvent> sound) {
			this(colour, shape, tell, hit, reach, arc, damage, step, push, lift, sound, 0, 1, 0, false, colour == Danger.Colour.RED ? 24 : 0);
		}

		/** The same blow off to one side of its prey. */
		Blow aimed(double radians) {
			return new Blow(colour, shape, tell, hit, reach, arc, damage, step, push, lift, sound, radians, fan, spread, held, tired);
		}

		/** The same blow along the way of the one before. */
		Blow following() {
			return new Blow(colour, shape, tell, hit, reach, arc, damage, step, push, lift, sound, aim, fan, spread, true, tired);
		}

		/** The same blow, throwing whoever it hits this hard (below 0: dragging them in) and this high. */
		Blow throwing(double push, double lift) {
			return new Blow(colour, shape, tell, hit, reach, arc, damage, step, push, lift, sound, aim, fan, spread, held, tired);
		}

		/** The same blow, leaving it open this long if it hits nobody and nothing follows. */
		Blow tiring(int ticks) {
			return new Blow(colour, shape, tell, hit, reach, arc, damage, step, push, lift, sound, aim, fan, spread, held, ticks);
		}

		/** A cut in front of it that can be blocked and parried; events flash`n` and hit`n`. */
		static Blow cut(int n, double reach, double arc, float damage, double step, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(Danger.Colour.WHITE, Reach.CONE, "flash" + n, "hit" + n, reach, arc, damage, step, 0.5, 0.25, sound);
		}

		/** A heavy blow into the ground ahead of it: get out of the red. */
		static Blow slam(int n, double radius, double ahead, float damage, double step, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(Danger.Colour.RED, Reach.SLAM, "flash" + n, "hit" + n, radius, ahead, damage, step, 1.0, 0.6, sound);
		}

		/** A sweep at ankle height all round it: jump it. */
		static Blow low(int n, double inner, double outer, float damage, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(Danger.Colour.PURPLE, Reach.LOW, "flash" + n, "hit" + n, outer, inner, damage, 0, 0.9, 0.35, sound);
		}

		/** It leaps at someone and comes down in the red circle. */
		static Blow leap(int n, double radius, float damage, double furthest, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(Danger.Colour.RED, Reach.LEAP, "flash" + n, "hit" + n, radius, 4.0, damage, furthest, 1.0, 0.6, sound);
		}

		/** At whoever stands behind it: a red wedge, get out of it. */
		static Blow behind(int n, double reach, double arc, float damage, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(Danger.Colour.RED, Reach.BEHIND, "flash" + n, "hit" + n, reach, arc, damage, 0, 1.3, 0.5, sound);
		}

		/** The one blow of an animation whose events are plain `flash` and `hit`: a white cut in front of it. */
		static Blow single(double reach, double arc, float damage, double step, double push, double lift, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(Danger.Colour.WHITE, Reach.CONE, "flash", "hit", reach, arc, damage, step, push, lift, sound);
		}

		/** A line in front of it: white to block, red to step off. */
		static Blow line(Danger.Colour colour, int n, double reach, double width, float damage, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(colour, Reach.LINE, "flash" + n, "hit" + n, reach, width, damage, 0, 0.5, 0.25, sound);
		}

		/** Red lines spread like a hand's fingers: stand between them. */
		static Blow fan(int n, int lines, double spread, double reach, double width, float damage, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(Danger.Colour.RED, Reach.FAN, "flash" + n, "hit" + n, reach, width, damage, 0, 0.5, 0.25, sound, 0, lines, spread, false, 24);
		}

		/** Everything close round it at once: white to parry, red to get away from. */
		static Blow round(Danger.Colour colour, int n, double radius, float damage, double step, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(colour, Reach.ROUND, "flash" + n, "hit" + n, radius, 0, damage, step, 1.0, 0.5, sound);
		}

		/** It goes through its prey and out `beyond` blocks past it. */
		static Blow pass(Danger.Colour colour, int n, double beyond, double width, float damage, Holder<net.minecraft.sounds.SoundEvent> sound) {
			return new Blow(colour, Reach.PASS, "flash" + n, "hit" + n, 0, width, damage, beyond, 0.8, 0.35, sound);
		}
	}

	/** The body, if this string is still going (not parried, staggered, enraged or dead). */
	@Nullable
	private Mob inFlow(int flow) {
		return flow == flowing && !kneeling() ? body() : null;
	}

	/**
	 * A string of blows in one animation, struck on the move: between blows it turns after its prey, and it steps (or leaps) into
	 * each one, so the string follows whoever backs off. Each mark shows where the blow will land from, and holds from its
	 * `flash` on: from then the boss is committed. Returns when the string is over (its animation's `next`).
	 */
	protected int flow(Mob body, LivingEntity target, BossAnim anim, Blow... blows) {
		body.getNavigation().stop();
		footwork.stop();
		int flow = ++flowing;
		((BossEntity) body).play(anim);
		int over = anim.ticks();
		try {
			over = anim.at("next");
		} catch (RuntimeException e) {
			// no event: the whole animation
		}
		lockedUntil = tick + over;
		int turnFrom = 0;
		double[] angle = new double[1];
		for (int i = 0; i < blows.length; i++) {
			Blow b = blows[i];
			int tell = anim.at(b.tell);
			int hit = anim.at(b.hit);
			for (int t = turnFrom; t < tell && b.shape != Reach.BEHIND && !b.held; t++) {
				schedule(t, () -> {
					Mob m = inFlow(flow);
					LivingEntity prey = m == null ? null : prey(m, target);
					if (prey != null) {
						turnToward(m, prey, 13.0f);
					}
				});
			}
			turnFrom = hit + 1 + (b.shape == Reach.PASS ? CROSSING : 0);
			// where it lands from and, for a pass, where it ends
			Vec3[] at = new Vec3[2];
			double[] way = new double[1];
			boolean last = i == blows.length - 1;
			// come out the other side of someone, it wheels right round to them
			float turn = i > 0 && blows[i - 1].shape == Reach.PASS ? 180.0f : 30.0f;
			schedule(tell, () -> {
				show(flow, b, target, hit - tell, turn, at, angle);
				way[0] = angle[0];
			});
			schedule(hit, () -> land(flow, b, at, way[0], last));
		}
		return over;
	}

	/** Who a string is after: its first target while they are here, or whoever is nearest. */
	@Nullable
	private LivingEntity prey(Mob body, LivingEntity first) {
		return first.isAlive() && !first.isSpectator() && inArena(first) ? first : nearest(body, targets());
	}

	/** A blow of a string shows itself: it commits to a way, steps in, and its mark lies where it will strike. */
	private void show(int flow, Blow b, LivingEntity target, int warn, float turn, Vec3[] at, double[] angle) {
		Mob body = inFlow(flow);
		if (body == null) {
			return;
		}
		LivingEntity prey = prey(body, target);
		if (prey != null && b.shape != Reach.BEHIND && !b.held) {
			turnToward(body, prey, turn);
		}
		if (!b.held) {
			angle[0] = b.shape == Reach.BEHIND ? wrap(Danger.facing(body) + Math.PI) : wrap(Danger.facing(body) + b.aim);
		}
		Vec3 stand = body.position();
		if (prey != null && b.shape == Reach.LEAP) {
			Vec3 way = prey.position().subtract(stand).multiply(1, 0, 1);
			double d = Math.min(b.step, way.length());
			stand = d < 0.5 ? stand : footwork.landing(body, stand.add(way.normalize().scale(d)));
			footwork.glide(body, now(), now() + warn, stand, Math.max(2.5, 1.5 + d * 0.28));
		} else if (b.shape == Reach.PASS) {
			double away = prey == null ? 4 : Math.hypot(prey.getX() - stand.x, prey.getZ() - stand.z);
			at[1] = footwork.reach(body, stand.add(Math.cos(angle[0]) * (away + b.step), 0, Math.sin(angle[0]) * (away + b.step)));
		} else if (prey != null && b.step > 0) {
			// in to where the blow lands best: neither short of them nor on top of them
			double away = Math.hypot(prey.getX() - stand.x, prey.getZ() - stand.z);
			double step = Math.min(b.step, Math.max(0, away - (b.shape == Reach.SLAM ? b.arc : b.reach * 0.55)));
			// (a blow aimed off to one side still steps straight at them)
			double toward = b.held ? angle[0] : Danger.facing(body);
			if (step > 0.3) {
				Vec3 from = stand;
				stand = footwork.reach(body, from.add(Math.cos(toward) * step, 0, Math.sin(toward) * step));
				// something in the way (a brazier, a pillar): round it, one side or the other, and aim from there
				for (int i = 0; i < 4 && !b.held && stand.subtract(from).horizontalDistance() < step * 0.4; i++) {
					double turned = toward + (i % 2 == 0 ? 1 : -1) * (i < 2 ? 0.7 : 1.2);
					Vec3 round = footwork.reach(body, from.add(Math.cos(turned) * step, 0, Math.sin(turned) * step));
					if (round.subtract(from).horizontalDistance() > step * 0.7) {
						stand = round;
						angle[0] = wrap(Math.atan2(prey.getZ() - round.z, prey.getX() - round.x) + b.aim);
					}
				}
				footwork.glide(body, now(), now() + warn * 0.9, stand, 0);
			}
		}
		at[0] = b.shape == Reach.SLAM ? new Vec3(stand.x + Math.cos(angle[0]) * b.arc, stand.y, stand.z + Math.sin(angle[0]) * b.arc) : stand;
		BossEntity boss = (BossEntity) body;
		boss.warn(switch (b.colour) {
			case WHITE -> BossEntity.Warning.WHITE;
			case RED -> BossEntity.Warning.RED;
			case PURPLE -> BossEntity.Warning.PURPLE;
		});
		if (b.colour == Danger.Colour.WHITE) {
			openParry(warn + 3 + (b.shape == Reach.PASS ? CROSSING : 0));
		}
		switch (b.shape) {
			case CONE, BEHIND -> Danger.cone(level, b.colour, at[0], angle[0], b.reach, b.arc, warn);
			case LINE -> Danger.line(level, b.colour, at[0], angle[0], b.reach, b.arc, warn);
			case LOW -> Danger.ring(level, b.colour, at[0], b.arc, b.reach, warn);
			case FAN -> {
				for (int i = 0; i < b.fan; i++) {
					Danger.line(level, b.colour, at[0], angle[0] + finger(b, i), b.reach, b.arc, warn);
				}
			}
			case PASS -> Danger.line(level, b.colour, at[0], angle[0], at[0].distanceTo(at[1]) + 1.5, b.arc, warn);
			default -> Danger.circle(level, b.colour, at[0], b.reach, warn);
		}
	}

	/** Which way line `i` of a FAN lies from its middle. */
	private static double finger(Blow b, int i) {
		return (i - (b.fan - 1) / 2.0) * b.spread;
	}

	/** A blow of a string lands. */
	private void land(int flow, Blow b, Vec3[] where, double angle, boolean last) {
		Mob body = inFlow(flow);
		Vec3 at = where[0];
		if (body == null || at == null) {
			return;
		}
		if (b.sound != null) {
			level.playSound(null, body.blockPosition(), b.sound.value(), SoundSource.HOSTILE, 2.2f, 0.92f + level.getRandom().nextFloat() * 0.1f);
		}
		onBlow(b, at, angle);
		if (b.shape == Reach.PASS) {
			cross(flow, b, where, angle, last);
			return;
		}
		((BossEntity) body).warn(BossEntity.Warning.NONE);
		Collection<LivingEntity> hit = switch (b.shape) {
			case CONE, BEHIND -> inWedge(at, angle, b.reach, b.arc);
			case LINE -> inBand(at, angle, b.reach, b.arc);
			case LOW -> inRing(at, b.arc, b.reach);
			case FAN -> {
				Set<LivingEntity> any = new LinkedHashSet<>();
				for (int i = 0; i < b.fan; i++) {
					any.addAll(inBand(at, angle + finger(b, i), b.reach, b.arc));
				}
				yield any;
			}
			default -> victims(at, b.reach + 0.3);
		};
		boolean landed = false;
		for (LivingEntity e : hit) {
			if (b.shape == Reach.LOW && !e.onGround()) {
				continue;
			}
			landed |= strike(body, b, e, at);
		}
		finish(flow, b, body, last, landed);
	}

	/** One of them is struck by a blow of a string. */
	private boolean strike(Mob body, Blow b, LivingEntity e, Vec3 from) {
		// the quick blows of a string each count: vanilla would let whoever was just hit off the next one
		if (e.getInvulnerableTime() > 10 && e.getLastDamageSource() != null && e.getLastDamageSource().getEntity() == body) {
			e.setInvulnerableTime(10);
		}
		DamageSource source = b.colour == Danger.Colour.WHITE ? level.damageSources().mobAttack(body) : Danger.unblockable(level, body);
		if (e.hurtServer(level, source, b.damage)) {
			fling(e, from, b.push, b.lift);
			return true;
		}
		return false;
	}

	/** After a string's blow: if it was the last, went wide and took all it had, it stands open. */
	private void finish(int flow, Blow b, Mob body, boolean last, boolean landed) {
		// (a string that was blocked in time is another flow by now: it reels already)
		if (flow == flowing && last && !landed && !chaining() && b.tired > 0) {
			open(body, b.tired);
		}
	}

	/** A PASS: it crosses its line, striking whoever it meets on the way, each once. */
	private void cross(int flow, Blow b, Vec3[] where, double angle, boolean last) {
		Mob from = body();
		if (from != null && where[1] != null) {
			footwork.glide(from, now(), now() + CROSSING, where[1], 0);
		}
		Set<UUID> met = new HashSet<>();
		boolean[] landed = new boolean[1];
		for (int t = 0; t <= CROSSING; t++) {
			boolean over = t == CROSSING;
			schedule(t, () -> {
				Mob body = inFlow(flow);
				if (body == null) {
					return;
				}
				double length = where[1] == null ? 4 : where[0].distanceTo(where[1]) + 1.5;
				for (LivingEntity e : inBand(where[0], angle, length, b.arc)) {
					if (e.distanceToSqr(body) < Math.pow(2.0 + body.getBbWidth() / 2, 2) && met.add(e.getUUID())) {
						landed[0] |= strike(body, b, e, body.position());
					}
				}
				if (over) {
					((BossEntity) body).warn(BossEntity.Warning.NONE);
					finish(flow, b, body, last, landed[0]);
				}
			});
		}
	}

	/** A blow of a string is landing, from `at` toward `angle`: for a boss's own sparks and flames. */
	protected void onBlow(Blow blow, Vec3 at, double angle) {
	}

	/** Whether any of them stands at its back, near enough to kick. */
	protected static boolean anyBehind(Mob body, List<LivingEntity> targets, double reach) {
		for (LivingEntity e : targets) {
			if (behind(body, e) && Math.hypot(e.getX() - body.getX(), e.getZ() - body.getZ()) <= reach) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Between blows: comes on until it is `keep` blocks off, then holds there, facing its prey, and circles it one way and the
	 * other (it never just stands). Quicker when its prey is far.
	 */
	protected void prowl(Mob body, LivingEntity prey, double keep) {
		if (footwork.moving()) {
			return;
		}
		double away = Math.hypot(prey.getX() - body.getX(), prey.getZ() - body.getZ());
		if (away > keep + 2.0) {
			footwork.stop();
			body.getNavigation().moveTo(prey, away > 13 ? 1.4 : 1.1);
			return;
		}
		body.getNavigation().stop();
		turnToward(body, prey, 9.0f);
		if (tick >= sideUntil) {
			int was = side;
			side = level.getRandom().nextInt(5) == 0 ? 0 : was == 0 ? (level.getRandom().nextBoolean() ? 1 : -1) : -was;
			sideUntil = tick + (side == 0 ? 12 : 26) + level.getRandom().nextInt(28);
		} else if (side != 0 && !footwork.strafing(now()) && tick % 4 == 0) {
			// it ran out of room that way (or this is the first step)
			side = level.getRandom().nextInt(3) == 0 ? -side : side;
		}
		double angle = Math.atan2(prey.getZ() - body.getZ(), prey.getX() - body.getX());
		double in = Maths.clamp((away - keep) * 0.05, -0.08, 0.08);
		double round = side * 0.09;
		footwork.strafe(Math.cos(angle) * in - Math.sin(angle) * round, Math.sin(angle) * in + Math.cos(angle) * round, now() + 1.6);
	}

	/** Its hop out of reach (an animation with a `land` event), or null if it stands its ground. */
	@Nullable
	protected BossAnim hop() {
		return null;
	}

	/**
	 * Hemmed in (struck again and again while between blows), it springs clear, back or to one side, and from act II comes
	 * straight back at whoever drove it off. Never mid-blow or while it is open, so it takes no opening away. Returns true if it did.
	 */
	protected boolean hopClear(Mob body, LivingEntity prey) {
		BossAnim hop = hop();
		if (hop == null || tick < nextHop || isOpen() || holdsBack() || chaining() || footwork.moving() || tick - pressedAt > 6
				|| pressure < (act() == 1 ? 4 : 3) || prey.distanceTo(body) > 6 + body.getBbWidth()) {
			return false;
		}
		pressure = 0;
		double back = Math.atan2(body.getZ() - prey.getZ(), body.getX() - prey.getX());
		double turn = act() == 1 ? 0 : (level.getRandom().nextBoolean() ? 1 : -1) * (0.5 + level.getRandom().nextDouble() * 0.7);
		Vec3 to = footwork.reach(body, body.position().add(Math.cos(back + turn) * 5.5, 0, Math.sin(back + turn) * 5.5));
		if (to.distanceTo(body.position()) < 2) {
			return false;
		}
		int land = hop.at("land");
		nextHop = tick + (act() == 1 ? 200 : act() == 2 ? 140 : 100);
		lockedUntil = tick + hop.ticks();
		face(body, prey);
		((BossEntity) body).play(hop);
		footwork.glide(body, now() + 2, now() + land, to, 1.1);
		level.playSound(null, body.blockPosition(), HellSounds.IMPACT_SMASH.value(), SoundSource.HOSTILE, 0.5f, 1.3f);
		cooldown = act() == 1 ? Math.max(cooldown, hop.ticks() + 6) : hop.ticks() + 2;
		return true;
	}

	/** Whether someone stands behind it (more than about 110 degrees off the way it faces). */
	protected static boolean behind(Mob body, LivingEntity e) {
		return Math.abs(wrap(Math.atan2(e.getZ() - body.getZ(), e.getX() - body.getX()) - Danger.facing(body))) > 1.9;
	}

	/** An angle in (-PI, PI]. */
	protected static double wrap(double a) {
		return Math.atan2(Math.sin(a), Math.cos(a));
	}
}
