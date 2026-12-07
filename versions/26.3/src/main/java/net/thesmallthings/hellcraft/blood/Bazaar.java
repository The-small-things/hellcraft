package net.thesmallthings.hellcraft.blood;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.util.Inscriptions;
import net.thesmallthings.hellcraft.world.FraudSites;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Zone;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Bazaar of Simony (3.7, Inferno XIX: the simonists sold holy things): Malebolge's third ditch is a market. A soul turns
 * a single chest there into a stall with /stall set count price (holding what it sells): its price hangs over it in glowing words, and others
 * who open it are offered a lot (count of that item for price Blood Fragments) instead of its contents. The payment goes into
 * the chest, less a tithe (bazaarTithePercent, at least one fragment) that is destroyed: a sink built into trading. Only the
 * owner can open a stall or break it, and hoppers under one are broken. /bazaar lists every stall.
 */
public final class Bazaar {
	private Bazaar() {
	}

	public static final int MAX_EACH = 4;
	public static final int MAX_PRICE = 640;
	private static final double BUY_REACH = 6;

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer sp) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			HellState.Stall stall = stallAt((ServerLevel) level, hit.getBlockPos());
			if (stall == null || stall.owner().equals(sp.getUUID())) {
				return InteractionResult.PASS;
			}
			offer(sp, (ServerLevel) level, stall);
			return InteractionResult.SUCCESS;
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel server) || player.isCreative()) {
				return true;
			}
			HellState.Stall stall = stallAt(server, pos);
			if (stall == null && state.getBlock() instanceof SignBlock) {
				stall = stallAt(server, pos.below());
			}
			if (stall == null) {
				return true;
			}
			if (!stall.owner().equals(player.getUUID())) {
				if (player instanceof ServerPlayer sp) {
					Dialogue.status(sp, Component.literal("That's " + stall.ownerName() + "'s stall: it doesn't give.").withStyle(ChatFormatting.GRAY));
				}
				return false;
			}
			HellState hs = HellState.get(server.getServer());
			hs.stalls.remove(stall);
			hs.setDirty();
			Inscriptions.erase(server, stall.at().pos().above());
			if (player instanceof ServerPlayer sp) {
				Dialogue.status(sp, Component.literal("Your stall is closed.").withStyle(ChatFormatting.GRAY));
			}
			return true;
		});
	}

	/** True in the Bazaar: between Malebolge's second and third ridges (or anywhere, with bazaarAnywhere). */
	public static boolean inBazaar(Level level, BlockPos pos) {
		if (HellConfig.get().bazaarAnywhere) {
			return true;
		}
		if (level.dimension() != Level.OVERWORLD) {
			return false;
		}
		Zone zone = InfernoGeometry.zoneAt(pos.getX() + 0.5, pos.getZ() + 0.5);
		if (zone != Zone.MALEBOLGE && zone != Zone.MALEBOLGE_PITCH && zone != Zone.MALEBOLGE_BLIGHT) {
			return false;
		}
		double r = InfernoGeometry.effectiveRadius(pos.getX() + 0.5, pos.getZ() + 0.5);
		return r <= FraudSites.ridgeRadius(2) && r >= FraudSites.ridgeRadius(3);
	}

	/** The stall whose chest is here, or whose chest this one is joined to. */
	static HellState.Stall stallAt(ServerLevel level, BlockPos pos) {
		HellState state = HellState.get(level.getServer());
		if (state.stalls.isEmpty()) {
			return null;
		}
		BlockState bs = level.getBlockState(pos);
		BlockPos other = null;
		if (bs.getBlock() instanceof ChestBlock && bs.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			other = pos.relative(ChestBlock.getConnectedDirection(bs));
		}
		for (HellState.Stall s : state.stalls) {
			if (s.at().dimension() == level.dimension() && (s.at().pos().equals(pos) || s.at().pos().equals(other))) {
				return s;
			}
		}
		return null;
	}

	static Item item(HellState.Stall stall) {
		Identifier id = Identifier.tryParse(stall.item());
		return id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
	}

	static int stock(Container chest, Item item) {
		int n = 0;
		for (int i = 0; i < chest.getContainerSize(); i++) {
			ItemStack s = chest.getItem(i);
			if (s.is(item) && !BloodItems.isFragment(s)) {
				n += s.getCount();
			}
		}
		return n;
	}

	static ItemStack firstOf(Container chest, Item item) {
		for (int i = 0; i < chest.getContainerSize(); i++) {
			ItemStack s = chest.getItem(i);
			if (s.is(item)) {
				return s;
			}
		}
		return ItemStack.EMPTY;
	}

	/** Fragments the seller is paid out of a price, after the tithe. */
	static int afterTithe(int price) {
		int tithe = Math.max(1, (int) Math.ceil(price * HellConfig.get().bazaarTithePercent / 100.0));
		return Math.max(0, price - tithe);
	}

	private static void offer(ServerPlayer buyer, ServerLevel level, HellState.Stall stall) {
		if (!(level.getBlockEntity(stall.at().pos()) instanceof Container chest)) {
			return;
		}
		Item item = item(stall);
		ItemStack shown = firstOf(chest, item);
		String what = shown.isEmpty() ? new ItemStack(item).getHoverName().getString() : shown.getHoverName().getString();
		int stock = stock(chest, item);
		BlockPos p = stall.at().pos();
		Component line = Component.literal("⚖ " + stall.ownerName() + "'s stall: " + stall.count() + " " + what + " for " + stall.price()
				+ " Blood Fragments (" + stock / Math.max(1, stall.count()) + " lots in stock). ").withStyle(ChatFormatting.GOLD);
		if (stock >= stall.count()) {
			line = line.copy().append(Component.literal("[Buy]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
					.withClickEvent(new ClickEvent.RunCommand("/stall buy " + p.getX() + " " + p.getY() + " " + p.getZ()))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("Pay " + stall.price() + " Blood Fragments from your pack")))));
		} else {
			line = line.copy().append(Component.literal("Sold out.").withStyle(ChatFormatting.GRAY));
		}
		buyer.sendSystemMessage(line);
	}

	static String set(ServerPlayer player, int count, int price) {
		HellConfig config = HellConfig.get();
		if (!config.bazaar) {
			return "The Bazaar is closed on this server.";
		}
		ServerLevel level = player.level();
		BlockPos pos = lookedAt(player);
		if (pos == null || !(level.getBlockState(pos).getBlock() instanceof ChestBlock)) {
			return "Look at a chest (within 5 blocks) and hold what it sells, then type /stall set <how many a lot> <price in fragments>.";
		}
		if (level.getBlockState(pos).getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			return "A stall must be a single chest, not a double one.";
		}
		if (!inBazaar(level, pos)) {
			return "Stalls only stand in the Bazaar of Simony: Malebolge's third ditch, between the second and third ridges.";
		}
		ItemStack hand = player.getMainHandItem();
		if (hand.isEmpty()) {
			return "Hold the kind of thing the stall sells.";
		}
		if (BloodItems.isFragment(hand)) {
			return "A stall can't sell Blood Fragments: they're what it's paid in.";
		}
		if (count < 1 || count > hand.getMaxStackSize()) {
			return "A lot is 1 to " + hand.getMaxStackSize() + " of that.";
		}
		HellState state = HellState.get(level.getServer());
		HellState.Stall old = stallAt(level, pos);
		if (old != null && !old.owner().equals(player.getUUID())) {
			return "That's " + old.ownerName() + "'s stall.";
		}
		if (old == null && state.stalls.stream().filter(s -> s.owner().equals(player.getUUID())).count() >= MAX_EACH) {
			return "You keep " + MAX_EACH + " stalls already: /stall remove one first.";
		}
		BlockPos above = pos.above();
		BlockState aboveState = level.getBlockState(above);
		if (!aboveState.isAir() && !(aboveState.getBlock() instanceof SignBlock)) {
			return "Clear the block over the chest: the stall's price hangs there.";
		}
		if (old != null) {
			state.stalls.remove(old);
		}
		String id = BuiltInRegistries.ITEM.getKey(hand.getItem()).toString();
		HellState.Stall stall = new HellState.Stall(player.getUUID(), player.getGameProfile().name(), new HellState.GlobalSpot(level.dimension(), pos.immutable()),
				id, count, price);
		state.stalls.add(stall);
		state.setDirty();
		Inscriptions.carve(level, above, 0.2, 0.8f, List.of(
				Component.literal(player.getGameProfile().name() + "'s stall").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
				Component.literal(count + " " + hand.getHoverName().getString() + " for " + price + " Blood Fragments"),
				Component.literal("Right-click the chest to buy").withStyle(ChatFormatting.GRAY)));
		HellcraftMod.LOGGER.info("Stall set by {} at {}: {} {} for {}", player.getGameProfile().name(), pos.toShortString(), count, id, price);
		return "Your stall sells " + count + " " + hand.getHoverName().getString() + " for " + price + " Blood Fragments a lot (you get "
				+ afterTithe(price) + ", the rest is the Bazaar's tithe). Fill the chest; payments land in it.";
	}

	static String remove(ServerPlayer player) {
		BlockPos pos = lookedAt(player);
		HellState.Stall stall = pos == null ? null : stallAt(player.level(), pos);
		if (stall == null || !stall.owner().equals(player.getUUID())) {
			return "Look at one of your stalls to close it.";
		}
		HellState state = HellState.get(player.level().getServer());
		state.stalls.remove(stall);
		state.setDirty();
		BlockPos above = stall.at().pos().above();
		if (player.level().getBlockState(above).getBlock() instanceof SignBlock) {
			// (a stall set up before the inscriptions had a sign)
			player.level().setBlock(above, Blocks.AIR.defaultBlockState(), 3);
		}
		Inscriptions.erase(player.level(), above);
		return "Your stall is closed; the chest is an ordinary chest again.";
	}

	static String buy(ServerPlayer buyer, BlockPos pos) {
		ServerLevel level = buyer.level();
		HellState.Stall stall = stallAt(level, pos);
		if (stall == null) {
			return "There's no stall there any more.";
		}
		if (stall.owner().equals(buyer.getUUID())) {
			return "That's your own stall.";
		}
		if (buyer.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > BUY_REACH * BUY_REACH) {
			return "Stand at the stall to buy.";
		}
		if (!(level.getBlockEntity(stall.at().pos()) instanceof Container chest)) {
			return "The stall's chest is gone.";
		}
		Item item = item(stall);
		if (stock(chest, item) < stall.count()) {
			return "Sold out.";
		}
		// the side holding Fraud pays no tithe in its Bazaar (Sides)
		boolean free = Sides.holds(buyer, net.thesmallthings.hellcraft.world.Circle.FRAUD.depth());
		int pay = free ? stall.price() : afterTithe(stall.price());
		if (!fits(chest, pay)) {
			return "The stall's chest is too full to take payment. Tell " + stall.ownerName() + ".";
		}
		if (!BloodItems.takeFragments(buyer, stall.price())) {
			return "That costs " + stall.price() + " Blood Fragments; you carry " + BloodItems.countFragments(buyer) + ".";
		}
		int left = stall.count();
		for (int i = 0; i < chest.getContainerSize() && left > 0; i++) {
			ItemStack s = chest.getItem(i);
			if (s.is(item) && !BloodItems.isFragment(s)) {
				int take = Math.min(left, s.getCount());
				BloodItems.give(buyer, s.split(take));
				left -= take;
			}
		}
		ItemStack payment = BloodItems.fragment(pay);
		for (int i = 0; i < chest.getContainerSize() && !payment.isEmpty(); i++) {
			ItemStack s = chest.getItem(i);
			if (s.isEmpty()) {
				chest.setItem(i, payment.copy());
				payment.setCount(0);
			} else if (BloodItems.isFragment(s) && s.getCount() < s.getMaxStackSize()) {
				int add = Math.min(payment.getCount(), s.getMaxStackSize() - s.getCount());
				s.grow(add);
				payment.shrink(add);
			}
		}
		chest.setChanged();
		ServerPlayer owner = level.getServer().getPlayerList().getPlayer(stall.owner());
		if (owner != null) {
			Dialogue.notice(owner, Component.literal(buyer.getGameProfile().name() + " bought " + stall.count() + " from your stall at "
					+ pos.getX() + " " + pos.getY() + " " + pos.getZ() + ": " + pay + " Blood Fragments are in its chest.").withStyle(ChatFormatting.GOLD));
		}
		return free ? "Bought. Your side holds Fraud, so you paid no tithe." : "Bought. " + (stall.price() - pay) + " of your fragments went to the Bazaar's tithe.";
	}

	private static boolean fits(Container chest, int fragments) {
		int room = 0;
		for (int i = 0; i < chest.getContainerSize(); i++) {
			ItemStack s = chest.getItem(i);
			if (s.isEmpty()) {
				room += 64;
			} else if (BloodItems.isFragment(s)) {
				room += s.getMaxStackSize() - s.getCount();
			}
		}
		return room >= fragments;
	}

	private static BlockPos lookedAt(ServerPlayer player) {
		HitResult hit = player.pick(5.0, 0f, false);
		return hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK ? b.getBlockPos() : null;
	}

	/** Every 5 s: hoppers under a stall are broken (they'd empty it). */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 100 != 0) {
			return;
		}
		for (HellState.Stall s : HellState.get(server).stalls) {
			ServerLevel level = server.getLevel(s.at().dimension());
			BlockPos below = s.at().pos().below();
			if (level != null && level.isLoaded(below) && level.getBlockState(below).is(Blocks.HOPPER)) {
				level.destroyBlock(below, true);
			}
		}
	}

	static List<Component> list(MinecraftServer server) {
		List<Component> out = new ArrayList<>();
		List<HellState.Stall> stalls = new ArrayList<>(HellState.get(server).stalls);
		if (stalls.isEmpty()) {
			out.add(Component.literal("The Bazaar of Simony has no stalls yet. It's Malebolge's third ditch: put a chest there and /stall set <count> <price>.")
					.withStyle(ChatFormatting.GRAY));
			return out;
		}
		stalls.sort(Comparator.comparing(HellState.Stall::item));
		out.add(Component.literal("The Bazaar of Simony (Malebolge's third ditch):").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		for (HellState.Stall s : stalls.subList(0, Math.min(30, stalls.size()))) {
			BlockPos p = s.at().pos();
			out.add(Component.literal("  " + s.count() + " " + new ItemStack(item(s)).getHoverName().getString() + " for " + s.price() + " fragments, "
					+ s.ownerName() + " at " + p.getX() + " " + p.getZ()).withStyle(ChatFormatting.GRAY));
		}
		if (stalls.size() > 30) {
			out.add(Component.literal("  and " + (stalls.size() - 30) + " more").withStyle(ChatFormatting.GRAY));
		}
		return out;
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("bazaar").executes(ctx -> {
			list(ctx.getSource().getServer()).forEach(l -> ctx.getSource().sendSuccess(() -> l, false));
			return 1;
		}));
		dispatcher.register(Commands.literal("stall")
				.then(Commands.literal("set")
						.then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
								.then(Commands.argument("price", IntegerArgumentType.integer(1, MAX_PRICE))
										.executes(ctx -> reply(ctx.getSource(), set(ctx.getSource().getPlayerOrException(),
												IntegerArgumentType.getInteger(ctx, "count"), IntegerArgumentType.getInteger(ctx, "price")))))))
				.then(Commands.literal("remove").executes(ctx -> reply(ctx.getSource(), remove(ctx.getSource().getPlayerOrException()))))
				.then(Commands.literal("buy")
						.then(Commands.argument("pos", BlockPosArgument.blockPos())
								.executes(ctx -> reply(ctx.getSource(), buy(ctx.getSource().getPlayerOrException(), BlockPosArgument.getBlockPos(ctx, "pos")))))));
		dispatcher.register(Commands.literal("hellcraft")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("bazaar")
						.then(Commands.literal("test").executes(ctx -> reply(ctx.getSource(), selfTest())))));
	}

	private static int reply(CommandSourceStack source, String text) {
		source.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	/** For the smoke test: the tithe on a few prices, and that the Bazaar lies in Malebolge's third ditch. */
	static String selfTest() {
		double r = (FraudSites.ridgeRadius(2) + FraudSites.ridgeRadius(3)) / 2;
		boolean ditch = !HellConfig.get().bazaarAnywhere && InfernoGeometry.zoneAt(r, 0).circle() == net.thesmallthings.hellcraft.world.Circle.FRAUD;
		return "tithe 1->" + afterTithe(1) + " 10->" + afterTithe(10) + " 64->" + afterTithe(64) + "; in Fraud " + ditch;
	}
}
