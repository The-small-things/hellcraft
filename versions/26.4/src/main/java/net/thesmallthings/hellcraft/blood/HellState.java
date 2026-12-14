package net.thesmallthings.hellcraft.blood;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Everything Hellcraft remembers about the world: hearts, ghosts, altar bindings, Lucifer. */
public class HellState extends SavedData {
	/** Stored as plain NBT (the same layout as the 1.21.1 version) through a pass-through codec. */
	private static final SavedDataType<HellState> TYPE = new SavedDataType<>(HellcraftMod.id("state"), HellState::new,
			CompoundTag.CODEC.xmap(HellState::load, HellState::save), null);

	private final Map<UUID, Soul> souls = new HashMap<>();
	public boolean landmarksBuilt;
	/**
	 * The seed of Lust's wind streams (world/WindStreams): drawn from the world seed when a new world is made;
	 * {@link net.thesmallthings.hellcraft.world.WindStreams#LEGACY} (0) for worlds made before 3.4, which keep their first streams.
	 */
	public long windSeed;
	/** False only for a world made just now, before its wind seed is picked. */
	public boolean windChosen;
	/** Lust's wind layout version (WindStreams.VERSION): 1 for worlds made before 3.7, whose streams all spiral in. */
	public int windVersion = 1;
	/** An operator's streams (/hellcraft wind), WindStreams.Plan.flatten'ed; null while the world keeps its own. */
	@Nullable
	public java.util.List<Double> windEdits;
	/** The road chunks world/RoadClearance has cleared (cx << 32 | cz), so each is cleared once, whenever it first loads in full. */
	public final Set<Long> roadsCleared = new HashSet<>();
	/** Paradiso's chunks changed since they were last put back, "sphere:cx:cz" (world/ParadisoRestore). */
	public final Set<String> paradisoChanged = new HashSet<>();
	/**
	 * The map's scale when this world was made (world/InfernoGeometry.SCALE): worlds saved before 3.7 were made at 1.5. If it
	 * differs from today's, new chunks won't line up with the old ones (net/WindSync warns).
	 */
	public double mapScale;
	/** Where Antaeus stands (x, y, z of his feet, then his facing), once AntaeusCleft has placed him; null before. */
	public double[] antaeus;
	/** The Emperor's Spine has been laid (it is added to worlds made before it existed, too). */
	public boolean spineBuilt;
	/** The other three spines (north, south, west) have been laid too. */
	public boolean spinesBuilt;
	/** The circle guardians' first lairs have been built. */
	public boolean lairsBuilt;
	/** Their other lairs have been built too (worlds from before there were four each get them later). */
	public boolean moreLairsBuilt;
	/** The Mountain of Purgatory has been raised in its sea (its own dimension since Phase 7). */
	public boolean purgatoryIsland;
	/** The Great Forge of Dis has been carved into the Nether. */
	public boolean forgeBuilt;
	/** The Celestial Rose (atop Paradiso) and the Ascent (Purgatory's summit) have been built. */
	public boolean roseBuilt;
	public boolean ascentBuilt;
	/** Guardian id -> game time it wakes again after being slain. */
	public final Map<String, Long> guardianNext = new HashMap<>();
	/** Virgil's Rests already built: site id -> the height of its floor. */
	public final Map<String, Integer> shrines = new HashMap<>();
	/** Malebolge's fake Rests already built: site id -> the height of its floor (Frauds). */
	public final Map<String, Integer> fakeRests = new HashMap<>();
	/** Malebolge's lies that are spent: mimics killed and fake Rests whose trap has sprung (FraudSites ids). */
	public final Set<String> fraudSpent = new HashSet<>();
	/** The Labyrinths built beside the Minotaur's lairs (world/Labyrinth). */
	public final Set<String> labyrinths = new HashSet<>();
	/** The gates whose gatehouse towers have been built (world/Gatehouses). */
	public final Set<String> gatehouses = new HashSet<>();
	/** "great:anvil" once Vulcan's Anvil stands in the Great Forge (his other forges are a structure generated with the Nether: world/VulcanForges). */
	public final Set<String> vulcanForges = new HashSet<>();
	/** The bays of the walls decided (built, or left out) (world/WallRooms). */
	public final Set<String> wallRooms = new HashSet<>();
	/** The ice ring around Lucifer's pit is standing (so a crash mid-fight can be cleaned up). */
	public boolean arenaSealed;
	public int luciferDefeats;
	@Nullable
	public UUID luciferId;
	public long luciferNextSpawn;
	/** The Blood Altar Landmarks builds beside the Gate of Hell (pointed to in the revival instructions). */
	@Nullable
	public GlobalSpot starterAltar;
	/** The white room: the blank white map its walls are papered with (-1 until first made). */
	public int whiteMap = -1;
	/** Players an operator has shut in the white room: UUID -> their cell, and where and how to put them back. */
	public final Map<UUID, Captive> captives = new HashMap<>();

	public record Captive(int cell, GlobalSpot from, String mode) {
	}

	/** Where the Hall of the Damned stands (its first sign column), once built. */
	@Nullable
	public GlobalSpot hall;

	// ---- the Pilgrimage (Pilgrimage, PilgrimStone)
	/** Where the Pilgrims' Stone stands (its lectern), once built. */
	@Nullable
	public GlobalSpot pilgrimStone;
	/** Pilgrimages that ended, kept for the Pilgrims' Stone: the fastest done and the deepest fallen. */
	public final java.util.List<Pilgrim> pilgrims = new java.util.ArrayList<>();

