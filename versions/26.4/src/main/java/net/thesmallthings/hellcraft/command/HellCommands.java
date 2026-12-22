package net.thesmallthings.hellcraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.thesmallthings.hellcraft.blood.Admin;
import net.thesmallthings.hellcraft.blood.BloodAltar;
import net.thesmallthings.hellcraft.blood.BloodArmour;
import net.thesmallthings.hellcraft.blood.BloodItems;
import net.thesmallthings.hellcraft.blood.BossSpoils;
import net.thesmallthings.hellcraft.blood.Bounty;
import net.thesmallthings.hellcraft.blood.Fairness;
import net.thesmallthings.hellcraft.blood.GhostPowers;
import net.thesmallthings.hellcraft.blood.Ghosts;
import net.thesmallthings.hellcraft.blood.Hearts;
import net.thesmallthings.hellcraft.blood.HellState;
import net.thesmallthings.hellcraft.blood.HellWeapons;
import net.thesmallthings.hellcraft.blood.LayerEnchants;
import net.thesmallthings.hellcraft.blood.Loadout;
import net.thesmallthings.hellcraft.blood.Prestige;
import net.thesmallthings.hellcraft.blood.Relics;
import net.thesmallthings.hellcraft.blood.TravelMenu;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.hazard.BlowStyle;
import net.thesmallthings.hellcraft.hazard.BossModel;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.hazard.Frauds;
import net.thesmallthings.hellcraft.hazard.Hoarders;
import net.thesmallthings.hellcraft.hazard.LayerRules;
import net.thesmallthings.hellcraft.hazard.LowerMonsters;
import net.thesmallthings.hellcraft.hazard.LowerRules;
import net.thesmallthings.hellcraft.hazard.StyleMeter;
import net.thesmallthings.hellcraft.hazard.guardian.Arenas;
import net.thesmallthings.hellcraft.hazard.guardian.Guardian;
import net.thesmallthings.hellcraft.hazard.guardian.GuardianManager;
import net.thesmallthings.hellcraft.hazard.lucifer.LuciferManager;
import net.thesmallthings.hellcraft.hazard.lucifer.LuciferRewards;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.HudSync;
import net.thesmallthings.hellcraft.net.MapSync;
import net.thesmallthings.hellcraft.world.AntaeusCleft;
import net.thesmallthings.hellcraft.world.Circle;
import net.thesmallthings.hellcraft.world.Ferries;
import net.thesmallthings.hellcraft.world.GreatForge;
import net.thesmallthings.hellcraft.world.HallOfTheDamned;
import net.thesmallthings.hellcraft.world.Heaven;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.InfernoGeometry;
import net.thesmallthings.hellcraft.world.Paradiso;
import net.thesmallthings.hellcraft.world.ParadisoGeometry;
import net.thesmallthings.hellcraft.world.Purgatory;
import net.thesmallthings.hellcraft.world.Shades;
import net.thesmallthings.hellcraft.world.ShrineSites;
import net.thesmallthings.hellcraft.world.Shrines;
import net.thesmallthings.hellcraft.world.Spine;
import net.thesmallthings.hellcraft.world.WhiteRoom;
import net.thesmallthings.hellcraft.world.Zone;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Player commands: /hearts, /withdraw, /circle, /guide, /revive, /lucifer reward. Staff: /hellcraft, grouped by topic (player, give,
 * boss, spawn, goto, build, the world's words, the server's, and debug for tests); {@link CommandHelp} lists them and {@link Staff}
 * sets who may use each. Other modules hang their own commands on the same tree through {@link Tree}.
 */
