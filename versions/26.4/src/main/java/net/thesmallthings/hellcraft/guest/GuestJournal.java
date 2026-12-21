package net.thesmallthings.hellcraft.guest;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.thesmallthings.hellcraft.blood.Guide;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.Sins;
import net.thesmallthings.hellcraft.codex.Codex;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Journal for guests ({@link Guests}): the same Guide pages and Codex entries as vanilla's written book, opened by /guide
 * without anyone holding one. {@code /guide} is the contents (each title a link; a Bedrock player types the number or a word
 * of the title after /guide instead, since links in books do nothing there).
 */
public final class GuestJournal {
	private GuestJournal() {
	}

	/** What surely fits a line and a page of a book, in letters and lines. */
	private static final int LINE = 19;
	private static final int LINES = 13;

	/** Opens the contents, or the first topic whose number or title fits `which`. */
	public static void open(ServerPlayer player, String which) {
		List<Guide.Page> topics = topics(player);
		String word = which.trim().toLowerCase(Locale.ROOT);
		if (word.isEmpty()) {
			show(player, contents(topics));
			return;
		}
		for (int i = 0; i < topics.size(); i++) {
			if (word.equals(String.valueOf(i + 1)) || topics.get(i).title().toLowerCase(Locale.ROOT).contains(word)) {
				show(player, pages(topics.get(i)));
				return;
			}
		}
		player.sendSystemMessage(Component.literal("The Journal has no page \"" + which.trim() + "\". Type /guide for the list.").withStyle(ChatFormatting.RED));
	}

	private static List<Guide.Page> topics(ServerPlayer player) {
		List<Guide.Page> topics = new ArrayList<>(Sins.withJudgement(player, Guide.pages(player.level().getServer())));
		for (Codex.Entry entry : Codex.ALL) {
			if (Hearts.soul(player).codex.contains(entry.id())) {
				List<String> lines = new ArrayList<>();
				lines.add(entry.subtitle());
				lines.add("");
				lines.addAll(entry.who());
				lines.add("");
				lines.addAll(entry.fight());
				topics.add(new Guide.Page(entry.title(), lines));
			}
		}
		return topics;
	}

	private static List<Component> contents(List<Guide.Page> topics) {
		List<Component> pages = new ArrayList<>();
		MutableComponent page = Component.literal("THE JOURNAL\n").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
				.append(plain("Type /guide and a number to read:\n\n"));
		int used = 4;
		for (int i = 0; i < topics.size(); i++) {
			String line = (i + 1) + ". " + topics.get(i).title();
			int height = height(line);
			if (used + height > LINES) {
				pages.add(page);
				page = Component.empty();
				used = 0;
			}
			int number = i + 1;
			page.append(Component.literal(line + "\n").withStyle(s -> s.withBold(false).withColor(ChatFormatting.DARK_BLUE)
					.withClickEvent(new ClickEvent.RunCommand("/guide " + number))));
			used += height;
		}
		pages.add(page);
		return pages;
	}

	static List<Component> pages(Guide.Page topic) {
		List<Component> pages = new ArrayList<>();
		MutableComponent page = Component.literal(topic.title() + "\n").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
		int used = height(topic.title());
		for (String line : topic.lines()) {
			for (String part : split(line)) {
				int height = height(part);
				if (used > 0 && used + height > LINES) {
					pages.add(page);
					page = Component.empty();
					used = 0;
				}
				if (used == 0 && part.isBlank()) {
					continue;
				}
				page.append(plain(part + "\n"));
				used += height;
			}
		}
		if (used > 0) {
			pages.add(page);
		}
		return pages;
	}

	private static MutableComponent plain(String text) {
		return Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.BLACK));
	}

	/** Book lines a paragraph takes, words kept whole. */
	private static int height(String text) {
		int lines = 1;
		int at = 0;
		for (String word : text.split(" ")) {
			if (at > 0 && at + 1 + word.length() > LINE) {
				lines++;
				at = 0;
			}
			at += (at > 0 ? 1 : 0) + word.length();
			while (at > LINE) {
				lines++;
				at -= LINE;
			}
		}
		return lines;
	}

	/** A paragraph too long for one page, cut between words. */
	private static List<String> split(String text) {
		List<String> parts = new ArrayList<>();
		StringBuilder part = new StringBuilder();
		for (String word : text.split(" ")) {
			if (!part.isEmpty() && height(part + " " + word) > LINES) {
				parts.add(part.toString());
				part.setLength(0);
			}
			part.append(part.isEmpty() ? "" : " ").append(word);
		}
		parts.add(part.toString());
		return parts;
	}

	/** The book is in their hand only on their screen, and only long enough to open it. */
	private static void show(ServerPlayer player, List<Component> pages) {
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Pilgrim's Journal"), "Virgil", 0,
				pages.stream().map(Filterable::passThrough).toList(), true));
		int slot = player.getInventory().getSelectedSlot();
		player.connection.send(new ClientboundSetPlayerInventoryPacket(slot, book));
		player.connection.send(new ClientboundOpenBookPacket(InteractionHand.MAIN_HAND));
		player.connection.send(new ClientboundSetPlayerInventoryPacket(slot, player.getMainHandItem().copy()));
	}
}
