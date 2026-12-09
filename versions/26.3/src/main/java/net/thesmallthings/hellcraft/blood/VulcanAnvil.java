package net.thesmallthings.hellcraft.blood;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Vulcan's Anvil (3.7, block/VulcanAnvilBlock): the one place blood armour is worked, found only in Vulcan's forges in the
 * Nether. A vanilla smithing table won't take blood armour (it isn't trimmable armour to the game, and netherite upgrades
 * are only for diamond gear), so right-clicking the anvil opens a menu of buttons that works on the blood armour you carry
 * or wear:
 * <ul>
 *     <li>forge a piece infernal (netherite: a netherite ingot and hellforgeCostFragments Blood Fragments);</li>
 *     <li>trim it, with any armour trim smithing template and trim material you carry (both used up, like a smithing table);</li>
 *     <li>take a trim off, or mend it whole (hellforgeMendFragments Blood Fragments).</li>
 * </ul>
 * A chest menu of buttons, so the server decides everything and nothing in it can be taken or moved.
 */
public final class VulcanAnvil {
	private VulcanAnvil() {
	}

	/** The armour trim patterns, by the name of their template (minecraft:{@code <name>}_armor_trim_smithing_template). */
	private static final String TEMPLATE_SUFFIX = "_armor_trim_smithing_template";
	/** The trim materials: {item, trim material}. */
	private static final String[][] MATERIALS = {
			{"quartz", "quartz"}, {"iron_ingot", "iron"}, {"netherite_ingot", "netherite"}, {"redstone", "redstone"},
			{"copper_ingot", "copper"}, {"gold_ingot", "gold"}, {"emerald", "emerald"}, {"diamond", "diamond"},
			{"lapis_lazuli", "lapis"}, {"amethyst_shard", "amethyst"}, {"resin_brick", "resin"}};

