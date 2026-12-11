# Boss design (2026-12-11)

This redesign follows the report "Crafting the Perfect Boss" (https://claude.ai/artifact/VhBYUSEaBJQ1cmXwPYcvqP). Its
thesis: a great boss is an exam the game has already taught the player to take, given as a performance. It changes how
the fights are built, not their numbers. The balance pass of the same day (docs/BOSS_BALANCE.md: wrath, notches, the hit
cap, forged arms, Lucifer's traitors) still stands. Wind-up tints, danger marks, parry windows and instant light hits are
unchanged. None of this has been playtested yet.

## The player's verbs

A boss is built from questions about what the player can do. These are Hellcraft's verbs:

| Verb | How it's done | Where it's taught |
|---|---|---|
| Move off a mark | walk out of red | the danger language, every fight |
| Jump | jump a purple ring or beam | Minos's tail |
| Block and parry | raise the weapon or shield (a parry if raised just before the white flash) | Lessons "guard", Minos's claw |
| Roll | the Dash key: i-frames, stamina | Lessons "roll", Cerberus |
| Light and heavy blows | click, or hold for the heavy (stamina), finishers at the end of a chain | Lessons "swing", Plutus |
| Blood Art | R with a Hell weapon once the blood is full | Hell weapons, Vulcan |
| Ranged | bows (weakened against bosses that walk) | Geryon (he flies, arrows hurt fully) |
| Tools in hand | Ariadne's Thread, Seraph Wings, relics | the Labyrinth (Minotaur), Paradiso |
| Read, then act | feints, colours called aloud, where you're going | Geryon, Farinata, the Fallen Seraph |

## How the laws became rules

These rules are shared by every guardian (`hazard/guardian/GuardianFight`):

| Law | Rule in the game |
|---|---|
| 1. Teach, then test | **Act I** is the testing ground: one blow at a time, pauses 15% longer. The Fallen Seraph uses honest blows only until he's lost a fifth of his health. |
| 2. Every attack asks a movement question | Each guardian has blows for different directions: in, out, aside, up, and through. |
| 3. Memory, reaction, skill | `pick()` chooses by weight and never repeats a blow twice running (no more fixed rotations). Strings branch at random (claw then claw, or claw then tail). |
| 4. Telegraph by threat in 2+ channels | Kept: a mark on the ground, the boss's tint, a sound, and words. New blows add a cue of their own (the feint's purple glitter, the backwash's low draw of water). |
| 5. Risky play pays more | **Openings**: after a parry, or after one of its big blows missed, a guardian is open for a moment (gold sparks). Blows land 35% harder, a heavy blow or a Blood Art 70% harder, and the style meter scores them as PUNISH. A parry also breaks the string it began. |
| 6. Phases change the rules | **Act II** (below two thirds) layers new blows over the old ones and adds strings of 2 or 3 blows whose last one is the dangerous one. **Act III** (below a third, the last stand) changes the rules in each guardian's own way. Each boss gets one honest subversion at most. |
| 7. Performance | Every boss gets a sentence of personality, and its moves act it out. The last stand is announced in its voice and then in plain words. |
| 8. Shut the safe strategies | **No keeping away**: if every fighter stays out of range for about 2.5 seconds, the guardian uses its gap-closer. The old rules still apply: archers are pulled in, perches are dragged down, no building in a lair, and a boss heals when nobody hurts it. |
| Climax | **The finishing blow**: the first fatal blow leaves a guardian kneeling on 1 health for 100 fight ticks. Any fighter's blow finishes it (the FINISHING BLOW feat, and everyone is told who struck it). If nobody strikes in time, it rises with 12% of its health. Lucifer's true form slumps with every face open, and the last blow must land on a face or a hand. Slay commands and `/kill` go straight through (`bossFinishingBlow`). |

## The guardians

Each guardian has an exam (what it tests), a performance (who it is), and what changes in each act.

### Minos (Lust): the danger language
- **Exam:** can you block the white, jump the purple and leave the red, first one colour at a time and then mixed?
- **Performance:** the judge, deliberate and ceremonial. Every blow is a verdict.
- **Act I:** claw (white), tail (purple), sentence (red), one at a time. The tail's sweep spends him, so he's open afterwards.
- **Act II:** everyone is sentenced at once, and the Coil joins. His claw comes in strings: claw then claw, or claw then tail (block, then jump).
- **Act III, the Verdict:** he calls three colours aloud ("WHITE... RED... PURPLE!"), then strikes them in that order. The last is always the tail, which goes round twice and leaves him open.
- **Gap-closer:** a sentence in act I, then the Coil.

### Cerberus (Gluttony): the roll and its stamina
- **Exam:** can you roll through a string without spending all your stamina, and be ready for the last bite?
- **Performance:** a starving beast whose three heads never agree.
- **Act I:** bite (white), maws (red cone: get behind him), filth, howl. A charge into nothing leaves him skidding and open.
- **Act II:** **Three Heads**: two quick red snaps from either side, then the white bite. Parry the bite, or roll through it and he overreaches (an opening). After the maws he either howls or charges.
- **Act III, the mire rises:** his filth lasts twice as long, his charges leave a trail of it, and every blow he lands heals him.
- **Gap-closer:** the charge, now in every act.

### Plutus (Greed): the heavy blow, and the player's own greed
- **Exam:** do you know when to commit to a heavy blow?
- **Performance:** a swollen miser who hurls his wealth and then scrambles after it.
- **Act I:** fist (white), gold rain, lunge, Pape Satàn. A lunge that lands on nobody leaves him stuck and open.
- **Act II:** the Mint's coins, and **the gilded hide**: light blows do 40% until three heavy blows (or finishers, or Blood Arts) crack it. That leaves him bare, staggered and open, and he gilds again 360 ticks later. His fist comes in strings: fist, fist, then the lunge.
- **Act III, the Scramble:** he flings five piles of his hoard across the lair and waddles after them instead of you. Each pile he reaches heals him 3% and gilds him again. A fighter who stands on a pile first scatters it.
- **Gap-closer:** the lunge.

### Phlegyas (the Styx): in or out
- **Exam:** can you read the water: in close, or out by the rail?
- **Performance:** a furious ferryman who swings first and asks no questions.
- **Act I:** oar (white line), sweep (purple), wave (red ring at the edge: get in close), grab. An oar that strikes only planks sticks there and leaves him open.
- **Act II:** the sullen's hands, and strings of oar then sweep. The **Backwash** is new: the opposite of the wave, a red disc round him (get out). It has its own words, a low draw of water and bubbles, so you have two water moves to tell apart.
- **Act III, the Tide:** every blow is followed by a wave or a backwash, chosen at random.
- **Gap-closer:** the grab.

### The Furies, with Medusa (Dis): attention
- **Exam:** which sister is coming, and where are your eyes?
- **Performance:** a shrieking mob of sisters who take turns, then call a worse sister.
- **Act I:** talons (white), lash, shriek, tears. Talons that strike only ground leave that Fury crouched and open.
- **Act II:** Medusa rises (look away), and the sisters strike in turns: a dive, then another sister's lash or tears.
- **Act III, sisters together:** two Furies dive at once, a beat apart, so you parry one and then the other. Medusa looks more often.
- **Gap-closer:** the talons.

### Farinata (Heresy): memory, then reaction
- **Exam:** can you learn the tombs' patterns, then find the gap he hides in them?
- **Performance:** a proud noble who won't rise to fight you. He commands.
- **Act I:** Disdain (white line), the pyres (three patterns), Exile. An Exile that catches nobody leaves his fire low and him open.
- **Act II:** every command fires twice, a fourth pattern chases round the ring, and the pyres can come with Disdain running through them.
- **Act III, he sees what will be, not what is** (Inferno X: the damned know the future, not the present): his Disdain and his new **Prophecy** aim where you'll be when they land, worked out from your last few steps. Stop, or turn.
- **Gap-closer:** Disdain (it reaches 20 blocks).

### The Minotaur (Violence): the arena and the tool in hand
- **Exam:** can you bait his charge into the rock, or carry Ariadne's Thread, and punish the stun?
- **Performance:** blind fury, a beast that can't stop once it starts.
- **Act I:** gore (white), stomp, frenzy, charge. A stun from the rock or the Thread now opens him. Roll through a charge as it reaches you and he overshoots and stumbles ("Olé!"), which also opens him.
- **Act II:** two charges in a row, and the horns come with the hoof (gore, then stomp).
- **Act III, he can't stop:** he charges up to five times in a row until the rock, the Thread or a roll stops him. Those are the only openings left.
- **Gap-closer:** the charge.

### Geryon (Fraud): telling true from false
- **Exam:** can you tell a true blow from a false one? Also, can you shoot something that flies? (Arrows hurt him fully.)
- **Performance:** a kindly face on a serpent, with a lie in every move.
- **Act I:** sting (white), dive, coils, false faces. He sinks low after each blow.
- **Act II:** venom, and the **feint**: a purple glitter on his face as he rises means the first white flash is false. He laughs, and the true sting comes 18 ticks later, so parry the second flash.
- **Act III, his one honest lie (the subversion):** he bows his head as if beaten ("I yield...") and can't be hurt meanwhile. Then he rises laughing ("in the circle of FRAUD?"). From then on most of his stings are feints and he makes four false faces.
- **Gap-closer:** the dive.

### Vulcan (the Forge of Dis): rhythm and the Blood Art
- **Exam:** can you read the smith's rhythm and spend your Blood Art in his openings? You meet him after Lucifer, with Hell weapons.
- **Performance:** a limping smith, slow and heavy. Every blow is a hammer on an anvil.
- **Act I:** strike (white), Hammerfall (red then purple), molten rain, chains, forge-born. Hammerfall jars his bad leg where he lands, which opens him.
- **Act II:** the seams, the rhythm (strike, strike, then Hammerfall), and **red-hot**: he rings his anvil and the heat goes into him, so blows do 50% until a Blood Art or a parry quenches him. That leaves him steaming, staggered and open.
- **Act III, the heat never leaves:** a quench holds for only 240 ticks before he's red-hot again, so the fight turns on when you spend your Blood Art.
- **Gap-closer:** Hammerfall or the chains.

### The Seraph (Paradiso): the final exam
- **Exam:** everything, back to back, and last of all the hardest verb, the parry.
- **Performance:** an examiner, not an enemy. It bows when you pass.
- **Act I:** wing-blow (white), fire, the coal, the Gloria (run in), the Angelic Guard. A Gloria that burns nobody leaves it veiled and open.
- **Act II:** the turning heavens, and pairs that ask opposite things: the wing-blow, then the Gloria (block, then run IN).
- **Act III, the last question is the parry (the verb switch):** its wings strike in threes, and blows do only 30% unless a parry has opened it. The fight turns from dodging to deflecting.
- **Gap-closer:** the coal.

## Lucifer

Lucifer's fight was already built in this shape: the Fallen Seraph's posture duel, then the Emperor's weak points, with
the traitor seals at two thirds and one third as rule changes and the Seraph breaking into the Emperor as the second bar.
It gets two changes:
- **The Fallen Seraph sizes you up first:** until he's lost a fifth of his health he uses honest blows only (no feints, no lunge-and-slash), then the lies begin. This is teach, then test, inside the duel.
- **The Emperor's finishing blow:** his first fatal blow breaks his posture instead. He slumps with every face and hand open, and someone must strike the last blow on one of them. If nobody does before he rises, he comes back with 8% of his health. Then comes the death and the climb out, as before.

## Checking it
- `bash tools/dev/smokelocal.sh` or CI: every new attack runs by name (`verdict`, `heads`, `charge`, `backwash`,
  `prophecy`, `feint`, `stoke`). Minos is woken, given a fatal blow, checked to be kneeling on 1 health, and finished.
- Untested in play: the opening multipliers, the act thresholds, the string timings, and how readable the new tells are
  (the feint's glitter, the backwash's mark). Tune the telegraphs and timings first and health last.
