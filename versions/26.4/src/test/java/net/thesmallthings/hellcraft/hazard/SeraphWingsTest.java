package net.thesmallthings.hellcraft.hazard;

import net.thesmallthings.hellcraft.blood.Relics;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SeraphWingsTest {
	/** The Seraph gives one pair of wings a fall: to the best fighter, ranked S or better, never twice to a soul. */
	@Test
	void wingsGoToTheBestNewFighter() {
		String test = Relics.wingsTest();
		assertTrue(test.startsWith("Wings test OK"), test);
	}
}
