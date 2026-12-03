package net.thesmallthings.hellcraft;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.thesmallthings.hellcraft.block.HellBlocks;
import net.thesmallthings.hellcraft.blood.BloodArmour;
import net.thesmallthings.hellcraft.blood.BloodEvents;
import net.thesmallthings.hellcraft.blood.Bounty;
import net.thesmallthings.hellcraft.blood.Fairness;
import net.thesmallthings.hellcraft.blood.GhostPowers;
import net.thesmallthings.hellcraft.blood.HellItems;
import net.thesmallthings.hellcraft.blood.HellWeapons;
import net.thesmallthings.hellcraft.blood.Hellforge;
import net.thesmallthings.hellcraft.blood.LayerEnchants;
import net.thesmallthings.hellcraft.blood.Prestige;
import net.thesmallthings.hellcraft.blood.RecipeCheck;
import net.thesmallthings.hellcraft.blood.Relics;
import net.thesmallthings.hellcraft.blood.Scoreboards;
import net.thesmallthings.hellcraft.command.HellCommands;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.cutscene.CutsceneManager;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.hazard.Ambience;
import net.thesmallthings.hellcraft.hazard.BossModel;
import net.thesmallthings.hellcraft.hazard.CircleHazards;
import net.thesmallthings.hellcraft.hazard.Danger;
import net.thesmallthings.hellcraft.hazard.Frauds;
import net.thesmallthings.hellcraft.hazard.Hoarders;
import net.thesmallthings.hellcraft.hazard.LayerMonsters;
import net.thesmallthings.hellcraft.hazard.LayerRules;
import net.thesmallthings.hellcraft.hazard.LowerMonsters;
import net.thesmallthings.hellcraft.hazard.LowerRules;
import net.thesmallthings.hellcraft.hazard.MobEmpowerment;
import net.thesmallthings.hellcraft.hazard.Wingbeat;
import net.thesmallthings.hellcraft.hazard.guardian.GuardianManager;
import net.thesmallthings.hellcraft.hazard.lucifer.LuciferManager;
import net.thesmallthings.hellcraft.hazard.lucifer.LuciferRewards;
import net.thesmallthings.hellcraft.music.BossMusic;
import net.thesmallthings.hellcraft.net.Dialogue;
import net.thesmallthings.hellcraft.net.HudSync;
import net.thesmallthings.hellcraft.net.JoinCheck;
import net.thesmallthings.hellcraft.net.MapSync;
import net.thesmallthings.hellcraft.net.WindSync;
import net.thesmallthings.hellcraft.sound.HellSounds;
import net.thesmallthings.hellcraft.util.Journey;
import net.thesmallthings.hellcraft.util.Perf;
import net.thesmallthings.hellcraft.world.Ferries;
import net.thesmallthings.hellcraft.world.FoundAltars;
import net.thesmallthings.hellcraft.world.GreatForge;
import net.thesmallthings.hellcraft.world.HallOfTheDamned;
import net.thesmallthings.hellcraft.world.Heaven;
import net.thesmallthings.hellcraft.world.HellWorldgen;
import net.thesmallthings.hellcraft.world.Landmarks;
import net.thesmallthings.hellcraft.world.Paradiso;
import net.thesmallthings.hellcraft.world.Purgatory;
import net.thesmallthings.hellcraft.world.RestNames;
import net.thesmallthings.hellcraft.world.Shades;
import net.thesmallthings.hellcraft.world.Shrines;
import net.thesmallthings.hellcraft.world.Spine;
import net.thesmallthings.hellcraft.world.Villages;
import net.thesmallthings.hellcraft.world.WhiteRoom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hellcraft: the overworld becomes Dante's Inferno, and blood is fuel. Players need the mod too (see JoinCheck);
 * its client side is HellcraftClient.
 */
