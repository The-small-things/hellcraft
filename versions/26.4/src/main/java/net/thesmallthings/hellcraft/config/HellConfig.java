package net.thesmallthings.hellcraft.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.thesmallthings.hellcraft.HellcraftMod;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Server config, stored as {@code config/hellcraft.json}. Missing keys fall back to these defaults. */
public class HellConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static HellConfig instance = new HellConfig();
	/** Bumped when default balance values change; see {@link #migrate()}. */
	private static final int CURRENT_VERSION = 9;

	/** Which defaults this file was written with (0: before versioning). Don't edit. */
	public int configVersion;

	// --- Lifesteal
	/** Hearts a brand-new player starts with. */
	public int startHearts = 10;
	/** Most hearts anyone can hold. */
	public int maxHearts = 20;
	/** The absolute ceiling: no Lucifer's Bane or burned P can raise anyone's heart capacity past it. */
	public int heartCeiling = 40;
	/** Dying to monsters, lava, falls or the circles costs a heart too (off: only players take hearts). */
	public boolean pveDeathsCostHearts = false;
	/** With pveDeathsCostHearts: the heart lost to a monster or the world drops where you fell. */
	public boolean naturalDeathDropsHeart = true;
	/** Blood Hearts it costs to bind your respawn to a Blood Altar. */
	public int bindCostHearts = 0;
	/** Blood Hearts consumed at an altar to bring a ghost back. */
	public int reviveCostHearts = 4;
	/** A ghost's mercy: this many players each give one of their own hearts at a Blood Altar to raise a ghost (/mercy; 0 = off). */
	public int mercyGivers = 3;
	/** Hearts a revived player comes back with. */
	public int reviveHearts = 3;
	/** Blood Fragments that clot into one Blood Heart. */
	public int fragmentsPerHeart = 8;
	/** Chance a hostile mob killed by a player drops a fragment in the outermost circles... */
	public double fragmentChanceBase = 0.05;
	/** ...plus this much per circle of depth (Cocytus is depth 9). */
	public double fragmentChancePerDepth = 0.015;
	/** Farming blood thins it (blood/FarmDecay): fragment chances fall as one player's recent kills pile up. */
	public boolean farmDecay = true;
	/** Recent kills anywhere that halve a player's fragment chance (a third at twice this, and so on). */
	public double farmKillsToHalve = 30;
	/** Recent kills in one spot (a 24-block square) that halve it again: a mob farm kills in one place. */
	public double farmSpotKillsToHalve = 6;
	/** Minutes for a kill to be forgotten by two-thirds (the counts ebb away smoothly). */
	public double farmMemoryMinutes = 15;
	/** Chance kept for a mob that died to the world (a fall, lava, drowning) with only a player's credit. */
	public double farmIndirectShare = 0.25;

	// --- Hell is full
	/** Multiplier on the hostile mob cap. */
	public double monsterCapMultiplier = 1.0;
	/** Eliminated players rise as named undead wearing their gear. */
	public boolean revenants = true;
	/** Ghosts may not wander further than this from where they died. */
	public int ghostTetherRadius = 48;

	// --- Altars & hazards
	public int wardMinutes = 30;
	public boolean circleHazards = true;
	public boolean circleTitles = true;
	/** Gluttony: seconds of standing still on soft ground before the mud takes hold (it holds at twice this, chokes at three times). */
	public int mudSeconds = 2;
	/** Greed: carry this much treasure (in gold ingots; a block is 9) and a hoarder comes for it. */
	public int hoarderGold = 8;
	/** Greed: each this much more draws one more hoarder, up to hoardersMax. */
	public int hoarderGoldPerExtra = 24;
	public int hoardersMax = 6;
	/** Each upper circle's own monster comes out near souls passing through: lovers in Lust, gluttons, the wrathful. */
	public boolean layerMonsters = true;
	/** The damned suffer each circle's punishment near the souls passing through, and scream now and then (Torments). */
	public boolean damnedSouls = true;
	/** Now and then a shade stands far off and stares at a player, then fades as they come near (Onlookers). */
	public boolean onlookers = true;
	/** About how many minutes pass, for each player, between one onlooker and the next. */
	public int onlookerMinutes = 5;
	/** At most this many onlookers stand at once on the whole server (each seen only by the player it watches). */
	public int onlookersMax = 12;
	/** Paradiso mends itself: a sphere nobody has been in for paradisoRestoreMinutes is put back as it was made (ParadisoRestore). */
	public boolean paradisoRestore = true;
	/** How long a sphere of Paradiso must be empty before what was built, broken or left there is put back (minutes). */
	public int paradisoRestoreMinutes = 10;
	/** How many changed chunks are put back each tick while a sphere is mended (each is a quick look unless it changed). */
	public int paradisoRestoreChunksPerTick = 2;
	/** On holidays (Christmas, Halloween, New Year...) Hell's monsters wear something for the day: a Santa hat, a witch's hat. Looks only. */
	public boolean holidayAccessories = true;
	/** The guardians, Lucifer and the other bosses dress up for holidays too. */
	public boolean holidayBosses = true;
	/** The Keys of Peter: one set on the server, given by the angel at Purgatory's gate (KeysOfPeter). */
	public boolean keysOfPeter = true;
	/** How long the keys' holder may stay offline before the keys go back to the angel (hours). */
	public int keysReturnHours = 72;
	/** First steps: Virgil teaches new souls the mod a little at a time as they play (Lessons). */
	public boolean lessons = true;
	/** The least time between two of Virgil's lessons, in seconds. */
	public int lessonSeconds = 120;
	/** The least time between any two tips (Virgil's lessons and the one-time hints), in seconds. Tips never come mid-fight. */
	public int tipSeconds = 30;
	/** Wrath: how long the sullen drag a swimmer down, in ticks. */
	public int sullenGripTicks = 40;
	/** Extra max health per circle of depth for hostile mobs (0.03 = +3% per circle). */
	public double mobHealthPerDepth = 0.03;

	// --- Lucifer
	public boolean lucifer = true;
	/** Minutes before Lucifer can be fought again after he is defeated. */
	public int luciferCooldownMinutes = 120;
	/** Minutes before he returns after everyone in the arena died or fled. */
	public int luciferRetryMinutes = 5;
	/** Health of his first form (the fallen seraph), for one fighter (more fighters: luciferPartyHealth). */
	public double luciferAvatarHealth = 700;
	/** Health of his true, three-faced form, for one fighter. */
	public double luciferHealth = 900;
	/** Lucifer's health grows with the fighters in the pit, as a guardian's does (half again each for the second to fourth...). Off: the same for any party. */
	public boolean luciferPartyHealth = true;
	/** The share of a blow Lucifer, Vulcan and the Seraph take from anything but a Hell weapon (Bloodletter, Reaper, Tithe Axe). 1.0 = no difference. */
	public double luciferMortalWeapons = 0.5;
	/** How much more of Lucifer's blows gets through armour with no toughness (iron and weaker): 0.4 = up to 40% more. 0 = off. */
	public double luciferArmourPierce = 0.4;
	/** Lucifer spits out Judas, Brutus and Cassius at two thirds and one third of his true form's health; he can't be hurt until they fall. */
	public boolean luciferTraitorWards = true;
	/** Extra heart capacity granted by each Lucifer's Bane consumed (they stack). */
	public int luciferMaxHeartBonus = 2;
	/** Per returning champion in the fight: extra boss health (0.35 = +35%). */
	public double luciferVeteranHealthBonus = 0.35;
	/** Per returning champion in the fight: extra attack damage (0.2 = +20%). */
	public double luciferVeteranDamageBonus = 0.2;
	/** Most returning champions that can stack difficulty. */
	public int luciferMaxVeteranTiers = 4;

	// --- Looks
	/** Show Lucifer as his own model (the invisible boss carries it). Off: the old vanilla look. */
	public boolean luciferModels = true;
	/** Degrees added to the model's facing, if it ever looks the wrong way in-game. */
	public float luciferModelYawOffset = 0.0f;
	/** Everyone's hearts next to their name in the player list. */
	public boolean tabListHearts = true;
	/** The "Hall of the Damned" sidebar: everyone who has cast down Lucifer, and how often. */
	public boolean sidebarHall = true;
	/** Per-circle ambient sounds and particles around players. */
	public boolean circleAmbience = true;
	/** The circle guardians (Minos, Cerberus, Plutus, the Minotaur, Geryon) wake when someone enters their lair. */
	public boolean guardians = true;
	/** How long a slain guardian sleeps before it can be fought again. */
	public int guardianRespawnMinutes = 30;
	/** Scales every guardian's health (each extra player in the lair adds half again). */
	public double guardianHealthMultiplier = 1.0;
	/** Guardians wake Unbound (more health, faster and harder blows, better spoils) for souls who have beaten Lucifer. */
	public boolean unboundGuardians = true;
	/** Blood Hearts a guardian gives each player who slays it for the first time (plus 3-6 Blood Fragments and a Soul Anchor). */
	public int guardianHearts = 2;
	/** Blood Hearts for slaying a guardian again, once its spoils have returned for you. */
	public int guardianRepeatHearts = 1;
	/** Minutes before a guardian you have slain gives you spoils again (in between it only bleeds a few fragments). */
	public int guardianSpoilsCooldownMinutes = 180;
	/**
	 * Seraph Wings: the Seraph gives one pair each time it falls, to the fighter with the best style rank, and only for
	 * this rank or better (D, C, B, A, S, SS, SSS, HELLISH). Each soul gets them once.
	 */
	public String seraphWingsRank = "S";
	/** Whether the Seraph Wings' rush of wind works while its wearer is in combat with another player. */
	public boolean seraphWingsRushInCombat = false;
	/**
	 * A guardian of a circle with its own enchantment (Minos, Plutus, Phlegyas, Farinata, the Minotaur) gives each
	 * fighter ranked B or better that circle's enchanted book, every victory.
	 */
	public boolean guardianCircleBooks = true;
	/** Minutes before the Wither, the Warden or the Ender Dragon gives the same player Blood Hearts again. */
	public int bossSpoilsCooldownMinutes = 180;
	/** Minutes before a victory over Lucifer earns the same player spoils again (the first victory always does). */
	public int luciferSpoilsCooldownMinutes = 360;
	/**
	 * How much harder the bosses (guardians and Lucifer) hit players with more hearts: 1.0 means a hit takes the
	 * same share of your health at 40 hearts as at 10 (4x the damage), 0.5 (the default) 2.5x, 0 turns it off.
	 */
	public double bossHeartScaling = 0.5;
	/** Wrath: every blow a boss lands makes its next ones harder (bossWrathPerHit a stack, up to bossWrathMax); a parry or broken posture calms it. */
	public boolean bossWrath = true;
	public double bossWrathPerHit = 0.05;
	public int bossWrathMax = 6;
	/** Left alone a while, a boss heals, but only back to the top of the tenth of its health bar it is in. */
	public boolean bossNotches = true;
	/** The most damage one blow can do to a boss (no skipping a fight with one mace drop). 0 = no cap. */
	public double bossHitCap = 30.0;
	/**
	 * Below a third of their health the guardians make a last stand (act III of their fight): faster, and each changes the
	 * rules of its fight its own way (docs/BOSS_DESIGN.md).
	 */
	public boolean bossLastStand = true;
	/**
	 * The guardians' finishing blow: the first fatal blow leaves a guardian kneeling on its last sliver of health for a few
	 * seconds, and any fighter's blow then finishes it (a style feat). Nobody strikes, and it rises with a little health back.
	 */
	public boolean bossFinishingBlow = true;
	/**
	 * How fast the guardians fight, 0.2 to 1.0 (1.0: as made). Lower gives more time to read each blow: every
	 * wind-up, warning, parry window and pause between attacks lasts 1/bossTempo as long, and their animations slow to
	 * match. Their walking speed doesn't change.
	 */
	public double bossTempo = 0.7;
	/**
	 * How chatty bosses are mid-fight: at most one of a boss's passing remarks (the lines that come with a blow) every this
	 * many seconds. Its entrance, its turns (half health, last stand), its fall and the lines a mechanic needs always come.
	 * 0: only those.
	 */
	public int bossChatterSeconds = 30;
	// --- Style ranks (hazard/StyleMeter, hazard/RankBonus): what a high rank is worth while you hold it in a boss fight
	/** From S up, every style rank makes the fighter a little faster, quicker to swing and longer in reach. Off: ranks only score. */
	public boolean styleRankBonuses = true;
	/** Walking speed added per rank from S (S is one rank, SS two, SSS three, HELLISH four): 0.03 = +3% each. */
	public double styleSpeedPerRank = 0.03;
	/** Attack speed added per rank from S (Hellcraft's swings play this much faster): 0.04 = +4% each. */
	public double styleAttackSpeedPerRank = 0.04;
	/** Reach added per rank from S, in blocks. */
	public double styleReachPerRank = 0.15;
	// --- Combat (docs/COMBAT.md)
	/**
	 * Hellcraft's combat: a stamina bar, a dodge roll (the Dash key), guarding and parrying (hold right-click), and weapons
	 * that swing in combos. Only with a hell weapon in hand (see combatVanillaWeapons); with anything else, vanilla combat
	 * (shields still block) and only Sidestep leggings dash. Off: vanilla combat for every weapon.
	 */
	public boolean combatOverhaul = true;
	/**
	 * Hellcraft's combat for vanilla swords, axes and the mace too (their own combos, heavy blows, guards and the roll).
	 * Off (the default since 2026-12-19, the owner's wish): only the hell weapons (the Bloodletter, the Reaper of Minos,
	 * the Tithe Axe) swing in combos, guard, parry and roll; everything else, and bare hands, fight as in vanilla.
	 */
	public boolean combatVanillaWeapons = false;
	/** The most stamina a player holds. */
	public int staminaMax = 100;
	/** Stamina that comes back each tick, once it starts to. */
	public double staminaRegen = 1.6;
	/** Ticks after spending stamina before it starts to come back. */
	public int staminaRegenDelay = 16;
	/** Stamina a dodge roll costs (Sidestep leggings: a fifth less per level). */
	public int dodgeCost = 26;
	/** Ticks between dodge rolls. */
	public int dodgeCooldownTicks = 16;
	/** How far a dodge roll carries you, in blocks (Sidestep: half a block more per level). */
	public double dodgeDistance = 3.4;
	/** Ticks of a dodge roll during which blows pass through you (Sidestep: two more per level). */
	public int dodgeInvulnerableTicks = 8;
	/** The share of a blow a guarding sword turns aside (an axe or mace 0.5, a hell weapon 0.7; a shield stays 1.0). */
	public double guardBlock = 0.6;
	/** Stamina a guarded blow costs, per point of damage it would have done. */
	public double guardStaminaPerDamage = 4.0;
	/** A guard raised within this many ticks before a blow is a parry: nothing gets through and the attacker reels. */
	public int parryTicks = 6;
	/** The same against another player's blow: a tighter window, since players strike faster and less plainly. */
	public int parryTicksPlayers = 3;
	/**
	 * Ticks added to a hell weapon's parry window: against monsters and bosses (parryTicks), and against a player's blow
	 * (parryTicksPlayers) while that player fights with an ordinary weapon (not against another hell weapon).
	 */
	public int parryTicksHellBonus = 2;
	/**
	 * Ticks after a player's blow lands during which the one struck can't be hurt again (vanilla: 10, half a second, which
	 * swallowed the quicker blows of a combo). Applies to every blow a player strikes in melee; 10 is vanilla's.
	 */
	public int playerHitCooldownTicks = 4;
	/** Ticks a parried monster is staggered for. */
	public int parryStaggerTicks = 30;
	/** A parry strikes back: this share of your own attack damage (the weapon in hand)... */
	public double parryCounterShare = 1.0;
	/** ...plus this share of the blow you turned... */
	public double parryReflectShare = 0.5;
	/** ...never more than this (half of it against a player). 0 turns the counter off. */
	public double parryCounterMax = 30.0;
	/**
	 * Against a boss the counter also takes this share of the boss's own health (Minos 300: 6 more), so parrying a boss
	 * matters as much as its size; it lands harder still while the parry has opened the boss (gold sparks).
	 */
	public double parryBossHealthShare = 0.02;
	/** A counter on a boss is never more than this (bossHitCap still applies after the boss's own rules). */
	public double parryBossMax = 30.0;
	/** Ticks a broken guard leaves your weapon unusable for. */
	public int guardBreakTicks = 30;
	/** Stamina a charged heavy attack costs. */
	public int heavyCost = 22;

	/** The share of their damage Lucifer's forms and attacks do (1.0 = full). */
	public double luciferDamage = 1.0;
	/**
	 * How fast Lucifer's fight runs, as bossTempo does for the guardians (1.0 = full speed): his own, since the last
	 * fight should be the hardest (playtest: at the guardians' tempo he was slow and easy to read).
	 */
	public double luciferTempo = 1.0;
	/** Lucifer's wings beat all over Hell about this often, in minutes (0 = never). */
	public double wingbeatMinutes = 6.0;
	/** The share of their damage arrows and other projectiles do to a boss (1.0 = full damage). */
	public double bossProjectileDamage = 0.4;
	/** A guardian pulls in a player who shoots it from afar, or who stands high above it. */
	public boolean bossPullsArchers = true;
	/** No placing blocks in a guardian's lair while it is awake (no towers or walls). */
	public boolean bossNoBuilding = true;
	/** No fighting other players in the Dark Wood, on the Shore or in Limbo. */
	public boolean sanctuaryNoPvp = true;
	/** A new soul's first minutes of play during which other players can't take its hearts (0 = none). */
	public int newcomerGraceMinutes = 120;
	/** How long Cain's Mark lasts: the mark of whoever kills a soul with less than half their hearts. */
	public int cainMarkMinutes = 10;
	/** Blood Hearts paid to whoever kills a soul bearing Cain's Mark. */
	public int cainBountyHearts = 2;
	/** Killing a soul whose heart you took less than this many hours ago takes none (0 = no limit). */
	public double repeatKillHours = 2.0;
	/** Heavy hearts: a soul with more than this many hearts loses two when a death costs hearts (0 = off). */
	public int heavyHeartsAbove = 15;
	/** Diminishing returns: a killer with more than this many hearts gets half a heart in Blood Fragments, not a heart (0 = off). */
	public int slowGainAbove = 15;
	/** Giant-killer: killing a soul with at least this many times your hearts pays extra Blood Hearts (0 = off). */
	public double giantKillerRatio = 1.5;
	/** Blood Hearts paid for a giant kill. */
	public int giantKillerHearts = 1;
	/**
	 * Seconds a player stays in combat after hitting or being hit by another player. Logging out in combat counts as a
	 * death (to the one fighting them), and Blood Altars won't carry anyone in combat (0 = off).
	 */
	public int combatTagSeconds = 15;
	/** Landmark protection (world/Protection): Rests, the walls and gates, lairs, the Noble Castle and the Hall can't be broken or built on. */
	public boolean protectLandmarks = true;
	/**
	 * Players without the mod (guest/Guests): "off" turns them away, "bedrock" lets in Bedrock players (through Geyser and
	 * Floodgate), "all" any plain Java client too. They see vanilla stand-ins for Hellcraft's blocks, items and creatures.
	 */
	public String guests = "off";
	/**
	 * Who may use each /hellcraft command (command/Staff): "moderator" (op level 1), "gamemaster" (2), "admin" (3) or "owner" (4),
	 * by its first word, e.g. {"perf": "moderator", "sethearts": "owner"}. Commands not listed keep Hellcraft's own levels.
	 */
	public java.util.Map<String, String> commandLevels = new java.util.LinkedHashMap<>();
	/** The bounty: every so often the strongest soul online is marked, and whoever kills them is paid in blood. */
	public boolean bounty = true;
	/** Minutes between bounties. */
	public int bountyIntervalMinutes = 20;
	/** Only a soul holding at least this many hearts can carry a bounty. */
	public int bountyMinHearts = 15;
	/** Blood Hearts paid to whoever kills the marked soul (on top of the heart a kill always takes). */
	public int bountyRewardHearts = 3;
	/** Blood Wards (/ward): Blood Hearts each, they warn whoever set them when another soul comes near (0 = no wards). */
	public int wardCostHearts = 2;
	/** How long a Blood Ward lasts before it fades, in days (/ward set again where it stands renews it). */
	public int wardDays = 7;
	/** How far a Blood Ward feels a soul coming, in blocks. */
	public int wardRadius = 48;
	/** The Malebranche hunt: every so many minutes Malacoda's ten demons hunt the soul with the most hearts in Lower Hell. */
	public boolean malebrancheHunt = true;
	public int malebrancheHuntMinutes = 60;
	/** Souls online before a hunt is sent, and the hearts its quarry must hold at least. */
	public int malebrancheMinPlayers = 8;
	public int malebrancheMinHearts = 15;
	/** Blood Hearts the quarry wins by outlasting or slaying the demons. */
	public int malebrancheRewardHearts = 3;
	/** Guelphs and Ghibellines (/side): on, days between changes of side, and the influence a side needs to hold a circle. */
	public boolean sides = true;
	public int sideSwitchDays = 7;
	public int holdMinPoints = 10;
	/** Companies (/company): how many souls one can hold, and whether members can hurt each other. */
	public int companyMaxMembers = 12;
	public boolean companyFriendlyFire = false;
	/** Founding Rests (/company rest found): the offering in Blood Hearts, and how many Rests one company can keep. */
	public int foundingRestHearts = 8;
	public int companyRestsMax = 2;
	/** The Bazaar of Simony (/stall, /bazaar): player stalls in Malebolge's third ditch (or anywhere), and the share of every sale destroyed as a tithe. */
	public boolean bazaar = true;
	public boolean bazaarAnywhere = false;
	public int bazaarTithePercent = 10;
	/** The most souls in one Lucifer fight (the rest wait their turn outside the wall; 0 = no limit). */
	public int luciferPartyCap = 12;
	/** Seconds between Blood Vials (each heals about 5 hearts over 3 s). */
	public int bloodVialCooldownSeconds = 30;
	/** Nessus's fare (/steed): Blood Fragments to hire a skeleton steed at a Rest (-1 = no steeds), and how long it stays. */
	public int steedFragments = 3;
	public int steedMinutes = 20;
	/** The duel pits (/duel): two souls fight in a ring without losing hearts or items, for a rating. */
	public boolean duels = true;
	/** The contracts board (/contract): players put Blood Hearts on another's head. */
	public boolean contracts = true;
	/** How long a contract stands before its hearts go back to whoever posted it, in hours. */
	public int contractHours = 24;
	/** The most Blood Hearts one contract can pay. */
	public int contractMaxHearts = 10;
	/** The Hunter's Mark (/contract mark): Blood Fragments it costs, for this many seconds of a quarry's exact place. */
	public int huntersMarkFragments = 4;
	public int huntersMarkSeconds = 60;
	/**
	 * A Discord webhook's address (Server Settings, Integrations, Webhooks, New Webhook, Copy Webhook URL): the server's news
	 * (the Chronicle: guardians slain, Lucifer beaten, bounties, ghosts, records) is posted to that channel. Empty = off.
	 */
	public String discordWebhook = "";
	/** The name the news is posted under in Discord. */
	public String discordName = "Hellcraft";
	/** Blood Fragments (with a netherite ingot) the Hellforge takes to make a piece of blood gear infernal. */
	public int hellforgeCostFragments = 8;
	/** Blood Fragments the Hellforge takes to mend a hell weapon or piece of blood armour whole (sneak and right-click; infernal gear always). */
	public int hellforgeMendFragments = 4;
	/** Blood Altars can send you to any Virgil's Rest you have reached (and the Gate of Hell). */
	public boolean travel = true;
	/** Players with the mod get the Blood Altar's own screen (3.7); off, everyone gets the chest menus. */
	public boolean altarScreen = true;
	/** Minutes a Blood Fragment burns in a Vigil Brazier (3.7). */
	public int brazierMinutes = 20;
	/** No monster appears within this many blocks of a lit Vigil Brazier. */
	public int brazierRadius = 24;
	/** A Warding Censer keeps lesser monsters this many blocks from whoever holds it (0 = it does nothing). */
	public int censerRadius = 8;
	/** Monsters born with more health than this ignore a Warding Censer. */
	public int censerMaxHealth = 40;
	/** The most of one stack a thief of Malebolge takes. It never takes gear or anything else that doesn't stack. */
	public int thiefStealMax = 8;
	/** Seconds after a theft before any thief can rob the same soul again. */
	public int thiefGraceSeconds = 60;
	/** Thieves about one soul in Malebolge at most (0 = none prowl; a fake Rest's trap still brings its two). */
	public int thievesNear = 2;
	/** How far a Bell of Judgement shows the invisible, and how often it rings. */
	public int bellRadius = 32;
	public int bellCooldownSeconds = 30;
	/** Seconds between one player's trips. */
	public int travelCooldownSeconds = 120;
	/** The Seven P's: a soul whose veins are full can ascend at a Blood Altar for more heart capacity and a virtue. */
	public boolean prestige = true;
	/** Heart capacity each burned P adds (seven in all). */
	public int prestigeHeartBonus = 2;
	/** Hearts a soul is left with after ascending. */
	public int prestigeResetHearts = 10;
	/** The Blood Heart HUD: Hellcraft's own hearts in the health bar, rimmed in the colour of each player's rank. */
	public boolean heartHud = true;
	/** The Hall of the Damned: a monument of pillars, heads and glowing standings beside the spawn, naming the Inferno's best and most damned. */
	public boolean hallMonument = true;
	/** The secret ways down (SecretWays): walking into one carries you to the next circle. Off, they are only landmarks. */
	public boolean secretWays = true;
	/** The Pilgrimage: an optional run from the Gate of Hell to Purgatory without dying, started at the Pilgrims' Stone. */
	public boolean pilgrimage = true;
	/** A pilgrim who dies loses every heart and becomes a ghost (revived at a Blood Altar as usual). Off: the run just ends. */
	public boolean pilgrimageHardcore = false;
	/** Vanilla music discs Lucifer's fight plays when the mod ships no track for a phase (jukebox song ids). */
	public String fallbackMusicDuel = "minecraft:creator";
	public String fallbackMusicEnraged = "minecraft:pigstep";
	public String fallbackMusicTrueForm = "minecraft:precipice";

	// --- Minos's judgement (Sins)
	/** Minos's verdict shows after each player's name in the tab list (grey "Heretic"). */
	public boolean judgementTitles = true;

	// --- Champions of the circles (hazard/Champions)
	/** Now and then a named champion of a circle walks near the souls passing through. */
	public boolean champions = true;
	/** Minutes someone must spend in a circle before its next champion comes, at least and at most. */
	public int championMinMinutes = 15;
	public int championMaxMinutes = 25;
	/** A champion's health in the outermost circles; it grows by a tenth for every circle deeper. */
	public double championHealth = 90;
	/** How much harder a champion hits than its kind. */
	public double championDamage = 1.25;
	/** Blood Fragments a champion drops in the outermost circles; one more for every circle deeper. */
	public int championFragments = 3;
	/** The chance a champion drops its circle's enchanted book. */
	public double championBookChance = 0.35;

	public static HellConfig get() {
		return instance;
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("hellcraft.json");
	}

	public static void load() {
		Path path = path();
		HellConfig loaded = null;
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path)) {
				loaded = GSON.fromJson(reader, HellConfig.class);
			} catch (Exception e) {
				HellcraftMod.LOGGER.error("Could not read {}, using defaults", path, e);
			}
		}
		instance = loaded != null ? loaded : new HellConfig();
		instance.sanitize();
		save();
	}

	/** Writes the current settings back to config/hellcraft.json. */
	public static void save() {
		Path path = path();
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			HellcraftMod.LOGGER.warn("Could not write {}", path, e);
		}
	}

	/** For /hellcraft config: a setting's current value, or null if there is no such setting. */
	@org.jetbrains.annotations.Nullable
	public static String getValue(String key) {
		try {
			java.lang.reflect.Field f = HellConfig.class.getField(key);
			if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
				return null;
			}
			return String.valueOf(f.get(instance));
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	/** The names of every setting, for command suggestions. */
	public static java.util.List<String> keys() {
		java.util.List<String> keys = new java.util.ArrayList<>();
		for (java.lang.reflect.Field f : HellConfig.class.getFields()) {
			if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
				keys.add(f.getName());
			}
		}
		return keys;
	}

	/** For /hellcraft config: changes a setting live and saves it. Returns what happened. */
	public static String setValue(String key, String value) {
		try {
			java.lang.reflect.Field f = HellConfig.class.getField(key);
			if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || key.equals("configVersion")) {
				return "No such setting: " + key;
			}
			Class<?> type = f.getType();
			if (type == int.class) {
				f.setInt(instance, Integer.parseInt(value));
			} else if (type == double.class) {
				f.setDouble(instance, Double.parseDouble(value));
			} else if (type == float.class) {
				f.setFloat(instance, Float.parseFloat(value));
			} else if (type == boolean.class) {
				if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
					return key + " must be true or false.";
				}
				f.setBoolean(instance, Boolean.parseBoolean(value));
			} else if (type == String.class) {
				// "" (or none) empties it
				f.set(instance, value.equals("\"\"") || value.equalsIgnoreCase("none") ? "" : value);
			} else {
				return key + " can't be set from a command.";
			}
			instance.sanitize();
			save();
			return key + " = " + f.get(instance);
		} catch (NumberFormatException e) {
			return value + " is not a number.";
		} catch (ReflectiveOperationException e) {
			return "No such setting: " + key;
		}
	}

	private void sanitize() {
		migrate();
		bindCostHearts = Math.max(0, bindCostHearts);
		travelCooldownSeconds = Math.max(0, travelCooldownSeconds);
		guardianRepeatHearts = Math.max(0, guardianRepeatHearts);
		heartCeiling = Math.max(1, heartCeiling);
		bossSpoilsCooldownMinutes = Math.max(0, bossSpoilsCooldownMinutes);
		luciferSpoilsCooldownMinutes = Math.max(0, luciferSpoilsCooldownMinutes);
		bountyIntervalMinutes = Math.max(1, bountyIntervalMinutes);
		bountyRewardHearts = Math.max(0, bountyRewardHearts);
		newcomerGraceMinutes = Math.max(0, newcomerGraceMinutes);
		cainMarkMinutes = Math.max(1, cainMarkMinutes);
		cainBountyHearts = Math.max(0, cainBountyHearts);
		repeatKillHours = Math.max(0, repeatKillHours);
		farmKillsToHalve = Math.max(1, farmKillsToHalve);
		farmSpotKillsToHalve = Math.max(1, farmSpotKillsToHalve);
		farmMemoryMinutes = Math.max(0.1, farmMemoryMinutes);
		farmIndirectShare = Math.max(0, Math.min(1, farmIndirectShare));
		guests = net.thesmallthings.hellcraft.guest.Guests.setting(guests);
		if (commandLevels == null) {
			commandLevels = new java.util.LinkedHashMap<>();
		}
		heavyHeartsAbove = Math.max(0, heavyHeartsAbove);
		slowGainAbove = Math.max(0, slowGainAbove);
		giantKillerRatio = Math.max(0, giantKillerRatio);
		giantKillerHearts = Math.max(0, giantKillerHearts);
		contractHours = Math.max(1, contractHours);
		brazierMinutes = Math.max(1, brazierMinutes);
		brazierRadius = Math.max(1, Math.min(128, brazierRadius));
		bellRadius = Math.max(1, Math.min(128, bellRadius));
		bellCooldownSeconds = Math.max(0, bellCooldownSeconds);
		contractMaxHearts = Math.max(1, contractMaxHearts);
		malebrancheHuntMinutes = Math.max(5, malebrancheHuntMinutes);
		combatTagSeconds = Math.max(0, combatTagSeconds);
		seraphWingsRank = net.thesmallthings.hellcraft.blood.Judgement.Grade.named(seraphWingsRank, net.thesmallthings.hellcraft.blood.Judgement.Grade.S).name();
		mudSeconds = Math.max(1, mudSeconds);
		hoarderGold = Math.max(1, hoarderGold);
		hoarderGoldPerExtra = Math.max(1, hoarderGoldPerExtra);
		hoardersMax = Math.max(0, hoardersMax);
		sullenGripTicks = Math.max(0, sullenGripTicks);
		styleSpeedPerRank = Math.max(0.0, Math.min(0.25, styleSpeedPerRank));
		styleAttackSpeedPerRank = Math.max(0.0, Math.min(0.25, styleAttackSpeedPerRank));
		styleReachPerRank = Math.max(0.0, Math.min(1.0, styleReachPerRank));
		staminaMax = Math.max(10, staminaMax);
		staminaRegen = Math.max(0.0, staminaRegen);
		staminaRegenDelay = Math.max(0, staminaRegenDelay);
		dodgeCost = Math.max(0, dodgeCost);
		dodgeCooldownTicks = Math.max(12, dodgeCooldownTicks);
		dodgeDistance = Math.max(1.0, Math.min(8.0, dodgeDistance));
		dodgeInvulnerableTicks = Math.max(0, Math.min(12, dodgeInvulnerableTicks));
		guardBlock = Math.max(0.0, Math.min(1.0, guardBlock));
		guardStaminaPerDamage = Math.max(0.0, guardStaminaPerDamage);
		parryTicks = Math.max(0, parryTicks);
		parryTicksPlayers = Math.max(0, parryTicksPlayers);
		parryTicksHellBonus = Math.max(0, parryTicksHellBonus);
		playerHitCooldownTicks = Math.max(0, Math.min(10, playerHitCooldownTicks));
		parryStaggerTicks = Math.max(0, parryStaggerTicks);
		parryCounterShare = Math.max(0, parryCounterShare);
		parryReflectShare = Math.max(0, parryReflectShare);
		parryCounterMax = Math.max(0, parryCounterMax);
		parryBossHealthShare = Math.max(0, Math.min(0.2, parryBossHealthShare));
		parryBossMax = Math.max(0, parryBossMax);
		guardBreakTicks = Math.max(0, guardBreakTicks);
		heavyCost = Math.max(0, heavyCost);
		bossHeartScaling = Math.max(0.0, bossHeartScaling);
		bossTempo = Math.max(0.2, Math.min(1.0, bossTempo));
		bossChatterSeconds = Math.max(0, Math.min(600, bossChatterSeconds));
		luciferDamage = Math.max(0.0, luciferDamage);
		luciferMortalWeapons = Math.max(0.0, Math.min(1.0, luciferMortalWeapons));
		luciferArmourPierce = Math.max(0.0, luciferArmourPierce);
		bossWrathPerHit = Math.max(0.0, bossWrathPerHit);
		bossWrathMax = Math.max(0, bossWrathMax);
		bossHitCap = Math.max(0.0, bossHitCap);
		luciferAvatarHealth = Math.max(1.0, luciferAvatarHealth);
		luciferHealth = Math.max(1.0, luciferHealth);
		luciferTempo = Math.max(0.2, Math.min(1.0, luciferTempo));
		wingbeatMinutes = Math.max(0.0, wingbeatMinutes);
		bossProjectileDamage = Math.max(0.0, Math.min(1.0, bossProjectileDamage));
		guardianSpoilsCooldownMinutes = Math.max(0, guardianSpoilsCooldownMinutes);
		prestigeHeartBonus = Math.max(0, prestigeHeartBonus);
		prestigeResetHearts = Math.max(1, prestigeResetHearts);
		maxHearts = Math.max(1, maxHearts);
		startHearts = Math.max(1, Math.min(startHearts, maxHearts));
		reviveHearts = Math.max(1, Math.min(reviveHearts, maxHearts));
		reviveCostHearts = Math.max(0, reviveCostHearts);
		fragmentsPerHeart = Math.max(1, fragmentsPerHeart);
		monsterCapMultiplier = Math.max(0.1, monsterCapMultiplier);
		ghostTetherRadius = Math.max(4, ghostTetherRadius);
	}

	/**
	 * Moves settings that still hold an old default onto the current one (values an admin chose
	 * themselves are kept). Version 2 made the circles gentler and blood easier to find.
	 */
	private void migrate() {
		if (configVersion < 2) {
			monsterCapMultiplier = moved(monsterCapMultiplier, 1.75, 1.0);
			mobHealthPerDepth = moved(mobHealthPerDepth, 0.06, 0.03);
			fragmentChanceBase = moved(fragmentChanceBase, 0.02, 0.05);
			fragmentChancePerDepth = moved(fragmentChancePerDepth, 0.011, 0.015);
		}
		if (configVersion < 3) {
			// playtest: 40 hearts gave no edge at all, so boss hits grow half as fast with hearts
			bossHeartScaling = moved(bossHeartScaling, 1.0, 0.5);
		}
		if (configVersion < 4) {
			// playtest: the Fallen Seraph's blows could simply be taken
			luciferDamage = moved(luciferDamage, 0.7, 0.9);
		}
		if (configVersion < 5) {
			// combat playtest: his fight was slow; he fights at full speed now, in strings of blows
			luciferTempo = moved(luciferTempo, 0.85, 1.0);
		}
		if (configVersion < 6) {
			// playtest: Virgil talked too much; his lessons come half as often
			lessonSeconds = (int) moved(lessonSeconds, 60, 120);
		}
		if (configVersion < 7) {
			// playtest: Lucifer fell to half health against iron armour and tools; the guardians were slow to read
			luciferAvatarHealth = moved(luciferAvatarHealth, 500, 700);
			luciferHealth = moved(luciferHealth, 600, 900);
			luciferDamage = moved(luciferDamage, 0.9, 1.0);
			bossTempo = moved(bossTempo, 0.6, 0.7);
		}
		if (configVersion < 8) {
			// Morhaf: parries should hit harder, bosses too
			parryCounterShare = moved(parryCounterShare, 0.75, 1.0);
			parryReflectShare = moved(parryReflectShare, 0.25, 0.5);
			parryCounterMax = moved(parryCounterMax, 20.0, 30.0);
		}
		if (configVersion < 9) {
			// Morhaf: the champions of the circles were too strong
			championHealth = moved(championHealth, 150, 90);
			championDamage = moved(championDamage, 1.6, 1.25);
		}
		if (configVersion < CURRENT_VERSION) {
			HellcraftMod.LOGGER.info("Hellcraft config updated from version {} to {}", configVersion, CURRENT_VERSION);
			configVersion = CURRENT_VERSION;
		}
	}

	private static double moved(double value, double oldDefault, double newDefault) {
		return Math.abs(value - oldDefault) < 1.0e-9 ? newDefault : value;
	}
}
