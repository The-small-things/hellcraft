package net.thesmallthings.hellcraft.blood;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.world.FoundAltars;
import net.thesmallthings.hellcraft.world.RestNames;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.Shrines;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Travel between Blood Altars: from any altar, back to the Gate of Hell or to any Virgil's Rest the
 * player has already reached. Free, with a cooldown. A read-only chest menu, so vanilla clients can use it.
 */
public final class TravelMenu {
	private TravelMenu() {
	}

	/**
	 * Where a trip can end: "gate" or a Rest id, with the altar there. {@code place} is the Rest's own name when the
	 * player has given it one of theirs (the title), else null.
	 */
	public record Destination(String id, String title, HellState.GlobalSpot altar, @Nullable String place) {
		Destination(String id, String title, HellState.GlobalSpot altar) {
			this(id, title, altar, null);
		}
	}

	/** A Rest as a destination, by the name this soul knows it by. */
	private static Destination rest(MinecraftServer server, @Nullable HellState.Soul soul, ShrineSites.Site site, int floor) {
		String given = soul == null ? null : RestNames.given(soul, site);
		return new Destination(site.id(), given != null ? given : "Virgil's Rest: " + site.label(),
				new HellState.GlobalSpot(server.overworld().dimension(), new BlockPos(site.x(), floor, site.z())),
				given != null ? "Virgil's Rest: " + site.label() : null);
	}

	private static final Map<UUID, Long> READY = new HashMap<>();

	/** The Gate (if built) and every built Rest this player has reached, from the rim inward. */
	public static List<Destination> destinations(MinecraftServer server, HellState.Soul soul) {
		List<Destination> out = new ArrayList<>();
		HellState state = HellState.get(server);
		if (state.starterAltar != null) {
			out.add(new Destination("gate", "The Gate of Hell", state.starterAltar));
		}
		for (ShrineSites.Site site : ShrineSites.all()) {
			Integer floor = Shrines.floor(server, site);
			if (floor != null && (soul.visited.contains(site.id()) || KeysOfPeter.carrying(server, soul))) {
				out.add(rest(server, soul, site, floor));
			}
		}
		// the ruined altars and built ones this soul has found
		for (FoundAltars.Altar a : FoundAltars.of(soul)) {
			out.add(altar(a));
		}
		// and their company's own Rests
		out.addAll(FoundingRests.destinations(server, soul));
		return out;
	}

	/** A found altar as a destination ("altar:" and its key), by the name this soul knows it by. */
	private static Destination altar(FoundAltars.Altar a) {
		return new Destination("altar:" + a.key(), a.name(), new HellState.GlobalSpot(a.dimension(), a.pos()),
				a.given() != null ? FoundAltars.defaultName(a.dimension(), a.pos()) : null);
	}

	@Nullable
	public static Destination find(MinecraftServer server, HellState.Soul soul, String id) {
		HellState state = HellState.get(server);
		if (id.startsWith("altar:")) {
			String key = id.substring("altar:".length());
			FoundAltars.Altar a = soul == null || !soul.altars.containsKey(key) ? null : FoundAltars.parse(key, soul.altars.get(key));
			return a == null ? null : altar(a);
		}
		if (id.startsWith("company:")) {
			HellState.CompanyRest r = FoundingRests.byKey(state, id.substring("company:".length()));
			HellState.Company c = r == null ? null : Companies.named(server, r.company());
			return c == null || soul == null || !FoundingRests.mayUse(state, soul, r) ? null : FoundingRests.destination(c, r);
		}
		if (id.equals("gate") && state.starterAltar != null) {
			return new Destination("gate", "The Gate of Hell", state.starterAltar);
		}
		ShrineSites.Site site = ShrineSites.byId(id);
		Integer floor = site != null ? Shrines.floor(server, site) : null;
		if (site == null || floor == null) {
			return null;
		}
		return rest(server, soul, site, floor);
	}

	/** True if this player's side holds the circle a Virgil's Rest stands in (Sides: the holders' perk). */
	private static boolean heldByMySide(ServerPlayer player, Destination to) {
		if (ShrineSites.byId(to.id()) == null || to.altar().dimension() != net.minecraft.world.level.Level.OVERWORLD) {
			return false;
		}
		net.thesmallthings.hellcraft.world.Circle c = net.thesmallthings.hellcraft.world.InfernoGeometry.circleAt(to.altar().pos().getX(), to.altar().pos().getZ());
		return c != null && Sides.holds(player, c.depth());
	}

	/** Seconds until this player may travel again (0 = now). */
	public static long cooldownLeft(ServerPlayer player) {
		long now = player.level().getServer().overworld().getGameTime();
		return Math.max(0, (READY.getOrDefault(player.getUUID(), 0L) - now + 19) / 20);
	}

