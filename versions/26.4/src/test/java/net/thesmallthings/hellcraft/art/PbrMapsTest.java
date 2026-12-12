package net.thesmallthings.hellcraft.art;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every block, item, armour and creature texture has its LabPBR maps (tools/gen_pbr.py), so shader packs light it. */
class PbrMapsTest {
	private static final Path TEXTURES = Path.of("src/main/resources/assets/hellcraft/textures");

	@Test
	void everyTextureHasItsMaps() throws IOException {
		List<String> missing;
		try (Stream<Path> files = Stream.of("block", "item", "entity").map(TEXTURES::resolve).flatMap(PbrMapsTest::walk)) {
			missing = files.map(Path::toString)
					.filter(p -> p.endsWith(".png") && !p.endsWith("_n.png") && !p.endsWith("_s.png") && !p.endsWith("_glow.png")
							&& !p.endsWith("_spawn_egg.png"))
					.filter(p -> !Files.exists(Path.of(p.replace(".png", "_n.png"))) || !Files.exists(Path.of(p.replace(".png", "_s.png"))))
					.sorted().toList();
		}
		assertTrue(missing.isEmpty(), "run tools/gen_pbr.py: no _n/_s maps for " + missing);
	}

	private static Stream<Path> walk(Path dir) {
		try {
			return Files.walk(dir).toList().stream();
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}
}