public class HellcraftMod implements ModInitializer {
	public static final String MOD_ID = "hellcraft";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	/** This build's version, for example "3.0.0+26.3". Players must have exactly the server's. */
	public static final String VERSION = FabricLoader.getInstance().getModContainer(MOD_ID)
			.map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("unknown");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		HellConfig.load();
		JoinCheck.register();
		HellSounds.register();
		HellBlocks.register();
		HellItems.register();
		HellEntities.register();
		net.thesmallthings.hellcraft.entity.boss.CyclopsEntity.register();
		HellWorldgen.register();
		BloodEvents.register();
		Fairness.register();
		HellWeapons.register();
		net.thesmallthings.hellcraft.hazard.RankBonus.register();
		Hellforge.register();
		Relics.register();
		Heaven.register();
		Paradiso.register();
		BloodArmour.register();
		LayerEnchants.register();
		net.thesmallthings.hellcraft.combat.Combat.register();
		Wingbeat.register();
		CircleHazards.register();
		LuciferManager.register();
		GuardianManager.register();
		BossModel.register();
		LuciferRewards.register();
		HudSync.register();
		Dialogue.register();
		MapSync.register();
		WindSync.register();
		RestNames.register();
		FoundAltars.register();
		net.thesmallthings.hellcraft.world.RuinedAltars.register();
		Danger.register();
		CutsceneManager.register();
		net.thesmallthings.hellcraft.command.Bots.register();
		net.thesmallthings.hellcraft.blood.Sins.register();
		net.thesmallthings.hellcraft.hazard.Champions.register();

