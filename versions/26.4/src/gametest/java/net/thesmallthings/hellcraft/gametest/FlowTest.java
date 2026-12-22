package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.client.DashKey;
import net.thesmallthings.hellcraft.client.combat.LockOn;
import net.thesmallthings.hellcraft.entity.boss.BossEntity;
import net.thesmallthings.hellcraft.hazard.guardian.Guardian;
import net.thesmallthings.hellcraft.hazard.guardian.GuardianManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * The guardians' strings of blows, in their own lairs in an Inferno world (screenshots flow_<guardian>_<attack>_<tick>):
 * each attack is used on a dummy seven blocks off and filmed from the side, and a boss that steps into its blows must have
 * come closer by the end. Then the player's own: lock-on, rush, cuts and rolls (flow_player_*). HELLCRAFT_FLOW names the guardians to film (or `all`), a picture every other tick; without it, two
 * of them, a few pictures each.
 */
public class FlowTest implements FabricClientGameTest {
	private static final Map<Guardian, List<String>> ATTACKS = new LinkedHashMap<>();
	/** Those that stand where they are (rooted, coiled, in the water, or in the air). */
	private static final List<Guardian> ROOTED = List.of(Guardian.MINOS, Guardian.FARINATA, Guardian.PHLEGYAS, Guardian.FURIES, Guardian.GERYON);

	static {
		ATTACKS.put(Guardian.MINOTAUR, List.of("rush", "leap"));
		ATTACKS.put(Guardian.CERBERUS, List.of("maul", "pounce"));
		ATTACKS.put(Guardian.PLUTUS, List.of("pummel"));
		ATTACKS.put(Guardian.MINOS, List.of("rend"));
		ATTACKS.put(Guardian.PHLEGYAS, List.of("flurry"));
		ATTACKS.put(Guardian.FARINATA, List.of("scorn"));
		ATTACKS.put(Guardian.FURIES, List.of("cross"));
		ATTACKS.put(Guardian.GERYON, List.of("passes"));
	}

	/**
	 * Takes a picture; or, with HELLCRAFT_FLOW_VIDEO set, none (each one holds the game up), for a screen recorder
	 * (ffmpeg -f x11grab) to film it running: the FLOWVIDEO lines say when each part begins (milliseconds since 1970).
	 */
	private static void shot(ClientGameTestContext context, String name) {
		if (System.getenv("HELLCRAFT_FLOW_VIDEO") == null) {
			context.takeScreenshot(name);
		} else if (name.endsWith("_01") || name.endsWith("_03") || name.endsWith("_lock")) {
			System.out.println("FLOWVIDEO " + System.currentTimeMillis() + " " + name);
		}
	}

