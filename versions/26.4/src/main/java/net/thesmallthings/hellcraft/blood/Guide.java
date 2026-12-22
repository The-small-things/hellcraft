package net.thesmallthings.hellcraft.blood;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.thesmallthings.hellcraft.config.HellConfig;
import net.thesmallthings.hellcraft.world.Spine;

import java.util.ArrayList;
import java.util.List;

/**
 * "The Pilgrim's Guide", by Virgil: everything a new soul needs to know, page by page. The pages fill the Journal
 * screen (J), which the server sends them to (JournalPayload). The numbers come from the config, so they never go
 * stale.
 */
public final class Guide {
	private Guide() {
	}

	/** A page: a title and its lines (an empty line is a gap). */
	public record Page(String title, List<String> lines) {
	}

	public static List<Page> pages(MinecraftServer server) {
		HellConfig c = HellConfig.get();
		HellState.GlobalSpot altar = HellState.get(server).starterAltar;
		String altarAt = altar != null ? " (" + altar.pos().getX() + ", " + altar.pos().getY() + ", " + altar.pos().getZ() + ")" : "";
		BlockPos east = Spine.start(Spine.Way.EAST);

		List<Page> pages = new ArrayList<>();
		pages.add(page("THE PILGRIM'S GUIDE",
				"",
				"Abandon all hope, ye who enter here.",
				"",
				"This world is Dante's Inferno: nine rings, called circles, around a pit. Lucifer waits at the centre (0, 0).",
				"",
				"  — Virgil"));
		pages.add(page("THE JOURNEY",
				"1. Go down through Hell's nine circles to the pit at the centre.",
				"2. Defeat Lucifer there.",
				"3. Climb out to Purgatory and up its mountain.",
				"4. Rise through Paradiso's nine spheres to the Celestial Rose.",
				"",
				"The Nether (the Forge of Dis) is a workshop you can visit at any time."));
		pages.add(page("HEARTS",
				"You begin with " + c.startHearts + " hearts and can hold " + c.maxHearts + ".",
				"",
				"Kill a player: take a heart. Die to one: lose a heart.",
				c.pveDeathsCostHearts ? "Monsters and the circles take hearts too." : "Monsters and the circles can't take your hearts.",
				"",
				"/withdraw turns your hearts into Blood Heart items. Right-click one to get the heart back."));
		pages.add(page("BLOOD FRAGMENTS",
				"Monsters killed by players drop Blood Fragments, more the deeper you go.",
				"",
				"Farming thins the blood: the more you kill in a short time, and above all in one spot, the rarer the drops. Monsters killed by a fall, lava or drowning rarely drop any. Move on, or rest a while, and the drops come back.",
				"",
				"Hold " + c.fragmentsPerHeart + " in one stack and right-click to turn them into a Blood Heart.",
				"",
				"They also craft hell weapons and blood armour."));
		pages.add(page("OUT OF HEARTS",
				"At 0 hearts you become a ghost and can't leave the place you died.",
				"",
				"A friend can revive you at a Blood Altar for " + c.reviveCostHearts + " Blood Hearts. You come back with "
						+ c.reviveHearts + " hearts.",
				"",
				"/revive explains how. Ghosts can use /ghost."));
		pages.add(page("FAIR PLAY",
				c.sanctuaryNoPvp ? "No fighting other players in the Dark Wood, on the Shore or in Limbo." : "Players can fight anywhere.",
				"",
				c.newcomerGraceMinutes > 0 ? "New souls: for your first " + c.newcomerGraceMinutes + " minutes of play, players can't take your hearts. "
						+ "\"(new)\" shows after your name. Attack a player and it ends." : "",
				"",
				"Killing someone with less than half your hearts takes nothing, and gives you Cain's Mark: you glow for "
						+ c.cainMarkMinutes + " minutes, and whoever kills you gets " + c.cainBountyHearts + " Blood Hearts."));
		pages.add(page("BLOOD ALTARS",
				"Build one: a respawn anchor on a 3x3 of crying obsidian. There is one by the Gate of Hell" + altarAt + ".",
				"",
				"Right-click it to revive a ghost, buy a Ward (protection from circle hazards), or set your respawn there"
						+ (c.bindCostHearts == 0 ? " (free)." : " (" + c.bindCostHearts + " Blood Hearts).")));
		if (c.prestige) {
			pages.add(page("PRESTIGE",
					"Prestige trades your hearts for a higher max and a bonus you keep. There are 7 ranks.",
					"",
					"1. Fill up to your max hearts (" + c.maxHearts + " at first).",
					"2. At a Blood Altar, click Prestige (the feather).",
					"3. Your hearts drop to " + c.prestigeResetHearts + ", your max goes up by " + c.prestigeHeartBonus
							+ " for good, and you get the next bonus.",
					"",
					"Mind: dropping to " + c.prestigeResetHearts + " hearts makes you easier to kill until you fill up again.",
					"",
					"Your rank shows as a cross before your name (I to VII). It's also called the Seven P's: in Dante, an angel "
							+ "carves seven P's (for sins) on every brow at Purgatory, and each terrace burns one away."));
			pages.add(page("PRESTIGE BONUSES",
					"You keep every bonus you earn:",
					"1: 30% less fall damage",
					"2: monsters drop Blood Fragments 10% more often",
					"3: 25% less knockback",
					"4: 5% faster walking",
					"5: +1 luck (better loot)",
					"6: hunger drains more slowly",
					"7: the circles' hazards (wind, mud and the like) can't touch you"));
		}
		pages.add(page("COMING BACK",
				"Vigil Candle (craft: torch, bone, string): right-click to light it where you stand. Next time you die, you respawn there.",
				"",
				"Soul Anchor (from bosses and loot): keep it in your inventory. Next time you die, you come back where you died."));
		pages.add(page("KEEPING MONSTERS OFF",
				"Warding Censer (craft: an iron chain, 2 iron ingots, 3 Blood Fragments and a soul torch): hold it in either hand and thieves and other lesser monsters stay " + c.censerRadius + " blocks away from you.",
				"",
				"It burns only while it is keeping something off: " + Censer.SECONDS / 60 + " minutes in all. Mend it with Blood Fragments at an anvil.",
				"",
				"A monster you strike comes for you all the same for 10 seconds. Bosses, champions and the biggest monsters ignore it, and those with bows can still shoot from further off.",
				"",
				"Vigil Brazier: for a camp or a base. Feed it Blood Fragments and no monster appears within " + c.brazierRadius + " blocks while it burns."));
		pages.add(page("FINDING THE WAY",
				(net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "Four roads (east, south, west and north) run from the Gate of Hell down to the Well of Giants. Follow one and you can't get lost." : "Every cliff has a way down every 30 degrees, like the hours on a clock: a ramp to the circle below."),
				"",
				(net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "Off the road, every cliff has a way down every 30 degrees, like the hours on a clock." : "The rivers are crossed on causeways due east, south, west and north of the pit, and the Walls of Dis only at their four gates."),
				"",
				"The compass at the top of the screen points to the next way down (red arrow) and the nearest Rest (gold diamond).",
				"",
				"M opens the Map of Hell. J opens the Pilgrim's Journal: its first page says where you are and where to go next."));
		pages.add(page("THE CIRCLES",
				"Each has a rule. What to do:",
				"Lust: the white wind streams carry you down the circle (step in; sneak to let go)",
				"Gluttony: the mud sinks you if you stand still (keep moving, or stand on roots, stone, planks)",
				"Greed: gold draws hoarders that steal it (stash it, or kill them to get it back)",
				(net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "Wrath: hands drag you under where the Styx bubbles (keep to the roads, or take a boat)" : "Wrath: hands drag you under where the Styx bubbles (keep to the causeways, or take a boat)"),
				"Heresy: darkness (a roof)",
				"Sands: falling fire (roof, water)",
				"Fraud: invisible foes (watch for swirls)",
				"Treachery: cold (leather, campfire); grey, cracked ice gives way into crevasses (go round it); Frostbites throw ice that freezes you"));
		pages.add(page("THE NOBLE CASTLE",
				(net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "Halfway across Limbo, the east road runs through a castle of seven walls. Inside is the only green meadow in Hell." : "Halfway across Limbo, due east, south, west and north of the pit, stand castles of seven walls. Inside is the only green meadow in Hell."),
				"",
				"The shades of the great poets and thinkers live there. Right-click one to talk: a tip, a page for your Codex, and trades for emeralds.",
				"",
				"Ovid sells potions for Lust's wind and the Styx; Aristotle an ender chest to keep gold from the hoarders."));
		pages.add(page("THE FERRY",
				(net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "A watchtower stands on the Fen's shore beside each road, with two beacons on top." : "A watchtower stands on the Fen's shore due east, south, west and north of the pit, with two beacons on top."),
				"",
				"Light both (flint and steel) and a ferry comes out of the fog. Right-click it to board: it carries you across the Styx to the gate of Dis.",
				"",
				"Phlegyas, the ferryman, has four landings out on the water, on the diagonals between the roads (the map marks them): walk into one's ring of braziers (or light the east tower's beacons) and he rises. Beat him and his ferry is yours."));
		pages.add(page("VIRGIL'S RESTS",
				"Eight safe camps in every circle, one beside each road and four between them: soul fire, a supply chest and a Blood Altar. (Malebolge has only the four by the roads: any other Rest there is a trick.)",
				"",
				"No hazards or monsters there. Set your respawn at its altar.",
				"",
				"Travel (at any altar) teleports you to a Rest you've found.",
				"",
				"Name a Rest: stand in it and type /rest name and then the name. Only you see it, in your travel menu, on your map and here. /rest list shows your names.",
				"",
				"Ruined altars (a respawn anchor on crying obsidian among broken pillars) and altars players build: right-click one to remember it, and you can travel there too. /rest name beside it names it. A ruined altar is a small safe camp: no monsters or hazards within 10 blocks.",
				"",
				"/circle shows the nearest one."));
		boolean combat = net.thesmallthings.hellcraft.combat.Combat.on();
		if (combat) {
			pages.add(page("FIGHTING",
					"Hell's way of fighting belongs to the hell weapons (the Bloodletter, the Reaper of Minos and the Tithe Axe): combos, heavy blows, guarding, parrying and the dodge roll need one in your main hand. With anything else you fight as in Minecraft (a shield still blocks).",
					"",
					"Stamina: the thin gold bar over your hunger. Rolling, guarding and heavy blows spend it; it comes back a moment after you stop.",
					"",
					"Swings: with a hell weapon, the attack key swings it and hits everything in its path, not just what's under the crosshair. Only monsters and players are caught in the arc; anything else you must aim at.",
					"",
					"Combos: click again as a swing ends and the next move follows. The last move of a chain hits hardest.",
					"",
					"Style in boss fights: each move goes stale if you repeat it, so play the chain through. Feats (finishers, heavy blows, timed parries, ripostes, dodges through a blow, counters) raise a multiplier up to x2; getting hit resets it.",
					"",
					"Heavy blow: hold the attack key instead of tapping it. It is slower, costs stamina and hits about twice as hard.",
					"",
					"Dodge roll: with a hell weapon in hand, press Dash (Left Alt) to roll the way you're moving (standing still, you hop back). It costs stamina, and in the middle of the roll blows pass through you, a boss's too. Sidestep leggings make it cheaper, longer and safer; without a hell weapon, they give their old dash instead.",
					"",
					"Lock on: look at a monster or a boss and press V. The view holds on it from over your shoulder, so you circle it and roll any way while still facing it. Flick the mouse to one side for the next foe; press V again to let go. It never locks on to players. (The view behind you can be turned off: /hellcraft-client settings.)",
					"",
					"Rush: locked on to a foe well away from you, with a hell weapon in hand, hold forward and press Dash. You rush right up to it for a little more stamina than a roll, and an attack pressed on the way lands as you arrive.",
					"",
					"Guard: hold right-click with a hell weapon in your main hand (and nothing to use in the other). It turns aside most of a blow from the front, not arrows or blasts, and each blow costs stamina. Out of stamina, the guard breaks and the weapon is beaten down for a moment.",
					"",
					"Parry: raise the guard just before the blow lands. Nothing gets through, the attacker reels, you strike them back for most of a hit, and you get stamina back. A boss's white flash can be parried this way (with a shield too), and the parry hurts it. A hell weapon gives you a slightly longer moment to parry a monster's or a boss's blow, and a player's when they fight with an ordinary weapon.",
					"",
					"A shield still blocks everything and costs no stamina, but it is slower to raise."));
		}
		pages.add(page("HELL WEAPONS",
				"Craft the Bloodletter with Blood Fragments. The Reaper of Minos, Tithe Axe and Blood Pickaxe also cost Blood Hearts.",
				"",
				combat ? "Hits and kills charge them. When full, press the Blood Art key (R; Controls, Hellcraft) for its special attack."
						: "Hits and kills charge them. When full, right-click for a special attack.",
				"",
				"Sneak + right-click (Blood Oath): pay 3 hearts of health for 30 s of full power.",
				"",
				combat ? "Each fights its own way. Bloodletter: four quick cuts, the third a spin that catches everything round you, the last a thrust that opens the deepest wound; hold for a long lunge. Reaper of Minos: two great sweeps and a full turn that drags what it reaps towards you. Tithe Axe: a chop, an upward rip, and held, a slam that shakes the ground round where it lands."
						: ""));
		pages.add(page("BLOOD ARMOUR",
				"Craft diamond armour with 4 Blood Fragments per piece.",
				"",
				"2 pieces: your hits heal you. 4 pieces: more healing, Regeneration when nearly dead, and Resistance during a Blood Oath."));
		pages.add(page("THE GUARDIANS",
				"Eight bosses wait in rings of soul fire, each in its own circle. Each has four lairs there, one in each quarter of Hell: fight it in whichever is nearest. The Map of Hell (M) shows them all:",
				"Minos (Lust), Cerberus (Gluttony), Plutus (Greed), Phlegyas (the Fen, four landings on the water)",
				"The Furies (just inside the Walls of Dis), Farinata (Heresy)",
				"The Minotaur (the Wood of Suicides), Geryon (the edge of the great cliff, in the Burning Sands)",
				"None blocks the way down. First win against each: " + c.guardianHearts + " Blood Hearts, a Soul Anchor and enchanted books.",
				"Beat one and its lair keeps a lift for you: stand in the soul fire in the middle for 3 seconds to go down to the next circle "
						+ "(Minos, Cerberus, Plutus, Farinata and the Minotaur).",
				"Each guardian says something about Lucifer as it falls: the Codex's page on the Emperor fills in.",
				"",
				"Every fight has three acts. In the first, one blow at a time. Below two thirds of its health it adds new blows to the old "
						+ "ones and strikes in strings (the last blow of a string is the dangerous one). Below a third, its last stand, it changes "
						+ "the rules its own way: it says how.",
				"Guardians step into their blows, so backing straight away rarely saves you: roll past a blow, or round behind. Most have "
						+ "an answer for someone who stays behind them too.",
				"Gold sparks mean it's open (after a parry, or a big blow that missed): your blows land harder, a heavy blow or a Blood Art hardest.",
				"Keeping away won't wear it down: it closes the gap, and it heals when nobody hurts it.",
				"Its first fatal blow leaves it kneeling: strike the finishing blow before it rises."));
		pages.add(page("THE CIRCLES' ENCHANTMENTS",
				"Five enchantments only Hell gives, each found as a book in one circle. Put them on at an anvil, or join two books of the same "
						+ "level for the next one.",
				"Windstep (boots, faster walking): the lovers of Lust drop it.",
				"Quickening (weapons, faster blows): Greed's vaults, and the hoarders drop it.",
				combat ? "Sidestep (leggings): the caches in Wrath's watchtowers (one by each road, more scattered across the Fen), and the wrathful drop it. "
						+ "Your dodge roll costs less, goes further and is safe for longer."
						: "Sidestep (leggings): the caches in Wrath's watchtowers (one by each road, more scattered across the Fen), and the wrathful drop it. "
						+ "Press Dash (Left Alt) to dash, and dodge a boss's blow.",
				"Steadfast (chestplate, less boss damage): Heresy's tombs, and the heretics drop it.",
				"Judgement (weapons, more damage to bosses): the centaurs of Violence drop it.",
				"Want more? Each comes back: the monsters keep dropping them, a circle's champion often carries its book, and its guardian "
						+ "(Minos, Plutus, Phlegyas, Farinata, the Minotaur) gives you one every time you beat it with a B or better."));
		pages.add(page("RIDES DOWN",
				"Geryon: beat him, then right-click him at the brink of the great cliff. He flies you down to Malebolge, and back up.",
				"",
				"Antaeus: below the Well of Giants. Wait on the crying obsidian by his hand and he sets you down on the ice; wait on the one "
						+ "below to go back up.",
				"",
				"Don't sneak while riding: you'd let go."));
		if (net.thesmallthings.hellcraft.world.SecretWays.on()) pages.add(page("SECRET WAYS",
				(net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "Off the roads, " : "Away from the ramps, ") + net.thesmallthings.hellcraft.world.SecretWays.PER_CIRCLE + " secret ways down hide in each circle from Limbo to "
						+ "Malebolge (" + net.thesmallthings.hellcraft.world.SecretWays.count() + " in all). Each looks like part of its circle: a ruined well, a ring of "
						+ "standing stones, a sinkhole, a vault's trapdoor, a whirlpool, an open tomb, a hollow tree, a sand funnel, a giant golden head.",
				"",
				"Watch for souls rising from a hole. Drop into it (or right-click it) and you float down to the next circle, unhurt.",
				"",
				(net.thesmallthings.hellcraft.world.InfernoGeometry.roads() ? "Found ones are marked on the Map of Hell (M). They're shortcuts only: the roads and ramps always go down too." : "Found ones are marked on the Map of Hell (M). They're shortcuts only: the ramps always go down too.")));
		pages.add(page("STYLE",
				"Bosses rank your STYLE: D C B A S SS SSS and HELLISH, shown on the right of the screen during the fight.",
				"Hits fill the bar. Swap weapons: one used again and again goes stale. Crits, smashes, parries score extra.",
				"Getting hit or holding back drains it.",
				"",
				"From S up, each rank makes you a little faster, quicker to swing and longer in reach, for as long as you hold it.",
				"Spoils follow your average rank. First S and first SSS on a boss: a Blood Heart each."));
		pages.add(page("SUPPLIES",
				"Villages and traders: in the Dark Wood and Limbo. Sugar cane grows by water.",
				"",
				"Loot chests: ruined altars, Virgil's Rests and the tombs in Heresy."));
		pages.add(page("THE SPINES",
				"Four giant spines lead from the edge of the Well of Giants down to Lucifer's pit (north, east, south, west).",
				"",
				"East: " + east.getX() + ", " + east.getY() + ", " + east.getZ(),
				"",
				"No monsters spawn on them."));
		pages.add(page("THE FORGE OF DIS",
				"The Nether's Great Forge is at 0, 70, 0, on a mesa in the Slag Sea. The compass points to it. Vulcan, a boss, waits there.",
				"",
				"Vulcan has more forges all through the Nether, however far you go (about one every 450 blocks, like fortresses): "
						+ "domed halls with four tunnels in. "
						+ "He wakes in whichever one you walk into, and each sleeps on its own once he's beaten there.",
				"",
				"Cross the slag on its crust and keep moving: it cracks and melts if you stand still.",
				"",
				"Vulcan's Anvil: in every one of his forges. Right-click it to forge blood armour infernal (a netherite ingot + "
						+ c.hellforgeCostFragments + " Blood Fragments), trim it (a trim template and a material) or mend it. "
						+ "A smithing table won't take blood armour.",
				"",
				"Hellforge: any anvil on a magma block in the Nether. It upgrades hell weapons for a netherite ingot + " + c.hellforgeCostFragments + " Blood Fragments."));
		pages.add(page("LUCIFER",
				"The final boss, in the pit at the centre (0, 0). Step onto its floor and the fight starts in 30 s; then the pit seals until it ends.",
				"",
				"First an angel, the Fallen Seraph: block his white blows, dodge red and purple. At half health he speeds up.",
				"",
				"Then the Emperor: hit only the hands and faces he leaves down, and hide behind an ice pillar from his wingbeat.",
				"",
				"Win and you choose a reward (/lucifer reward)."));
		pages.add(page("THE CLIMB OUT",
				"When Lucifer dies, everyone still in the pit climbs out to Purgatory. A tunnel also opens behind him for 5 minutes.",
				"",
				"Purgatory is a mountain island in a sea, with seven ledges and a garden on top. In the garden: Lethe (removes your "
						+ "effects), Eunoë (+2 hearts for each win over Lucifer), the Gate of Return home, and the Ascent to Paradiso."));
		pages.add(page("PARADISO",
				"Nine spheres stacked one above the other, then the Empyrean with the Celestial Rose. There are no strongholds: "
						+ "the only way in is the Ascent on Purgatory's summit.",
				"",
				"Each sphere has a short trial. Pass it, then stand in its column of light to rise to the next. Hold sneak in a "
						+ "column to sink back down.",
				"",
				"Falling can't hurt you there: an angel catches you.",
				"",
				"Rewards: a Halo for everyone who beats the Seraph (in the ninth sphere), and Seraph Wings for one of them: the "
						+ "best fighter, if ranked S or better, once per soul. Beatrice's Rose (the bell in the Rose)."));
		pages.add(page("THE PILGRIMAGE",
				"An optional challenge: walk from the Gate of Hell to Purgatory without dying once.",
				"",
				"Start it at the Pilgrims' Stone, across the road from the Hall of the Damned: right-click its lectern twice (or /pilgrimage start there).",
				"",
				"Your time and deepest circle show at the top left. Blood Altars won't carry you; secret ways, lifts and rides are fine.",
				"",
				c.pilgrimageHardcore ? "Die and it ends, and on this server you also become a ghost until revived." : "Die and it ends; you lose nothing more than usual.",
				"",
				"Climb out to Purgatory to finish: a Pilgrim's Shell and your name on the Stone. /pilgrimage abandon gives up."));
		pages.add(page("THE LABYRINTH",
				"Ten blocks out from each of the Minotaur's arenas, in the Wood of the Suicides, stands an old stone arch with darkness in it. Walk through it and you're taken down into the Labyrinth of Crete, a sealed maze deep underground.",
				"",
				"Its walls, roof and floor can't be broken, so the only way to its heart is to walk it. Torches and blocks you bring can mark your way. The pad behind where you came in takes you back up to the arch.",
				"",
				"At its heart lies Ariadne's spool: right-click it for Ariadne's Thread (once each half hour). While you carry it in the maze, a red thread on the floor shows the way to the Minotaur's door. The pad past that door takes you up to the edge of his arena.",
				"",
				"Carry the thread into his fight: every charge of his ends with him stunned, as if he'd hit the wall, and your blows hit him a fifth harder. It's used up when he falls.",
				"",
				"You never need the Labyrinth to fight him."));
		if (c.keysOfPeter) {
			pages.add(page("THE KEYS OF PETER",
					"There is only one set on the server. The angel at Purgatory's gate gives it to the first soul to reach the seventh terrace.",
					"",
					"While you carry them: two more hearts, and a Blood Altar takes you to any Virgil's Rest, even ones you haven't found.",
					"",
					"They can't be put in a chest, an ender chest, a bundle or a shulker box. Their holder glows faintly, and the whole server is told who has them and, now and then, roughly where.",
					"",
					"Die and they fall: whoever picks them up has them. Lose them in the void, or stay away " + c.keysReturnHours
							+ " hours with them, and they go back to the angel. Any old copy crumbles."));
		}
		if (c.unboundGuardians) {
			pages.add(page("THE UNBOUND",
					"Once you have beaten Lucifer, the guardians wake Unbound when you walk into their lairs.",
					"",
					"An Unbound guardian has half as much health again, fights a quarter faster and hits harder.",
					"",
					"It pays more: twice the Blood Fragments, always a treasure roll, and a Blood Heart the first time you beat each one Unbound.",
					"",
					"Anyone in the lair with you faces it Unbound too."));
		}
		pages.add(page("COMMANDS",
				"/hearts: your hearts",
				"/withdraw [n]: turn hearts into Blood Hearts",
				"/circle: where you are, and the nearest Rest",
				"/rest name <name>: name the Rest you're standing in",
				"/revive [name]: bring a ghost back",
				"/guide: open this Journal",
				"",
				"Go with God. He is not down here."));

		return pages;
	}

	private static Page page(String title, String... lines) {
		return new Page(title, List.of(lines));
	}
}
