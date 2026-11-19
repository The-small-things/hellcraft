package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.phys.AABB;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.blood.TravelMenu;
import net.thesmallthings.hellcraft.client.dialogue.DialogueHud;
import net.thesmallthings.hellcraft.client.layer.SoulFlocks;
import net.thesmallthings.hellcraft.client.nav.AltarScreen;
import net.thesmallthings.hellcraft.client.nav.ClientNav;
import net.thesmallthings.hellcraft.client.nav.JournalScreen;
import net.thesmallthings.hellcraft.client.nav.LayerCard;
import net.thesmallthings.hellcraft.client.nav.MapOfHellScreen;
import net.thesmallthings.hellcraft.client.nav.NavKeys;
import net.thesmallthings.hellcraft.entity.Ferry;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.gen.CerberusAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.MinosAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.PhlegyasAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.PlutusAnim;
import net.thesmallthings.hellcraft.entity.npc.Shade;
import net.thesmallthings.hellcraft.hazard.LowerMonsters;
import net.thesmallthings.hellcraft.hazard.LowerRules;
import net.thesmallthings.hellcraft.hazard.guardian.Guardian;
import net.thesmallthings.hellcraft.hazard.guardian.GuardianManager;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.Fen;
import net.thesmallthings.hellcraft.world.FraudSites;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.NobleCastle;
import net.thesmallthings.hellcraft.world.Shades;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.Shrines;
import net.thesmallthings.hellcraft.world.Sullen;
import net.thesmallthings.hellcraft.world.Tombs;
import net.thesmallthings.hellcraft.world.WindStreams;
import net.thesmallthings.hellcraft.world.Zone;
import net.thesmallthings.hellcraft.world.feature.WatchtowerFeature;

import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * An Inferno world on a dedicated server, seen from a spectator's camera at places that show how the map
 * leads you down: the Gate of Hell at spawn, the roads, the Walls of Dis, Malebolge's bridges and a way down
 * off the road (screenshots map_*). Then the circle card, the compass, the Map of Hell and the Journal (nav_*).
 */