	// ---- waymarks on the Map of Hell (world/Waymarks)
	/** Every waymark placed on the Map of Hell: each player sees their own and the shared ones. */
	public final java.util.List<Waymark> waymarks = new java.util.ArrayList<>();
	public int nextWaymark = 1;
	/** The Chronicle (net/News): the server's news, oldest first, the last News.KEEP lines. */
	public final java.util.List<Chronicled> chronicle = new java.util.ArrayList<>();
	/** Named by the first (blood/Firsts): each first deed (a circle reached, a guardian slain) to "names, tab, real time in ms". */
	public final Map<String, String> firsts = new java.util.LinkedHashMap<>();
	/** Blood Wards (blood/Wards): who set each, its name, where it stands, and when it fades (real time, ms). */
	public record Ward(UUID owner, String ownerName, String name, GlobalSpot at, long expires) {
	}

	public final java.util.List<Ward> wards = new java.util.ArrayList<>();
	/** The Bazaar of Simony's stalls (blood/Bazaar): whose, where the chest stands, what it sells (item id, how many a lot) and for how many fragments. */
	public record Stall(UUID owner, String ownerName, GlobalSpot at, String item, int count, int price) {
	}

	public final java.util.List<Stall> stalls = new java.util.ArrayList<>();

	/** A company (blood/Companies): a band of souls with a name, a short tag shown in the tab list, a leader and members (the leader among them). */
	public static final class Company {
		public String name;
		public String tag;
		public UUID leader;
		public final java.util.LinkedHashSet<UUID> members = new java.util.LinkedHashSet<>();
		public long founded;

		public Company(String name, String tag, UUID leader, long founded) {
			this.name = name;
			this.tag = tag;
			this.leader = leader;
			this.founded = founded;
			members.add(leader);
		}
	}

	public final java.util.List<Company> companies = new java.util.ArrayList<>();
	/** Founding Rests (blood/FoundingRests): a company's own Rest, by the company's name, the Rest's name and its altar. */
	public record CompanyRest(String company, String name, GlobalSpot altar, long founded) {
	}

	public final java.util.List<CompanyRest> companyRests = new java.util.ArrayList<>();
	/** Guelphs and Ghibellines (blood/Sides): each deed's side, circle, influence and time (ms); and who holds each circle ("1".."9" to side). */
	public record SideDeed(String side, int circle, int points, long millis) {
	}

	public final java.util.List<SideDeed> sideDeeds = new java.util.ArrayList<>();
	public final Map<String, String> sideHolds = new HashMap<>();
	/** The open contracts (blood/Contracts). */
	public final java.util.List<Contract> contracts = new java.util.ArrayList<>();
	public int nextContract = 1;
	/** The Keys of Peter (KeysOfPeter): which set is the real one now, who has it, and when they were last seen with it. */
	public int keysSerial = 1;
	public boolean keysClaimed;
	@Nullable
	public UUID keysHolder;
	public String keysHolderName = "";
	public long keysSeen;

	/** A waymark: who placed it, its name, where (x, z), its colour (0-7) and whether everyone can see it. */
	public record Waymark(int id, UUID owner, String ownerName, String name, int x, int z, int colour, boolean shared) {
	}

	/** A pilgrimage that ended: who, how long it took (ticks of play), the deepest circle reached, and whether it was done. */
	/**
	 * A contract on a soul (blood/Contracts): who posted it, on whom, the Blood Hearts it pays, when it runs out (real time,
	 * ms) and the souls who have taken it.
	 */
	public static final class Contract {
		public final int id;
		public final UUID poster;
		public final String posterName;
		public final UUID target;
		public final String targetName;
		public final int hearts;
		public final long expires;
		public final java.util.List<UUID> hunters = new java.util.ArrayList<>();

		public Contract(int id, UUID poster, String posterName, UUID target, String targetName, int hearts, long expires) {
			this.id = id;
			this.poster = poster;
			this.posterName = posterName;
			this.target = target;
			this.targetName = targetName;
			this.hearts = hearts;
			this.expires = expires;
		}
	}

	/** One line of the Chronicle (net/News): what the whole server was told, and when (real time, ms). */
	public record Chronicled(long millis, String text) {
	}

	public record Pilgrim(String name, int ticks, int deepest, boolean done, String where) {
	}