	private static final int PIECES = 9;
	private static final int FORGE = 10;
	private static final int MEND = 11;
	private static final int TEMPLATE = 13;
	private static final int MATERIAL = 14;
	private static final int TRIM = 15;
	private static final int UNTRIM = 16;
	private static final int HELP = 22;

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !level.getBlockState(hit.getBlockPos()).is(HellBlocks.VULCAN_ANVIL)) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer sp) {
				open(sp, (ServerLevel) level, hit.getBlockPos());
			}
			return InteractionResult.SUCCESS;
		});
	}

	/** Opens the anvil's menu, choosing the blood armour piece in hand (else the first one carried or worn). */
	public static void open(ServerPlayer player, ServerLevel level, BlockPos anvil) {
		Session session = new Session(player, level, anvil.immutable());
		ItemStack held = player.getMainHandItem();
		if (BloodArmour.of(held) != null) {
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				if (player.getInventory().getItem(i) == held) {
					session.selected = i;
					break;
				}
			}
		}
		session.render();
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new Menu(id, inventory, session),
				Component.literal("Vulcan's Anvil")));
		HellcraftMod.LOGGER.debug("Vulcan's Anvil opened by {}", player.getGameProfile().name());
	}

	/** One player's use of the anvil: which piece is chosen, and which template and material are shown. */
	private static final class Session {
		final ServerPlayer player;
		final ServerLevel level;
		final BlockPos anvil;
		final SimpleContainer container = new SimpleContainer(27);
		/** The inventory slot of the chosen piece, or -1 for the first carried. */
		int selected = -1;
		int template;
		int material;
		/** The inventory slots of the pieces shown in the top row. */
		final List<Integer> pieceSlots = new ArrayList<>();

		Session(ServerPlayer player, ServerLevel level, BlockPos anvil) {
			this.player = player;
			this.level = level;
			this.anvil = anvil;
		}

		Inventory inventory() {
			return player.getInventory();
		}

		/** The chosen piece (still blood armour), or null. */
		@Nullable
		ItemStack piece() {
			if (selected < 0 || selected >= inventory().getContainerSize()) {
				return null;
			}
			ItemStack s = inventory().getItem(selected);
			return BloodArmour.of(s) != null ? s : null;
		}

		/** The trim templates carried: {inventory slot} per kind, first of each. */
		List<Integer> templates() {
			List<Integer> out = new ArrayList<>();
			List<Item> seen = new ArrayList<>();
			for (int i = 0; i < inventory().getContainerSize(); i++) {
				ItemStack s = inventory().getItem(i);
				if (!s.isEmpty() && pattern(s) != null && !seen.contains(s.getItem())) {
					seen.add(s.getItem());
					out.add(i);
				}
			}
			return out;
		}

		List<Integer> materials() {
			List<Integer> out = new ArrayList<>();
			List<Item> seen = new ArrayList<>();
			for (int i = 0; i < inventory().getContainerSize(); i++) {
				ItemStack s = inventory().getItem(i);
				if (!s.isEmpty() && material(s) != null && !seen.contains(s.getItem())) {
					seen.add(s.getItem());
					out.add(i);
				}
			}
			return out;
		}

		void render() {
			for (int i = 0; i < 27; i++) {
				container.setItem(i, pane());
			}
			pieceSlots.clear();
			for (int i = 0; i < inventory().getContainerSize() && pieceSlots.size() < PIECES; i++) {
				if (BloodArmour.of(inventory().getItem(i)) != null) {
					pieceSlots.add(i);
				}
			}
			if (piece() == null) {
				selected = pieceSlots.isEmpty() ? -1 : pieceSlots.getFirst();
			}
			for (int k = 0; k < pieceSlots.size(); k++) {
				int slot = pieceSlots.get(k);
				ItemStack shown = inventory().getItem(slot).copy();
				boolean chosen = slot == selected;
				shown.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, chosen);
				addLore(shown, chosen ? line("▶ Chosen: the buttons below work on this piece", ChatFormatting.GOLD)
						: line("Click to choose this piece", ChatFormatting.YELLOW));
				container.setItem(k, shown);
			}
			if (pieceSlots.isEmpty()) {
				container.setItem(4, button(Items.BARRIER, "No blood armour", ChatFormatting.RED,
						"Carry or wear a piece of blood armour:",
						"Vulcan's Anvil forges it infernal, trims it",
						"and mends it."));
			}
			ItemStack piece = piece();
			HellConfig config = HellConfig.get();
			// forge infernal
			if (piece == null) {
				container.setItem(FORGE, button(Items.NETHERITE_INGOT, "Forge infernal", ChatFormatting.GOLD, "Choose a piece first."));
			} else if (HellWeapons.infernal(piece)) {
				container.setItem(FORGE, button(Items.NETHERITE_INGOT, "Forge infernal", ChatFormatting.GOLD, "✔ Already infernal."));
			} else {
				int ingots = inventory().countItem(Items.NETHERITE_INGOT);
				int fragments = BloodItems.countFragments(player);
				boolean can = ingots >= 1 && fragments >= config.hellforgeCostFragments;
				container.setItem(FORGE, button(Items.NETHERITE_INGOT, "Forge infernal", ChatFormatting.GOLD,
						"Makes it netherite: tougher, fire-proof,",
						"with the infernal look. Keeps its enchantments.",
						"Costs 1 netherite ingot and " + config.hellforgeCostFragments + " Blood Fragments",
						"(you have " + ingots + " and " + fragments + ").",
						can ? "▶ Click to forge" : "✖ Not enough"));
			}
			// mend
			if (piece != null) {
				container.setItem(MEND, button(Items.ANVIL, "Mend", ChatFormatting.RED,
						piece.isDamaged() ? "Makes it whole again." : "✔ It's whole.",
						"Costs " + config.hellforgeMendFragments + " Blood Fragments (you have " + BloodItems.countFragments(player) + ").",
						piece.isDamaged() ? "▶ Click to mend" : ""));
			}
			// trims: the template and material to use, and the piece as it would look
			List<Integer> templates = templates();
			List<Integer> materials = materials();
			ItemStack tStack = null;
			ItemStack mStack = null;
			if (templates.isEmpty()) {
				container.setItem(TEMPLATE, button(Items.PAPER, "Trim template", ChatFormatting.AQUA,
						"Carry an armour trim smithing template",
						"(found in bastions, trial chambers,",
						"ancient cities and the like) to trim with it."));
			} else {
				template = Math.floorMod(template, templates.size());
				tStack = inventory().getItem(templates.get(template));
				ItemStack shown = tStack.copyWithCount(1);
				addLore(shown, line("Pattern: " + title(pattern(tStack)) + " (" + (template + 1) + " of " + templates.size() + ")", ChatFormatting.AQUA));
				addLore(shown, line(templates.size() > 1 ? "Click for the next one (right-click: back)" : "The only template you carry", ChatFormatting.YELLOW));
				container.setItem(TEMPLATE, shown);
			}
			if (materials.isEmpty()) {
				container.setItem(MATERIAL, button(Items.PAPER, "Trim material", ChatFormatting.AQUA,
						"Carry a trim material: iron, gold, copper,",
						"diamond, emerald, netherite, redstone, lapis,",
						"quartz, amethyst or resin. It gives the colour."));
			} else {
				material = Math.floorMod(material, materials.size());
				mStack = inventory().getItem(materials.get(material));
				ItemStack shown = mStack.copyWithCount(1);
				addLore(shown, line("Colour: " + title(material(mStack)) + " (" + (material + 1) + " of " + materials.size() + ")", ChatFormatting.AQUA));
				addLore(shown, line(materials.size() > 1 ? "Click for the next one (right-click: back)" : "The only material you carry", ChatFormatting.YELLOW));
				container.setItem(MATERIAL, shown);
			}
			if (piece != null && tStack != null && mStack != null) {
				ItemStack preview = trimmed(piece, tStack, mStack);
				if (preview != null) {
					addLore(preview, line("Uses 1 template and 1 " + mStack.getHoverName().getString() + ".", ChatFormatting.GRAY));
					addLore(preview, line("▶ Click to trim it like this", ChatFormatting.GOLD));
					container.setItem(TRIM, preview);
				}
			} else {
				container.setItem(TRIM, button(Items.SMITHING_TABLE, "Trim", ChatFormatting.AQUA,
						"Choose a piece, and carry a template",
						"and a material: the piece shows here",
						"as it would look, ready to trim."));
			}
			if (piece != null && piece.has(DataComponents.TRIM)) {
				container.setItem(UNTRIM, button(Items.GRINDSTONE, "Take the trim off", ChatFormatting.GRAY,
						"Free. The template and material are not returned.", "▶ Click to take it off"));
			}
			container.setItem(HELP, button(Items.BOOK, "Vulcan's Anvil", ChatFormatting.GOLD,
					"Blood armour can't go on a smithing table:",
					"it is worked only here, in Vulcan's forges.",
					"Top row: your blood armour (carried or worn).",
					"Choose one, then forge, mend or trim it."));
		}

		boolean near() {
			return level.getBlockState(anvil).is(HellBlocks.VULCAN_ANVIL)
					&& player.level() == level
					&& player.distanceToSqr(anvil.getX() + 0.5, anvil.getY() + 0.5, anvil.getZ() + 0.5) < 64;
		}

		void click(int slot, int button) {
			if (!near()) {
				player.closeContainer();
				return;
			}
			if (slot >= 0 && slot < pieceSlots.size()) {
				selected = pieceSlots.get(slot);
			} else if (slot == TEMPLATE) {
				template += button == 1 ? -1 : 1;
			} else if (slot == MATERIAL) {
				material += button == 1 ? -1 : 1;
			} else if (slot == FORGE) {
				forge();
			} else if (slot == MEND) {
				mend();
			} else if (slot == TRIM) {
				trim();
			} else if (slot == UNTRIM) {
				untrim();
			}
			render();
		}

		void forge() {
			ItemStack piece = piece();
			if (piece == null || HellWeapons.infernal(piece)) {
				return;
			}
			BloodArmour.Piece kind = HellItems.pieceOf(piece.getItem());
			if (kind == null) {
				Dialogue.notice(player, Component.literal("That piece was made before 3.0: forge it at a Hellforge (an anvil on magma) instead.")
						.withStyle(ChatFormatting.GOLD));
				return;
			}
			int fragments = HellConfig.get().hellforgeCostFragments;
			if (inventory().countItem(Items.NETHERITE_INGOT) < 1 || BloodItems.countFragments(player) < fragments) {
				Dialogue.status(player, Component.literal("Forging it infernal takes a netherite ingot and " + fragments + " Blood Fragments.")
						.withStyle(ChatFormatting.RED));
				return;
			}
			takeOne(Items.NETHERITE_INGOT);
			BloodItems.takeFragments(player, fragments);
			ItemStack forged = new ItemStack(HellItems.armour(kind, true), 1);
			forged.applyComponents(piece.getComponentsPatch());
			inventory().setItem(selected, forged);
			flourish(0.9f, true);
			Dialogue.notice(player, Component.literal("Vulcan's Anvil forged your ").withStyle(ChatFormatting.GOLD)
					.append(forged.getHoverName()).append(Component.literal(".").withStyle(ChatFormatting.GOLD)));
		}

		void mend() {
			ItemStack piece = piece();
			if (piece == null || !piece.isDamaged()) {
				return;
			}
			int fragments = HellConfig.get().hellforgeMendFragments;
			if (!BloodItems.takeFragments(player, fragments)) {
				Dialogue.status(player, Component.literal("Mending takes " + fragments + " Blood Fragments.").withStyle(ChatFormatting.RED));
				return;
			}
			piece.setDamageValue(0);
			flourish(1.1f, false);
		}

		void trim() {
			ItemStack piece = piece();
			List<Integer> templates = templates();
			List<Integer> materials = materials();
			if (piece == null || templates.isEmpty() || materials.isEmpty()) {
				return;
			}
			ItemStack t = inventory().getItem(templates.get(Math.floorMod(template, templates.size())));
			ItemStack m = inventory().getItem(materials.get(Math.floorMod(material, materials.size())));
			ItemStack done = trimmed(piece, t, m);
			if (done == null) {
				return;
			}
			piece.set(DataComponents.TRIM, done.get(DataComponents.TRIM));
			t.shrink(1);
			m.shrink(1);
			flourish(1.25f, false);
			Dialogue.notice(player, Component.literal("Vulcan's Anvil trimmed your ").withStyle(ChatFormatting.GOLD)
					.append(piece.getHoverName()).append(Component.literal(".").withStyle(ChatFormatting.GOLD)));
		}

		void untrim() {
			ItemStack piece = piece();
			if (piece != null && piece.has(DataComponents.TRIM)) {
				piece.remove(DataComponents.TRIM);
				flourish(0.7f, false);
			}
		}

		void flourish(float pitch, boolean big) {
			level.playSound(null, anvil, HellSounds.BLOOD_FORGE.value(), SoundSource.BLOCKS, 1.0f, pitch);
			level.sendParticles(ParticleTypes.FLAME, anvil.getX() + 0.5, anvil.getY() + 1.1, anvil.getZ() + 0.5, big ? 40 : 15, 0.35, 0.3, 0.35, 0.03);
			if (big) {
				level.sendParticles(ParticleTypes.LAVA, anvil.getX() + 0.5, anvil.getY() + 1.0, anvil.getZ() + 0.5, 16, 0.3, 0.2, 0.3, 0);
			}
		}

		void takeOne(Item item) {
			for (int i = 0; i < inventory().getContainerSize(); i++) {
				ItemStack s = inventory().getItem(i);
				if (s.is(item)) {
					s.shrink(1);
					return;
				}
			}
		}

		/** The piece as it would look with this template's pattern in this material, or null if the game doesn't know them. */
		@Nullable
		ItemStack trimmed(ItemStack piece, ItemStack templateStack, ItemStack materialStack) {
			String p = pattern(templateStack);
			String m = material(materialStack);
			if (p == null || m == null) {
				return null;
			}
			var patterns = player.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN);
			var materials = player.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL);
			var pattern = patterns.get(ResourceKey.create(Registries.TRIM_PATTERN, Identifier.withDefaultNamespace(p)));
			var material = materials.get(ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.withDefaultNamespace(m)));
			if (pattern.isEmpty() || material.isEmpty()) {
				return null;
			}
			ItemStack out = piece.copy();
			out.set(DataComponents.TRIM, new ArmorTrim(material.get(), pattern.get()));
			return out;
		}
	}

	/** The trim pattern a template makes ("sentry"), or null if the stack isn't a vanilla trim template. */
	@Nullable
	static String pattern(ItemStack stack) {
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!id.getNamespace().equals("minecraft") || !id.getPath().endsWith(TEMPLATE_SUFFIX)) {
			return null;
		}
		return id.getPath().substring(0, id.getPath().length() - TEMPLATE_SUFFIX.length());
	}

	/** The trim material an item gives ("gold"), or null. */
	@Nullable
	static String material(ItemStack stack) {
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!id.getNamespace().equals("minecraft")) {
			return null;
		}
		for (String[] m : MATERIALS) {
			if (m[0].equals(id.getPath())) {
				return m[1];
			}
		}
		return null;
	}

	private static String title(@Nullable String id) {
		if (id == null || id.isEmpty()) {
			return "?";
		}
		return id.substring(0, 1).toUpperCase(Locale.ROOT) + id.substring(1);
	}

	private static ItemStack pane() {
		ItemStack pane = new ItemStack(net.minecraft.world.level.block.Blocks.GLASS_PANE);
		pane.set(DataComponents.ITEM_NAME, Component.literal(" "));
		return pane;
	}

	private static ItemStack button(Item item, String name, ChatFormatting colour, String... lore) {
		ItemStack icon = new ItemStack(item);
		icon.set(DataComponents.ITEM_NAME, Component.literal(name).withStyle(colour, ChatFormatting.BOLD));
		List<Component> lines = new ArrayList<>();
		for (String l : lore) {
			if (!l.isEmpty()) {
				lines.add(line(l, l.startsWith("▶") ? ChatFormatting.YELLOW : l.startsWith("✖") ? ChatFormatting.RED : ChatFormatting.GRAY));
			}
		}
		icon.set(DataComponents.LORE, new ItemLore(lines));
		return icon;
	}

	private static void addLore(ItemStack stack, Component line) {
		List<Component> lines = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
		lines.add(line);
		stack.set(DataComponents.LORE, new ItemLore(lines));
	}

	private static Component line(String text, ChatFormatting color) {
		return Component.literal(text).withStyle(s -> s.withColor(color).withItalic(false));
	}

	/** A chest menu of buttons: clicks go to the session, and nothing can be taken or moved. */
	private static final class Menu extends ChestMenu {
		private final Session session;

		Menu(int id, Inventory inventory, Session session) {
			super(MenuType.GENERIC_9x3, id, inventory, session.container, 3);
			this.session = session;
		}

		@Override
		public void clicked(int slotId, int button, ContainerInput input, Player player) {
			// undo whatever the client predicted: nothing here can be taken or moved
			setCarried(ItemStack.EMPTY);
			if (player instanceof ServerPlayer && slotId >= 0 && slotId < 27) {
				session.click(slotId, button);
			}
			sendAllDataToRemote();
		}

		@Override
		public ItemStack quickMoveStack(Player player, int index) {
			return ItemStack.EMPTY;
		}

		@Override
		public boolean stillValid(Player player) {
			return session.near();
		}
	}
}
