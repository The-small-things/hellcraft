package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.thesmallthings.hellcraft.blood.BloodItems;
import net.thesmallthings.hellcraft.blood.HellItems;
import net.thesmallthings.hellcraft.blood.Relics;
import net.thesmallthings.hellcraft.client.combat.anim.Settings;
import net.thesmallthings.hellcraft.client.layer.MobHealthBars;

/**
 * The Blood Heart HUD and the blood items, in single player: hearts rimmed in a prestige rank's colour, and the
 * five blood items in the hotbar and the inventory, the Halo and Seraph Wings as worn, and mobs' health bars.
 */
public class HudTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		names(context);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamemode survival Player0");
			world.getServer().runCommand("hellcraft player Player0 prestige set 3");
			world.getServer().runCommand("give Player0 hellcraft:blood_heart 3");
			world.getServer().runCommand("give Player0 hellcraft:blood_fragment 8");
			world.getServer().runCommand("give Player0 hellcraft:lucifers_bane");
			world.getServer().runCommand("give Player0 hellcraft:vigil_candle 2");
			world.getServer().runCommand("give Player0 hellcraft:soul_anchor");
			// the blood gear, real items since 3.0, an infernal piece, and Paradiso's relics
			for (String gear : new String[]{"bloodletter", "reaper_of_minos", "tithe_axe", "blood_pickaxe", "blood_helmet", "blood_chestplate",
					"blood_leggings", "blood_boots", "infernal_bloodletter", "infernal_blood_helmet", "infernal_blood_chestplate", "halo", "seraph_wings", "beatrices_rose"}) {
				world.getServer().runCommand("give Player0 hellcraft:" + gear);
			}
			context.waitTicks(20);
			int carried = world.getServer().computeOnServer(server -> {
				var player = server.getPlayerList().getPlayerByName("Player0");
				return BloodItems.countHearts(player) + BloodItems.countFragments(player);
			});
			if (carried != 11) {
				throw new AssertionError("expected 3 Blood Hearts and 8 Blood Fragments, counted " + carried);
			}
			context.takeScreenshot("hud_blood_hearts_rank3");
			context.setScreen(() -> new InventoryScreen(context.computeOnClient(client -> client.player)));
			context.waitTicks(5);
			context.takeScreenshot("inventory_blood_items");
			if (!context.computeOnClient(client -> client.player.getInventory().contains(stack -> stack.is(HellItems.BLOOD_HEART)))) {
				throw new AssertionError("the client doesn't see the Blood Hearts in the inventory");
			}
			relicsWorn(context, world);
			armourWorn(context, world);
			doubleUse(context, world);
			altarTakesTheClick(context, world);
			healthBars(context, world);
			newHud(context, world);
			spawnEggs(context, world);
			creativeTab(context, world);
			hoardedGold(context, world);
		}
	}

	/**
	 * The creative menu: every item and block of Hellcraft's is in its tab (creative_tab, creative_tab_end), and the Keys of
	 * Peter taken from it become the real set while nobody has them; a second set crumbles.
	 */
	private static void creativeTab(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		world.getServer().runCommand("clear Player0");
		world.getServer().runCommand("gamemode creative Player0");
		context.waitTicks(10);
		context.setScreen(() -> context.computeOnClient(client -> new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(
				client.player, client.level.enabledFeatures(), false)));
		context.waitTicks(5);
		String missing = context.computeOnClient(client -> {
			var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
			var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
			var tab = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.getValue(net.thesmallthings.hellcraft.HellcraftMod.id("hellcraft"));
			java.util.Set<net.minecraft.world.item.Item> shown = new java.util.HashSet<>();
			tab.getDisplayItems().forEach(stack -> shown.add(stack.getItem()));
			java.util.List<String> wrong = new java.util.ArrayList<>();
			items.forEach(item -> {
				if (items.getKey(item).getNamespace().equals("hellcraft") && !shown.contains(item)) {
					wrong.add(items.getKey(item).toString());
				}
			});
			blocks.forEach(block -> {
				if (blocks.getKey(block).getNamespace().equals("hellcraft") && !shown.contains(block.asItem())) {
					wrong.add("block " + blocks.getKey(block));
				}
			});
			// Fabric's own page of tabs: Hellcraft's is after vanilla's
			if (!((net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) client.gui.screen()).setSelectedTab(tab)) {
				wrong.add("(the tab itself)");
			}
			return String.join(", ", wrong);
		});
		if (!missing.isEmpty()) {
			throw new AssertionError("missing from Hellcraft's creative tab: " + missing);
		}
		context.waitTicks(5);
		// (away from the items, so no tooltip covers them)
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(2);
		context.takeScreenshot("creative_tab");
		context.runOnClient(client -> client.gui.screen().mouseScrolled(client.getWindow().getGuiScaledWidth() / 2.0,
				client.getWindow().getGuiScaledHeight() / 2.0, 0, -100));
		context.waitTicks(5);
		context.takeScreenshot("creative_tab_end");
		context.setScreen(() -> null);

		// two sets of the Keys, as the menu puts them in the hotbar
		for (int set = 0; set < 2; set++) {
			int slot = 36 + set;
			context.runOnClient(client -> client.gameMode.handleCreativeModeItemAdd(
					new net.minecraft.world.item.ItemStack(net.thesmallthings.hellcraft.blood.HellItems.KEYS_OF_PETER), slot));
			context.waitTicks(45);
		}
		String keys = world.getServer().computeOnServer(server -> {
			var inventory = server.getPlayerList().getPlayerByName("Player0").getInventory();
			int real = 0;
			int all = 0;
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				var stack = inventory.getItem(i);
				all += net.thesmallthings.hellcraft.blood.KeysOfPeter.isKeys(stack) ? 1 : 0;
				real += net.thesmallthings.hellcraft.blood.KeysOfPeter.current(server, stack) ? 1 : 0;
			}
			return real + " real of " + all;
		});
		world.getServer().runCommand("clear Player0");
		world.getServer().runCommand("hellcraft keys return");
		world.getServer().runCommand("gamemode survival Player0");
		context.waitTicks(10);
		if (!keys.equals("1 real of 1")) {
			throw new AssertionError("two sets of the Keys of Peter from the creative menu should leave one real set, found " + keys);
		}
	}

	/** The creatures' spawn eggs (entity/SpawnEggs), all eleven in the inventory (inventory_spawn_eggs). */
	private static void spawnEggs(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		world.getServer().runCommand("clear Player0");
		int eggs = world.getServer().computeOnServer(server -> {
			var player = server.getPlayerList().getPlayerByName("Player0");
			net.thesmallthings.hellcraft.entity.SpawnEggs.EGGS.values().forEach(egg -> player.getInventory().add(new net.minecraft.world.item.ItemStack(egg)));
			return net.thesmallthings.hellcraft.entity.SpawnEggs.EGGS.size();
		});
		if (eggs != 11) {
			throw new AssertionError("expected 11 spawn eggs, found " + eggs);
		}
		context.waitTicks(10);
		context.setScreen(() -> new InventoryScreen(context.computeOnClient(client -> client.player)));
		context.waitTicks(5);
		context.takeScreenshot("inventory_spawn_eggs");
		context.setScreen(() -> null);
	}

	/**
	 * The HUD of 3.6.1: the blood aura on hotbar slots with a Blood Art ready (hud_blood_aura), the Blood Oath meter over the
	 * stamina bar (hud_oath_meter), the style panel at S, SSS and HELLISH (hud_style_*), the rank bonus on the server, the
	 * minimap in its shapes and views (hud_minimap_*), and everything at once with boss bars, effects and messages, checking
	 * that HudLayout put nothing over anything else (hud_chaos).
	 */
	private static void newHud(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("item replace entity Player0 hotbar.0 with hellcraft:bloodletter");
		world.getServer().runCommand("item replace entity Player0 hotbar.1 with hellcraft:reaper_of_minos");
		world.getServer().runCommand("item replace entity Player0 hotbar.4 with hellcraft:tithe_axe");
		context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
		world.getServer().runCommand("hellcraft give Player0 charge");
		context.waitTicks(20);
		boolean aura = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.BloodAura.shows(client.player, 0)
				&& net.thesmallthings.hellcraft.client.hud.BloodAura.shows(client.player, 4)
				&& !net.thesmallthings.hellcraft.client.hud.BloodAura.shows(client.player, 2));
		if (!aura) {
			throw new AssertionError("a full charge should put the blood aura on the hell weapons' slots (and only theirs)");
		}
		boolean glint = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayerByName("Player0")
				.getInventory().getItem(0).has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
		if (glint) {
			throw new AssertionError("a charged hell weapon still gets the enchantment glint");
		}
		context.takeScreenshot("hud_blood_aura");
		// an oath being sworn: the meter on the stamina bar, as the server would send it
		context.runOnClient(client -> {
			net.thesmallthings.hellcraft.client.hud.BloodClient.set(100, 420, 3600);
			net.thesmallthings.hellcraft.client.combat.StaminaHud.predict(40);
		});
		context.waitTicks(10);
		context.takeScreenshot("hud_oath_meter");
		if (context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.HudLayout.target(
				net.thesmallthings.hellcraft.client.hud.OathMeter.ID)) == null) {
			throw new AssertionError("the oath meter has no place on the HUD");
		}
		// the Seraph Wings resting after a rush of wind: their line over the oath's, filling back up
		world.getServer().runCommand("item replace entity Player0 armor.chest with hellcraft:seraph_wings");
		world.getServer().runOnServer(server -> {
			var player = server.getPlayerList().getPlayerByName("Player0");
			player.getCooldowns().addCooldown(player.getItemBySlot(EquipmentSlot.CHEST), (int) Relics.WIND_COOLDOWN_TICKS);
		});
		context.waitTicks(40);
		context.takeScreenshot("hud_wings_meter");
		if (context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.HudLayout.target(
				net.thesmallthings.hellcraft.client.hud.WingsMeter.ID)) == null) {
			throw new AssertionError("the Seraph Wings' wind line has no place on the HUD while they rest");
		}
		float resting = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.WingsMeter.resting(0f));
		if (resting <= 0.5f || resting >= 0.95f) {
			throw new AssertionError("the Seraph Wings' line should be about four fifths empty two seconds into their rest, not " + resting);
		}
		if (!context.computeOnClient(net.thesmallthings.hellcraft.client.hud.HudSlots::clear)) {
			throw new AssertionError("the HUD's pieces overlap with the wings' line showing");
		}
		world.getServer().runCommand("item replace entity Player0 armor.chest with air");

		// the style panel at S, SSS and HELLISH
		String[] ranks = {"s", "sss", "hellish"};
		int[] ordinals = {4, 6, 7};
		for (int i = 0; i < ranks.length; i++) {
			int ordinal = ordinals[i];
			context.runOnClient(client -> net.thesmallthings.hellcraft.client.StylePanel.preview(ordinal, 0.65f, "+ SWORD FINISHER x1.6"));
			context.waitTicks(12);
			context.takeScreenshot("hud_style_" + ranks[i]);
		}
		// the rank bonus on the server: HELLISH makes Player0 faster, quicker and longer-reaching; it comes off again
		String bonus = world.getServer().computeOnServer(server -> {
			var player = server.getPlayerList().getPlayerByName("Player0");
			double speed = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
			double reach = player.entityInteractionRange();
			net.thesmallthings.hellcraft.hazard.RankBonus.apply(player, net.thesmallthings.hellcraft.blood.Judgement.Grade.HELLISH);
			double fast = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
			double far = player.entityInteractionRange();
			net.thesmallthings.hellcraft.hazard.RankBonus.clear(player);
			double after = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
			return fast > speed * 1.1 && far > reach + 0.5 && Math.abs(after - speed) < 1.0e-6 ? "ok" : speed + " " + fast + " " + after + " " + reach + " " + far;
		});
		if (!bonus.equals("ok")) {
			throw new AssertionError("the HELLISH rank bonus is wrong: " + bonus);
		}

		// the minimap: a circle turning with the player (the default), a square with north up in the top right, the cave view
		context.waitTicks(40);
		if (context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.Minimap.middleColour()) == 0) {
			throw new AssertionError("the minimap drew nothing");
		}
		context.takeScreenshot("hud_minimap_circle");
		// preloading: past the minimap's own reach, every loaded chunk out to the render distance is looked over too
		String preloaded = "";
		for (int tries = 0; tries < 10 && !preloaded.equals("ok"); tries++) {
			if (tries > 0) {
				context.waitTicks(20);
			}
			preloaded = preloadCheck(context);
		}
		if (!preloaded.equals("ok")) {
			throw new AssertionError("the minimap hasn't preloaded the loaded chunks: " + preloaded);
		}
		context.runOnClient(client -> {
			Settings.MapPrefs p = Settings.minimap();
			p.shape = Settings.Shape.SQUARE;
			p.rotate = false;
			p.corner = Settings.Corner.TOP_RIGHT;
		});
		context.waitTicks(10);
		context.takeScreenshot("hud_minimap_square");
		// texel-perfect: zoomed right in with north up, every block is the same whole number of screen pixels
		for (String block : new String[] {"~3 ~-1 ~ minecraft:gold_block", "~-2 ~-1 ~ minecraft:lapis_block", "~ ~-1 ~4 minecraft:redstone_block",
				"~ ~-1 ~-3 minecraft:diamond_block"}) {
			world.getServer().runCommand("execute at Player0 positioned over world_surface run setblock " + block);
		}
		context.runOnClient(client -> Settings.minimap().zoom = 0);
		context.waitTicks(45);
		String texels = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.Minimap.texelCheck());
		if (texels != null) {
			throw new AssertionError("the minimap's blocks are uneven: " + texels);
		}
		context.takeScreenshot("hud_minimap_close");
		// heads (Tab): a few creatures around the player, drawn with their own faces
		world.getServer().runCommand("execute at Player0 run summon minecraft:zombie ~6 ~ ~3 {NoAI:1b,PersistenceRequired:1b,Tags:[\"hud_test\"]}");
		world.getServer().runCommand("execute at Player0 run summon minecraft:pig ~-5 ~ ~4 {NoAI:1b,Tags:[\"hud_test\"]}");
		world.getServer().runCommand("execute at Player0 run summon minecraft:creeper ~3 ~ ~-6 {NoAI:1b,PersistenceRequired:1b,Tags:[\"hud_test\"]}");
		world.getServer().runCommand("execute at Player0 run summon minecraft:sheep ~-4 ~ ~-5 {NoAI:1b,Tags:[\"hud_test\"]}");
		context.runOnClient(client -> {
			Settings.minimap().zoom = 2;
			net.thesmallthings.hellcraft.client.hud.Minimap.forceHeads = true;
		});
		context.waitTicks(20);
		int heads = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.Minimap.headsDrawn());
		if (heads < 3) {
			throw new AssertionError("the minimap drew " + heads + " heads for four creatures");
		}
		// texel perfect: a zombie's head is 8 by 8 texels, its grown hat layer snapped over the face, not 9 by 9
		String zombie = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.Minimap.headSize("zombie"));
		if (!"8x8".equals(zombie)) {
			throw new AssertionError("the minimap's zombie head is " + zombie + " texels, not 8x8");
		}
		context.takeScreenshot("hud_minimap_heads");
		context.runOnClient(client -> net.thesmallthings.hellcraft.client.hud.Minimap.forceHeads = false);
		world.getServer().runCommand("kill @e[tag=hud_test]");
		context.runOnClient(client -> Settings.minimap().caves = Settings.Caves.ON);
		context.waitTicks(40);
		context.takeScreenshot("hud_minimap_caves");
		context.runOnClient(client -> {
			Settings.MapPrefs p = Settings.minimap();
			p.shape = Settings.Shape.CIRCLE;
			p.rotate = true;
			p.corner = Settings.Corner.TOP_LEFT;
			p.caves = Settings.Caves.AUTO;
			p.zoom = 3;
		});

		// everything at once: boss bars, effects of both kinds, messages, the style panel, stamina, the oath, the minimap
		world.getServer().runCommand("bossbar add hellcraft:hud_test \"A Guardian\"");
		world.getServer().runCommand("bossbar set hellcraft:hud_test players Player0");
		world.getServer().runCommand("effect give Player0 speed 60 0 true");
		world.getServer().runCommand("effect give Player0 strength 60 0 true");
		world.getServer().runCommand("effect give Player0 weakness 60 0 true");
		world.getServer().runCommand("effect give Player0 slowness 60 0 true");
		world.getServer().runCommand("execute as Player0 run hellcraft debug test dialogue");
		context.runOnClient(client -> {
			net.thesmallthings.hellcraft.client.StylePanel.preview(7, 0.4f, "- HIT");
			net.thesmallthings.hellcraft.client.combat.StaminaHud.predict(30);
		});
		// and the hunt's mark (contracts): one soul hunted, one hunter
		world.getServer().runOnServer(sv -> net.thesmallthings.hellcraft.blood.Contracts.preview(sv.getPlayerList().getPlayerByName("Player0"), true));
		context.waitTicks(20);
		java.util.List<String> hunt = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.ContractHud.lines());
		if (!hunt.equals(java.util.List.of("Hunting Farfarello  3 ❤  offline", "Hunted by Malacoda"))) {
			throw new AssertionError("the hunt's mark says " + hunt);
		}
		boolean clear = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.HudLayout.clear());
		String placed = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.hud.HudLayout.everything().toString());
		context.takeScreenshot("hud_chaos");
		if (!clear) {
			throw new AssertionError("HUD elements overlap: " + placed);
		}
		world.getServer().runCommand("bossbar remove hellcraft:hud_test");
		world.getServer().runCommand("effect clear Player0");
		world.getServer().runOnServer(sv -> net.thesmallthings.hellcraft.blood.Contracts.preview(sv.getPlayerList().getPlayerByName("Player0"), false));
		context.runOnClient(client -> {
			net.thesmallthings.hellcraft.client.StylePanel.receive(new net.thesmallthings.hellcraft.net.StylePayload(false, 0, 0, "", 1, ""));
			net.thesmallthings.hellcraft.client.hud.BloodClient.reset();
		});
	}

	/** The blood armour and the infernal (reinforced) armour as worn, front and back (armour_blood_*, armour_infernal_*). */
	private static void armourWorn(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		world.getServer().runCommand("tp Player0 ~ ~ ~ 0 10");
		context.runOnClient(client -> {
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		for (String set : new String[]{"blood", "infernal"}) {
			String prefix = set.equals("blood") ? "" : "infernal_";
			world.getServer().runCommand("item replace entity Player0 armor.head with hellcraft:" + prefix + "blood_helmet");
			world.getServer().runCommand("item replace entity Player0 armor.chest with hellcraft:" + prefix + "blood_chestplate");
			world.getServer().runCommand("item replace entity Player0 armor.legs with hellcraft:" + prefix + "blood_leggings");
			world.getServer().runCommand("item replace entity Player0 armor.feet with hellcraft:" + prefix + "blood_boots");
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(10);
			context.takeScreenshot("armour_" + set + "_front");
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(10);
			context.takeScreenshot("armour_" + set + "_back");
		}
		context.runOnClient(client -> {
			client.options.setCameraType(CameraType.FIRST_PERSON);
			client.gui.hud.toggle();
		});
	}

	/**
	 * One right-click on the ground uses a Hellcraft item once: the click reaches the server as a use on the block and
	 * again as a use in the air, which used to spend two (two Vigil Candles, or 16 fragments into two hearts). The item's
	 * cooldown stops the second, and a quick second click; one a moment later works.
	 */
	private static void doubleUse(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		world.getServer().runCommand("clear Player0");
		world.getServer().runCommand("item replace entity Player0 hotbar.0 with hellcraft:blood_fragment 16");
		world.getServer().runCommand("tp Player0 ~ ~ ~ 0 90");
		context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(4);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		int[] first = carried(world);
		if (first[0] != 1 || first[1] != 8) {
			throw new AssertionError("one click (and a quick second) on the ground made " + first[0] + " Blood Heart(s), leaving "
					+ first[1] + " fragments: expected 1 and 8");
		}
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		int[] second = carried(world);
		if (second[0] != 2 || second[1] != 0) {
			throw new AssertionError("a click after the cooldown made " + second[0] + " heart(s) in all, leaving " + second[1] + " fragments: expected 2 and 0");
		}
	}

	/** The name of the screen this client has open, or null. */
	private static String screen(ClientGameTestContext context) {
		return context.computeOnClient(client -> client.gui.screen() == null ? null : client.gui.screen().getClass().getSimpleName());
	}

	/**
	 * A Blood Altar takes a right-click whatever is in hand, as a crafting table does: a block isn't placed against it (not even
	 * for a moment, on this client alone) and an ender pearl isn't thrown; the menu opens. Sneaking uses the item instead. The
	 * brazier and the bell take the click the same way.
	 */
	private static void altarTakesTheClick(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		world.getServer().runCommand("clear Player0");
		world.getServer().runCommand("execute at Player0 align xz run tp Player0 ~0.5 ~ ~0.5 0 24");
		world.getServer().runCommand("execute at Player0 run fill ~-2 ~ ~1 ~2 ~3 ~5 air");
		world.getServer().runCommand("execute at Player0 run fill ~-1 ~-1 ~2 ~1 ~-1 ~4 crying_obsidian");
		String at = "execute at Player0 run setblock ~ ~ ~3 ";
		for (String block : new String[]{"respawn_anchor", "hellcraft:vigil_brazier", "hellcraft:judgement_bell"}) {
			boolean altar = block.equals("respawn_anchor");
			world.getServer().runCommand(at + block);
			for (String held : new String[]{"cobblestone", "ender_pearl"}) {
				world.getServer().runCommand("item replace entity Player0 hotbar.0 with " + held + " 8");
				context.waitTicks(10);
				if (!context.computeOnClient(client -> client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
						&& hit.getBlockPos().equals(client.player.blockPosition().south(3)))) {
					throw new AssertionError("the player isn't looking at the " + block);
				}
				context.getInput().pressKey(options -> options.keyUse);
				// looked at every tick: a block placed by the client alone is gone again as soon as the server answers
				for (int tick = 0; tick < 10; tick++) {
					String wrong = context.computeOnClient(client -> {
						var player = client.player;
						if (!client.level.getBlockState(player.blockPosition().south(2)).isAir()) {
							return "placed the block";
						}
						int left = player.getInventory().getItem(0).getCount();
						return left == 8 ? null : "used the item (" + left + " of 8 left)";
					});
					if (wrong != null) {
						throw new AssertionError("a right-click on " + block + " with " + held + " in hand " + wrong + ", tick " + tick);
					}
					context.waitTick();
				}
				if (altar != (screen(context) != null)) {
					throw new AssertionError("a right-click on " + block + " with " + held + " in hand: menu open should be " + altar + ", found " + screen(context));
				}
				context.setScreen(() -> null);
				context.waitTicks(5);
			}
		}
		// sneaking builds against the altar
		world.getServer().runCommand(at + "respawn_anchor");
		world.getServer().runCommand("item replace entity Player0 hotbar.0 with cobblestone 8");
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.getInput().releaseKey(options -> options.keyShift);
		boolean built = world.getServer().computeOnServer(server -> {
			var player = server.getPlayerList().getPlayerByName("Player0");
			return player.getInventory().getItem(0).getCount() == 7;
		});
		if (!built || screen(context) != null) {
			throw new AssertionError("sneaking with a block in hand should build against the altar, not open its menu");
		}
		context.waitTicks(5);
		world.getServer().runCommand("execute at Player0 run fill ~-2 ~ ~1 ~2 ~3 ~5 air");
		world.getServer().runCommand("clear Player0");
	}

	/**
	 * Mobs' health bars (client layer/MobHealthBars): a hurt husk (red) and a hurt pig (green) ahead show bars over their
	 * heads, then upright beside them (health_bars_above, health_bars_side).
	 */
	private static void healthBars(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("tp Player0 ~ ~ ~ 0 15");
		world.getServer().runCommand("execute as Player0 at Player0 run summon husk ^1.2 ^ ^4 {NoAI:1b,PersistenceRequired:1b,Health:7f,Rotation:[180f,0f]}");
		world.getServer().runCommand("execute as Player0 at Player0 run summon pig ^-1.4 ^ ^4.5 {NoAI:1b,PersistenceRequired:1b,Health:4f,Rotation:[180f,0f]}");
		context.waitTicks(30);
		int bars = context.computeOnClient(client -> MobHealthBars.count());
		if (bars < 2) {
			throw new AssertionError("expected health bars over the hurt husk and pig, found " + bars);
		}
		context.takeScreenshot("health_bars_above");
		context.runOnClient(client -> Settings.setHealthBars(Settings.HealthBars.SIDE));
		context.waitTicks(5);
		context.takeScreenshot("health_bars_side");
		context.runOnClient(client -> Settings.setHealthBars(Settings.HealthBars.ABOVE));
		world.getServer().runCommand("kill @e[type=husk]");
		world.getServer().runCommand("kill @e[type=pig]");
	}

	/** "ok" when the minimap knows at least nine in ten of the chunks loaded within the render distance. */
	private static String preloadCheck(ClientGameTestContext context) {
		return context.computeOnClient(client -> {
			int loaded = 0;
			int rd = client.options.renderDistance().get();
			int pcx = client.player.getBlockX() >> 4;
			int pcz = client.player.getBlockZ() >> 4;
			for (int dz = -rd; dz <= rd; dz++) {
				for (int dx = -rd; dx <= rd; dx++) {
					var chunk = client.level.getChunkSource().getChunk(pcx + dx, pcz + dz, false);
					if (dx * dx + dz * dz <= rd * rd && chunk != null && !chunk.isEmpty()) {
						loaded++;
					}
				}
			}
			int known = net.thesmallthings.hellcraft.client.hud.MinimapScan.known();
			return known * 10 >= loaded * 9 ? "ok" : known + " of " + loaded + " loaded chunks";
		});
	}

	/** The Blood Hearts and Blood Fragments Player0 carries. */
	private static int[] carried(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> {
			var player = server.getPlayerList().getPlayerByName("Player0");
			return new int[]{BloodItems.countHearts(player), BloodItems.countFragments(player)};
		});
	}

	/** The Halo and the Seraph Wings as worn, seen from in front and behind (relics_worn_front, relics_worn_back). */
	private static void relicsWorn(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		world.getServer().runCommand("item replace entity Player0 armor.head with hellcraft:halo");
		world.getServer().runCommand("item replace entity Player0 armor.chest with hellcraft:seraph_wings");
		world.getServer().runCommand("tp Player0 ~ ~ ~ 0 10");
		String worn = world.getServer().computeOnServer(server -> {
			var player = server.getPlayerList().getPlayerByName("Player0");
			return Relics.of(player.getItemBySlot(EquipmentSlot.HEAD)) + " " + Relics.of(player.getItemBySlot(EquipmentSlot.CHEST))
					+ " " + player.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER);
		});
		if (!worn.equals("HALO SERAPH_WINGS true")) {
			throw new AssertionError("the relics aren't worn: " + worn);
		}
		context.runOnClient(client -> {
			client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		context.waitTicks(10);
		context.takeScreenshot("relics_worn_front");
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(10);
		context.takeScreenshot("relics_worn_back");
		context.runOnClient(client -> {
			client.options.setCameraType(CameraType.FIRST_PERSON);
			client.gui.hud.toggle();
		});
	}

	/**
	 * Every Hellcraft item, block and creature has a name in the language file (tools/gen_models.py): screens that look a
	 * thing up by its translation key (recipe viewers, statistics) otherwise show the bare key.
	 */
	private static void names(ClientGameTestContext context) {
		String missing = context.computeOnClient(client -> {
			net.minecraft.locale.Language lang = net.minecraft.locale.Language.getInstance();
			java.util.List<String> keys = new java.util.ArrayList<>();
			net.minecraft.core.registries.BuiltInRegistries.ITEM.forEach(i -> keys.add(i.getDescriptionId()));
			net.minecraft.core.registries.BuiltInRegistries.BLOCK.forEach(b -> keys.add(b.getDescriptionId()));
			net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.forEach(e -> keys.add(e.getDescriptionId()));
			return String.join(", ", keys.stream().filter(k -> k.contains("hellcraft") && !lang.has(k)).sorted().toList());
		});
		if (!missing.isEmpty()) {
			throw new AssertionError("these have no name in assets/hellcraft/lang/en_us.json (tools/gen_models.py): " + missing);
		}
	}

	/**
	 * Greed's hoarded gold: a stepped heap of it and its raw form, whose cracks run on from block to block
	 * (client render/block/HoardCrackModel; hoarded_gold_heap, hoarded_gold_close).
	 */
	private static void hoardedGold(ClientGameTestContext context, TestSingleplayerContext world) {
		context.setScreen(() -> null);
		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("tp Player0 ~ ~ ~ 0 0");
		String[] layers = {"~-5 ~-1 ~3 ~5 ~-1 ~11 hellcraft:hoarded_gold", "~-4 ~ ~4 ~4 ~ ~10 hellcraft:hoarded_gold",
				"~-3 ~1 ~5 ~3 ~1 ~9 hellcraft:hoarded_raw_gold", "~-2 ~2 ~6 ~2 ~2 ~8 hellcraft:hoarded_gold", "~-1 ~3 ~7 ~1 ~3 ~7 hellcraft:hoarded_raw_gold",
				"~-8 ~ ~3 ~-6 ~4 ~3 hellcraft:hoarded_gold", "~6 ~ ~3 ~8 ~4 ~3 hellcraft:hoarded_raw_gold"};
		for (String layer : layers) {
			world.getServer().runCommand("execute as Player0 at Player0 run fill " + layer);
		}
		world.getServer().runCommand("tp Player0 ~ ~2 ~-5 0 25");
		context.runOnClient(client -> {
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
			net.thesmallthings.hellcraft.client.dialogue.DialogueHud.reset();
		});
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		context.takeScreenshot("hoarded_gold_heap");
		world.getServer().runCommand("tp Player0 ~ ~3 ~3 0 55");
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		context.takeScreenshot("hoarded_gold_close");
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
	}
}