	public static HellState get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	/** A player's standing in Hell. */
	public static class Soul {
		public String name = "";
		public int hearts;
		public boolean ghost;
		@Nullable
		public GlobalSpot deathSpot;
		@Nullable
		public GlobalSpot altar;
		/** Pending revival (ghost was offline when revived). */
		@Nullable
		public GlobalSpot reviveAt;
		public long wardUntil;
		/** Extra heart capacity earned (Lucifer's Bane). */
		public int maxBonus;
		public boolean slewLucifer;
		/** The Seraph has given this soul its wings (once per soul: Relics, SeraphFight.onVictors). */
		public boolean seraphWings;
		/** How many times this soul has cast Lucifer down. */
		public int luciferKills;
		/** Draughts of Eunoë owed (one per victory over Lucifer). */
		public int pendingEunoe;
		/** Unclaimed Lucifer reward: 0 none, 1 first-victory choice, 2 repeat-victory choice. */
		public int pendingReward;
		/** A lit Vigil Candle: the next death respawns here, once. */
		@Nullable
		public GlobalSpot vigil;
		/** Where a Soul Anchor will bring this soul back (set as they die, spent as they respawn). */
		@Nullable
		public GlobalSpot anchorAt;
		/** Virgil's one-time tips this soul has had (a bit per tip; see CircleHazards.hintOnce). */
		public long hints;
		/** Starter kit version this soul has received. */
		public int kit;
		/** Newcomer protection left, in ticks of play (Fairness). */
		public int graceTicks;
		/** Game time until which this soul bears Cain's Mark (Fairness), or 0. */
		public long cainUntil;
		/** Whose hearts this soul has taken, and when (victim's UUID to the real time in ms): Fairness's repeat-kill rule. */
		public final Map<String, Long> takenFrom = new HashMap<>();
		/** The duel pits (blood/Duels): rating (starts at Duels.START), wins and losses. */
		public int duelRating = 1000;
		public int duelWins;
		public int duelLosses;
		/** Guelphs and Ghibellines (blood/Sides): the side ("guelph", "ghibelline" or ""), when it last changed, the last day's tribute (ms). */
		public String side = "";
		public long sideChanged;
		public long sideTribute;
		/** Virgil's Rests this soul has reached (by site id): the places they can travel back to. */
		public final Set<String> visited = new HashSet<>();
		/** The names this soul gave Virgil's Rests (Rest id to name; only they see them: world/RestNames). */
		public final Map<String, String> restNames = new java.util.TreeMap<>();
		/**
		 * The Blood Altars outside the Rests this soul has found, in the order found (world/FoundAltars): "dimension x y z" to
		 * the name they gave it (empty for none). Ruined altars and the ones players build; travel goes to any of them.
		 */
		public final Map<String, String> altars = new java.util.LinkedHashMap<>();
		/** Codex entries this soul has opened (the bosses it has met). */
		public final Set<String> codex = new HashSet<>();
		/** Cutscenes this soul has seen (it may skip them next time). */
		public final Set<String> cutscenes = new HashSet<>();
		/** Guardian id -> game time this soul last took its spoils (absent: never slain it). */
		public final Map<String, Long> guardianSpoils = new HashMap<>();
		/** Boss id -> the best grade (Judgement.Grade ordinal) this soul has earned against it. */
		public final Map<String, Integer> bossBest = new HashMap<>();
		/** Has been given Beatrice's Rose at the Celestial Rose. */
		public boolean rose;
		/** Paradiso's trials this soul has passed: bit k for sphere k (ParadisoGeometry.Sphere), the Seraph's included. */
		public int spheres;
		/** The Seven P's: how many have been burned from this soul's brow (0-7), each by an ascent at an altar. */
		public int prestige;
		/** For the Hall of the Damned. */
		public int deaths;
		public int guardiansSlain;
		// Minos's judgement (Sins): the verdict ("heresy", "" before he has judged), what gave it away, and Treachery's
		// own counts (tamed animals killed, far weaker souls killed)
		public String judged = "";
		public String judgedFact = "";
		public int tamedKilled;
		public int weakKills;

		// ---- secret ways and the Pilgrimage (SecretWayLift, Pilgrimage)
		/** The secret ways down this soul has found (SecretWays ids). */
		public final Set<String> secrets = new HashSet<>();
		/** First steps (Lessons): the lessons Virgil has given, whether they've begun (old souls skip the basics), turned off, and online seconds. */
		public final Set<String> lessons = new HashSet<>();
		public boolean lessonsStarted;
		public boolean lessonsOff;
		public int playSeconds;
		/** On a pilgrimage: its ticks of play so far; -1 when not on one. */
		public int pilgrimTicks = -1;
		/** The deepest circle (Circle.depth) this pilgrimage has reached. */
		public int pilgrimDeepest;
		/** Pilgrimages this soul has finished, and its fastest (ticks; 0 before the first). */
		public int pilgrimages;
		public int pilgrimBest;
		/** The skin this soul last joined with (its signed textures property), so onlookers can wear it; empty if unknown. */
		public String skin = "";
		public String skinSignature = "";
	}

	public record GlobalSpot(ResourceKey<Level> dimension, BlockPos pos) {
		CompoundTag save() {
			CompoundTag tag = new CompoundTag();
			tag.putString("dim", dimension.identifier().toString());
			tag.store("pos", BlockPos.CODEC, pos);
			return tag;
		}

		@Nullable
		static GlobalSpot load(CompoundTag parent, String key) {
			Optional<CompoundTag> found = parent.getCompound(key);
			if (found.isEmpty()) {
				return null;
			}
			CompoundTag tag = found.get();
			Identifier dim = Identifier.tryParse(tag.getStringOr("dim", ""));
			Optional<BlockPos> pos = tag.read("pos", BlockPos.CODEC);
			if (dim == null || pos.isEmpty()) {
				return null;
			}
			return new GlobalSpot(ResourceKey.create(Registries.DIMENSION, dim), pos.get());
		}
	}

	public Soul soul(UUID id, String name) {
		Soul soul = souls.computeIfAbsent(id, k -> {
			Soul s = new Soul();
			s.hearts = HellConfig.get().startHearts;
			setDirty();
			return s;
		});
		if (name != null && !name.equals(soul.name)) {
			soul.name = name;
			setDirty();
		}
		return soul;
	}

	/** Forgets a soul altogether (the load-test bots, command/Bots, when they're sent away). */
	public void forget(UUID id) {
		if (souls.remove(id) != null) {
			setDirty();
		}
	}

	@Nullable
	public Soul existing(UUID id) {
		return souls.get(id);
	}

	@Nullable
	public Map.Entry<UUID, Soul> findByName(String name) {
		String wanted = name.trim().toLowerCase(Locale.ROOT);
		for (Map.Entry<UUID, Soul> e : souls.entrySet()) {
			if (e.getValue().name.toLowerCase(Locale.ROOT).equals(wanted)) {
				return e;
			}
		}
		return null;
	}

	public Map<UUID, Soul> souls() {
		return souls;
	}

