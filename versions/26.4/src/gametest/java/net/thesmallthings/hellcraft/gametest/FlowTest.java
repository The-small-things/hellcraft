package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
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
 * come closer by the end. HELLCRAFT_FLOW names the guardians to film (or `all`), a picture every other tick; without it, two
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

	@Override
	public void runTest(ClientGameTestContext context) {
		String wanted = System.getenv("HELLCRAFT_FLOW");
		Properties properties = new Properties();
		properties.setProperty("view-distance", "6");
		properties.setProperty("simulation-distance", "5");
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(properties);
			 TestDedicatedServerConnection connection = server.connect()) {
			context.runOnClient(client -> {
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			server.runCommand("gamemode spectator Player0");
			server.runCommand("effect give Player0 minecraft:night_vision infinite 0 true");
			for (Map.Entry<Guardian, List<String>> e : ATTACKS.entrySet()) {
				String id = e.getKey().name().toLowerCase(Locale.ROOT);
				boolean film = wanted != null && (wanted.equals("all") || List.of(wanted.split(",")).contains(id));
				if (film || wanted == null && (e.getKey() == Guardian.MINOTAUR || e.getKey() == Guardian.CERBERUS)) {
					fight(context, server, connection, e.getKey(), id, e.getValue(), film ? 3 : 14);
				}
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
			server.runCommand(String.format(Locale.ROOT, "tp Player0 %.2f %.2f %.2f facing %.2f %.2f %.2f", mx - Math.sin(way) * 11, dy + 4.0, mz + Math.cos(way) * 11,
					mx, dy + 1.8, mz));
			context.waitTicks(12);
			double before = server.computeOnServer(s -> flat(body(s.overworld().getAllEntities()).position(), dx, dz));
			String used = server.computeOnServer(s -> GuardianManager.attack(g, attack));
			if (!used.contains(" uses ")) {
				throw new AssertionError(id + " could not use " + attack + ": " + used);
			}
			for (int t = 0; t < 84; t += every) {
				context.waitTicks(every);
				context.takeScreenshot(String.format(Locale.ROOT, "flow_%s_%s_%02d", id, attack, t + every));
			}
			double after = server.computeOnServer(s -> flat(body(s.overworld().getAllEntities()).position(), dx, dz));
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
