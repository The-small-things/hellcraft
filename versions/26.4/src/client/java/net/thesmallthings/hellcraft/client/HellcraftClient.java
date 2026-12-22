package net.thesmallthings.hellcraft.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.phys.AABB;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.client.cutscene.CutscenePlayer;
import net.thesmallthings.hellcraft.client.danger.DangerMarks;
import net.thesmallthings.hellcraft.client.dialogue.DialogueHud;
import net.thesmallthings.hellcraft.client.layer.Colossus;
import net.thesmallthings.hellcraft.client.layer.GazeOverlay;
import net.thesmallthings.hellcraft.client.layer.HeatColumn;
import net.thesmallthings.hellcraft.client.layer.LayerFx;
import net.thesmallthings.hellcraft.client.layer.LightColumns;
import net.thesmallthings.hellcraft.client.layer.SoulFlocks;
import net.thesmallthings.hellcraft.client.layer.WingbeatFx;
import net.thesmallthings.hellcraft.client.nav.ClientNav;
import net.thesmallthings.hellcraft.client.nav.CompassHud;
import net.thesmallthings.hellcraft.client.nav.JournalScreen;
import net.thesmallthings.hellcraft.client.nav.LayerCard;
import net.thesmallthings.hellcraft.client.nav.MapTexture;
import net.thesmallthings.hellcraft.client.nav.NavKeys;
import net.thesmallthings.hellcraft.client.render.TestRigModel;
import net.thesmallthings.hellcraft.client.render.TestRigRenderer;
import net.thesmallthings.hellcraft.client.render.block.HoardCrackModel;
import net.thesmallthings.hellcraft.client.render.boss.AnimatedBossRenderer;
import net.thesmallthings.hellcraft.client.render.boss.CerberusModel;
import net.thesmallthings.hellcraft.client.render.boss.CerberusRenderer;
import net.thesmallthings.hellcraft.client.render.boss.CoinModel;
import net.thesmallthings.hellcraft.client.render.boss.CoinRenderer;
import net.thesmallthings.hellcraft.client.render.boss.FerryModel;
import net.thesmallthings.hellcraft.client.render.boss.FerryRenderer;
import net.thesmallthings.hellcraft.client.render.boss.MinosModel;
import net.thesmallthings.hellcraft.client.render.boss.MinosRenderer;
import net.thesmallthings.hellcraft.client.render.boss.PhlegyasModel;
import net.thesmallthings.hellcraft.client.render.boss.PhlegyasRenderer;
import net.thesmallthings.hellcraft.client.render.boss.PlutusModel;
import net.thesmallthings.hellcraft.client.render.boss.PlutusRenderer;
import net.thesmallthings.hellcraft.client.render.gen.AngelAnimations;
import net.thesmallthings.hellcraft.client.render.gen.AngelMesh;
import net.thesmallthings.hellcraft.client.render.gen.AntaeusAnimations;
import net.thesmallthings.hellcraft.client.render.gen.AntaeusMesh;
import net.thesmallthings.hellcraft.client.render.gen.CentaurAnimations;
import net.thesmallthings.hellcraft.client.render.gen.CentaurMesh;
import net.thesmallthings.hellcraft.client.render.gen.CerberusMesh;
import net.thesmallthings.hellcraft.client.render.gen.CoinMesh;
import net.thesmallthings.hellcraft.client.render.gen.CyclopsAnimations;
import net.thesmallthings.hellcraft.client.render.gen.CyclopsMesh;
import net.thesmallthings.hellcraft.client.render.gen.EmperorAnimations;
import net.thesmallthings.hellcraft.client.render.gen.EmperorMesh;
import net.thesmallthings.hellcraft.client.render.gen.FallenSeraphAnimations;
import net.thesmallthings.hellcraft.client.render.gen.FallenSeraphMesh;
import net.thesmallthings.hellcraft.client.render.gen.FarinataAnimations;
import net.thesmallthings.hellcraft.client.render.gen.FarinataMesh;
import net.thesmallthings.hellcraft.client.render.gen.FerryMesh;
import net.thesmallthings.hellcraft.client.render.gen.FuryAnimations;
import net.thesmallthings.hellcraft.client.render.gen.FuryMesh;
import net.thesmallthings.hellcraft.client.render.gen.GeryonAnimations;
import net.thesmallthings.hellcraft.client.render.gen.GeryonMesh;
import net.thesmallthings.hellcraft.client.render.gen.GluttonAnimations;
import net.thesmallthings.hellcraft.client.render.gen.GluttonMesh;
import net.thesmallthings.hellcraft.client.render.gen.HarpyAnimations;
import net.thesmallthings.hellcraft.client.render.gen.HarpyMesh;
import net.thesmallthings.hellcraft.client.render.gen.HereticAnimations;
import net.thesmallthings.hellcraft.client.render.gen.HereticMesh;
import net.thesmallthings.hellcraft.client.render.gen.HoarderMesh;
import net.thesmallthings.hellcraft.client.render.gen.LoversAnimations;
import net.thesmallthings.hellcraft.client.render.gen.LoversMesh;
import net.thesmallthings.hellcraft.client.render.gen.MalacodaAnimations;
import net.thesmallthings.hellcraft.client.render.gen.MalacodaMesh;
import net.thesmallthings.hellcraft.client.render.gen.MalebrancheAnimations;
import net.thesmallthings.hellcraft.client.render.gen.MalebrancheMesh;
import net.thesmallthings.hellcraft.client.render.gen.MedusaAnimations;
import net.thesmallthings.hellcraft.client.render.gen.MedusaMesh;
import net.thesmallthings.hellcraft.client.render.gen.MimicAnimations;
import net.thesmallthings.hellcraft.client.render.gen.MimicMesh;
import net.thesmallthings.hellcraft.client.render.gen.MinosMesh;
import net.thesmallthings.hellcraft.client.render.gen.MinotaurAnimations;
import net.thesmallthings.hellcraft.client.render.gen.MinotaurMesh;
import net.thesmallthings.hellcraft.client.render.gen.PhlegyasMesh;
import net.thesmallthings.hellcraft.client.render.gen.PlutusMesh;
import net.thesmallthings.hellcraft.client.render.gen.SeraphAnimations;
import net.thesmallthings.hellcraft.client.render.gen.SeraphMesh;
import net.thesmallthings.hellcraft.client.render.gen.ShadeMesh;
import net.thesmallthings.hellcraft.client.render.gen.ThiefAnimations;
import net.thesmallthings.hellcraft.client.render.gen.ThiefMesh;
import net.thesmallthings.hellcraft.client.render.gen.VulcanAnimations;
import net.thesmallthings.hellcraft.client.render.gen.VulcanMesh;
import net.thesmallthings.hellcraft.client.render.gen.WrathfulAnimations;
import net.thesmallthings.hellcraft.client.render.gen.WrathfulMesh;
import net.thesmallthings.hellcraft.client.render.monster.HoarderModel;
import net.thesmallthings.hellcraft.client.render.monster.HoarderRenderer;
import net.thesmallthings.hellcraft.client.render.monster.SoulMonsterModel;
import net.thesmallthings.hellcraft.client.render.monster.SoulMonsterRenderer;
import net.thesmallthings.hellcraft.client.render.npc.ShadeModel;
import net.thesmallthings.hellcraft.client.render.npc.ShadeRenderer;
import net.thesmallthings.hellcraft.entity.HellEntities;
import net.thesmallthings.hellcraft.entity.boss.AntaeusEntity;
import net.thesmallthings.hellcraft.entity.boss.CyclopsEntity;
import net.thesmallthings.hellcraft.entity.boss.EmperorEntity;
import net.thesmallthings.hellcraft.entity.boss.FallenSeraphEntity;
import net.thesmallthings.hellcraft.entity.boss.MedusaEntity;
import net.thesmallthings.hellcraft.entity.boss.gen.CyclopsAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.EmperorAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.FallenSeraphAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.FarinataAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.FuryAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.GeryonAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.MedusaAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.MinotaurAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.SeraphAnim;
import net.thesmallthings.hellcraft.entity.boss.gen.VulcanAnim;
import net.thesmallthings.hellcraft.net.CutscenePayload;
import net.thesmallthings.hellcraft.net.DangerPayload;
import net.thesmallthings.hellcraft.net.DialoguePayload;
import net.thesmallthings.hellcraft.net.HudPayload;
import net.thesmallthings.hellcraft.net.JournalPayload;
import net.thesmallthings.hellcraft.net.MapPayload;
import net.thesmallthings.hellcraft.net.OpenJournalPayload;
import net.thesmallthings.hellcraft.net.StylePayload;
import net.thesmallthings.hellcraft.net.VersionPayload;
import net.thesmallthings.hellcraft.net.WingbeatPayload;

