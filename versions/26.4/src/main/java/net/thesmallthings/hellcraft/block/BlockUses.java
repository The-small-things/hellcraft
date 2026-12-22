package net.thesmallthings.hellcraft.block;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.thesmallthings.hellcraft.blood.HellItems;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.hazard.guardian.GuardianManager;
import net.thesmallthings.hellcraft.hazard.lucifer.LuciferManager;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Replay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the 3.7 blocks do beyond their own classes: the Vigil Brazier's fuel and its ring free of monsters, the Bell of
 * Judgement's ring. Lit braziers are kept in memory per dimension ({@link #lit}): added when fed and on their random and
 * scheduled ticks, dropped when they go out or are found gone, so a restart forgets them only until their next tick.
 */
public final class BlockUses {
	private BlockUses() {
	}

	private static final Map<ResourceKey<Level>, Set<Long>> LIT = new HashMap<>();
	private static final Map<String, Long> BELL_READY = new HashMap<>();
	private static final List<Entity> SNUFFED = new ArrayList<>();

	/** Whether a right-click on this block is the brazier's or the bell's, rather than the held item's; asked on both sides. */
	public static boolean takesClick(Player player, BlockState state) {
		ItemStack held = player.getMainHandItem();
		if (state.is(HellBlocks.VIGIL_BRAZIER)) {
			return !player.isShiftKeyDown() || held.is(HellItems.BLOOD_FRAGMENT);
		}
		return state.is(HellBlocks.JUDGEMENT_BELL) && (!player.isShiftKeyDown() || held.isEmpty());
	}

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() && hand == InteractionHand.MAIN_HAND && !player.isSpectator() && takesClick(player, level.getBlockState(hit.getBlockPos()))) {
				// taken on the client too: otherwise the click goes on to place the block or use the item in hand
				return InteractionResult.SUCCESS;
			}
			if (!(level instanceof ServerLevel server) || hand != InteractionHand.MAIN_HAND || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			BlockPos pos = hit.getBlockPos();
			BlockState state = level.getBlockState(pos);
			if (state.is(HellBlocks.VIGIL_BRAZIER)) {
				ItemStack held = player.getItemInHand(hand);
				if (!held.is(HellItems.BLOOD_FRAGMENT)) {
					if (player instanceof ServerPlayer sp && takesClick(player, state)) {
						int fuel = state.getValue(VigilBrazierBlock.FUEL);
						Dialogue.status(sp, Component.literal(state.getValue(VigilBrazierBlock.LIT)
								? "Burning: about " + fuel * HellConfig.get().brazierMinutes + " min of fuel left. No monster appears within "
										+ HellConfig.get().brazierRadius + " blocks while it burns."
								: "Feed it Blood Fragments to light it: no monster appears within " + HellConfig.get().brazierRadius + " blocks while it burns.")
								.withStyle(ChatFormatting.GOLD));
						return InteractionResult.SUCCESS;
					}
					return InteractionResult.PASS;
				}
				if (feed(server, pos, state)) {
					if (!player.isCreative()) {
						held.shrink(1);
					}
					return InteractionResult.SUCCESS;
				}
				if (player instanceof ServerPlayer sp) {
					Dialogue.status(sp, Component.literal("The brazier is full: it holds " + VigilBrazierBlock.MAX_FUEL + " fragments.").withStyle(ChatFormatting.GRAY));
				}
				return InteractionResult.SUCCESS;
			}
			if (state.is(HellBlocks.JUDGEMENT_BELL) && takesClick(player, state)) {
				int found = ring(server, pos, player);
				if (player instanceof ServerPlayer sp) {
					Dialogue.status(sp, Component.literal(found < 0 ? "The bell is still humming: it rings again in " + bellWait(server, pos) + " s."
							: found == 0 ? "The bell rings out: nothing hidden within " + HellConfig.get().bellRadius + " blocks."
									: "The bell rings out: " + found + " hidden thing" + (found == 1 ? "" : "s") + " shown for 10 s.")
							.withStyle(found < 0 ? ChatFormatting.GRAY : ChatFormatting.GOLD));
				}
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
		ServerEntityEvents.ENTITY_LOAD.register(Replay.load((entity, level) -> {
			if (entity instanceof Enemy && entity instanceof Mob mob && !mob.isPersistenceRequired() && !entity.hasCustomName()
					&& !GuardianManager.isGuardian(entity) && !LuciferManager.isLucifer(entity) && guarded(level, entity.blockPosition())) {
				SNUFFED.add(entity);
			}
		}));
		ServerTickEvents.END_SERVER_TICK.register(Replay.tick(server -> {
			if (!SNUFFED.isEmpty()) {
				for (Entity e : SNUFFED) {
					e.discard();
				}
				SNUFFED.clear();
			}
		}));
	}

	/** Ticks a Blood Fragment burns. */
	static int fuelTicks() {
		return Math.max(1, HellConfig.get().brazierMinutes) * 1200;
	}

	/** Adds a fragment's fuel and lights it. False when it's full. */
	public static boolean feed(ServerLevel level, BlockPos pos, BlockState state) {
		int fuel = state.getValue(VigilBrazierBlock.FUEL);
		if (fuel >= VigilBrazierBlock.MAX_FUEL) {
			return false;
		}
		level.setBlock(pos, state.setValue(VigilBrazierBlock.LIT, true).setValue(VigilBrazierBlock.FUEL, fuel + 1), Block.UPDATE_ALL);
		// a tick already waiting for this brazier keeps its time (the game keeps one per block)
		level.scheduleTick(pos, state.getBlock(), fuelTicks());
		lit(level, pos);
		level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 12, 0.2, 0.2, 0.2, 0.03);
		level.playSound(null, pos, HellSounds.BLOOD_CANDLE.value(), SoundSource.BLOCKS, 0.8f, 0.9f);
		return true;
	}

	static void lit(ServerLevel level, BlockPos pos) {
		LIT.computeIfAbsent(level.dimension(), k -> new HashSet<>()).add(pos.asLong());
	}

	static void out(ServerLevel level, BlockPos pos) {
		Set<Long> set = LIT.get(level.dimension());
		if (set != null) {
			set.remove(pos.asLong());
		}
	}

	/** True within the ring of a lit Vigil Brazier: monsters don't appear there. */
	public static boolean guarded(ServerLevel level, BlockPos pos) {
		Set<Long> set = LIT.get(level.dimension());
		if (set == null || set.isEmpty()) {
			return false;
		}
		int r = HellConfig.get().brazierRadius;
		long r2 = (long) r * r;
		for (Iterator<Long> it = set.iterator(); it.hasNext(); ) {
			BlockPos b = BlockPos.of(it.next());
			if (b.distSqr(pos) > r2) {
				continue;
			}
			if (level.isLoaded(b)) {
				BlockState state = level.getBlockState(b);
				if (!state.is(HellBlocks.VIGIL_BRAZIER) || !state.getValue(VigilBrazierBlock.LIT)) {
					it.remove();
					continue;
				}
			}
			return true;
		}
		return false;
	}

	private static String bellKey(ServerLevel level, BlockPos pos) {
		return level.dimension().identifier() + " " + pos.asLong();
	}

	private static long bellWait(ServerLevel level, BlockPos pos) {
		long now = level.getServer().overworld().getGameTime();
		return Math.max(0, (BELL_READY.getOrDefault(bellKey(level, pos), 0L) - now + 19) / 20);
	}

	/**
	 * Rings a Bell of Judgement: everything invisible within the radius glows for ten seconds. Returns how many, or -1 while
	 * it's still humming from the last ring.
	 */
	public static int ring(ServerLevel level, BlockPos pos, Player ringer) {
		if (bellWait(level, pos) > 0) {
			return -1;
		}
		HellConfig config = HellConfig.get();
		BELL_READY.put(bellKey(level, pos), level.getServer().overworld().getGameTime() + config.bellCooldownSeconds * 20L);
		level.playSound(null, pos, HellSounds.WORLD_FERRY_BELL.value(), SoundSource.BLOCKS, 2.0f, 0.8f);
		level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 16, 0.4, 0.4, 0.4, 0.05);
		int r = config.bellRadius;
		int found = 0;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(r), e -> e.isAlive() && e != ringer
				&& e.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= (double) r * r)) {
			if (e.isInvisible() || e.hasEffect(MobEffects.INVISIBILITY)) {
				e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
				found++;
			}
		}
		return found;
	}

	/** For the smoke test: a brazier fed and its ring, a vent's throw, a snare sprung and a bell rung, high in the sky. */
	public static String selfTest(MinecraftServer server) {
		ServerLevel level = server.overworld();
		BlockPos base = new BlockPos(40, level.getMaxY() - 12, 40);
		level.getChunk(base.getX() >> 4, base.getZ() >> 4);
		level.setBlock(base, HellBlocks.VIGIL_BRAZIER.defaultBlockState(), Block.UPDATE_ALL);
		boolean fed = feed(level, base, level.getBlockState(base));
		boolean near = guarded(level, base.offset(10, 0, 0));
		boolean far = guarded(level, base.offset(HellConfig.get().brazierRadius + 8, 0, 0));
		level.setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		boolean gone = guarded(level, base.offset(10, 0, 0));
		BlockPos snare = base.offset(3, 0, 0);
		level.setBlock(snare, HellBlocks.SNARE.defaultBlockState(), Block.UPDATE_ALL);
		boolean snarePlaced = level.getBlockState(snare).is(HellBlocks.SNARE);
		level.setBlock(snare, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		BlockPos bell = base.offset(-3, 0, 0);
		level.setBlock(bell, HellBlocks.JUDGEMENT_BELL.defaultBlockState(), Block.UPDATE_ALL);
		BELL_READY.remove(bellKey(level, bell));
		int first = ring(level, bell, null);
		int again = ring(level, bell, null);
		BELL_READY.remove(bellKey(level, bell));
		level.setBlock(bell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		return "Blocks test: brazier fed=" + fed + " guards near=" + near + " far=" + far + " gone=" + gone + "; snare=" + snarePlaced
				+ "; bell=" + first + " again=" + again + "; vent=" + BrimstoneVentBlock.HEIGHT + "; items="
				+ (HellItems.VIGIL_BRAZIER != null && HellItems.BRIMSTONE_VENT != null && HellItems.SNARE != null && HellItems.JUDGEMENT_BELL != null);
	}
}