	/** Puts the test's server on another port (HELLCRAFT_TEST_PORT), to run beside a server that already holds 25565. */
	static Properties port(Properties properties) {
		String port = System.getenv("HELLCRAFT_TEST_PORT");
		if (port != null) {
			properties.setProperty("server-port", port);
			// two worlds made at once can take longer over their first tick than the watchdog allows
			properties.setProperty("max-tick-time", "-1");
		}
		return properties;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		String wanted = System.getenv("HELLCRAFT_FLOW");
		Properties properties = new Properties();
		properties.setProperty("view-distance", "6");
		properties.setProperty("simulation-distance", "5");
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(port(properties));
			 TestDedicatedServerConnection connection = server.connect()) {
			context.runOnClient(client -> {
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			server.runCommand("gamemode spectator Player0");
			server.runCommand("hellcraft holiday none");
			server.runCommand("effect give Player0 minecraft:night_vision infinite 0 true");
			for (Map.Entry<Guardian, List<String>> e : ATTACKS.entrySet()) {
				String id = e.getKey().name().toLowerCase(Locale.ROOT);
				boolean film = wanted != null && (wanted.equals("all") || List.of(wanted.split(",")).contains(id));
				if (film || wanted == null && (e.getKey() == Guardian.MINOTAUR || e.getKey() == Guardian.CERBERUS)) {
					fight(context, server, connection, e.getKey(), id, e.getValue(), film ? 3 : 14);
				}
			}
			if (wanted == null || wanted.equals("all") || List.of(wanted.split(",")).contains("player")) {
				player(context, server, connection);
			}
		}
	}

	private static void fight(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, Guardian g, String id,
							  List<String> attacks, int every) {
		int x = g.lairColumn().getX();
		int z = g.lairColumn().getZ();
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", x - 24, z - 24, x + 24, z + 24));
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + 3, z));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d facing %d %d %d", x, ground + 5, z - 14, x, ground + 3, z));
		context.waitTicks(20);
		connection.waitForChunksRender();
		String out = server.computeOnServer(s -> GuardianManager.summon(s, g));
		if (!out.contains("awakens")) {
			throw new AssertionError(id + " could not be summoned: " + out);
		}
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:villager %d %d %d {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[\"flow_dummy\"]}",
				x + 9, ground, z));
		context.waitTicks(300);
		for (String attack : attacks) {
			// the dummy well off from it, the camera to the side of the line between them
			Vec3 boss = server.computeOnServer(s -> body(s.overworld().getAllEntities()).position());
			double way = Math.atan2(z + 0.5 - boss.z, x + 0.5 - boss.x);
			double off = 8;
			double dx = boss.x + Math.cos(way) * off;
			double dz = boss.z + Math.sin(way) * off;
			int dy = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(dx), (int) Math.floor(dz)));
			server.runCommand(String.format(Locale.ROOT, "tp @e[tag=flow_dummy] %.2f %d %.2f", dx, dy, dz));
			double mx = (boss.x + dx) / 2;
			double mz = (boss.z + dz) / 2;
			server.runCommand(String.format(Locale.ROOT, "tp Player0 %.2f %.2f %.2f facing %.2f %.2f %.2f", mx - Math.sin(way) * 8.5, dy + 3.2, mz + Math.cos(way) * 8.5,
					mx, dy + 1.8, mz));
			context.waitTicks(12);
			double before = server.computeOnServer(s -> flat(body(s.overworld().getAllEntities()).position(), dx, dz));
			String used = server.computeOnServer(s -> GuardianManager.attack(g, attack));
			if (!used.contains(" uses ")) {
				throw new AssertionError(id + " could not use " + attack + ": " + used);
			}
			double nearest = before;
			for (int t = 0; t < 84; t += every) {
				context.waitTicks(every);
				nearest = Math.min(nearest, server.computeOnServer(s -> flat(body(s.overworld().getAllEntities()).position(), dx, dz)));
				shot(context, String.format(Locale.ROOT, "flow_%s_%s_%02d", id, attack, t + every));
			}
			double after = nearest;
			System.out.printf(Locale.ROOT, "FLOWTEST %s %s: %.1f blocks off, then %.1f%n", id, attack, before, after);
			if (!ROOTED.contains(g) && before > 7 && after > before - 1.5) {
				throw new AssertionError(id + " didn't step into its " + attack + ": " + before + " blocks off, then " + after);
			}
			context.waitTicks(30);
		}
		server.computeOnServer(s -> GuardianManager.slay(g));
		server.runCommand("kill @e[tag=flow_dummy]");
		context.waitTicks(60);
		server.runCommand("forceload remove all");
	}

	/** The player's side of it: lock on to a foe, rush at it, cut, roll round it, let go (screenshots flow_player_*). */
	private static void player(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		int x = Guardian.CERBERUS.lairColumn().getX();
		int z = Guardian.CERBERUS.lairColumn().getZ();
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", x - 24, z - 24, x + 24, z + 24));
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
		server.runCommand("gamemode creative Player0");
		server.runCommand("item replace entity Player0 weapon.mainhand with hellcraft:bloodletter");
		// nothing but the husks to lock on to: Hell's own monsters roam here too
		server.runCommand("gamerule spawn_mobs false");
		server.runCommand("kill @e[type=!player,distance=0..]");
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d facing %d %d %d", x - 9, ground, z, x + 9, ground + 1, z + 3));
		for (int i = 0; i < 2; i++) {
			server.runCommand(String.format(Locale.ROOT, "summon minecraft:husk %d %d %d {NoAI:1b,PersistenceRequired:1b,Tags:[\"flow_dummy\"],"
					+ "attributes:[{id:\"minecraft:max_health\",base:1000}],Health:1000f}", x + 8, ground, z + i * 6));
		}
		context.waitTicks(30);
		connection.waitForChunksRender();
		context.runOnClient(client -> LockOn.filming = true);
		context.getInput().pressKey(DashKey.LOCK_ON);
		context.waitTicks(16);
		shot(context, "flow_player_lock");
		Vec3 start = context.computeOnClient(client -> client.player.position());
		double before = context.computeOnClient(client -> {
			if (LockOn.target() == null || client.options.getCameraType().isFirstPerson()) {
				throw new AssertionError("the Lock-on key should hold on the husk, from behind the shoulder: " + LockOn.target());
			}
			if (!(LockOn.target() instanceof Husk)) {
				throw new AssertionError("the Lock-on key took something else than a husk: " + LockOn.target());
			}
			return (double) client.player.distanceTo(LockOn.target());
		});
		context.getInput().holdKey(options -> options.keyUp);
		context.getInput().pressKey(DashKey.DASH);
		for (int t = 1; t <= 14; t++) {
			context.waitTicks(1);
			shot(context, String.format(Locale.ROOT, "flow_player_rush_%02d", t));
			if (t == 9) {
				context.getInput().releaseKey(options -> options.keyUp);
			}
		}
		double after = context.computeOnClient(client -> (double) client.player.distanceTo(LockOn.target()));
		System.out.printf(Locale.ROOT, "FLOWTEST rush: %.1f blocks off, then %.1f%n", before, after);
		// it stops in front of the foe, though forward stays held: never through it
		boolean through = context.computeOnClient(client -> {
			Vec3 way = LockOn.target().position().subtract(start).multiply(1, 0, 1).normalize();
			return LockOn.target().position().subtract(client.player.position()).dot(way) < 0.7;
		});
		if (through) {
			throw new AssertionError("holding forward after a rush carried the player into its foe");
		}
		if (before < 12 || after > 4.5) {
			throw new AssertionError("a rush should carry the player to its foe: " + before + " blocks off, then " + after);
		}
		for (int cut = 1; cut <= 3; cut++) {
			context.getInput().pressKey(options -> options.keyAttack);
			for (int t = 1; t <= 9; t++) {
				context.waitTicks(1);
				if (t % 2 == 1) {
					shot(context, String.format(Locale.ROOT, "flow_player_cut%d_%02d", cut, t));
				}
			}
		}
		context.waitTicks(20);
		context.getInput().holdKey(options -> options.keyLeft);
		context.waitTicks(6);
		context.getInput().pressKey(DashKey.DASH);
		for (int t = 1; t <= 12; t += 2) {
			context.waitTicks(2);
			shot(context, String.format(Locale.ROOT, "flow_player_roll_%02d", t));
		}
		context.getInput().releaseKey(options -> options.keyLeft);
		// it circled the husk and still faces it
		context.runOnClient(client -> {
			Vec3 to = LockOn.target().position().subtract(client.player.position());
			double off = Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(-to.x, to.z)) - client.player.getYRot()));
			if (off > 15) {
				throw new AssertionError("locked on, the player should keep facing the foe, not " + off + " degrees off it");
			}
		});
		context.getInput().pressKey(DashKey.LOCK_ON);
		context.waitTicks(4);
		context.runOnClient(client -> {
			if (LockOn.target() != null || !client.options.getCameraType().isFirstPerson()) {
				throw new AssertionError("the key again should let go and give the view back");
			}
			LockOn.filming = false;
		});
		server.runCommand("kill @e[tag=flow_dummy]");
		server.runCommand("gamemode spectator Player0");
	}

	private static double flat(Vec3 at, double x, double z) {
		return Math.hypot(at.x - x, at.z - z);
	}

	private static BossEntity body(Iterable<Entity> all) {
		BossEntity found = null;
		for (Entity e : all) {
			if (e instanceof BossEntity b && b.isAlive()) {
				found = found == null ? b : found;
			}
		}
		if (found == null) {
			throw new AssertionError("no guardian in the lair");
		}
		return found;
	}
}
