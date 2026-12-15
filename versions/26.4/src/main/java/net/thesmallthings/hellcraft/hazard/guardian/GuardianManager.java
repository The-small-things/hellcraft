package net.thesmallthings.hellcraft.hazard.guardian;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.util.Inscriptions;
import net.thesmallthings.hellcraft.util.Replay;
import net.thesmallthings.hellcraft.world.Fen;
import net.thesmallthings.hellcraft.world.ForgeGeometry;
import net.thesmallthings.hellcraft.world.GreatForge;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.Paradiso;
import net.thesmallthings.hellcraft.world.ParadisoGeometry;
import net.thesmallthings.hellcraft.world.VulcanForges;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Wakes the circle guardians when someone walks into a lair, runs their fights, and builds the lairs
 * (a ring of soul-fire braziers and glowing words naming it) once per world.
 */
public final class GuardianManager {
	private GuardianManager() {
	}

	private static final double TRIGGER = 16.0;
	/**
	 * The fights going on: each guardian can be awake in several of its lairs at once (3.7, for a server of 50 to 100
	 * players: a crowd beating it in one quarter of Hell doesn't put it to sleep in the others).
	 */
	private static final List<GuardianFight> FIGHTS = new ArrayList<>();
	private static final List<Entity> STRAYS = new ArrayList<>();
	private static int ticks;

