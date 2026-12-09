package net.thesmallthings.hellcraft.blood;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Hellforge: any anvil standing on magma in the Nether (one waits in the Great Forge of Dis). Right-click
 * it with a hell weapon, carrying a netherite ingot and some Blood Fragments, and it is forged anew as infernal gear:
 * netherite, fire-proof and a good deal stronger. Blood armour is forged at Vulcan's Anvil since 3.7 (VulcanAnvil), but a
 * piece made before 3.0 (vanilla diamond armour marked as blood armour) still goes on the Hellforge. Infernal gear, or any piece
 * right-clicked while sneaking, is mended instead (3.7): hellforgeMendFragments Blood Fragments make it whole.
 */
public final class Hellforge {
	private Hellforge() {
	}

	private static final Map<Item, Item> NETHERITE = Map.of(
			Items.IRON_SWORD, Items.NETHERITE_SWORD,
			Items.DIAMOND_HOE, Items.NETHERITE_HOE,
			Items.DIAMOND_AXE, Items.NETHERITE_AXE,
			Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE,
			Items.DIAMOND_HELMET, Items.NETHERITE_HELMET,
			Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE,
			Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS,
			Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS);

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)
					|| level.dimension() != Level.NETHER || !isHellforge(level, hit.getBlockPos())) {
				return InteractionResult.PASS;
			}
			ItemStack held = player.getMainHandItem();
			if (HellWeapons.of(held) == null && BloodArmour.of(held) == null) {
				return InteractionResult.PASS;
			}
			if (player.isShiftKeyDown() || HellWeapons.infernal(held)) {
				mend(sp, (ServerLevel) level, hit.getBlockPos(), held);
			} else {
				forge(sp, (ServerLevel) level, hit.getBlockPos(), held);
			}
			return InteractionResult.SUCCESS;
		});
	}

	public static boolean isHellforge(Level level, BlockPos pos) {
		return level.getBlockState(pos).is(BlockTags.ANVIL) && level.getBlockState(pos.below()).is(Blocks.MAGMA_BLOCK);
	}

	private static void forge(ServerPlayer player, ServerLevel level, BlockPos at, ItemStack held) {
		if (HellWeapons.infernal(held)) {
			Dialogue.status(player, Component.literal("Already infernal: it can't be upgraded further.").withStyle(ChatFormatting.GOLD));
			return;
		}
		// a real piece of gear becomes its infernal form; one made before 3.0 is forged onto netherite as it was
		HellWeapons.Weapon realWeapon = HellItems.weaponOf(held.getItem());
		BloodArmour.Piece realPiece = HellItems.pieceOf(held.getItem());
		Item base = realWeapon != null ? HellItems.weapon(realWeapon, true) : realPiece != null ? HellItems.armour(realPiece, true) : NETHERITE.get(held.getItem());
		if (base == null) {
			return;
		}
		if (realPiece != null) {
			// 3.7: blood armour is worked at Vulcan's Anvil, in Vulcan's forges (it also trims it)
			Dialogue.notice(player, Component.literal("Blood armour is forged infernal at Vulcan's Anvil, which stands in the Great Forge and in every "
					+ "forge of Vulcan in the Nether. It trims it too.").withStyle(ChatFormatting.GOLD));
			return;
		}
		boolean real = realWeapon != null;
		int fragments = HellConfig.get().hellforgeCostFragments;
		int ingots = player.getInventory().countItem(Items.NETHERITE_INGOT);
		if (ingots < 1 || BloodItems.countFragments(player) < fragments) {
			Dialogue.notice(player, Component.literal("The Hellforge needs a netherite ingot and " + fragments + " Blood Fragments (you have "
					+ ingots + " and " + BloodItems.countFragments(player) + ").").withStyle(ChatFormatting.RED));
			return;
		}
		takeOne(player, Items.NETHERITE_INGOT);
		BloodItems.takeFragments(player, fragments);

		ItemStack forged = new ItemStack(base, 1);
		forged.applyComponents(held.getComponentsPatch());
		Component name = forged.getHoverName();
		if (real) {
			// its enchantments, wear and name came across; the rest is the infernal item's own
			player.setItemInHand(InteractionHand.MAIN_HAND, forged);
			finish(player, level, at, name);
			return;
		}
		CompoundTag tag = forged.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		tag.putBoolean(HellWeapons.INFERNAL, true);
		forged.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		Component title = forged.getOrDefault(DataComponents.ITEM_NAME, Component.empty());
		forged.set(DataComponents.ITEM_NAME, Component.literal("Infernal ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD).append(title));
		name = forged.getHoverName();
		HellWeapons.Weapon weapon = HellWeapons.of(forged);
		if (weapon != null) {
			forged.set(DataComponents.LORE, HellWeapons.lore(weapon, true));
		} else {
			List<Component> lore = new ArrayList<>();
			lore.add(Component.literal("Infernal (upgraded at a Hellforge): now netherite.")
					.withStyle(s -> s.withColor(ChatFormatting.GOLD).withItalic(false)));
			lore.addAll(forged.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
			forged.set(DataComponents.LORE, new ItemLore(lore));
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, forged);
		finish(player, level, at, name);
	}

	/** Mends hell gear whole for a few Blood Fragments (3.7: Hell is wide, and Mending books are hard to come by in it). */
	private static void mend(ServerPlayer player, ServerLevel level, BlockPos at, ItemStack held) {
		if (!held.isDamaged()) {
			Dialogue.status(player, Component.literal(HellWeapons.infernal(held) ? "Already infernal and whole: nothing for the Hellforge to do."
					: "It's whole. (Right-click without sneaking to make it infernal.)").withStyle(ChatFormatting.GOLD));
			return;
		}
		int fragments = HellConfig.get().hellforgeMendFragments;
		if (!BloodItems.takeFragments(player, fragments)) {
			Dialogue.notice(player, Component.literal("Mending at the Hellforge takes " + fragments + " Blood Fragments (you have "
					+ BloodItems.countFragments(player) + ").").withStyle(ChatFormatting.RED));
			return;
		}
		held.setDamageValue(0);
		level.playSound(null, at, HellSounds.BLOOD_FORGE.value(), SoundSource.BLOCKS, 1.0f, 1.1f);
		level.sendParticles(ParticleTypes.FLAME, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.03);
		Dialogue.notice(player, Component.literal("The Hellforge mended your ").withStyle(ChatFormatting.GOLD)
				.append(held.getHoverName()).append(Component.literal(".").withStyle(ChatFormatting.GOLD)));
	}

	private static void finish(ServerPlayer player, ServerLevel level, BlockPos at, Component name) {
		level.playSound(null, at, HellSounds.BLOOD_FORGE.value(), SoundSource.BLOCKS, 1.2f, 0.9f);
		level.sendParticles(ParticleTypes.LAVA, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0);
		level.sendParticles(ParticleTypes.FLAME, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 40, 0.4, 0.4, 0.4, 0.05);
		Dialogue.notice(player, Component.literal("The Hellforge upgraded your ").withStyle(ChatFormatting.GOLD)
				.append(name).append(Component.literal(" to infernal.").withStyle(ChatFormatting.GOLD)));
	}

	private static void takeOne(ServerPlayer player, Item item) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack s = player.getInventory().getItem(i);
			if (s.is(item)) {
				s.shrink(1);
				return;
			}
		}
	}
}
