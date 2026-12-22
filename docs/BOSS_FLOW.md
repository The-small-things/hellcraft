# Flowing fights (after 3.7.2)

Morhaf asked for bosses that move and fight like the ones in a boss-fight video and the Velkhar mod: clean flowing
animation, new attack patterns, and movement for the player to match. Those were inspiration only: every model, move, name,
sound and line of code here is Hellcraft's own.

## What makes a boss flow
1. **No pose ever snaps.** The client blends from whatever pose a boss was in to the next animation (`client/render/boss/PoseFlow`),
   so a string of blows runs together and a cut-short blow melts into the next move.
2. **What hangs, hangs.** Cloaks, beards, tails, ears, wing tips and chains trail behind the body on springs, and whatever
   strikes (fists, horns, the hammer, the oar, blades, claws) leaves a streak in the air (`BossRig`, `render/Ribbon`).
3. **It steps into its blows** (`hazard/Footwork`): `glide` carries the body to its prey during the wind-up, or over an arc for
   a leap; between blows it circles (`prowl`) at a weapon's length instead of walking up and standing.
4. **Strings, not single blows** (`GuardianFight.flow` and `Blow`): one animation with several moments (`hit1`, `hit2`...), each
   with its own colour, shape, reach and step, each aimed afresh, so the player reads and answers every one of them.
5. **The floor answers** (`client/danger/Cracks`): a heavy red or purple blow splits the floor with glowing cracks that cool, and
   throws up pieces of whatever it is made of. Looks only: no block changes.

## The new attacks
White is a blow to block or parry, red to get out of, purple to jump or roll.

| Boss | New | What it asks |
|---|---|---|
| Minos | `rend`, the Sentence: a red line (his claw falls like a gavel), a low purple sweep of the tail, both hands shut like a book (white) | step aside, jump, block: three different answers |
| Cerberus | `maul`, the Feeding: five quick snaps, left, right, middle, left, right, then a long lunge and he pants. Also `pounce`, `lash` (behind him) | block to the beat; roll under the leap; don't live at his tail |
| Plutus | `pummel`, counting his coin: five red fists coming forward, each sooner than the last. Also `backhand` (behind him) | keep backing off, then punish the puffing |
| Phlegyas | `flurry`, the boathook: a thrust, a hook that drags you in, the pole stabbed down | block the hook or you stand where the pole falls |
| The Furies | `cross`: two sisters sweep lines that cross | stand where the lines don't |
| Farinata | `scorn`: fans of fire, three lines, two in the gaps, three again, then a wide white wave | step from gap to gap, then block |
| The Minotaur | `rush`: two horn tosses, a shoulder barge right through you, a kick behind. Also `kick`, `leap` | block, block, step aside, and don't chase his back |
| Geryon | `passes`: three swoops, back and forth | side-step, not back |
| Vulcan | `anvil`: a long stroke and two taps on one spot, then slag in three red lines. Also `whirl` | learn the smith's beat, then get between the lines; jump the whirl |
| The Seraph | `dance`, the Waltz: three passes right through you, then all its wings at once | block, turn round, block |
| The Cyclops | `combo`, the Drive: the maul up off the ground (it launches you), then he jumps and sits on you | block, or roll out from under him as you land |
| The Fallen Seraph | `dance`, `rush`, a side-step between strings | a swordsman's parries, with a red last blow |
| The Emperor | `hammer`: three slams, turning after you | keep circling; both hands open after |

After the first beta Morhaf said every boss had "the same 3 combo melee attack" with "the same effects": hence the rule that
**no two bosses may share a melee's shape, rhythm or answer, nor the look of a blow that lands**.

## A blow looks like whoever struck it
The mark on the ground is the same for every boss (red, white, purple: what to do about it). What the blow leaves as it lands
is the boss's own: `hazard/BlowStyle`, sent with every mark made inside `Danger.styled` (each fight's `style()`).

| Style | Whose | The blow | The streak |
|---|---|---|---|
| JUDGE | Minos | three bands of gold that close in one after another | a broad gold sheet |
| BEAST | Cerberus | two rows of fangs snapping shut; a stamp rakes three claws | three claws |
| GOLD | Plutus | a fountain of spinning coins that fall and bounce | thick and short, gold |
| WATER | Phlegyas | a wave that curls, breaks and leaves foam (no cracks) | water breaking up behind the oar |
| TALON | the Furies | three thin slashes, one after another | thin scratches |
| HERESY | Farinata | tongues of flame | torn flame |
| BULL | the Minotaur | two horns driven through and hooked up; a hoofprint | a pair of bands |
| SERPENT | Geryon | two strands, violet and venom green, writhing round each other | violet, venom along the edge |
| FORGE | Vulcan | a hammered star and white-hot sparks that arc, redden and die; slag that cools | white-hot |
| WINGS | the Seraph | feathers of light fanning open | five feathers |
| ROCK | the Cyclops | slabs of floor heaving up, dust | dust |
| STAR | the Fallen Seraph | cuts as thin as a hair, and stars (no cracks) | a hairline |
| ICE | the Emperor | spikes of ice bursting up and sinking | shards |

Client: `danger/StyledShapes` (one drawing per style, laid out over any mark by `at(u, f, h)`), `Impacts` (dust, sparks and an
extra sound each, the shared impact at half volume), `Cracks` (the glow in them), `render/Ribbon.Form` (streaks, set per boss in
`BossRig`). See them all with `/hellcraft debug danger <style>`; `ImpactTest` films every one (`impact_style_*`) and fails if one
draws nothing. A new boss needs a style of its own.

`Blow`'s shapes: `cut`, `slam`, `line`, `fan`, `low`, `round`, `pass` (right through them; it wheels round after), and `behind`; with `aimed`
(off to one side), `following` (keeps the last blow's aim), `throwing` (a negative push drags in) and `tiring` (stands open if
the last blow hits nobody).

`GuardianFight.pick` makes an attack likelier the longer it has been left out, so every fight shows all it has.

## The player's side
- **Lock-on** (V, `client/combat/LockOn`): holds the view on a monster or boss from over the shoulder. A flick of the mouse
  takes the next foe. Never players. All on the client. The view behind the shoulder is a setting (`lockOnBehind`).
- **Rush** (Dash with forward held, locked on, 5 blocks or more off; a hell weapon in hand): `RollControl.tryRush` carries the
  player to a blade's reach; `Dodge.rush` checks it and takes `RUSH_COST` (1.25 of a roll's stamina). Blows miss for its first
  five ticks only. White ghosts and a ring of wind mark it (`client/combat/AfterImages`). An attack pressed on the way lands on arrival.
- **Streaks** behind every swung weapon seen from outside (`client/combat/Trails`): pale steel, blood red for hell weapons,
  ember when infernal.

## Making more of it
`tools/art/flow_anims.py` writes the new animations into the .bbmodel files: key poses (`body`, `arm`, `legs` with the feet kept
on the ground by a small leg solver) with easing between. Its animations are marked `hellcraft_flow`, so `expressive.py` leaves them
alone. Order: remake script, attack_anims.py, expressive.py, **flow_anims.py**, face_rig.py, gen_bosses.py, gen_holidays.py.
The client test `FlowTest` films it: `HELLCRAFT_FLOW=minotaur,player HELLCRAFT_TESTS=FlowTest bash tools/dev/clienttest.sh`
(or `all`), pictures `flow_<guardian>_<attack>_<tick>` and `flow_player_*`.