	public static boolean isGuardian(Entity entity) {
		return entity.entityTags().contains(GuardianFight.TAG);
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			for (GuardianFight f : FIGHTS) {
				if (!f.allowDamage(entity, source)) {
					return false;
				}
			}
			return true;
		});
		// the finishing blow: a guardian's first fatal blow leaves it kneeling instead (GuardianFight.allowDeath)
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			for (GuardianFight f : FIGHTS) {
				if (!f.allowDeath(entity, source)) {
					return false;
				}
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			for (GuardianFight f : new ArrayList<>(FIGHTS)) {
				f.afterDamage(entity, source, base, taken, blocked);
			}
		});
		// no towers or walls in a lair while its guardian is awake
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (world.isClientSide() || !HellConfig.get().bossNoBuilding || player.isCreative()
					|| !(player.getItemInHand(hand).getItem() instanceof BlockItem)) {
				return InteractionResult.PASS;
			}
			for (GuardianFight f : FIGHTS) {
				if (f.level() == world && !f.done() && (f.inArena(player) || f.inArena(hit.getBlockPos()))) {
					if (player instanceof ServerPlayer sp) {
						Dialogue.status(sp, Component.literal("You can't build in a guardian's lair while it's awake.").withStyle(ChatFormatting.AQUA));
						sp.containerMenu.sendAllDataToRemote();
					}
					return InteractionResult.FAIL;
				}
			}
			return InteractionResult.PASS;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			for (GuardianFight f : new ArrayList<>(FIGHTS)) {
				f.onDeath(entity, source);
			}
		});
		// a guardian body or model left over from a restart belongs to no fight: it goes (a tick later,
		// once a fresh body's fight has recorded it)
		ServerEntityEvents.ENTITY_LOAD.register(Replay.load((entity, level) -> {
			if (entity.entityTags().contains(GuardianFight.TAG + "_body") || entity.entityTags().contains(GuardianFight.TAG + "_model")) {
				STRAYS.add(entity);
			}
		}));
		ServerLifecycleEvents.SERVER_STARTED.register(Replay.started(GuardianManager::buildLairs));
		ServerLifecycleEvents.SERVER_STOPPING.register(Replay.stopping(server -> {
			for (GuardianFight f : FIGHTS) {
				f.end(false);
			}
			FIGHTS.clear();
		}));
	}

	public static void tick(MinecraftServer server) {
		if (!STRAYS.isEmpty()) {
			for (Entity e : STRAYS) {
				boolean owned = FIGHTS.stream().anyMatch(f -> f.owns(e.getUUID()));
				if (!owned) {
					e.discard();
				}
			}
			STRAYS.clear();
		}
		for (GuardianFight f : new ArrayList<>(FIGHTS)) {
			f.tick();
		}
		FIGHTS.removeIf(GuardianFight::done);
		if (++ticks % 20 != 0 || !HellConfig.get().guardians) {
			return;
		}
		ServerLevel level = server.overworld();
		if (!HellWorldgen.isInferno(level)) {
			return;
		}
		for (Guardian g : Guardian.values()) {
			if (g.offMap()) {
				continue;
			}
			// Phlegyas also comes to his first landing when the east watchtower's twin beacons are lit
			if (g.wakesByBeacon() && !awake(g, 0) && !resting(level, g, 0) && Fen.beaconsLit(level, 0)) {
				start(level, g, 0, false);
			}
			// it wakes in whichever of its lairs someone walks into, each lair on its own
			lairs:
			for (int k = 0; k < g.lairs(); k++) {
				if (awake(g, k) || resting(level, g, k)) {
					continue;
				}
				BlockPos column = g.lairColumn(k);
				for (ServerPlayer p : level.players()) {
					double dx = p.getX() - (column.getX() + 0.5);
					double dz = p.getZ() - (column.getZ() + 0.5);
					if (!p.isSpectator() && !p.isCreative() && dx * dx + dz * dz < TRIGGER * TRIGGER) {
						start(level, g, k, false);
						break lairs;
					}
				}
			}
		}
		// Vulcan, at the Great Forge of Dis and in his forges throughout the Nether (VulcanForges), each lair on its own
		ServerLevel nether = GreatForge.nether(server);
		if (nether != null) {
			for (ServerPlayer p : nether.players()) {
				if (p.isSpectator() || p.isCreative()) {
					continue;
				}
				int k = ForgeGeometry.nearestVulcanForge(p.getX(), p.getZ());
				BlockPos c = VulcanForges.centre(nether, k);
				if (c == null || awake(Guardian.VULCAN, k) || p.distanceToSqr(c.getX() + 0.5, c.getY(), c.getZ() + 0.5) >= TRIGGER * TRIGGER
						|| resting(nether, Guardian.VULCAN, k) || !VulcanForges.stands(nether, k)) {
					continue;
				}
				start(nether, Guardian.VULCAN, k, false);
			}
		}
		// the Seraph, on the Primum Mobile's floor in Paradiso
		ServerLevel paradiso = Paradiso.level(server);
		if (paradiso != null && !awake(Guardian.SERAPH) && !resting(paradiso, Guardian.SERAPH, 0)) {
			BlockPos c = lair(paradiso, Guardian.SERAPH, 0);
			for (ServerPlayer p : paradiso.players()) {
				if (!p.isSpectator() && !p.isCreative() && p.distanceToSqr(c.getX() + 0.5, c.getY(), c.getZ() + 0.5) < TRIGGER * TRIGGER) {
					start(paradiso, Guardian.SERAPH, 0, false);
					break;
				}
			}
		}
	}

	/** Lair k's centre, on the ground (Vulcan's is the Great Forge, the Seraph's the Primum Mobile's island). */
	public static BlockPos lair(ServerLevel level, Guardian g, int k) {
		if (g.inNether()) {
			BlockPos c = VulcanForges.centre(level, k);
			return c != null ? c : GreatForge.center();
		}
		if (g.inParadiso()) {
			double[] c = ParadisoGeometry.centre(ParadisoGeometry.Sphere.PRIMUM_MOBILE);
			return BlockPos.containing(c[0], ParadisoGeometry.topY(ParadisoGeometry.Sphere.PRIMUM_MOBILE) + 1, c[1]);
		}
		BlockPos column = g.lairColumn(k);
		level.getChunk(column.getX() >> 4, column.getZ() >> 4);
		return new BlockPos(column.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()), column.getZ());
	}

	private static void start(ServerLevel level, Guardian g, int k, boolean debug) {
		start(level, g, k, debug, false);
	}

	private static void start(ServerLevel level, Guardian g, int k, boolean debug, boolean unbound) {
		GuardianFight fight = g.factory.apply(new GuardianContext(level, g, lair(level, g, k), k, debug));
		fight.forceUnbound = unbound;
		FIGHTS.add(fight);
		fight.start();
	}

	// ------------------------------------------------------------------ commands

	/** Wakes a guardian in its first lair (for tests). */
	public static String summon(MinecraftServer server, Guardian g) {
		return summon(server, g, 0);
	}

	/** Wakes a guardian in lair k (the nearest to whoever asked, from the command). */
	public static String summon(MinecraftServer server, Guardian g, int k) {
		return summon(server, g, k, false);
	}

	/** Wakes a guardian in lair k, Unbound if asked (as if a soul who has beaten Lucifer had walked in). */
	public static String summon(MinecraftServer server, Guardian g, int k, boolean unbound) {
		int lair = g.inNether() ? (ForgeGeometry.vulcanForge(k) != null ? k : 0) : g.offMap() ? 0 : Math.max(0, Math.min(g.lairs() - 1, k));
		if (awake(g, lair)) {
			return g.title + " is already awake" + (g.inParadiso() || g.inNether() && lair == 0 ? "." : g.inNether() ? " in that forge." : " in lair " + (lair + 1) + ".");
		}
		ServerLevel level = g.inNether() ? GreatForge.nether(server) : g.inParadiso() ? Paradiso.level(server) : server.overworld();
		if (g.inNether()) {
			if (level == null) {
				return "This server has no Nether.";
			}
			VulcanForges.ensure(server, lair);
		} else if (g.inParadiso()) {
			if (level == null) {
				return "This world has no Paradiso.";
			}
			BlockPos c = lair(level, g, 0);
			level.getChunk(c.getX() >> 4, c.getZ() >> 4);
		} else if (!HellWorldgen.isInferno(level)) {
			return "This world is not an Inferno world.";
		}
		start(level, g, lair, true, unbound);
		return g.title + (unbound ? " Unbound" : "") + " awakens at " + lair(level, g, lair).toShortString() + ".";
	}

	/** A fighter's blow at a guardian: harder while it is open (GuardianFight.open; from BossRules.adjust). */
	public static float bossDamageTaken(net.minecraft.world.entity.LivingEntity victim, net.minecraft.world.entity.player.Player attacker, float amount) {
		for (GuardianFight f : FIGHTS) {
			amount = f.damageTaken(victim, attacker, amount);
		}
		return amount;
	}

	/** A blow passed through this player's dodge roll: style, if they're in a guardian's fight. */
	public static void dodged(ServerPlayer player) {
		for (GuardianFight f : FIGHTS) {
			f.dodged(player);
		}
	}

	/** True while this guardian is awake in any of its lairs. */
	public static boolean awake(Guardian g) {
		return first(g) != null;
	}

	/** True while this guardian is awake in lair k. */
	public static boolean awake(Guardian g, int k) {
		return fight(g, k) != null;
	}

	@org.jetbrains.annotations.Nullable
	private static GuardianFight fight(Guardian g, int k) {
		for (GuardianFight f : FIGHTS) {
			if (f.kind == g && f.lairIndex == k && !f.done()) {
				return f;
			}
		}
		return null;
	}

	/** This guardian's first fight going on (for the test commands), or null. */
	@org.jetbrains.annotations.Nullable
	private static GuardianFight first(Guardian g) {
		for (GuardianFight f : FIGHTS) {
			if (f.kind == g && !f.done()) {
				return f;
			}
		}
		return null;
	}

	/** The key of lair k's rest in HellState.guardianNext. */
	static String restKey(Guardian g, int k) {
		return g.id() + "#" + k;
	}

	/** True while this player stands in the arena of a guardian that is awake (any realm: Vulcan's, the Seraph's too). */
	public static boolean fighting(ServerPlayer player) {
		for (GuardianFight f : FIGHTS) {
			if (f.level == player.level() && !f.done() && f.inArena(player)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Ends the rest of a beaten boss at once ("all", a guardian's id, or "lucifer"): each of its lairs can wake again the
	 * moment a fighter walks in, instead of after guardianRespawnMinutes (or Lucifer's luciferCooldownMinutes). A fight
	 * going on is left alone. For /hellcraft boss respawn.
	 */
	public static String respawn(MinecraftServer server, String which) {
		HellState state = HellState.get(server);
		long now = server.overworld().getGameTime();
		boolean all = which.equalsIgnoreCase("all");
		Guardian only = all ? null : Guardian.byId(which.toLowerCase(java.util.Locale.ROOT));
		boolean lucifer = all || which.equalsIgnoreCase("lucifer");
		if (!all && only == null && !lucifer) {
			return "Unknown boss \"" + which + "\". Try: all, lucifer, " + java.util.Arrays.stream(Guardian.values()).map(Guardian::id)
					.collect(java.util.stream.Collectors.joining(", ")) + ".";
		}
		List<String> woken = new ArrayList<>();
		for (Guardian g : Guardian.values()) {
			if (!all && g != only) {
				continue;
			}
			int lairs = 0;
			for (java.util.Iterator<Map.Entry<String, Long>> it = state.guardianNext.entrySet().iterator(); it.hasNext(); ) {
				Map.Entry<String, Long> e = it.next();
				if (e.getKey().startsWith(g.id() + "#")) {
					it.remove();
					lairs++;
				}
			}
			if (lairs > 0) {
				woken.add(g.title + (lairs > 1 ? " (" + lairs + " lairs)" : ""));
			}
		}
		if (lucifer && state.luciferNextSpawn > now) {
			woken.add("Lucifer");
		}
		if (lucifer) {
			state.luciferNextSpawn = 0;
		}
		state.setDirty();
		HellcraftMod.LOGGER.info("Boss respawn ({}): {}", which, woken.isEmpty() ? "none were resting" : String.join(", ", woken));
		if (woken.isEmpty()) {
			return (all ? "No boss" : only != null ? only.title : "Lucifer") + " was resting: "
					+ (all ? "every one" : "it") + " can already be fought.";
		}
		return "Back now, ready to wake when someone walks into the lair: " + String.join(", ", woken) + ".";
	}

	/**
	 * /hellcraft debug parry <guardian>: a stand-in player beside the awake guardian parries a 10-damage blow, just after
	 * striking it (its hurt cooldown running), and the counter must still take a boss-sized share of its health.
	 */
	public static String parryTest(Guardian g) {
		GuardianFight f = first(g);
		Mob body = f == null ? null : f.body();
		if (body == null) {
			return g.title + " is not awake.";
		}
		net.fabricmc.fabric.api.entity.FakePlayer fake = net.fabricmc.fabric.api.entity.FakePlayer.get(f.level);
		fake.setPos(body.getX(), body.getY(), body.getZ());
		float expected = net.thesmallthings.hellcraft.combat.Guard.counterDamage(fake, body, 10.0f);
		body.setInvulnerableTime(20);
		float before = body.getHealth();
		net.thesmallthings.hellcraft.combat.Guard.counter(fake, body, 10.0f);
		float lost = before - body.getHealth();
		boolean ok = lost >= expected * 0.5f && expected >= body.getMaxHealth() * HellConfig.get().parryBossHealthShare;
		return "Parry test " + (ok ? "OK" : "FAILED") + ": " + g.title + " lost " + Math.round(lost) + " of " + Math.round(before)
				+ " (counter " + Math.round(expected) + " before its rules)";
	}

	/** How long each resting boss still sleeps, for /hellcraft boss list. */
	public static String resting(MinecraftServer server) {
		HellState state = HellState.get(server);
		StringBuilder out = new StringBuilder();
		for (Guardian g : Guardian.values()) {
			ServerLevel level = g.inNether() ? GreatForge.nether(server) : g.inParadiso() ? Paradiso.level(server) : server.overworld();
			long now = level == null ? server.overworld().getGameTime() : level.getGameTime();
			for (Map.Entry<String, Long> e : new java.util.TreeMap<>(state.guardianNext).entrySet()) {
				if (e.getKey().startsWith(g.id() + "#") && e.getValue() > now) {
					String lair = e.getKey().substring(g.id().length() + 1);
					out.append(out.isEmpty() ? "" : "\n").append(g.title).append(", lair ").append(Integer.parseInt(lair) + 1).append(": ")
							.append(Math.max(1, (e.getValue() - now + 1199) / 1200)).append(" min");
				}
			}
		}
		long now = server.overworld().getGameTime();
		if (state.luciferNextSpawn > now) {
			out.append(out.isEmpty() ? "" : "\n").append("Lucifer: ").append(Math.max(1, (state.luciferNextSpawn - now + 1199) / 1200)).append(" min");
		}
		return out.isEmpty() ? "No boss is resting." : "Resting (use /hellcraft boss respawn <boss|all> to bring them back now):\n" + out;
	}

	/** True while this guardian sleeps in lair k after being beaten there. */
	public static boolean resting(ServerLevel level, Guardian g, int k) {
		return level.getGameTime() < HellState.get(level.getServer()).guardianNext.getOrDefault(restKey(g, k), 0L);
	}

	public static String slay(Guardian g) {
		GuardianFight f = first(g);
		if (f == null) {
			return g.title + " is not awake.";
		}
		f.slay();
		return g.title + " is slain.";
	}

	public static String stop(Guardian g) {
		GuardianFight f = first(g);
		if (f == null) {
			return g.title + " is not awake.";
		}
		FIGHTS.remove(f);
		f.end(false);
		return g.title + " sleeps again.";
	}

	public static String status(Guardian g) {
		GuardianFight f = first(g);
		return f == null ? g.title + " is not awake." : f.status();
	}

	public static String attack(Guardian g, String attack) {
		GuardianFight f = first(g);
		if (f == null) {
			return g.title + " is not awake.";
		}
		return f.forceAttack(attack) ? g.title + " uses " + attack + "." : g.title + " can't use " + attack + " now (attacks: " + String.join(", ", f.attacks()) + ").";
	}

	// ------------------------------------------------------------------ the lairs

	/** Named by the first: words beside lair k's own, naming the first to slay its guardian. */
	static void carveFirst(ServerLevel level, Guardian g, int k, List<String> names) {
		if (g.offMap()) {
			return;
		}
		BlockPos c = lair(level, g, k);
		double out = Math.atan2(c.getZ(), c.getX());
		// two blocks to the side of the lair's own words, which stand 17 out on the side facing out of Hell
		int sx = c.getX() + (int) Math.round(Math.cos(out) * 17 - Math.sin(out) * 2);
		int sz = c.getZ() + (int) Math.round(Math.sin(out) * 17 + Math.cos(out) * 2);
		level.getChunk(sx >> 4, sz >> 4);
		int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
		String first = names.getFirst();
		String rest = names.size() > 1 ? (names.size() == 2 ? names.get(1) : "and " + (names.size() - 1) + " more") : "";
		Inscriptions.carve(level, new BlockPos(sx, sy, sz), List.of(
				Component.literal("FIRST TO SLAY " + g.title.toUpperCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
				Component.literal(first),
				Component.literal(rest)));
		HellcraftMod.LOGGER.info("Carved the first to slay {} at {} {} {}", g.id(), sx, sy, sz);
	}

	/** A ring of soul-fire braziers round each lair, and words beside it, once per world. */
	private static void buildLairs(MinecraftServer server) {
		ServerLevel level = server.overworld();
		HellState state = HellState.get(server);
		if (!HellWorldgen.isInferno(level) || (state.lairsBuilt && state.moreLairsBuilt)) {
			return;
		}
		for (Guardian g : Guardian.values()) {
			// (a world built when each guardian had one lair gets the others now)
			for (int k = state.lairsBuilt ? 1 : 0; k < g.lairs(); k++) {
				buildLair(level, g, k);
			}
		}
		state.lairsBuilt = true;
		state.moreLairsBuilt = true;
		state.setDirty();
	}

	private static void buildLair(ServerLevel level, Guardian g, int k) {
		BlockPos c = lair(level, g, k);
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4;
			int x = c.getX() + (int) Math.round(Math.cos(a) * 14);
			int z = c.getZ() + (int) Math.round(Math.sin(a) * 14);
			level.getChunk(x >> 4, z >> 4);
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			level.setBlock(new BlockPos(x, y, z), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
			level.setBlock(new BlockPos(x, y + 1, z), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
			level.setBlock(new BlockPos(x, y + 2, z), Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true), 3);
		}
		// words just outside the ring, on the side facing out of Hell (the way most come from)
		double out = Math.atan2(c.getZ(), c.getX());
		int sx = c.getX() + (int) Math.round(Math.cos(out) * 17);
		int sz = c.getZ() + (int) Math.round(Math.sin(out) * 17);
		level.getChunk(sx >> 4, sz >> 4);
		int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
		Inscriptions.carve(level, new BlockPos(sx, sy, sz), 1.9, 1.5f, List.of(
				Component.literal(g.title.toUpperCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.BOLD),
				Component.literal(g.subtitle).withStyle(ChatFormatting.ITALIC),
				Component.literal("Lair " + (k + 1) + " of " + g.lairs() + ". Step inside the ring of fire to wake it.")));
		HellcraftMod.LOGGER.info("Lair {} of {} at {}", k + 1, g.id(), c.toShortString());
	}
}
