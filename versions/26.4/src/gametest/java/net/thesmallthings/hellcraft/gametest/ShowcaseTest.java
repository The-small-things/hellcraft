package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.entity.npc.Damned.Punishment;
import net.thesmallthings.hellcraft.entity.npc.Damned;
import net.thesmallthings.hellcraft.hazard.Torments;
import net.thesmallthings.hellcraft.hazard.guardian.Guardian;
import net.thesmallthings.hellcraft.hazard.guardian.GuardianManager;
import net.thesmallthings.hellcraft.world.Fen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.NobleCastle;
import net.thesmallthings.hellcraft.world.ParadisoGeometry.Sphere;
import net.thesmallthings.hellcraft.world.ParadisoGeometry;
import net.thesmallthings.hellcraft.world.Purgatory;
import net.thesmallthings.hellcraft.world.Shades;
import net.thesmallthings.hellcraft.world.feature.WatchtowerFeature;
import net.thesmallthings.hellcraft.world.terrain.DarkWoodTerrain;
import net.thesmallthings.hellcraft.world.terrain.GluttonyTerrain;
import net.thesmallthings.hellcraft.world.terrain.GreedTerrain;
import net.thesmallthings.hellcraft.world.terrain.HeresyTerrain;
import net.thesmallthings.hellcraft.world.terrain.LimboTerrain;
import net.thesmallthings.hellcraft.world.terrain.LustTerrain;
import net.thesmallthings.hellcraft.world.terrain.MalebolgeTerrain;
import net.thesmallthings.hellcraft.world.terrain.StyxTerrain;
import net.thesmallthings.hellcraft.world.terrain.TreacheryTerrain;
import net.thesmallthings.hellcraft.world.terrain.VestibuleTerrain;
import net.thesmallthings.hellcraft.world.terrain.ViolenceTerrain;

import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Pictures for showing the mod off (screenshots showcase_*), taken only when HELLCRAFT_SHOWCASE=1: no HUD, a long view,
 * 1920x1080. The Inferno from the Gate to Cocytus, the damned, the guardians fighting in their own lairs, the Forge of
 * Dis, Purgatory and Paradiso. Without the variable it does nothing, so CI doesn't pay for it.
 */
public class ShowcaseTest implements FabricClientGameTest {
	/** Which groups to film: "1" or "all" for every one, else a comma list of hell, court, bosses, realms. */
	private static final String GROUPS = System.getenv("HELLCRAFT_SHOWCASE");
	private static final boolean ON = GROUPS != null;

	private static boolean wants(String group) {
		return GROUPS.equals("1") || GROUPS.equals("all") || List.of(GROUPS.split(",")).contains(group);
	}
	private static final int VIEW = 16;
	/** How long a far view may take to draw (ticks); past that, take what has drawn (a far edge may never finish). */
	private static final int SETTLE = 3000;