	private CompoundTag save() {
		long started = System.nanoTime();
		CompoundTag tag = new CompoundTag();
		ListTag list = new ListTag();
		for (Map.Entry<UUID, Soul> e : souls.entrySet()) {
			Soul s = e.getValue();
			CompoundTag st = new CompoundTag();
			st.store("id", UUIDUtil.CODEC, e.getKey());
			st.putString("name", s.name);
			st.putInt("hearts", s.hearts);
			st.putBoolean("ghost", s.ghost);
			st.putLong("ward", s.wardUntil);
			st.putInt("maxBonus", s.maxBonus);
			st.putBoolean("slewLucifer", s.slewLucifer);
			st.putBoolean("seraphWings", s.seraphWings);
			st.putInt("luciferKills", s.luciferKills);
			st.putInt("pendingEunoe", s.pendingEunoe);
			st.putInt("pendingReward", s.pendingReward);
			if (s.deathSpot != null) {
				st.put("death", s.deathSpot.save());
			}
			if (s.altar != null) {
				st.put("altar", s.altar.save());
			}
			if (s.reviveAt != null) {
				st.put("revive", s.reviveAt.save());
			}
			if (s.vigil != null) {
				st.put("vigil", s.vigil.save());
			}
			if (s.anchorAt != null) {
				st.put("anchor", s.anchorAt.save());
			}
			st.putLong("hints", s.hints);
			st.putInt("kit", s.kit);
			st.putInt("grace", s.graceTicks);
			st.putLong("cain", s.cainUntil);
			st.putBoolean("rose", s.rose);
			st.putInt("spheres", s.spheres);
			st.putInt("prestige", s.prestige);
			st.putInt("deaths", s.deaths);
			st.putInt("guardiansSlain", s.guardiansSlain);
			st.putString("judged", s.judged);
			st.putString("judgedFact", s.judgedFact);
			st.putInt("tamedKilled", s.tamedKilled);
			st.putInt("weakKills", s.weakKills);
			CompoundTag visited = new CompoundTag();
			s.visited.forEach(v -> visited.putBoolean(v, true));
			st.put("visited", visited);
			CompoundTag takenFrom = new CompoundTag();
			long dayAgo = System.currentTimeMillis() - 86_400_000L;
			s.takenFrom.forEach((k, v) -> {
				if (v > dayAgo) {
					takenFrom.putLong(k, v);
				}
			});
			st.put("takenFrom", takenFrom);
			if (!s.side.isEmpty()) {
				st.putString("side", s.side);
				st.putLong("sideChanged", s.sideChanged);
				st.putLong("sideTribute", s.sideTribute);
			}
			if (s.duelWins + s.duelLosses > 0) {
				st.putInt("duelRating", s.duelRating);
				st.putInt("duelWins", s.duelWins);
				st.putInt("duelLosses", s.duelLosses);
			}
			CompoundTag restNames = new CompoundTag();
			s.restNames.forEach(restNames::putString);
			st.put("restNames", restNames);
			ListTag altars = new ListTag();
			s.altars.forEach((k, v) -> {
				CompoundTag at = new CompoundTag();
				at.putString("at", k);
				at.putString("name", v);
				altars.add(at);
			});
			st.put("altars", altars);
			CompoundTag cutscenes = new CompoundTag();
			s.cutscenes.forEach(c -> cutscenes.putBoolean(c, true));
			st.put("cutscenes", cutscenes);
			CompoundTag codex = new CompoundTag();
			s.codex.forEach(c -> codex.putBoolean(c, true));
			st.put("codex", codex);
			CompoundTag spoils = new CompoundTag();
			s.guardianSpoils.forEach(spoils::putLong);
			st.put("guardianSpoils", spoils);
			CompoundTag best = new CompoundTag();
			s.bossBest.forEach(best::putInt);
			st.put("bossBest", best);
			CompoundTag secrets = new CompoundTag();
			s.secrets.forEach(id -> secrets.putBoolean(id, true));
			st.put("secrets", secrets);
			CompoundTag lessons = new CompoundTag();
			s.lessons.forEach(id -> lessons.putBoolean(id, true));
			st.put("lessons", lessons);
			st.putBoolean("lessonsStarted", s.lessonsStarted);
			st.putBoolean("lessonsOff", s.lessonsOff);
			st.putInt("playSeconds", s.playSeconds);
			st.putInt("pilgrimTicks", s.pilgrimTicks);
			st.putInt("pilgrimDeepest", s.pilgrimDeepest);
			st.putInt("pilgrimages", s.pilgrimages);
			st.putInt("pilgrimBest", s.pilgrimBest);
			st.putString("skin", s.skin);
			st.putString("skinSignature", s.skinSignature);
			list.add(st);
		}
		tag.put("souls", list);
		tag.putBoolean("landmarks", landmarksBuilt);
		tag.putLong("windSeed", windSeed);
		tag.putDouble("mapScale", mapScale);
		tag.putInt("windVersion", windVersion);
		StringBuilder roads = new StringBuilder();
		for (long k : roadsCleared) {
			roads.append(roads.isEmpty() ? "" : ",").append((int) (k >> 32)).append(':').append((int) k);
		}
		tag.putString("roadsCleared", roads.toString());
		tag.putString("paradisoChanged", String.join(",", paradisoChanged));
		if (windEdits != null) {
			ListTag edits = new ListTag();
			for (double v : windEdits) {
				edits.add(DoubleTag.valueOf(v));
			}
			tag.put("windEdits", edits);
		}
		if (antaeus != null) {
			ListTag place = new ListTag();
			for (double v : antaeus) {
				place.add(DoubleTag.valueOf(v));
			}
			tag.put("antaeus", place);
		}
		tag.putBoolean("spine", spineBuilt);
		tag.putBoolean("spines", spinesBuilt);
		tag.putBoolean("lairs", lairsBuilt);
		tag.putBoolean("moreLairs", moreLairsBuilt);
		tag.putBoolean("purgatoryIsland", purgatoryIsland);
		tag.putBoolean("forge", forgeBuilt);
		tag.putBoolean("paradisoRose", roseBuilt);
		tag.putBoolean("purgatoryAscent", ascentBuilt);
		CompoundTag guardians = new CompoundTag();
		guardianNext.forEach(guardians::putLong);
		tag.put("guardianNext", guardians);
		CompoundTag shrineTag = new CompoundTag();
		shrines.forEach(shrineTag::putInt);
		tag.put("shrines", shrineTag);
		CompoundTag fakeTag = new CompoundTag();
		fakeRests.forEach(fakeTag::putInt);
		tag.put("fakeRests", fakeTag);
		CompoundTag spentTag = new CompoundTag();
		fraudSpent.forEach(id -> spentTag.putBoolean(id, true));
		tag.put("fraudSpent", spentTag);
		CompoundTag mazes = new CompoundTag();
		labyrinths.forEach(id -> mazes.putBoolean(id, true));
		tag.put("labyrinths", mazes);
		CompoundTag gatehouseTag = new CompoundTag();
		gatehouses.forEach(id -> gatehouseTag.putBoolean(id, true));
		tag.put("gatehouses", gatehouseTag);
		CompoundTag forgesTag = new CompoundTag();
		vulcanForges.forEach(id -> forgesTag.putBoolean(id, true));
		tag.put("vulcanForges", forgesTag);
		CompoundTag bays = new CompoundTag();
		wallRooms.forEach(id -> bays.putBoolean(id, true));
		tag.put("wallRooms", bays);
		tag.putBoolean("arenaSealed", arenaSealed);
		tag.putInt("luciferDefeats", luciferDefeats);
		if (luciferId != null) {
			tag.store("lucifer", UUIDUtil.CODEC, luciferId);
		}
		tag.putLong("luciferNext", luciferNextSpawn);
		tag.putInt("whiteMap", whiteMap);
		ListTag captiveList = new ListTag();
		captives.forEach((id, c) -> {
			CompoundTag ct = new CompoundTag();
			ct.store("id", UUIDUtil.CODEC, id);
			ct.putInt("cell", c.cell());
			ct.put("from", c.from().save());
			ct.putString("mode", c.mode());
			captiveList.add(ct);
		});
		tag.put("captives", captiveList);
		if (hall != null) {
			tag.put("hall", hall.save());
		}
		if (pilgrimStone != null) {
			tag.put("pilgrimStone", pilgrimStone.save());
		}
		ListTag pilgrimList = new ListTag();
		for (Pilgrim p : pilgrims) {
			CompoundTag pt = new CompoundTag();
			pt.putString("name", p.name());
			pt.putInt("ticks", p.ticks());
			pt.putInt("deepest", p.deepest());
			pt.putBoolean("done", p.done());
			pt.putString("where", p.where());
			pilgrimList.add(pt);
		}
		tag.put("pilgrims", pilgrimList);
		ListTag waymarkList = new ListTag();
		for (Waymark w : waymarks) {
			CompoundTag wt = new CompoundTag();
			wt.putInt("id", w.id());
			wt.store("owner", UUIDUtil.CODEC, w.owner());
			wt.putString("ownerName", w.ownerName());
			wt.putString("name", w.name());
			wt.putInt("x", w.x());
			wt.putInt("z", w.z());
			wt.putInt("colour", w.colour());
			wt.putBoolean("shared", w.shared());
			waymarkList.add(wt);
		}
		tag.put("waymarks", waymarkList);
		tag.putInt("nextWaymark", nextWaymark);
		ListTag chronicleList = new ListTag();
		for (Chronicled c : chronicle) {
			CompoundTag ct = new CompoundTag();
			ct.putLong("at", c.millis());
			ct.putString("text", c.text());
			chronicleList.add(ct);
		}
		tag.put("chronicle", chronicleList);
		ListTag contractList = new ListTag();
		for (Contract c : contracts) {
			CompoundTag ct = new CompoundTag();
			ct.putInt("id", c.id);
			ct.store("poster", UUIDUtil.CODEC, c.poster);
			ct.putString("posterName", c.posterName);
			ct.store("target", UUIDUtil.CODEC, c.target);
			ct.putString("targetName", c.targetName);
			ct.putInt("hearts", c.hearts);
			ct.putLong("expires", c.expires);
			ListTag hunters = new ListTag();
			for (UUID h : c.hunters) {
				CompoundTag ht = new CompoundTag();
				ht.store("id", UUIDUtil.CODEC, h);
				hunters.add(ht);
			}
			ct.put("hunters", hunters);
			contractList.add(ct);
		}
		tag.put("contracts", contractList);
		ListTag wardList = new ListTag();
		for (Ward w : wards) {
			CompoundTag wt = new CompoundTag();
			wt.store("owner", UUIDUtil.CODEC, w.owner());
			wt.putString("ownerName", w.ownerName());
			wt.putString("name", w.name());
			wt.put("at", w.at().save());
			wt.putLong("expires", w.expires());
			wardList.add(wt);
		}
		tag.put("wards", wardList);
		ListTag stallList = new ListTag();
		for (Stall st : stalls) {
			CompoundTag t = new CompoundTag();
			t.store("owner", UUIDUtil.CODEC, st.owner());
			t.putString("ownerName", st.ownerName());
			t.put("at", st.at().save());
			t.putString("item", st.item());
			t.putInt("count", st.count());
			t.putInt("price", st.price());
			stallList.add(t);
		}
		tag.put("stalls", stallList);
		ListTag companyList = new ListTag();
		for (Company c : companies) {
			CompoundTag t = new CompoundTag();
			t.putString("name", c.name);
			t.putString("tag", c.tag);
			t.store("leader", UUIDUtil.CODEC, c.leader);
			t.putLong("founded", c.founded);
			ListTag members = new ListTag();
			for (UUID m : c.members) {
				CompoundTag mt = new CompoundTag();
				mt.store("id", UUIDUtil.CODEC, m);
				members.add(mt);
			}
			t.put("members", members);
			companyList.add(t);
		}
		tag.put("companies", companyList);
		ListTag restList = new ListTag();
		for (CompanyRest r : companyRests) {
			CompoundTag t = new CompoundTag();
			t.putString("company", r.company());
			t.putString("name", r.name());
			t.put("altar", r.altar().save());
			t.putLong("founded", r.founded());
			restList.add(t);
		}
		tag.put("companyRests", restList);
		ListTag deedList = new ListTag();
		for (SideDeed d : sideDeeds) {
			CompoundTag t = new CompoundTag();
			t.putString("side", d.side());
			t.putInt("circle", d.circle());
			t.putInt("points", d.points());
			t.putLong("millis", d.millis());
			deedList.add(t);
		}
		tag.put("sideDeeds", deedList);
		CompoundTag holds = new CompoundTag();
		sideHolds.forEach(holds::putString);
		tag.put("sideHolds", holds);
		CompoundTag firstsTag = new CompoundTag();
		firsts.forEach(firstsTag::putString);
		tag.put("firsts", firstsTag);
		tag.putInt("nextContract", nextContract);
		tag.putInt("keysSerial", keysSerial);
		tag.putBoolean("keysClaimed", keysClaimed);
		if (keysHolder != null) {
			tag.putString("keysHolder", keysHolder.toString());
		}
		tag.putString("keysHolderName", keysHolderName);
		tag.putLong("keysSeen", keysSeen);
		if (starterAltar != null) {
			tag.put("starterAltar", starterAltar.save());
		}
		net.thesmallthings.hellcraft.util.Perf.saved(souls.size(), System.nanoTime() - started);
		return tag;
	}