	/** Places on a page (five rows); the sixth row turns the pages. */
	private static final int PAGE = 45;
	private static final int PREVIOUS = 45;
	private static final int NEXT = 53;
	/** The middle of the bottom row: how to give a Rest a name of your own. */
	private static final int HOW_TO_NAME = 49;

	public static void open(ServerPlayer player, ServerLevel level, BlockPos altar) {
		open(player, level, altar, 0);
	}

	private static void open(ServerPlayer player, ServerLevel level, BlockPos altar, int page) {
		HellState.Soul soul = Hearts.soul(player);
		List<Destination> places = destinations(level.getServer(), soul);
		int pages = Math.max(1, (places.size() + PAGE - 1) / PAGE);
		page = Math.max(0, Math.min(pages - 1, page));
		SimpleContainer container = new SimpleContainer(54);
		Map<Integer, Destination> slots = new HashMap<>();
		long wait = cooldownLeft(player);
		for (int i = 0; i < PAGE && page * PAGE + i < places.size(); i++) {
			Destination d = places.get(page * PAGE + i);
			BlockPos p = d.altar().pos();
			int dist = (int) Math.sqrt(p.distSqr(player.blockPosition()));
			ItemStack icon = new ItemStack(d.id().equals("gate") ? Items.RESPAWN_ANCHOR : d.id().startsWith("altar:") ? Items.CRYING_OBSIDIAN
					: d.id().startsWith("company:") ? Items.SOUL_CAMPFIRE : Items.LODESTONE);
			icon.set(DataComponents.ITEM_NAME, Component.literal(d.title()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			List<Component> lore = new ArrayList<>();
			if (d.place() != null) {
				lore.add(line(d.place(), ChatFormatting.DARK_AQUA));
			}
			lore.add(line(p.getX() + ", " + p.getY() + ", " + p.getZ() + " (" + dist + " blocks)", ChatFormatting.GRAY));
			lore.add(wait > 0 ? line("✖ You can travel again in " + wait + " s", ChatFormatting.RED) : line("▶ Click to travel", ChatFormatting.YELLOW));
			icon.set(DataComponents.LORE, new ItemLore(lore));
			container.setItem(i, icon);
			slots.put(i, d);
		}
		container.setItem(HOW_TO_NAME, howToName());
		if (page > 0) {
			container.setItem(PREVIOUS, pageButton("◀ Previous page"));
		}
		if (page < pages - 1) {
			container.setItem(NEXT, pageButton("Next page ▶"));
		}
		int shown = page;
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new Menu(id, inventory, container, level, altar.immutable(), slots, shown),
				Component.literal(pages > 1 ? "Travel: places you have found (" + (page + 1) + "/" + pages + ")" : "Travel: places you have found")));
		if (places.size() <= 1) {
			Dialogue.notice(player, Component.literal("Find a Virgil's Rest (the safe camp where the ramp comes down into each circle) to unlock teleporting there from any Blood Altar.")
					.withStyle(ChatFormatting.GRAY));
		}
	}

	private static ItemStack howToName() {
		ItemStack icon = new ItemStack(Items.NAME_TAG);
		icon.set(DataComponents.ITEM_NAME, Component.literal("Name a Rest").withStyle(ChatFormatting.AQUA));
		icon.set(DataComponents.LORE, new ItemLore(List.of(
				line("Stand inside a Virgil's Rest (or beside", ChatFormatting.GRAY),
				line("a Blood Altar you've found) and type", ChatFormatting.GRAY),
				line("/rest name <name>", ChatFormatting.YELLOW),
				line("It shows here and on your Map of Hell", ChatFormatting.GRAY),
				line("by that name (only you see it).", ChatFormatting.GRAY),
				line("/rest name alone gives it back its own name.", ChatFormatting.GRAY))));
		return icon;
	}

	private static ItemStack pageButton(String text) {
		ItemStack icon = new ItemStack(Items.ARROW);
		icon.set(DataComponents.ITEM_NAME, Component.literal(text).withStyle(ChatFormatting.YELLOW));
		return icon;
	}

	private static Component line(String text, ChatFormatting color) {
		return Component.literal(text).withStyle(s -> s.withColor(color).withItalic(false));
	}