public class MapTest implements FabricClientGameTest {
	/** A camera position: where, and which way it looks (Minecraft yaw: 0 south, 90 west, 180 north, -90 east). */
	/**
	 * The dents in the road's paving hold water only in Gluttony and lava only on the Burning Sands: counts both over 200
	 * blocks of the east road in each, and in Lust, and fails if they're wrong.
	 */
	private static void roadDents(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		for (net.thesmallthings.hellcraft.world.Zone zone : new net.thesmallthings.hellcraft.world.Zone[]{net.thesmallthings.hellcraft.world.Zone.GLUTTONY,
				net.thesmallthings.hellcraft.world.Zone.BURNING_SANDS, net.thesmallthings.hellcraft.world.Zone.LUST}) {
			int from = (int) roadIn(zone) + 30;
			int[] counts = server.computeOnServer(s -> {
				int water = 0;
				int lava = 0;
				int gaps = 0;
				int[] first = null;
				net.minecraft.core.BlockPos.MutableBlockPos pos = new net.minecraft.core.BlockPos.MutableBlockPos();
				for (int x = from - 200; x <= from; x++) {
					if (InfernoGeometry.zoneAt(x, 0) != zone) {
						continue;
					}
					int ground = (int) Math.round(InfernoGeometry.baseHeight(x, 0));
					for (int z = -2; z <= 2; z++) {
						for (int y = ground - 6; y <= ground + 6; y++) {
							net.minecraft.world.level.block.state.BlockState state = s.overworld().getBlockState(pos.set(x, y, z));
							boolean isLava = state.is(net.minecraft.world.level.block.Blocks.LAVA);
							// (the road's own water: waterlogged stairs, slabs and stubs, not Gluttony's pools)
							boolean isWater = !isLava && !state.is(net.minecraft.world.level.block.Blocks.WATER) && wetBlock(state);
							if (isLava) {
								lava++;
							} else if (isWater) {
								water++;
							}
							if (isLava || isWater) {
								first = first == null ? new int[]{x, y, z} : first;
								// nothing beside it may leave a gap: a whole block, the same liquid, or a stair with its back to it
								for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
									net.minecraft.core.BlockPos n = new net.minecraft.core.BlockPos(x, y, z).relative(d);
									net.minecraft.world.level.block.state.BlockState ns = s.overworld().getBlockState(n);
									boolean ok = ns.isSolidRender()
											|| (isLava ? ns.is(net.minecraft.world.level.block.Blocks.LAVA) : wetBlock(ns))
											|| ns.getBlock() instanceof net.minecraft.world.level.block.StairBlock
											&& ns.getValue(net.minecraft.world.level.block.StairBlock.FACING) == d.getOpposite()
											&& ns.getValue(net.minecraft.world.level.block.StairBlock.SHAPE) == net.minecraft.world.level.block.state.properties.StairsShape.STRAIGHT;
									if (!ok) {
										gaps++;
										HellcraftMod.LOGGER.info("Road gap beside {} at {} (from {} {} {}): {}", isLava ? "lava" : "water", n, x, y, z, ns);
										// what lies round it, a layer at a time
										for (int dy = -1; dy <= 1; dy++) {
											StringBuilder rows = new StringBuilder();
											for (int dz = -2; dz <= 2; dz++) {
												for (int dx = -2; dx <= 2; dx++) {
													net.minecraft.world.level.block.state.BlockState b = s.overworld().getBlockState(n.offset(dx, dy, dz));
													String name = b.getBlock().getDescriptionId().replace("block.minecraft.", "");
													rows.append(String.format("%-14.14s", name + (b.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
															&& b.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED) ? "~" : ""))).append(' ');
												}
												rows.append(" | ");
											}
											HellcraftMod.LOGGER.info("  y{}: {}", dy, rows);
										}
									}
								}
							}
						}
					}
				}
				if (gaps > 0) {
					return new int[]{water, lava, -gaps};
				}
				return first == null ? new int[]{water, lava} : new int[]{water, lava, first[0], first[1], first[2]};
			});
			HellcraftMod.LOGGER.info("Road dents in {}: {} waterlogged, {} lava", zone, counts[0], counts[1]);
			if (counts.length == 3) {
				throw new AssertionError(-counts[2] + " gaps beside the road's water or lava in " + zone);
			}
			boolean right = switch (zone) {
				case GLUTTONY -> counts[0] > 0 && counts[1] == 0;
				case BURNING_SANDS -> counts[1] > 0 && counts[0] == 0;
				default -> counts[0] == 0 && counts[1] == 0;
			};
			if (!right) {
				throw new AssertionError("the road's dents in " + zone + " hold " + counts[0] + " water and " + counts[1] + " lava");
			}
			if (counts.length == 5) {
				// a close look at one of them
				server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %.1f %.1f facing %.1f %.1f %.1f", counts[2] + 3.5, counts[3] + 3.2, counts[4] + 3.5,
						counts[2] + 0.5, counts[3] + 0.5, counts[4] + 0.5));
				context.waitTicks(10);
				connection.waitForChunksRender();
				context.waitTicks(20);
				context.takeScreenshot("road_dent_" + zone.name().toLowerCase(Locale.ROOT));
			}
		}
	}

	private static boolean wetBlock(net.minecraft.world.level.block.state.BlockState state) {
		return state.is(net.minecraft.world.level.block.Blocks.WATER)
				|| state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
				&& state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED);
	}

	/** Somewhere well inside a circle on the east road: 40 blocks in from its outer edge. */
	private static double roadIn(net.thesmallthings.hellcraft.world.Zone zone) {
		for (int x = InfernoGeometry.BORDER_RADIUS; x > 0; x -= 2) {
			if (InfernoGeometry.zoneAt(x, 0) == zone) {
				return x - 40;
			}
		}
		return s(2000);
	}

	/** The first place out along the east road (in Limbo and Lust) where the levelled ground steps a block. */
	private static double roadStep() {
		for (int x = (int) s(2400); x < (int) s(3200); x++) {
			if (Math.round(InfernoGeometry.baseHeight(x, 0)) != Math.round(InfernoGeometry.baseHeight(x + 1, 0))) {
				return x;
			}
		}
		return s(2600);
	}

	private record Shot(String name, double x, double y, double z, float yaw, float pitch) {
	}

	/** Chooses the Inferno world type, as a player would on the World tab. */
	static void inferno(WorldCreationUiState ui) {
		HolderLookup.RegistryLookup<WorldPreset> presets = ui.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET);
		ui.setWorldType(new WorldCreationUiState.WorldTypeEntry(presets.getOrThrow(ResourceKey.create(Registries.WORLD_PRESET, HellcraftMod.id("inferno")))));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Properties properties = new Properties();
		properties.setProperty("view-distance", "8");
		properties.setProperty("simulation-distance", "4");
		int gate = InfernoGeometry.gateX();
		double way = Math.PI / 6;
		Shot[] shots = {
				new Shot("map_gate_of_hell", gate + 45, 205, 6, 90, 22),
				// Dante's inscription over the east gate, in glowing letters on the wall's face (no signs any more), and the
				// words over the Gate's Blood Altar beside the spawn
				new Shot("inscription_gate", gate + 24, InfernoGeometry.baseHeight(gate + 24, 0) + 6, 0, 90, -14),
				new Shot("inscription_altar", gate + 15, InfernoGeometry.baseHeight(gate + 15, 0) + 2.5, 1, 10, -8),
				new Shot("map_road_lust", s(2480), 150, 6, 90, 28),
				// close over the road: where it steps up (a ragged band of stairs and slabs) and its flat paving (dents of water)
				new Shot("road_step", roadStep() + 4, InfernoGeometry.baseHeight(roadStep(), 0) + 2.8, 2.5, 115, 34),
				new Shot("road_paving", s(2550) + 6, InfernoGeometry.baseHeight(s(2550), 0) + 3.5, -3.5, 60, 42),
				// the dents hold water in Gluttony and lava on the Burning Sands
				new Shot("road_gluttony", roadIn(net.thesmallthings.hellcraft.world.Zone.GLUTTONY) + 6,
						InfernoGeometry.baseHeight(roadIn(net.thesmallthings.hellcraft.world.Zone.GLUTTONY), 0) + 3.5, -3.5, 60, 42),
				new Shot("road_sands", roadIn(net.thesmallthings.hellcraft.world.Zone.BURNING_SANDS) + 6,
						InfernoGeometry.baseHeight(roadIn(net.thesmallthings.hellcraft.world.Zone.BURNING_SANDS), 0) + 3.5, -3.5, 60, 42),
				new Shot("map_walls_of_dis", s(1470), 95, 8, 90, 22),
				new Shot("map_malebolge_bridge", s(700), 45, 6, 90, 30),
				new Shot("map_way_down_greed", Math.cos(way) * s(1740), 112, Math.sin(way) * s(1740), 120, 30),
				// the east Spine over Cocytus, sagging and broken (Spine.bend)
				new Shot("map_spine", s(345), 10, 32, 110, 28),
				new Shot("map_spine_above", s(330), 70, 0, 90, 62),
				// the Emperor asleep in the pit: far off from the Well of Giants (a dark shape in the fog), then near
				new Shot("cocytus_windmill", s(470), -4, 30, 95, -4),
				new Shot("cocytus_colossus", 95, -28, 20, 100, -12),
		};
		// the test world is made on the client first, so the world type is chosen there, not in server.properties
		try (TestDedicatedServerContext server = context.worldBuilder().adjustSettings(MapTest::inferno).createServer(properties);
			 TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForChunksRender();
			server.runCommand("gamemode spectator Player0");
			context.runOnClient(client -> {
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			for (Shot shot : shots) {
				server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %.1f %.1f %.1f %.1f", shot.x(), shot.y(), shot.z(), shot.yaw(), shot.pitch()));
				context.waitTicks(10);
				connection.waitForChunksRender();
				context.waitTicks(20);
				context.takeScreenshot(shot.name());
			}
			if (InfernoGeometry.roads()) {
				// (no paving, so no dents, while the roads are switched off)
				roadDents(context, server, connection);
			}
			context.runOnClient(client -> {
				if (client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			wingbeat(context, server, connection);
			findingTheWay(context, server, connection);
			arenaTeleport(context, server, connection);
			restNames(context, server, connection);
			dialogueBox(context, server);
			altarScreen(context, server);
			nobleCastle(context, server, connection);
			setPieces(context, server, connection);
			layerRules(context, server, connection);
			lowerRules(context, server, connection);
			minosFight(context, server, connection);
			cerberusFight(context, server, connection);
			plutusFight(context, server, connection);
			phlegyasFight(context, server, connection);
		}
	}

	/** A distance across the map as first drawn, at today's size (InfernoGeometry.SCALE). */
	private static double s(double r) {
		return InfernoGeometry.scaled(r);
	}

	/** Lucifer's wingbeat felt on the ice of Cocytus (screenshot cocytus_wingbeat): the frost at the screen's edges. */
	private static void wingbeat(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d -36 14 90 0", (int) s(200)));
		context.waitTicks(10);
		connection.waitForChunksRender();
		server.runCommand("hellcraft wingbeat");
		context.waitTicks(14);
		context.takeScreenshot("cocytus_wingbeat");
		context.waitTicks(80);
	}

	/**
	 * Minos's fight in his lair, against a dummy (screenshots fight_*): his entrance, then each attack as its danger
	 * mark fills: the white cone of his claw (and his white flash), the purple ring of his tail, the red circle of a
	 * sentence and the red line of his coil.
	 */
	private static void minosFight(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		guardianFight(context, server, connection, Guardian.MINOS, "fight_", MinosAnim.INTRO.at("roar"), MinosAnim.INTRO.ticks, new String[][]{
				{"strike", String.valueOf(MinosAnim.STRIKE.at("flash") + 5)},
				{"tail", String.valueOf(MinosAnim.TAIL.at("sweep") - 6)},
				{"sentence", "30"},
				{"coil", String.valueOf(MinosAnim.GRAB.at("lunge") - 4)},
		});
		context.setScreen(() -> JournalScreen.at(1));
		context.waitTicks(5);
		context.takeScreenshot("fight_codex");
		context.setScreen(() -> null);
	}

	/**
	 * Cerberus's fight in his lair (screenshots cerberus_fight_*): his entrance out of the mud, then a bite (white),
	 * Three Maws (a red cone), Filth (red circles) and his Howl (a purple ring), each as its mark fills.
	 */
	private static void cerberusFight(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		guardianFight(context, server, connection, Guardian.CERBERUS, "cerberus_fight_", CerberusAnim.INTRO.at("roar"), CerberusAnim.INTRO.ticks,
				new String[][]{
						{"bite", String.valueOf(CerberusAnim.BITE_MID.at("flash") + 4)},
						{"maws", String.valueOf(CerberusAnim.MAWS.at("maw1") - 6)},
						{"filth", String.valueOf(CerberusAnim.FILTH.at("spew") + 6)},
						{"howl", String.valueOf(CerberusAnim.HOWL.at("howl") - 6)},
				});
	}

	/**
	 * Plutus's fight in the Mint (screenshots plutus_fight_*): his entrance, his fist (white), the gold rain (red
	 * circles), his lunge (a red line) and Pape Satàn (a purple ring), then the great coins of his fury.
	 */
	private static void plutusFight(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		guardianFight(context, server, connection, Guardian.PLUTUS, "plutus_fight_", PlutusAnim.INTRO.at("roar"), PlutusAnim.INTRO.ticks,
				new String[][]{
						{"fist", String.valueOf(PlutusAnim.FIST.at("flash") + 4)},
						{"gold", String.valueOf(PlutusAnim.GOLD.at("rain") - 8)},
						{"lunge", String.valueOf(PlutusAnim.LUNGE.at("leap") - 4)},
						{"pape", String.valueOf(PlutusAnim.PAPE.at("shriek") - 6)},
						{"rage", String.valueOf(PlutusAnim.PHASE.at("roar") + 6)},
						{"coins", "40"},
				});
	}

	/**
	 * Phlegyas's fight on his landing in the Fen (screenshots phlegyas_fight_*): his rise from the pool, the oar (a
	 * white line), the sweep (a purple ring), the wave (a red ring) and the grab (a red circle), his fury and the
	 * sullen's hands. Beaten, he leaves his ferry at the landing: ride it to the Walls of Dis (ferry_*), which must set
	 * the player down just inside the Walls of Dis.
	 */
	private static void phlegyasFight(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		guardianFight(context, server, connection, Guardian.PHLEGYAS, "phlegyas_fight_", PhlegyasAnim.INTRO.at("roar"), PhlegyasAnim.INTRO.ticks,
				new String[][]{
						{"oar", String.valueOf(PhlegyasAnim.OAR.at("flash") + 4)},
						{"sweep", String.valueOf(PhlegyasAnim.SWEEP.at("sweep") - 6)},
						{"wave", String.valueOf(PhlegyasAnim.WAVE.at("slam"))},
						{"grab", String.valueOf(PhlegyasAnim.GRAB.at("grab") - 8)},
						{"rage", String.valueOf(PhlegyasAnim.PHASE.at("roar") + 6)},
						{"hands", "24"},
				});
		// his ferry waits at the landing: board it
		int lx = Fen.landing(0)[0];
		int lz = Fen.landing(0)[1];
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", lx - 40, lz - 40, lx + 40, lz + 40));
		context.waitTicks(20);
		boolean docked = server.computeOnServer(s -> !s.overworld().getEntities(HellEntities.FERRY, f -> true).isEmpty());
		if (!docked) {
			throw new AssertionError("beaten, Phlegyas left no ferry at his landing");
		}
		server.runCommand("gamemode survival Player0");
		server.runCommand("effect give Player0 minecraft:resistance 120 4 true");
		server.computeOnServer(s -> {
			Ferry ferry = s.overworld().getEntities(HellEntities.FERRY, f -> true).getFirst();
			ServerPlayer player = s.getPlayerList().getPlayerByName("Player0");
			player.teleportTo(ferry.getX(), ferry.getY() + 1, ferry.getZ());
			return ferry.interact(player, InteractionHand.MAIN_HAND, ferry.position());
		});
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(200);
		connection.waitForChunksRender();
		context.takeScreenshot("ferry_ride");
		// set down just inside the Walls of Dis, across from the landing
		net.minecraft.world.phys.Vec3 land = net.thesmallthings.hellcraft.world.Ferries.landingLand(0);
		context.waitFor(client -> !client.player.isPassenger() && Math.hypot(client.player.getX() - land.x, client.player.getZ() - land.z) < 26, 1200);
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		server.runCommand("execute as Player0 at @s run tp @s ~ ~ ~ 90 5");
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(20);
		context.takeScreenshot("ferry_arrived");
		// on the ground, not under the world (it once set riders down in unloaded ground, at its bottom)
		boolean grounded = server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayerByName("Player0");
			return p.getY() >= s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()) - 1.5;
		});
		if (!grounded) {
			throw new AssertionError("the ferry set its rider down below the ground");
		}
		server.runCommand("effect clear Player0");
		server.runCommand("gamemode spectator Player0");
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d %d %d", lx - 40, lz - 40, lx + 40, lz + 40));
	}

	/**
	 * A guardian's fight in its lair against a dummy: its entrance (shot at the roar), each attack after the given
	 * number of ticks, and its death; meeting it must open its Codex entry.
	 */
	private static void guardianFight(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
									  Guardian guardian, String prefix, int roar, int introTicks, String[][] shots) {
		server.runCommand("gamemode spectator Player0");
		int x = guardian.lairColumn().getX();
		int z = guardian.lairColumn().getZ();
		// stand back from the lair (its floor is level), looking down at where it will rise and its marks will show
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d", x, z));
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d -20 38", x - 6, ground + 13, z - 17));
		context.waitTicks(10);
		connection.waitForChunksRender();
		String out = server.computeOnServer(s -> GuardianManager.summon(s, guardian));
		if (!out.contains("awakens")) {
			throw new AssertionError(guardian.id() + " could not be summoned: " + out);
		}
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:villager %d %d %d {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[\"fight_dummy\"]}",
				x - 2, ground, z - 6));
		context.waitTicks(roar + 6);
		context.takeScreenshot(prefix + "intro");
		context.waitTicks(introTicks - roar);
		for (String[] shot : shots) {
			if (shot[0].equals("rage")) {
				// bring it to under half its health: it turns to its fury
				server.computeOnServer(s -> {
					LivingEntity body = s.overworld().getEntitiesOfClass(LivingEntity.class, new AABB(x - 40, -64, z - 40, x + 40, 320, z + 40),
							e -> e.entityTags().contains("hellcraft_guardian_body")).getFirst();
					body.setHealth(body.getMaxHealth() * 0.45f);
					return true;
				});
				context.waitTicks(Integer.parseInt(shot[1]));
				context.takeScreenshot(prefix + "rage");
				context.waitTicks(40);
				continue;
			}
			String used = server.computeOnServer(s -> GuardianManager.attack(guardian, shot[0]));
			if (!used.contains(" uses ")) {
				throw new AssertionError(guardian.id() + " could not use " + shot[0] + ": " + used);
			}
			context.waitTicks(Integer.parseInt(shot[1]));
			context.takeScreenshot(prefix + shot[0]);
			context.waitTicks(80);
		}
		server.computeOnServer(s -> GuardianManager.slay(guardian));
		context.waitTicks(30);
		context.takeScreenshot(prefix + "death");
		server.runCommand("kill @e[tag=fight_dummy]");
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d", x, z));
		if (!context.computeOnClient(client -> ClientNav.codex().stream().anyMatch(e -> e.id().equals(guardian.id())))) {
			throw new AssertionError("meeting " + guardian.id() + " didn't open its Codex entry");
		}
	}

	/**
	 * Limbo's Noble Castle (screenshots castle_*): from the air, then its court with the shades round the mound, and a
	 * shade's trades (talking to Homer must hand over Cerberus's Codex page).
	 */
	private static void nobleCastle(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("gamemode spectator Player0");
		context.runOnClient(client -> {
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		int cx = NobleCastle.X;
		int cz = NobleCastle.Z;
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", cx - 56, cz - 56, cx + 56, cz + 56));
		// the ground in the inner court, clear of the walls and the mound
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + 3, cz - 12));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d facing %d %d %d", cx + 78, ground + 42, cz + 62, cx, ground, cz));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(30);
		context.takeScreenshot("castle_aerial");
		int shades = server.computeOnServer(s -> Shades.ensure(s.overworld(), false));
		if (shades != Shades.ALL.size()) {
			throw new AssertionError("only " + shades + " of the " + Shades.ALL.size() + " shades are in the Noble Castle");
		}
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %d %.1f facing %d %d %d", cx + 4.5, ground + 3, cz - 17.5, cx, ground + 2, cz));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitFor(client -> client.level.getEntitiesOfClass(Shade.class, client.player.getBoundingBox().inflate(40)).size() >= Shades.ALL.size() - 1, 200);
		context.waitTicks(40);
		context.takeScreenshot("castle_court");
		// talk to Homer: a tip, Cerberus's Codex page, and his wares
		server.runCommand("gamemode creative Player0");
		server.computeOnServer(s -> {
			Shade homer = s.overworld().getEntitiesOfClass(Shade.class, new AABB(cx - 40, -64, cz - 40, cx + 40, 320, cz + 40), sh -> sh.who() == 0).getFirst();
			ServerPlayer player = s.getPlayerList().getPlayerByName("Player0");
			player.teleportTo(homer.getX() + 2, homer.getY(), homer.getZ());
			player.lookAt(EntityAnchorArgument.Anchor.EYES, homer.getEyePosition());
			return homer.mobInteract(player, InteractionHand.MAIN_HAND);
		});
		context.waitForScreen(MerchantScreen.class);
		context.waitTicks(10);
		context.takeScreenshot("castle_trade");
		context.setScreen(() -> null);
		context.waitFor(client -> ClientNav.codex().stream().anyMatch(e -> e.id().equals("cerberus")), 100);
		server.runCommand("gamemode spectator Player0");
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d %d %d", cx - 56, cz - 56, cx + 56, cz + 56));
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
	}

	/**
	 * The upper circles' set-pieces, placed at chosen spots and photographed (screenshots piece_*): the Mire's rotting
	 * trees, bloated fungus and a sunken feast table; Greed's coin hills, a vault and the giant scales.
	 */
	private static void setPieces(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("gamemode spectator Player0");
		context.runOnClient(client -> {
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		piece(context, server, connection, "piece_mire", (int) s(2104), 130, new String[][]{
				{"rotting_tree", "0", "-14"}, {"rotting_tree", "-14", "6"}, {"rotting_tree", "12", "10"},
				{"bloated_fungus", "-6", "-4"}, {"bloated_fungus", "8", "-6"}, {"feast_table", "-2", "8"}});
		piece(context, server, connection, "piece_counting_house", (int) s(1800), 150, new String[][]{
				{"coin_hill", "-10", "-8"}, {"coin_hill", "10", "-12"}, {"vault", "0", "4"}, {"giant_scales", "-14", "12"}});
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
	}

	/** Places features round (x, z) (each {name, dx, dz}) and photographs them from the south-east, up high. */
	private static void piece(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, String shot,
							  int x, int z, String[][] features) {
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", x - 40, z - 40, x + 40, z + 40));
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
		for (String[] f : features) {
			int fx = x + Integer.parseInt(f[1]);
			int fz = z + Integer.parseInt(f[2]);
			int fy = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, fx, fz));
			server.runCommand(String.format(Locale.ROOT, "place feature hellcraft:%s %d %d %d", f[0], fx, fy, fz));
		}
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d facing %d %d %d", x + 26, ground + 16, z + 30, x, ground + 3, z));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(30);
		context.takeScreenshot(shot);
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d %d %d", x - 40, z - 40, x + 40, z + 40));
	}

	/**
	 * The upper circles' rules (screenshots layer_*): a wind pad in Lust and the stream rising from it, a ride on the
	 * stream (it must carry the player along), the Styx bubbling over a sullen, and Greed's hoarders drawn by a purse
	 * of gold (they must come).
	 */
	private static void layerRules(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("gamemode spectator Player0");
		context.runOnClient(client -> {
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		// a pad, seen from behind, with the stream rising away from it
		WindStreams.Stream stream = WindStreams.all().getFirst();
		double dx = stream.x()[12] - stream.x()[0];
		double dz = stream.z()[12] - stream.z()[0];
		double len = Math.hypot(dx, dz);
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		double camX = stream.x()[0] - dx / len * 14;
		double camZ = stream.z()[0] - dz / len * 14;
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %.1f %.1f %.1f -8", camX, stream.y()[0] + 5, camZ, yaw));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(40);
		context.takeScreenshot("layer_wind_pad");
		// the souls whirling in flocks over Lust: look at where one will be in a few seconds
		long now = context.computeOnClient(client -> client.level.getGameTime());
		long at = now + 100;
		double[] flock = SoulFlocks.centre(0, at, InfernoGeometry.outerRadius(Zone.LUST), InfernoGeometry.outerRadius(Zone.GLUTTONY));
		double fr = Math.hypot(flock[0], flock[2]);
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %.1f %.1f facing %.1f %.1f %.1f", flock[0] * (fr + 75) / fr, flock[1] - 25,
				flock[2] * (fr + 75) / fr, flock[0], flock[1], flock[2]));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitFor(client -> client.level.getGameTime() >= at, 200);
		context.takeScreenshot("layer_lust_flock");
		// step into the stream: it carries you
		int from = 8;
		server.runCommand("gamemode creative Player0");
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.2f %.2f %.2f %.1f 10", stream.x()[from], stream.y()[from] - 0.9, stream.z()[from], yaw));
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(40);
		context.takeScreenshot("layer_wind_ride");
		int reached = context.computeOnClient(client -> {
			WindStreams.Hit hit = WindStreams.find(client.player.getX(), client.player.getY() + 0.9, client.player.getZ());
			return hit == null ? -1 : hit.index();
		});
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		if (reached < from + 8) {
			throw new AssertionError("the wind didn't carry the player: from point " + from + " to " + reached + " in two seconds");
		}
		// the Styx, bubbling where a sullen lurks
		server.runCommand("gamemode spectator Player0");
		int[] spot = null;
		for (int x = (int) s(1450); x < s(1640) && spot == null; x++) {
			int[] s = Sullen.spot(x, 60);
			if (s != null && s[0] > s(1460)) {
				spot = s;
			}
		}
		if (spot == null) {
			throw new AssertionError("no sullen on a line across the Styx");
		}
		// one in open water, with no tree over it
		for (int x = spot[0] + 1; x < s(1640); x++) {
			int[] s = Sullen.spot(x, 60);
			if (s != null && server.computeOnServer(sv -> {
				sv.overworld().getChunk(s[0] >> 4, s[1] >> 4);
				return sv.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, s[0], s[1]) <= InfernoGeometry.fluidLevel(s[0], s[1]);
			})) {
				spot = s;
				break;
			}
		}
		int surface = InfernoGeometry.fluidLevel(spot[0], spot[1]);
		server.runCommand("effect give Player0 minecraft:night_vision 30 0 true");
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d air replace #minecraft:leaves", spot[0] - 6, surface, spot[1] - 10,
				spot[0] + 6, surface + 12, spot[1] + 3));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %d %.1f 0 50", spot[0] + 0.5, surface + 5, spot[1] - 4.5));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(30);
		context.takeScreenshot("layer_styx_bubbles");
		// a watchtower on the Fen's shore by the east road, and Dis glowing red through the fog beyond it
		int[] tower = Fen.tower(0);
		int towerBase = WatchtowerFeature.base(tower);
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d facing %d %d %d", tower[0] + 16, towerBase + 8, tower[1] + 14,
				tower[0], towerBase + 10, tower[1]));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(30);
		context.takeScreenshot("layer_fen_watchtower");
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d 90 -4", tower[0] - 20, surface + 3, tower[1] + 30));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(20);
		context.takeScreenshot("layer_fen_dis");
		// the outposts, watchtowers that stand by chance across the Fen: each with a cache inside and its door at the ground
		int fen = (int) InfernoGeometry.outerRadius(Zone.STYX) + 8;
		long seed = server.computeOnServer(sv -> sv.overworld().getSeed());
		List<int[]> outposts = Fen.Outposts.in(seed, 0, -fen, fen, fen);
		for (int i = 0; i < Math.min(3, outposts.size()); i++) {
			int[] t = outposts.get(i);
			Direction door = WatchtowerFeature.outpostDoor(t);
			int floor = Fen.outpostBase(t, door.getStepX(), door.getStepZ());
			BlockPos cache = new BlockPos(t[0], floor, t[1]).relative(door.getClockWise(), Fen.HALF - 1).relative(door.getOpposite(), Fen.HALF - 1);
			if (!server.computeOnServer(sv -> sv.overworld().getBlockState(cache).is(Blocks.CHEST))) {
				throw new AssertionError("no cache in the outpost watchtower at " + t[0] + ", " + floor + ", " + t[1]);
			}
			server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d facing %d %d %d", t[0] + door.getStepX() * 18 + door.getStepZ() * 7,
					floor + 7, t[1] + door.getStepZ() * 18 + door.getStepX() * 7, t[0], floor + 7, t[1]));
			context.waitTicks(10);
			connection.waitForChunksRender();
			context.waitTicks(30);
			context.takeScreenshot("layer_fen_outpost_" + i);
		}
		// Greed: a purse of gold draws hoarders
		int gx = (int) s(1800);
		int gz = 60;
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d", gx, gz));
		int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d 0 20", gx, ground, gz));
		server.runCommand("gamemode survival Player0");
		server.runCommand("effect give Player0 minecraft:resistance 60 4 true");
		server.runCommand("give Player0 minecraft:gold_ingot 64");
		context.waitTicks(10);
		connection.waitForChunksRender();
		boolean drawn = false;
		for (int i = 0; i < 30 && !drawn; i++) {
			context.waitTicks(20);
			drawn = server.computeOnServer(s -> !s.overworld().getEntities(HellEntities.HOARDER, h -> true).isEmpty());
		}
		if (!drawn) {
			throw new AssertionError("a purse of gold in Greed drew no hoarders");
		}
		// watch it come
		int hz = gz + 5;
		int hy = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, hz));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d.5 %d %d.5 0 15", gx, ground, gz));
		server.runCommand(String.format(Locale.ROOT, "execute at Player0 run tp @e[type=hellcraft:hoarder,limit=1,sort=nearest] %d.5 %d %d.5 facing entity Player0",
				gx, hy, hz));
		context.waitTicks(15);
		context.takeScreenshot("layer_hoarder");
		server.runCommand("clear Player0 minecraft:gold_ingot");
		server.runCommand("kill @e[type=hellcraft:hoarder]");
		context.waitTicks(10);
		context.takeScreenshot("layer_hoarder_death");
		server.runCommand("gamemode spectator Player0");
		server.runCommand("effect clear Player0");
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d", gx, gz));
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
	}

	/**
	 * Lower Hell's rules (screenshots lower_*): a tomb of Heresy warning, then blasting; the Burning Sands' countdown and
	 * the fire falling; a centaur watching the river from its post by a ford (its gaze is the red cone); the harpies the
	 * Wood's trees call; a fake Rest of Malebolge, and its trap springing.
	 */
	private static void lowerRules(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		// a spectator hangs where it's put (a creative player would drop to the ground)
		server.runCommand("gamemode spectator Player0");
		context.runOnClient(client -> {
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		// Heresy: a tomb by the east road, its red circle filling, then the fire
		Tombs.Tomb tomb = Tombs.within((int) s(1180), 30, (int) s(1320), 140).getFirst();
		int tx = (int) Math.floor(tomb.centreX());
		int tz = (int) Math.floor(tomb.centreZ());
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d", tx, tz));
		int tombY = server.computeOnServer(s -> {
			s.overworld().getChunk(tx >> 4, tz >> 4);
			return s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
		});
		camera(server, tx - 7, tz - 9, 7, tomb.centreX(), tombY + 2, tomb.centreZ());
		context.waitTicks(10);
		connection.waitForChunksRender();
		waitForServerTime(context, server, t -> tomb.phase(t) == Tombs.WARN - 8);
		context.takeScreenshot("lower_tomb_warning");
		waitForServerTime(context, server, t -> tomb.phase(t) == Tombs.WARN + 8);
		context.takeScreenshot("lower_tomb_blast");
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d", tx, tz));

		// the Burning Sands: the countdown, then the fire falling on the open sand
		int sx = (int) s(850);
		int sz = 70;
		server.runCommand(String.format(Locale.ROOT, "forceload add %d %d", sx, sz));
		int sandY = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d 120 10", sx, sandY, sz));
		server.runCommand("gamemode survival Player0");
		server.runCommand("effect give Player0 minecraft:resistance 120 4 true");
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		context.waitTicks(10);
		connection.waitForChunksRender();
		waitForServerTime(context, server, t -> LowerRules.sandsPhase(t) == LowerRules.SANDS_WARN_AT + 30);
		context.takeScreenshot("lower_sands_warning");
		waitForServerTime(context, server, t -> LowerRules.sandsPhase(t) == LowerRules.SANDS_FIRE_AT + 30);
		context.takeScreenshot("lower_sands_fire");
		server.runCommand("gamemode creative Player0");
		server.runCommand("extinguish Player0");
		server.runCommand(String.format(Locale.ROOT, "forceload remove %d %d", sx, sz));

		// the river of blood: a centaur on its post by a ford, watching the river
		LowerMonsters.Post post = LowerMonsters.posts().getFirst();
		double out = Math.atan2(post.z(), post.x());
		int postY = server.computeOnServer(s -> {
			s.overworld().getChunk((int) Math.floor(post.x()) >> 4, (int) Math.floor(post.z()) >> 4);
			return s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(post.x()), (int) Math.floor(post.z()));
		});
		// from along the bank, looking past the centaur's post and out over the river
		double along = out + Math.PI / 2;
		camera(server, post.x() + Math.cos(along) * 14 + Math.cos(out) * 4, post.z() + Math.sin(along) * 14 + Math.sin(out) * 4, 9,
				post.x() - Math.cos(out) * 12, postY - 2, post.z() - Math.sin(out) * 12);
		context.runOnClient(client -> {
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		context.waitTicks(10);
		connection.waitForChunksRender();
		boolean watching = false;
		for (int i = 0; i < 40 && !watching; i++) {
			context.waitTicks(10);
			watching = server.computeOnServer(s -> s.overworld().getEntities(HellEntities.CENTAUR, c -> c.watching()).size() > 0);
		}
		if (!watching) {
			throw new AssertionError("no centaur took its post by the ford and watched the river");
		}
		context.waitTicks(30);
		context.takeScreenshot("lower_ford_centaur");
		server.runCommand("kill @e[type=hellcraft:centaur]");

		// the Wood of the Suicides: a thicket of gnarled trees and thorns; the trees scream and the harpies come
		int wx = (int) s(975);
		int wz = 70;
		int woodY = server.computeOnServer(s -> {
			s.overworld().getChunk(wx >> 4, wz >> 4);
			return s.overworld().getHeight(Heightmap.Types.OCEAN_FLOOR, wx, wz);
		});
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d 90 5", wx, woodY + 1, wz));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(20);
		context.takeScreenshot("lower_wood_thicket");
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d 90 -25", wx, woodY + 1, wz));
		server.runOnServer(s -> LowerMonsters.harpies(s.overworld(), s.getPlayerList().getPlayerByName("Player0"), 3));
		context.waitTicks(30);
		context.takeScreenshot("lower_wood_harpies");
		server.runCommand("kill @e[type=hellcraft:harpy]");

		// Malebolge: a fake Rest, and its trap springing
		FraudSites.FakeRest fake = FraudSites.fakeRests().getFirst();
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d", fake.x() - 30, 40, fake.z()));
		context.waitTicks(10);
		boolean built = false;
		for (int i = 0; i < 20 && !built; i++) {
			context.waitTicks(20);
			built = server.computeOnServer(s -> HellState.get(s).fakeRests.containsKey(fake.id()));
		}
		if (!built) {
			throw new AssertionError("the fake Rest " + fake.id() + " was never built");
		}
		int floor = server.computeOnServer(s -> HellState.get(s).fakeRests.get(fake.id()));
		// along the ridge (round the circle), so the walls of the ditches either side don't block the view
		double tangent = Math.atan2(fake.z(), fake.x()) + Math.PI / 2;
		server.runCommand("gamemode spectator Player0");
		camera(server, fake.x() + Math.cos(tangent) * 15, fake.z() + Math.sin(tangent) * 15, 12, fake.x(), floor, fake.z());
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(20);
		context.takeScreenshot("lower_fake_rest");
		server.runCommand("gamemode survival Player0");
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %d %d %d", fake.x() + 2, floor, fake.z() - 3));
		context.waitTicks(40);
		camera(server, fake.x() + Math.cos(tangent) * 12, fake.z() + Math.sin(tangent) * 12, 5, fake.x(), floor, fake.z());
		context.waitTicks(20);
		context.takeScreenshot("lower_fake_rest_sprung");
		if (!server.computeOnServer(s -> HellState.get(s).fraudSpent.contains(fake.id()))) {
			throw new AssertionError("stepping into the fake Rest didn't spring its trap");
		}
		server.runCommand("kill @e[type=hellcraft:thief]");
		server.runCommand("kill @e[type=hellcraft:mimic]");
		server.runCommand("gamemode spectator Player0");
		server.runCommand("effect clear Player0");
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
	}

	/** Puts the camera `above` blocks over the ground at (x, z) (or over the target, if that's higher), looking at the target. */
	private static void camera(TestDedicatedServerContext server, double x, double z, int above, double tx, double ty, double tz) {
		int ground = server.computeOnServer(s -> {
			s.overworld().getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
			return s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
		});
		double y = Math.max(ground, ty) + above;
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %.1f %.1f facing %.1f %.1f %.1f", x, y, z, tx, ty, tz));
	}

	/** Waits (up to a minute) until the server's game time satisfies the test. */
	private static void waitForServerTime(ClientGameTestContext context, TestDedicatedServerContext server, java.util.function.LongPredicate test) {
		for (int i = 0; i < 1200; i++) {
			long t = server.computeOnServer(s -> s.overworld().getGameTime());
			if (test.test(t)) {
				return;
			}
			context.waitTicks(1);
		}
		throw new AssertionError("waited a minute for the right moment and it never came");
	}

	/**
	 * The navigation HUD and screens (screenshots nav_*): Gluttony's card and the compass on the east road, the
	 * Map of Hell (opened with its key, then zoomed on the east road) and the Journal.
	 */
	private static void findingTheWay(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		if (!context.computeOnClient(client -> ClientNav.inferno() && !ClientNav.pages().isEmpty())) {
			throw new AssertionError("the server never sent the map state and the Guide's pages");
		}
		server.runCommand("gamemode creative Player0");
		double x = s(2160);
		double y = InfernoGeometry.baseHeight(x, 6) + 2;
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %.1f 6.5 90 8", x, y));
		// crossing into Gluttony shows its card; on a slow machine it may fade before the chunks have drawn, so show it
		// again for the picture
		// (if an earlier shot already took Player0 into Gluttony its card was seen then, and is simply shown again below)
		for (int waited = 0; waited < 200 && !context.computeOnClient(client -> LayerCard.showing() == Circle.GLUTTONY); waited += 10) {
			context.waitTicks(10);
		}
		connection.waitForChunksRender();
		context.runOnClient(client -> LayerCard.show(Circle.GLUTTONY));
		context.waitTicks(30);
		context.takeScreenshot("nav_card_gluttony");
		// the card fades after about seven seconds, leaving the compass
		context.waitFor(client -> LayerCard.showing() == null, 300);
		context.waitTicks(5);
		context.takeScreenshot("nav_compass");

		context.getInput().pressKey(NavKeys.MAP);
		context.waitForScreen(MapOfHellScreen.class);
		// the mouse off the map (opening a screen centres it), so no tooltip covers it
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(40);
		context.takeScreenshot("nav_map");
		context.setScreen(() -> MapOfHellScreen.at(s(2000), 0, 5));
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(10);
		context.takeScreenshot("nav_map_east_road");
		context.setScreen(() -> null);

		context.getInput().pressKey(NavKeys.JOURNAL);
		context.waitForScreen(JournalScreen.class);
		context.waitTicks(5);
		context.takeScreenshot("nav_journal");
		int page = context.computeOnClient(client -> {
			for (int i = 0; i < ClientNav.pages().size(); i++) {
				if (ClientNav.pages().get(i).title().equals("FINDING THE WAY")) {
					return i + 1;
				}
			}
			throw new AssertionError("no FINDING THE WAY page in the Journal");
		});
		context.setScreen(() -> JournalScreen.at(page));
		context.waitTicks(5);
		context.takeScreenshot("nav_journal_guide");
		context.setScreen(() -> null);
		// /guide opens the Journal too (the written guide book is gone)
		server.runCommand("execute as Player0 run guide");
		context.waitForScreen(JournalScreen.class);
		context.setScreen(() -> null);
	}

	/**
	 * /hellcraft goto arena takes you to the edge of a lair, facing in (screenshot arena_minos_3): Minos's third lair, with
	 * its ring of soul-fire braziers.
	 */
	/**
	 * Naming places (screenshots rest_travel_named, altar_travel_named, altar_arrived, rest_map_named): Player0 stands in
	 * the Rest between the south and east roads of Lust and names it with /rest name; then finds a ruined altar nearby by
	 * right-clicking it, and names that too. The travel menu lists both by those names (their own names in the lore)
	 * beside the other places, each with a name of its own; travel to the altar sets Player0 down beside it, clear of its
	 * chest; the Map of Hell marks it.
	 */
	private static void restNames(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("gamemode creative Player0");
		server.runCommand("hellcraft build rests lust");
		ShrineSites.Site site = ShrineSites.byId("lust_southeast");
		int floor = server.computeOnServer(sv -> Shrines.floor(sv, site));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %d %.1f 0 20", site.x() + 0.5, floor, site.z() + 3.5));
		server.runCommand("hellcraft player Player0 unlock rests lust_east");
		context.waitTicks(10);
		connection.waitForChunksRender();
		server.runCommand("execute as Player0 at Player0 run rest name Nonna's Fire");
		context.waitTicks(10);
		String named = server.computeOnServer(sv -> HellState.get(sv).existing(sv.getPlayerList().getPlayerByName("Player0").getUUID()).restNames.get(site.id()));
		if (!"Nonna's Fire".equals(named)) {
			throw new AssertionError("/rest name didn't name the Rest Player0 stood in: " + named);
		}
		context.waitFor(client -> "Nonna's Fire".equals(ClientNav.restName(site.id())), 100);

		// a ruined altar 40 blocks out from the Rest: right-clicked, it's remembered; beside it, /rest name names it
		net.minecraft.core.BlockPos ruin = server.computeOnServer(sv -> {
			var level = sv.overworld();
			int x = site.x() + 40;
			int z = site.z();
			level.getChunk(x >> 4, z >> 4);
			net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			level.setBlock(at.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
			net.thesmallthings.hellcraft.world.feature.AltarRuinFeature.INSTANCE.place(level, level.getChunkSource().getGenerator(),
					net.minecraft.util.RandomSource.create(7), at);
			return at;
		});
		// the ruin is a small Rest: a monster that appears in its ring is gone, one carried into it is thrown back out
		server.runOnServer(sv -> net.thesmallthings.hellcraft.world.RuinedAltars.rescan(sv.overworld(), net.minecraft.world.level.ChunkPos.containing(ruin)));
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:zombie %d %d %d {Tags:[\"ruin_inside\"]}", ruin.getX() + 4, ruin.getY(), ruin.getZ()));
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:zombie %d %d %d {Tags:[\"ruin_outside\"]}", ruin.getX() + 18, ruin.getY() + 2, ruin.getZ()));
		context.waitTicks(10);
		// (carried in on whichever side the ground is flattest, standing on it: the ground may climb towards the circle's cliff,
		// and a zombie set inside a hillside can't be thrown out)
		int[] carry = server.computeOnServer(sv -> {
			var level = sv.overworld();
			int[] best = null;
			int bestScore = Integer.MAX_VALUE;
			for (int[] d : new int[][]{{-1, 0}, {0, -1}, {0, 1}, {1, 0}}) {
				int score = 0;
				int y = 0;
				for (int k = 5; k <= 11; k++) {
					int x = ruin.getX() + d[0] * k;
					int z = ruin.getZ() + d[1] * k;
					int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
					score += Math.abs(h - ruin.getY());
					if (k == 5) {
						y = h;
					}
				}
				if (score < bestScore) {
					bestScore = score;
					best = new int[]{ruin.getX() + d[0] * 5, y, ruin.getZ() + d[1] * 5};
				}
			}
			return best;
		});
		server.runCommand(String.format(Locale.ROOT, "tp @e[tag=ruin_outside] %d %d %d", carry[0], carry[1], carry[2]));
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %d %.1f 0 25", ruin.getX() + 0.5, ruin.getY() + 4, ruin.getZ() - 13.5));
		context.waitTicks(30);
		connection.waitForChunksRender();
		context.takeScreenshot("altar_ruin_safe");
		context.waitTicks(30);
		double[] zombies = server.computeOnServer(sv -> {
			var level = sv.overworld();
			var box = new AABB(ruin).inflate(40);
			var inside = level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, box, z -> z.entityTags().contains("ruin_inside"));
			var carried = level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, box, z -> z.entityTags().contains("ruin_outside"));
			double off = carried.isEmpty() ? 99 : Math.hypot(carried.getFirst().getX() - ruin.getX() - 0.5, carried.getFirst().getZ() - ruin.getZ() - 0.5);
			return new double[]{inside.size(), off, carried.isEmpty() ? 0 : carried.getFirst().getX(), carried.isEmpty() ? 0 : carried.getFirst().getY(),
					carried.isEmpty() ? 0 : carried.getFirst().getZ(), net.thesmallthings.hellcraft.world.RuinedAltars.inside(ruin.getX() + 4.5, ruin.getY(), ruin.getZ() + 0.5) ? 1 : 0};
		});
		server.runCommand("kill @e[tag=ruin_outside]");
		if (zombies[0] > 0 || zombies[1] < 7) {
			throw new AssertionError(String.format(Locale.ROOT, "the ruined altar at %s didn't keep monsters off: %.0f still inside, the carried one %.1f blocks out"
					+ " (at %.1f %.1f %.1f; ring known: %s)", ruin.toShortString(), zombies[0], zombies[1], zombies[2], zombies[3], zombies[4], zombies[5] > 0));
		}
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %d %.1f 180 30", ruin.getX() + 0.5, ruin.getY(), ruin.getZ() - 2.5));
		context.waitTicks(10);
		connection.waitForChunksRender();
		server.runOnServer(sv -> {
			ServerPlayer p = sv.getPlayerList().getPlayerByName("Player0");
			net.thesmallthings.hellcraft.blood.BloodAltar.use(p, sv.overworld(), InteractionHand.MAIN_HAND, ruin);
			p.closeContainer();
		});
		context.waitTicks(10);
		server.runCommand("execute as Player0 at Player0 run rest name Ruin by the Storm");
		context.waitTicks(10);
		String altarKey = "altar:" + net.thesmallthings.hellcraft.world.FoundAltars.key(net.minecraft.world.level.Level.OVERWORLD, ruin);
		String altarName = server.computeOnServer(sv -> {
			var soul = HellState.get(sv).existing(sv.getPlayerList().getPlayerByName("Player0").getUUID());
			return soul.altars.get(altarKey.substring("altar:".length()));
		});
		if (!"Ruin by the Storm".equals(altarName)) {
			throw new AssertionError("right-clicking a ruined altar and /rest name beside it didn't remember and name it: " + altarName);
		}
		context.waitFor(client -> ClientNav.altars().stream().anyMatch(a -> a.name().equals("Ruin by the Storm")), 100);

		// the travel menu at the Rest's altar, the pointer on each named place so its name and lore show
		int[] index = server.computeOnServer(sv -> {
			ServerPlayer p = sv.getPlayerList().getPlayerByName("Player0");
			List<TravelMenu.Destination> places = TravelMenu.destinations(sv, HellState.get(sv).existing(p.getUUID()));
			TravelMenu.open(p, sv.overworld(), new net.minecraft.core.BlockPos(site.x(), floor, site.z()));
			int rest = -1;
			int altar = -1;
			for (int i = 0; i < places.size(); i++) {
				if (places.get(i).id().equals(site.id())) {
					rest = i;
				}
				if (places.get(i).id().equals(altarKey)) {
					altar = i;
				}
			}
			return new int[]{rest, altar};
		});
		if (index[0] < 0 || index[0] >= 45 || index[1] < 0 || index[1] >= 45) {
			throw new AssertionError("the named Rest and altar aren't on the travel menu's first page: " + index[0] + ", " + index[1]);
		}
		context.waitForScreen(net.minecraft.client.gui.screens.inventory.ContainerScreen.class);
		hoverSlot(context, index[0]);
		context.takeScreenshot("rest_travel_named");
		hoverSlot(context, index[1]);
		context.takeScreenshot("altar_travel_named");
		context.setScreen(() -> null);

		// travel there: set down beside the altar, on its north side (its chest stands on the south)
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %d %.1f", site.x() + 0.5, floor, site.z() + 3.5));
		context.waitTicks(5);
		double[] landed = server.computeOnServer(sv -> {
			ServerPlayer p = sv.getPlayerList().getPlayerByName("Player0");
			TravelMenu.travel(p, TravelMenu.find(sv, HellState.get(sv).existing(p.getUUID()), altarKey), true);
			return new double[]{p.getX(), p.getY(), p.getZ()};
		});
		double off = Math.hypot(landed[0] - ruin.getX() - 0.5, landed[2] - ruin.getZ() - 0.5);
		if (off > 3.5 || Math.abs(landed[1] - ruin.getY()) > 1.5 || landed[2] > ruin.getZ() + 1) {
			throw new AssertionError(String.format(Locale.ROOT, "travel to the altar at %s set Player0 down at %.1f %.1f %.1f", ruin, landed[0], landed[1], landed[2]));
		}
		server.runCommand(String.format(Locale.ROOT, "tp Player0 %.1f %.1f %.1f facing %d %d %d", landed[0], landed[1], landed[2],
				ruin.getX(), ruin.getY(), ruin.getZ()));
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(10);
		context.takeScreenshot("altar_arrived");
		context.setScreen(() -> MapOfHellScreen.at(site.x() + 20, site.z(), 30));
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(20);
		context.takeScreenshot("rest_map_named");
		context.setScreen(() -> null);
		server.runCommand("gamemode spectator Player0");
	}

	/** Puts the pointer over slot {@code index} of an open 9x6 chest menu (176 wide, 222 high, slots 18 apart). */
	private static void hoverSlot(ClientGameTestContext context, int index) {
		double scale = context.computeOnClient(c -> (double) c.getWindow().getScreenWidth() / c.getWindow().getGuiScaledWidth());
		int gw = context.computeOnClient(c -> c.getWindow().getGuiScaledWidth());
		int gh = context.computeOnClient(c -> c.getWindow().getGuiScaledHeight());
		double x = (gw - 176) / 2.0 + 8 + (index % 9) * 18 + 8;
		double y = (gh - 222) / 2.0 + 18 + (index / 9) * 18 + 8;
		context.getInput().setCursorPos(x * scale, y * scale);
		context.waitTicks(10);
	}

	private static void arenaTeleport(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("gamemode spectator Player0");
		server.runCommand("hellcraft goto arena minos 3 Player0");
		context.waitTicks(10);
		connection.waitForChunksRender();
		context.waitTicks(20);
		double far = server.computeOnServer(s -> {
			var p = s.getPlayerList().getPlayerByName("Player0");
			var lair = Guardian.MINOS.lairColumn(2);
			return Math.hypot(p.getX() - lair.getX() - 0.5, p.getZ() - lair.getZ() - 0.5);
		});
		if (far < 16 || far > 22) {
			throw new AssertionError("/hellcraft goto arena set Player0 down " + far + " blocks from Minos's third lair");
		}
		context.runOnClient(client -> {
			if (!client.gui.hud.isHidden()) {
				client.gui.hud.toggle();
			}
		});
		context.takeScreenshot("arena_minos_3");
		context.runOnClient(client -> client.gui.hud.toggle());
	}

	/**
	 * The message box (screenshots dialogue_*): every kind of message in one box above the hotbar. /hellcraft debug test dialogue
	 * sends one of each at once; the box shows them one at a time, most important first (the headline, then the shout,
	 * then the tip and the notice), with the status word under the first.
	 */
	/**
	 * A Blood Altar's own screen (3.7), sent by the server as for a real right-click: its three tabs; then the Journal with a
	 * search typed in.
	 */
	private static void altarScreen(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runCommand("execute as Player0 run hellcraft debug altarscreen");
		context.waitFor(client -> client.gui.screen() instanceof AltarScreen, 100);
		context.waitTicks(5);
		context.takeScreenshot("altar_screen_altar");
		context.runOnClient(client -> ((AltarScreen) client.gui.screen()).showTab(1));
		context.waitTicks(3);
		context.takeScreenshot("altar_screen_travel");
		context.runOnClient(client -> ((AltarScreen) client.gui.screen()).showTab(2));
		context.waitTicks(3);
		context.takeScreenshot("altar_screen_ghosts");
		context.setScreen(() -> JournalScreen.searching("ward"));
		context.waitTicks(5);
		context.takeScreenshot("journal_search");
		context.setScreen(() -> JournalScreen.searching(""));
		// Virgil's Help, the Journal's second tab: the companies' page with its buttons and boxes; a button sends its command
		// and the server's answer comes up at the foot of the page
		context.setScreen(() -> JournalScreen.help(net.thesmallthings.hellcraft.client.nav.JournalHelp.indexOf("Companies")));
		context.waitTicks(5);
		context.takeScreenshot("journal_help_companies");
		int before = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.nav.JournalHelp.answers().size());
		boolean pressed = context.computeOnClient(client -> ((JournalScreen) client.gui.screen()).pressHelp("All companies"));
		if (!pressed) {
			throw new AssertionError("Virgil's Help has no \"All companies\" button: "
					+ context.computeOnClient(client -> ((JournalScreen) client.gui.screen()).helpButtons()));
		}
		context.waitFor(client -> net.thesmallthings.hellcraft.client.nav.JournalHelp.answers().size() >= before + 2, 100);
		context.waitTicks(3);
		context.takeScreenshot("journal_help_answer");
		context.setScreen(() -> JournalScreen.help(net.thesmallthings.hellcraft.client.nav.JournalHelp.indexOf("Keys and Settings")));
		context.waitTicks(5);
		context.takeScreenshot("journal_help_settings");
		context.setScreen(() -> JournalScreen.at(0));
		context.setScreen(() -> null);
		// the 3.7 blocks with uses, set out in front of the player: a lit brazier, a snare, the bell and a vent
		server.runCommand("execute as Player0 at @s run tp @s ~ ~ ~ 180 30");
		server.runCommand("execute at Player0 run fill ~-3 ~ ~-6 ~3 ~3 ~-1 air");
		server.runCommand("execute at Player0 run fill ~-3 ~-1 ~-6 ~3 ~-1 ~-1 polished_blackstone");
		server.runCommand("execute at Player0 run setblock ~-2 ~ ~-4 hellcraft:vigil_brazier[lit=true,fuel=2]");
		server.runCommand("execute at Player0 run setblock ~ ~ ~-2 hellcraft:snare");
		server.runCommand("execute at Player0 run setblock ~ ~ ~-4 hellcraft:judgement_bell");
		server.runCommand("execute at Player0 run setblock ~2 ~ ~-4 hellcraft:brimstone_vent");
		context.waitTicks(20);
		context.takeScreenshot("blocks_37");
		server.runCommand("execute at Player0 run fill ~-3 ~ ~-6 ~3 ~3 ~-1 air");
	}

	private static void dialogueBox(ClientGameTestContext context, TestDedicatedServerContext server) {
		context.waitFor(client -> DialogueHud.idle(), 1200);
		int before = context.computeOnClient(client -> DialogueHud.shown());
		server.runCommand("execute as Player0 run hellcraft debug test dialogue");
		context.waitFor(client -> DialogueHud.shown() > before, 100);
		context.waitTicks(30);
		if (!context.computeOnClient(client -> DialogueHud.showing().contains("one line under it"))) {
			throw new AssertionError("the headline wasn't shown first; the box got: " + context.computeOnClient(client -> DialogueHud.recent()));
		}
		if (!context.computeOnClient(client -> DialogueHud.showingStatus().contains("status word"))) {
			throw new AssertionError("the status word isn't under the box");
		}
		context.takeScreenshot("dialogue_headline");
		context.waitFor(client -> DialogueHud.shown() > before + 1, 300);
		context.waitTicks(4);
		context.takeScreenshot("dialogue_shout");
		context.waitFor(client -> DialogueHud.shown() > before + 2, 300);
		context.waitTicks(30);
		context.takeScreenshot("dialogue_line");
		context.waitFor(client -> DialogueHud.shown() > before + 3, 300);
		context.waitTicks(20);
		context.takeScreenshot("dialogue_notice");
		// the same notice again straight away is a repeat, and dropped
		context.waitFor(client -> DialogueHud.idle(), 400);
		int after = context.computeOnClient(client -> DialogueHud.shown());
		server.runCommand("execute as Player0 run hellcraft debug test dialogue");
		context.waitTicks(40);
		if (context.computeOnClient(client -> DialogueHud.shown()) != after) {
			throw new AssertionError("lines shown a moment ago were shown again: " + context.computeOnClient(client -> DialogueHud.recent()));
		}
	}
}
