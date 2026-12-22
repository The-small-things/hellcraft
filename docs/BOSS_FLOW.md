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
| Minos | `rend`: a claw, the other claw, then both slammed down | parry twice, then get out from in front |
| Cerberus | `pounce`, `maul` (three heads in turn), `lash` (behind him) | roll under the leap; don't live at his tail |
| Plutus | `pummel` (left, right, both), `backhand` (behind him) | parry the first two, leave the third |
| Phlegyas | `flurry` with the oar | parry two, leave the third where it falls |
| The Furies | `cross`: two sisters sweep lines that cross | stand where the lines don't |
| Farinata | `scorn`: three lines of fire in a row, the last wide | parry each, or step off the line |
| The Minotaur | `rush` (fist, fist, horns), `kick` (behind him), `leap` | parry all three; roll as he lands |
| Geryon | `passes`: three swoops, back and forth | side-step, not back |
| Vulcan | `anvil` (three hammer blows walking forward), `whirl` | roll through, not away; jump the whirl |
| The Seraph | `dance` | a long parry string that opens it |
| The Cyclops | `combo` | parry the sweep, leave the slam |
| The Fallen Seraph | `dance`, `rush`, a side-step between strings | the same, faster, with a red last blow |
| The Emperor | `hammer`: three slams, turning after you | keep circling; both hands open after |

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
