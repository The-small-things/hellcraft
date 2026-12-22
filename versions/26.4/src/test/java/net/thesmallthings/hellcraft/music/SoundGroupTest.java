package net.thesmallthings.hellcraft.music;

import com.google.gson.JsonParser;
import net.thesmallthings.hellcraft.sound.SoundGroup;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SoundGroupTest {
	/** Every sound the mod ships can be turned off by kind, and every kind has sounds. */
	@Test
	void everySoundHasAGroup() throws Exception {
		Set<SoundGroup> used = EnumSet.noneOf(SoundGroup.class);
		try (InputStreamReader in = new InputStreamReader(
				SoundGroupTest.class.getResourceAsStream("/assets/hellcraft/sounds.json"), StandardCharsets.UTF_8)) {
			for (String event : JsonParser.parseReader(in).getAsJsonObject().keySet()) {
				SoundGroup group = SoundGroup.of(event);
				assertNotNull(group, event + " belongs to no SoundGroup: give its first word a place there");
				used.add(group);
			}
		}
		assertEquals(EnumSet.allOf(SoundGroup.class), used);
	}

	@Test
	void lucifersMusicIsMusic() {
		assertEquals(SoundGroup.MUSIC, SoundGroup.of("lucifer.duel"));
		assertEquals(SoundGroup.BOSSES, SoundGroup.of("lucifer.shout"));
	}
}