/** Hellcraft's client side. */
public class HellcraftClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		HoardCrackModel.register();
		// the server asks which version we have while we join (JoinCheck)
		ClientConfigurationNetworking.registerGlobalReceiver(VersionPayload.TYPE,
				(payload, context) -> context.responseSender().sendPacket(new VersionPayload(HellcraftMod.VERSION)));
		ClientPlayNetworking.registerGlobalReceiver(HudPayload.TYPE, (payload, context) -> BloodHud.set(payload.bloodHearts(), payload.rank()));
		ClientPlayNetworking.registerGlobalReceiver(WingbeatPayload.TYPE, (payload, context) -> WingbeatFx.beat(payload.strength()));
		ClientPlayNetworking.registerGlobalReceiver(MapPayload.TYPE, (payload, context) -> {
			ClientNav.map(payload);
			if (payload.inferno()) {
				MapTexture.prepare();
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(JournalPayload.TYPE, (payload, context) -> ClientNav.journal(payload));
		ClientPlayNetworking.registerGlobalReceiver(net.thesmallthings.hellcraft.net.RestNamesPayload.TYPE, (payload, context) -> ClientNav.restNames(payload));
		ClientPlayNetworking.registerGlobalReceiver(net.thesmallthings.hellcraft.net.FoundAltarsPayload.TYPE, (payload, context) -> ClientNav.altars(payload));
		ClientPlayNetworking.registerGlobalReceiver(net.thesmallthings.hellcraft.net.MapLayersPayload.TYPE, (payload, context) -> ClientNav.layers(payload));
		ClientPlayNetworking.registerGlobalReceiver(net.thesmallthings.hellcraft.net.AltarScreenPayload.TYPE, (payload, context) -> net.thesmallthings.hellcraft.client.nav.AltarScreen.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(OpenJournalPayload.TYPE, (payload, context) -> context.client().gui.setScreen(new JournalScreen()));
		ClientPlayNetworking.registerGlobalReceiver(DangerPayload.TYPE, (payload, context) -> DangerMarks.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(StylePayload.TYPE, (payload, context) -> StylePanel.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(CutscenePayload.TYPE, (payload, context) -> CutscenePlayer.start(payload));
		ClientPlayNetworking.registerGlobalReceiver(DialoguePayload.TYPE, (payload, context) -> DialogueHud.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(net.thesmallthings.hellcraft.net.TrialPayload.TYPE,
				(payload, context) -> net.thesmallthings.hellcraft.client.layer.TrialLights.receive(payload));
		// the options this world was made with (roads or none, ...): the Map of Hell, the compass and the Journal follow them
		ClientPlayNetworking.registerGlobalReceiver(net.thesmallthings.hellcraft.net.WorldOptionsPayload.TYPE,
				(payload, context) -> net.thesmallthings.hellcraft.world.WorldOptions.use(payload.options()));
		// this world's wind streams in Lust (kept until the next world says otherwise: a single-player server may still be
		// generating chunks with them as it shuts down)
		ClientPlayNetworking.registerGlobalReceiver(net.thesmallthings.hellcraft.net.WindPayload.TYPE,
				(payload, context) -> net.thesmallthings.hellcraft.world.WindStreams.use(payload.seed(), payload.version(),
						payload.edited() ? net.thesmallthings.hellcraft.world.WindStreams.Plan.unflatten(payload.plans()) : null));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			DangerMarks.clear();
			net.thesmallthings.hellcraft.client.layer.MobHealthBars.clear();
			CutscenePlayer.reset();
			BloodHud.reset();
			ClientNav.reset();
			LayerCard.reset();
			DialogueHud.reset();
			GazeOverlay.reset();
			net.thesmallthings.hellcraft.client.layer.TrialLights.reset();
		});

		// finding the way: the circle cards, the compass, and the keys for the Map of Hell and the Journal
		// Hellcraft's settings screen (Mod Menu's config button, /hellcraft-client settings)
		net.thesmallthings.hellcraft.client.settings.HellcraftSettingsScreen.register();
		net.thesmallthings.hellcraft.client.sound.HellMute.register();
		NavKeys.register();
		DashKey.register();
		net.thesmallthings.hellcraft.client.combat.CombatClient.register();
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			LayerCard.tick(client);
			NavKeys.tick(client);
			DashKey.tick(client);
			DangerMarks.tick(client);
			CutscenePlayer.tick(client);
			LayerFx.tick(client);
			DialogueHud.tick(client);
			StylePanel.tick(client);
			GazeOverlay.tick(client);
			WingbeatFx.tick(client);
			net.thesmallthings.hellcraft.client.layer.TrialLights.tick(client);
			net.thesmallthings.hellcraft.client.layer.MobHealthBars.tick(client);
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, CompassHud.ID, FlashbackCompat.hud(new CompassHud()));
		// the secret ways found (Map of Hell, Journal) and the pilgrim's mark at the top left
		net.thesmallthings.hellcraft.client.nav.SecretMarks.register();
		net.thesmallthings.hellcraft.client.layer.Glow.register();
		net.thesmallthings.hellcraft.client.layer.Soundscape.register();
		net.thesmallthings.hellcraft.client.layer.CameraSway.register();
		net.thesmallthings.hellcraft.client.nav.ClientWaymarks.register();
		// the ground you've seen, for the Map of Hell
		net.thesmallthings.hellcraft.client.nav.MapTiles.register();
		PilgrimHud.register();
		// your style rank in a boss fight, on the right of the screen
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, StylePanel.ID, FlashbackCompat.hud(new StylePanel()));
		// what the souls of Hell say, in a box above the hotbar instead of the chat
		HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, DialogueHud.ID, FlashbackCompat.hud(new DialogueHud()));
		// Medusa's gaze greys the screen of whoever looks at her
		HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, GazeOverlay.ID, FlashbackCompat.hud(new GazeOverlay()));
		HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, WingbeatFx.ID, FlashbackCompat.hud(WingbeatFx.INSTANCE));
		// where every piece of the HUD goes, so none is drawn over another (hud/HudSlots, hud/HudLayout); the blood aura on the
		// hotbar, the Blood Oath meter and the minimap
		net.thesmallthings.hellcraft.client.hud.HudSlots.register();
		// the Journal's Help tab hears what the server answers its buttons
		net.thesmallthings.hellcraft.client.nav.JournalHelp.register();

		// the danger language's marks on the ground
		// on holidays, Hell's monsters wear something for the day
		net.thesmallthings.hellcraft.client.holiday.ClientHoliday.register();
		ModelLayerRegistry.registerModelLayer(net.thesmallthings.hellcraft.client.holiday.HolidayLayer.LAYER,
				net.thesmallthings.hellcraft.client.render.gen.HolidayMesh::createLayer);
		LevelRenderEvents.COLLECT_SUBMITS.register(DangerMarks::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(net.thesmallthings.hellcraft.client.combat.AfterImages::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(net.thesmallthings.hellcraft.client.combat.Trails::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(net.thesmallthings.hellcraft.client.combat.LockOn::render);
		// Lust's wind streams, and the flocks of souls in its sky
		LevelRenderEvents.COLLECT_SUBMITS.register(LayerFx::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(SoulFlocks::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(Colossus::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(HeatColumn::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(LightColumns::render);
		// the lights of Paradiso's trials, with a beam over each (and the compass points to the nearest)
		LevelRenderEvents.COLLECT_SUBMITS.register(net.thesmallthings.hellcraft.client.layer.TrialLights::render);
		// health bars over hurt mobs (or beside them: /hellcraft-client healthbars)
		LevelRenderEvents.COLLECT_SUBMITS.register(net.thesmallthings.hellcraft.client.layer.MobHealthBars::render);

		ModelLayerRegistry.registerModelLayer(TestRigModel.LAYER, TestRigModel::createLayer);
		renderer(HellEntities.TEST_RIG, TestRigRenderer::new);
		ModelLayerRegistry.registerModelLayer(MinosModel.LAYER, MinosMesh::createLayer);
		renderer(HellEntities.MINOS, MinosRenderer::new);
		ModelLayerRegistry.registerModelLayer(CerberusModel.LAYER, CerberusMesh::createLayer);
		renderer(HellEntities.CERBERUS, CerberusRenderer::new);
		ModelLayerRegistry.registerModelLayer(PlutusModel.LAYER, PlutusMesh::createLayer);
		renderer(HellEntities.PLUTUS, PlutusRenderer::new);
		ModelLayerRegistry.registerModelLayer(CoinModel.LAYER, CoinMesh::createLayer);
		renderer(HellEntities.ROLLING_COIN, CoinRenderer::new);
		ModelLayerRegistry.registerModelLayer(PhlegyasModel.LAYER, PhlegyasMesh::createLayer);
		renderer(HellEntities.PHLEGYAS, PhlegyasRenderer::new);
		ModelLayerRegistry.registerModelLayer(FerryModel.LAYER, FerryMesh::createLayer);
		renderer(HellEntities.FERRY, FerryRenderer::new);
		// the upper circles' monsters: the lovers of Lust (see-through), the gluttons, the wrathful
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("lovers"), LoversMesh::createLayer);
		renderer(HellEntities.LOVERS, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("lovers"),
				new SoulMonsterModel.Anims(LoversAnimations.IDLE, null, LoversAnimations.ATTACK, LoversAnimations.HURT, LoversAnimations.DEATH, null),
				"lovers", 0.0f, 175, 0.5f));
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("glutton"), GluttonMesh::createLayer);
		renderer(HellEntities.GLUTTON, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("glutton"),
				new SoulMonsterModel.Anims(GluttonAnimations.IDLE, GluttonAnimations.WALK, GluttonAnimations.ATTACK, GluttonAnimations.HURT,
						GluttonAnimations.DEATH, GluttonAnimations.EMERGE), "glutton", 0.8f, 255, 0.5f, "body", "head"));
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("wrathful"), WrathfulMesh::createLayer);
		renderer(HellEntities.WRATHFUL, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("wrathful"),
				new SoulMonsterModel.Anims(WrathfulAnimations.IDLE, WrathfulAnimations.WALK, WrathfulAnimations.ATTACK, WrathfulAnimations.HURT,
						WrathfulAnimations.DEATH, WrathfulAnimations.RAGE), "wrathful", 0.5f, 255, 0.5f, "body", "head"));
		// Lower Hell's: the heretics out of their tombs, the centaurs of the river of blood, the harpies of the Wood
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("heretic"), HereticMesh::createLayer);
		renderer(HellEntities.HERETIC, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("heretic"),
				new SoulMonsterModel.Anims(HereticAnimations.IDLE, HereticAnimations.WALK, HereticAnimations.ATTACK, HereticAnimations.HURT,
						HereticAnimations.DEATH, HereticAnimations.RISE), "heretic", 0.5f, 255, 0.5f, "body", "head"));
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("centaur"), CentaurMesh::createLayer);
		renderer(HellEntities.CENTAUR, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("centaur"),
				new SoulMonsterModel.Anims(CentaurAnimations.IDLE, CentaurAnimations.WALK, CentaurAnimations.ATTACK, CentaurAnimations.HURT,
						CentaurAnimations.DEATH, CentaurAnimations.LOOK), "centaur", 1.0f, 255, 0.5f, "horse", "torso", "head"));
		// Paradiso's angels: the host round the spheres and the Rose, and the Angelic Guard
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("angel"), AngelMesh::createLayer);
		renderer(HellEntities.ANGEL, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("angel"),
				new SoulMonsterModel.Anims(AngelAnimations.IDLE, AngelAnimations.FLY, AngelAnimations.ATTACK, AngelAnimations.HURT,
						AngelAnimations.DEATH, AngelAnimations.SING), "angel", 0.0f, 255, 0.5f, "root", "body", "chest", "head"));
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("harpy"), HarpyMesh::createLayer);
		renderer(HellEntities.HARPY, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("harpy"),
				new SoulMonsterModel.Anims(HarpyAnimations.IDLE, null, HarpyAnimations.ATTACK, HarpyAnimations.HURT, HarpyAnimations.DEATH,
						HarpyAnimations.SHRIEK), "harpy", 0.4f, 255, 0.5f, "body", "head"));
		// Malebolge's: mimics (no glow: nothing gives them away but their breathing) and thieves
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("mimic"), MimicMesh::createLayer);
		renderer(HellEntities.MIMIC, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("mimic"),
				new SoulMonsterModel.Anims(MimicAnimations.IDLE, MimicAnimations.WALK, MimicAnimations.ATTACK, MimicAnimations.HURT,
						MimicAnimations.DEATH, MimicAnimations.BREATHE), "mimic", 0.4f, 255, 0.5f));
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("thief"), ThiefMesh::createLayer);
		renderer(HellEntities.THIEF, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("thief"),
				new SoulMonsterModel.Anims(ThiefAnimations.IDLE, ThiefAnimations.WALK, ThiefAnimations.ATTACK, ThiefAnimations.HURT,
						ThiefAnimations.DEATH, ThiefAnimations.FLEE), "thief", 0.5f, 255, 0.5f, "body", "head"));
		// Lower Hell's guardians (AnimatedBoss: one renderer for all), Medusa, the tamed Geryon and Antaeus
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("fury"), FuryMesh::createLayer);
		renderer(HellEntities.FURY, context -> new AnimatedBossRenderer<>(context, "fury", FuryAnimations.all(), -1, 0.7f, 1.0f,
				0.5f, "body", "torso", "head").flinch(FuryAnim.HURT.ordinal()));
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("medusa"), MedusaMesh::createLayer);
		renderer(HellEntities.MEDUSA, context -> {
			AnimatedBossRenderer<MedusaEntity> r = new AnimatedBossRenderer<>(context, "medusa", MedusaAnimations.all(), -1, MedusaEntity.SCALE / 2, 0.0f,
					0.6f, "bust", "head");
			// her open eyes show only while she gazes
			r.getModel().onlyDuring(MedusaAnim.GAZE.ordinal(), "bust", "head", "eyes");
			r.flinch(MedusaAnim.HURT.ordinal());
			return r;
		});
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("farinata"), FarinataMesh::createLayer);
		renderer(HellEntities.FARINATA, context -> new AnimatedBossRenderer<>(context, "farinata", FarinataAnimations.all(), -1,
				0.9f, 1.0f, 0.6f, "body", "torso", "head").flinch(FarinataAnim.HURT.ordinal()));
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("cyclops"), CyclopsMesh::createLayer);
		renderer(HellEntities.CYCLOPS, context -> {
			AnimatedBossRenderer<CyclopsEntity> r = new AnimatedBossRenderer<>(context, "cyclops", CyclopsAnimations.all(), CyclopsAnim.WALK.ordinal(),
					0.65f, 1.6f, 0.5f, "hips", "torso", "head");
			// the boulder shows only while he throws it
			r.getModel().hideable("hips", "torso", "boulder");
			r.flinch(CyclopsAnim.HURT.ordinal());
			return r;
		});
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("vulcan"), VulcanMesh::createLayer);
		renderer(HellEntities.VULCAN, context -> new AnimatedBossRenderer<>(context, "vulcan", VulcanAnimations.all(),
				VulcanAnim.WALK.ordinal(), 0.8f, 2.2f, 0.5f, "hips", "torso", "head").flinch(VulcanAnim.HURT.ordinal()));
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("seraph"), SeraphMesh::createLayer);
		renderer(HellEntities.SERAPH, context -> new AnimatedBossRenderer<>(context, "seraph", SeraphAnimations.all(),
				SeraphAnim.WALK.ordinal(), 1.0f, 2.0f, 0.5f, "root", "body", "chest", "head").flinch(SeraphAnim.HURT.ordinal()));
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("minotaur"), MinotaurMesh::createLayer);
		renderer(HellEntities.MINOTAUR, context -> new AnimatedBossRenderer<>(context, "minotaur", MinotaurAnimations.all(),
				MinotaurAnim.WALK.ordinal(), 0.7f, 2.0f, 0.5f, "hips", "torso", "head").flinch(MinotaurAnim.HURT.ordinal()));
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("geryon"), GeryonMesh::createLayer);
		renderer(HellEntities.GERYON, context -> new AnimatedBossRenderer<>(context, "geryon", GeryonAnimations.all(), -1, 1.0f,
				2.0f, 0.4f, "root", "chest", "neck", "head").flinch(GeryonAnim.HURT.ordinal()));
		renderer(HellEntities.GERYON_CARRIER, context -> new AnimatedBossRenderer<>(context, "geryon", GeryonAnimations.all(), -1,
				1.0f, 2.0f, 0.0f).still());
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("antaeus"), AntaeusMesh::createLayer);
		renderer(HellEntities.ANTAEUS, context -> new AnimatedBossRenderer<AntaeusEntity>(context, "antaeus", AntaeusAnimations.all(), -1,
				AntaeusEntity.SCALE / 2, 0.0f, 0.0f) {
			// his arm reaches far past his feet: don't hide him when only his hand is in view
			@Override
			protected AABB getBoundingBoxForCulling(AntaeusEntity entity, float partialTicks) {
				return super.getBoundingBoxForCulling(entity, partialTicks).inflate(16);
			}
		}.still());
		// Lucifer: the Fallen Seraph, and the Emperor (his eyes shut while he sleeps; seen from far across the pit)
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("fallen_seraph"), FallenSeraphMesh::createLayer);
		renderer(HellEntities.FALLEN_SERAPH, context -> new AnimatedBossRenderer<>(context, "fallen_seraph",
				FallenSeraphAnimations.all(), -1, FallenSeraphEntity.SCALE / 2, 0.8f, 0.5f, "root", "body", "torso", "head").minLight(15).flinch(FallenSeraphAnim.HURT.ordinal()));
		ModelLayerRegistry.registerModelLayer(AnimatedBossRenderer.layer("emperor"), EmperorMesh::createLayer);
		renderer(HellEntities.EMPEROR, context -> {
			AnimatedBossRenderer<EmperorEntity> r = new AnimatedBossRenderer<>(context, "emperor", EmperorAnimations.all(), -1, EmperorEntity.SCALE / 2,
					0.0f, 0.0f) {
				@Override
				protected AABB getBoundingBoxForCulling(EmperorEntity entity, float partialTicks) {
					return super.getBoundingBoxForCulling(entity, partialTicks).inflate(40, 50, 40);
				}
			};
			r.getModel().hideable("root", "upper", "neck", "head", "eyes");
			r.flinch(EmperorAnim.HURT.ordinal());
			return r.minLight(12).planted();
		});
		renderer(HellEntities.EMPEROR_WEAK_POINT, NoopRenderer::new);
		// a boss's hit boxes beyond its main one (BossPart): nothing to draw, the boss's model is there
		renderer(HellEntities.BOSS_PART, NoopRenderer::new);
		// the Malebranche (special: the jeer) and their captain Malacoda (attack: pointing the way; special: his laugh)
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("malebranche"), MalebrancheMesh::createLayer);
		renderer(HellEntities.MALEBRANCHE, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("malebranche"),
				new SoulMonsterModel.Anims(MalebrancheAnimations.IDLE, MalebrancheAnimations.WALK, MalebrancheAnimations.ATTACK,
						MalebrancheAnimations.HURT, MalebrancheAnimations.DEATH, MalebrancheAnimations.JEER), "malebranche", 0.6f, 255, 0.5f, "body", "head"));
		ModelLayerRegistry.registerModelLayer(SoulMonsterRenderer.layer("malacoda"), MalacodaMesh::createLayer);
		renderer(HellEntities.MALACODA, context -> new SoulMonsterRenderer<>(context, SoulMonsterRenderer.layer("malacoda"),
				new SoulMonsterModel.Anims(MalacodaAnimations.IDLE, MalacodaAnimations.WALK, MalacodaAnimations.POINT, MalacodaAnimations.HURT,
						MalacodaAnimations.DEATH, MalacodaAnimations.LAUGH), "malacoda", 0.6f, 255, 0.5f, "body", "head"));
		ModelLayerRegistry.registerModelLayer(HoarderModel.LAYER, HoarderMesh::createLayer);
		renderer(HellEntities.HOARDER, HoarderRenderer::new);
		ModelLayerRegistry.registerModelLayer(ShadeModel.LAYER, ShadeMesh::createLayer);
		renderer(HellEntities.SHADE, ShadeRenderer::new);
		// the damned in their torments (Torments)
		ModelLayerRegistry.registerModelLayer(net.thesmallthings.hellcraft.client.render.npc.DamnedModel.LAYER,
				net.thesmallthings.hellcraft.client.render.gen.DamnedMesh::createLayer);
		renderer(HellEntities.DAMNED, net.thesmallthings.hellcraft.client.render.npc.DamnedRenderer::new);
	}

	/** 26.4: entity renderers go in the client registry under their entity type's id (Fabric's registry is gone). */
	private static <E extends net.minecraft.world.entity.Entity> void renderer(net.minecraft.world.entity.EntityType<? extends E> type,
			net.minecraft.client.renderer.entity.EntityRendererProvider<E> provider) {
		net.minecraft.resources.ResourceKey<net.minecraft.client.renderer.entity.EntityRendererProvider<?>> key = net.minecraft.resources.ResourceKey.create(
				net.minecraft.client.core.registries.ClientRegistries.ENTITY_RENDERER, net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type));
		net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, key, provider);
	}
}
