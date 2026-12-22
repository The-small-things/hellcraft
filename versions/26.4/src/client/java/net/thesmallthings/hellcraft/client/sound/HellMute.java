package net.thesmallthings.hellcraft.client.sound;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.sound.SoundGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * Hellcraft's own sounds turned off by this player, all of them or by kind ({@link SoundGroup}), apart from Minecraft's and
 * its volume sliders. mixin/SoundEngineMixin asks {@link #muted}: a muted sound has no volume, so short ones never start while
 * music and loops run on in silence and are heard again the moment they're turned back on. Set on the sounds screen (client
 * settings/SoundSettingsScreen) or with /hellcraft-client sounds; kept in {@link Settings}.
 */
public final class HellMute {
	private HellMute() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
			var sounds = ClientCommands.literal("sounds").executes(ctx -> report(ctx.getSource()))
					.then(ClientCommands.literal("on").executes(ctx -> all(ctx.getSource(), true)))
					.then(ClientCommands.literal("off").executes(ctx -> all(ctx.getSource(), false)));
			for (SoundGroup group : SoundGroup.values()) {
				sounds.then(ClientCommands.literal(group.id())
						.then(ClientCommands.literal("on").executes(ctx -> one(ctx.getSource(), group, true)))
						.then(ClientCommands.literal("off").executes(ctx -> one(ctx.getSource(), group, false))));
			}
			dispatcher.register(ClientCommands.literal("hellcraft-client").then(sounds));
		});
	}

	/** Whether this is one of Hellcraft's sounds and the player has turned its kind (or all of them) off. */
	public static boolean muted(SoundInstance sound) {
		if (!sound.getIdentifier().getNamespace().equals(HellcraftMod.MOD_ID)) {
			return false;
		}
		if (!Settings.sounds()) {
			return true;
		}
		SoundGroup group = SoundGroup.of(sound.getIdentifier().getPath());
		return group != null && !Settings.sounds(group);
	}

	/** Turns every Hellcraft sound on or off (each kind keeps its own switch for when they're back on). */
	public static void setAll(boolean on) {
		Settings.setSounds(on);
		refresh();
	}

	public static void set(SoundGroup group, boolean on) {
		Settings.setSounds(group, on);
		refresh();
	}

	/** Gives the sounds already playing their new volume. */
	private static void refresh() {
		Minecraft.getInstance().getSoundManager().refreshCategoryVolume(SoundSource.MASTER);
	}

	private static int all(FabricClientCommandSource source, boolean on) {
		setAll(on);
		return report(source);
	}

	private static int one(FabricClientCommandSource source, SoundGroup group, boolean on) {
		set(group, on);
		return report(source);
	}

	private static int report(FabricClientCommandSource source) {
		source.sendFeedback(Component.literal(describe()));
		return 1;
	}

	private static String describe() {
		if (!Settings.sounds()) {
			return "Hellcraft's sounds and music are all off (Minecraft's still play). Turn them on with /hellcraft-client sounds on.";
		}
		List<String> off = new ArrayList<>();
		for (SoundGroup group : SoundGroup.values()) {
			if (!Settings.sounds(group)) {
				off.add(group.title);
			}
		}
		return off.isEmpty()
				? "Hellcraft's sounds are all on. Turn them off with /hellcraft-client sounds off, or one kind with /hellcraft-client sounds <kind> off."
				: "Hellcraft's sounds are on, except: " + String.join(", ", off) + ". Turn a kind back on with /hellcraft-client sounds <kind> on.";
	}
}