	private static double s(double r) {
		return InfernoGeometry.scaled(r);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ON) {
			return;
		}
		Properties properties = new Properties();
		properties.setProperty("view-distance", String.valueOf(VIEW));
		properties.setProperty("simulation-distance", "6");
		// a far view takes the server a long time to send, and the test pauses it meanwhile: no watchdog
		properties.setProperty("max-tick-time", "-1");
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(properties);
			 TestDedicatedServerConnection connection = server.connect()) {
			settle(context, connection);
			server.runCommand("gamemode spectator Player0");
			context.runOnClient(client -> {
				client.options.renderDistance().set(VIEW);
				// the server sends chunks by the view distance the client reported when it joined: report the new one
				client.options.broadcastOptions();
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			String o = "minecraft:overworld";

			if (wants("hell")) {
				// the way in, and down through the circles
				int gate = InfernoGeometry.gateX();
				shot(context, server, connection, o, "gate", gate + 70, 215, 30, gate - 20, 175, 0);
				shot(context, server, connection, o, "road_lust", s(2520), 140, 10, s(2300), 110, 0);
				castle(context, server, connection, true, 0);
				fen(context, server, connection);
				shot(context, server, connection, o, "walls_of_dis", s(1500), 100, 40, s(1380), 85, 0);
				damned(context, server, connection, Punishment.HERESY, 1240, 24, 9, 3.5);
				shot(context, server, connection, o, "spine", s(360), 16, 50, s(260), -20, 0);
				shot(context, server, connection, o, "cocytus", 120, -22, 34, 0, -20, 0);
			}
			if (wants("greed")) {
				greed(context, server, connection, true);
			} else if (wants("greed_cave")) {
				greed(context, server, connection, false);
			}
			if (wants("lust")) {
				lust(context, server, connection);
			}
			if (wants("gluttony")) {
				gluttony(context, server, connection);
			}
			if (wants("darkwood")) {
				darkWood(context, server, connection);
			}
			if (wants("darkwood_rock")) {
				wood(context, server, connection, "darkwood_fin", new double[]{7672, 3618}, 22, new double[]{7684.5, 3607.5}, 2);
				wood(context, server, connection, "darkwood_crags", polar(30, 8500), 40, polar(30.5, 8700), 10);
			}
			if (wants("vestibule")) {
				vestibule(context, server, connection);
			}
			if (wants("limbo")) {
				limbo(context, server, connection);
			}
			if (wants("styx")) {
				styx(context, server, connection);
			} else if (wants("styx_banks")) {
				shore(context, server, connection, "styx_bank", 3516, 1324);
				shore(context, server, connection, "styx_bank_2", 3493, 1284);
				shot(context, server, connection, "minecraft:overworld", "styx_mere", 3420, StyxTerrain.WATER + 10, 1250, 3300, StyxTerrain.WATER + 4, 1200);
			}
			if (wants("styx_mat")) {
				shot(context, server, connection, "minecraft:overworld", "styx_mat", 3556, StyxTerrain.WATER + 7, 1358, 3548, StyxTerrain.WATER - 1, 1348);
			}
			if (wants("castle_court")) {
				// the shades keep court in every castle: the south road's
				castle(context, server, connection, false, 1);
			}
			if (wants("castles")) {
				// a Noble Castle on every road
				for (int k = 0; k < NobleCastle.COUNT; k++) {
					castle(context, server, connection, true, k);
				}
			}
			if (wants("heresy")) {
				heresy(context, server, connection);
			} else if (wants("heresy_fissure")) {
				below(context, server, connection, "heresy_fissure", polar(26.5, 2960), 10, 7, -9);
				scarp(context, server, connection, "heresy_scarp", polar(21.75, 3026));
				scarp(context, server, connection, "heresy_scarp_2", polar(18, 3188));
			}
			if (wants("violence")) {
				violence(context, server, connection);
			}
			if (wants("malebolge")) {
				malebolge(context, server, connection);
			} else if (wants("malebolge_fallen")) {
				look(context, server, connection, "malebolge_fallen", polar(31.5, 1560), 2, polar(30, 1560), -8);
				look(context, server, connection, "malebolge_holes_floor", polar(47, 1800), -10, polar(47.4, 1795), -24);
			} else if (wants("malebolge_pitch")) {
				look(context, server, connection, "malebolge_pitch", polar(36, 1640), -20.5, polar(37.2, 1628), -24);
				look(context, server, connection, "malebolge_holes", polar(45, 1800), -16, polar(45.3, 1830), -15);
			}
			if (wants("treachery")) {
				treachery(context, server, connection);
			}
			if (wants("court")) {
				castle(context, server, connection, false, 0);
			}
			if (wants("bosses")) {
				// the guardians, each fighting a dummy in its own lair
				guardian(context, server, connection, Guardian.MINOS, 10, 3.5, new String[]{"strike", "tail"}, new int[]{16, 20});
				guardian(context, server, connection, Guardian.CERBERUS, 13, 4, new String[]{"howl", "maws"}, new int[]{22, 16});
				guardian(context, server, connection, Guardian.PLUTUS, 12, 4, new String[]{"gold", "pape"}, new int[]{18, 22});
				guardian(context, server, connection, Guardian.PHLEGYAS, 12, 4, new String[]{"wave", "oar"}, new int[]{20, 14});
				guardian(context, server, connection, Guardian.FURIES, 11, 4, new String[]{"medusa", "shriek"}, new int[]{28, 14});
				guardian(context, server, connection, Guardian.FARINATA, 10, 3.5, new String[]{"pyres", "disdain"}, new int[]{24, 16});
				guardian(context, server, connection, Guardian.MINOTAUR, 11, 3.5, new String[]{"stomp", "gore"}, new int[]{22, 16});
				guardian(context, server, connection, Guardian.GERYON, 13, 5, new String[]{"coil", "sting"}, new int[]{26, 16});
			}
			if (!wants("realms")) {
				return;
			}

			// the Forge of Dis, and Vulcan in it
			String n = "minecraft:the_nether";
			shot(context, server, connection, n, "forge", 96, 58, 30, 0, 66, 0);
			shot(context, server, connection, n, "slag_sea", 100, 50, 20, 40, 32, -10);
			guardian(context, server, connection, Guardian.VULCAN, 11, 4, new String[]{"hammerfall", "molten"}, new int[]{24, 26});

			// Purgatory, Paradiso and the Seraph
			String p = "hellcraft:purgatory";
			shot(context, server, connection, p, "purgatory", 20, 95, 140, 0, Purgatory.SUMMIT_Y - 60, 0);
			shot(context, server, connection, p, "earthly_paradise", 16, Purgatory.SUMMIT_Y + 8, 20, 0, Purgatory.SUMMIT_Y + 1, 0);
			String h = "hellcraft:paradiso";
			for (Sphere sphere : List.of(Sphere.SUN, Sphere.MARS, Sphere.FIXED_STARS)) {
				double[] a = ParadisoGeometry.arrival(sphere);
				double[] c = ParadisoGeometry.centre(sphere);
				int y = ParadisoGeometry.topY(sphere);
				shot(context, server, connection, h, "paradiso_" + sphere.id, a[0] + (a[0] - c[0]) * 0.6, y + 22, a[1] + (a[1] - c[1]) * 0.6, c[0], y, c[1]);
			}
			server.runCommand("hellcraft spawn host");
			double[] ec = ParadisoGeometry.centre(Sphere.EMPYREAN);
			int ey = ParadisoGeometry.topY(Sphere.EMPYREAN);
			shot(context, server, connection, h, "rose", ec[0] + 44, ey + 16, ec[1] + 26, ec[0], ey + 8, ec[1]);
			guardian(context, server, connection, Guardian.SERAPH, 12, 4, new String[]{"gloria", "wings"}, new int[]{40, 18});
		}
	}

	/** Stands somewhere, looks at something, waits for the world to draw, and takes a full-HD picture. */
	/** Greed's own terrain (world/terrain/GreedTerrain): the heaps, a quarry pit with its shaft, the cavern under it, a flooded pit. */
	private static void greed(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, boolean all) {
		String o = "minecraft:overworld";
		if (!all) {
			// only the cavern under a pit (group greed_cave)
			double[] at = polar(46.1, 4456);
			GreedTerrain.Pit pit = GreedTerrain.pitAt((int) at[0], (int) at[1]);
			server.runCommand("effect give Player0 minecraft:night_vision infinite 0 true");
			shot(context, server, connection, o, "greed_cavern", pit.cx + 26, pit.caveY() + 2, pit.cz + 8, pit.cx, pit.caveY() - 2, pit.cz);
			return;
		}
		double[] heap = polar(21.86, 4455);
		double hh = GreedTerrain.column(heap[0], heap[1]).height;
		double[] eye = polar(20.6, 4385);
		shot(context, server, connection, o, "greed_heaps", eye[0], hh + 22, eye[1], heap[0], hh - 6, heap[1]);
		double[] wide = polar(27, 4760);
		double[] look = polar(31, 4330);
		shot(context, server, connection, o, "greed_wide", wide[0], hh + 60, wide[1], look[0], hh - 10, look[1]);
		double[] at = polar(46.1, 4456);
		GreedTerrain.Pit pit = GreedTerrain.pitAt((int) at[0], (int) at[1]);
		double[] rim = polar(45.5, 4505);
		shot(context, server, connection, o, "greed_pit", rim[0], pit.top + 22, rim[1], pit.cx, pit.floor(), pit.cz);
		// down the shaft into the cavern under it (night vision: there is no light down there)
		server.runCommand("effect give Player0 minecraft:night_vision infinite 0 true");
		shot(context, server, connection, o, "greed_cavern", pit.cx + 26, pit.caveY() + 2, pit.cz + 8, pit.cx, pit.caveY() - 2, pit.cz);
		server.runCommand("effect clear Player0 minecraft:night_vision");
		double[] wet = polar(37.3, 4292);
		GreedTerrain.Pit flooded = GreedTerrain.pitAt((int) wet[0], (int) wet[1]);
		shot(context, server, connection, o, "greed_flooded", flooded.cx + 40, flooded.top + 20, flooded.cz + 30, flooded.cx, flooded.floor(), flooded.cz);
	}

	/**
	 * Treachery's own terrain (world/terrain/TreacheryTerrain): Caina's pressure ridges, the ice step down to Antenora with
	 * its seracs, Antenora's crevasses, Judecca's cracked plates and shards.
	 */
	private static void treachery(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		ice(context, server, connection, "treachery_ridges", polar(34.6, 840), 12, polar(35.9, 866));
		ice(context, server, connection, "treachery_step", polar(43.6, 765), 9, polar(45.2, 805));
		ice(context, server, connection, "treachery_crevasses", polar(46.2, 548), 10, polar(47.6, 590));
		ice(context, server, connection, "treachery_judecca", polar(44, 118), 9, polar(51.5, 160));
		ice(context, server, connection, "treachery_wide", polar(38, 700), 40, polar(46, 520));
	}

	/** Lust's own terrain (world/terrain/LustTerrain): the wind-carved ridges, hoodoos and an arch. */
	private static void lust(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		rock(context, server, connection, "lust_ridges", polar(15.2, 5905), 10, polar(16.2, 5830));
		rock(context, server, connection, "lust_hoodoos", polar(23.2, 5960), 6, polar(24.1, 5920));
		rock(context, server, connection, "lust_arch", polar(20.75, 6060), 8, polar(21, 6020));
		rock(context, server, connection, "lust_wide", polar(17, 6250), 45, polar(22, 5900));
	}

	/** Gluttony's own terrain (world/terrain/GluttonyTerrain): the quilted hollows, a burst blister and a sinkhole. */
	private static void gluttony(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		mud(context, server, connection, "gluttony_blister", polar(20.3, 5335), 9, polar(20.61, 5312));
		// looking down a sinkhole's mouth from its rim, to the water at its bottom
		double[] eye = polar(20.5, 5244);
		double[] sink = polar(20.4702, 5235.6);
		double eh = GluttonyTerrain.column(eye[0], eye[1]).height;
		shot(context, server, connection, "minecraft:overworld", "gluttony_sinkhole", eye[0], eh + 4, eye[1], sink[0], 67, sink[1]);
		mud(context, server, connection, "gluttony_hollows", polar(19, 5420), 22, polar(21, 5250));
		mud(context, server, connection, "gluttony_wide", polar(17, 5550), 45, polar(22, 5150));
	}

	/** Violence's own terrain (world/terrain/ViolenceTerrain): the gorge of Phlegethon, the Wood's gullies, the dunes and a butte. */
	private static void violence(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		blood(context, server, connection, "violence_gorge", polar(15.75, 2785), 8, polar(15.17, 2720), 14);
		blood(context, server, connection, "violence_stacks", polar(17.3, 2690), 4, polar(17.69, 2634), 8);
		blood(context, server, connection, "violence_gully", polar(14.86, 2402), 5, polar(15.0, 2394), 0);
		blood(context, server, connection, "violence_butte", polar(16.7, 2195), 7, polar(16.21, 2245), 6);
		blood(context, server, connection, "violence_dunes", polar(20, 2165), 12, polar(21.5, 2135), 0);
		blood(context, server, connection, "violence_wide", polar(14, 2805), 40, polar(19, 2450), 0);
	}

	private static void darkWood(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		// down a ravine from inside it: ledges overhanging the walls, boulders on the floor
		wood(context, server, connection, "darkwood_ravine", new double[]{5878.7, 5263.9}, 8, new double[]{5890, 5285}, 4);
		// a fin of rock leaning out of the hillside, from over the trees beside it
		wood(context, server, connection, "darkwood_fin", new double[]{7672, 3618}, 22, new double[]{7684.5, 3607.5}, 2);
		// the crags at the rim, from over the wood below them
		wood(context, server, connection, "darkwood_crags", polar(30, 8500), 40, polar(30.5, 8700), 10);
		// over the trees from the Gate's side
		wood(context, server, connection, "darkwood_wide", polar(35, 8300), 45, polar(38.5, 8020), 0);
	}

	private static void wood(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							 String name, double[] eye, double up, double[] look, double lookUp) {
		double eh = DarkWoodTerrain.column(eye[0], eye[1]).height;
		double lh = DarkWoodTerrain.column(look[0], look[1]).height;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], eh + up, eye[1], look[0], lh + lookUp, look[1]);
	}

	private static void vestibule(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		// a hollow hornets' mound, through one of its holes
		double mx = 6227.2, mz = 4376.0, foot = 142.8;
		shot(context, server, connection, "minecraft:overworld", "vestibule_mound", mx + 0.715 * 13, foot + 5, mz - 0.699 * 13, mx, foot + 6, mz);
		// the ruts circling the ring, along them
		plain(context, server, connection, "vestibule_ruts", polar(33, 7700), 5, polar(35, 7700), 0);
		// a pan of trodden mud
		plain(context, server, connection, "vestibule_pan", polar(25.3, 7714), 7, new double[]{6963, 3254}, 0);
		// from the Dark Wood's edge, down over the plain
		wood(context, server, connection, "vestibule_wide", polar(34, 7905), 20, polar(35.5, 7640), 0);
	}

	private static void plain(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							  String name, double[] eye, double up, double[] look, double lookUp) {
		double eh = VestibuleTerrain.column(eye[0], eye[1]).height;
		double lh = VestibuleTerrain.column(look[0], look[1]).height;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], eh + up, eye[1], look[0], lh + lookUp, look[1]);
	}

	private static void limbo(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		downs(context, server, connection, "limbo_towers", polar(19.3, 6880), 6, polar(20, 6955), 18);
		// a doline's throat, from its rim
		double tx = 3925, tz = 5565;
		double rim = LimboTerrain.column(tx + 14, tz).height;
		shot(context, server, connection, "minecraft:overworld", "limbo_throat", tx + 14, rim + 3, tz, tx, rim - 14, tz);
		downs(context, server, connection, "limbo_pavement", polar(20.6, 6990), 3, polar(20.8, 6975), -2);
		downs(context, server, connection, "limbo_tor", polar(17.05, 6585), 3, polar(17.2, 6600), 3);
		downs(context, server, connection, "limbo_valley", polar(10, 6930), 10, polar(10.4, 6900), 0);
		downs(context, server, connection, "limbo_wide", polar(18, 7150), 50, polar(23, 6800), 0);
	}

	private static void downs(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							  String name, double[] eye, double up, double[] look, double lookUp) {
		double eh = LimboTerrain.column(eye[0], eye[1]).height;
		double lh = LimboTerrain.column(look[0], look[1]).ground;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], eh + up, eye[1], look[0], lh + lookUp, look[1]);
	}

	private static void styx(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		double w = StyxTerrain.WATER;
		// the fen from above: islands, creeks and channels
		shot(context, server, connection, "minecraft:overworld", "styx_fen", 3660, w + 34, 1420, 3480, w, 1300);
		// an undercut bank, from the channel beside it
		shore(context, server, connection, "styx_bank", 3516, 1324);
		shore(context, server, connection, "styx_bank_2", 3493, 1284);
		// a quaking mat of roots floating off a shore
		shot(context, server, connection, "minecraft:overworld", "styx_mat", 3556, w + 7, 1358, 3548, w - 1, 1348);
		// a sullen's well, from over the water
		shot(context, server, connection, "minecraft:overworld", "styx_well", 3342, w + 9, 1358, 3330, w - 6, 1358);
		// the open water before Dis, tussocks and the walls in the fog
		shot(context, server, connection, "minecraft:overworld", "styx_mere", 3420, w + 10, 1250, 3300, w + 4, 1200);
	}

	/** A bank seen from the water beside it, low over the surface. */
	private static void shore(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							  String name, double x, double z) {
		double best = 1e9, ex = x, ez = z;
		for (int k = 0; k < 16; k++) {
			double t = k * Math.PI / 8;
			// out over the water, far enough to see the bank's lip and the dark under it
			double px = x + Math.cos(t) * 13, pz = z + Math.sin(t) * 13;
			double h = StyxTerrain.column(px, pz).height + StyxTerrain.column(x + Math.cos(t) * 7, z + Math.sin(t) * 7).height;
			if (h < best) {
				best = h;
				ex = px;
				ez = pz;
			}
		}
		shot(context, server, connection, "minecraft:overworld", name, ex, StyxTerrain.WATER + 2.2, ez, x, StyxTerrain.WATER, z);
	}

	private static void malebolge(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		// the ditches from above, ridges and bridges running in
		look(context, server, connection, "malebolge_ditches", polar(43, 1700), 28, polar(35, 1560), -14);
		// a bridge's arch over the pitch of the fifth ditch, from beside it on the floor
		look(context, server, connection, "malebolge_bridge", polar(31.6, 1648), -16, polar(30, 1640), -10);
		// the sixth ditch's fallen bridge, the rubble in its gap
		look(context, server, connection, "malebolge_fallen", polar(31.5, 1560), 2, polar(30, 1560), -8);
		// the pitch boiling, from its shore
		look(context, server, connection, "malebolge_pitch", polar(36, 1640), -20.5, polar(37.2, 1628), -24);
		// the round holes of the third ditch (the simonists'), floor and walls
		look(context, server, connection, "malebolge_holes", polar(45, 1800), -16, polar(45.3, 1830), -15);
		look(context, server, connection, "malebolge_holes_floor", polar(47, 1800), -10, polar(47.4, 1795), -24);
		// a plain ditch's wall: tuff ledges, the undercut foot, scree
		look(context, server, connection, "malebolge_wall", polar(55, 1712), -19, polar(55.7, 1752), -12);
		// along a ridge's path, crags at its edges
		look(context, server, connection, "malebolge_ridge", polar(65, 1760), 2.5, polar(66.4, 1760), 0.5);
	}

	/** A shot whose heights count from the ridges' level at each end (Malebolge's floors lie 22 to 24 below it). */
	private static void look(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							 String name, double[] eye, double up, double[] at, double atUp) {
		double eh = MalebolgeTerrain.column(eye[0], eye[1]).ridge;
		double ah = MalebolgeTerrain.column(at[0], at[1]).ridge;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], eh + up, eye[1], at[0], ah + atUp, at[1]);
	}

	private static void heresy(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		// a scarp hanging over the plate below, from the lower plate
		scarp(context, server, connection, "heresy_scarp", polar(21.75, 3026));
		scarp(context, server, connection, "heresy_scarp_2", polar(18, 3188));
		// a fissure with fire at the bottom, from its lip
		below(context, server, connection, "heresy_fissure", polar(26.5, 2960), 10, 7, -9);
		// a barrow's passage, from in front of it (its +u end)
		double bx = 3047, bz = 1353, cos = -0.46, sin = 0.89;
		double gh = HeresyTerrain.column(bx, bz).ground;
		shot(context, server, connection, "minecraft:overworld", "heresy_barrow", bx + cos * 24, gh + 4, bz + sin * 24, bx, gh + 2, bz);
		city(context, server, connection, "heresy_tombs", polar(20, 3150), 22, polar(21.5, 3040));
		city(context, server, connection, "heresy_wide", polar(18, 3320), 45, polar(24, 2950));
	}

	/** A scarp seen from out on the plate below it: the view from whichever side is level with the spot's own ground. */
	private static void scarp(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							  String name, double[] at) {
		HeresyTerrain.Column c = HeresyTerrain.column(at[0], at[1]);
		double best = 1e9, ex = at[0], ez = at[1], eh = c.ground;
		for (int k = 0; k < 16; k++) {
			double t = k * Math.PI / 8;
			double x = at[0] + Math.cos(t) * 30, z = at[1] + Math.sin(t) * 30;
			double h = HeresyTerrain.column(x, z).height;
			double off = Math.abs(h - c.ground);
			if (off < best) {
				best = off;
				ex = x;
				ez = z;
				eh = h;
			}
		}
		shot(context, server, connection, "minecraft:overworld", name, ex, eh + 3, ez, at[0], c.height - 3, at[1]);
	}

	/** From whichever side of a spot is lowest, {@code dist} away and {@code up} above it, looking at the spot (+lookUp). */
	private static void below(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							  String name, double[] at, double dist, double up, double lookUp) {
		double best = 1e9, ex = at[0], ez = at[1];
		for (int k = 0; k < 16; k++) {
			double t = k * Math.PI / 8;
			double x = at[0] + Math.cos(t) * dist, z = at[1] + Math.sin(t) * dist;
			double h = HeresyTerrain.column(x, z).height;
			if (h < best) {
				best = h;
				ex = x;
				ez = z;
			}
		}
		double ground = HeresyTerrain.column(at[0], at[1]).ground;
		shot(context, server, connection, "minecraft:overworld", name, ex, best + up, ez, at[0], ground + lookUp, at[1]);
	}

	private static void city(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							 String name, double[] eye, double up, double[] look) {
		double eh = HeresyTerrain.column(eye[0], eye[1]).height;
		double lh = HeresyTerrain.column(look[0], look[1]).height;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], eh + up, eye[1], look[0], lh, look[1]);
	}

	private static void blood(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							  String name, double[] eye, double up, double[] look, double lookUp) {
		double eh = ViolenceTerrain.column(eye[0], eye[1]).height;
		double lh = ViolenceTerrain.column(look[0], look[1]).height;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], Math.max(eh, 27) + up, eye[1], look[0], lh + lookUp, look[1]);
	}

	private static void mud(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							String name, double[] eye, double up, double[] look) {
		double eh = GluttonyTerrain.column(eye[0], eye[1]).height;
		double lh = GluttonyTerrain.column(look[0], look[1]).height;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], eh + up, eye[1], look[0], lh, look[1]);
	}

	private static void rock(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							 String name, double[] eye, double up, double[] look) {
		double eh = LustTerrain.column(eye[0], eye[1]).height;
		double lh = LustTerrain.column(look[0], look[1]).height;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], eh + up, eye[1], look[0], lh, look[1]);
	}

	private static void ice(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							String name, double[] eye, double up, double[] look) {
		double eh = TreacheryTerrain.column(eye[0], eye[1]).height;
		double lh = TreacheryTerrain.column(look[0], look[1]).height;
		shot(context, server, connection, "minecraft:overworld", name, eye[0], eh + up, eye[1], look[0], lh, look[1]);
	}

	/** A point at an angle (degrees) and radius as drawn at the first map size (scaled like everything else). */
	private static double[] polar(double degrees, double radius) {
		double t = Math.toRadians(degrees);
		double r = radius * InfernoGeometry.SCALE / 2.5;
		return new double[]{Math.cos(t) * r, Math.sin(t) * r};
	}

	private static void shot(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							 String dimension, String name, double x, double y, double z, double lx, double ly, double lz) {
		server.runCommand(String.format(Locale.ROOT, "execute in %s run tp Player0 %.1f %.1f %.1f facing %.1f %.1f %.1f", dimension, x, y, z, lx, ly, lz));
		context.waitTicks(30);
		settle(context, connection);
		context.waitTicks(40);
		snap(context, name);
	}

	private static void snap(ClientGameTestContext context, String name) {
		// Virgil's tips and a boss's name card draw even with the HUD hidden: clear them for the picture
		context.runOnClient(client -> {
			net.thesmallthings.hellcraft.client.dialogue.DialogueHud.reset();
			net.thesmallthings.hellcraft.client.cutscene.CutscenePlayer.reset();
		});
		context.waitTicks(1);
		java.nio.file.Path saved = context.takeScreenshot(TestScreenshotOptions.of("showcase_" + name).withSize(1920, 1080));
		System.out.println("Showcase picture: " + saved.toAbsolutePath());
	}

	/**
	 * Waits for the chunks round the camera to arrive from the server and then to draw, each for up to SETTLE ticks, and
	 * says how long each took. (The chunks come at full speed: gametest/mixin/ChunkBatchSizeCalculatorMixin.)
	 */
	private static void settle(ClientGameTestContext context, TestDedicatedServerConnection connection) {
		long start = System.currentTimeMillis();
		try {
			connection.waitForChunksDownload(SETTLE);
		} catch (AssertionError e) {
			System.out.println("Showcase: not every chunk arrived in time");
		}
		long arrived = System.currentTimeMillis();
		try {
			connection.waitForChunksRender(SETTLE);
		} catch (AssertionError e) {
			System.out.println("Showcase: not every chunk drew in time; taking the picture anyway");
		}
		System.out.printf("Showcase: chunks arrived in %d s, drew in %d s%n", (arrived - start) / 1000, (System.currentTimeMillis() - arrived) / 1000);
	}

	/** The Noble Castle from the air, or its court with the shades. */
	private static void castle(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							   boolean aerial, int site) {
		int cx = NobleCastle.siteX(site);
		int cz = NobleCastle.siteZ(site);
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", cx - 56, cz - 56, cx + 56, cz + 56));
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + 3, cz - 12));
		if (aerial) {
			shot(context, server, connection, "minecraft:overworld", site == 0 ? "castle" : "castle_" + site, cx + 70, ground + 30, cz + 58, cx, ground + 4, cz);
		} else {
			server.computeOnServer(s -> Shades.ensure(s.overworld(), site, false));
			shot(context, server, connection, "minecraft:overworld", site == 0 ? "castle_court" : "castle_court_" + site, cx + 4.5, ground + 3, cz - 17.5, cx, ground + 2, cz);
		}
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d %d %d", cx - 56, cz - 56, cx + 56, cz + 56));
	}

	/** A watchtower on the Fen's shore, its beacon lit against the red sky. */
	private static void fen(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		int[] tower = Fen.tower(0);
		int base = WatchtowerFeature.base(tower);
		shot(context, server, connection, "minecraft:overworld", "fen", tower[0] + 26, base + 6, tower[1] + 22, tower[0], base + 12, tower[1]);
	}

	/** A group of the damned suffering their punishment, a little way off the east road, seen from a few blocks away. */
	private static void damned(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
							   Punishment punishment, double r, double z0, double far, double up) {
		double x = s(r);
		double z = z0;
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f 200 %.1f", x, z));
		context.waitTicks(10);
		settle(context, connection);
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) x, (int) z));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %d %.1f", x, ground + 6, z));
		context.waitTicks(10);
		settle(context, connection);
		List<Integer> ids = server.computeOnServer(s -> Torments.spawnNear(s.overworld(), punishment, x, z, 3, 40, 400).stream()
				.map(Entity::getId).toList());
		if (ids.isEmpty()) {
			throw new AssertionError("nowhere near " + (int) x + ", " + (int) z + " to show " + punishment.id());
		}
		Vec3 at = server.computeOnServer(s -> s.overworld().getEntity(ids.getFirst()).position());
		double dx = x - at.x;
		double dz = z - at.z;
		double len = Math.max(0.1, Math.hypot(dx, dz));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.2f %.2f %.2f facing %.2f %.2f %.2f", at.x + dx / len * far, at.y + up,
				at.z + dz / len * far, at.x, at.y + 1.2, at.z));
		context.waitTicks(5);
		settle(context, connection);
		context.waitTicks(30);
		snap(context, "damned_" + punishment.id());
		server.computeOnServer(s -> {
			s.overworld().getEntitiesOfClass(Damned.class, new AABB(x - 80, -64, z - 80, x + 80, 320, z + 80)).forEach(Entity::discard);
			return null;
		});
	}

	/**
	 * A guardian woken in its lair against a dummy, the camera low and far off on the dummy's side so it faces us: each
	 * attack is shot the given ticks after it starts, as its danger mark fills.
	 */
	private static void guardian(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
								 Guardian guardian, double far, double up, String[] attacks, int[] after) {
		String dimension = guardian.inNether() ? "minecraft:the_nether" : guardian.inParadiso() ? "hellcraft:paradiso" : "minecraft:overworld";
		int x;
		int z;
		int ground;
		if (guardian == Guardian.VULCAN) {
			x = 1;
			z = -2;
			ground = 70;
		} else if (guardian == Guardian.SERAPH) {
			double[] c = ParadisoGeometry.centre(Sphere.PRIMUM_MOBILE);
			x = (int) c[0];
			z = (int) c[1];
			ground = ParadisoGeometry.topY(Sphere.PRIMUM_MOBILE) + 1;
		} else {
			x = guardian.lairColumn().getX();
			z = guardian.lairColumn().getZ();
			server.runCommand(String.format(Locale.ROOT, "forceload add %d %d", x, z));
			ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
		}
		// from the lair towards the centre of the world (or the south-west in the realms), a little to one side
		double ax = guardian.inNether() || guardian.inParadiso() ? -1 : -x;
		double az = guardian.inNether() || guardian.inParadiso() ? -0.8 : -z + 0.35 * x;
		double len = Math.max(1, Math.hypot(ax, az));
		ax /= len;
		az /= len;
		server.runCommand(String.format(Locale.ROOT, "execute in %s run tp Player0 %.1f %.1f %.1f facing %d %d %d", dimension,
				x + ax * far, ground + up, z + az * far, x, ground + 4, z));
		context.waitTicks(20);
		settle(context, connection);
		String out = server.computeOnServer(s -> GuardianManager.summon(s, guardian));
		if (!out.contains("awakens")) {
			throw new AssertionError(guardian.id() + " could not be summoned: " + out);
		}
		server.runCommand(String.format(Locale.ROOT, "execute in %s run summon minecraft:villager %.1f %d %.1f {NoAI:1b,Invulnerable:1b,"
				+ "PersistenceRequired:1b,Silent:1b,Tags:[\"fight_dummy\"]}", dimension, x + ax * 5, ground, z + az * 5));
		for (int i = 0; i < attacks.length; i++) {
			String attack = attacks[i];
			// wait out the entrance: try the attack until the fight takes it
			boolean used = false;
			for (int t = 0; t < 40 && !used; t++) {
				context.waitTicks(10);
				used = server.computeOnServer(s -> GuardianManager.attack(guardian, attack)).contains(" uses ");
			}
			if (!used) {
				throw new AssertionError(guardian.id() + " never used " + attack);
			}
			context.waitTicks(after[i]);
			snap(context, guardian.id() + "_" + attack);
			context.waitTicks(60);
		}
		server.computeOnServer(s -> GuardianManager.slay(guardian));
		context.waitTicks(80);
		server.runCommand(String.format(Locale.ROOT, "execute in %s run kill @e[tag=fight_dummy]", dimension));
		if (!guardian.inNether() && !guardian.inParadiso()) {
			server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d", x, z));
		}
	}
}
