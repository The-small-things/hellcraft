package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.thesmallthings.hellcraft.blood.HellItems;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.client.hud.Minimap;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.entity.monster.Thief;

import java.util.List;
import java.util.Locale;

/**
 * Malebolge's thieves and what keeps them off: a thief takes a few of one thing and never gear or hearts, glows and can be
 * run down (thieves_robbed); a Warding Censer in the off hand keeps a thief and a husk from its holder, burning as it does
 * (thieves_censer), until the holder strikes one. And the damned show on the minimap as their own small heads, unless turned
 * off (minimap_damned; with Xaero's Minimap in HELLCRAFT_EXTRA_MODS, minimap_xaero shows its icon for them).
 */
public class ThievesTest implements FabricClientGameTest {
	/** A sprint on flat ground, in blocks a second. */
	private static final double SPRINT = 5.6;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			run(world, "time set noon");
			run(world, "difficulty normal");
			run(world, "gamerule spawn_mobs false");
			run(world, "kill @e[type=!player]");
			// a level floor of its own, so nothing is stuck behind a tree
			run(world, "execute at Player0 run fill ~-30 150 ~-30 ~30 150 ~30 minecraft:stone");
			run(world, "execute at Player0 run tp Player0 ~ 151 ~ 0 10");
			context.waitTicks(20);
			robbed(context, world);
			censer(context, world);
			damned(context, world);
		}
	}

	private static void robbed(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "gamemode survival Player0");
		run(world, "clear Player0");
		run(world, "item replace entity Player0 inventory.0 with minecraft:bread 64");
		run(world, "item replace entity Player0 inventory.1 with minecraft:iron_sword");
		run(world, "item replace entity Player0 inventory.2 with hellcraft:blood_heart 3");
		run(world, "execute at Player0 run summon hellcraft:thief ~ ~ ~5");
		int waited = 0;
		while (waited < 300 && !world.getServer().computeOnServer(s -> thief(s) != null && thief(s).carrying())) {
			context.waitTicks(5);
			waited += 5;
		}
		String has = world.getServer().computeOnServer(s -> "bread " + count(s, Items.BREAD) + ", sword " + count(s, Items.IRON_SWORD)
				+ ", hearts " + count(s, HellItems.BLOOD_HEART));
		if (!has.equals("bread 56, sword 1, hearts 3")) {
			throw new AssertionError("after a theft the soul should have bread 56, sword 1, hearts 3, not " + has);
		}
		context.waitTicks(20);
		Vec3 from = world.getServer().computeOnServer(s -> thief(s).position());
		context.waitTicks(20);
		Vec3 to = world.getServer().computeOnServer(s -> thief(s).position());
		double speed = to.subtract(from).horizontalDistance();
		boolean glows = world.getServer().computeOnServer(s -> thief(s).isCurrentlyGlowing());
		context.takeScreenshot("thieves_robbed");
		System.out.println("THIEVESTEST robbed after " + waited + " ticks; it flees at " + String.format(Locale.ROOT, "%.2f", speed) + " blocks a second");
		if (!glows || speed < 1 || speed > SPRINT) {
			throw new AssertionError("a thief with its hands full should glow and be slower than a sprint: glows=" + glows + ", " + speed + " blocks a second");
		}
		// a second thief leaves a soul just robbed its things
		run(world, "kill @e[type=hellcraft:thief]");
		run(world, "kill @e[type=item]");
		run(world, "execute at Player0 run summon hellcraft:thief ~ ~ ~3");
		context.waitTicks(100);
		int bread = world.getServer().computeOnServer(s -> count(s, Items.BREAD));
		if (bread != 56) {
			throw new AssertionError("a soul was robbed twice within the grace: " + bread + " bread left");
		}
		run(world, "kill @e[type=hellcraft:thief]");
	}

	private static void censer(ClientGameTestContext context, TestSingleplayerContext world) {
		int grace = world.getServer().computeOnServer(s -> {
			int was = HellConfig.get().thiefGraceSeconds;
			HellConfig.get().thiefGraceSeconds = 0;
			return was;
		});
		run(world, "effect give Player0 minecraft:instant_health 1 5 true");
		run(world, "item replace entity Player0 weapon.offhand with hellcraft:warding_censer");
		run(world, "execute at Player0 run summon hellcraft:thief ~2 ~ ~5");
		run(world, "execute at Player0 run summon minecraft:husk ~-2 ~ ~5 {PersistenceRequired:1b}");
		context.waitTicks(10);
		float health = world.getServer().computeOnServer(s -> player(s).getHealth());
		double nearest = Double.MAX_VALUE;
		for (int i = 0; i < 40; i++) {
			context.waitTicks(5);
			if (i == 6) {
				context.takeScreenshot("thieves_censer");
			}
			if (i > 10) {
				nearest = Math.min(nearest, world.getServer().computeOnServer(s -> monsters(s).stream().mapToDouble(m -> m.distanceTo(player(s))).min().orElse(0)));
			}
		}
		int bread = world.getServer().computeOnServer(s -> count(s, Items.BREAD));
		float after = world.getServer().computeOnServer(s -> player(s).getHealth());
		int burned = world.getServer().computeOnServer(s -> player(s).getOffhandItem().getDamageValue());
		System.out.println("THIEVESTEST censer: nearest " + nearest + ", burned " + burned + ", health " + health + " to " + after + ", bread " + bread);
		if (bread != 56 || after < health || nearest < 4 || burned < 1 || burned > 12) {
			throw new AssertionError("the censer should keep a thief and a husk off: nearest " + nearest + ", burned " + burned + ", health " + health
					+ " to " + after + ", bread " + bread);
		}
		// strike the husk: it comes on all the same
		boolean comes = world.getServer().computeOnServer(s -> {
			ServerPlayer p = player(s);
			Mob husk = monsters(s).stream().filter(m -> !(m instanceof Thief)).findFirst().orElseThrow();
			husk.teleportTo(p.getX(), p.getY(), p.getZ() + 3);
			husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
			husk.setTarget(p);
			return husk.getTarget() == p;
		});
		if (!comes) {
			throw new AssertionError("a husk its holder struck still heeds the censer");
		}
		run(world, "kill @e[type=!player]");
		world.getServer().runOnServer(s -> HellConfig.get().thiefGraceSeconds = grace);
	}

	private static void damned(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "gamemode creative Player0");
		run(world, "execute at Player0 run summon hellcraft:damned ~6 ~ ~5 {NoAI:1b}");
		run(world, "execute at Player0 run summon hellcraft:damned ~-7 ~ ~4 {NoAI:1b}");
		run(world, "execute at Player0 run summon minecraft:husk ~ ~ ~9 {NoAI:1b,PersistenceRequired:1b}");
		context.runOnClient(client -> Settings.minimap().zoom = 2);
		context.waitTicks(30);
		int shown = context.computeOnClient(client -> Minimap.damnedDrawn());
		context.takeScreenshot("minimap_damned");
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("xaerominimap")) {
			context.runOnClient(client -> Settings.minimap().on = false);
			// (Xaero's shows icons while the player list key is held, by default)
			context.getInput().holdKey(options -> options.keyPlayerList);
			context.waitTicks(40);
			context.takeScreenshot("minimap_xaero");
			context.getInput().releaseKey(options -> options.keyPlayerList);
			context.runOnClient(client -> Settings.minimap().on = true);
		}
		context.runOnClient(client -> Settings.minimap().damned = false);
		context.waitTicks(5);
		int hidden = context.computeOnClient(client -> Minimap.damnedDrawn());
		context.runOnClient(client -> {
			Settings.minimap().damned = true;
			Settings.minimap().zoom = 3;
			client.gui.setScreen(new net.thesmallthings.hellcraft.client.hud.MinimapScreen(null));
		});
		context.waitTicks(5);
		context.takeScreenshot("minimap_settings");
		context.setScreen(() -> null);
		if (shown != 2 || hidden != 0) {
			throw new AssertionError("the minimap should show 2 of the damned, and none with them turned off: " + shown + ", " + hidden);
		}
	}

	private static void run(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayerByName("Player0");
	}

	private static List<Mob> monsters(MinecraftServer server) {
		return player(server).level().getEntitiesOfClass(Mob.class, player(server).getBoundingBox().inflate(60));
	}

	private static Thief thief(MinecraftServer server) {
		return monsters(server).stream().filter(m -> m instanceof Thief).map(m -> (Thief) m).findFirst().orElse(null);
	}

	private static int count(MinecraftServer server, Item item) {
		return player(server).getInventory().countItem(item);
	}
}
