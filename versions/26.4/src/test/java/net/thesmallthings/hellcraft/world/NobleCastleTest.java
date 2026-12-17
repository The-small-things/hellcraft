package net.thesmallthings.hellcraft.world;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NobleCastleTest {
	@Test
	void aCastleStandsInLimboOnEveryRoad() {
		assertEquals(4, NobleCastle.COUNT);
		for (int s = 0; s < NobleCastle.COUNT; s++) {
			int hx = NobleCastle.siteX(s);
			int hz = NobleCastle.siteZ(s);
			assertEquals(s, NobleCastle.site(hx, hz));
			for (int k = 0; k < 72; k++) {
				double a = k * Math.PI / 36;
				double x = hx + Math.cos(a) * (NobleCastle.STREAM_OUTER + 4);
				double z = hz + Math.sin(a) * (NobleCastle.STREAM_OUTER + 4);
				assertEquals(Zone.LIMBO, InfernoGeometry.zoneAt(x, z), "castle " + s + " spills out of Limbo at " + (int) x + ", " + (int) z);
				assertEquals(InfernoGeometry.Fluid.NONE, InfernoGeometry.fluidAt(x, z), "a river runs into castle " + s + " at " + (int) x + ", " + (int) z);
				assertEquals(s, NobleCastle.site(x, z));
			}
			assertTrue(InfernoGeometry.onRoadLine(hx + 0.5, hz + 0.5), "no road runs through castle " + s);
			assertTrue(NobleCastle.onRoadAxis(hx + 0.5, hz + 0.5));
			// the road passes through a gate in every wall
			int ux = s % 2 == 0 ? 1 : 0;
			int uz = 1 - ux;
			for (int wall = 0; wall < NobleCastle.WALLS; wall++) {
				double r = NobleCastle.radius(wall) + 0.1;
				assertEquals(NobleCastle.Part.GATE, NobleCastle.partAt(hx + 0.5 + ux * (r - 0.5), hz + 0.5 + uz * (r - 0.5)), "castle " + s + " wall " + wall);
				assertEquals(NobleCastle.Part.GATE, NobleCastle.partAt(hx + 0.5 - ux * (r + 0.5), hz + 0.5 - uz * (r + 0.5)), "castle " + s + " wall " + wall);
				double side = hx + 0.5 + ux * (r - 0.5);
				assertTrue(InfernoGeometry.onRoadLine(side, hz + 0.5 + uz * (r - 0.5)), "castle " + s + "'s gate is off the road");
			}
		}
	}

	@Test
	void secretWaysAndLairsStandClearOfEveryCastle() {
		for (int s = 0; s < NobleCastle.COUNT; s++) {
			int hx = NobleCastle.siteX(s);
			int hz = NobleCastle.siteZ(s);
			assertTrue(!InfernoGeometry.nearLair(hx, hz, NobleCastle.GREEN + 40), "a lair is near castle " + s);
			assertTrue(!SecretWays.near(hx, hz, NobleCastle.GREEN + 10), "a secret way is in castle " + s);
		}
	}

	@Test
	void theRestsStandClearOfTheCastle() {
		for (ShrineSites.Site site : ShrineSites.all()) {
			assertTrue(NobleCastle.distance(site.x(), site.z()) > NobleCastle.STREAM_OUTER + 12, site.id() + " is inside the Noble Castle");
		}
	}
}
