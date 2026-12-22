package net.thesmallthings.hellcraft.guest;

import com.mojang.math.Transformation;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.mixin.DisplayAccess;
import net.thesmallthings.hellcraft.mixin.guest.SynchedEntityDataAccess;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * What a guest ({@link Guests}) sees in place of each of Hellcraft's creatures: a vanilla one, grown or shrunk to the real
 * one's height (the scale attribute), with its name over a boss. A boss's further hit boxes become vanilla's invisible
 * interaction boxes, so blows on them still count, and Plutus's rolling coin a slab of gold.
 *
 * An entity's synched data is a list of numbered values, and each class numbers its own after its parent's. A guest's game
 * reads those numbers as the stand-in's, so only the ones both classes got from the same parent may be sent.
 */
public final class GuestEntities {
	private GuestEntities() {
	}

	private static final Map<EntityType<?>, EntityType<?>> TYPES = new IdentityHashMap<>();

	private static void like(EntityType<?> ours, EntityType<?> vanilla) {
		TYPES.put(ours, vanilla);
	}

	static {
		like(HellEntities.TEST_RIG, EntityTypes.ZOMBIE);
		like(HellEntities.MINOS, EntityTypes.EVOKER);
		like(HellEntities.CERBERUS, EntityTypes.WOLF);
		like(HellEntities.PLUTUS, EntityTypes.ZOMBIFIED_PIGLIN);
		like(HellEntities.ROLLING_COIN, EntityTypes.BLOCK_DISPLAY);
		like(HellEntities.PHLEGYAS, EntityTypes.DROWNED);
		// (a boat would be steered by its passenger's own game)
		like(HellEntities.FERRY, EntityTypes.MINECART);
		like(HellEntities.HOARDER, EntityTypes.ZOMBIFIED_PIGLIN);
		like(HellEntities.SHADE, EntityTypes.WANDERING_TRADER);
		like(HellEntities.LOVERS, EntityTypes.VEX);
		like(HellEntities.GLUTTON, EntityTypes.ZOGLIN);
		like(HellEntities.WRATHFUL, EntityTypes.DROWNED);
		like(HellEntities.ANGEL, EntityTypes.ALLAY);
		like(HellEntities.HARPY, EntityTypes.PHANTOM);
		like(HellEntities.CENTAUR, EntityTypes.SKELETON_HORSE);
		like(HellEntities.HERETIC, EntityTypes.HUSK);
		like(HellEntities.MIMIC, EntityTypes.SHULKER);
		like(HellEntities.THIEF, EntityTypes.PILLAGER);
		like(HellEntities.MALEBRANCHE, EntityTypes.VINDICATOR);
		like(HellEntities.MALACODA, EntityTypes.EVOKER);
		like(HellEntities.FURY, EntityTypes.VEX);
		like(HellEntities.MEDUSA, EntityTypes.WITCH);
		like(HellEntities.FARINATA, EntityTypes.WITHER_SKELETON);
		like(HellEntities.VULCAN, EntityTypes.IRON_GOLEM);
		like(HellEntities.SERAPH, EntityTypes.ALLAY);
		like(HellEntities.CYCLOPS, EntityTypes.HUSK);
		like(HellEntities.MINOTAUR, EntityTypes.RAVAGER);
		like(HellEntities.GERYON, EntityTypes.PHANTOM);
		like(HellEntities.GERYON_CARRIER, EntityTypes.PHANTOM);
		like(HellEntities.ANTAEUS, EntityTypes.IRON_GOLEM);
		like(HellEntities.FALLEN_SERAPH, EntityTypes.ENDERMAN);
		like(HellEntities.EMPEROR, EntityTypes.WARDEN);
		like(HellEntities.EMPEROR_WEAK_POINT, EntityTypes.INTERACTION);
		like(HellEntities.DAMNED, EntityTypes.ZOMBIE_VILLAGER);
		like(HellEntities.BOSS_PART, EntityTypes.INTERACTION);
	}

	static int count() {
		return TYPES.size();
	}

	static EntityType<?> type(EntityType<?> type) {
		return TYPES.getOrDefault(type, type);
	}

	/** Our loaded entities by number: how many of their data values (from 0) a guest may be sent. Read by the network threads. */
	private static final Map<Integer, Integer> SHARED = new ConcurrentHashMap<>();
	private record Gone(int id, int tick) {
	}
	/** Entities that left, forgotten once every packet about them has long been written. */
	private static final ArrayDeque<Gone> GONE = new ArrayDeque<>();
	private static final int FORGET_AFTER = 600;

