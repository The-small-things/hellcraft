package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.sound.HellMute;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.sound.SoundGroup;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Zone;

import java.lang.reflect.Field;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Sound in Hell: a player stands about in the Vestibule and Limbo for a while (the damned, the soundscape, the biomes'
 * loops and monsters all making their noise), then a music track and a few of Hellcraft's sounds are played. Each must
 * get a channel (SoundEngine.isActive): a sound engine whose channels are all held by sounds that never end plays
 * nothing new, which is how "music and most sounds won't play" looks. Logs the channels in use ("SOUNDTEST" lines).
 * The headless client has no sound card, so CI's run only shows the sound engine came up when OpenAL found a device
 * (ALSOFT_CONF pointing to a config with the "wave" or "null" driver gives it one).
 */
public class SoundTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		java.util.Properties properties = new java.util.Properties();
		properties.setProperty("view-distance", "6");
		properties.setProperty("simulation-distance", "6");
		// a slow machine can take over a minute to make the world: not a crash
		properties.setProperty("max-tick-time", "-1");
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(properties);
			 TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForChunksRender();
			boolean engine = context.computeOnClient(client -> loaded(client.getSoundManager()));
			HellcraftMod.LOGGER.info("SOUNDTEST engine loaded: {}", engine);
			java.util.Set<String> heard = java.util.concurrent.ConcurrentHashMap.newKeySet();
			context.runOnClient(client -> client.getSoundManager().addListener((sound, events, range, audible) -> heard.add(sound.getIdentifier().toString())));
			server.runCommand("gamemode survival Player0");
			server.runCommand("effect give Player0 minecraft:resistance infinite 255 true");
			server.runCommand("effect give Player0 minecraft:regeneration infinite 255 true");
			server.runCommand("effect give Player0 minecraft:saturation infinite 255 true");
			double[] radii = {InfernoGeometry.outerRadius(Zone.VESTIBULE) - 40,
					(InfernoGeometry.outerRadius(Zone.LIMBO) + InfernoGeometry.outerRadius(Zone.LUST)) / 2};
			for (double r : radii) {
				int y = (int) InfernoGeometry.baseHeight(r, 0) + 2;
				server.runCommand(String.format(Locale.ROOT, "spreadplayers %.0f 0 0 4 false Player0", r));
				for (int i = 0; i < 6; i++) {
					context.waitTicks(100);
					String channels = context.computeOnClient(SoundTest::channels);
					HellcraftMod.LOGGER.info("SOUNDTEST r={} after {}s: {}", (int) r, (i + 1) * 5, channels);
				}
			}
			// now music and some of Hellcraft's own sounds must still find a channel
			SoundInstance music = SimpleSoundInstance.forMusic(HellSounds.MUSIC_LIMBO.value());
			SoundInstance roll = SimpleSoundInstance.forUI(HellSounds.COMBAT_ROLL, 1.0f, 1.0f);
			SoundInstance parry = SimpleSoundInstance.forUI(HellSounds.COMBAT_PARRY_CLASH, 1.0f, 1.0f);
			context.runOnClient(client -> {
				client.getSoundManager().play(music);
				client.getSoundManager().play(roll);
				client.getSoundManager().play(parry);
			});
			// and sounds the server plays reach this client (by their registry ids) and play
			server.runOnServer(s -> {
				net.minecraft.server.level.ServerPlayer p = s.getPlayerList().getPlayers().get(0);
				p.level().playSound(null, p.blockPosition(), HellSounds.BLOOD_HEART_SURGE.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
				p.level().playSound(null, p.blockPosition(), HellSounds.COMBAT_GUARD_BREAK.value(), net.minecraft.sounds.SoundSource.HOSTILE, 1.0f, 1.0f);
			});
			context.waitTicks(6);
			HellcraftMod.LOGGER.info("SOUNDTEST heard: {}", new java.util.TreeSet<>(heard));
			if (engine && !(heard.contains("hellcraft:blood.heart_surge") && heard.contains("hellcraft:combat.guard_break"))) {
				throw new AssertionError("sounds played by the server never reached the client: heard " + heard);
			}
			String result = context.computeOnClient(client -> "music " + client.getSoundManager().isActive(music) + ", roll "
					+ client.getSoundManager().isActive(roll) + ", parry " + client.getSoundManager().isActive(parry) + "; " + channels(client));
			HellcraftMod.LOGGER.info("SOUNDTEST played: {}", result);
			if (engine && !result.startsWith("music true, roll true, parry true")) {
				throw new AssertionError("Hellcraft's sounds found no channel after a minute in Hell: " + result);
			}
			if (engine) {
				muting(context, music);
			}
		}
	}

	/**
	 * Hellcraft's sounds turned off by kind (client sound/HellMute): the kind makes no sound, others and Minecraft's own still do,
	 * and music already playing falls silent but runs on, to be heard again when it's turned back on.
	 */
	private static void muting(ClientGameTestContext context, SoundInstance music) {
		String wrong = context.computeOnClient(client -> {
			SoundManager sounds = client.getSoundManager();
			java.util.List<String> bad = new java.util.ArrayList<>();
			// the test client's music slider starts at nothing
			var slider = client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC);
			double was = slider.get();
			slider.set(1.0);
			float before = volume(client, music);
			HellMute.set(SoundGroup.COMBAT, false);
			expect(bad, "a roll with combat off", start(sounds, HellSounds.COMBAT_ROLL), SoundEngine.PlayResult.NOT_STARTED);
			expect(bad, "an altar with combat off", start(sounds, HellSounds.BLOOD_HEART_SURGE), SoundEngine.PlayResult.STARTED);
			HellMute.set(SoundGroup.COMBAT, true);
			expect(bad, "a roll with combat back on", start(sounds, HellSounds.COMBAT_ROLL), SoundEngine.PlayResult.STARTED);
			HellMute.set(SoundGroup.MUSIC, false);
			expect(bad, "music's volume once off", volume(client, music), 0.0f);
			expect(bad, "music still running while off", sounds.isActive(music), true);
			expect(bad, "new music while off", sounds.play(SimpleSoundInstance.forMusic(HellSounds.MUSIC_LUST.value())),
					SoundEngine.PlayResult.STARTED_SILENTLY);
			HellMute.set(SoundGroup.MUSIC, true);
			expect(bad, "music's volume back on", volume(client, music), before);
			HellMute.setAll(false);
			expect(bad, "an altar with everything off", start(sounds, HellSounds.BLOOD_HEART_SURGE), SoundEngine.PlayResult.NOT_STARTED);
			expect(bad, "Minecraft's click with everything off", start(sounds, net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK),
					SoundEngine.PlayResult.STARTED);
			HellMute.setAll(true);
			if (before <= 0.0f) {
				bad.add("music had no volume to begin with");
			}
			slider.set(was);
			return String.join("; ", bad);
		});
		HellcraftMod.LOGGER.info("SOUNDTEST muting: {}", wrong.isEmpty() ? "ok" : wrong);
		if (!wrong.isEmpty()) {
			throw new AssertionError("Turning Hellcraft's sounds off: " + wrong);
		}
	}

	private static SoundEngine.PlayResult start(SoundManager sounds, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> event) {
		return sounds.play(SimpleSoundInstance.forUI(event, 1.0f, 1.0f));
	}

	private static void expect(java.util.List<String> bad, String what, Object got, Object wanted) {
		if (!wanted.equals(got)) {
			bad.add(what + ": " + got + ", not " + wanted);
		}
	}

	/** The volume the engine gives a sound now. */
	private static float volume(Minecraft client, SoundInstance sound) {
		try {
			Object engine = field(SoundManager.class, "soundEngine").get(client.getSoundManager());
			java.lang.reflect.Method m = SoundEngine.class.getDeclaredMethod("calculateVolume", SoundInstance.class);
			m.setAccessible(true);
			return (float) m.invoke(engine, sound);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static boolean loaded(SoundManager manager) {
		try {
			SoundEngine engine = (SoundEngine) field(SoundManager.class, "soundEngine").get(manager);
			return (boolean) field(SoundEngine.class, "loaded").get(engine);
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}

	/** The channels in use, and which sounds hold them (most first). */
	private static String channels(Minecraft client) {
		try {
			SoundEngine engine = (SoundEngine) field(SoundManager.class, "soundEngine").get(client.getSoundManager());
			Map<?, ?> playing = (Map<?, ?>) field(SoundEngine.class, "instanceToChannel").get(engine);
			Map<String, Integer> by = new TreeMap<>();
			for (Object o : playing.keySet()) {
				by.merge(((SoundInstance) o).getIdentifier().toString(), 1, Integer::sum);
			}
			StringBuilder out = new StringBuilder(playing.size() + " playing");
			by.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12)
					.forEach(e -> out.append(", ").append(e.getKey()).append(" x").append(e.getValue()));
			return out.toString();
		} catch (ReflectiveOperationException e) {
			return "unknown (" + e + ")";
		}
	}

	private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
		Field f = owner.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}
}