public final class HellCommands {
	private HellCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("hearts")
				.executes(ctx -> showHearts(ctx.getSource(), ctx.getSource().getPlayerOrException()))
				.then(Commands.argument("player", EntityArgument.player())
						.executes(ctx -> showHearts(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))));

		dispatcher.register(Commands.literal("withdraw")
				.executes(ctx -> withdraw(ctx.getSource().getPlayerOrException(), 1))
				.then(Commands.argument("amount", IntegerArgument.integer(1))
						.executes(ctx -> withdraw(ctx.getSource().getPlayerOrException(), IntegerArgument.getInteger(ctx, "amount")))));

		dispatcher.register(Commands.literal("circle").executes(ctx -> circle(ctx.getSource().getPlayerOrException())));

		GhostPowers.register(dispatcher);
		// Minos's judgement (/judge, /hellcraft judge) and the champions of the circles (/hellcraft spawn champion)
		net.thesmallthings.hellcraft.blood.Sins.registerCommands(dispatcher);
		net.thesmallthings.hellcraft.hazard.Champions.registerCommands(dispatcher);

		// the Journal (J) holds the Guide: this opens it, for anyone who'd rather type
		// (a page's number or title is for players without the mod, who read it as a book)
		dispatcher.register(Commands.literal("guide").executes(ctx -> {
			MapSync.openJournal(ctx.getSource().getPlayerOrException(), "");
			return 1;
		}).then(Commands.argument("page", StringArgument.greedyString()).executes(ctx -> {
			MapSync.openJournal(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "page"));
			return 1;
		})));

		// for everyone: how reviving works, who is dead, and the revive itself next to an altar
		dispatcher.register(Commands.literal("revive")
				.executes(ctx -> reviveHelp(ctx.getSource()))
				.then(Commands.argument("name", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(ghostNames(server), builder)))
						.executes(ctx -> reviveAtAltar(ctx.getSource().getPlayerOrException(), StringArgument.getString(ctx, "name")))));

		dispatcher.register(Commands.literal("lucifer")
				.then(Commands.literal("reward").executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					if (!LuciferRewards.open(player)) {
						player.sendSystemMessage(Component.literal("You have no Lucifer reward to claim.").withStyle(ChatFormatting.GRAY));
						return 0;
					}
					return 1;
				})));

		players(dispatcher);
		give(dispatcher);
		bosses(dispatcher);
		spawns(dispatcher);
		places(dispatcher);
		building(dispatcher);
		world(dispatcher);
		server(dispatcher);
		debug(dispatcher);
	}

	// ------------------------------------------------------------------ /hellcraft, by topic (see CommandHelp)

	/** /hellcraft player <name> ...: a player's hearts, prestige, what they've unlocked, the white room. */
	private static void players(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.player(Commands.literal("hearts")
				.then(Commands.argument("hearts", IntegerArgument.integer(1))
						.executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
							Hearts.set(p, IntegerArgument.getInteger(ctx, "hearts"));
							ctx.getSource().sendSuccess(() -> Hearts.describe(p.getGameProfile().name(), Hearts.soul(p)), true);
							return 1;
						}))));
		dispatcher.register(Tree.player(Commands.literal("bonus")
				.then(Commands.argument("hearts", IntegerArgument.integer(0))
						.executes(ctx -> reply(ctx.getSource(), Admin.setBonus(EntityArgument.getPlayer(ctx, "player"),
								IntegerArgument.getInteger(ctx, "hearts")))))));
		dispatcher.register(Tree.player(Commands.literal("reset")
				.executes(ctx -> reply(ctx.getSource(), Admin.reset(EntityArgument.getPlayer(ctx, "player"))))));
		dispatcher.register(Tree.player(Commands.literal("strip")
				.executes(ctx -> reply(ctx.getSource(), Admin.strip(EntityArgument.getPlayer(ctx, "player"))))));
		dispatcher.register(Tree.player(Commands.literal("prestige")
				.executes(ctx -> reply(ctx.getSource(), Prestige.describe(Hearts.soul(EntityArgument.getPlayer(ctx, "player")))))
				.then(Commands.literal("set")
						.then(Commands.argument("burned", IntegerArgument.integer(0, Prestige.MAX))
								.executes(ctx -> {
									ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
									HellState.Soul soul = Hearts.soul(p);
									soul.prestige = IntegerArgument.getInteger(ctx, "burned");
									HellState.get(ctx.getSource().getServer()).setDirty();
									Hearts.apply(p);
									HudSync.send(p);
									return reply(ctx.getSource(), Prestige.describe(soul));
								})))));
		// what a player has found or earned, for tests and for putting right what a bug took
		dispatcher.register(Tree.player(Commands.literal("rests")
				.then(Commands.argument("rest", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(java.util.stream.Stream.concat(
								java.util.stream.Stream.of("all"), ShrineSites.all().stream().map(ShrineSites.Site::id)), builder)))
						.executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
							String rest = StringArgument.getString(ctx, "rest");
							HellState.Soul soul = Hearts.soul(p);
							int before = soul.visited.size();
							for (ShrineSites.Site site : ShrineSites.all()) {
								if (rest.equals("all") || site.id().equals(rest)) {
									soul.visited.add(site.id());
								}
							}
							HellState.get(ctx.getSource().getServer()).setDirty();
							int added = soul.visited.size() - before;
							ctx.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().name() + " now remembers "
									+ added + " more Virgil's Rest(s)"), true);
							return added;
						})), "unlock"));
		dispatcher.register(Tree.player(Commands.literal("spheres")
				.then(Commands.argument("spheres", IntegerArgument.integer(0, 10))
						.executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
							HellState.Soul soul = Hearts.soul(p);
							soul.spheres = (1 << IntegerArgument.getInteger(ctx, "spheres")) - 1;
							HellState.get(ctx.getSource().getServer()).setDirty();
							return reply(ctx.getSource(), p.getGameProfile().name() + " may now reach " + Paradiso.reach(soul).title);
						})), "unlock"));
		dispatcher.register(Tree.player(Commands.literal("lucifer").executes(ctx -> {
			LuciferRewards.grantVictory(EntityArgument.getPlayer(ctx, "player"));
			return reply(ctx.getSource(), "Granted a victory over Lucifer to " + EntityArgument.getPlayer(ctx, "player").getGameProfile().name() + ".");
		}), "unlock"));
		dispatcher.register(Tree.player(Commands.literal("whiteroom")
				.executes(ctx -> reply(ctx.getSource(), WhiteRoom.trap(EntityArgument.getPlayer(ctx, "player"))))
				.then(Commands.literal("release")
						.executes(ctx -> reply(ctx.getSource(), WhiteRoom.release(EntityArgument.getPlayer(ctx, "player")))))));

		// ghosts: the list, and bringing one back where they fell
		dispatcher.register(Tree.under(Commands.literal("revive")
				.executes(ctx -> listGhosts(ctx.getSource()))
				.then(Commands.argument("name", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(ghostNames(server), builder)))
						.executes(HellCommands::revive))));
	}

	/** /hellcraft give <players> <thing>: hearts, Bane, fragments, gear, a journey kit, a full Blood Art charge. */
	private static void give(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.argument("players", EntityArgument.players())
				.then(counted("heart", (p, n) -> BloodItems.heart(n), "Blood Heart(s)"))
				.then(counted("bane", (p, n) -> BloodItems.bane(n), "Lucifer's Bane"))
				.then(counted("fragment", (p, n) -> BloodItems.fragment(n), "Blood Fragment(s)"))
				.then(Commands.literal("armour").executes(ctx -> {
					for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) {
						for (BloodArmour.Piece piece : BloodArmour.Piece.values()) {
							BloodItems.give(p, BloodArmour.create(piece));
						}
					}
					return reply(ctx.getSource(), "Gave a set of blood armour to " + who(EntityArgument.getPlayers(ctx, "players")) + ".");
				}))
				.then(Commands.literal("weapon")
						.then(Commands.argument("weapon", StringArgument.word())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(
										Arrays.stream(HellWeapons.Weapon.values()).map(w -> w.id), builder)))
								.executes(ctx -> {
									HellWeapons.Weapon weapon = HellWeapons.Weapon.byId(StringArgument.getString(ctx, "weapon"));
									if (weapon == null) {
										ctx.getSource().sendFailure(Component.literal("Unknown weapon. Try: " + Arrays.stream(HellWeapons.Weapon.values())
												.map(w -> w.id).collect(Collectors.joining(", "))));
										return 0;
									}
									for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) {
										BloodItems.give(p, HellWeapons.create(weapon));
									}
									return reply(ctx.getSource(), "Gave " + weapon.id + " to " + who(EntityArgument.getPlayers(ctx, "players")) + ".");
								})))
				.then(Commands.literal("item")
						.then(Commands.argument("item", StringArgument.word())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(ITEMS, builder)))
								.executes(ctx -> {
									String item = StringArgument.getString(ctx, "item");
									if (item(item).isEmpty()) {
										ctx.getSource().sendFailure(Component.literal("Unknown item. Try: " + String.join(", ", ITEMS)));
										return 0;
									}
									for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) {
										BloodItems.give(p, item(item));
									}
									return reply(ctx.getSource(), "Gave a " + item + " to " + who(EntityArgument.getPlayers(ctx, "players")) + ".");
								})))
				.then(Commands.literal("kit")
						.executes(ctx -> loadout(ctx.getSource(), EntityArgument.getPlayers(ctx, "players"), Loadout.Kit.FULL))
						.then(Commands.argument("kit", StringArgument.word())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(
										Arrays.stream(Loadout.Kit.values()).map(Loadout.Kit::id), builder)))
								.executes(ctx -> {
									Loadout.Kit kit = Loadout.Kit.byId(StringArgument.getString(ctx, "kit"));
									if (kit == null) {
										ctx.getSource().sendFailure(Component.literal("Unknown kit. Try: upper, lower, lucifer, paradiso (what you'd have "
												+ "by then), or full, blood (everything)."));
										return 0;
									}
									return loadout(ctx.getSource(), EntityArgument.getPlayers(ctx, "players"), kit);
								})))
				.then(Commands.literal("charge").executes(ctx -> {
					for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) {
						HellWeapons.fill(p);
					}
					return reply(ctx.getSource(), "Blood charge filled.");
				})), "give"));
	}

	private static final List<String> ITEMS = List.of("vigil", "anchor", "halo", "seraph_wings", "beatrices_rose");

	private static ItemStack item(String id) {
		Relics.Relic relic = Relics.Relic.byId(id);
		return switch (id) {
			case "vigil" -> BloodItems.vigil(1);
			case "anchor" -> BloodItems.anchor(1);
			default -> relic != null ? Relics.create(relic) : ItemStack.EMPTY;
		};
	}

	/** give <players> <word> [count]. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> counted(String word,
			java.util.function.BiFunction<ServerPlayer, Integer, ItemStack> make, String what) {
		return Commands.literal(word)
				.executes(ctx -> giveCounted(ctx, make, what, 1))
				.then(Commands.argument("count", IntegerArgument.integer(1, 64))
						.executes(ctx -> giveCounted(ctx, make, what, IntegerArgument.getInteger(ctx, "count"))));
	}

	private static int giveCounted(CommandContext<CommandSourceStack> ctx, java.util.function.BiFunction<ServerPlayer, Integer, ItemStack> make,
			String what, int count) throws CommandSyntaxException {
		java.util.Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "players");
		for (ServerPlayer p : players) {
			BloodItems.give(p, make.apply(p, count));
		}
		return reply(ctx.getSource(), "Gave " + count + " " + what + " to " + who(players) + ".");
	}

	private static String who(java.util.Collection<ServerPlayer> players) {
		return players.size() == 1 ? players.iterator().next().getGameProfile().name() : players.size() + " players";
	}

	/** /hellcraft boss ...: the guardians, Vulcan, the Seraph and Lucifer. */
	private static void bosses(CommandDispatcher<CommandSourceStack> dispatcher) {
		// a beaten boss sleeps guardianRespawnMinutes (Lucifer luciferCooldownMinutes): respawn ends the wait at once
		dispatcher.register(Tree.under(Commands.literal("list").executes(ctx -> reply(ctx.getSource(), GuardianManager.resting(ctx.getSource().getServer()))), "boss"));
		dispatcher.register(Tree.under(Commands.literal("respawn")
				.then(Commands.argument("boss", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(java.util.stream.Stream.concat(
								java.util.stream.Stream.of("all", "lucifer"), Arrays.stream(Guardian.values()).map(Guardian::id)), builder)))
						.executes(ctx -> reply(ctx.getSource(), GuardianManager.respawn(ctx.getSource().getServer(),
								StringArgument.getString(ctx, "boss"))))), "boss"));
		dispatcher.register(Tree.under(Commands.argument("name", StringArgument.word())
				.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(Arrays.stream(Guardian.values()).map(Guardian::id), builder)))
				.then(Commands.literal("summon").executes(ctx -> guardian(ctx, g -> GuardianManager.summon(ctx.getSource().getServer(), g,
								lairFor(ctx.getSource(), g))))
						.then(Commands.literal("unbound").executes(ctx -> guardian(ctx, g -> GuardianManager.summon(ctx.getSource().getServer(), g,
								lairFor(ctx.getSource(), g), true)))))
				.then(Commands.literal("slay").executes(ctx -> guardian(ctx, GuardianManager::slay)))
				.then(Commands.literal("stop").executes(ctx -> guardian(ctx, GuardianManager::stop)))
				.then(Commands.literal("status").executes(ctx -> guardian(ctx, GuardianManager::status)))
				.then(Commands.literal("attack")
						.then(Commands.argument("attack", StringArgument.word())
								.executes(ctx -> guardian(ctx, g -> GuardianManager.attack(g, StringArgument.getString(ctx, "attack")))))), "boss"));
		dispatcher.register(Tree.under(Commands.literal("lucifer")
				.then(Commands.literal("summon").executes(HellCommands::summonLucifer))
				.then(Commands.literal("stop").executes(ctx -> reply(ctx.getSource(), LuciferManager.stop())))
				.then(Commands.literal("status").executes(ctx -> reply(ctx.getSource(), LuciferManager.status())))
				.then(Commands.literal("skip").executes(ctx -> reply(ctx.getSource(), LuciferManager.skip())))
				.then(Commands.literal("posture").executes(ctx -> reply(ctx.getSource(), LuciferManager.breakPosture())))
				.then(Commands.literal("burrow").executes(ctx -> reply(ctx.getSource(), LuciferManager.openBurrow(ctx.getSource().getServer()))))
				.then(Commands.literal("attack")
						.then(Commands.argument("attack", StringArgument.word())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(new String[]{"slash", "sweep", "stars", "lunge",
										"slam", "bite", "wingbeat", "weep"}, builder)))
								.executes(ctx -> reply(ctx.getSource(), LuciferManager.attack(StringArgument.getString(ctx, "attack")))))), "boss"));
	}

	/** /hellcraft spawn ...: Hell's people and monsters, where you stand (champion, damned and onlooker come from their own modules). */
	private static void spawns(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.literal("cyclops").executes(ctx -> {
			net.minecraft.world.phys.Vec3 at = ctx.getSource().getPosition();
			net.thesmallthings.hellcraft.entity.boss.CyclopsEntity c = net.thesmallthings.hellcraft.entity.HellEntities.CYCLOPS
					.create(ctx.getSource().getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			if (c == null) {
				return reply(ctx.getSource(), "Could not make a Cyclops.");
			}
			c.snapTo(at.x, at.y, at.z, 0, 0);
			ctx.getSource().getLevel().addFreshEntity(c);
			return reply(ctx.getSource(), "A Cyclops stands at " + (int) at.x + ", " + (int) at.y + ", " + (int) at.z + ".");
		}), "spawn"));
		dispatcher.register(Tree.under(Commands.literal("damned").then(Commands.argument("punishment", StringArgument.word())
				.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(java.util.Arrays.stream(
						net.thesmallthings.hellcraft.entity.npc.Damned.Punishment.values()).map(p -> p.id()), builder)))
				.executes(ctx -> reply(ctx.getSource(), net.thesmallthings.hellcraft.hazard.Torments.spawnCommand(ctx.getSource().getLevel(),
						ctx.getSource().getPosition(), StringArgument.getString(ctx, "punishment"))))), "spawn"));
		dispatcher.register(Tree.under(Commands.literal("angels").executes(ctx -> {
			int n = Heaven.angels(ctx.getSource().getLevel(), BlockPos.containing(ctx.getSource().getPosition()));
			ctx.getSource().sendSuccess(() -> Component.literal(n + " angels descend"), true);
			return n;
		}), "spawn"));
		dispatcher.register(Tree.under(Commands.literal("host").executes(ctx -> {
			int n = Heaven.host(Paradiso.level(ctx.getSource().getServer()), java.util.EnumSet.allOf(ParadisoGeometry.Sphere.class), true);
			ctx.getSource().sendSuccess(() -> Component.literal(n + " angels join the host"), true);
			return n;
		}), "spawn"));
	}

	/** /hellcraft goto ...: every teleport. */
	private static void places(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.argument("zone", StringArgument.word())
				.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(Arrays.stream(Zone.values()).map(Zone::id), builder)))
				.executes(HellCommands::gotoZone), "goto"));
		dispatcher.register(Tree.under(Commands.literal("gate").executes(ctx -> teleportToSurface(ctx.getSource(), InfernoGeometry.gateX() + 24, 0)), "goto"));
		dispatcher.register(Tree.under(Commands.literal("spine")
				.executes(ctx -> toSpine(ctx.getSource(), Spine.Way.EAST))
				.then(Commands.argument("way", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(Arrays.stream(Spine.Way.values()).map(w -> w.id), builder)))
						.executes(ctx -> {
							Spine.Way way = Spine.byId(StringArgument.getString(ctx, "way"));
							if (way == null) {
								ctx.getSource().sendFailure(Component.literal("north, east, south or west"));
								return 0;
							}
							return toSpine(ctx.getSource(), way);
						})), "goto"));
		dispatcher.register(Tree.under(Commands.literal("purgatory").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			ServerLevel level = Purgatory.level(ctx.getSource().getServer());
			if (level == null) {
				ctx.getSource().sendFailure(Component.literal("No Purgatory in this world"));
				return 0;
			}
			Purgatory.teleport(p, level, Purgatory.shore());
			return reply(ctx.getSource(), "→ the shore of Purgatory");
		}), "goto"));
		dispatcher.register(Tree.under(Commands.literal("forge").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			GreatForge.build(ctx.getSource().getServer());
			ServerLevel nether = GreatForge.nether(ctx.getSource().getServer());
			if (nether == null) {
				ctx.getSource().sendFailure(Component.literal("This server has no Nether."));
				return 0;
			}
			BlockPos c = GreatForge.center();
			p.teleportTo(nether, c.getX() + 0.5, c.getY(), c.getZ() + 17.5, java.util.Set.of(), 180.0f, 0.0f, true);
			return 1;
		}), "goto"));
		// Vulcan's forges out in the Nether (3.7): the forge nearest you (from the overworld, under where you stand; from the
		// console, the middle), generated or built if missing, and you sent to its south door
		dispatcher.register(Tree.under(Commands.literal("vulcan").executes(ctx -> {
			CommandSourceStack source = ctx.getSource();
			ServerLevel nether = GreatForge.nether(source.getServer());
			if (nether == null) {
				source.sendFailure(Component.literal("This server has no Nether."));
				return 0;
			}
			double scale = source.getLevel() == nether ? 1.0 : 8.0;
			int k = net.thesmallthings.hellcraft.world.ForgeGeometry.nearestOuterForge(source.getPosition().x / scale, source.getPosition().z / scale);
			BlockPos c = k > 0 ? net.thesmallthings.hellcraft.world.VulcanForges.ensure(source.getServer(), k) : null;
			if (c == null) {
				source.sendFailure(Component.literal("There is no forge of Vulcan near there."));
				return 0;
			}
			if (source.getEntity() instanceof ServerPlayer p) {
				p.teleportTo(nether, c.getX() + 0.5, c.getY(), c.getZ() + 17.5, java.util.Set.of(), 180.0f, 0.0f, true);
			}
			return reply(source, "Vulcan's forge stands at " + c.toShortString() + " in the Nether (lair " + k + ").");
		}), "goto"));
		dispatcher.register(Tree.under(Commands.literal("sphere")
				.then(Commands.argument("sphere", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(
								Arrays.stream(ParadisoGeometry.SPHERES).map(s -> s.id), builder)))
						.executes(ctx -> {
							ServerPlayer p = ctx.getSource().getPlayerOrException();
							String id = StringArgument.getString(ctx, "sphere");
							ParadisoGeometry.Sphere sphere = Arrays.stream(ParadisoGeometry.SPHERES).filter(s -> s.id.equals(id)).findFirst().orElse(null);
							ServerLevel level = Paradiso.level(ctx.getSource().getServer());
							if (sphere == null || level == null) {
								ctx.getSource().sendFailure(Component.literal(level == null ? "No Paradiso in this world" : "moon, mercury, ... empyrean"));
								return 0;
							}
							Paradiso.setDown(p, level, sphere);
							return reply(ctx.getSource(), "→ " + sphere.title);
						})), "goto"));
		dispatcher.register(Tree.under(Commands.literal("arena")
				.then(Commands.argument("boss", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(Arenas.ids(), builder)))
						.executes(ctx -> arena(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()), StringArgument.getString(ctx, "boss"), 0))
						.then(Commands.argument("lair", IntegerArgument.integer(0, InfernoGeometry.LAIRS_EACH))
								.executes(ctx -> arena(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()),
										StringArgument.getString(ctx, "boss"), IntegerArgument.getInteger(ctx, "lair")))
								.then(Commands.argument("players", EntityArgument.players())
										.executes(ctx -> arena(ctx.getSource(), EntityArgument.getPlayers(ctx, "players"),
												StringArgument.getString(ctx, "boss"), IntegerArgument.getInteger(ctx, "lair")))))), "goto"));
		// sends a player through the Blood Altars' travel, as if they had picked the place in the menu
		dispatcher.register(Tree.under(Commands.literal("send")
				.then(Commands.argument("player", EntityArgument.player())
						.then(Commands.argument("to", StringArgument.word())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(java.util.stream.Stream.concat(
										java.util.stream.Stream.of("gate"), ShrineSites.all().stream().map(ShrineSites.Site::id)), builder)))
								.executes(ctx -> {
									ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
									TravelMenu.Destination to = TravelMenu.find(ctx.getSource().getServer(), Hearts.soul(p), StringArgument.getString(ctx, "to"));
									if (to == null) {
										ctx.getSource().sendFailure(Component.literal("No such place (or that Rest isn't built yet). Try: gate, limbo_1, ..."));
										return 0;
									}
									String result = TravelMenu.travel(p, to, true);
									ctx.getSource().sendSuccess(() -> Component.literal(result), true);
									return 1;
								}))), "goto"));
	}

	/** /hellcraft build ...: landmarks built (or put right) now instead of when someone walks up to them. */
	private static void building(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.literal("rests")
				.executes(ctx -> buildShrines(ctx.getSource(), null))
				.then(Commands.argument("circle", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(ShrineSites.all().stream()
								.map(s -> s.zone().name().toLowerCase(java.util.Locale.ROOT)).distinct(), builder)))
						.executes(ctx -> buildShrines(ctx.getSource(), StringArgument.getString(ctx, "circle")))), "build"));
		dispatcher.register(Tree.build("hall", s -> "The Hall of the Damned stands at " + HallOfTheDamned.build(s.getServer()).toShortString()));
		dispatcher.register(Tree.build("forge", s -> {
			GreatForge.build(s.getServer());
			return "The Great Forge of Dis stands at " + GreatForge.center().toShortString() + " in the Nether.";
		}));
		dispatcher.register(Tree.build("ascent", s -> {
			Heaven.buildAscent(s.getServer());
			return "The Ascent is at " + Heaven.ascent().toShortString();
		}));
		dispatcher.register(Tree.under(Commands.literal("crypt").executes(ctx -> {
			var at = ctx.getSource().getPlayerOrException().blockPosition();
			var built = net.thesmallthings.hellcraft.world.feature.BloodCryptFeature.build(ctx.getSource().getLevel(),
					ctx.getSource().getLevel().getRandom(), at.below(12));
			return reply(ctx.getSource(), "Built a Blood Crypt 12 blocks below you (" + built.chests() + " chests).");
		}), "build"));
		// puts back the Great Stair, the side stairways, the garden and the Ascent where they are missing
		dispatcher.register(Tree.under(Commands.literal("purgatory").executes(ctx -> {
			ServerLevel level = Purgatory.level(ctx.getSource().getServer());
			if (level == null) {
				ctx.getSource().sendFailure(Component.literal("No Purgatory in this world"));
				return 0;
			}
			return reply(ctx.getSource(), Purgatory.repair(ctx.getSource().getServer(), level));
		}), "build"));
	}

	/** The world's own events and records: the bounty, the Hall, Paradiso, the Rests, the wingbeat, the white room. */
	private static void world(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.literal("bounty")
				.executes(ctx -> reply(ctx.getSource(), Bounty.status(ctx.getSource().getServer())))
				.then(Commands.literal("now").executes(ctx -> {
					String who = Bounty.markNow(ctx.getSource().getServer());
					return reply(ctx.getSource(), who == null ? "Nobody online has enough hearts for a bounty." : "The bounty is on " + who + ".");
				}))
				.then(Commands.literal("clear").executes(ctx -> {
					Bounty.clear(ctx.getSource().getServer());
					return reply(ctx.getSource(), "The bounty is cleared.");
				}))));
		dispatcher.register(Tree.under(Commands.literal("hall").executes(ctx -> {
			HallOfTheDamned.describe(ctx.getSource().getServer()).forEach(line -> ctx.getSource().sendSuccess(() -> line, false));
			return 1;
		})));
		dispatcher.register(Tree.under(Commands.literal("paradiso").executes(ctx -> reply(ctx.getSource(), Paradiso.status(ctx.getSource().getServer())))
				// Paradiso mends itself when a sphere is empty; this shows what waits, or puts a sphere back now
				.then(Commands.literal("restore")
						.executes(ctx -> reply(ctx.getSource(), net.thesmallthings.hellcraft.world.ParadisoRestore.status(ctx.getSource().getServer())))
						.then(Commands.argument("sphere", StringArgument.word())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(
										Arrays.stream(ParadisoGeometry.SPHERES).map(s -> s.id), builder)))
								.executes(ctx -> {
									String id = StringArgument.getString(ctx, "sphere");
									ParadisoGeometry.Sphere sphere = Arrays.stream(ParadisoGeometry.SPHERES).filter(s -> s.id.equals(id)).findFirst().orElse(null);
									ServerLevel level = Paradiso.level(ctx.getSource().getServer());
									if (sphere == null || level == null) {
										ctx.getSource().sendFailure(Component.literal(level == null ? "No Paradiso in this world" : "moon, mercury, ... empyrean"));
										return 0;
									}
									return reply(ctx.getSource(), net.thesmallthings.hellcraft.world.ParadisoRestore.restoreNow(level, sphere));
								})))));
		dispatcher.register(Tree.under(Commands.literal("rests").executes(ctx -> {
			List<String> lines = Shrines.list(ctx.getSource().getServer());
			lines.forEach(l -> ctx.getSource().sendSuccess(() -> Component.literal(l), false));
			return lines.size();
		})));
		dispatcher.register(Tree.under(Commands.literal("wingbeat").executes(ctx -> reply(ctx.getSource(),
				net.thesmallthings.hellcraft.hazard.Wingbeat.now(ctx.getSource().getServer())))));
		dispatcher.register(Tree.under(Commands.literal("whiteroom").executes(ctx -> reply(ctx.getSource(), WhiteRoom.list(ctx.getSource().getServer())))));
	}

	/** Running the server: settings, timings, where you are. */
	private static void server(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.under(Commands.literal("config")
				.then(Commands.argument("key", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(HellConfig.keys(), builder)))
						.executes(ctx -> {
							String key = StringArgument.getString(ctx, "key");
							String value = HellConfig.getValue(key);
							return reply(ctx.getSource(), value == null ? "No such setting: " + key : key + " = " + value);
						})
						.then(Commands.argument("value", StringArgument.greedyString())
								.executes(ctx -> {
									String result = HellConfig.setValue(StringArgument.getString(ctx, "key"), StringArgument.getString(ctx, "value"));
									ctx.getSource().getServer().getPlayerList().getPlayers().forEach(Hearts::apply);
									HudSync.sendAll(ctx.getSource().getServer());
									MapSync.sendAll(ctx.getSource().getServer());
									return reply(ctx.getSource(), result);
								})))));
		dispatcher.register(Tree.under(Commands.literal("reload").executes(ctx -> {
			HellConfig.load();
			ctx.getSource().getServer().getPlayerList().getPlayers().forEach(Hearts::apply);
			HudSync.sendAll(ctx.getSource().getServer());
			MapSync.sendAll(ctx.getSource().getServer());
			ctx.getSource().sendSuccess(() -> Component.literal("Hellcraft config reloaded."), true);
			return 1;
		})));
		dispatcher.register(Tree.under(Commands.literal("perf")
				.executes(ctx -> {
					net.thesmallthings.hellcraft.util.Perf.report(ctx.getSource().getServer(), 12).forEach(line -> ctx.getSource().sendSuccess(() -> Component.literal(line), false));
					return 1;
				})
				.then(Commands.literal("reset").executes(ctx -> {
					net.thesmallthings.hellcraft.util.Perf.reset();
					ctx.getSource().sendSuccess(() -> Component.literal("Hellcraft's tick timings reset."), false);
					return 1;
				}))));
		dispatcher.register(Tree.under(Commands.literal("where").executes(ctx -> where(ctx.getSource()))));
	}

	/** /hellcraft debug ...: what only tests and CI use (the smoke test reads these answers). */
	private static void debug(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Tree.test("lifts", s -> net.thesmallthings.hellcraft.hazard.guardian.LairLifts.selfTest()));
		dispatcher.register(Tree.test("hitbox", s -> net.thesmallthings.hellcraft.entity.boss.BossPart.selfTest(s.getLevel(), s.getPosition())));
		dispatcher.register(Tree.test("combat", s -> net.thesmallthings.hellcraft.combat.Combat.selfTest()));
		dispatcher.register(Tree.test("balance", s -> net.thesmallthings.hellcraft.hazard.BossBalance.selfTest()));
		dispatcher.register(Tree.test("farm", s -> net.thesmallthings.hellcraft.blood.FarmDecay.selfTest()));
		dispatcher.register(Tree.test("forge", s -> net.thesmallthings.hellcraft.world.ForgeOfDis.selfTest(s.getServer())));
		dispatcher.register(Tree.test("brazier", s -> net.thesmallthings.hellcraft.world.feature.BrazierFeature.selfTest(s.getServer().overworld())));
		dispatcher.register(Tree.test("crevasse", s -> net.thesmallthings.hellcraft.world.feature.CrevasseFeature.selfTest(s.getServer().overworld())));
		dispatcher.register(Tree.test("paradiso", s -> Paradiso.selfTest(s.getServer())));
		dispatcher.register(Tree.test("wings", s -> net.thesmallthings.hellcraft.blood.Relics.wingsTest()));
		dispatcher.register(Tree.test("mending", s -> net.thesmallthings.hellcraft.world.ParadisoRestore.selfTest(s.getServer())));
		dispatcher.register(Tree.test("blocks", s -> net.thesmallthings.hellcraft.block.BlockUses.selfTest(s.getServer())));
		dispatcher.register(Tree.test("censer", s -> net.thesmallthings.hellcraft.blood.Censer.selfTest(s.getServer().overworld())
				+ "; " + net.thesmallthings.hellcraft.entity.monster.Thief.selfTest()));
		dispatcher.register(Tree.test("altarscreen", s -> net.thesmallthings.hellcraft.blood.AltarScreens.selfTest(s.getServer())));
		dispatcher.register(Tree.test("maplayers", s -> net.thesmallthings.hellcraft.net.MapLayers.selfTest()));
		dispatcher.register(Tree.test("crypt", s -> net.thesmallthings.hellcraft.world.feature.BloodCryptFeature.selfTest(s.getServer().overworld(), 5638, 2052)));
		dispatcher.register(Tree.test("fairness", s -> Fairness.selfTest()));
		dispatcher.register(Tree.test("dialogue", s -> Dialogue.selfTest(s.getPlayer())));
		dispatcher.register(Tree.test("chatter", s -> net.thesmallthings.hellcraft.hazard.BossChatter.selfTest()));
		dispatcher.register(Tree.test("ferry", s -> Ferries.selfTest(s.getServer().overworld())));
		dispatcher.register(Tree.test("castle", s -> Shades.castleTest(s.getServer().overworld())));
		dispatcher.register(Tree.test("layers", s -> LayerRules.selfTest() + "; " + Hoarders.selfTest()));
		dispatcher.register(Tree.test("lower", s -> LowerRules.selfTest() + "; " + LowerRules.woodTest(s.getServer().overworld())
				+ "; " + LowerMonsters.selfTest() + "; " + Frauds.selfTest()));
		dispatcher.register(Tree.test("damned", s -> net.thesmallthings.hellcraft.hazard.Torments.selfTest(s.getServer().overworld())));
		dispatcher.register(Tree.test("gear", s -> LayerEnchants.selfTest(s.getServer())));
		dispatcher.register(Tree.test("antaeus", s -> AntaeusCleft.selfTest(s.getServer().overworld())));
		dispatcher.register(Tree.test("guests", s -> net.thesmallthings.hellcraft.guest.Guests.selfTest(s.getServer().overworld())));
		dispatcher.register(Tree.test("danger", s -> Danger.selfTest(s.getLevel())));
		dispatcher.register(Tree.test("spoils", s -> BossSpoils.selfTest() + "; " + StyleMeter.selfTest() + "; " + BossModel.selfTest()));
		dispatcher.register(Tree.test("whiteroom", s -> WhiteRoom.selfTest(s.getServer())));
		dispatcher.register(Tree.test("spawnground", s -> net.thesmallthings.hellcraft.world.SpawnGround.selfTest(s.getServer())));
		dispatcher.register(Tree.test("inscriptions", s -> net.thesmallthings.hellcraft.util.Inscriptions.selfTest(s.getServer())));
		dispatcher.register(Tree.test("prestige", s -> Prestige.selfTest()));
		dispatcher.register(Tree.test("spine", s -> Spine.selfTest(s.getServer().overworld())));

		// load-test bots: stand-in players that load chunks like real ones (scripts/load-test.sh)
		dispatcher.register(Tree.under(Commands.literal("bots")
				.then(Commands.argument("count", IntegerArgument.integer(1, 200))
						.executes(ctx -> {
							String out = Bots.start(ctx.getSource().getServer(), IntegerArgument.getInteger(ctx, "count"));
							ctx.getSource().sendSuccess(() -> Component.literal(out), true);
							return 1;
						}))
				.then(Commands.literal("stop").executes(ctx -> {
					String out = Bots.stop(ctx.getSource().getServer());
					ctx.getSource().sendSuccess(() -> Component.literal(out), true);
					return 1;
				}))
				.then(Commands.literal("status").executes(Tree.say(s -> Bots.test(s.getServer())))), "debug"));
		dispatcher.register(Tree.under(Commands.literal("danger").executes(ctx -> reply(ctx.getSource(),
				Danger.showcase(ctx.getSource().getPlayerOrException(), 40)))
				.then(Commands.argument("style", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(Arrays.stream(BlowStyle.values())
								.map(style -> style.name().toLowerCase(java.util.Locale.ROOT)), builder)))
						.executes(ctx -> {
							String name = StringArgument.getString(ctx, "style");
							for (BlowStyle style : BlowStyle.values()) {
								if (style.name().equalsIgnoreCase(name)) {
									return reply(ctx.getSource(), Danger.showcase(ctx.getSource().getPlayerOrException(), style, 40));
								}
							}
							return reply(ctx.getSource(), "No blow style called " + name + ".");
						})), "debug"));
		dispatcher.register(Tree.under(Commands.literal("altarscreen").executes(ctx -> {
			ServerPlayer p = ctx.getSource().getPlayerOrException();
			boolean shown = net.thesmallthings.hellcraft.blood.AltarScreens.offer(p, p.level(), p.blockPosition());
			return reply(ctx.getSource(), shown ? "Sent the altar screen." : "This game can't show it (or altarScreen is off).");
		}), "debug"));
		dispatcher.register(Tree.under(Commands.literal("parry")
				.then(Commands.argument("name", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(Arrays.stream(Guardian.values()).map(Guardian::id), builder)))
						.executes(ctx -> guardian(ctx, GuardianManager::parryTest))), "debug"));
		dispatcher.register(Tree.under(Commands.literal("farm").executes(ctx -> reply(ctx.getSource(), String.format(
				"A kill here would keep %.0f%% of its Blood Fragment chance.",
				100 * net.thesmallthings.hellcraft.blood.FarmDecay.peek(ctx.getSource().getPlayerOrException())))), "debug"));
		dispatcher.register(Tree.under(Commands.literal("cyclops").then(Commands.argument("attack", StringArgument.word())
				.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(new String[]{"smash", "boulder", "quake"}, builder)))
				.executes(ctx -> reply(ctx.getSource(), net.thesmallthings.hellcraft.entity.boss.CyclopsEntity.attackNear(
						ctx.getSource().getLevel(), ctx.getSource().getPosition(), StringArgument.getString(ctx, "attack"))))), "debug"));
	}

	private static int showHearts(CommandSourceStack source, ServerPlayer player) {
		source.sendSuccess(() -> Hearts.describe(player.getGameProfile().name(), Hearts.soul(player)), false);
		return Hearts.soul(player).hearts;
	}

	private static int withdraw(ServerPlayer player, int amount) {
		HellState.Soul soul = Hearts.soul(player);
		if (soul.hearts - amount < 1) {
			player.sendSystemMessage(Component.literal("You can't withdraw your last heart. You have " + soul.hearts + " ❤.").withStyle(ChatFormatting.RED));
			return 0;
		}
		Hearts.add(player, -amount);
		BloodItems.give(player, BloodItems.heart(amount));
		player.sendSystemMessage(Component.literal("Withdrew " + amount + " heart" + (amount == 1 ? "" : "s") + " as Blood Heart items.")
				.withStyle(ChatFormatting.DARK_RED));
		return amount;
	}

	private static int buildShrines(CommandSourceStack source, @Nullable String circle) {
		List<String> built = Shrines.buildAll(source.getServer(), circle);
		source.sendSuccess(() -> Component.literal("Built " + built.size() + " Virgil's Rest(s)" + (built.isEmpty() ? "" : ": " + String.join("; ", built))), true);
		return built.size();
	}

	private static int circle(ServerPlayer player) {
		if (!HellWorldgen.isInferno(player.level())) {
			player.sendSystemMessage(Component.literal("You're not in any of the nine circles.").withStyle(ChatFormatting.GRAY));
			return 0;
		}
		Circle circle = InfernoGeometry.circleAt(player.getX(), player.getZ());
		player.sendSystemMessage(Component.literal(circle.title()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
		player.sendSystemMessage(Component.literal(InfernoGeometry.regionName(player.getX(), player.getZ())).withStyle(ChatFormatting.RED));
		player.sendSystemMessage(Component.literal("\"" + circle.quote() + "\"").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		int dist = (int) Math.sqrt(player.getX() * player.getX() + player.getZ() * player.getZ());
		player.sendSystemMessage(Component.literal(dist + " blocks from the centre (Lucifer's pit).").withStyle(ChatFormatting.DARK_GRAY));
		Component rest = Shrines.nearestLine(player);
		if (rest != null) {
			player.sendSystemMessage(rest);
		}
		return circle.depth();
	}

	/** /hellcraft arena: to the edge of a boss's arena (Arenas). */
	private static int arena(CommandSourceStack source, java.util.Collection<ServerPlayer> players, String boss, int lair) {
		if (!Arenas.ids().contains(boss)) {
			source.sendFailure(Component.literal("Unknown boss \"" + boss + "\". Try: " + String.join(", ", Arenas.ids())));
			return 0;
		}
		for (ServerPlayer p : players) {
			String out = Arenas.send(p, boss, lair);
			source.sendSuccess(() -> Component.literal(out), true);
		}
		return players.size();
	}

	/** /hellcraft give @s kit: a testing kit for each player (Loadout). */
	private static int loadout(CommandSourceStack source, java.util.Collection<ServerPlayer> players, Loadout.Kit kit) {
		for (ServerPlayer p : players) {
			int stacks = Loadout.give(p, kit);
			p.sendSystemMessage(Component.literal("You were given the " + kit.id() + " kit: " + kit.title + " (" + stacks
					+ " stacks; armour put on where the slot was empty).").withStyle(ChatFormatting.GOLD));
			if (kit.journey()) {
				p.sendSystemMessage(Component.literal("It's about what you'd have by then, for testing the bosses fairly: your hearts are now "
						+ Hearts.soul(p).hearts + " too (bosses hit harder the more hearts you have).").withStyle(ChatFormatting.GRAY));
			}
		}
		String who = players.size() == 1 ? players.iterator().next().getGameProfile().name() : players.size() + " players";
		return reply(source, "Gave the " + kit.id() + " kit to " + who + ".");
	}

	private static int revive(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		String name = StringArgument.getString(ctx, "name");
		HellState state = HellState.get(source.getServer());
		Map.Entry<UUID, HellState.Soul> target = state.findByName(name);
		if (target == null || !target.getValue().ghost) {
			source.sendFailure(Component.literal(name + " is not a ghost."));
			return 0;
		}
		HellState.GlobalSpot at = target.getValue().deathSpot != null ? target.getValue().deathSpot
				: new HellState.GlobalSpot(source.getLevel().dimension(), source.getServer().overworld().getRespawnData().pos());
		Ghosts.revive(source.getServer(), target.getKey(), at);
		source.sendSuccess(() -> Component.literal("Revived " + target.getValue().name + "."), true);
		return 1;
	}

	private static List<String> ghostNames(MinecraftServer server) {
		List<String> names = new ArrayList<>();
		for (HellState.Soul soul : HellState.get(server).souls().values()) {
			if (soul.ghost) {
				names.add(soul.name);
			}
		}
		return names;
	}

	private static int reviveHelp(CommandSourceStack source) {
		Ghosts.howToRevive(source.getServer()).forEach(source::sendSystemMessage);
		List<String> ghosts = ghostNames(source.getServer());
		source.sendSystemMessage(ghosts.isEmpty()
				? Component.literal("No one is a ghost right now.").withStyle(ChatFormatting.GRAY)
				: Component.literal("Ghosts: " + String.join(", ", ghosts)).withStyle(ChatFormatting.RED));
		return 1;
	}

	private static int reviveAtAltar(ServerPlayer player, String name) {
		Map.Entry<UUID, HellState.Soul> target = HellState.get(player.level().getServer()).findByName(name);
		if (target == null || !target.getValue().ghost) {
			player.sendSystemMessage(Component.literal(name + " is not a ghost. /revive lists who is.").withStyle(ChatFormatting.RED));
			return 0;
		}
		BlockPos altar = BloodAltar.near(player, 5);
		if (altar == null) {
			player.sendSystemMessage(Component.literal("Stand next to a Blood Altar (a respawn anchor on 3x3 crying obsidian) first.")
					.withStyle(ChatFormatting.RED));
			HellState.GlobalSpot starter = HellState.get(player.level().getServer()).starterAltar;
			if (starter != null) {
				player.sendSystemMessage(Component.literal("There is one beside the Gate of Hell at " + starter.pos().getX() + " "
						+ starter.pos().getY() + " " + starter.pos().getZ() + ".").withStyle(ChatFormatting.GRAY));
			}
			return 0;
		}
		return BloodAltar.revive(player, player.level(), altar, target.getKey()) ? 1 : 0;
	}

	private static int listGhosts(CommandSourceStack source) {
		int n = 0;
		for (HellState.Soul soul : HellState.get(source.getServer()).souls().values()) {
			if (soul.ghost) {
				n++;
				String where = soul.deathSpot == null ? "?" : soul.deathSpot.pos().toShortString();
				source.sendSuccess(() -> Component.literal(" ☠ " + soul.name + " @ " + where).withStyle(ChatFormatting.GRAY), false);
			}
		}
		int count = n;
		source.sendSuccess(() -> Component.literal(count + " ghost(s) right now."), false);
		return n;
	}

	/** Brings the caller (if a player) to the edge of the pit and wakes Lucifer. */
	private static int summonLucifer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		CommandSourceStack source = ctx.getSource();
		if (source.getEntity() instanceof ServerPlayer) {
			teleportToSurface(source, 0, 18);
		}
		return reply(source, LuciferManager.start(source.getServer(), source.getEntity() == null));
	}

	/**
	 * The lair a summon wakes a guardian in: the nearest to whoever asked. Vulcan's lairs are in the Nether, so from
	 * anywhere else (the console, the overworld) he wakes in the Great Forge.
	 */
	private static int lairFor(CommandSourceStack source, Guardian g) {
		if (g.inNether()) {
			return source.getLevel().dimension() == net.minecraft.world.level.Level.NETHER
					? net.thesmallthings.hellcraft.world.ForgeGeometry.nearestVulcanForge(source.getPosition().x, source.getPosition().z) : 0;
		}
		return g.nearestLair(source.getPosition().x, source.getPosition().z);
	}

	private static int reply(CommandSourceStack source, String message) {
		source.sendSuccess(() -> Component.literal(message), true);
		return 1;
	}

	/** Test helper: jump to the surface of any zone of Hell. */
	private static int gotoZone(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		String id = StringArgument.getString(ctx, "zone");
		Zone zone = Arrays.stream(Zone.values()).filter(z -> z.id().equalsIgnoreCase(id)).findFirst().orElse(null);
		if (zone == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown zone \"" + id + "\". Try: "
					+ Arrays.stream(Zone.values()).map(Zone::id).collect(Collectors.joining(", "))));
			return 0;
		}
		// scan inward along a few headings and land in the middle of the first stretch of that zone
		for (int step = 0; step < 24; step++) {
			double theta = step * 0.26;
			double start = -1;
			for (double r = InfernoGeometry.BORDER_RADIUS - 50; r >= 0; r -= 2) {
				boolean inside = InfernoGeometry.zoneAt(Math.cos(theta) * r, Math.sin(theta) * r) == zone;
				if (inside && start < 0) {
					start = r;
				} else if (!inside && start >= 0) {
					double mid = (start + r) / 2.0;
					return teleportToSurface(ctx.getSource(), (int) Math.round(Math.cos(theta) * mid), (int) Math.round(Math.sin(theta) * mid));
				}
			}
			if (start >= 0) {
				return teleportToSurface(ctx.getSource(), (int) Math.round(Math.cos(theta) * start / 2), (int) Math.round(Math.sin(theta) * start / 2));
			}
		}
		ctx.getSource().sendFailure(Component.literal("Could not find " + zone.id()));
		return 0;
	}

	private static int guardian(CommandContext<CommandSourceStack> ctx, Function<Guardian, String> action) {
		Guardian g = Guardian.byId(StringArgument.getString(ctx, "name"));
		if (g == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown guardian. Try: minos, cerberus, plutus, minotaur, geryon"));
			return 0;
		}
		String result = action.apply(g);
		return reply(ctx.getSource(), result);
	}

	private static int toSpine(CommandSourceStack source, Spine.Way way) throws CommandSyntaxException {
		return teleportToSurface(source, way.x(Spine.START + 5, 0), way.z(Spine.START + 5, 0));
	}

	private static int teleportToSurface(CommandSourceStack source, int x, int z) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getServer().overworld();
		if (!HellWorldgen.isInferno(level)) {
			source.sendFailure(Component.literal("This world was not created as an Inferno world (World Type: Inferno)."));
			return 0;
		}
		level.getChunk(x >> 4, z >> 4);
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (level.getBlockState(new BlockPos(x, y - 1, z)).is(Blocks.LAVA)) {
			player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1200, 0));
		}
		player.teleportTo(level, x + 0.5, y, z + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		source.sendSuccess(() -> Component.literal("\u2192 " + InfernoGeometry.regionName(x, z) + " (" + x + ", " + y + ", " + z + ")")
				.withStyle(ChatFormatting.RED), false);
		return 1;
	}

	private static int where(CommandSourceStack source) {
		double x = source.getPosition().x;
		double z = source.getPosition().z;
		source.sendSuccess(() -> Component.literal(String.format("zone=%s circle=%s region=\"%s\" r=%.0f r_eff=%.0f baseY=%.1f fluid=%s@%d wall=%s",
				InfernoGeometry.zoneAt(x, z), InfernoGeometry.circleAt(x, z), InfernoGeometry.regionName(x, z),
				Math.sqrt(x * x + z * z), InfernoGeometry.effectiveRadius(x, z), InfernoGeometry.baseHeight(x, z),
				InfernoGeometry.fluidAt(x, z), InfernoGeometry.fluidLevel(x, z), InfernoGeometry.disWallAt(x, z))), false);
		return 1;
	}
}