	private static HellState load(CompoundTag tag) {
		HellState state = new HellState();
		ListTag list = tag.getListOrEmpty("souls");
		for (int i = 0; i < list.size(); i++) {
			CompoundTag st = list.getCompoundOrEmpty(i);
			Optional<UUID> id = st.read("id", UUIDUtil.CODEC);
			if (id.isEmpty()) {
				continue;
			}
			Soul s = new Soul();
			s.name = st.getStringOr("name", "");
			s.hearts = st.getIntOr("hearts", 0);
			s.ghost = st.getBooleanOr("ghost", false);
			s.wardUntil = st.getLongOr("ward", 0L);
			s.maxBonus = st.getIntOr("maxBonus", 0);
			s.slewLucifer = st.getBooleanOr("slewLucifer", false);
			s.seraphWings = st.getBooleanOr("seraphWings", false);
			s.luciferKills = st.getIntOr("luciferKills", s.slewLucifer ? 1 : 0);
			s.pendingEunoe = st.getIntOr("pendingEunoe", 0);
			s.pendingReward = st.getIntOr("pendingReward", 0);
			s.deathSpot = GlobalSpot.load(st, "death");
			s.altar = GlobalSpot.load(st, "altar");
			s.reviveAt = GlobalSpot.load(st, "revive");
			s.vigil = GlobalSpot.load(st, "vigil");
			s.anchorAt = GlobalSpot.load(st, "anchor");
			s.hints = st.getLongOr("hints", 0L);
			s.kit = st.getIntOr("kit", 0);
			s.graceTicks = st.getIntOr("grace", 0);
			s.cainUntil = st.getLongOr("cain", 0L);
			s.rose = st.getBooleanOr("rose", false);
			s.spheres = st.getIntOr("spheres", 0);
			s.prestige = st.getIntOr("prestige", 0);
			s.deaths = st.getIntOr("deaths", 0);
			s.guardiansSlain = st.getIntOr("guardiansSlain", 0);
			s.judged = st.getStringOr("judged", "");
			s.judgedFact = st.getStringOr("judgedFact", "");
			s.tamedKilled = st.getIntOr("tamedKilled", 0);
			s.weakKills = st.getIntOr("weakKills", 0);
			s.visited.addAll(st.getCompoundOrEmpty("visited").keySet());
			s.side = st.getStringOr("side", "");
			s.sideChanged = st.getLongOr("sideChanged", 0L);
			s.sideTribute = st.getLongOr("sideTribute", 0L);
			s.duelRating = st.getIntOr("duelRating", 1000);
			s.duelWins = st.getIntOr("duelWins", 0);
			s.duelLosses = st.getIntOr("duelLosses", 0);
			CompoundTag takenFrom = st.getCompoundOrEmpty("takenFrom");
			for (String key : takenFrom.keySet()) {
				s.takenFrom.put(key, takenFrom.getLongOr(key, 0L));
			}
			CompoundTag restNames = st.getCompoundOrEmpty("restNames");
			for (String key : restNames.keySet()) {
				String name = restNames.getStringOr(key, "");
				if (!name.isEmpty()) {
					s.restNames.put(key, name);
				}
			}
			for (net.minecraft.nbt.Tag t : st.getListOrEmpty("altars")) {
				if (t instanceof CompoundTag at && !at.getStringOr("at", "").isEmpty()) {
					s.altars.put(at.getStringOr("at", ""), at.getStringOr("name", ""));
				}
			}
			s.cutscenes.addAll(st.getCompoundOrEmpty("cutscenes").keySet());
			s.codex.addAll(st.getCompoundOrEmpty("codex").keySet());
			CompoundTag spoils = st.getCompoundOrEmpty("guardianSpoils");
			for (String key : spoils.keySet()) {
				s.guardianSpoils.put(key, spoils.getLongOr(key, 0L));
			}
			CompoundTag best = st.getCompoundOrEmpty("bossBest");
			for (String key : best.keySet()) {
				s.bossBest.put(key, best.getIntOr(key, 0));
			}
			s.secrets.addAll(st.getCompoundOrEmpty("secrets").keySet());
			s.lessons.addAll(st.getCompoundOrEmpty("lessons").keySet());
			s.lessonsStarted = st.getBooleanOr("lessonsStarted", false);
			s.lessonsOff = st.getBooleanOr("lessonsOff", false);
			s.playSeconds = st.getIntOr("playSeconds", 0);
			s.pilgrimTicks = st.getIntOr("pilgrimTicks", -1);
			s.pilgrimDeepest = st.getIntOr("pilgrimDeepest", 0);
			s.pilgrimages = st.getIntOr("pilgrimages", 0);
			s.pilgrimBest = st.getIntOr("pilgrimBest", 0);
			s.skin = st.getStringOr("skin", "");
			s.skinSignature = st.getStringOr("skinSignature", "");
			state.souls.put(id.get(), s);
		}
		state.landmarksBuilt = tag.getBooleanOr("landmarks", false);
		// a world saved before 3.4 has no wind seed: it keeps the streams it was made with
		state.windSeed = tag.getLongOr("windSeed", 0L);
		state.windChosen = true;
		state.mapScale = tag.getDoubleOr("mapScale", 1.5);
		state.windVersion = tag.getIntOr("windVersion", 1);
		for (String k : tag.getStringOr("paradisoChanged", "").split(",")) {
			if (k.split(":").length == 3) {
				state.paradisoChanged.add(k);
			}
		}
		for (String k : tag.getStringOr("roadsCleared", "").split(",")) {
			int colon = k.indexOf(':');
			if (colon > 0) {
				try {
					state.roadsCleared.add(((long) Integer.parseInt(k.substring(0, colon)) << 32) | (Integer.parseInt(k.substring(colon + 1)) & 0xFFFFFFFFL));
				} catch (NumberFormatException ignored) {
					// a damaged entry: that chunk is looked at again
				}
			}
		}
		if (tag.contains("windEdits")) {
			ListTag edits = tag.getListOrEmpty("windEdits");
			state.windEdits = new java.util.ArrayList<>();
			for (int i = 0; i < edits.size(); i++) {
				state.windEdits.add(edits.getDoubleOr(i, 0));
			}
		}
		ListTag place = tag.getListOrEmpty("antaeus");
		if (place.size() == 4) {
			state.antaeus = new double[]{place.getDoubleOr(0, 0), place.getDoubleOr(1, 0), place.getDoubleOr(2, 0), place.getDoubleOr(3, 0)};
		}
		state.spineBuilt = tag.getBooleanOr("spine", false);
		state.spinesBuilt = tag.getBooleanOr("spines", false);
		state.lairsBuilt = tag.getBooleanOr("lairs", false);
		state.moreLairsBuilt = tag.getBooleanOr("moreLairs", false);
		state.purgatoryIsland = tag.getBooleanOr("purgatoryIsland", false);
		state.forgeBuilt = tag.getBooleanOr("forge", false);
		state.roseBuilt = tag.getBooleanOr("paradisoRose", false);
		state.ascentBuilt = tag.getBooleanOr("purgatoryAscent", false);
		CompoundTag guardians = tag.getCompoundOrEmpty("guardianNext");
		for (String key : guardians.keySet()) {
			state.guardianNext.put(key, guardians.getLongOr(key, 0L));
		}
		CompoundTag shrineTag = tag.getCompoundOrEmpty("shrines");
		for (String key : shrineTag.keySet()) {
			state.shrines.put(key, shrineTag.getIntOr(key, 0));
		}
		CompoundTag fakeTag = tag.getCompoundOrEmpty("fakeRests");
		for (String key : fakeTag.keySet()) {
			state.fakeRests.put(key, fakeTag.getIntOr(key, 0));
		}
		state.fraudSpent.addAll(tag.getCompoundOrEmpty("fraudSpent").keySet());
		state.labyrinths.addAll(tag.getCompoundOrEmpty("labyrinths").keySet());
		state.gatehouses.addAll(tag.getCompoundOrEmpty("gatehouses").keySet());
		state.vulcanForges.addAll(tag.getCompoundOrEmpty("vulcanForges").keySet());
		state.wallRooms.addAll(tag.getCompoundOrEmpty("wallRooms").keySet());
		state.arenaSealed = tag.getBooleanOr("arenaSealed", false);
		state.luciferDefeats = tag.getIntOr("luciferDefeats", 0);
		state.luciferId = tag.read("lucifer", UUIDUtil.CODEC).orElse(null);
		state.luciferNextSpawn = tag.getLongOr("luciferNext", 0L);
		state.starterAltar = GlobalSpot.load(tag, "starterAltar");
		state.hall = GlobalSpot.load(tag, "hall");
		state.pilgrimStone = GlobalSpot.load(tag, "pilgrimStone");
		ListTag pilgrimList = tag.getListOrEmpty("pilgrims");
		for (int i = 0; i < pilgrimList.size(); i++) {
			CompoundTag pt = pilgrimList.getCompoundOrEmpty(i);
			state.pilgrims.add(new Pilgrim(pt.getStringOr("name", ""), pt.getIntOr("ticks", 0), pt.getIntOr("deepest", 0),
					pt.getBooleanOr("done", false), pt.getStringOr("where", "")));
		}
		ListTag waymarkList = tag.getListOrEmpty("waymarks");
		for (int i = 0; i < waymarkList.size(); i++) {
			CompoundTag wt = waymarkList.getCompoundOrEmpty(i);
			Optional<UUID> owner = wt.read("owner", UUIDUtil.CODEC);
			if (owner.isPresent()) {
				state.waymarks.add(new Waymark(wt.getIntOr("id", 0), owner.get(), wt.getStringOr("ownerName", ""), wt.getStringOr("name", ""),
						wt.getIntOr("x", 0), wt.getIntOr("z", 0), wt.getIntOr("colour", 0), wt.getBooleanOr("shared", false)));
			}
		}
		state.nextWaymark = tag.getIntOr("nextWaymark", 1);
		ListTag chronicleList = tag.getListOrEmpty("chronicle");
		for (int i = 0; i < chronicleList.size(); i++) {
			CompoundTag ct = chronicleList.getCompoundOrEmpty(i);
			state.chronicle.add(new Chronicled(ct.getLongOr("at", 0L), ct.getStringOr("text", "")));
		}
		ListTag contractList = tag.getListOrEmpty("contracts");
		for (int i = 0; i < contractList.size(); i++) {
			CompoundTag ct = contractList.getCompoundOrEmpty(i);
			Optional<UUID> poster = ct.read("poster", UUIDUtil.CODEC);
			Optional<UUID> target = ct.read("target", UUIDUtil.CODEC);
			if (poster.isEmpty() || target.isEmpty()) {
				continue;
			}
			Contract c = new Contract(ct.getIntOr("id", 0), poster.get(), ct.getStringOr("posterName", ""), target.get(),
					ct.getStringOr("targetName", ""), ct.getIntOr("hearts", 1), ct.getLongOr("expires", 0L));
			ListTag hunters = ct.getListOrEmpty("hunters");
			for (int j = 0; j < hunters.size(); j++) {
				hunters.getCompoundOrEmpty(j).read("id", UUIDUtil.CODEC).ifPresent(c.hunters::add);
			}
			state.contracts.add(c);
		}
		state.nextContract = tag.getIntOr("nextContract", 1);
		ListTag companyList = tag.getListOrEmpty("companies");
		for (int i = 0; i < companyList.size(); i++) {
			CompoundTag t = companyList.getCompoundOrEmpty(i);
			Optional<UUID> leader = t.read("leader", UUIDUtil.CODEC);
			if (leader.isEmpty()) {
				continue;
			}
			Company c = new Company(t.getStringOr("name", "?"), t.getStringOr("tag", "?"), leader.get(), t.getLongOr("founded", 0L));
			ListTag members = t.getListOrEmpty("members");
			for (int k = 0; k < members.size(); k++) {
				members.getCompoundOrEmpty(k).read("id", UUIDUtil.CODEC).ifPresent(c.members::add);
			}
			state.companies.add(c);
		}
		ListTag deedList = tag.getListOrEmpty("sideDeeds");
		for (int i = 0; i < deedList.size(); i++) {
			CompoundTag t = deedList.getCompoundOrEmpty(i);
			state.sideDeeds.add(new SideDeed(t.getStringOr("side", ""), t.getIntOr("circle", 0), t.getIntOr("points", 0), t.getLongOr("millis", 0L)));
		}
		CompoundTag holds = tag.getCompoundOrEmpty("sideHolds");
		for (String k : holds.keySet()) {
			state.sideHolds.put(k, holds.getStringOr(k, ""));
		}
		ListTag restList = tag.getListOrEmpty("companyRests");
		for (int i = 0; i < restList.size(); i++) {
			CompoundTag t = restList.getCompoundOrEmpty(i);
			GlobalSpot altar = GlobalSpot.load(t, "altar");
			if (altar != null) {
				state.companyRests.add(new CompanyRest(t.getStringOr("company", ""), t.getStringOr("name", ""), altar, t.getLongOr("founded", 0L)));
			}
		}
		ListTag stallList = tag.getListOrEmpty("stalls");
		for (int i = 0; i < stallList.size(); i++) {
			CompoundTag t = stallList.getCompoundOrEmpty(i);
			Optional<UUID> owner = t.read("owner", UUIDUtil.CODEC);
			GlobalSpot at = GlobalSpot.load(t, "at");
			if (owner.isPresent() && at != null) {
				state.stalls.add(new Stall(owner.get(), t.getStringOr("ownerName", ""), at, t.getStringOr("item", ""), t.getIntOr("count", 1), t.getIntOr("price", 1)));
			}
		}
		ListTag wardList = tag.getListOrEmpty("wards");
		for (int i = 0; i < wardList.size(); i++) {
			CompoundTag wt = wardList.getCompoundOrEmpty(i);
			Optional<UUID> owner = wt.read("owner", UUIDUtil.CODEC);
			GlobalSpot at = GlobalSpot.load(wt, "at");
			if (owner.isPresent() && at != null) {
				state.wards.add(new Ward(owner.get(), wt.getStringOr("ownerName", ""), wt.getStringOr("name", ""), at, wt.getLongOr("expires", 0L)));
			}
		}
		CompoundTag firstsTag = tag.getCompoundOrEmpty("firsts");
		for (String key : firstsTag.keySet()) {
			state.firsts.put(key, firstsTag.getStringOr(key, ""));
		}
		state.keysSerial = tag.getIntOr("keysSerial", 1);
		state.keysClaimed = tag.getBooleanOr("keysClaimed", false);
		String holder = tag.getStringOr("keysHolder", "");
		state.keysHolder = holder.isEmpty() ? null : UUID.fromString(holder);
		state.keysHolderName = tag.getStringOr("keysHolderName", "");
		state.keysSeen = tag.getLongOr("keysSeen", 0L);
		state.whiteMap = tag.getIntOr("whiteMap", -1);
		ListTag captiveList = tag.getListOrEmpty("captives");
		for (int i = 0; i < captiveList.size(); i++) {
			CompoundTag ct = captiveList.getCompoundOrEmpty(i);
			Optional<UUID> id = ct.read("id", UUIDUtil.CODEC);
			GlobalSpot from = GlobalSpot.load(ct, "from");
			if (id.isPresent() && from != null) {
				state.captives.put(id.get(), new Captive(ct.getIntOr("cell", 0), from, ct.getStringOr("mode", "survival")));
			}
		}
		return state;
	}
}