	/** Sends a player to a destination. Returns what happened, for chat. */
	public static String travel(ServerPlayer player, Destination to, boolean ignoreCooldown) {
		HellState.Soul soul = Hearts.soul(player);
		if (soul.ghost) {
			return "Ghosts can't travel between altars.";
		}
		if (Pilgrimage.on(soul)) {
			return "Pilgrims walk: Blood Altars won't carry you while you're on a pilgrimage (/pilgrimage abandon gives it up).";
		}
		if (Fairness.inCombat(player)) {
			return "You're in a fight with another player: Blood Altars won't carry you for " + Fairness.combatSeconds(player) + " s more.";
		}
		long wait = cooldownLeft(player);
		if (wait > 0 && heldByMySide(player, to)) {
			wait = 0; // the side holding a circle travels to its Rests freely
		}
		if (!ignoreCooldown && wait > 0) {
			return "Travel is on cooldown: you can travel again in " + wait + " s.";
		}
		ServerLevel from = player.level();
		from.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 1, player.getZ(), 40, 0.4, 0.8, 0.4, 0.03);
		from.playSound(null, player.blockPosition(), HellSounds.TRAVEL_DEPART.value(), SoundSource.PLAYERS, 0.8f, 0.9f);
		BlockPos altar = to.altar().pos();
		BlockPos arrive = altar.offset(0, 0, 2);
		if (to.id().startsWith("altar:")) {
			// a found altar may have been broken since; and its sides aren't laid out like a Rest's
			String key = to.id().substring("altar:".length());
			FoundAltars.Altar a = FoundAltars.parse(key, "");
			if (a == null || !FoundAltars.stands(player.level().getServer(), a)) {
				FoundAltars.forget(player, key);
				return "That Blood Altar is gone (someone broke it), so it's no longer on your travel menu.";
			}
			arrive = FoundAltars.arrival(player.level().getServer().getLevel(a.dimension()), altar);
		} else if (to.id().startsWith("company:")) {
			MinecraftServer server = player.level().getServer();
			HellState.CompanyRest r = FoundingRests.byKey(HellState.get(server), to.id().substring("company:".length()));
			ServerLevel there = server.getLevel(to.altar().dimension());
			if (r == null || there == null) {
				return "That Rest is gone.";
			}
			there.getChunk(altar.getX() >> 4, altar.getZ() >> 4);
			if (!BloodAltar.isAltar(there, altar)) {
				FoundingRests.raze(server, r, null);
				return "Your company's Rest has fallen: its altar is gone.";
			}
			arrive = FoundAltars.arrival(there, altar);
		}
		Ghosts.teleport(player, new HellState.GlobalSpot(to.altar().dimension(), arrive));
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 1));
		ServerLevel at = player.level();
		at.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 1, player.getZ(), 40, 0.4, 0.8, 0.4, 0.03);
		at.playSound(null, player.blockPosition(), HellSounds.TRAVEL_ARRIVE.value(), SoundSource.PLAYERS, 0.8f, 1.05f);
		READY.put(player.getUUID(), player.level().getServer().overworld().getGameTime() + HellConfig.get().travelCooldownSeconds * 20L);
		Dialogue.notice(player, Component.literal("Teleported to " + to.title() + ".").withStyle(ChatFormatting.GOLD));
		return "Sent " + player.getGameProfile().name() + " to " + to.title() + ".";
	}

	private static final class Menu extends ChestMenu {
		private final ServerLevel level;
		private final BlockPos altar;
		private final Map<Integer, Destination> slots;
		private final int page;

		Menu(int id, Inventory inventory, SimpleContainer container, ServerLevel level, BlockPos altar, Map<Integer, Destination> slots, int page) {
			super(MenuType.GENERIC_9x6, id, inventory, container, 6);
			this.level = level;
			this.altar = altar;
			this.slots = slots;
			this.page = page;
		}

		@Override
		public void clicked(int slotId, int button, ContainerInput input, Player player) {
			// undo whatever the client predicted: nothing here can be taken or moved
			setCarried(ItemStack.EMPTY);
			sendAllDataToRemote();
			if ((slotId == PREVIOUS || slotId == NEXT) && player instanceof ServerPlayer sp && !getSlot(slotId).getItem().isEmpty()) {
				open(sp, level, altar, page + (slotId == NEXT ? 1 : -1));
				return;
			}
			Destination to = slots.get(slotId);
			if (to == null || !(player instanceof ServerPlayer sp) || !BloodAltar.isAltar(level, altar)
					|| sp.distanceToSqr(altar.getX() + 0.5, altar.getY() + 0.5, altar.getZ() + 0.5) > 64) {
				return;
			}
			sp.closeContainer();
			String result = travel(sp, to, false);
			if (!result.startsWith("Sent ")) {
				Dialogue.notice(sp, Component.literal(result).withStyle(ChatFormatting.RED));
			}
		}

		@Override
		public ItemStack quickMoveStack(Player player, int index) {
			return ItemStack.EMPTY;
		}

		@Override
		public boolean stillValid(Player player) {
			return true;
		}
	}
}