	static void register() {
		// a right-click on an interaction box ends there in a vanilla game (no use of the item follows, as it would past any other
		// creature): use what's in hand here instead, so a shield goes up and a Blood Art is loosed at a boss's head
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer guest) || TYPES.get(entity.getType()) != EntityTypes.INTERACTION || !Guests.is(guest)) {
				return InteractionResult.PASS;
			}
			if (hand == InteractionHand.MAIN_HAND && !guest.isUsingItem()) {
				for (InteractionHand each : InteractionHand.values()) {
					if (guest.gameMode.useItem(guest, guest.level(), guest.getItemInHand(each), each).consumesAction()) {
						break;
					}
				}
			}
			return InteractionResult.CONSUME;
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (TYPES.containsKey(entity.getType())) {
				GONE.add(new Gone(entity.getId(), level.getServer().getTickCount()));
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			while (!GONE.isEmpty() && server.getTickCount() - GONE.peek().tick() > FORGET_AFTER) {
				SHARED.remove(GONE.poll().id());
			}
		});
	}

	/** Learns which of an entity's values a guest may be sent; must come before the first packet about it. */
	public static void remember(Entity entity) {
		EntityType<?> look = TYPES.get(entity.getType());
		if (look != null) {
			SHARED.put(entity.getId(), sharedValues(entity.getClass(), entity.level(), look));
		}
	}

	/** The stand-ins' classes, learnt by making one of each (never added to a world). */
	private static final Map<EntityType<?>, Class<?>> CLASSES = new IdentityHashMap<>();

	private static int sharedValues(Class<?> ours, Level level, EntityType<?> look) {
		Class<?> theirs = CLASSES.computeIfAbsent(look, t -> t.create(level, EntitySpawnReason.LOAD).getClass());
		Class<?> parent = ours;
		while (!parent.isAssignableFrom(theirs)) {
			parent = parent.getSuperclass();
		}
		return SynchedEntityDataAccess.hellcraft$ids().getCount(parent);
	}

	/** While writing for a guest: the values of one of our entities its stand-in shares. */
	public static List<SynchedEntityData.DataValue<?>> values(int entity, List<SynchedEntityData.DataValue<?>> values) {
		if (!Guests.writing()) {
			return values;
		}
		Integer shared = SHARED.get(entity);
		if (shared == null) {
			return values;
		}
		// (the stand-in's own values come in a packet of their own, marked by this list: extras)
		return values instanceof Extras ? values : values.stream().filter(v -> v.id() < shared).toList();
	}

	/** Values meant for the stand-in itself: never cut down. */
	private static final class Extras extends ArrayList<SynchedEntityData.DataValue<?>> {
		Extras(List<SynchedEntityData.DataValue<?>> values) {
			super(values);
		}
	}

	/** A guest starts seeing one of our entities (after its usual packets): what makes the stand-in fit. */
	public static void dress(Entity entity, Consumer<Packet<ClientGamePacketListener>> send) {
		EntityType<?> look = TYPES.get(entity.getType());
		if (look == null) {
			return;
		}
		if (entity instanceof LivingEntity) {
			AttributeInstance scale = new AttributeInstance(Attributes.SCALE, a -> {
			});
			scale.setBaseValue(Math.clamp(entity.getBbHeight() / look.getHeight(), 0.0625, 16.0));
			send.accept(new ClientboundUpdateAttributesPacket(entity.getId(), List.of(scale)));
		}
		Entity model = look.create(entity.level(), EntitySpawnReason.LOAD);
		if (model == null) {
			return;
		}
		if (model instanceof Interaction box) {
			box.setWidth((float) entity.getBoundingBox().getXsize());
			box.setHeight((float) entity.getBoundingBox().getYsize());
		} else if (model instanceof Display.BlockDisplay slab) {
			float height = entity.getBbHeight();
			slab.setBlockState(Blocks.GOLD_BLOCK.defaultBlockState());
			((DisplayAccess) slab).hellcraft$setTransformation(new Transformation(new Vector3f(-0.5f, 0, -height / 2), new Quaternionf(),
					new Vector3f(1, height, height), new Quaternionf()));
		} else if (entity instanceof BossEntity) {
			model.setCustomName(entity.getDisplayName());
			model.setCustomNameVisible(true);
		} else {
			return;
		}
		List<SynchedEntityData.DataValue<?>> values = model.getEntityData().getNonDefaultValues();
		if (values != null) {
			send.accept(new ClientboundSetEntityDataPacket(entity.getId(), new Extras(values)));
		}
	}

	/** What is wrong, or null: every creature has a stand-in, a living one for the living. */
	@Nullable
	static String check(ServerLevel level) {
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (!StandIns.ours(BuiltInRegistries.ENTITY_TYPE.getKey(type))) {
				continue;
			}
			EntityType<?> look = TYPES.get(type);
			if (look == null) {
				return "no vanilla stand-in for " + type + " (guest/GuestEntities)";
			}
			Entity ours = type.create(level, EntitySpawnReason.LOAD);
			Entity theirs = look.create(level, EntitySpawnReason.LOAD);
			if (ours == null || theirs == null) {
				return "couldn't make a " + type + " or a " + look;
			}
			if (ours instanceof LivingEntity != theirs instanceof LivingEntity) {
				return type + " and its stand-in " + look + " aren't both living";
			}
			if (sharedValues(ours.getClass(), level, look) < 8) {
				return type + " and " + look + " share too few data values";
			}
		}
		return null;
	}
}