		ServerLifecycleEvents.SERVER_STARTED.register(Landmarks::buildOnce);
		ServerLifecycleEvents.SERVER_STARTED.register(HallOfTheDamned::buildOnce);
		ServerLifecycleEvents.SERVER_STARTED.register(Spine::buildOnce);
		ServerLifecycleEvents.SERVER_STARTED.register(Purgatory::buildOnce);
		ServerLifecycleEvents.SERVER_STARTED.register(Heaven::buildAscent);
		ServerLifecycleEvents.SERVER_STARTED.register(Prestige::setUp);
		ServerLifecycleEvents.SERVER_STARTED.register(Scoreboards::setUp);
		ServerLifecycleEvents.SERVER_STARTED.register(Journey::check);
		ServerLifecycleEvents.SERVER_STARTED.register(RecipeCheck::run);
		ServerLifecycleEvents.SERVER_STARTED.register(Villages::setUp);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> BossMusic.log());
		ServerEntityEvents.ENTITY_LOAD.register(MobEmpowerment::onLoad);
		ServerEntityEvents.ENTITY_LOAD.register(Spine::onLoad);
		ServerEntityEvents.ENTITY_LOAD.register(Shrines::onLoad);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Perf.beginTick();
			Perf.time("CircleHazards", CircleHazards::tick, server);
			Perf.time("LayerRules", LayerRules::tick, server);
			Perf.time("LowerRules", LowerRules::tick, server);
			Perf.time("LowerMonsters", LowerMonsters::tick, server);
			Perf.time("Frauds", Frauds::tick, server);
			Perf.time("Hoarders", Hoarders::tick, server);
			Perf.time("LayerMonsters", LayerMonsters::tick, server);
			Perf.time("Torments", net.thesmallthings.hellcraft.hazard.Torments::tick, server);
			Perf.time("Onlookers", net.thesmallthings.hellcraft.hazard.Onlookers::tick, server);
			Perf.time("KeysOfPeter", net.thesmallthings.hellcraft.blood.KeysOfPeter::tick, server);
			Perf.time("Labyrinth", net.thesmallthings.hellcraft.world.Labyrinth::tick, server);
			Perf.time("Gatehouses", net.thesmallthings.hellcraft.world.Gatehouses::tick, server);
			Perf.time("WallRooms", net.thesmallthings.hellcraft.world.WallRooms::tick, server);
			Perf.time("Lessons", net.thesmallthings.hellcraft.blood.Lessons::tick, server);
			Perf.time("Shades", Shades::tick, server);
			Perf.time("Ferries", Ferries::tick, server);
			Perf.time("Wingbeat", Wingbeat::tick, server);
			Perf.time("LuciferManager", LuciferManager::tick, server);
			Perf.time("GuardianManager", GuardianManager::tick, server);
			Perf.time("BossModel.tickFalling", BossModel::tickFalling, server);
			Perf.time("Spine", Spine::tick, server);
			Perf.time("Shrines", Shrines::tick, server);
			Perf.time("RuinedAltars", net.thesmallthings.hellcraft.world.RuinedAltars::tick, server);
			Perf.time("Villages", Villages::tick, server);
			Perf.time("Paradiso", Paradiso::tick, server);
			Perf.time("LairLifts", net.thesmallthings.hellcraft.hazard.guardian.LairLifts::tick, server);
			Perf.time("ParadisoTrials", net.thesmallthings.hellcraft.world.ParadisoTrials::tick, server);
			Perf.time("GreatForge", GreatForge::tick, server);
			Perf.time("ForgeOfDis", net.thesmallthings.hellcraft.world.ForgeOfDis::tick, server);
			Perf.time("ForgeOfDis.chainLifts", net.thesmallthings.hellcraft.world.ForgeOfDis::chainLifts, server);
			Perf.time("Relics", Relics::tick, server);
			Perf.time("Ambience", Ambience::tick, server);
			Perf.time("GhostPowers", GhostPowers::tick, server);
			Perf.time("Purgatory", Purgatory::tick, server);
			Perf.time("Prestige", Prestige::tick, server);
			Perf.time("HallOfTheDamned", HallOfTheDamned::tick, server);
			Perf.time("WhiteRoom", WhiteRoom::tick, server);
			Perf.time("Bounty", Bounty::tick, server);
			Perf.time("Contracts", net.thesmallthings.hellcraft.blood.Contracts::tick, server);
			Perf.time("Firsts", net.thesmallthings.hellcraft.blood.Firsts::tick, server);
			Perf.time("Mercy", net.thesmallthings.hellcraft.blood.Mercy::tick, server);
			Perf.time("Wards", net.thesmallthings.hellcraft.blood.Wards::tick, server);
			Perf.time("Duels", net.thesmallthings.hellcraft.blood.Duels::tick, server);
			Perf.time("MalebrancheHunt", net.thesmallthings.hellcraft.hazard.MalebrancheHunt::tick, server);
			Perf.time("Steeds", net.thesmallthings.hellcraft.blood.Steeds::tick, server);
			Perf.time("Bazaar", net.thesmallthings.hellcraft.blood.Bazaar::tick, server);
			Perf.time("FoundingRests", net.thesmallthings.hellcraft.blood.FoundingRests::tick, server);
			Perf.time("Sides", net.thesmallthings.hellcraft.blood.Sides::tick, server);
			Perf.time("MapLayers", net.thesmallthings.hellcraft.net.MapLayers::tick, server);
			Perf.time("Fairness", Fairness::tick, server);
			Perf.endTick();
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			CircleHazards.forget(handler.getPlayer());
			net.thesmallthings.hellcraft.blood.Lessons.forget(handler.getPlayer());
			Dialogue.forget(handler.getPlayer());
			Spine.forget(handler.getPlayer());
			Ambience.forget(handler.getPlayer());
			Purgatory.forget(handler.getPlayer());
			Paradiso.forget(handler.getPlayer());
			net.thesmallthings.hellcraft.hazard.guardian.LairLifts.forget(handler.getPlayer());
			net.thesmallthings.hellcraft.world.ParadisoTrials.forget(handler.getPlayer());
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> HellCommands.register(dispatcher));
		// the secret ways down and the Pilgrimage (each registers its own events, commands and payloads)
		net.thesmallthings.hellcraft.world.SecretWayLift.register();
		net.thesmallthings.hellcraft.blood.Pilgrimage.register();
		// waymarks on the Map of Hell
		net.thesmallthings.hellcraft.world.Waymarks.register();
		net.thesmallthings.hellcraft.net.News.register();
		net.thesmallthings.hellcraft.blood.Contracts.register();
		net.thesmallthings.hellcraft.blood.Firsts.register();
		net.thesmallthings.hellcraft.blood.Mercy.register();
		net.thesmallthings.hellcraft.blood.Wards.register();
		net.thesmallthings.hellcraft.blood.Duels.register();
		net.thesmallthings.hellcraft.hazard.MalebrancheHunt.register();
		net.thesmallthings.hellcraft.blood.Steeds.register();
		net.thesmallthings.hellcraft.blood.Bazaar.register();
		net.thesmallthings.hellcraft.blood.Companies.register();
		net.thesmallthings.hellcraft.blood.FoundingRests.register();
		net.thesmallthings.hellcraft.blood.Sides.register();
		net.thesmallthings.hellcraft.net.MapLayers.register();
		net.thesmallthings.hellcraft.world.Protection.register();
		net.thesmallthings.hellcraft.hazard.Onlookers.register();
		net.thesmallthings.hellcraft.blood.KeysOfPeter.register();
		net.thesmallthings.hellcraft.world.Labyrinth.register();
		net.thesmallthings.hellcraft.world.Gatehouses.register();
		net.thesmallthings.hellcraft.world.WallRooms.register();
		net.thesmallthings.hellcraft.blood.Lessons.register();
		net.thesmallthings.hellcraft.hazard.Glow.register();
		net.thesmallthings.hellcraft.world.PilgrimStone.register();
		// last: staff levels go on /hellcraft once every module has added its words
		net.thesmallthings.hellcraft.command.Staff.register();

		LOGGER.info("Hellcraft loaded. Lasciate ogne speranza, voi ch'intrate.");
	}
}
